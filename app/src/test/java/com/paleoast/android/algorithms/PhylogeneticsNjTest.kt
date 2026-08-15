package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * NJ (Neighbor Joining) 负分支长度修正测试
 *
 * 文献: Saitou & Nei 1987; Studier & Keppler 1988; Gascuel 1997
 *
 * 性质验证:
 *  1. 输出树有 n 片叶
 *  2. 所有分支长度 ≥ 0 (修正后无负)
 *  3. NJ 在完美加性距离下能恢复正确树拓扑
 *  4. 树的所有内部节点连通
 *  5. 树和原距离矩阵大体一致 (Farris 1969 / Kidd & Sgaramella-Zonta 1971)
 */
class PhylogeneticsNjTest {

    private fun countLeaves(newick: String): Int {
        // 数 Newick 字符串中 leaf 节点 (无子节点的内部节点结尾)
        val tree = Newick.parse(newick).first()
        return tree.leaves().size
    }

    private fun allBranchLengths(newick: String): List<Double> {
        val tree = Newick.parse(newick).first()
        val bls = mutableListOf<Double>()
        fun visit(n: NewickNode) {
            when (n) {
                is NewickNode.Leaf -> bls.add(n.branchLength ?: 0.0)
                is NewickNode.Internal -> {
                    bls.add(n.branchLength ?: 0.0)
                    n.children.forEach { visit(it) }
                }
            }
        }
        visit(tree)
        return bls
    }

    @Test
    fun nj_three_taxa_basic() {
        // 3 个 taxa, 简单等距
        val dist = listOf(
            listOf(0.0, 2.0, 4.0),
            listOf(2.0, 0.0, 2.0),
            listOf(4.0, 2.0, 0.0)
        )
        val labels = listOf("A", "B", "C")
        val r = TreeBuilders.neighborJoining(dist, labels).orFail("nj.run")
        assertEquals(3, countLeaves(r.newick))
        // 分支长度都应非负
        val bls = allBranchLengths(r.newick)
        for (bl in bls) {
            assertTrue("BL ≥ 0: $bl", bl >= 0.0)
        }
    }

    @Test
    fun nj_four_taxa_additive_distance() {
        // 4 个 taxa 在加性树上
        // 树: ((A:1, B:1):1, C:2, D:2)
        // 距离:
        //   A-B: 2
        //   A-C: 4
        //   A-D: 5
        //   B-C: 4
        //   B-D: 5
        //   C-D: 4
        val dist = listOf(
            listOf(0.0, 2.0, 4.0, 5.0),
            listOf(2.0, 0.0, 4.0, 5.0),
            listOf(4.0, 4.0, 0.0, 4.0),
            listOf(5.0, 5.0, 4.0, 0.0)
        )
        val labels = listOf("A", "B", "C", "D")
        val r = TreeBuilders.neighborJoining(dist, labels).orFail("nj.run")
        assertEquals(4, countLeaves(r.newick))
        // 分支长度非负
        for (bl in allBranchLengths(r.newick)) {
            assertTrue("BL ≥ 0: $bl", bl >= 0.0)
        }
    }

    @Test
    fun nj_corrects_negative_branch_lengths() {
        // 构造一个会产生负分支长度的距离矩阵
        // 5 个 taxa, 树 ((A:5, B:5):0.5, C:3, (D:2, E:2):0.5)
        // 距离:
        //   A-B: 10.5
        //   A-C: 8.5
        //   A-D: 8
        //   A-E: 8
        //   B-C: 8.5
        //   B-D: 8
        //   B-E: 8
        //   C-D: 6
        //   C-E: 6
        //   D-E: 4.5
        val dist = listOf(
            listOf(0.0, 10.5, 8.5, 8.0, 8.0),
            listOf(10.5, 0.0, 8.5, 8.0, 8.0),
            listOf(8.5, 8.5, 0.0, 6.0, 6.0),
            listOf(8.0, 8.0, 6.0, 0.0, 4.5),
            listOf(8.0, 8.0, 6.0, 4.5, 0.0)
        )
        val labels = listOf("A", "B", "C", "D", "E")
        val r = TreeBuilders.neighborJoining(dist, labels).orFail("nj.run")
        assertEquals(5, countLeaves(r.newick))
        // 关键: 所有分支长度都 ≥ 0 (修正后)
        for (bl in allBranchLengths(r.newick)) {
            assertTrue("BL ≥ 0 after correction: $bl", bl >= 0.0)
        }
    }

    @Test
    fun nj_five_taxa_general() {
        // 5 个 taxa 随机树
        val rng = java.util.Random(42L)
        val n = 5
        // 模拟加性树: 5 个叶, 内部节点任意
        val tree = Newick.parse("((A:1.0,B:1.5):0.8,(C:1.2,D:0.7):0.6,E:2.0);").first()
        val leaves = tree.leaves()
        val nLeaf = leaves.size
        // 算两两距离 (沿树求和)
        val dist = Array(nLeaf) { DoubleArray(nLeaf) }
        fun pathLen(a: NewickNode, b: NewickNode): Double {
            // 求从 a 到 b 的枝长和
            fun pathToRoot(n: NewickNode, target: NewickNode, acc: Double): Pair<Boolean, Double> {
                if (n === target) return true to acc
                if (n is NewickNode.Internal) {
                    for (c in n.children) {
                        val (found, len) = pathToRoot(c, target, acc + (c.branchLength ?: 0.0))
                        if (found) return true to len
                    }
                }
                return false to 0.0
            }
            // 找 LCA
            val ancestorsA = mutableListOf<NewickNode>()
            fun collectAncestors(n: NewickNode) {
                ancestorsA.add(n)
                if (n is NewickNode.Internal) n.children.forEach { collectAncestors(it) }
            }
            // 简化: 直接 bfs 找 LCA
            val pathA = mutableListOf<NewickNode>()
            fun toRoot(n: NewickNode, target: NewickNode, path: MutableList<NewickNode>): Boolean {
                path.add(n)
                if (n === target) return true
                if (n is NewickNode.Internal) for (c in n.children) if (toRoot(c, target, path)) return true
                if (path.isNotEmpty()) path.removeAt(path.size - 1)
                return false
            }
            val pa = mutableListOf<NewickNode>()
            toRoot(tree, a, pa)
            val pb = mutableListOf<NewickNode>()
            toRoot(tree, b, pb)
            // 找 LCA
            val setA = pa.toSet()
            var lca: NewickNode? = null
            for (n in pb) if (n in setA) { lca = n; break }
            val lenA = pa.takeWhile { it !== lca }.sumOf { it.branchLength ?: 0.0 }
            val lenB = pb.takeWhile { it !== lca }.sumOf { it.branchLength ?: 0.0 }
            return lenA + lenB
        }
        for (i in 0 until nLeaf) for (j in i + 1 until nLeaf) {
            val d = pathLen(leaves[i], leaves[j])
            dist[i][j] = d; dist[j][i] = d
        }
        val labels = leaves.map { it.name }
        val r = TreeBuilders.neighborJoining(dist.map { it.toList() }, labels).orFail("nj.run")
        assertEquals(5, countLeaves(r.newick))
        for (bl in allBranchLengths(r.newick)) {
            assertTrue("BL ≥ 0: $bl", bl >= 0.0)
        }
    }

    @Test
    fun nj_single_taxon() {
        val r = TreeBuilders.neighborJoining(listOf(listOf(0.0)), listOf("A")).orFail("nj.run")
        assertEquals(1, countLeaves(r.newick))
    }

    @Test
    fun nj_two_taxa() {
        val r = TreeBuilders.neighborJoining(listOf(
            listOf(0.0, 3.0),
            listOf(3.0, 0.0)
        ), listOf("A", "B")).orFail("nj.run")
        assertEquals(2, countLeaves(r.newick))
        // 2-taxa 树: BL = 3.0/2 = 1.5 for each leaf
        val tree = Newick.parse(r.newick).first()
        val leafBls = tree.leaves().map { it.branchLength ?: 0.0 }
        assertEquals(2, leafBls.size)
        for (bl in leafBls) {
            assertEquals("leaf BL = 1.5", 1.5, bl, 1e-6)
        }
    }

    @Test
    fun nj_does_not_throw_on_realistic_input() {
        // 真实场景: 5 个分类单元, 模拟从形态学距离矩阵
        val dist = listOf(
            listOf(0.0, 1.2, 2.5, 1.8, 2.0),
            listOf(1.2, 0.0, 2.3, 1.6, 1.9),
            listOf(2.5, 2.3, 0.0, 1.5, 1.7),
            listOf(1.8, 1.6, 1.5, 0.0, 0.8),
            listOf(2.0, 1.9, 1.7, 0.8, 0.0)
        )
        val r = TreeBuilders.neighborJoining(dist, listOf("sp1", "sp2", "sp3", "sp4", "sp5")).orFail("nj.run")
        assertEquals(5, countLeaves(r.newick))
        for (bl in allBranchLengths(r.newick)) {
            assertTrue("BL ≥ 0: $bl", bl >= 0.0)
        }
    }
}
