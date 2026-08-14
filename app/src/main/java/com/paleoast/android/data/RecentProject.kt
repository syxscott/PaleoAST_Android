package com.paleoast.android.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * RecentProject — 最近的导入项目记录
 *
 * 字段:
 *  - uri: 文件路径或 demo 标识 (e.g. "<demo:iris>")
 *  - name: 显示名 (File.name 或 "示例:iris")
 *  - timestamp: 毫秒时间戳, 用于按 recency 排序
 *  - nRows / nCols: 加载时的数据维度 (用于 UI 摘要显示)
 *
 * v0.5.0 持久化改为 JSON, 支持按 timestamp 严格保序 (之前 StringSet 是无序, sortedDescending
 * 实际按 path 字符串排序, 多个同目录项目顺序错乱).
 */
data class RecentProject(
    val uri: String,
    val name: String,
    val timestamp: Long,
    val nRows: Int,
    val nCols: Int,
) {
    /** 序列化为 JSON 对象 (用于 DataStore 持久化) */
    fun toJson(): String = JSONObject().apply {
        put("uri", uri)
        put("name", name)
        put("ts", timestamp)
        put("rows", nRows)
        put("cols", nCols)
    }.toString()

    companion object {
        fun fromJson(s: String): RecentProject? = try {
            val o = JSONObject(s)
            RecentProject(
                uri = o.optString("uri", ""),
                name = o.optString("name", ""),
                timestamp = o.optLong("ts", 0L),
                nRows = o.optInt("rows", 0),
                nCols = o.optInt("cols", 0),
            )
        } catch (e: org.json.JSONException) {
            // JSON 格式损坏 — 跳过单条
            null
        }

        fun listToJson(list: List<RecentProject>): String {
            val arr = JSONArray()
            list.forEach { arr.put(it.toJson()) }
            return arr.toString()
        }

        fun listFromJson(json: String?): List<RecentProject> {
            if (json.isNullOrEmpty()) return emptyList()
            return try {
                val arr = JSONArray(json)
                (0 until arr.length()).mapNotNull { fromJson(arr.optString(it, "")) }
            } catch (e: org.json.JSONException) {
                // 整段 JSON 损坏 — 放弃整个列表
                emptyList()
            }
        }
    }
}
