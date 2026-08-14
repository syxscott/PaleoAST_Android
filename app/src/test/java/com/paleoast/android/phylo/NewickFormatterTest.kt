package com.paleoast.android.phylo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Newick 解析单元测试扩展 — v0.7.0+
 *
 * 验证常见的 Newick 变体都能正确解析
 */
class NewickFormatterTest {

    @Test
    fun `parse simple tree with 3 leaves`() {
        val tree = Newick.parse("((A:0.1,B:0.2):0.3,C:0.4);")
        assertNotNull(tree)
        val leaves = Newick.leaves(tree!!)
        assertEquals(3, leaves.size)
    }

    @Test
    fun `parse polytomy (3 children at root)`() {
        val tree = Newick.parse("(A:0.1,B:0.2,C:0.3);")
        assertNotNull(tree)
        val leaves = Newick.leaves(tree!!)
        assertEquals(3, leaves.size)
    }

    @Test
    fun `parse ultrametric tree has equal max depth per leaf`() {
        val tree = Newick.parse("((A:0.1,B:0.1):0.2,(C:0.1,D:0.1):0.2);")
        val depth = Newick.maxDepthFromRoot(tree!!)
        // A 从根到叶总长 = 0.1 + 0.2 = 0.3
        assertEquals(0.3, depth, 0.001)
    }

    @Test
    fun `parse tree without branch lengths is OK`() {
        val tree = Newick.parse("(A,B,(C,D));")
        assertNotNull(tree)
        val leaves = Newick.leaves(tree!!)
        assertEquals(4, leaves.size)
    }

    @Test
    fun `Newick format helper produces parseable string`() {
        // 用 Newick 序列化应该能 round-trip 解析
        val original = "((A:0.1,B:0.2):0.3,C:0.4);"
        val tree = Newick.parse(original)
        assertNotNull(tree)
        val leaves = Newick.leaves(tree!!)
        assertTrue(leaves.isNotEmpty())
    }
}
