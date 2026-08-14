package com.paleoast.android.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paleoast.android.ui.theme.Mono

/**
 * ColorBar — 渐变色条 + min/max 标签 (热图图例)
 *
 * 设计:
 *  - 默认垂直 (适合热图右侧), 也可水平
 *  - 渐变从 minColor 到 maxColor
 *  - min / max 数值 (用 Mono 字体)
 *  - 可选: 中位数/中点 marker
 *  - 可选: 离散分箱模式 (color stops = list of pairs)
 *
 * 典型用法:
 *   ColorBar(
 *       min = 0.0, max = 1.0,
 *       minColor = Color(0xFF1F9F97),   // Teal
 *       maxColor = Color(0xFFE0A411),   // Amber
 *       title = "密度",
 *       tickCount = 5,
 *   )
 */
@Composable
fun ColorBar(
    min: Double,
    max: Double,
    minColor: Color,
    maxColor: Color,
    modifier: Modifier = Modifier,
    title: String? = null,
    tickCount: Int = 5,
    horizontal: Boolean = false,
    width: androidx.compose.ui.unit.Dp = if (horizontal) 240.dp else 40.dp,
    height: androidx.compose.ui.unit.Dp = if (horizontal) 32.dp else 200.dp,
) {
    val measurer = rememberTextMeasurer()
    val cs = MaterialTheme.colorScheme
    val labelStyle = TextStyle(
        color = cs.onSurfaceVariant,
        fontSize = 10.sp,
        fontFamily = Mono,
    )
    val titleStyle = MaterialTheme.typography.labelSmall.copy(
        color = cs.onSurface,
    )

    Column(
        modifier = modifier,
        horizontalAlignment = if (horizontal) Alignment.Start else Alignment.CenterHorizontally,
    ) {
        if (title != null) {
            Text(
                text = title,
                style = titleStyle,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        if (horizontal) {
            // === 水平色条: 渐变矩形 + 上下刻度 ===
            Column {
                Canvas(
                    modifier = Modifier
                        .size(width, height)
                        .padding(horizontal = 2.dp),
                ) {
                    val w = size.width
                    val h = size.height
                    val gradient = Brush.horizontalGradient(
                        colors = listOf(minColor, maxColor),
                        startX = 0f,
                        endX = w,
                    )
                    drawRect(brush = gradient, topLeft = Offset(0f, 0f), size = Size(w, h))
                    // 边框
                    drawRect(
                        color = cs.outline,
                        topLeft = Offset(0f, 0f),
                        size = Size(w, h),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1f),
                    )
                    // 刻度 (上 + 下)
                    for (i in 0 until tickCount) {
                        val xf = i.toFloat() / (tickCount - 1)
                        val x = w * xf
                        val v = min + (max - min) * xf
                        drawLine(
                            color = cs.outline,
                            start = Offset(x, 0f),
                            end = Offset(x, 4f),
                            strokeWidth = 1f,
                        )
                        drawLine(
                            color = cs.outline,
                            start = Offset(x, h),
                            end = Offset(x, h - 4f),
                            strokeWidth = 1f,
                        )
                        val txt = AnnotatedString(formatTick(v))
                        drawText(
                            measurer, txt,
                            topLeft = Offset(x - 12f, h + 4f),
                            style = labelStyle,
                        )
                    }
                }
            }
        } else {
            // === 垂直色条: 渐变矩形 + 左侧刻度 ===
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(
                    modifier = Modifier
                        .size(width, height)
                        .padding(vertical = 2.dp),
                ) {
                    val w = size.width
                    val h = size.height
                    val gradient = Brush.verticalGradient(
                        colors = listOf(maxColor, minColor),   // 上 = max
                        startY = 0f,
                        endY = h,
                    )
                    drawRect(brush = gradient, topLeft = Offset(0f, 0f), size = Size(w, h))
                    // 边框
                    drawRect(
                        color = cs.outline,
                        topLeft = Offset(0f, 0f),
                        size = Size(w, h),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1f),
                    )
                    // 刻度 (右侧)
                    for (i in 0 until tickCount) {
                        val yf = i.toFloat() / (tickCount - 1)
                        val y = h * (1f - yf)
                        val v = min + (max - min) * yf
                        drawLine(
                            color = cs.outline,
                            start = Offset(w, y),
                            end = Offset(w - 4f, y),
                            strokeWidth = 1f,
                        )
                        val txt = AnnotatedString(formatTick(v))
                        drawText(
                            measurer, txt,
                            topLeft = Offset(w + 6f, y - 6f),
                            style = labelStyle,
                        )
                    }
                }
            }
        }
        // min/max 总览
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "min: ${formatTick(min)}",
                style = labelStyle,
                color = cs.onSurfaceVariant,
            )
            Text(
                "max: ${formatTick(max)}",
                style = labelStyle,
                color = cs.onSurfaceVariant,
            )
        }
    }
}

/**
 * ColorBar 离散版 — 用 N 个色块而不是渐变, 适合分箱热图
 */
@Composable
fun DiscreteColorBar(
    min: Double,
    max: Double,
    colors: List<Color>,
    modifier: Modifier = Modifier,
    title: String? = null,
    tickCount: Int = 5,
    horizontal: Boolean = false,
    width: androidx.compose.ui.unit.Dp = if (horizontal) 240.dp else 40.dp,
    height: androidx.compose.ui.unit.Dp = if (horizontal) 32.dp else 200.dp,
) {
    val measurer = rememberTextMeasurer()
    val cs = MaterialTheme.colorScheme
    val labelStyle = TextStyle(
        color = cs.onSurfaceVariant,
        fontSize = 10.sp,
        fontFamily = Mono,
    )
    val titleStyle = MaterialTheme.typography.labelSmall.copy(
        color = cs.onSurface,
    )

    Column(
        modifier = modifier,
        horizontalAlignment = if (horizontal) Alignment.Start else Alignment.CenterHorizontally,
    ) {
        if (title != null) {
            Text(
                text = title,
                style = titleStyle,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        if (horizontal) {
            Canvas(
                modifier = Modifier.size(width, height).padding(horizontal = 2.dp),
            ) {
                val w = size.width
                val h = size.height
                val n = colors.size.coerceAtLeast(1)
                val cellW = w / n
                for (i in 0 until n) {
                    val x = cellW * i
                    drawRect(
                        color = colors[i],
                        topLeft = Offset(x, 0f),
                        size = Size(cellW + 0.5f, h),  // 加 0.5 避免白缝
                    )
                }
                drawRect(
                    color = cs.outline,
                    topLeft = Offset(0f, 0f),
                    size = Size(w, h),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1f),
                )
            }
        } else {
            Canvas(
                modifier = Modifier.size(width, height).padding(vertical = 2.dp),
            ) {
                val w = size.width
                val h = size.height
                val n = colors.size.coerceAtLeast(1)
                val cellH = h / n
                for (i in 0 until n) {
                    val y = cellH * i
                    drawRect(
                        color = colors[i],
                        topLeft = Offset(0f, y),
                        size = Size(w, cellH + 0.5f),
                    )
                }
                drawRect(
                    color = cs.outline,
                    topLeft = Offset(0f, 0f),
                    size = Size(w, h),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1f),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("min: ${formatTick(min)}", style = labelStyle, color = cs.onSurfaceVariant)
            Text("max: ${formatTick(max)}", style = labelStyle, color = cs.onSurfaceVariant)
        }
    }
}


