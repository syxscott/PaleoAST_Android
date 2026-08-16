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
 * Histogram — 直方图  v0.7.0+
 *
 * 用途:
 *  - Univariate 分布可视化
 *  - Permutation test null distribution (柱状 + 实际值标线)
 *  - Eigenshape 频次分布
 *  - Bootstrap CI 抽样分布
 *
 * @param values  原始数据
 * @param bins    bin 数量 (默认 20, 根据数据范围自适应)
 * @param color   填充色 (默认 PlotPalette[0])
 * @param contentDesc
 */
@Composable
fun Histogram(
    values: List<Double>,
    modifier: Modifier = Modifier,
    bins: Int = 20,
    color: Color = PlotPalette[0],
    markValue: Double? = null,
    contentDesc: String? = null,
) {
    if (values.isEmpty()) return
    val finite = values.filter { !it.isNaN() && !it.isInfinite() }
    if (finite.isEmpty()) return
    val vMin = finite.min()
    val vMax = finite.max()
    if (vMax == vMin) return
    val actualBins = bins.coerceIn(5, 100)
    val binWidth = (vMax - vMin) / actualBins
    // P0 fix: 整个计数逻辑必须在 remember 内, 否则 forEach 在 remember 外会重复累加
    // (counts 是 mutable IntArray, remember 只保护引用, 不保护内容)
    val counts = remember(finite, actualBins) {
        val arr = IntArray(actualBins)
        finite.forEach { v ->
            val idx = ((v - vMin) / binWidth).toInt().coerceIn(0, actualBins - 1)
            arr[idx]++
        }
        arr
    }
    val maxCount = counts.max().coerceAtLeast(1)
    val cs = MaterialTheme.colorScheme
    val textMeasurer = rememberTextMeasurer()
    val axisStyle = TextStyle(color = cs.onSurfaceVariant, fontSize = 10.sp, fontFamily = Mono)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(180.dp)
            .let { if (contentDesc != null) it.semantics { this.contentDescription = contentDesc } else it }
    ) {
        val w = size.width
        val h = size.height
        val left = 40f; val bottom = 28f; val right = 12f; val top = 8f
        val plotW = max(1f, w - left - right)
        val plotH = max(1f, h - top - bottom)
        val barW = plotW / actualBins * 0.9f
        val gap = plotW / actualBins * 0.1f

        // 网格 5 刻度
        for (i in 0..5) {
            val yf = i / 5f
            val yPos = top + plotH * (1f - yf)
            drawLine(cs.outlineVariant, Offset(left, yPos), Offset(left + plotW, yPos), strokeWidth = 0.5f)
            val cnt = (maxCount * yf).toInt()
            drawText(textMeasurer, AnnotatedString(cnt.toString()),
                topLeft = Offset(0f, yPos - 6f), style = axisStyle)
        }
        // 0 线
        drawLine(cs.onSurface, Offset(left, top + plotH), Offset(left + plotW, top + plotH), strokeWidth = 1.5f)
        // 柱
        for (i in 0 until actualBins) {
            val xf = i.toFloat() / actualBins
            val xPos = left + plotW * xf + gap / 2
            val cnt = counts[i]
            val ch = (cnt.toFloat() / maxCount * plotH)
            drawRect(color = color, topLeft = Offset(xPos, top + plotH - ch),
                size = Size(barW, ch))
        }
        // 标线 (e.g. 实际统计量)
        if (markValue != null) {
            val mv = markValue.coerceIn(vMin, vMax)
            val xf = ((mv - vMin) / (vMax - vMin)).toFloat()
            val xPos = left + plotW * xf
            drawLine(
                Color(0xFFE53935),
                Offset(xPos, top),
                Offset(xPos, top + plotH),
                strokeWidth = 2.5f,
            )
        }
    }
}
