package com.paleoast.android.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paleoast.android.ui.theme.Mono
import com.paleoast.android.ui.theme.PlotPalette
import kotlin.math.max

/**
 * LineChart — 折线图  v0.7.0+
 *
 * 用途:
 *  - 单组时序数据 (e.g. 稀疏化曲线, 存活曲线, 时间轴)
 *  - 多组对比 (e.g. 多样性指数 vs 采样量, 多组 PcoA 轨迹)
 *
 * 设计:
 *  - 1D 数组: y = values[i], x = i (或 time[i] 若提供)
 *  - 多组: List<List<Double>>, 共享 x 轴
 *  - 自动归一化: ymin/ymax 加 5% padding
 *  - 轴: 5 个等距刻度
 *  - 多组时: 不同颜色 + 图例
 *
 * @param series   一组或多组数据
 * @param xValues  x 轴值 (默认 0..n-1)
 * @param colors   每条线的颜色 (默认 PlotPalette 循环)
 * @param contentDesc  屏幕阅读器描述
 */
@Composable
fun LineChart(
    series: List<List<Double>>,
    xValues: List<Double>? = null,
    colors: List<Color>? = null,
    modifier: Modifier = Modifier,
    showDots: Boolean = true,
    contentDesc: String? = null,
) {
    if (series.isEmpty() || series.all { it.isEmpty() }) return
    val cs = MaterialTheme.colorScheme
    val textMeasurer = rememberTextMeasurer()
    val onSurface = cs.onSurface
    val outline = cs.outline
    val outlineVariant = cs.outlineVariant
    val axisStyle = TextStyle(color = cs.onSurfaceVariant, fontSize = 10.sp, fontFamily = Mono)
    val palette = colors ?: remember { PlotPalette.toList() }
    val x = xValues ?: (0 until series.maxOf { it.size }).map { it.toDouble() }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(180.dp)
            .let { if (contentDesc != null) it.semantics { this.contentDescription = contentDesc } else it }
    ) {
        val w = size.width
        val h = size.height
        val left = 48f
        val bottom = 28f
        val right = 12f
        val top = 8f
        val plotW = max(1f, w - left - right)
        val plotH = max(1f, h - top - bottom)

        val allValues = series.flatten()
        val yMin = allValues.min()
        val yMax = allValues.max()
        val yRange = if (yMax > yMin) (yMax - yMin).toFloat() else 1f
        val yPad = yRange * 0.08f
        val yMinP = yMin.toFloat() - yPad
        val yMaxP = yMax.toFloat() + yPad
        val xMinP = x.min().toFloat()
        val xMaxP = x.max().toFloat()
        val xRange = if (xMaxP > xMinP) (xMaxP - xMinP) else 1f

        // 网格 + 刻度
        val nx = 5; val ny = 5
        for (i in 0..nx) {
            val xf = i.toFloat() / nx
            val xPos = left + plotW * xf
            drawLine(outlineVariant, Offset(xPos, top), Offset(xPos, top + plotH), strokeWidth = 1f)
            val v = xMinP + xRange * xf
            drawText(textMeasurer, AnnotatedString(formatTick(v.toDouble())),
                topLeft = Offset(xPos - 14f, top + plotH + 4f), style = axisStyle)
        }
        for (i in 0..ny) {
            val yf = i.toFloat() / ny
            val yPos = top + plotH * (1f - yf)
            drawLine(outlineVariant, Offset(left, yPos), Offset(left + plotW, yPos), strokeWidth = 1f)
            val v = yMinP + (yMaxP - yMinP) * yf
            drawText(textMeasurer, AnnotatedString(formatTick(v.toDouble())),
                topLeft = Offset(0f, yPos - 6f), style = axisStyle)
        }
        // 坐标轴
        drawLine(onSurface, Offset(left, top), Offset(left, top + plotH), strokeWidth = 1.5f)
        drawLine(onSurface, Offset(left, top + plotH), Offset(left + plotW, top + plotH), strokeWidth = 1.5f)

        // 折线 + 点
        series.forEachIndexed { gi, ys ->
            val color = palette[gi % palette.size]
            val path = Path()
            val pts = mutableListOf<Offset>()
            ys.forEachIndexed { i, y ->
                if (i >= x.size) return@forEachIndexed
                val xv = x[i]
                val xf = ((xv - xMinP) / xRange).coerceIn(0.0, 1.0).toFloat()
                val yf = ((y.toFloat() - yMinP) / (yMaxP - yMinP)).coerceIn(0f, 1f)
                val pos = Offset(left + plotW * xf, top + plotH * (1f - yf))
                pts.add(pos)
                if (i == 0) path.moveTo(pos.x, pos.y) else path.lineTo(pos.x, pos.y)
            }
            drawPath(path, color = color, style = Stroke(width = 2.2f, cap = StrokeCap.Round))
            if (showDots && pts.size <= 200) {
                drawPoints(points = pts, pointMode = PointMode.Points, color = color, strokeWidth = 4.5f, cap = StrokeCap.Round)
            } else if (showDots && pts.size > 200) {
                // 大量点时降为 3px (避免过度重叠)
                drawPoints(points = pts, pointMode = PointMode.Points, color = color, strokeWidth = 3f, cap = StrokeCap.Round)
            }
        }
    }
}
