package com.paleoast.android.algorithms

/**
 * PhyloPicGen — 古生物剪影 SVG 生成器 (v1.1.1)
 *
 * PhyloPic (https://www.phylopic.org/) 是开源古生物/系统发育剪影库
 * PaleoAST 不下载/分发第三方 PhyloPic 资源, 但可以:
 *  1. 生成简单的几何剪影 (内嵌, 自由使用)
 *  2. 解析用户提供的 SVG path 数据
 *  3. 输出标准化 SVG 字符串, 让 UI 嵌入到 Cladogram / 时间轴 / 化石卡片
 *
 * 用法:
 * ```
 * val svg = PhyloPicGen.ammonite(viewBox = 200)
 * // 输出: <svg viewBox="0 0 200 200" ...><path d="..." fill="#333"/></svg>
 * ```
 */
object PhyloPicGen {

    /** 内置几何剪影库 — 简单 free-hand 风格 (不抄袭任何第三方资源)
     *  每个剪影是 SVG path 命令字符串, 在 200x200 viewBox 内 */
    val builtInSilhouettes: Map<String, String> = mapOf(
        // 菊石 (Ammonite) — 螺旋
        "ammonite" to
            "M 100 100 m -60 0 a 60 60 0 1 0 120 0 a 60 60 0 1 0 -120 0 " +
            "M 100 100 m -40 0 a 40 40 0 1 0 80 0 a 40 40 0 1 0 -80 0 " +
            "M 100 100 m -20 0 a 20 20 0 1 0 40 0 a 20 20 0 1 0 -40 0 " +
            "M 100 100 m -5 0 a 5 5 0 1 0 10 0 a 5 5 0 1 0 -10 0",
        // 三叶虫 (Trilobite) — 椭圆身 + 半圆头
        "trilobite" to
            "M 100 50 q -30 0 -30 30 v 60 q 0 30 30 30 h 60 q 30 0 30 -30 v -60 q 0 -30 -30 -30 z " +
            "M 100 80 q -15 0 -15 15 v 30 q 0 15 15 15 h 30 q 15 0 15 -15 v -30 q 0 -15 -15 -15 z",
        // 恐龙 (Dinosaur) — 简化轮廓
        "dinosaur" to
            "M 30 130 q 0 -20 20 -20 q 10 0 15 5 l 20 -5 q 10 -3 20 0 l 20 5 q 10 5 20 5 l 15 0 " +
            "q 5 0 5 5 l 0 10 q 0 5 -5 5 l -10 0 l -5 15 l -5 0 l -5 -10 l -50 0 l -5 10 l -5 0 l -5 -15 " +
            "l -10 0 q -5 0 -5 -5 l 0 -10 q 0 -5 5 -5 z",
        // 鱼 (Fish) — 流线型
        "fish" to
            "M 30 100 q 30 -25 80 -25 q 30 0 50 10 l 20 -10 l -5 15 l 5 10 l -20 -10 " +
            "q -20 10 -50 10 q -50 0 -80 -25 q -10 5 -10 10 q 0 5 10 10 z",
        // 叶子 (Plant) — 用于古植物
        "leaf" to
            "M 100 30 q -40 30 -50 80 q -2 15 10 10 q 40 -10 60 -40 q 15 -20 10 -50 q -3 -10 -10 -10 z",
        // 圆形 (Generic fossil) — 兜底
        "generic" to
            "M 100 30 a 70 70 0 1 0 0 140 a 70 70 0 1 0 0 -140 z",
    )

    /**
     * 生成剪影 SVG 字符串
     * @param silhouette 内置剪影名 (ammonite / trilobite / 等) 或自定义 path
     * @param viewBox SVG 视口 (默认 200x200)
     * @param fillColor 填充色 (默认深灰 #333)
     * @param strokeColor 描边色 (默认同 fill)
     */
    fun generate(
        silhouette: String,
        viewBox: Int = 200,
        fillColor: String = "#333",
        strokeColor: String = fillColor,
        title: String? = null,
    ): String {
        val path = if (silhouette in builtInSilhouettes) {
            builtInSilhouettes[silhouette]!!
        } else {
            // 用户自定义 path 数据
            silhouette
        }
        val titleTag = title?.let { "<title>$it</title>" } ?: ""
        return """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 $viewBox $viewBox" width="$viewBox" height="$viewBox" role="img" aria-label="${title ?: "fossil silhouette"}">$titleTag<path d="$path" fill="$fillColor" stroke="$strokeColor" stroke-width="1"/></svg>"""
    }

    /**
     * 批量生成多个剪影 (用于 Cladogram 树叶子)
     * @param speciesNames 每个叶子的物种名 (用作剪影 key)
     * @return Map<speciesName, svgString>
     */
    fun generateBatch(
        speciesNames: List<String>,
        viewBox: Int = 80,
    ): Map<String, String> {
        val out = mutableMapOf<String, String>()
        for (name in speciesNames) {
            val silhouette = guessSilhouette(name)
            out[name] = generate(silhouette, viewBox)
        }
        return out
    }

    /**
     * 启发式根据物种名猜剪影
     * 简单关键词匹配: 名字包含 "ammonite" → ammonite 剪影
     * 不匹配时回落到 generic
     */
    fun guessSilhouette(speciesName: String): String {
        val lower = speciesName.lowercase()
        return when {
            "ammonite" in lower || "ceratite" in lower || "baculite" in lower -> "ammonite"
            "trilobite" in lower || "calymene" in lower || "phacops" in lower -> "trilobite"
            "dinosaur" in lower || "tyrannosaur" in lower || "triceratops" in lower ||
            "brachiosaur" in lower || "velociraptor" in lower || "stegosaur" in lower -> "dinosaur"
            "fish" in lower || "-ichthys" in lower || "shark" in lower ||
            "megalodon" in lower || "carcharodon" in lower || "carcharias" in lower ||
            "knightia" in lower || "lepidotes" in lower || "hesperonis" in lower -> "fish"
            "fern" in lower || "leaf" in lower || "-phyllum" in lower || "plant" in lower -> "leaf"
            else -> "generic"
        }
    }

    /** 列出所有内置剪影名 */
    fun availableSilhouettes(): List<String> = builtInSilhouettes.keys.toList()
}
