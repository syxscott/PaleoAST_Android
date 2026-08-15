package com.paleoast.android.data.phylo.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 剪影归属 / 版权信息 (用于 UI 卡片 + 致谢页)
 *
 * Attribution 永远 cache 在本地 (脱离网络也能证明合规).
 *
 * @property authorName       作者名 (贡献者), null 表示匿名 / 公共领域
 * @property license          许可短名 (例如 "CC BY 3.0")
 * @property licenseUrl       许可 URL
 * @property contributorUrl   贡献者主页
 * @property phylopicUrl      剪影 PhyloPic 详情页
 * @property silhouetteUuid   关联剪影 UUID
 * @property cachedAt         cache 时间戳 (epoch millis, 用于 TTL 判断)
 */
@Serializable
data class Attribution(
    @SerialName("authorName") val authorName: String? = null,
    @SerialName("license") val license: String? = null,
    @SerialName("licenseUrl") val licenseUrl: String? = null,
    @SerialName("contributorUrl") val contributorUrl: String? = null,
    @SerialName("phylopicUrl") val phylopicUrl: String? = null,
    @SerialName("silhouetteUuid") val silhouetteUuid: String = "",
    @SerialName("cachedAt") val cachedAt: Long = System.currentTimeMillis(),
) {
    /**
     * 渲染为 attribution 文本 (供 UI / About 致谢页复用)
     *  - 有作者: "Ammonitida silhouette by Jane Doe, CC BY 3.0, via PhyloPic"
     *  - 无作者: "Ammonitida silhouette, CC0 1.0, via PhyloPic"
     *  - 公共领域: "Ammonitida silhouette, Public Domain, via PhyloPic"
     */
    fun formatAttribution(taxonName: String? = null): String {
        val subject = taxonName?.takeIf { it.isNotBlank() }?.let { "$it silhouette" } ?: "Silhouette"
        val parts = mutableListOf<String>()
        authorName?.takeIf { it.isNotBlank() }?.let { parts.add("by $it") }
        license?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
        parts.add("via PhyloPic")
        return "$subject ${parts.joinToString(", ")}"
    }

    /** 简短的 license 短名 (UI chip 用) */
    val shortLicense: String
        get() = when (license?.uppercase()) {
            "CC0 1.0", "CC0" -> "CC0"
            "PUBLIC DOMAIN" -> "Public Domain"
            "CC BY 3.0" -> "CC BY 3.0"
            "CC BY-SA 3.0" -> "CC BY-SA 3.0"
            "CC BY 4.0" -> "CC BY 4.0"
            "CC BY-SA 4.0" -> "CC BY-SA 4.0"
            null, "" -> "Unknown"
            else -> license!!
        }

    companion object {
        /** 从 SilhouetteImage 构造 Attribution */
        fun fromImage(image: SilhouetteImage): Attribution = Attribution(
            authorName = image.contributor,
            license = image.license,
            licenseUrl = image.licenseUrl,
            contributorUrl = image.contributorUrl,
            phylopicUrl = image.phylopicUrl,
            silhouetteUuid = image.uuid,
        )
    }
}
