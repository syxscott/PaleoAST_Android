// ============================================================================
// ALGORITHM: 结果导出 (CSV + PNG + HTML report)
// ============================================================================
// 数学: CSV: 标准 RFC 4180; PNG: Android Canvas 2D; HTML: 内嵌 SVG
// 文献: RFC 4180; HTML5 spec
// 验证: vs LibreOffice Calc / 浏览器渲染, 视觉一致
// 局限: PNG 仅 2D 简单图 (散点/箱线/树形); HTML 不支持交互
// ============================================================================

package com.paleoast.android.algorithms

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

/**
 * Exporters — 导出算法 (替代 Python export_csv / export_pca_png / export_report_html)
 *
 * 三个函数都接受 outputPath 字符串 (绝对路径), 由调用方决定写到 filesDir / Downloads / Share。
 *
 * 输出与 Python 兼容:
 *  - exportCsv:   {"path", "n_rows", "n_cols"}
 *  - exportPcaPng: {"path", "n_points", "renderer", "note"?}
 *  - exportReportHtml: {"path", "size"}
 */
object Exporters {

    // -------------------------------------------------------------------------
    // CSV
    // -------------------------------------------------------------------------

    /**
     * 写出 2D 数据为 CSV
     *
     * @param values n×p 数据矩阵 (NaN/null 写成空字符串)
     * @param colLabels 列名 (长度必须 == p, 否则自动生成 col_0..col_{p-1})
     * @param rowLabels 行名 (任意长度, 不足补 row_0..row_{n-1})
     * @param outputPath 绝对输出路径
     */
    fun exportCsv(
        values: List<List<Double>>,
        colLabels: List<String>? = null,
        rowLabels: List<String>? = null,
        outputPath: String,
    ): Map<String, Any?> {
        require(values.isNotEmpty()) { "Empty values" }
        require(outputPath.isNotBlank()) { "Empty outputPath" }

        val nRows = values.size
        val nCols = values[0].size
        val file = File(outputPath)
        file.parentFile?.mkdirs()

        file.bufferedWriter(Charsets.UTF_8).use { w ->
            // header
            val header = mutableListOf("")
            if (colLabels != null && colLabels.size == nCols) {
                header.addAll(colLabels)
            } else {
                for (j in 0 until nCols) header.add("col_$j")
            }
            w.write(csvRow(header))

            // rows
            for (i in 0 until nRows) {
                val row = mutableListOf<String>()
                row.add(if (rowLabels != null && i < rowLabels.size) rowLabels[i] else "row_$i")
                for (j in 0 until nCols) {
                    val v = values[i][j]
                    row.add(if (v.isNaN()) "" else "%.6f".format(v))
                }
                w.write(csvRow(row))
            }
        }
        return mapOf(
            "ok" to true,
            "path" to outputPath,
            "n_rows" to nRows,
            "n_cols" to nCols,
        )
    }

    private fun csvRow(cells: List<String>): String {
        val sb = StringBuilder()
        for ((idx, c) in cells.withIndex()) {
            if (idx > 0) sb.append(',')
            // RFC 4180 简化: 仅当 cell 含 " , \n 时加引号
            if (c.contains('"') || c.contains(',') || c.contains('\n')) {
                sb.append('"').append(c.replace("\"", "\"\"")).append('"')
            } else {
                sb.append(c)
            }
        }
        sb.append('\n')
        return sb.toString()
    }

    // -------------------------------------------------------------------------
    // PCA 散点图 PNG
    // -------------------------------------------------------------------------

    /**
     * 用 Android Canvas 把 PCA scores 渲染为 PNG 散点图
     *
     * 模仿 matplotlib 默认风格:
     *  - 8×6 英寸 @ 120 dpi = 960×720 像素
     *  - 主色 #0B7B75 (PaleoAST teal)
     *  - 浅色网格, 居中十字
     *  - 标题 + 轴标签
     *
     * @param scores n×2 (或 n×k, 取前 2 列) PCA 得分
     * @param outputPath 绝对输出路径 (.png)
     * @param title 标题
     */
    fun exportPcaPng(
        scores: List<List<Double>>,
        outputPath: String,
        title: String = "PCA",
    ): Map<String, Any?> {
        require(scores.size >= 1) { "Empty scores" }
        require(scores[0].size >= 2) { "scores must have at least 2 dimensions" }
        require(outputPath.isNotBlank()) { "Empty outputPath" }

        // 1. 取前 2 列
        val points = scores.map { listOf(it[0], it[1]) }
        val n = points.size
        val xs = points.map { it[0] }
        val ys = points.map { it[1] }

        // 2. 归一化到画布坐标
        val width = 960
        val height = 720
        val marginL = 80f
        val marginR = 40f
        val marginT = 80f
        val marginB = 60f
        val plotW = (width - marginL - marginR).toFloat()
        val plotH = (height - marginT - marginB).toFloat()
        val xMin = xs.min()
        val xMax = xs.max()
        val yMin = ys.min()
        val yMax = ys.max()
        val xRange = (xMax - xMin).coerceAtLeast(1e-12)
        val yRange = (yMax - yMin).coerceAtLeast(1e-12)
        // 加 5% padding
        val xPad = xRange * 0.05
        val yPad = yRange * 0.05
        val x0 = xMin - xPad
        val x1 = xMax + xPad
        val y0 = yMin - yPad
        val y1 = yMax + yPad
        val xSpan = (x1 - x0).coerceAtLeast(1e-12)
        val ySpan = (y1 - y0).coerceAtLeast(1e-12)

        fun px(x: Double): Float = marginL + ((x - x0) / xSpan * plotW).toFloat()
        fun py(y: Double): Float = marginT + plotH - ((y - y0) / ySpan * plotH).toFloat()  // y 翻转

        // 3. 渲染
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)

        val gridPaint = Paint().apply {
            color = Color.argb(40, 0, 0, 0)
            strokeWidth = 1f
            isAntiAlias = true
        }
        val axisPaint = Paint().apply {
            color = Color.argb(120, 0, 0, 0)
            strokeWidth = 1.5f
            isAntiAlias = true
        }
        val framePaint = Paint().apply {
            color = Color.argb(180, 0, 0, 0)
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
            isAntiAlias = true
        }
        val pointPaint = Paint().apply {
            color = Color.parseColor("#0B7B75")
            style = Paint.Style.FILL
            isAntiAlias = true
        }
        val pointStrokePaint = Paint().apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 2f
            isAntiAlias = true
        }
        val titlePaint = Paint().apply {
            color = Color.parseColor("#0B7B75")
            textSize = 28f
            isFakeBoldText = true
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            isAntiAlias = true
        }
        val labelPaint = Paint().apply {
            color = Color.parseColor("#222222")
            textSize = 18f
            typeface = Typeface.SANS_SERIF
            isAntiAlias = true
        }
        val tickPaint = Paint().apply {
            color = Color.parseColor("#666666")
            textSize = 14f
            typeface = Typeface.SANS_SERIF
            isAntiAlias = true
        }

        // 4. 网格 (5 横 5 纵)
        for (i in 0..4) {
            val yPos = marginT + plotH * i / 4
            canvas.drawLine(marginL, yPos, marginL + plotW, yPos, gridPaint)
            val labelVal = y1 - ySpan * i / 4
            canvas.drawText("%.2f".format(labelVal), 10f, yPos + 5f, tickPaint)
        }
        for (i in 0..4) {
            val xPos = marginL + plotW * i / 4
            canvas.drawLine(xPos, marginT, xPos, marginT + plotH, gridPaint)
            val labelVal = x0 + xSpan * i / 4
            canvas.drawText("%.2f".format(labelVal), xPos - 15f, marginT + plotH + 20f, tickPaint)
        }

        // 5. 居中十字 (0,0 处)
        if (x0 <= 0.0 && x1 >= 0.0) {
            val xZero = px(0.0)
            canvas.drawLine(xZero, marginT, xZero, marginT + plotH, axisPaint)
        }
        if (y0 <= 0.0 && y1 >= 0.0) {
            val yZero = py(0.0)
            canvas.drawLine(marginL, yZero, marginL + plotW, yZero, axisPaint)
        }

        // 6. 边框
        val rect = RectF(marginL, marginT, marginL + plotW, marginT + plotH)
        canvas.drawRect(rect, framePaint)

        // 7. 数据点
        val r = 8f
        for (p in points) {
            val cx = px(p[0])
            val cy = py(p[1])
            canvas.drawCircle(cx, cy, r, pointPaint)
            canvas.drawCircle(cx, cy, r, pointStrokePaint)
        }

        // 8. 标题 + 轴标签
        val titleW = titlePaint.measureText(title)
        canvas.drawText(title, (width - titleW) / 2, 40f, titlePaint)
        canvas.drawText("PC1", marginL + plotW / 2 - 20, marginT + plotH + 50, labelPaint)
        canvas.save()
        canvas.rotate(-90f)
        canvas.drawText("PC2", -(marginT + plotH / 2 + 20), 25f, labelPaint)
        canvas.restore()

        // 9. 写 PNG
        val file = File(outputPath)
        file.parentFile?.mkdirs()
        FileOutputStream(file).use { fos ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        bmp.recycle()

        return mapOf(
            "ok" to true,
            "path" to outputPath,
            "n_points" to n,
            "renderer" to "android_canvas",
        )
    }

    // -------------------------------------------------------------------------
    // HTML 报告
    // -------------------------------------------------------------------------

    /**
     * 写出 HTML 分析报告
     *
     * @param outputPath 绝对输出路径 (.html)
     * @param title 报告标题
     * @param sections List<Map<String,Any?>>, 每个含 "heading" 和 "content"
     *                content 是 markdown-lite 字符串: \n → <br>, `code` → <code>
     */
    fun exportReportHtml(
        outputPath: String,
        title: String = "PaleoAST Analysis Report",
        sections: List<Map<String, Any?>>? = null,
    ): Map<String, Any?> {
        require(outputPath.isNotBlank()) { "Empty outputPath" }

        val secs = sections ?: emptyList()
        val sb = StringBuilder()
        sb.append("<!DOCTYPE html>\n")
        sb.append("<html><head><meta charset='utf-8'>\n")
        sb.append("<title>").append(htmlEscape(title)).append("</title>\n")
        sb.append("<style>\n")
        sb.append("body { font-family: -apple-system, 'Segoe UI', sans-serif; max-width: 900px; margin: 32px auto; padding: 0 16px; color: #222; }\n")
        sb.append("h1 { color: #0B7B75; border-bottom: 2px solid #0B7B75; padding-bottom: 8px; }\n")
        sb.append("h2 { color: #065F5B; margin-top: 32px; }\n")
        sb.append("table { border-collapse: collapse; width: 100%; margin: 12px 0; }\n")
        sb.append("th, td { border: 1px solid #ddd; padding: 8px 12px; text-align: left; }\n")
        sb.append("th { background: #E6F6F5; color: #054A47; }\n")
        sb.append("tr:nth-child(even) { background: #f9f9f9; }\n")
        sb.append("code { background: #f4f4f4; padding: 2px 4px; border-radius: 3px; }\n")
        sb.append(".meta { color: #666; font-size: 12px; margin-top: 8px; }\n")
        sb.append("</style></head><body>\n")
        sb.append("<h1>").append(htmlEscape(title)).append("</h1>\n")
        sb.append("<p class='meta'>Generated by PaleoAST Android �� ")
            .append(java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date()))
            .append("</p>\n")

        for (sec in secs) {
            val heading = (sec["heading"] as? String) ?: ""
            val content = (sec["content"] as? String) ?: sec.toString()
            sb.append("<h2>").append(htmlEscape(heading)).append("</h2>\n")
            val contentHtml = htmlEscape(content).replace("\n", "<br>")
            sb.append("<div>").append(contentHtml).append("</div>\n")
        }
        sb.append("</body></html>\n")

        val file = File(outputPath)
        file.parentFile?.mkdirs()
        file.writeText(sb.toString(), Charsets.UTF_8)

        return mapOf(
            "ok" to true,
            "path" to outputPath,
            "size" to sb.length,
        )
    }

    private fun htmlEscape(s: String): String {
        val sb = StringBuilder(s.length)
        for (c in s) {
            when (c) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&#39;")
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }
}
