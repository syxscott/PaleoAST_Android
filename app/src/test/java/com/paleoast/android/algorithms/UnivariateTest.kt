package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * UnivariateTest — 描述性统计 + t-test + ANOVA + Kruskal + D'Agostino normality
 *
 * 对照 Python numpy/scipy 参考值 (相同公式), 容差 1e-9
 */
class UnivariateTest {

    private val summaryData = listOf(
        listOf(1.0, 10.0, 100.0),
        listOf(2.0, 20.0, 200.0),
        listOf(3.0, 30.0, 300.0),
        listOf(4.0, 40.0, 400.0),
        listOf(5.0, 50.0, 500.0),
    )

    @Test
    fun summary_means_match_numpy() {
        val r = Univariate.summary(summaryData).orFail("univariate.summary")
        assertEquals(5, r.n[0])
        assertEquals(3.0, r.mean[0], 1e-12)
        assertEquals(30.0, r.mean[1], 1e-12)
        assertEquals(300.0, r.mean[2], 1e-12)
    }

    @Test
    fun summary_stds_match_numpy_ddof1() {
        val r = Univariate.summary(summaryData).orFail("univariate.summary")
        // Sample std (ddof=1): [1.58113883, 15.8113883, 158.113883]
        assertEquals(1.5811388300841898, r.std[0], 1e-12)
        assertEquals(15.811388300841896, r.std[1], 1e-12)
        assertEquals(158.11388300841896, r.std[2], 1e-12)
    }

    @Test
    fun summary_min_max_median() {
        val r = Univariate.summary(summaryData).orFail("univariate.summary")
        // column 0: data=[1,2,3,4,5], min=1, max=5, median=3
        // column 1: data=[10,20,30,40,50], min=10, max=50, median=30
        // column 2: data=[100,200,300,400,500], min=100, max=500, median=300
        assertEquals(1.0, r.min[0], 0.0)
        assertEquals(5.0, r.max[0], 0.0)
        assertEquals(3.0, r.median[0], 0.0)
        assertEquals(10.0, r.min[1], 0.0)
        assertEquals(50.0, r.max[1], 0.0)
        assertEquals(30.0, r.median[1], 0.0)
        assertEquals(100.0, r.min[2], 0.0)
        assertEquals(500.0, r.max[2], 0.0)
        assertEquals(300.0, r.median[2], 0.0)
    }

    @Test
    fun summary_q25_q75() {
        // For 1,2,3,4,5: Q25=2, Q75=4 (linear interpolation, numpy default)
        val r = Univariate.summary(summaryData).orFail("univariate.summary")
        assertEquals(2.0, r.q25[0], 1e-12)
        assertEquals(4.0, r.q75[0], 1e-12)
        // For 10,20,30,40,50: Q25=20, Q75=40
        assertEquals(20.0, r.q25[1], 1e-12)
        assertEquals(40.0, r.q75[1], 1e-12)
    }

    @Test
    fun summary_skewness_symmetric_is_zero() {
        // Symmetric data → skewness = 0
        val r = Univariate.summary(summaryData).orFail("univariate.summary")
        for (s in r.skewness) {
            assertEquals(0.0, s, 1e-12)
        }
    }

    @Test
    fun summary_handles_empty_columns() {
        // All NaN
        val bad = listOf(
            listOf(Double.NaN, 1.0),
            listOf(Double.NaN, 2.0),
        )
        val r = Univariate.summary(bad).orFail("univariate.summary")
        assertEquals(0, r.n[0])
        assertEquals(2, r.n[1])
        assertTrue(r.mean[0].isNaN())
    }

    @Test
    fun summary_handles_constant_column() {
        // Constant column → std=0 → skew=0, kurt=0
        val data = listOf(
            listOf(5.0, 1.0),
            listOf(5.0, 2.0),
            listOf(5.0, 3.0),
        )
        val r = Univariate.summary(data).orFail("univariate.summary")
        assertEquals(0.0, r.std[0], 0.0)
        assertEquals(0.0, r.skewness[0], 0.0)
        assertEquals(0.0, r.kurtosis[0], 0.0)
    }

    @Test
    fun summary_empty_input_returns_empty_lists() {
        val r = Univariate.summary(emptyList()).orFail("univariate.summary")
        assertEquals(0, r.n.size)
    }

    @Test
    fun tTest_welch_basic() {
        val r = TTest.welch(
            listOf(1.0, 2.0, 3.0, 4.0, 5.0),
            listOf(2.0, 4.0, 6.0, 8.0, 10.0)
        ).orFail("ttest.welch")
        // x mean = 3, y mean = 6
        assertEquals(3.0, r.mean1, 1e-12)
        assertEquals(6.0, r.mean2, 1e-12)
        // t should be negative (x < y)
        assertTrue("t < 0: ${r.t}", r.t < 0)
        // p in (0, 1)
        assertTrue("p in [0,1]: ${r.pValue}", r.pValue in 0.0..1.0)
        assertTrue("df > 0: ${r.df}", r.df > 0)
    }

    @Test
    fun tTest_equal_groups_have_t_near_zero() {
        val r = TTest.welch(
            listOf(1.0, 2.0, 3.0, 4.0, 5.0),
            listOf(1.0, 2.0, 3.0, 4.0, 5.0)
        ).orFail("ttest.welch")
        assertEquals(0.0, r.t, 1e-12)
        // p ≈ 1 (null is true)
        assertTrue("p close to 1: ${r.pValue}", r.pValue > 0.9)
    }

    @Test
    fun anova_three_groups_compute() {
        val r = Anova.oneway(listOf(
            listOf(1.0, 2.0, 3.0),
            listOf(3.0, 4.0, 5.0),
            listOf(5.0, 6.0, 7.0)
        )).orFail("anova.oneway")
        // k=3, n=9, df_a=2, df_w=6
        assertEquals(2, r.dfAmong)
        assertEquals(6, r.dfWithin)
        // F should be very high (groups differ systematically)
        assertTrue("F > 5: ${r.f}", r.f > 5.0)
        assertTrue("p in [0,1]: ${r.pValue}", r.pValue in 0.0..1.0)
    }

    @Test
    fun anova_identical_groups_have_f_zero() {
        val r = Anova.oneway(listOf(
            listOf(1.0, 2.0, 3.0),
            listOf(1.0, 2.0, 3.0),
            listOf(1.0, 2.0, 3.0)
        )).orFail("anova.oneway")
        assertEquals(0.0, r.f, 1e-12)
    }

    @Test
    fun kruskal_returns_positive_h_and_p() {
        val r = Kruskal.test(listOf(
            listOf(1.0, 3.0, 5.0, 7.0, 9.0),
            listOf(2.0, 4.0, 6.0, 8.0, 10.0)
        )).orFail("kruskal.test")
        assertEquals(1, r.df)
        assertTrue("H > 0: ${r.h}", r.h > 0.0)
        assertTrue("p in [0,1]: ${r.pValue}", r.pValue in 0.0..1.0)
    }

    @Test
    fun normality_requires_at_least_8() {
        // D'Agostino's K² is not calibrated below n = 8. It used to return
        // p = 1.0 here, i.e. "the data are normal" — a verdict the test cannot
        // support.
        val r = Normality.test(listOf(1.0, 2.0, 3.0))
        assertTrue("3 samples must fail, got $r", r.isFailure)
    }

    @Test
    fun normality_rejects_constant_series() {
        // Ten copies of 7.5 gave K² = 1.716, p = 0.576 and were reported as
        // normally distributed; with zero variance the test is undefined.
        val r = Normality.test(List(10) { 7.5 })
        assertTrue("constant series must fail, got $r", r.isFailure)
    }

    @Test
    fun welch_p_value_uses_t_distribution_not_normal() {
        // scipy.stats.ttest_ind(x, y, equal_var=False) reference:
        //   t = -4.3116261619, df = 7.7865841281, p = 2.7427147838e-03
        // The standard-normal tail gives 1.62e-05 for the same t, 169x smaller.
        val x = listOf(10.0, 11.0, 9.0, 10.5, 9.5)
        val y = listOf(12.0, 13.5, 11.0, 12.5, 12.8)
        val r = TTest.welch(x, y).orFail("ttest.welch")
        assertEquals(-4.3116261619, r.t, 1e-6)
        assertEquals(7.7865841281, r.df, 1e-6)
        assertEquals(2.7427147838e-03, r.pValue, 1e-6)
    }

    @Test
    fun normality_returns_finite_values_for_symmetric_data() {
        val r = Normality.test(listOf(1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 7.0, 8.0, 9.0, 10.0)).orFail("normality.test")
        // Symmetric data: skew ≈ 0
        assertEquals(0.0, r.skew, 1e-9)
        // K² should be small (data is normal-like)
        assertTrue("K² finite: ${r.K2}", r.K2.isFinite())
        // p in [0,1]
        assertTrue("p in [0,1]: ${r.pValue}", r.pValue in 0.0..1.0)
    }
}
