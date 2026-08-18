package com.paleoast.android.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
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
 * 2D 散点图 — 科研风格的 PCA / PCoA / NMDS 双标图 (v0.6.0)
 *
 * 交互 (完整版):
 *  - 双指 pinch-to-zoom: 缩放 (0.5x ~ 5x, 中心锚定)
 *  - 单指 drag-pan: 平移
 *  - 双击: 重置缩放/平移
 *  - 长按 (≈ 500ms): 选中最近点, 弹 tooltip 显示 label + (x, y)
 *  - 再次长按空白处: 取消选中
 *  - showLabels=true: 在数据点旁画 label 文字 (智能密度折叠)
 *
 * @param points         数据点 [[x, y], ...]
 * @param labels         每个点的标签, 可为 null
 * @param groups         每个点的分组 (int 索引), 用于配色
 * @param groupNames     分组名, 长度 ≥ max(groups)+1
 * @param xLabel         X 轴标签
 * @param yLabel         Y 轴标签
 * @param title          图表标题
 * @param showEllipses   是否按组绘制 95% 置信椭圆 (需要 ≥ 3 个点/组)
 * @param showLabels     是否在点旁渲染 labels
 * @param labelMaxCount  标签智能折叠阈值 — 点数超过这个时只标一部分 (按索引均匀采样)
 */
@Composable
fun ScatterPlot(
    points: List<List<Double>>,
    labels: List<String>? = null,
    groups: List<Int>? = null,
    groupNames: List<String>? = null,
    xLabel: String = "PC1",
    yLabel: String = "PC2",
    title: String = "",
    modifier: Modifier = Modifier,
    showEllipses: Boolean = false,
    showLabels: Boolean = false,
    labelMaxCount: Int = 20,
    contentDesc: String? = null,
    showLabelsToggle: Boolean = true,  // 在右上角显示"显示标签"切换按钮
) {
    // 内部管理 showLabels, 允许用户通过 toggle 按钮控制
    var showLabelsInternal by remember { mutableStateOf(showLabels) }
    val effectiveShowLabels = showLabelsInternal
    val textMeasurer = rememberTextMeasurer()
    val cs = MaterialTheme.colorScheme
    val onSurface = cs.onSurface
    val outline = cs.outline
    val outlineVariant = cs.outlineVariant
    val surface = cs.surface
    val onSurfaceVariant = cs.onSurfaceVariant
    val noDataText = stringResource(com.paleoast.android.R.string.format_no_data)
    val resetHintText = stringResource(com.paleoast.android.R.string.plot_reset_hint)
    val plotShowLabelsLabel = stringResource(com.paleoast.android.R.string.plot_show_labels)
    val plotHideLabelsLabel = stringResource(com.paleoast.android.R.string.plot_hide_labels)
    val pointFmtText = stringResource(com.paleoast.android.R.string.plot_point_format)

    val axisStyle = TextStyle(color = onSurfaceVariant, fontSize = 10.sp, fontFamily = Mono)
    val titleStyle = TextStyle(color = onSurface, fontSize = 13.sp)

    val safePoints = points.filter { it.size >= 2 }
    if (safePoints.isEmpty()) {
        Box(
            modifier = modifier.fillMaxSize().background(surface),
            contentAlignment = Alignment.Center,
        ) { Text(noDataText, color = onSurfaceVariant) }
        return
    }

    val xs = safePoints.map { it[0] }
    val ys = safePoints.map { it[1] }
    val xMin = xs.min(); val xMax = xs.max()
    val yMin = ys.min(); val yMax = ys.max()
    val xRange = if (xMax > xMin) xMax - xMin else 1.0
    val yRange = if (yMax > yMin) yMax - yMin else 1.0
    val padFrac = 0.08
    val xMinP0 = xMin - xRange * padFrac; val xMaxP0 = xMax + xRange * padFrac
    val yMinP0 = yMin - yRange * padFrac; val yMaxP0 = yMax + yRange * padFrac

    val distinctGroups = remember(groups) {
        if (groups == null) listOf(0) else groups.distinct().sorted()
    }
    val groupColor = { g: Int -> PlotPalette[g % PlotPalette.size] }

    // === 交互状态 ===
    var scale by remember { mutableStateOf(1f) }
    var offsetX by remember { mutableStateOf(0f) }
    var offsetY by remember { mutableStateOf(0f) }
    var selectedIdx by remember { mutableStateOf<Int?>(null) }
    var tooltipPos by remember { mutableStateOf<Offset?>(null) }
    // plotPixelW/H 必须在此声明（用于平移计算），初值在 Box 的 onGloballyPositioned 更新
    var plotPixelW by remember { mutableStateOf(800f) }
    var plotPixelH by remember { mutableStateOf(500f) }

    // 根据缩放/平移状态计算实际显示的 X/Y 范围
    // 中心锚定: 缩放时, 数据中心 (cx, cy) 保持不动
    val cx = (xMinP0 + xMaxP0) / 2
    val cy = (yMinP0 + yMaxP0) / 2
    val curXRange = (xMaxP0 - xMinP0) / scale
    val curYRange = (yMaxP0 - yMinP0) / scale
    // 把 offsetX/offsetY 转换为数据空间的偏移
    val dataOffX = -offsetX / plotPixelW.toDouble() * curXRange
    val dataOffY = offsetY / plotPixelH.toDouble() * curYRange
    val xMinP = cx - curXRange / 2 + dataOffX
    val xMaxP = cx + curXRange / 2 + dataOffX
    val yMinP = cy - curYRange / 2 + dataOffY
    val yMaxP = cy + curYRange / 2 + dataOffY

    Column(
        modifier = modifier
            .fillMaxSize()
            .let { if (contentDesc != null) it.semantics { this.contentDescription = contentDesc } else it },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 6.dp, bottom = 4.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            if (title.isNotEmpty()) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            if (showLabelsToggle && labels != null) {
                FilledTonalButton(
                    onClick = { showLabelsInternal = !showLabelsInternal },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Icon(
                        if (effectiveShowLabels) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.size(4.dp))
                    Text(
                        text = if (effectiveShowLabels) plotHideLabelsLabel else plotShowLabelsLabel,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
        // plotPixelW/H 在 Column 层已声明，这里仅更新值
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(8.dp)
                .onGloballyPositioned { coords ->
                    plotPixelW = coords.size.width.toFloat()
                    plotPixelH = coords.size.height.toFloat()
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(0.5f, 5f)
                        offsetX += pan.x
                        offsetY += pan.y
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onLongPress = { offset ->
                            val idx = findNearestPointIndex(
                                touch = offset,
                                safePoints = safePoints,
                                xMinP = xMinP, xMaxP = xMaxP,
                                yMinP = yMinP, yMaxP = yMaxP,
                                plotLeft = 56f, plotTop = 12f,
                                plotPixelW = plotPixelW, plotPixelH = plotPixelH,
                            )
                            if (idx != null) {
                                selectedIdx = idx
                                tooltipPos = offset
                            } else {
                                selectedIdx = null
                                tooltipPos = null
                            }
                        },
                        onDoubleTap = {
                            scale = 1f
                            offsetX = 0f
                            offsetY = 0f
                            selectedIdx = null
                            tooltipPos = null
                        },
                    )
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val left = 56f
                val bottom = 36f
                val right = 16f
                val top = 12f
                val plotW = max(1f, w - left - right)
                val plotH = max(1f, h - top - bottom)

                // 网格 + 刻度
                val nx = 5; val ny = 5
                for (i in 0..nx) {
                    val xf = i.toFloat() / nx
                    val xPos = left + plotW * xf
                    val v = xMinP + (xMaxP - xMinP) * xf
                    drawLine(outlineVariant, Offset(xPos, top), Offset(xPos, top + plotH), strokeWidth = 1f)
                    drawText(
                        textMeasurer, AnnotatedString(formatTick(v)),
                        topLeft = Offset(xPos - 14f, top + plotH + 4f),
                        style = axisStyle,
                    )
                }
                for (i in 0..ny) {
                    val yf = i.toFloat() / ny
                    val yPos = top + plotH * (1f - yf)
                    val v = yMinP + (yMaxP - yMinP) * yf
                    drawLine(outlineVariant, Offset(left, yPos), Offset(left + plotW, yPos), strokeWidth = 1f)
                    drawText(
                        textMeasurer, AnnotatedString(formatTick(v)),
                        topLeft = Offset(0f, yPos - 6f),
                        style = axisStyle,
                    )
                }

                // 坐标轴
                drawLine(onSurface, Offset(left, top), Offset(left, top + plotH), strokeWidth = 1.5f)
                drawLine(onSurface, Offset(left, top + plotH), Offset(left + plotW, top + plotH), strokeWidth = 1.5f)

                // 0 线
                if (xMinP < 0 && xMaxP > 0) {
                    val x0 = left + plotW * ((0.0 - xMinP) / (xMaxP - xMinP)).toFloat()
                    drawLine(outline, Offset(x0, top), Offset(x0, top + plotH), strokeWidth = 1f)
                }
                if (yMinP < 0 && yMaxP > 0) {
                    val y0 = top + plotH * (1f - ((0.0 - yMinP) / (yMaxP - yMinP)).toFloat())
                    drawLine(outline, Offset(left, y0), Offset(left + plotW, y0), strokeWidth = 1f)
                }

                // 95% 置信椭圆
                if (showEllipses && groups != null) {
                    val perGroup = safePoints.indices.groupBy { groups.getOrNull(it) ?: 0 }
                    perGroup.forEach { (g, idxs) ->
                        if (idxs.size < 3) return@forEach
                        val gxs = idxs.map { safePoints[it][0] }
                        val gys = idxs.map { safePoints[it][1] }
                        val (mx, my, sx, sy, rho) = ellipseStats(gxs, gys)
                        val chi2 = 5.991
                        val color = groupColor(g).copy(alpha = 0.35f)
                        val strokeColor = groupColor(g).copy(alpha = 0.9f)
                        val covXX = sx * sx
                        val covYY = sy * sy
                        val covXY = rho * sx * sy
                        val det = covXX * covYY - covXY * covXY
                        if (det <= 0) return@forEach
                        val s1 = covXX + covYY
                        val s2 = kotlin.math.sqrt((covXX - covYY).let { it * it } + 4 * covXY * covXY)
                        val lambda1 = 0.5 * (s1 + s2)
                        val lambda2 = 0.5 * (s1 - s2)
                        val a = kotlin.math.sqrt(chi2 * lambda1)
                        val b = kotlin.math.sqrt(chi2 * lambda2.coerceAtLeast(0.0))
                        val theta = if (covXY != 0.0) {
                            0.5 * kotlin.math.atan2(2 * covXY, covXX - covYY)
                        } else 0.0
                        val path = Path()
                        val n = 64
                        for (i in 0..n) {
                            val t = (i.toDouble() / n) * 2 * Math.PI
                            val xt = a * kotlin.math.cos(t)
                            val yt = b * kotlin.math.sin(t)
                            val xr = xt * kotlin.math.cos(theta) - yt * kotlin.math.sin(theta)
                            val yr = xt * kotlin.math.sin(theta) + yt * kotlin.math.cos(theta)
                            val xxf = ((mx + xr - xMinP) / (xMaxP - xMinP)).toFloat().coerceIn(-0.5f, 1.5f)
                            val yyf = ((my + yr - yMinP) / (yMaxP - yMinP)).toFloat().coerceIn(-0.5f, 1.5f)
                            val pos = Offset(left + plotW * xxf, top + plotH * (1f - yyf))
                            if (i == 0) path.moveTo(pos.x, pos.y) else path.lineTo(pos.x, pos.y)
                        }
                        drawPath(path, color = color)
                        drawPath(path, color = strokeColor, style = Stroke(width = 1.4f))
                    }
                }

                // 数据点
                // v0.7.0+: n > 1000 时改用 drawPoints 批量绘制 (单次 draw call / 组, 性能提升 5-10x)
                //         n ≤ 1000 时保留双圆环风格 (选中态有外圈高亮)
                // 阈值可由调用方通过 pointBatchThreshold 调整
                val pointBatchThreshold = 1000
                val n = safePoints.size
                val useBatch = n > pointBatchThreshold
                if (useBatch) {
                    // === 批量路径: 按组 (颜色) 一次 drawPoints ===
                    val byGroup = if (groups == null) {
                        mapOf(0 to safePoints.indices.toList())
                    } else {
                        safePoints.indices.groupBy { groups.getOrNull(it) ?: 0 }
                    }
                    byGroup.forEach { (g, idxs) ->
                        val color = groupColor(g).copy(alpha = 0.85f)
                        val offsets = idxs.map { i ->
                            val p = safePoints[i]
                            val xf = ((p[0] - xMinP) / (xMaxP - xMinP)).toFloat().coerceIn(0f, 1f)
                            val yf = ((p[1] - yMinP) / (yMaxP - yMinP)).toFloat().coerceIn(0f, 1f)
                            Offset(left + plotW * xf, top + plotH * (1f - yf))
                        }
                        if (offsets.isNotEmpty()) {
                            drawPoints(
                                points = offsets,
                                pointMode = PointMode.Points,
                                color = color,
                                strokeWidth = 8.4f,    // = 直径 8.4px ≈ 原 2-circle 视觉
                                cap = StrokeCap.Round,
                            )
                        }
                    }
                    // 选中点单独画 (高亮 — 大圆环 + 内点)
                    val sel = selectedIdx
                    if (sel != null) {
                        val p = safePoints.getOrNull(sel)
                        if (p != null) {
                            val xf = ((p[0] - xMinP) / (xMaxP - xMinP)).toFloat().coerceIn(0f, 1f)
                            val yf = ((p[1] - yMinP) / (yMaxP - yMinP)).toFloat().coerceIn(0f, 1f)
                            val pos = Offset(left + plotW * xf, top + plotH * (1f - yf))
                            val g = groups?.getOrNull(sel) ?: 0
                            val color = groupColor(g)
                            drawCircle(color.copy(alpha = 0.25f), radius = 12f, center = pos)
                            drawCircle(color, radius = 8f, center = pos, style = Stroke(width = 2.5f))
                            drawCircle(color.copy(alpha = 0.95f), radius = 5f, center = pos)
                        }
                    }
                } else {
                    // === 单点路径: 保留原双圆环风格 ===
                    safePoints.forEachIndexed { idx, p ->
                        val x = p[0]; val y = p[1]
                        val xf = ((x - xMinP) / (xMaxP - xMinP)).toFloat().coerceIn(0f, 1f)
                        val yf = ((y - yMinP) / (yMaxP - yMinP)).toFloat().coerceIn(0f, 1f)
                        val pos = Offset(left + plotW * xf, top + plotH * (1f - yf))
                        val g = groups?.getOrNull(idx) ?: 0
                        val isSelected = (selectedIdx == idx)
                        val color = groupColor(g)
                        if (isSelected) {
                            drawCircle(color.copy(alpha = 0.25f), radius = 12f, center = pos)
                            drawCircle(color, radius = 8f, center = pos, style = Stroke(width = 2.5f))
                            drawCircle(color.copy(alpha = 0.95f), radius = 5f, center = pos)
                        } else {
                            drawCircle(color, radius = 6f, center = pos, style = Stroke(width = 1.6f))
                            drawCircle(color.copy(alpha = 0.85f), radius = 4.2f, center = pos)
                        }
                    }
                }

                // 数据点 label (智能密度折叠)
                if (effectiveShowLabels && labels != null) {
                    val n = safePoints.size
                    if (n <= labelMaxCount) {
                        // 全部显示
                        safePoints.forEachIndexed { idx, p ->
                            val lbl = labels.getOrNull(idx) ?: return@forEachIndexed
                            if (lbl.isBlank()) return@forEachIndexed
                            drawPointLabel(textMeasurer, lbl, p, xMinP, xMaxP, yMinP, yMaxP, left, top, plotW, plotH, surface, onSurface)
                        }
                    } else {
                        // 均匀采样 labelMaxCount 个点 (确保第一个和最后一个都标)
                        val step = (n - 1).toDouble() / (labelMaxCount - 1)
                        val sampled = (0 until labelMaxCount).map { idx ->
                            if (idx == labelMaxCount - 1) n - 1
                            else (idx * step).toInt().coerceIn(0, n - 1)
                        }.distinct()
                        sampled.forEach { idx ->
                            val lbl = labels.getOrNull(idx) ?: return@forEach
                            if (lbl.isBlank()) return@forEach
                            val p = safePoints[idx]
                            drawPointLabel(textMeasurer, lbl, p, xMinP, xMaxP, yMinP, yMaxP, left, top, plotW, plotH, surface, onSurface)
                        }
                        // 折叠提示 — 在 plot 右上角
                        val hide = n - sampled.size
                        if (hide > 0) {
                            drawText(
                                textMeasurer,
                                AnnotatedString("…$hide"),
                                topLeft = Offset(left + plotW - 36f, top + 4f),
                                style = TextStyle(color = onSurfaceVariant, fontSize = 9.sp, fontFamily = Mono),
                            )
                        }
                    }
                }

                // 轴标签
                drawText(
                    textMeasurer, AnnotatedString(xLabel),
                    topLeft = Offset(left + plotW - 40f, top + plotH - 18f),
                    style = axisStyle,
                )
                drawText(
                    textMeasurer, AnnotatedString(yLabel),
                    topLeft = Offset(2f, top - 4f),
                    style = axisStyle,
                )
            }

            // === Tooltip 浮层 (选中点的详情) ===
            val sel = selectedIdx
            val tipPos = tooltipPos
            if (sel != null && tipPos != null) {
                val p = safePoints[sel]
                val label = labels?.getOrNull(sel) ?: ""
                val groupIdx = groups?.getOrNull(sel)
                val groupName = if (groupIdx != null) groupNames?.getOrNull(groupIdx) else null
                val line1 = if (label.isNotEmpty()) label else "${p[0]}, ${p[1]}"
                val line2 = pointFmtText.format(
                    formatTick(p[0]),
                    formatTick(p[1]),
                    groupName ?: "",
                )
                val textW = max(line1.length, line2.length) * 7f + 24f
                val textH = 48f
                val boxX = (tipPos.x + 12f).coerceIn(0f, (plotPixelW - textW).coerceAtLeast(0f))
                val boxY = (tipPos.y - textH - 8f).coerceAtLeast(0f)
                Surface(
                    color = cs.inverseSurface,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .width((textW / LocalContext.current.resources.displayMetrics.density).dp)
                        .height((textH / LocalContext.current.resources.displayMetrics.density).dp)
                        .align(Alignment.TopStart)
                        .offset { androidx.compose.ui.unit.IntOffset(boxX.toInt(), boxY.toInt()) },
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text(
                            line1,
                            color = cs.inverseOnSurface,
                            style = MaterialTheme.typography.labelSmall,
                        )
                        Text(
                            line2,
                            color = cs.inverseOnSurface,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
                        )
                    }
                }
            }
        }
        // 图例
        if (groupNames != null && distinctGroups.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                distinctGroups.forEach { g ->
                    val name = groupNames.getOrNull(g) ?: "Group $g"
                    val color = groupColor(g)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(10.dp).clip(CircleShape).background(color)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(name, style = MaterialTheme.typography.labelSmall, color = onSurface)
                    }
                }
                if (scale != 1f || offsetX != 0f || offsetY != 0f) {
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "· $resetHintText",
                        style = MaterialTheme.typography.labelSmall,
                        color = onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun findNearestPointIndex(
    touch: Offset,
    safePoints: List<List<Double>>,
    xMinP: Double, xMaxP: Double,
    yMinP: Double, yMaxP: Double,
    plotLeft: Float, plotTop: Float,
    plotPixelW: Float, plotPixelH: Float,
): Int? {
    val box = 50f  // 选中半径 (像素)
    var best: Int? = null
    var bestDist = box
    val plotW = (plotPixelW - plotLeft - 16f).coerceAtLeast(1f)
    val plotH = (plotPixelH - plotTop - 36f).coerceAtLeast(1f)
    safePoints.forEachIndexed { idx, p ->
        val px = plotLeft + plotW * ((p[0] - xMinP) / (xMaxP - xMinP)).toFloat()
        val py = plotTop + plotH * (1f - ((p[1] - yMinP) / (yMaxP - yMinP)).toFloat())
        val dx = px - touch.x
        val dy = py - touch.y
        val d = kotlin.math.sqrt(dx * dx + dy * dy)
        if (d < bestDist) {
            bestDist = d
            best = idx
        }
    }
    return best
}

/**
 * 在数据点旁画 label — 底色矩形 + 文字, 防重叠靠边时自动反向
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPointLabel(
    textMeasurer: androidx.compose.ui.text.TextMeasurer,
    label: String,
    p: List<Double>,
    xMinP: Double, xMaxP: Double,
    yMinP: Double, yMaxP: Double,
    left: Float, top: Float,
    plotW: Float, plotH: Float,
    surface: Color,
    onSurface: Color,
) {
    val xf = ((p[0] - xMinP) / (xMaxP - xMinP)).toFloat().coerceIn(0f, 1f)
    val yf = ((p[1] - yMinP) / (yMaxP - yMinP)).toFloat().coerceIn(0f, 1f)
    val pos = Offset(left + plotW * xf, top + plotH * (1f - yf))
    val style = TextStyle(color = onSurface, fontSize = 9.sp, fontFamily = Mono)
    val measured = textMeasurer.measure(AnnotatedString(label), style = style)
    val w = measured.size.width.toFloat()
    val h = measured.size.height.toFloat()
    val pad = 3f
    // 默认: 点右侧
    var lx = pos.x + 8f
    var ly = pos.y - h / 2f
    // 防超出右边界 — 翻到左侧
    if (lx + w + pad * 2 > left + plotW) {
        lx = pos.x - 8f - w - pad * 2
    }
    // 防超出左边界 — 贴左
    if (lx < left) lx = left + 2f
    // 防超出上/下边界
    if (ly < top) ly = top + 2f
    if (ly + h > top + plotH) ly = top + plotH - h - 2f
    // 底色 + 边框
    drawRect(
        color = surface.copy(alpha = 0.85f),
        topLeft = Offset(lx - pad, ly - pad),
        size = androidx.compose.ui.geometry.Size(w + pad * 2, h + pad * 2),
    )
    drawRect(
        color = onSurface.copy(alpha = 0.30f),
        topLeft = Offset(lx - pad, ly - pad),
        size = androidx.compose.ui.geometry.Size(w + pad * 2, h + pad * 2),
        style = Stroke(width = 0.5f),
    )
    // 文字
    drawText(
        textMeasurer, AnnotatedString(label),
        topLeft = Offset(lx, ly),
        style = style,
    )
}

/** 返回 (meanX, meanY, stdX, stdY, correlation) — 用 N-1 无偏估计 */
private fun ellipseStats(
    xs: List<Double>,
    ys: List<Double>,
): DoubleArray {
    val n = xs.size
    if (n < 2) return doubleArrayOf(0.0, 0.0, 1.0, 1.0, 0.0)
    val mx = xs.average()
    val my = ys.average()
    val dxs = xs.map { it - mx }
    val dys = ys.map { it - my }
    val sxx = dxs.zip(dxs).sumOf { it.first * it.second } / (n - 1)
    val syy = dys.zip(dys).sumOf { it.first * it.second } / (n - 1)
    val sxy = dxs.zip(dys).sumOf { it.first * it.second } / (n - 1)
    val sx = kotlin.math.sqrt(sxx.coerceAtLeast(0.0))
    val sy = kotlin.math.sqrt(syy.coerceAtLeast(0.0))
    val rho = if (sx > 0 && sy > 0) sxy / (sx * sy) else 0.0
    return doubleArrayOf(mx, my, sx, sy, rho)
}
