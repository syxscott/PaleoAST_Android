package com.paleoast.android.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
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
import com.paleoast.android.ui.theme.PlotPalette
import kotlin.math.max

/**
 * BarChart — 横向 / 纵向条形图  v0.7.0+
 *
 * 用途:
 *  - ANOSIM / SIMPER 贡献度排名 (横向, sort desc)
 *  - Univariate t-test/F-test 显著性 (横向, sort desc)
 *  - 任何 (label, value) 对
 *
 * 设计:
 *  - 默认横向 (vertical=false), 标签在左, 条向右延伸
 *  - 颜色按 PlotPalette 循环
 *  - 条上显示数值
 *  - 自动归一化: max value → 右边缘
 *
 * @param items   [(label, value), ...]
 * @param topN    只显示前 N 个 (默认 15, 避免过多条)
 * @param vertical  true=纵向条 (柱状图), false=横向条
 * @param contentDesc
 */
@Composable
fun BarChart(
    items: List<Pair<String, Double>>,
    modifier: Modifier = Modifier,
    topN: Int = 15,
    vertical: Boolean = false,
    contentDesc: String? = null,
) {
    if (items.isEmpty()) return
    val sorted = remember(items) {
        items.sortedByDescending { kotlin.math.abs(it.second) }.take(topN)
    }
    val cs = MaterialTheme.colorScheme
    val textMeasurer = rememberTextMeasurer()
    val axisStyle = TextStyle(color = cs.onSurfaceVariant, fontSize = 9.sp, fontFamily = Mono)
    val labelStyle = TextStyle(color = cs.onSurface, fontSize = 10.sp, fontFamily = Mono)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(if (vertical) 200.dp else (24f * sorted.size + 20f).dp)
            .let { if (contentDesc != null) it.semantics { this.contentDescription = contentDesc } else it }
    ) {
        val w = size.width
        val h = size.height
        val absMax = sorted.maxOf { kotlin.math.abs(it.second) }.coerceAtLeast(1e-9)
        if (vertical) {
            val left = 48f; val bottom = 28f; val right = 12f; val top = 8f
            val plotW = max(1f, w - left - right)
            val plotH = max(1f, h - top - bottom)
            val barW = plotW / sorted.size * 0.7f
            val gap = plotW / sorted.size * 0.3f
            val yMin = 0.0
            val yMax = absMax
            // 0 线
            val y0 = top + plotH
            drawLine(cs.onSurface, Offset(left, y0), Offset(left + plotW, y0), strokeWidth = 1.5f)
            // 网格 5 条
            for (i in 0..5) {
                val yf = i / 5f
                val yPos = top + plotH * (1f - yf)
                drawLine(cs.outlineVariant, Offset(left, yPos), Offset(left + plotW, yPos), strokeWidth = 0.5f)
                val v = yMin + (yMax - yMin) * yf
                drawText(textMeasurer, AnnotatedString(formatTick(v)),
                    topLeft = Offset(0f, yPos - 6f), style = axisStyle)
            }
            sorted.forEachIndexed { i, (lbl, v) ->
                val xPos = left + i * (plotW / sorted.size) + gap / 2
                val vh = ((v / absMax) * plotH).toFloat()
                val color = PlotPalette[i % PlotPalette.size]
                drawRect(color = color, topLeft = Offset(xPos, y0 - vh),
                    size = Size(barW, vh))
                // 数值标签在条上方
                if (barW > 16f) {
                    drawText(textMeasurer, AnnotatedString(formatTick(v)),
                        topLeft = Offset(xPos, y0 - vh - 14f),
                        style = TextStyle(color = color, fontSize = 8.sp, fontFamily = Mono))
                }
            }
        } else {
            // 横向条
            val labelW = 100f
            val valueW = 60f
            val barLeft = labelW + 8f
            val barMaxW = max(50f, w - barLeft - valueW - 12f)
            val rowH = (h - 12f) / sorted.size
            sorted.forEachIndexed { i, (lbl, v) ->
                val cy = 6f + i * rowH + rowH / 2
                // label
                drawText(textMeasurer, AnnotatedString(lbl.take(12)),
                    topLeft = Offset(0f, cy - 6f), style = labelStyle)
                // 条
                val bw = (kotlin.math.abs(v) / absMax * barMaxW).toFloat()
                val color = PlotPalette[i % PlotPalette.size]
                drawRect(color = color, topLeft = Offset(barLeft, cy - 6f),
                    size = Size(bw, 12f))
                // 数值
                drawText(textMeasurer, AnnotatedString(formatTick(v)),
                    topLeft = Offset(barLeft + bw + 4f, cy - 6f), style = axisStyle)
            }
        }
    }
}
