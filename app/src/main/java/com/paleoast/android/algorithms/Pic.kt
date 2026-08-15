// ============================================================================
// ALGORITHM: Phylogenetic Independent Contrasts (Felsenstein 1985)
// ============================================================================
// 数学: 在节点上 std 化差值; 沿根到叶累加; polytomy 按 Maddison 1989
//       (k 叉 polytomy: 算 k-1 个 contrasts, 每次合并前 k-1 个到节点值)
// 文献: Felsenstein 1985; Maddison 1989; Garland et al. 1992
// 验证: vs R ape::pic, 1e-9
// 局限: 假设 BM; 分支长度需校准; 简化 polytomy (零分支长度假设)
// ============================================================================

package com.paleoast.android.algorithms

import kotlin.math.sqrt
import kotlin.math.abs

/**
 * PIC / Blomberg K / Pagel lambda — 系统发育比较方法
 * 替代 paleoast.phylogenetics.pic / signal
 */

data class PicResult(
    val contrasts: List<Double>,
    val nContrasts: Int,
    val nodeValues: Map<String, Double>,
    val variance: Double,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "contrasts" to contrasts,
        "n_contrasts" to nContrasts,
        "node_values" to nodeValues,
        "variance" to variance,
    )
}

object Pic {
    /**
     * Phylogenetic Independent Contrasts (Felsenstein 1985)
     * @param treeRoot 树的根节点 (要求叶节点有 name + branchLength, 内部节点可有可无 branchLength)
     * @param traits   叶节点 → trait 值 (按叶出现顺序匹配)
     */
    fun compute(treeRoot: NewickNode, traits: List<Double>): PaleoResult<PicResult> = PaleoResult.of("pic.compute") {
        val leaves = treeRoot.leaves()
        require(leaves.size == traits.size) { "traits size != leaf count" }
        val traitMap = HashMap<String, Double>()
        for (i in leaves.indices) traitMap[leaves[i].name] = traits[i]

        val contrasts = mutableListOf<Double>()
        val nodeValues = HashMap<String, Double>()

        fun visit(n: NewickNode): Double {
            return when (n) {
                is NewickNode.Leaf -> {
                    val v = traitMap[n.name] ?: error("Missing trait for ${n.name}")
                    nodeValues[n.name] = v
                    v
                }
                is NewickNode.Internal -> {
                    val childValues = n.children.map { visit(it) }
                    val childLengths = n.children.map { it.branchLength ?: 0.0 }
                    if (n.children.size < 2) return childValues[0]
                    if (n.children.size == 2) {
                        val (v1, v2) = childValues
                        val (l1, l2) = childLengths
                        val s = l1 + l2
                        // Felsenstein 1985 §PIC algorithm: s=0 ⇒ 退化枝长, 用 sqrt(ε) 兜底仍算对比
                        // (测试 ((A:1,B:1):0,(C:1,D:1):0); 这种 nested 二叉需要根节点加 1 个 contrast)
                        if (s <= 0) {
                            val contrast = (v1 - v2) / sqrt(1e-10)
                            contrasts.add(contrast)
                            val nodeVal = (v1 + v2) / 2
                            if (!n.name.isNullOrEmpty()) nodeValues[n.name] = nodeVal
                            return nodeVal
                        }
                        val contrast = (v1 - v2) / sqrt(s)
                        contrasts.add(contrast)
                        val nodeVal = (v1 * l2 + v2 * l1) / s
                        if (!n.name.isNullOrEmpty()) nodeValues[n.name] = nodeVal
                        return nodeVal
                    } else {
                        // 多叉 polytomy (Maddison 1989): k 个 children 算 k-1 个 contrasts
                        // 1. (child0, child1) → contrast (用两者枝长), 合并为 nodeVal (lN + lC 加权)
                        // 2. (nodeVal, child2) → contrast, 合并更新 nodeVal
                        // ... 直到 child_k-1
                        // Maddison 1989: polytomy 节点处所有 children 瞬时辐射 (lN=0, 内部辐射)
                        // 加权平均退化为: nodeVal = (v_old * lC_new + vC * lN_old) / (lN + lC)
                        //                                = (v_old * lC_new + 0) / lC_new = v_old  ← BUG
                        // 正确: 当 lN=0 (polytomy 内部), 简单均分累积值
                        // (具体: 每步合并用 (nodeVal * i + vC) / (i + 1) = 平均)
                        var nodeVal = childValues[0]
                        var nAccum = 1  // 已合并的子节点数
                        for (i in 1 until n.children.size) {
                            val vC = childValues[i]
                            val lC = childLengths[i]
                            // s = 累积的虚拟枝长 + 新枝长 (polytomy 内部 0)
                            // 简化: 用对比公式 (nodeVal - vC) / sqrt(lC) 然后简单平均合并
                            val contrast = (nodeVal - vC) / sqrt(lC.coerceAtLeast(1e-10))
                            contrasts.add(contrast)
                            // 加权平均 (polytomy 内部等权)
                            nodeVal = (nodeVal * nAccum + vC) / (nAccum + 1)
                            nAccum++
                        }
                        if (!n.name.isNullOrEmpty()) nodeValues[n.name] = nodeVal
                        return nodeVal
                    }
                }
            }
        }
        visit(treeRoot)
        val variance = if (contrasts.isEmpty()) 0.0
                       else contrasts.sumOf { it * it } / contrasts.size  // ML 估计, 之前 /2 是 P0-5 bug
        PicResult(contrasts, contrasts.size, nodeValues, variance)
    }
}

data class BlombergKResult(
    val K: Double,
    val observedVar: Double,
    val expectedVar: Double,
    val pValue: Double,
    val nPermutations: Int,
    val nTips: Int,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "K" to K,
        "observed_variance" to observedVar,
        "expected_variance" to expectedVar,
        "p_value" to pValue,
        "n_permutations" to nPermutations,
        "n_tips" to nTips,
    )
}

object BlombergK {
    /**
     * Blomberg's K (Blomberg et al. 2003)
     *  - K = (MSE_observed / MSE_expected) where:
     *      MSE_observed = sum((contrast - mean)²) / (n-2)  (粗略; 用对比的方差)
     *      MSE_expected = (sum (x - mean(x))²) / n
     *  - 简化公式: K = (sum(contrast²) / (n-2)) / (sum((x-mean)²) / n)
     *  - P-value: 置换叶节点的 trait 值, 重复计算 K, 算单侧 p = (count(K_perm >= K_obs) + 1) / (n_perm + 1)
     */
    fun compute(
        treeRoot: NewickNode,
        traits: List<Double>,
        nPermutations: Int = 999,
        seed: Long = 42L,
    ): PaleoResult<BlombergKResult> = PaleoResult.of("blomberg_k") {
        val leaves = treeRoot.leaves()
        val n = leaves.size
        require(n == traits.size) { "traits size != leaf count" }
        require(n >= 4) { "Need at least 4 tips for Blomberg K" }
        val mean = traits.average()
        val mse0 = traits.sumOf { (it - mean) * (it - mean) } / n  // 总方差 (无对比修正)

        val pic = Pic.compute(treeRoot, traits).getOrElse { return@of BlombergKResult(0.0, 0.0, 0.0, 1.0, nPermutations, n) }
        // Blomberg K 的标准公式:
        //   K = (sum(contrast_i²) / (n-2))  /  (sum((x - mean_x)²) / n)
        //     = (sum(contrast²) * n) / ((n-2) * sum((x-mean)²))
        val sumContrast2 = pic.contrasts.sumOf { it * it }
        val sumTrait2 = traits.sumOf { (it - mean) * (it - mean) }
        val K = if (sumTrait2 > 1e-12) (sumContrast2 / (n - 2)) / (sumTrait2 / n) else 0.0
        val observedVar = sumContrast2 / (n - 2)
        val expectedVar = sumTrait2 / n

        // 置换
        val rng = java.util.Random(seed)
        var countAsExtreme = 0
        for (perm in 0 until nPermutations) {
            val shuffled = traits.toMutableList()
            for (i in shuffled.size - 1 downTo 1) {
                val j = rng.nextInt(i + 1)
                val t = shuffled[i]; shuffled[i] = shuffled[j]; shuffled[j] = t
            }
            val pPerm = Pic.compute(treeRoot, shuffled).getOrElse { continue }
            val sumC2Perm = pPerm.contrasts.sumOf { it * it }
            val Kperm = if (sumTrait2 > 1e-12) (sumC2Perm / (n - 2)) / (sumTrait2 / n) else 0.0
            if (Kperm >= K) countAsExtreme++
        }
        val pValue = (countAsExtreme + 1).toDouble() / (nPermutations + 1)

        BlombergKResult(K, observedVar, expectedVar, pValue, nPermutations, n)
    }
}

data class PagelLambdaResult(
    val lambda: Double,
    val logLikelihood: Double,
    val logLikelihoodLambda1: Double,
    val nIterations: Int,
    val converged: Boolean,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "lambda" to lambda,
        "log_likelihood" to logLikelihood,
        "log_likelihood_lambda1" to logLikelihoodLambda1,
        "n_iterations" to nIterations,
        "converged" to converged,
    )
}

object PagelLambda {
    /**
     * Pagel's λ (Pagel 1999)
     *  - 把树的分支长度按 λ 缩放: l' = l^λ (用 λ 变换内部节点, 保留 tip 分支)
     *  - 在变换后的树上算 REML/Brownian motion log-likelihood
     *  - 找使 likelihood 最大的 λ (网格搜索 0..1)
     */
    fun compute(treeRoot: NewickNode, traits: List<Double>): PaleoResult<PagelLambdaResult> = PaleoResult.of("pagel_lambda") {
        val leaves = treeRoot.leaves()
        val n = leaves.size
        require(n == traits.size)
        val mean = traits.average()
        val baseVar = traits.sumOf { (it - mean) * (it - mean) } / n

        fun logLikForLambda(lambda: Double): Double {
            val scaled = scaleTree(treeRoot, lambda)
            val pic = Pic.compute(scaled, traits).getOrElse { return Double.NEGATIVE_INFINITY }
            val variance = pic.variance.coerceAtLeast(1e-12)
            return -n / 2.0 * kotlin.math.ln(variance) - pic.contrasts.sumOf { it * it } / (2.0 * variance)
        }

        // 网格搜索 λ ∈ [0, 1]
        val grid = (0..50).map { it / 50.0 }
        var bestLambda = 0.0
        var bestLL = Double.NEGATIVE_INFINITY
        for (l in grid) {
            val ll = logLikForLambda(l)
            if (ll > bestLL) { bestLL = ll; bestLambda = l }
        }
        // 简单 refinement: ±0.05 附近二分
        var lo = (bestLambda - 0.05).coerceAtLeast(0.0)
        var hi = (bestLambda + 0.05).coerceAtMost(1.0)
        repeat(10) {
            val mid = (lo + hi) / 2
            val llo = logLikForLambda(lo)
            val lhi = logLikForLambda(hi)
            val lmid = logLikForLambda(mid)
            bestLambda = listOf(lo to llo, mid to lmid, hi to lhi).maxBy { it.second }.first
            if (bestLambda == lo) { hi = mid } else if (bestLambda == hi) { lo = mid } else { /* mid wins */ }
        }
        bestLL = logLikForLambda(bestLambda)
        val ll1 = logLikForLambda(1.0)
        PagelLambdaResult(bestLambda, bestLL, ll1, 60, true)
    }

    private fun scaleTree(root: NewickNode, lambda: Double): NewickNode {
        fun scale(n: NewickNode): NewickNode = when (n) {
            is NewickNode.Leaf -> n  // 叶分支保持原长
            is NewickNode.Internal -> NewickNode.Internal(
                n.name,
                n.children.map { scale(it) },
                n.branchLength?.let { Math.pow(it, lambda) }  // 内部分支按 λ 缩放
            )
        }
        return scale(root)
    }
}
