package com.paleoast.android.data.phylo

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * PhyloPic 用户配置 (v1.6.0+)
 *
 * 持久化在 DataStore Preferences (`paleoast_prefs`), JSON 字符串存储.
 * 字段:
 *  - enabled: 是否启用网络下载 (默认 false, 即保持 "100% 离线" 行为)
 *  - allowedLicenses: 允许的许可列表 (默认 CC 全家桶 + 公共领域)
 *  - cacheSizeMB: cache 目录大小上限 (默认 100 MB)
 *  - lastSyncAt: 上次成功同步时间戳 (epoch millis), 仅用于 Settings 展示
 *
 * 用户首次进入 Settings → 高级 → PhyloPic 时, 把 `enabled` 设为 true.
 */
@Serializable
data class PhyloPicConfig(
    @SerialName("enabled") val enabled: Boolean = false,
    @SerialName("allowedLicenses") val allowedLicenses: Set<String> = LicenseCatalog.DEFAULT_ALLOWED,
    @SerialName("cacheSizeMB") val cacheSizeMB: Int = 100,
    @SerialName("lastSyncAt") val lastSyncAt: Long = 0L,
) {
    /** cache 上限字节数 */
    val cacheSizeBytes: Long get() = cacheSizeMB.toLong() * 1024L * 1024L

    /** 用于 UI 的"上次同步"显示文本 (相对时间) */
    fun lastSyncRelative(now: Long = System.currentTimeMillis()): String {
        if (lastSyncAt <= 0L) return "—"
        val delta = now - lastSyncAt
        val mins = delta / 60_000
        return when {
            mins < 1 -> "刚刚"
            mins < 60 -> "$mins 分钟前"
            mins < 24 * 60 -> "${mins / 60} 小时前"
            else -> "${mins / (24 * 60)} 天前"
        }
    }

    companion object {
        /** 默认配置: 关闭网络, 100 MB cache */
        val DEFAULT: PhyloPicConfig = PhyloPicConfig()

        /** 把 config 转成 DataStore 用的 JSON 字符串 */
        fun toJson(config: PhyloPicConfig): String = kotlinx.serialization.json.Json.encodeToString(
            kotlinx.serialization.serializer(), config
        )

        /** 从 DataStore 读出的 JSON 字符串反序列化为 config, 失败 fallback 到默认 */
        fun fromJson(raw: String?): PhyloPicConfig {
            if (raw.isNullOrBlank()) return DEFAULT
            return try {
                kotlinx.serialization.json.Json {
                    ignoreUnknownKeys = true
                    isLenient = true
                }.decodeFromString(kotlinx.serialization.serializer<PhyloPicConfig>(), raw)
            } catch (_: Throwable) {
                DEFAULT
            }
        }
    }
}
