package com.paleoast.android.data

import org.junit.Assert.*
import org.junit.Test

/**
 * Models 解析测试 — 验证 Python dict → Kotlin 模型的转换
 */
class ModelsTest {

    @Test
    fun `PCAResult fromMap parses correctly`() {
        val map = mapOf<String, Any?>(
            "scores" to listOf(
                listOf(1.0, 2.0),
                listOf(3.0, 4.0),
            ),
            "loadings" to listOf(
                listOf(0.5, 0.5),
                listOf(-0.5, 0.5),
            ),
            "eigenvalues" to listOf(2.5, 1.5),
            "explained_variance" to listOf(0.625, 0.375),
            "cumulative_variance" to listOf(0.625, 1.0),
            "mean_vector" to listOf(0.0, 0.0),
            "n_components" to 2,
            "method" to "correlation",
        )
        val pca = PCAResult.fromMap(map)
        assertEquals(2, pca.scores.size)
        assertEquals(2, pca.loadings.size)
        assertEquals(2, pca.eigenvalues.size)
        assertEquals(0.625, pca.explainedVariance[0], 1e-6)
        assertEquals(1.0, pca.cumulativeVariance[1], 1e-6)
        assertEquals(2, pca.nComponents)
        assertEquals("correlation", pca.method)
    }

    @Test
    fun `PCAResult fromMap handles missing fields`() {
        val empty = emptyMap<String, Any?>()
        val pca = PCAResult.fromMap(empty)
        assertEquals(0, pca.scores.size)
        assertEquals(0, pca.loadings.size)
        assertEquals(0, pca.eigenvalues.size)
        assertEquals(0, pca.nComponents)
    }

    @Test
    fun `NMDSResult fromMap parses stress and coordinates`() {
        val map = mapOf<String, Any?>(
            "coordinates" to listOf(listOf(0.1, 0.2), listOf(0.3, 0.4)),
            "stress" to 0.05,
            "n_iterations" to 42,
            "converged" to true,
        )
        val r = NMDSResult.fromMap(map)
        assertEquals(2, r.coordinates.size)
        assertEquals(0.05, r.stress, 1e-6)
        assertEquals(42, r.nIterations)
        assertTrue(r.converged)
    }

    @Test
    fun `DiversityResult fromMap parses all indices`() {
        // 实际 Python 端返回的是嵌套结构: {"indices": {"shannon": {"value": 2.5, ...}, ...}, "taxa_count": 10}
        val map = mapOf<String, Any?>(
            "indices" to mapOf(
                "shannon" to mapOf("value" to 2.5),
                "simpson" to mapOf("value" to 0.85),
                "chao1" to mapOf("value" to 12.3),
                "fisher_alpha" to mapOf("value" to 5.6),
                "pielou" to mapOf("value" to 0.78),
                "margalef" to mapOf("value" to 2.1),
            ),
            "taxa_count" to 10,
        )
        val r = DiversityResult.fromMap(map)
        assertEquals(2.5, r.shannon, 1e-6)
        assertEquals(0.85, r.simpson, 1e-6)
        assertEquals(12.3, r.chao1, 1e-6)
        assertEquals(10, r.observed)
        assertEquals(5.6, r.fisherAlpha, 1e-6)
        assertEquals(0.78, r.pielou, 1e-6)
        assertEquals(2.1, r.margalef, 1e-6)
    }

    @Test
    fun `AnalysisResult Success holds data`() {
        val r = AnalysisResult.Success("hello")
        assertTrue(r.isOk)
        assertFalse(r.isFailure)
        assertEquals("hello", r.getOrNull())
    }

    @Test
    fun `AnalysisResult Failure holds error`() {
        val r = AnalysisResult.Failure(error = "boom", errorType = "ValueError", traceback = "at line 1")
        assertFalse(r.isOk)
        assertTrue(r.isFailure)
        assertNull(r.getOrNull())
    }

    @Test
    fun `AnalysisResult map transforms success value`() {
        val r: AnalysisResult<Int> = AnalysisResult.Success(42)
        val mapped = r.map { it * 2 }
        assertTrue(mapped.isOk)
        assertEquals(84, mapped.getOrNull())
    }

    @Test
    fun `AnalysisResult map passes failure through`() {
        val r: AnalysisResult<Int> = AnalysisResult.Failure("nope", "Error")
        val mapped = r.map { it * 2 }
        assertTrue(mapped.isFailure)
    }

    @Test
    fun `MatrixSummary fromMap parses row and column counts`() {
        val map = mapOf<String, Any?>(
            "n_rows" to 100,
            "n_cols" to 5,
            "mean" to listOf(1.0, 2.0, 3.0, 4.0, 5.0),
            "std" to listOf(0.5, 0.6, 0.7, 0.8, 0.9),
            "min" to listOf(0.0, 0.0, 0.0, 0.0, 0.0),
            "max" to listOf(2.0, 4.0, 6.0, 8.0, 10.0),
            "missing_count" to listOf(0, 0, 0, 0, 0),
        )
        val s = MatrixSummary.fromMap(map)
        assertEquals(100, s.nRows)
        assertEquals(5, s.nCols)
        assertEquals(5, s.mean.size)
        assertEquals(0.5, s.std[0], 1e-6)
    }

    @Test
    fun `PCoAResult fromMap parses coordinates and proportion explained`() {
        val map = mapOf<String, Any?>(
            "coordinates" to listOf(listOf(0.1, 0.2), listOf(0.3, 0.4)),
            "proportion_explained" to listOf(0.6, 0.3),
            "distance_metric" to "jaccard",
        )
        val r = PCoAResult.fromMap(map)
        assertEquals(2, r.coordinates.size)
        assertEquals(0.6, r.proportionExplained[0], 1e-6)
        assertEquals(0.3, r.proportionExplained[1], 1e-6)
        assertEquals("jaccard", r.distanceMetric)
    }

    @Test
    fun `RarefactionCurve fromMap parses sample sizes and richness`() {
        val map = mapOf<String, Any?>(
            "sample_sizes" to listOf(1, 2, 3, 4, 5),
            "expected_richness" to listOf(1.0, 1.8, 2.5, 3.1, 3.6),
        )
        val r = RarefactionCurve.fromMap(map)
        assertEquals(5, r.sampleSizes.size)
        assertEquals(5, r.expectedRichness.size)
        assertEquals(3.6, r.expectedRichness[4], 1e-6)
    }
}
