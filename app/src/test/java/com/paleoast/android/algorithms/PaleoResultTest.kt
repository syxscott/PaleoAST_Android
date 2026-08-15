package com.paleoast.android.algorithms

import com.paleoast.android.bridge.ApiResult
import com.paleoast.android.bridge.toApiResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * PaleoResultTest — sealed class 基础行为 + 边界 + 桥接 (v1.4.0)
 *
 * 覆盖:
 *  - Success/Failure 构造 + 状态查询
 *  - getOrNull / errorOrNull
 *  - map / flatMap 链式
 *  - onSuccess / onFailure 副作用
 *  - getOrElse 兜底
 *  - of 块构造 (PaleoError / IllegalArgumentException / Throwable / 正常返回)
 *  - toApiResult 桥接 (Success→Success, Failure→Failure 携带 errorType)
 *  - 跨类型 (Failure 透传到 map<Other>)
 *  - 泛型协变 (PaleoResult<Nothing> 兼容 PaleoResult<Int>)
 */
class PaleoResultTest {

    // ---- 基础 ----

    @Test
    fun success_carries_value() {
        val r: PaleoResult<Int> = PaleoResult.success(42)
        assertTrue(r.isSuccess)
        assertFalse(r.isFailure)
        assertEquals(42, r.getOrNull())
        assertNull(r.errorOrNull())
    }

    @Test
    fun failure_carries_paleoerror() {
        val err = PaleoError.InsufficientData("test", required = 2, actual = 0)
        val r: PaleoResult<Int> = PaleoResult.failure(err)
        assertFalse(r.isSuccess)
        assertTrue(r.isFailure)
        assertNull(r.getOrNull())
        assertEquals(err, r.errorOrNull())
        assertEquals("test", r.errorOrNull()?.algorithm)
        assertEquals(2, (r.errorOrNull() as PaleoError.InsufficientData).required)
    }

    @Test
    fun failure_carries_all_paleoerror_subtypes() {
        // 9 个错误类型都能装入 Failure
        val errors: List<PaleoError> = listOf(
            PaleoError.InsufficientData("a", 1, 0),
            PaleoError.DimensionMismatch("b", 3, 2),
            PaleoError.SingularMatrix("c", "cov"),
            PaleoError.NotConverged("d", 100, 0.5, 1e-6),
            PaleoError.ParseError("e", 5, 10, "bad token"),
            PaleoError.Unsupported("f", "weighted"),
            PaleoError.NumericalInstability("g", "NaN"),
            PaleoError.Unexpected("h", RuntimeException("oops")),
            PaleoError.Simplified("i", "no weights", "use CoxPh"),
        )
        for (e in errors) {
            val r: PaleoResult<Int> = PaleoResult.failure(e)
            assertTrue("Failure accepts ${e.javaClass.simpleName}", r.isFailure)
            assertEquals(e, r.errorOrNull())
            assertNotNull("message not null: $e", r.errorOrNull()?.message)
            assertTrue("i18nKey not empty: $e", r.errorOrNull()?.i18nErrorKey?.isNotEmpty() == true)
        }
    }

    // ---- map ----

    @Test
    fun map_transforms_success() {
        val r: PaleoResult<Int> = PaleoResult.success(10)
        val mapped = r.map { it * 2 }
        assertTrue(mapped.isSuccess)
        assertEquals(20, mapped.getOrNull())
    }

    @Test
    fun map_passes_through_failure() {
        val err = PaleoError.InsufficientData("x", 1, 0)
        val r: PaleoResult<Int> = PaleoResult.failure(err)
        val mapped: PaleoResult<String> = r.map { it.toString() }
        assertTrue(mapped.isFailure)
        assertEquals(err, mapped.errorOrNull())
    }

    // ---- flatMap ----

    @Test
    fun flatMap_chains_results() {
        val r: PaleoResult<Int> = PaleoResult.success(5)
        val chained = r.flatMap { v -> if (v > 0) PaleoResult.success(v * 3) else PaleoResult.failure(PaleoError.InsufficientData("chained", 1, 0)) }
        assertTrue(chained.isSuccess)
        assertEquals(15, chained.getOrNull())
    }

    @Test
    fun flatMap_short_circuits_on_first_failure() {
        val err = PaleoError.DimensionMismatch("x", 3, 2)
        val r: PaleoResult<Int> = PaleoResult.failure(err)
        var called = false
        val chained: PaleoResult<String> = r.flatMap { v -> called = true; PaleoResult.success(v.toString()) }
        assertFalse("flatMap should not call transform on Failure", called)
        assertTrue(chained.isFailure)
        assertEquals(err, chained.errorOrNull())
    }

    @Test
    fun flatMap_can_propagate_inner_failure() {
        val innerErr = PaleoError.SingularMatrix("inner", "cov")
        val r: PaleoResult<Int> = PaleoResult.success(5)
        val chained = r.flatMap { _ -> PaleoResult.failure(innerErr) }
        assertTrue(chained.isFailure)
        assertEquals(innerErr, chained.errorOrNull())
    }

    // ---- onSuccess / onFailure ----

    @Test
    fun onSuccess_runs_only_on_success() {
        var captured: Int? = null
        val r1: PaleoResult<Int> = PaleoResult.success(7)
        r1.onSuccess { captured = it }
        assertEquals(7, captured)
        val r2: PaleoResult<Int> = PaleoResult.failure(PaleoError.InsufficientData("x", 1, 0))
        captured = null
        r2.onSuccess { captured = it }
        assertNull(captured)
    }

    @Test
    fun onFailure_runs_only_on_failure() {
        var captured: PaleoError? = null
        val err = PaleoError.SingularMatrix("x", "ctx")
        val r2: PaleoResult<Int> = PaleoResult.failure(err)
        r2.onFailure { captured = it }
        assertEquals(err, captured)
        val r1: PaleoResult<Int> = PaleoResult.success(7)
        captured = null
        r1.onFailure { captured = it }
        assertNull(captured)
    }

    // ---- getOrElse ----

    @Test
    fun getOrElse_returns_value_on_success() {
        val r: PaleoResult<Int> = PaleoResult.success(99)
        assertEquals(99, r.getOrElse { -1 })
    }

    @Test
    fun getOrElse_returns_default_on_failure() {
        val r: PaleoResult<Int> = PaleoResult.failure(PaleoError.InsufficientData("x", 1, 0))
        assertEquals(-1, r.getOrElse { -1 })
    }

    // ---- of 块构造 ----

    @Test
    fun of_returns_success_when_block_succeeds() {
        val r: PaleoResult<Int> = PaleoResult.of("test") { 42 }
        assertTrue(r.isSuccess)
        assertEquals(42, r.getOrNull())
    }

    @Test
    fun of_captures_paleoerror() {
        val r: PaleoResult<Int> = PaleoResult.of("test") {
            throw PaleoError.SingularMatrix("test", "ctx")
        }
        assertTrue(r.isFailure)
        val err = r.errorOrNull() as PaleoError.SingularMatrix
        assertEquals("test", err.algorithm)
        assertEquals("ctx", err.context)
    }

    @Test
    fun of_converts_illegal_argument_to_insufficient_data() {
        val r: PaleoResult<Int> = PaleoResult.of("test") {
            require(false) { "test require fail" }
            42
        }
        assertTrue(r.isFailure)
        val err = r.errorOrNull() as PaleoError.InsufficientData
        assertEquals("test", err.algorithm)
        assertNotNull("cause should be set", err.cause)
    }

    @Test
    fun of_converts_other_throwable_to_unexpected() {
        val r: PaleoResult<Int> = PaleoResult.of("test") {
            throw RuntimeException("oops")
        }
        assertTrue(r.isFailure)
        val err = r.errorOrNull() as PaleoError.Unexpected
        assertEquals("test", err.algorithm)
        assertNotNull("cause should preserve original", err.cause)
    }

    @Test
    fun of_default_algorithm_name_is_unknown() {
        val r: PaleoResult<Int> = PaleoResult.of { throw RuntimeException() }
        assertEquals("unknown", r.errorOrNull()?.algorithm)
    }

    // ---- toApiResult 桥接 ----

    @Test
    fun toApiResult_success_maps_value() {
        val r: PaleoResult<Int> = PaleoResult.success(42)
        val api = r.toApiResult { mapOf("value" to it) }
        assertTrue(api is ApiResult.Success)
        val data = (api as ApiResult.Success).data
        assertEquals(42, data["value"])
    }

    @Test
    fun toApiResult_failure_carries_error_and_type() {
        val r: PaleoResult<Int> = PaleoResult.failure(PaleoError.SingularMatrix("pca", "cov"))
        val api = r.toApiResult { mapOf("value" to it) }
        assertTrue("should be Failure: $api", api is ApiResult.Failure)
        val f = api as ApiResult.Failure
        assertTrue("error msg includes algorithm: ${f.error}", f.error.contains("pca"))
        assertEquals("SingularMatrix", f.errorType)
        assertTrue("traceback should not be empty: ${f.traceback}", f.traceback.isNotEmpty())
    }

    @Test
    fun toApiResult_failure_with_minimal_error() {
        // 极端 case: 用 InsufficientData(algorithm="x", required=0, actual=0)
        // PaleoError 是 sealed class, 只能用具体 subtype
        val err = PaleoError.InsufficientData(algorithm = "x", required = 0, actual = 0)
        val r: PaleoResult<Int> = PaleoResult.failure(err)
        val api = r.toApiResult { mapOf("value" to it) }
        assertTrue(api is ApiResult.Failure)
    }

    // ---- 泛型 ----

    @Test
    fun failure_is_covariant_to_anything() {
        // PaleoResult<Nothing> (Failure) 应当能赋给 PaleoResult<Int> (协变 out T)
        val f: PaleoResult<Nothing> = PaleoResult.Failure(PaleoError.InsufficientData("x", 1, 0))
        val r: PaleoResult<Int> = f
        assertTrue(r.isFailure)
    }

    @Test
    fun chain_preserves_type() {
        // map 后类型改变
        val r1: PaleoResult<Int> = PaleoResult.success(10)
        val r2: PaleoResult<String> = r1.map { "v=$it" }
        assertEquals("v=10", r2.getOrNull())
    }

    // ---- toStdlibResult ----

    @Test
    fun toStdlibResult_success_preserves_value() {
        val r: PaleoResult<Int> = PaleoResult.success(42)
        val std = r.toStdlibResult()
        assertTrue(std.isSuccess)
        assertEquals(42, std.getOrNull())
    }

    @Test
    fun toStdlibResult_failure_preserves_cause() {
        val err = PaleoError.SingularMatrix("x", "ctx")
        val r: PaleoResult<Int> = PaleoResult.failure(err)
        val std = r.toStdlibResult()
        assertTrue(std.isFailure)
        assertEquals(err, std.exceptionOrNull())
    }
}
