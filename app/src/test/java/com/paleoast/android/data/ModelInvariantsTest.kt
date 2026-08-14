package com.paleoast.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Model invariant test — v0.7.2+
 *
 * 验证 PCAResult / PCoAResult / NMDSResult / DiversityResult / MatrixSummary
 * / RarefactionCurve / KernelInfo 等核心数据类的不可变性和构造规则.
 *
 * 100% pure JVM, 不需要 Chaquopy / Python.
 */
class ModelInvariantsTest {

    // ============ PCAResult ============

    @Test
    fun pca_result_constructor_stores_all_fields() {
        val r = PCAResult(
            scores = listOf(listOf(1.0, 2.0)),
            loadings = listOf(listOf(0.5, 0.5)),
            eigenvalues = listOf(2.0, 1.0),
            explainedVariance = listOf(60.0, 40.0),
            cumulativeVariance = listOf(60.0, 100.0),
            meanVector = listOf(0.0, 0.0),
            nComponents = 2,
            method = "covariance",
        )
        assertEquals(1, r.scores.size)
        assertEquals(2, r.loadings[0].size)
        assertEquals(2, r.eigenvalues.size)
        assertEquals(60.0, r.explainedVariance[0], 1e-9)
        assertEquals(100.0, r.cumulativeVariance[1], 1e-9)
        assertEquals("covariance", r.method)
        assertEquals(2, r.nComponents)
    }

    @Test
    fun pca_result_default_values() {
        val r = PCAResult(
            scores = emptyList(),
            loadings = emptyList(),
            eigenvalues = emptyList(),
            explainedVariance = emptyList(),
            cumulativeVariance = emptyList(),
            meanVector = emptyList(),
        )
        // 默认值
        assertEquals(emptyList<Double>(), r.stdVector)
        assertEquals(0, r.nComponents)
        assertEquals("covariance", r.method)  // 默认 method
        assertEquals(emptyList<String>(), r.rowLabels)
    }

    // ============ PCoAResult ============

    @Test
    fun pcoa_result_stores_distance_matrix() {
        val dm = listOf(
            listOf(0.0, 1.0, 2.0),
            listOf(1.0, 0.0, 1.5),
            listOf(2.0, 1.5, 0.0),
        )
        val r = PCoAResult(
            coordinates = listOf(listOf(0.1, 0.2)),
            proportionExplained = listOf(0.6, 0.4),
            eigenvalues = listOf(2.0, 1.0),
            distanceMetric = "bray_curtis",
            distanceMatrix = dm,
            rowLabels = listOf("A", "B", "C"),
        )
        assertEquals(3, r.distanceMatrix.size)
        assertEquals(0.0, r.distanceMatrix[0][0], 1e-9)
        assertEquals(1.0, r.distanceMatrix[0][1], 1e-9)
        assertEquals(1.0, r.distanceMatrix[1][0], 1e-9)  // 对称
        assertEquals("bray_curtis", r.distanceMetric)
    }

    @Test
    fun pcoa_result_default_distance_matrix_is_empty() {
        val r = PCoAResult(
            coordinates = emptyList(),
            proportionExplained = emptyList(),
            eigenvalues = emptyList(),
        )
        // 默认 distanceMatrix = empty list (v0.7.0+ 加了字段, 向后兼容)
        assertEquals(emptyList<List<Double>>(), r.distanceMatrix)
        assertEquals("", r.distanceMetric)
    }

    // ============ NMDSResult ============

    @Test
    fun nmds_result_stores_stress() {
        val r = NMDSResult(
            coordinates = listOf(listOf(0.1, 0.2)),
            stress = 0.05,
            nIterations = 100,
            converged = true,
        )
        assertEquals(0.05, r.stress, 1e-9)
        assertEquals(100, r.nIterations)
        assertTrue(r.converged)
    }

    @Test
    fun nmds_result_high_stress_indicates_poor_fit() {
        val r = NMDSResult(
            coordinates = emptyList(),
            stress = 0.35,  // > 0.2 通常认为拟合差
            nIterations = 50,
            converged = false,
        )
        assertTrue("stress > 0.2 应标记差", r.stress > 0.2)
        assertTrue("未收敛", !r.converged)
    }

    // ============ DiversityResult ============

    @Test
    fun diversity_result_stores_all_indices() {
        val r = DiversityResult(
            shannon = 2.5,
            simpson = 0.85,
            chao1 = 42.0,
            observed = 35,
            fisherAlpha = 5.5,
            pielou = 0.75,
            margalef = 6.2,
        )
        assertEquals(2.5, r.shannon, 1e-9)
        assertEquals(0.85, r.simpson, 1e-9)
        assertEquals(42.0, r.chao1, 1e-9)
        assertEquals(0.75, r.pielou, 1e-9)
        assertEquals(35, r.observed)
        assertEquals(5.5, r.fisherAlpha, 1e-9)
        assertEquals(6.2, r.margalef, 1e-9)
    }

    @Test
    fun diversity_result_defaults_to_zeros() {
        val r = DiversityResult()
        assertEquals(0.0, r.shannon, 1e-9)
        assertEquals(0, r.observed)
    }

    // ============ MatrixSummary ============

    @Test
    fun matrix_summary_basic() {
        val s = MatrixSummary(
            nRows = 100, nCols = 5,
            mean = listOf(5.0, 5.0, 5.0, 5.0, 5.0),
            std = listOf(2.0, 2.0, 2.0, 2.0, 2.0),
            min = listOf(0.0, 0.0, 0.0, 0.0, 0.0),
            max = listOf(10.0, 10.0, 10.0, 10.0, 10.0),
            missingCount = listOf(0, 0, 0, 0, 3),
        )
        assertEquals(100, s.nRows)
        assertEquals(5, s.nCols)
        assertEquals(5, s.mean.size)
        assertEquals(3, s.missingCount[4])
    }

    // ============ RarefactionCurve ============

    @Test
    fun rarefaction_curve_monotonic() {
        val r = RarefactionCurve(
            sampleSizes = listOf(1.0, 5.0, 10.0, 20.0, 50.0),
            expectedRichness = listOf(2.0, 5.0, 8.0, 12.0, 18.0),
        )
        // expected richness 单调递增
        for (i in 1 until r.expectedRichness.size) {
            assertTrue("richness 应单调递增",
                r.expectedRichness[i] >= r.expectedRichness[i - 1])
        }
    }

    // ============ KernelInfo ============

    @Test
    fun kernel_info_defaults() {
        val k = KernelInfo()
        assertEquals("?", k.paleoastVersion)
        assertEquals("?", k.pythonVersion)
        assertEquals("?", k.numpyVersion)
        assertEquals("?", k.scipyVersion)
        assertNull(k.sklearnVersion)  // 默认 null
        assertEquals("?", k.platform)
    }

    @Test
    fun kernel_info_with_all_versions() {
        val k = KernelInfo(
            paleoastVersion = "0.7.1",
            pythonVersion = "3.10.0",
            numpyVersion = "2.1.3",
            scipyVersion = "1.14.1",
            sklearnVersion = "1.5.2",
            platform = "android-arm64",
        )
        assertEquals("0.7.1", k.paleoastVersion)
        assertEquals("3.10.0", k.pythonVersion)
        assertEquals("1.5.2", k.sklearnVersion)
        assertEquals("android-arm64", k.platform)
    }

    // ============ LoadedData invariants ============

    @Test
    fun loaded_data_consistency() {
        val data = AppRepository.LoadedData(
            nRows = 3,
            nCols = 2,
            rowLabels = listOf("A", "B", "C"),
            colLabels = listOf("x", "y"),
            data = listOf(
                listOf(1.0, 2.0),
                listOf(3.0, 4.0),
                listOf(5.0, 6.0),
            ),
            sourceFile = "/data/test.csv",
        )
        // 行数一致
        assertEquals(3, data.data.size)
        // 每行 col 数一致
        assertTrue("每行 col 数应 == nCols",
            data.data.all { it.size == data.nCols })
        // labels 数对齐
        assertEquals(data.nRows, data.rowLabels.size)
        assertEquals(data.nCols, data.colLabels.size)
    }

    @Test
    fun loaded_data_optional_labels() {
        val data = AppRepository.LoadedData(
            nRows = 2, nCols = 2,
            rowLabels = emptyList(),
            colLabels = emptyList(),
            data = listOf(listOf(1.0, 2.0), listOf(3.0, 4.0)),
        )
        assertEquals(emptyList<String>(), data.rowLabels)
        assertEquals(emptyList<String>(), data.colLabels)
    }

    // ============ RecentProject ============

    @Test
    fun recent_project_stores_metadata() {
        val r = RecentProject(
            uri = "/data/foo.csv",
            name = "foo.csv",
            timestamp = 1234567890L,
            nRows = 100,
            nCols = 5,
        )
        assertEquals("/data/foo.csv", r.uri)
        assertEquals("foo.csv", r.name)
        assertEquals(100, r.nRows)
        assertEquals(5, r.nCols)
        assertEquals(1234567890L, r.timestamp)
    }

    // ============ ApiError ============

    @Test
    fun api_error_basic() {
        val e = ApiError(
            error = "TypeError: ...",
            errorType = "TypeError",
            traceback = "Traceback...",
        )
        assertEquals("TypeError", e.errorType)
        assertEquals("TypeError: ...", e.error)
    }

    @Test
    fun api_error_default_traceback() {
        val e = ApiError(error = "x", errorType = "y")
        assertEquals("", e.traceback)
    }
}
