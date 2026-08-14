package com.paleoast.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * PCoAResult.fromMap 单元测试 — v0.7.0+
 *
 * 验证 PCoA 返回的 distance_matrix / row_labels 能正确解析 (新加字段)
 */
class PCoAResultTest {

    @Test
    fun `fromMap parses distance matrix and row labels v0_7_0_plus`() {
        val m = mapOf(
            "coordinates" to listOf(
                listOf(0.1, 0.2),
                listOf(0.3, 0.4),
                listOf(0.5, 0.6),
            ),
            "eigenvalues" to listOf(0.5, 0.3),
            "proportion_explained" to listOf(0.6, 0.4),
            "distance_metric" to "bray_curtis",
            "distance_matrix" to listOf(
                listOf(0.0, 0.5, 0.7),
                listOf(0.5, 0.0, 0.6),
                listOf(0.7, 0.6, 0.0),
            ),
            "row_labels" to listOf("A", "B", "C"),
        )
        val r = PCoAResult.fromMap(m)
        assertEquals(3, r.coordinates.size)
        assertEquals(0.5, r.eigenvalues[0], 0.001)
        assertEquals("bray_curtis", r.distanceMetric)
        assertEquals(3, r.distanceMatrix.size)
        assertEquals(3, r.distanceMatrix[0].size)
        assertEquals(0.0, r.distanceMatrix[0][0], 0.001)
        assertEquals(0.7, r.distanceMatrix[0][2], 0.001)
        assertEquals(listOf("A", "B", "C"), r.rowLabels)
    }

    @Test
    fun `fromMap handles missing distance matrix gracefully`() {
        val m = mapOf(
            "coordinates" to listOf(listOf(0.0, 0.0)),
            "eigenvalues" to listOf(1.0),
            "proportion_explained" to listOf(1.0),
        )
        val r = PCoAResult.fromMap(m)
        assertTrue("distance matrix should default to empty when missing", r.distanceMatrix.isEmpty())
        assertTrue("row labels should default to empty when missing", r.rowLabels.isEmpty())
    }
}
