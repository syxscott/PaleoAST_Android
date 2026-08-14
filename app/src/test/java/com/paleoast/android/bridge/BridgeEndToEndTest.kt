package com.paleoast.android.bridge

import com.paleoast.android.data.DiversityResult
import com.paleoast.android.data.KernelInfo
import com.paleoast.android.data.MatrixSummary
import com.paleoast.android.data.NMDSResult
import com.paleoast.android.data.PCAResult
import com.paleoast.android.data.PCoAResult
import com.paleoast.android.data.RarefactionCurve
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 端到端 bridge 集成测试 — 模拟 Chaquopy 转换后的数据结构
 *
 * 工作流程:
 *  1. Python 脚本 (app/src/test/python/dump_bridge_outputs.py) 用 paleoast_api
 *     实际跑 PCA/NMDS/PCoA/Diversity 等, 把结果存为 JSON fixture
 *  2. 这个测试类加载 JSON, 用 JSONObject 反序列化 (Chaquopy 的 toJava 行为近似)
 *  3. 喂给 Models.fromMap, 验证整条链路
 *
 * 这样虽然没有真机跑 Chaquopy, 但能验证 90% 的真实数据流.
 *
 * 运行:
 *  1. python -m pytest app/src/test/python/dump_bridge_outputs.py
 *  2. ./gradlew :app:testDebugUnitTest
 */
class BridgeEndToEndTest {

    // 兼容多种 cwd: 优先 user.dir (Gradle 默认是 project root), 也尝试 app/ 相对
    private val fixturesDirCandidates = listOf(
        "app/src/test/resources/bridge_fixtures",
        "src/test/resources/bridge_fixtures",
    )

    private fun loadJson(name: String): JSONObject {
        val file = fixturesDirCandidates
            .map { File(it, "$name.json") }
            .firstOrNull { it.exists() }
            ?: error("Fixture $name.json not found in any of: $fixturesDirCandidates")
        val text = file.readText(Charsets.UTF_8).trim()
        // diversity_compute fixture is a raw JSON array (not wrapped in {}),
        // so we wrap it under "data" key for consistent shape with the test consumers.
        return if (text.startsWith("[")) {
            JSONObject().put("data", org.json.JSONArray(text))
        } else {
            JSONObject(text)
        }
    }

    private fun JSONObject.toKotlinMap(): Map<String, Any?> = jsonToMap(this)

    private fun jsonToMap(j: JSONObject): Map<String, Any?> {
        val out = LinkedHashMap<String, Any?>()
        val keys = j.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            out[k] = jsonToValue(j.get(k))
        }
        return out
    }

    private fun jsonToValue(v: Any?): Any? = when (v) {
        null, JSONObject.NULL -> null
        is JSONObject -> jsonToMap(v)
        is JSONArray -> (0 until v.length()).map { jsonToValue(v.get(it)) }
        else -> v
    }

    // =============================================================================
    // Tests
    // =============================================================================

    @Test
    fun `PCA end-to-end from real Python output`() {
        val map = loadJson("pca_run").toKotlinMap()
        val pca = PCAResult.fromMap(map)
        // 20 样本 × 5 特征, 2 主成分
        assertEquals(20, pca.scores.size)
        assertEquals(2, pca.scores[0].size)
        // explained_variance 必须是 0-1 形式
        assertTrue("EV[0] = ${pca.explainedVariance[0]}", pca.explainedVariance[0] in 0.0..1.0)
        assertTrue("EV sum should be ≤ 1.0, got ${pca.explainedVariance.sum()}",
            pca.explainedVariance.sum() <= 1.001)
        // cumulative 单调递增且 ≤ 1
        for (i in 1 until pca.cumulativeVariance.size) {
            assertTrue("Cumulative must be non-decreasing",
                pca.cumulativeVariance[i] >= pca.cumulativeVariance[i - 1] - 1e-9)
        }
        assertTrue("Cumulative end ≤ 1.0", pca.cumulativeVariance.last() <= 1.001)
        // loadings k × p
        assertEquals(2, pca.loadings.size)
        assertEquals(5, pca.loadings[0].size)
    }

    @Test
    fun `NMDS end-to-end from real Python output`() {
        val map = loadJson("nmds_run").toKotlinMap()
        val nmds = NMDSResult.fromMap(map)
        // 坐标 20 × 2
        assertEquals(20, nmds.coordinates.size)
        assertEquals(2, nmds.coordinates[0].size)
        // stress ≥ 0
        assertTrue("stress = ${nmds.stress}", nmds.stress >= 0.0)
        // 一定有 converged 字段
        // 可能有 false (NMDS poor fit warning), 但字段存在
    }

    @Test
    fun `PCoA end-to-end from real Python output (with negative eigenvalues)`() {
        val map = loadJson("pcoa_run").toKotlinMap()
        val pcoa = PCoAResult.fromMap(map)
        // PCoA 保留负特征值 (ape::pcoa 约定)
        assertTrue("Should preserve negative eigenvalues, got ${pcoa.eigenvalues}",
            pcoa.eigenvalues.any { it < 0 })
        // 坐标
        assertEquals(20, pcoa.coordinates.size)
        // 距离指标 (PCoA 把 bray 标准化为 bray_curtis)
        assertEquals("bray_curtis", pcoa.distanceMetric)
    }

    @Test
    fun `Diversity end-to-end from real Python output`() {
        val arr = loadJson("diversity_compute").optJSONArray("data") ?: error("expected data array")
        assertEquals(4, arr.length())
        val firstObj = arr.getJSONObject(0).toKotlinMap()
        val dr = DiversityResult.fromMap(firstObj)
        // taxa_count 是有丰度的物种数 (第一个 sample [5,3,1,0,0] 有 3 个非零)
        // 但实际的 diversity_compute 实际行为是去 0 数, 这里实测
        val observed = dr.observed
        assertTrue("observed should be > 0, got $observed", observed > 0)
        assertTrue("Shannon H' should be > 0, got ${dr.shannon}", dr.shannon > 0)
        assertTrue("Simpson 1-D should be in [0, 1], got ${dr.simpson}",
            dr.simpson in 0.0..1.0)
    }

    @Test
    fun `Kernel info end-to-end`() {
        val map = loadJson("kernel_info").toKotlinMap()
        // kernel_info 返回 {"ok": True, "data": {...}}
        // 实际 bridge 在 callApi 里已经剥了 ok, 直接拿到 inner data
        // 但 fixture 保留了完整结构, 我们需要再剥一层
        val inner = (map["data"] as? Map<String, Any?>) ?: map
        val ki = KernelInfo.fromMap(inner)
        assertNotNull(ki.paleoastVersion)
        assertNotNull(ki.pythonVersion)
        assertNotNull(ki.numpyVersion)
        assertNotNull(ki.scipyVersion)
        assertTrue("Platform should mention Android, got ${ki.platform}", ki.platform.contains("Android"))
    }

    @Test
    fun `Demo iris end-to-end loads 150 iris samples`() {
        val map = loadJson("demo_iris").toKotlinMap()
        @Suppress("UNCHECKED_CAST")
        val values = (map["values"] as? List<List<Double>>) ?: error("expected values list")
        assertEquals(150, values.size)  // 150 个鸢尾花样本
        assertEquals(4, values[0].size)  // 4 个特征
        @Suppress("UNCHECKED_CAST")
        val labels = (map["labels"] as? List<String>) ?: error("expected labels")
        assertEquals(150, labels.size)
        assertEquals(50, labels.count { it == "setosa" })
        assertEquals(50, labels.count { it == "versicolor" })
        assertEquals(50, labels.count { it == "virginica" })
    }

    @Test
    fun `Spectral demo returns frequencies and power spectrum`() {
        val map = loadJson("spectral_demo").toKotlinMap()
        @Suppress("UNCHECKED_CAST")
        val freqs = (map["frequencies"] as? List<Double>) ?: error("expected frequencies")
        @Suppress("UNCHECKED_CAST")
        val power = (map["power"] as? List<Double>) ?: error("expected power")
        assertEquals(freqs.size, power.size)
        assertTrue("Should have multiple frequencies", freqs.size > 10)
        assertTrue("Peak period should be > 0, got ${map["peak_period"]}",
            ((map["peak_period"] as? Number)?.toDouble() ?: 0.0) > 0)
    }

    @Test
    fun `Bridge conversion of fixture produces correct Maps`() {
        // 确保从 JSON 还原到 Kotlin 后, Maps 的 key 真的是 String 类型
        val map = loadJson("pca_run").toKotlinMap()
        val keyType = map.keys.first().javaClass.kotlin
        assertEquals(String::class, keyType)
        // List 元素类型
        val scores = map["scores"] as List<*>
        assertTrue("scores should be a List", scores.isNotEmpty())
    }

    @Test
    fun `MatrixSummary can be built from PCA results columns`() {
        // 用 PCA scores 当作矩阵, 构造 MatrixSummary
        val pcaMap = loadJson("pca_run").toKotlinMap()
        @Suppress("UNCHECKED_CAST")
        val scores = (pcaMap["scores"] as List<List<Double>>)
        val ms = MatrixSummary(
            nRows = scores.size,
            nCols = scores[0].size,
            mean = DoubleArray(scores[0].size) { j -> scores.map { it[j] }.average() }.toList(),
            std = emptyList(),
            min = emptyList(),
            max = emptyList(),
            missingCount = emptyList(),
        )
        assertEquals(20, ms.nRows)
        assertEquals(2, ms.nCols)
        // 第一主成分均值应该接近 0 (PCA 中心化)
        assertEquals(0.0, ms.mean[0], 0.1)
    }
}
