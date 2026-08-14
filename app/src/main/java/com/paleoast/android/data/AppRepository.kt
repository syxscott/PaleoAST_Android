package com.paleoast.android.data

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.paleoast.android.R
import com.paleoast.android.bridge.PaleoPython
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** App 级 CoroutineScope — 用于 Repository 内部启动持久化等不阻塞调用方的后台任务 */
private val AppScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/**
 * AppRepository — 全局数据 / 分析结果状态
 *
 * 持有:
 *  - 当前加载的 DataMatrix
 *  - 最近的 PCA/PCoA/NMDS 结果 (用于跨页面展示)
 *  - 最近的 Data Summary
 *  - 最近的项目文件
 */
object AppRepository {

    // ============== Data state ==============

    data class LoadedData(
        val nRows: Int,
        val nCols: Int,
        val rowLabels: List<String>,
        val colLabels: List<String>,
        val data: List<List<Double>>,
        val sourceFile: String? = null,
    )

    private val _data = MutableStateFlow<LoadedData?>(null)
    val data: StateFlow<LoadedData?> = _data.asStateFlow()

    // ============== Analysis result cache ==============

    private val _pcaResult = MutableStateFlow<PCAResult?>(null)
    val pcaResult: StateFlow<PCAResult?> = _pcaResult.asStateFlow()

    private val _pcoaResult = MutableStateFlow<PCoAResult?>(null)
    val pcoaResult: StateFlow<PCoAResult?> = _pcoaResult.asStateFlow()

    private val _nmdsResult = MutableStateFlow<NMDSResult?>(null)
    val nmdsResult: StateFlow<NMDSResult?> = _nmdsResult.asStateFlow()

    private val _diversityResults = MutableStateFlow<List<DiversityResult>?>(null)
    val diversityResults: StateFlow<List<DiversityResult>?> = _diversityResults.asStateFlow()

    private val _matrixSummary = MutableStateFlow<MatrixSummary?>(null)
    val matrixSummary: StateFlow<MatrixSummary?> = _matrixSummary.asStateFlow()

    // ============== Recent projects ==============
    // RecentProject 模型在 com.paleoast.android.data.RecentProject, 跨 Repository 共享

    private val _recentProjects = MutableStateFlow<List<RecentProject>>(emptyList())
    val recentProjects: StateFlow<List<RecentProject>> = _recentProjects.asStateFlow()

    // ============== Operations ==============

    /**
     * 设置当前加载的数据, 同时清空所有分析结果缓存 (PCA/PCoA/NMDS/Diversity/Summary)
     *
     * 如果 [LoadedData.sourceFile] 非 null:
     *  - 添加到 [recentProjects] 列表头部 (按时间戳倒序)
     *  - 去重 (同 uri 的旧记录会被移除)
     *  - 限最多 10 项 (in-memory), DataStore 持久化限 5 项 (PreferencesRepository.MAX_RECENT)
     *  - 异步持久化到 DataStore (失败不阻塞, 静默 Log)
     *
     * 切数据集后, 上次的 PCA/PCoA/NMDS/Diversity 全部失效, 自动 null.
     *
     * @param loaded 新加载的数据
     */
    fun setData(loaded: LoadedData) {
        _data.value = loaded
        // 清空旧结果
        _pcaResult.value = null
        _pcoaResult.value = null
        _nmdsResult.value = null
        _diversityResults.value = null
        _matrixSummary.value = null

        // 记录到最近
        if (loaded.sourceFile != null) {
            val newEntry = RecentProject(
                uri = loaded.sourceFile,
                name = File(loaded.sourceFile).name,
                timestamp = System.currentTimeMillis(),
                nRows = loaded.nRows,
                nCols = loaded.nCols,
            )
            _recentProjects.value = (listOf(newEntry) + _recentProjects.value.filter { it.uri != loaded.sourceFile }).take(10)
            // 持久化 (v0.5.0 改为完整 JSON 序列化, 按 timestamp 严格保序)
            // AppScope 是 application 级 CoroutineScope, 见顶部定义
            // v0.7.4: catch 收紧为 specific IOException/IllegalStateException
            //   不用 catch Throwable, 让 OOM 等严重问题不被静默吞掉
            AppScope.launch {
                try {
                    PreferencesRepository.addRecentProject(newEntry)
                } catch (e: java.io.IOException) {
                    android.util.Log.w("PaleoAST", "Failed to persist recent project (IO)", e)
                } catch (e: IllegalStateException) {
                    android.util.Log.w("PaleoAST", "Failed to persist recent project (state)", e)
                }
            }
        }
    }

    /**
     * 清空所有数据和分析结果
     *
     * 不清空 [recentProjects] (历史加载记录独立保留)
     */
    fun clearData() {
        _data.value = null
        _pcaResult.value = null
        _pcoaResult.value = null
        _nmdsResult.value = null
        _diversityResults.value = null
        _matrixSummary.value = null
    }

    /** 设置最近的 PCA 结果. 不会清空 [data] (与 [setData] 行为相反). */
    fun setPCAResult(r: PCAResult?) { _pcaResult.value = r }

    /** 设置最近的 PCoA 结果. 不会清空 [data]. */
    fun setPCoAResult(r: PCoAResult?) { _pcoaResult.value = r }

    /** 设置最近的 NMDS 结果. 不会清空 [data]. */
    fun setNMDSResult(r: NMDSResult?) { _nmdsResult.value = r }

    /** 设置最近的多样性指数列表. 不会清空 [data]. */
    fun setDiversityResults(r: List<DiversityResult>?) { _diversityResults.value = r }

    /** 设置最近的矩阵摘要. 不会清空 [data]. */
    fun setMatrixSummary(s: MatrixSummary?) { _matrixSummary.value = s }

    // ============== File operations ==============

    /**
     * 从 SAF Uri 读取文件, 根据扩展名 / MIME 自动选 Python 解析器
     *
     * v0.7.0+ 加 magic number 嗅探 (FileTypeDetector):
     *   1. 读文件前 4KB 字节
     *   2. 检测真实类型 (XLSX/XLS/Newick/TPS/JSON/text)
     *   3. 扩展名错配 → 早期 reject (如 Newick 文件被错命名为 .csv)
     *   4. 避免 pandas 走错路径导致下游崩溃
     *
     * 支持:
     *  - CSV / TSV / TXT → csv_load (pandas 通用)
     *  - XLS / XLSX       → csv_load (pandas 读 Excel)
     *  - TPS              → tps_parse (形态学 landmark)
     *  - Newick (nwk, tre, nhx) → newick_load (系统发育树)
     *  - 默认 fallback 到 csv_load
     */
    /**
     * 在 importFile 入口清理 cacheDir 中 >24h 的旧文件,避免长期累积撑爆存储.
     * 静默执行: 删除失败 (file locked / permission) 不影响本次 import 流程.
     * 与 Android 系统自带的 cacheDir 清理互补 — Android 低存储时也会清,这里覆盖"长尾"。
     */
    private fun cleanupStaleCache(cacheDir: File, ttlMs: Long = 24L * 60L * 60L * 1000L) {
        val now = System.currentTimeMillis()
        try {
            cacheDir.listFiles()?.forEach { f ->
                if (f.isFile && (now - f.lastModified()) > ttlMs) {
                    runCatching { f.delete() }
                }
            }
        } catch (e: SecurityException) {
            android.util.Log.w("PaleoAST", "cleanupStaleCache: permission denied", e)
        }
    }

    suspend fun importFile(context: Context, uri: Uri): Result<LoadedData> = withContext(Dispatchers.IO) {
        // safeName 提前到 try 块外定义, 让 catch 块也能引用
        val fileName = queryFileName(context, uri)
        val ext = fileName?.substringAfterLast('.', "")?.lowercase() ?: ""
        val safeName = fileName?.takeIf { it.isNotBlank() } ?: "import_${System.currentTimeMillis()}"
        try {
            // v0.8.0+: import 入口先清陈旧 cache (>24h) — 防止长期使用 cacheDir 单调增长
            cleanupStaleCache(context.cacheDir)
            val cacheFile = File(context.cacheDir, safeName)
            // 拷贝时同步读前 4KB 做 magic number 嗅探
            val headBuffer = ByteArray(4096)
            var headLen = 0
            context.contentResolver.openInputStream(uri).use { input ->
                FileOutputStream(cacheFile).use { output ->
                    input?.let { stream ->
                        val read = stream.read(headBuffer)
                        if (read > 0) {
                            headLen = read
                            output.write(headBuffer, 0, read)
                        }
                        stream.copyTo(output)
                    }
                }
            }
            val head = if (headLen > 0) headBuffer.copyOf(headLen) else ByteArray(0)

            // ===== v0.7.0+: magic number 验证 =====
            val detected = FileTypeDetector.detect(head, fileName)
            if (detected == FileTypeDetector.Type.EMPTY) {
                return@withContext Result.failure(IllegalStateException(
                    context.getString(R.string.app_repo_empty_file, safeName)
                ))
            }
            if (!FileTypeDetector.isCompatible(ext, detected)) {
                return@withContext Result.failure(IllegalStateException(
                    context.getString(
                        R.string.app_repo_magic_mismatch,
                        safeName,
                        ext.ifBlank { "?" },
                        FileTypeDetector.typeDisplayName(detected),
                    )
                ))
            }

            // 按文件类型分流
            val apiName = when (ext) {
                "tps" -> "tps_parse"
                "nwk", "newick", "tre", "nhx" -> "newick_load"
                "xls", "xlsx" -> "csv_load"  // csv_load 内部已支持 Excel (pandas)
                else -> "csv_load"  // CSV / TSV / TXT
            }

            val result = PaleoPython.callApi(apiName, cacheFile.absolutePath)
            when (result) {
                is com.paleoast.android.bridge.ApiResult.Success -> {
                    // TPS / Newick 不是 LoadedData 格式, 但走 importFile 假设 CSV 形状
                    // 如果是表格格式, 走完整解析
                    val data = result.data
                    @Suppress("UNCHECKED_CAST")
                    val matrixData = (data["data"] as? List<List<Double>>)
                    if (matrixData != null) {
                        val loaded = LoadedData(
                            nRows = (data["n_rows"] as? Number)?.toInt() ?: matrixData.size,
                            nCols = (data["n_cols"] as? Number)?.toInt() ?: matrixData.firstOrNull()?.size ?: 0,
                            rowLabels = (data["row_labels"] as? List<String>) ?: emptyList(),
                            colLabels = (data["col_labels"] as? List<String>) ?: emptyList(),
                            data = matrixData,
                            sourceFile = cacheFile.absolutePath,
                        )
                        setData(loaded)
                        Result.success(loaded)
                    } else {
                        Result.failure(IllegalStateException(
                            context.getString(R.string.app_repo_unsupported_format, safeName, ext.ifBlank { "?" })
                        ))
                    }
                }
                is com.paleoast.android.bridge.ApiResult.Failure -> Result.failure(
                    IllegalStateException("[$apiName] ${result.error}")
                )
            }
        } catch (e: java.io.IOException) {
            // 文件读写失败 (磁盘满 / 权限 / 文件被锁)
            Result.failure(IOException(
                context.getString(R.string.app_repo_io_error, safeName, e.message ?: e.javaClass.simpleName),
                e,
            ))
        } catch (e: SecurityException) {
            // SAF 权限被撤销
            Result.failure(SecurityException(
                context.getString(R.string.app_repo_permission_denied, safeName),
                e,
            ))
        } catch (e: OutOfMemoryError) {
            // 大文件 (1GB+) 拷贝时 OOM — 提示用户
            Result.failure(OutOfMemoryError(
                context.getString(R.string.app_repo_oom, safeName)
            ))
        } catch (e: IllegalArgumentException) {
            // 路径非法 / URI scheme 不支持
            Result.failure(IllegalArgumentException(
                context.getString(R.string.app_repo_invalid_uri, safeName, e.message ?: ""),
                e,
            ))
        }
    }

    private fun queryFileName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        } catch (e: SecurityException) {
            // SAF 权限被撤销 → fallback to last path segment
            android.util.Log.w("PaleoAST", "queryFileName: permission denied for $uri", e)
            uri.lastPathSegment
        } catch (e: IllegalArgumentException) {
            // 非法 URI → fallback
            android.util.Log.w("PaleoAST", "queryFileName: invalid URI $uri", e)
            uri.lastPathSegment
        }
    }

}
