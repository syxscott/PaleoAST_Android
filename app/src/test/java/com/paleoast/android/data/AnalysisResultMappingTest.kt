package com.paleoast.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * AnalysisResult sealed class 测试 — v0.7.3
 *
 * 覆盖 AnalysisResult.Success / Failure 的:
 *  - isOk / isFailure 状态位
 *  - getOrNull() 数据提取
 *  - map() 转换 (只对 Success 生效)
 *  - Failure 保结构透传
 *  - 泛型协变 (<out T>) 类型关系
 */
class AnalysisResultMappingTest {

    // ============== Success ==============

    @Test
    fun `Success isOk is true and isFailure is false`() {
        val r: AnalysisResult<String> = AnalysisResult.Success("data")
        assertTrue(r.isOk)
        assertFalse(r.isFailure)
    }

    @Test
    fun `Success getOrNull returns data`() {
        val r = AnalysisResult.Success(42)
        assertEquals(42, r.getOrNull())
    }

    @Test
    fun `Success map transforms data`() {
        val r: AnalysisResult<Int> = AnalysisResult.Success(10)
        val mapped: AnalysisResult<String> = r.map { "value=$it" }
        assertTrue(mapped is AnalysisResult.Success)
        assertEquals("value=10", (mapped as AnalysisResult.Success).data)
    }

    // ============== Failure ==============

    @Test
    fun `Failure isOk is false and isFailure is true`() {
        val r: AnalysisResult<String> = AnalysisResult.Failure("oops", "ValueError", "trace...")
        assertFalse(r.isOk)
        assertTrue(r.isFailure)
    }

    @Test
    fun `Failure getOrNull returns null`() {
        val r: AnalysisResult<String> = AnalysisResult.Failure("oops", "ValueError")
        assertNull(r.getOrNull())
    }

    @Test
    fun `Failure map passes through unchanged`() {
        val r: AnalysisResult<Int> = AnalysisResult.Failure("oops", "ValueError", "trace1")
        val mapped: AnalysisResult<String> = r.map { "value=$it" }
        assertTrue(mapped is AnalysisResult.Failure)
        mapped as AnalysisResult.Failure
        assertEquals("oops", mapped.error)
        assertEquals("ValueError", mapped.errorType)
        assertEquals("trace1", mapped.traceback)
    }

    @Test
    fun `Failure default traceback is empty string`() {
        val r = AnalysisResult.Failure("err", "Type")
        assertEquals("", r.traceback)
    }

    // ============== 泛型 / 协变 ==============

    @Test
    fun `Success of subtype fits Success of supertype via out variance`() {
        // String <: Any? → AnalysisResult<String> 可赋给 AnalysisResult<Any?>
        val stringResult: AnalysisResult<String> = AnalysisResult.Success("hello")
        val anyResult: AnalysisResult<Any?> = stringResult  // 协变, 编译期 OK
        assertEquals("hello", anyResult.getOrNull())
    }

    @Test
    fun `Success of nullable type works`() {
        val r: AnalysisResult<String?> = AnalysisResult.Success<String?>(null)
        // 注: Success 持有 null data — 区别于 Failure
        assertTrue(r.isOk)
        assertNull(r.getOrNull())
    }

    // ============== map() 链式 ==============

    @Test
    fun `map chain transforms data through multiple steps`() {
        // 注意: map() 是 inline, 类型参数 R 由 lambda 返回类型推断.
        // 连续 chain 时 R 一旦确定为 Int 就锁住, 后续 .map 不能再变 type.
        // 所以分步用临时变量, 而不是单 expression chain.
        val step1: AnalysisResult<Int> = AnalysisResult.Success(5).map { it * 2 }       // 10
        val step2: AnalysisResult<Int> = step1.map { it + 1 }                            // 11
        val step3: AnalysisResult<String> = step2.map { "result=$it" }                  // "result=11"
        assertTrue(step3.isOk)
        assertEquals("result=11", (step3 as AnalysisResult.Success).data)
    }

    @Test
    fun `map chain short-circuits on Failure`() {
        val r: AnalysisResult<String> = AnalysisResult.Failure("err", "Type")
            .map { 1 }                // 不执行, 透传 Failure
            .map { "x=$it" }          // 不执行
        assertTrue(r.isFailure)
        assertEquals("err", (r as AnalysisResult.Failure).error)
    }

    // ============== 模式匹配 ==============

    @Test
    fun `when expression covers all cases`() {
        val results: List<AnalysisResult<Int>> = listOf(
            AnalysisResult.Success(1),
            AnalysisResult.Failure("err", "Type"),
        )
        val descriptions = results.map { r ->
            when (r) {
                is AnalysisResult.Success -> "ok:${r.data}"
                is AnalysisResult.Failure -> "err:${r.error}"
            }
        }
        assertEquals(listOf("ok:1", "err:err"), descriptions)
    }

    // ============== 真实 API 包装 ==============

    @Test
    fun `map preserves Failure errorType`() {
        val failure: AnalysisResult<Map<String, Any?>> =
            AnalysisResult.Failure("msg", "KeyError", "File.kt:123")
        val mapped: AnalysisResult<List<Pair<String, Any?>>> = failure.map { map ->
            map.entries.map { it.key to it.value!! }
        }
        assertTrue(mapped is AnalysisResult.Failure)
        mapped as AnalysisResult.Failure
        assertEquals("KeyError", mapped.errorType)
        assertEquals("File.kt:123", mapped.traceback)
    }
}
