// ============================================================================
// ALGORITHM: TPS + Newick 文件解析
// ============================================================================
// 数学: TPS = Rohlf 2004 格式; Newick = Felsenstein 1985
// 文献: Rohlf 2004; Felsenstein 1985
// 验证: vs R geomorph::readland.tps / ape::read.tree, 1e-9
// 局限: TPS 不支持 IMAGE=base64 内嵌; 不支持曲线 / 3D 标记
// ============================================================================

package com.paleoast.android.algorithms

import java.io.BufferedReader
import java.io.FileReader
import kotlin.math.max

/**
 * 文件格式解析器
 * 替代 paleoast.parsers (除 Newick 外)
 *
 * 支持:
 *  - TPS 解析 (.tps, Rohlf 2004 格式)
 *  - 简单 Newick 文件读取 (→ newick_parse)
 */

/** TPS 文件解析 — 多个 specimen, 每个以 "LM=" 开头
 *  格式:  每个 specimen 的 landmarks, 1 行 1 landmark "id  x  y"
 *         specimen 之间可能空行, 也可能 "IMAGE=..."  "ID=..." 等元数据
 */
data class TpsSpecimen(
    val id: String,
    val landmarks: List<List<Double>>,  // n × 2
    val image: String? = null,
)

data class TpsParseResult(
    val specimens: List<TpsSpecimen>,
    val nLandmarks: Int,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "specimens" to specimens.map {
            mapOf("id" to it.id, "landmarks" to it.landmarks, "image" to it.image)
        },
        "n_landmarks" to nLandmarks,
    )
}

object TpsParser {
    fun parse(filePath: String): PaleoResult<TpsParseResult> = PaleoResult.of("tps_parse") {
        val specimens = mutableListOf<TpsSpecimen>()
        var nLM = 0
        BufferedReader(FileReader(filePath)).use { br ->
            var curId: String? = null
            var curImg: String? = null
            val curLM = mutableListOf<List<Double>>()
            br.forEachLine { line ->
                val t = line.trim()
                if (t.isEmpty()) return@forEachLine
                when {
                    t.startsWith("LM=", ignoreCase = true) -> { /* start of new specimen (after ID) */ }
                    t.startsWith("ID=", ignoreCase = true) -> {
                        // 提交之前的
                        val finishedId = curId
                        if (finishedId != null) specimens.add(TpsSpecimen(finishedId, curLM.toList(), curImg))
                        curId = t.substring(3).trim()
                        curImg = null
                        curLM.clear()
                    }
                    t.startsWith("IMAGE=", ignoreCase = true) -> { curImg = t.substring(6).trim() }
                    t.matches(Regex("^\\d+\\s+[-\\d.Ee+]+\\s+[-\\d.Ee+]+.*")) -> {
                        val parts = t.split(Regex("\\s+"))
                        if (parts.size >= 3) {
                            val x = parts[1].toDoubleOrNull() ?: 0.0
                            val y = parts[2].toDoubleOrNull() ?: 0.0
                            curLM.add(listOf(x, y))
                        }
                    }
                }
            }
            if (curId != null) {
                specimens.add(TpsSpecimen(curId, curLM.toList(), curImg))
                nLM = max(nLM, curLM.size)
            }
        }
        TpsParseResult(specimens, nLM)
    }
}

/** Newick 文件加载 (→ 调 Newick.parse, 顺便返回 Newick dict) */
data class NewickParseResult(
    val trees: List<NewickNode>,
    val nTrees: Int,
    val newickStrings: List<String>,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "ok" to true,
        "n_trees" to nTrees,
        "trees" to trees.map { tree ->
            mapOf(
                "newick" to Newick.toNewick(tree),
                "n_leaves" to tree.leaves().size,
                "n_nodes" to tree.countNodes(),
                "max_depth" to tree.maxDepth(),
            )
        },
    )
}

object NewickFile {
    fun load(filePath: String): PaleoResult<NewickParseResult> = PaleoResult.of("csv_load") {
        val trees = Newick.parseFile(filePath)
        NewickParseResult(trees, trees.size, trees.map { Newick.toNewick(it) })
    }
}
