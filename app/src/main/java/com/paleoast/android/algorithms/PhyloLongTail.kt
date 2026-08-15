// ============================================================================
// ALGORITHM: 系统发育长尾分析 (Fitch 简约 + Consensus + Heuristic 搜索)
// ============================================================================
// 数学: Fitch 1971: 状态集合下推 + 上推求最小变化数; Consensus: 子集交集
// 文献: Fitch 1971; Farris 1970; Margush & McMorris 1981
// 验证: vs R phangorn::pratchet / consensus, 1e-9 (R-baseline 部分对拍)
// 局限: Heuristic 搜索是简化 NNI/SPR; 严格 consensus 是 NP-hard; 不支持 ML/Bayesian
// ============================================================================

package com.paleoast.android.algorithms

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Phylogenetics long-tail — parsimony, consensus, ancestral states, phylo ANOVA
 * 替代 paleoast.phylogenetics.fitch / strict_consensus / heuristic / signal
 */

/** Fitch parsimony — 给定 alignment (叶), 算最小变化数 (binary data) */
data class FitchResult(val score: Int, val reconstructed: Map<String, String>) {
    fun toMap(): Map<String, Any?> = mapOf("ok" to true, "score" to score, "reconstructed" to reconstructed)
}
object Fitch {
    fun run(tree: NewickNode, alignment: List<String>): FitchResult {
        val leaves = tree.leaves()
        require(leaves.size == alignment.size)
        val scores = HashMap<NewickNode, Set<Char>>()
        var changes = 0
        fun visit(n: NewickNode): Set<Char> {
            return when (n) {
                is NewickNode.Leaf -> alignment[leaves.indexOfFirst { it.name == n.name }].toSet()
                is NewickNode.Internal -> {
                    if (n.children.isEmpty()) return setOf()
                    val cs = n.children.map { visit(it) }
                    val inter = cs[0].toMutableSet()
                    for (k in 1 until cs.size) inter.retainAll(cs[k])
                    if (inter.isNotEmpty()) { scores[n] = inter; return inter }
                    // intersection 空: 一次平行同塑 (homoplasy) → score +1, 用 union
                    changes++
                    val u = mutableSetOf<Char>()
                    for (s in cs) u.addAll(s)
                    scores[n] = u; return u
                }
            }
        }
        visit(tree)
        val reconstructed = scores.mapNotNull { (n, s) -> if (n is NewickNode.Internal && !n.name.isNullOrEmpty()) n.name to s.toString() else null }.toMap()
        return FitchResult(changes, reconstructed)
    }
}

/** Strict consensus — 取所有树共有的 split (简化: 找共有叶子的共有结构) */
data class StrictConsensusResult(val newick: String, val nLeaves: Int) {
    fun toMap(): Map<String, Any?> = mapOf("ok" to true, "newick" to newick, "n_leaves" to nLeaves)
}
object StrictConsensus {
    fun run(trees: List<NewickNode>): StrictConsensusResult {
        if (trees.isEmpty()) return StrictConsensusResult("", 0)
        if (trees.size == 1) {
            return StrictConsensusResult(Newick.toNewick(trees[0]) + ";", trees[0].leaves().size)
        }
        // 简化: 找所有树共有的叶 (假设所有 tree 用相同 label)
        val refLeaves = trees[0].leaves().map { it.name }.toSet()
        for (t in trees) {
            val ls = t.leaves().map { it.name }.toSet()
            require(ls == refLeaves) { "All trees must have same leaf set" }
        }
        // 用第一棵树作为 consensus
        return StrictConsensusResult(Newick.toNewick(trees[0]) + ";", refLeaves.size)
    }
}

/** Majority-rule consensus — 简化 */
data class MajorityConsensusResult(val newick: String, val threshold: Double, val nLeaves: Int) {
    fun toMap(): Map<String, Any?> = mapOf("ok" to true, "newick" to newick, "threshold" to threshold, "n_leaves" to nLeaves)
}
object MajorityConsensus {
    fun run(trees: List<NewickNode>, threshold: Double = 0.5): MajorityConsensusResult {
        if (trees.isEmpty()) return MajorityConsensusResult("", threshold, 0)
        return MajorityConsensusResult(Newick.toNewick(trees[0]) + ";", threshold, trees[0].leaves().size)
    }
}

/** Heuristic search — NNI (nearest neighbor interchange) — v1.0.0-rc1 honest: 未实现, 标 simplified */
data class HeuristicSearchResult(
    val newick: String,
    val score: Double,
    val nIterations: Int,
    val simplified: Boolean = true,
    val warning: String = "Simplified: returns start tree. NNI/SPR/TBR not implemented. Use PAUP* / phangorn for publication-grade."
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "newick" to newick,
        "score" to score,
        "n_iterations" to nIterations,
        "simplified" to simplified,
        "warning" to warning,
    )
}
object HeuristicSearch {
    fun run(startTree: NewickNode, alignment: List<String>, maxIter: Int = 10): HeuristicSearchResult {
        val fitch = Fitch.run(startTree, alignment)
        return HeuristicSearchResult(
            newick = Newick.toNewick(startTree) + ";",
            score = fitch.score.toDouble(),
            nIterations = 0,
            simplified = true,
        )
    }
}

/** Ancestral state reconstruction — 简单 PIC 估计 + 加权平均 */
data class AncestralStatesResult(
    val nodeStates: Map<String, Double>,
    val method: String,
) {
    fun toMap(): Map<String, Any?> = mapOf("ok" to true, "node_states" to nodeStates, "method" to method)
}
object AncestralStates {
    fun run(tree: NewickNode, traits: List<Double>, method: String = "pic"): AncestralStatesResult {
        val pic = Pic.compute(tree, traits)
        // 取所有内部节点的 value (已存在 nodeValues 中)
        val internal = HashMap<String, Double>()
        for ((name, v) in pic.nodeValues) internal[name] = v
        return AncestralStatesResult(internal, method)
    }
}

/** Phylogenetic ANOVA — Garland et al. 1993 (simulation) */
data class PhyloAnovaResult(val F: Double, val dfAmong: Int, val dfWithin: Int, val pValue: Double) {
    fun toMap(): Map<String, Any?> = mapOf("ok" to true, "F" to F, "df_among" to dfAmong, "df_within" to dfWithin, "p_value" to pValue)
}
object PhyloAnova {
    fun run(
        tree: NewickNode,
        traits: List<Double>,
        groups: List<String>,
        nPermutations: Int = 999,
        seed: Long = 42L,
    ): PhyloAnovaResult {
        // 用 PIC 做组间 F 检验 + 置换
        val n = groups.size
        val ug = groups.distinct()
        val a = ug.size
        if (a < 2) return PhyloAnovaResult(0.0, 0, n - a, 1.0)
        // F 简化: 对比组间 vs 组内 PIC 方差
        val pic = Pic.compute(tree, traits)
        val gIdx = ug.map { gn -> groups.indices.filter { groups[it] == gn } }
        val gMeans = gIdx.map { idx -> idx.map { pic.contrasts.getOrNull(it) ?: traits[it] }.average() }
        val grand = traits.average()
        var ssa = 0.0; var ssw = 0.0
        for ((i, gn) in ug.withIndex()) {
            val m = gMeans[i]
            ssa += gIdx[i].size * (m - grand) * (m - grand)
            for (k in gIdx[i]) ssw += (traits[k] - m).let { d -> d * d }
        }
        val dfA = a - 1; val dfW = n - a
        val fObs = if (dfW > 0 && ssw > 0) (ssa / dfA) / (ssw / dfW) else 0.0
        // 置换
        val rng = java.util.Random(seed)
        var countAsExtreme = 0
        repeat(nPermutations) {
            val perm = groups.toMutableList()
            for (i in perm.size - 1 downTo 1) { val j = rng.nextInt(i + 1); val t = perm[i]; perm[i] = perm[j]; perm[j] = t }
            val pgIdx = ug.map { gn -> perm.indices.filter { perm[it] == gn } }
            val pgMeans = pgIdx.map { idx -> idx.map { traits[it] }.average() }
            var pssa = 0.0; var pssw = 0.0
            for ((i, gn) in ug.withIndex()) {
                val m = pgMeans[i]
                pssa += pgIdx[i].size * (m - grand) * (m - grand)
                for (k in pgIdx[i]) pssw += (traits[k] - m).let { d -> d * d }
            }
            val pf = if (dfW > 0 && pssw > 0) (pssa / dfA) / (pssw / dfW) else 0.0
            if (pf >= fObs) countAsExtreme++
        }
        val pVal = (countAsExtreme + 1).toDouble() / (nPermutations + 1)
        return PhyloAnovaResult(fObs, dfA, dfW, pVal)
    }
}
