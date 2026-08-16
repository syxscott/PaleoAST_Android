package com.paleoast.android.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.paleoast.android.R
import com.paleoast.android.data.AppRepository
import com.paleoast.android.ui.components.EmptyState
import com.paleoast.android.ui.components.ErrorCard
import com.paleoast.android.ui.components.LazyTable
import com.paleoast.android.ui.components.LoadingState
import com.paleoast.android.ui.components.PaleoCard
import com.paleoast.android.ui.components.PhyloPicLeafStrip
import com.paleoast.android.ui.components.ScreenHeader
import com.paleoast.android.ui.components.ScreenScaffold
import com.paleoast.android.ui.theme.Teal500
import com.paleoast.android.ui.theme.Teal600
import kotlinx.coroutines.launch

/**
 * 数据视图 — 导入 / 预览 / 元信息
 *
 *  - SAF 文件选择 (CSV/Excel/TPS/Newick/Nexus)
 *  - 加载示例数据
 *  - 矩阵摘要
 *  - 表格预览
 */
@Composable
fun DataViewScreen(contentPadding: PaddingValues = PaddingValues(0.dp)) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val data by AppRepository.data.collectAsState()
    val summary by AppRepository.matrixSummary.collectAsState()
    val recent by AppRepository.recentProjects.collectAsState()
    var loading by remember { mutableStateOf(false) }
    var importingName by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var importJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val cancelLabel = stringResource(R.string.action_cancel)
    val importActionLabel = stringResource(R.string.data_action_import)

    // SAF 文件选择器
    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            importJob = scope.launch {
                loading = true
                importingName = uri.lastPathSegment
                error = null
                AppRepository.importFile(context, uri)
                    .onSuccess {
                        val repo = com.paleoast.android.data.AnalysisRepository()
                        AppRepository.setMatrixSummary(
                            repo.matrixSummary(it.data).getOrNull()
                        )
                    }
                    .onFailure { error = com.paleoast.android.bridge.ErrorMessages.format(context, (it as? Throwable) ?: RuntimeException("Import failed")) }
                loading = false
                importingName = null
                importJob = null
            }
        }
    }

    ScreenScaffold(contentPadding = contentPadding) {
        ScreenHeader(
            icon = Icons.Filled.Storage,
            iconTint = Teal600,
            title = stringResource(R.string.nav_data),
            subtitle = stringResource(R.string.data_subtitle),
        )
        Spacer(Modifier.height(8.dp))

        if (loading) {
            val importingFmt = stringResource(R.string.data_importing_format)
            Column(
                modifier = Modifier.fillMaxSize().padding(40.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    strokeWidth = 4.dp,
                    modifier = Modifier.size(48.dp),
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    if (importingName != null) importingFmt.format(importingName) else stringResource(R.string.status_loading),
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(Modifier.height(16.dp))
                FilledTonalButton(
                    onClick = { importJob?.cancel() },
                    colors = ButtonDefaults.filledTonalButtonColors(),
                ) {
                    Text(cancelLabel)
                }
            }
        } else {
            // 工具栏
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        filePicker.launch(arrayOf(
                            "text/csv",
                            "text/comma-separated-values",
                            "text/tab-separated-values",
                            "application/vnd.ms-excel",
                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                            "text/plain",
                            "application/octet-stream",
                        ))
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Teal600,
                    ),
                ) {
                    Icon(Icons.Filled.FileOpen, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(stringResource(R.string.data_action_import))
                }
                // v0.7.4 工业级: 去掉 "Try Demo Data" 演示按钮
                // 真实工作流 = 从 SAF 选真实数据文件 → csv_load / xlsx_load 走 numpy/pandas
                if (data != null) {
                    FilledTonalButton(
                        onClick = {
                            scope.launch {
                                AppRepository.clearData()
                                summary?.let { AppRepository.setMatrixSummary(null) }
                            }
                        }
                    ) {
                        Icon(Icons.Filled.Refresh, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(stringResource(R.string.data_action_clear))
                    }
                    FilledTonalButton(
                        onClick = {
                            scope.launch {
                                // P1.6.3 fix: 消除 data!! 强制解包
                                val d = data ?: return@launch
                                com.paleoast.android.data.ExportRepository
                                    .exportDataAsCsv(context, d)
                                    .onSuccess { f ->
                                        com.paleoast.android.data.ExportRepository.shareFile(context, f, "text/csv")
                                    }
                                    .onFailure { error = com.paleoast.android.bridge.ErrorMessages.format(context, (it as? Throwable) ?: RuntimeException("Error")) }
                            }
                        }
                    ) {
                        Icon(Icons.Filled.IosShare, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(stringResource(R.string.action_export_csv))
                    }
                    FilledTonalButton(
                        onClick = {
                            scope.launch {
                                com.paleoast.android.data.ExportRepository
                                    .exportReportHtml(context, data, AppRepository.pcaResult.value, AppRepository.diversityResults.value)
                                    .onSuccess { f ->
                                        com.paleoast.android.data.ExportRepository.shareFile(context, f, "text/html")
                                    }
                                    .onFailure { error = com.paleoast.android.bridge.ErrorMessages.format(context, (it as? Throwable) ?: RuntimeException("Error")) }
                            }
                        }
                    ) {
                        Icon(Icons.Filled.Description, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(stringResource(R.string.data_export_report))
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            error?.let { err ->
                ErrorCard(message = err, onRetry = { error = null })
                Spacer(Modifier.height(12.dp))
            }

            if (data == null) {
                EmptyState(
                    icon = Icons.Filled.Storage,
                    title = stringResource(R.string.data_no_data),
                    description = stringResource(R.string.data_no_data_desc),
                )
            } else {
                // P1.6.3 fix: 集中提取本地 val, 避免重复 data!!
                val d = data!!
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    DataInfoCard(d, summary)
                    // v1.6.2+: 显示行标签 (taxon) 的 PhyloPic 剪影条 — 用户在数据预览前就能看到
                    // v1.6.2 安全加固: 限到首 12 个 + 过滤非生物名 (避免 T1/T2 之类占位名触发 200+ API 请求)
                    val taxa = d.rowLabels
                        .filter { looksLikeTaxonName(it) }
                        .distinct()
                        .take(12)
                    if (taxa.isNotEmpty()) {
                        PaleoCard(contentPadding = PaddingValues(8.dp)) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text(
                                    stringResource(R.string.data_taxa_silhouettes),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                )
                                Spacer(Modifier.height(4.dp))
                                PhyloPicLeafStrip(
                                    leafNames = taxa,
                                    iconSize = 36.dp,
                                )
                            }
                        }
                    }
                    PaleoCard(contentPadding = PaddingValues(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        ) {
                            Text(
                                stringResource(R.string.data_preview),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            )
                            // 导出 PDF 按钮
                            FilledTonalButton(onClick = {
                                scope.launch {
                                    val d = data ?: return@launch
                                    val rows = d.data.mapIndexed { i, row ->
                                        buildList<String> {
                                            add(d.rowLabels.getOrNull(i) ?: "#${i + 1}")
                                            addAll(row.map { v -> if (v.isNaN()) "—" else "%.6f".format(v) })
                                        }
                                    }
                                    val headers = buildList<String> {
                                        add("Row")
                                        addAll(d.colLabels)
                                    }
                                    com.paleoast.android.ui.components.PlotPdfExporter.saveTableAsPdf(
                                        context = context,
                                        title = "Loaded data: ${d.nRows}×${d.nCols}",
                                        headers = headers,
                                        rows = rows,
                                        baseName = "data_table",
                                    ).onSuccess {
                                        com.paleoast.android.ui.components.PlotPdfExporter.sharePdfFile(context, it)
                                    }
                                }
                            }) {
                                Icon(Icons.Filled.PictureAsPdf, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text(stringResource(R.string.ord_export_pdf), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        LazyTable(data = d)
                    }
                    if (recent.isNotEmpty()) {
                        PaleoCard {
                            Text(
                                stringResource(R.string.data_recent_count_format, recent.size),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            )
                            Spacer(Modifier.height(8.dp))
                            recent.forEach { p ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                ) {
                                    Icon(
                                        Icons.Filled.FileOpen, null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.size(8.dp))
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Text(p.name, style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            stringResource(
                                                R.string.data_recent_meta_format,
                                                p.nRows, p.nCols, formatTimeAgo(p.timestamp),
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DataInfoCard(
    data: AppRepository.LoadedData,
    summary: com.paleoast.android.data.MatrixSummary?,
) {
    PaleoCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                color = Teal500.copy(alpha = 0.12f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    Icons.Filled.Storage, null,
                    tint = Teal500,
                    modifier = Modifier.padding(8.dp),
                )
            }
            Spacer(Modifier.size(12.dp))
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    data.sourceFile?.let { java.io.File(it).name } ?: stringResource(R.string.data_no_loaded),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                )
                Text(
                    stringResource(R.string.data_dim_format, data.nRows, data.nCols),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (summary != null) {
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatPill(stringResource(R.string.data_stat_sum), "%.1f".format(summary.mean.sum()))
                StatPill(stringResource(R.string.data_stat_missing), "${summary.missingCount.sum()}")
                StatPill(stringResource(R.string.data_stat_mean), "%.2f".format(summary.mean.average()))
                StatPill(stringResource(R.string.data_stat_range), "%.2f~%.2f".format(summary.min.minOrNull() ?: 0.0, summary.max.maxOrNull() ?: 0.0))
            }
        }
    }
}

@Composable
private fun StatPill(label: String, value: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(8.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                value,
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, fontWeight = FontWeight.SemiBold),
            )
        }
    }
}

private fun List<Double>.average(): Double = if (isEmpty()) 0.0 else sum() / size

@Composable
private fun formatTimeAgo(ts: Long): String {
    val diff = System.currentTimeMillis() - ts
    val ctx = androidx.compose.ui.platform.LocalContext.current
    return when {
        diff < 60_000 -> ctx.getString(R.string.time_just_now)
        diff < 3_600_000 -> ctx.getString(R.string.time_minutes_ago, diff / 60_000)
        diff < 86_400_000 -> ctx.getString(R.string.time_hours_ago, diff / 3_600_000)
        else -> ctx.getString(R.string.time_days_ago, diff / 86_400_000)
    }
}

/**
 * v1.6.2+: 简单生物名校验 — 过滤掉明显不是物种名的标签 (T1, T2, sample_1, NA, unnamed 等)
 *
 * 规则:
 *  - 必须以字母开头
 *  - 至少 3 个字母字符 (避免 "ab" 这种误判)
 *  - 不能是常见占位词 (NA / NULL / NONE / UNNAMED / UNKNOWN / SAMPLE / S)
 *  - 长度 < 50 (避免超长字符串触发奇怪请求)
 *
 * 返回 true 表示像是真实生物名, 值得查 PhyloPic.
 */
private fun looksLikeTaxonName(s: String): Boolean {
    val trimmed = s.trim()
    if (trimmed.length < 3 || trimmed.length > 50) return false
    if (!trimmed[0].isLetter()) return false
    val upper = trimmed.uppercase()
    if (upper in setOf("NA", "NULL", "NONE", "UNNAMED", "UNKNOWN", "SAMPLE", "S")) return false
    // 至少 3 个字母字符
    val letterCount = trimmed.count { it.isLetter() }
    return letterCount >= 3
}

