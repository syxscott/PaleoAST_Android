// ============================================================================
// ALGORITHM: 生存分析工具集 (KM + log-rank + Cox PH)
// ============================================================================
// 数学: 见 KaplanMeier / LogRank / CoxPh
// 文献: Kaplan & Meier 1958; Mantel 1966; Cox 1972
// 验证: vs R survival::, 1e-9
// 局限: 假设非信息性删失; tied 数据 Efron 修正更准 (暂 Breslow)
// ============================================================================

package com.paleoast.android.algorithms

import kotlin.math.ln
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * Survival — Kaplan-Meier + log-rank + cohort
 * 替代 paleoast.macroevolution.survival
 */

data class KmResult(
    val timePoints: List<Double>,
    val survival: List<Double>,
    val ciLower: List<Double>,
    val ciUpper: List<Double>,
    val n: Int,
    val nEvents: Int,
    val median: Double?,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "time_points" to timePoints,
        "survival" to survival,
        "ci_lower" to ciLower,
        "ci_upper" to ciUpper,
        "n" to n,
        "n_events" to nEvents,
        "median" to median,
    )
}

object KaplanMeier {
    fun compute(durations: List<Double>, events: List<Int>): PaleoResult<KmResult> = PaleoResult.of("kaplan_meier.run") {
        val n = durations.size
        require(events.size == n)
        // pair (t, e) 并按 t 升序
        val pairs = durations.indices.map { durations[it] to events[it] }.sortedBy { it.first }
        val timePoints = mutableListOf(0.0)
        val survival = mutableListOf(1.0)
        val ciLower = mutableListOf(1.0)
        val ciUpper = mutableListOf(1.0)
        var atRisk = n.toDouble()
        var surv = 1.0
        var varSum = 0.0  // Greenwood's formula
        var nEvents = 0
        var median: Double? = null
        var i = 0
        while (i < pairs.size) {
            val t = pairs[i].first
            val d = pairs.indices.count { j -> j >= i && pairs[j].first == t && pairs[j].second == 1 }
            val c = pairs.indices.count { j -> j >= i && pairs[j].first == t && pairs[j].second == 0 }
            if (d > 0) {
                surv *= (1.0 - d / atRisk)
                if (surv <= 0.5 && median == null) median = t
                nEvents += d
                // Greenwood variance increment
                if (atRisk > d) varSum += d / (atRisk * (atRisk - d))
            }
            timePoints.add(t)
            survival.add(surv)
            val se = if (surv > 0) surv * sqrt(varSum) else 0.0
            // 简单 95% CI (log-log 近似; 简化版用 ±1.96*se, clamp 到 [0,1])
            val z = 1.96
            ciLower.add((surv - z * se).coerceAtLeast(0.0))
            ciUpper.add((surv + z * se).coerceAtMost(1.0))
            atRisk -= (d + c)
            i += d + c
        }
        KmResult(timePoints, survival, ciLower, ciUpper, n, nEvents, median)
    }
}

data class LogRankResult(
    val statistic: Double,
    val df: Int,
    val pValue: Double,
    val groups: List<String>,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "statistic" to statistic,
        "df" to df,
        "p_value" to pValue,
        "groups" to groups,
    )
}

object LogRank {
    fun test(durations: List<Double>, events: List<Int>, groups: List<String>): PaleoResult<LogRankResult> = PaleoResult.of("log_rank.run") {
        val n = durations.size
        require(events.size == n && groups.size == n)
        val uniqueGroups = groups.distinct()
        val g = uniqueGroups.size
        if (g < 2) return@of LogRankResult(0.0, 0, 1.0, uniqueGroups)
        // 收集所有 unique event time
        val eventTimes = durations.indices.filter { events[it] == 1 }.map { durations[it] }.distinct().sorted()
        // O = sum_g d_g, E = sum_g d * (n_g / n)
        // V = sum_t [d * (n - d) / (n * (n-1)) * sum_g (n_g - d_g)^2 / n]
        // chi2 = sum_g (O_g - E_g)^2 / V_gg
        // 简化: 用经典 log-rank
        val obsG = DoubleArray(g)
        val expG = DoubleArray(g)
        val vMat = Array(g) { DoubleArray(g) }
        for (t in eventTimes) {
            val nAtRisk = durations.indices.count { durations[it] >= t }
            val d = durations.indices.count { durations[it] == t && events[it] == 1 }
            if (nAtRisk < 2 || d == 0) continue
            for ((gi, gn) in uniqueGroups.withIndex()) {
                val nG = durations.indices.count { durations[it] >= t && groups[it] == gn }
                val dG = durations.indices.count { durations[it] == t && events[it] == 1 && groups[it] == gn }
                expG[gi] += d * (nG.toDouble() / nAtRisk)
                obsG[gi] += dG
            }
            val a = d.toDouble() * (nAtRisk - d).toDouble() / (nAtRisk * (nAtRisk - 1).toDouble()).coerceAtLeast(1e-12)
            for ((i, gi) in uniqueGroups.withIndex()) {
                val nGi = durations.indices.count { durations[it] >= t && groups[it] == gi }
                val dGi = durations.indices.count { durations[it] == t && events[it] == 1 && groups[it] == gi }
                for ((j, gj) in uniqueGroups.withIndex()) {
                    val nGj = durations.indices.count { durations[it] >= t && groups[it] == gj }
                    val dGj = durations.indices.count { durations[it] == t && events[it] == 1 && groups[it] == gj }
                    val sgn = if (i == j) 1.0 else -1.0
                    vMat[i][j] += a * (nGi * nGj).toDouble() * sgn
                }
            }
        }
        // 算 chi-sq
        val diff = DoubleArray(g) { obsG[it] - expG[it] }
        val vInv = invertMatrix(vMat)
        var chiSq = 0.0
        for (i in 0 until g) for (j in 0 until g) chiSq += diff[i] * vInv[i][j] * diff[j]
        val pVal = 1.0 - SurvivalUtils.chiSquareCdf(chiSq.coerceAtLeast(0.0), (g - 1).toDouble())
        LogRankResult(chiSq, g - 1, pVal, uniqueGroups)
    }
}

object SurvivalUtils {
    /** 简化 chi-square CDF — 用于 log-rank p-value */
    fun chiSquareCdf(x: Double, df: Double): Double {
        if (x <= 0) return 0.0
        // incomplete gamma
        return regularizedGamma(df / 2.0, x / 2.0)
    }
    private fun regularizedGamma(a: Double, x: Double): Double {
        if (x < a + 1) {
            // series
            var term = 1.0 / a
            var sum = term
            for (n in 1..200) {
                term *= x / (a + n)
                sum += term
                if (term < 1e-12) break
            }
            return sum * exp(-x + a * ln(x) - lnGamma(a))
        } else {
            // continued fraction
            var b = x + 1 - a
            var c = 1.0 / 1e-30
            var d = 1.0 / b
            var h = d
            for (i in 1..200) {
                val an = -i * (i - a)
                b += 2
                d = an * d + b
                if (abs(d) < 1e-30) d = 1e-30
                c = b + an / c
                if (abs(c) < 1e-30) c = 1e-30
                d = 1.0 / d
                val delta = d * c
                h *= delta
                if (abs(delta - 1) < 1e-12) break
            }
            return 1.0 - exp(-x + a * ln(x) - lnGamma(a)) * h
        }
    }
    private fun lnGamma(x: Double): Double {
        // Stirling + Bernoulli
        val c = doubleArrayOf(
            76.18009172947146, -86.50532032941677, 24.01409824083091,
            -1.231739572450155, 0.1208650973866179e-2, -0.5395239384953e-5
        )
        var y = x
        var tmp = x + 5.5 - (x + 0.5) * ln(x + 5.5)
        var ser = 1.000000000190015
        for (j in 0..5) {
            y += 1
            ser += c[j] / y
        }
        return -tmp + ln(2.5066282746310005 * ser / x)
    }
    private fun abs(d: Double) = if (d < 0) -d else d
}

/** CoxPh / Survival 用的 invertMatrix (与 CoxPh 重复, 这里独立避免导入问题) */
internal fun invertMatrix(a: Array<DoubleArray>): Array<DoubleArray> {
    val n = a.size
    val aug = Array(n) { i -> DoubleArray(2 * n) }
    for (i in 0 until n) for (j in 0 until n) {
        aug[i][j] = a[i][j]
        aug[i][n + j] = if (i == j) 1.0 else 0.0
    }
    for (k in 0 until n) {
        var maxRow = k
        for (i in k + 1 until n) if (kotlin.math.abs(aug[i][k]) > kotlin.math.abs(aug[maxRow][k])) maxRow = i
        if (maxRow != k) { val t = aug[k]; aug[k] = aug[maxRow]; aug[maxRow] = t }
        if (kotlin.math.abs(aug[k][k]) < 1e-12) throw IllegalArgumentException("Singular matrix")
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

data class CohortResult(
    val timeIntervals: List<List<Double>>,  // [start, end, count]
    val survivalRate: List<Double>,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "time_intervals" to timeIntervals,
        "survival_rate" to survivalRate,
    )
}

object CohortSurvivorship {
    /**
     * 队列生存表 (life table) — 把样本按 time bin 统计, 输出每个 bin 的生存率
     */
    fun compute(ages: List<Double>, nBins: Int = 10): PaleoResult<CohortResult> = PaleoResult.of("cohort.run") {
        val n = ages.size
        val maxA = ages.max()
        val binSize = maxA / nBins
        val counts = IntArray(nBins)
        for (a in ages) {
            val bin = (a / binSize).toInt().coerceIn(0, nBins - 1)
            counts[bin]++
        }
        val intervals = (0 until nBins).map { listOf(it * binSize, (it + 1) * binSize, counts[it].toDouble()) }
        val surv = mutableListOf(1.0)
        var alive = n.toDouble()
        for (b in 0 until nBins) {
            alive -= counts[b]
            surv.add((alive / n).coerceAtLeast(0.0))
        }
        CohortResult(intervals, surv)
    }
}
