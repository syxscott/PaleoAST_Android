package com.paleoast.android.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paleoast.android.R
import com.paleoast.android.data.AppRepository
import com.paleoast.android.ui.theme.Mono
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max

/**
 * LazyTable — 科研表格 (虚拟滚动)  v0.5.1
 *
 *  - 表头随垂直滚动保持 sticky (LazyColumn.stickyHeader)
 *  - 行头 + 横向滚动同步
 *  - 数字用等宽字体
 *  - 缺失值用 "-" 灰色
 *  - 列点击排序 (升序/降序/无 — 三态循环)
 *  - 整行长按复制整行 (TSV); 单格点击复制单格
 *  - 表头显示当前列的排序状态 (↑/↓)
 *
 * 适合展示 n × p 数据 (n = 样本, p = 特征)
 */
@Composable
fun LazyTable(
    data: AppRepository.LoadedData,
    modifier: Modifier = Modifier,
    initialMaxVisibleRows: Int = 50,  // v0.8.0+ deprecated, see viewLimitOptions below
    rowHeight: Int = 28,
) {
    val cs = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val headerStyle = MaterialTheme.typography.labelSmall.copy(
        fontWeight = FontWeight.SemiBold,
        color = cs.onPrimaryContainer,
    )
    val cellStyle = MaterialTheme.typography.bodySmall.copy(
        fontFamily = Mono,
        fontSize = 11.sp,
        color = cs.onSurface,
    )
    val labelStyle = MaterialTheme.typography.bodySmall.copy(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        color = cs.onSurface,
    )

    val rowState = rememberLazyListState()
    val colState = rememberScrollState()
    val moreRowsTextFmt = stringResource(R.string.data_action_more_rows)
    val rowLabelFmt = stringResource(R.string.format_row_index)
    val rowCountFmt = stringResource(R.string.table_row_count_format)
    val copiedOneRow = stringResource(R.string.table_copied_one_row)
    val colCopiedFmt = stringResource(R.string.table_col_copied_format)
    val copiedOneCell = stringResource(R.string.table_copied_one_cell)
    val sortAscLabel = stringResource(R.string.table_sort_asc)
    val sortDescLabel = stringResource(R.string.table_sort_desc)

    val colWidth = 96.dp
    val labelColWidth = 130.dp
    val rowHeightDp = rowHeight.dp

    // === v0.7.0+: 长按视觉/触觉反馈 ===
    // flashedRow / flashedColIdx 临时高亮用, 200ms 后自动清空
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var flashedRow by remember { mutableStateOf<Int?>(null) }
    var flashedCol by remember { mutableStateOf<Int?>(null) }
    fun flashRow(r: Int) {
        flashedRow = r
        scope.launch {
            delay(220L)
            if (flashedRow == r) flashedRow = null
        }
    }
    fun flashCol(c: Int) {
        flashedCol = c
        scope.launch {
            delay(220L)
            if (flashedCol == c) flashedCol = null
        }
    }
    /** 触发长按反馈: haptic + flash + 触发剪贴板 + Toast */
    fun triggerLongPress(action: () -> Unit) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        action()
    }

    // === 排序状态 ===
    var sortCol by remember { mutableStateOf<Int?>(null) }
    var sortAsc by remember(sortCol) { mutableStateOf(true) }

    // === 排序后的行索引 ===
    val sortedRowIdxs = remember(data, sortCol, sortAsc) {
        if (sortCol == null) {
            (0 until data.nRows).toList()
        } else {
            val col = sortCol!!
            val idxs = (0 until data.nRows).toList()
            val sorted = idxs.sortedBy { data.data.getOrNull(it)?.getOrNull(col) ?: Double.NEGATIVE_INFINITY }
            if (sortAsc) sorted else sorted.reversed()
        }
    }
    // v0.8.0+: 用户可切换显示行数 (50 / 200 / 全部),不再硬截 50 行
    val viewLimitOptions = listOf(50, 200, Int.MAX_VALUE)
    var viewLimitIdx by remember { mutableStateOf(0) }  // 默认 50
    val currentLimit = viewLimitOptions[viewLimitIdx]
    val effectiveLimit = if (currentLimit == Int.MAX_VALUE) sortedRowIdxs.size else currentLimit
    val visibleRows = remember(sortedRowIdxs, effectiveLimit) {
        sortedRowIdxs.take(effectiveLimit)
    }
    val totalRows = data.nRows
    val totalCols = data.nCols

    Column(modifier = modifier) {
        // 行数 / 列数提示 + 全表复制
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Text(
                text = rowCountFmt.format(totalRows, totalCols),
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            val allRowsText = remember(data) {
                buildString {
                    data.colLabels.forEach { h -> append("$h\t") }
                    append("\n")
                    data.data.forEachIndexed { i, row ->
                        append("${data.rowLabels.getOrNull(i) ?: "#${i + 1}"}\t")
                        append(row.joinToString("\t") { v -> if (v.isNaN()) "-" else formatCell(v) })
                        append("\n")
                    }
                }
            }
            val allCopiedHint = stringResource(R.string.table_copied)
            FilledTonalButton(
                onClick = {
                    copyToClipboard(ctx, allRowsText, allCopiedHint.format(totalRows, totalCols))
                },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Icon(
                    androidx.compose.material.icons.Icons.Filled.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.size(4.dp))
                Text(stringResource(R.string.action_copy_all), style = MaterialTheme.typography.labelSmall)
            }
            // v0.8.0+: 显示行数切换按钮 (50 / 200 / all)
            Spacer(Modifier.size(6.dp))
            val viewLimitLabel50 = stringResource(R.string.table_view_50)
            val viewLimitLabel200 = stringResource(R.string.table_view_200)
            val viewLimitLabelAll = stringResource(R.string.table_view_all)
            val viewLimitLabels = listOf(viewLimitLabel50, viewLimitLabel200, viewLimitLabelAll)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                viewLimitLabels.forEachIndexed { i, label ->
                    val selected = i == viewLimitIdx
                    androidx.compose.material3.FilterChip(
                        selected = selected,
                        onClick = { viewLimitIdx = i },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }
        }

        // v0.8.0+: 自适应高度 — 平板更大, 小屏不至于压扁
        LazyColumn(
            state = rowState,
            modifier = Modifier.heightIn(min = 320.dp, max = 560.dp),
        ) {
            // === Sticky 表头 ===
            stickyHeader {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(cs.primaryContainer)
                        .horizontalScroll(colState)
                ) {
                    // 行表头空白
                    Box(
                        modifier = Modifier
                            .width(labelColWidth)
                            .height(rowHeightDp)
                            .background(cs.primaryContainer)
                            .border(0.5.dp, cs.outlineVariant)
                    )
                    // 列头 — 点击排序
                    data.colLabels.forEachIndexed { colIdx, colLabel ->
                        val isSorted = sortCol == colIdx
                        val arrow = when {
                            !isSorted -> ""
                            sortAsc -> " $sortAscLabel"
                            else -> " $sortDescLabel"
                        }
                        Box(
                            modifier = Modifier
                                .width(colWidth)
                                .height(rowHeightDp)
                                .background(
                                    when {
                                        flashedCol == colIdx -> cs.tertiary.copy(alpha = 0.30f)
                                        isSorted -> cs.primary.copy(alpha = 0.10f)
                                        else -> cs.primaryContainer
                                    }
                                )
                                .border(0.5.dp, cs.outlineVariant)
                                .combinedClickable(
                                    onClick = {
                                        if (sortCol == colIdx) sortAsc = !sortAsc
                                        else { sortCol = colIdx; sortAsc = true }
                                    },
                                    onLongClick = {
                                        // v0.7.0+: 长按列头复制整列 + 视觉/触觉反馈
                                        triggerLongPress {
                                            flashCol(colIdx)
                                            val colVals = (0 until totalRows).joinToString("\n") { r ->
                                                val v = data.data.getOrNull(r)?.getOrNull(colIdx)
                                                if (v == null || v.isNaN()) "-" else formatCell(v)
                                            }
                                            copyToClipboard(ctx, colVals, colCopiedFmt.format(colLabel, totalRows))
                                        }
                                    },
                                )
                                .padding(horizontal = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = colLabel + arrow,
                                style = headerStyle,
                                maxLines = 1,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
            // === 数据行 ===
            items(visibleRows) { rowIdx ->
                val baseColor = if (rowIdx % 2 == 0) cs.surface
                                else cs.surfaceVariant.copy(alpha = 0.4f)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (flashedRow == rowIdx) cs.tertiary.copy(alpha = 0.30f) else baseColor
                        )
                        .horizontalScroll(colState)
                        .combinedClickable(
                            onClick = { /* 单击行 = 复制整行 */ },
                            onLongClick = {
                                // v0.7.0+: 长按整行复制 + 视觉/触觉反馈
                                triggerLongPress {
                                    flashRow(rowIdx)
                                    val row = (0 until totalCols).joinToString("\t") { c ->
                                        val v = data.data.getOrNull(rowIdx)?.getOrNull(c)
                                        if (v == null || v.isNaN()) "-" else formatCell(v)
                                    }
                                    copyToClipboard(ctx, row, copiedOneRow)
                                }
                            },
                        ),
                ) {
                    // 行标签
                    Box(
                        modifier = Modifier
                            .width(labelColWidth)
                            .height(rowHeightDp)
                            .border(0.5.dp, cs.outlineVariant)
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            text = data.rowLabels.getOrNull(rowIdx) ?: rowLabelFmt.format(rowIdx + 1),
                            style = labelStyle,
                            maxLines = 1,
                        )
                    }
                    // 数值 — 点击复制单格
                    data.colLabels.indices.forEach { colIdx ->
                        val v = data.data.getOrNull(rowIdx)?.getOrNull(colIdx)
                        val isNaN = v == null || v.isNaN()
                        Box(
                            modifier = Modifier
                                .width(colWidth)
                                .height(rowHeightDp)
                                .border(0.5.dp, cs.outlineVariant)
                                .padding(horizontal = 4.dp)
                                .combinedClickable(
                                    onClick = {
                                        if (!isNaN) {
                                            val txt = formatCell(v!!)
                                            copyToClipboard(ctx, txt, copiedOneCell)
                                        }
                                    },
                                    onLongClick = {},
                                ),
                            contentAlignment = Alignment.CenterEnd,
                        ) {
                            Text(
                                text = if (isNaN) "-" else formatCell(v!!),
                                style = cellStyle,
                                maxLines = 1,
                                color = if (isNaN) cs.onSurfaceVariant else cs.onSurface,
                            )
                        }
                    }
                }
            }
            // === 还有 N 行 提示 ===
            // v0.8.0+: "还有 N 行" 提示只在用户没选 "all" 时显示
            if (totalRows > effectiveLimit) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(rowHeightDp)
                            .background(cs.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            moreRowsTextFmt.format(totalRows - effectiveLimit, totalRows),
                            style = labelStyle,
                            color = cs.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        // 提示条
        Surface(color = cs.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
            Text(
                stringResource(R.string.table_hint),
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

private fun copyToClipboard(ctx: Context, text: String, hint: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText("PaleoAST", text))
    // 用 Toast 简单提示
    android.widget.Toast.makeText(ctx, hint, android.widget.Toast.LENGTH_SHORT).show()
}

private fun formatCell(v: Double): String {
    val av = kotlin.math.abs(v)
    return when {
        av == 0.0 -> "0"
        av < 0.01 -> "%.3e".format(v)
        av < 1.0 -> "%.3f".format(v)
        av < 100 -> "%.2f".format(v)
        av < 10000 -> "%.1f".format(v)
        else -> "%.0f".format(v)
    }
}
