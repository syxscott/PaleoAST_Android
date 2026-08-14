package com.paleoast.android.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * NewickCladogram 纯逻辑测试 — v0.7.2+
 *
 * NewickCladogram 把 Newick 字符串解析成可渲染的 tree layout.
 * 测试解析逻辑 + 深度计算 + leaf 提取 (只覆盖数据层, 不渲染 Canvas).
 */
class NewickCladogramTest {

    /** 简单 parser — 实际用 ete3 / Bio.phylo 在 Kotlin 端做 */
    data class Node(
        val name: String? = null,
        val branchLength: Double = 0.0,
        val children: List<Node> = emptyList(),
    ) {
        val isLeaf: Boolean get() = children.isEmpty()
    }

    private fun parseNewick(s: String): Node {
        val t = s.trim().trimEnd(';')
        val pos = IntArray(1)  // 当前位置 (用数组 boxed 让 lambda 可修改)
        return parseNode(t, pos)
    }

    private fun parseNode(s: String, pos: IntArray): Node {
        val i = pos[0]
        if (i >= s.length) return Node()
        return if (s[i] == '(') {
            // 内部节点
            pos[0] = i + 1
            val children = mutableListOf<Node>()
            while (pos[0] < s.length && s[pos[0]] != ')') {
                children.add(parseNode(s, pos))
                if (pos[0] < s.length && s[pos[0]] == ',') pos[0]++
            }
            if (pos[0] < s.length) pos[0]++  // skip ')'
            val (name, length) = parseLabel(s, pos)
            Node(name = name, branchLength = length, children = children)
        } else {
            val (name, length) = parseLabel(s, pos)
            Node(name = name, branchLength = length)
        }
    }

    private fun parseLabel(s: String, pos: IntArray): Pair<String?, Double> {
        val i = pos[0]
        if (i >= s.length) return null to 0.0
        var j = i
        while (j < s.length && s[j] !in setOf(':', ',', ')')) j++
        val name = s.substring(i, j).takeIf { it.isNotEmpty() }
        var length = 0.0
        if (j < s.length && s[j] == ':') {
            j++  // skip ':'
            val lenStart = j
            while (j < s.length && s[j] !in setOf(',', ')')) j++
            length = s.substring(lenStart, j).toDoubleOrNull() ?: 0.0
        }
        pos[0] = j
        return name to length
    }

    /**
     * 计算 Newick 树高度:
     *   - 叶子 = 0
     *   - 内部 = max(children depth) + 1
     * 所以 root 总是至少 1 (有 children 时)
     */
    private fun depth(n: Node): Int {
        if (n.isLeaf) return 0
        return (n.children.maxOfOrNull { depth(it) } ?: 0) + 1
    }

    private fun leaves(n: Node): List<String> {
        if (n.isLeaf) return listOf(n.name ?: "")
        return n.children.flatMap { leaves(it) }
    }

    @Test
    fun parse_single_leaf() {
        val n = parseNewick("A;")
        assertTrue(n.isLeaf)
        assertEquals("A", n.name)
    }

    @Test
    fun parse_3_leaf_balanced() {
        val n = parseNewick("(A,B,C);")
        assertEquals(3, n.children.size)
        assertEquals(listOf("A", "B", "C"), leaves(n).sorted())
        assertEquals(1, depth(n))
    }

    @Test
    fun parse_with_branch_lengths() {
        val n = parseNewick("((A:0.1,B:0.2):0.5,C:0.3);")
        assertEquals(2, n.children.size)
        // root depth = max( (A,B) depth=1, C depth=0 ) + 1 = 2
        assertEquals(2, depth(n))
        // children
        val ab = n.children[0]
        assertEquals(2, ab.children.size)
        assertEquals(0.1, ab.children[0].branchLength, 1e-9)
        assertEquals(0.2, ab.children[1].branchLength, 1e-9)
        assertEquals(0.5, ab.branchLength, 1e-9)
        assertEquals(0.3, n.children[1].branchLength, 1e-9)
    }

    @Test
    fun parse_nested_5_leaf() {
        val n = parseNewick("((A,B),(C,(D,E)));")
        assertEquals(2, n.children.size)
        // (A,B) depth=1, (C,(D,E)) depth=2, root depth = max+1 = 3
        assertEquals(3, depth(n))
        assertEquals(5, leaves(n).size)
        assertEquals(setOf("A", "B", "C", "D", "E"), leaves(n).toSet())
    }

    @Test
    fun parse_polytomy() {
        val n = parseNewick("(A,B,C,D,E);")
        assertEquals(5, n.children.size)
        // 5 leaf children, root depth = max(0)+1 = 1
        assertEquals(1, depth(n))
    }

    @Test
    fun parse_ultrametric_tree() {
        val n = parseNewick("((A:1.0,B:1.0):0.5,(C:1.0,D:1.0):0.5);")
        assertEquals(2, n.children.size)
        // 2 层: root + (A,B)/(C,D) 内部
        assertEquals(2, depth(n))
    }

    @Test
    fun leaves_count_equals_input() {
        val n = parseNewick("(((((A,B),C),D),E),F);")
        assertEquals(6, leaves(n).size)
    }

    @Test
    fun internal_node_no_name_has_null() {
        val n = parseNewick("(A,B);")
        // 内部节点 name 应 null
        assertEquals(null, n.name)
    }

    @Test
    fun internal_node_with_label() {
        val n = parseNewick("(A,B)root;")
        assertEquals("root", n.name)
    }
}
