package com.paleoast.android.bridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Bridge 数据转换单测 — 不依赖 Chaquopy / Android
 *
 * 验证 PaleoPython 中 toKotlinValue / toKotlinMap 的纯逻辑.
 *
 * 历史教训 (v0.4.0 → v0.4.1):
 *  原实现用 `obj.toString()` 拿 Python repr, 然后丢给 JSONObject 解析.
 *  Python repr 的 dict 长这样: {"ok": True, "data": [...]}, 单引号 + Python 字面量,
 *  JSONObject 解析必失败, 整个 app 拿不到数据. 这个 bug 在 v0.4.0 之前一直没被发现,
 *  因为 137 个测试全是 Python 或纯 Kotlin, 没有一个真正从 Kotlin 调过 Python.
 *
 * 这个测试类不直接测 Chaquopy 集成 (那需要设备), 而是测核心转换逻辑,
 * 保证:
 *  1. Python str → Kotlin String
 *  2. Python int → Kotlin Number (Int/Long)
 *  3. Python float → Kotlin Double
 *  4. Python bool → Kotlin Boolean (不能被丢失)
 *  5. Python None → Kotlin null
 *  6. Python list → Kotlin List
 *  7. Python dict → Kotlin Map<String, Any?>
 *  8. 嵌套结构正确递归
 */
class BridgeConversionTest {

    // 直接反射访问私有 toKotlinValue / toKotlinMap — 走 Kotlin 自带的不可见性绕过
    private fun convertToMap(javaMap: Map<Any?, Any?>): Map<String, Any?> {
        val method = PaleoPython::class.java.declaredMethods
            .first { it.name == "toKotlinMap" }
        method.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        return method.invoke(PaleoPython, javaMap) as Map<String, Any?>
    }

    private fun convertValue(v: Any?): Any? {
        val method = PaleoPython::class.java.declaredMethods
            .first { it.name == "toKotlinValue" }
        method.isAccessible = true
        return method.invoke(PaleoPython, v)
    }

    @Test
    fun `scalars are preserved as-is`() {
        // 模拟 Chaquopy toJava() 的返回类型
        assertEquals("hello", convertValue("hello"))
        assertEquals(true, convertValue(true))
        assertEquals(false, convertValue(false))
        assertEquals(42, convertValue(42))
        assertEquals(42L, convertValue(42L))
        assertEquals(3.14, convertValue(3.14))
        assertNull(convertValue(null))
    }

    @Test
    fun `nested dict becomes Map with String keys`() {
        val javaMap: Map<Any?, Any?> = linkedMapOf<Any?, Any?>(
            "ok" to true,
            "n_rows" to 150,
            "name" to "iris",
            "ratio" to 0.85
        )
        val kMap = convertToMap(javaMap)
        assertEquals(4, kMap.size)
        assertEquals(true, kMap["ok"])
        assertEquals(150, kMap["n_rows"])
        assertEquals("iris", kMap["name"])
        assertEquals(0.85, kMap["ratio"] as Double, 1e-9)
    }

    @Test
    fun `nested list becomes List`() {
        val javaList: List<Any?> = listOf(1.0, 2.0, 3.0, 4.0)
        val out = convertValue(javaList) as List<*>
        assertEquals(4, out.size)
        assertEquals(1.0, out[0])
        assertEquals(4.0, out[3])
    }

    @Test
    fun `nested dict containing list and sub-dict`() {
        val innerList: List<Any?> = listOf(1.0, 2.0, 3.0)
        val innerDict: Map<Any?, Any?> = linkedMapOf<Any?, Any?>("a" to 1, "b" to 2)
        val outer: Map<Any?, Any?> = linkedMapOf<Any?, Any?>(
            "ok" to true,
            "data" to innerDict,
            "values" to innerList
        )
        val kMap = convertToMap(outer)
        @Suppress("UNCHECKED_CAST")
        val data = kMap["data"] as Map<String, Any?>
        assertEquals(1, data["a"])
        assertEquals(2, data["b"])

        @Suppress("UNCHECKED_CAST")
        val values = kMap["values"] as List<Any?>
        assertEquals(3, values.size)
        assertEquals(2.0, values[1])
    }

    @Test
    fun `PCA result simulation - 2D nested structure`() {
        // 模拟 Python 端 PCA 返回: {"ok": True, "data": {"scores": [[1.0, 2.0], ...]}}
        val scores: List<Any?> = listOf(
            listOf(1.0, 2.0),
            listOf(3.0, 4.0),
            listOf(-1.0, -2.0)
        )
        val eigenvalues: List<Any?> = listOf(4.2, 1.1, 0.3)
        val data: Map<Any?, Any?> = linkedMapOf<Any?, Any?>(
            "scores" to scores,
            "eigenvalues" to eigenvalues,
            "explained_variance" to listOf(0.75, 0.20, 0.05),
            "method" to "covariance"
        )
        val outer: Map<Any?, Any?> = linkedMapOf<Any?, Any?>(
            "ok" to true,
            "data" to data
        )
        val kMap = convertToMap(outer)
        assertEquals(true, kMap["ok"])
        @Suppress("UNCHECKED_CAST")
        val inner = kMap["data"] as Map<String, Any?>
        @Suppress("UNCHECKED_CAST")
        val scoresOut = inner["scores"] as List<List<Double>>
        assertEquals(3, scoresOut.size)
        assertEquals(1.0, scoresOut[0][0], 1e-9)
        assertEquals(-1.0, scoresOut[2][0], 1e-9)

        @Suppress("UNCHECKED_CAST")
        val ev = inner["eigenvalues"] as List<Double>
        assertEquals(4.2, ev[0], 1e-9)
    }

    @Test
    fun `null values are preserved`() {
        val javaMap: Map<Any?, Any?> = linkedMapOf<Any?, Any?>(
            "ok" to true,
            "value" to null,
            "name" to "x"
        )
        val kMap = convertToMap(javaMap)
        assertNull(kMap["value"])
        assertEquals("x", kMap["name"])
    }

    @Test
    fun `Integer is treated as Number`() {
        // PCAResult.fromMap 用 (m["x"] as? Number)?.toInt() 读 int
        // 确认 Integer 仍能被识别为 Number
        val v: Any = 42
        val out = convertValue(v)
        assertNotNull(out)
        assertTrue("Expected Number, got ${out!!::class.java}", out is Number)
        assertEquals(42, (out as Number).toInt())
    }

    @Test
    fun `Boolean is preserved (not lost to truthy string)`() {
        // 关键! v0.4.0 的 bug: 如果 ok 是 false (例如 Python 抛错), 旧实现可能把
        // 整个 map 丢掉, 这里确保 false 也被正确转换
        val v = convertValue(false)
        assertEquals(false, v)
        assertTrue("false should be Boolean, got ${v!!::class.java}", v is Boolean)
    }
}
