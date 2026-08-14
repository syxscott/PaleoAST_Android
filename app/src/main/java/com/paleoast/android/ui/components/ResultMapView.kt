package com.paleoast.android.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.paleoast.android.R

/**
 * ResultMapView — 把 Python API 返回的 Map<String, Any?> 渲染成键值对列表  v0.6.0
 *
 * 设计:
 *  - 按 key 字母序排序
 *  - 标量用合适格式 (Double → 4 位小数, Bool → "1/0")
 *  - List / Map 截断到 6 项以内; 长 list 折叠, 有"展开 / 收起"切换
 *  - 数字 / 字符串 / 列表 / 字典 / 嵌套 Map 全部支持
 *
 * 用于 AdvancedAnalysisScreen 的 24 个 Tab 的结果展示.
 */
@Composable
fun ResultMapView(
    title: String,
    data: Map<String, Any?>?,
    modifier: Modifier = Modifier,
    collapsedListLimit: Int = 6,
    showTruncatedHint: Boolean = true,
) {
    if (data == null) {
        val noDataLabel = stringResource(R.string.status_no_data)
        PaleoCard(modifier = modifier.fillMaxWidth()) {
            Text(
                text = noDataLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
        return
    }
    var expanded by remember { mutableStateOf(false) }
    val expandLabel = stringResource(R.string.result_expand)
    val collapseLabel = stringResource(R.string.result_collapse)
    val truncatedFmt = stringResource(R.string.result_truncated_format)

    PaleoCard(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            )
            Spacer(Modifier.height(10.dp))
            data.entries.sortedBy { it.key }.forEach { (k, v) ->
                ResultRow(
                    key = k,
                    value = v,
                    expanded = expanded,
                    collapsedListLimit = collapsedListLimit,
                    onToggleExpand = { expanded = !expanded },
                    expandLabel = expandLabel,
                    collapseLabel = collapseLabel,
                    truncatedFmt = truncatedFmt,
                    showTruncatedHint = showTruncatedHint,
                )
            }
        }
    }
}

/**
 * 单行 key-value — 长 list 时支持"展开 / 收起"
 */
@Composable
private fun ResultRow(
    key: String,
    value: Any?,
    expanded: Boolean,
    collapsedListLimit: Int,
    onToggleExpand: () -> Unit,
    expandLabel: String,
    collapseLabel: String,
    truncatedFmt: String,
    showTruncatedHint: Boolean,
) {
    val (displayValue, isTruncated, hiddenCount) = when (value) {
        is List<*> -> {
            val n = value.size
            if (n <= collapsedListLimit) Triple(formatValue(value), false, 0)
            else {
                if (expanded) Triple(formatValue(value), false, 0)
                else {
                    val shown = value.take(collapsedListLimit)
                    Triple(formatValue(shown), true, n - collapsedListLimit)
                }
            }
        }
        else -> Triple(formatValue(value), false, 0)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                key,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.size(8.dp))
            Text(
                displayValue,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            )
        }
        if (isTruncated && showTruncatedHint) {
            TextButton(
                onClick = onToggleExpand,
                modifier = Modifier.padding(top = 0.dp, bottom = 0.dp),
            ) {
                Icon(
                    Icons.Filled.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.size(4.dp))
                Text(
                    truncatedFmt.format(hiddenCount, expandLabel),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        } else if (value is List<*> && value.size > collapsedListLimit) {
            // 已展开 — 提供"收起"按钮
            TextButton(
                onClick = onToggleExpand,
                modifier = Modifier.padding(top = 0.dp, bottom = 0.dp),
            ) {
                Icon(
                    Icons.Filled.ExpandLess,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.size(4.dp))
                Text(collapseLabel, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

/** 智能格式化任意标量 / 列表 / 字典为短字符串 */
fun formatValue(v: Any?): String {
    if (v == null) return "—"
    return when (v) {
        is Double -> "%.4f".format(v)
        is Float -> "%.4f".format(v)
        is Int -> v.toString()
        is Long -> v.toString()
        // Boolean → 数字语义 (1/0) 保持 ResultMapView 内部无 i18n 依赖
        is Boolean -> if (v) "1" else "0"
        is String -> v
        is List<*> -> {
            val n = v.size
            if (n <= 6) v.joinToString(", ") { formatValue(it) }
            else "[${v.take(3).joinToString(", ") { formatValue(it) }}, … (共 $n 项)]"
        }
        is Map<*, *> -> {
            val n = v.size
            if (n == 0) "{}" else "{${v.entries.take(3).joinToString(", ") { "${it.key}: ${formatValue(it.value)}" }}${if (n > 3) ", …" else ""}}"
        }
        else -> v.toString()
    }
}

/** 智能格式化 (Context-based, 支持 i18n) — 在 Composable scope 外也能用 */
fun formatValueI18n(v: Any?, ctx: android.content.Context): String {
    val dash = ctx.getString(R.string.value_dash)
    val yesLabel = ctx.getString(R.string.value_yes)
    val noLabel = ctx.getString(R.string.value_no)
    val noneLabel = ctx.getString(R.string.value_none)
    if (v == null) return dash
    return when (v) {
        is Double -> "%.4f".format(v)
        is Float -> "%.4f".format(v)
        is Int -> v.toString()
        is Long -> v.toString()
        is Boolean -> if (v) yesLabel else noLabel
        is String -> v
        is List<*> -> {
            val n = v.size
            if (n <= 6) v.joinToString(", ") { formatValueI18n(it, ctx) }
            else "[${v.take(3).joinToString(", ") { formatValueI18n(it, ctx) }}, … ($n)]"
        }
        is Map<*, *> -> {
            val n = v.size
            if (n == 0) "{}" else "{${v.entries.take(3).joinToString(", ") { "${it.key}: ${formatValueI18n(it.value, ctx)}" }}${if (n > 3) ", …" else ""}}"
        }
        else -> v.toString()
    }
}
