// ============================================================================
// STRATIGRAPHY PLOT — CONISS 树状图 (v1.6.0 可视化升级第 4 个组件)
// ============================================================================
// 渲染: CONISS 分带算法的层次聚类树 (类似 R rioja::chclust 输出的 dendrogram)
//  - X 轴: 高度 (dissimilarity), 树状图从左 (单点) 到右 (合并)
//  - Y 轴: 样本 (从上到下按聚类顺序)
//  - 内部节点: 垂直连接线
//  - 关键分带线: 虚线 (用户指定 cutHeight)
//
// 数据驱动:
//  - clusters: List<List<Int>>  — 合并历史, 倒数第二层是 (cluster_a, cluster_b, dissimilarity, size)
//  - sampleNames: List<String>  — 样本名 (按原始顺序, 用于 Y 轴标签)
//
// 文献: Grimm 1987 CONISS; R rioja::chclust
// 局限: 不支持非二叉树 (当前实现假设 2 叉合并); 不支持水平翻转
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
import androidx.compose.ui.graphics.PathEffect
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
import com.paleoast.android.ui.theme.Teal500
import com.paleoast.android.ui.theme.WarningOrange
import kotlin.math.max

/**
 * CONISS 合并步骤 (一次合并: cluster_a + cluster_b → new_cluster, dissimilarity)
 *
 * @param dissimilarity 合并高度 (Bray-Curtis 或欧氏)
 * @param leftSize, rightSize 合并前的样本数
 * @param memberIds 合并后包含的样本 ID (按当前顺序, 用于 Y 轴定位)
 */
data class ConissMerge(
    val dissimilarity: Double,
    val leftSize: Int,
    val rightSize: Int,
    val memberIds: List<Int>,
)

/**
 * StratigraphyPlot 数据
 *
 * @param title 标题
 * @param sampleNames Y 轴样本名 (与 merge 顺序无关, 用于显示)
 * @param merges CONISS 合并历史 (按 dissimilarity 升序), 大小 = n_samples - 1
 * @param cutHeight 关键分带高度 (虚线, null = 不显示)
 */
data class StratigraphyData(
    val title: String = "CONISS Dendrogram",
    val sampleNames: List<String>,
    val merges: List<ConissMerge>,
    val cutHeight: Double? = null,
)

@Composable
fun StratigraphyPlot(
    data: StratigraphyData,
    modifier: Modifier = Modifier,
    contentDesc: String? = null,
) {
    val measurer = rememberTextMeasurer()
    val cs = MaterialTheme.colorScheme
    val titleStyle = TextStyle(color = cs.onSurface, fontSize = 11.sp, fontFamily = Mono)
    val axisStyle = TextStyle(color = cs.onSurfaceVariant, fontSize = 9.sp, fontFamily = Mono)
    val labelStyle = TextStyle(color = cs.onSurface, fontSize = 9.sp, fontFamily = Mono)

    Column(modifier = modifier.fillMaxSize().padding(2.dp)) {
        Text(data.title, style = titleStyle)
        Spacer(Modifier.size(2.dp))
        Box(modifier = Modifier.fillMaxSize().weight(1f, fill = true)) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .let { if (contentDesc != null) it.semantics { this.contentDescription = contentDesc } else it },
            ) {
                drawStratigraphy(data, measurer, axisStyle, labelStyle, cs)
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawStratigraphy(
    data: StratigraphyData,
    measurer: androidx.compose.ui.text.TextMeasurer,
    axisStyle: TextStyle,
    labelStyle: TextStyle,
    cs: androidx.compose.material3.ColorScheme,
) {
    val n = data.sampleNames.size
    if (n == 0) return

    val w = size.width
    val h = size.height
    val leftMargin = 80f
    val rightMargin = 12f
    val topMargin = 8f
    val bottomMargin = 24f
    val plotW = max(1f, w - leftMargin - rightMargin)
    val plotH = max(1f, h - topMargin - bottomMargin)

    val maxDiss = data.merges.maxOfOrNull { it.dissimilarity } ?: 1.0
    val xScale = if (maxDiss > 0) plotW / maxDiss.toFloat() else 0f
    val yScale = if (n >= 1) plotH / maxOf(n - 1, 1).toFloat() else 0f

    fun px(d: Double) = leftMargin + (d * xScale).toFloat()
    fun py(idx: Int) = topMargin + idx * yScale

    // 坐标轴
    drawLine(cs.onSurfaceVariant, Offset(leftMargin, topMargin), Offset(leftMargin, topMargin + plotH), strokeWidth = 1f)
    drawLine(cs.onSurfaceVariant, Offset(leftMargin, topMargin + plotH), Offset(leftMargin + plotW, topMargin + plotH), strokeWidth = 1f)

    // X 轴标签 (dissimilarity)
    val xLabels = 5
    for (i in 0..xLabels) {
        val d = maxDiss * i / xLabels
        drawText(measurer, AnnotatedString("%.2f".format(d)), topLeft = Offset(px(d) - 12f, topMargin + plotH + 4f), style = axisStyle)
    }
    drawText(measurer, AnnotatedString("dissimilarity"), topLeft = Offset(leftMargin + plotW - 60f, topMargin + plotH + 14f), style = axisStyle)

    // Y 轴: 原始样本名 (按 sampleNames 顺序)
    data.sampleNames.forEachIndexed { i, name ->
        val y = py(i)
        drawText(measurer, AnnotatedString(name.take(10)), topLeft = Offset(4f, y - 4f), style = labelStyle)
    }

    // 画初始 "点" (每个样本是高度 0)
    // 模拟树合并: 每次合并画垂直线连接组内所有成员到 merge 高度
    for (merge in data.merges) {
        val cx = px(merge.dissimilarity)
        val my = merge.memberIds.map { py(it) }
        // 画垂直线连接组内成员 (按排序的 y)
        val sortedMy = my.sorted()
        for (i in 0 until sortedMy.size - 1) {
            drawLine(Teal500, Offset(cx, sortedMy[i]), Offset(cx, sortedMy[i + 1]), strokeWidth = 1.5f)
        }
    }

    // cutHeight 虚线
    if (data.cutHeight != null && data.cutHeight > 0) {
        val cx = px(data.cutHeight)
        val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f)
        drawLine(WarningOrange, Offset(cx, topMargin), Offset(cx, topMargin + plotH), strokeWidth = 1.5f, pathEffect = dash)
    }
}
