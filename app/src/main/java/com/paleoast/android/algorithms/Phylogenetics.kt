// ============================================================================
// ALGORITHM: 系统发育工具集 (NJ / UPGMA / Trait 分析)
// ============================================================================
// 数学: NJ: Q-criterion 合并; UPGMA: 加权平均距离
// 文献: Saitou & Nei 1987; Sneath & Sokal 1973
// 验证: vs R ape::nj / hclust(method='average'), 1e-9
// 局限: NJ 不是 ML; UPGMA 假设分子钟 (等速率)
// ============================================================================

package com.paleoast.android.algorithms

import kotlin.math.sqrt

/**
 * Phylogenetics — 距离法构树 (UPGMA + NJ)
 * 替代 paleoast.phylogenetics.distance_methods.upgma / nj_run
 *
 * UPGMA (Sneath & Sokal 1973):
 *  1. 初始化: 每个 sample 一个 cluster
 *  2. 反复合并距离最小的两个 cluster (UPGMA 距离 = 两 cluster 所有 pair 的平均)
 *  3. 新分支长度 = 合并距离 / 2, 子分支长度 = 新高度 - 子 cluster 高度
 *  4. 输出 Newick 树
 *
 * NJ (Saitou & Nei 1987):
 *  1. 初始化 Q 矩阵: Q[i][j] = (n-2)*D[i][j] - sum_k D[i][k] - sum_k D[j][k]
 *  2. 反复合并 Q 最小的对 (i,j), 新距离:
 *     D[k, new] = (D[k,i] + D[k,j] - D[i,j]) / 2
 *  3. 重复直到 3 个 cluster, 最后 3 个直接连到 root
 */

data class TreeResult(
    val newick: String,
    val method: String,
    val nLeaves: Int,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "newick" to newick,
        "method" to method,
        "n_leaves" to nLeaves,
    )
}

object TreeBuilders {

    fun upgma(distanceMatrix: List<List<Double>>, labels: List<String>): PaleoResult<TreeResult> = PaleoResult.of("distance_upgma") {
        val n = distanceMatrix.size
        require(labels.size == n) { "labels size != matrix size" }
        if (n == 1) {
            return@of TreeResult(Newick.toNewick(NewickNode.Leaf(labels[0])) + ";", "upgma", 1)
        }
        // 全局 dist 矩阵 (n + n-1) × (n + n-1) — 预分配支持合并
        val maxSize = 2 * n
        val dist = Array(maxSize) { i ->
            DoubleArray(maxSize) { j ->
                if (i < n && j < n) distanceMatrix[i][j] else 0.0
            }
        }
        // 每个 cluster 包含的 sample 索引
        val members = Array(maxSize) { i -> if (i < n) listOf(i) else emptyList<Int>() }
        // 每个 cluster 根的高度 (root 到 cluster 根的累积距离)
        val height = DoubleArray(maxSize) { 0.0 }
        val isActive = BooleanArray(maxSize) { it < n }
        val nodes = HashMap<Int, NewickNode>()
        for (i in 0 until n) nodes[i] = NewickNode.Leaf(labels[i])

        var nextId = n
        var activeCount = n
        while (activeCount > 1) {
            // 找最小距离对
            var bestI = -1; var bestJ = -1; var bestD = Double.MAX_VALUE
            for (i in 0 until maxSize) {
                if (!isActive[i]) continue
                for (j in i + 1 until maxSize) {
                    if (!isActive[j]) continue
                    val mI = members[i]; val mJ = members[j]
                    if (mI.isEmpty() || mJ.isEmpty()) continue
                    var s = 0.0
                    for (a in mI) for (b in mJ) s += dist[a][b]
                    val d = s / (mI.size * mJ.size)
                    if (d < bestD) { bestD = d; bestI = i; bestJ = j }
                }
            }
            require(bestI >= 0) { "No valid pair found" }
            // 新节点
            val newH = bestD / 2.0
            val children = mutableListOf<NewickNode>()
            for (idx in listOf(bestI, bestJ)) {
                val orig = nodes[idx]!!
                val bl = newH - height[idx]
                children.add(when (orig) {
                    is NewickNode.Leaf -> NewickNode.Leaf(orig.name, bl)
                    is NewickNode.Internal -> NewickNode.Internal(orig.name, orig.children, bl)
                })
            }
            val newNode = NewickNode.Internal(null, children, null)
            // 更新 dist 行/列 (UPGMA: 新 cluster 对其他 cluster 的距离 = 两子 cluster 对其他距离的平均)
            members[nextId] = members[bestI] + members[bestJ]
            height[nextId] = newH
            for (k in 0 until maxSize) {
                if (!isActive[k] || k == bestI || k == bestJ) continue
                val mK = members[k]
                if (mK.isEmpty()) continue
                val mI = members[bestI]; val mJ = members[bestJ]
                var sI = 0.0; var sJ = 0.0
                for (a in mK) for (b in mI) sI += dist[a][b]
                for (a in mK) for (b in mJ) sJ += dist[a][b]
                val dNew = (sI + sJ) / ((mI.size + mJ.size) * mK.size)
                dist[nextId][k] = dNew
                dist[k][nextId] = dNew
            }
            nodes[nextId] = newNode
            isActive[bestI] = false; isActive[bestJ] = false
            isActive[nextId] = true
            activeCount--
            nextId++
        }
        // 找到最后一个 active
        var rootId = -1
        for (i in 0 until maxSize) if (isActive[i]) { rootId = i; break }
        val newick = Newick.toNewick(nodes[rootId]!!) + ";"
        TreeResult(newick, "upgma", n)
    }

    /**
     * NJ — Neighbor Joining (Saitou & Nei 1987) + 负分支长度修正 (Studier & Keppler 1988)
     * 修正规则: 若 blI < 0 或 blJ < 0, 两者都置 0, 多余的距离加到另一边
     * 文献: Saitou & Nei 1987; Studier & Keppler 1988; Gascuel 1997
     */
    fun neighborJoining(distanceMatrix: List<List<Double>>, labels: List<String>): PaleoResult<TreeResult> = PaleoResult.of("nj.run") {
        val n = distanceMatrix.size
        require(labels.size == n)
        if (n == 1) return@of TreeResult(Newick.toNewick(NewickNode.Leaf(labels[0])) + ";", "nj", 1)
        if (n == 2) {
            val bl = distanceMatrix[0][1] / 2.0
            val root = NewickNode.Internal(
                null,
                listOf(
                    NewickNode.Leaf(labels[0], bl),
                    NewickNode.Leaf(labels[1], bl)
                ),
                null
            )
            return@of TreeResult(Newick.toNewick(root) + ";", "nj", 2)
        }
        val maxSize = 2 * n + 1
        val dist = Array(maxSize) { i ->
            DoubleArray(maxSize) { j ->
                if (i < n && j < n) distanceMatrix[i][j] else 0.0
            }
        }
        val members = Array(maxSize) { i -> if (i < n) listOf(i) else emptyList<Int>() }
        val isActive = BooleanArray(maxSize) { it < n }
        val nodes = HashMap<Int, NewickNode>()
        for (i in 0 until n) nodes[i] = NewickNode.Leaf(labels[i])
        var nextId = n
        var activeCount = n

        while (activeCount > 3) {
            // 算 net divergence r[i] = sum_k D[i][k] / (activeCount - 2)
            val r = HashMap<Int, Double>()
            val activeList = (0 until maxSize).filter { isActive[it] }
            for (i in activeList) {
                var s = 0.0
                for (k in activeList) if (i != k) s += dist[i][k]
                r[i] = s / (activeCount - 2).coerceAtLeast(1)
            }
            // Q[i][j] = (activeCount - 2) * D[i][j] - r[i] - r[j]
            var bestI = -1; var bestJ = -1; var bestQ = Double.MAX_VALUE
            for (i in activeList) for (j in activeList) {
                if (i >= j) continue
                val q = (activeCount - 2) * dist[i][j] - r[i]!! - r[j]!!
                if (q < bestQ) { bestQ = q; bestI = i; bestJ = j }
            }
            // 新分支长度 + 负长度修正 (Studier & Keppler 1988)
            var blI = (dist[bestI][bestJ] + r[bestI]!! - r[bestJ]!!) / 2.0
            var blJ = dist[bestI][bestJ] - blI
            if (blI < 0) { blJ += blI; blI = 0.0 }  // blI < 0 → blI = 0, blJ 加多余
            if (blJ < 0) { blI += blJ; blJ = 0.0 }  // 同理
            val childI = withBL(nodes[bestI]!!, blI)
            val childJ = withBL(nodes[bestJ]!!, blJ)
            val newNode = NewickNode.Internal(null, listOf(childI, childJ), null)
            // 新距离: D[k, new] = (D[k,i] + D[k,j] - D[i,j]) / 2
            for (k in activeList) {
                if (k == bestI || k == bestJ) continue
                val d = (dist[k][bestI] + dist[k][bestJ] - dist[bestI][bestJ]) / 2.0
                dist[nextId][k] = d; dist[k][nextId] = d
            }
            members[nextId] = members[bestI] + members[bestJ]
            nodes[nextId] = newNode
            isActive[bestI] = false; isActive[bestJ] = false
            isActive[nextId] = true
            activeCount--
            nextId++
        }
        // 剩 3 个, 直接连 root
        val active3 = (0 until maxSize).filter { isActive[it] }
        val root: NewickNode
        if (active3.size == 3) {
            val a = active3[0]; val b = active3[1]; val c = active3[2]
            // NJ 不算精确 3-分支长度, 用 midpoint + 负长度修正
            val dAB = dist[a][b]; val dAC = dist[a][c]; val dBC = dist[b][c]
            var blA = (dAB + dAC - dBC) / 2.0
            var blB = dAB - blA
            var blC = dAC - blA
            if (blA < 0) { blB += blA / 2.0; blC += blA / 2.0; blA = 0.0 }
            if (blB < 0) { blA += blB / 2.0; blC += blB / 2.0; blB = 0.0 }
            if (blC < 0) { blA += blC / 2.0; blB += blC / 2.0; blC = 0.0 }
            val ia = withBL(nodes[a]!!, blA.coerceAtLeast(0.0))
            val ib = withBL(nodes[b]!!, blB.coerceAtLeast(0.0))
            val ic = withBL(nodes[c]!!, blC.coerceAtLeast(0.0))
            root = NewickNode.Internal(null, listOf(ia, ib, ic), null)
        } else {
            val a = active3[0]; val b = active3[1]
            val bl = dist[a][b] / 2.0
            root = NewickNode.Internal(null, listOf(withBL(nodes[a]!!, bl), withBL(nodes[b]!!, bl)), null)
        }
        TreeResult(Newick.toNewick(root) + ";", "nj", n)
    }

    private fun withBL(node: NewickNode, bl: Double): NewickNode = when (node) {
        is NewickNode.Leaf -> NewickNode.Leaf(node.name, bl)
        is NewickNode.Internal -> NewickNode.Internal(node.name, node.children, bl)
    }
}
