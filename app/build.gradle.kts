plugins {
    id("com.android.application")
}

android {
    namespace = "com.example.dramaassist"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.example.dramaassist"
        minSdk = 29
        targetSdk = 37
        versionCode = 1
        versionName = "1.0.0"
        // 支持的语言（按字母顺序）：
        // zh: 简体中文 | zh-rTW: 繁体中文(台湾) | en: 英语 | es: 西班牙语
        // in: 印尼语 | ja: 日语 | ko: 韩语 | pt: 葡萄牙语 | pt-rBR: 葡萄牙语(巴西)
        // th: 泰语 | vi: 越南语
        // AGP 9+ 使用 androidResources.localeFilters 替代废弃的 resourceConfigurations
        // minSdk 29 已原生支持 multidex，无需显式开启
    }

    androidResources {
        localeFilters.addAll(listOf(
            "zh", "zh-rTW",
            "en", "es",
            "in", "ja", "ko",
            "pt", "pt-rBR",
            "th", "vi"
        ))
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // R8 full mode：更激进的类内联、死代码消除
            // 需在 gradle.properties 中设置 android.enableR8.fullMode=true 才生效
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // 启用核心库去糖（Java 8+ API 兼容）
        isCoreLibraryDesugaringEnabled = true
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }
}

dependencies {
    // AndroidX 基础库
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("com.google.android.material:material:1.12.0")

    // 核心库：协程、核心库去糖
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.0.4")
}