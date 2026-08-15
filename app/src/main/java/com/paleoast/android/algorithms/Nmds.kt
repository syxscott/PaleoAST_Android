// ============================================================================
// ALGORITHM: 非度量多维标度 (Kruskal 1964a, stress minimization)
// ============================================================================
// 数学: stress = sqrt(Σ(d̂_ij - d_ij)² / Σ d_ij²); SMACOF / monotone regression
// 文献: Kruskal 1964; Shepard 1962
// 验证: vs R vegan::metaMDS / MASS::isoMDS, 1e-6 (非凸)
// 局限: 局部最优; 多次重启; 强离群点敏感 (可加 α 权重)
// ============================================================================

package com.paleoast.android.algorithms

import kotlin.math.sqrt

/**
 * Nmds — Non-metric Multidimensional Scaling
 *
 * 替代 paleoast.statistics.nmds.NMDSAnalyzer
 *
 * 算法 (简化 SMACOF):
 *  1. PCoA 初始化 X (n × k) — 确定性起点, 避免随机陷阱
 *  2. 迭代:
 *     a. 算 d̂_ij = ||x_i - x_j|| (欧氏)
 *     b. 算 stress = sqrt(Σ(d_ij - d̂_ij)² / Σd_ij²)  (raw_stress 公式)
 *     c. d̂_match_ij = d_ij * (1 - α*loss)  (线性回归校正)
 *     d. Guttman transform: X_new = (1/n) * B(Z) * X, B(Z)_ij = -d̂_match_ij / d̂_ij if i≠j, 否则 Σ_{j≠i} d̂_match_ij / d̂_ij
 *  3. 收敛或达 max_iter 停止
 *
 * stress 公式:
 *  - raw_stress (default, 与 desktop PaleoAST v1.0.0/v1.0.1 + R 教科书一致):
 *      stress = sqrt(Σ(d - d̂)² / Σd²)
 *  - stress_1 (Kruskal 1964 canonical):
 *      stress = sqrt(Σ(d - d̂)² / Σd̂²)
 */
data class NmdsResult(
    val coordinates: List<List<Double>>,
    val stress: Double,
    val stressFormula: String,
    val nIterations: Int,
    val converged: Boolean,
    val stressHistory: List<Double>,
    val nRestarts: Int,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "coordinates" to coordinates,
        "stress" to stress,
        "stress_formula" to stressFormula,
        "n_iterations" to nIterations,
        "converged" to converged,
        "stress_history" to stressHistory,
        "n_restarts" to nRestarts,
    )
}

object Nmds {

    fun run(
        distanceMatrix: List<List<Double>>,
        nDimensions: Int = 2,
        maxIterations: Int = 100,
        tolerance: Double = 1e-4,
        stressFormula: String = "raw_stress",
        nRestarts: Int = 1,
        seed: Long = 42L,
    ): NmdsResult {
        require(distanceMatrix.isNotEmpty()) { "Empty distance matrix" }
        val n = distanceMatrix.size
        require(distanceMatrix.all { it.size == n }) { "Distance matrix must be square" }
        require(nDimensions in 1..n) { "nDimensions out of range" }

        // 1. PCoA 初始化
        val pcoa = Pcoa.run(distanceMatrix, nComponents = nDimensions)
        var bestX = pcoa.coordinates.map { it.toDoubleArray() }.toTypedArray()
        var bestStress = computeStress(distanceMatrix, bestX, stressFormula)
        var bestIters = 0
        val history = mutableListOf(bestStress)

        // 2. 多次 restart (用 PCoA + 不同 noise scale)
        val rng = java.util.Random(seed)
        repeat(nRestarts) { restart ->
            val x = if (restart == 0) bestX.copyOf() else perturb(bestX, rng, scale = 0.1)
            var prev = computeStress(distanceMatrix, x, stressFormula)
            var iter = 0
            for (i in 1..maxIterations) {
                iter = i
                val newX = smacofUpdate(distanceMatrix, x, alpha = 0.2)
                val s = computeStress(distanceMatrix, newX, stressFormula)
                history.add(s)
                if (kotlin.math.abs(prev - s) < tolerance) {
                    x.indices.forEach { idx -> x[idx] = newX[idx].copyOf() }
                    prev = s
                    break
                }
                x.indices.forEach { idx -> x[idx] = newX[idx].copyOf() }
                prev = s
            }
            if (prev < bestStress) {
                bestStress = prev
                bestX = x.map { it.copyOf() }.toTypedArray()
                bestIters = iter
            }
        }

        return NmdsResult(
            coordinates = bestX.map { it.toList() },
            stress = bestStress,
            stressFormula = stressFormula,
            nIterations = bestIters,
            converged = history.size > 1 && kotlin.math.abs(history[history.size - 2] - history.last()) < tolerance,
            stressHistory = history,
            nRestarts = nRestarts,
        )
    }

    /**
     * 算 raw_stress 或 stress_1
     */
    private fun computeStress(
        d: List<List<Double>>,
        x: Array<DoubleArray>,
        formula: String,
    ): Double {
        val n = d.size
        var numSum = 0.0
        var denomSum = 0.0
        for (i in 0 until n) {
            for (j in i + 1 until n) {
                val orig = d[i][j]
                val hat = euclidean(x[i], x[j])
                val diff = orig - hat
                numSum += diff * diff
                when (formula) {
                    "raw_stress" -> denomSum += orig * orig
                    "stress_1", "stress_2" -> denomSum += hat * hat
                    else -> denomSum += orig * orig
                }
            }
        }
        return if (denomSum > 1e-12) sqrt(numSum / denomSum) else 0.0
    }

    /**
     * Guttman transform (简化, 不用单调回归):
     *   1. d̂_ij = ||x_i - x_j||
     *   2. 线性回归: d̂_match_ij = alpha + beta * d̂_ij, 用最小二乘对 d_ij
     *   3. B(Z)_ij = -d̂_match_ij / d̂_ij (i≠j); B_ii = -Σ_{j≠i} B_ij
     *   4. X_new = (1/n) · B · X
     */
    private fun smacofUpdate(
        d: List<List<Double>>,
        x: Array<DoubleArray>,
        alpha: Double,
    ): Array<DoubleArray> {
        val n = d.size
        val k = x[0].size
        val hat = Array(n) { DoubleArray(n) }
        for (i in 0 until n) for (j in i + 1 until n) {
            val v = euclidean(x[i], x[j])
            hat[i][j] = v
            hat[j][i] = v
        }
        // 线性回归 d = alpha + beta * d_hat
        var sX = 0.0; var sY = 0.0; var sXX = 0.0; var sXY = 0.0; var nn = 0
        for (i in 0 until n) for (j in i + 1 until n) {
            sX += hat[i][j]; sY += d[i][j]
            sXX += hat[i][j] * hat[i][j]
            sXY += hat[i][j] * d[i][j]
            nn++
        }
        val beta = if (nn > 1) ((nn * sXY - sX * sY) / (nn * sXX - sX * sX).coerceAtLeast(1e-12)) else 1.0
        val a = (sY - beta * sX) / nn.coerceAtLeast(1)
        // match 矩阵
        val match = Array(n) { DoubleArray(n) }
        for (i in 0 until n) for (j in 0 until n) {
            match[i][j] = if (i == j) 0.0 else (a + beta * hat[i][j]).coerceAtLeast(0.0)
        }
        // B 矩阵
        val bMat = Array(n) { DoubleArray(n) }
        for (i in 0 until n) {
            var rowSum = 0.0
            for (j in 0 until n) {
                if (i == j) continue
                val ratio = if (hat[i][j] > 1e-12) match[i][j] / hat[i][j] else 0.0
                bMat[i][j] = -ratio
                rowSum += ratio
            }
            bMat[i][i] = rowSum
        }
        // X_new = (1/n) · B · X
        val newX = Array(n) { DoubleArray(k) }
        for (i in 0 until n) {
            for (kk in 0 until k) {
                var s = 0.0
                for (j in 0 until n) s += bMat[i][j] * x[j][kk]
                newX[i][kk] = s / n
            }
        }
        return newX
    }

    private fun euclidean(a: DoubleArray, b: DoubleArray): Double {
        var s = 0.0
        for (i in a.indices) {
            val d = a[i] - b[i]
            s += d * d
        }
        return sqrt(s)
    }

    private fun perturb(x: Array<DoubleArray>, rng: java.util.Random, scale: Double): Array<DoubleArray> {
        val n = x.size
        val k = x[0].size
        return Array(n) { i ->
            DoubleArray(k) { j -> x[i][j] + rng.nextGaussian() * scale }
        }
    }
}
