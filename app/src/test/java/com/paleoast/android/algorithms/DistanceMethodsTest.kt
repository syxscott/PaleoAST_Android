package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

/**
 * DistanceMethodsTest — 距离矩阵 (Euclidean + Bray-Curtis)
 *
 * 对照 Python scipy.spatial.distance 参考值, 容差 1e-9
 */
class DistanceMethodsTest {

    private val data = listOf(
        listOf(0.0, 0.0),
        listOf(3.0, 4.0),  // d(0,1) = 5
        listOf(1.0, 1.0)   // d(0,2) = sqrt(2), d(1,2) = sqrt(13)
    )

    @Test
    fun euclidean_matrix_diagonal_is_zero() {
        val r = DistanceMethods.compute(data, metric = "euclidean")
        for (i in 0 until 3) {
            assertEquals("d[$i][$i]", 0.0, r.matrix[i][i], 1e-12)
        }
    }

    @Test
    fun euclidean_matrix_is_symmetric() {
        val r = DistanceMethods.compute(data, metric = "euclidean")
        for (i in 0 until 3) for (j in 0 until 3) {
            assertEquals("d[$i][$j] == d[$j][$i]",
                r.matrix[i][j], r.matrix[j][i], 1e-12)
        }
    }

    @Test
    fun euclidean_d_0_1_is_5() {
        // (0,0) and (3,4) → sqrt(9+16) = 5
        val r = DistanceMethods.compute(data, metric = "euclidean")
        assertEquals(5.0, r.matrix[0][1], 1e-12)
        assertEquals(5.0, r.matrix[1][0], 1e-12)
    }

    @Test
    fun euclidean_d_0_2_is_sqrt2() {
        // (0,0) and (1,1) → sqrt(2)
        val r = DistanceMethods.compute(data, metric = "euclidean")
        assertEquals(sqrt(2.0), r.matrix[0][2], 1e-12)
    }

    @Test
    fun euclidean_d_1_2_is_sqrt13() {
        // (3,4) and (1,1) → sqrt(4+9) = sqrt(13)
        val r = DistanceMethods.compute(data, metric = "euclidean")
        assertEquals(sqrt(13.0), r.matrix[1][2], 1e-12)
    }

    @Test
    fun brayCurtis_diagonal_is_zero() {
        val r = DistanceMethods.compute(data, metric = "bray_curtis")
        for (i in 0 until 3) {
            assertEquals("d[$i][$i]", 0.0, r.matrix[i][i], 1e-12)
        }
    }

    @Test
    fun brayCurtis_is_symmetric_and_in_unit_range() {
        val r = DistanceMethods.compute(data, metric = "bray_curtis")
        for (i in 0 until 3) for (j in 0 until 3) {
            assertEquals("d[$i][$j] == d[$j][$i]",
                r.matrix[i][j], r.matrix[j][i], 1e-12)
            assertTrue("d[$i][$j] in [0,1]", r.matrix[i][j] in 0.0..1.0)
        }
    }

    @Test
    fun brayCurtis_simple_case() {
        // (0,0) and (1,1): num = 2, den = 2, BC = 1
        val d2 = listOf(listOf(0.0, 0.0), listOf(1.0, 1.0))
        val r = DistanceMethods.compute(d2, metric = "bray_curtis")
        assertEquals(1.0, r.matrix[0][1], 1e-12)
    }

    @Test
    fun brayCurtis_identical_is_zero() {
        val d2 = listOf(listOf(1.0, 2.0), listOf(1.0, 2.0))
        val r = DistanceMethods.compute(d2, metric = "bray_curtis")
        assertEquals(0.0, r.matrix[0][1], 1e-12)
    }

    @Test
    fun default_metric_is_euclidean() {
        val r = DistanceMethods.compute(data)
        assertEquals("euclidean", r.metric)
    }

    @Test
    fun auto_labels_when_empty() {
        val r = DistanceMethods.compute(data)
        assertEquals(3, r.labels.size)
        assertEquals("sample_0", r.labels[0])
        assertEquals("sample_2", r.labels[2])
    }

    @Test
    fun custom_labels_propagated() {
        val r = DistanceMethods.compute(data, labels = listOf("a", "b", "c"))
        assertEquals(listOf("a", "b", "c"), r.labels)
    }
}
