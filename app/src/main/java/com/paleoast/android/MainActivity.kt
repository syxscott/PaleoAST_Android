package com.paleoast.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.paleoast.android.data.PreferencesRepository
import com.paleoast.android.ui.PaleoASTApp
import com.paleoast.android.ui.theme.PaleoASTTheme
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * 主 Activity
 *  - 启动屏 (SplashScreen)
 *  - 边到边
 *  - 应用主题 (支持运行时切换, 持久化到 DataStore)
 *  - 语言切换 (支持 in-app 切换中文/英文/跟随系统)
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        // 安装本地崩溃日志 (v0.7.0+) — 不依赖 Firebase / Sentry
        CrashLogger.install(applicationContext)
        enableEdgeToEdge()
        setContent { Root() }
    }
}

@Composable
private fun Root() {
    val scope = rememberCoroutineScope()

    // v0.8.0+: 主题/语言直接用 Flow 的值, 不再中间 state + LaunchedEffect 同步.
    // 旧写法: collectAsState(initial = "system") 给出首帧 "system", 即使 DataStore
    //   已存 "dark" 也会闪一下默认主题. 改用 initial = null + 默认 fallback 后,
    //   DataStore 返回前 isSystemInDarkTheme() 临时担当, 返回后立即同步, 无闪烁.
    val themeFlow = remember { PreferencesRepository.themeFlow() }
    val savedTheme by themeFlow.collectAsState(initial = null)
    val effectiveTheme = savedTheme ?: "system"
    val isDark = when (effectiveTheme) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }

    val languageFlow = remember { PreferencesRepository.languageFlow() }
    val savedLanguage by languageFlow.collectAsState(initial = null)
    val effectiveLanguage = savedLanguage ?: "system"

    PaleoASTTheme(darkTheme = isDark) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            PaleoASTApp(
                themeMode = effectiveTheme,
                onThemeChange = { newMode ->
                    scope.launch { PreferencesRepository.setTheme(newMode) }
                },
                languageMode = effectiveLanguage,
                onLanguageChange = { newLang ->
                    scope.launch { PreferencesRepository.setLanguage(newLang) }
                    // 切换语言需要 Activity recreate 才能生效
                    val locale = when (newLang) {
                        "zh" -> Locale.SIMPLIFIED_CHINESE
                        "en" -> Locale.ENGLISH
                        else -> Locale.getDefault()
                    }
                    AppCompatDelegate.setApplicationLocales(
                        LocaleListCompat.forLanguageTags(
                            if (newLang == "system") "" else locale.toLanguageTag()
                        )
                    )
                },
            )
        }
    }
}
