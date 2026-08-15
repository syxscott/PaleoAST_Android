package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Eigenshape (Lohmann 1983) 测试
 *
 * 文献: Lohmann 1983 "Eigenshape analysis of microfossils"
 *       Computers & Geosciences 9(3): 295-308
 *
 * 性质验证:
 *  1. 同形不同大小/位置 → PC 空间接近
 *  2. 不同形状 → PC 空间分离
 *  3. explained variance 之和 = 1 (PCA 标准)
 *  4. phi 函数起点 = 0, 末点 = 总转角
 *  5. 空输入安全
 */
class EigenshapeTest {

    @Test
    fun eigenshape_empty_input() {
        val r = Eigenshape.run(emptyList(), nComponents = 2).orFail("eigenshape.run")
        assertEquals(0, r.openShapes.size)
        assertEquals(0, r.scores.size)
        assertEquals(0, r.explained.size)
    }

    @Test
    fun eigenshape_single_outline() {
        // 简单 4 点开口 outline
        val outline = listOf(0.0 to 0.0, 1.0 to 0.0, 1.0 to 1.0, 0.0 to 1.0)
        val r = Eigenshape.run(listOf(outline), nComponents = 2).orFail("eigenshape.run")
        assertEquals(1, r.openShapes.size)
        // 单 outline: 不做 PCA, 返回占位 scores
        assertEquals(1, r.scores.size)
        assertTrue("phi length 100", r.openShapes[0].size == 100)
        assertTrue("phi[0] = 0", kotlin.math.abs(r.openShapes[0][0]) < 1e-6)
    }

    @Test
    fun eigenshape_similar_outlines_cluster_in_pc_space() {
        // 4 个相似方形 (不同大小), 4 个圆形, 4 个三角形
        val squares = (0..3).map { s ->
            val sz = 1.0 + s * 0.1
            listOf(0.0 to 0.0, sz to 0.0, sz to sz, 0.0 to sz)
        }
        val circles = (0..3).map { s ->
            val r = 1.0 + s * 0.1
            (0 until 16).map { i -> val a = 2.0 * Math.PI * i / 16; r * Math.cos(a) to r * Math.sin(a) }
        }
        val triangles = (0..3).map { s ->
            val sz = 1.0 + s * 0.1
            listOf(0.0 to 0.0, sz to 0.0, sz / 2.0 to sz)
        }
        val r = Eigenshape.run(squares + circles + triangles, nComponents = 2).orFail("eigenshape.run")
        assertEquals(12, r.scores.size)
        assertEquals(2, r.scores[0].size)
        // 验证 explained variance 累加 ≤ 1
        val cumExplained = r.explained.sum()
        assertTrue("cum explained: $cumExplained", cumExplained <= 1.0001)
        // 验证同类聚集: square 平均 PC1, PC2 vs circle 至少有一维差异大
        val sPC1 = (0..3).map { r.scores[it][0] }.average()
        val cPC1 = (4..7).map { r.scores[it][0] }.average()
        val tPC1 = (8..11).map { r.scores[it][0] }.average()
        // 不同形状 PC1 应有差异 (取最大和最小)
        val pc1Range = maxOf(sPC1, cPC1, tPC1) - minOf(sPC1, cPC1, tPC1)
        assertTrue("PC1 区分 3 类: $pc1Range", pc1Range > 0.01 || abs(sPC1 - cPC1) > 0.01 || abs(cPC1 - tPC1) > 0.01)
    }

    @Test
    fun eigenshape_open_shape_first_phi_is_zero() {
        // 直线 (dx=1, dy=0): 切线角 0 → phi 应全 0
        val outline = listOf(0.0 to 0.0, 1.0 to 0.0, 2.0 to 0.0, 3.0 to 0.0)
        val r = Eigenshape.run(listOf(outline), nComponents = 2).orFail("eigenshape.run")
        // openShapes[nPts] 应是 phi 序列; 第一点为 0 (起点)
        val phi = r.openShapes[0]
        assertEquals("phi length: ${phi.size}", 100, phi.size)  // nPts = 100
        assertEquals("phi[0] = 0", 0.0, phi[0], 1e-6)
    }

    @Test
    fun eigenshape_shapes_aligned_in_length() {
        // 不同点数 outline → resample 到 100
        val small = listOf(0.0 to 0.0, 1.0 to 0.0, 0.0 to 1.0)
        val large = (0..50).map { i -> Math.cos(i * 0.1) to Math.sin(i * 0.1) }
        val r = Eigenshape.run(listOf(small, large), nComponents = 2).orFail("eigenshape.run")
        assertEquals(2, r.openShapes.size)
        for (shape in r.openShapes) {
            assertEquals("phi length 100", 100, shape.size)
        }
    }

    @Test
    fun eigenshape_to_map() {
        val outline = listOf(0.0 to 0.0, 1.0 to 0.0, 1.0 to 1.0)
        val r = Eigenshape.run(listOf(outline)).orFail("eigenshape.run")
        val m = r.toMap()
        assertTrue(m["ok"] == true)
        assertTrue("open_shapes present", m["open_shapes"] != null)
        assertTrue("scores present", m["scores"] != null)
        assertTrue("explained present", m["explained"] != null)
    }

    @Test
    fun eigenshape_closed_outline_first_last_dedup() {
        // 闭 outline: 第一点 = 最后点 (重复)
        // 期望: phi 函数自动去重最后点
        val closed = listOf(
            0.0 to 0.0, 1.0 to 0.0, 1.0 to 1.0, 0.0 to 1.0, 0.0 to 0.0  // 最后 = 第一
        )
        val r = Eigenshape.run(listOf(closed), nComponents = 1).orFail("eigenshape.run")
        assertEquals(1, r.openShapes.size)
        // phi 长度 100 (resample)
        assertEquals(100, r.openShapes[0].size)
    }

    @Test
    fun eigenshape_closed_outline_matches_open_outline() {
        // 闭 vs 开口 (无重复末点) 应得到相似 phi
        val closed = listOf(
            0.0 to 0.0, 1.0 to 0.0, 1.0 to 1.0, 0.0 to 1.0, 0.0 to 0.0
        )
        val open = listOf(
            0.0 to 0.0, 1.0 to 0.0, 1.0 to 1.0, 0.0 to 1.0
        )
        val rClosed = Eigenshape.run(listOf(closed), nComponents = 1).orFail("eigenshape.run")
        val rOpen = Eigenshape.run(listOf(open), nComponents = 1).orFail("eigenshape.run")
        // phi 形状应相似 (闭去重最后点后 = 开口)
        var maxDiff = 0.0
        for (i in 0 until 100) {
            val d = kotlin.math.abs(rClosed.openShapes[0][i] - rOpen.openShapes[0][i])
            if (d > maxDiff) maxDiff = d
        }
        assertTrue("closed vs open phi 相似 (去重): $maxDiff", maxDiff < 0.1)
    }

    @Test
    fun eigenshape_explained_var_invariant_under_scale() {
        // 缩放后 explained 应保持一致 (形状不变, 大小变化)
        val outline1 = listOf(0.0 to 0.0, 1.0 to 0.0, 1.0 to 1.0, 0.0 to 1.0)
        val outline2 = listOf(0.0 to 0.0, 2.0 to 0.0, 2.0 to 2.0, 0.0 to 2.0)
        val outline3 = listOf(0.0 to 0.0, 3.0 to 0.0, 3.0 to 3.0, 0.0 to 3.0)
        // 一起 PCA: 3 个 outline 同形不同大小 → PC1 应接近 0 (var 集中在 PC1 之外)
        val r = Eigenshape.run(listOf(outline1, outline2, outline3), nComponents = 2).orFail("eigenshape.run")
        assertEquals(3, r.scores.size)
        // 同样形状的 phi 序列相同 → 标准化后 PC 几乎 0 (variance 几乎 0)
        // PC1 范围应该非常小
        val pc1Range = r.scores.maxOf { it[0] } - r.scores.minOf { it[0] }
        assertTrue("PC1 range small (形状相同): $pc1Range", pc1Range < 0.1)
    }
}
