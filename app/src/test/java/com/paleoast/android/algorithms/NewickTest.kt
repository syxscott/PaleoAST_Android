package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * NewickTest — Newick 解析 + 序列化 (Round-trip)
 *
 * 验证解析与序列化对称性, 不依赖 Python 参考
 */
class NewickTest {

    @Test
    fun parse_simple_pair() {
        val trees = Newick.parse("(A,B);")
        assertEquals(1, trees.size)
        assertEquals(2, trees[0].leaves().size)
        assertEquals("A", trees[0].leaves()[0].name)
        assertEquals("B", trees[0].leaves()[1].name)
    }

    @Test
    fun parse_three_taxa_balanced() {
        val trees = Newick.parse("((A,B),C);")
        assertEquals(1, trees.size)
        val root = trees[0]
        assertEquals(3, root.leaves().size)
        // 1 root + 1 internal + 3 leaves = 5
        assertEquals(5, root.countNodes())
        // maxDepth 是边数: root → left → leaf = 2
        assertEquals(2, root.maxDepth())
    }

    @Test
    fun parse_with_branch_lengths() {
        val trees = Newick.parse("(A:0.1,B:0.2):0.5;")
        assertEquals(1, trees.size)
        val root = trees[0] as NewickNode.Internal
        assertEquals(0.5, root.branchLength!!, 1e-9)
        val leaves = root.leaves()
        assertEquals(0.1, (leaves[0] as NewickNode.Leaf).branchLength!!, 1e-9)
        assertEquals(0.2, (leaves[1] as NewickNode.Leaf).branchLength!!, 1e-9)
    }

    @Test
    fun parse_with_internal_name() {
        val trees = Newick.parse("((A,B)Internal,C);")
        assertEquals(1, trees.size)
        val root = trees[0] as NewickNode.Internal
        assertEquals(2, root.children.size)
        val left = root.children[0] as NewickNode.Internal
        assertEquals("Internal", left.name)
    }

    @Test
    fun parse_quoted_label() {
        val trees = Newick.parse("('A B',C);")
        assertEquals(1, trees.size)
        val leaves = trees[0].leaves()
        assertEquals("A B", leaves[0].name)
    }

    @Test
    fun parse_quoted_label_with_escaped_quote() {
        // "A'B" → 'A''B' in Newick
        val trees = Newick.parse("('A''B',C);")
        assertEquals(1, trees.size)
        assertEquals("A'B", trees[0].leaves()[0].name)
    }

    @Test
    fun parse_comment_in_branch() {
        val trees = Newick.parse("(A[comment1]:0.1,B:0.2);")
        assertEquals(1, trees.size)
        val a = trees[0].leaves()[0]
        assertEquals("comment1", a.comment)
    }

    @Test
    fun parse_multiple_trees() {
        val trees = Newick.parse("(A,B);\n((A,B),C);")
        assertEquals(2, trees.size)
        assertEquals(2, trees[0].leaves().size)
        assertEquals(3, trees[1].leaves().size)
    }

    @Test
    fun parse_invalid_throws() {
        try {
            Newick.parse("((A,B);")
            assertTrue("should have thrown", false)
        } catch (e: IllegalArgumentException) {
            assertTrue(true)
        }
    }

    @Test
    fun parse_empty_throws() {
        try {
            Newick.parse("")
            assertTrue("should have thrown", false)
        } catch (e: IllegalArgumentException) {
            assertTrue(true)
        }
    }

    @Test
    fun toNewick_round_trip_preserves_topology() {
        val orig = "((A:0.1,B:0.2):0.3,C:0.4);"
        val trees = Newick.parse(orig)
        val out = Newick.toNewick(trees[0])
        // Reparse and compare
        val trees2 = Newick.parse(out)
        assertEquals(trees[0].leaves().size, trees2[0].leaves().size)
        // Leaves in same order
        for (i in trees[0].leaves().indices) {
            assertEquals(trees[0].leaves()[i].name, trees2[0].leaves()[i].name)
        }
    }

    @Test
    fun toNewick_no_branch_lengths() {
        val trees = Newick.parse("(A,B);")
        val out = Newick.toNewick(trees[0], includeBranchLengths = false)
        assertEquals("(A,B);", out)
    }

    @Test
    fun leaf_count_and_max_depth() {
        val trees = Newick.parse("(((A,B),C),(D,E));")
        assertEquals(5, trees[0].leaves().size)
        assertEquals(3, trees[0].maxDepth())
        // 5 leaves + 4 internal = 9 nodes
        assertEquals(9, trees[0].countNodes())
    }
}
