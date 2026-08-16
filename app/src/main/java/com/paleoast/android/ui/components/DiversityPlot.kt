// ============================================================================
// DIVERSITY PLOT — 多样本 多样性曲线 (v1.6.0 可视化升级第 2 个组件)
// ============================================================================
// 渲染 2 类图:
//  1. Rank-Abundance 曲线 (Whittaker 1965 plot)
//     - X 轴: 物种 rank (1, 2, 3, ..., S), log 刻度
//     - Y 轴: 物种丰度 (linear), 或对数刻度
//     - 多样本用不同颜色叠加
//
//  2. Rarefaction 曲线 (Hurlbert 1971)
//     - X 轴: 样本大小 (个体数), 0..N
//     - Y 轴: 期望物种丰富度 E(S_n)
//     - 多样本用不同颜色叠加
//
// 数据驱动: 接收 List<DiversityCurve>, 每条曲线有 name + 1+2 类数据
// 设计原则:
//  - 不依赖第三方图表库 (纯 Compose Canvas)
//  - 大数据集抽样 (>500 rank 抽样显示, 避免 Canvas 过密)
//  - 颜色: 自动从 PlotPalette 分配
//  - A11y: 每条曲线有 contentDescription
// 文献: Whittaker 1965; Hurlbert 1971
// 验证: 视觉对比 R vegan::plot.rarecurve / ggdist-rank-abundance
// 局限: 不支持交互 (hover/tooltip), 留给 v1.7+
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paleoast.android.R
import com.paleoast.android.ui.theme.Amber500
import com.paleoast.android.ui.theme.InfoBlue
import com.paleoast.android.ui.theme.Mono
import com.paleoast.android.ui.theme.SuccessGreen
import com.paleoast.android.ui.theme.Teal500
import com.paleoast.android.ui.theme.WarningOrange
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min

/**
 * 多曲线图表的默认配色 (v1.6.0+)
 *
 * 用法: PlotPalette[i % PlotPalette.size]
 */
private val PlotPalette: List<Color> = listOf(
    Teal500,
    Amber500,
    WarningOrange,
    InfoBlue,
    SuccessGreen,
)

/**
 * 多样性曲线数据 (一条曲线对应一个样本)
 *
 * @param name 样本名 (显示在图例)
 * @param abundances Rank-abundance: 按丰度降序排列的物种丰度列表
 * @param sampleSizes Rarefaction: 样本大小序列
 * @param expectedRichness Rarefaction: 期望丰富度序列 (与 sampleSizes 等长)
 * @param color 自定义颜色 (null = 从 PlotPalette 自动分配)
 */
data class DiversityCurve(
    val name: String,
    val abundances: List<Double> = emptyList(),
    val sampleSizes: List<Int> = emptyList(),
    val expectedRichness: List<Double> = emptyList(),
    val color: Color? = null,
)

/**
 * DiversityPlot — 多样本 多样性曲线渲染
 *
 * @param curves 多条多样性曲线
 * @param showRankAbundance true: 显示 Whittaker plot 子图
 * @param showRarefaction true: 显示 Rarefaction 子图
 * @param logRankX true: rank-abundance X 轴 log10 刻度 (Whittaker 经典)
 * @param modifier
 * @param contentDesc 无障碍描述
 */
@Composable
fun DiversityPlot(
    curves: List<DiversityCurve>,
    modifier: Modifier = Modifier,
    showRankAbundance: Boolean = true,
    showRarefaction: Boolean = true,
    logRankX: Boolean = true,
    contentDesc: String? = null,
) {
    val measurer = rememberTextMeasurer()
    val cs = MaterialTheme.colorScheme
    val titleStyle = TextStyle(color = cs.onSurface, fontSize = 11.sp, fontFamily = Mono)
    val axisStyle = TextStyle(color = cs.onSurfaceVariant, fontSize = 9.sp, fontFamily = Mono)
    val legendStyle = TextStyle(color = cs.onSurface, fontSize = 10.sp, fontFamily = Mono)

    // P1.6.3 fix: 把硬编码 "Rank-Abundance" / "Rarefaction" / "rank" / "N" 提到 Composable 作用域,
    //   让 drawXxx (DrawScope, 非 Composable) 也能复用这些 label
    val rankAbundanceTitle = stringResource(R.string.diversity_plot_title_rank_abundance)
    val rarefactionTitle = stringResource(R.string.diversity_plot_title_rarefaction)
    val rankAxisLabel = stringResource(R.string.diversity_plot_axis_rank)
    val nAxisLabel = stringResource(R.string.diversity_plot_axis_n)

    // 自动分配颜色
    val colored = curves.mapIndexed { i, c ->
        c.copy(color = c.color ?: PlotPalette[i % PlotPalette.size])
    }
    val legendText = colored.joinToString("   ") { (it.color to it.name).let { (col, name) -> "■ $name" } }

    Column(modifier = modifier.fillMaxSize()) {
        if (showRankAbundance && colored.any { it.abundances.isNotEmpty() }) {
            Text(rankAbundanceTitle, style = titleStyle)
            Spacer(Modifier.size(2.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f, fill = true)
                    .let { if (contentDesc != null) it.semantics { this.contentDescription = contentDesc } else it },
            ) {
                drawRankAbundance(colored, measurer, titleStyle, axisStyle, logRankX, cs.onSurfaceVariant, cs.primary, rankAxisLabel)
            }
        }
        if (showRarefaction && colored.any { it.sampleSizes.isNotEmpty() }) {
            if (showRankAbundance) Spacer(Modifier.height(8.dp))
            Text(rarefactionTitle, style = titleStyle)
            Spacer(Modifier.size(2.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f, fill = true),
            ) {
                drawRarefaction(colored, measurer, titleStyle, axisStyle, cs.onSurfaceVariant, cs.primary, nAxisLabel)
            }
        }
        // 图例
        Spacer(Modifier.height(6.dp))
        Text(legendText, style = legendStyle, color = cs.onSurfaceVariant)
    }
}

// ---- Rank-Abundance 子图 ----

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawRankAbundance(
    curves: List<DiversityCurve>,
    measurer: androidx.compose.ui.text.TextMeasurer,
    labelStyle: TextStyle,
    axisStyle: TextStyle,
    logRankX: Boolean,
    axisColor: Color,
    defaultCurveColor: Color,
    rankAxisLabel: String,  // P1.6.3 fix: 从 Composable 作用域传入 i18n label
) {
    val w = size.width
    val h = size.height
    val leftMargin = 40f
    val rightMargin = 16f
    val topMargin = 8f
    val bottomMargin = 24f
    val plotW = max(1f, w - leftMargin - rightMargin)
    val plotH = max(1f, h - topMargin - bottomMargin)

    // 全局 max
    val maxRank = curves.maxOf { it.abundances.size }
    val maxY = curves.flatMap { it.abundances }.maxOrNull() ?: 1.0

    val xScale = if (logRankX && maxRank > 1) {
        plotW / log10(maxRank.toFloat())
    } else if (maxRank > 1) {
        plotW / (maxRank - 1).toFloat()
    } else 0f

    fun px(rank: Int): Float = if (logRankX) {
        if (rank > 0) leftMargin + (log10(rank.toFloat()) * xScale) else leftMargin
    } else {
        leftMargin + (rank - 1).toFloat() * xScale
    }
    fun py(abundance: Double): Float = topMargin + plotH - (abundance / maxY).toFloat() * plotH

    // 坐标轴
    drawLine(axisColor, Offset(leftMargin, topMargin), Offset(leftMargin, topMargin + plotH), strokeWidth = 1f)
    drawLine(axisColor, Offset(leftMargin, topMargin + plotH), Offset(leftMargin + plotW, topMargin + plotH), strokeWidth = 1f)

    // Y 轴标签 (max, mid, 0)
    drawText(measurer, AnnotatedString("%.0f".format(maxY)), topLeft = Offset(2f, topMargin - 2f), style = axisStyle)
    drawText(measurer, AnnotatedString("%.0f".format(maxY / 2)), topLeft = Offset(2f, topMargin + plotH / 2 - 6f), style = axisStyle)
    drawText(measurer, AnnotatedString("0"), topLeft = Offset(2f, topMargin + plotH - 4f), style = axisStyle)

    // X 轴标签 (rank)
    val xLabelCount = 5
    for (i in 0..xLabelCount) {
        val rank = if (logRankX) {
            // 在 log 刻度上等距分布
            val logRankMin = 0.0
            val logRankMax = log10(maxRank.toDouble())
            val logRank = logRankMin + (logRankMax - logRankMin) * i / xLabelCount
            (10.0.pow(logRank)).toInt()
        } else {
            1 + (maxRank - 1) * i / xLabelCount
        }
        if (rank in 1..maxRank) {
            drawText(measurer, AnnotatedString(rank.toString()), topLeft = Offset(px(rank) - 6f, topMargin + plotH + 4f), style = axisStyle)
        }
    }
    // X 轴标题
    // P1.6.3 fix: 硬编码 "rank" → rankAxisLabel
    drawText(measurer, AnnotatedString(rankAxisLabel), topLeft = Offset(leftMargin + plotW - 24f, topMargin + plotH + 14f), style = axisStyle)

    // 每条曲线
    curves.forEach { curve ->
        if (curve.abundances.isEmpty()) return@forEach
        val color = curve.color ?: defaultCurveColor
        val path = Path()
        curve.abundances.forEachIndexed { idx, ab ->
            val x = px(idx + 1)
            val y = py(ab)
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color = color, style = Stroke(width = 2f, cap = StrokeCap.Round))
        // 点 (抽样避免过密)
        val pointCount = curve.abundances.size
        val showPoints = pointCount <= 100
        if (showPoints) {
            val pts = curve.abundances.mapIndexed { idx, ab -> Offset(px(idx + 1), py(ab)) }
            drawPoints(pts, color = color, pointMode = PointMode.Points, strokeWidth = 4f)
        }
    }
}

private fun Double.pow(exp: Double): Double = Math.pow(this, exp)
private fun Float.pow(exp: Float): Float = Math.pow(this.toDouble(), exp.toDouble()).toFloat()

// ---- Rarefaction 子图 ----

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawRarefaction(
    curves: List<DiversityCurve>,
    measurer: androidx.compose.ui.text.TextMeasurer,
    labelStyle: TextStyle,
    axisStyle: TextStyle,
    axisColor: Color,
    defaultCurveColor: Color,
    nAxisLabel: String,  // P1.6.3 fix: 从 Composable 作用域传入 i18n label
) {
    val w = size.width
    val h = size.height
    val leftMargin = 40f
    val rightMargin = 16f
    val topMargin = 8f
    val bottomMargin = 24f
    val plotW = max(1f, w - leftMargin - rightMargin)
    val plotH = max(1f, h - topMargin - bottomMargin)

    val maxX = curves.flatMap { it.sampleSizes }.maxOrNull() ?: 1
    val maxY = curves.flatMap { it.expectedRichness }.maxOrNull() ?: 1.0

    val xScale = if (maxX > 0) plotW / maxX.toFloat() else 0f
    val yScale = if (maxY > 0) plotH / maxY.toFloat() else 0f

    fun px(x: Int) = leftMargin + x * xScale
    fun py(y: Double) = topMargin + plotH - (y * yScale).toFloat()

    // 坐标轴
    drawLine(axisColor, Offset(leftMargin, topMargin), Offset(leftMargin, topMargin + plotH), strokeWidth = 1f)
    drawLine(axisColor, Offset(leftMargin, topMargin + plotH), Offset(leftMargin + plotW, topMargin + plotH), strokeWidth = 1f)

    // Y 轴标签
    drawText(measurer, AnnotatedString("%.0f".format(maxY)), topLeft = Offset(2f, topMargin - 2f), style = axisStyle)
    drawText(measurer, AnnotatedString("%.0f".format(maxY / 2)), topLeft = Offset(2f, topMargin + plotH / 2 - 6f), style = axisStyle)
    drawText(measurer, AnnotatedString("0"), topLeft = Offset(2f, topMargin + plotH - 4f), style = axisStyle)

    // X 轴标签
    val xLabelCount = 5
    for (i in 0..xLabelCount) {
        val x = maxX * i / xLabelCount
        drawText(measurer, AnnotatedString(x.toString()), topLeft = Offset(px(x) - 8f, topMargin + plotH + 4f), style = axisStyle)
    }
    drawText(measurer, AnnotatedString(nAxisLabel), topLeft = Offset(leftMargin + plotW - 6f, topMargin + plotH + 14f), style = axisStyle)

    // 每条曲线
    curves.forEach { curve ->
        if (curve.sampleSizes.isEmpty() || curve.expectedRichness.isEmpty()) return@forEach
        val n = min(curve.sampleSizes.size, curve.expectedRichness.size)
        val color = curve.color ?: defaultCurveColor
        val path = Path()
        for (i in 0 until n) {
            val x = px(curve.sampleSizes[i])
            val y = py(curve.expectedRichness[i])
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color = color, style = Stroke(width = 2f, cap = StrokeCap.Round))
    }
}


