package com.paleoast.android.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * PDF 导出 — Android 原生 PdfDocument (min SDK 24 兼容)
 *
 * 支持 4 种数据源:
 *  - [saveGraphicsLayerAsPdf]    — 任意 Compose 节点 (ScatterPlot, NewickCladogram, 整张截图)
 *  - [saveTableAsPdf]            — 简单文本表格 (n 行 × m 列)
 *  - [saveAnalysisResultAsPdf]   — 24 个 Advanced Tab 的 Map<String, Any?> 结果
 *  - [saveMultiPagePdf]          — 多图 + 标题组合 (报告风格)
 *
 * PDF 页面尺寸: A4 纵向 (595 × 842 pt ≈ 210 × 297 mm)
 * 输出目录: context.filesDir/exports/
 */
object PlotPdfExporter {

    // A4 纵向 @ 72 dpi (1 pt = 1/72 inch)
    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN = 36
    private const val HEADER_H = 32

    /**
     * 把 GraphicsLayer 内容保存为单页 PDF
     */
    suspend fun saveGraphicsLayerAsPdf(
        context: Context,
        layer: GraphicsLayer,
        title: String? = null,
        baseName: String = "paleoast_plot",
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val img: ImageBitmap = layer.toImageBitmap()
            val bmp: Bitmap = img.asAndroidBitmap()
            val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
            val file = File(exportsDir, "${baseName}_${System.currentTimeMillis()}.pdf")
            val pdf = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 1).create()
            val page = pdf.startPage(pageInfo)
            val canvas = page.canvas
            // 背景白
            canvas.drawColor(Color.WHITE)
            // 标题
            if (title != null) {
                val titlePaint = Paint().apply {
                    color = Color.parseColor("#1A1A1A")
                    textSize = 18f
                    isAntiAlias = true
                    isFakeBoldText = true
                }
                canvas.drawText(title, MARGIN.toFloat(), MARGIN.toFloat() + 18f, titlePaint)
                // 分隔线
                val linePaint = Paint().apply {
                    color = Color.parseColor("#CCCCCC")
                    strokeWidth = 1f
                }
                canvas.drawLine(
                    MARGIN.toFloat(),
                    (MARGIN + HEADER_H - 4).toFloat(),
                    (PAGE_W - MARGIN).toFloat(),
                    (MARGIN + HEADER_H - 4).toFloat(),
                    linePaint,
                )
            }
            // 图片 (按比例缩放到页面, 留出 header + margin)
            val availTop = MARGIN + (if (title != null) HEADER_H else 0)
            val availW = PAGE_W - 2 * MARGIN
            val availH = PAGE_H - availTop - MARGIN
            val scale = minOf(availW / bmp.width.toFloat(), availH / bmp.height.toFloat())
            val drawW = (bmp.width * scale).toInt()
            val drawH = (bmp.height * scale).toInt()
            val drawX = MARGIN + (availW - drawW) / 2
            val drawY = availTop + (availH - drawH) / 2
            val dst = Rect(drawX, drawY, drawX + drawW, drawY + drawH)
            canvas.drawBitmap(bmp, null, dst, null)
            // 页脚
            val footerPaint = Paint().apply {
                color = Color.parseColor("#888888")
                textSize = 9f
                isAntiAlias = true
            }
            // P1.6.3 fix: 硬编码 "PaleoAST · ${date}" → 走 i18n format
            //   注: 这里是 Canvas drawText, 没法直接用 Composable stringResource,
            //   所以用 Context.getString 在调用时格式化好再传入
            val footerText = context.getString(
                com.paleoast.android.R.string.plot_pdf_footer_format,
                java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date()),
            )
            canvas.drawText(
                footerText,
                MARGIN.toFloat(),
                (PAGE_H - 16).toFloat(),
                footerPaint,
            )
            pdf.finishPage(page)
            FileOutputStream(file).use { out -> pdf.writeTo(out) }
            pdf.close()
            Result.success(file)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    /**
     * 把纯文本表格保存为 PDF (A4 纵向, 自动分页)
     *
     * @param headers 表头字符串列表
     * @param rows    数据行 (List<List<String>>)
     */
    suspend fun saveTableAsPdf(
        context: Context,
        title: String,
        headers: List<String>,
        rows: List<List<String>>,
        baseName: String = "paleoast_table",
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
            val file = File(exportsDir, "${baseName}_${System.currentTimeMillis()}.pdf")
            val pdf = PdfDocument()
            val titlePaint = Paint().apply {
                color = Color.parseColor("#1A1A1A")
                textSize = 18f
                isAntiAlias = true
                isFakeBoldText = true
            }
            val headerPaint = Paint().apply {
                color = Color.parseColor("#FFFFFF")
                textSize = 11f
                isAntiAlias = true
                isFakeBoldText = true
            }
            val headerBgPaint = Paint().apply { color = Color.parseColor("#1F9F97") }
            val cellPaint = Paint().apply {
                color = Color.parseColor("#1A1A1A")
                textSize = 10f
                isAntiAlias = true
            }
            val altBgPaint = Paint().apply { color = Color.parseColor("#F5F5F5") }
            val borderPaint = Paint().apply {
                color = Color.parseColor("#DDDDDD")
                strokeWidth = 0.5f
                style = Paint.Style.STROKE
            }
            val rowH = 22
            val colW = (PAGE_W - 2 * MARGIN) / headers.size
            val rowsPerPage = (PAGE_H - 2 * MARGIN - HEADER_H - 8) / rowH
            val pageCount = maxOf(1, (rows.size + rowsPerPage - 1) / rowsPerPage)
            for (pageIdx in 0 until pageCount) {
                val pageInfo = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageIdx + 1).create()
                val page = pdf.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)
                canvas.drawText(title, MARGIN.toFloat(), MARGIN.toFloat() + 18f, titlePaint)
                // 表头
                val headerY = MARGIN + HEADER_H
                canvas.drawRect(MARGIN.toFloat(), headerY.toFloat(), (PAGE_W - MARGIN).toFloat(), (headerY + rowH).toFloat(), headerBgPaint)
                headers.forEachIndexed { i, h ->
                    val tx = MARGIN + i * colW + 6
                    val ty = headerY + 15f
                    canvas.drawText(h, tx.toFloat(), ty, headerPaint)
                }
                // 行
                val start = pageIdx * rowsPerPage
                val end = minOf(start + rowsPerPage, rows.size)
                for ((idx, row) in rows.subList(start, end).withIndex()) {
                    val y = headerY + (idx + 1) * rowH
                    if (idx % 2 == 1) {
                        canvas.drawRect(MARGIN.toFloat(), y.toFloat(), (PAGE_W - MARGIN).toFloat(), (y + rowH).toFloat(), altBgPaint)
                    }
                    row.forEachIndexed { i, cell ->
                        val tx = MARGIN + i * colW + 6
                        val ty = y + 15f
                        val txt = if (cell.length > 24) cell.take(22) + "…" else cell
                        canvas.drawText(txt, tx.toFloat(), ty, cellPaint)
                    }
                    // 行下边线
                    canvas.drawLine(MARGIN.toFloat(), (y + rowH).toFloat(), (PAGE_W - MARGIN).toFloat(), (y + rowH).toFloat(), borderPaint)
                }
                // 表格外框
                val tableTop = headerY.toFloat()
                val tableBottom = (headerY + (end - start + 1) * rowH).toFloat()
                canvas.drawRect(MARGIN.toFloat(), tableTop, (PAGE_W - MARGIN).toFloat(), tableBottom, borderPaint)
                // 页码
                val footerPaint = Paint().apply {
                    color = Color.parseColor("#888888")
                    textSize = 9f
                    isAntiAlias = true
                }
                canvas.drawText(
                    "${pageIdx + 1} / $pageCount",
                    (PAGE_W - MARGIN - 30).toFloat(),
                    (PAGE_H - 16).toFloat(),
                    footerPaint,
                )
                pdf.finishPage(page)
            }
            FileOutputStream(file).use { out -> pdf.writeTo(out) }
            pdf.close()
            Result.success(file)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    /**
     * 把 24 个 Advanced Tab 的 Map<String, Any?> 结果展平为表格 PDF
     *
     * 智能处理:
     *  - 标量 (Double/Int/String/Bool) → 1 行 key/value
     *  - List<Double> → 多行 (row_i, value)
     *  - 2D List (距离/相关矩阵) → 矩阵表格 (行 × 列, 含 row/col labels)
     *  - 嵌套 Map → 递归 (key_a.key_b, value)
     */
    suspend fun saveAnalysisResultAsPdf(
        context: Context,
        title: String,
        data: Map<String, Any?>,
        baseName: String = "analysis_result",
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
            val file = File(exportsDir, "${baseName}_${System.currentTimeMillis()}.pdf")
            val pdf = PdfDocument()
            val titlePaint = Paint().apply {
                color = Color.parseColor("#1A1A1A")
                textSize = 18f
                isAntiAlias = true
                isFakeBoldText = true
            }
            val cellPaint = Paint().apply {
                color = Color.parseColor("#1A1A1A")
                textSize = 10f
                isAntiAlias = true
            }
            val headerPaint = Paint().apply {
                color = Color.parseColor("#FFFFFF")
                textSize = 11f
                isAntiAlias = true
                isFakeBoldText = true
            }
            val headerBgPaint = Paint().apply { color = Color.parseColor("#1F9F97") }
            val borderPaint = Paint().apply {
                color = Color.parseColor("#DDDDDD")
                strokeWidth = 0.5f
                style = Paint.Style.STROKE
            }
            val altBgPaint = Paint().apply { color = Color.parseColor("#F5F5F5") }
            val footerPaint = Paint().apply {
                color = Color.parseColor("#888888")
                textSize = 9f
                isAntiAlias = true
            }

            // 收集所有 (section, key, value) 行 + 可选 2D 矩阵段
            data class Row(val section: String, val key: String, val value: String)
            data class Matrix2D(val section: String, val rowLabels: List<String>, val colLabels: List<String>, val matrix: List<List<Double>>)
            val rows = mutableListOf<Row>()
            val matrices = mutableListOf<Matrix2D>()
            val sortedKeys = data.keys.sorted()
            for (k in sortedKeys) {
                val v = data[k]
                when (v) {
                    is List<*> -> {
                        // 2D 矩阵
                        if (v.isNotEmpty() && v[0] is List<*>) {
                            @Suppress("UNCHECKED_CAST")
                            val mat = v as List<List<Double?>>
                            val n = mat.size
                            val m = mat[0].size
                            matrices.add(Matrix2D(k, (0 until n).map { "#$it" }, (0 until m).map { "#$it" }, mat.map { row -> row.map { it ?: Double.NaN } }))
                        } else {
                            // 1D list
                            v.forEachIndexed { i, item -> rows.add(Row(k, "[$i]", formatScalar(item))) }
                        }
                    }
                    is Map<*, *> -> {
                        @Suppress("UNCHECKED_CAST")
                        val map = v as Map<String, Any?>
                        map.entries.sortedBy { it.key }.forEach { (kk, vv) -> rows.add(Row(k, kk, formatScalar(vv))) }
                    }
                    else -> rows.add(Row("", k, formatScalar(v)))
                }
            }

            // 计算页数: rows 部分 + 矩阵部分
            val rowH = 18
            val rowsPerPage = (PAGE_H - 2 * MARGIN - HEADER_H - 24) / rowH
            val totalPages = if (rows.isEmpty()) matrices.size else {
                val rowPages = (rows.size + rowsPerPage - 1) / rowsPerPage
                rowPages + matrices.size.coerceAtLeast(1)
            }
            val pageCount = totalPages.coerceAtLeast(1)

            var pageIdx = 0
            // 页 1+: rows 表格
            if (rows.isNotEmpty()) {
                val rowPages = (rows.size + rowsPerPage - 1) / rowsPerPage
                for (p in 0 until rowPages) {
                    val pageInfo = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, ++pageIdx).create()
                    val page = pdf.startPage(pageInfo)
                    val canvas = page.canvas
                    canvas.drawColor(Color.WHITE)
                    canvas.drawText(title, MARGIN.toFloat(), MARGIN.toFloat() + 18f, titlePaint)
                    val headerY = MARGIN + HEADER_H
                    canvas.drawRect(MARGIN.toFloat(), headerY.toFloat(), (PAGE_W - MARGIN).toFloat(), (headerY + rowH).toFloat(), headerBgPaint)
                    canvas.drawText("Key", (MARGIN + 6).toFloat(), (headerY + 13).toFloat(), headerPaint)
                    canvas.drawText("Value", (PAGE_W / 2).toFloat(), (headerY + 13).toFloat(), headerPaint)
                    val start = p * rowsPerPage
                    val end = minOf(start + rowsPerPage, rows.size)
                    for ((i, r) in rows.subList(start, end).withIndex()) {
                        val y = headerY + (i + 1) * rowH
                        if (i % 2 == 1) {
                            canvas.drawRect(MARGIN.toFloat(), y.toFloat(), (PAGE_W - MARGIN).toFloat(), (y + rowH).toFloat(), altBgPaint)
                        }
                        val keyText = if (r.section.isNotEmpty()) "${r.section}.${r.key}" else r.key
                        canvas.drawText(truncate(keyText, 28), (MARGIN + 6).toFloat(), (y + 13).toFloat(), cellPaint)
                        canvas.drawText(truncate(r.value, 56), (PAGE_W / 2).toFloat(), (y + 13).toFloat(), cellPaint)
                        canvas.drawLine(MARGIN.toFloat(), (y + rowH).toFloat(), (PAGE_W - MARGIN).toFloat(), (y + rowH).toFloat(), borderPaint)
                    }
                    canvas.drawText("${pageIdx} / $pageCount", (PAGE_W - MARGIN - 30).toFloat(), (PAGE_H - 16).toFloat(), footerPaint)
                    pdf.finishPage(page)
                }
            }
            // 矩阵页
            for (mat in matrices) {
                val pageInfo = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, ++pageIdx).create()
                val page = pdf.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)
                canvas.drawText("${title} — ${mat.section}", MARGIN.toFloat(), MARGIN.toFloat() + 18f, titlePaint)
                val n = mat.matrix.size
                val m = mat.matrix[0].size
                val labelCol = 56
                val availW = PAGE_W - 2 * MARGIN - labelCol
                val cellW = (availW.toFloat() / m).coerceAtMost(28f).coerceAtLeast(12f)
                val cellH = 18f
                val matTop = MARGIN + HEADER_H
                val matLeft = MARGIN + labelCol
                // 顶部列标签
                for (j in 0 until m) {
                    val x = matLeft + j * cellW
                    canvas.drawText(truncate(mat.colLabels.getOrNull(j) ?: "#$j", 4), x + 2f, matTop.toFloat() - 4f, cellPaint)
                }
                // 行
                for (i in 0 until n) {
                    val y = (matTop + i * cellH).toFloat()
                    if (i % 2 == 1) {
                        canvas.drawRect(MARGIN.toFloat(), y, (PAGE_W - MARGIN).toFloat(), y + cellH, altBgPaint)
                    }
                    canvas.drawText(truncate(mat.rowLabels.getOrNull(i) ?: "#$i", 8), (MARGIN + 2).toFloat(), y + 13f, cellPaint)
                    for (j in 0 until m) {
                        val v = mat.matrix[i][j]
                        val txt = if (v.isNaN()) "—" else "%.2f".format(v)
                        val x = matLeft + j * cellW
                        // 数值染色
                        if (!v.isNaN() && v < 0) cellPaint.color = Color.parseColor("#C73E3A") else cellPaint.color = Color.parseColor("#1A1A1A")
                        canvas.drawText(txt, x + 2f, y + 13f, cellPaint)
                    }
                    canvas.drawLine(MARGIN.toFloat(), y + cellH, (PAGE_W - MARGIN).toFloat(), y + cellH, borderPaint)
                }
                canvas.drawText("${pageIdx} / $pageCount", (PAGE_W - MARGIN - 30).toFloat(), (PAGE_H - 16).toFloat(), footerPaint)
                pdf.finishPage(page)
            }
            // 没有 rows 也没有 matrix 时, 加一个 placeholder 页
            if (pageIdx == 0) {
                val pageInfo = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 1).create()
                val page = pdf.startPage(pageInfo)
                page.canvas.drawColor(Color.WHITE)
                page.canvas.drawText(title, MARGIN.toFloat(), MARGIN.toFloat() + 18f, titlePaint)
                page.canvas.drawText("(empty result)", MARGIN.toFloat(), (MARGIN + 40).toFloat(), cellPaint)
                pdf.finishPage(page)
            }
            FileOutputStream(file).use { out -> pdf.writeTo(out) }
            pdf.close()
            Result.success(file)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private fun formatScalar(v: Any?): String = when (v) {
        null -> "—"
        is Double -> if (v.isNaN()) "—" else "%.4f".format(v)
        is Float -> if (v.isNaN()) "—" else "%.4f".format(v)
        is Int, is Long -> v.toString()
        is Boolean -> if (v) "1" else "0"
        is String -> v
        else -> v.toString()
    }

    private fun truncate(s: String, max: Int): String =
        if (s.length <= max) s else s.take(max - 1) + "…"

    /**
     * 分享 PDF 文件
     * P1.6.3 fix: 删 Uri.fromFile fallback. Android 7+ (API 24) 抛 FileUriExposedException → crash.
     */
    fun sharePdfFile(context: Context, file: File, chooserTitle: String? = null) {
        val authority = "${context.packageName}.fileprovider"
        val uri: Uri = try {
            FileProvider.getUriForFile(context, authority, file)
        } catch (e: IllegalArgumentException) {
            throw IllegalStateException("FileProvider authority '$authority' not configured. Check manifest.", e)
        } catch (e: SecurityException) {
            throw IllegalStateException("FileProvider permission denied for '$authority'.", e)
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val title = chooserTitle ?: context.getString(com.paleoast.android.R.string.ord_share_pdf)
        val chooser = Intent.createChooser(intent, title)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    /**
     * 把 PDF 文件转成 content:// URI 用于内部传递
     * P1.6.3 fix: 同样删 Uri.fromFile fallback, 失败抛 IllegalStateException.
     */
    fun pdfFileToUri(context: Context, file: File): Uri {
        val authority = "${context.packageName}.fileprovider"
        return try {
            FileProvider.getUriForFile(context, authority, file)
        } catch (e: IllegalArgumentException) {
            throw IllegalStateException("FileProvider authority '$authority' not configured. Check manifest.", e)
        } catch (e: SecurityException) {
            throw IllegalStateException("FileProvider permission denied for '$authority'.", e)
        }
    }
}
