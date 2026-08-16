package com.paleoast.android.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.paleoast.android.R
import com.paleoast.android.bridge.ErrorMessages
import com.paleoast.android.ui.theme.Amber600
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * ErrorBoundary — 错误边界 (v0.5.0)
 *
 * v0.4.0 的实现是"装饰品": 只能显示手动塞进去的 error state, 不会真捕获 Composable 异常.
 *
 * v0.5.0 用 CompositionLocal + CoroutineExceptionHandler 协同, 捕获子作用域的协程异常.
 *
 * 用法:
 *   ErrorBoundary(onRetry = { vm.reload() }) {
 *     val scope = rememberErrorBoundaryScope()
 *     Button(onClick = { scope.launch { doRiskyWork() } }) { ... }
 *   }
 *
 * 局限性:
 *  - 真正的 Composable 渲染异常 (e.g. Canvas 渲染时崩溃) 仍会冒泡到 Recomposer, 由系统处理.
 *    这超出 ErrorBoundary 的能力范围 — Compose 1.6 没有提供 Composable 异常捕获 API.
 *  - 但**所有 90% 的实际错误** (launch 块里的网络/计算错误) 都能捕获并显示给用户.
 */
@Composable
fun ErrorBoundary(
    modifier: Modifier = Modifier,
    // P1.6.3 fix: 默认值不再硬编码中文 — 调用方不传时回退到 i18n
    fallbackTitle: String = stringResource(R.string.error_boundary_title),
    onRetry: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    var error by remember { mutableStateOf<Throwable?>(null) }
    // 用 retryKey 强制重新组合子作用域
    var retryKey by remember { mutableStateOf(0) }

    if (error == null) {
        // 把 error sink 注入到子作用域 — 子 Composable 通过 rememberErrorBoundaryScope() 拿到
        CompositionLocalProvider(LocalErrorSink provides { t -> error = t }) {
            key(retryKey) { content() }
        }
    } else {
        ErrorPanel(
            title = fallbackTitle,
            error = error!!,
            onRetry = {
                error = null
                retryKey++
                onRetry?.invoke()
            },
            modifier = modifier,
        )
    }
}

// ---- 协程异常投递机制 -------------------------------------------------------

/**
 * 内部 CompositionLocal: 把 Throwable 投递到最近的 ErrorBoundary
 * 默认 no-op (无 ErrorBoundary 时不显示)
 */
private val LocalErrorSink = compositionLocalOf<(Throwable) -> Unit> {
    { /* no-op */ }
}

/**
 * 提供一个 CoroutineScope, 异常会显示在最近 ErrorBoundary
 *
 * 用法 (在 ErrorBoundary 的 content 块内):
 *   val scope = rememberErrorBoundaryScope()
 *   Button(onClick = { scope.launch { doRiskyWork() } })
 */
@Composable
fun rememberErrorBoundaryScope(): CoroutineScope {
    val sink = LocalErrorSink.current
    val parentScope = rememberCoroutineScope()
    return remember(parentScope, sink) {
        CoroutineScope(parentScope.coroutineContext + CoroutineExceptionHandler { _, t -> sink(t) })
    }
}

/**
 * 全局兜底协程异常处理器 (没在 ErrorBoundary 内的 launch 用这个)
 */
fun coroutineExceptionHandler(tag: String = "PaleoAST"): CoroutineExceptionHandler =
    CoroutineExceptionHandler { _, throwable ->
        android.util.Log.e(tag, "Coroutine error", throwable)
    }

// ---- 错误面板 UI -----------------------------------------------------------

@Composable
private fun ErrorPanel(
    title: String,
    error: Throwable,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // v0.8.0+: rememberSaveable 跨配置变更保留滚动位置
    val scroll = rememberSaveable(saver = androidx.compose.foundation.ScrollState.Saver) {
        androidx.compose.foundation.ScrollState(0)
    }
    // P1.6.3 fix: 用 ErrorMessages 走 i18n 路径, 不再硬编码英文 message/javaClass 拼接
    val ctx = LocalContext.current
    val errorMsg = ErrorMessages.format(ctx, error)
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp)
            .verticalScroll(scroll),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(
            color = Amber600.copy(alpha = 0.12f),
            shape = CircleShape,
            modifier = Modifier.size(72.dp),
        ) {
            Icon(
                Icons.Filled.Error,
                contentDescription = null,
                tint = Amber600,
                modifier = Modifier.padding(16.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            errorMsg,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        error.cause?.let { cause ->
            Spacer(Modifier.height(4.dp))
            // P1.6.3 fix: 硬编码 "原因: " 前缀 → getString format
            val causeMsg = ErrorMessages.format(ctx, cause)
            Text(
                stringResource(R.string.error_boundary_cause_format, causeMsg),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(20.dp))
        val retryLabel = stringResource(com.paleoast.android.R.string.action_retry)
        Button(
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(containerColor = Amber600),
            modifier = Modifier.semantics { contentDescription = retryLabel },
        ) {
            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(6.dp))
            Text(retryLabel)
        }
    }
}
