package com.paleoast.android.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.paleoast.android.R
import com.paleoast.android.bridge.ErrorMessages
import com.paleoast.android.data.AnalysisRepository
import com.paleoast.android.data.AnalysisResult
import com.paleoast.android.data.AppRepository
import com.paleoast.android.data.NMDSResult
import com.paleoast.android.data.PCAResult
import com.paleoast.android.data.PCoAResult
import com.paleoast.android.ui.components.AnalysisResultWrapper
import com.paleoast.android.ui.components.Biplot
import com.paleoast.android.ui.components.BiplotData
import com.paleoast.android.ui.components.EmptyState
import com.paleoast.android.ui.components.ErrorCard
import com.paleoast.android.ui.components.LoadingState
import com.paleoast.android.ui.components.ScatterPlot
import com.paleoast.android.ui.components.ScreenHeader
import com.paleoast.android.ui.components.ScreenScaffold
import com.paleoast.android.ui.components.rememberPlotGraphicsLayer
import com.paleoast.android.ui.components.saveGraphicsLayerAsPng
import com.paleoast.android.ui.components.shareImageFile
import androidx.compose.ui.draw.drawWithContent
import com.paleoast.android.ui.theme.Amber500
import com.paleoast.android.ui.theme.Amber600
import com.paleoast.android.ui.theme.InfoBlue
import com.paleoast.android.ui.theme.Teal500
import com.paleoast.android.ui.theme.Teal600
import com.paleoast.android.ui.theme.Teal700
import kotlinx.coroutines.launch

/**
 * 排序分析 — PCA / PCoA / NMDS (Tab 切换)
 */
@Composable
fun OrdinationScreen(contentPadding: PaddingValues = PaddingValues(0.dp)) {
    var tab by remember { mutableStateOf(0) }
    val tabs = listOf(
        stringResource(R.string.tab_pca_label),
        stringResource(R.string.tab_pcoa_label),
        stringResource(R.string.tab_nmds_label),
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    Key.DirectionRight -> {
                        tab = (tab + 1) % tabs.size
                        true
                    }
                    Key.DirectionLeft -> {
                        tab = if (tab == 0) tabs.size - 1 else tab - 1
                        true
                    }
                    else -> false
                }
            },
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            ScreenHeader(
                icon = Icons.Filled.Analytics,
                iconTint = Teal500,
                title = stringResource(R.string.ord_title),
                subtitle = stringResource(R.string.ord_subtitle),
            )
            Spacer(Modifier.height(8.dp))
            SecondaryTabRow(selectedTabIndex = tab) {
                tabs.forEachIndexed { i, label ->
                    Tab(
                        selected = tab == i,
                        onClick = { tab = i },
                        text = { Text(label, fontWeight = FontWeight.SemiBold) },
                    )
                }
            }
        }
        when (tab) {
            0 -> PCATab()
            1 -> PCoATab()
            2 -> NMDSTab()
        }
    }
}

@Composable
private fun PCATab() {
    val repo = remember { AnalysisRepository() }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val plotLayer = rememberPlotGraphicsLayer()
    val data by AppRepository.data.collectAsState()
    val result by AppRepository.pcaResult.collectAsState()
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var nComponents by remember { mutableStateOf(2) }
    var standardize by remember { mutableStateOf(true) }

    val runLabel = stringResource(R.string.ord_pca_label)
    val resetLabel = stringResource(R.string.action_reset)
    val loadingMsg = stringResource(R.string.ord_pca_loading)
    val pcaComponentsLabel = stringResource(R.string.ord_pca_components)
    val standardizeLabel = stringResource(R.string.ord_standardize)
    val yesLabel = stringResource(R.string.ord_yes)
    val noLabel = stringResource(R.string.ord_no)
    val noDataTitle = stringResource(R.string.ord_no_data)
    val noDataDesc = stringResource(R.string.ord_no_data_desc)
    val waitingLabel = stringResource(R.string.status_waiting)
    val waitDescFmt = stringResource(R.string.ord_pca_wait_desc_format)
    val axis1Label = stringResource(R.string.ord_axis1)
    val axis2Label = stringResource(R.string.ord_axis2)
    val cumulativeLabel = stringResource(R.string.ord_cumulative)
    val pcaResultTitle = stringResource(R.string.ord_pca_result)
    val pcaSubtitleFmt = stringResource(R.string.ord_pca_subtitle_format)
    val biplotLabel = stringResource(R.string.ord_biplot_loadings)
    val pcaBiplotTitle = stringResource(R.string.ord_biplot_pca_title)
    val exportPngLabel = stringResource(R.string.ord_export_png)
    val exportPdfLabel = stringResource(R.string.ord_export_pdf)
    val loadingsTitleFmt = stringResource(R.string.ord_loadings_title_format)
    val loadingArrowFmt = stringResource(R.string.ord_loading_arrow_format)

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        if (data == null) {
            EmptyState(
                icon = Icons.Filled.Analytics,
                title = noDataTitle,
                description = noDataDesc,
            )
        } else {
            Spacer(Modifier.height(12.dp))
            // 控件
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = {
                        scope.launch {
                            loading = true
                            error = null
                            // P1.6.3 fix: 消除 data!! 强制解包
                            val d = data ?: run {
                                error = ErrorMessages.format(
                                    ctx,
                                    AnalysisResult.Failure(ctx.getString(R.string.error_no_data), "StateError"),
                                )
                                loading = false
                                return@launch
                            }
                            val r = repo.pcaRun(d.data, nComponents, standardize)
                            when (r) {
                                is AnalysisResult.Success -> AppRepository.setPCAResult(r.data)
                                is AnalysisResult.Failure -> error = ErrorMessages.format(ctx, r)
                            }
                            loading = false
                        }
                    },
                    enabled = !loading,
                    colors = ButtonDefaults.buttonColors(containerColor = Teal700),
                ) {
                    if (loading) {
                        CircularProgressIndicator(strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp))
                    } else {
                        Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.size(6.dp))
                    Text(runLabel)
                }
                FilledTonalButton(onClick = { AppRepository.setPCAResult(null); error = null }) {
                    Text(resetLabel)
                }
            }
            Spacer(Modifier.height(8.dp))
            // 参数
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(pcaComponentsLabel, style = MaterialTheme.typography.bodyMedium)
                listOf(2, 3).forEach { n ->
                    FilterChip2(label = "${n}D", selected = nComponents == n) { nComponents = n }
                }
                Spacer(Modifier.size(12.dp))
                Text(standardizeLabel, style = MaterialTheme.typography.bodyMedium)
                FilterChip2(label = yesLabel, selected = standardize) { standardize = true }
                FilterChip2(label = noLabel, selected = !standardize) { standardize = false }
            }
            error?.let { Spacer(Modifier.height(8.dp)); ErrorCard(message = it, onRetry = { error = null }) }
            Spacer(Modifier.height(8.dp))
            when {
                loading -> LoadingState(loadingMsg)
                result != null -> {
                    // P1.6.3 fix: 提取本地 val, 集中管理 nullable state, 避免重复 data!!
                    val d = data!!
                    val r = result!!
                    PCAResultView(
                        result = r,
                        rowLabels = d.rowLabels,
                        colLabels = d.colLabels,
                        axis1Label = axis1Label,
                        axis2Label = axis2Label,
                        cumulativeLabel = cumulativeLabel,
                        pcaResultTitle = pcaResultTitle,
                        pcaSubtitleFmt = pcaSubtitleFmt,
                        biplotLabel = biplotLabel,
                        pcaBiplotTitle = pcaBiplotTitle,
                        exportPngLabel = exportPngLabel,
                        exportPdfLabel = exportPdfLabel,
                        loadingsTitleFmt = loadingsTitleFmt,
                        loadingArrowFmt = loadingArrowFmt,
                    )
                }
                else -> {
                    // P1.6.3 fix: 提取本地 val
                    val d = data!!
                    EmptyState(
                        icon = Icons.Filled.AutoGraph,
                        title = waitingLabel,
                        description = waitDescFmt.format(d.nRows, d.nCols),
                    )
                }
            }
        }
    }
}

@Composable
private fun PCAResultView(
    result: PCAResult,
    rowLabels: List<String>,
    colLabels: List<String>,
    axis1Label: String,
    axis2Label: String,
    cumulativeLabel: String,
    pcaResultTitle: String,
    pcaSubtitleFmt: String,
    biplotLabel: String,
    pcaBiplotTitle: String,
    exportPngLabel: String,
    exportPdfLabel: String,
    loadingsTitleFmt: String,
    loadingArrowFmt: String,
) {
    val r = result
    val explained = r.explainedVariance
    // P1.6.3 fix: 用 i18n 资源, 替换 Biplot 内部硬编码的 "PC1" / "PC2"
    val pcaAxis1LabelFmt = stringResource(R.string.ord_axis_pc1_with_var)
    val pcaAxis2LabelFmt = stringResource(R.string.ord_axis_pc2_with_var)
    val chips = listOfNotNull(
        if (explained.isNotEmpty()) Triple("PC1", "%.2f%%".format(explained[0] * 100), Teal500) else null,
        if (explained.size > 1) Triple("PC2", "%.2f%%".format(explained[1] * 100), Amber500) else null,
        if (explained.size > 2) Triple("PC3", "%.2f%%".format(explained.getOrNull(2)?.times(100) ?: 0.0), InfoBlue) else null,
        if (r.cumulativeVariance.isNotEmpty()) Triple(cumulativeLabel, "%.2f%%".format(r.cumulativeVariance.last() * 100), Teal700) else null,
    )
    // 自动按 rowLabels 推断 groups (前缀匹配, 例如 "setosa_0" → "setosa")
    val groups = rowLabels.map { it.substringBeforeLast("_", it) }
    val groupSet = groups.distinct().sorted()

    val ctx = LocalContext.current
    val plotLayer = rememberPlotGraphicsLayer()
    val pngScope = rememberCoroutineScope()

    // v1.6.0+: BiplotData — 散点 (scores) + 加载箭头 (loadings) + 组着色
    val biplotScores: List<Pair<Double, Double>> = r.scores.map { row ->
        (row.getOrNull(0) ?: 0.0) to (row.getOrNull(1) ?: 0.0)
    }
    val biplotLoadings: List<Pair<Pair<Double, Double>, String>> =
        if (r.loadings.size >= 2 && r.loadings[0].isNotEmpty()) {
            val nFeatures = r.loadings[0].size
            (0 until nFeatures).map { i ->
                val lx = r.loadings[0].getOrNull(i) ?: 0.0
                val ly = r.loadings[1].getOrNull(i) ?: 0.0
                val label = colLabels.getOrNull(i) ?: "f${i + 1}"
                (lx to ly) to label
            }
        } else emptyList()
    val biplotData = BiplotData(
        title = pcaBiplotTitle,
        scores = biplotScores,
        loadings = biplotLoadings,
        groupLabels = groups,
        // P1.6.3 fix: 把硬编码 "PC1" / "PC2" 替换为 i18n 带 variance 的标签
        xLabel = pcaAxis1LabelFmt.format((r.explainedVariance.getOrNull(0) ?: 0.0) * 100),
        yLabel = pcaAxis2LabelFmt.format((r.explainedVariance.getOrNull(1) ?: 0.0) * 100),
    )

    AnalysisResultWrapper(
        title = pcaResultTitle,
        subtitle = pcaSubtitleFmt.format(r.method, r.nComponents, rowLabels.size),
        chips = chips,
    ) {
        Box(modifier = Modifier
            .fillMaxWidth()
            // v0.8.0+: 自适应 — 平板可更大, 小屏不至于压扁
            .heightIn(min = 280.dp, max = 480.dp)
            .drawWithContent {
                drawContent()
                plotLayer.record { this@drawWithContent }
            }
        ) {
            Biplot(
                data = biplotData,
                modifier = Modifier.fillMaxSize(),
                contentDesc = "Biplot: $axis1Label vs $axis2Label, ${r.scores.size} samples across ${groupSet.size} groups",
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
            FilledTonalButton(onClick = {
                pngScope.launch {
                    saveGraphicsLayerAsPng(ctx, plotLayer, "pca_plot").onSuccess { shareImageFile(ctx, it) }
                }
            }) {
                Icon(Icons.Filled.Save, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(4.dp))
                Text(exportPngLabel)
            }
            FilledTonalButton(onClick = {
                pngScope.launch {
                    com.paleoast.android.ui.components.PlotPdfExporter.saveGraphicsLayerAsPdf(
                        context = ctx,
                        layer = plotLayer,
                        title = biplotLabel,
                        baseName = "pca_plot",
                    ).onSuccess { com.paleoast.android.ui.components.PlotPdfExporter.sharePdfFile(ctx, it) }
                }
            }) {
                Icon(Icons.Filled.PictureAsPdf, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(4.dp))
                Text(exportPdfLabel)
            }
        }
        // 加载箭头: 取 PC1/PC2 的 loadings, 缩放到与数据同尺度
        if (r.loadings.isNotEmpty() && r.loadings.size >= 2) {
            val loadings = r.loadings
            val nFeatures = loadings[0].size
            val xRange = (r.scores.map { it[0] }.max() - r.scores.map { it[0] }.min()).coerceAtLeast(1e-9)
            val yRange = (r.scores.map { it[1] }.max() - r.scores.map { it[1] }.min()).coerceAtLeast(1e-9)
            val maxLoad = maxOf(
                loadings[0].maxOf { kotlin.math.abs(it) },
                loadings[1].maxOf { kotlin.math.abs(it) },
                1e-9
            )
            val arrowScale = (minOf(xRange, yRange) * 0.35) / maxLoad
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        loadingsTitleFmt.format(nFeatures),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        loadings[0].indices.joinToString("  ") { i ->
                            val vx = loadings[0][i] * arrowScale
                            val vy = loadings[1][i] * arrowScale
                            val mag = kotlin.math.sqrt(vx * vx + vy * vy)
                            val deg = kotlin.math.atan2(vy, vx) * 180 / Math.PI
                            loadingArrowFmt.format(i + 1, "%.2f".format(mag), deg.toInt())
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun PCoATab() {
    val repo = remember { AnalysisRepository() }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val result by AppRepository.pcoaResult.collectAsState()
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var distanceMetric by remember { mutableStateOf("bray") }

    val runLabel = stringResource(R.string.ord_pcoa_label)
    val resetLabel = stringResource(R.string.action_reset)
    val distanceLabel = stringResource(R.string.ord_distance_label)
    val loadingMsg = stringResource(R.string.ord_pcoa_loading)
    val noDataTitle = stringResource(R.string.ord_no_data)
    val noDataDesc = stringResource(R.string.ord_no_data_desc)
    val waitingLabel = stringResource(R.string.status_waiting)
    val waitDesc = stringResource(R.string.ord_pcoa_wait_desc)
    val axis1Label = stringResource(R.string.ord_axis1)
    val axis2Label = stringResource(R.string.ord_axis2)
    val cumulativeLabel = stringResource(R.string.ord_cumulative)
    val distanceNameLabel = stringResource(R.string.ord_distance)
    val pcoaResultTitle = stringResource(R.string.ord_pcoa_result)
    val pcoaSubtitleFmt = stringResource(R.string.ord_pcoa_subtitle_format)
    val pcoaBiplotTitle = stringResource(R.string.ord_biplot_pcoa_title)
    var showHeatmap by remember { mutableStateOf(false) }
    val showHeatmapLabel = stringResource(R.string.ord_show_heatmap)
    val hideHeatmapLabel = stringResource(R.string.ord_hide_heatmap)

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        if (data == null) {
            EmptyState(icon = Icons.Filled.Analytics, title = noDataTitle, description = noDataDesc)
        } else {
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = {
                        scope.launch {
                            loading = true
                            error = null
                            // P1.6.3 fix: 消除 data!! 强制解包
                            val d = data ?: run {
                                error = ErrorMessages.format(
                                    ctx,
                                    AnalysisResult.Failure(ctx.getString(R.string.error_no_data), "StateError"),
                                )
                                loading = false
                                return@launch
                            }
                            val r = repo.pcoaRun(d.data, distanceMetric, 2)
                            when (r) {
                                is AnalysisResult.Success -> AppRepository.setPCoAResult(r.data)
                                is AnalysisResult.Failure -> error = ErrorMessages.format(ctx, r)
                            }
                            loading = false
                        }
                    },
                    enabled = !loading,
                    colors = ButtonDefaults.buttonColors(containerColor = Teal700),
                ) {
                    if (loading) {
                        CircularProgressIndicator(strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp))
                    } else {
                        Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.size(6.dp))
                    Text(runLabel)
                }
                FilledTonalButton(onClick = { AppRepository.setPCoAResult(null); error = null }) { Text(resetLabel) }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(distanceLabel, style = MaterialTheme.typography.bodyMedium)
                listOf("bray", "euclidean", "jaccard").forEach { d ->
                    FilterChip2(label = d, selected = distanceMetric == d) { distanceMetric = d }
                }
            }
            error?.let { Spacer(Modifier.height(8.dp)); ErrorCard(message = it, onRetry = { error = null }) }
            Spacer(Modifier.height(8.dp))
            when {
                loading -> LoadingState(loadingMsg)
                result != null -> {
                    val r = result!!
                    val cumvar = r.proportionExplained.take(2).sum()
                    val chips = listOf(
                        Triple(axis1Label, "%.2f%%".format((r.proportionExplained.getOrNull(0) ?: 0.0) * 100), Teal500),
                        Triple(axis2Label, "%.2f%%".format((r.proportionExplained.getOrNull(1) ?: 0.0) * 100), Amber500),
                        Triple(cumulativeLabel, "%.2f%%".format(cumvar * 100), Teal700),
                        Triple(distanceNameLabel, r.distanceMetric, InfoBlue),
                    )
                    // P1.6.3 fix: 提取本地 val, 集中管理 nullable data
                    val d = data!!
                    val groups = d.rowLabels.map { it.substringBeforeLast("_", it) }
                    val groupSet = groups.distinct().sorted()
                    // v1.6.0+: BiplotData — PCoA 没有 loadings 概念, 仅散点 + 组着色
                    val biplotScores: List<Pair<Double, Double>> = r.coordinates.map { row ->
                        (row.getOrNull(0) ?: 0.0) to (row.getOrNull(1) ?: 0.0)
                    }
                    val biplotData = BiplotData(
                        title = pcoaBiplotTitle,
                        scores = biplotScores,
                        loadings = emptyList(),
                        groupLabels = groups,
                        // P1.6.3 fix: PCoA 用通用 "轴 1" / "轴 2" 标签 (i18n)
                        xLabel = axis1Label,
                        yLabel = axis2Label,
                    )
                    AnalysisResultWrapper(
                        title = pcoaResultTitle,
                        subtitle = pcoaSubtitleFmt.format(r.coordinates.size, r.distanceMetric),
                        chips = chips,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(bottom = 6.dp).fillMaxWidth(),
                        ) {
                            FilledTonalButton(onClick = { showHeatmap = !showHeatmap }) {
                                Icon(Icons.Filled.GridOn, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text(if (showHeatmap) hideHeatmapLabel else showHeatmapLabel)
                            }
                        }
                        if (showHeatmap && r.distanceMatrix.isNotEmpty()) {
                            com.paleoast.android.ui.components.HeatmapView(
                                matrix = r.distanceMatrix,
                                labels = r.rowLabels.ifEmpty { d.rowLabels },
                                metric = r.distanceMetric,
                                modifier = Modifier.fillMaxSize().height(420.dp),
                            )
                        } else {
                            Biplot(
                                data = biplotData,
                                modifier = Modifier.fillMaxSize(),
                                contentDesc = "PCoA biplot: $axis1Label vs $axis2Label, ${r.coordinates.size} samples across ${groupSet.size} groups",
                            )
                        }
                    }
                }
                else -> EmptyState(icon = Icons.Filled.AutoGraph, title = waitingLabel, description = waitDesc)
            }
        }
    }
}

@Composable
private fun NMDSTab() {
    val repo = remember { AnalysisRepository() }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val result by AppRepository.nmdsResult.collectAsState()
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var distanceMetric by remember { mutableStateOf("bray") }

    val runLabel = stringResource(R.string.ord_nmds_label)
    val resetLabel = stringResource(R.string.action_reset)
    val distanceLabel = stringResource(R.string.ord_distance_label)
    val loadingMsg = stringResource(R.string.ord_nmds_loading)
    val noDataTitle = stringResource(R.string.ord_no_data)
    val noDataDesc = stringResource(R.string.ord_no_data_desc)
    val waitingLabel = stringResource(R.string.status_waiting)
    val waitDesc = stringResource(R.string.ord_nmds_wait_desc)
    val stressLabel = stringResource(R.string.ord_stress)
    val qualityLabel = stringResource(R.string.ord_quality)
    val itersLabel = stringResource(R.string.ord_iterations)
    val convergedLabel = stringResource(R.string.ord_converged)
    val yesLabel = stringResource(R.string.ord_yes)
    val noLabel = stringResource(R.string.ord_no)
    val stressExcellent = stringResource(R.string.ord_stress_excellent)
    val stressGood = stringResource(R.string.ord_stress_good)
    val stressFair = stringResource(R.string.ord_stress_fair)
    val stressPoor = stringResource(R.string.ord_stress_poor)
    val nmdsResultTitle = stringResource(R.string.ord_nmds_result)
    val nmdsSubtitle = stringResource(R.string.ord_nmds_subtitle)
    val nmdsPlotTitle = stringResource(R.string.ord_nmds_plot)

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        if (data == null) {
            EmptyState(icon = Icons.Filled.Analytics, title = noDataTitle, description = noDataDesc)
        } else {
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = {
                        scope.launch {
                            loading = true
                            error = null
                            // P1.6.3 fix: 消除 data!! 强制解包
                            val d = data ?: run {
                                error = ErrorMessages.format(
                                    ctx,
                                    AnalysisResult.Failure(ctx.getString(R.string.error_no_data), "StateError"),
                                )
                                loading = false
                                return@launch
                            }
                            val r = repo.nmdsRun(d.data, distanceMetric, 2, nInit = 4)
                            when (r) {
                                is AnalysisResult.Success -> AppRepository.setNMDSResult(r.data)
                                is AnalysisResult.Failure -> error = ErrorMessages.format(ctx, r)
                            }
                            loading = false
                        }
                    },
                    enabled = !loading,
                    colors = ButtonDefaults.buttonColors(containerColor = Teal700),
                ) {
                    if (loading) {
                        CircularProgressIndicator(strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp))
                    } else {
                        Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.size(6.dp))
                    Text(runLabel)
                }
                FilledTonalButton(onClick = { AppRepository.setNMDSResult(null); error = null }) { Text(resetLabel) }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(distanceLabel, style = MaterialTheme.typography.bodyMedium)
                listOf("bray", "euclidean", "jaccard").forEach { d ->
                    FilterChip2(label = d, selected = distanceMetric == d) { distanceMetric = d }
                }
            }
            error?.let { Spacer(Modifier.height(8.dp)); ErrorCard(message = it, onRetry = { error = null }) }
            Spacer(Modifier.height(8.dp))
            when {
                loading -> LoadingState(loadingMsg)
                result != null -> {
                    val r = result!!
                    val stress = r.stress
                    val stressLabelText = when {
                        stress < 0.05 -> stressExcellent
                        stress < 0.10 -> stressGood
                        stress < 0.20 -> stressFair
                        else -> stressPoor
                    }
                    val chips = listOf(
                        Triple(stressLabel, "%.4f".format(stress), Teal500),
                        Triple(qualityLabel, stressLabelText, Amber500),
                        Triple(itersLabel, "${r.nIterations}", InfoBlue),
                        Triple(convergedLabel, if (r.converged) yesLabel else noLabel, if (r.converged) Teal500 else Amber600),
                    )
                    // P1.6.3 fix: 提取本地 val, 集中管理 nullable data
                    val d = data!!
                    val groups = d.rowLabels.map { it.substringBeforeLast("_", it) }
                    val groupSet = groups.distinct().sorted()
                    val groupIdx = groups.map { groupSet.indexOf(it) }
                    AnalysisResultWrapper(
                        title = nmdsResultTitle,
                        subtitle = nmdsSubtitle,
                        chips = chips,
                    ) {
                        ScatterPlot(
                            points = r.coordinates,
                            labels = r.rowLabels.ifEmpty { d.rowLabels },
                            groups = groupIdx,
                            groupNames = groupSet,
                            xLabel = "NMDS 1",
                            yLabel = "NMDS 2",
                            title = nmdsPlotTitle,
                            showEllipses = true,
                            showLabels = true,
                        )
                    }
                }
                else -> EmptyState(icon = Icons.Filled.AutoGraph, title = waitingLabel, description = waitDesc)
            }
        }
    }
}

@Composable
private fun FilterChip2(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.height(32.dp),
        onClick = onClick,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        )
    }
}
