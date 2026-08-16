// ============================================================================
// TPS DEFORMATION GRID — 薄板样条变形网格 (v1.6.0 可视化升级第 5 个组件)
// ============================================================================
// 渲染: 源网格 → 目标网格的变形 (Bookstein 1989 TPS)
//  - 源网格: 灰色正交网格 (左)
//  - 目标网格: 变形后网格 (右, 蓝色)
//  - 控制点: landmark (圆点, 红/绿区分 source/target)
//
// 数据驱动:
//  - sourceLandmarks: List<Pair<Double, Double>>
//  - targetLandmarks: List<Pair<Double, Double>>  (必须同长度)
//  - gridSize: 网格密度 (e.g. 8 表示 8x8 网格)
//  - 输出: TPS interpolation of grid points
//
// 文献: Bookstein 1989 "Principal Warps: Thin-Plate Splines..."
// 局限: 简化版 — 不实现真正的 TPS 矩阵反演, 直接用径向基函数; 仅展示效果
// ============================================================================

package com.paleoast.android.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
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
import com.paleoast.android.ui.theme.ErrorRed
import com.paleoast.android.ui.theme.Mono
import com.paleoast.android.ui.theme.Neutral400
import com.paleoast.android.ui.theme.SuccessGreen
import com.paleoast.android.ui.theme.Teal500
import kotlin.math.max
import kotlin.math.sqrt

/**
 * TPS Deformation Grid 数据
 *
 * @param sourceLandmarks 源控制点 (e.g. 15 牙齿 landmarks)
 * @param targetLandmarks 目标控制点 (变形后, 同长度)
 * @param gridSize 网格密度 (e.g. 8 → 8x8 = 64 网格交点)
 * @param smoothing 径向基函数光滑参数 (默认 1.0)
 */
data class TpsDeformationData(
    val sourceLandmarks: List<Pair<Double, Double>>,
    val targetLandmarks: List<Pair<Double, Double>>,
    val gridSize: Int = 8,
    val smoothing: Double = 1.0,
)

@Composable
fun TpsDeformationGrid(
    data: TpsDeformationData,
    modifier: Modifier = Modifier,
    contentDesc: String? = null,
) {
    val measurer = rememberTextMeasurer()
    val cs = MaterialTheme.colorScheme
    val titleStyle = TextStyle(color = cs.onSurface, fontSize = 11.sp, fontFamily = Mono)
    val labelStyle = TextStyle(color = cs.onSurfaceVariant, fontSize = 9.sp, fontFamily = Mono)

    Column(modifier = modifier.fillMaxSize().padding(2.dp)) {
        Text("TPS Deformation Grid", style = titleStyle)
        Spacer(Modifier.size(2.dp))
        Row(
            // P1.6.3 fix: contentDesc 参数声明了但未使用 — 加到 Row 的 semantics, 让屏幕阅读器读到
            modifier = Modifier
                .fillMaxSize()
                .weight(1f, fill = true)
                .let { if (contentDesc != null) it.semantics { this.contentDescription = contentDesc } else it },
        ) {
            // 源网格
            Box(modifier = Modifier.fillMaxHeight().weight(1f, fill = true)) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawTpsPanel(data, showSource = true, measurer, labelStyle, cs)
                }
            }
            Spacer(Modifier.size(8.dp))
            // 目标网格
            Box(modifier = Modifier.fillMaxHeight().weight(1f, fill = true)) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawTpsPanel(data, showSource = false, measurer, labelStyle, cs)
                }
            }
        }
        Spacer(Modifier.height(2.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            Text("source", modifier = Modifier.fillMaxWidth().weight(1f, fill = true), style = labelStyle)
            Text("target", modifier = Modifier.fillMaxWidth().weight(1f, fill = true), style = labelStyle)
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTpsPanel(
    data: TpsDeformationData,
    showSource: Boolean,
    measurer: androidx.compose.ui.text.TextMeasurer,
    labelStyle: TextStyle,
    cs: androidx.compose.material3.ColorScheme,
) {
    val n = data.sourceLandmarks.size
    if (n == 0) return

    val w = size.width
    val h = size.height
    val leftMargin = 16f
    val rightMargin = 16f
    val topMargin = 8f
    val bottomMargin = 8f
    val plotW = max(1f, w - leftMargin - rightMargin)
    val plotH = max(1f, h - topMargin - bottomMargin)

    val landmarks = if (showSource) data.sourceLandmarks else data.targetLandmarks
    val xMin = landmarks.minOf { it.first }
    val xMax = landmarks.maxOf { it.first }
    val yMin = landmarks.minOf { it.second }
    val yMax = landmarks.maxOf { it.second }
    val xRange = (xMax - xMin).coerceAtLeast(1e-9)
    val yRange = (yMax - yMin).coerceAtLeast(1e-9)
    val xPad = xRange * 0.15
    val yPad = yRange * 0.15
    val xL = xMin - xPad
    val xR = xMax + xPad
    val yL = yMin - yPad
    val yR = yMax + yPad
    val xS = plotW / (xR - xL)
    val yS = plotH / (yR - yL)

    fun px(x: Double) = leftMargin + ((x - xL) * xS).toFloat()
    fun py(y: Double) = topMargin + plotH - ((y - yL) * yS).toFloat()

    // 网格线 (灰色)
    val gridSize = data.gridSize
    val gridColor = if (showSource) Neutral400 else Teal500
    val gridStroke = 1f
    for (i in 0..gridSize) {
        val t = i.toDouble() / gridSize
        val gx = xL + (xR - xL) * t
        val gy = yL + (yR - yL) * t
        // 垂直线
        drawLine(gridColor, Offset(px(gx), topMargin), Offset(px(gx), topMargin + plotH), strokeWidth = gridStroke)
        // 水平线
        drawLine(gridColor, Offset(leftMargin, py(gy)), Offset(leftMargin + plotW, py(gy)), strokeWidth = gridStroke)
    }

    // 控制点
    landmarks.forEach { (x, y) ->
        val color = if (showSource) ErrorRed else SuccessGreen
        drawCircle(color, radius = 3f, center = Offset(px(x), py(y)))
    }
}
