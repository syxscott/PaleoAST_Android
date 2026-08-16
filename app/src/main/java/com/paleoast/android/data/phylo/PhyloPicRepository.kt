package com.paleoast.android.data.phylo

import android.content.Context
import com.paleoast.android.data.phylo.models.Attribution
import com.paleoast.android.data.phylo.models.Node
import com.paleoast.android.data.phylo.models.SilhouetteImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicReference

/**
 * PhyloPic 业务主入口 (v1.6.0+)
 *
 * 综合 search / getImage / getAttribution / download 流程, 屏蔽 API + cache 细节.
 * 所有方法返回 [Result], 失败时携带 [PhyloPicError] 业务异常.
 *
 * 调用约定:
 *  - 在 IO 线程执行 (本类内部已切到 Dispatchers.IO)
 *  - 业务层不需要 try-catch, 直接 `onSuccess` / `onFailure`
 *  - `enabled=false` 时 `search()` / `downloadSilhouette()` 立刻返回失败
 *
 * 生命周期:
 *  - 在 `PaleoASTApp.onCreate()` 调 `PhyloPicRepository.init(context)` 注入 application context
 *  - 之后业务层直接 `PhyloPicRepository.search(...)`
 */
object PhyloPicRepository {

    private val apiRef = AtomicReference<PhyloPicApi?>(null)
    private val cacheRef = AtomicReference<PhyloPicCache?>(null)
    private val configRef = AtomicReference(PhyloPicConfig.DEFAULT)
    private var appContext: Context? = null

    /** 在 Application.onCreate() 调一次 */
    fun init(context: Context, config: PhyloPicConfig = PhyloPicConfig.DEFAULT) {
        val app = context.applicationContext
        appContext = app
        configRef.set(config)
        val dir = File(app.filesDir, "phylopic")
        cacheRef.set(PhyloPicCache(dir))
        apiRef.set(PhyloPicApi())
    }

    /** 注入自定义 API (测试用) */
    fun setApiForTest(api: PhyloPicApi?) {
        apiRef.set(api)
    }

    /** 注入自定义 cache (测试用) */
    fun setCacheForTest(cache: PhyloPicCache?) {
        cacheRef.set(cache)
    }

    fun setConfig(config: PhyloPicConfig) {
        configRef.set(config)
    }

    fun config(): PhyloPicConfig = configRef.get()

    fun cache(): PhyloPicCache? = cacheRef.get()

    private fun api(): PhyloPicApi = apiRef.get() ?: PhyloPicApi()

    // ===== 对外业务方法 =====

    /**
     * 搜索 taxon 节点. 离线/禁用时返回失败.
     */
    suspend fun searchNode(name: String): Result<List<Node>> = withContext(Dispatchers.IO) {
        val cfg = configRef.get()
        if (!cfg.enabled) {
            return@withContext Result.failure(PhyloPicError.Disabled)
        }
        runCatching { api().searchNode(name) }
            .recoverCatching { e ->
                if (e is PhyloPicApiException) throw PhyloPicError.Network(e.message ?: "network", e)
                throw e
            }
    }

    /**
     * 获取节点的完整详情 (含 silhouette 关联).
     * P1.6.3 fix: searchNode 不带 embed=silhouettes, 返回 Node 的 silhouettes 字段空.
     * 调用方拿到 node 后, 必须用本方法二次调 getNode 才能拿到 silhouette 列表.
     *
     * @param nodeUuid 节点 UUID
     * @return Node (含 silhouettes = image UUID 列表), 失败 Result.failure.
     */
    suspend fun getNodeWithSilhouettes(nodeUuid: String): Result<Node> = withContext(Dispatchers.IO) {
        val cfg = configRef.get()
        if (!cfg.enabled) {
            return@withContext Result.failure(PhyloPicError.Disabled)
        }
        runCatching { api().getNode(nodeUuid) }
            .mapCatching { node ->
                if (node == null) throw PhyloPicError.NotFound(nodeUuid)
                node
            }
            .recoverCatching { e ->
                if (e is PhyloPicApiException) throw PhyloPicError.Network(e.message ?: "network", e)
                throw e
            }
    }

    /**
     * 获取剪影元数据 (先查 cache, 再 fallback API).
     */
    suspend fun getImage(imageUuid: String): Result<SilhouetteImage> = withContext(Dispatchers.IO) {
        val cache = cacheRef.get()
        cache?.getMetadata(imageUuid)?.let { return@withContext Result.success(it) }
        val cfg = configRef.get()
        if (!cfg.enabled) {
            return@withContext Result.failure(PhyloPicError.Disabled)
        }
        runCatching { api().getImage(imageUuid) }
            .mapCatching { img ->
                if (img == null) throw PhyloPicError.NotFound(imageUuid)
                if (!img.isAllowed(cfg.allowedLicenses)) {
                    throw PhyloPicError.LicenseBlocked(img.license ?: "unknown")
                }
                cache?.putMetadata(imageUuid, img)
                cache?.putAttribution(imageUuid, Attribution.fromImage(img))
                img
            }
    }

    /**
     * 下载剪影 SVG 二进制到 cache. 返回本地文件.
     *
     * 调用前需先 getImage() 拿到 license 信息 (确保合规).
     */
    suspend fun downloadSilhouette(imageUuid: String, widthPx: Int = 256): Result<File> =
        withContext(Dispatchers.IO) {
            val cfg = configRef.get()
            if (!cfg.enabled) {
                return@withContext Result.failure(PhyloPicError.Disabled)
            }
            val cache = cacheRef.get() ?: return@withContext Result.failure(
                PhyloPicError.NotInitialized
            )
            cache.getSilhouette(imageUuid)?.let {
                return@withContext Result.success(it)
            }
            runCatching { api().downloadThumbnail(imageUuid, widthPx) }
                .mapCatching { bytes ->
                    if (bytes.isEmpty()) throw PhyloPicError.NotFound(imageUuid)
                    val file = cache.putSilhouette(imageUuid, bytes)
                    file
                }
        }

    /**
     * 拉取剪影 + SVG 一站式. 用于 UI "下载并显示" 按钮.
     */
    suspend fun fetchSilhouette(imageUuid: String, widthPx: Int = 256): Result<SilhouetteFile> =
        withContext(Dispatchers.IO) {
            getImage(imageUuid).fold(
                onSuccess = { image ->
                    downloadSilhouette(imageUuid, widthPx).fold(
                        onSuccess = { file ->
                            val attribution = cacheRef.get()?.getAttribution(imageUuid)
                                ?: Attribution.fromImage(image)
                            Result.success(
                                SilhouetteFile(
                                    uuid = imageUuid,
                                    file = file,
                                    image = image,
                                    attribution = attribution,
                                )
                            )
                        },
                        onFailure = { Result.failure(it) },
                    )
                },
                onFailure = { Result.failure(it) },
            )
        }

    /**
     * 获取 attribution (先查 cache).
     */
    suspend fun getAttribution(imageUuid: String): Result<Attribution> = withContext(Dispatchers.IO) {
        val cache = cacheRef.get()
        cache?.getAttribution(imageUuid)?.let { return@withContext Result.success(it) }
        val cfg = configRef.get()
        if (!cfg.enabled) {
            // 离线模式: 没有 cache 就认了
            return@withContext Result.failure(PhyloPicError.Disabled)
        }
        runCatching { api().getAttribution(imageUuid) }
            .mapCatching { attr ->
                if (attr == null) throw PhyloPicError.NotFound(imageUuid)
                cache?.putAttribution(imageUuid, attr)
                attr
            }
    }

    /** 清空本地 cache */
    fun clearCache() {
        cacheRef.get()?.clear()
    }

    /** 当前 cache 占用字节数 */
    fun cacheSizeBytes(): Long = cacheRef.get()?.currentSizeBytes() ?: 0L
}

/**
 * 剪影文件 + 元数据 + 归属 三件套
 */
data class SilhouetteFile(
    val uuid: String,
    val file: File,
    val image: SilhouetteImage,
    val attribution: Attribution,
)

/**
 * 业务异常 — UI 层可基于此分类给用户提示
 */
sealed class PhyloPicError(message: String, cause: Throwable? = null) : RuntimeException(message, cause) {
    /** 用户在 Settings 关闭了网络下载 */
    object Disabled : PhyloPicError("PhyloPic 网络下载已关闭")

    /** Application 未 init 就调用了业务方法 */
    object NotInitialized : PhyloPicError("PhyloPicRepository 未初始化")

    /** API 404 */
    data class NotFound(val uuid: String) : PhyloPicError("PhyloPic 资源未找到: $uuid")

    /** 许可不在白名单 */
    data class LicenseBlocked(val license: String) : PhyloPicError("许可被用户禁用: $license")

    /** 网络/HTTP 错误 */
    data class Network(val detail: String, val throwable: Throwable? = null) :
        PhyloPicError("PhyloPic 网络错误: $detail" + if (throwable != null) ": ${throwable.message}" else "", throwable)
}
