package com.paleoast.android.data.phylo

import com.paleoast.android.data.phylo.models.Attribution
import com.paleoast.android.data.phylo.models.SilhouetteImage
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * PhyloPicCache 单元测试 (v1.6.0+)
 *
 * 覆盖:
 *  - 写入 / 读取 SVG 二进制
 *  - 写入 / 读取元数据 (SilhouetteImage)
 *  - 写入 / 读取 attribution
 *  - cache 目录 / 子目录自动创建
 *  - 大小统计
 *  - 清空 cache
 *  - TTL 过期 (用真实 File.lastModified 注入)
 *  - 路径注入防御 (safeName)
 *  - 文件名 namespace 独立 (不同 uuid 不冲突)
 */
class PhyloPicCacheTest {

    private lateinit var tempDir: File
    private lateinit var cache: PhyloPicCache

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("phylopic_cache_test").toFile()
        // 用很短的 TTL (1s) 方便测试过期逻辑
        cache = PhyloPicCache(tempDir, ttlMillis = 1_000L)
    }

    @After
    fun tearDown() {
        cache.clear()
        tempDir.deleteRecursively()
    }

    // ============ 基础读写 ============

    @Test
    fun `put and get silhouette svg`() {
        val bytes = "<svg>test</svg>".toByteArray()
        val file = cache.putSilhouette("uuid-1", bytes)
        assertTrue("file exists: ${file.absolutePath}", file.exists())
        val read = cache.getSilhouette("uuid-1")
        assertNotNull(read)
        assertArrayEquals(bytes, read!!.readBytes())
    }

    @Test
    fun `getSilhouette returns null when missing`() {
        assertNull(cache.getSilhouette("non-existent"))
    }

    @Test
    fun `contains returns true for cached silhouettes`() {
        cache.putSilhouette("uuid-1", byteArrayOf(1, 2, 3))
        assertTrue(cache.contains("uuid-1"))
        assertFalse(cache.contains("uuid-2"))
    }

    @Test
    fun `overwrite silhouette`() {
        cache.putSilhouette("uuid-1", byteArrayOf(1, 2, 3))
        cache.putSilhouette("uuid-1", byteArrayOf(4, 5, 6, 7))
        val read = cache.getSilhouette("uuid-1")!!
        assertArrayEquals(byteArrayOf(4, 5, 6, 7), read.readBytes())
    }

    // ============ 元数据 ============

    @Test
    fun `put and get metadata`() {
        val image = SilhouetteImage(
            uuid = "uuid-2",
            contributor = "Jane",
            license = "CC BY 3.0",
            svgUrl = "https://api.phylopic.org/images/uuid-2/thumbnail",
        )
        cache.putMetadata("uuid-2", image)
        val restored = cache.getMetadata("uuid-2")
        assertNotNull(restored)
        assertEquals("uuid-2", restored!!.uuid)
        assertEquals("Jane", restored.contributor)
        assertEquals("CC BY 3.0", restored.license)
        assertEquals("https://api.phylopic.org/images/uuid-2/thumbnail", restored.svgUrl)
    }

    @Test
    fun `getMetadata returns null when missing`() {
        assertNull(cache.getMetadata("non-existent"))
    }

    // ============ Attribution ============

    @Test
    fun `put and get attribution`() {
        val attr = Attribution(
            authorName = "T. Michael Keesey",
            license = "CC BY 3.0",
            licenseUrl = "https://creativecommons.org/licenses/by/3.0/",
            silhouetteUuid = "uuid-3",
            cachedAt = 1700000000000L,
        )
        cache.putAttribution("uuid-3", attr)
        val restored = cache.getAttribution("uuid-3")
        assertNotNull(restored)
        assertEquals("T. Michael Keesey", restored!!.authorName)
        assertEquals("CC BY 3.0", restored.license)
        assertEquals(1700000000000L, restored.cachedAt)
    }

    // ============ 目录结构 ============

    @Test
    fun `subdirectories created on init`() {
        assertTrue("cache dir exists", tempDir.exists())
        assertTrue("meta subdir exists", File(tempDir, "meta").exists())
        assertTrue("attribution subdir exists", File(tempDir, "attribution").exists())
    }

    @Test
    fun `different uuids do not collide`() {
        cache.putSilhouette("uuid-a", byteArrayOf(1))
        cache.putSilhouette("uuid-b", byteArrayOf(2))
        cache.putMetadata("uuid-a", SilhouetteImage(uuid = "uuid-a", license = "CC0 1.0"))
        cache.putMetadata("uuid-b", SilhouetteImage(uuid = "uuid-b", license = "CC BY 3.0"))
        assertArrayEquals(byteArrayOf(1), cache.getSilhouette("uuid-a")!!.readBytes())
        assertArrayEquals(byteArrayOf(2), cache.getSilhouette("uuid-b")!!.readBytes())
        assertEquals("CC0 1.0", cache.getMetadata("uuid-a")?.license)
        assertEquals("CC BY 3.0", cache.getMetadata("uuid-b")?.license)
    }

    // ============ TTL 过期 ============

    @Test
    fun `expired silhouette is not returned`() {
        val file = cache.putSilhouette("uuid-exp", byteArrayOf(1, 2))
        // 把文件 mtime 改成 5s 前, 超过 TTL (1s)
        file.setLastModified(System.currentTimeMillis() - 5_000L)
        assertNull(cache.getSilhouette("uuid-exp"))
        assertFalse("expired file removed", file.exists())
    }

    @Test
    fun `expired metadata is removed`() {
        cache.putMetadata("uuid-meta", SilhouetteImage(uuid = "uuid-meta", license = "CC0 1.0"))
        val metaFile = File(File(tempDir, "meta"), "uuid-meta.json")
        metaFile.setLastModified(System.currentTimeMillis() - 5_000L)
        assertNull(cache.getMetadata("uuid-meta"))
        assertFalse(metaFile.exists())
    }

    @Test
    fun `evictExpired removes stale files`() {
        cache.putSilhouette("fresh", byteArrayOf(1))
        cache.putSilhouette("stale", byteArrayOf(2))
        val stale = File(tempDir, "stale.svg")
        stale.setLastModified(System.currentTimeMillis() - 5_000L)

        val removed = cache.evictExpired()
        assertTrue("stale file removed", removed >= 1)
        assertTrue(cache.getSilhouette("fresh") != null)
        assertNull(cache.getSilhouette("stale"))
    }

    // ============ 大小 / 清空 ============

    @Test
    fun `currentSizeBytes sums all files`() {
        cache.putSilhouette("u1", ByteArray(100) { 0 })
        cache.putSilhouette("u2", ByteArray(200) { 0 })
        cache.putMetadata("u3", SilhouetteImage(uuid = "u3"))
        val size = cache.currentSizeBytes()
        assertTrue("size at least 300 bytes: $size", size >= 300L)
    }

    @Test
    fun `clear removes all files`() {
        cache.putSilhouette("u1", byteArrayOf(1, 2, 3))
        cache.putMetadata("u2", SilhouetteImage(uuid = "u2"))
        cache.putAttribution("u3", Attribution(silhouetteUuid = "u3"))
        assertTrue(cache.currentSizeBytes() > 0L)
        cache.clear()
        assertEquals(0L, cache.currentSizeBytes())
    }

    // ============ 路径安全 ============

    @Test
    fun `unsafe uuid chars are sanitized`() {
        val file = cache.putSilhouette("../etc/passwd", byteArrayOf(1))
        // 文件名应该不含 '/', '..' 等
        assertFalse("no slashes in name", file.name.contains('/'))
        assertFalse("no parent traversal", file.name.contains(".."))
        assertTrue("file inside cacheDir", file.absolutePath.startsWith(tempDir.absolutePath))
    }

    @Test
    fun `getSilhouette with sanitized lookup still works`() {
        cache.putSilhouette("abc/123", byteArrayOf(7, 8, 9))
        // 用相同的不安全字符查找, 应能命中 (因为 put 也 sanitize 了)
        val read = cache.getSilhouette("abc/123")
        assertNotNull(read)
        assertArrayEquals(byteArrayOf(7, 8, 9), read!!.readBytes())
    }

    // ============ companion ============

    @Test
    fun `default TTL is 30 days`() {
        val thirtyDays = 30L * 24L * 60L * 60L * 1000L
        assertEquals(thirtyDays, PhyloPicCache.DEFAULT_TTL_MILLIS)
    }

    @Test
    fun `default max size is 100 MB`() {
        val hundredMB = 100L * 1024L * 1024L
        assertEquals(hundredMB, PhyloPicCache.DEFAULT_MAX_SIZE_BYTES)
    }

    // ============ 大小限制 (v1.6.2+) ============

    @Test
    fun `enforceSizeLimit no-op when under limit`() {
        // 默认 100MB, 100 字节远不到
        cache.putSilhouette("small", ByteArray(100) { 0 })
        val removed = cache.enforceSizeLimit()
        assertEquals(0, removed)
        assertNotNull(cache.getSilhouette("small"))
    }

    @Test
    fun `enforceSizeLimit evicts oldest when over limit`() {
        // 用 1KB 限制 + 3 个 500 byte 文件 = 1500 bytes 触发驱逐
        // 直接用 File 创建绕过 putSilhouette 的自动触发, 只测 enforceSizeLimit 自身行为
        // TTL 与这里无关 (测的是容量), 用 1s 会让"读回最新一条"和墙钟赛跑:
        // 慢一点的运行器上文件已经过期, 断言会随机器快慢飘。
        val smallCache = PhyloPicCache(File(tempDir, "limit_test"), ttlMillis = 600_000L, maxSizeBytes = 1_024L)
        val now = System.currentTimeMillis()
        File(File(tempDir, "limit_test"), "old.svg").apply {
            writeBytes(ByteArray(500))
            setLastModified(now - 10_000L)
        }
        File(File(tempDir, "limit_test"), "newer.svg").apply {
            writeBytes(ByteArray(500))
            setLastModified(now - 5_000L)
        }
        File(File(tempDir, "limit_test"), "newest.svg").apply {
            writeBytes(ByteArray(500))
            setLastModified(now)
        }
        // 现在 1500 > 1024, 强制执行
        val removed = smallCache.enforceSizeLimit()
        assertTrue("at least 1 removed: $removed", removed >= 1)
        // 'old' 一定被删 (最旧), 'newest' 应该还在 (最新)
        assertNull("old removed", smallCache.getSilhouette("old"))
        assertNotNull("newest kept", smallCache.getSilhouette("newest"))
    }

    @Test
    fun `putSilhouette auto triggers size limit`() {
        val smallCache = PhyloPicCache(tempDir, ttlMillis = 600_000L, maxSizeBytes = 600L)
        // 两个 400 byte 文件, 每次 put 都触发检查
        smallCache.putSilhouette("a", ByteArray(400) { 0 })
        // 让 a 明确比 b 旧: 同一毫秒内连续写入时, 谁先被淘汰只剩文件名兜底,
        // 断言就测不到"删最旧"这件事。
        File(tempDir, "a.svg").setLastModified(System.currentTimeMillis() - 5_000L)
        smallCache.putSilhouette("b", ByteArray(400) { 0 })
        // 写入 b 后 800 bytes > 600, 触发删旧
        // 验证 a 已被删
        assertNull("a evicted after b write", smallCache.getSilhouette("a"))
        assertNotNull(smallCache.getSilhouette("b"))
    }
}
