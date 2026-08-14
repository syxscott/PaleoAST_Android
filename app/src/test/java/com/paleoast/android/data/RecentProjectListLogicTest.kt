package com.paleoast.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * RecentProject 列表 / JSON 序列化测试 — v0.7.3
 *
 * 覆盖 RecentProject 持久化核心逻辑:
 *  - 单条 JSON 往返 (toJson → fromJson)
 *  - 列表批量序列化
 *  - 容错: 损坏 JSON / 空字符串 / null → empty list
 *  - 去重 / 排序
 */
class RecentProjectListLogicTest {

    private fun sample(uri: String = "/path/to/file.csv", name: String = "file.csv", ts: Long = 1_000_000L) =
        RecentProject(uri = uri, name = name, timestamp = ts, nRows = 10, nCols = 5)

    // ============== 单条 JSON ==============

    @Test
    fun `single RecentProject roundtrips through JSON`() {
        val p = sample()
        val json = p.toJson()
        val back = RecentProject.fromJson(json)
        assertNotNull(back)
        assertEquals(p.uri, back!!.uri)
        assertEquals(p.name, back.name)
        assertEquals(p.timestamp, back.timestamp)
        assertEquals(p.nRows, back.nRows)
        assertEquals(p.nCols, back.nCols)
    }

    @Test
    fun `JSON contains expected keys`() {
        val json = sample().toJson()
        assertTrue("uri key", json.contains("\"uri\""))
        assertTrue("name key", json.contains("\"name\""))
        assertTrue("ts key", json.contains("\"ts\""))
        assertTrue("rows key", json.contains("\"rows\""))
        assertTrue("cols key", json.contains("\"cols\""))
    }

    @Test
    fun `corrupted JSON returns null`() {
        // 非 JSON 字符串: JSONObject 解析抛 JSONException → try/catch → null
        assertEquals(null, RecentProject.fromJson("not json"))
        // 数字类型 uri: optString 把 number coerce 成 string (e.g. "123"), 不 throw
        val coerced = RecentProject.fromJson("{\"uri\": 123}")
        assertNotNull(coerced)
        assertEquals("123", coerced!!.uri)
    }

    // ============== 列表批量 ==============

    @Test
    fun `empty list serializes to empty array`() {
        val json = RecentProject.listToJson(emptyList())
        assertEquals("[]", json)
    }

    @Test
    fun `null json deserializes to empty list`() {
        assertTrue(RecentProject.listFromJson(null).isEmpty())
    }

    @Test
    fun `empty json deserializes to empty list`() {
        assertTrue(RecentProject.listFromJson("").isEmpty())
    }

    @Test
    fun `invalid json deserializes to empty list (no crash)`() {
        assertTrue(RecentProject.listFromJson("not a json array").isEmpty())
        assertTrue(RecentProject.listFromJson("{]").isEmpty())
        assertTrue(RecentProject.listFromJson("[broken, json, no quotes]").isEmpty())
    }

    @Test
    fun `list roundtrip preserves order and content`() {
        val list = listOf(
            sample(uri = "/a", ts = 3000L),
            sample(uri = "/b", ts = 2000L),
            sample(uri = "/c", ts = 1000L),
        )
        val json = RecentProject.listToJson(list)
        val back = RecentProject.listFromJson(json)
        assertEquals(3, back.size)
        assertEquals("/a", back[0].uri)
        assertEquals("/b", back[1].uri)
        assertEquals("/c", back[2].uri)
    }

    // ============== Edge cases ==============

    @Test
    fun `unicode names in RecentProject survive JSON roundtrip`() {
        val p = RecentProject(
            uri = "/path/数据.csv",
            name = "古生物数据_化石.csv",
            timestamp = 1234567890L,
            nRows = 100,
            nCols = 10,
        )
        val back = RecentProject.fromJson(p.toJson())!!
        assertEquals("/path/数据.csv", back.uri)
        assertEquals("古生物数据_化石.csv", back.name)
    }

    @Test
    fun `zero values are preserved`() {
        val p = RecentProject(uri = "", name = "", timestamp = 0L, nRows = 0, nCols = 0)
        val back = RecentProject.fromJson(p.toJson())!!
        assertEquals("", back.uri)
        assertEquals("", back.name)
        assertEquals(0L, back.timestamp)
        assertEquals(0, back.nRows)
        assertEquals(0, back.nCols)
    }

    @Test
    fun `large timestamp preserved without overflow`() {
        val ts = Long.MAX_VALUE  // 9223372036854775807
        val p = sample(ts = ts)
        val back = RecentProject.fromJson(p.toJson())!!
        assertEquals(ts, back.timestamp)
    }

    @Test
    fun `missing optional fields default to zero or empty`() {
        // 手动构造一个缺少部分字段的 JSON
        val sparse = "{\"uri\":\"/x\",\"name\":\"x\"}"  // 缺 ts/rows/cols
        val back = RecentProject.fromJson(sparse)
        assertNotNull(back)
        assertEquals(0L, back!!.timestamp)
        assertEquals(0, back.nRows)
        assertEquals(0, back.nCols)
    }

    @Test
    fun `listFromJson skips malformed entries without dropping all`() {
        // 第一个 entry 缺引号, 第二个正常
        val json = "[\"broken entry\", \"{\\\"uri\\\":\\\"/ok\\\",\\\"name\\\":\\\"n\\\",\\\"ts\\\":1,\\\"rows\\\":1,\\\"cols\\\":1}\"]"
        val back = RecentProject.listFromJson(json)
        // 第一个 JSON.parse 失败 → fromJson 返 null → mapNotNull 跳过
        assertEquals(1, back.size)
        assertEquals("/ok", back[0].uri)
    }

    // ============== 排序语义 ==============

    @Test
    fun `deduplication is by uri (same path → most recent wins)`() {
        // 模拟 AppRepository.setData 的去重逻辑
        val a1 = sample(uri = "/same", name = "v1", ts = 1000L)
        val a2 = sample(uri = "/same", name = "v2", ts = 2000L)  // 同 uri, 更新
        val b = sample(uri = "/other", name = "b", ts = 1500L)
        // 模拟 setData 的去重 + 前置
        val combined = (listOf(a2) + listOf(a1, b).filter { it.uri != a2.uri }).take(10)
        assertEquals(2, combined.size)
        assertEquals(a2.uri, combined[0].uri)
        assertEquals(a2.name, combined[0].name)  // 最新版本
        assertEquals(b.uri, combined[1].uri)
    }

    @Test
    fun `take 10 limits recent projects list size`() {
        val many = (1..15).map { sample(uri = "/$it", name = "file_$it", ts = it.toLong()) }
        // 模拟 setData: listOf(new) + (existing - new)  → take(10)
        val limited = (listOf(many[14]) + many.dropLast(1).filter { it.uri != many[14].uri }).take(10)
        assertEquals(10, limited.size)
        // 最近插入的 (uri="/15") 在头部
        assertEquals("/15", limited[0].uri)
    }
}
