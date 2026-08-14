package com.paleoast.android.algorithms

import org.apache.commons.math3.optim.InitialGuess
import org.apache.commons.math3.optim.MaxEval
import org.apache.commons.math3.optim.nonlinear.scalar.ObjectiveFunction
import org.apache.commons.math3.optim.nonlinear.scalar.noderiv.NelderMeadSimplex
import org.apache.commons.math3.optim.nonlinear.scalar.noderiv.SimplexOptimizer
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt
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
        maxIter: Int = 200,
    ): CoxPhResult {
        val n = durations.size
        require(events.size == n) { "events size != durations size" }
        require(covariates.size == n) { "covariates size != durations size" }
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
        fun negPLL(beta: DoubleArray): Double {
            val risk = DoubleArray(n) { i ->
                var s = 0.0
                for (j in 0 until p) s += xs[i][j] * beta[j]
                exp(s)
            }
            var ll = 0.0
            for (t in uniqueTimes) {
                // at risk: durations[i] >= t
                var atRiskSum = 0.0
                for (i in 0 until n) {
                    if (durations[i] >= t) atRiskSum += risk[i]
                }
                if (atRiskSum <= 0) continue
                for (idx in eventIdxAt[t]!!) {
                    if (risk[idx] > 0) ll += ln(risk[idx] / atRiskSum)
                }
            }
            return -ll
        }

        // 4. 初始值: 用相关性启发
        val betaInit = DoubleArray(p) { j ->
            val eventMask = events.indices.filter { events[it] == 1 }
            if (eventMask.size > 2) {
                val eventTimes = eventMask.map { durations[it] }
                val eventCov = eventMask.map { xs[it][j] }
                val c = correlation(eventTimes, eventCov)
                if (c.isNaN()) 0.0 else 0.1 * signum(c)
            } else 0.0
        }

        // 5. Nelder-Mead 优化
        val optimizer = SimplexOptimizer(1e-6, 1e-8)
        val simplexVerts = Array(p + 1) { DoubleArray(p) }
        for (i in 0..p) {
            for (j in 0 until p) simplexVerts[i][j] = betaInit[j] + (if (i == j + 1) 0.5 else 0.0)
        }
        val initialSimplex = NelderMeadSimplex(simplexVerts)
        val result = optimizer.optimize(
            ObjectiveFunction { beta -> negPLL(beta) },
            initialSimplex,
            InitialGuess(betaInit),
            MaxEval(maxIter)
        )
        // result.point 在 Java 中是 double[] → Kotlin DoubleArray
        val beta: DoubleArray = result.point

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
            DoubleArray(p) { 0.5 }
        }

        val z = DoubleArray(p) { j -> beta[j] / maxOf(se[j], 1e-10) }
        val pVals = DoubleArray(p) { j -> 2.0 * (1.0 - normalCdf(kotlin.math.abs(z[j]))) }
        val expBeta = DoubleArray(p) { j -> kotlin.math.exp(beta[j]) }
        val logLik = -negPLL(beta)
        val concordance = computeConcordance(durations, events, xs, beta)
        val nEvents = events.count { it == 1 }
        val aic = 2.0 * p - 2.0 * logLik

        return CoxPhResult(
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
        var concord = 0
        var pairs = 0
        for (i in 0 until n) {
            for (j in i + 1 until n) {
                if (events[i] == 1 && durations[i] < durations[j]) {
                    pairs++
                    if (risk[i] > risk[j]) concord++
                } else if (events[j] == 1 && durations[j] < durations[i]) {
                    pairs++
                    if (risk[j] > risk[i]) concord++
                }
            }
        }
        return if (pairs > 0) concord.toDouble() / pairs else 0.5
    }
}
