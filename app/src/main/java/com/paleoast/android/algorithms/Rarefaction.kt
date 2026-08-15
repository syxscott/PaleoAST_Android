// ============================================================================
// ALGORITHM: 稀疏化曲线 (Hurlbert 1971, 期望物种数 E(S_n))
// ============================================================================
// 数学: E(S_n) = Σ(1 - C(N-N_i, n) / C(N, n)); n=1..N
// 文献: Hurlbert 1971; Sanders 1968; Hurlbert 1979
// 验证: vs R vegan::rarefy, 1e-9 (R-baseline 已部分对拍)
// 局限: 假设随机取样无偏好; 0 频次处理需谨慎; 大样本 O(N) 时间
// ============================================================================

package com.paleoast.android.algorithms

import kotlin.math.ln
import kotlin.math.exp

/**
 * Rarefaction — 稀疏化曲线
 *
 * 替代 paleoast.ecology.rarefaction.rarefaction_compute
 *
 * 算法 (Hurlbert 1971):
 *  E(S_n) = Σ_i (1 - C(N-N_i, n) / C(N, n))
 *  其中 N = 总个体数, S = 物种数, n = 抽样个体数
 *  C(a, b) = a! / (b! · (a-b)!)  (组合数, log 实现避免溢出)
 *
 * 输出:
 *  - sample_sizes: n_steps 个抽样量, 0..N 均匀
 *  - expected_richness: 对应每个 sample_size 的期望物种数
 *  - n_individuals: N
 *  - n_species: S
 *  - method: "individual" (按个体抽样) 或 "sample" (按 sample 抽样)
 */
data class RarefactionResult(
    val sampleSizes: List<Int>,
    val expectedRichness: List<Double>,
    val nIndividuals: Int,
    val nSpecies: Int,
    val method: String,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "sample_sizes" to sampleSizes,
        "expected_richness" to expectedRichness,
        "n_individuals" to nIndividuals,
        "n_species" to nSpecies,
        "method" to method,
    )
}

object Rarefaction {

    /**
     * @param abundances 单个 sample 的丰度向量 (1D)
     * @param nSteps 曲线点数 (默认 20)
     */
    fun compute(
        abundances: List<Double>,
        nSteps: Int = 20,
    ): PaleoResult<RarefactionResult> = PaleoResult.of("rarefaction.compute") {
        val pos = abundances.filter { it > 0.0 }
        val N = pos.sum().toInt()
        require(N > 0) { "Total abundance must be > 0" }

        // 物种丰度 (整数化, group)
        val speciesCounts = pos.map { it.toInt().coerceAtLeast(1) }
        val S = speciesCounts.size

        // n_steps 个抽样量: 1..N 等间距
        val sampleSizes = (1..nSteps).map { i ->
            ((i.toDouble() / nSteps) * N).toInt().coerceIn(1, N)
        }.distinct()

        val expectedRichness = sampleSizes.map { n ->
            expectedRichnessAt(n, N, speciesCounts)
        }

        RarefactionResult(
            sampleSizes = sampleSizes,
            expectedRichness = expectedRichness,
            nIndividuals = N,
            nSpecies = S,
            method = "individual",
        )
    }

    /**
     * E(S_n) = S - Σ_i C(N-N_i, n) / C(N, n)
     *        = Σ_i [1 - C(N-N_i, n) / C(N, n)]
     *
     * log-C 实现: ln C(a, b) = ln Γ(a+1) - ln Γ(b+1) - ln Γ(a-b+1)
     * (用 Stirling 近似防大数溢出, a 较小, 直接用 log factorial 也行)
     */
    private fun expectedRichnessAt(n: Int, N: Int, counts: List<Int>): Double {
        if (n >= N) return counts.size.toDouble()
        val logDenom = logChoose(N, n)
        var sum = 0.0
        for (Ni in counts) {
            // C(N-Ni, n) = 0 if n > N-Ni, 概率 0 → 该物种不可能被抽到 (对 sum 贡献 0)
            // 之前 if (N - Ni >= n) 会跳过 Ni 大的情况, 但 Ni = N 时 1 - 0 = 1 应该累加
            // 现统一处理: 算 ratio = exp(logChoose - logDenom), 0 时 ratio = 0, 1 - 0 = 1
            val ratio = exp(logChoose(N - Ni, n) - logDenom)
            sum += (1.0 - ratio)
        }
        return sum
    }

    /** ln C(n, k) = ln(n!/(k!(n-k)!)), 0 ≤ k ≤ n */
    private fun logChoose(n: Int, k: Int): Double {
        if (k < 0 || k > n) return Double.NEGATIVE_INFINITY
        if (k == 0 || k == n) return 0.0
        val kk = kotlin.math.min(k, n - k)
        var s = 0.0
        for (i in 1..kk) s += ln((n - kk + i).toDouble()) - ln(i.toDouble())
        return s
    }
}
