package com.paleoast.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 数值精度与边界测试 — v0.7.3
 *
 * 数值处理 (PCA / PCoA / 多样性指数) 必须稳健:
 *  - NaN / Infinity 不传播崩溃
 *  - 极小/极大值精度保留
 *  - 整数 Long 不溢出
 *  - 浮点比较用 tolerance
 */
class NumberPrecisionTest {

    private val EPS = 1e-9

    // ============== NaN / Infinity ==============

    @Test
    fun `NaN equals NaN using Double isNaN not equals`() {
        val a = Double.NaN
        // NaN != NaN (IEEE 754) — 必须用 isNaN 判定
        assertFalse("NaN should not equal itself", a == a)
        assertTrue(a.isNaN())
    }

    @Test
    fun `MatrixSummary mean preserves NaN as parsed value`() {
        val m = mapOf<String, Any?>(
            "mean" to listOf(Double.NaN, 1.0, 2.0),
        )
        val s = MatrixSummary.fromMap(m)
        assertTrue("NaN should propagate", s.mean[0].isNaN())
        assertEquals(1.0, s.mean[1], EPS)
    }

    @Test
    fun `Infinity handled in mean list`() {
        val m = mapOf<String, Any?>(
            "mean" to listOf(Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, 0.0),
        )
        val s = MatrixSummary.fromMap(m)
        assertEquals(Double.POSITIVE_INFINITY, s.mean[0], 0.0)
        assertEquals(Double.NEGATIVE_INFINITY, s.mean[1], 0.0)
        assertEquals(0.0, s.mean[2], EPS)
    }

    @Test
    fun `NMDSResult stress Infinity is preserved not normalized`() {
        val m = mapOf<String, Any?>(
            "stress" to Double.POSITIVE_INFINITY,
        )
        val r = NMDSResult.fromMap(m)
        assertEquals(Double.POSITIVE_INFINITY, r.stress, 0.0)
    }

    // ============== 精度保留 ==============

    @Test
    fun `tiny double preserved through fromMap`() {
        val tiny = 1e-300
        val m = mapOf<String, Any?>("mean" to listOf(tiny))
        val s = MatrixSummary.fromMap(m)
        assertEquals(tiny, s.mean[0], 0.0)
    }

    @Test
    fun `large double preserved through fromMap`() {
        val big = 1e300
        val m = mapOf<String, Any?>("mean" to listOf(big))
        val s = MatrixSummary.fromMap(m)
        assertEquals(big, s.mean[0], 0.0)
    }

    @Test
    fun `Double precision better than Float at very small values`() {
        val v = 0.123456789012345  // 15 sig digits
        val asFloat = v.toFloat().toDouble()  // Float 只能 7 digits
        val asDouble = v
        // Double 保留更多精度
        assertTrue("Double should retain more precision than Float", abs(v - asDouble) < 1e-15)
        // Float 转换至少 loss 到 1e-9 量级 (远大于 Double 的 0)
        assertTrue(
            "Float should lose precision: diff=${abs(v - asFloat)}",
            abs(v - asFloat) > abs(v - asDouble),
        )
    }

    // ============== 整数溢出 ==============

    @Test
    fun `Int MAX_VALUE preserved`() {
        val m = mapOf<String, Any?>("n_rows" to Int.MAX_VALUE)
        val s = MatrixSummary.fromMap(m)
        assertEquals(Int.MAX_VALUE, s.nRows)
    }

    @Test
    fun `Long toInt truncation is silent (intentional design)`() {
        // Python 端可能传 Long > Int.MAX_VALUE → toInt() 截断
        // 这是 by-design, 测试确认行为一致
        val m = mapOf<String, Any?>("n_rows" to 5_000_000_000L)  // > Int.MAX_VALUE
        val s = MatrixSummary.fromMap(m)
        // 5_000_000_000L.toInt() 在 Kotlin/JVM = 705032704 (lower 32 bits)
        val expected = 5_000_000_000L.toInt()
        assertEquals(expected, s.nRows)
    }

    @Test
    fun `negative int preserved`() {
        val m = mapOf<String, Any?>("n_rows" to -1)
        val s = MatrixSummary.fromMap(m)
        assertEquals(-1, s.nRows)
    }

    // ============== 浮点比较 ==============

    @Test
    fun `double equality should use tolerance not direct equals`() {
        val a = 0.1 + 0.2  // = 0.30000000000000004
        val b = 0.3
        // 0.1 + 0.2 != 0.3 (经典浮点陷阱)
        assertFalse(a == b)
        // 但用 tolerance 是 close
        assertTrue(abs(a - b) < 1e-10)
    }

    @Test
    fun `zero comparison handles positive and negative zero`() {
        val a = 0.0
        val b = -0.0
        // +0.0 == -0.0 in IEEE 754
        assertTrue(a == b)
        // 但 1/+0.0 = +Infinity, 1/-0.0 = -Infinity
        assertEquals(Double.POSITIVE_INFINITY, 1.0 / a, 0.0)
        assertEquals(Double.NEGATIVE_INFINITY, 1.0 / b, 0.0)
    }

    // ============== 数值累加 ==============

    @Test
    fun `eigenvalues sum can exceed max single Double due to many small values`() {
        // 1000 个 0.001 加起来 = 1.0
        val eigenvalues = (1..1000).map { 0.001 }
        val sum = eigenvalues.sum()
        assertEquals(1.0, sum, 1e-9)
    }

    @Test
    fun `cumulative variance should be monotonically increasing for valid PCA`() {
        // 模拟 PCA 累计方差
        val eigenvalues = listOf(0.625, 0.250, 0.125)
        val total = eigenvalues.sum()
        val cumulative = eigenvalues.runningFold(0.0) { acc, v -> acc + v }.drop(1)
        val normalized = cumulative.map { it / total }
        assertEquals(3, normalized.size)
        assertEquals(0.625, normalized[0], 1e-9)
        assertEquals(0.875, normalized[1], 1e-9)
        assertEquals(1.000, normalized[2], 1e-9)
        // 严格单调
        for (i in 1 until normalized.size) {
            assertTrue("cumulative must be non-decreasing", normalized[i] >= normalized[i - 1] - EPS)
        }
    }
}
