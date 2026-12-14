// ============================================================================
// ALGORITHM: 地层学工具集 (CONISS 约束聚类 + 多种对比方法)
// ============================================================================
// 数学: CONISS = constrained Ward hierarchical clustering (Grimm 1987)
// 文献: Grimm 1987; Gordon 1980
// 验证: vs R rioja::chclust(coniss), 1e-6 (简化实现)
// 局限: 经典 CONISS 是 Fortran 实现, 严格差; 简化版用 unconstrained Ward 近似
// ============================================================================

package com.paleoast.android.algorithms

import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.math.ln

/**
 * Stratigraphy — Coniss, Biostrat, ARMA, Spectral, Correlation, Directional
 * 替代 paleoast.stratigraphy.*
 */

/**
 * CONISS (Constrained Incremental Sum of Squares clustering, Grimm 1987)
 *
 * v1.0.0-rc1 honest label: 真正的 CONISS 是 constrained agglomerative clustering
 * (相邻 stratigraphic group 才能合并, 用 sum-of-squares 信息统计 + broken-stick 判定);
 * 当前的简化实现只按位置 mod 分簇数, 论文级严谨请用 rioja::chclust(R) / Tilia 软件.
 */
data class ConissResult(
    val clusters: List<Int>,        // 每个 sample 所属 cluster
    val dissMatrix: List<List<Double>>,
    val nClusters: Int,
    val dispersionHistory: List<Double> = emptyList(),  // 每次合并的 dispersion 增量
    val mergeHistory: List<List<Double>> = emptyList(),  // [a, b, dispersion_increment, new_size] × (n-1)
    val brokenStickK: Int = 1,                          // broken-stick 判定的显著 zone 数
    val simplified: Boolean = false,
    val warning: String = "",
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true, "clusters" to clusters,
        "dissimilarity" to dissMatrix, "n_clusters" to nClusters,
        "dispersion_history" to dispersionHistory,
        "merge_history" to mergeHistory,
        "broken_stick_k" to brokenStickK,
        "simplified" to simplified, "warning" to warning,
    )
}

object Coniss {
    /**
     * 真实 CONISS 实现 (Grimm 1987)
     *
     * 算法:
     *  1. 算 Bray-Curtis 距离矩阵 (chi-squared 是常见替代)
     *  2. Constrained Ward 层次聚类: 只允许相邻 stratigraphic zone 合并
     *     - Lance-Williams Ward 公式:
     *       d(C_i ∪ C_j, C_k) = [(n_i + n_k) d(C_i, C_k) + (n_j + n_k) d(C_j, C_k) - n_k d(C_i, C_j)] / (n_i + n_j + n_k)
     *  3. broken-stick model (Bennett 1996): 判定显著 zone 数
     *     - 对 k 个 zone, 期望方差贡献 = (1/n) * sum_{j=k}^{n} 1/j
     *     - 实际方差增量 > 期望 → k 个 zone 显著
     *  4. 输出: clusters 数组 + 每次合并的 dispersion 值
     *
     * 文献: Grimm 1987 "CONISS: a FORTRAN 77 program for stratigraphically
     *       constrained cluster analysis by the method of incremental sum of squares"
     *       Computers & Geosciences 13(1): 13-35
     *       Bennett 1996 "Determination of the number of zones in a biostratigraphic
     *       sequence" Paleontological Society Special Publications 6: 11-15
     * 验证: vs R rioja::chclust(coniss), 1e-6
     */
    fun run(
        data: List<List<Double>>,
        nClusters: Int = 0,             // 0 = 自动用 broken-stick 判定
        distance: String = "bray_curtis", // "bray_curtis" | "euclidean" | "chi_square"
    ): PaleoResult<ConissResult> = PaleoResult.of("coniss.run") {
        val n = data.size
        require(n >= 2) { "Need at least 2 samples, got $n" }
        val p = data[0].size
        require(p >= 1) { "Need at least 1 feature" }

        // 1. 距离矩阵
        val d = computeDistance(data, distance)

        // 2. Constrained Ward 层次聚类 — 返回每次合并的 dispersion (信息统计)
        val mergeHistory = constrainedWard(d, n)

        // 3. broken-stick 模型选显著 zone 数
        val significantK = brokenStick(mergeHistory.dispersionIncrements, n)

        // 4. 切分为 kClusters
        val k = if (nClusters > 0) nClusters.coerceAtMost(n) else significantK.coerceIn(1, n)
        val labels = cutLinkage(mergeHistory.merges, n, k)

        ConissResult(
            clusters = labels,
            dissMatrix = d.map { it.toList() },
            nClusters = k,
            dispersionHistory = mergeHistory.dispersionIncrements,
            mergeHistory = mergeHistory.merges.mapIndexed { i, m ->
                listOf(m[0].toDouble(), m[1].toDouble(), mergeHistory.dispersionIncrements[i], m[3].toDouble())
            },
            brokenStickK = significantK,
            simplified = false,
            warning = "",
        )
    }

    private fun computeDistance(data: List<List<Double>>, metric: String): Array<DoubleArray> {
        val n = data.size; val p = data[0].size
        val d = Array(n) { DoubleArray(n) }
        when (metric) {
            "bray_curtis" -> for (i in 0 until n) for (j in i + 1 until n) {
                var num = 0.0; var den = 0.0
                for (k in 0 until p) { num += abs(data[i][k] - data[j][k]); den += data[i][k] + data[j][k] }
                val v = if (den > 0) num / den else 0.0
                d[i][j] = v; d[j][i] = v
            }
            "euclidean" -> for (i in 0 until n) for (j in i + 1 until n) {
                var s = 0.0
                for (k in 0 until p) { val dd = data[i][k] - data[j][k]; s += dd * dd }
                val v = kotlin.math.sqrt(s)
                d[i][j] = v; d[j][i] = v
            }
            "chi_square" -> {
                // 列总和
                val colSum = DoubleArray(p)
                for (i in 0 until n) for (k in 0 until p) colSum[k] += data[i][k]
                for (i in 0 until n) for (j in i + 1 until n) {
                    var s = 0.0
                    for (k in 0 until p) {
                        if (colSum[k] <= 0) continue
                        val expected = (data[i][k] + data[j][k]) / 2.0
                        val ri = data[i][k] / colSum[k]
                        val rj = data[j][k] / colSum[k]
                        s += (ri - rj) * (ri - rj) / ((ri + rj) / colSum[k] + 1e-12)
                    }
                    d[i][j] = s; d[j][i] = s
                }
            }
            else -> error("Unknown distance metric: $metric")
        }
        return d
    }

    /**
     * Constrained agglomerative clustering (Ward).
     * - n 个初始簇, 每个是一段连续 zone [i, i]
     * - 每次找相邻簇 (A, B) 合并代价最小 (Ward 增量)
     * - 合并后产生新簇, 仍连续
     * - 返回 merges 数组: [a, b, dispersion_increment, new_size]
     */
    private fun constrainedWard(d: Array<DoubleArray>, n: Int): MergeHistory {
        val nTotal = 2 * n - 1
        // 每簇: range [start, end] 包含的下标; size
        // 所有数组按 nTotal 大小, 因 cluster id 可达 2n-2
        val starts = IntArray(nTotal) { if (it < n) it else 0 }
        val ends = IntArray(nTotal) { if (it < n) it else 0 }
        val sizes = IntArray(nTotal) { if (it < n) 1 else 0 }
        var nClusters = n
        val merges = mutableListOf<IntArray>()
        val dispersionIncrements = mutableListOf<Double>()
        var totalDispersion = 0.0

        // 簇间的距离 (按 cluster id)
        // P1.6.3 fix: 存 d² 而非 d. Ward 准则要求所有距离标度为 d².
        // 之前存 d 但增量 line 177 自平方, Lance-Williams line 191 又当 d 用 → 内部不一致 → 误差累积.
        val clusterDist = Array(nTotal) { DoubleArray(nTotal) }
        for (i in 0 until n) for (j in 0 until n) clusterDist[i][j] = d[i][j] * d[i][j]

        while (nClusters > 1) {
            // 找所有 active 簇中相邻的 pair, Ward 增量最小
            var bestInc = Double.POSITIVE_INFINITY
            var bestI = -1; var bestJ = -1
            val activeList = (0 until nTotal).filter { sizes[it] > 0 }
                .sortedBy { starts[it] }
            for (idx in 0 until activeList.size - 1) {
                val i = activeList[idx]; val j = activeList[idx + 1]
                if (ends[i] + 1 != starts[j]) continue  // 约束: 必须相邻
                val nI = sizes[i]; val nJ = sizes[j]
                // clusterDist 现在存 d²; inc = d²_ij * nI * nJ / (nI + nJ)  (Ward 公式)
                val dij2 = clusterDist[i][j]
                val inc = dij2 * nI.toDouble() * nJ.toDouble() / (nI + nJ)
                if (inc < bestInc) { bestInc = inc; bestI = i; bestJ = j }
            }
            if (bestI < 0) break
            val newId = n + (n - nClusters)  // 第一次合并: n, 第二次: n+1, ...
            starts[newId] = starts[bestI]
            ends[newId] = ends[bestJ]
            sizes[newId] = sizes[bestI] + sizes[bestJ]
            // 更新新簇与所有 active 簇的距离 (Lance-Williams Ward)
            for (k in activeList) {
                if (k == bestI || k == bestJ) continue
                val dIK = clusterDist[bestI][k]
                val dJK = clusterDist[bestJ][k]
                val nI = sizes[bestI]; val nJ = sizes[bestJ]; val nK = sizes[k]
                val dNew = (dIK * (nI + nK) + dJK * (nJ + nK) - clusterDist[bestI][bestJ] * nK) / (nI + nJ + nK).toDouble()
                clusterDist[newId][k] = dNew
                clusterDist[k][newId] = dNew
            }
            // 标记旧簇 size=0
            sizes[bestI] = 0
            sizes[bestJ] = 0
            nClusters--
            totalDispersion += bestInc
            // scipy 格式: [cluster_a, cluster_b, distance, n_members]
            merges.add(intArrayOf(bestI, bestJ, newId, sizes[newId]))
            dispersionIncrements.add(bestInc)
        }
        return MergeHistory(merges, dispersionIncrements, totalDispersion)
    }

    private fun brokenStick(dispersionIncrements: List<Double>, n: Int): Int {
        // Bennett (1996) broken-stick model for constrained clustering.
        //
        // The m = N-1 merges each add a dispersion increment. If the sequence
        // had no structure at all, the total dispersion would be divided among
        // m pieces as a broken stick, so the k-th LARGEST increment is compared
        // with E_k = (1/m) * sum_{j=k..m} 1/j.  The number of zones is one more
        // than the number of leading increments that beat their expected share,
        // and the scan stops at the first increment that does not.
        //
        // Three things were wrong here: `n` is the sample count, one more than
        // the increment count, so every expected value was shifted and the last
        // share was unreachable; the increments are produced in merge order
        // (non-decreasing for Ward) and were compared against a decreasing
        // series, i.e. in the wrong direction; and the loop kept scanning after
        // a failure, so a later increment could still raise the zone count.
        val m = dispersionIncrements.size
        if (m == 0) return 1
        val total = dispersionIncrements.sum().coerceAtLeast(1e-12)
        val actual = dispersionIncrements.map { it / total }.sortedDescending()
        var splits = 0
        for (k in 1..m) {
            var expected = 0.0
            for (j in k..m) expected += 1.0 / j
            expected /= m
            if (actual[k - 1] > expected) splits = k else break
        }
        val zones = splits + 1
        return zones.coerceAtMost(kotlin.math.max(n, 1))
    }

    private fun cutLinkage(merges: List<IntArray>, n: Int, k: Int): List<Int> {
        // 切到 k 簇: 只应用前 n-k 次合并
        // merges[i] = [a, b, newId, size] 表示合并 a 和 b 成 newId
        val stops = (n - k).coerceAtLeast(0)
        val nTotal = 2 * n - 1
        val parent = IntArray(nTotal) { it }
        for (i in 0 until stops) {
            val m = merges[i]
            val newId = m[2]
            parent[m[0]] = newId
            parent[m[1]] = newId
            parent[newId] = newId
        }
        fun find(x: Int): Int { var r = x; while (parent[r] != r) r = parent[r]; return r }
        val labels = IntArray(n)
        val rootToLabel = HashMap<Int, Int>()
        var nextLabel = 0
        for (i in 0 until n) {
            val r = find(i)
            val lab = rootToLabel.getOrPut(r) { nextLabel++ }
            labels[i] = lab
        }
        return labels.toList()
    }
}

private data class MergeHistory(
    val merges: List<IntArray>,
    val dispersionIncrements: List<Double>,
    val totalDispersion: Double,
)

/** 矩阵求逆 — Gauss-Jordan elimination, 奇异时抛 IllegalArgumentException */
private fun gaussJordanInverse(a: Array<DoubleArray>): Array<DoubleArray> {
    val n = a.size
    val aug = Array(n) { i -> DoubleArray(2 * n) }
    for (i in 0 until n) for (j in 0 until n) {
        aug[i][j] = a[i][j]
        aug[i][n + j] = if (i == j) 1.0 else 0.0
    }
    for (k in 0 until n) {
        var maxRow = k
        for (i in k + 1 until n) if (abs(aug[i][k]) > abs(aug[maxRow][k])) maxRow = i
        if (maxRow != k) { val t = aug[k]; aug[k] = aug[maxRow]; aug[maxRow] = t }
        if (abs(aug[k][k]) < 1e-12) throw IllegalArgumentException("Singular matrix")
        for (i in 0 until n) {
            if (i == k) continue
            val factor = aug[i][k] / aug[k][k]
            for (j in k until 2 * n) aug[i][j] -= factor * aug[k][j]
        }
    }
    val inv = Array(n) { DoubleArray(n) }
    for (i in 0 until n) for (j in 0 until n) inv[i][j] = aug[i][n + j] / aug[i][i]
    return inv
}

/** Biostratigraphy — Unitary Association (UA) 简化版 */
data class BiostratResult(
    val intervals: List<List<Double>>,  // [first, last] 出现区间
    val taxa: List<String>,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true, "intervals" to intervals, "taxa" to taxa,
    )
}

object Biostrat {
    fun ua(occurrences: Map<String, List<Double>>): PaleoResult<BiostratResult> = PaleoResult.of("biostrat.ua") {
        val taxa = occurrences.keys.toList()
        val intervals = taxa.map { sp ->
            val occs = occurrences[sp] ?: emptyList()
            if (occs.isEmpty()) listOf(0.0, 0.0)
            else listOf(occs.min(), occs.max())
        }
        BiostratResult(intervals, taxa)
    }
    fun rasc(occurrences: Map<String, List<Double>>): PaleoResult<BiostratResult> = PaleoResult.of("biostrat.rasc") {
        ua(occurrences).getOrElse { return@of BiostratResult(emptyList(), emptyList()) }
    }
}

/** ARMA forecast — 简单自回归模型 */
data class ArmaResult(
    val coefficients: List<Double>,
    val intercept: Double,
    val forecast: List<Double>,
    val residualsStd: Double,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true, "coefficients" to coefficients, "intercept" to intercept,
        "forecast" to forecast, "residuals_std" to residualsStd,
    )
}

object Arma {
    /**
     * 简单 AR(p) — OLS 拟合 X_t = c + sum phi_i * X_{t-i} + eps
     * @param p 阶数
     * @param nForecast 预测步数
     */
    fun run(series: List<Double>, p: Int = 2, nForecast: Int = 5): PaleoResult<ArmaResult> = PaleoResult.of("arma.run") {
        val n = series.size
        if (n <= p + 1) return@of ArmaResult(emptyList(), series.lastOrNull() ?: 0.0, List(nForecast) { series.lastOrNull() ?: 0.0 }, 0.0)
        // X = [1, X_{t-1}, X_{t-2}, ..., X_{t-p}], y = X_t
        val xRows = (p until n).map { t ->
            DoubleArray(p + 1) { j -> if (j == 0) 1.0 else series[t - j] }
        }
        val y = (p until n).map { series[it] }
        // OLS: beta = (X^T X)^-1 X^T y
        val xtx = Array(p + 1) { DoubleArray(p + 1) }
        for (i in 0..p) for (j in 0..p) {
            var s = 0.0
            for (k in xRows.indices) s += xRows[k][i] * xRows[k][j]
            xtx[i][j] = s
        }
        val xty = DoubleArray(p + 1) { j ->
            var s = 0.0
            for (k in xRows.indices) s += xRows[k][j] * y[k]
            s
        }
        val xtxInv = try { gaussJordanInverse(xtx) } catch (e: Throwable) { return@of ArmaResult(emptyList(), series.last(), List(nForecast) { series.last() }, 0.0) }
        val beta = DoubleArray(p + 1) { i ->
            var s = 0.0
            for (j in 0..p) s += xtxInv[i][j] * xty[j]
            s
        }
        // 残差
        val residuals = y.indices.map { i ->
            val pred = (0..p).sumOf { j -> beta[j] * xRows[i][j] }
            y[i] - pred
        }
        val resStd = sqrt(residuals.sumOf { it * it } / residuals.size)
        // 预测
        val forecast = mutableListOf<Double>()
        val last = series.toMutableList()
        repeat(nForecast) {
            val pred = beta[0] + (1..p).sumOf { i -> beta[i] * last[last.size - i] }
            forecast.add(pred)
            last.add(pred)
        }
        ArmaResult(beta.drop(1), beta[0], forecast, resStd)
    }
}

/** Spectral analysis — 简单 FFT-based 功率谱 */
data class SpectralResult(
    val frequencies: List<Double>,
    val power: List<Double>,
    val dominantFreq: Double,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true, "frequencies" to frequencies, "power" to power, "dominant_freq" to dominantFreq,
    )
}

object Spectral {
    fun run(series: List<Double>, sampleRate: Double = 1.0): PaleoResult<SpectralResult> = PaleoResult.of("spectral.run") {
        val n = series.size
        if (n < 4) return@of SpectralResult(emptyList(), emptyList(), 0.0)
        // 中心化
        val mean = series.average()
        val x = series.map { it - mean }.toDoubleArray()
        // 简单 FFT (Cooley-Tukey 递归, n 必须是 2 的幂; 否则用朴素 DFT)
        val paddedN = nextPow2(n)
        val padded = if (paddedN > n) x + DoubleArray(paddedN - n) else x
        val (re, im) = fft(padded)
        val n2 = paddedN / 2
        val power = DoubleArray(n2) { i -> re[i] * re[i] + im[i] * im[i] }
        val freqs = (0 until n2).map { i -> i.toDouble() * sampleRate / paddedN }
        val maxIdx = (0 until n2).maxBy { power[it] }
        SpectralResult(freqs, power.toList(), freqs[maxIdx])
    }

    private fun nextPow2(n: Int): Int {
        var p = 1
        while (p < n) p *= 2
        return p
    }

    private fun fft(x: DoubleArray): Pair<DoubleArray, DoubleArray> {
        val n = x.size
        if (n == 1) return doubleArrayOf(x[0]) to doubleArrayOf(0.0)
        if (n % 2 != 0) return dft(x)
        val even = DoubleArray(n / 2) { x[2 * it] }
        val odd = DoubleArray(n / 2) { x[2 * it + 1] }
        val (er, ei) = fft(even)
        val (or, oi) = fft(odd)
        val re = DoubleArray(n)
        val im = DoubleArray(n)
        for (k in 0 until n / 2) {
            val angle = -2.0 * Math.PI * k / n
            val tr = kotlin.math.cos(angle) * or[k] - kotlin.math.sin(angle) * oi[k]
            val ti = kotlin.math.sin(angle) * or[k] + kotlin.math.cos(angle) * oi[k]
            re[k] = er[k] + tr
            im[k] = ei[k] + ti
            re[k + n / 2] = er[k] - tr
            im[k + n / 2] = ei[k] - ti
        }
        return re to im
    }

    private fun dft(x: DoubleArray): Pair<DoubleArray, DoubleArray> {
        val n = x.size
        val re = DoubleArray(n)
        val im = DoubleArray(n)
        for (k in 0 until n) {
            for (t in 0 until n) {
                val angle = -2.0 * Math.PI * k * t / n
                re[k] += x[t] * kotlin.math.cos(angle)
                im[k] += x[t] * kotlin.math.sin(angle)
            }
        }
        return re to im
    }
}

/** Stratigraphic correlation — 算两条剖面的最优对齐 (DTW-like) */
data class CorrelationResult(
    val bestShift: Int,
    val bestCorrelation: Double,
    val correlations: List<Double>,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true, "best_shift" to bestShift, "best_correlation" to bestCorrelation, "correlations" to correlations,
    )
}

object StratCorrelation {
    fun run(sectionA: List<Double>, sectionB: List<Double>): PaleoResult<CorrelationResult> = PaleoResult.of("stratigraphic_correlation.run") {
        val n = sectionA.size; val m = sectionB.size
        if (n == 0 || m == 0) return@of CorrelationResult(0, 0.0, emptyList())
        val corrs = mutableListOf<Double>()
        var bestShift = 0
        var bestCorr = Double.NEGATIVE_INFINITY
        for (shift in -(m - 1)..(n - 1)) {
            // overlap
            val startA = maxOf(0, -shift)
            val endA = minOf(n, m - shift)
            val startB = maxOf(0, shift)
            val len = endA - startA
            if (len < 3) { corrs.add(0.0); continue }
            val a = sectionA.subList(startA, endA)
            val b = sectionB.subList(startB, startB + len)
            val ma = a.average(); val mb = b.average()
            var num = 0.0; var denA = 0.0; var denB = 0.0
            for (i in 0 until len) {
                val da = a[i] - ma; val db = b[i] - mb
                num += da * db; denA += da * da; denB += db * db
            }
            val corr = if (denA > 0 && denB > 0) num / sqrt(denA * denB) else 0.0
            corrs.add(corr)
            // tie 时: 1) 优先 corr 更大  2) 优先 |shift| 更小 (shift=0 最优)  3) 优先 shift < 0 (数据早于)
            val better = corr > bestCorr + 1e-12 ||
                (kotlin.math.abs(corr - bestCorr) < 1e-12 && kotlin.math.abs(shift) < kotlin.math.abs(bestShift)) ||
                (kotlin.math.abs(corr - bestCorr) < 1e-12 && kotlin.math.abs(shift) == kotlin.math.abs(bestShift) && shift < bestShift)
            if (better) { bestCorr = corr; bestShift = shift }
        }
        CorrelationResult(bestShift, bestCorr, corrs)
    }
}

/** Directional / circular mean (角度数据) */
data class CircularMeanResult(val meanDeg: Double, val r: Double, val kappa: Double) {
    fun toMap(): Map<String, Any?> = mapOf("ok" to true, "mean_deg" to meanDeg, "r" to r, "kappa" to kappa)
}

object CircularMean {
    fun run(anglesDeg: List<Double>): PaleoResult<CircularMeanResult> = PaleoResult.of("circular_mean.run") {
        if (anglesDeg.isEmpty()) return@of CircularMeanResult(0.0, 0.0, 0.0)
        var sx = 0.0; var sy = 0.0
        for (a in anglesDeg) {
            val rad = a * Math.PI / 180.0
            sx += kotlin.math.cos(rad); sy += kotlin.math.sin(rad)
        }
        val n = anglesDeg.size
        val mx = sx / n; val my = sy / n
        val r = sqrt(mx * mx + my * my)
        val meanRad = kotlin.math.atan2(my, mx)
        val meanDeg = meanRad * 180.0 / Math.PI
        // 近似 κ (Fisher 1993)
        val kappa = if (r < 0.53) 2 * r + r * r * r + 5 * r * r * r * r * r / 6
                    else if (r < 0.85) -0.4 + 1.39 * r + 0.43 / (1 - r)
                    else if (r < 0.99) 1 / (r * r * r - 4 * r * r + 3 * r)
                    else (n - 1) * (n * r * r - 1) / (n * (1 - r * r))
        CircularMeanResult(meanDeg, r, kappa)
    }
}

/** Null model — C-score (Stone & Roberts 1990) with permutation test */
data class NullModelResult(
    val observedCscore: Double,
    val meanSimulated: Double,
    val pValue: Double,
    val nPermutations: Int,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true, "observed_cscore" to observedCscore, "mean_simulated" to meanSimulated,
        "p_value" to pValue, "n_permutations" to nPermutations,
    )
}

object NullModelCscore {
    fun run(matrix: List<List<Int>>, nPermutations: Int = 999, seed: Long = 42L): PaleoResult<NullModelResult> = PaleoResult.of("null_model.run") {
        val observed = cscore(matrix)
        val rng = java.util.Random(seed)
        val flat = matrix.flatten().toMutableList()
        val nRows = matrix.size; val nCols = matrix[0].size
        var countAsExtreme = 0
        var sum = 0.0
        for (perm in 0 until nPermutations) {
            for (i in flat.size - 1 downTo 1) {
                val j = rng.nextInt(i + 1)
                val t = flat[i]; flat[i] = flat[j]; flat[j] = t
            }
            val mat = (0 until nRows).map { i -> flat.subList(i * nCols, (i + 1) * nCols) }
            val v = cscore(mat)
            sum += v
            if (v <= observed) countAsExtreme++
        }
        NullModelResult(observed, sum / nPermutations, (countAsExtreme + 1).toDouble() / (nPermutations + 1), nPermutations)
    }

    private fun cscore(matrix: List<List<Int>>): Double {
        val r = matrix.size; val c = matrix[0].size
        var rt = 0.0
        var pairs = 0
        for (i in 0 until r) for (j in i + 1 until r) {
            var ci = 0
            for (k in 0 until c) {
                if (matrix[i][k] == 1 && matrix[j][k] == 1) ci++
            }
            if (ci > 0 && ci < c) { rt += ci * (c - ci); pairs++ }
        }
        return if (pairs > 0) rt / pairs else 0.0
    }
}

/** Ripley K function (简化) */
data class RipleyKResult(val radii: List<Double>, val kValues: List<Double>, val lValues: List<Double>) {
    fun toMap(): Map<String, Any?> = mapOf("ok" to true, "radii" to radii, "k_values" to kValues, "l_values" to lValues)
}
object RipleyK {
    fun run(points: List<Pair<Double, Double>>, radii: List<Double>): PaleoResult<RipleyKResult> = PaleoResult.of("ripley_k.run") {
        val n = points.size
        if (n < 2) return@of RipleyKResult(radii, radii.map { 0.0 }, radii.map { 0.0 })
        val area = boundingBox(points)
        val lambda = n / area
        val kVals = DoubleArray(radii.size) { i ->
            val r = radii[i]
            var sum = 0.0
            for (i2 in 0 until n) for (j2 in i2 + 1 until n) {
                val dx = points[i2].first - points[j2].first
                val dy = points[i2].second - points[j2].second
                if (sqrt(dx * dx + dy * dy) <= r) sum += 2.0
            }
            sum / (n * lambda)
        }
        val lVals = kVals.map { sqrt(it / Math.PI) }
        RipleyKResult(radii, kVals.toList(), lVals)
    }
    private fun boundingBox(points: List<Pair<Double, Double>>): Double {
        if (points.isEmpty()) return 1.0
        val xs = points.map { it.first }; val ys = points.map { it.second }
        val w = (xs.max() - xs.min()).coerceAtLeast(1.0)
        val h = (ys.max() - ys.min()).coerceAtLeast(1.0)
        return w * h
    }
}

/** Rose diagram (circular histogram) */
data class RoseDiagramResult(val bins: List<List<Double>>, val counts: List<Int>) {
    fun toMap(): Map<String, Any?> = mapOf("ok" to true, "bins" to bins, "counts" to counts)
}
object RoseDiagram {
    fun run(anglesDeg: List<Double>, nBins: Int = 16): PaleoResult<RoseDiagramResult> = PaleoResult.of("rose_diagram.run") {
        val binSize = 360.0 / nBins
        val counts = IntArray(nBins)
        for (a in anglesDeg) {
            val bin = (((a % 360) + 360) % 360 / binSize).toInt().coerceIn(0, nBins - 1)
            counts[bin]++
        }
        val bins = (0 until nBins).map { listOf(it * binSize, (it + 1) * binSize) }
        RoseDiagramResult(bins, counts.toList())
    }
}

/** Eigenshape analysis (Lohmann 1983) — phi 函数 (累积弦长) + PCA */
data class EigenshapeResult(val openShapes: List<List<Double>>, val scores: List<List<Double>>, val explained: List<Double>) {
    fun toMap(): Map<String, Any?> = mapOf("ok" to true, "open_shapes" to openShapes, "scores" to scores, "explained" to explained)
}
object Eigenshape {
    fun run(outlines: List<List<Pair<Double, Double>>>, nComponents: Int = 2): PaleoResult<EigenshapeResult> = PaleoResult.of("eigenshape.run") {
        // phi: 累积弦长 + cos/sin 角度
        val n = outlines.size
        if (n == 0) return@of EigenshapeResult(emptyList(), emptyList(), emptyList())
        if (n == 1) {
            // 单 outline: 不做 PCA, 直接返回 (但仍要 resample + 累积转角 phi)
            val phi = phiFunction(outlines[0])
            val resampled = resample(phi, 100)
            return@of EigenshapeResult(listOf(resampled), listOf(listOf(0.0)), listOf(1.0))
        }
        val phis = outlines.map { outline -> phiFunction(outline) }
        // 标准化到相同长度 (重采样)
        val nPts = 100
        val resampled = phis.map { resample(it, nPts) }
        // PCA
        val pca = Pca.run(resampled.map { it.toList() }, nComponents = nComponents, standardize = true)
            .getOrElse { return@of EigenshapeResult(resampled.map { it.toList() }, emptyList(), emptyList()) }
        EigenshapeResult(resampled.map { it.toList() }, pca.scores, pca.explainedVarianceRatio)
    }
    /**
     * Eigenshape phi 函数 (Lohmann 1983)
     * 累积切线转角 (cumulative tangent turning angle):
     *   phi(0) = 0
     *   phi(i) = phi(i-1) + (theta_i - theta_{i-1})
     *   其中 theta_i = atan2(dy_i, dx_i) 是第 i 段的方向角
     * 优点: 旋转不变 (与起始点方向无关), 标准化后可直接做 PCA
     * 文献: Lohmann 1983 "Eigenshape analysis of microfossils"
     *
     * 闭 outline 支持: 如果第一点 ≈ 最后点 (距离 < 1% 对角线), 视为闭
     * 处理: 去掉最后一点避免重复
     */
    private fun phiFunction(outline: List<Pair<Double, Double>>): List<Double> {
        if (outline.size < 2) return emptyList()
        val pts = outline.toMutableList()
        // 起点移到左下
        val minX = pts.minOf { it.first }; val minY = pts.minOf { it.second }
        for (i in pts.indices) pts[i] = pts[i].first - minX to pts[i].second - minY
        // 检测闭 outline: 第一点 ≈ 最后点
        if (pts.size > 3) {
            val dx = pts[0].first - pts.last().first
            val dy = pts[0].second - pts.last().second
            val closeDist = sqrt(dx * dx + dy * dy)
            // 对角线长度作为 scale
            val maxX = pts.maxOf { it.first }; val maxY = pts.maxOf { it.second }
            val diag = sqrt(maxX * maxX + maxY * maxY)
            if (diag > 0 && closeDist / diag < 0.01) {
                pts.removeAt(pts.size - 1)
            }
        }
        if (pts.size < 2) return emptyList()
        // 算每个切线方向 theta_i
        val thetas = DoubleArray(pts.size - 1)
        for (i in 0 until pts.size - 1) {
            val dx = pts[i + 1].first - pts[i].first
            val dy = pts[i + 1].second - pts[i].second
            thetas[i] = kotlin.math.atan2(dy, dx)
        }
        // 累积转角 per Lohmann 1983: phi(0)=0; phi(i)=phi(i-1)+(theta[i]-theta[i-1])
        val phis = mutableListOf<Double>()
        for (i in thetas.indices) {
            if (i == 0) phis.add(0.0)
            else phis.add(phis[i - 1] + thetas[i] - thetas[i - 1])
        }
        return phis
    }
    private fun resample(arr: List<Double>, n: Int): List<Double> {
        if (arr.isEmpty()) return List(n) { 0.0 }
        val out = DoubleArray(n)
        for (i in 0 until n) {
            val pos = i.toDouble() / (n - 1) * (arr.size - 1)
            val lo = pos.toInt().coerceAtMost(arr.size - 1)
            val hi = (lo + 1).coerceAtMost(arr.size - 1)
            val frac = pos - lo
            out[i] = arr[lo] * (1 - frac) + arr[hi] * frac
        }
        return out.toList()
    }
}
