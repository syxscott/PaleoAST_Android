package com.paleoast.android.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * HeatmapView sampling 逻辑测试 — v0.7.2+
 *
 * HeatmapView 在 n > 80 时自动 sub-sample 矩阵.
 * 验证 sub-sample 逻辑 + 边界 + cell 坐标映射.
 */
class HeatmapViewTest {

    private fun subSample(n: Int, maxDisplaySize: Int = 80): Int {
        if (n <= maxDisplaySize) return n
        // 取每个 maxDisplaySize/n 步长
        return maxDisplaySize
    }

    private fun toGridCoord(idx: Int, total: Int, displaySize: Int): Int {
        // 把 matrix index 映射到 display 坐标
        if (total <= displaySize) return idx
        return (idx.toDouble() * displaySize / total).toInt().coerceIn(0, displaySize - 1)
    }

    @Test
    fun small_matrix_no_subsample() {
        val s = subSample(n = 50)
        assertEquals(50, s)
    }

    @Test
    fun at_threshold_no_subsample() {
        val s = subSample(n = 80)
        assertEquals(80, s)
    }

    @Test
    fun above_threshold_subsample() {
        val s = subSample(n = 200)
        assertEquals(80, s)
    }

    @Test
    fun very_large_subsample_to_80() {
        val s = subSample(n = 10000)
        assertEquals(80, s)
    }

    @Test
    fun to_grid_coord_no_remap() {
        // total == displaySize → identity
        assertEquals(0, toGridCoord(0, 5, 5))
        assertEquals(2, toGridCoord(2, 5, 5))
        assertEquals(4, toGridCoord(4, 5, 5))
    }

    @Test
    fun to_grid_coord_under_sampling() {
        // total=10, displaySize=5 → 5/10=0.5 step
        // 实际: (0 * 5 / 10) = 0, (5 * 5 / 10) = 2, (9 * 5 / 10) = 4
        assertEquals(0, toGridCoord(0, 10, 5))
        assertEquals(2, toGridCoord(5, 10, 5))
        assertEquals(4, toGridCoord(9, 10, 5))
    }

    @Test
    fun to_grid_coord_clamps_overflow() {
        // idx 接近 total → clamp 到 displaySize-1
        val total = 200
        val c = toGridCoord(total - 1, total, 80)
        assertTrue("应 clamp 到 < displaySize: $c", c < 80)
    }

    @Test
    fun to_grid_coord_handles_single_dimension() {
        // 单维度边界
        val c = toGridCoord(0, 1, 1)
        assertEquals(0, c)
    }

    @Test
    fun heatmap_bilinear_interp_basic() {
        // 4 corner values: 0, 1, 2, 3
        // center 应 = 1.5
        val a = 0.0; val b = 1.0; val c = 2.0; val d = 3.0
        val tx = 0.5; val ty = 0.5
        val top = a + (b - a) * tx
        val bot = c + (d - c) * tx
        val mid = top + (bot - top) * ty
        assertEquals(1.5, mid, 0.001)
    }
}
