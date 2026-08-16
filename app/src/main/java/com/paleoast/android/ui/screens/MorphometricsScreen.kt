package com.paleoast.android.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Biotech
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryTabRow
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paleoast.android.R
import com.paleoast.android.data.AnalysisRepository
import com.paleoast.android.data.AnalysisResult
import com.paleoast.android.data.AppRepository
import com.paleoast.android.bridge.PaleoPython
import com.paleoast.android.ui.components.AnalysisTab
import com.paleoast.android.ui.components.EmptyState
import com.paleoast.android.ui.components.ErrorCard
import com.paleoast.android.ui.components.LoadingState
import com.paleoast.android.ui.components.PaleoCard
import com.paleoast.android.ui.components.PhyloPicIcon
import com.paleoast.android.ui.components.PhyloPicLeafStrip
import com.paleoast.android.ui.components.ScreenHeader
import com.paleoast.android.ui.components.ScreenScaffold
import com.paleoast.android.ui.components.StatChipRow
import com.paleoast.android.ui.components.TpsDeformationData
import com.paleoast.android.ui.components.TpsDeformationGrid
import com.paleoast.android.ui.theme.Mono
import com.paleoast.android.ui.theme.PlotPalette
import com.paleoast.android.ui.theme.Teal500
import com.paleoast.android.ui.theme.Teal700
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

/**
 * 形态测量 — 2D/3D GPA + TPS
 */
@Composable
fun MorphometricsScreen(contentPadding: PaddingValues = PaddingValues(0.dp)) {
    var tab by remember { mutableStateOf(0) }
    val tabs = listOf(
        stringResource(R.string.morpho_tab_2d),
        stringResource(R.string.morpho_tab_3d),
        stringResource(R.string.morpho_tab_tps),
        stringResource(R.string.morpho_tab_3d_gpa),
        stringResource(R.string.morpho_tab_3d_tps),
    )

    Column(
        modifier = Modifier.fillMaxSize().padding(contentPadding)
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            ScreenHeader(
                icon = Icons.Filled.Biotech,
                iconTint = Teal700,
                title = stringResource(R.string.morpho_title),
                subtitle = stringResource(R.string.morpho_subtitle),
            )
            Spacer(Modifier.height(8.dp))
            SecondaryTabRow(selectedTabIndex = tab) {
                tabs.forEachIndexed { i, label ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(label, fontWeight = FontWeight.SemiBold) })
                }
            }
        }
        when (tab) {
            0 -> GPATab(is3D = false)
            1 -> GPATab(is3D = true)
            2 -> TPSTab()
            3 -> Gpa3dTab()
            4 -> Tps3dTab()
        }
    }
}

@Composable
private fun GPATab(is3D: Boolean) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<GPAResult?>(null) }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        PaleoCard {
            Text(
                if (is3D) stringResource(R.string.morpho_gpa_3d_title) else stringResource(R.string.morpho_gpa_2d_title),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.morpho_gpa_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.morpho_demo_landmarks),
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        scope.launch {
                            loading = true
                            error = null
                            try {
                                // 用 demo 2D/3D landmarks
                                val landmarks: List<List<Double>> = if (is3D) {
                                    // 4 specimens × 8 landmarks × 3
                                    listOf(
                                        listOf(0.0, 0.0, 0.0, 1.0, 0.0, 0.5, 0.8, 0.5, 0.2, 1.0, 0.5, 0.3, 0.4, 1.0, 0.5, 0.0, 0.3, 0.7, 0.7, 0.2, 0.5, 0.4, 0.8, 0.0),
                                        listOf(0.1, 0.1, 0.0, 1.1, 0.1, 0.5, 0.9, 0.6, 0.3, 1.1, 0.6, 0.4, 0.5, 1.1, 0.6, 0.1, 0.4, 0.8, 0.8, 0.3, 0.6, 0.5, 0.9, 0.1),
                                        listOf(-0.1, 0.0, 0.1, 0.9, 0.0, 0.5, 0.7, 0.5, 0.1, 0.9, 0.5, 0.2, 0.4, 0.9, 0.5, 0.0, 0.3, 0.7, 0.6, 0.2, 0.4, 0.4, 0.7, 0.0),
                                        listOf(0.0, 0.1, 0.0, 1.0, 0.1, 0.4, 0.8, 0.5, 0.2, 1.0, 0.5, 0.3, 0.4, 1.0, 0.5, 0.1, 0.3, 0.7, 0.7, 0.3, 0.5, 0.5, 0.8, 0.0),
                                    )
                                } else {
                                    // 4 specimens × 8 landmarks × 2
                                    listOf(
                                        listOf(0.0, 0.0, 1.0, 0.0, 0.5, 0.8, 0.5, 0.2, 1.0, 0.5, 0.3, 0.4, 1.0, 0.5, 0.0, 0.7),
                                        listOf(0.1, 0.1, 1.1, 0.1, 0.6, 0.9, 0.6, 0.3, 1.1, 0.6, 0.4, 0.5, 1.1, 0.6, 0.1, 0.8),
                                        listOf(-0.1, 0.0, 0.9, 0.0, 0.5, 0.7, 0.5, 0.1, 0.9, 0.5, 0.2, 0.4, 0.9, 0.5, 0.0, 0.6),
                                        listOf(0.0, 0.1, 1.0, 0.1, 0.4, 0.8, 0.5, 0.2, 1.0, 0.5, 0.3, 0.4, 1.0, 0.5, 0.1, 0.7),
                                    )
                                }
                                val funcName = if (is3D) "gpa_run_3d" else "gpa_run_2d"
                                val r = PaleoPython.callApi(funcName, landmarks)
                                when (r) {
                                    is com.paleoast.android.bridge.ApiResult.Success -> {
                                        result = GPAResult.from(r.data)
                                    }
                                    is com.paleoast.android.bridge.ApiResult.Failure -> error = com.paleoast.android.bridge.ErrorMessages.format(ctx, r)
                                }
                            } catch (t: Throwable) {
                                error = com.paleoast.android.bridge.ErrorMessages.format(ctx, t)
                            }
                            loading = false
                        }
                    },
                    enabled = !loading,
                    colors = ButtonDefaults.buttonColors(containerColor = Teal700),
                ) {
                    if (loading) CircularProgressIndicator(strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp))
                    else Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(stringResource(R.string.morpho_run_gpa))
                }
                FilledTonalButton(onClick = { result = null; error = null }) { Text(stringResource(R.string.morpho_reset)) }
            }
        }
        Spacer(Modifier.height(12.dp))
        error?.let { ErrorCard(message = it, onRetry = { error = null }); Spacer(Modifier.height(8.dp)) }
        when {
            loading -> LoadingState(stringResource(R.string.morpho_loading))
            result != null -> GPAVisualization(result!!, is3D)
            else -> EmptyState(
                icon = Icons.Filled.Biotech,
                title = stringResource(R.string.morpho_wait_title),
                description = stringResource(R.string.morpho_wait_desc),
            )
        }
    }
}

data class GPAResult(
    val aligned: List<List<List<Double>>>,
    val meanShape: List<List<Double>>,
    val centroidSizes: List<Double>,
) {
    companion object {
        fun from(m: Map<String, Any?>): GPAResult {
            @Suppress("UNCHECKED_CAST")
            val aligned = (m["aligned"] as? List<List<List<Double>>>) ?: emptyList()
            @Suppress("UNCHECKED_CAST")
            val mean = (m["mean_shape"] as? List<List<Double>>) ?: emptyList()
            @Suppress("UNCHECKED_CAST")
            val cs = (m["centroid_sizes"] as? List<Double>) ?: emptyList()
            return GPAResult(aligned, mean, cs)
        }
    }
}

@Composable
private fun GPAVisualization(r: GPAResult, is3D: Boolean) {
    PaleoCard(contentPadding = PaddingValues(0.dp)) {
        Column {
            androidx.compose.material3.Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(stringResource(R.string.morpho_gpa_result_title), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                    Text(
                        stringResource(
                            R.string.morpho_result_meta,
                            r.aligned.size,
                            r.aligned.firstOrNull()?.size ?: 0,
                            if (is3D) stringResource(R.string.morpho_dim_3d) else stringResource(R.string.morpho_dim_2d),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                r.centroidSizes.forEachIndexed { i, cs ->
                    StatChipRow(
                        chips = listOf(
                            Triple(
                                stringResource(R.string.morpho_specimen_n, i + 1),
                                stringResource(R.string.morpho_centroid_size_format, cs),
                                Teal500,
                            )
                        ),
                    )
                }
            }
            // 简单叠加图
            if (is3D) {
                // 3D: 3 个 2D 投影面 (XY / XZ / YZ) 叠加
                Row(
                    modifier = Modifier.fillMaxWidth().height(420.dp).padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GPAProjection(r, dims = intArrayOf(0, 1), labelX = "X", labelY = "Y", modifier = Modifier.weight(1f).fillMaxSize())
                    GPAProjection(r, dims = intArrayOf(0, 2), labelX = "X", labelY = "Z", modifier = Modifier.weight(1f).fillMaxSize())
                    GPAProjection(r, dims = intArrayOf(1, 2), labelX = "Y", labelY = "Z", modifier = Modifier.weight(1f).fillMaxSize())
                }
            } else {
                Box(
                    modifier = Modifier.fillMaxWidth().height(380.dp).padding(16.dp),
                ) {
                    GPAOverlay(r)
                }
            }
            // v1.6.2+: 关联剪影预览 — 用 4 个标志性古生物类别作 PhyloPic 入口
            Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp)) {
                Text(
                    stringResource(R.string.morpho_phylopic_label),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                )
                Spacer(Modifier.height(4.dp))
                PhyloPicLeafStrip(
                    leafNames = listOf("ammonite", "trilobite", "dinosaur", "fish", "leaf"),
                    iconSize = 40.dp,
                )
            }
        }
    }
}

@Composable
private fun GPAOverlay(r: GPAResult) {
    val measurer = rememberTextMeasurer()
    val cs = MaterialTheme.colorScheme
    val allPoints = r.aligned.flatten().flatten().filter { !it.isNaN() }
    if (allPoints.isEmpty()) return
    val xMin = allPoints.filterIndexed { i, _ -> i % 2 == 0 }.min()
    val xMax = allPoints.filterIndexed { i, _ -> i % 2 == 0 }.max()
    val yMin = allPoints.filterIndexed { i, _ -> i % 2 == 1 }.min()
    val yMax = allPoints.filterIndexed { i, _ -> i % 2 == 1 }.max()
    val xRange = (xMax - xMin).coerceAtLeast(0.01)
    val yRange = (yMax - yMin).coerceAtLeast(0.01)
    val pad = 0.1
    val xMinP = xMin - xRange * pad
    val yMinP = yMin - yRange * pad
    val xMaxP = xMax + xRange * pad
    val yMaxP = yMax + yRange * pad
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .semantics {
                this.contentDescription = "GPA overlay: ${r.aligned.size} specimens × ${(r.aligned.firstOrNull()?.size ?: 0)} landmarks with consensus mean shape"
            },
    ) {
        val w = size.width
        val h = size.height
        val left = 48f
        val bottom = 32f
        val right = 16f
        val top = 16f
        val plotW = w - left - right
        val plotH = h - top - bottom
        // 网格
        for (i in 0..5) {
            val xf = i.toFloat() / 5
            val xPos = left + plotW * xf
            drawLine(cs.outlineVariant, Offset(xPos, top), Offset(xPos, top + plotH), strokeWidth = 1f)
        }
        for (i in 0..5) {
            val yf = i.toFloat() / 5
            val yPos = top + plotH * (1f - yf)
            drawLine(cs.outlineVariant, Offset(left, yPos), Offset(left + plotW, yPos), strokeWidth = 1f)
        }
        drawLine(cs.onSurface, Offset(left, top), Offset(left, top + plotH), strokeWidth = 1.5f)
        drawLine(cs.onSurface, Offset(left, top + plotH), Offset(left + plotW, top + plotH), strokeWidth = 1.5f)
        // 0线
        if (xMinP < 0 && xMaxP > 0) {
            val x0 = left + plotW * ((-xMinP) / (xMaxP - xMinP)).toFloat()
            drawLine(cs.outline, Offset(x0, top), Offset(x0, top + plotH), strokeWidth = 1f)
        }
        if (yMinP < 0 && yMaxP > 0) {
            val y0 = top + plotH * (1f - (-yMinP / (yMaxP - yMinP)).toFloat())
            drawLine(cs.outline, Offset(left, y0), Offset(left + plotW, y0), strokeWidth = 1f)
        }
        // 每个样本
        r.aligned.forEachIndexed { specIdx, specimen ->
            val color = PlotPalette[specIdx % PlotPalette.size]
            // 连线 (顺序连接)
            if (specimen.size >= 2) {
                val path = Path()
                specimen.forEachIndexed { idx, lm ->
                    val xf = ((lm[0] - xMinP) / (xMaxP - xMinP)).toFloat().coerceIn(0f, 1f)
                    val yf = ((lm[1] - yMinP) / (yMaxP - yMinP)).toFloat().coerceIn(0f, 1f)
                    val pos = Offset(left + plotW * xf, top + plotH * (1f - yf))
                    if (idx == 0) path.moveTo(pos.x, pos.y) else path.lineTo(pos.x, pos.y)
                }
                drawPath(path, color.copy(alpha = 0.5f), style = Stroke(width = 1.2f))
            }
            // 点
            specimen.forEach { lm ->
                val xf = ((lm[0] - xMinP) / (xMaxP - xMinP)).toFloat().coerceIn(0f, 1f)
                val yf = ((lm[1] - yMinP) / (yMaxP - yMinP)).toFloat().coerceIn(0f, 1f)
                val pos = Offset(left + plotW * xf, top + plotH * (1f - yf))
                drawCircle(color, radius = 3.5f, center = pos)
            }
        }
        // 平均形态
        if (r.meanShape.isNotEmpty()) {
            val path = Path()
            r.meanShape.forEachIndexed { idx, lm ->
                val xf = ((lm[0] - xMinP) / (xMaxP - xMinP)).toFloat().coerceIn(0f, 1f)
                val yf = ((lm[1] - yMinP) / (yMaxP - yMinP)).toFloat().coerceIn(0f, 1f)
                val pos = Offset(left + plotW * xf, top + plotH * (1f - yf))
                if (idx == 0) path.moveTo(pos.x, pos.y) else path.lineTo(pos.x, pos.y)
            }
            drawPath(path, cs.onSurface, style = Stroke(width = 2.5f))
            r.meanShape.forEach { lm ->
                val xf = ((lm[0] - xMinP) / (xMaxP - xMinP)).toFloat().coerceIn(0f, 1f)
                val yf = ((lm[1] - yMinP) / (yMaxP - yMinP)).toFloat().coerceIn(0f, 1f)
                val pos = Offset(left + plotW * xf, top + plotH * (1f - yf))
                drawCircle(cs.onSurface, radius = 5f, center = pos)
                drawCircle(cs.surface, radius = 2.5f, center = pos)
            }
        }
    }
}

@Composable
private fun GPAProjection(
    r: GPAResult,
    dims: IntArray,
    labelX: String,
    labelY: String,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val cs = MaterialTheme.colorScheme
    val di = dims[0]; val dj = dims[1]
    val allPoints = r.aligned.flatten().mapNotNull { lm ->
        if (lm.size > maxOf(di, dj)) listOf(lm[di], lm[dj]) else null
    }.flatten()
    if (allPoints.isEmpty()) {
        Text(stringResource(R.string.morpho_no_data), modifier = modifier); return
    }
    val nCoords = r.aligned.firstOrNull()?.size?.let { it * 2 } ?: 0
    val xs = allPoints.filterIndexed { i, _ -> i % 2 == 0 }
    val ys = allPoints.filterIndexed { i, _ -> i % 2 == 1 }
    val xMin = xs.min(); val xMax = xs.max()
    val yMin = ys.min(); val yMax = ys.max()
    val xRange = (xMax - xMin).coerceAtLeast(0.01)
    val yRange = (yMax - yMin).coerceAtLeast(0.01)
    val pad = 0.12
    val xMinP = xMin - xRange * pad; val xMaxP = xMax + xRange * pad
    val yMinP = yMin - yRange * pad; val yMaxP = yMax + yRange * pad
    Column(modifier = modifier) {
        Text(
            stringResource(R.string.morpho_projection_format, labelX, labelY),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            modifier = Modifier.padding(start = 4.dp, top = 2.dp, bottom = 2.dp),
        )
        Box(modifier = Modifier.fillMaxSize()) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .semantics {
                        this.contentDescription = "$labelX-$labelY projection of ${r.aligned.size} specimens"
                    },
            ) {
                val w = size.width; val h = size.height
                val left = 28f; val bottom = 18f; val right = 6f; val top = 6f
                val plotW = (w - left - right).coerceAtLeast(1f)
                val plotH = (h - top - bottom).coerceAtLeast(1f)
                // 网格
                for (i in 0..4) {
                    val xf = i / 4f
                    drawLine(cs.outlineVariant, Offset(left + plotW * xf, top), Offset(left + plotW * xf, top + plotH), strokeWidth = 0.7f)
                    drawLine(cs.outlineVariant, Offset(left, top + plotH * (1f - i / 4f)), Offset(left + plotW, top + plotH * (1f - i / 4f)), strokeWidth = 0.7f)
                }
                drawLine(cs.onSurface, Offset(left, top), Offset(left, top + plotH), strokeWidth = 1f)
                drawLine(cs.onSurface, Offset(left, top + plotH), Offset(left + plotW, top + plotH), strokeWidth = 1f)
                // 数据
                r.aligned.forEachIndexed { specIdx, specimen ->
                    val color = PlotPalette[specIdx % PlotPalette.size]
                    if (specimen.size >= 2) {
                        val path = Path()
                        specimen.forEachIndexed { idx, lm ->
                            val xf = ((lm[di] - xMinP) / (xMaxP - xMinP)).toFloat().coerceIn(0f, 1f)
                            val yf = ((lm[dj] - yMinP) / (yMaxP - yMinP)).toFloat().coerceIn(0f, 1f)
                            val pos = Offset(left + plotW * xf, top + plotH * (1f - yf))
                            if (idx == 0) path.moveTo(pos.x, pos.y) else path.lineTo(pos.x, pos.y)
                        }
                        drawPath(path, color.copy(alpha = 0.5f), style = Stroke(width = 1.0f))
                    }
                    specimen.forEach { lm ->
                        val xf = ((lm[di] - xMinP) / (xMaxP - xMinP)).toFloat().coerceIn(0f, 1f)
                        val yf = ((lm[dj] - yMinP) / (yMaxP - yMinP)).toFloat().coerceIn(0f, 1f)
                        val pos = Offset(left + plotW * xf, top + plotH * (1f - yf))
                        drawCircle(color, radius = 2.5f, center = pos)
                    }
                }
                // 平均形态
                if (r.meanShape.isNotEmpty() && r.meanShape.first().size > maxOf(di, dj)) {
                    val path = Path()
                    r.meanShape.forEachIndexed { idx, lm ->
                        val xf = ((lm[di] - xMinP) / (xMaxP - xMinP)).toFloat().coerceIn(0f, 1f)
                        val yf = ((lm[dj] - yMinP) / (yMaxP - yMinP)).toFloat().coerceIn(0f, 1f)
                        val pos = Offset(left + plotW * xf, top + plotH * (1f - yf))
                        if (idx == 0) path.moveTo(pos.x, pos.y) else path.lineTo(pos.x, pos.y)
                    }
                    drawPath(path, cs.onSurface, style = Stroke(width = 1.8f))
                }
                // 轴标签
                drawText(
                    measurer, AnnotatedString(labelX),
                    topLeft = Offset(left + plotW - 12f, top + plotH - 14f),
                    style = TextStyle(color = cs.onSurfaceVariant, fontSize = 9.sp, fontFamily = Mono),
                )
                drawText(
                    measurer, AnnotatedString(labelY),
                    topLeft = Offset(2f, top - 2f),
                    style = TextStyle(color = cs.onSurfaceVariant, fontSize = 9.sp, fontFamily = Mono),
                )
            }
        }
    }
}

@Composable
private fun TPSTab() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<TpsDemoResult?>(null) }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        PaleoCard {
            Text(
                stringResource(R.string.morpho_tps_title),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.morpho_tps_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.morpho_demo_landmarks),
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        scope.launch {
                            loading = true
                            error = null
                            try {
                                // 4 个 landmarks × 2D demo
                                val src = listOf(
                                    listOf(0.0, 0.0),
                                    listOf(1.0, 0.0),
                                    listOf(1.0, 1.0),
                                    listOf(0.0, 1.0),
                                )
                                val tgt = listOf(
                                    listOf(0.0, 0.0),
                                    listOf(1.2, 0.1),
                                    listOf(1.1, 1.1),
                                    listOf(-0.1, 0.9),
                                )
                                val r = PaleoPython.callApi("tps_run_2d", src, tgt, 20)
                                when (r) {
                                    is com.paleoast.android.bridge.ApiResult.Success -> {
                                        val bending = (r.data["bend_energy"] as? Number)?.toDouble() ?: 0.0
                                        @Suppress("UNCHECKED_CAST")
                                        val srcLm = (r.data["source_landmarks"] as? List<List<Double>>) ?: src
                                        @Suppress("UNCHECKED_CAST")
                                        val tgtLm = (r.data["target_landmarks"] as? List<List<Double>>) ?: tgt
                                        result = TpsDemoResult(
                                            source = srcLm,
                                            target = tgtLm,
                                            bendingEnergy = bending,
                                        )
                                    }
                                    is com.paleoast.android.bridge.ApiResult.Failure -> error = com.paleoast.android.bridge.ErrorMessages.format(ctx, r)
                                }
                            } catch (t: Throwable) {
                                error = com.paleoast.android.bridge.ErrorMessages.format(ctx, t)
                            }
                            loading = false
                        }
                    },
                    enabled = !loading,
                    colors = ButtonDefaults.buttonColors(containerColor = Teal700),
                ) {
                    if (loading) CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    else Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(stringResource(R.string.morpho_run_tps))
                }
                FilledTonalButton(onClick = { result = null; error = null }) { Text(stringResource(R.string.morpho_reset)) }
            }
        }
        Spacer(Modifier.height(12.dp))
        error?.let {
            ErrorCard(message = it, onRetry = { error = null })
            Spacer(Modifier.height(8.dp))
        }
        when {
            loading -> LoadingState(stringResource(R.string.morpho_loading))
            result != null -> TpsResultCard(result!!)
            else -> EmptyState(
                icon = Icons.Filled.Biotech,
                title = stringResource(R.string.morpho_wait_title),
                description = stringResource(R.string.morpho_wait_desc),
            )
        }
    }
}

/**
 * 2D TPS 演示结果 — 源 / 目标 / 弯曲能
 */
data class TpsDemoResult(
    val source: List<List<Double>>,
    val target: List<List<Double>>,
    val bendingEnergy: Double,
)

@Composable
private fun TpsResultCard(r: TpsDemoResult) {
    PaleoCard(contentPadding = PaddingValues(0.dp)) {
        Column {
            androidx.compose.material3.Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        stringResource(R.string.morpho_tps_deform_title),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Text(
                        stringResource(R.string.morpho_tps_bend_energy_format, r.bendingEnergy),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Box(
                modifier = Modifier.fillMaxWidth().height(280.dp).padding(16.dp),
            ) {
                val src2d = r.source.map { Pair(it[0], it[1]) }
                val tgt2d = r.target.map { Pair(it[0], it[1]) }
                TpsDeformationGrid(
                    data = TpsDeformationData(
                        sourceLandmarks = src2d,
                        targetLandmarks = tgt2d,
                    ),
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    stringResource(R.string.morpho_tps_source_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    stringResource(R.string.morpho_tps_target_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/**
 * 3D GPA — 用户加载 landmark 数据 (3D), reshape 每行为 (n/3, 3) 配置
 */
@Composable
private fun Gpa3dTab() {
    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val nRows = data?.nRows ?: 0
    val nCols = data?.nCols ?: 0
    val repo = remember { AnalysisRepository() }
    AnalysisTab(
        icon = Icons.Filled.Biotech,
        title = stringResource(R.string.morpho_gpa3d_title),
        subtitle = stringResource(R.string.morpho_gpa3d_user, nRows, nCols),
        runLabel = stringResource(R.string.morpho_gpa3d_run),
        emptyDescription = stringResource(R.string.morpho_gpa3d_empty),
        isReady = data != null && nCols >= 3 && nCols % 3 == 0,
        onRun = {
            val d = data ?: return@AnalysisTab AnalysisResult.Failure(ctx.getString(R.string.error_no_data), "StateError")
            // 每行 reshape 为 (nCols/3, 3) landmark 配置
            val configs = d.data.map { row -> row.chunked(3) }
            repo.gpa3dRun(configs)
        },
    )
}

/**
 * 3D TPS — 用户加载 2 个 landmark 集合, 算 TPS 变形
 *
 * 上面用标准 AnalysisTab 显示完整 result (bending energy, source/target 完整三维坐标);
 * 下面用 TpsDeformationGrid 显示 3D → 2D (XY 平面) 投影, 直观对比源/目标 landmark 形变.
 */
@Composable
private fun Tps3dTab() {
    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val nRows = data?.nRows ?: 0
    val nCols = data?.nCols ?: 0
    val repo = remember { AnalysisRepository() }
    // 准备 3D → 2D (XY 平面) 投影 — 在用户加载数据后即可显示
    val src2d: List<Pair<Double, Double>>? = remember(data, nRows, nCols) {
        if (nCols < 3 || nCols % 3 != 0 || nRows < 1) null
        else data?.data?.getOrNull(0)?.chunked(3)?.map { Pair(it[0], it[1]) }
    }
    val tgt2d: List<Pair<Double, Double>>? = remember(data, nRows, nCols) {
        if (nCols < 3 || nCols % 3 != 0 || nRows < 2) null
        else data?.data?.getOrNull(1)?.chunked(3)?.map { Pair(it[0], it[1]) }
    }
    val sameSize = src2d != null && tgt2d != null && src2d.size == tgt2d.size

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        AnalysisTab(
            icon = Icons.Filled.Biotech,
            title = stringResource(R.string.morpho_tps3d_title),
            subtitle = stringResource(R.string.morpho_tps3d_user, nRows, nCols),
            runLabel = stringResource(R.string.morpho_tps3d_run),
            emptyDescription = stringResource(R.string.morpho_tps3d_empty),
            isReady = data != null && nCols >= 3 && nCols % 3 == 0 && nRows >= 2,
            onRun = {
                val d = data ?: return@AnalysisTab AnalysisResult.Failure(ctx.getString(R.string.error_no_data), "StateError")
                // 第 0 行作 source, 第 1 行作 target
                val src = d.data[0].chunked(3)
                val tgt = d.data[1].chunked(3)
                if (src.size != tgt.size) {
                    AnalysisResult.Failure("source/target landmark 数需一致 (${src.size} vs ${tgt.size})", "InputError")
                } else {
                    repo.tps3dRun(src, tgt)
                }
            },
        )
        // 3D → 2D (XY 平面投影) 形变网格 — 当用户加载了 2 行 3D landmark 即显示
        if (sameSize) {
            Spacer(Modifier.height(8.dp))
            PaleoCard(contentPadding = PaddingValues(0.dp)) {
                Column {
                    androidx.compose.material3.Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                stringResource(R.string.morpho_tps_deform_title),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            )
                            Text(
                                stringResource(R.string.morpho_tps_3d_projection_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier.fillMaxWidth().height(280.dp).padding(16.dp),
                    ) {
                        TpsDeformationGrid(
                            data = TpsDeformationData(
                                sourceLandmarks = src2d,
                                targetLandmarks = tgt2d,
                            ),
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            stringResource(R.string.morpho_tps_source_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            stringResource(R.string.morpho_tps_target_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}
