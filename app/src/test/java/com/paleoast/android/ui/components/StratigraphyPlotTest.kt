// ============================================================================
// TEST: StratigraphyPlot 组件 (v1.6.0+)
// ============================================================================

package com.paleoast.android.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class StratigraphyPlotTest {

    @Test
    fun conissMerge_basic() {
        val m = ConissMerge(
            dissimilarity = 0.5,
            leftSize = 2,
            rightSize = 3,
            memberIds = listOf(0, 1, 2, 3, 4),
        )
        assertEquals(0.5, m.dissimilarity, 0.001)
        assertEquals(5, m.memberIds.size)
    }

    @Test
    fun stratigraphyData_basic() {
        val data = StratigraphyData(
            title = "CONISS - 5 samples",
            sampleNames = listOf("S1", "S2", "S3", "S4", "S5"),
            merges = listOf(
                ConissMerge(0.2, 1, 1, listOf(0, 1)),
                ConissMerge(0.5, 2, 1, listOf(0, 1, 2)),
                ConissMerge(0.8, 2, 2, listOf(0, 1, 2, 3)),
                ConissMerge(1.0, 4, 1, listOf(0, 1, 2, 3, 4)),
            ),
            cutHeight = 0.6,
        )
        assertEquals(5, data.sampleNames.size)
        assertEquals(4, data.merges.size)  // n_samples - 1 merges
        assertEquals(0.6, data.cutHeight!!, 0.001)
    }

    @Test
    fun stratigraphyData_noCutHeight() {
        val data = StratigraphyData(
            sampleNames = listOf("A", "B"),
            merges = listOf(ConissMerge(0.3, 1, 1, listOf(0, 1))),
        )
        assertEquals(null, data.cutHeight)
    }
}
