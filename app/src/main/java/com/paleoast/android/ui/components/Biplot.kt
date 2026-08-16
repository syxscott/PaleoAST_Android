// ============================================================================
// BIPLOT — PCA / PCoA 双标图 (v1.6.0 可视化升级第 3 个组件)
// ============================================================================
// 渲染:
//  - 散点: 样本投影 (scores) 在 PC1-PC2 平面上
//  - 箭头: 变量方向 (loadings) 按比例缩放
//  - 颜色: 按组 (groups) 自动分配
//  - 标签: 变量名在箭头末端
//
// 数据驱动:
//  - scores: List<Pair<Double, Double>>  (n_samples, 2)
//  - loadings: List<Triple<Double, Double, String>>  (n_variables, 3: x, y, label)
//  - groups: List<String>  (n_samples)  用于按组着色
//
// 校准: 箭头长度 = loading × scale (默认 scale = 0.7 × 视图短边 / max(|loading|))
// 文献: Gabriel 1971 "The biplot graphic display of matrices..."
// 验证: 视觉对比 R ggbiplot
// 局限: 不支持交互 (hover/zoom), 留给 v1.7+; PC1+PC2 only (无 PC3 toggle)
// ============================================================================

package com.paleoast.android.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paleoast.android.ui.theme.Mono
import com.paleoast.android.ui.theme.Neutral400
import com.paleoast.android.ui.theme.PlotPalette
import kotlin.math.abs
import kotlin.math.max

/**
 * Biplot 数据
 *
 * @param title 标题 (e.g. "PCA Biplot - PC1 vs PC2")
 * @param scores List<Pair<Double, Double>> — 样本坐标 (PC1, PC2)
 * @param loadings List<Pair<Pair<Double, Double>, String>> — 变量方向 + 标签
 * @param groupLabels 样本组名 (按组着色, null = 全部用主色)
 * @param pointSize 散点半径 (默认 4dp)
 * @param arrowScale 箭头缩放系数 (默认 0.7)
 * @param xLabel X 轴标签 (P1.6.3 fix: 让调用方从 stringResource 传入, 不再硬编码 "PC1")
 * @param yLabel Y 轴标签 (P1.6.3 fix: 让调用方从 stringResource 传入, 不再硬编码 "PC2")
 */
data class BiplotData(
    val title: String = "PCA Biplot",
    val scores: List<Pair<Double, Double>>,
    val loadings: List<Pair<Pair<Double, Double>, String>>,
    val groupLabels: List<String>? = null,
    val pointSize: Float = 4f,
    val arrowScale: Double = 0.7,
    val xLabel: String = "PC1",
    val yLabel: String = "PC2",
)

/**
 * Biplot — PCA / PCoA 双标图
 */
@Composable
fun Biplot(
    data: BiplotData,
    modifier: Modifier = Modifier,
    contentDesc: String? = null,
) {
    val measurer = rememberTextMeasurer()
    val cs = MaterialTheme.colorScheme
    val titleStyle = TextStyle(color = cs.onSurface, fontSize = 11.sp, fontFamily = Mono)
    val axisStyle = TextStyle(color = cs.onSurfaceVariant, fontSize = 9.sp, fontFamily = Mono)
    val labelStyle = TextStyle(color = cs.onSurface, fontSize = 9.sp, fontFamily = Mono)
    val legendStyle = TextStyle(color = cs.onSurfaceVariant, fontSize = 10.sp, fontFamily = Mono)

    // 按组分配颜色
    val groupColor = remember(data) {
        if (data.groupLabels == null) {
            data.scores.indices.map { cs.primary }
        } else {
            val uniqueGroups = data.groupLabels.distinct()
            val groupColorMap = uniqueGroups.mapIndexed { i, g -> g to PlotPalette[i % PlotPalette.size] }.toMap()
            data.groupLabels.map { groupColorMap[it] ?: cs.primary }
        }
    }

    // Legend text
    val legendText = if (data.groupLabels != null) {
        val uniqueGroups = data.groupLabels.distinct()
        uniqueGroups.joinToString("   ") { "■ $it" }
    } else ""

    Column(modifier = modifier.fillMaxSize().padding(2.dp)) {
        Text(data.title, style = titleStyle)
        Spacer(Modifier.size(2.dp))
        Box(modifier = Modifier.fillMaxSize().weight(1f, fill = true)) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .let { if (contentDesc != null) it.semantics { this.contentDescription = contentDesc } else it },
            ) {
                drawBiplot(data, groupColor, measurer, titleStyle, axisStyle, labelStyle, cs)
            }
        }
        if (legendText.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(legendText, style = legendStyle)
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBiplot(
    data: BiplotData,
    groupColor: List<Color>,
    measurer: androidx.compose.ui.text.TextMeasurer,
    titleStyle: TextStyle,
    axisStyle: TextStyle,
    labelStyle: TextStyle,
    cs: androidx.compose.material3.ColorScheme,
) {
    val w = size.width
    val h = size.height
    val leftMargin = 36f
    val rightMargin = 60f  // 给变量标签留空间
    val topMargin = 8f
    val bottomMargin = 24f
    val plotW = max(1f, w - leftMargin - rightMargin)
    val plotH = max(1f, h - topMargin - bottomMargin)

    // 全局 min/max (scores + loadings 一起)
    val allXs = (data.scores.map { it.first } + data.loadings.map { it.first.first })
    val allYs = (data.scores.map { it.second } + data.loadings.map { it.first.second })
    val xMin = allXs.minOrNull() ?: -1.0
    val xMax = allXs.maxOrNull() ?: 1.0
    val yMin = allYs.minOrNull() ?: -1.0
    val yMax = allYs.maxOrNull() ?: 1.0

    // 5% padding
    val xRange = (xMax - xMin).coerceAtLeast(1e-9)
    val yRange = (yMax - yMin).coerceAtLeast(1e-9)
    val xPad = xRange * 0.05
    val yPad = yRange * 0.05
    val xL = xMin - xPad
    val xR = xMax + xPad
    val yL = yMin - yPad
    val yR = yMax + yPad
    val xS = plotW / (xR - xL)
    val yS = plotH / (yR - yL)

    fun px(x: Double) = leftMargin + ((x - xL) * xS).toFloat()
    fun py(y: Double) = topMargin + plotH - ((y - yL) * yS).toFloat()

    // 坐标轴 (0 线, 虚线)
    val zeroX = if (0.0 in xL..xR) px(0.0) else null
    val zeroY = if (0.0 in yL..yR) py(0.0) else null
    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f)
    zeroX?.let { drawLine(Neutral400, Offset(it, topMargin), Offset(it, topMargin + plotH), strokeWidth = 1f, pathEffect = dashEffect) }
    zeroY?.let { drawLine(Neutral400, Offset(leftMargin, it), Offset(leftMargin + plotW, it), strokeWidth = 1f, pathEffect = dashEffect) }

    // 边框
    drawLine(cs.onSurfaceVariant, Offset(leftMargin, topMargin), Offset(leftMargin, topMargin + plotH), strokeWidth = 1f)
    drawLine(cs.onSurfaceVariant, Offset(leftMargin, topMargin + plotH), Offset(leftMargin + plotW, topMargin + plotH), strokeWidth = 1f)

    // X 轴标签
    val xLabels = 5
    for (i in 0 until xLabels) {
        val xVal = xL + (xR - xL) * i / (xLabels - 1)
        val x = px(xVal)
        drawText(measurer, AnnotatedString("%.2f".format(xVal)), topLeft = Offset(x - 12f, topMargin + plotH + 4f), style = axisStyle)
    }
    // P1.6.3 fix: 硬编码 "PC1" → 来自 data.xLabel (调用方传 stringResource)
    drawText(measurer, AnnotatedString(data.xLabel), topLeft = Offset(leftMargin + plotW - 18f, topMargin + plotH + 14f), style = axisStyle)

    // Y 轴标签
    val yLabels = 5
    for (i in 0 until yLabels) {
        val yVal = yL + (yR - yL) * i / (yLabels - 1)
        val y = py(yVal)
        drawText(measurer, AnnotatedString("%.2f".format(yVal)), topLeft = Offset(2f, y - 4f), style = axisStyle)
    }
    // P1.6.3 fix: 硬编码 "PC2" → 来自 data.yLabel (调用方传 stringResource)
    drawText(measurer, AnnotatedString(data.yLabel), topLeft = Offset(8f, topMargin + 2f), style = axisStyle)

    // 箭头缩放 (基于 viewbox 短边, 保证箭头不超出)
    val maxAbsLoading = (data.loadings.flatMap { listOf(abs(it.first.first), abs(it.first.second)) }.maxOrNull() ?: 1.0)
    val shortDim = minOf(plotW, plotH).toDouble()
    val scale = if (maxAbsLoading > 0) (data.arrowScale * shortDim / 2.0 / maxAbsLoading) else 0.0

    // 画箭头 (从原点向外)
    data.loadings.forEach { (loading, label) ->
        val (lx, ly) = loading
        val ex = px(lx * scale)
        val ey = py(ly * scale)
        val ox = px(0.0)
        val oy = py(0.0)
        val arrowColor = cs.onSurface
        drawLine(arrowColor, Offset(ox, oy), Offset(ex, ey), strokeWidth = 1.5f)
        // 箭头头部
        val angle = kotlin.math.atan2((ey - oy).toDouble(), (ex - ox).toDouble())
        val headLen = 8f
        val headAngle = 0.5
        val h1x = (ex - headLen * kotlin.math.cos(angle - headAngle)).toFloat()
        val h1y = (ey - headLen * kotlin.math.sin(angle - headAngle)).toFloat()
        val h2x = (ex - headLen * kotlin.math.cos(angle + headAngle)).toFloat()
        val h2y = (ey - headLen * kotlin.math.sin(angle + headAngle)).toFloat()
        val path = Path().apply {
            moveTo(ex, ey)
            lineTo(h1x, h1y)
            lineTo(h2x, h2y)
            close()
        }
        drawPath(path, color = arrowColor)
        // 标签
        drawText(measurer, AnnotatedString(label), topLeft = Offset(ex + 4f, ey - 6f), style = labelStyle)
    }

    // 画散点
    data.scores.forEachIndexed { i, (x, y) ->
        val px = px(x)
        val py = py(y)
        val color = groupColor.getOrNull(i) ?: cs.primary
        drawCircle(color, radius = data.pointSize, center = Offset(px, py))
    }
}
