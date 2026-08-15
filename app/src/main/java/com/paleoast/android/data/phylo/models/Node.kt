package com.paleoast.android.data.phylo.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * PhyloPic 节点 (PhyloPic API v2 `/nodes` 端点响应子集)
 *
 * 表示一个分类学节点 (例如: "Ammonoidea" / "Ammonitida" / "Dinosauria").
 * PhyloPic API 通过节点的 `silhouettes` 关联关系反查可用剪影.
 *
 * 字段命名严格遵循 PhyloPic v2 文档:
 *  http://api-docs.phylopic.org/v2/index.html
 *
 * @property uuid          节点唯一 ID (例如 "e4f5d1ab-...")
 * @property name          分类名 (例如 "Ammonitida")
 * @property taxonRank     分类等级 (例如 "order" / "genus" / "species" / null)
 * @property canonicalName 标准名称 (PhyloPic 返回, 可能为 null)
 * @property silhouettes   关联的剪影 UUID 列表 (PhyloPic API 的 resolved links)
 */
@Serializable
data class Node(
    @SerialName("uuid") val uuid: String,
    @SerialName("name") val name: String? = null,
    @SerialName("rank") val taxonRank: String? = null,
    @SerialName("canonicalName") val canonicalName: String? = null,
    @SerialName("silhouettes") val silhouettes: List<String> = emptyList(),
)
