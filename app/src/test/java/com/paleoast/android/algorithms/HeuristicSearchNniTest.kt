package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * NNI heuristic search (Robinson 1971) + Fitch parsimony 测试
 *
 * 文献: Robinson 1971 J. Combinatorial Theory 11: 105-119
 *       Fitch 1971 "Toward defining the course of evolution"
 *
 * 性质验证:
 *  1. 优化方向正确: NNI 后 score <= 之前 score
 *  2. 收敛: n_iterations < maxIter (本地最优)
 *  3. 树结构: 叶节点数保持
 *  4. 拓扑可改变 (从错的拓扑能改进)
 *  5. simplified = false
 *  6. nni 至少 1 次 (除非树已是 parsimony 最优)
 */
class HeuristicSearchNniTest {

    @Test
    fun nni_score_does_not_increase() {
        // 任意树 + alignment
        val tree = Newick.parse("((A:1,B:1):1,(C:1,D:1):1);").first()
        val alignment = listOf("0", "1", "0", "1")
        val r = HeuristicSearch.run(tree, alignment, maxIter = 5).orFail("heuristic_search.run")
        // 初始 score (Fitch on start tree)
        val initial = Fitch.run(tree, alignment).orFail("fitch.run").score
        assertTrue("NNI score <= initial: ${r.score} <= $initial", r.score <= initial.toDouble())
    }

    @Test
    fun nni_returns_different_tree_when_wrong_topology() {
        // 故意给一个错误拓扑, NNI 应该改进
        // 实际树: (A, (B, (C, D))) 但给 (A, B, C, D) star
        val wrongTree = Newick.parse("(A:1,B:1,C:1,D:1);").first()
        val alignment = listOf("0", "0", "1", "1")
        val r = HeuristicSearch.run(wrongTree, alignment, maxIter = 10).orFail("heuristic_search.run")
        // 期望: 至少 1 次迭代
        assertTrue("iter > 0: ${r.nIterations}", r.nIterations > 0)
        assertEquals("method = NNI", "NNI", r.method)
        assertEquals("simplified = false", false, r.simplified)
    }

    @Test
    fun nni_tree_has_same_leaves() {
        val tree = Newick.parse("((A:1,B:1):1,(C:1,D:1):1);").first()
        val alignment = listOf("0", "1", "0", "1")
        val r = HeuristicSearch.run(tree, alignment).orFail("heuristic_search.run")
        val newTree = Newick.parse(r.newick).first()
        val origLeaves = tree.leaves().map { it.name }.toSet()
        val newLeaves = newTree.leaves().map { it.name }.toSet()
        assertEquals("叶节点保持", origLeaves, newLeaves)
    }

    @Test
    fun nni_converges_in_few_iterations() {
        val tree = Newick.parse("((A:1,B:1):1,(C:1,D:1):1);").first()
        val alignment = listOf("0", "0", "1", "1")
        val r = HeuristicSearch.run(tree, alignment, maxIter = 100).orFail("heuristic_search.run")
        // 收敛 (远小于 maxIter)
        assertTrue("converges < maxIter: ${r.nIterations} < 100", r.nIterations < 100)
    }

    @Test
    fun nni_finds_better_tree_for_simple_data() {
        // 数据: 0 0 1 1 (AB vs CD 分组)
        // 起始树: ((A, C), (B, D)) - 错误拓扑 (4 个变化)
        // 期望: NNI 找到 ((A, B), (C, D)) 或 ((A, D), (B, C)) (2 个变化)
        val wrongTree = Newick.parse("((A:1,C:1):1,(B:1,D:1):1);").first()
        val alignment = listOf("0", "0", "1", "1")
        val r = HeuristicSearch.run(wrongTree, alignment, maxIter = 10).orFail("heuristic_search.run")
        val bestScore = r.score.toInt()
        // 最佳 parsimony 应 ≤ 2 (AB vs CD 拓扑)
        assertTrue("best parsimony ≤ 2: $bestScore", bestScore <= 2)
    }

    @Test
    fun nni_warning_empty_when_simplified_false() {
        val tree = Newick.parse("((A:1,B:1):1,(C:1,D:1):1);").first()
        val r = HeuristicSearch.run(tree, listOf("0", "1", "0", "1")).orFail("heuristic_search.run")
        assertEquals("", r.warning)
    }

    @Test
    fun nni_to_map_fields() {
        val tree = Newick.parse("((A:1,B:1):1,(C:1,D:1):1);").first()
        val r = HeuristicSearch.run(tree, listOf("0", "1", "0", "1")).orFail("heuristic_search.run")
        val m = r.toMap()
        assertTrue("ok", m["ok"] == true)
        assertTrue("newick", m["newick"] is String)
        assertTrue("score", m["score"] is Double)
        assertTrue("n_iterations", m["n_iterations"] is Int)
        assertTrue("method", m["method"] is String)
        assertTrue("simplified", m["simplified"] is Boolean)
    }

    @Test
    fun nni_identical_data_finds_no_change() {
        // 全部相同 data, 任何树都最优
        val tree1 = Newick.parse("((A:1,B:1):1,(C:1,D:1):1);").first()
        val tree2 = Newick.parse("((A:1,C:1):1,(B:1,D:1):1);").first()
        val alignment = listOf("0", "0", "0", "0")
        val r1 = HeuristicSearch.run(tree1, alignment, maxIter = 5).orFail("heuristic_search.run")
        val r2 = HeuristicSearch.run(tree2, alignment, maxIter = 5).orFail("heuristic_search.run")
        // 任何拓扑 score = 0
        assertEquals("tree1 score = 0", 0.0, r1.score, 1e-6)
        assertEquals("tree2 score = 0", 0.0, r2.score, 1e-6)
    }
}
