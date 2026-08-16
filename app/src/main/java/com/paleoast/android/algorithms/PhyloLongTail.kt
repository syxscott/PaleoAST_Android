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
    fun run(tree: NewickNode, alignment: List<String>): PaleoResult<FitchResult> = PaleoResult.of("fitch.run") {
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
        FitchResult(changes, reconstructed)
    }
}

/** Strict consensus — 取所有树共有的 split (出现频率 100%) */
data class StrictConsensusResult(val newick: String, val nLeaves: Int) {
    fun toMap(): Map<String, Any?> = mapOf("ok" to true, "newick" to newick, "n_leaves" to nLeaves)
}
object StrictConsensus {
    fun run(trees: List<NewickNode>): PaleoResult<StrictConsensusResult> = PaleoResult.of("strict_consensus.run") {
        if (trees.isEmpty()) return@of StrictConsensusResult("", 0)
        if (trees.size == 1) {
            return@of StrictConsensusResult(Newick.toNewick(trees[0]) + ";", trees[0].leaves().size)
        }
        // P1.6.3 fix: 之前直接返第一棵树, 完全没做 split 交集. 严格一致树 = threshold=1.0 的多数一致树.
        // 真正的算法: 收集所有树的 splits, 保留出现于所有树的 (freq=1.0), 贪心构建 consensus tree.
        // 同时: 严格一致性要求所有树有相同 leaf set (不同 leaf 集合无法产生有意义的 consensus),
        // 不一致时通过 PaleoResult.of 的 catch (IllegalArgumentException) 自动包成 Failure.
        val refLeaves = trees[0].leaves().map { it.name }.toSet()
        for (t in trees.drop(1)) {
            val ls = t.leaves().map { it.name }.toSet()
            require(ls == refLeaves) {
                "All trees must have same leaf set: ref=$refLeaves got=$ls"
            }
        }
        val allLeaves = refLeaves.sorted()
        val nLeaves = allLeaves.size
        val nTrees = trees.size
        val splitCount = HashMap<Set<String>, Int>()
        for (tree in trees) {
            val treeLeaves = tree.leaves().map { it.name }.toSet()
            if (treeLeaves.isEmpty()) continue
            for (split in MajorityConsensus.extractSplits(tree)) {
                val key = if (split.size <= nLeaves - split.size) split else (allLeaves.toSet() - split)
                splitCount[key] = (splitCount[key] ?: 0) + 1
            }
        }
        // strict = 所有树都有的 split (freq = 1.0)
        val kept = splitCount.filter { it.value == nTrees }.keys
        val consensus = MajorityConsensus.buildConsensusTree(allLeaves, kept)
        StrictConsensusResult(Newick.toNewick(consensus) + ";", nLeaves)
    }
}

/** Majority-rule consensus (Margush & McMorris 1981) */
data class MajorityConsensusResult(
    val newick: String,
    val threshold: Double,
    val nLeaves: Int,
    val splitFrequencies: Map<String, Double>,  // 包含的 split 及其频率
    val nTrees: Int,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "newick" to newick,
        "threshold" to threshold,
        "n_leaves" to nLeaves,
        "split_frequencies" to splitFrequencies,
        "n_trees" to nTrees,
    )
}

/**
 * Majority-rule consensus (Margush & McMorris 1981)
 *
 * 算法:
 *  1. 从每棵树提取所有 bipartition (每个 internal branch 一个 split)
 *  2. 标准化: 用 frozenset (较小的 leaf set) 作为 key
 *  3. 计数每个 split 在多少棵树出现
 *  4. 过滤保留 freq ≥ threshold 的 splits
 *  5. 贪心构建 consensus tree: 按频率降序, 若 split 与已构建树兼容, 加入
 *     兼容 = 不与现有分支矛盾 (4 集不交子集条件)
 *
 * 文献: Margush & McMorris 1981 "Consensus n-trees" Bull. Math. Biol. 43: 239-244
 */
object MajorityConsensus {
    fun run(trees: List<NewickNode>, threshold: Double = 0.5): PaleoResult<MajorityConsensusResult> = PaleoResult.of("majority_consensus.run") {
        if (trees.isEmpty()) return@of MajorityConsensusResult("", threshold, 0, emptyMap(), 0)
        require(threshold in 0.0..1.0) { "threshold must be in [0, 1], got $threshold" }
        val nTrees = trees.size
        val allLeaves = trees.flatMap { it.leaves() }.map { it.name }.distinct().sorted()
        val nLeaves = allLeaves.size
        // 1. 收集所有 splits
        val splitCount = HashMap<Set<String>, Int>()
        for (tree in trees) {
            val treeLeaves = tree.leaves().map { it.name }.toSet()
            if (treeLeaves.isEmpty()) continue
            for (split in extractSplits(tree)) {
                // 标准化: 取较小 leaf set 作为 key
                val key = if (split.size <= nLeaves - split.size) split else (allLeaves.toSet() - split)
                splitCount[key] = (splitCount[key] ?: 0) + 1
            }
        }
        // 2. 过滤保留 freq >= threshold
        val kept = splitCount.filter { it.value.toDouble() / nTrees >= threshold }
            .map { (split, count) -> split to count.toDouble() / nTrees }
            .sortedByDescending { it.second }
        // 3. 贪心构建 consensus tree
        val consensus = buildConsensusTree(allLeaves, kept.map { it.first }.toSet())
        val splitFreqMap = kept.associate { (split, freq) ->
            split.sorted().joinToString(",") to freq
        }
        MajorityConsensusResult(
            newick = Newick.toNewick(consensus) + ";",
            threshold = threshold,
            nLeaves = nLeaves,
            splitFrequencies = splitFreqMap,
            nTrees = nTrees,
        )
    }

    /**
     * 提取树的所有 bipartitions (每个 internal branch 一个 split = leaves on one side)
     * P1.6.3 fix: 提升为 internal 让 StrictConsensus 复用 (同 module 可见).
     */
    internal fun extractSplits(tree: NewickNode): List<Set<String>> {
        val splits = mutableListOf<Set<String>>()
        val allLeaves = tree.leaves().map { it.name }.toSet()
        fun visit(n: NewickNode, parentLeaves: Set<String>) {
            when (n) {
                is NewickNode.Leaf -> {}
                is NewickNode.Internal -> {
                    if (parentLeaves.isNotEmpty() && n.children.size >= 2) {
                        // 当前 subtree 的 leaves
                        val subtreeLeaves = n.leaves().map { it.name }.toSet()
                        if (subtreeLeaves.isNotEmpty() && subtreeLeaves.size < allLeaves.size) {
                            splits.add(subtreeLeaves)
                        }
                    }
                    for (c in n.children) visit(c, parentLeaves)
                }
            }
        }
        visit(tree, allLeaves)
        return splits
    }

    /**
     * 贪心构建 consensus tree from set of splits
     * 策略: 嵌套 splits (一个包含另一个) 形成层次
     * 简化: 按 split size 升序, 嵌套子集作为子树
     * P1.6.3 fix: 提升为 internal 让 StrictConsensus 复用.
     */
    internal fun buildConsensusTree(allLeaves: List<String>, splits: Set<Set<String>>): NewickNode {
        if (allLeaves.isEmpty()) return NewickNode.Internal(null, emptyList(), null)
        if (allLeaves.size == 1) return NewickNode.Leaf(allLeaves[0], 1.0)
        // 按 size 升序 (最小 splits 是嵌套最深的)
        val sortedSplits = splits.sortedBy { it.size }
        if (sortedSplits.isEmpty()) {
            // 无 splits: star tree
            return NewickNode.Internal(null, allLeaves.map { NewickNode.Leaf(it, 1.0) }, null)
        }
        // 递归构建
        return buildSubtree(allLeaves.toSet(), sortedSplits)
    }

    private fun buildSubtree(leaves: Set<String>, availableSplits: List<Set<String>>): NewickNode {
        if (leaves.size <= 1) {
            return NewickNode.Leaf(leaves.first(), 1.0)
        }
        if (availableSplits.isEmpty()) {
            // 剩余 leaf 直接挂
            return NewickNode.Internal(null, leaves.map { NewickNode.Leaf(it, 1.0) }, null)
        }
        // 找最小 split (deepest) 完全包含在 leaves 中
        // 或最大 (loosest) 划分 leaves
        val candidates = availableSplits.filter { it.isNotEmpty() && it != leaves && it.size < leaves.size }
        if (candidates.isEmpty()) {
            return NewickNode.Internal(null, leaves.map { NewickNode.Leaf(it, 1.0) }, null)
        }
        // 选最大 split (最 loosely fit)
        val split = candidates.maxBy { it.size }
        val complement = leaves - split
        val remainingSplits = availableSplits.filter { it != split }
        if (complement.isEmpty()) {
            return buildSubtree(split, remainingSplits)
        }
        // 递归构建两个子树
        val childA = buildSubtree(split, remainingSplits)
        val childB = buildSubtree(complement, remainingSplits)
        return NewickNode.Internal(null, listOf(childA, childB), 1.0)
    }
}

/** Heuristic search — NNI (nearest neighbor interchange) + Fitch 评分 */
data class HeuristicSearchResult(
    val newick: String,
    val score: Double,
    val nIterations: Int,
    val simplified: Boolean = false,
    val method: String = "NNI",
    val warning: String = "",
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "newick" to newick,
        "score" to score,
        "n_iterations" to nIterations,
        "method" to method,
        "simplified" to simplified,
        "warning" to warning,
    )
}

/**
 * NNI 启发式搜索 (Robinson 1971; Saitou & Nei 1987 改进)
 *
 * 算法:
 *  1. 从 startTree 开始, 算 Fitch parsimony score
 *  2. 找所有 internal edge (parent, child), child 是 internal node with 2 children
 *  3. 对每个 edge 生成 2 个 NNI 邻居: 把 sibling 与 child 的一个子互换
 *  4. 若 NNI 邻居 score 更低, 接受最佳改进, 重置 iter
 *  5. 否则停止
 *
 * NNI 例子: parent (A, B) 中, B 是 child, B 有 children (X, Y)
 *   之前: parent -> [A, B[X, Y]]
 *   NNI 1: parent -> [A, B[sibling, X]],  X 移到 parent.children
 *   NNI 2: parent -> [A, B[sibling, Y]],  Y 移到 parent.children
 *
 * 文献: Robinson 1971 J. Combinatorial Theory 11: 105-119
 */
object HeuristicSearch {
    fun run(startTree: NewickNode, alignment: List<String>, maxIter: Int = 10): PaleoResult<HeuristicSearchResult> = PaleoResult.of("heuristic_search.run") {
        require(alignment.isNotEmpty()) { "Empty alignment" }
        var current = startTree
        var currentScore = Fitch.run(current, alignment).getOrElse { return@of HeuristicSearchResult(
            newick = Newick.toNewick(startTree) + ";",
            score = Double.MAX_VALUE,
            nIterations = 0,
        ) }.score
        var iter = 0
        var improved = true
        while (improved && iter < maxIter) {
            improved = false
            iter++
            // 找所有 internal edge (parent, child) where child has 2 children
            val internalEdges = collectInternalEdges(current)
            for ((parent, child) in internalEdges) {
                if (parent !is NewickNode.Internal || child !is NewickNode.Internal) continue
                if (child.children.size != 2) continue
                val childIdx = parent.children.indexOf(child)
                val siblingIdx = if (childIdx == 0) 1 else 0
                val sibling = parent.children[siblingIdx]
                val c1 = child.children[0]
                val c2 = child.children[1]
                // NNI 1: 用 c1 替换 sibling 位置, sibling 移到 child 的另一 child 位置
                //   之前: parent = [sibling, child[c1, c2]]
                //   NNI 1: parent = [c1, child[sibling, c2]]
                val nni1 = applyNNI(current, parent, child, sibling, c1, isChildFirst = childIdx == 0)
                val s1 = Fitch.run(nni1, alignment).getOrNull()?.score ?: Int.MAX_VALUE
                if (s1 < currentScore) {
                    current = nni1; currentScore = s1; improved = true; break
                }
                val nni2 = applyNNI(current, parent, child, sibling, c2, isChildFirst = childIdx == 0)
                val s2 = Fitch.run(nni2, alignment).getOrNull()?.score ?: Int.MAX_VALUE
                if (s2 < currentScore) {
                    current = nni2; currentScore = s2; improved = true; break
                }
            }
        }
        HeuristicSearchResult(
            newick = Newick.toNewick(current) + ";",
            score = currentScore.toDouble(),
            nIterations = iter,
        )
    }

    /**
     * 收集所有 (parent, child) 对, child 是 internal node
     * 注: root 的 children 也算 (虽然 root 没有 parent, 但其 internal children 是 NNI 候选)
     */
    private fun collectInternalEdges(root: NewickNode): List<Pair<NewickNode, NewickNode>> {
        val result = mutableListOf<Pair<NewickNode, NewickNode>>()
        fun visit(n: NewickNode, parent: NewickNode?) {
            if (n is NewickNode.Internal) {
                if (parent != null) result.add(parent to n)
                for (c in n.children) visit(c, n)
            }
        }
        // 从 root 开始, 但不把 root 自身作为 child
        if (root is NewickNode.Internal) {
            for (c in root.children) visit(c, root)
        }
        return result
    }

    /**
     * 应用 NNI: 在 (parent, child) 边, 把 sibling 和 c1/c2 互换
     *   before: parent.children = [a, child[b, c]]  (a is sibling, child.children = [b, c])
     *   NNI with c=c: parent.children = [a, child[b, sibling]] -- WAIT, this is wrong
     * 正确 NNI 拓扑重接:
     *   before: parent -- sibling  (边1), parent -- child -- c1  (边2), child -- c2  (边3)
     *   NNI 1 (interchange c1 和 sibling): parent -- c1, parent -- child -- sibling, child -- c2
     *   即: parent.children = [c1, child'], child'.children = [sibling, c2]
     */
    private fun applyNNI(
        root: NewickNode,
        parent: NewickNode.Internal,
        child: NewickNode.Internal,
        sibling: NewickNode,
        movedSubtree: NewickNode,  // 要从 child 移到 parent 的子
        isChildFirst: Boolean,
    ): NewickNode {
        // 找到 root → parent 路径, 重建
        val path = findPath(root, parent)
        // path = [root, ..., grandparent, parent]
        val newChild = NewickNode.Internal(
            child.name,
            buildList {
                if (child.children[0] === movedSubtree) add(sibling) else add(child.children[0])
                if (child.children[1] === movedSubtree) add(sibling) else add(child.children[1])
            },
            child.branchLength
        )
        // newParent.children = [movedSubtree, newChild] 或 [newChild, movedSubtree]
        val newParentChildren = if (isChildFirst) {
            listOf(movedSubtree, newChild)
        } else {
            listOf(newChild, movedSubtree)
        }
        val newParent = NewickNode.Internal(parent.name, newParentChildren, parent.branchLength)
        // 重建从 root 到 newParent
        return rebuildPath(root, path, newParent)
    }

    /** 找到 root 到 target 的路径 (含 root 和 target) */
    private fun findPath(root: NewickNode, target: NewickNode): List<NewickNode> {
        if (root === target) return listOf(root)
        if (root !is NewickNode.Internal) return emptyList()
        for (c in root.children) {
            val sub = findPath(c, target)
            if (sub.isNotEmpty()) return listOf(root) + sub
        }
        return emptyList()
    }

    /**
     * 沿 path 替换最后一个节点 (target) 为 newNode
     * path = [root, ..., parent, target]; 替换 target → newNode
     */
    private fun rebuildPath(root: NewickNode, path: List<NewickNode>, newNode: NewickNode): NewickNode {
        if (path.size < 2) return newNode
        // 从 path[-2] (parent of target) 重建, 替换其 children 中匹配 path[-1] 的为 newNode
        val parentInPath = path[path.size - 2]
        if (parentInPath !is NewickNode.Internal) return newNode
        val newChildren = parentInPath.children.map { c -> if (c === path.last()) newNode else c }
        val newParentInPath = NewickNode.Internal(
            parentInPath.name, newChildren, parentInPath.branchLength
        )
        if (path.size == 2) return newParentInPath
        // 递归: 沿 path 继续向上重建
        return rebuildPath(root, path.dropLast(1), newParentInPath)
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
    fun run(tree: NewickNode, traits: List<Double>, method: String = "pic"): PaleoResult<AncestralStatesResult> = PaleoResult.of("ancestral_states.run") {
        val pic = Pic.compute(tree, traits).getOrElse { return@of AncestralStatesResult(emptyMap(), method) }
        // 取所有内部节点的 value (已存在 nodeValues 中)
        val internal = HashMap<String, Double>()
        for ((name, v) in pic.nodeValues) internal[name] = v
        AncestralStatesResult(internal, method)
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
    ): PaleoResult<PhyloAnovaResult> = PaleoResult.of("phylo_anova.run") {
        // 用 PIC 做组间 F 检验 + 置换
        val n = groups.size
        val ug = groups.distinct()
        val a = ug.size
        if (a < 2) return@of PhyloAnovaResult(0.0, 0, n - a, 1.0)
        // F 简化: 对比组间 vs 组内 PIC 方差
        val pic = Pic.compute(tree, traits).getOrElse { return@of PhyloAnovaResult(0.0, 0, n - a, 1.0) }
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
        PhyloAnovaResult(fObs, dfA, dfW, pVal)
    }
}
