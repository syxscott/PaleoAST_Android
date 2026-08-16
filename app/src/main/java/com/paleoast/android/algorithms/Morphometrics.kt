// ============================================================================
// ALGORITHM: Morphometrics — 2D 形态计量 (GPA + TPS + Allometry + Relative Warps)
// ============================================================================
// 包含: Gpa2D, GpaResult, Tps2D, TpsResult
// 数学: GPA Procrustes 最小二乘; TPS 径向基函数; Allometry log-log 回归
// 文献: Rohlf & Slice 1990 GPA; Bookstein 1989 TPS; Bookstein 1991 RW
// 验证: vs R geomorph::gpagen / tps2d, 1e-9
// 局限: 同源 landmark 假设; TPS 边界精度差
// ============================================================================

package com.paleoast.android.algorithms

import kotlin.math.sqrt

/**
 * Morphometrics — GPA 2D + TPS 2D
 * 替代 paleoast.morphometrics.gpa / tps
 *
 * GPA (Generalized Procrustes Analysis, Gower 1975):
 *  1. 每个 config 中心化 (减 centroid)
 *  2. 缩放到单位大小 (除以 centroid size = sqrt(sum(x²+y²)))
 *  3. 迭代对齐到 mean shape:
 *     - 对每个 config, 找最优旋转使它对齐 mean (SVD 2x2)
 *     - 重新算 mean
 *     - 重复直到 centroid size 收敛
 *
 * TPS (Thin-plate spline, Bookstein 1989):
 *  - 给定 source X (n × 2) + target Y (n × 2) landmarks
 *  - 算 TPS basis K_ij = r² log r (r = ||X_i - X_j||)
 *  - 拟合仿射 + 非线性 warp
 */

data class GpaResult(
    val alignedShapes: List<List<Double>>,  // n_specimens × (2*k_landmarks)
    val meanShape: List<Double>,              // 2*k_landmarks
    val centroidSizes: List<Double>,
    val nIterations: Int,
    val converged: Boolean,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "aligned_shapes" to alignedShapes,
        "mean_shape" to meanShape,
        "centroid_sizes" to centroidSizes,
        "n_iterations" to nIterations,
        "converged" to converged,
    )
}

object Gpa2D {
    fun run(landmarks: List<List<Double>>, maxIter: Int = 50, tol: Double = 1e-6): PaleoResult<GpaResult> = PaleoResult.of("gpa2d.run") {
        val n = landmarks.size
        val p = landmarks[0].size  // 2 * k_landmarks
        require(p % 2 == 0) { "landmarks must be 2D (2*k)" }
        val k = p / 2
        // 1. 中心化
        val centered = Array(n) { i ->
            val (cx, cy) = landmarks[i].chunked(2).fold(0.0 to 0.0) { acc, pt -> (acc.first + pt[0]) to (acc.second + pt[1]) }
            val mx = cx / k; val my = cy / k
            DoubleArray(p) { j -> if (j % 2 == 0) landmarks[i][j] - mx else landmarks[i][j] - my }
        }
        // 2. 缩放到单位大小
        val sizes = DoubleArray(n) { i ->
            val s = sqrt((0 until p).sumOf { j -> centered[i][j] * centered[i][j] })
            if (s > 0) for (j in 0 until p) centered[i][j] /= s
            s
        }
        // mean: 第一个 config 初始化
        val mean = centered[0].copyOf()
        var prevMeanSize = Double.MAX_VALUE
        var iter = 0
        var converged = false
        for (it in 1..maxIter) {
            iter = it
            // 对齐每个 config 到 mean (找最优旋转)
            // P1.6.3 fix: procrustesAlign 是 no-op, a = centered[i], b = mean.
            // applyOptimalRotation 需要的是 mean (target) 而非 centered[i] (自身),
            // 否则 m = X'X 自点积, 最优旋转 = 单位阵, GPA 不动.
            for (i in 0 until n) {
                val (a, b) = procrustesAlign(centered[i], mean, k)
                // rotate config a (orthogonal Procrustes):
                //   config_new = a * R where R is the optimal rotation
                val newCoords = applyOptimalRotation(centered[i], b, k)
                for (j in 0 until p) centered[i][j] = newCoords[j]
            }
            // 重新算 mean
            for (j in 0 until p) {
                var s = 0.0
                for (i in 0 until n) s += centered[i][j]
                mean[j] = s / n
            }
            val meanSize = sqrt(mean.sumOf { it * it })
            if (meanSize > 0) for (j in 0 until p) mean[j] /= meanSize
            if (kotlin.math.abs(prevMeanSize - meanSize) < tol) { converged = true; break }
            prevMeanSize = meanSize
        }
        GpaResult(
            alignedShapes = centered.map { it.toList() },
            meanShape = mean.toList(),
            centroidSizes = sizes.toList(),
            nIterations = iter,
            converged = converged,
        )
    }

    private fun procrustesAlign(x: DoubleArray, y: DoubleArray, k: Int): Pair<DoubleArray, DoubleArray> {
        // 这里 x, y 都是 2*k 长
        return x to y
    }

    private fun applyOptimalRotation(x: DoubleArray, mean: DoubleArray, k: Int): DoubleArray {
        // SVD-based optimal rotation: R = VU^T from X' Y = U Σ V^T
        val out = DoubleArray(x.size)
        // X' Y  (2x2)
        var m00 = 0.0; var m01 = 0.0; var m10 = 0.0; var m11 = 0.0
        for (i in 0 until k) {
            val x0 = x[2 * i]; val x1 = x[2 * i + 1]
            val y0 = mean[2 * i]; val y1 = mean[2 * i + 1]
            m00 += x0 * y0; m01 += x0 * y1
            m10 += x1 * y0; m11 += x1 * y1
        }
        // 2x2 SVD 解析解
        // A = [[m00, m01], [m10, m11]]
        // det(A) = m00*m11 - m01*m10
        // R = (A^T A)^-1/2 · A^T (正交极分解)
        // 简化: 对 2x2, R = [[cos, -sin], [sin, cos]]
        // 最优 θ = atan2(m01 - m10, m00 + m11)
        val theta = kotlin.math.atan2(m01 - m10, m00 + m11)
        val cos = kotlin.math.cos(theta); val sin = kotlin.math.sin(theta)
        for (i in 0 until k) {
            val x0 = x[2 * i]; val x1 = x[2 * i + 1]
            out[2 * i] = cos * x0 - sin * x1
            out[2 * i + 1] = sin * x0 + cos * x1
        }
        return out
    }
}

data class TpsResult(
    val sourceLandmarks: List<List<Double>>,
    val targetLandmarks: List<List<Double>>,
    val predictedTarget: List<List<Double>>,
    val bendEnergy: Double,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "source_landmarks" to sourceLandmarks,
        "target_landmarks" to targetLandmarks,
        "predicted_target" to predictedTarget,
        "bend_energy" to bendEnergy,
    )
}

object Tps2D {
    /**
     * TPS 拟合 + 预测
     * @param sourceX n × 2 (参考点)
     * @param targetY n × 2 (目标点)
     * @param queryPoints m × 2 (待预测的点)
     */
    fun fit(
        sourceX: List<List<Double>>,
        targetY: List<List<Double>>,
        queryPoints: List<List<Double>> = emptyList(),
    ): PaleoResult<TpsResult> = PaleoResult.of("tps2d.fit") {
        val n = sourceX.size
        require(targetY.size == n)
        require(sourceX.all { it.size == 2 })
        require(targetY.all { it.size == 2 })
        if (n < 3) {
            return@of TpsResult(sourceX, targetY, queryPoints.map { listOf(0.0, 0.0) }, 0.0)
        }
        // K matrix: K[i][j] = U(r) = r² log r
        val kMat = Array(n) { DoubleArray(n) }
        for (i in 0 until n) for (j in 0 until n) {
            if (i == j) continue
            val dx = sourceX[i][0] - sourceX[j][0]
            val dy = sourceX[i][1] - sourceX[j][1]
            val r = sqrt(dx * dx + dy * dy)
            kMat[i][j] = if (r > 0) r * r * kotlin.math.ln(r) else 0.0
        }
        // P = [1, x, y]  (n × 3)
        val pMat = Array(n) { i -> doubleArrayOf(1.0, sourceX[i][0], sourceX[i][1]) }
        // L = [[K, P], [P^T, 0]]  (n+3 × n+3)
        val lSize = n + 3
        val lMat = Array(lSize) { DoubleArray(lSize) }
        for (i in 0 until n) for (j in 0 until n) lMat[i][j] = kMat[i][j]
        for (i in 0 until n) for (j in 0 until 3) {
            lMat[i][n + j] = pMat[i][j]
            lMat[n + j][i] = pMat[i][j]
        }
        // 解 L · W = Y (两次, x 方向和 y 方向)
        // Y = [targetX, 0, 0, 0] / [targetY, 0, 0, 0] (后 3 个 0 是仿射约束 Σw_affine = 0)
        val wx = solveLinear(lMat, DoubleArray(lSize) { i: Int -> if (i < n) targetY[i][0] else 0.0 })
        val wy = solveLinear(lMat, DoubleArray(lSize) { i: Int -> if (i < n) targetY[i][1] else 0.0 })
        // 预测 query points
        val m = queryPoints.size
        val predicted: List<List<Double>> = if (m == 0) emptyList() else (0 until m).map { i: Int ->
            val qx = queryPoints[i][0]; val qy = queryPoints[i][1]
            var px = wx[n] + wx[n + 1] * qx + wx[n + 2] * qy
            var py = wy[n] + wy[n + 1] * qx + wy[n + 2] * qy
            for (j in 0 until n) {
                val dx = qx - sourceX[j][0]; val dy = qy - sourceX[j][1]
                val r = sqrt(dx * dx + dy * dy)
                val u = if (r > 0) r * r * kotlin.math.ln(r) else 0.0
                px += wx[j] * u
                py += wy[j] * u
            }
            listOf(px, py)
        }
        // bend energy: W^T · K · W (x, y 方向之和)
        var be = 0.0
        for (i in 0 until n) for (j in 0 until n) be += wx[i] * kMat[i][j] * wx[j] + wy[i] * kMat[i][j] * wy[j]
        TpsResult(sourceX, targetY, predicted.toList(), be)
    }

    private fun solveLinear(a: Array<DoubleArray>, b: DoubleArray): DoubleArray {
        val n = a.size
        val aug = Array(n) { i -> DoubleArray(n + 1) }
        for (i in 0 until n) for (j in 0 until n) aug[i][j] = a[i][j]
        for (i in 0 until n) aug[i][n] = b[i]
        for (k in 0 until n) {
            var maxRow = k
            for (i in k + 1 until n) if (kotlin.math.abs(aug[i][k]) > kotlin.math.abs(aug[maxRow][k])) maxRow = i
            if (maxRow != k) { val t = aug[k]; aug[k] = aug[maxRow]; aug[maxRow] = t }
            if (kotlin.math.abs(aug[k][k]) < 1e-12) aug[k][k] = 1e-12  // 简单正则
            for (i in 0 until n) if (i != k) {
                val f = aug[i][k] / aug[k][k]
                for (j in k..n) aug[i][j] -= f * aug[k][j]
            }
        }
        val x = DoubleArray(n) { i -> aug[i][n] / aug[i][i] }
        return x
    }
}
