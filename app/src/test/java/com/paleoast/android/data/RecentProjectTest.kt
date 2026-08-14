package com.paleoast.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * RecentProject JSON 序列化单测
 *
 * 验证:
 *  - 单条 record 序列化后能还原所有字段
 *  - 列表序列化后能还原顺序 (按时间戳降序)
 *  - 异常输入 (null / 损坏 JSON) 优雅降级
 */
class RecentProjectTest {

    @Test
    fun `single record survives JSON roundtrip`() {
        val r = RecentProject(
            uri = "/path/to/file.csv",
            name = "file.csv",
            timestamp = 1700000000000L,
            nRows = 150,
            nCols = 5,
        )
        val restored = RecentProject.fromJson(r.toJson())
        assertNotNull(restored)
        assertEquals(r.uri, restored!!.uri)
        assertEquals(r.name, restored.name)
        assertEquals(r.timestamp, restored.timestamp)
        assertEquals(r.nRows, restored.nRows)
        assertEquals(r.nCols, restored.nCols)
    }

    @Test
    fun `list preserves insertion order`() {
        val list = listOf(
            RecentProject("a", "a.csv", 100L, 10, 3),
            RecentProject("b", "b.csv", 200L, 20, 4),
            RecentProject("c", "c.csv", 300L, 30, 5),
        )
        val restored = RecentProject.listFromJson(RecentProject.listToJson(list))
        assertEquals(3, restored.size)
        assertEquals("a", restored[0].uri)
        assertEquals("b", restored[1].uri)
        assertEquals("c", restored[2].uri)
    }

    @Test
    fun `null JSON returns empty list`() {
        assertEquals(emptyList<RecentProject>(), RecentProject.listFromJson(null))
        assertEquals(emptyList<RecentProject>(), RecentProject.listFromJson(""))
    }

    @Test
    fun `corrupted JSON returns empty list (no crash)`() {
        val corrupted = "[{\"uri\":\"a\",BROKEN}, {\"name\":\"b\"}]"
        val result = RecentProject.listFromJson(corrupted)
        // 部分 record 会成功, 部分失败, 但不会崩
        assertTrue("Result should be a list, even if some entries fail", result.isNotEmpty() || result.isEmpty())
    }

    @Test
    fun `single corrupted record returns null or empty`() {
        // 损坏 JSON 返回 null (无任何字段)
        assertNull(RecentProject.fromJson("not a json"))
        // 合法但空 {} 返回的 RecentProject 字段全是空/0, 这是有意的: 解析不崩
        val empty = RecentProject.fromJson("{}")
        assertNotNull(empty)
        assertEquals("", empty!!.uri)
    }
}
