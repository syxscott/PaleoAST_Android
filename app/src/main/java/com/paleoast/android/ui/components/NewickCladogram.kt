package com.paleoast.android.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.paleoast.android.phylo.Newick
import com.paleoast.android.ui.theme.Mono as PaleoMono
import com.paleoast.android.ui.theme.Teal500
import com.paleoast.android.ui.theme.Teal700
import kotlin.math.max

/**
 * 系统发育树显示模式 (v1.6.0+)
 *
 * - Cladogram: 所有枝等长 (拓扑树, 不含时间信息)
 * - Phylogram:  枝长按比例 (从 Newick :0.X 读取)
 * - Ultrametric: 时间树 (所有叶对齐到右边界, 枝长强制 = depth-from-root)
 */
enum class PhylogenyDisplayMode { Cladogram, Phylogram, Ultrametric }

/**
 * NewickCladogram — 真实 Newick 系统发育树渲染
 *
 * 渲染规则:
 *  - X 轴: 枝长 (从根到叶的累积枝长) 按真实比例缩放
 *  - Y 轴: 叶节点从上到下按 Newick 中的左到右顺序排列
 *  - 内部节点: 画小圆点 (可标 branch length)
 *  - 叶节点: 圆点 + 物种名标签
 *
 * 与之前版本的区别:
 *  - 之前: 等分叉, 不解析 Newick, 假装枝长相等
 *  - 现在: 真实 Newick 解析 + 真实枝长 + 真实拓扑
 *  - v1.6.0+: 支持 Cladogram / Phylogram / Ultrametric 三种模式
 *
 * 失败处理: 解析错误时显示提示文字
 */
@Composable
fun NewickCladogram(
    newick: String,
    modifier: Modifier = Modifier,
    contentDesc: String? = null,
    displayMode: PhylogenyDisplayMode = PhylogenyDisplayMode.Phylogram,
) {
    val measurer = rememberTextMeasurer()
    val cs = MaterialTheme.colorScheme
    val labelStyle = TextStyle(color = cs.onSurface, fontSize = 11.sp, fontFamily = PaleoMono)
    val blStyle = TextStyle(color = cs.onSurfaceVariant, fontSize = 9.sp, fontFamily = PaleoMono)
    val errorStyle = TextStyle(color = cs.error, fontSize = 13.sp)
    val errorDetailStyle = TextStyle(color = cs.onSurfaceVariant, fontSize = 11.sp, fontFamily = PaleoMono)
    val parseErrorText = stringResource(com.paleoast.android.R.string.newick_parse_error)
    val emptyTreeText = stringResource(com.paleoast.android.R.string.newick_empty_tree)

    // v0.8.0+: 保留 e.message, 用户能看到具体错 (e.g. "missing semicolon at position 23")
    // 同时保留 parsed tree, 避免在 Compose 树里被多次解析
    val treeResult: Result<Newick.Node> = remember(newick) {
        try { Result.success(Newick.parse(newick)) } catch (e: Throwable) { Result.failure(e) }
    }
    val parseError: Throwable? = treeResult.exceptionOrNull()

    if (parseError != null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(parseErrorText, style = errorStyle)
                parseError.message?.let { msg ->
                    Spacer(Modifier.size(4.dp))
                    Text(
                        msg,
                        style = errorDetailStyle,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
        }
        return
    }

    // parseError == null 时, tree 也必非 null (Result.success 分支)
    val tree: Newick.Node = treeResult.getOrNull() ?: error("Internal: tree is null when parseError is null")

    val leaves = Newick.leaves(tree)
    if (leaves.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(emptyTreeText, style = errorStyle)
        }
        return
    }

    val maxDepth = Newick.maxDepthFromRoot(tree)

    // 计算每个节点的 y 坐标 (基于叶节点顺序, 自顶向下)
    // 内部节点 y = 子节点 y 的平均
    val yMap = HashMap<Newick.Node, Float>()
    val xMap = HashMap<Newick.Node, Float>()

    fun assignY(node: Newick.Node, idx: Int): Int = when (node) {
        is Newick.Node.Leaf -> {
            yMap[node] = idx.toFloat()
            idx + 1
        }
        is Newick.Node.Internal -> {
            var i = idx
            for (c in node.children) i = assignY(c, i)
            val ys = node.children.map { yMap[it] ?: 0f }
            yMap[node] = ys.average().toFloat()
            i
        }
    }
    assignY(tree, 0)

    fun assignX(node: Newick.Node, accum: Double) {
        xMap[node] = accum.toFloat()
        if (node is Newick.Node.Internal) {
            for (c in node.children) {
                val childAccum = when (displayMode) {
                    // Cladogram: 所有内部节点等距, 不考虑枝长
                    PhylogenyDisplayMode.Cladogram -> accum + 1.0
                    // Phylogram: 用真实累积枝长
                    PhylogenyDisplayMode.Phylogram -> accum + node.branchLength + c.branchLength
                    // Ultrametric: 假设树是时间树, 累积 = 节点深度 (children 用相同 depth)
                    //   用 Newick 中的枝长当时间, children 的 accum 强制 = max(0, accum + node.bl) (根部无枝长)
                    PhylogenyDisplayMode.Ultrametric -> (accum + node.branchLength).coerceAtLeast(0.0)
                }
                assignX(c, childAccum)
            }
        }
    }
    assignX(tree, 0.0)

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .let { if (contentDesc != null) it.semantics { this.contentDescription = contentDesc } else it },
    ) {
        val w = size.width
        val h = size.height
        val leftMargin = 80f
        val rightMargin = 16f
        val topMargin = 16f
        val bottomMargin = 24f
        val plotW = max(1f, w - leftMargin - rightMargin)
        val plotH = max(1f, h - topMargin - bottomMargin)

        val xScale = if (maxDepth > 0) plotW / maxDepth.toFloat() else 0f
        val nLeaves = leaves.size
        val yScale = if (nLeaves >= 1) plotH / maxOf(nLeaves - 1, 1).toFloat() else 0f

        fun px(x: Float) = leftMargin + x * xScale
        fun py(y: Float) = topMargin + y * yScale

        // 先画线, 再画节点 (避免节点被线覆盖)
        // 收集所有 (parent, child) 对
        val edges = mutableListOf<Triple<Offset, Offset, Double>>()  // (parentXY, childXY, bl)
        fun drawEdges(node: Newick.Node) {
            val parentXY = Offset(px(xMap[node] ?: 0f), py(yMap[node] ?: 0f))
            if (node is Newick.Node.Internal) {
                for (c in node.children) {
                    val childXY = Offset(px(xMap[c] ?: 0f), py(yMap[c] ?: 0f))
                    edges.add(Triple(parentXY, childXY, c.branchLength))
                    drawEdges(c)
                }
            }
        }
        drawEdges(tree)

        // 画枝: 水平段 + 垂直段 (典型矩形 cladogram 风格)
        edges.forEach { (p, c, _) ->
            // 水平线: parent.x → child.x (at child.y)
            drawLine(Teal500, Offset(p.x, c.y), Offset(c.x, c.y), strokeWidth = 1.5f)
            // 垂直线: parent.x, parent.y → child.y (at parent.x)
            drawLine(Teal500, Offset(p.x, p.y), Offset(p.x, c.y), strokeWidth = 1.5f)
        }

        // 画节点
        fun drawNodes(node: Newick.Node) {
            val xy = Offset(px(xMap[node] ?: 0f), py(yMap[node] ?: 0f))
            val r = if (node is Newick.Node.Leaf) 3.5f else 4.5f
            this@Canvas.drawCircle(cs.surface, radius = r + 1.5f, center = xy)
            this@Canvas.drawCircle(Teal700, radius = r, center = xy)
            if (node is Newick.Node.Internal) {
                for (c in node.children) drawNodes(c)
            }
        }
        drawNodes(tree)

        // 叶节点标签
        leaves.forEach { leaf ->
            val x = px(xMap[leaf] ?: 0f)
            val y = py(yMap[leaf] ?: 0f)
            drawText(
                measurer,
                AnnotatedString(leaf.name),
                topLeft = Offset(x + 8f, y - 6f),
                style = labelStyle,
            )
            // 枝长
            if (leaf.branchLength > 0) {
                val parentX = px((xMap[leaf] ?: 0f) - leaf.branchLength.toFloat())
                val midX = (parentX + x) / 2f
                drawText(
                    measurer,
                    AnnotatedString("%.2f".format(leaf.branchLength)),
                    topLeft = Offset(midX - 12f, y - 18f),
                    style = blStyle,
                )
            }
        }
    }
}
