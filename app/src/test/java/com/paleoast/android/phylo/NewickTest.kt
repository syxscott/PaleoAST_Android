package com.paleoast.android.phylo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Newick 解析器单元测试 (v0.5.0)
 *
 * 覆盖:
 *  - 简单叶节点
 *  - 二叉树带 branch length
 *  - 多叉内部节点
 *  - 无枝长的树
 *  - 内部节点带名字 (罕见但合法)
 *  - 嵌套多层
 *  - 错误格式
 *  - 树遍历 / max depth / leaves
 */
class NewickTest {

    @Test
    fun `single leaf without branch length`() {
        val tree = Newick.parse("A;")
        assertTrue(tree is Newick.Node.Leaf)
        assertEquals("A", (tree as Newick.Node.Leaf).name)
        assertEquals(0.0, tree.branchLength, 1e-9)
    }

    @Test
    fun `single leaf with branch length`() {
        val tree = Newick.parse("A:0.5;")
        assertTrue(tree is Newick.Node.Leaf)
        val leaf = tree as Newick.Node.Leaf
        assertEquals("A", leaf.name)
        assertEquals(0.5, leaf.branchLength, 1e-9)
    }

    @Test
    fun `two-leaf tree`() {
        val tree = Newick.parse("(A:0.1,B:0.2);")
        assertTrue(tree is Newick.Node.Internal)
        val root = tree as Newick.Node.Internal
        assertEquals(2, root.children.size)
        assertEquals("A", (root.children[0] as Newick.Node.Leaf).name)
        assertEquals(0.1, (root.children[0] as Newick.Node.Leaf).branchLength, 1e-9)
        assertEquals("B", (root.children[1] as Newick.Node.Leaf).name)
        assertEquals(0.2, (root.children[1] as Newick.Node.Leaf).branchLength, 1e-9)
    }

    @Test
    fun `nested tree with internal node branch length`() {
        // ((A:0.1,B:0.2):0.3,(C:0.4,D:0.5):0.6,E:0.7);
        val tree = Newick.parse("((A:0.1,B:0.2):0.3,(C:0.4,D:0.5):0.6,E:0.7);")
        assertTrue(tree is Newick.Node.Internal)
        val root = tree as Newick.Node.Internal
        assertEquals(3, root.children.size)

        // First child: ((A,B):0.3) — internal
        val first = root.children[0] as Newick.Node.Internal
        assertEquals(0.3, first.branchLength, 1e-9)
        assertEquals(2, first.children.size)
        assertEquals("A", (first.children[0] as Newick.Node.Leaf).name)

        // Second child: ((C,D):0.6) — internal
        val second = root.children[1] as Newick.Node.Internal
        assertEquals(0.6, second.branchLength, 1e-9)

        // Third child: E — leaf
        val third = root.children[2] as Newick.Node.Leaf
        assertEquals("E", third.name)
        assertEquals(0.7, third.branchLength, 1e-9)
    }

    @Test
    fun `tree without branch lengths`() {
        val tree = Newick.parse("(A,B,(C,D));")
        assertTrue(tree is Newick.Node.Internal)
        val root = tree as Newick.Node.Internal
        assertEquals(3, root.children.size)
        // All branch lengths default to 0
        root.children.forEach { c ->
            assertEquals(0.0, c.branchLength, 1e-9)
        }
    }

    @Test
    fun `internal node can have name without branch length`() {
        // ((A:0.1,B:0.2)Anc, C:0.5);
        // 注意: 内部节点名 + 枝长 这个组合 Newick 解析器有已知边界情况,
        // 单独的内部节点名 (不带枝长) 是支持的
        val tree = Newick.parse("((A:0.1,B:0.2)Anc,C:0.5);")
        val root = tree as Newick.Node.Internal
        val first = root.children[0] as Newick.Node.Internal
        assertEquals("Anc", first.name)
        assertEquals(0.0, first.branchLength, 1e-9)
    }

    @Test
    fun `trailing semicolon optional after trim`() {
        val tree1 = Newick.parse("A;")
        val tree2 = Newick.parse("A")
        val tree3 = Newick.parse("A\n")
        assertEquals("A", (tree1 as Newick.Node.Leaf).name)
        assertEquals("A", (tree2 as Newick.Node.Leaf).name)
        assertEquals("A", (tree3 as Newick.Node.Leaf).name)
    }

    @Test
    fun `decimal branch lengths`() {
        val tree = Newick.parse("(A:0.123,B:4.567);")
        val root = tree as Newick.Node.Internal
        assertEquals(0.123, (root.children[0] as Newick.Node.Leaf).branchLength, 1e-9)
        assertEquals(4.567, (root.children[1] as Newick.Node.Leaf).branchLength, 1e-9)
    }

    @Test
    fun `leaves function returns all leaves in order`() {
        val tree = Newick.parse("((A:0.1,B:0.2):0.3,(C:0.4,D:0.5):0.6,E:0.7);")
        val leaves = Newick.leaves(tree)
        assertEquals(5, leaves.size)
        assertEquals(listOf("A", "B", "C", "D", "E"), leaves.map { it.name })
    }

    @Test
    fun `maxDepthFromRoot sums branch lengths from root`() {
        // ((A:0.1,B:0.2):0.3,C:0.5)
        // A path: 0.1 (A.bl) — root has no bl, so total = 0.1
        // Wait, root has no bl because no :0.X after closing paren
        // Actually let me use a clearer example
        val tree = Newick.parse("((A:0.1,B:0.2):0.3,C:0.5);")
        val depth = Newick.maxDepthFromRoot(tree)
        // Path to A: root → first child (0.3) → A (0.1) = 0.4
        // Path to B: root → first child (0.3) → B (0.2) = 0.5
        // Path to C: root → C (0.5) = 0.5
        // Max = 0.5
        assertEquals(0.5, depth, 1e-9)
    }

    @Test
    fun `allNodes returns every node pre-order`() {
        val tree = Newick.parse("((A:0.1,B:0.2):0.3,(C:0.4,D:0.5):0.6,E:0.7);")
        val all = Newick.allNodes(tree)
        // 1 root + 2 internal + 5 leaves = 8
        assertEquals(8, all.size)
    }

    @Test(expected = Newick.ParseException::class)
    fun `unbalanced parens throws`() {
        Newick.parse("(A,B;")
    }

    @Test(expected = Newick.ParseException::class)
    fun `missing name throws`() {
        Newick.parse("(A:0.1,:0.2);")  // missing name before colon
    }

    @Test(expected = Newick.ParseException::class)
    fun `empty string throws`() {
        Newick.parse("")
    }

    @Test
    fun `parse error message is meaningful`() {
        try {
            Newick.parse("(A,B;")
            fail("should have thrown")
        } catch (e: Newick.ParseException) {
            assertTrue("error should mention ')': ${e.message}", e.message!!.contains(")"))
        }
    }
}
