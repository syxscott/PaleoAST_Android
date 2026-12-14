package com.paleoast.android.data.phylo

import com.paleoast.android.data.phylo.models.Attribution
import com.paleoast.android.data.phylo.models.SilhouetteImage
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

/**
 * PhyloPic 本地缓存 (v1.6.0+)
 *
 * 三类文件, 全部存在 `filesDir/phylopic/`:
 *  - `{uuid}.svg`           — 剪影 SVG / PNG 二进制
 *  - `{uuid}.meta.json`     — 剪影元数据 (SilhouetteImage, 完整版权信息)
 *  - `attribution/{uuid}.json` — 归属副本 (脱离网络也能渲染 attribution)
 *
 * TTL: 默认 30 天. 过期文件下次访问时清掉 (lazy eviction).
 *
 * 设计:
 *  - 用普通 File API (不引入 Room), 简单可靠
 *  - 所有 IO 都 try-catch, 失败不让整个 Repository 挂
 *  - 暴露 `clear()` / `currentSizeBytes()` 给 Settings "清空缓存" 用
 */
class PhyloPicCache(
    val cacheDir: File,
    private val ttlMillis: Long = DEFAULT_TTL_MILLIS,
    private val maxSizeBytes: Long = DEFAULT_MAX_SIZE_BYTES,
) {

    private val metaDir: File = File(cacheDir, "meta")
    private val attrDir: File = File(cacheDir, "attribution")

    init {
        if (!cacheDir.exists()) cacheDir.mkdirs()
        if (!metaDir.exists()) metaDir.mkdirs()
        if (!attrDir.exists()) attrDir.mkdirs()
    }

    // ===== SVG / 二进制 =====

    /** 把 SVG 写入本地 cache. 覆盖已存在的. */
    @Throws(IOException::class)
    fun putSilhouette(uuid: String, bytes: ByteArray): File {
        val safe = safeName(uuid)
        val file = File(cacheDir, "$safe.svg")
        // v1.6.2+: 原子写入 — 先写 .tmp, fsync, 再 rename 替换.
        // 防止并发 putSilhouette(sameUUID) 写出截断的 SVG (open→write→close 三步交错).
        val tmp = File(cacheDir, "$safe.svg.tmp")
        try {
            // 用 FileOutputStream 才能拿到 fd.sync (File 没有 fd 属性)
            java.io.FileOutputStream(tmp).use { fos ->
                fos.write(bytes)
                fos.fd.sync() // FileSystem sync — 确保数据真正落盘
            }
            if (!tmp.renameTo(file)) {
                // rename 失败 (Windows 上目标已存在会失败) — 走 fallback
                if (!file.delete() || !tmp.renameTo(file)) {
                    // 仍失败 — 直接覆盖 (不原子, 但至少能用)
                    file.writeBytes(bytes)
                }
            }
        } catch (e: Throwable) {
            // 清理 .tmp 残留
            try { tmp.delete() } catch (_: Throwable) {}
            throw IOException("putSilhouette failed for $uuid", e)
        } finally {
            try { tmp.delete() } catch (_: Throwable) {}
        }
        // v1.6.2+: 写入后强制大小检查 — 超过上限删旧文件
        enforceSizeLimit()
        return file
    }

    /** 读取剪影二进制. 命中 + 未过期返回 File, 否则 null. */
    fun getSilhouette(uuid: String): File? {
        val safe = safeName(uuid)
        val file = File(cacheDir, "$safe.svg")
        if (!file.exists()) return null
        if (isExpired(file)) {
            file.delete()
            return null
        }
        return file
    }

    // ===== 元数据 =====

    fun putMetadata(uuid: String, image: SilhouetteImage) {
        val safe = safeName(uuid)
        val file = File(metaDir, "$safe.json")
        try {
            file.writeText(json.encodeToString(image))
        } catch (_: Throwable) {
            // metadata 是 best-effort, 失败不致命
        }
    }

    fun getMetadata(uuid: String): SilhouetteImage? {
        val safe = safeName(uuid)
        val file = File(metaDir, "$safe.json")
        if (!file.exists()) return null
        if (isExpired(file)) {
            file.delete()
            return null
        }
        return try {
            json.decodeFromString<SilhouetteImage>(file.readText())
        } catch (_: Throwable) {
            null
        }
    }

    // ===== Attribution =====

    fun putAttribution(uuid: String, attribution: Attribution) {
        val safe = safeName(uuid)
        val file = File(attrDir, "$safe.json")
        try {
            file.writeText(json.encodeToString(attribution))
        } catch (_: Throwable) {
        }
    }

    fun getAttribution(uuid: String): Attribution? {
        val safe = safeName(uuid)
        val file = File(attrDir, "$safe.json")
        if (!file.exists()) return null
        if (isExpired(file)) {
            file.delete()
            return null
        }
        return try {
            json.decodeFromString<Attribution>(file.readText())
        } catch (_: Throwable) {
            null
        }
    }

    // ===== 维护 =====

    /**
     * 当前 cache 占用字节数 (SVG + meta + attribution)
     *
     * 只累加文件本身的长度: cacheDir 下面是 meta/ 与 attribution/ 两个子目录,
     * 目录项在大多数文件系统上也有非零 length(), 把它们算进来会凭空多出几 KB,
     * 清空后体积不为 0, 大小限制也会因此判成"超限"。
     */
    fun currentSizeBytes(): Long {
        var total = 0L
        fun walk(dir: File) {
            dir.listFiles()?.forEach { f ->
                if (f.isFile) total += f.length() else if (f.isDirectory) walk(f)
            }
        }
        walk(cacheDir)
        return total
    }

    /** 清空全部 cache */
    fun clear() {
        // 必须递归: 非空目录 delete() 返回 false, 只清一层会把子目录里的内容留下。
        cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        if (!cacheDir.exists()) cacheDir.mkdirs()
        if (!metaDir.exists()) metaDir.mkdirs()
        if (!attrDir.exists()) attrDir.mkdirs()
    }

    /** 清掉所有过期文件. 返回被删数量. */
    fun evictExpired(now: Long = System.currentTimeMillis()): Int {
        var deleted = 0
        fun walk(dir: File) {
            dir.listFiles()?.forEach { f ->
                if (f.isFile && (now - f.lastModified()) > ttlMillis) {
                    if (f.delete()) deleted++
                } else if (f.isDirectory) {
                    walk(f)
                }
            }
        }
        walk(cacheDir)
        return deleted
    }

    /**
     * v1.6.2+: 大小限制强制执行.
     * 当 cache 总字节数 > [maxSizeBytes] 时, 按最后修改时间从旧到新删除, 直到降到 90% 阈值.
     *
     * 策略: LRU (least recently used). 最后修改时间最久 = 最久没用过.
     * 90% 阈值避免频繁抖动 (每次写都触发删除).
     */
    fun enforceSizeLimit(): Int {
        val current = currentSizeBytes()
        if (current <= maxSizeBytes) return 0
        val target = (maxSizeBytes * 9 / 10).coerceAtLeast(0L)
        // 收集所有文件 + lastModified
        val files = mutableListOf<Pair<File, Long>>()
        fun walk(dir: File) {
            dir.listFiles()?.forEach { f ->
                if (f.isFile) files.add(f to f.lastModified())
                else if (f.isDirectory) walk(f)
            }
        }
        walk(cacheDir)
        // 按最旧优先; lastModified 相同 (同一毫秒内连续写入) 时用文件名兜底,
        // 否则顺序取决于目录的散列排列, 同一份 cache 可能删掉不同的条目。
        files.sortWith(compareBy({ it.second }, { it.first.name }))
        var deleted = 0
        var sizeAfter = current
        for ((f, _) in files) {
            if (sizeAfter <= target) break
            val len = f.length()
            if (f.delete()) {
                sizeAfter -= len
                deleted++
            }
        }
        return deleted
    }

    fun contains(uuid: String): Boolean = getSilhouette(uuid) != null

    private fun isExpired(file: File): Boolean =
        (System.currentTimeMillis() - file.lastModified()) > ttlMillis

    /** 防止路径注入 (uuid 应该已经是安全的, 但兜底) */
    private fun safeName(uuid: String): String =
        uuid.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")

    companion object {
        /** 默认 TTL: 30 天. 剪影本身不会变, 主要是 metadata / attribution 偶有更新. */
        const val DEFAULT_TTL_MILLIS: Long = 30L * 24 * 60 * 60 * 1000

        /** 默认 cache 目录大小上限: 100 MB. */
        const val DEFAULT_MAX_SIZE_BYTES: Long = 100L * 1024L * 1024L

        private val json: Json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }
}
