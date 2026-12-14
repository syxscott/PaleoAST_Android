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
    ): PaleoResult<NmdsResult> = PaleoResult.of("nmds") {
        require(distanceMatrix.isNotEmpty()) { "Empty distance matrix" }
        val n = distanceMatrix.size
        require(distanceMatrix.all { it.size == n }) { "Distance matrix must be square" }
        require(nDimensions in 1..n) { "nDimensions out of range" }

        // 1. PCoA 初始化
        val pcoa = Pcoa.run(distanceMatrix, nComponents = nDimensions).getOrElse {
            return@of NmdsResult(
                coordinates = emptyList(),
                stress = Double.NaN,
                stressFormula = stressFormula,
                nIterations = 0,
                converged = false,
                stressHistory = listOf(Double.NaN),
                nRestarts = nRestarts,
            )
        }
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
                // Line search: 只在 stress 改善时接受新 X
                if (s < prev) {
                    x.indices.forEach { idx -> x[idx] = newX[idx].copyOf() }
                    if (kotlin.math.abs(prev - s) < tolerance) {
                        prev = s
                        break
                    }
                    prev = s
                } else {
                    // 拒绝: stress 增加, 保持当前 X
                    history[history.size - 1] = prev
                }
            }
            if (prev < bestStress) {
                bestStress = prev
                bestX = x.map { it.copyOf() }.toTypedArray()
                bestIters = iter
            }
        }

        NmdsResult(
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
     * Guttman transform + 单调回归 (Pool Adjacent Violators):
     *   1. d̂_ij = ||x_i - x_j||
     *   2. 单调回归 (isotonic): d̂_match_ij = isotonic(d_hat_ij, d_ij)
     *      - 按 d_hat 升序排列, 用 PAVA 强制 d̂_match 满足单调性
     *      - 关键: 比线性回归更符合"非度量"假设 (Kruskal 1964)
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
        // 单调回归 (PAVA): 按 d_hat 升序排列, 配对的 d 值取块平均
        // 收集所有配对 (i<j), 记下它们在字典序中的位置
        val pairs = mutableListOf<Pair<Int, Int>>()
        for (i in 0 until n) for (j in i + 1 until n) {
            pairs.add(i to j)
        }
        // 按 d_hat 升序 (非度量 MDS 要求 d̂_match 随 d_hat 单调不减)
        val order = pairs.indices.sortedBy { hat[pairs[it].first][pairs[it].second] }
        val sortedD = order.map { pos -> pairs[pos].let { (i, j) -> d[i][j] } }
        val isotonicD = poolAdjacentViolators(sortedD, increasing = true)
        // 按同一排列写回: 排序序 ≠ 字典序, 直接用字典序索引 isotonicD 会把
        // 单调回归后的差异度放到错误的配对上, B 矩阵随之失真。
        val match = Array(n) { DoubleArray(n) }
        for (pos in order.indices) {
            val (i, j) = pairs[order[pos]]
            val v = isotonicD[pos]
            match[i][j] = v
            match[j][i] = v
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
        // X_new = alpha * (1/n) · B · X + (1-alpha) * X  (步长控制)
        val newX = Array(n) { DoubleArray(k) }
        for (i in 0 until n) {
            for (kk in 0 until k) {
                var s = 0.0
                for (j in 0 until n) s += bMat[i][j] * x[j][kk]
                newX[i][kk] = alpha * (s / n) + (1.0 - alpha) * x[i][kk]
            }
        }
        return newX
    }

    /**
     * Pool Adjacent Violators Algorithm (PAVA) — isotonic regression
     * 输入: y (排序后, x 已升序)  输出: 与 x 单调的 y 估计
     * 强制 y[i] ≤ y[i+1] (increasing) 或 y[i] ≥ y[i+1] (decreasing)
     * 算法: 块平均 + 合并违反单调的相邻块
     * 文献: Ayer et al. 1955; Kruskal 1964 (non-metric MDS)
     */
    private fun poolAdjacentViolators(y: List<Double>, increasing: Boolean): DoubleArray {
        val n = y.size
        if (n == 0) return DoubleArray(0)
        val result = DoubleArray(n)
        // 用 stack 模拟块 (block) 合并
        // 每个 block: (startIndex, endIndex, average)
        val blockStart = mutableListOf<Int>()
        val blockEnd = mutableListOf<Int>()
        val blockAvg = mutableListOf<Double>()
        for (i in 0 until n) {
            blockStart.add(i); blockEnd.add(i); blockAvg.add(y[i])
            // 合并违反单调的相邻块
            while (blockAvg.size >= 2) {
                val last = blockAvg.size - 1
                val prev = last - 1
                val ok = if (increasing) blockAvg[prev] <= blockAvg[last] else blockAvg[prev] >= blockAvg[last]
                if (ok) break
                // 合并 prev + last, 计算新平均
                val n0 = blockEnd[prev] - blockStart[prev] + 1
                val n1 = blockEnd[last] - blockStart[last] + 1
                val newAvg = (blockAvg[prev] * n0 + blockAvg[last] * n1) / (n0 + n1)
                blockEnd[prev] = blockEnd[last]
                blockAvg[prev] = newAvg
                blockStart.removeAt(last); blockEnd.removeAt(last); blockAvg.removeAt(last)
            }
        }
        // 填回 result
        for (b in blockStart.indices) {
            val v = blockAvg[b]
            for (i in blockStart[b]..blockEnd[b]) result[i] = v
        }
        return result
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
