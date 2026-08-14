package com.paleoast.android.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.paleoast.android.R

/**
 * AutoChart — v0.7.0+ 引入
 *
 * 根据 Map<String, Any?> 的 value shape 自动选最合适的可视化:
 *
 *  优先级 (从高到低):
 *  1. `data` / `matrix` / `distance_matrix` / `correlation` 是 List<List<Double>>
 *       维度=2D (n×2): 散点图 (e.g. PCoA coords, NMDS)
 *       维度=n×n 对称矩阵: 热图 (e.g. 距离矩阵, 相关矩阵)
 *  2. `coords` / `embedding` / `samples` 是 List<List<Double>> 维度=2D → 散点图
 *  3. `p_values` / `contributions` / `loadings` 是 Map<String, Double> → 横向条形图
 *  4. `values` / `series` / `curve` / `data` 是 List<Double> → 折线图
 *  5. `hist` / `bins` / `distribution` 是 List<Double> → 直方图
 *  6. `null_distribution` 是 List<Double> + 标量 statistic → 直方图 + 标线
 *  7. 其余: 回退到 ResultMapView 文本
 *
 * @param data  Python API 返回的 Map
 * @param modifier
 * @param showRawAlways  true: 永远附加原始 ResultMapView 文本 (默认 false, 让 viz 占主)
 */
@Composable
fun AutoChart(
    data: Map<String, Any?>,
    modifier: Modifier = Modifier,
    showRawAlways: Boolean = false,
) {
    val autoRawText = stringResource(R.string.result_collapse)
    val picked = remember(data) { pickAutoChart(data) }
    if (picked == null) {
        ResultMapView(title = autoRawText, data = data, modifier = modifier)
        return
    }
    when (picked) {
        is AutoChartPick.Line -> LineChart(
            series = picked.series,
            xValues = picked.xValues,
            modifier = modifier,
            contentDesc = picked.desc,
        )
        is AutoChartPick.Bar -> BarChart(
            items = picked.items,
            modifier = modifier,
            vertical = false,
            contentDesc = picked.desc,
        )
        is AutoChartPick.Histogram -> Histogram(
            values = picked.values,
            modifier = modifier,
            markValue = picked.mark,
            contentDesc = picked.desc,
        )
        is AutoChartPick.MatrixHeat -> HeatmapView(
            matrix = picked.matrix,
            labels = picked.rowLabels,  // HeatmapView 用对称 labels
            metric = picked.desc.take(40),
            modifier = modifier,
        )
        is AutoChartPick.Scatter -> ScatterPlot(
            points = picked.points,
            labels = picked.labels,
            groups = null,
            groupNames = null,
            xLabel = picked.xLabel,
            yLabel = picked.yLabel,
            title = "",
            modifier = modifier,
            showEllipses = false,
            showLabels = false,
            contentDesc = picked.desc,
        )
    }
    if (showRawAlways) {
        // 仍附一段折叠的文本, 用户可对比
        ResultMapView(title = autoRawText, data = data, modifier = modifier)
    }
}

/** 决策结果 sealed class — 暴露为 internal 供 AutoChartTest 验证 */
internal sealed class AutoChartPick {
    abstract val desc: String
    data class Line(
        val series: List<List<Double>>,
        val xValues: List<Double>?,
        override val desc: String,
    ) : AutoChartPick()
    data class Bar(
        val items: List<Pair<String, Double>>,
        override val desc: String,
    ) : AutoChartPick()
    data class Histogram(
        val values: List<Double>,
        val mark: Double? = null,
        override val desc: String,
    ) : AutoChartPick()
    data class MatrixHeat(
        val matrix: List<List<Double>>,
        val rowLabels: List<String>,
        val colLabels: List<String>,
        override val desc: String,
    ) : AutoChartPick()
    data class Scatter(
        val points: List<List<Double>>,
        val labels: List<String>?,
        val xLabel: String,
        val yLabel: String,
        override val desc: String,
    ) : AutoChartPick()
}

/** 真正做选择的函数 — 纯逻辑, 易测试 */
internal fun pickAutoChart(data: Map<String, Any?>): AutoChartPick? {
    // 1) 距离/相关/相似度矩阵 (List<List<Double>> n×n)
    val matrixKey = data.keys.firstOrNull { it in MATRIX_KEYS }
    if (matrixKey != null) {
        val m = (data[matrixKey] as? List<*>)?.mapNotNull { row -> (row as? List<*>)?.mapNotNull { it as? Double } }
        if (m != null && m.size >= 2 && m.all { it.size == m.size }) {
            val rl = (data["row_labels"] as? List<String>) ?: (1..m.size).map { "R$it" }
            val cl = (data["col_labels"] as? List<String>) ?: rl
            return AutoChartPick.MatrixHeat(m, rl, cl,
                desc = "Heatmap: $matrixKey, ${m.size}×${m.size}")
        }
    }
    // 2) 散点 (n×2 坐标)
    val scatterKey = data.keys.firstOrNull { it in SCATTER_KEYS }
    if (scatterKey != null) {
        val pts = (data[scatterKey] as? List<*>)?.mapNotNull { row -> (row as? List<*>)?.mapNotNull { it as? Double } }
        if (pts != null && pts.size >= 3 && pts.all { it.size >= 2 }) {
            val xy = pts.map { listOf(it[0], it[1]) }
            val labels = (data["labels"] as? List<String>) ?: (data["row_labels"] as? List<String>)
            val xl = (data["x_label"] as? String) ?: "X"
            val yl = (data["y_label"] as? String) ?: "Y"
            return AutoChartPick.Scatter(xy, labels, xl, yl,
                desc = "Scatter: $scatterKey, ${xy.size} points")
        }
    }
    // 3) 排名 / 贡献度 (Map<String, Double>)
    val rankKey = data.keys.firstOrNull { it in RANK_KEYS }
    if (rankKey != null) {
        val m = data[rankKey] as? Map<*, *>
        if (m != null && m.isNotEmpty()) {
            val items = m.entries
                .mapNotNull { (k, v) -> if (k is String && v is Number) k to v.toDouble() else null }
                .sortedByDescending { kotlin.math.abs(it.second) }
            if (items.isNotEmpty()) {
                return AutoChartPick.Bar(items, "Bar: $rankKey, top ${items.size}")
            }
        }
    }
    // 4) 折线 (List<Double>) — 优先 multi-series (Map<String, List<Double>>)
    val multiLineKey = data.keys.firstOrNull { it in MULTI_LINE_KEYS }
    if (multiLineKey != null) {
        val m = data[multiLineKey] as? Map<*, *>
        if (m != null && m.isNotEmpty()) {
            val series = m.entries.mapNotNull { (_, v) -> (v as? List<*>)?.mapNotNull { it as? Double } }
            if (series.isNotEmpty() && series.all { it.size >= 2 }) {
                return AutoChartPick.Line(series, null,
                    "Multi-line: $multiLineKey, ${series.size} series")
            }
        }
    }
    val lineKey = data.keys.firstOrNull { it in LINE_KEYS }
    if (lineKey != null) {
        val ys = (data[lineKey] as? List<*>)?.mapNotNull { it as? Double }
        if (ys != null && ys.size >= 2) {
            return AutoChartPick.Line(listOf(ys), null,
                "Line: $lineKey, ${ys.size} points")
        }
    }
    // 5) 直方图 (List<Double> with perm/null)
    val histKey = data.keys.firstOrNull { it in HIST_KEYS }
    if (histKey != null) {
        val ys = (data[histKey] as? List<*>)?.mapNotNull { it as? Double }
        if (ys != null && ys.size >= 5) {
            val mark = (data["statistic"] as? Number)?.toDouble() ?:
                       (data["observed"] as? Number)?.toDouble() ?:
                       (data["p_value"] as? Number)?.toDouble()
            return AutoChartPick.Histogram(ys, mark,
                "Histogram: $histKey, ${ys.size} samples, mark=${mark ?: "—"}")
        }
    }
    return null
}

private val MATRIX_KEYS = setOf("distance_matrix", "correlation", "similarity", "dissimilarity", "dm", "matrix")
private val SCATTER_KEYS = setOf("coords", "embedding", "samples", "points", "ordination")
private val RANK_KEYS = setOf("contributions", "loadings", "ranking", "p_values", "pvalues", "importance", "scores", "weights")
private val MULTI_LINE_KEYS = setOf("series", "curves", "groups", "diversity_by_sample")
private val LINE_KEYS = setOf("values", "curve", "trend", "trajectory", "samples_remaining", "times", "ages")
private val HIST_KEYS = setOf("hist", "bins", "distribution", "null_distribution", "permuted")
