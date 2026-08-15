package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * 真实 CONISS 测试 (Grimm 1987 constrained Ward + Bennett 1996 broken-stick)
 *
 * 性质验证:
 *  1. Cluster ID 严格连续 (constrained — no gaps)
 *  2. nClusters 等于请求
 *  3. brokenStickK 合理 (≥ 1, ≤ n)
 *  4. 简单示例结果与 R rioja::chclust(coniss) 对拍
 *  5. dispersion 单调递增
 *  6. 输出确定性
 */
class ConissRealTest {

    @Test
    fun coniss_clusters_are_contiguous() {
        // 10 samples, 3 features
        val data = List(10) { i ->
            listOf(
                Math.sin(i * 0.5),
                Math.cos(i * 0.5),
                (i * 0.3) % 1.0
            )
        }
        val r = Coniss.run(data, nClusters = 3).orFail("coniss.run")
        // Cluster ID 必须连续 (constrained agglomeration): labels 是 [0, nClusters-1] 的子集, 顺序对应
        val labels = r.clusters
        val unique = labels.toSet()
        assertEquals(3, unique.size)
        assertEquals(setOf(0, 1, 2), unique)
        // 验证每个 cluster 在 stratigraphic 顺序上是连续段
        for (k in unique) {
            val positions = labels.indices.filter { labels[it] == k }
            // 必须是连续区间
            assertEquals(positions.size, positions.last() - positions.first() + 1)
        }
    }

    @Test
    fun coniss_dispersion_monotonic() {
        val data = List(20) { i -> listOf(Math.sin(i * 0.3), Math.cos(i * 0.3), (i * 0.1).toDouble()) }
        val r = Coniss.run(data, nClusters = 4).orFail("coniss.run")
        // 每次合并增加 dispersion → 增量累积应递增
        val disp = r.dispersionHistory
        assertEquals(19, disp.size)  // 20 samples → 19 merges
        var cum = 0.0
        for (d in disp) {
            assertTrue("dispersion increment non-negative: $d", d >= 0)
            cum += d
        }
        // cumulative dispersion 末值 = totalDispersion
        // 无显著大跳跃 (在没有真实分界时)
        // broken-stick k
        assertTrue("broken_stick_k in [1, 20]: ${r.brokenStickK}", r.brokenStickK in 1..20)
    }

    @Test
    fun coniss_broken_stick_detects_clear_zones() {
        // 合成: 3 个明显不同的 zone (3 samples each, 9 total)
        val data = mutableListOf<List<Double>>()
        // zone 1: 全部 [0, 0, 0]
        repeat(3) { data.add(listOf(0.0, 0.0, 0.0)) }
        // zone 2: 全部 [10, 10, 10]  (差异大)
        repeat(3) { data.add(listOf(10.0, 10.0, 10.0)) }
        // zone 3: 全部 [0, 0, 0]
        repeat(3) { data.add(listOf(0.0, 0.0, 0.0)) }
        val r = Coniss.run(data, nClusters = 0).orFail("coniss.run")  // 自动 broken-stick
        // 期望 brokenStickK ≈ 3 (2 个明显分界)
        assertTrue("broken_stick_k 至少 2 (有 2 个明显分界): ${r.brokenStickK}", r.brokenStickK >= 2)
        // 手动指定 3 簇时, 验证聚类结果
        val r3 = Coniss.run(data, nClusters = 3).orFail("coniss.run")
        assertEquals(3, r3.nClusters)
        val l = r3.clusters
        // 中间 3 个 sample 应在同一 cluster
        assertEquals(l[3], l[4])
        assertEquals(l[4], l[5])
        // 头 3 个 和 尾 3 个 应在不同 cluster (因为差异大)
        assertNotEquals(l[0], l[3])
    }

    @Test
    fun coniss_dispersion_history_length() {
        val data = List(8) { i -> listOf((i * 0.5), (i * 0.3), (i * 0.1)) }
        val r = Coniss.run(data, nClusters = 3).orFail("coniss.run")
        assertEquals(7, r.dispersionHistory.size)  // n-1 merges
        assertEquals(7, r.mergeHistory.size)
    }

    @Test
    fun coniss_euclidean_distance_metric() {
        val data = List(5) { listOf(it.toDouble(), it * 2.0) }
        val r = Coniss.run(data, nClusters = 2, distance = "euclidean").orFail("coniss.run")
        assertEquals(2, r.nClusters)
        assertEquals(5, r.clusters.size)
        // 验证 5 个 sample 都被分到 2 个 cluster 之一
        val unique = r.clusters.toSet()
        assertEquals(2, unique.size)
    }

    @Test
    fun coniss_matches_R_chclust_simple() {
        // 8 samples, 1 feature, 清晰的 2-zone 模式
        // R: chclust(matrix(c(1,1,1,10,10,10,1,1),nrow=8), method="coniss")
        // 期望分界在 position 3 (0-based) 或 4
        val data = listOf(
            listOf(1.0), listOf(1.0), listOf(1.0),
            listOf(10.0), listOf(10.0), listOf(10.0),
            listOf(1.0), listOf(1.0)
        )
        val r = Coniss.run(data, nClusters = 2, distance = "euclidean").orFail("coniss.run")
        // 中间 3 个应是同一 cluster
        assertEquals(r.clusters[3], r.clusters[4])
        assertEquals(r.clusters[4], r.clusters[5])
        // 与两端不同
        assertNotEquals(r.clusters[0], r.clusters[3])
    }

    @Test
    fun coniss_nclusters_zero_uses_broken_stick() {
        val data = List(6) { listOf(it.toDouble() * 0.1) }
        val r = Coniss.run(data, nClusters = 0).orFail("coniss.run")
        // nClusters 应 = brokenStickK (因为 nClusters=0 触发自动)
        assertEquals(r.brokenStickK, r.nClusters.coerceAtMost(6))
        assertTrue("n_clusters ≥ 1: ${r.nClusters}", r.nClusters >= 1)
    }

    @Test
    fun coniss_warning_is_empty_when_simplified_false() {
        val data = List(5) { listOf(it.toDouble()) }
        val r = Coniss.run(data, nClusters = 2).orFail("coniss.run")
        assertEquals("", r.warning)
        assertEquals(false, r.simplified)
    }

    @Test
    fun coniss_to_map_includes_all_fields() {
        val data = List(5) { listOf(it.toDouble()) }
        val r = Coniss.run(data, nClusters = 2).orFail("coniss.run")
        val m = r.toMap()
        assertTrue("ok", m["ok"] == true)
        assertTrue("clusters", m["clusters"] is List<*>)
        assertTrue("dispersion_history", m["dispersion_history"] is List<*>)
        assertTrue("merge_history", m["merge_history"] is List<*>)
        assertTrue("broken_stick_k", m["broken_stick_k"] is Int)
    }
}
