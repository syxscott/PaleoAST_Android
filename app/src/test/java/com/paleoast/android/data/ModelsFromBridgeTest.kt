package com.paleoast.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * Models.fromMap — 验证 Models 解析从 Chaquopy 桥接过来的 Map<String, Any?> 数据
 *
 * 关键: 模拟 Chaquopy toJava(Map) 转换后的实际类型, 而不是测试理想化的输入.
 *
 *  之前 v0.4.0 的 bug 隐藏点:
 *  - Bridge 用 JSONObject 解析 Python repr → 失败 → 拿空 map
 *  - 即使桥接成功, Models.fromMap 也可能因为类型不匹配静默返回 0 / 空列表
 *  - 比如: (m["x"] as? Number) 在 m["x"] 是 Long 时也工作, 但如果 m["x"] 是 String 则变 0
 */
class ModelsFromBridgeTest {

    /** 模拟 PaleoPython.toKotlinValue 转换后的 Java 容器 (List<Any?>) */
    private fun bridgeMap(vararg pairs: Pair<String, Any?>): Map<String, Any?> = pairs.toMap()

    @Test
    fun `PCAResult fromMap reads integer as nComponents`() {
        // Chaquopy toJava 后, Python int 在 -2^31..2^31 范围内是 Integer, 否则 Long
        val m = bridgeMap(
            "scores" to listOf(listOf(1.0, 2.0), listOf(3.0, 4.0)),
            "loadings" to listOf(listOf(0.7, 0.7), listOf(0.7, -0.7)),
            "eigenvalues" to listOf(2.5, 0.5),
            "explained_variance" to listOf(0.83, 0.17),  // 必须 0-1
            "cumulative_variance" to listOf(0.83, 1.0),
            "mean_vector" to listOf(0.0, 0.0),
            "n_components" to 2,  // ← Integer
            "method" to "covariance"
        )
        val pca = PCAResult.fromMap(m)
        assertEquals(2, pca.nComponents)
        assertEquals(2, pca.scores.size)
        assertEquals(2, pca.scores[0].size)
        assertEquals(0.83, pca.explainedVariance[0], 1e-9)
        assertEquals(1.0, pca.cumulativeVariance[1], 1e-9)
        assertEquals("covariance", pca.method)
    }

    @Test
    fun `PCAResult explained_variance is 0-1 not 0-100`() {
        // 之前有 bug: wrapper 返回 0-100% 形式, UI 又 ×100, 出现 3338% 这种离谱数字
        // 现在 wrapper 统一 0-1
        val m = bridgeMap(
            "explained_variance" to listOf(0.75, 0.20, 0.05),
            "cumulative_variance" to listOf(0.75, 0.95, 1.0)
        )
        val pca = PCAResult.fromMap(m)
        assertEquals(0.75, pca.explainedVariance[0], 1e-9)
        // 确保总和 ≤ 1.0
        assert(pca.explainedVariance.sum() <= 1.001) { "EV sum = ${pca.explainedVariance.sum()}" }
    }

    @Test
    fun `NMDSResult fromMap reads converged boolean and stress double`() {
        val m = bridgeMap(
            "coordinates" to listOf(listOf(1.0, 2.0), listOf(3.0, 4.0)),
            "stress" to 0.05,
            "n_iterations" to 100,
            "converged" to true  // ← Boolean (from Python True)
        )
        val nmds = NMDSResult.fromMap(m)
        assertEquals(0.05, nmds.stress, 1e-9)
        assertEquals(100, nmds.nIterations)
        assertEquals(true, nmds.converged)
    }

    @Test
    fun `PCoAResult fromMap handles negative eigenvalues (ape convention)`() {
        // PCoA 在非欧氏距离下会产生负特征值, 这是正常现象 (R cmdscale / ape::pcoa 约定)
        val m = bridgeMap(
            "coordinates" to listOf(listOf(1.0, 2.0), listOf(3.0, 4.0)),
            "eigenvalues" to listOf(0.5, -0.1, 0.05),  // 包含负值
            "proportion_explained" to listOf(0.6, 0.3, 0.1),  // 通常取绝对值算比例
            "distance_metric" to "bray"
        )
        val pcoa = PCoAResult.fromMap(m)
        assertEquals(3, pcoa.eigenvalues.size)
        assertEquals(-0.1, pcoa.eigenvalues[1], 1e-9)  // 负值保留
        assertEquals("bray", pcoa.distanceMetric)
    }

    @Test
    fun `DiversityResult fromMap reads nested indices map`() {
        // 模拟 Python: {"shannon": {"value": 1.5, "label_zh": "香农"}, ...}
        val m = bridgeMap(
            "taxa_count" to 10,
            "indices" to bridgeMap(
                "shannon" to bridgeMap("value" to 1.5),
                "simpson" to bridgeMap("value" to 0.75),
                "chao1" to bridgeMap("value" to 12.0),
                "fisher_alpha" to bridgeMap("value" to 3.2),
                "pielou" to bridgeMap("value" to 0.65),
                "margalef" to bridgeMap("value" to 2.8)
            )
        )
        val d = DiversityResult.fromMap(m)
        assertEquals(1.5, d.shannon, 1e-9)
        assertEquals(0.75, d.simpson, 1e-9)
        assertEquals(12.0, d.chao1, 1e-9)
        assertEquals(10, d.observed)
        assertEquals(3.2, d.fisherAlpha, 1e-9)
        assertEquals(0.65, d.pielou, 1e-9)
        assertEquals(2.8, d.margalef, 1e-9)
    }

    @Test
    fun `KernelInfo fromMap handles missing fields`() {
        // 旧版可能缺 sklearnVersion
        val m = bridgeMap(
            "paleoast_version" to "0.4.0",
            "python_version" to "3.10",
            "numpy_version" to "1.24",
            "scipy_version" to "1.11",
            "platform" to "Android (Chaquopy)"
            // sklearnVersion 缺失
        )
        val k = KernelInfo.fromMap(m)
        assertEquals("0.4.0", k.paleoastVersion)
        assertEquals(null, k.sklearnVersion)
    }

    @Test
    fun `MatrixSummary fromMap reads nested lists`() {
        val m = bridgeMap(
            "n_rows" to 100,
            "n_cols" to 5,
            "mean" to listOf(1.0, 2.0, 3.0, 4.0, 5.0),
            "std" to listOf(0.1, 0.2, 0.3, 0.4, 0.5),
            "min" to listOf(0.0, 1.0, 2.0, 3.0, 4.0),
            "max" to listOf(2.0, 3.0, 4.0, 5.0, 6.0),
            "missing_count" to listOf(0, 0, 1, 0, 0)
        )
        val s = MatrixSummary.fromMap(m)
        assertEquals(100, s.nRows)
        assertEquals(5, s.nCols)
        assertEquals(5, s.mean.size)
        assertEquals(3.0, s.mean[2], 1e-9)
        assertEquals(1, s.missingCount[2])
    }

    @Test
    fun `Empty map gives safe defaults (not crash)`() {
        // Bridge 失败时返回 emptyMap, Models 应该返回安全的默认值而不是崩
        val empty = emptyMap<String, Any?>()
        val pca = PCAResult.fromMap(empty)
        assertEquals(0, pca.nComponents)
        assertEquals(emptyList<Double>(), pca.explainedVariance)
        assertEquals(emptyList<List<Double>>(), pca.scores)

        val nmds = NMDSResult.fromMap(empty)
        assertEquals(false, nmds.converged)
        assert(nmds.stress.isNaN())

        val d = DiversityResult.fromMap(empty)
        assertEquals(0, d.observed)
        assertEquals(0.0, d.shannon, 1e-9)
    }

    @Test
    fun `Long n_components is read as Number`() {
        // Python 端如果传了大整数, 桥接过来是 java.lang.Long
        val m = bridgeMap("n_components" to 5L)
        val pca = PCAResult.fromMap(m)
        assertEquals(5, pca.nComponents)
    }

    @Test
    fun `RarefactionCurve fromMap reads two parallel lists`() {
        val m = bridgeMap(
            "sample_sizes" to listOf(1.0, 2.0, 5.0, 10.0, 20.0),
            "expected_richness" to listOf(1.0, 1.8, 3.5, 5.2, 7.1)
        )
        val r = RarefactionCurve.fromMap(m)
        assertEquals(5, r.sampleSizes.size)
        assertEquals(5, r.expectedRichness.size)
        assertEquals(7.1, r.expectedRichness.last(), 1e-9)
    }
}
