package com.paleoast.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paleoast.android.ui.theme.Mono
import com.paleoast.android.ui.theme.PlotPalette

/**
 * 统计摘要小标签 — 数字 + 标签, 圆角小卡片
 */
@Composable
fun StatChip(
    label: String,
    value: String,
    tint: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = tint.copy(alpha = 0.10f),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = tint,
                fontWeight = FontWeight.Medium,
            )
            Text(
                value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = Mono,
                ),
                color = tint,
            )
        }
    }
}

/**
 * 散点图图例 (小圆点 + 文字)
 */
@Composable
fun LegendDots(
    labels: List<String>,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
    ) {
        labels.forEachIndexed { i, name ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(PlotPalette[i % PlotPalette.size])
                )
                Spacer(Modifier.size(6.dp))
                Text(
                    name,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

/**
 * 关键值栅格 — 多列 StatChip
 */
@Composable
fun StatChipRow(
    chips: List<Triple<String, String, Color>>,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
    ) {
        chips.forEach { (label, value, tint) ->
            StatChip(label = label, value = value, tint = tint)
        }
    }
}

/**
 * 一个标准的"分析结果"包装
 * - 顶部: 标题 + 方法标签
 * - 中间: StatChipRow
 * - 下面: 散点图 (用 ScatterPlot)
 * - 底部: 注释
 */
@Composable
fun AnalysisResultWrapper(
    title: String,
    subtitle: String,
    chips: List<Triple<String, String, Color>>,
    footer: String? = null,
    modifier: Modifier = Modifier,
    chart: @Composable () -> Unit,
) {
    PaleoCard(modifier = modifier, contentPadding = PaddingValues(0.dp)) {
        Column {
            // Header
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    )
                    if (subtitle.isNotEmpty()) {
                        Spacer(Modifier.size(2.dp))
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            // Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
            ) {
                chips.forEach { (label, value, tint) ->
                    StatChip(label = label, value = value, tint = tint)
                }
            }
            // Chart area
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    // v0.8.0+: 自适应 — 平板可更大, 小屏不至于压扁
                    .heightIn(min = 280.dp, max = 480.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(12.dp)),
            ) {
                chart()
            }
            if (footer != null) {
                Text(
                    footer,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp),
                )
            }
        }
    }
}
