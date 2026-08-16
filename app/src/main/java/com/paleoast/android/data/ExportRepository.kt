package com.paleoast.android.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.paleoast.android.R
import java.io.IOException
import com.paleoast.android.bridge.PaleoPython
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.lang.IllegalStateException

/**
 * ExportRepository — 导出功能 (Phase 4)
 *
 *  - CSV: 调 Python export_csv 写文件
 *  - PNG: 调 Python matplotlib 渲染
 *  - HTML: 调 Python export_report_html
 *  - Share: 用 FileProvider + Intent.ACTION_SEND
 */
object ExportRepository {

    /**
     * 导出当前数据为 CSV
     */
    suspend fun exportDataAsCsv(
        context: Context,
        data: AppRepository.LoadedData,
        baseName: String = "paleoast_data",
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
            val file = File(exportsDir, "${baseName}_${System.currentTimeMillis()}.csv")
            val r = PaleoPython.callApi(
                "export_csv",
                data.data,
                data.colLabels,
                data.rowLabels,
                file.absolutePath,
            )
            when (r) {
                is com.paleoast.android.bridge.ApiResult.Success -> Result.success(file)
                is com.paleoast.android.bridge.ApiResult.Failure -> Result.failure(IllegalStateException(r.error))
            }
        } catch (e: java.io.IOException) {
            // 文件写入失败
            Result.failure(IOException(
                context.getString(R.string.app_repo_io_error, baseName, e.message ?: ""), e
            ))
        } catch (e: SecurityException) {
            // filesDir 权限问题 (正常情况不会, 但兜底)
            Result.failure(SecurityException("Storage permission denied", e))
        }
        // 注: PaleoPython.callApi 自身已捕获所有 Throwable 并返回 ApiResult.Failure,
        // 故无需再 catch IllegalStateException 等运行时异常 — 上面的 Result.failure 包装已统一处理
    }

    /**
     * 导出最近 PCA 结果为 PNG (用 matplotlib 渲染; Android 上无 matplotlib 时回退到 CSV 文本)
     */
    suspend fun exportPCAScatterPng(
        context: Context,
        pca: PCAResult,
        baseName: String = "pca_scatter",
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
            val file = File(exportsDir, "${baseName}_${System.currentTimeMillis()}.png")
            val title = "PCA Biplot (PC1 ${"%.1f".format(pca.explainedVariance[0] * 100)}% / PC2 ${"%.1f".format(pca.explainedVariance[1] * 100)}%)"
            val r = PaleoPython.callApi(
                "export_pca_png",
                pca.scores,
                file.absolutePath,
                title,
            )
            when (r) {
                is com.paleoast.android.bridge.ApiResult.Success -> {
                    // export_pca_png 在 Android 上无 matplotlib 时回退到 .txt
                    val returnedPath = r.data["path"] as? String
                    Result.success(returnedPath?.let { File(it) } ?: file)
                }
                is com.paleoast.android.bridge.ApiResult.Failure -> Result.failure(IllegalStateException(r.error))
            }
        } catch (e: java.io.IOException) {
            Result.failure(IOException(
                context.getString(R.string.app_repo_io_error, "PCA PNG", e.message ?: ""), e
            ))
        } catch (e: SecurityException) {
            Result.failure(SecurityException("Storage permission denied", e))
        }
    }

    /**
     * 导出 HTML 分析报告
     */
    suspend fun exportReportHtml(
        context: Context,
        data: AppRepository.LoadedData?,
        pca: PCAResult?,
        diversity: List<DiversityResult>?,
        baseName: String = "paleoast_report",
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
            val file = File(exportsDir, "${baseName}_${System.currentTimeMillis()}.html")
            val sections = buildList<Any> {
                if (data != null) {
                    add(mapOf(
                        "heading" to context.getString(R.string.exp_heading_overview),
                        "content" to context.getString(
                            R.string.exp_overview_content,
                            data.nRows,
                            data.nCols,
                            data.colLabels.take(10).joinToString(", "),
                            data.rowLabels.take(5).joinToString(", "),
                        ),
                    ))
                }
                if (pca != null) {
                    val ev = pca.explainedVariance
                    add(mapOf(
                        "heading" to context.getString(R.string.exp_heading_pca),
                        "content" to context.getString(
                            R.string.exp_pca_content,
                            pca.method,
                            ev[0] * 100,
                            ev[1] * 100,
                            pca.cumulativeVariance[1] * 100,
                        ),
                    ))
                }
                if (diversity != null && diversity.isNotEmpty()) {
                    val avg = diversity.let {
                        DiversityResult(
                            shannon = it.map { d -> d.shannon }.average(),
                            simpson = it.map { d -> d.simpson }.average(),
                            chao1 = it.map { d -> d.chao1 }.average(),
                            observed = it.map { d -> d.observed }.average().toInt(),
                            fisherAlpha = it.map { d -> d.fisherAlpha }.average(),
                            pielou = it.map { d -> d.pielou }.average(),
                            margalef = it.map { d -> d.margalef }.average(),
                        )
                    }
                    add(mapOf(
                        "heading" to context.getString(R.string.exp_heading_diversity),
                        "content" to context.getString(
                            R.string.exp_diversity_content,
                            diversity.size,
                            avg.shannon,
                            avg.simpson,
                            avg.chao1,
                            avg.pielou,
                        ),
                    ))
                }
            }
            val r = PaleoPython.callApi(
                "export_report_html",
                file.absolutePath,
                context.getString(R.string.exp_report_title),
                sections,
            )
            when (r) {
                is com.paleoast.android.bridge.ApiResult.Success -> Result.success(file)
                is com.paleoast.android.bridge.ApiResult.Failure -> Result.failure(IllegalStateException(r.error))
            }
        } catch (e: java.io.IOException) {
            Result.failure(IOException(
                context.getString(R.string.app_repo_io_error, "HTML report", e.message ?: ""), e
            ))
        } catch (e: SecurityException) {
            Result.failure(SecurityException("Storage permission denied", e))
        }
    }

    /**
     * 用系统分享面板分享文件
     * P1.6.3 fix: 删除 Uri.fromFile(file) fallback.
     * 之前 Android 7+ (API 24) Intent.ACTION_SEND 携带 file:// URI 会抛 FileUriExposedException → app crash.
     * 现在失败时抛 IOException + 提示, 强制调用方修复 manifest 的 FileProvider 配置.
     */
    fun shareFile(context: Context, file: File, mimeType: String = "text/csv") {
        val authority = "${context.packageName}.fileprovider"
        val uri: Uri = try {
            FileProvider.getUriForFile(context, authority, file)
        } catch (e: IllegalArgumentException) {
            throw IOException("FileProvider authority '$authority' not configured in manifest. Check FileProvider config.", e)
        } catch (e: SecurityException) {
            throw IOException("FileProvider permission denied for '$authority'.", e)
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, context.getString(R.string.exp_share_subject, file.name))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }
}
