package com.paleoast.android.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SsidChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.paleoast.android.R
import com.paleoast.android.bridge.ErrorMessages
import com.paleoast.android.data.AnalysisRepository
import com.paleoast.android.data.AnalysisResult
import com.paleoast.android.data.AppRepository
import com.paleoast.android.ui.components.AnalysisTab
import com.paleoast.android.ui.components.Chip2
import com.paleoast.android.ui.components.EmptyState
import com.paleoast.android.ui.components.ErrorCard
import com.paleoast.android.ui.components.LoadingState
import com.paleoast.android.ui.components.NewickCladogram
import com.paleoast.android.ui.components.PaleoCard
import com.paleoast.android.ui.components.ParamRow
import com.paleoast.android.ui.components.PhylogenyDisplayMode
import com.paleoast.android.ui.components.PhyloPicLeafStrip
import com.paleoast.android.ui.components.ScreenHeader
import com.paleoast.android.ui.theme.InfoBlue
import com.paleoast.android.ui.theme.Teal500
import com.paleoast.android.ui.theme.Teal700
import kotlinx.coroutines.launch

/**
 * PhylogenyScreen — 系统发育 (v0.8.0 真实用户数据 + 7 个 Tab)
 *
 * 7 个 Tab:
 *  - UPGMA:    距离矩阵 → UPGMA 树
 *  - NJ:       距离矩阵 → Neighbor-Joining 树
 *  - Newick:   Newick 文本 → 树形渲染
 *  - Parsimony:Newick 树 + 离散序列 → Fitch 简约性
 *  - Consensus:多棵 Newick 树 → 一致树
 *  - PIC:      Newick 树 + 连续性状 → Felsenstein 1985 独立对照
 *  - Blomberg: Newick 树 + 连续性状 → Blomberg K 谱系信号
 *
 * 输入方式:
 *  - 若加载了数据: 自动用前 N 列作为对称距离矩阵, 行标签作 taxon names
 *  - 用户也可手输距离矩阵或 Newick 文本
 */
@Composable
fun PhylogenyScreen(contentPadding: PaddingValues = PaddingValues(0.dp)) {
    var tab by remember { mutableStateOf(0) }
    val tabs = listOf(
        stringResource(R.string.phylo_tab_upgma),
        stringResource(R.string.phylo_tab_nj),
        stringResource(R.string.phylo_tab_newick),
        stringResource(R.string.phylo_tab_parsimony),
        stringResource(R.string.phylo_tab_consensus),
        stringResource(R.string.phylo_tab_pic),
        stringResource(R.string.phylo_tab_blomberg),
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding),
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            ScreenHeader(
                icon = Icons.Filled.AccountTree,
                iconTint = Teal700,
                title = stringResource(R.string.phylo_title),
                subtitle = stringResource(R.string.phylo_subtitle),
            )
            Spacer(Modifier.height(8.dp))
            ScrollableTabRow(selectedTabIndex = tab, edgePadding = 12.dp) {
                tabs.forEachIndexed { i, label ->
                    Tab(
                        selected = tab == i,
                        onClick = { tab = i },
                        text = { Text(label, fontWeight = FontWeight.SemiBold) },
                    )
                }
            }
        }
        Box(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
            when (tab) {
                0 -> UpgmaTab()
                1 -> NjTab()
                2 -> NewickParseTab()
                3 -> ParsimonyTab()
                4 -> ConsensusTab()
                5 -> PicTab()
                6 -> BlombergKTab()
            }
        }
    }
}

@Composable
private fun UpgmaTab() {

    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val nRows = data?.nRows ?: 0
    var distText by remember { mutableStateOf("") }
    // v0.8.0+: 记录 distText 是否被用户主动编辑过. 一旦编辑就锁定,
    // 避免切换数据集时旧 autoDist 把用户输入覆盖回去.
    var userEdited by remember { mutableStateOf(false) }
    val repo = remember { AnalysisRepository() }

    // 自动从用户数据生成默认距离矩阵文本 (仅在用户没编辑过时生效)
    // v0.8.0+: nr = min(nRows, nCols) — 之前用 nRows, 当 p < n 时会静默截断丢失
    val autoDist = remember(data) {
        val d = data
        if (d != null && d.nRows >= 2) {
            val nr = minOf(d.nRows, d.nCols)
            val labels = d.rowLabels.take(nr).ifEmpty { (0 until nr).map { "T${it + 1}" } }
            // 格式: 第一行 = "Label \t col0 \t col1 ..." 作 header, 后面行 = "Label \t v0 \t v1 ..."
            val headerLine = listOf("Label") + (0 until nr).map { "v$it" }
            val rows = (0 until nr).map { i ->
                val label = labels.getOrNull(i) ?: "T${i + 1}"
                val vals = d.data[i].take(nr).joinToString(",") { "%.3f".format(it) }
                "$label,$vals"
            }
            (listOf(headerLine.joinToString(",")) + rows).joinToString("\n")
        } else ""
    }
    LaunchedEffect(autoDist) {
        // 当 autoDist 变化 (用户切数据集) 时, 仅在 distText 为空且用户没主动编辑过时刷新
        if (!userEdited && distText != autoDist) {
            distText = autoDist
        }
    }

    var treeResult by remember { mutableStateOf<TreeResult?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    // v0.8.0+: rememberSaveable 跨配置变更保留滚动位置
    val scroll = rememberSaveable(saver = ScrollState.Saver) { ScrollState(0) }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(scroll)) {
        PaleoCard {
            Text(stringResource(R.string.phylo_upgma_title), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.phylo_upgma_user_hint, nRows),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = distText,
                onValueChange = { distText = it; userEdited = true },
                label = { Text(stringResource(R.string.phylo_dist_matrix_label)) },
                placeholder = { Text(stringResource(R.string.phylo_dist_matrix_hint)) },
                modifier = Modifier.fillMaxWidth(),
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                minLines = 4,
                maxLines = 10,
            )
            Spacer(Modifier.height(12.dp))
            val errorDistFmt = ctx.getString(R.string.error_dist_matrix_format)
            val errorMin2Taxa = stringResource(R.string.error_min_2_taxa)
            val errorNjMin3 = stringResource(R.string.error_nj_min_taxa)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        scope.launch {
                            loading = true
                            error = null
                            val dm = parseDistanceMatrix(distText)
                            val d = data
                            val labels = d?.rowLabels?.take(dm?.size ?: 0)
                                ?: List(dm?.size ?: 0) { "T${it + 1}" }
                            if (dm == null) {
                                error = errorDistFmt
                            } else if (dm.size < 2) {
                                error = errorMin2Taxa
                            } else {
                                val r = repo.phyloDistanceUpgma(dm, labels)
                                when (r) {
                                    is AnalysisResult.Success -> {
                                        val newick = (r.data["newick"] as? String) ?: ""
                                        treeResult = TreeResult(newick, labels)
                                    }
                                    is AnalysisResult.Failure -> error = ErrorMessages.format(ctx, r)
                                }
                            }
                            loading = false
                        }
                    },
                    enabled = !loading,
                    colors = ButtonDefaults.buttonColors(containerColor = Teal700),
                ) {
                    if (loading) CircularProgressIndicator(strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.height(18.dp))
                    else Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.height(18.dp))
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.phylo_run_upgma))
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        error?.let { ErrorCard(message = it, onRetry = { error = null }); Spacer(Modifier.height(8.dp)) }
        if (treeResult != null) {
            // P1.6.3 fix: 用本地 val, 集中管理 nullable state
            val res = treeResult!!
            TreeVisualization(newick = res.newick, labels = res.labels)
        } else if (!loading) {
            Box(modifier = Modifier.fillMaxWidth().padding(40.dp)) {
                EmptyState(
                    icon = Icons.Filled.AccountTree,
                    title = stringResource(R.string.phylo_wait_title),
                    description = stringResource(R.string.phylo_wait_desc),
                )
            }
        }
    }
}

@Composable
private fun NjTab() {

    val ctx = LocalContext.current
    val data by AppRepository.data.collectAsState()
    val nRows = data?.nRows ?: 0
    var distText by remember { mutableStateOf("") }
    // v0.8.0+: 用户编辑锁定 — 见 UpgmaTab
    var userEdited by remember { mutableStateOf(false) }
    val repo = remember { AnalysisRepository() }

    // v0.8.0+: 同 UpgmaTab — nr = min(nRows, nCols), 加 row label + header
    val autoDist = remember(data) {
        val d = data
        if (d != null && d.nRows >= 2) {
            val nr = minOf(d.nRows, d.nCols)
            val labels = d.rowLabels.take(nr).ifEmpty { (0 until nr).map { "T${it + 1}" } }
            val headerLine = listOf("Label") + (0 until nr).map { "v$it" }
            val rows = (0 until nr).map { i ->
                val label = labels.getOrNull(i) ?: "T${i + 1}"
                val vals = d.data[i].take(nr).joinToString(",") { "%.3f".format(it) }
                "$label,$vals"
            }
            (listOf(headerLine.joinToString(",")) + rows).joinToString("\n")
        } else ""
    }
    LaunchedEffect(autoDist) {
        if (!userEdited && distText != autoDist) {
            distText = autoDist
        }
    }

    var treeResult by remember { mutableStateOf<TreeResult?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    // v0.8.0+: rememberSaveable 跨配置变更保留滚动位置
    val scroll = rememberSaveable(saver = ScrollState.Saver) { ScrollState(0) }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(scroll)) {
        PaleoCard {
            Text(stringResource(R.string.phylo_nj_title), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.phylo_nj_user_hint, nRows),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = distText,
                onValueChange = { distText = it; userEdited = true },
                label = { Text(stringResource(R.string.phylo_dist_matrix_label)) },
                placeholder = { Text(stringResource(R.string.phylo_dist_matrix_hint)) },
                modifier = Modifier.fillMaxWidth(),
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                minLines = 4,
                maxLines = 10,
            )
            Spacer(Modifier.height(12.dp))
            val errorDistFmt2 = ctx.getString(R.string.error_dist_matrix_format)
            val errorNjMin3Local = stringResource(R.string.error_nj_min_taxa)
            Button(
                onClick = {
                    scope.launch {
                        loading = true
                        error = null
                        val dm = parseDistanceMatrix(distText)
                        val labels = data?.rowLabels?.take(dm?.size ?: 0)
                            ?: List(dm?.size ?: 0) { "T${it + 1}" }
                        if (dm == null) {
                            error = errorDistFmt2
                        } else if (dm.size < 3) {
                            error = errorNjMin3Local
                        } else {
                            val r = repo.phyloNj(dm, labels)
                            when (r) {
                                is AnalysisResult.Success -> {
                                    val newick = (r.data["newick"] as? String) ?: ""
                                    treeResult = TreeResult(newick, labels)
                                }
                                is AnalysisResult.Failure -> error = ErrorMessages.format(ctx, r)
                            }
                        }
                        loading = false
                    }
                },
                enabled = !loading,
                colors = ButtonDefaults.buttonColors(containerColor = Teal700),
            ) {
                if (loading) CircularProgressIndicator(strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.height(18.dp))
                else Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.height(18.dp))
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.phylo_run_nj))
            }
        }
        Spacer(Modifier.height(12.dp))
        error?.let { ErrorCard(message = it, onRetry = { error = null }); Spacer(Modifier.height(8.dp)) }
        if (treeResult != null) {
            // P1.6.3 fix: 用本地 val, 集中管理 nullable state
            val res = treeResult!!
            TreeVisualization(newick = res.newick, labels = res.labels)
        } else if (!loading) {
            Box(modifier = Modifier.fillMaxWidth().padding(40.dp)) {
                EmptyState(
                    icon = Icons.Filled.AccountTree,
                    title = stringResource(R.string.phylo_wait_title),
                    description = stringResource(R.string.phylo_wait_desc),
                )
            }
        }
    }
}

@Composable
private fun NewickParseTab() {
    val ctx = LocalContext.current
    val defaultNewick = stringResource(R.string.phylo_newick_default)
    var newickText by remember { mutableStateOf(defaultNewick) }
    var treeResult by remember { mutableStateOf<TreeResult?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val repo = remember { AnalysisRepository() }
    // v0.8.0+: rememberSaveable 跨配置变更保留滚动位置
    val scroll = rememberSaveable(saver = ScrollState.Saver) { ScrollState(0) }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(scroll)) {
        PaleoCard {
            Text(stringResource(R.string.phylo_newick_title), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = newickText,
                onValueChange = { newickText = it },
                label = { Text(stringResource(R.string.phylo_newick_input_label)) },
                placeholder = { Text(stringResource(R.string.phylo_newick_hint)) },
                modifier = Modifier.fillMaxWidth(),
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                minLines = 3,
                maxLines = 8,
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    scope.launch {
                        error = null
                        val r = repo.newickParse(newickText)
                        when (r) {
                            is com.paleoast.android.data.AnalysisResult.Success -> {
                                val data = r.data
                                val nLeaves = (data["n_leaves"] as? Number)?.toInt() ?: 0
                                val leaves = (data["leaves"] as? List<String>) ?: emptyList()
                                val tree = data["tree"]
                                // 构造 simplified Newick for display
                                val displayNewick = if (tree is Map<*, *>) {
                                    newickText.trim().trimEnd(';', ' ', '\n', '\t') + ";"
                                } else newickText
                                treeResult = TreeResult(displayNewick, leaves)
                            }
                            is com.paleoast.android.data.AnalysisResult.Failure -> error = ErrorMessages.format(ctx, r)
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Teal700),
            ) {
                Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.height(18.dp))
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.phylo_run_parse))
            }
        }
        Spacer(Modifier.height(12.dp))
        error?.let { ErrorCard(message = it, onRetry = { error = null }); Spacer(Modifier.height(8.dp)) }
        treeResult?.let { res ->
            TreeVisualization(newick = res.newick, labels = res.labels)
        }
    }
}

@Composable
private fun TreeVisualization(newick: String, labels: List<String>) {
    var displayMode by remember { mutableStateOf(PhylogenyDisplayMode.Phylogram) }
    PaleoCard {
        Text(stringResource(R.string.phylo_tree_title), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.phylo_newick_label, newick.take(80) + if (newick.length > 80) "..." else ""),
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.phylo_n_taxa_format, labels.size),
            style = MaterialTheme.typography.bodySmall,
        )
        // v1.6.0+: 显示模式切换 (Cladogram / Phylogram / Ultrametric)
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(
                PhylogenyDisplayMode.Cladogram to stringResource(R.string.phylo_mode_cladogram),
                PhylogenyDisplayMode.Phylogram to stringResource(R.string.phylo_mode_phylogram),
                PhylogenyDisplayMode.Ultrametric to stringResource(R.string.phylo_mode_ultrametric),
            ).forEach { (mode, label) ->
                FilterChip(
                    selected = displayMode == mode,
                    onClick = { displayMode = mode },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        NewickCladogram(
            newick = newick,
            contentDesc = stringResource(R.string.phylo_tree_a11y, labels.size),
            displayMode = displayMode,
            modifier = Modifier.height(360.dp),
        )
        Spacer(Modifier.height(8.dp))
        // v1.6.2+: 树下方显示叶节点剪影条 — 用户长按或点击看 attribution
        PhyloPicLeafStrip(
            leafNames = labels,
            iconSize = 36.dp,
        )
    }
}

private data class TreeResult(val newick: String, val labels: List<String>)

/**
 * 解析 "1,2,3\n4,5,6\n7,8,9" 形式为 List<List<Double>>。
 * 期望 N×N 对称矩阵, 但不强制验证对称性 (由调用方决定)。
 */
private fun parseDistanceMatrix(text: String): List<List<Double>>? {
    if (text.isBlank()) return null
    return try {
        val rows = text.split('\n', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { row ->
                row.split(',', '\t', ' ', '|')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .mapNotNull { it.toDoubleOrNull() }
            }
            .filter { it.isNotEmpty() }
        if (rows.isEmpty()) return null
        val n = rows.size
        if (rows.any { it.size != n }) return null
        // v0.8.0+: 如果第一行第一列非数字 (e.g. "Label"), 视为 label header, 整列跳过
        //   之前用 mapNotNull { toDoubleOrNull() } 会静默丢 label, 现在显式跳过第一列
        val firstRowFirstCol = text.split('\n', ';').firstOrNull()?.trim()
            ?.split(',', '\t', ' ', '|')?.firstOrNull()?.trim()
        val skipFirstCol = firstRowFirstCol != null && firstRowFirstCol.toDoubleOrNull() == null
        if (skipFirstCol) rows.map { it.drop(1) } else rows
    } catch (e: Exception) {
        null
    }
}

/**
 * Parsimony Tab — 用户输入 Newick 树 + 离散特征序列, 计算简约性分数
 * 也支持从数据列推断特征序列
 */
@Composable
private fun ParsimonyTab() {

    val ctx = LocalContext.current
    val newickDefault = stringResource(R.string.phylo_newick_default)
    var newickText by remember { mutableStateOf(newickDefault) }
    var sequencesText by remember { mutableStateOf("A:010,B:010,C:111,D:110") }
    val repo = remember { AnalysisRepository() }
    val data by AppRepository.data.collectAsState()

    AnalysisTab(
        icon = Icons.Filled.AccountTree,
        title = stringResource(R.string.phylo_parsimony_title),
        subtitle = stringResource(R.string.phylo_parsimony_user),
        runLabel = stringResource(R.string.phylo_parsimony_run),
        emptyDescription = stringResource(R.string.phylo_parsimony_empty),
        parameters = {
            androidx.compose.material3.OutlinedTextField(
                value = newickText,
                onValueChange = { newickText = it },
                label = { Text(stringResource(R.string.phylo_newick_input_label)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            )
            androidx.compose.material3.OutlinedTextField(
                value = sequencesText,
                onValueChange = { sequencesText = it },
                label = { Text(stringResource(R.string.phylo_parsimony_sequences_label)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            )
            if (data != null) {
                // P1.6.3 fix: 提取本地 val, 集中管理 nullable data
                val d = data!!
                Text(
                    stringResource(R.string.phylo_parsimony_data_hint, d.nRows),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        onRun = {
            val seqs = mutableMapOf<String, String>()
            sequencesText.split(',', ';', '\n', '\r').forEach { tok ->
                val parts = tok.split(':', '=')
                if (parts.size == 2) {
                    seqs[parts[0].trim()] = parts[1].trim()
                }
            }
            if (seqs.isEmpty()) {
                AnalysisResult.Failure(ctx.getString(R.string.error_parsimony_min_seq), "InputError")
            } else {
                repo.fitchParsimonyRun(newickText, seqs)
            }
        },
    )
}

/**
 * Consensus Tab — 给定多棵 Newick 树, 算严格一致/多数一致
 */
@Composable
private fun ConsensusTab() {

    val ctx = LocalContext.current
    var newicksText by remember {
        mutableStateOf(
            "((A:0.1,B:0.2):0.3,C:0.4);\n" +
                "((A:0.1,B:0.2):0.3,C:0.4);\n" +
                "((A:0.15,B:0.18):0.35,C:0.42);"
        )
    }
    var threshold by remember { mutableStateOf(0.5) }
    val repo = remember { AnalysisRepository() }

    AnalysisTab(
        icon = Icons.Filled.AccountTree,
        title = stringResource(R.string.phylo_consensus_title),
        subtitle = stringResource(R.string.phylo_consensus_user),
        runLabel = stringResource(R.string.phylo_consensus_run),
        emptyDescription = stringResource(R.string.phylo_consensus_empty),
        parameters = {
            androidx.compose.material3.OutlinedTextField(
                value = newicksText,
                onValueChange = { newicksText = it },
                label = { Text(stringResource(R.string.phylo_consensus_newicks_label)) },
                modifier = Modifier.fillMaxWidth(),
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                minLines = 3,
                maxLines = 8,
            )
            ParamRow(stringResource(R.string.phylo_consensus_threshold)) {
                listOf(0.5, 0.66, 0.75).forEach { v ->
                    Chip2("$v", threshold == v) { threshold = v }
                }
            }
        },
        onRun = {
            val newicks = newicksText.split('\n', ';')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .map { if (!it.endsWith(";")) "$it;" else it }
            if (newicks.size < 2) {
                AnalysisResult.Failure(ctx.getString(R.string.error_consensus_min_trees), "InputError")
            } else {
                repo.majorityRuleConsensusRun(newicks, threshold)
            }
        },
    )
}

/**
 * 解析 "name,value\nname,value\n..." 为 Map<String, Double>
 * 也接受 "name:value" / "name=value" 作为分隔符
 */
private fun parseTraitMap(text: String): Map<String, Double> {
    val out = LinkedHashMap<String, Double>()
    text.split('\n', ';').forEach { line ->
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return@forEach
        val parts = trimmed.split(',', ':', '=', '\t').map { it.trim() }
        if (parts.size >= 2) {
            val name = parts[0]
            val v = parts.drop(1).joinToString(".").toDoubleOrNull()
            if (v != null) out[name] = v
        }
    }
    return out
}

/**
 * PicTab — Felsenstein 1985 独立对照
 *
 * 用户输入 Newick 树 + 性状表 (name,value 一行一对), 返回 n-1 个独立对照
 */
@Composable
private fun PicTab() {
    val ctx = LocalContext.current
    val newickDefault = stringResource(R.string.phylo_newick_default)
    var newickText by remember { mutableStateOf(newickDefault) }
    var traitsText by remember {
        mutableStateOf(
            // Default: 5 个叶节点的体长
            "A,2.3\nB,3.1\nC,1.8\nD,4.2\nE,2.9"
        )
    }
    val repo = remember { AnalysisRepository() }

    AnalysisTab(
        icon = Icons.Filled.AccountTree,
        title = stringResource(R.string.phylo_pic_title),
        subtitle = stringResource(R.string.phylo_pic_user),
        runLabel = stringResource(R.string.phylo_pic_run),
        emptyDescription = stringResource(R.string.phylo_pic_empty),
        parameters = {
            androidx.compose.material3.OutlinedTextField(
                value = newickText,
                onValueChange = { newickText = it },
                label = { Text(stringResource(R.string.phylo_newick_input_label)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            )
            Spacer(Modifier.height(8.dp))
            androidx.compose.material3.OutlinedTextField(
                value = traitsText,
                onValueChange = { traitsText = it },
                label = { Text(stringResource(R.string.phylo_pic_traits_label)) },
                placeholder = { Text(stringResource(R.string.phylo_pic_traits_hint)) },
                modifier = Modifier.fillMaxWidth(),
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                minLines = 4,
                maxLines = 10,
            )
        },
        onRun = {
            val traitMap = parseTraitMap(traitsText)
            when {
                newickText.isBlank() ->
                    AnalysisResult.Failure(ctx.getString(R.string.error_newick_required), "InputError")
                traitMap.size < 3 ->
                    AnalysisResult.Failure(ctx.getString(R.string.error_traits_min_3), "InputError")
                else ->
                    repo.pcmPic(newickText, traitMap)
            }
        },
    )
}

/**
 * BlombergKTab — Blomberg et al. 2003 谱系信号度量
 *
 * K < 1: 性状比 BM 预期更随机 (弱谱系保守)
 * K = 1: 性状符合 BM 演化
 * K > 1: 性状比 BM 预期更保守 (强谱系信号)
 */
@Composable
private fun BlombergKTab() {
    val ctx = LocalContext.current
    val newickDefault = stringResource(R.string.phylo_newick_default)
    var newickText by remember { mutableStateOf(newickDefault) }
    var traitsText by remember {
        mutableStateOf(
            "A,2.3\nB,3.1\nC,1.8\nD,4.2\nE,2.9"
        )
    }
    var nPerm by remember { mutableStateOf(999) }
    val repo = remember { AnalysisRepository() }

    AnalysisTab(
        icon = Icons.Filled.AccountTree,
        title = stringResource(R.string.phylo_blomberg_title),
        subtitle = stringResource(R.string.phylo_blomberg_user),
        runLabel = stringResource(R.string.phylo_blomberg_run),
        emptyDescription = stringResource(R.string.phylo_blomberg_empty),
        parameters = {
            androidx.compose.material3.OutlinedTextField(
                value = newickText,
                onValueChange = { newickText = it },
                label = { Text(stringResource(R.string.phylo_newick_input_label)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            )
            Spacer(Modifier.height(8.dp))
            androidx.compose.material3.OutlinedTextField(
                value = traitsText,
                onValueChange = { traitsText = it },
                label = { Text(stringResource(R.string.phylo_pic_traits_label)) },
                placeholder = { Text(stringResource(R.string.phylo_pic_traits_hint)) },
                modifier = Modifier.fillMaxWidth(),
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                minLines = 4,
                maxLines = 10,
            )
            Spacer(Modifier.height(8.dp))
            ParamRow(stringResource(R.string.phylo_blomberg_n_perm)) {
                listOf(99, 999, 9999).forEach { v ->
                    Chip2("$v", nPerm == v) { nPerm = v }
                }
            }
        },
        onRun = {
            val traitMap = parseTraitMap(traitsText)
            when {
                newickText.isBlank() ->
                    AnalysisResult.Failure(ctx.getString(R.string.error_newick_required), "InputError")
                traitMap.size < 3 ->
                    AnalysisResult.Failure(ctx.getString(R.string.error_traits_min_3), "InputError")
                else ->
                    repo.pcmBlombergK(newickText, traitMap, nPerm)
            }
        },
    )
}
