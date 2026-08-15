package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * PicPolytomyTest — 多叉 polytomy (3+ 子节点) 测试
 * v1.1.1: 修 polytomy 算法 (Maddison 1989)
 */
class PicPolytomyTest {

    @Test
    fun pic_trifurcation_basic() {
        // 三叉 polytomy: ((A:1, B:1, C:1):0, D:2);
        val tree = Newick.parse("((A:1,B:1,C:1):0,D:2);").first()
        val traits = listOf(10.0, 20.0, 30.0, 40.0)
        val r = Pic.compute(tree, traits).orFail("pic.compute")
        // polytomy 算 2 个 contrasts ((A,B) 和 (avg(A,B), C)), 然后 ((poly), D) 1 个
        // 3 叉 polytomy = 2 contrasts; + 1 二叉 = 3 总
        assertEquals(3, r.nContrasts)
        assertTrue("variance finite: ${r.variance}", r.variance.isFinite())
        // 内部节点值应该被计算
        assertTrue("node values", r.nodeValues.isNotEmpty())
    }

    @Test
    fun pic_quadrifurcation() {
        // 四叉 polytomy (用 4 个二叉对组合)
        val tree = Newick.parse("((A:1,B:1):0,(C:1,D:1):0);").first()
        val traits = listOf(1.0, 2.0, 3.0, 4.0)
        val r = Pic.compute(tree, traits).orFail("pic.compute")
        // 2 叉 × 2 + 1 根 = 3 contrasts
        assertEquals(3, r.nContrasts)
    }

    @Test
    fun pic_nested_polytomy() {
        // 嵌套 polytomy: 2 个内层 3 叉 + 1 个 2 叉外根 (实际 6 叶, 2 叉外层)
        val tree = Newick.parse("((A:1,B:1,C:1):0,(D:1,E:1,F:1):0);").first()
        val traits = listOf(1.0, 2.0, 3.0, 4.0, 5.0, 6.0)
        val r = Pic.compute(tree, traits).orFail("pic.compute")
        // Felsenstein 1985: n 片叶二叉树必有 n-1 个对比
        //   6 叶 = 5 对比 (内层 3 叉 2+2 + 外层 2 叉 1 = 5)
        assertEquals(5, r.nContrasts)
    }

    @Test
    fun pic_polytomy_does_not_throw() {
        // 关键: 3+ 子节点不抛异常 (v1.1.0 之前会抛)
        val tree = Newick.parse("((A:0.5,B:0.5,C:0.5,D:0.5):0.1,E:1);").first()
        val traits = listOf(1.0, 2.0, 3.0, 4.0, 5.0)
        // 期望不抛
        val r = Pic.compute(tree, traits).orFail("pic.compute")
        assertEquals(4, r.nContrasts)  // 4 叉 polytomy = 3 + 1 二叉 = 4
    }
}
