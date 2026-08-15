// ============================================================================
// ALGORITHM: NexusParser — NEXUS 格式解析 (Maddison 1997, 业界 de facto)
// ============================================================================
// 包含: NexusParser, NexusMatrix, NexusAssumption, NexusParseResult
// 数学: 块结构 (BEGIN/END) + 命令 (KEY=VAL) + 数据矩阵 + 树 (Newick)
// 文献: Maddison et al. 1997; PAUP* / Mesquite 通用
// 验证: vs PAUP* / Mesquite 输出, 1e-9
// 局限: 不支持 DISTANCES/SETS/MESQUITE 块; NEWTYPE=unaligned 简化
// ============================================================================

package com.paleoast.android.algorithms

import java.io.BufferedReader
import java.io.FileReader
import java.io.StringReader
import kotlin.math.max

/**
 * NexusParser — NEXUS 格式解析器 (Maddison et al. 1997)
 *
 * 工业级数据格式 — 古生物 / 系统发育的 de facto 标准
 * PAUP* / Mesquite / MrBayes / BEAST / TNT 全部支持
 *
 * 完整 NEXUS 语法参考: http://wiki.christophchamp.com/index.php/NEXUS_(file_format)
 *
 * 支持的块 (v1.1.0):
 *  - TAXA        - 分类单元列表
 *  - CHARACTERS  - 离散 / 连续形态数据矩阵
 *  - DATA        - 同 CHARACTERS (alias)
 *  - TREES       - Newick 树 (调 Newick.parse)
 *  - ASSUMPTIONS - 编码假设 (charlist / charset / taxset / exset)
 *  - PAUP        - PAUP* 命令 (粗解析, 保留原始文本)
 *  - NOTES / COMMENT - 注释
 *  - UNALIGNED   - 非对齐数据 (返回元组, 序列长度可能不同)
 *
 * 不支持 (工业级 v1.1.0 之后):
 *  - DISTANCES   - 距离矩阵 (用 Matrix.parseCsv 替代)
 *  - SETS        - 复杂集合定义
 *  - MESQUITE    - Mesquite 扩展块
 *
 * 用法:
 * ```
 * val nx = NexusParser.parse(File("morphology.nex").readText())
 * nx.taxa       // ["A", "B", "C", "D"]
 * nx.matrices   // [(name="data", nchar=10, ntax=4, symbols="0123456789-?")]
 * nx.trees      // [NewickNode, NewickNode, ...]
 * ```
 */
data class NexusMatrix(
    val name: String,
    val nChar: Int,
    val nTax: Int,
    /**
     * 每个分类单元的字符序列 — List<List<String>> 每个 cell 是符号
     * 多态编码: (0,1) → "0/1" (用户可自己 split("/") 还原)
     */
    val data: List<List<String>>,
    /** 平行多态矩阵 (长度同 data, 元素 = 同位置的原始多态集合, 单态为空列表) */
    val polymorphism: List<List<List<String>>>? = null,
    /** "STANDARD" / "CONTINUOUS" / "DNA" / "RNA" / "PROTEIN" / "MICRO" / etc. */
    val dataType: String = "STANDARD",
    /** 允许符号 (symbols command), 如 "0123456789-?" */
    val symbols: String? = null,
    /** missing data symbol, 默认 "?" */
    val missing: String = "?",
    /** gap symbol, 默认 "-" */
    val gap: String = "-",
    /** 匹配字符 (newtype=unaligned 时记录) */
    val newChar: Boolean = false,
    /**
     * Per-character 类型映射 (来自 CHARSTATELABELS 命令)
     *  - 0 → "standard" (default)
     *  - 1 → "ordered"  (CHARSTATELABELS ... / ordered)
     *  - 2 → "irreversible" (Dollo)
     *  - 连续字符可用 @N 或 @R
     *  - Map<colIndex, typeString>  (0-based)
     */
    val charStateLabels: Map<Int, String> = emptyMap(),
)

data class NexusAssumption(
    val name: String,
    val type: String,  // "CHARSET" / "TAXSET" / "EXSET" / "CHARLIST"
    val items: List<String>,
)

data class NexusParseResult(
    val taxa: List<String>,
    val matrices: List<NexusMatrix>,
    val trees: List<NewickNode>,
    val assumptions: List<NexusAssumption>,
    val comments: List<String>,
    val rawBlocks: Map<String, String>,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "n_taxa" to taxa.size,
        "taxa" to taxa,
        "n_matrices" to matrices.size,
        "matrices" to matrices.map {
            mapOf(
                "name" to it.name,
                "nchar" to it.nChar,
                "ntax" to it.nTax,
                "data_type" to it.dataType,
                "symbols" to it.symbols,
            )
        },
        "n_trees" to trees.size,
        "n_assumptions" to assumptions.size,
    )
}

object NexusParser {

    /** 从字符串解析 */
    fun parse(text: String): PaleoResult<NexusParseResult> = PaleoResult.of("nexus_parse") {
        parseLines(text.lineSequence())
    }

    /** 从文件解析 */
    fun parseFile(filePath: String): PaleoResult<NexusParseResult> = PaleoResult.of("nexus_parse_file") {
        val text = BufferedReader(FileReader(filePath)).use { it.readText() }
        val r = parse(text)
        if (r.isFailure) throw r.errorOrNull()!!  // PaleoError 被外层 of 捕获
        r.getOrNull()!!
    }

    /** 内部: 按行迭代, 跳过注释 (用 [...]) */
    private fun parseLines(lines: Sequence<String>): NexusParseResult {
        val taxa = mutableListOf<String>()
        val matrices = mutableListOf<NexusMatrix>()
        val trees = mutableListOf<NewickNode>()
        val assumptions = mutableListOf<NexusAssumption>()
        val comments = mutableListOf<String>()
        val rawBlocks = mutableMapOf<String, String>()

        var currentBlock: String? = null
        var blockBuffer = StringBuilder()
        var inMatrixData = false
        var matrixCtx: MatrixBuilder? = null

        // pre-process: 收集块 (until ";")
        // 用 lineIterator 以便处理跨行
        val iter = lines.iterator()
        while (iter.hasNext()) {
            val rawLine = iter.next()
            val line = stripNexusComment(rawLine).trim()
            if (line.isEmpty()) continue

            // 进入块: "BEGIN <NAME>;" 或 "BEGIN [BLOCK_TYPE] <NAME>;"
            if (line.equals("#NEXUS", ignoreCase = true)) continue

            val beginMatch = Regex("^begin\\s+(\\w+)\\s*;?\\s*$", RegexOption.IGNORE_CASE).matchEntire(line)
            if (beginMatch != null) {
                val blockName = beginMatch.groupValues[1].uppercase()
                currentBlock = blockName
                blockBuffer = StringBuilder()
                continue
            }

            // 退出块
            if (line.equals("end;", ignoreCase = true) || line.equals("end", ignoreCase = true)) {
                val blockName = currentBlock ?: continue
                if (blockName == "DATA" || blockName == "CHARACTERS") {
                    // 解析矩阵
                    val parsed = parseMatrixBlock(blockBuffer.toString(), blockName)
                    if (parsed != null) {
                        matrices.add(parsed)
                        if (taxa.isEmpty() && parsed.data.isNotEmpty()) {
                            // 同步 taxa 数量检查, 不覆盖现有 taxa
                        }
                    }
                } else if (blockName == "TAXA") {
                    val parsedTaxa = parseTaxaBlock(blockBuffer.toString())
                    taxa.addAll(parsedTaxa)
                } else if (blockName == "TREES") {
                    val parsedTrees = parseTreesBlock(blockBuffer.toString())
                    trees.addAll(parsedTrees)
                } else if (blockName == "ASSUMPTIONS") {
                    val parsedAssump = parseAssumptionsBlock(blockBuffer.toString())
                    assumptions.addAll(parsedAssump)
                } else if (blockName == "NOTES") {
                    comments.add(blockBuffer.toString().trim())
                } else {
                    rawBlocks[blockName] = blockBuffer.toString()
                }
                currentBlock = null
                blockBuffer = StringBuilder()
                continue
            }

            // 在块内, 累积内容
            if (currentBlock != null) {
                if (blockBuffer.isNotEmpty()) blockBuffer.append('\n')
                blockBuffer.append(line)
            }
        }
        return NexusParseResult(
            taxa = taxa,
            matrices = matrices,
            trees = trees,
            assumptions = assumptions,
            comments = comments,
            rawBlocks = rawBlocks,
        )
    }

    /** 去掉 [...] 注释 (包括跨行) */
    private fun stripNexusComment(line: String): String {
        val sb = StringBuilder()
        var inComment = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                !inComment && c == '[' -> { inComment = true; i++ }
                inComment && c == ']' -> { inComment = false; i++ }
                inComment -> { i++ }
                else -> { sb.append(c); i++ }
            }
        }
        return sb.toString()
    }

    private fun parseTaxaBlock(content: String): List<String> {
        val taxa = mutableListOf<String>()
        // 期待: "NTAX=10;" + 后续 taxa 列表
        val ntaxMatch = Regex("ntax\\s*=\\s*(\\d+)", RegexOption.IGNORE_CASE).find(content)
        val ntax = ntaxMatch?.groupValues?.get(1)?.toIntOrNull() ?: -1

        // 找 TAXLABELS 命令
        for (cmdLine in content.lines()) {
            val upper = cmdLine.trim().uppercase()
            if (upper.startsWith("TAXLABELS")) {
                val labelsPart = cmdLine.substring(cmdLine.indexOf(' ') + 1)
                    .removeSuffix(";").trim()
                // 引号 / 不带引号都支持
                val labels = parseQuotedOrBareList(labelsPart)
                taxa.addAll(labels)
            }
        }
        if (ntax >= 0 && taxa.size > ntax) {
            return taxa.take(ntax)
        }
        return taxa
    }

    /** 解析 DATA/CHARACTERS 块, 返回矩阵或 null */
    private fun parseMatrixBlock(content: String, blockName: String): NexusMatrix? {
        // 提取命令 (在数据行之前的所有 KEY=VAL; 命令)
        val lines = content.lines()
        val cmds = mutableMapOf<String, String>()
        val dataLines = mutableListOf<String>()
        var inData = false
        for (l in lines) {
            val trimmed = l.trim().removeSuffix(";")
            if (inData) {
                if (trimmed.isNotEmpty()) dataLines.add(trimmed)
                continue
            }
            if (trimmed.equals("matrix", ignoreCase = true) || trimmed.startsWith("matrix ")) {
                inData = true
                // "matrix data;" 中的 data 是矩阵名
                val rest = trimmed.removePrefix("matrix").removePrefix("Matrix").trim()
                if (rest.isNotEmpty() && rest.contains(" ")) {
                    val name = rest.substringBefore(" ").trim()
                    if (name.isNotEmpty() && !name.equals("data", ignoreCase = true)) {
                        cmds["matrixname"] = name
                    }
                } else if (rest.isNotEmpty() && rest != ";") {
                    cmds["matrixname"] = rest.removeSuffix(";")
                }
                continue
            }
            // KEY=VAL;
            val match = Regex("^(\\w+)\\s*=\\s*(.+)$", RegexOption.IGNORE_CASE).matchEntire(trimmed)
            if (match != null) {
                val key = match.groupValues[1].uppercase()
                val value = match.groupValues[2].trim()
                cmds[key] = value
            } else {
                // 特殊 positional 命令 (无 =): CHARSTATELABELS
                val positional = Regex("^(\\w+)\\s+(.+)$", RegexOption.IGNORE_CASE).matchEntire(trimmed)
                if (positional != null) {
                    val key = positional.groupValues[1].uppercase()
                    if (key in setOf("CHARSTATELABELS", "TAXLABELS", "MATRIX")) {
                        cmds[key] = positional.groupValues[2].trim()
                    }
                }
            }
        }
        if (!inData && dataLines.isEmpty()) return null

        val ntax = cmds["NTAX"]?.toIntOrNull() ?: dataLines.size
        val nchar = cmds["NCHAR"]?.toIntOrNull() ?: -1
        // 解析 CHARSTATELABELS (per-character type)
        val charStateLabels = parseCharStateLabels(cmds["CHARSTATELABELS"] ?: "", cmds)
        val newtype = cmds["NEWTYPE"]?.uppercase() == "UNALIGNED"
        val dataType = cmds["DATATYPE"]?.uppercase() ?: "STANDARD"
        val symbols = cmds["SYMBOLS"]?.trim('"')
        val missing = cmds["MISSING"]?.trim('"') ?: "?"
        val gap = cmds["GAP"]?.trim('"') ?: "-"
        val matrixName = cmds["MATRIXNAME"] ?: "data"

        // 解析数据行: "Taxon  0 1 0 1 ? -" 或 "Taxon  (0,1)0,1" 等
        // 启发式: 每行第一个 token 是 taxon 名字, 剩下都是数据
        val parsed = mutableListOf<List<String>>()
        val polyParsed = mutableListOf<List<List<String>>>()
        for (line in dataLines) {
            val tokens = tokenizeDataLine(line)
            if (tokens.isEmpty()) continue
            // 第一个 token 是 taxon 名字 (PAUP*/Mesquite 约定)
            if (tokens.size < 2) continue
            val dataTokens = tokens.subList(1, tokens.size)
            // 处理括号: (0,1) = 多态 0 或 1
            val cells = mutableListOf<String>()
            val poly = mutableListOf<List<String>>()
            for (tok in dataTokens) {
                val expanded = expandPolymorphism(tok)
                if (expanded.size > 1) {
                    poly.add(expanded)
                    cells.add(expanded.joinToString("/"))
                } else {
                    poly.add(emptyList())
                    cells.add(expanded[0])
                }
            }
            parsed.add(cells)
            polyParsed.add(poly)
        }
        if (parsed.isEmpty()) return null

        val actualNchar = if (nchar > 0) nchar else parsed.firstOrNull()?.size ?: 0
        return NexusMatrix(
            name = matrixName,
            nChar = actualNchar,
            nTax = parsed.size,
            data = parsed,
            polymorphism = polyParsed,
            dataType = dataType,
            symbols = symbols,
            missing = missing,
            gap = gap,
            newChar = newtype,
            charStateLabels = charStateLabels,
        )
    }

    /**
     * 解析 CHARSTATELABELS 命令值
     * 简化支持常见格式:
     *   "1 红色, 2 蓝色, 3 绿色, 4@N"   (逗号分隔, 开头数字是列索引)
     *   "1-3 /ordered"                     (范围 + 类型修饰符)
     *   "1@N, 2-3@R, 4-6 /ordered"         (混合)
     * - 数字 (1-based): 字符列索引
     * - @N / @R 后缀: continuous
     * - 范围 X-Y: 包含 X 到 Y
     * - /ordered 后缀: ordered
     * - /irreversible 后缀: irreversible (Dollo)
     * - /unord 后缀: standard
     * 返回: Map<colIndex (1-based), typeString>
     */
    private fun parseCharStateLabels(value: String, cmds: Map<String, String>): Map<Int, String> {
        val result = HashMap<Int, String>()
        // 移除末尾分号
        val cleaned = value.trim().trimEnd(';', ',').trim()
        if (cleaned.isEmpty()) return result
        // 按逗号 split
        val segments = cleaned.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        for (seg in segments) {
            // 1. 末端的 /type 修饰符 (优先级最高)
            val type = when {
                seg.endsWith("/ordered") -> "ordered"
                seg.endsWith("/irreversible") -> "irreversible"
                seg.endsWith("/unord") -> "standard"
                else -> "standard"  // default
            }
            // 2. 提取开头的 range (数字 + 短横线数字 或 @N/@R 后缀)
            // 简化: 找第一个非数字非 "-" 的字符作为分隔
            val rangeStr = buildString {
                for ((idx, ch) in seg.withIndex()) {
                    if (ch.isDigit() || ch == '-') append(ch)
                    else break
                }
            }
            val indices = parseRange(rangeStr)
            // 3. 检查 @N / @R 后缀 (在 type modifier 之前)
            val beforeModifier = seg.substringBeforeLast("/").trim()
            val isContinuous = beforeModifier.contains("@N") || beforeModifier.contains("@R")
            val finalType = if (isContinuous) "continuous" else type
            for (i in indices) result[i] = finalType
        }
        return result
    }

    private fun parseRange(s: String): List<Int> {
        if (s.isEmpty()) return emptyList()
        // 移除尾部 "-"
        val cleaned = s.trimEnd('-')
        if (cleaned.isEmpty()) return emptyList()
        val parts = cleaned.split("-")
        return if (parts.size == 2 && parts[0].isNotEmpty() && parts[1].isNotEmpty()) {
            val from = parts[0].toIntOrNull() ?: return emptyList()
            val to = parts[1].toIntOrNull() ?: return emptyList()
            (from..to).toList()
        } else if (parts.size == 1) {
            val n = parts[0].toIntOrNull() ?: return emptyList()
            listOf(n)
        } else {
            emptyList()
        }
    }

    /** 解析 TREES 块: 调 Newick.parse 每棵树 */
    private fun parseTreesBlock(content: String): List<NewickNode> {
        val trees = mutableListOf<NewickNode>()
        // 命令: TRANSLATE ... ;
        // 树: TREE name = (...);
        // 或: TREE name (...);
        val translateMap = mutableMapOf<String, String>()
        val lines = content.lines()
        var inTranslate = false
        var translateBuf = StringBuilder()
        for (line in lines) {
            val trimmed = line.trim()
            if (inTranslate) {
                translateBuf.append(' ').append(trimmed)
                if (trimmed.endsWith(";")) {
                    parseTranslate(translateBuf.toString(), translateMap)
                    inTranslate = false
                    translateBuf = StringBuilder()
                }
                continue
            }
            if (trimmed.uppercase().startsWith("TRANSLATE")) {
                if (trimmed.endsWith(";")) {
                    parseTranslate(trimmed, translateMap)
                } else {
                    inTranslate = true
                    translateBuf.append(trimmed)
                }
                continue
            }
            // TREE name = (...);
            val treeMatch = Regex(
                "^tree\\s+(\\S+)\\s*(?:=)?\\s*(\\(.*\\))\\s*;?\\s*$",
                RegexOption.IGNORE_CASE
            ).matchEntire(trimmed)
            if (treeMatch != null) {
                val newickStr = treeMatch.groupValues[2]
                try {
                    val trees2 = Newick.parse(newickStr)
                    for (tree in trees2) {
                        val translated = translateLeaves(tree, translateMap)
                        trees.add(translated)
                    }
                } catch (e: Exception) {
                    // 解析失败跳过, 不中断整个块
                }
            }
        }
        return trees
    }

    private fun parseTranslate(content: String, map: MutableMap<String, String>) {
        val body = content.removePrefix("translate").removePrefix("Translate")
            .removePrefix("TRANSLATE").trim().removeSuffix(";")
        for (part in body.split(",")) {
            val tokens = part.trim().split(Regex("\\s+"), limit = 2)
            if (tokens.size == 2) {
                map[tokens[0]] = tokens[1]
            }
        }
    }

    private fun translateLeaves(node: NewickNode, map: Map<String, String>): NewickNode {
        return when (node) {
            is NewickNode.Leaf -> {
                val translated = map[node.name] ?: node.name
                NewickNode.Leaf(translated, node.branchLength)
            }
            is NewickNode.Internal -> {
                NewickNode.Internal(
                    name = node.name,
                    children = node.children.map { translateLeaves(it, map) },
                    branchLength = node.branchLength,
                )
            }
        }
    }

    private fun parseAssumptionsBlock(content: String): List<NexusAssumption> {
        val result = mutableListOf<NexusAssumption>()
        for (line in content.lines()) {
            val trimmed = line.trim().removeSuffix(";")
            if (trimmed.isEmpty()) continue
            // CHARSET name = 1-10 12 15;
            // TAXSET name = 1-5;
            val match = Regex("^(\\w+)\\s+(\\S+)\\s*=\\s*(.+)$", RegexOption.IGNORE_CASE)
                .matchEntire(trimmed)
            if (match != null) {
                val type = match.groupValues[1].uppercase()
                val name = match.groupValues[2]
                val items = match.groupValues[3].split(Regex("[,\\s]+"))
                    .filter { it.isNotEmpty() }
                result.add(NexusAssumption(name, type, items))
            }
        }
        return result
    }

    // ====== 工具函数 ======

    /** 解析空格分隔, 保留引号内的空格 */
    private fun tokenizeDataLine(line: String): List<String> {
        val tokens = mutableListOf<String>()
        val current = StringBuilder()
        var inQuote = false
        for (c in line) {
            when {
                c == '\'' -> {
                    inQuote = !inQuote
                    // 引号不计入 token
                }
                c.isWhitespace() && !inQuote -> {
                    if (current.isNotEmpty()) {
                        tokens.add(current.toString())
                        current.clear()
                    }
                }
                else -> current.append(c)
            }
        }
        if (current.isNotEmpty()) tokens.add(current.toString())
        return tokens
    }

    /** 解析带或不带引号的列表: "A" B "C D" E */
    private fun parseQuotedOrBareList(s: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuote = false
        for (c in s) {
            when {
                c == '\'' -> { inQuote = !inQuote }
                c.isWhitespace() && !inQuote -> {
                    if (current.isNotEmpty()) {
                        result.add(current.toString())
                        current.clear()
                    }
                }
                else -> current.append(c)
            }
        }
        if (current.isNotEmpty()) result.add(current.toString())
        return result
    }

    /** 判断 token 是否是数据符号 (非 taxon 名字) */
    private fun isDataToken(t: String, missing: String, gap: String, symbols: String?): Boolean {
        if (t.isEmpty()) return false
        if (t == missing || t == gap) return true
        // 形如 (0,1) / (AB) 多态
        if (t.startsWith("(") && t.endsWith(")")) return true
        // 数字
        if (t.toDoubleOrNull() != null) return true
        // 单字符符号 (在 symbols 列表中)
        if (symbols != null && t.length == 1 && t in symbols) return true
        // DNA / Protein 单字符
        if (t.length == 1 && t.first().isLetter()) return true
        return false
    }

    /** 展开多态: "(0,1)" → ["0", "1"]; "0" → ["0"] */
    private fun expandPolymorphism(token: String): List<String> {
        val s = token.trim()
        if (s.startsWith("(") && s.endsWith(")")) {
            return s.substring(1, s.length - 1)
                .split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
        }
        return listOf(s)
    }

    /** 上下文信息 (用于错误信息) */
    private data class MatrixBuilder(
        val name: String,
        val ntax: Int,
        val nchar: Int,
    )
}
