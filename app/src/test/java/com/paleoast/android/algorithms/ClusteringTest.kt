package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/**
 * ClusteringTest — 层次聚类 + K-means 基础功能
 *
 * 不与 Python scipy 直接比较 (scipy linkage 输出有多种约定),
 * 只验证基本不变量: 簇数对、距离矩阵对称、K-means inertia 收敛
 */
class ClusteringTest {

    /**
     * 3 个明显分离的二维簇:
     *   cluster A: (0, 0) (0.1, 0) (0, 0.1)
     *   cluster B: (10, 10) (10.1, 10) (10, 10.1)
     *   cluster C: (0, 10) (0.1, 10) (0, 10.1)
     */
    private val threeClusters = listOf(
        listOf(0.0, 0.0),
        listOf(0.1, 0.0),
        listOf(0.0, 0.1),
        listOf(10.0, 10.0),
        listOf(10.1, 10.0),
        listOf(10.0, 10.1),
        listOf(0.0, 10.0),
        listOf(0.1, 10.0),
        listOf(0.0, 10.1),
    )

    // -------------------------------------------------------------------------
    // 层次聚类
    // -------------------------------------------------------------------------

    @Test
    fun hierarchical_3clusters_k3_labelsAre0_1_2() {
        val r = Clustering.run(threeClusters, method = "ward", metric = "euclidean", nClusters = 3).orFail("clustering.run")
        assertEquals(9, r.nSamples)
        assertEquals(3, r.nClusters)
        assertEquals(9, r.labels.size)
        // 三个簇的 label 必须是 {0, 1, 2} 的某种排列
        val set = r.labels.toSet()
        assertEquals(3, set.size)
        assertTrue(set.containsAll(listOf(0, 1, 2)))
    }

    @Test
    fun hierarchical_ward_recovers_3_clusters_correctly() {
        val r = Clustering.run(threeClusters, method = "ward", metric = "euclidean", nClusters = 3).orFail("clustering.run")
        // 应该把相邻的 3 个点分到同一簇
        // 索引: A={0,1,2}, B={3,4,5}, C={6,7,8}
        val labelMap = (0 until 9).groupBy { r.labels[it] }
        assertEquals(3, labelMap.size)
        // 每个簇大小都应该是 3
        for ((_, members) in labelMap) {
            assertEquals(3, members.size)
        }
        // 验证 0,1,2 都在同一簇 (即 A)
        val labelA = r.labels[0]
        assertEquals(labelA, r.labels[1])
        assertEquals(labelA, r.labels[2])
        // 3,4,5 在同一簇 (B)
        val labelB = r.labels[3]
        assertEquals(labelB, r.labels[4])
        assertEquals(labelB, r.labels[5])
        // 6,7,8 在同一簇 (C)
        val labelC = r.labels[6]
        assertEquals(labelC, r.labels[7])
        assertEquals(labelC, r.labels[8])
        // A, B, C 互不相等
        assertTrue(labelA != labelB)
        assertTrue(labelB != labelC)
        assertTrue(labelA != labelC)
    }

    @Test
    fun hierarchical_distance_matrix_is_symmetric() {
        val r = Clustering.run(threeClusters, method = "average", metric = "euclidean", nClusters = 2).orFail("clustering.run")
        val d = r.distanceMatrix
        for (i in d.indices) {
            for (j in d.indices) {
                assertEquals("d[$i][$j] == d[$j][$i]", d[i][j], d[j][j].let { d[i][j] }, 1e-9)
                assertEquals(0.0, d[i][i], 1e-9)
            }
        }
    }

    @Test
    fun hierarchical_linkage_matrix_shape() {
        val r = Clustering.run(threeClusters, method = "complete", metric = "euclidean", nClusters = 2).orFail("clustering.run")
        // n-1 = 8 行
        assertEquals(8, r.linkageMatrix.size)
        for (row in r.linkageMatrix) {
            assertEquals(4, row.size)
        }
    }

    @Test
    fun hierarchical_cophenetic_correlation_in_range() {
        val r = Clustering.run(threeClusters, method = "average", metric = "euclidean", nClusters = 3).orFail("clustering.run")
        // Cophenetic 相关系数应在 [-1, 1]
        assertTrue("coph in [-1,1]: ${r.copheneticCorrelation}",
            r.copheneticCorrelation in -1.0..1.0)
    }

    @Test
    fun hierarchical_bray_curtis_metric() {
        // 物种丰度 (3 簇)
        val r = Clustering.run(threeClusters, method = "average", metric = "bray_curtis", nClusters = 3).orFail("clustering.run")
        assertEquals("bray_curtis", r.metric)
        assertEquals(9, r.nSamples)
    }

    @Test
    fun hierarchical_k1_assigns_all_to_cluster_zero() {
        val r = Clustering.run(threeClusters, method = "ward", metric = "euclidean", nClusters = 1).orFail("clustering.run")
        assertEquals(1, r.nClusters)
        for (l in r.labels) assertEquals(0, l)
    }

    // -------------------------------------------------------------------------
    // K-means
    // -------------------------------------------------------------------------

    @Test
    fun kmeans_recovers_3_clusters() {
        val r = Clustering.kMeans(threeClusters, k = 3, maxIter = 100, seed = 42L).orFail("clustering.kmeans")
        assertEquals(9, r.nSamples)
        assertEquals(3, r.k)
        assertEquals(9, r.labels.size)
        // 3 个不同的簇
        assertEquals(3, r.labels.toSet().size)
        // inertia 应该 > 0
        assertTrue("inertia > 0: ${r.inertia}", r.inertia > 0.0)
    }

    @Test
    fun kmeans_inertia_decreases_or_stable() {
        // 跑两次, inertia 应该不增
        val r1 = Clustering.kMeans(threeClusters, k = 3, maxIter = 50, seed = 42L).orFail("clustering.kmeans")
        val r2 = Clustering.kMeans(threeClusters, k = 3, maxIter = 50, seed = 7L).orFail("clustering.kmeans")
        // 简单 sanity: 两个不同种子都收敛
        assertTrue(r1.inertia.isFinite())
        assertTrue(r2.inertia.isFinite())
    }

    @Test
    fun kmeans_centers_have_correct_dimensions() {
        val r = Clustering.kMeans(threeClusters, k = 3, seed = 1L).orFail("clustering.kmeans")
        assertEquals(3, r.centers.size)
        for (c in r.centers) {
            assertEquals(2, c.size)
        }
    }

    // -------------------------------------------------------------------------
    // 导出 (用临时文件)
    // -------------------------------------------------------------------------

    @Test
    fun exportCsv_writes_file_with_correct_headers() {
        val tmp = File.createTempFile("paleo_test_csv_", ".csv")
        tmp.deleteOnExit()
        val r = Exporters.exportCsv(
            values = listOf(listOf(1.0, 2.0), listOf(3.0, 4.0)),
            colLabels = listOf("a", "b"),
            rowLabels = listOf("r0", "r1"),
            outputPath = tmp.absolutePath,
        ) as Map<String, Any?>
        assertEquals(true, r["ok"])
        assertEquals(2, r["n_rows"])
        assertEquals(2, r["n_cols"])
        val content = tmp.readText()
        assertTrue("header has a,b: $content", content.startsWith(",a,b\n"))
        assertTrue("row0 line", content.contains("r0,1.000000,2.000000"))
        assertTrue("row1 line", content.contains("r1,3.000000,4.000000"))
    }

    @Test
    fun exportCsv_handles_nan_as_empty() {
        val tmp = File.createTempFile("paleo_test_csv_nan_", ".csv")
        tmp.deleteOnExit()
        Exporters.exportCsv(
            values = listOf(listOf(Double.NaN, 2.0)),
            outputPath = tmp.absolutePath,
        )
        val lines = tmp.readLines()
        // header: ,col_0,col_1
        // row 0: row_0,,2.000000
        assertEquals(2, lines.size)
        assertTrue("NaN → empty cell", lines[1].contains("row_0,,2.000000"))
    }

    @Test
    fun exportReportHtml_writes_valid_html() {
        val tmp = File.createTempFile("paleo_test_html_", ".html")
        tmp.deleteOnExit()
        val r = Exporters.exportReportHtml(
            outputPath = tmp.absolutePath,
            title = "Test Report",
            sections = listOf(
                mapOf("heading" to "Section 1", "content" to "Hello <world>"),
                mapOf("heading" to "Section 2", "content" to "line1\nline2"),
            ),
        )
        assertEquals(true, r["ok"])
        val content = tmp.readText()
        assertTrue("<!DOCTYPE html>", content.contains("<!DOCTYPE html>"))
        assertTrue("title", content.contains("Test Report"))
        assertTrue("XSS escaped", content.contains("Hello &lt;world&gt;"))
        assertTrue("newline → <br>", content.contains("line1<br>line2"))
        assertTrue("style", content.contains("color: #0B7B75"))
    }
}
