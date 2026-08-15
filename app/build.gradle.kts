plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.detekt)
}

import java.util.Properties

android {
    namespace = "com.paleoast.android"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.paleoast.android"
        // 用户要求最低 SDK 24 (Android 7.0)
        minSdk = 24
        targetSdk = 34
        versionCode = 30
        versionName = "1.6.0-rc1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables { useSupportLibrary = true }

        ndk { abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86_64") }
    }

    // v0.7.0+: 按 ABI 拆分 APK — 每个架构单独出包 + universal fallback
    //  - 单架构 APK ≈ 23-26 MB (universal 39.66 MB 中 lib/ 占 22.3 MB)
    //  - 用户在 Play Store / APK Mirror 下载时自动匹配最佳架构
    //  - universal apk 保留作为模拟器 / sideload fallback
    //  - bundleRelease 时自动关闭 splits (Google requirement, see issuetracker.google.com/402800800)
    //  - 同时跑 (assembleRelease + bundleRelease) 时也关 splits, 避免 cache 污染
    val hasAssemble = gradle.startParameter.taskNames.any { it.contains("assemble", ignoreCase = true) }
    val hasBundle = gradle.startParameter.taskNames.any { it.contains("bundle", ignoreCase = true) }
    val splitsEnabled = hasAssemble && !hasBundle
    splits {
        abi {
            isEnable = splitsEnabled
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86_64")
            isUniversalApk = splitsEnabled
        }
    }

    // v0.9.0+ (Phase 1): 弃 Chaquopy, 算法全部 Kotlin 实现 (Apache Commons Math + 自研)
    // 之前 Chaquopy 17+ 配置: requirements.txt + pip install(numpy/scipy/...)
    // 现在 src/main/python/ 已删, requirements.txt 已删

    // 读取 local.properties 里的 keystore 配置
    val keystoreProperties = Properties()
    val localPropsFile = rootProject.file("local.properties")
    if (localPropsFile.exists()) {
        localPropsFile.inputStream().use { keystoreProperties.load(it) }
    }
    val paleoKeystoreFile: String? = keystoreProperties.getProperty("PALEOAST_KEYSTORE_FILE")
    val paleoKeystorePass: String? = keystoreProperties.getProperty("PALEOAST_KEYSTORE_PASSWORD")
    val paleoKeyAlias: String? = keystoreProperties.getProperty("PALEOAST_KEY_ALIAS")
    val paleoKeyPass: String? = keystoreProperties.getProperty("PALEOAST_KEY_PASSWORD")

    signingConfigs {
        create("paleoastRelease") {
            if (paleoKeystoreFile != null) {
                storeFile = rootProject.file(paleoKeystoreFile)
                storePassword = paleoKeystorePass
                keyAlias = paleoKeyAlias
                keyPassword = paleoKeyPass
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // 用真 keystore (有配置时) — 否则 fallback 到 debug, 保证本地构建不挂
            signingConfig = if (paleoKeystoreFile != null) {
                signingConfigs.getByName("paleoastRelease")
            } else {
                signingConfigs.getByName("debug")
            }
        }
        debug {
            isDebuggable = true
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
            freeCompilerArgs.addAll(
                "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
                "-opt-in=androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi",
                "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi"
            )
        }
    }

    // v0.7.3: detekt 1.23.x 内部用 Kotlin 1.9.25 编译器, 不认 jvmTarget > 22.
    // 显式覆盖 (detekt 任务读 kotlin compileOptions.jvmTarget)
    tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/INDEX.LIST",
                "/META-INF/io.netty.versions.properties"
            )
        }
        jniLibs { useLegacyPackaging = false }
    }

    // v0.7.3: 让 android.* Log/Build/etc 在 JVM unit test 返默认值, 不抛 "Method not mocked"
    testOptions {
        unitTests {
            isIncludeAndroidResources = false
            isReturnDefaultValues = true
        }
    }

    // v0.7.3: detekt 静态分析
    detekt {
        toolVersion = libs.versions.detekt.get()
        config.setFrom(rootProject.files("config/detekt/detekt.yml"))
        buildUponDefaultConfig = true
        // v0.7.3: baseline 文件首次生成后启用 — 免除现有 warning,
        // CI 仅 fail on 新增 rule violation
        baseline = file("config/detekt/baseline.xml")
        ignoreFailures = false  // baseline 之外的 violation 仍然 fail
        autoCorrect = false
        parallel = true
    }

    dependencies {
        detektPlugins(libs.detekt.formatting)
    }

    // detekt 1.23.x 嵌入式 Kotlin 编译器 (1.9.25) 不认 jvmTarget > 22.
    // 在 daemon 用 JDK 23+ (本机 JDK 25) 时 skip detekt, 避免 baseline 任务 fail.
    // CI 跑 JDK 17 (Ubuntu), detekt 正常 work.
    val daemonJavaVersion = org.gradle.api.JavaVersion.current()
    val detektSkipped = daemonJavaVersion.isCompatibleWith(org.gradle.api.JavaVersion.VERSION_23)
    if (detektSkipped) {
        logger.warn("Detekt disabled: Gradle daemon uses ${daemonJavaVersion}, " +
            "detekt 1.23.x requires JDK 8-22. Run with JDK 17-22 or via CI.")
    }
    tasks.matching { it.name.startsWith("detekt") }.configureEach {
        if (detektSkipped) {
            enabled = false
        }
    }

    // v0.7.0+: Startup Profile (AGP 8+) — 启动时优先 AOT 编译
    // 加速 Chaquopy Python 解释器初始化 + Compose 关键路径冷启动
    // 配合 macrobenchmark 可进一步生成 Baseline Profile
    buildTypes {
        getByName("release") {
            // Startup profile 自动由 AGP 应用于 release 构建
            // 文件路径: src/<variant>/startup-profile.txt (这里 main 也生效)
        }
    }
}

dependencies {
    // ============ Core / AppCompat ============
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.google.material)
    implementation(libs.androidx.splashscreen)
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    // ============ Lifecycle / Activity ============
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)

    // ============ Compose ============
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.window.size)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.runtime)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.adaptive)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    // ============ Coroutines ============
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)

    // ============ DataStore ============
    implementation(libs.androidx.datastore.preferences)

    // ============ Documents ============
    // Phase 0: 不引入 POI 解析库 (需要 minSdk 26+), Excel 解析由 Python 端 pandas/openpyxl 处理

    // ============ Serialization ============
    implementation(libs.kotlinx.serialization.json)

    // ============ Network (v1.6.0 PhyloPic integration) ============
    implementation(libs.okhttp.core)
    implementation(libs.okhttp.logging.interceptor)

    // ============ Numerical (Phase 1: 替代 Chaquopy + numpy/scipy) ============
    implementation(libs.commons.math3)

    // ============ Test ============
    testImplementation(libs.junit)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation("org.json:json:20231013")  // 真实 JSONObject 用于单元测试 (Android framework org.json 在 JVM 测试中未 mock)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
}










