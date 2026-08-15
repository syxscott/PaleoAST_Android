package com.paleoast.android.algorithms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * CoxPhTest — Cox 比例风险模型
 *
 * Nelder-Mead 拟合, 数值与 R coxph 在 ~0.01 量级一致 (浮点 + 优化器差异)
 */
class CoxPhTest {

    @Test
    fun coxph_positive_covariate_hazard_above_one() {
        // Higher covariate → shorter time → positive beta
        // 数据: covariate 高 = duration 短 (高 hazard)
        val durations = listOf(10.0, 9.0, 8.0, 7.0, 6.0, 5.0, 4.0, 3.0, 2.0, 1.0)
        val events = listOf(1, 0, 1, 1, 0, 1, 0, 1, 1, 1)
        val covariates = listOf(
            listOf(0.5), listOf(1.0), listOf(1.5), listOf(2.0), listOf(2.5),
            listOf(3.0), listOf(3.5), listOf(4.0), listOf(4.5), listOf(5.0)
        )
        val r = CoxPh.fit(durations, events, covariates).orFail("coxph.fit")
        // exp(beta) should be > 1 (positive association: high covariate = high hazard)
        assertTrue("exp(beta) > 1: ${r.expBeta[0]}", r.expBeta[0] > 1.0)
        // p in [0, 1]
        assertTrue("p in [0,1]: ${r.pValues[0]}", r.pValues[0] in 0.0..1.0)
        // Concordance in [0, 1]
        assertTrue("C in [0,1]: ${r.concordance}", r.concordance in 0.0..1.0)
        // Counts
        assertEquals(10, r.n)
        assertEquals(7, r.nEvents)
    }

    @Test
    fun coxph_log_likelihood_finite() {
        // covariate 高 = duration 短, β > 0
        val durations = listOf(5.0, 4.0, 3.0, 2.0, 1.0)
        val events = listOf(1, 1, 0, 1, 1)
        val covariates = listOf(
            listOf(1.0), listOf(2.0), listOf(3.0), listOf(4.0), listOf(5.0)
        )
        val r = CoxPh.fit(durations, events, covariates).orFail("coxph.fit")
        assertTrue("logLik finite: ${r.logLikelihood}", r.logLikelihood.isFinite())
        assertTrue("AIC finite: ${r.aic}", r.aic.isFinite())
    }

    @Test
    fun coxph_size_mismatch_returns_failure() {
        // v1.4.0+: 返回 PaleoResult.Failure 而不是 throw IllegalArgumentException
        val r = CoxPh.fit(
            durations = listOf(1.0, 2.0),
            events = listOf(1, 1),
            covariates = listOf(listOf(1.0), listOf(2.0), listOf(3.0))
        )
        assertTrue("should be Failure: $r", r.isFailure)
        assertEquals("coxph.fit", r.errorOrNull()?.algorithm)
    }

    @Test
    fun coxph_toMap_shape() {
        val r = CoxPh.fit(
            durations = listOf(10.0, 9.0, 8.0, 7.0, 6.0, 5.0, 4.0, 3.0, 2.0, 1.0),
            events = listOf(1, 0, 1, 1, 0, 1, 0, 1, 1, 1),
            covariates = listOf(
                listOf(0.5), listOf(1.0), listOf(1.5), listOf(2.0), listOf(2.5),
                listOf(3.0), listOf(3.5), listOf(4.0), listOf(4.5), listOf(5.0)
            )
        ).orFail("coxph.fit")
        val m = r.toMap()
        assertEquals(true, m["ok"])
        assertEquals(10, m["n"])
    }
}
