package com.paleoast.android.data.phylo

import com.paleoast.android.data.phylo.models.Attribution
import com.paleoast.android.data.phylo.models.Node
import com.paleoast.android.data.phylo.models.SilhouetteImage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * PhyloPic 公共 API 客户端 (v1.6.0+)
 *
 * 设计目标:
 *  - 单文件, 零反射, 测试友好 (OkHttp 可被 MockWebServer 替换)
 *  - 手动 JSON 解析 (PhyloPic v2 响应是 HAL+JSON: 顶层 `_links` + `uuid` 平铺字段)
 *  - 失败: 抛 [PhyloPicApiException], 由 Repository 转换为 Result.failure
 *
 * 端点:
 *  - GET https://api.phylopic.org/nodes?filter_name={taxon}
 *  - GET https://api.phylopic.org/nodes/{node_uuid}?embed=silhouettes
 *  - GET https://api.phylopic.org/images/{image_uuid}
 *  - GET https://api.phylopic.org/images/{image_uuid}/thumbnail?width=256
 *  - GET https://api.phylopic.org/contributor/{contributor_uuid}
 *
 * 文档: http://api-docs.phylopic.org/v2/
 */
class PhyloPicApi(
    private val client: OkHttpClient = defaultClient(),
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val userAgent: String = DEFAULT_USER_AGENT,
) {

    /**
     * 搜索 taxon 节点 (按名字模糊匹配)
     *
     * @return 命中节点列表 (按 PhyloPic 排序: exact match > prefix > contain)
     */
    fun searchNode(name: String): List<Node> {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return emptyList()
        val url = "$baseUrl/nodes".toHttpUrl().newBuilder()
            .addQueryParameter("filter_name", trimmed)
            .addQueryParameter("page", "0")
            .addQueryParameter("per_page", "10")
            .build()
        val body = executeForBody(url)
        val arr = body["_embedded"]?.jsonObject?.get("nodes")?.jsonArray ?: return emptyList()
        return arr.mapNotNull { (it as? JsonObject)?.tryNode() }
    }

    /**
     * 获取节点详情 (含 silhouette 关联)
     */
    fun getNode(nodeUuid: String): Node? {
        if (nodeUuid.isBlank()) return null
        val url = "$baseUrl/nodes/$nodeUuid".toHttpUrl().newBuilder()
            .addQueryParameter("embed", "silhouettes")
            .build()
        return try {
            val body = executeForBody(url)
            body.tryNode()
        } catch (_: PhyloPicApiException) {
            null
        }
    }

    /**
     * 获取剪影元数据
     */
    fun getImage(imageUuid: String): SilhouetteImage? {
        if (imageUuid.isBlank()) return null
        val url = "$baseUrl/images/$imageUuid".toHttpUrl()
        return try {
            val body = executeForBody(url)
            body.trySilhouetteImage()
        } catch (_: PhyloPicApiException) {
            null
        }
    }

    /**
     * 下载剪影 SVG / PNG 二进制 (缩略图)
     *
     * @param imageUuid  剪影 UUID
     * @param widthPx    缩略图宽度 (默认 256, PhyloPic 推荐 64-1024)
     * @return 二进制字节, 失败抛异常
     */
    @Throws(PhyloPicApiException::class)
    fun downloadThumbnail(imageUuid: String, widthPx: Int = 256): ByteArray {
        if (imageUuid.isBlank()) throw PhyloPicApiException("imageUuid is blank")
        val url = "$baseUrl/images/$imageUuid/thumbnail".toHttpUrl().newBuilder()
            .addQueryParameter("width", widthPx.toString())
            .build()
        val request = Request.Builder().url(url).header("User-Agent", userAgent).build()
        return try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw PhyloPicApiException("HTTP ${response.code} for $url")
                }
                response.body?.bytes() ?: throw PhyloPicApiException("Empty body for $url")
            }
        } catch (e: IOException) {
            throw PhyloPicApiException("Network error: ${e.message}", e)
        }
    }

    /**
     * 从剪影元数据派生 [Attribution]
     */
    fun getAttribution(imageUuid: String): Attribution? {
        val image = getImage(imageUuid) ?: return null
        return Attribution.fromImage(image)
    }

    // ===== 内部工具 =====

    /**
     * 发起 GET 请求并把 body 解析为顶层 JSON object
     */
    @Throws(PhyloPicApiException::class)
    private fun executeForBody(url: okhttp3.HttpUrl): JsonObject {
        val request = Request.Builder().url(url).header("User-Agent", userAgent).build()
        return try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw PhyloPicApiException("HTTP ${response.code} for $url")
                }
                val body = response.body?.string() ?: throw PhyloPicApiException("Empty body for $url")
                val json = Json.parseToJsonElement(body)
                when {
                    json is JsonObject -> json
                    json is JsonArray -> {
                        // PhyloPic 有时把单元素结果包成数组 (罕见), 包成 object
                        JsonObject(mapOf("array" to json))
                    }
                    else -> throw PhyloPicApiException("Unexpected JSON shape for $url")
                }
            }
        } catch (e: PhyloPicApiException) {
            throw e
        } catch (e: IOException) {
            throw PhyloPicApiException("Network error: ${e.message}", e)
        } catch (e: Throwable) {
            throw PhyloPicApiException("Parse error: ${e.message}", e)
        }
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://api.phylopic.org"
        const val DEFAULT_USER_AGENT = "PaleoAST-Android/1.6.0 (https://github.com/MiniMax719030/PaleoAST)"

        /** 默认 OkHttp client: 10s 连接, 15s 读, 30s 写. 单例足够, PhyloPic 不并发. */
        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}

/**
 * PhyloPic API 异常 — 业务层捕获后转 [Result.failure]
 */
class PhyloPicApiException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

// ===== 顶层 JSON 解析扩展 (PhyloPic HAL+JSON 响应) =====

internal fun kotlinx.serialization.json.JsonElement?.stringOrNull(): String? =
    (this as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotEmpty() }

internal fun JsonObject.tryNode(): Node? {
    val uuid = this["uuid"]?.stringOrNull() ?: return null
    val name = this["names"]?.jsonObject?.get("canonical")?.stringOrNull()
        ?: this["names"]?.jsonObject?.values?.firstOrNull()?.stringOrNull()
    val rank = this["rank"]?.stringOrNull()
    val canonicalName = this["names"]?.jsonObject?.get("canonical")?.stringOrNull()
    val silhouetteLinks: List<String> = this["_links"]?.jsonObject?.get("silhouettes")?.jsonArray
        ?.mapNotNull { it.linkUuid() }
        ?: emptyList()
    return Node(
        uuid = uuid,
        name = name,
        taxonRank = rank,
        canonicalName = canonicalName,
        silhouettes = silhouetteLinks,
    )
}

internal fun JsonObject.trySilhouetteImage(): SilhouetteImage? {
    val uuid = this["uuid"]?.stringOrNull() ?: return null
    val license = LicenseCatalog.normalize(this["license"]?.stringOrNull())
    val contributor = this["contributor"]?.jsonObject?.get("title")?.stringOrNull()
        ?: this["contributor"]?.stringOrNull()
    val contributorUrl = this["_links"]?.jsonObject?.get("contributor")?.jsonObject
        ?.get("href")?.stringOrNull()
    val phylopicUrl = this["_links"]?.jsonObject?.get("self")?.jsonObject
        ?.get("href")?.stringOrNull()
    val svgUrl = this["_links"]?.jsonObject?.get("thumbnail")?.jsonObject
        ?.get("href")?.stringOrNull()
        ?: phylopicUrl
    val hostPage = this["_links"]?.jsonObject?.get("host")?.jsonObject
        ?.get("href")?.stringOrNull()
    val licenseUrl = license?.let { licenseUrlFor(it) }
    return SilhouetteImage(
        uuid = uuid,
        svgUrl = svgUrl,
        thumbnailUrl = svgUrl,
        contributor = contributor,
        license = license,
        licenseUrl = licenseUrl,
        contributorUrl = contributorUrl,
        phylopicUrl = phylopicUrl,
        hostPage = hostPage,
    )
}

private fun kotlinx.serialization.json.JsonElement.linkUuid(): String? = when (this) {
    is JsonPrimitive -> contentOrNull
    is JsonObject -> this["href"]?.stringOrNull()?.substringAfterLast('/')
    else -> null
}

private fun licenseUrlFor(license: String): String = when (license) {
    LicenseCatalog.CC_BY_3 -> "https://creativecommons.org/licenses/by/3.0/"
    LicenseCatalog.CC_BY_SA_3 -> "https://creativecommons.org/licenses/by-sa/3.0/"
    LicenseCatalog.CC_BY_4 -> "https://creativecommons.org/licenses/by/4.0/"
    LicenseCatalog.CC_BY_SA_4 -> "https://creativecommons.org/licenses/by-sa/4.0/"
    LicenseCatalog.CC0_1 -> "https://creativecommons.org/publicdomain/zero/1.0/"
    LicenseCatalog.PUBLIC_DOMAIN -> "https://en.wikipedia.org/wiki/Public_domain"
    else -> "https://creativecommons.org/"
}
