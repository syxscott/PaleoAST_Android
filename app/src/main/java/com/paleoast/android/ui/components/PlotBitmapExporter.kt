package com.paleoast.android.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * 在 Composable 树里提供一个 GraphicsLayer, 用 Modifier.drawWithContent { ...; layer.record { this@drawWithContent } }
 * 包裹需要导出的内容. 然后调用 [saveGraphicsLayerAsPng] 拿到 PNG 文件.
 *
 * 用法:
 *   val layer = rememberPlotGraphicsLayer()
 *   Box(modifier = Modifier.drawWithContent {
 *       drawContent()
 *       layer.record { this@drawWithContent }
 *   }) { ... }
 *   Button(onClick = { coroutineScope.launch { saveGraphicsLayerAsPng(ctx, layer).onSuccess { shareImageFile(ctx, it) } } })
 */
@Composable
fun rememberPlotGraphicsLayer(): GraphicsLayer = rememberGraphicsLayer()

/** 把 GraphicsLayer 内容保存为 PNG, 返回文件 */
suspend fun saveGraphicsLayerAsPng(
    context: Context,
    layer: GraphicsLayer,
    baseName: String = "paleoast_plot",
): Result<File> = withContext(Dispatchers.IO) {
    try {
        val img: ImageBitmap = layer.toImageBitmap()
        val bmp: Bitmap = img.asAndroidBitmap()
        val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
        val file = File(exportsDir, "${baseName}_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        Result.success(file)
    } catch (t: Throwable) {
        Result.failure(t)
    }
}

/** 通过系统分享面板分享文件 (图片) */
// P1.6.3 fix: 删 Uri.fromFile fallback. Android 7+ (API 24) 抛 FileUriExposedException → crash.
// 失败时抛 IllegalStateException 让调用方处理, 强制 manifest 配 FileProvider.
fun shareImageFile(context: Context, file: File, chooserTitle: String? = null) {
    val authority = "${context.packageName}.fileprovider"
    val uri: Uri = try {
        FileProvider.getUriForFile(context, authority, file)
    } catch (e: IllegalArgumentException) {
        throw IllegalStateException("FileProvider authority '$authority' not configured. Check manifest.", e)
    } catch (e: SecurityException) {
        throw IllegalStateException("FileProvider permission denied for '$authority'.", e)
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val title = chooserTitle ?: context.getString(com.paleoast.android.R.string.ord_share_png)
    val chooser = Intent.createChooser(intent, title)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(chooser)
}
