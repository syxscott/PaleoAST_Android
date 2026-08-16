package com.paleoast.android.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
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
import com.paleoast.android.ui.theme.Mono
import com.paleoast.android.ui.theme.PlotPalette
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * 距离 / 相异度矩阵热图 — v0.7.0
 *
 *  - 接受 n × n 距离矩阵 + n 个 label
 *  - 双线性插值渐变 (minColor → midColor → maxColor)
 *  - 矩阵 n > 60 时自动 sub-sample 显示 + 提示实际尺寸
 *  - 长按格子: 弹 tooltip 显示 (row × col, value)
 *  - 配套 ColorBar 图例 (右侧, 渐变)
 *  - 屏幕阅读器: semantics 标签
 *
 * 典型用法:
 *  ```kotlin
 *  HeatmapView(
 *      matrix = pcaResult.distanceMatrix,
 *      labels = pcaResult.rowLabels,
 *      metric = pcaResult.distanceMetric,
 *  )
 *  ```
 */
@Composable
fun HeatmapView(
    matrix: List<List<Double>>,
    labels: List<String>,
    metric: String = "",
    maxDisplaySize: Int = 80,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    var selectedCell by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val noDataText = stringResource(R.string.format_no_data)
    val noDataDesc = stringResource(R.string.heatmap_no_data)

    if (matrix.isEmpty() || matrix.first().isEmpty()) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(cs.surface),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Filled.GridOn, null, modifier = Modifier.size(48.dp), tint = cs.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Text(noDataText, color = cs.onSurface)
            Spacer(Modifier.height(4.dp))
            Text(
                noDataDesc,
                color = cs.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        return
    }

    val n = matrix.size
    val sampleStride = if (n > maxDisplaySize) ceil(n.toDouble() / maxDisplaySize).toInt() else 1
    val displayN = (n + sampleStride - 1) / sampleStride
    val sampled = (0 until n step sampleStride).map { i ->
        (0 until n step sampleStride).map { j -> matrix[i][j] }
    }
    val sampledLabels = (0 until n step sampleStride).map { i -> labels.getOrNull(i) ?: "#$i" }

    // 颜色范围
    val flat = sampled.flatten().filter { !it.isNaN() }
    val vMin = flat.minOrNull() ?: 0.0
    val vMax = flat.maxOrNull() ?: 1.0
    val vRange = (vMax - vMin).coerceAtLeast(1e-9)

    val minColor = Color(0xFFE0E8F0)   // 浅灰蓝 (低距离 = 相似)
    val midColor = Color(0xFF1F9F97)   // Teal (中)
    val maxColor = Color(0xFFE0A411)   // Amber (高距离 = 不相似)

    val cellPaint = cs.outlineVariant
    val labelStyle = TextStyle(color = cs.onSurfaceVariant, fontSize = 9.sp, fontFamily = Mono)
    val titleStyle = TextStyle(color = cs.onSurface, fontSize = 12.sp)
    // P1.6.3 fix: 硬编码英文 contentDesc → i18n format
    val contentDesc = if (metric.isNotEmpty()) {
        stringResource(R.string.heatmap_a11y_with_metric_format, n, metric, vMin.toFloat(), vMax.toFloat())
    } else {
        stringResource(R.string.heatmap_a11y_format, n, vMin.toFloat(), vMax.toFloat())
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp)
            .semantics { this.contentDescription = contentDesc },
    ) {
        // 标题 + sub-sample 提示
        Text(
            text = stringResource(R.string.heatmap_title),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        )
        Text(
            text = if (sampleStride > 1) {
                stringResource(R.string.heatmap_subsample_format, displayN, n, sampleStride)
            } else {
                stringResource(R.string.heatmap_full_format, n)
            },
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))

        Row(modifier = Modifier.fillMaxSize()) {
            // === 热图主体 ===
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .background(cs.surface, RoundedCornerShape(8.dp))
                    .pointerInput(sampled) {
                        detectTapGestures(
                            onLongPress = { offset ->
                                val cellW = size.width.toFloat() / displayN
                                val cellH = size.height.toFloat() / displayN
                                val ci = (offset.x / cellW).toInt().coerceIn(0, displayN - 1)
                                val cj = (offset.y / cellH).toInt().coerceIn(0, displayN - 1)
                                selectedCell = ci to cj
                            },
                        )
                    },
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val cellW = w / displayN
                    val cellH = h / displayN
                    // 画格子
                    for (i in 0 until displayN) {
                        for (j in 0 until displayN) {
                            val v = sampled[i][j]
                            val t = ((v - vMin) / vRange).toFloat().coerceIn(0f, 1f)
                            val color = if (t < 0.5f) {
                                lerpColor(minColor, midColor, t * 2f)
                            } else {
                                lerpColor(midColor, maxColor, (t - 0.5f) * 2f)
                            }
                            drawRect(
                                color = color,
                                topLeft = Offset(j * cellW, i * cellH),
                                size = Size(cellW, cellH),
                            )
                        }
                    }
                    // 网格线
                    for (i in 0..displayN) {
                        val pos = i * cellW
                        drawLine(cellPaint, Offset(pos, 0f), Offset(pos, h), strokeWidth = 0.3f)
                        drawLine(cellPaint, Offset(0f, pos), Offset(w, pos), strokeWidth = 0.3f)
                    }
                    // 选中高亮
                    selectedCell?.let { (ci, cj) ->
                        drawRect(
                            color = Color.Black,
                            topLeft = Offset(cj * cellW, ci * cellH),
                            size = Size(cellW, cellH),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.5f),
                        )
                    }
                    // 选中 tooltip
                    selectedCell?.let { (ci, cj) ->
                        val v = sampled[ci][cj]
                        val tip = "${sampledLabels.getOrNull(ci) ?: ci} × ${sampledLabels.getOrNull(cj) ?: cj} = ${"%.3f".format(v)}"
                        val tipSize = measurer.measure(AnnotatedString(tip), labelStyle)
                        val tipPad = 4f
                        val tipW = tipSize.size.width + tipPad * 2
                        val tipH = tipSize.size.height + tipPad * 2
                        var tx = cj * cellW + 6f
                        var ty = ci * cellH + 6f
                        if (tx + tipW > w) tx = w - tipW - 4f
                        if (ty + tipH > h) ty = h - tipH - 4f
                        drawRect(cs.inverseSurface, Offset(tx, ty), Size(tipW, tipH))
                        drawText(measurer, AnnotatedString(tip), Offset(tx + tipPad, ty + tipPad), style = labelStyle.copy(color = cs.inverseOnSurface))
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            // === ColorBar 图例 ===
            Column(
                modifier = Modifier
                    .width(64.dp)
                    .fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "%.2f".format(vMax),
                    style = labelStyle.copy(color = cs.onSurface),
                    modifier = Modifier.padding(bottom = 4.dp),
                )
                ColorBar(
                    min = vMin,
                    max = vMax,
                    minColor = minColor,
                    maxColor = maxColor,
                    horizontal = false,
                    width = 28.dp,
                    height = 200.dp,
                    tickCount = 5,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "%.2f".format(vMin),
                    style = labelStyle.copy(color = cs.onSurface),
                )
                if (metric.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        color = cs.primaryContainer.copy(alpha = 0.4f),
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = metric,
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun lerpColor(a: Color, b: Color, t: Float): Color {
    val tt = t.coerceIn(0f, 1f)
    return Color(
        red = a.red + (b.red - a.red) * tt,
        green = a.green + (b.green - a.green) * tt,
        blue = a.blue + (b.blue - a.blue) * tt,
        alpha = a.alpha + (b.alpha - a.alpha) * tt,
    )
}
