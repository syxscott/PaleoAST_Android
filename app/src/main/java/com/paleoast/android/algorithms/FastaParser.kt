package com.paleoast.android.algorithms

import java.io.BufferedReader
import java.io.FileReader

/**
 * FastaParser — FASTA 格式解析 (Pearson & Lipman 1988)
 *
 * 工业级 DNA / Protein / RNA 序列格式
 *  - 每条记录以 '>' 开头, 跟一行描述
 *  - 后续行是序列 (A/C/G/T/U/N 或 20 种氨基酸单字母)
 *  - 允许任意空白 / 数字 / 间隙字符 (-)
 *
 * 用法:
 * ```
 * val records = FastaParser.parse(File("sequences.fasta").readText())
 * records.forEach { rec -> println("${rec.id}: ${rec.sequence.length} bp") }
 * ```
 */
data class FastaRecord(
    val id: String,           // 第一个 '>' 后的 token, 或 "seq_N" 如果没有
    val description: String,   // 整行 '>' 后的描述
    val sequence: String,      // 大写序列, 移除空白/数字
    val type: FastaType = FastaType.UNKNOWN,
)

enum class FastaType {
    DNA,      // 仅 A/C/G/T/N/-
    RNA,      // 仅 A/C/G/U/N/- (T → U 转换)
    PROTEIN,  // 20 种氨基酸字母
    UNKNOWN,  // 混合或无法识别
}

data class FastaParseResult(
    val records: List<FastaRecord>,
    val nRecords: Int,
    val totalLength: Int,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "n_records" to nRecords,
        "total_length" to totalLength,
        "records" to records.map {
            mapOf("id" to it.id, "description" to it.description, "length" to it.sequence.length, "type" to it.type.name)
        },
    )
}

object FastaParser {

    /** 从字符串解析 */
    fun parse(text: String): PaleoResult<FastaParseResult> = PaleoResult.of("fasta_parse") {
        val records = mutableListOf<FastaRecord>()
        var curId: String? = null
        var curDesc: String? = null
        val curSeq = StringBuilder()
        var seqIndex = 0

        fun flush() {
            if (curDesc != null) {
                val raw = curSeq.toString()
                val clean = raw.replace(Regex("\\s+"), "")
                    .replace(Regex("[0-9]"), "")
                    .uppercase()
                val id = curId ?: "seq_${seqIndex}"
                val type = inferType(clean)
                records.add(FastaRecord(id, curDesc!!, clean, type))
                curId = null
                curDesc = null
                curSeq.clear()
                seqIndex++
            }
        }

        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith(">")) {
                flush()
                // 解析 '>id description' 或 '>description' (id 从 description 提取)
                val after = line.substring(1).trim()
                val firstSpace = after.indexOf(' ')
                val (id, desc) = if (firstSpace > 0) {
                    after.substring(0, firstSpace) to after.substring(firstSpace + 1).trim()
                } else {
                    after to after
                }
                curId = id
                curDesc = desc
            } else if (line.startsWith(";")) {
                // ';' 开头是 FASTA 注释行, 跳过
                continue
            } else {
                // 序列行 (可能跨多行)
                curSeq.append(line)
            }
        }
        flush()
        FastaParseResult(
            records = records,
            nRecords = records.size,
            totalLength = records.sumOf { it.sequence.length },
        )
    }

    /** 从文件解析 */
    fun parseFile(filePath: String): PaleoResult<FastaParseResult> = PaleoResult.of("fasta_parse_file") {
        val text = BufferedReader(FileReader(filePath)).use { it.readText() }
        val r = parse(text)
        if (r.isFailure) throw r.errorOrNull()!!  // PaleoError 被外层 of 捕获
        r.getOrNull()!!
    }

    /** 推断序列类型 */
    private fun inferType(seq: String): FastaType {
        if (seq.isEmpty()) return FastaType.UNKNOWN
        // 移除 gap
        val clean = seq.replace("-", "").replace(".", "")
        val dnaChars = setOf('A', 'C', 'G', 'T', 'N')
        val rnaChars = setOf('A', 'C', 'G', 'U', 'N')
        val proteinChars = setOf(
            'A', 'C', 'D', 'E', 'F', 'G', 'H', 'I', 'K', 'L', 'M',
            'N', 'P', 'Q', 'R', 'S', 'T', 'V', 'W', 'Y',
            // 不确定: B / Z / X / U / O
            'B', 'Z', 'X', 'U', 'O', '*',
        )
        val dnaCount = clean.count { it in dnaChars }
        val rnaCount = clean.count { it in rnaChars }
        val proteinCount = clean.count { it in proteinChars }
        val total = clean.length.toDouble()
        return when {
            dnaCount / total > 0.95 -> FastaType.DNA
            rnaCount / total > 0.95 -> FastaType.RNA
            proteinCount / total > 0.90 -> FastaType.PROTEIN
            else -> FastaType.UNKNOWN
        }
    }

    /** 提取所有序列为 List<String> (按 id 顺序) */
    fun extractSequences(result: FastaParseResult): List<Pair<String, String>> =
        result.records.map { it.id to it.sequence }

    /** 计算 N50 / L50 统计 (组装质量评估) */
    fun n50Stats(result: FastaParseResult): Map<String, Long> {
        if (result.records.isEmpty()) return mapOf("n50" to 0L, "l50" to 0L, "n_count" to 0L)
        val lengths = result.records.map { it.sequence.length }.sortedDescending()
        val total = lengths.sum().toLong()
        var running = 0L
        var n50 = lengths[0].toLong()
        var l50 = 0L
        for ((i, l) in lengths.withIndex()) {
            running += l
            if (running * 2 >= total) {
                n50 = l.toLong()
                l50 = (i + 1).toLong()
                break
            }
        }
        return mapOf(
            "n50" to n50,
            "l50" to l50,
            "n_count" to result.records.size.toLong(),
            "total_length" to total,
        )
    }
}
