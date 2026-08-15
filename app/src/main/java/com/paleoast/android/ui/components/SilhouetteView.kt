package com.paleoast.android.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.paleoast.android.algorithms.PhyloPicGen
import java.io.File

/**
 * 剪影渲染 (v1.6.0+)
 *
 * 三种回退模式 (按优先级):
 *  1. 传入 [svgFile] (PhyloPic 下载的 SVG/PNG): 优先用 PathParser 解析
 *  2. 传入 [taxonName]: 找 PhyloPicGen 内置剪影 (offline)
 *  3. 占位: 灰色圆 + 文本
 *
 * v1.6.0+ 简化: 不用 Coil / AndroidSVG (避免引入更多依赖),
 * 用 androidx PathParser 直接解析 SVG path d= 字符串. PNG 不在 v1.6 范围内.
 */
@Composable
fun SilhouetteView(
    modifier: Modifier = Modifier,
    svgFile: File? = null,
    taxonName: String? = null,
    fallback: ImageVector? = null,
    size: Dp = 48.dp,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    val parsedPath: Path? = remember(svgFile, taxonName) {
        when {
            svgFile != null && svgFile.exists() && svgFile.extension.equals("svg", true) -> {
                runCatching { parseSvgFile(svgFile) }.getOrNull()
            }
            !taxonName.isNullOrBlank() -> parseBuiltinPath(taxonName)
            else -> null
        }
    }

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        if (parsedPath != null) {
            val canvasSizePx = size.value
            Canvas(modifier = Modifier.fillMaxSize()) {
                val px = size.toPx()
                val s = minOf(px / 200f, px / 200f)
                val offsetX = (px - 200f * s) / 2f
                val offsetY = (px - 200f * s) / 2f
                translate(left = offsetX, top = offsetY) {
                    scale(s, s) {
                        drawPath(path = parsedPath, color = tint)
                    }
                }
            }
        } else if (fallback != null) {
            androidx.compose.material3.Icon(
                imageVector = fallback,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            androidx.compose.material3.Surface(
                color = tint.copy(alpha = 0.10f),
                shape = androidx.compose.foundation.shape.CircleShape,
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "\uD83E\uDEA8", // 化石 emoji
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
    }
}

/**
 * 解析 SVG 文件 — 提取 `<path d="...">` 节点.
 * 简化: 只解析顶层 path 元素, 不处理嵌套 / group / transform.
 * 失败返回 null (UI 走 fallback).
 */
internal fun parseSvgFile(file: File): Path? {
    val content = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return null
    return extractFirstPath(content)?.let { d ->
        runCatching { PathParser().parsePathString(d).toPath() }.getOrNull()
    }
}

internal fun parseBuiltinPath(taxonName: String): Path? {
    val key = PhyloPicGen.builtInSilhouettes.keys.firstOrNull { taxonName.contains(it, ignoreCase = true) }
        ?: return null
    val d = PhyloPicGen.builtInSilhouettes[key] ?: return null
    return runCatching { PathParser().parsePathString(d).toPath() }.getOrNull()
}

/**
 * 从 SVG 文本提取第一个 path d= 属性.
 * 简单正则: 不严谨, 够 v1.6.0+ 用.
 */
private fun extractFirstPath(svg: String): String? {
    val regex = Regex("""d\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    return regex.find(svg)?.groupValues?.get(1)
}
