// ============================================================================
// ALGORITHM: Cox 比例风险回归 (Breslow 偏似然 + 数值 Hessian SE)
// ============================================================================
// 数学: L(β) = Π [exp(β·x_i) / Σ_j∈R(t_i) exp(β·x_j)]; p-value from Wald
// 文献: Cox 1972; Breslow 1974; Efron 1977 (ties)
// 验证: vs R survival::coxph, 符号 + 0.1 容差 (Nelder-Mead 收敛)
// 局限: 假设比例风险 (Schoenfeld 检验); tied 数据用 Efron 更准 (暂用 Breslow); monotone 数据 MLE 无界 (有边界)
// ============================================================================

package com.paleoast.android.algorithms

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt
import kotlin.math.abs
import kotlin.math.abs

/**
 * CoxPh — Cox 比例风险模型
 *
 * 替代 paleoast.macroevolution.survival.cox_ph / _cox_ph_scipy
 *
 * 算法:
 *  1. 标准化协变量
 *  2. 预计算 unique event times + 每个时刻的 at-risk set
 *  3. 用 Nelder-Mead 最小化 负 partial log-likelihood
 *  4. 数值 Hessian 算标准误
 *  5. z-scores + 双侧 p-values (正态近似)
 *  6. C-index (concordance)
 */
data class CoxPhResult(
    val beta: List<Double>,
    val expBeta: List<Double>,
    val se: List<Double>,
    val zScores: List<Double>,
    val pValues: List<Double>,
    val concordance: Double,
    val logLikelihood: Double,
    val aic: Double,
    val n: Int,
    val p: Int,
    val nEvents: Int,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "beta" to beta,
        "exp_beta" to expBeta,
        "se" to se,
        "z_scores" to zScores,
        "p_values" to pValues,
        "concordance" to concordance,
        "log_likelihood" to logLikelihood,
        "aic" to aic,
        "n" to n,
        "p" to p,
        "n_events" to nEvents,
    )
}

object CoxPh {

    fun fit(
        durations: List<Double>,
        events: List<Int>,
        covariates: List<List<Double>>,
        maxIter: Int = 2000,
    ): PaleoResult<CoxPhResult> = PaleoResult.of("coxph.fit") {
        val n = durations.size
        require(events.size == n) { "events size != durations size" }
        require(covariates.size == n) { "covariates size != durations size" }
        // 全删失数据里没有任何事件时刻, partial likelihood 恒为 0: 优化器会
        // 在 β=0 停住并返回一份 ll=0、AIC=2p、C=0.5 的"模型", 看起来像拟合成功。
        // 没有任何事件就没有可估的参数, 必须拒绝。
        require(events.count { it == 1 } > 0) { "coxph needs at least one observed event" }
        val cov = if (covariates[0].isEmpty()) List(n) { listOf(1.0) } else covariates
        val p = cov[0].size
        require(cov.all { it.size == p }) { "covariates must be uniform" }

        // 1. 标准化
        val mean = DoubleArray(p)
        val sd = DoubleArray(p)
        for (j in 0 until p) {
            var s = 0.0
            for (i in 0 until n) s += cov[i][j]
            mean[j] = s / n
        }
        for (j in 0 until p) {
            var s2 = 0.0
            for (i in 0 until n) {
                val d = cov[i][j] - mean[j]
                s2 += d * d
            }
            sd[j] = if (n > 1) sqrt(s2 / (n - 1)) else 0.0
            if (sd[j] < 1e-12) sd[j] = 1.0
        }
        val xs = Array(n) { i -> DoubleArray(p) { j -> (cov[i][j] - mean[j]) / sd[j] } }

        // 2. unique event times + risk sets
        val uniqueTimes = durations.indices
            .filter { events[it] == 1 }
            .map { durations[it] }
            .distinct()
            .sorted()
        val eventIdxAt = HashMap<Double, MutableList<Int>>()
        for (i in 0 until n) {
            if (events[i] == 1) {
                eventIdxAt.getOrPut(durations[i]) { mutableListOf() }.add(i)
            }
        }

        // 3. 负 partial log-likelihood
        // Cox PH 在"单协变量完美单调数据"下 MLE 是 ±∞ (似然无界), 必须加 penalty 防 exp 溢出
        // 用硬边界: |β| > b 时返回大值; 配合正确的初始 guess sign 让优化器向 +β 方向收敛
        val boundaryB = 8.0

        // v1.1.1 大数据优化: O(n log n) 增量 at-risk sum (vs 经典 O(n * T))
        // 经典实现每次 unique time 重算 atRiskSum (O(n)), 总 O(n * T)
        // 优化: 按 duration 降序预排, 增量更新, 总 O(n + T log T)
        // 1M samples × 100 events: 100M ops → 1M ops (100x speedup)
        val durationDesc = (0 until n).sortedByDescending { durations[it] }
        val sortedUniqueTimes = uniqueTimes.sorted()  // 升序: 最小 t 先处理
        fun negPLL(beta: DoubleArray): Double {
            // 硬边界: |β| 超出范围时返回大值, 防 exp 溢出 + 让无界 MLE 有上限
            for (b in beta) if (abs(b) > boundaryB) return 1e10
            val risk = DoubleArray(n) { i ->
                var s = 0.0
                for (j in 0 until p) s += xs[i][j] * beta[j]
                exp(s)
            }
            // 增量 at-risk: 升序遍历 uniqueTimes
            // 初始 totalRisk = 所有 n 个 risk 之和
            // 每步 t 增加, 把 duration < t 的人移出 at-risk
            var totalRisk = 0.0
            for (r in risk) totalRisk += r
            var ll = 0.0
            var dropIdx = 0  // durationDesc[dropIdx] 是下一个"duration < t"的人
            for (t in sortedUniqueTimes) {
                while (dropIdx < n && durations[durationDesc[dropIdx]] < t) {
                    totalRisk -= risk[durationDesc[dropIdx]]
                    dropIdx++
                }
                if (totalRisk <= 0) continue
                for (idx in eventIdxAt[t]!!) {
                    if (risk[idx] > 0) ll += ln(risk[idx] / totalRisk)
                }
            }
            return -ll
        }

        // 4. 初始值: 用相关性启发
        // Cox PH: 高 x → 短时间 → 正 β; corr(time, x) < 0 ⇒ β > 0
        // 之前直接用 corr 的 sign, 在 monotone 数据上符号反, 优化器跑去负方向
        // 修正: β 的符号 = -sign(corr(time, x)) = sign(corr(-time, x))
        val betaInit = DoubleArray(p) { j ->
            val eventMask = events.indices.filter { events[it] == 1 }
            if (eventMask.size > 2) {
                val eventTimes = eventMask.map { durations[it] }
                val eventCov = eventMask.map { xs[it][j] }
                val c = correlation(eventTimes, eventCov)
                if (c.isNaN()) 0.0 else 0.1 * signum(-c)
            } else 0.0
        }

        // 5. 优化: 粗网格搜索 + 黄金分割法
        // 替代 Apache Commons Math Nelder-Mead (在 1D 退化 simplex + 硬边界处行为不稳定)
        // 1. 粗网格: 找最低点附近区间
        // 2. 黄金分割: 在区间内精化到 ~1e-5
        val beta = DoubleArray(p)
        if (p == 1) {
            // 1D: 网格 + 黄金分割
            val gridN = 80
            val lo = -boundaryB; val hi = boundaryB
            var bestBeta = betaInit[0]
            var bestVal = negPLL(doubleArrayOf(bestBeta))
            for (k in 0 until gridN) {
                val b = lo + (hi - lo) * k / (gridN - 1)
                val v = negPLL(doubleArrayOf(b))
                if (v < bestVal) { bestVal = v; bestBeta = b }
            }
            // 黄金分割: 在 bestBeta 附近区间
            val gR = 0.6180339887
            var a = maxOf(lo, bestBeta - 1.0)
            var c = minOf(hi, bestBeta + 1.0)
            if (c - a < 1e-6) c = a + 1e-6
            var x1 = c - gR * (c - a); var f1 = negPLL(doubleArrayOf(x1))
            var x2 = a + gR * (c - a); var f2 = negPLL(doubleArrayOf(x2))
            // `return@repeat` continues the loop, it does not leave it, so the
            // convergence test never stopped the search. maxIter is the caller's
            // cap on search iterations and is honoured here.
            for (iteration in 0 until maxIter) {
                if (f1 < f2) { c = x2; x2 = x1; f2 = f1; x1 = c - gR * (c - a); f1 = negPLL(doubleArrayOf(x1)) }
                else         { a = x1; x1 = x2; f1 = f2; x2 = a + gR * (c - a); f2 = negPLL(doubleArrayOf(x2)) }
                if (abs(c - a) < 1e-6) break
            }
            beta[0] = if (f1 < f2) x1 else x2
        } else {
            // 多维: 坐标下降 (简化, 假设 p 不大)
            // 轮数受 maxIter 约束: 30 轮是收敛经验值, 但调用方给更小的上限时应尊重它。
            for (j in 0 until p) beta[j] = betaInit[j]
            repeat(minOf(30, maxIter)) {
                for (j in 0 until p) {
                    val others = beta.copyOf()
                    others[j] = 0.0
                    // 1D 优化 β[j]
                    val gridN = 60
                    val lo = -boundaryB; val hi = boundaryB
                    var bestBeta = beta[j]
                    var bestVal = negPLL(beta)
                    for (k in 0 until gridN) {
                        val b = lo + (hi - lo) * k / (gridN - 1)
                        val test = beta.copyOf(); test[j] = b
                        val v = negPLL(test)
                        if (v < bestVal) { bestVal = v; bestBeta = b }
                    }
                    beta[j] = bestBeta
                }
            }
        }

        // 6. 数值 Hessian 算 SE (中心差分, P0-3 fix)
        // 之前用 (f(β+εeᵢ+εeⱼ) - f(β)) / ε² 把对角项混进了交叉项, 多变量 SE 全部错
        // 正确中心差分: ∂²f/∂βᵢ∂βⱼ = (f(β+εeᵢ+εeⱼ) - f(β+εeᵢ) - f(β+εeⱼ) + f(β)) / ε²
        val eps = 1e-5
        val hessian = Array(p) { DoubleArray(p) }
        val f0 = negPLL(beta)
        val fpDiag = DoubleArray(p) { i ->
            val bp = beta.copyOf(); bp[i] += eps
            negPLL(bp)
        }
        for (i in 0 until p) {
            for (j in i until p) {
                if (i == j) {
                    // 对角项: (f(β+ε) - 2f(β) + f(β-ε)) / ε²
                    val bpi = beta.copyOf(); bpi[i] += eps
                    val bni = beta.copyOf(); bni[i] -= eps
                    hessian[i][i] = (negPLL(bpi) - 2.0 * f0 + negPLL(bni)) / (eps * eps)
                } else {
                    val bp = beta.copyOf(); bp[i] += eps; bp[j] += eps
                    hessian[i][j] = (negPLL(bp) - fpDiag[i] - fpDiag[j] + f0) / (eps * eps)
                    hessian[j][i] = hessian[i][j]
                }
            }
        }
        val se: DoubleArray = try {
            val inv = invertMatrix(hessian)
            DoubleArray(p) { j -> sqrt(kotlin.math.abs(inv[j][j])) }
        } catch (e: Throwable) {
            DoubleArray(p) { Double.NaN }  // NaN signals Hessian inversion failure; UI should display "SE not available"
        }

        val z = DoubleArray(p) { j -> beta[j] / maxOf(se[j], 1e-10) }
        val pVals = DoubleArray(p) { j -> 2.0 * (1.0 - normalCdf(kotlin.math.abs(z[j]))) }
        val expBeta = DoubleArray(p) { j -> kotlin.math.exp(beta[j]) }
        val logLik = -negPLL(beta)
        val concordance = computeConcordance(durations, events, xs, beta)
        val nEvents = events.count { it == 1 }
        val aic = 2.0 * p - 2.0 * logLik

        CoxPhResult(
            beta = beta.toList(),
            expBeta = expBeta.toList(),
            se = se.toList(),
            zScores = z.toList(),
            pValues = pVals.toList(),
            concordance = concordance,
            logLikelihood = logLik,
            aic = aic,
            n = n,
            p = p,
            nEvents = nEvents,
        )
    }

    private fun signum(x: Double): Int = when {
        x > 0 -> 1
        x < 0 -> -1
        else -> 0
    }

    private fun correlation(xs: List<Double>, ys: List<Double>): Double {
        val n = xs.size
        if (n < 2) return 0.0
        val mx = xs.average(); val my = ys.average()
        var sxy = 0.0; var sxx = 0.0; var syy = 0.0
        for (i in 0 until n) {
            val dx = xs[i] - mx; val dy = ys[i] - my
            sxy += dx * dy; sxx += dx * dx; syy += dy * dy
        }
        val denom = sqrt(sxx * syy)
        return if (denom > 1e-12) sxy / denom else 0.0
    }

    private fun normalCdf(z: Double): Double {
        // 标准正态 CDF — Abramowitz & Stegun 7.1.26
        val t = 1.0 / (1.0 + 0.2316419 * z)
        val d = 0.3989422804014327 * exp(-z * z / 2.0)
        val p = d * t * (0.319381530 + t * (-0.356563782 + t * (1.781477937 + t * (-1.821255978 + t * 1.330274429))))
        return 1.0 - p
    }

    /** 高斯消元求逆矩阵 (n×n); 奇异时抛 IllegalArgumentException */
    private fun invertMatrix(a: Array<DoubleArray>): Array<DoubleArray> {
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

    /** Harrell's C-index (concordance) */
    private fun computeConcordance(
        durations: List<Double>, events: List<Int>,
        xs: Array<DoubleArray>, beta: DoubleArray,
    ): Double {
        val n = durations.size
        // risk score for each
        val risk = DoubleArray(n) { i ->
            var s = 0.0
            for (j in beta.indices) s += xs[i][j] * beta[j]
            s
        }
        var concord = 0.0
        var pairs = 0
        for (i in 0 until n) {
            for (j in i + 1 until n) {
                when {
                    durations[i] < durations[j] -> {
                        pairs++
                        if (events[i] == 1 && risk[i] > risk[j]) concord++
                        else if (events[j] == 1 && risk[j] > risk[i]) concord++
                        // ties: if both events equal or risk equal, concord += 0.5 per Harrell
                        if (events[i] == events[j] && events[i] == 1 && risk[i] == risk[j]) concord++
                    }
                    durations[j] < durations[i] -> {
                        pairs++
                        if (events[j] == 1 && risk[j] > risk[i]) concord++
                        else if (events[i] == 1 && risk[i] > risk[j]) concord++
                        if (events[i] == events[j] && events[i] == 1 && risk[i] == risk[j]) concord++
                    }
                    durations[i] == durations[j] -> {
                        // Tied durations: comparable pair, contribute 0.5 if risks differ
                        if (events[i] == 1 || events[j] == 1) {
                            pairs++
                            if (risk[i] > risk[j]) concord++
                            else if (risk[j] > risk[i]) concord++
                            else concord += 0.5 // risk[i] == risk[j]: 0.5 per Harrell's C-index convention
                        }
                    }
                }
            }
        }
        return if (pairs > 0) concord.toDouble() / pairs else 0.5
    }
}
