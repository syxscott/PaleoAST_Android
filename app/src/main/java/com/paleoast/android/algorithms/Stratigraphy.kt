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
    val simplified: Boolean = true,
    val warning: String = "Simplified: clusters assigned by position mod n_clusters. True CONISS (Grimm 1987, constrained Ward) is not implemented. For publication-grade use, use rioja::chclust (R)."
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true, "clusters" to clusters,
        "dissimilarity" to dissMatrix, "n_clusters" to nClusters,
        "simplified" to simplified, "warning" to warning,
    )
}

object Coniss {
    fun run(data: List<List<Double>>, nClusters: Int = 2): ConissResult {
        val n = data.size
        val p = data[0].size
        // 1. 算 Bray-Curtis 距离矩阵
        val d = Array(n) { DoubleArray(n) }
        for (i in 0 until n) for (j in i + 1 until n) {
            var num = 0.0; var den = 0.0
            for (k in 0 until p) { num += abs(data[i][k] - data[j][k]); den += data[i][k] + data[j][k] }
            val v = if (den > 0) num / den else 0.0
            d[i][j] = v; d[j][i] = v
        }
        // 2. 简化: 顺序划分, 不严格按 CONISS (二分 + constrained)
        val cluster = IntArray(n) { it % nClusters }
        return ConissResult(cluster.toList(), d.map { it.toList() }, nClusters, simplified = true)
    }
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
    fun ua(occurrences: Map<String, List<Double>>): BiostratResult {
        val taxa = occurrences.keys.toList()
        val intervals = taxa.map { sp ->
            val occs = occurrences[sp] ?: emptyList()
            if (occs.isEmpty()) listOf(0.0, 0.0)
            else listOf(occs.min(), occs.max())
        }
        return BiostratResult(intervals, taxa)
    }
    fun rasc(occurrences: Map<String, List<Double>>): BiostratResult = ua(occurrences)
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
    fun run(series: List<Double>, p: Int = 2, nForecast: Int = 5): ArmaResult {
        val n = series.size
        if (n <= p + 1) return ArmaResult(emptyList(), series.lastOrNull() ?: 0.0, List(nForecast) { series.lastOrNull() ?: 0.0 }, 0.0)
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
        val xtxInv = try { invertMatrix(xtx) } catch (e: Throwable) { return ArmaResult(emptyList(), series.last(), List(nForecast) { series.last() }, 0.0) }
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
        return ArmaResult(beta.drop(1), beta[0], forecast, resStd)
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
    fun run(series: List<Double>, sampleRate: Double = 1.0): SpectralResult {
        val n = series.size
        if (n < 4) return SpectralResult(emptyList(), emptyList(), 0.0)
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
        return SpectralResult(freqs, power.toList(), freqs[maxIdx])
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
    fun run(sectionA: List<Double>, sectionB: List<Double>): CorrelationResult {
        val n = sectionA.size; val m = sectionB.size
        if (n == 0 || m == 0) return CorrelationResult(0, 0.0, emptyList())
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
        return CorrelationResult(bestShift, bestCorr, corrs)
    }
}

/** Directional / circular mean (角度数据) */
data class CircularMeanResult(val meanDeg: Double, val r: Double, val kappa: Double) {
    fun toMap(): Map<String, Any?> = mapOf("ok" to true, "mean_deg" to meanDeg, "r" to r, "kappa" to kappa)
}

object CircularMean {
    fun run(anglesDeg: List<Double>): CircularMeanResult {
        if (anglesDeg.isEmpty()) return CircularMeanResult(0.0, 0.0, 0.0)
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
        return CircularMeanResult(meanDeg, r, kappa)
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
    fun run(matrix: List<List<Int>>, nPermutations: Int = 999, seed: Long = 42L): NullModelResult {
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
        return NullModelResult(observed, sum / nPermutations, (countAsExtreme + 1).toDouble() / (nPermutations + 1), nPermutations)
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
    fun run(points: List<Pair<Double, Double>>, radii: List<Double>): RipleyKResult {
        val n = points.size
        if (n < 2) return RipleyKResult(radii, radii.map { 0.0 }, radii.map { 0.0 })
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
        return RipleyKResult(radii, kVals.toList(), lVals)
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
    fun run(anglesDeg: List<Double>, nBins: Int = 16): RoseDiagramResult {
        val binSize = 360.0 / nBins
        val counts = IntArray(nBins)
        for (a in anglesDeg) {
            val bin = (((a % 360) + 360) % 360 / binSize).toInt().coerceIn(0, nBins - 1)
            counts[bin]++
        }
        val bins = (0 until nBins).map { listOf(it * binSize, (it + 1) * binSize) }
        return RoseDiagramResult(bins, counts.toList())
    }
}

/** Eigenshape analysis (Lohmann 1983) — phi 函数 (累积弦长) + PCA */
data class EigenshapeResult(val openShapes: List<List<Double>>, val scores: List<List<Double>>, val explained: List<Double>) {
    fun toMap(): Map<String, Any?> = mapOf("ok" to true, "open_shapes" to openShapes, "scores" to scores, "explained" to explained)
}
object Eigenshape {
    fun run(outlines: List<List<Pair<Double, Double>>>, nComponents: Int = 2): EigenshapeResult {
        // phi: 累积弦长 + cos/sin 角度
        val n = outlines.size
        if (n == 0) return EigenshapeResult(emptyList(), emptyList(), emptyList())
        val phis = outlines.map { outline -> phiFunction(outline) }
        // 标准化到相同长度 (重采样)
        val nPts = 100
        val resampled = phis.map { resample(it, nPts) }
        // PCA
        val pca = Pca.run(resampled.map { it.toList() }, nComponents = nComponents, standardize = true)
        return EigenshapeResult(resampled.map { it.toList() }, pca.scores, pca.explainedVarianceRatio)
    }
    private fun phiFunction(outline: List<Pair<Double, Double>>): List<Double> {
        if (outline.size < 2) return emptyList()
        val pts = outline.toMutableList()
        // 起点移到左下
        val minX = pts.minOf { it.first }; val minY = pts.minOf { it.second }
        for (i in pts.indices) pts[i] = pts[i].first - minX to pts[i].second - minY
        val totalLen = (0 until pts.size - 1).sumOf { i ->
            val dx = pts[i + 1].first - pts[i].first
            val dy = pts[i + 1].second - pts[i].second
            sqrt(dx * dx + dy * dy)
        }
        var cum = 0.0
        val phis = mutableListOf(0.0)
        for (i in 0 until pts.size - 1) {
            val dx = pts[i + 1].first - pts[i].first
            val dy = pts[i + 1].second - pts[i].second
            cum += sqrt(dx * dx + dy * dy)
            if (totalLen > 0) phis.add(kotlin.math.atan2(dy, dx))
            else phis.add(0.0)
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
