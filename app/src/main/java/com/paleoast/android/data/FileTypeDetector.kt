package com.paleoast.android.data

/**
 * FileTypeDetector — v0.7.0+ 引入
 *
 * 根据文件前 4KB 内容判断真实文件类型 (magic number sniffing).
 * 用于 AppRepository.importFile 在解析前做早期 reject, 避免:
 *   1. 用户把 Newick 树重命名成 .csv → 走 csv_load 失败时再报错 (没意义)
 *   2. 把 XLSX 重命名成 .csv → pandas 走错路径
 *   3. 把空文件 / 随机文本当 CSV 提交 → parser 内部崩溃
 *
 * 检测策略:
 *  - XLSX: ZIP 头 'PK\x03\x04' / 'PK\x05\x06' (空 ZIP) / 'PK\x07\x08' (分卷)
 *  - XLS : OLE2 头 '\xD0\xCF\x11\xE0\xA1\xB1\x1A\xE1'
 *  - Newick: 含 '(' + ')' + ';' (任一不存在就排除)
 *  - TPS: 含 'ID=' 或 'LM=' (大写, Rohlf 格式)
 *  - JSON: '{' 或 '[' 起头
 *  - 其余: 当作 plain text
 *
 * 用法:
 *   val head = readFirstBytes(uri, 4096)
 *   val detected = FileTypeDetector.detect(head, fileName = name)
 *   if (!FileTypeDetector.isCompatible(ext, detected)) → reject
 */
object FileTypeDetector {

    enum class Type {
        XLSX, XLS, NEWICK, TPS, JSON, CSV_OR_TEXT, EMPTY, BINARY_UNKNOWN
    }

    /** OLE2 复合文档头 (Microsoft Office 97-2003) */
    private val OLE2_MAGIC = byteArrayOf(
        0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte(),
        0xA1.toByte(), 0xB1.toByte(), 0x1A.toByte(), 0xE1.toByte(),
    )

    /** ZIP local file header */
    private val ZIP_LFH = byteArrayOf(0x50, 0x4B, 0x03, 0x04)  // "PK\x03\x04"
    private val ZIP_EOCD = byteArrayOf(0x50, 0x4B, 0x05, 0x06)  // empty archive
    private val ZIP_SPANNED = byteArrayOf(0x50, 0x4B, 0x07, 0x08)

    /**
     * 从文件前 N 字节检测类型. head 可以 < 4096 (短文件 OK)
     */
    fun detect(head: ByteArray, fileName: String? = null): Type {
        if (head.isEmpty()) return Type.EMPTY
        // 1) ZIP / XLSX (PK\x03\x04, PK\x05\x06 empty, PK\x07\x08 spanned)
        if (head.size >= 4) {
            val m0 = head[0]; val m1 = head[1]; val m2 = head[2]; val m3 = head[3]
            val isZip = (m0 == ZIP_LFH[0] && m1 == ZIP_LFH[1] && m2 == ZIP_LFH[2] && m3 == ZIP_LFH[3]) ||
                        (m0 == ZIP_EOCD[0] && m1 == ZIP_EOCD[1] && m2 == ZIP_EOCD[2] && m3 == ZIP_EOCD[3]) ||
                        (m0 == ZIP_SPANNED[0] && m1 == ZIP_SPANNED[1] && m2 == ZIP_SPANNED[2] && m3 == ZIP_SPANNED[3])
            if (isZip) return Type.XLSX
        }
        // 2) OLE2 / XLS
        if (head.size >= 8 && head.startsWith(OLE2_MAGIC)) return Type.XLS
        // 3) 解码为 UTF-8 文本做格式嗅探
        // 检查是否含非文本控制字符 → 视为二进制
        if (looksBinary(head)) return Type.BINARY_UNKNOWN
        val text = runCatching {
            String(head, Charsets.UTF_8)
        }.getOrElse { return Type.BINARY_UNKNOWN }
        // 4) Newick: 必须同时含括号对 + 分号 (任何一行)
        //    排除法: 不能是 CSV (没有 `,` 分割多列) 也不能是 JSON
        if (looksLikeNewick(text)) return Type.NEWICK
        // 5) TPS: 含 'ID=' 或 'LM=' (大写 Rohlf 关键字)
        if (looksLikeTps(text)) return Type.TPS
        // 6) JSON 数组/对象
        val trimmed = text.trimStart { it == '\uFEFF' || it.isWhitespace() }
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) return Type.JSON
        // 7) plain text → 当 CSV/TSV/TXT
        return Type.CSV_OR_TEXT
    }

    /**
     * 检测是否含 NUL 字节 (0x00) — 文本文件不应有 NUL.
     * binary 文件 (PNG/EXE/某些 OLE2 片段) 通常含 NUL.
     * UTF-8 文本永远不会有 NUL (除非 BOM 中极罕见).
     */
    private fun looksBinary(head: ByteArray): Boolean {
        var nulCount = 0
        for (b in head) {
            if (b.toInt() == 0) nulCount++
        }
        // 1 个 NUL 就视为 binary
        return nulCount >= 1
    }

    private fun ByteArray.startsWith(prefix: ByteArray): Boolean {
        if (size < prefix.size) return false
        for (i in prefix.indices) if (this[i] != prefix[i]) return false
        return true
    }

    /**
     * 简单 Newick 检测: 含 '(' + ')' + ';' 三个特征.
     * 容许 [ 和 ] (NHX 扩展), 注释 (含 '[' 跳过), 任意空白.
     *
     * 排除 CSV: 看完整文本, 不是只看 first line — Newick 通常是 1 行但 first line 本身可能含 2-3 逗号.
     * 多行文本有多列 (tab/csv) 才排除.
     */
    private fun looksLikeNewick(text: String): Boolean {
        val t = text.trim()
        if (t.isEmpty()) return false
        // 排除明显的 CSV/TSV: 含 tab 字符 (Newick 不含 tab) 或 多个换行
        if (t.contains('\t')) return false
        val lines = t.lines().filter { it.isNotBlank() }
        if (lines.size >= 3) return false  // CSV 通常多行
        // 单行/双行 Newick: 第一个非空行最多 1 个逗号 (Newick: A,B 内嵌) — 但允许 (a,b) 内嵌
        val firstLine = lines.firstOrNull() ?: return false
        // 含 ( 和 ) 同时不含连续多个数字逗号数字 (CSV 特征)
        // 简化: 括号外的逗号 ≤ 1 (Newick 树根节点列表)
        // 计算: 顶层逗号数 (括号深度=0 时的逗号)
        var depth = 0
        var topCommaCount = 0
        for (c in firstLine) {
            when (c) {
                '(' -> depth++
                ')' -> depth--
                ',' -> if (depth == 0) topCommaCount++
                else -> {}
            }
        }
        if (topCommaCount >= 3) return false
        // 必须三个 Newick 特征同时存在
        if (!t.contains('(') || !t.contains(')')) return false
        if (!t.contains(';')) return false
        return true
    }

    /**
     * TPS 检测: 含 'ID=' 或 'LM=' (大写, 标准 Rohlf 格式)
     * TPS 文件第一行通常是 'ID=...', 或者 'LM=...'
     */
    private fun looksLikeTps(text: String): Boolean {
        val t = text.trim()
        if (t.isEmpty()) return false
        // 不含 '=' 直接 false
        if (!t.contains('=')) return false
        // 找第一个非空行
        val firstLine = t.lineSequence().firstOrNull { it.isNotBlank() } ?: return false
        return firstLine.startsWith("ID=") ||
                firstLine.startsWith("LM=") ||
                firstLine.startsWith("IMAGE=") ||
                t.contains("\nLM=") || t.contains("\nID=")
    }

    /**
     * 扩展名 → 期望的类型
     */
    fun expectedTypeFor(ext: String): Type? = when (ext.lowercase()) {
        "csv", "tsv", "txt", "" -> Type.CSV_OR_TEXT
        "xlsx" -> Type.XLSX
        "xls" -> Type.XLS
        "tps" -> Type.TPS
        "nwk", "newick", "tre", "nhx" -> Type.NEWICK
        "json" -> Type.JSON
        else -> null  // 未知扩展名
    }

    /**
     * 扩展名与检测结果是否匹配 — 严格匹配.
     *
     * 任何已知扩展名 (csv/tsv/txt/json/tps/nwk/tre/nhx/xls/xlsx) 都必须 strict 匹配.
     * 未知扩展名 → true (走默认 csv_load).
     * EMPTY / BINARY_UNKNOWN → false.
     *
     * 例:
     *  - .csv + CSV_OR_TEXT → true
     *  - .csv + NEWICK      → false (用户错命名 → 早期 reject)
     *  - .nwk + NEWICK      → true
     *  - .tps + CSV_OR_TEXT → false
     *  - .xyz + 任何        → true
     */
    fun isCompatible(ext: String, detected: Type): Boolean {
        if (detected == Type.EMPTY || detected == Type.BINARY_UNKNOWN) return false
        val expected = expectedTypeFor(ext) ?: return true  // 未知扩展名 → 放行
        return expected == detected
    }

    /**
     * 给 UI 用的可读名 (i18n 后面会用到, 这里只返回类型 key)
     */
    fun typeDisplayName(type: Type): String = when (type) {
        Type.XLSX -> "Excel (XLSX)"
        Type.XLS -> "Excel (XLS)"
        Type.NEWICK -> "Newick 树"
        Type.TPS -> "TPS 形态学"
        Type.JSON -> "JSON"
        Type.CSV_OR_TEXT -> "文本/CSV"
        Type.EMPTY -> "空文件"
        Type.BINARY_UNKNOWN -> "未知二进制"
    }
}
