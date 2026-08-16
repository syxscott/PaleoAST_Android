package com.paleoast.android.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Biotech
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SsidChart
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.paleoast.android.R
import com.paleoast.android.ui.CoreStatus
import com.paleoast.android.ui.components.PaleoCard
import com.paleoast.android.ui.theme.Amber500
import com.paleoast.android.ui.theme.Amber700
import com.paleoast.android.ui.theme.InfoBlue
import com.paleoast.android.ui.theme.Neutral400
import com.paleoast.android.ui.theme.Neutral500
import com.paleoast.android.ui.theme.Neutral900
import com.paleoast.android.ui.theme.SuccessGreen
import com.paleoast.android.ui.theme.Teal500
import com.paleoast.android.ui.theme.Teal700
import com.paleoast.android.ui.theme.Teal900
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    onOpenModule: (String) -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val scope = rememberCoroutineScope()
    // v0.9.0+ (Phase 1): 弃 Python kernel, 不再 ping / kernelInfo
    // HeroCard 现在显示静态 Kotlin 核心状态 (无异步等待, 启动 0 延迟)
    val coreStatus = remember { CoreStatus() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = contentPadding.calculateTopPadding() + 16.dp,
            bottom = contentPadding.calculateBottomPadding() + 32.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { HeroCard(coreStatus = coreStatus) }
        item { WorkflowGuideCard(onOpenData = { onOpenModule("data") }) }
        item {
            SectionHeader(title = stringResource(R.string.home_modules))
        }
        item {
            // v0.8.0+: 不再用 LazyVerticalGrid 嵌 LazyColumn (Compose 警告 + 性能陷阱)
            // 9 个模块用普通 Column+Row 流式布局即可, 无需 lazy 渲染
            // 至少 2 列, 屏幕宽每 ≥240dp 塞一列 (实际 2-3 列/行, 平板 4-5 列)
            val modules = Module.entries.toList()
            val containerDp = (LocalConfiguration.current.screenWidthDp - 40) // 减去 20dp 两侧 padding
            val cols = (containerDp / 240).coerceAtLeast(2)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                modules.chunked(cols).forEach { row ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        row.forEach { m ->
                            ModuleTile(
                                module = m,
                                onClick = { onOpenModule(m.route) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        // 不足一行的格子补 Spacer 撑开 (避免最后一行宽度不一致)
                        repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

/**
 * v0.9.0+ (Phase 1): 参见 com.paleoast.android.ui.CoreStatus
 */
@Composable
private fun HeroCard(coreStatus: CoreStatus) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 160.dp, max = 240.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(Teal700, Teal900, Neutral900),
                )
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    Text(
                        stringResource(R.string.app_name),
                        color = Amber500,
                        style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        stringResource(R.string.app_tagline),
                        color = Amber500,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                    )
                    Text(
                        stringResource(R.string.home_subtitle),
                        color = Neutral400,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                // v0.9.0+: 始终显示"就绪" (无 Python 启动等待), 反映当前 Kotlin 核心即时可用
                Surface(
                    color = SuccessGreen.copy(alpha = 0.18f),
                    shape = CircleShape,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(SuccessGreen),
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(
                            // P1.6.3 fix: 硬编码 "核心就绪" → getString
                            stringResource(R.string.home_core_ready),
                            color = SuccessGreen,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AssistChip(
                    onClick = {},
                    label = { Text(coreStatus.runtime, color = Neutral400) },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = Color.White.copy(alpha = 0.06f),
                    ),
                    border = null,
                )
                AssistChip(
                    onClick = {},
                    label = { Text("Commons Math 3.6", color = Neutral400) },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = Color.White.copy(alpha = 0.06f),
                    ),
                    border = null,
                )
                AssistChip(
                    onClick = {},
                    label = { Text(coreStatus.progressLabel, color = Neutral400) },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = Color.White.copy(alpha = 0.06f),
                    ),
                    border = null,
                )
            }
        }
    }
}

/**
 * WorkflowGuideCard — v0.7.4 工业级引导
 *
 * 不再是 "Run PCA Demo" 演示按钮. 而是:
 *  - 引导用户从 Data 模块加载真实数据
 *  - 然后到 Ordination 跑 PCA/PCoA/NMDS
 *  - 强调真实科研工作流 (导入 → 分析 → 导出)
 *
 * 替代 PCADemoScreen (v0.7.3 删除) — 走"真数据"而非"内置示例".
 */
@Composable
private fun WorkflowGuideCard(onOpenData: () -> Unit) {
    PaleoCard(
        onClick = onOpenData,
        contentPadding = PaddingValues(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                color = Teal500.copy(alpha = 0.14f),
                shape = CircleShape,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    Icons.Filled.RocketLaunch,
                    contentDescription = null,
                    tint = Teal500,
                    modifier = Modifier.padding(12.dp),
                )
            }
            Spacer(Modifier.size(14.dp))
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    stringResource(R.string.home_action_start_workflow),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                )
                Text(
                    stringResource(R.string.home_action_start_workflow_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
    )
}

@Composable
private fun ModuleTile(
    module: Module,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // v0.8.0+: mergeDescendants = true — TalkBack 焦点把整张卡片读为 1 段 ("PCA 排序分析")
    // 而非分别读 icon/标题/副标题
    PaleoCard(
        onClick = onClick,
        modifier = modifier.semantics(mergeDescendants = true) {
            // 内容语义自动从子 Text 合并 — 不用手动写 contentDescription
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                color = module.tint.copy(alpha = 0.12f),
                shape = CircleShape,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    module.icon,
                    contentDescription = null,
                    tint = module.tint,
                    modifier = Modifier.padding(8.dp),
                )
            }
            Spacer(Modifier.size(12.dp))
            Column {
                Text(
                    stringResource(module.titleRes),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                )
                Text(
                    stringResource(module.subtitleRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private enum class Module(
    val route: String,
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int,
    val icon: ImageVector,
    val tint: Color,
) {
    Data("data", R.string.nav_data, R.string.home_module_data_desc, Icons.Filled.Storage, Teal500),
    Statistics("statistics", R.string.home_module_statistics, R.string.home_module_statistics_desc, Icons.Filled.Analytics, Teal700),
    Morpho("morpho", R.string.home_module_morpho, R.string.home_module_morpho_desc, Icons.Filled.Biotech, Teal500),
    Phylogeny("phylogeny", R.string.home_module_phylogeny, R.string.home_module_phylogeny_desc, Icons.Filled.SsidChart, InfoBlue),
    Stratigraphy("strat", R.string.home_module_strat, R.string.home_module_strat_desc, Icons.Filled.Layers, Amber700),
    MacroEvo("macro", R.string.home_module_macro, R.string.home_module_macro_desc, Icons.Filled.Timeline, Amber500),
    Diversity("diversity", R.string.home_module_diversity, R.string.home_module_diversity_desc, Icons.Filled.Eco, SuccessGreen),
    // Sessions tile: route = "data" (reuse Data screen, which lists recent projects).
    // Previously the route was "sessions" but there is no screen registered for that
    // route in ContentArea — clicking it would hit the `else` branch and display a
    // giant "sessions" text in displayMedium style. Reusing "data" makes the tile
    // do what its label says ("recent projects") and the user can already see the
    // recent-projects list inside the Data screen.
    Sessions("data", R.string.data_recent, R.string.home_module_sessions_desc, Icons.Filled.Restore, Neutral500),
    Advanced("advanced", R.string.home_module_advanced, R.string.home_module_advanced_desc, Icons.Filled.AutoGraph, Teal700),
}
