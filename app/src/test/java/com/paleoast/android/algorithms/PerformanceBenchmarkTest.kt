package com.paleoast.android.algorithms

import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/**
 * 性能基准测试 (v1.3.0)
 *
 * 防止算法性能回归 — 这些不是 unit test, 而是 baseline timing。
 * 如果某个算法显著变慢 (例如 2x), 应当调查是否引入了低效实现。
 *
 * 时间阈值基于当前硬件 (中等 PC) 的实测:
 *  - Pca 1000×10: < 5s
 *  - Pcoa 200×200: < 10s
 *  - Coniss 200 zones: < 30s
 *  - Eigenshape 50×64pt: < 15s
 *  - Manova 500×5: < 10s
 *  - Efa 1000×10 (2 factors): < 10s
 *
 * 这些阈值相对宽松, 主要是 catch O(n²)→O(n³) 这类严重回归。
 */
class PerformanceBenchmarkTest {

    private fun gaussian(rng: Random): Double {
        val u1 = rng.nextDouble().coerceAtLeast(1e-15)
        val u2 = rng.nextDouble()
        return kotlin.math.sqrt(-2.0 * kotlin.math.ln(u1)) * kotlin.math.cos(2.0 * Math.PI * u2)
    }

    @Test
    fun benchmark_pca_1000x10_under_5s() {
        val rng = Random(42L)
        val n = 1000; val p = 10
        val data = List(n) { List(p) { gaussian(rng) } }
        val t0 = System.currentTimeMillis()
        val r = Pca.run(data, nComponents = 3, standardize = true).orFail("pca")
        val elapsed = System.currentTimeMillis() - t0
        assertTrue("PCA result valid: scores=${r.scores.size}", r.scores.size == n)
        assertTrue("PCA 1000×10 < 5s: ${elapsed}ms", elapsed < 5000)
    }

    @Test
    fun benchmark_pcoa_200x200_under_10s() {
        val rng = Random(42L)
        val n = 200
        // 随机距离矩阵
        val dist = Array(n) { DoubleArray(n) }
        for (i in 0 until n) for (j in i + 1 until n) {
            val d = rng.nextDouble() * 5.0
            dist[i][j] = d; dist[j][i] = d
        }
        val t0 = System.currentTimeMillis()
        val r = Pcoa.run(dist.map { it.toList() }, nComponents = 2).orFail("pcoa")
        val elapsed = System.currentTimeMillis() - t0
        assertTrue("PCoA coordinates valid: ${r.coordinates.size}", r.coordinates.size == n)
        assertTrue("PCoA 200×200 < 10s: ${elapsed}ms", elapsed < 10000)
    }

    @Test
    fun benchmark_coniss_200_zones_under_30s() {
        val rng = Random(42L)
        val n = 200; val p = 5
        val data = List(n) { List(p) { rng.nextDouble() } }
        val t0 = System.currentTimeMillis()
        val r = Coniss.run(data, nClusters = 5).orFail("coniss.run")
        val elapsed = System.currentTimeMillis() - t0
        assertTrue("Coniss clusters valid: ${r.clusters.size}", r.clusters.size == n)
        assertTrue("Coniss 200 zones < 30s: ${elapsed}ms", elapsed < 30000)
    }

    @Test
    fun benchmark_eigenshape_50_outlines_64pts_under_15s() {
        val rng = Random(42L)
        val n = 50; val k = 64
        val outlines = List(n) { _ ->
            // 随机闭合形状: 椭圆 + 噪声
            List(k) { i ->
                val a = 2.0 * Math.PI * i / k
                val r = 1.0 + 0.3 * rng.nextGaussian()
                r * Math.cos(a) to r * Math.sin(a)
            }
        }
        val t0 = System.currentTimeMillis()
        val r = Eigenshape.run(outlines, nComponents = 2).orFail("eigenshape.run")
        val elapsed = System.currentTimeMillis() - t0
        assertTrue("Eigenshape shapes valid: ${r.scores.size}", r.scores.size == n)
        assertTrue("Eigenshape 50 outlines < 15s: ${elapsed}ms", elapsed < 15000)
    }

    @Test
    fun benchmark_manova_500x5_under_10s() {
        val rng = Random(42L)
        val n = 500; val p = 5
        val data = List(n) { List(p) { rng.nextGaussian() } }
        val labels = List(n) { "G${it % 3}" }
        val t0 = System.currentTimeMillis()
        val r = Manova.oneway(data, labels).orFail("manova.oneway")
        val elapsed = System.currentTimeMillis() - t0
        assertTrue("Manova p in [0,1]: ${r.wilksP}", r.wilksP in 0.0..1.0)
        assertTrue("MANOVA 500×5 < 10s: ${elapsed}ms", elapsed < 10000)
    }

    @Test
    fun benchmark_efa_1000x10_2factors_under_10s() {
        val rng = Random(42L)
        val n = 1000; val p = 10
        val data = List(n) { List(p) { gaussian(rng) } }
        val t0 = System.currentTimeMillis()
        val r = Efa.run(data, nFactors = 2).orFail("efa.run")
        val elapsed = System.currentTimeMillis() - t0
        assertTrue("EFA loadings valid: ${r.loadings.size}", r.loadings.size == 2)
        assertTrue("EFA 1000×10 < 10s: ${elapsed}ms", elapsed < 10000)
    }

    @Test
    fun benchmark_pic_500_tips_under_10s() {
        // 平衡二叉树, 500 tips
        val rng = Random(42L)
        val n = 500
        val newick = buildBalancedTree(n)
        val tree = Newick.parse(newick).first()
        val traits = List(n) { gaussian(rng) }
        val t0 = System.currentTimeMillis()
        val r = Pic.compute(tree, traits).orFail("pic.compute")
        val elapsed = System.currentTimeMillis() - t0
        assertTrue("PIC n-1 contrasts: ${r.nContrasts}", r.nContrasts == n - 1)
        assertTrue("PIC 500 tips < 10s: ${elapsed}ms", elapsed < 10000)
    }

    private fun buildBalancedTree(n: Int): String {
        // 生成 (i1, i2, (i3, i4, ...)):n 叶
        if (n == 1) return "sp0"
        if (n == 2) return "(sp0:1,sp1:1)"
        val left = n / 2
        val right = n - left
        return "(${buildBalancedTree(left)}:1,${buildBalancedTree(right)}:1)"
    }
}
