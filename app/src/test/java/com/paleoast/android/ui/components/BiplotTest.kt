// ============================================================================
// TEST: Biplot 组件 (v1.6.0+)
// ============================================================================
// Canvas 渲染靠 instrumented 视觉测试, 这里只测数据类
// ============================================================================

package com.paleoast.android.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class BiplotTest {

    @Test
    fun biplotData_basic() {
        val data = BiplotData(
            title = "PCA",
            scores = listOf(
                1.0 to 2.0,
                3.0 to 4.0,
                5.0 to 6.0,
            ),
            loadings = listOf(
                (0.7 to 0.3) to "var1",
                (0.2 to 0.9) to "var2",
            ),
        )
        assertEquals("PCA", data.title)
        assertEquals(3, data.scores.size)
        assertEquals(2, data.loadings.size)
        assertEquals(null, data.groupLabels)
    }

    @Test
    fun biplotData_withGroups() {
        val data = BiplotData(
            scores = listOf(1.0 to 1.0, 2.0 to 2.0, 3.0 to 3.0),
            loadings = listOf((0.5 to 0.5) to "x"),
            groupLabels = listOf("A", "A", "B"),
        )
        assertEquals(3, data.groupLabels?.size)
        assertEquals(listOf("A", "A", "B"), data.groupLabels)
    }

    @Test
    fun biplotData_customPointSize() {
        val data = BiplotData(
            scores = listOf(1.0 to 1.0),
            loadings = emptyList(),
            pointSize = 8f,
        )
        assertEquals(8f, data.pointSize, 0.001f)
    }

    @Test
    fun biplotData_arrowScale() {
        val data = BiplotData(
            scores = listOf(1.0 to 1.0),
            loadings = listOf((1.0 to 1.0) to "x"),
            arrowScale = 1.5,
        )
        assertEquals(1.5, data.arrowScale, 0.001)
    }
}
