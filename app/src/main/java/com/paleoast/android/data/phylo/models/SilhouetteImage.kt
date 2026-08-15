package com.paleoast.android.data.phylo.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * PhyloPic 剪影图像元数据 (PhyloPic API v2 `/images/{uuid}` 响应子集)
 *
 * 完整数据通过 PhyloPicApi.getImage() 拉取; 这里只关心 UI 渲染 + 版权合规所需字段.
 *
 * 字段命名严格遵循 PhyloPic v2 文档:
 *  http://api-docs.phylopic.org/v2/index.html
 *
 * @property uuid         剪影 UUID
 * @property svgUrl       矢量图源 URL (通过 `/images/{uuid}/thumbnail` 拿 SVG / PNG 二进制)
 * @property contributor  贡献者 (画师) 名称 — 可能为 null (公共领域剪影)
 * @property license      许可短码 (例如 "CC BY 3.0" / "CC0 1.0" / "Public Domain")
 * @property licenseUrl   许可详情 URL
 * @property contributorUrl 贡献者 PhyloPic 主页 URL
 * @property phylopicUrl  剪影 PhyloPic 详情页 URL (用于 attribution 跳转)
 * @property hostPage     原始图片托管 URL
 */
@Serializable
data class SilhouetteImage(
    @SerialName("uuid") val uuid: String,
    @SerialName("svgUrl") val svgUrl: String? = null,
    @SerialName("thumbnailUrl") val thumbnailUrl: String? = null,
    @SerialName("contributor") val contributor: String? = null,
    @SerialName("license") val license: String? = null,
    @SerialName("licenseUrl") val licenseUrl: String? = null,
    @SerialName("contributorUrl") val contributorUrl: String? = null,
    @SerialName("phylopicUrl") val phylopicUrl: String? = null,
    @SerialName("hostPage") val hostPage: String? = null,
) {
    /** 是否在 user 允许的 license 列表内 (默认: 全部 CC 协议) */
    fun isAllowed(allowedLicenses: Set<String>): Boolean {
        val norm = license?.lowercase()?.trim() ?: return false
        return allowedLicenses.any { it.lowercase() in norm }
    }

    /** 是否有完整 attribution (作者 + 许可) */
    val hasAttribution: Boolean
        get() = !contributor.isNullOrBlank() && !license.isNullOrBlank()
}
