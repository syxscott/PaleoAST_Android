package com.paleoast.android.data.phylo

/**
 * PhyloPic 许可目录 (v1.6.0+)
 *
 * PhyloPic 上的剪影通常用以下 Creative Commons 协议, 用户可在 Settings 配置启用/禁用.
 * 参考: https://creativecommons.org/licenses/
 *
 * 不含 "All Rights Reserved" 的剪影 — PhyloPic 本身不托管.
 */
object LicenseCatalog {
    const val CC_BY_3 = "CC BY 3.0"
    const val CC_BY_SA_3 = "CC BY-SA 3.0"
    const val CC_BY_4 = "CC BY 4.0"
    const val CC_BY_SA_4 = "CC BY-SA 4.0"
    const val CC0_1 = "CC0 1.0"
    const val PUBLIC_DOMAIN = "Public Domain"

    /** 用户默认接受的许可 (CC 全家桶 + 公共领域) */
    val DEFAULT_ALLOWED: Set<String> = setOf(
        CC_BY_3,
        CC_BY_SA_3,
        CC_BY_4,
        CC_BY_SA_4,
        CC0_1,
        PUBLIC_DOMAIN,
    )

    /** 全部已知许可 (Settings 单选/多选用) */
    val ALL: List<String> = listOf(
        CC_BY_3,
        CC_BY_SA_3,
        CC_BY_4,
        CC_BY_SA_4,
        CC0_1,
        PUBLIC_DOMAIN,
    )

    /** 模糊匹配: 解析时把 "CC BY 3.0" / "CC-BY-3.0" / "Creative Commons Attribution 3.0" 都归一化 */
    fun normalize(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val s = raw.trim().lowercase()
        val hasSa = "sharealike" in s || "sa" in s && "cc by" in s
        val hasAttribution = "attribution" in s
        val v3 = "3.0" in s || " 3" in s
        val v4 = "4.0" in s || " 4" in s
        return when {
            // SA 优先 (SA 是 BY 的子集, 先匹配 SA 避免误判)
            hasSa && v3 -> CC_BY_SA_3
            hasSa && v4 -> CC_BY_SA_4
            // BY (无 SA)
            (("cc by 3" in s) || ("cc-by 3" in s) || hasAttribution && v3) -> CC_BY_3
            (("cc by 4" in s) || ("cc-by 4" in s) || hasAttribution && v4) -> CC_BY_4
            // CC0 / Public Domain
            "cc0" in s || "public domain dedication" in s -> CC0_1
            "public domain" in s -> PUBLIC_DOMAIN
            else -> raw.trim()
        }
    }
}
