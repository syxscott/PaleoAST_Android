package com.paleoast.android.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.paleoast.android.bridge.ErrorMessages
import com.paleoast.android.data.AnalysisResult
import com.paleoast.android.ui.theme.Teal500
import com.paleoast.android.ui.theme.Teal700
import kotlinx.coroutines.launch

/**
 * AnalysisTab — 24 个高级分析 Tab 的统一模板 (v0.5.0+, v0.7.0+ 加默认 PDF 导出)
 *
 * 把每个分析 Tab 都共享的 boilerplate 抽出来:
 *  - 顶部参数区 (parameters slot, 在 ColumnScope 内)
 *  - "运行" + "重置" + "导出 PDF" + "分享" 按钮
 *  - loading / error / result / not-ready / empty 四态分发
 *
 * PDF 导出策略 (v0.7.0 默认行为, 24 个 Tab 自动获得):
 *  - 没传 onExportPdf → 默认调 PlotPdfExporter.saveAnalysisResultAsPdf
 *  - 传了 onExportPdf → 用调用方自定义的导出 (例如 GraphicsLayer→PDF)
 *  - 默认基名 = title 转 ASCII
 *
 * 用法 (24 个 Tab 各自只写这个):
 *   AnalysisTab(
 *       icon = Icons.Filled.Analytics,
 *       title = "ANOSIM",
 *       subtitle = "Clarke 1993",
 *       runLabel = "运行 ANOSIM",
 *       isReady = data != null,
 *       parameters = { ParamRow("距离") { Chip2(...); Chip2(...) } },
 *       onRun = { repo.anosimRun(...) },
 *   )
 */
@Composable
fun AnalysisTab(
    icon: ImageVector,
    title: String,
    subtitle: String,
    runLabel: String,
    emptyDescription: String,
    onRun: suspend () -> AnalysisResult<Map<String, Any?>>,
    isReady: Boolean = true,
    notReadyTitle: String = stringResource(com.paleoast.android.R.string.adv_not_ready_title),
    notReadyDescription: String = stringResource(com.paleoast.android.R.string.adv_not_ready_desc),
    loadingMessage: String? = null,
    resultTitle: String? = null,
    onReset: () -> Unit = {},
    parameters: (@Composable () -> Unit)? = null,
    /**
     * v1.6.0+: 自定义结果区渲染. 若非 null, 替换默认的 AutoChart;
     * ResultMapView 仍会保留 (折叠的 key-value 列表, 让用户可对比原始字段).
     * 典型用法: CONISS 渲染 StratigraphyPlot 树状图, 替代通用图表.
     */
    resultContent: (@Composable (Map<String, Any?>) -> Unit)? = null,
    onExportPdf: (suspend (Map<String, Any?>) -> android.net.Uri)? = null,
) {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<Map<String, Any?>?>(null) }
    var exportUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var exportError by remember { mutableStateOf<String?>(null) }
    val resultSuffix = stringResource(com.paleoast.android.R.string.adv_result_suffix)
    val effectiveResultTitle = resultTitle ?: "$title $resultSuffix"
    val resetLabel = stringResource(com.paleoast.android.R.string.action_reset)
    val waitingFmt = stringResource(com.paleoast.android.R.string.adv_waiting_format)
    val computingFmt = stringResource(com.paleoast.android.R.string.adv_computing_format)
    val exportPdfLabel = stringResource(com.paleoast.android.R.string.ord_export_pdf)
    val shareLabel = stringResource(com.paleoast.android.R.string.action_share)
    val pdfGeneratedFmt = stringResource(com.paleoast.android.R.string.adv_pdf_generated)
    val pdfFailedFmt = stringResource(com.paleoast.android.R.string.adv_pdf_failed)
    // v0.8.0+: rememberSaveable 跨配置变更保留滚动位置
    val scroll = rememberSaveable(saver = androidx.compose.foundation.ScrollState.Saver) {
        androidx.compose.foundation.ScrollState(0)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(scroll),
    ) {
        // 方法出处 (subtitle): 每个 Tab 都传了引用, 但此前从未渲染 — 用户看不到
        // 分析依据哪篇文献/哪种实现, 参数也无从判断.
        if (subtitle.isNotBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
        // 参数区
        if (parameters != null) {
            parameters()
            Spacer(Modifier.size(8.dp))
        }
        // 运行 + 重置 + 导出 PDF 按钮
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = {
                    scope.launch {
                        loading = true
                        error = null
                        try {
                            when (val r = onRun()) {
                                is AnalysisResult.Success -> result = r.data
                                is AnalysisResult.Failure -> error = ErrorMessages.format(ctx, r)
                            }
                        } catch (t: Throwable) {
                            // P1.6.3 fix: 用 ErrorMessages 走 i18n 路径, 不再硬编码英文拼接
                            error = ErrorMessages.format(ctx, t)
                        } finally {
                            loading = false
                        }
                    }
                },
                enabled = !loading && isReady,
                colors = ButtonDefaults.buttonColors(containerColor = Teal700),
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                } else {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.size(6.dp))
                Text(runLabel, fontWeight = FontWeight.SemiBold)
            }
            FilledTonalButton(
                onClick = {
                    result = null
                    error = null
                    exportUri = null
                    exportError = null
                    onReset()
                },
            ) { Text(resetLabel) }
            // 导出 PDF — 默认实现, 24 个 Tab 都能用
            if (result != null) {
                FilledTonalButton(
                    onClick = {
                        scope.launch {
                            exportError = null
                            try {
                                // P1.6.3 fix: 集中提取本地 val, 避免重复 result!!
                                val r = result!!
                                val uri = if (onExportPdf != null) {
                                    onExportPdf(r)
                                } else {
                                    val base = title.lowercase()
                                        .replace(Regex("[^a-z0-9]+"), "_")
                                        .trim('_')
                                        .ifBlank { "analysis" }
                                    val file = PlotPdfExporter.saveAnalysisResultAsPdf(
                                        context = ctx,
                                        title = title,
                                        data = r,
                                        baseName = base,
                                    ).getOrThrow()
                                    PlotPdfExporter.pdfFileToUri(ctx, file)
                                }
                                exportUri = uri
                            } catch (t: Throwable) {
                                exportError = pdfFailedFmt.format(t.message ?: t.javaClass.simpleName)
                            }
                        }
                    },
                    enabled = !loading,
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = Teal500),
                ) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(4.dp))
                    Text(exportPdfLabel)
                }
            }
        }
        // 导出成功 / 失败提示
        exportUri?.let {
            Spacer(Modifier.size(4.dp))
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(
                    text = pdfGeneratedFmt.format(it.lastPathSegment ?: it.toString()),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary,
                )
                Spacer(Modifier.size(8.dp))
                FilledTonalButton(
                    onClick = { PlotPdfExporter.sharePdfFile(ctx, java.io.File(it.path ?: "")) },
                    enabled = it.scheme == "file" || it.scheme == "content",
                ) {
                    Text(shareLabel, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        exportError?.let {
            Spacer(Modifier.size(4.dp))
            Text(
                text = it,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        error?.let {
            Spacer(Modifier.size(8.dp))
            ErrorCard(message = it, onRetry = { error = null })
        }
        Spacer(Modifier.size(8.dp))
        when {
            loading -> LoadingState(loadingMessage ?: computingFmt.format(title))
            result != null -> {
                // v0.7.0+: 用 AutoChart 智能选可视化 (折线/直方/热图/散点/条形)
                // v1.6.0+: 若调用方传入 resultContent, 优先用自定义渲染 (例 StratigraphyPlot)
                // 不可视化时自动 fallback 到 ResultMapView 文本
                // P1.6.3 fix: 集中提取本地 val, 避免重复 result!! (3 处 → 1 处)
                val r = result!!
                if (resultContent != null) {
                    resultContent.invoke(r)
                } else {
                    AutoChart(data = r, modifier = Modifier.fillMaxWidth())
                }
                // 附折叠的原始 key-value 列表, 让用户可对比
                Spacer(Modifier.size(8.dp))
                ResultMapView(effectiveResultTitle, r)
            }
            !isReady -> EmptyState(
                icon = icon,
                title = notReadyTitle,
                description = notReadyDescription,
            )
            else -> EmptyState(
                icon = icon,
                title = waitingFmt.format(title),
                description = emptyDescription,
            )
        }
    }
}
