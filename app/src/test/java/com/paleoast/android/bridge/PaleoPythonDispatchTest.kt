package com.paleoast.android.bridge

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests for the UI → dispatcher contract of the univariate analyses.
 *
 * The UI passes `(whole table, group labels, column index)` (see
 * `AnalysisRepository.univariate*`), while the algorithms take plain value
 * series. The dispatchers used to call `toDoubleList(args[0])` on the table,
 * whose first element is a row List rather than a Number, so the conversion
 * threw and the t-test, ANOVA, Kruskal and normality entries all failed from
 * the UI even though the algorithms themselves were correct.
 */
class PaleoPythonDispatchTest {

    private val matrix = listOf(
        listOf(10.0, 1.0),
        listOf(11.0, 1.0),
        listOf(9.0, 1.0),
        listOf(10.5, 1.0),
        listOf(9.5, 1.0),
        listOf(12.0, 2.0),
        listOf(13.5, 2.0),
        listOf(11.0, 2.0),
        listOf(12.5, 2.0),
        listOf(12.8, 2.0),
    )
    private val twoGroups = listOf(1, 1, 1, 1, 1, 2, 2, 2, 2, 2)

    @Test
    fun `t test accepts the table contract and keeps the reference p value`() = runBlocking {
        val r = PaleoPython.callApi("univariate_t_test", matrix, twoGroups, 0)
        assertTrue("t-test must succeed, got $r", r.isOk)
        val data = (r as ApiResult.Success).data
        // scipy.stats.ttest_ind(equal_var=False): t = -4.3116261619,
        // df = 7.7865841281, p = 2.7427147838e-03
        assertEquals(-4.3116261619, data["t"] as Double, 1e-6)
        assertEquals(2.7427147838e-03, data["p_value"] as Double, 1e-6)
    }

    @Test
    fun `t test still accepts two value series`() = runBlocking {
        val x = matrix.take(5).map { it[0] }
        val y = matrix.drop(5).map { it[0] }
        val r = PaleoPython.callApi("univariate_t_test", x, y)
        assertTrue("legacy call must succeed, got $r", r.isOk)
    }

    @Test
    fun `anova and kruskal accept the table contract`() = runBlocking {
        val anova = PaleoPython.callApi("univariate_anova", matrix, twoGroups, 0)
        assertTrue("anova must succeed, got $anova", anova.isOk)
        val anovaData = (anova as ApiResult.Success).data
        assertEquals("df_among = 1", 1.0, (anovaData["df_among"] as Number).toDouble(), 0.0)

        val kruskal = PaleoPython.callApi("univariate_kruskal", matrix, twoGroups, 0)
        assertTrue("kruskal must succeed, got $kruskal", kruskal.isOk)
        val kruskalData = (kruskal as ApiResult.Success).data
        assertEquals("df = 1", 1.0, (kruskalData["df"] as Number).toDouble(), 0.0)
    }

    @Test
    fun `normality accepts the table contract and reports the short series`() = runBlocking {
        val ok = PaleoPython.callApi("univariate_normality", matrix, 0)
        assertTrue("normality must succeed for n=10, got $ok", ok.isOk)

        // A matrix with fewer than 8 rows cannot support D'Agostino's K².
        val short = matrix.take(3)
        val bad = PaleoPython.callApi("univariate_normality", short, 0)
        assertTrue("3 rows must fail, got $bad", bad.isFailure)
    }
}
