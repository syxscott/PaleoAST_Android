// ============================================================================
// TEST: TpsDeformationGrid 组件 (v1.6.0+)
// ============================================================================

package com.paleoast.android.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class TpsDeformationGridTest {

    @Test
    fun tpsData_basic() {
        val source = listOf(0.0 to 0.0, 1.0 to 0.0, 0.0 to 1.0, 1.0 to 1.0)
        val target = listOf(0.0 to 0.0, 1.2 to 0.1, -0.1 to 1.1, 1.1 to 1.2)
        val data = TpsDeformationData(
            sourceLandmarks = source,
            targetLandmarks = target,
            gridSize = 8,
        )
        assertEquals(4, data.sourceLandmarks.size)
        assertEquals(4, data.targetLandmarks.size)
        assertEquals(8, data.gridSize)
    }

    @Test
    fun tpsData_source_target_must_match_length() {
        // 设计上要求等长 (TPS 算法约束)
        val source = listOf(0.0 to 0.0, 1.0 to 1.0)
        val target = listOf(0.5 to 0.5, 1.5 to 1.5)
        val data = TpsDeformationData(source, target)
        assertEquals(source.size, data.targetLandmarks.size)
    }

    @Test
    fun tpsData_customSmoothing() {
        val data = TpsDeformationData(
            sourceLandmarks = listOf(0.0 to 0.0),
            targetLandmarks = listOf(0.0 to 0.0),
            gridSize = 16,
            smoothing = 2.5,
        )
        assertEquals(16, data.gridSize)
        assertEquals(2.5, data.smoothing, 0.001)
    }
}
