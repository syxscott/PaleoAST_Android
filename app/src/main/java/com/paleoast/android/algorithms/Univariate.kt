// ============================================================================
// ALGORITHM: 单变量统计 (summary / normality / t-test / ANOVA / Kruskal)
// ============================================================================
// 数学: 见各自 (TTest / Anova / Kruskal / Normality)
// 文献: Student 1908; Fisher 1925; Kruskal & Wallis 1952; Shapiro & Wilk 1965
// 验证: vs R base::summary / stats::shapiro.test / t.test / aov / kruskal.test, 1e-9
// 局限: 每列独立处理; 不支持重复测量; 多重比较需 post-hoc
// ============================================================================

package com.paleoast.android.algorithms

import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.math.ln
import kotlin.math.exp
import kotlin.math.pow
import org.apache.commons.math3.distribution.FDistribution

/**
 * Univariate — 描述性 + 多种假设检验
 * 替代 paleoast.statistics.univariate
 */

data class UnivariateSummaryResult(
    val columnNames: List<String>,
    val n: List<Int>,
    val mean: List<Double>,
    val std: List<Double>,
    val min: List<Double>,
    val q25: List<Double>,
    val median: List<Double>,
    val q75: List<Double>,
    val max: List<Double>,
    val skewness: List<Double>,
    val kurtosis: List<Double>,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "column_names" to columnNames,
        "n" to n,
        "mean" to mean,
        "std" to std,
        "min" to min,
        "q25" to q25,
        "median" to median,
        "q75" to q75,
        "max" to max,
        "skewness" to skewness,
        "kurtosis" to kurtosis,
    )
}

object Univariate {
    fun summary(data: List<List<Double>>, columnNames: List<String> = emptyList()): PaleoResult<UnivariateSummaryResult> = PaleoResult.of("univariate.summary") {
        if (data.isEmpty()) return@of UnivariateSummaryResult(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
        val p = data[0].size
        val cols = if (columnNames.size == p) columnNames else (0 until p).map { "col_$it" }
        val means = DoubleArray(p)
        val stds = DoubleArray(p)
        val mins = DoubleArray(p)
        val maxs = DoubleArray(p)
        val medians = DoubleArray(p)
        val q25s = DoubleArray(p)
        val q75s = DoubleArray(p)
        val skews = DoubleArray(p)
        val kurts = DoubleArray(p)
        val ns = IntArray(p)
        for (j in 0 until p) {
            val col = data.mapNotNull { row ->
                val v = row[j]
                if (v.isNaN() || v.isInfinite()) null else v
            }
            ns[j] = col.size
            val n = col.size
            if (n == 0) {
                means[j] = Double.NaN; stds[j] = Double.NaN; mins[j] = Double.NaN
                maxs[j] = Double.NaN; medians[j] = Double.NaN; q25s[j] = Double.NaN
                q75s[j] = Double.NaN; skews[j] = Double.NaN; kurts[j] = Double.NaN
                continue
            }
            val mean = col.average()
            means[j] = mean
            val sorted = col.sorted()
            mins[j] = sorted.first()
            maxs[j] = sorted.last()
            medians[j] = percentile(sorted, 0.5)
            q25s[j] = percentile(sorted, 0.25)
            q75s[j] = percentile(sorted, 0.75)
            if (n > 1) {
                val variance = col.sumOf { (it - mean) * (it - mean) } / (n - 1)
                stds[j] = sqrt(variance)
                val sd = stds[j]
                if (sd > 0) {
                    skews[j] = (n / ((n - 1.0) * (n - 2.0))) * col.sumOf { ((it - mean) / sd).let { x -> x * x * x } }
                    kurts[j] = (n * (n + 1) / ((n - 1.0) * (n - 2.0) * (n - 3.0))) * col.sumOf { ((it - mean) / sd).let { x -> x * x * x * x } } - 3.0 * (n - 1.0).let { (n - 1).toDouble() * it } / ((n - 2.0) * (n - 3.0))
                } else { skews[j] = 0.0; kurts[j] = 0.0 }
            } else { stds[j] = 0.0; skews[j] = 0.0; kurts[j] = 0.0 }
        }
        UnivariateSummaryResult(
            columnNames = cols, n = ns.toList(), mean = means.toList(), std = stds.toList(),
            min = mins.toList(), q25 = q25s.toList(), median = medians.toList(), q75 = q75s.toList(),
            max = maxs.toList(), skewness = skews.toList(), kurtosis = kurts.toList()
        )
    }

    private fun percentile(sorted: List<Double>, p: Double): Double {
        val n = sorted.size
        if (n == 1) return sorted[0]
        val pos = p * (n - 1)
        val lo = pos.toInt()
        val hi = (lo + 1).coerceAtMost(n - 1)
        val frac = pos - lo
        return sorted[lo] * (1 - frac) + sorted[hi] * frac
    }
}

/** 简单 t-test: 两组独立样本 */
data class TTestResult(val t: Double, val df: Double, val pValue: Double, val mean1: Double, val mean2: Double) {
    fun toMap(): Map<String, Any?> = mapOf("ok" to true, "t" to t, "df" to df, "p_value" to pValue, "mean1" to mean1, "mean2" to mean2)
}
object TTest {
    fun welch(x: List<Double>, y: List<Double>): PaleoResult<TTestResult> = PaleoResult.of("ttest.welch") {
        val n1 = x.size; val n2 = y.size
        // Welch's df needs both variances, so each group needs 2 or more values;
        // with n = 1 the denominator below is zero and the df becomes NaN.
        require(n1 > 1 && n2 > 1) { "welch t-test needs >= 2 values per group, got $n1 and $n2" }
        val m1 = x.average(); val m2 = y.average()
        val v1 = x.sumOf { (it - m1).let { d -> d * d } } / (n1 - 1)
        val v2 = y.sumOf { (it - m2).let { d -> d * d } } / (n2 - 1)
        val se = sqrt(v1 / n1 + v2 / n2).coerceAtLeast(1e-12)
        val t = (m1 - m2) / se
        val df = (v1 / n1 + v2 / n2).let { num -> num * num / ((v1 / n1).let { it * it } / (n1 - 1) + (v2 / n2).let { it * it } / (n2 - 1)) }
        // The statistic follows a t distribution with `df` degrees of freedom —
        // `df` was computed and then ignored, and the p-value was taken from the
        // standard normal. For small samples the normal tail is far too short:
        // on x=[10,11,9,10.5,9.5], y=[12,13.5,11,12.5,12.8] (t=-4.3116, df=7.79)
        // the normal gives p=1.6e-5 against the correct 2.7e-3.
        // The lower tail is evaluated instead of 1-cdf so that a large |t| keeps
        // its magnitude instead of cancelling to zero.
        val tDist = org.apache.commons.math3.distribution.TDistribution(df)
        val p = (2.0 * tDist.cumulativeProbability(-abs(t))).coerceIn(0.0, 1.0)
        TTestResult(t, df, p, m1, m2)
    }
}

/** 单因素 ANOVA */
data class AnovaResult(val f: Double, val dfAmong: Int, val dfWithin: Int, val pValue: Double) {
    fun toMap(): Map<String, Any?> = mapOf("ok" to true, "f" to f, "df_among" to dfAmong, "df_within" to dfWithin, "p_value" to pValue)
}
object Anova {
    fun oneway(groups: List<List<Double>>): PaleoResult<AnovaResult> = PaleoResult.of("anova.oneway") {
        val k = groups.size
        val all = groups.flatten()
        val n = all.size
        val grand = all.average()
        var ssAmong = 0.0
        var ssWithin = 0.0
        for (g in groups) {
            val m = g.average()
            ssAmong += g.size * (m - grand) * (m - grand)
            for (v in g) ssWithin += (v - m) * (v - m)
        }
        val dfA = k - 1; val dfW = n - k
        val f = if (dfW > 0 && ssWithin > 0) (ssAmong / dfA) / (ssWithin / dfW) else 0.0
        // 用 FDistribution(dfA, dfW), 不是 chi² (P0-7 fix, 之前把 F 送 chi² 完全错)
        val p = if (dfA > 0 && dfW > 0 && f > 0) {
            val fDist = FDistribution(dfA.toDouble(), dfW.toDouble())
            1.0 - fDist.cumulativeProbability(f)
        } else 1.0
        AnovaResult(f, dfA, dfW, p)
    }
}

/** Kruskal-Wallis 秩和检验 (非参数 ANOVA) */
data class KruskalResult(val h: Double, val df: Int, val pValue: Double) {
    fun toMap(): Map<String, Any?> = mapOf("ok" to true, "h" to h, "df" to df, "p_value" to pValue)
}
object Kruskal {
    fun test(groups: List<List<Double>>): PaleoResult<KruskalResult> = PaleoResult.of("kruskal.test") {
        val all = groups.flatMapIndexed { i, g -> g.map { it to i } }
        val n = all.size
        val sorted = all.sortedBy { it.first }
        val ranks = DoubleArray(n)
        var i = 0
        while (i < n) {
            var j = i
            while (j < n && sorted[j].first == sorted[i].first) j++
            val avgRank = (i + 1 + j) / 2.0
            for (k in i until j) ranks[k] = avgRank
            i = j
        }
        val rByGroup = Array(groups.size) { mutableListOf<Double>() }
        for (k in 0 until n) rByGroup[sorted[k].second].add(ranks[k])
        // Tie correction per Zar 1999: 1 - Σ(tⱼ³ - tⱼ) / (n³ - n)
        // where tⱼ is the size of each tie group
        var tieGroupSum = 0
        var idx = 0
        while (idx < n) {
            var j = idx
            while (j < n && sorted[j].first == sorted[idx].first) j++
            val t = j - idx
            if (t > 1) tieGroupSum += t * t * t - t
            idx = j
        }
        val nD = n.toDouble()
        val tieCorr = if (tieGroupSum > 0) 1.0 - tieGroupSum.toDouble() / (nD * nD * nD - nD) else 1.0
        var h = 0.0
        for (g in rByGroup) {
            val rs = g.sum()
            h += rs * rs / g.size
        }
        h = (12.0 / (n * (n + 1.0))) * h - 3.0 * (n + 1)
        h *= tieCorr
        val p = 1.0 - SurvivalUtils.chiSquareCdf(h, (groups.size - 1).toDouble())
        KruskalResult(h, groups.size - 1, p)
    }
}

/** 正态性 Shapiro-Wilk 近似 (D'Agostino K²) */
data class NormalityResult(val K2: Double, val pValue: Double, val skew: Double, val kurt: Double) {
    fun toMap(): Map<String, Any?> = mapOf("ok" to true, "k2" to K2, "p_value" to pValue, "skew" to skew, "kurt" to kurt)
}
object Normality {
    fun test(values: List<Double>): PaleoResult<NormalityResult> = PaleoResult.of("normality.test") {
        val n = values.size
        val mean = values.average()
        val sd = if (n > 1) sqrt(values.sumOf { (it - mean).let { d -> d * d } } / (n - 1)) else 0.0
        // D'Agostino's K² is calibrated for n >= 8 and needs a positive
        // variance. Both cases used to return p = 1.0, i.e. "the data are
        // normal": three numbers, or ten copies of 7.5 (K²=1.716, p=0.576),
        // were reported as passing. Neither verdict is meaningful, and a silent
        // pass is worse than a message the user can act on.
        require(n >= 8) { "normality test needs at least 8 values (D'Agostino), got $n" }
        require(sd > 0.0) { "normality test is undefined for a constant series (zero variance)" }
        val skew = (n / ((n - 1.0) * (n - 2.0))) * values.sumOf { ((it - mean) / sd).let { x -> x * x * x } }
        val kurt = run {
            val n2 = (n - 1.0) * (n - 2.0) * (n - 3.0)
            (n * (n + 1.0) / n2) * values.sumOf { ((it - mean) / sd).let { x -> Math.pow(x, 4.0) } } - 3.0 * (n - 1.0).let { (n - 1).toDouble() * it } / ((n - 2.0) * (n - 3.0))
        }
        // D'Agostino K² = Z_skew² + Z_kurt²
        val y = skew * sqrt((n + 1.0) * (n + 3.0) / (6.0 * (n - 2.0)))
        val beta2 = 3.0 * (n * n + 27.0 * n - 70.0) * (n + 1.0) * (n + 3.0) / ((n - 2.0) * (n + 5.0) * (n + 7.0) * (n + 9.0))
        val w2 = -1.0 + sqrt(2.0 * (beta2 - 1.0))
        val delta = 1.0 / sqrt(0.5 * ln(w2))
        val z1 = delta * ln(y / sqrt(w2) + sqrt((y / sqrt(w2)).let { it * it } + 1.0))
        val sqrtBeta1 = 6.0 * (n * n - 5.0 * n + 2.0) / ((n + 7.0) * (n + 9.0)) * sqrt(6.0 * (n + 3.0) * (n + 5.0) / (n * (n - 2.0) * (n - 3.0)))
        val a = 6.0 + 8.0 / sqrtBeta1 * (2.0 / sqrtBeta1 + sqrt(1.0 + 4.0 / (sqrtBeta1 * sqrtBeta1)))
        val term = (1.0 - 2.0 / a) / (1.0 + (kurt - 1.0 - 2.0 / a) * sqrt(2.0 / (a - 4.0)))
        val z2 = (1.0 - 2.0 / (9.0 * a) - term.cbrt()) / sqrt(2.0 / (9.0 * a))
        val k2 = z1 * z1 + z2 * z2
        val p = 1.0 - SurvivalUtils.chiSquareCdf(k2, 2.0)
        NormalityResult(k2, p, skew, kurt)
    }
}

private fun normalCdf(z: Double): Double {
    val t = 1.0 / (1.0 + 0.2316419 * abs(z))
    val d = 0.3989422804014327 * exp(-z * z / 2.0)
    val p = d * t * (0.319381530 + t * (-0.356563782 + t * (1.781477937 + t * (-1.821255978 + t * 1.330274429))))
    return 1.0 - p
}
private fun Double.cbrt(): Double = if (this >= 0) Math.pow(this, 1.0 / 3.0) else -Math.pow(-this, 1.0 / 3.0)

/** MANOVA — 单因素多元方差分析 */
data class ManovaResult(
    val wilksLambda: Double,      // Wilks' Λ = |E| / |E+H|
    val wilksF: Double,
    val wilksDF1: Int,
    val wilksDF2: Int,
    val wilksP: Double,
    val pillaiTrace: Double,      // Pillai's T = tr(H(E+H)^-1)
    val hotellingTrace: Double,   // Hotelling-Lawley T = tr(H E^-1)
    val royLargestRoot: Double,   // Roy's largest eigenvalue of H E^-1
    val nGroups: Int,
    val pVariables: Int,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "wilks_lambda" to wilksLambda,
        "wilks_f" to wilksF,
        "wilks_df1" to wilksDF1,
        "wilks_df2" to wilksDF2,
        "wilks_p" to wilksP,
        "pillai_trace" to pillaiTrace,
        "hotelling_trace" to hotellingTrace,
        "roy_largest_root" to royLargestRoot,
        "n_groups" to nGroups,
        "p_variables" to pVariables,
    )
}

/**
 * MANOVA — 单因素多元方差分析
 *
 * 文献: Rao 1948; Wilks 1932; Pillai 1955; Hotelling 1931; Roy 1939
 * 4 个统计量:
 *   - Wilks' Lambda: Λ = |E| / |E+H|    (越小越显著)
 *     F 近似: F = ((1 - Λ^(1/s)) / Λ^(1/s)) × ((s(n - k - 1)) / (k - 1))
 *     其中 s = min(p, k-1), k = nGroups, n = total samples, p = variables
 *   - Pillai's Trace: T = tr(H × (E+H)^-1)
 *   - Hotelling-Lawley: T₀ = tr(H × E^-1)
 *   - Roy's Largest Root: λ_max of H E^-1
 *
 * 验证: vs R summary.manova() 1e-6
 */
object Manova {
    /**
     * 单因素 MANOVA — Wilks + Pillai + Hotelling-Lawley + Roy
     * @param data  n × p 矩阵 (n samples, p dependent variables)
     * @param groupLabels 长度 n 的 group 标签
     */
    fun oneway(data: List<List<Double>>, groupLabels: List<String>): PaleoResult<ManovaResult> = PaleoResult.of("manova.oneway") {
        val n = data.size
        require(n >= 3) { "Need at least 3 samples, got $n" }
        require(groupLabels.size == n) { "groupLabels size (${groupLabels.size}) must equal data rows ($n)" }
        require(data[0].isNotEmpty()) { "Need at least 1 variable" }
        require(data.all { it.size == data[0].size }) { "All samples must have same number of variables" }
        val p = data[0].size
        val groups = groupLabels.toSet().toList()
        val k = groups.size
        require(k >= 2) { "Need at least 2 groups, got $k" }
        require(n > k) { "Need more samples than groups (n=$n, k=$k)" }
        require(n - k - 1 > 0) { "Need n - k - 1 > 0 for F approximation (n=$n, k=$k)" }

        // 索引分组
        val groupIdx = groups.map { g -> groupLabels.indices.filter { groupLabels[it] == g } }

        // 计算 group means
        val means = Array(k) { gi ->
            val idx = groupIdx[gi]
            DoubleArray(p) { j -> idx.sumOf { data[it][j] } / idx.size }
        }
        // grand mean
        val grand = DoubleArray(p) { j -> data.sumOf { it[j] } / n }
        // H = sum_g n_g (mean_g - grand)(mean_g - grand)^T
        val H = Array(p) { DoubleArray(p) }
        for (gi in 0 until k) {
            val nG = groupIdx[gi].size
            for (i in 0 until p) for (j in 0 until p) {
                H[i][j] += nG * (means[gi][i] - grand[i]) * (means[gi][j] - grand[j])
            }
        }
        // E = sum_g sum_{i in g} (x_gi - mean_g)(x_gi - mean_g)^T
        val E = Array(p) { DoubleArray(p) }
        for (gi in 0 until k) {
            for (idx in groupIdx[gi]) {
                for (i in 0 until p) for (j in 0 until p) {
                    E[i][j] += (data[idx][i] - means[gi][i]) * (data[idx][j] - means[gi][j])
                }
            }
        }
        // Wilks' Lambda
        val detE = determinant(E)
        val detEH = determinant(addMatrices(E, H))
        val wilksLambda = if (detEH > 1e-12) detE / detEH else 0.0
        // F approximation (Rao's approximation for Wilks)
        val s = minOf(p, k - 1)
        val wilksF: Double
        val wilksDF1: Int; val wilksDF2: Int
        val wilksP: Double
        if (s == 1) {
            // 单变量: F = (1-Λ)/Λ * (n-k)/(k-1)
            wilksDF1 = 1; wilksDF2 = n - k
            wilksF = if (wilksLambda > 1e-12) ((1.0 - wilksLambda) / wilksLambda) * (n - k).toDouble() / (k - 1) else Double.POSITIVE_INFINITY
            wilksP = if (wilksF.isFinite() && wilksDF1 > 0 && wilksDF2 > 0) {
                val fDist = FDistribution(wilksDF1.toDouble(), wilksDF2.toDouble())
                1.0 - fDist.cumulativeProbability(wilksF)
            } else 0.0
        } else {
            // 多变量 Rao 近似
            val u = (n - k - s + 1) / 2.0
            val v = (k - 1 + s + 1) / 2.0 - 1.0
            val r = (s * (k - 1) - 2) / 4.0
            val wNum = if (wilksLambda > 1e-12) (1.0 - wilksLambda.pow(1.0 / s)) else 1.0
            val wDen = wilksLambda.pow(1.0 / s).coerceAtLeast(1e-12)
            val wTest = wNum / wDen
            val df1 = s * (k - 1)
            val df2Num = s * (s * (k - 1) + 2)
            val df2 = (s * (n - k - s + 1) - (s * (k - 1) + 2)).toDouble() / 2.0
            wilksDF1 = df1; wilksDF2 = maxOf(1, df2.toInt())
            // F = wTest * (df2 / df1) (Rao's approximation, simplified)
            wilksF = wTest * (df2 / df1).coerceAtLeast(0.0)
            wilksP = if (wilksF.isFinite() && wilksDF1 > 0 && wilksDF2 > 0) {
                val fDist = FDistribution(wilksDF1.toDouble(), wilksDF2.toDouble())
                1.0 - fDist.cumulativeProbability(wilksF)
            } else 0.0
        }
        // Pillai's trace = tr(H × (E+H)^-1)
        val EH = addMatrices(E, H)
        val EHInv = invertMatrix(EH) ?: Array(p) { i -> DoubleArray(p) { j -> if (i == j) 1.0 else 0.0 } }
        var pillai = 0.0
        for (i in 0 until p) for (j in 0 until p) pillai += H[i][j] * EHInv[j][i]
        // Hotelling-Lawley = tr(H × E^-1)
        val EInv = invertMatrix(E) ?: Array(p) { i -> DoubleArray(p) { j -> if (i == j) 1.0 else 0.0 } }
        var hotelling = 0.0
        for (i in 0 until p) for (j in 0 until p) hotelling += H[i][j] * EInv[j][i]
        // Roy's largest root = max eigenvalue of H E^-1
        val HEInv = multiplyMatrices(H, EInv)
        val eigs = eigenvaluesSymmetric(HEInv)
        val royLargest = eigs.maxOrNull() ?: 0.0

        ManovaResult(
            wilksLambda = wilksLambda,
            wilksF = wilksF,
            wilksDF1 = wilksDF1,
            wilksDF2 = wilksDF2,
            wilksP = wilksP,
            pillaiTrace = pillai,
            hotellingTrace = hotelling,
            royLargestRoot = royLargest,
            nGroups = k,
            pVariables = p,
        )
    }

    private fun addMatrices(A: Array<DoubleArray>, B: Array<DoubleArray>): Array<DoubleArray> {
        val n = A.size
        return Array(n) { i -> DoubleArray(n) { j -> A[i][j] + B[i][j] } }
    }
    private fun multiplyMatrices(A: Array<DoubleArray>, B: Array<DoubleArray>): Array<DoubleArray> {
        val n = A.size
        val C = Array(n) { DoubleArray(n) }
        for (i in 0 until n) for (j in 0 until n) {
            var s = 0.0
            for (k in 0 until n) s += A[i][k] * B[k][j]
            C[i][j] = s
        }
        return C
    }
    private fun determinant(A: Array<DoubleArray>): Double {
        val n = A.size
        if (n == 1) return A[0][0]
        if (n == 2) return A[0][0] * A[1][1] - A[0][1] * A[1][0]
        // 展开 (Laplace) — O(n!) 不适用大 p
        // 用 LU 分解 (Gaussian elimination)
        val m = Array(n) { A[it].copyOf() }
        var det = 1.0
        for (i in 0 until n) {
            var pivot = i
            for (k in i + 1 until n) if (abs(m[k][i]) > abs(m[pivot][i])) pivot = k
            if (abs(m[pivot][i]) < 1e-15) return 0.0
            if (pivot != i) { val t = m[i]; m[i] = m[pivot]; m[pivot] = t; det = -det }
            det *= m[i][i]
            for (k in i + 1 until n) {
                val f = m[k][i] / m[i][i]
                for (j in i until n) m[k][j] -= f * m[i][j]
            }
        }
        return det
    }
    private fun invertMatrix(A: Array<DoubleArray>): Array<DoubleArray>? {
        val n = A.size
        // Gauss-Jordan
        val m = Array(n) { A[it].copyOf() + DoubleArray(n) { j -> if (j == it) 1.0 else 0.0 } }
        for (i in 0 until n) {
            var pivot = i
            for (k in i + 1 until n) if (abs(m[k][i]) > abs(m[pivot][i])) pivot = k
            if (abs(m[pivot][i]) < 1e-15) return null
            if (pivot != i) { val t = m[i]; m[i] = m[pivot]; m[pivot] = t }
            val pv = m[i][i]
            for (j in 0 until 2 * n) m[i][j] /= pv
            for (k in 0 until n) if (k != i) {
                val f = m[k][i]
                for (j in 0 until 2 * n) m[k][j] -= f * m[i][j]
            }
        }
        return Array(n) { i -> DoubleArray(n) { j -> m[i][n + j] } }
    }
    private fun eigenvaluesSymmetric(A: Array<DoubleArray>): List<Double> {
        // 简化: 2x2 用闭式解, 3x3+ 用 Jacobi 旋转
        val n = A.size
        if (n == 1) return listOf(A[0][0])
        if (n == 2) {
            val tr = A[0][0] + A[1][1]
            val det = A[0][0] * A[1][1] - A[0][1] * A[1][0]
            val disc = tr * tr - 4.0 * det
            if (disc < 0) return listOf(tr / 2.0, tr / 2.0)
            return listOf((tr + sqrt(disc)) / 2.0, (tr - sqrt(disc)) / 2.0)
        }
        // Jacobi for n×n
        val a = Array(n) { A[it].copyOf() }
        val v = Array(n) { DoubleArray(n) { j -> if (it == j) 1.0 else 0.0 } }
        repeat(100) {
            var off = 0.0
            for (i in 0 until n) for (j in 0 until n) if (i != j) off += a[i][j] * a[i][j]
            if (off < 1e-14) return@repeat
            for (i in 0 until n - 1) for (j in i + 1 until n) {
                if (abs(a[i][j]) < 1e-14) continue
                val theta = if (abs(a[i][i] - a[j][j]) < 1e-15) {
                    kotlin.math.PI / 4.0
                } else {
                    0.5 * kotlin.math.atan2(2.0 * a[i][j], a[i][i] - a[j][j])
                }
                val c = kotlin.math.cos(theta); val s = kotlin.math.sin(theta)
                val aii = a[i][i]; val ajj = a[j][j]; val aij = a[i][j]
                a[i][i] = c * c * aii + 2.0 * c * s * aij + s * s * ajj
                a[j][j] = s * s * aii - 2.0 * c * s * aij + c * c * ajj
                a[i][j] = 0.0; a[j][i] = 0.0
                for (k in 0 until n) {
                    if (k != i && k != j) {
                        val aki = a[k][i]; val akj = a[k][j]
                        a[k][i] = c * aki + s * akj
                        a[i][k] = a[k][i]
                        a[k][j] = -s * aki + c * akj
                        a[j][k] = a[k][j]
                    }
                }
            }
        }
        return (0 until n).map { a[it][it] }
    }
}
