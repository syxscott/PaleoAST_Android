package com.paleoast.android.phylo

/**
 * Newick 解析器 — 把 Newick 格式字符串解析成树结构
 *
 * 支持格式:
 *  - ((A:0.1,B:0.2):0.3,(C:0.4,D:0.5):0.6,E:0.7);
 *  - (A,B,(C,D));
 *  - (A:0.1,B:0.2);
 *
 * 节点:
 *  - 内部节点: 有 children, branch length 可选
 *  - 叶节点: 名为 label, branch length 可选
 *
 * 注意: 不支持 nested labels (如 'A_name' 形式), 只支持简单标识符
 */
object Newick {

    sealed class Node {
        abstract val name: String
        abstract val branchLength: Double

        data class Leaf(
            override val name: String,
            override val branchLength: Double = 0.0,
        ) : Node()

        data class Internal(
            override val name: String,
            override val branchLength: Double = 0.0,
            val children: List<Node>,
        ) : Node()
    }

    class ParseException(message: String) : RuntimeException(message)

    /**
     * 解析 Newick 字符串
     * @throws ParseException 格式错误
     */
    fun parse(newick: String): Node {
        val cleaned = newick.trim().trimEnd(';', ' ', '\n', '\t')
        if (cleaned.isEmpty()) throw ParseException("empty newick")
        var pos = 0
        val root = parseNode(cleaned, Position(0).also { pos = 0 })
        // ignore trailing
        return root
    }

    private class Position(var i: Int)

    private fun parseNode(s: String, pos: Position): Node {
        if (pos.i >= s.length) throw ParseException("unexpected end of input")

        return if (s[pos.i] == '(') {
            // 内部节点: (child1, child2, ...)[:length][:name]
            pos.i++  // 跳过 '('
            val children = mutableListOf<Node>()
            // 第一个 child
            children.add(parseNode(s, pos))
            while (pos.i < s.length && s[pos.i] == ',') {
                pos.i++
                children.add(parseNode(s, pos))
            }
            if (pos.i >= s.length || s[pos.i] != ')') {
                throw ParseException("expected ')' at position ${pos.i}")
            }
            pos.i++  // 跳过 ')'

            // 可选: branch length
            var bl = 0.0
            if (pos.i < s.length && s[pos.i] == ':') {
                pos.i++
                bl = parseNumber(s, pos)
            }
            // 可选: name (内部节点名, 罕见但合法)
            val name = if (pos.i < s.length && s[pos.i].isLetterOrDigit() && !s.substring(pos.i).startsWith(",")) {
                parseName(s, pos)
            } else ""
            Node.Internal(name = name, branchLength = bl, children = children)
        } else {
            // 叶节点: name[:length]
            val name = parseName(s, pos)
            var bl = 0.0
            if (pos.i < s.length && s[pos.i] == ':') {
                pos.i++
                bl = parseNumber(s, pos)
            }
            Node.Leaf(name = name, branchLength = bl)
        }
    }

    private fun parseName(s: String, pos: Position): String {
        val start = pos.i
        while (pos.i < s.length && s[pos.i] !in "(),:;") {
            pos.i++
        }
        if (pos.i == start) throw ParseException("expected name at position $start")
        return s.substring(start, pos.i)
    }

    private fun parseNumber(s: String, pos: Position): Double {
        val start = pos.i
        while (pos.i < s.length && (s[pos.i].isDigit() || s[pos.i] == '.' || s[pos.i] == '-' || s[pos.i] == 'e' || s[pos.i] == 'E')) {
            pos.i++
        }
        if (pos.i == start) throw ParseException("expected number at position $start")
        return s.substring(start, pos.i).toDouble()
    }

    // =============================================================================
    // 树遍历 / 布局计算
    // =============================================================================

    /**
     * 后序遍历收集所有叶节点 (从左到右)
     */
    fun leaves(node: Node): List<Node.Leaf> = when (node) {
        is Node.Leaf -> listOf(node)
        is Node.Internal -> node.children.flatMap { leaves(it) }
    }

    /**
     * 计算树的最大深度 (从根到叶的最长路径, branch lengths 之和)
     * 用于 X 轴缩放
     */
    fun maxDepthFromRoot(node: Node, accum: Double = 0.0): Double = when (node) {
        is Node.Leaf -> accum + node.branchLength
        is Node.Internal -> node.children.maxOf { maxDepthFromRoot(it, accum + node.branchLength) }
    }

    /**
     * 收集所有节点, 用于画内部节点标记
     */
    fun allNodes(node: Node): List<Node> = when (node) {
        is Node.Leaf -> listOf(node)
        is Node.Internal -> listOf(node) + node.children.flatMap { allNodes(it) }
    }
}
