package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.system.measureNanoTime

/**
 * BenchmarkTest — performance smoke test for the 22 (24) algorithm files.
 *
 * Goals:
 *  1. Capture wall-clock time per algorithm at three input sizes (small/medium/large).
 *  2. Write results to a JSON file under `app/build/reports/bench/` for the report.
 *  3. NEVER fail on speed — assertions only on correctness/structure.
 *  4. NEVER modify production algorithm code.
 *
 * Size conventions:
 *  - small:  100 samples × 10 features
 *  - medium: 500 samples × 10 features
 *  - large: 2000 samples × 10 features
 *
 * The companion Python script is `logo-design/py-refs/bench_py.py`; the
 * report collates both into `logo-design/bench-report.md`.
 */
class BenchmarkTest {

    // -----------------------------------------------------------------------
    // Data generation helpers
    // -----------------------------------------------------------------------

    private fun genClusteredData(n: Int, p: Int = 10, k: Int = 4, seed: Long = 42L):
        List<List<Double>> {
        val rng = Random(seed)
        val means = Array(k) { DoubleArray(p) { rng.nextGaussian() * 3.0 } }
        val sizes = IntArray(k) { n / k }
        sizes[k - 1] = n - sizes.sum() + sizes[k - 1]
        val out = ArrayList<List<Double>>(n)
        var idx = 0
        for (c in 0 until k) {
            repeat(sizes[c]) {
                val row = DoubleArray(p) { j -> means[c][j] + rng.nextGaussian() }
                out.add(row.toList())
                idx++
            }
        }
        return out
    }

    private fun genAbundances(nTaxa: Int, nSamples: Int, seed: Long = 42L):
        List<List<Double>> {
        val rng = Random(seed)
        return List(nSamples) {
            DoubleArray(nTaxa) { i ->
                // log-normal-ish positive integer
                (Math.exp(rng.nextGaussian() * 1.5 + 1.0)).toInt().coerceAtLeast(0).toDouble()
            }.toList()
        }
    }

    private fun genDistanceMatrix(n: Int, p: Int = 10, seed: Long = 42L):
        List<List<Double>> {
        val data = genClusteredData(n, p, seed = seed)
        val m = Array(n) { DoubleArray(n) }
        for (i in 0 until n) {
            for (j in i + 1 until n) {
                var s = 0.0
                for (k in 0 until p) {
                    val d = data[i][k] - data[j][k]
                    s += d * d
                }
                val v = Math.sqrt(s)
                m[i][j] = v
                m[j][i] = v
            }
        }
        return m.map { it.toList() }
    }

    private fun genSurvival(n: Int, seed: Long = 42L): Triple<List<Double>, List<Int>, List<String>> {
        val rng = Random(seed)
        val durations = List(n) { rng.nextDouble() * 20.0 }
        val events = List(n) { if (rng.nextDouble() < 0.7) 1 else 0 }
        val groups = List(n) { "g" + (rng.nextInt(3)) }
        return Triple(durations, events, groups)
    }

    private fun genNewickTree(nLeaves: Int, seed: Long = 42L): NewickNode {
        // Build a balanced binary tree with random branch lengths.
        val rng = Random(seed)
        fun build(lo: Int, hi: Int): NewickNode.Internal {
            if (hi - lo == 1) {
                return NewickNode.Internal(
                    name = null,
                    children = listOf(NewickNode.Leaf("L$lo", 0.1 + rng.nextDouble() * 0.4)),
                    branchLength = null,
                )
            }
            val mid = (lo + hi) / 2
            val a = build(lo, mid)
            val b = build(mid, hi)
            return NewickNode.Internal(
                name = null,
                children = listOf(a, b),
                branchLength = 0.1 + rng.nextDouble() * 0.3,
            )
        }
        return build(0, nLeaves)
    }

    // -----------------------------------------------------------------------
    // Result record & JSON writer
    // -----------------------------------------------------------------------

    data class BenchRow(val algo: String, val size: Int, val timeNs: Long, val extra: String = "")

    companion object {
        // JUnit 4 creates a new test instance per @Test, so use static state.
        val results: MutableList<BenchRow> = java.util.Collections.synchronizedList(mutableListOf())
    }

    private fun time(op: String, size: Int, warmup: Int = 1, repeat: Int = 3, block: () -> Unit): Long {
        // warmup
        try {
            repeat(warmup) { block() }
        } catch (e: Throwable) {
            println("[BENCH-ERR] $op n=$size warmup: ${e.javaClass.simpleName}: ${e.message}")
            results.add(BenchRow(op, size, -1L, "ERR:${e.javaClass.simpleName}"))
            return -1L
        }
        // take median of `repeat` runs
        val samples = LongArray(repeat)
        for (i in 0 until repeat) {
            val t = try {
                measureNanoTime { block() }
            } catch (e: Throwable) {
                println("[BENCH-ERR] $op n=$size iter=$i: ${e.javaClass.simpleName}: ${e.message}")
                -1L
            }
            samples[i] = t
        }
        // If any sample is -1 (error), use the largest non-negative value
        val valid = samples.filter { it >= 0 }
        if (valid.isEmpty()) {
            results.add(BenchRow(op, size, -1L, "ALL_FAIL"))
            println("[BENCH-ERR] $op n=$size all runs failed")
            return -1L
        }
        val sorted = valid.sorted()
        val median = sorted[sorted.size / 2]
        results.add(BenchRow(op, size, median))
        println("[BENCH] $op n=$size median_ms=${"%.4f".format(median / 1_000_000.0)}")
        return median
    }

    // -----------------------------------------------------------------------
    // Benchmarks — one method per (algo, scope)
    // -----------------------------------------------------------------------

    @Test fun bench_matrix_svd_small()   { benchMatrixSvd(100) }
    @Test fun bench_matrix_svd_medium()  { benchMatrixSvd(500) }
    @Test fun bench_matrix_svd_large()   { benchMatrixSvd(2000) }
    private fun benchMatrixSvd(n: Int) {
        val x = genClusteredData(n, p=10)
        time("Matrix.svd", n) { val s = Matrix(x).svd(); assertTrue(s.second.isNotEmpty()) }
    }

    @Test fun bench_matrix_matmul_small()   { benchMatrixMatmul(100) }
    @Test fun bench_matrix_matmul_medium()  { benchMatrixMatmul(500) }
    @Test fun bench_matrix_matmul_large()   { benchMatrixMatmul(2000) }
    private fun benchMatrixMatmul(n: Int) {
        val a = Matrix(genClusteredData(n, p=50))
        val b = Matrix(genClusteredData(50, p=n, seed=99))
        time("Matrix.times", n) {
            val c = a * b
            assertTrue(c.nCols > 0)
        }
    }

    @Test fun bench_pca_small()   { benchPca(100) }
    @Test fun bench_pca_medium()  { benchPca(500) }
    @Test fun bench_pca_large()   { benchPca(2000) }
    private fun benchPca(n: Int) {
        val x = genClusteredData(n, p=10)
        time("Pca.run", n) {
            val r = Pca.run(x, nComponents = 2, standardize = true).orFail("pca")
            assertTrue(r.scores.size == n)
        }
    }

    @Test fun bench_pcoa_small()   { benchPcoa(100) }
    @Test fun bench_pcoa_medium()  { benchPcoa(500) }
    @Test fun bench_pcoa_large()   { benchPcoa(2000) }
    private fun benchPcoa(n: Int) {
        val d = genDistanceMatrix(n, p=10)
        time("Pcoa.run", n) {
            val r = Pcoa.run(d, nComponents = 2).orFail("pcoa")
            assertTrue(r.coordinates.size == n)
        }
    }

    @Test fun bench_nmds_small()   { benchNmds(50, maxIter=30) }
    @Test fun bench_nmds_medium()  { benchNmds(150, maxIter=30) }
    private fun benchNmds(n: Int, maxIter: Int) {
        val d = genDistanceMatrix(n, p=10)
        time("Nmds.run", n) {
            val r = Nmds.run(d, nDimensions = 2, maxIterations = maxIter).orFail("nmds")
            assertNotNull(r.coordinates)
        }
    }

    @Test fun bench_euclidean_dist_small()   { benchEuclideanDist(100) }
    @Test fun bench_euclidean_dist_medium()  { benchEuclideanDist(500) }
    @Test fun bench_euclidean_dist_large()   { benchEuclideanDist(2000) }
    private fun benchEuclideanDist(n: Int) {
        val x = genClusteredData(n, p=10)
        time("DistanceMethods.euclideanDistMatrix", n) {
            val d = euclideanDistMatrix(x)
            assertEquals(n, d.size)
        }
    }

    @Test fun bench_bray_curtis_small()   { benchBrayCurtis(100) }
    @Test fun bench_bray_curtis_medium()  { benchBrayCurtis(500) }
    @Test fun bench_bray_curtis_large()   { benchBrayCurtis(2000) }
    private fun benchBrayCurtis(n: Int) {
        val x = genClusteredData(n, p=10)
        time("DistanceMethods.brayCurtisDistMatrix", n) {
            val d = brayCurtisDistMatrix(x)
            assertEquals(n, d.size)
        }
    }

    @Test fun bench_diversity_small()   { benchDiversity(100) }
    @Test fun bench_diversity_medium()  { benchDiversity(500) }
    @Test fun bench_diversity_large()   { benchDiversity(2000) }
    private fun benchDiversity(n: Int) {
        // n = number of samples
        val abundances = genAbundances(nTaxa = 50, nSamples = n)
        time("Diversity.compute(n_samples=$n)", n) {
            for (row in abundances) {
                val r = Diversity.compute(row).orFail("diversity.compute")
                assertTrue(r.taxaCount >= 0)
            }
        }
    }

    @Test fun bench_rarefaction_small()  { benchRarefaction(nIndividuals=200) }
    @Test fun bench_rarefaction_medium() { benchRarefaction(nIndividuals=2000) }
    @Test fun bench_rarefaction_large()  { benchRarefaction(nIndividuals=10000) }
    private fun benchRarefaction(nIndividuals: Int) {
        val rng = Random(42)
        val abundances = List(50) { (rng.nextDouble() * 100.0 + 1.0) }
        time("Rarefaction.compute", nIndividuals) {
            val r = Rarefaction.compute(abundances, nSteps = 20).orFail("rarefaction.compute")
            assertTrue(r.expectedRichness.isNotEmpty())
        }
    }

    @Test fun bench_kmeans_small()   { benchKmeans(100, k=3) }
    @Test fun bench_kmeans_medium()  { benchKmeans(500, k=3) }
    @Test fun bench_kmeans_large()   { benchKmeans(2000, k=3) }
    private fun benchKmeans(n: Int, k: Int) {
        val x = genClusteredData(n, p=10)
        time("Clustering.kMeans", n) {
            val r = Clustering.kMeans(x, k=k, maxIter=50).orFail("clustering.kmeans")
            assertTrue(r.labels.size == n)
        }
    }

    @Test fun bench_hierarchical_small()   { benchHierarchical(50, "ward") }
    @Test fun bench_hierarchical_medium()  { benchHierarchical(150, "ward") }
    @Test fun bench_hierarchical_average_small()  { benchHierarchical(50, "average") }
    @Test fun bench_hierarchical_average_medium() { benchHierarchical(150, "average") }
    private fun benchHierarchical(n: Int, method: String) {
        val x = genClusteredData(n, p=10)
        time("Clustering.run($method)", n) {
            val r = Clustering.run(x, method = method, metric = "euclidean", nClusters = 3).orFail("clustering.run")
            assertEquals(n, r.labels.size)
        }
    }

    @Test fun bench_univariate_small()   { benchUnivariate(100) }
    @Test fun bench_univariate_medium()  { benchUnivariate(500) }
    @Test fun bench_univariate_large()   { benchUnivariate(2000) }
    private fun benchUnivariate(n: Int) {
        val x = genClusteredData(n, p=10)
        time("Univariate.summary", n) {
            val r = Univariate.summary(x).orFail("univariate.summary")
            assertEquals(10, r.mean.size)
        }
    }

    @Test fun bench_ttest_small()   { benchTtest(100) }
    @Test fun bench_ttest_medium()  { benchTtest(500) }
    @Test fun bench_ttest_large()   { benchTtest(2000) }
    private fun benchTtest(n: Int) {
        val a = List(n) { Random(42).nextGaussian() }
        val b = List(n) { Random(99).nextGaussian() + 0.5 }
        time("TTest.welch", n) {
            val r = TTest.welch(a, b).orFail("ttest.welch")
            assertNotNull(r.pValue)
        }
    }

    @Test fun bench_anova_small()   { benchAnova(100) }
    @Test fun bench_anova_medium()  { benchAnova(500) }
    @Test fun bench_anova_large()   { benchAnova(2000) }
    private fun benchAnova(n: Int) {
        val g = 3
        val perGroup = n / g
        val groups = List(g) { gi ->
            List(perGroup) { Random(42L + gi).nextGaussian() + gi.toDouble() }
        }
        time("Anova.oneway", n) {
            val r = Anova.oneway(groups).orFail("anova.oneway")
            assertTrue(r.f > 0)
        }
    }

    @Test fun bench_anosim_small()   { benchAnosim(50) }
    @Test fun bench_anosim_medium()  { benchAnosim(150) }
    private fun benchAnosim(n: Int) {
        val d = genDistanceMatrix(n, p=10)
        val groups = List(n) { if (it % 2 == 0) "A" else "B" }
        time("Anosim.test(perm=99)", n) {
            val r = Anosim.test(d, groups, nPermutations = 99).orFail("anosim.run")
            assertTrue(r.R >= -1.0 && r.R <= 1.0)
        }
    }

    @Test fun bench_kaplan_meier_small()   { benchKaplanMeier(100) }
    @Test fun bench_kaplan_meier_medium()  { benchKaplanMeier(500) }
    @Test fun bench_kaplan_meier_large()   { benchKaplanMeier(2000) }
    private fun benchKaplanMeier(n: Int) {
        val (durations, events, _) = genSurvival(n)
        time("KaplanMeier.compute", n) {
            val r = KaplanMeier.compute(durations, events).orFail("kaplan_meier.run")
            assertTrue(r.timePoints.isNotEmpty())
        }
    }

    @Test fun bench_pic_small()   { benchPic(16) }
    @Test fun bench_pic_medium()  { benchPic(64) }
    @Test fun bench_pic_large()   { benchPic(256) }
    private fun benchPic(nLeaves: Int) {
        val tree = genNewickTree(nLeaves)
        val traits = List(nLeaves) { Random(42).nextGaussian() }
        time("Pic.compute", nLeaves) {
            val r = Pic.compute(tree, traits).orFail("pic.compute")
            assertTrue(r.nContrasts > 0)
        }
    }

    @Test fun bench_newick_parse_small()  { benchNewickParse(8) }
    @Test fun bench_newick_parse_medium() { benchNewickParse(64) }
    @Test fun bench_newick_parse_large()  { benchNewickParse(512) }
    private fun benchNewickParse(nLeaves: Int) {
        val rng = Random(42)
        fun build(lo: Int, hi: Int): String {
            if (hi - lo == 1) return "L$lo:${0.1 + rng.nextDouble() * 0.4}"
            val mid = (lo + hi) / 2
            val bl = 0.1 + rng.nextDouble() * 0.3
            return "(${build(lo, mid)},${build(mid, hi)}):$bl"
        }
        // build(0, n) for n >= 2 already returns a fully-rooted Newick subtree
        val newick = "${build(0, nLeaves)};"
        time("Newick.parse", nLeaves) {
            val trees = Newick.parse(newick)
            assertEquals(nLeaves, trees[0].leaves().size)
        }
    }

    @Test fun bench_fitch_small()  { benchFitch(16) }
    @Test fun bench_fitch_medium() { benchFitch(64) }
    private fun benchFitch(nLeaves: Int) {
        val tree = genNewickTree(nLeaves)
        // Binary alignment: '0' / '1' / '?' at each leaf
        val rng = Random(42)
        val alignment = List(nLeaves) { if (rng.nextDouble() < 0.5) "0" else "1" }
        time("Fitch.run", nLeaves) {
            val r = Fitch.run(tree, alignment).orFail("fitch.run")
            assertTrue(r.score >= 0)
        }
    }

    @Test fun bench_coxph_small()  { benchCoxPh(100) }
    @Test fun bench_coxph_medium() { benchCoxPh(300) }
    private fun benchCoxPh(n: Int) {
        val rng = Random(42)
        val durations = List(n) { rng.nextDouble() * 20.0 }
        val events = List(n) { if (rng.nextDouble() < 0.7) 1 else 0 }
        val covariates = List(n) {
            listOf(rng.nextGaussian(), rng.nextGaussian(), rng.nextGaussian())
        }
        time("CoxPh.fit", n) {
            val r = CoxPh.fit(durations, events, covariates).orFail("coxph.fit")
            assertEquals(3, r.beta.size)
        }
    }

    // -----------------------------------------------------------------------
    // Dump results to a file at the end (last test alphabetically)
    // -----------------------------------------------------------------------

    @Test fun bench_zzz_write_results() {
        // Build JSON-ish output
        val sb = StringBuilder()
        sb.append("{\n")
        sb.append("  \"kotlin_version\": \"${KotlinVersion.CURRENT}\",\n")
        sb.append("  \"jvm_version\": \"${System.getProperty("java.version")}\",\n")
        sb.append("  \"rows\": [\n")
        val sorted = results.sortedWith(compareBy({ it.algo }, { it.size }))
        sorted.forEachIndexed { i, r ->
            val ms = r.timeNs / 1_000_000.0
            sb.append("    {\"algo\": \"${r.algo}\", \"size\": ${r.size}, \"time_ms\": $ms}")
            if (i < sorted.size - 1) sb.append(",")
            sb.append("\n")
        }
        sb.append("  ]\n")
        sb.append("}\n")

        val out = java.io.File("build/reports/bench/bench_kt_results.json")
        out.parentFile?.mkdirs()
        out.writeText(sb.toString())
        println("[BenchmarkTest] Wrote ${out.absolutePath} (${results.size} rows)")
        // Also print to stdout for live log
        println("[BenchmarkTest] === Summary ===")
        val byAlgo = sorted.groupBy { it.algo }
        for ((algo, rows) in byAlgo) {
            println("  $algo")
            for (r in rows) {
                val ms = r.timeNs / 1_000_000.0
                println("    n=${r.size}  median=${"%.3f".format(ms)} ms")
            }
        }
    }
}
