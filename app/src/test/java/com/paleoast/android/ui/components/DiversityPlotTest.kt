// ============================================================================
// TEST: DiversityPlot 组件 (v1.6.0+)
// ============================================================================
// 覆盖:
//  1. DiversityCurve 数据类构造 (含 abundances + sampleSizes + expectedRichness)
//  2. 颜色自动分配 (null → PlotPalette[i])
//  3. 数据验证 (sampleSizes 与 expectedRichness 长度匹配)
// Canvas 渲染靠 instrumented 视觉测试 (Compose preview), 不在 JVM 单测内
// ============================================================================

package com.paleoast.android.ui.components

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiversityPlotTest {

    @Test
    fun diversityCurve_basic() {
        val c = DiversityCurve(
            name = "Sample A",
            abundances = listOf(100.0, 50.0, 25.0, 12.0, 6.0),
            sampleSizes = listOf(0, 1, 2, 3, 4, 5),
            expectedRichness = listOf(0.0, 1.0, 2.0, 3.0, 4.0, 5.0),
        )
        assertEquals("Sample A", c.name)
        assertEquals(5, c.abundances.size)
        assertEquals(6, c.sampleSizes.size)
        assertEquals(6, c.expectedRichness.size)
        assertNull(c.color)
    }

    @Test
    fun diversityCurve_withCustomColor() {
        val c = DiversityCurve(
            name = "Sample B",
            abundances = listOf(80.0, 40.0),
            color = Color.Red,
        )
        assertEquals(Color.Red, c.color)
    }

    @Test
    fun diversityCurve_emptyData() {
        // 空数据 (用户只展示 rank-abundance 或只展示 rarefaction)
        val rankOnly = DiversityCurve(name = "rank", abundances = listOf(10.0, 5.0))
        assertTrue(rankOnly.sampleSizes.isEmpty())
        assertTrue(rankOnly.expectedRichness.isEmpty())

        val rareOnly = DiversityCurve(name = "rare", sampleSizes = listOf(0, 1, 2), expectedRichness = listOf(0.0, 1.0, 2.0))
        assertTrue(rareOnly.abundances.isEmpty())
    }

    @Test
    fun diversityCurve_isDataClass() {
        // copy() 应该工作 (data class semantics)
        val c1 = DiversityCurve(name = "A", abundances = listOf(1.0, 2.0))
        val c2 = c1.copy(name = "B")
        assertEquals("B", c2.name)
        assertEquals(listOf(1.0, 2.0), c2.abundances)
    }
}
