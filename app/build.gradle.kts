import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

// 签名参数放在项目根目录 keystore.properties（已加入 .gitignore），
// 不要把密码、密钥库路径写进本文件，也不要把 keystore.properties 发给别人。
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.reader(Charsets.UTF_8).use { load(it) }
    }
}

fun releaseSigningProperty(name: String): String =
    keystoreProperties.getProperty(name)
        ?.takeIf { it.isNotBlank() }
        ?: throw GradleException("keystore.properties 缺少 $name")

val releaseBuildRequested = gradle.startParameter.taskNames.any {
    it.contains("release", ignoreCase = true)
}

android {
    namespace = "com.english.oralstudy"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.english.oralstudy"
        minSdk = 27
        targetSdk = 35
        versionCode = 24
        versionName = "2.0-2026-12-10"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }

        // sherpa-onnx AAR 内含 4 种 ABI 的 .so（共约110MB），
        // 真机（红米K70E）为 arm64-v8a，只保留该 ABI 以控制 APK 体积
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    signingConfigs {
        if (keystorePropertiesFile.exists()) {
            create("release") {
                storeFile = rootProject.file(releaseSigningProperty("storeFile"))
                storePassword = releaseSigningProperty("storePassword")
                keyAlias = releaseSigningProperty("keyAlias")
                keyPassword = releaseSigningProperty("keyPassword")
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
            if (keystorePropertiesFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            } else if (releaseBuildRequested) {
                logger.warn("未找到 keystore.properties，release 将生成未签名 APK")
            }
        }
        debug {
            isMinifyEnabled = false
            // 与手机上已有的旧调试包（com.english.oralstudy.debug）并存安装，
            // 旧包数据/API Key 原样保留，两个 App 可同时存在
            applicationIdSuffix = ".ai"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/DEPENDENCIES"
            excludes += "/META-INF/LICENSE*"
            excludes += "/META-INF/NOTICE*"
        }
    }
}

// Compose BOM 统一版本管理
dependencies {
    // Compose BOM - 版本固定写死
    // 注意：2026.09.00 需要 AGP 9.1.0+ / compileSdk 37，当前工具链为 AGP 8.9.0 / compileSdk 35，
    // 为保证稳定编译（规则1）暂用 2024.09.00；升级工具链后再切换 【待确认】
    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.runtime:runtime-livedata")

    // Core & Lifecycle
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")

    // Navigation
    implementation("androidx.navigation:navigation-compose:2.8.4")

    // Room
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    // Network - Retrofit + OkHttp
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")

    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // sherpa-onnx 本地 AAR（Kokoro 离线 TTS，Apache-2.0）
    // 官方无 Maven Central 安卓版，AAR 来自 GitHub Releases v2.0.1（49,441,341 字节）
    // AAR 内部已捆绑 libonnxruntime.so，故移除独立的 onnxruntime-android 依赖避免 .so 冲突
    implementation(files("libs/sherpa-onnx-2.0.1.aar"))

    // Testing
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.09.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
