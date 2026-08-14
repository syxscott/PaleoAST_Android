plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    // 不 apply kotlin.android — Android plugin 内部已带 Kotlin 支持
    // 同时 apply 会冲突 ("Cannot add extension with name 'kotlin'")
}

android {
    namespace = "com.paleoast.android.macrobenchmark"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.paleoast.android.macrobenchmark"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "0.7.2-macrobenchmark"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        // benchmark build 复用 release APK (r8 minify 关)
        create("benchmark") {
            isDebuggable = true
            // 引用 release APK 而非 debug
            matchingFallbacks += listOf("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/INDEX.LIST"
            )
        }
    }
}

dependencies {
    implementation(libs.androidx.test.uiautomator)
    implementation(libs.androidx.benchmark.macro.junit4)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
}
