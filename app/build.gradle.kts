plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.serialization") version "1.9.22"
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

    // ===== Product Flavors: 隔离国内/海外广告 SDK =====
    flavorDimensions += "market"

    productFlavors {
        create("domestic") {
            dimension = "market"
            applicationIdSuffix = ".cn"
            versionCode = 1000000 + (defaultConfig.versionCode ?: 1)
            versionNameSuffix = "-cn"
            // 国内专用依赖
        }
        create("overseas") {
            dimension = "market"
            applicationIdSuffix = ".global"
            versionCode = 2000000 + (defaultConfig.versionCode ?: 1)
            versionNameSuffix = "-global"
            // 海外专用依赖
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

    // 核心库：协程、序列化、核心库去糖
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.3")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.0.4")

    // ===== 国内 Flavor 专用依赖 =====
    // 注：穿山甲、优量汇需配置私有 Maven 仓库，正式接入时取消注释并添加仓库地址
    // add("domesticImplementation", "com.pangle.cn:ads-sdk:6.5.0.7")       // 仓库：https://artifact.bytedance.com/repository/pangle/
    // add("domesticImplementation", "com.qq.e.union:GDTMobSDK:4.14.10")     // 仓库：https://maven.qq.com/nexus/content/repositories/releases/

    // ===== 海外 Flavor 专用依赖 =====
    add("overseasImplementation", "com.google.android.gms:play-services-ads:23.1.0")
    // AppLovin MAX 及中介适配器需私有仓库 (https://artifacts.applovin.com/artifactory/maven/)，正式接入时取消注释
    // add("overseasImplementation", "com.applovin:applovin-max:13.0.0")
    // add("overseasImplementation", "com.applovin.mediation:google-admob:23.1.0")
    // add("overseasImplementation", "com.applovin.mediation:meta-audience-network:6.15.0")
    // add("overseasImplementation", "com.applovin.mediation:unity-ads:4.11.0")
    // add("overseasImplementation", "com.applovin.mediation:pangle:6.5.0.7")

    // 注：以上广告 SDK 依赖已按 flavor 隔离
    // domestic: 穿山甲 + 优量汇 (需私有仓库)
    // overseas: AdMob 核心库 + MAX/中介适配器 (需私有仓库)
}