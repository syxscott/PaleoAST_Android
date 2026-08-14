package com.paleoast.android.data

import java.util.Random

/**
 * DemoData — 24 个高级分析 Tab 用到的合成 / 内置示例数据集中地
 *
 * 之前散落在 AdvancedAnalysisScreen 各 Composable 里的 `java.util.Random(42L)` + 手写循环
 * 全部抽到这里, 既便于复用也方便测试.
 *
 * 每个数据生成器都接受 `seed: Int = 42` 以保证可复现性.
 */
object DemoData {

    // ============== EFA 椭圆傅里叶 ==============

    /**
     * 合成一个近圆形的闭合轮廓 (50 个点, 含噪声), 用于 EFA
     */
    fun circularContour(seed: Int = 42, nPoints: Int = 50): List<List<Double>> {
        val r = Random(seed.toLong())
        val t = (0 until nPoints).map { it * 2.0 * Math.PI / nPoints }
        return t.map {
            listOf(
                2.0 * Math.cos(it) + r.nextGaussian() * 0.05,
                1.5 * Math.sin(it) + r.nextGaussian() * 0.05,
            )
        }
    }

    // ============== Eigenshape ==============

    /**
     * 合成 nSpecimens 个标本的 EFA 系数矩阵 (n_harmonics × 4)
     */
    fun eigenshapeCoefficients(
        nSpecimens: Int = 10,
        nHarmonics: Int = 8,
        seed: Int = 42,
    ): List<List<List<Double>>> {
        val r = Random(seed.toLong())
        return List(nSpecimens) {
            List(nHarmonics) { List(4) { r.nextGaussian() } }
        }
    }

    // ============== Relative Warps ==============

    /**
     * 合成 8 标本 × 6 地标 × 2D 配置
     */
    fun relativeWarpsConfigs(seed: Int = 42): List<List<List<Double>>> {
        val r = Random(seed.toLong())
        return List(8) {
            List(6) {
                listOf(r.nextGaussian() * 0.3 + 1.0, r.nextGaussian() * 0.3 + 1.0)
            }
        }
    }

    // ============== Allometry ==============

    /**
     * 合成 3D landmarks 数据 (n_specimens × n_landmarks × n_dims)
     */
    fun allometryLandmarks(
        nSpecimens: Int = 10,
        nLandmarks: Int = 6,
        nDims: Int = 2,
        seed: Int = 42,
    ): List<List<List<Double>>> {
        val r = Random(seed.toLong())
        return List(nSpecimens) {
            List(nLandmarks) { List(nDims) { r.nextGaussian() * 0.3 + 1.0 } }
        }
    }

    // ============== SHE ==============

    /**
     * 合成 rows 个样本 × species 个物种的群落矩阵, 30% 概率非零, 值域 1-7
     */
    fun sheCommunity(
        rows: Int = 10,
        species: Int = 20,
        seed: Int = 42,
    ): List<List<Double>> {
        val r = Random(seed.toLong())
        return List(rows) {
            List(species) {
                if (r.nextDouble() < 0.3) (r.nextInt(7) + 1).toDouble() else 0.0
            }
        }
    }

    // ============== Abundance Models ==============

    /**
     * 指数衰减丰度分布 (适合 4 分布拟合)
     */
    fun exponentialAbundances(nSpecies: Int = 20, seed: Int = 42): List<Double> {
        val r = Random(seed.toLong())
        return (0 until nSpecies)
            .map { (100.0 * Math.exp(-it.toDouble() / 5.0) + r.nextDouble() * 5).coerceAtLeast(1.0) }
            .sortedDescending()
    }

    // ============== Spectral ==============

    /**
     * 合成 100 个含 2 个周期信号 + 噪声的时间序列 (不等间距)
     */
    fun spectralTimeSeries(seed: Int = 42): Pair<List<Double>, List<Double>> {
        val r = Random(seed.toLong())
        val t = (0 until 100).map { it * 0.5 + r.nextDouble() * 0.1 }
        val x = t.map {
            2.0 * Math.sin(2 * Math.PI * it / 10.0) +
                Math.sin(2 * Math.PI * it / 25.0) +
                r.nextGaussian() * 0.3
        }
        return t to x
    }

    // ============== Ripley K ==============

    /**
     * 合成空间点 (n 个, 区域 [0,10] × [0,10])
     */
    fun ripleyKPoints(nPoints: Int = 30, seed: Int = 42): List<List<Double>> {
        val r = Random(seed.toLong())
        return (0 until nPoints).map { listOf(r.nextDouble() * 10, r.nextDouble() * 10) }
    }

    // ============== Rose Diagram ==============

    /**
     * 100 个方向角, 集中在 [0,90] ∪ [180,270] 双峰分布
     */
    fun roseDiagramAngles(n: Int = 100, seed: Int = 42): List<Double> {
        val r = Random(seed.toLong())
        return (0 until n).map {
            if (r.nextBoolean()) r.nextDouble() * 90.0 else 180.0 + r.nextDouble() * 90.0
        }
    }

    // ============== Imputation / Missing ==============

    /**
     * 合成 5×4 数据, 随机 15% 位置设为 null (用于测试缺失值插补)
     */
    fun matrixWithMissing(
        nRows: Int = 5,
        nCols: Int = 4,
        nullRatio: Double = 0.15,
        seed: Int = 42,
    ): List<List<Double?>> {
        val r = Random(seed.toLong())
        return List(nRows) {
            List(nCols) {
                if (r.nextDouble() < nullRatio) null else r.nextDouble() * 10
            }
        }
    }

    /**
     * 同上, 但用 NaN 表达缺失 (与某些 Python 库兼容)
     */
    fun matrixWithNaN(
        nRows: Int = 5,
        nCols: Int = 4,
        nanRatio: Double = 0.15,
        seed: Int = 42,
    ): List<List<Double>> {
        val r = Random(seed.toLong())
        return List(nRows) {
            List(nCols) {
                if (r.nextDouble() < nanRatio) Double.NaN else r.nextDouble() * 10
            }
        }
    }

    // ============== Ancestral States / PhyloANOVA ==============

    /** 5 物种示例 Newick 树 */
    const val PHYLO_TREE_5SPECIES = "((A:0.1,B:0.2):0.3,(C:0.4,D:0.5):0.6,E:0.7);"

    /** 5 物种示例性状 */
    fun ancestralTraits(): Map<String, Double> = mapOf(
        "A" to 1.0, "B" to 2.0, "C" to 1.5, "D" to 2.5, "E" to 3.0,
    )

    /** 5 物种示例分组 (PhyloANOVA 用) */
    fun phylanovaGroups(): Map<String, String> = mapOf(
        "A" to "g1", "B" to "g1", "C" to "g2", "D" to "g2", "E" to "g1",
    )

    // ============== Tuple List (Cohort 用) ==============

    /**
     * 把 "(10,5),(8,3),..." 形式的字符串转 List<List<Double>>
     *  - 每对必须 2 个数字
     *  - 解析失败抛 IllegalArgumentException
     */
    fun parseTupleList(text: String, context: android.content.Context? = null): List<List<Double>> {
        val clean = text.replace(" ", "").replace("(", "").replace(")", "")
        if (clean.isBlank()) return emptyList()
        return clean.split(",").chunked(2).map { pair ->
            if (pair.size != 2) {
                val msg = if (context != null) {
                    context.getString(com.paleoast.android.R.string.demo_pair_error, pair.toString())
                } else {
                    "Each pair must contain 2 numbers: $pair"
                }
                throw IllegalArgumentException(msg)
            }
            listOf(pair[0].toDouble(), pair[1].toDouble())
        }
    }

    // ============== Group Inference (ANOSIM / PERMANOVA / LDA / SIMPER) ==============
    //
    // v0.7.4 工业级:
    //   1) 优先从 rowLabels 提取 group 信息 (前缀 / 下划线前 token / '-' 前 token)
    //   2) rowLabels 不可用或全相同时, fallback 到顺序硬 split
    //   3) 公开 API 保持 List<Int> 签名 (向后兼容, 24 Tab 调用方不需改)

    /**
     * 从 rowLabels 提取 group id:
     *   - "site_A_001" → 0 (A)
     *   - "group-A-specimen3" → 0 (A)
     *   - 全相同 label → empty list (无法推断, 让调用方 fallback)
     *
     * 启发式: 提取首个非数字 token (字母段) 作为 group key
     */
    fun inferGroupsFromLabels(rowLabels: List<String>): List<Int> {
        if (rowLabels.isEmpty()) return emptyList()
        val groups = rowLabels.map { extractGroupKey(it) }
        // 全相同 (没 group 信息) → empty (让调用方 fallback)
        // 但只 1 个 label 时返回 [0] (单点也是合法 group)
        if (groups.size == 1) return listOf(0)
        // 按**首次出现**顺序分配 group id (不是字母序 — 中英混排会乱)
        val orderedDistinct = LinkedHashSet<String>()
        for (g in groups) orderedDistinct.add(g)
        if (orderedDistinct.size <= 1) return emptyList()
        val indexMap = orderedDistinct.withIndex().associate { (i, g) -> g to i }
        return groups.map { indexMap[it] ?: 0 }
    }

    /**
     * 从单个 label 提取 group key.
     *
     * 启发式 (按优先级):
     *  1. 找非数字段中**最长**的 (group 名通常最长, "site" / "group" / "specimen" 短)
     *  2. 兼容分隔符: `_` / `-` / `.` / 空格 / 中文逗号
     *  3. 兼容中英: 保护区甲 → 完整保留
     *
     * 例子:
     *  - "site_A_001"     → "A"
     *  - "group-A-spec3"  → "A"
     *  - "A_1"            → "A"
     *  - "保护区甲_001"   → "保护区甲"
     *  - "sample_001"     → "sample" (fallback, group = sample)
     */
    private fun extractGroupKey(label: String): String {
        // 切分: 字母段 vs 数字段
        val tokens = Regex("""[A-Za-z\u4e00-\u9fa5]+|\d+""").findAll(label).map { it.value }.toList()
        val alphaTokens = tokens.filter { it.any { c -> c.isLetter() } }
        if (alphaTokens.isEmpty()) return ""
        // 取**最短**的 alpha token (启发式: prefix "site" / "group" / "specimen" 较长,
        // 真实 group 名如 "A" / "B" / "保护区甲" 通常最短)
        return alphaTokens.minBy { it.length }
    }

    /**
     * 推断 2 个 group (ANOSIM / PERMANOVA / LDA / SIMPER)
     *
     * 优先从 rowLabels 提取, fallback 顺序切半.
     */
    fun inferBinaryGroups(rowLabels: List<String>, n: Int = rowLabels.size): List<Int> {
        val fromLabels = inferGroupsFromLabels(rowLabels)
        if (fromLabels.size == n && fromLabels.toSet().size == 2) {
            // 已经是 2-group, 0/1 重新映射 (按首次出现顺序)
            val ordered = LinkedHashSet<Int>()
            for (g in fromLabels) ordered.add(g)
            val (g0, g1) = ordered.toList()
            return fromLabels.map { if (it == g0) 0 else 1 }
        }
        // Fallback: 顺序切半
        val half = n / 2
        return List(n) { if (it < half) 0 else 1 }
    }

    /**
     * 推断 3 个 group (Kruskal-Wallis / 3-way ANOVA)
     *
     * 优先从 rowLabels 提取, fallback 三等分.
     */
    fun inferThreeGroups(rowLabels: List<String>, n: Int = rowLabels.size): List<Int> {
        val fromLabels = inferGroupsFromLabels(rowLabels)
        if (fromLabels.size == n && fromLabels.toSet().size >= 3) {
            // 已有 3+ group, 按首次出现顺序映射 0,1,2,...
            val ordered = LinkedHashSet<Int>()
            for (g in fromLabels) ordered.add(g)
            val map = ordered.withIndex().associate { (i, g) -> g to i }
            return fromLabels.map { map[it] ?: 0 }
        }
        val third = n / 3
        return List(n) { i ->
            when {
                i < third -> 0
                i < 2 * third -> 1
                else -> 2
            }
        }
    }
}
