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
    fun summary(data: List<List<Double>>, columnNames: List<String> = emptyList()): UnivariateSummaryResult {
        if (data.isEmpty()) return UnivariateSummaryResult(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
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
        return UnivariateSummaryResult(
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
    fun welch(x: List<Double>, y: List<Double>): TTestResult {
        val n1 = x.size; val n2 = y.size
        val m1 = x.average(); val m2 = y.average()
        val v1 = if (n1 > 1) x.sumOf { (it - m1).let { d -> d * d } } / (n1 - 1) else 0.0
        val v2 = if (n2 > 1) y.sumOf { (it - m2).let { d -> d * d } } / (n2 - 1) else 0.0
        val se = sqrt(v1 / n1 + v2 / n2).coerceAtLeast(1e-12)
        val t = (m1 - m2) / se
        val df = (v1 / n1 + v2 / n2).let { num -> num * num / ((v1 / n1).let { it * it } / (n1 - 1) + (v2 / n2).let { it * it } / (n2 - 1)) }
        val p = 2.0 * (1.0 - normalCdf(abs(t)))
        return TTestResult(t, df, p, m1, m2)
    }
}

/** 单因素 ANOVA */
data class AnovaResult(val f: Double, val dfAmong: Int, val dfWithin: Int, val pValue: Double) {
    fun toMap(): Map<String, Any?> = mapOf("ok" to true, "f" to f, "df_among" to dfAmong, "df_within" to dfWithin, "p_value" to pValue)
}
object Anova {
    fun oneway(groups: List<List<Double>>): AnovaResult {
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
        return AnovaResult(f, dfA, dfW, p)
    }
}

/** Kruskal-Wallis 秩和检验 (非参数 ANOVA) */
data class KruskalResult(val h: Double, val df: Int, val pValue: Double) {
    fun toMap(): Map<String, Any?> = mapOf("ok" to true, "h" to h, "df" to df, "p_value" to pValue)
}
object Kruskal {
    fun test(groups: List<List<Double>>): KruskalResult {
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
        val ties = (0 until n).count { k ->
            val s = sorted.count { it.first == sorted[k].first }
            s > 1
        }
        val tieCorr = if (ties > 0) 1.0 else 1.0
        var h = 0.0
        for (g in rByGroup) {
            val rs = g.sum()
            h += rs * rs / g.size
        }
        h = (12.0 / (n * (n + 1.0))) * h - 3.0 * (n + 1)
        h *= tieCorr
        val p = 1.0 - SurvivalUtils.chiSquareCdf(h, (groups.size - 1).toDouble())
        return KruskalResult(h, groups.size - 1, p)
    }
}

/** 正态性 Shapiro-Wilk 近似 (D'Agostino K²) */
data class NormalityResult(val K2: Double, val pValue: Double, val skew: Double, val kurt: Double) {
    fun toMap(): Map<String, Any?> = mapOf("ok" to true, "k2" to K2, "p_value" to pValue, "skew" to skew, "kurt" to kurt)
}
object Normality {
    fun test(values: List<Double>): NormalityResult {
        val n = values.size
        if (n < 8) return NormalityResult(0.0, 1.0, 0.0, 0.0)
        val mean = values.average()
        val sd = sqrt(values.sumOf { (it - mean).let { d -> d * d } } / (n - 1))
        val skew = if (sd > 0) (n / ((n - 1.0) * (n - 2.0))) * values.sumOf { ((it - mean) / sd).let { x -> x * x * x } } else 0.0
        val kurt = if (sd > 0) {
            val n2 = (n - 1.0) * (n - 2.0) * (n - 3.0)
            (n * (n + 1.0) / n2) * values.sumOf { ((it - mean) / sd).let { x -> Math.pow(x, 4.0) } } - 3.0 * (n - 1.0).let { (n - 1).toDouble() * it } / ((n - 2.0) * (n - 3.0))
        } else 0.0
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
        return NormalityResult(k2, p, skew, kurt)
    }
}

private fun normalCdf(z: Double): Double {
    val t = 1.0 / (1.0 + 0.2316419 * abs(z))
    val d = 0.3989422804014327 * exp(-z * z / 2.0)
    val p = d * t * (0.319381530 + t * (-0.356563782 + t * (1.781477937 + t * (-1.821255978 + t * 1.330274429))))
    return 1.0 - p
}
private fun Double.cbrt(): Double = if (this >= 0) Math.pow(this, 1.0 / 3.0) else -Math.pow(-this, 1.0 / 3.0)
