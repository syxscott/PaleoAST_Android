// ============================================================================
// TEST: 错误处理 v1.5.0 — PaleoError + ApiResult.Failure i18n 集成
// ============================================================================
// 覆盖:
//  1. PaleoError 每种子类的 errorArgs() 顺序与字段对应
//  2. PaleoResult.Failure → ApiResult.Failure.toApiResult() 传递 i18nErrorKey + args
//  3. PaleoError.toApiResultFailure() 直接包装
//  4. AnalysisResult.Failure 字段存在性
//
// 局限: ErrorMessages.format(Context) 需要 Android Context, 需 Robolectric 才能单测.
//        这个测试在 JVM 单元测试中跑 (不依赖 Android), 保证核心传播链无 bug.
// ============================================================================

package com.paleoast.android.bridge

import com.paleoast.android.algorithms.PaleoError
import com.paleoast.android.algorithms.PaleoResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ErrorMessageTest {

    // ---- PaleoError.errorArgs() 验证 ----

    @Test
    fun insufficientData_errorArgs() {
        val e = PaleoError.InsufficientData("pca.run", required = 5, actual = 2)
        assertEquals("err_insufficient_data", e.i18nErrorKey)
        assertEquals(listOf<Any?>("pca.run", 5, 2), e.errorArgs())
    }

    @Test
    fun dimensionMismatch_errorArgs() {
        val e = PaleoError.DimensionMismatch("coxph.fit", expected = 10, actual = 8)
        assertEquals("err_dimension_mismatch", e.i18nErrorKey)
        assertEquals(listOf<Any?>("coxph.fit", 10, 8), e.errorArgs())
    }

    @Test
    fun singularMatrix_errorArgs_emptyContext() {
        val e = PaleoError.SingularMatrix("pca.run")
        assertEquals("err_singular_matrix", e.i18nErrorKey)
        assertEquals(listOf<Any?>("pca.run", ""), e.errorArgs())
    }

    @Test
    fun singularMatrix_errorArgs_withContext() {
        val e = PaleoError.SingularMatrix("pca.run", context = "covariance matrix")
        assertEquals(listOf<Any?>("pca.run", " (covariance matrix)"), e.errorArgs())
    }

    @Test
    fun notConverged_errorArgs() {
        val e = PaleoError.NotConverged("nmds.run", iterations = 200, residual = 0.1, tolerance = 0.001)
        assertEquals("err_not_converged", e.i18nErrorKey)
        assertEquals(listOf<Any?>("nmds.run", 200, 0.1, 0.001), e.errorArgs())
    }

    @Test
    fun parseError_errorArgs() {
        val e = PaleoError.ParseError("newick.parse", line = 3, column = 5, reason = "unmatched paren")
        assertEquals("err_parse", e.i18nErrorKey)
        // line/column 不暴露在 args (UI 用 reason + algorithm 已经够清楚)
        assertEquals(listOf<Any?>("newick.parse", "unmatched paren"), e.errorArgs())
    }

    @Test
    fun unsupported_errorArgs() {
        val e = PaleoError.Unsupported("coxph.run", feature = "frailty model")
        assertEquals("err_unsupported", e.i18nErrorKey)
        assertEquals(listOf<Any?>("coxph.run", "frailty model"), e.errorArgs())
    }

    @Test
    fun numericalInstability_errorArgs() {
        val e = PaleoError.NumericalInstability("nmds.run", context = "stress=NaN")
        assertEquals("err_numerical", e.i18nErrorKey)
        assertEquals(listOf<Any?>("nmds.run", "stress=NaN"), e.errorArgs())
    }

    @Test
    fun unexpected_errorArgs_usesCauseMessage() {
        val e = PaleoError.Unexpected("pca.run", cause = IllegalStateException("boom"))
        assertEquals("err_unexpected", e.i18nErrorKey)
        assertEquals(listOf<Any?>("pca.run", "boom"), e.errorArgs())
    }

    @Test
    fun unexpected_errorArgs_usesExceptionType_whenNoMessage() {
        val e = PaleoError.Unexpected("pca.run", cause = IllegalStateException())
        assertEquals(listOf<Any?>("pca.run", "IllegalStateException"), e.errorArgs())
    }

    @Test
    fun simplified_errorArgs() {
        val e = PaleoError.Simplified(
            algorithm = "fbd.run",
            limitation = "no fossil sampling heterogeneity",
            recommendation = "use full FBD model for production analysis",
        )
        assertEquals("warn_simplified", e.i18nErrorKey)
        assertEquals(listOf<Any?>("fbd.run", "no fossil sampling heterogeneity", "use full FBD model for production analysis"), e.errorArgs())
    }

    // ---- PaleoResult.Failure → ApiResult.Failure 传递 ----

    @Test
    fun paleoResultFailure_carriesI18nKey() {
        val r: PaleoResult<Map<String, Any?>> = PaleoResult.Failure(
            PaleoError.InsufficientData("pca.run", required = 5, actual = 2)
        )
        val api = r.toApiResult { it }
        assertTrue("should be Failure", api is ApiResult.Failure)
        val failure = api as ApiResult.Failure
        assertEquals("err_insufficient_data", failure.i18nErrorKey)
        assertEquals(listOf<Any?>("pca.run", 5, 2), failure.errorArgs)
        // error 字段保持 raw message (兼容旧 UI 显示)
        assertTrue("error contains algorithm", failure.error.contains("pca.run"))
    }

    @Test
    fun paleoResultSuccess_carriesNoI18n() {
        val r: PaleoResult<Map<String, Any?>> = PaleoResult.Success(mapOf("ok" to true))
        val api = r.toApiResult { it }
        assertTrue("should be Success", api is ApiResult.Success)
        val success = api as ApiResult.Success
        assertEquals(mapOf("ok" to true), success.data)
    }

    // ---- PaleoError.toApiResultFailure() ----

    @Test
    fun paleoError_toApiResultFailure() {
        val e = PaleoError.ParseError("newick.parse", reason = "unmatched paren")
        val f = e.toApiResultFailure()
        assertEquals("err_parse", f.i18nErrorKey)
        assertEquals(listOf<Any?>("newick.parse", "unmatched paren"), f.errorArgs)
        assertEquals("ParseError", f.errorType)
    }

    // ---- ApiResult.Failure 字段存在性 ----

    @Test
    fun apiResultFailure_newFields_defaultValues() {
        val f = ApiResult.Failure(
            error = "something broke",
            errorType = "RuntimeError",
            traceback = "stack",
        )
        // i18nErrorKey 默认 null (旧调用方保持兼容)
        assertNull(f.i18nErrorKey)
        assertTrue(f.errorArgs.isEmpty())
    }

    @Test
    fun apiResultFailure_newFields_constructor() {
        val f = ApiResult.Failure(
            error = "raw",
            errorType = "E",
            traceback = "t",
            i18nErrorKey = "err_test",
            errorArgs = listOf("a", 1),
        )
        assertEquals("err_test", f.i18nErrorKey)
        assertEquals(listOf<Any?>("a", 1), f.errorArgs)
    }
}
