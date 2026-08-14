package com.paleoast.android.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * AnalysisRepository contract 测试 — v0.7.2+
 *
 * AnalysisRepository 是 Kotlin 端对 Python 端 Analysis API 的封装.
 * 由于实际调用需要 Chaquopy + Python 解释器, 这里只测试输入校验/边界/返回类型.
 */
class AnalysisRepositoryTest {

    private val repo = AnalysisRepository()

    @Test
    fun anosimRun_empty_data_returns_failure() = runBlocking {
        val r = repo.anosimRun(
            data = emptyList(),
            groups = listOf(0, 1, 0, 1),
            distanceMetric = "bray_curtis",
            nPermutations = 99,
        )
        // 空 data → 应返回 Failure (StateError 或 Chaquopy ping 失败)
        assertTrue("空 data 应返回 Failure, got: $r",
            r is AnalysisResult.Failure)
    }

    @Test
    fun permanovaRun_empty_data_returns_failure() = runBlocking {
        val r = repo.permanovaRun(emptyList(), listOf(0, 1, 0, 1), "bray_curtis", 99)
        assertTrue("空 data 应返回 Failure, got: $r",
            r is AnalysisResult.Failure)
    }

    @Test
    fun ccaRun_insufficient_data_returns_failure() = runBlocking {
        val r = repo.ccaRun(
            species = listOf(listOf(1.0, 2.0)),
            environmental = listOf(listOf(0.5)),
            nComponents = 2,
        )
        assertTrue("单行数据 CCA 应返回 Failure, got: $r",
            r is AnalysisResult.Failure)
    }

    @Test
    fun ldaRun_zero_groups_returns_failure() = runBlocking {
        val r = repo.ldaRun(
            data = listOf(listOf(1.0, 2.0, 3.0), listOf(4.0, 5.0, 6.0)),
            groups = listOf(0, 0),
            nComponents = 1,
        )
        assertTrue("1 group 应返回 Failure, got: $r",
            r is AnalysisResult.Failure)
    }

    @Test
    fun conissRun_single_row_returns_failure() = runBlocking {
        val r = repo.conissRun(listOf(listOf(1.0, 2.0, 3.0)), nZones = 3)
        assertTrue("单行 CONISS 应返回 Failure, got: $r",
            r is AnalysisResult.Failure)
    }

    @Test
    fun allometryRun_empty_returns_failure() = runBlocking {
        val r = repo.allometryRun(emptyList(), nComponents = 2)
        assertTrue("空 landmarks 应返回 Failure, got: $r",
            r is AnalysisResult.Failure)
    }

    @Test
    fun efaRun_empty_returns_failure() = runBlocking {
        val r = repo.efaRun(emptyList(), nHarmonics = 3)
        assertTrue("空 EFA 输入应返回 Failure, got: $r",
            r is AnalysisResult.Failure)
    }

    @Test
    fun beta_diversity_empty_returns_failure() = runBlocking {
        val r = repo.betaDiversity(abundance = emptyList(), method = "jaccard")
        assertTrue("空 abundance beta diversity 应返回 Failure, got: $r",
            r is AnalysisResult.Failure)
    }

    @Test
    fun univariate_summary_empty_returns_failure() = runBlocking {
        val r = repo.univariateSummary(emptyList())
        assertTrue("空 data univariate 应返回 Failure, got: $r",
            r is AnalysisResult.Failure)
    }

    @Test
    fun matrixSummary_empty_returns_failure() = runBlocking {
        val r = repo.matrixSummary(emptyList())
        assertTrue("空 data matrix summary 应返回 Failure, got: $r",
            r is AnalysisResult.Failure)
    }

    @Test
    fun diversityCompute_empty_returns_failure() = runBlocking {
        val r = repo.diversityCompute(emptyList())
        assertTrue("空 data diversity 应返回 Failure, got: $r",
            r is AnalysisResult.Failure)
    }

    @Test
    fun rarefactionCompute_empty_returns_failure() = runBlocking {
        val r = repo.rarefactionCompute(emptyList(), nSteps = 20)
        assertTrue("空 rarefaction 应返回 Failure, got: $r",
            r is AnalysisResult.Failure)
    }
}

