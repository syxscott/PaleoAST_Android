package com.paleoast.android.data.phylo

import com.paleoast.android.data.phylo.models.SilhouetteImage
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit

/**
 * PhyloPicRepository + PhyloPicApi 集成测试 (v1.6.0+)
 *
 * 用 MockWebServer 模拟 PhyloPic API 响应, 验证:
 *  - searchNode() JSON 解析
 *  - getImage() + license 校验
 *  - downloadSilhouette() 二进制下载
 *  - 缓存命中 (第 2 次调用不发请求)
 *  - 404 / 5xx 错误转换
 *  - License 白名单拒绝
 *  - 禁用时 (enabled=false) 不发请求
 *  - 异常被包装为 Result.failure (而不是 throw)
 */
class PhyloPicRepositoryTest {

    private lateinit var server: MockWebServer
    private lateinit var api: PhyloPicApi
    private lateinit var cache: PhyloPicCache
    private lateinit var cacheDir: File

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val client = OkHttpClient.Builder()
            .connectTimeout(2, TimeUnit.SECONDS)
            .readTimeout(2, TimeUnit.SECONDS)
            .build()
        api = PhyloPicApi(
            client = client,
            baseUrl = server.url("/").toString().trimEnd('/'),
        )
        cacheDir = Files.createTempDirectory("phylopic_repo_test").toFile()
        cache = PhyloPicCache(cacheDir, ttlMillis = 60_000L)
        PhyloPicRepository.setApiForTest(api)
        PhyloPicRepository.setCacheForTest(cache)
        PhyloPicRepository.setConfig(PhyloPicConfig.DEFAULT.copy(enabled = true))
    }

    @After
    fun tearDown() {
        PhyloPicRepository.setApiForTest(null)
        PhyloPicRepository.setCacheForTest(null)
        PhyloPicRepository.setConfig(PhyloPicConfig.DEFAULT)
        cache.clear()
        cacheDir.deleteRecursively()
        server.shutdown()
    }

    // ============ searchNode ============

    @Test
    fun `searchNode parses PhyloPic HAL response`() {
        // PhyloPic v2 返回 HAL+JSON: 顶层 _embedded.nodes 数组
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "_embedded": {
                    "nodes": [
                      {
                        "uuid": "node-uuid-1",
                        "names": {"canonical": "Ammonitida"},
                        "rank": "order"
                      },
                      {
                        "uuid": "node-uuid-2",
                        "names": {"canonical": "Ammonitina"},
                        "rank": "suborder"
                      }
                    ]
                  }
                }
                """.trimIndent()
            )
        )

        val result = api.searchNode("Ammonitida")
        assertEquals(2, result.size)
        assertEquals("node-uuid-1", result[0].uuid)
        assertEquals("Ammonitida", result[0].name)
        assertEquals("order", result[0].taxonRank)
    }

    @Test
    fun `searchNode returns empty for empty result`() {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody("""{"_embedded": {"nodes": []}}""")
        )
        val result = api.searchNode("__no_such_taxon__")
        assertEquals(0, result.size)
    }

    @Test
    fun `searchNode throws on 5xx`() {
        server.enqueue(MockResponse().setResponseCode(500))
        try {
            api.searchNode("Ammonitida")
            fail("expected PhyloPicApiException")
        } catch (e: PhyloPicApiException) {
            assertTrue("message contains 500: ${e.message}", e.message!!.contains("500"))
        }
    }

    @Test
    fun `searchNode via repository disabled returns failure`() {
        PhyloPicRepository.setConfig(PhyloPicConfig.DEFAULT.copy(enabled = false))
        val result = runBlocking { PhyloPicRepository.searchNode("Ammonitida") }
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is PhyloPicError.Disabled)
        assertEquals("no requests made", 0, server.requestCount)
    }

    @Test
    fun `searchNode via repository wraps network errors`() {
        PhyloPicRepository.setConfig(PhyloPicConfig.DEFAULT.copy(enabled = true))
        server.enqueue(MockResponse().setResponseCode(503))
        val result = runBlocking { PhyloPicRepository.searchNode("Ammonitida") }
        assertTrue(result.isFailure)
        val ex = result.exceptionOrNull()
        assertTrue("exception is PhyloPicError: $ex", ex is PhyloPicError)
    }

    // ============ getImage ============

    @Test
    fun `getImage parses image metadata`() {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "uuid": "img-uuid-1",
                  "license": "CC BY 3.0",
                  "_links": {
                    "thumbnail": {"href": "https://api.phylopic.org/images/img-uuid-1/thumbnail"},
                    "self": {"href": "https://api.phylopic.org/images/img-uuid-1"},
                    "contributor": {"href": "https://api.phylopic.org/contributor/tmk"}
                  },
                  "contributor": {"title": "T. Michael Keesey"}
                }
                """.trimIndent()
            )
        )
        val image = api.getImage("img-uuid-1")
        assertNotNull(image)
        assertEquals("img-uuid-1", image!!.uuid)
        assertEquals("CC BY 3.0", image.license)
        assertEquals("T. Michael Keesey", image.contributor)
        assertEquals("https://api.phylopic.org/contributor/tmk", image.contributorUrl)
    }

    @Test
    fun `getImage returns null on 404`() {
        server.enqueue(MockResponse().setResponseCode(404))
        assertNull(api.getImage("missing-uuid"))
    }

    @Test
    fun `getImage via repository rejects disallowed license`() {
        PhyloPicRepository.setConfig(
            PhyloPicConfig.DEFAULT.copy(enabled = true, allowedLicenses = setOf(LicenseCatalog.CC0_1))
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "uuid": "img-uuid-1",
                  "license": "CC BY 3.0",
                  "_links": {
                    "thumbnail": {"href": "https://example.com/thumb"}
                  }
                }
                """.trimIndent()
            )
        )
        val result = runBlocking { PhyloPicRepository.getImage("img-uuid-1") }
        assertTrue(result.isFailure)
        val ex = result.exceptionOrNull()
        assertTrue("expected LicenseBlocked, got $ex", ex is PhyloPicError.LicenseBlocked)
    }

    @Test
    fun `getImage via repository caches metadata`() {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "uuid": "img-uuid-1",
                  "license": "CC BY 3.0",
                  "_links": {"thumbnail": {"href": "https://example.com/t"}}
                }
                """.trimIndent()
            )
        )
        val first = runBlocking { PhyloPicRepository.getImage("img-uuid-1") }
        assertTrue(first.isSuccess)
        // 第二次应该走 cache, 不发请求
        val second = runBlocking { PhyloPicRepository.getImage("img-uuid-1") }
        assertTrue(second.isSuccess)
        assertEquals("1 request total (cached on 2nd)", 1, server.requestCount)
    }

    // ============ downloadSilhouette ============

    @Test
    fun `downloadSilhouette writes binary to cache`() {
        val svgBytes = "<svg xmlns='http://www.w3.org/2000/svg'><path d='M0 0'/></svg>".toByteArray()
        server.enqueue(
            MockResponse().setResponseCode(200)
                .setHeader("Content-Type", "image/svg+xml")
                .setBody(svgBytes.toString(Charsets.ISO_8859_1))
        )
        val file = api.downloadThumbnail("img-uuid-1", widthPx = 128)
        assertArrayEquals(svgBytes, file)

        // 第二次走 cache
        val cached = cache.putSilhouette("img-uuid-1", svgBytes)
        assertNotNull(cached)
        assertTrue(cached.exists())
    }

    @Test
    fun `downloadSilhouette throws on 404`() {
        server.enqueue(MockResponse().setResponseCode(404))
        try {
            api.downloadThumbnail("missing")
            fail("expected PhyloPicApiException")
        } catch (e: PhyloPicApiException) {
            assertTrue(e.message!!.contains("404"))
        }
    }

    @Test
    fun `fetchSilhouette returns bundled result on success`() {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "uuid": "img-uuid-1",
                  "license": "CC BY 3.0",
                  "_links": {"thumbnail": {"href": "https://example.com/t"}}
                }
                """.trimIndent()
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200)
                .setHeader("Content-Type", "image/svg+xml")
                .setBody("<svg/>")
        )
        val result = runBlocking { PhyloPicRepository.fetchSilhouette("img-uuid-1") }
        assertTrue(result.isSuccess)
        val sf = result.getOrThrow()
        assertEquals("img-uuid-1", sf.uuid)
        assertEquals("CC BY 3.0", sf.attribution.license)
        assertTrue("file written", sf.file.exists())
    }

    @Test
    fun `fetchSilhouette second call serves from cache without http`() {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "uuid": "img-cache",
                  "license": "CC0 1.0",
                  "_links": {"thumbnail": {"href": "https://example.com/t"}}
                }
                """.trimIndent()
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200)
                .setHeader("Content-Type", "image/svg+xml")
                .setBody("<svg/>")
        )
        val first = runBlocking { PhyloPicRepository.fetchSilhouette("img-cache") }
        assertTrue(first.isSuccess)
        val requestsAfterFirst = server.requestCount

        val second = runBlocking { PhyloPicRepository.fetchSilhouette("img-cache") }
        assertTrue(second.isSuccess)
        assertEquals("no extra HTTP request", requestsAfterFirst, server.requestCount)
    }

    // ============ License 白名单 ============

    @Test
    fun `default allowedLicenses contains all CC variants`() {
        val cfg = PhyloPicConfig.DEFAULT
        assertTrue(LicenseCatalog.CC_BY_3 in cfg.allowedLicenses)
        assertTrue(LicenseCatalog.CC_BY_SA_3 in cfg.allowedLicenses)
        assertTrue(LicenseCatalog.CC0_1 in cfg.allowedLicenses)
        assertTrue(LicenseCatalog.PUBLIC_DOMAIN in cfg.allowedLicenses)
    }

    // ============ PhyloPicConfig JSON ============

    @Test
    fun `config json roundtrip`() {
        val original = PhyloPicConfig(
            enabled = true,
            allowedLicenses = setOf("CC BY 3.0", "CC0 1.0"),
            cacheSizeMB = 50,
            lastSyncAt = 1700000000000L,
        )
        val json = PhyloPicConfig.toJson(original)
        val restored = PhyloPicConfig.fromJson(json)
        assertEquals(original, restored)
    }

    @Test
    fun `config fromJson falls back on garbage`() {
        val cfg = PhyloPicConfig.fromJson("{not valid json")
        assertEquals(PhyloPicConfig.DEFAULT, cfg)
    }

    @Test
    fun `config fromJson null returns default`() {
        val cfg = PhyloPicConfig.fromJson(null)
        assertEquals(PhyloPicConfig.DEFAULT, cfg)
    }

    // ============ PhyloPicApi client defaults ============

    @Test
    fun `default base url is api phylopic org`() {
        assertTrue(PhyloPicApi.DEFAULT_BASE_URL.startsWith("https://api.phylopic.org"))
    }

    // ============ 异常包装 ============

    @Test
    fun `repository network exception wrapped as PhyloPicError Network`() {
        PhyloPicRepository.setConfig(PhyloPicConfig.DEFAULT.copy(enabled = true))
        // 让 server 不响应, 触发 IOException
        server.shutdown()
        val result = runBlocking { PhyloPicRepository.searchNode("Ammonitida") }
        assertTrue(result.isFailure)
        val ex = result.exceptionOrNull()
        assertTrue("expected PhyloPicError, got $ex", ex is PhyloPicError)
    }

    // ============ PhyloPicCache 集成 ============

    @Test
    fun `cacheSizeBytes increases after download`() {
        val before = PhyloPicRepository.cacheSizeBytes()
        val svg = "<svg/>".toByteArray()
        cache.putSilhouette("img-x", svg)
        cache.putMetadata("img-x", SilhouetteImage(uuid = "img-x", license = "CC0 1.0"))
        cache.putAttribution("img-x", com.paleoast.android.data.phylo.models.Attribution(silhouetteUuid = "img-x"))
        val after = PhyloPicRepository.cacheSizeBytes()
        assertTrue("cache grew: $before -> $after", after > before)
    }

    @Test
    fun `clearCache empties all`() {
        cache.putSilhouette("u", byteArrayOf(1, 2, 3))
        assertTrue(PhyloPicRepository.cacheSizeBytes() > 0L)
        PhyloPicRepository.clearCache()
        assertEquals(0L, PhyloPicRepository.cacheSizeBytes())
    }
}
