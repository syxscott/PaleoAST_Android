// ============================================================================
// ALGORITHM: Newick 树解析 (New Hampshire format, Felsenstein 1985)
// ============================================================================
// 数学: (A:0.1,B:0.2,(C:0.3,D:0.4):0.5);  嵌套括号 + 枝长 + 标签
// 文献: Felsenstein 1985; Olsen 1990
// 验证: vs R ape::read.tree (R-baseline 已对拍 leaf 数)
// 局限: NHX (New Hampshire eXtended) 注释未支持; branch length 必须数字
// ============================================================================

package com.paleoast.android.algorithms

import java.io.BufferedReader
import java.io.FileReader
import java.io.IOException

/**
 * Newick — 简约 Newick 格式树解析器 + 序列化
 *
 * 替代 paleoast.parsers.newick_parser (Python)
 *
 * 支持:
 *  - 嵌套括号: ((A,B),C);
 *  - 内部节点 / 叶节点 label: (A:0.1, B:0.2)Internal:0.5;
 *  - 分支长度 : 浮点数, 缺省 = null
 *  - 注释 [text] (在 label 周围)
 *  - 单引号 / 双引号 label
 *  - 空白容忍
 *
 * Node 类型:
 *  - Leaf(name, branchLength, comment?)
 *  - Internal(name, children, branchLength, comment?)
 */
sealed class NewickNode {
    abstract val name: String?
    abstract val branchLength: Double?
    var comment: String? = null

    data class Leaf(
        override val name: String,
        override val branchLength: Double? = null,
    ) : NewickNode()

    data class Internal(
        override val name: String?,
        val children: List<NewickNode>,
        override val branchLength: Double? = null,
    ) : NewickNode()

    /** 叶节点列表 (左 → 右) */
    fun leaves(): List<Leaf> {
        val out = mutableListOf<Leaf>()
        fun walk(n: NewickNode) {
            when (n) {
                is Leaf -> out.add(n)
                is Internal -> n.children.forEach { walk(it) }
            }
        }
        walk(this)
        return out
    }

    /** 根到叶的最大深度 (边数, 0-based: 单叶节点 = 0) */
    fun maxDepth(): Int {
        return when (this) {
            is Leaf -> 0
            is Internal -> 1 + (children.maxOfOrNull { it.maxDepth() } ?: 0)
        }
    }

    /** 节点总数 (含内部 + 叶) */
    fun countNodes(): Int = when (this) {
        is Leaf -> 1
        is Internal -> 1 + children.sumOf { it.countNodes() }
    }
}

object Newick {

    /**
     * 解析 Newick 文本 (允许多棵树, 末尾 ; 分隔)
     * @return List of NewickNode (每棵树)
     * @throws IllegalArgumentException 解析错误 (位置信息)
     */
    fun parse(text: String): List<NewickNode> {
        val parser = NewickParser(text)
        val trees = mutableListOf<NewickNode>()
        while (parser.hasMore()) {
            parser.skipWhitespaceAndSemicolons()
            if (!parser.hasMore()) break
            trees.add(parser.parseTree() ?: throw IllegalArgumentException(
                "Empty subtree at position ${parser.pos}"
            ))
            parser.skipWhitespaceAndSemicolons()
        }
        if (trees.isEmpty()) throw IllegalArgumentException("No tree found in input")
        return trees
    }

    fun parseFile(filePath: String): List<NewickNode> {
        BufferedReader(FileReader(filePath)).use { br ->
            val text = br.readText()
            return parse(text)
        }
    }

    /** 序列化为 Newick 字符串 (含 ; 结尾) */
    fun toNewick(node: NewickNode, includeBranchLengths: Boolean = true): String {
        val sb = StringBuilder()
        fun write(n: NewickNode) {
            when (n) {
                is NewickNode.Leaf -> {
                    sb.append(quoteLabel(n.name))
                    if (includeBranchLengths && n.branchLength != null) {
                        sb.append(":").append(formatDouble(n.branchLength))
                    }
                }
                is NewickNode.Internal -> {
                    sb.append("(")
                    n.children.forEachIndexed { i, c ->
                        if (i > 0) sb.append(",")
                        write(c)
                    }
                    sb.append(")")
                    if (!n.name.isNullOrEmpty()) sb.append(quoteLabel(n.name))
                    if (includeBranchLengths && n.branchLength != null) {
                        sb.append(":").append(formatDouble(n.branchLength))
                    }
                }
            }
        }
        write(node)
        sb.append(";")
        return sb.toString()
    }

    private fun quoteLabel(label: String): String {
        // 含特殊字符时加单引号
        return if (label.matches(Regex("[A-Za-z0-9_.-]+"))) label
        else "'" + label.replace("'", "''") + "'"
    }

    private fun formatDouble(d: Double): String {
        // 简洁: 整数无小数点, 浮点保留 6 位
        return if (d == d.toLong().toDouble()) d.toLong().toString()
        else "%.6f".format(d).trimEnd('0').trimEnd('.')
    }
}

// === Parser =============================================================

private class NewickParser(val text: String) {
    var pos = 0

    fun hasMore(): Boolean = pos < text.length

    fun skipWhitespaceAndSemicolons() {
        while (pos < text.length && (text[pos].isWhitespace() || text[pos] == ';')) pos++
    }

    fun skipWhitespace() {
        while (pos < text.length && text[pos].isWhitespace()) pos++
    }

    fun peek(): Char? = if (pos < text.length) text[pos] else null

    fun expect(c: Char) {
        if (peek() != c) throw IllegalArgumentException(
            "Expected '$c' at position $pos, got '${peek()}'"
        )
        pos++
    }

    fun parseTree(): NewickNode? {
        skipWhitespace()
        if (peek() == null || peek() == ';' || peek() == ',' || peek() == ')') return null
        return parseSubtree()
    }

    /** 解析一个子树 (subtree = group | leaf) */
    fun parseSubtree(): NewickNode {
        skipWhitespace()
        return if (peek() == '(') parseInternal() else parseLeaf()
    }

    private fun parseInternal(): NewickNode {
        expect('(')
        val children = mutableListOf<NewickNode>()
        skipWhitespace()
        if (peek() != ')') {
            while (true) {
                children.add(parseSubtree())
                skipWhitespace()
                if (peek() == ',') { pos++; skipWhitespace() } else break
            }
        }
        expect(')')
        val (name, branchLength, comment) = parseLabelAndLength()
        return NewickNode.Internal(name, children, branchLength).also { it.comment = comment }
    }

    private fun parseLeaf(): NewickNode {
        val (name, branchLength, comment) = parseLabelAndLength()
        return NewickNode.Leaf(name ?: "", branchLength).also { it.comment = comment }
    }

    /**
     * 解析 label [: branchLength] [# comment]
     * label 可被单/双引号包裹, 也可裸 (非括号/逗号/冒号/分号字符)
     */
    private fun parseLabelAndLength(): Triple<String?, Double?, String?> {
        skipWhitespace()
        // 注意: 即使没有 label (如 `:0.5` 紧跟 `)`), 也要继续读 branch length 和 comment,
        // 否则 parser 会卡住. 之前 ?: return 会让 pos 留在 `:`, 触发外部 while 无限循环.
        val name = parseUnquotedOrQuotedLabel()
        skipWhitespace()
        var bl: Double? = null
        if (peek() == ':') {
            pos++
            skipWhitespace()
            bl = parseNumber()
        }
        skipWhitespace()
        var comment: String? = null
        if (peek() == '[') {
            pos++
            val end = text.indexOf(']', pos)
            if (end < 0) throw IllegalArgumentException("Unclosed [comment] at $pos")
            comment = text.substring(pos, end).trim()
            pos = end + 1
            // 兼容: comment 后还可能有 branch length (A[comment]:0.1)
            skipWhitespace()
            if (peek() == ':') {
                pos++
                skipWhitespace()
                bl = parseNumber()
            }
        }
        return Triple(name, bl, comment)
    }

    private fun parseUnquotedOrQuotedLabel(): String? {
        val c = peek() ?: return null
        return when (c) {
            '\'', '"' -> {
                val quote = c
                pos++
                val sb = StringBuilder()
                while (pos < text.length) {
                    val ch = text[pos]
                    if (ch == quote) {
                        // escaped quote ''
                        if (pos + 1 < text.length && text[pos + 1] == quote) {
                            sb.append(quote); pos += 2
                        } else { pos++; break }
                    } else { sb.append(ch); pos++ }
                }
                sb.toString()
            }
            else -> {
                // 裸 label: 直到 ( ) , : ; 空白 [
                val sb = StringBuilder()
                while (pos < text.length) {
                    val ch = text[pos]
                    if (ch in "(),:;[]" || ch.isWhitespace()) break
                    sb.append(ch); pos++
                }
                if (sb.isEmpty()) null else sb.toString()
            }
        }
    }

    private fun parseNumber(): Double {
        val start = pos
        if (peek() == '-') pos++
        // 严格: 数字 / . / eE, eE 后可跟 +/-, 其他位置不接 +/-
        while (pos < text.length) {
            val ch = text[pos]
            when {
                ch.isDigit() || ch == '.' || ch == 'e' || ch == 'E' -> pos++
                (ch == '+' || ch == '-') && pos > start && (text[pos - 1] == 'e' || text[pos - 1] == 'E') -> pos++
                else -> break
            }
        }
        val s = text.substring(start, pos)
        return s.toDoubleOrNull() ?: throw IllegalArgumentException("Invalid number '$s' at $start")
    }
}
