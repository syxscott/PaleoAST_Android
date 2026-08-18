// ============================================================================
// ALGORITHM: 多样性指数 (Shannon H' + Gini-Simpson 1-D + Evenness)
// ============================================================================
// 数学: H' = -Σ p_i ln p_i; D = Σ p_i²; 1-D = Gini-Simpson; J' = H'/ln S
// 文献: Shannon 1948; Simpson 1949; Pielou 1966
// 验证: vs R vegan::diversity, 1e-9 (R-baseline 已对拍)
// 局限: 假设随机取样; Shannon 偏向丰富物种; Simpson 偏向优势物种
// ============================================================================

package com.paleoast.android.algorithms

import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Diversity — Phase 1 alpha diversity indices
 *
 * 替代 paleoast.ecology.diversity.compute_diversity_indices (Python/numpy)
 *
 * 公式与原 Python 版完全一致 (1e-9 容差):
 *  - S_obs: 观察到的物种数
 *  - Shannon: H' = -Σ p_i ln(p_i)
 *  - Simpson: 1 - D = 1 - Σ p_i²
 *  - Pielou: J = H' / ln(S)
 *  - Margalef: (S-1) / ln(N)
 *  - Fisher's α: Newton-Raphson 求解 S = α ln(1 + N/α)
 *  - Chao1: S_obs + f1²/(2 f2) (fallback: S_obs + f1(f1-1)/2, else S_obs)
 *
 * 输入: List<Double> — 单个 sample 的物种丰度 (counts); 0 和负值被忽略
 * 输出: DiversityResult — 包含所有指数 + 元数据
 */
data class DiversityResult(
    val sampleName: String,
    val taxaCount: Int,
    val individuals: Int,
    val shannon: Double,
    val simpson: Double,
    val pielou: Double?,
    val margalef: Double?,
    val fisherAlpha: Double?,
    val chao1: Double,
    val chao1Formula: String,
) {
    /** 兼容 Python _to_dict 的扁平 dict 输出 (供 UI/PaleoPython bridge 复用) */
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "sample_name" to sampleName,
        "taxa_count" to taxaCount,
        "individuals" to individuals,
        "shannon" to shannon,
        "simpson" to simpson,
        "pielou" to pielou,
        "margalef" to margalef,
        "fisher_alpha" to fisherAlpha,
        "chao1" to chao1,
        "chao1_formula" to chao1Formula,
    )
}

object Diversity {

    /**
     * 计算单个 sample 的所有 alpha diversity 指数
     *
     * @param abundances 物种丰度向量; 0 和负值被自动过滤
     * @param sampleName sample 标识 (用于输出)
     * @throws IllegalArgumentException 输入全是 0/负数
     */
    fun compute(abundances: List<Double>, sampleName: String = "Sample"): PaleoResult<DiversityResult> = PaleoResult.of("diversity.compute") {
        // 过滤非正值 (与原 Python 版 abundances[abundances > 0] 等价)
        val pos = abundances.filter { it > 0.0 }
        require(pos.isNotEmpty()) { "No positive abundances found in sample" }

        val n = pos.size
        val sum = pos.sum()
        require(sum <= Int.MAX_VALUE) { "Total abundance ${sum.toLong()} exceeds Int range" }
        val N = sum.toInt().coerceAtLeast(1)  // total individuals

        // 比例 p_i = n_i / N
        val p = pos.map { it / N }
        // 频次计数 (按整数值分组, 用于 Chao1)
        val freqCounts = pos.groupingBy { it.toInt() }.eachCount()

        // Shannon: H' = -Σ p_i ln(p_i)
        val shannon = -p.sumOf { pi -> if (pi > 0) pi * ln(pi) else 0.0 }

        // Simpson (1 - D): 1 - Σ p_i²
        val simpson = 1.0 - p.sumOf { it * it }

        // Pielou's J = H' / ln(S), 仅在 S > 1 时有意义
        val pielou = if (n > 1) shannon / ln(n.toDouble()) else null

        // Margalef: (S-1) / ln(N), 仅在 S >= 2 且 N > 1 时计算
        val margalef = if (N > 1 && n >= 2) (n - 1) / ln(N.toDouble()) else null

        // Fisher's alpha: Newton-Raphson 求解 S = α ln(1 + N/α)
        val fisherAlpha = fisherAlpha(n, N)

        // Chao1: 优先 f2>0, 否则 f1>0, 否则 S_obs
        val f1 = freqCounts[1] ?: 0
        val f2 = freqCounts[2] ?: 0
        val (chao1, chao1Formula) = when {
            f2 > 0 -> {
                val v = n + (f1.toDouble() * f1) / (2.0 * f2)
                v to "S_obs + f1²/(2·f2)"
            }
            f1 > 0 -> {
                val v = n + (f1.toDouble() * (f1 - 1)) / 2.0
                v to "S_obs + f1(f1-1)/2"
            }
            else -> n.toDouble() to "S_obs (no rare species)"
        }

        DiversityResult(
            sampleName = sampleName,
            taxaCount = n,
            individuals = N,
            shannon = shannon,
            simpson = simpson,
            pielou = pielou,
            margalef = margalef,
            fisherAlpha = fisherAlpha,
            chao1 = chao1,
            chao1Formula = chao1Formula,
        )
    }

    /**
     * Fisher's alpha: Newton-Raphson 求解 S = α ln(1 + N/α)
     * 100 次迭代, 收敛容差 1e-6, 与原 Python 版一致
     */
    private fun fisherAlpha(S: Int, N: Int): Double? {
        if (S <= 0 || N <= 0) return null
        var alpha = 1.0
        repeat(100) {
            val f = alpha * ln(1.0 + N / alpha) - S
            val fPrime = ln(1.0 + N / alpha) - N.toDouble() / (alpha + N)
            if (kotlin.math.abs(fPrime) < 1e-10) return alpha
            val next = alpha - f / fPrime
            if (kotlin.math.abs(next - alpha) < 1e-6) return next
            alpha = next
            if (alpha <= 0) return null
        }
        return alpha  // 100 次未严格收敛也返回当前值 (与 Python 一致)
    }
}
