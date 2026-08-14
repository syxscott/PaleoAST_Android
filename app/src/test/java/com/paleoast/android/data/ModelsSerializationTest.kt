package com.paleoast.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Models fromMap 边界测试 — v0.7.3
 *
 * 覆盖 Models.kt 中所有 fromMap() 的 9 种 defensive 路径:
 *  1. 完整 map 正常解析
 *  2. 空 map → 全部 default
 *  3. 缺字段 → 该字段 default
 *  4. 错类型字段 (期望 Number 拿到 String) → 0/empty
 *  5. 嵌套 List 内部类型错 (scores 内部是 String) → 该 row empty
 *  6. null value → safe 处理 (不抛)
 *  7. Long/Int/Float 数字类型互转
 *  8. 大数字精度 (Double.MAX_VALUE / 极小)
 *  9. 特殊浮点 (NaN / Infinity)
 */
class ModelsSerializationTest {

    // ============== MatrixSummary ==============

    @Test
    fun `MatrixSummary full map parses correctly`() {
        val m = mapOf<String, Any?>(
            "n_rows" to 100,
            "n_cols" to 5,
            "mean" to listOf(1.0, 2.0, 3.0, 4.0, 5.0),
            "std" to listOf(0.5, 0.6, 0.7, 0.8, 0.9),
            "min" to listOf(0.0, 1.0, 2.0, 3.0, 4.0),
            "max" to listOf(2.0, 3.0, 4.0, 5.0, 6.0),
            "missing_count" to listOf(0, 0, 0, 0, 0),
        )
        val s = MatrixSummary.fromMap(m)
        assertEquals(100, s.nRows)
        assertEquals(5, s.nCols)
        assertEquals(5, s.mean.size)
        assertEquals(0.5, s.std[0], 1e-9)
    }

    @Test
    fun `MatrixSummary empty map returns defaults`() {
        val s = MatrixSummary.fromMap(emptyMap())
        assertEquals(0, s.nRows)
        assertEquals(0, s.nCols)
        assertTrue(s.mean.isEmpty())
        assertTrue(s.std.isEmpty())
        assertTrue(s.missingCount.isEmpty())
    }

    @Test
    fun `MatrixSummary wrong-type list returns empty list for that field`() {
        val m = mapOf<String, Any?>(
            "n_rows" to 10,
            "mean" to listOf("a", "b", "c"),  // 错类型
            "std" to listOf(0.1, 0.2),         // 正确
        )
        val s = MatrixSummary.fromMap(m)
        assertEquals(10, s.nRows)
        assertTrue(s.mean.isEmpty())  // String → empty
        assertEquals(2, s.std.size)   // Number → ok
    }

    // ============== PCAResult ==============

    @Test
    fun `PCAResult full map parses scores loadings eigenvalues`() {
        val m = mapOf<String, Any?>(
            "scores" to listOf(listOf(0.1, 0.2), listOf(0.3, 0.4)),
            "loadings" to listOf(listOf(0.5, 0.6, 0.7), listOf(0.8, 0.9, 1.0)),
            "eigenvalues" to listOf(2.5, 1.5),
            "explained_variance" to listOf(0.625, 0.375),
            "cumulative_variance" to listOf(0.625, 1.0),
            "mean_vector" to listOf(0.0, 0.0, 0.0),
            "n_components" to 2,
            "method" to "covariance",
            "row_labels" to listOf("sp1", "sp2"),
        )
        val r = PCAResult.fromMap(m)
        assertEquals(2, r.scores.size)
        assertEquals(2, r.loadings.size)
        assertEquals(3, r.loadings[0].size)  // k×p: 2 rows × 3 cols
        assertEquals(0.5, r.loadings[0][0], 1e-9)
        assertEquals(0.625, r.explainedVariance[0], 1e-9)
        assertEquals(1.0, r.cumulativeVariance[1], 1e-9)
        assertEquals("covariance", r.method)
    }

    @Test
    fun `PCAResult scores with malformed inner row returns empty row`() {
        val m = mapOf<String, Any?>(
            "scores" to listOf(
                listOf(1.0, 2.0),
                "invalid_row",        // 错类型 — 不是 List
                listOf("x", "y"),     // 内部 String — 全部 mapNotNull 跳过
                listOf(3.0, 4.0),
            ),
        )
        val r = PCAResult.fromMap(m)
        assertEquals(4, r.scores.size)        // 4 row (空和 有效 都有)
        assertEquals(2, r.scores[0].size)    // row 0: 1.0, 2.0
        assertTrue(r.scores[1].isEmpty())     // row 1: invalid → empty
        assertTrue(r.scores[2].isEmpty())     // row 2: String → empty
        assertEquals(2, r.scores[3].size)    // row 3: 3.0, 4.0
    }

    @Test
    fun `PCAResult rowLabels can be nullable values coerced to string`() {
        val m = mapOf<String, Any?>(
            "row_labels" to listOf("a", null, "c", 42),  // mixed types
        )
        val r = PCAResult.fromMap(m)
        // mapNotNull { it?.toString() } — null 跳过, 42 → "42"
        assertEquals(3, r.rowLabels.size)
        assertEquals("a", r.rowLabels[0])
        assertEquals("c", r.rowLabels[1])
        assertEquals("42", r.rowLabels[2])
    }

    // ============== PCoAResult ==============

    @Test
    fun `PCoAResult preserves negative eigenvalues (R cmdscale convention)`() {
        val m = mapOf<String, Any?>(
            "coordinates" to listOf(listOf(0.1, 0.2)),
            "eigenvalues" to listOf(2.5, -0.3, 1.0),  // PCoA 允许负特征值
            "proportion_explained" to listOf(0.7, -0.1, 0.4),
            "distance_metric" to "bray_curtis",
        )
        val r = PCoAResult.fromMap(m)
        assertEquals(3, r.eigenvalues.size)
        assertEquals(-0.3, r.eigenvalues[1], 1e-9)
        assertEquals(-0.1, r.proportionExplained[1], 1e-9)
        assertEquals("bray_curtis", r.distanceMetric)
    }

    @Test
    fun `PCoAResult empty returns all defaults`() {
        val r = PCoAResult.fromMap(emptyMap())
        assertTrue(r.coordinates.isEmpty())
        assertTrue(r.eigenvalues.isEmpty())
        assertEquals("", r.distanceMetric)
    }

    // ============== NMDSResult ==============

    @Test
    fun `NMDSResult stress defaults to NaN when missing`() {
        val m = mapOf<String, Any?>(
            "coordinates" to listOf(listOf(0.1, 0.2)),
            "n_iterations" to 50,
            "converged" to true,
        )
        val r = NMDSResult.fromMap(m)
        assertTrue("stress should be NaN by default", r.stress.isNaN())
        assertEquals(50, r.nIterations)
        assertTrue(r.converged)
    }

    @Test
    fun `NMDSResult stress parses non-finite values correctly`() {
        val m = mapOf<String, Any?>(
            "stress" to Double.POSITIVE_INFINITY,
            "converged" to false,
        )
        val r = NMDSResult.fromMap(m)
        assertEquals(Double.POSITIVE_INFINITY, r.stress, 0.0)
        assertEquals(false, r.converged)
    }

    // ============== DiversityResult ==============

    @Test
    fun `DiversityResult nested indices map parses correctly`() {
        val m = mapOf<String, Any?>(
            "taxa_count" to 42,
            "indices" to mapOf(
                "shannon" to mapOf("value" to 2.5, "ci" to listOf(2.0, 3.0)),
                "simpson" to mapOf("value" to 0.85),
                "fisher_alpha" to mapOf("value" to 5.0),
                "pielou" to mapOf("value" to 0.78),
                "margalef" to mapOf("value" to 3.2),
            ),
        )
        val r = DiversityResult.fromMap(m)
        assertEquals(2.5, r.shannon, 1e-9)
        assertEquals(0.85, r.simpson, 1e-9)
        assertEquals(5.0, r.fisherAlpha, 1e-9)
        assertEquals(0.78, r.pielou, 1e-9)
        assertEquals(3.2, r.margalef, 1e-9)
        assertEquals(42, r.observed)
    }

    @Test
    fun `DiversityResult empty map returns all zeros`() {
        val r = DiversityResult.fromMap(emptyMap())
        assertEquals(0.0, r.shannon, 0.0)
        assertEquals(0.0, r.simpson, 0.0)
        assertEquals(0, r.observed)
        assertEquals(0.0, r.chao1, 0.0)
    }

    @Test
    fun `DiversityResult missing index key returns 0`() {
        val m = mapOf<String, Any?>(
            "indices" to mapOf("shannon" to mapOf("value" to 1.0)),
            // simpson, chao1, fisher_alpha, pielou, margalef 都缺
        )
        val r = DiversityResult.fromMap(m)
        assertEquals(1.0, r.shannon, 1e-9)
        assertEquals(0.0, r.simpson, 0.0)
    }

    @Test
    fun `DiversityResult malformed index entry returns 0`() {
        val m = mapOf<String, Any?>(
            "indices" to mapOf("shannon" to "not a map"),  // 错类型
        )
        val r = DiversityResult.fromMap(m)
        // 内部 `as? Map` 失败 → return 0.0
        assertEquals(0.0, r.shannon, 0.0)
    }

    // ============== RarefactionCurve ==============

    @Test
    fun `RarefactionCurve empty map returns empty lists`() {
        val r = RarefactionCurve.fromMap(emptyMap())
        assertTrue(r.sampleSizes.isEmpty())
        assertTrue(r.expectedRichness.isEmpty())
    }

    @Test
    fun `RarefactionCurve full map parses`() {
        val m = mapOf<String, Any?>(
            "sample_sizes" to listOf(10.0, 20.0, 30.0),
            "expected_richness" to listOf(5.0, 8.0, 10.0),
        )
        val r = RarefactionCurve.fromMap(m)
        assertEquals(3, r.sampleSizes.size)
        assertEquals(5.0, r.expectedRichness[0], 1e-9)
    }

    // ============== KernelInfo ==============

    @Test
    fun `KernelInfo full map parses all version fields`() {
        val m = mapOf<String, Any?>(
            "paleoast_version" to "0.5.0",
            "python_version" to "3.11.6",
            "numpy_version" to "2.0.0",
            "scipy_version" to "1.13.0",
            "sklearn_version" to "1.5.0",
            "platform" to "linux-aarch64",
        )
        val k = KernelInfo.fromMap(m)
        assertEquals("0.5.0", k.paleoastVersion)
        assertEquals("3.11.6", k.pythonVersion)
        assertEquals("2.0.0", k.numpyVersion)
        assertEquals("1.13.0", k.scipyVersion)
        assertEquals("1.5.0", k.sklearnVersion)
        assertEquals("linux-aarch64", k.platform)
    }

    @Test
    fun `KernelInfo missing fields fall back to placeholder`() {
        val k = KernelInfo.fromMap(emptyMap())
        assertEquals("?", k.paleoastVersion)
        assertEquals("?", k.pythonVersion)
        assertEquals("?", k.numpyVersion)
        assertEquals("?", k.scipyVersion)
        assertNull(k.sklearnVersion)  // 仍 nullable
        assertEquals("?", k.platform)
    }

    @Test
    fun `KernelInfo sklearn_version absent is null not placeholder`() {
        val m = mapOf<String, Any?>(
            "paleoast_version" to "0.5.0",
        )
        val k = KernelInfo.fromMap(m)
        assertNull("sklearn should be null when key absent", k.sklearnVersion)
    }

    // ============== ApiError ==============

    @Test
    fun `ApiError default traceback is empty string`() {
        val e = ApiError(error = "oops", errorType = "ValueError")
        assertEquals("oops", e.error)
        assertEquals("ValueError", e.errorType)
        assertEquals("", e.traceback)
    }

    // ============== Edge: 数字精度 ==============

    @Test
    fun `Models handle very small doubles without precision loss in safe cast`() {
        val tiny = 1e-300
        val m = mapOf<String, Any?>("mean" to listOf(tiny, 1.0))
        val s = MatrixSummary.fromMap(m)
        // toDouble() preserves precision (vs Float which would lose it)
        assertEquals(tiny, s.mean[0], 0.0)
        assertEquals(1.0, s.mean[1], 0.0)
    }

    @Test
    fun `Models handle Long values from Python int`() {
        // Python int → Kotlin Long (or Int if small enough)
        val m = mapOf<String, Any?>(
            "n_rows" to 9_000_000_000L,  // > Int.MAX_VALUE
            "n_cols" to 5,
        )
        val s = MatrixSummary.fromMap(m)
        assertEquals(9_000_000_000L.toInt(), s.nRows)  // toInt() truncates
    }
}
