import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val signingPropFile = rootProject.file("local.properties")
val signingProps = Properties().apply {
    if (signingPropFile.exists()) {
        signingPropFile.inputStream().use { load(it) }
    }
}

fun signingValue(propKey: String, envKey: String): String? =
    signingProps.getProperty(propKey)?.takeIf { it.isNotBlank() }
        ?: System.getenv(envKey)?.takeIf { it.isNotBlank() }

val releaseStoreFile = signingValue("fxfg.storeFile", "FXFG_STORE_FILE")
val releaseStorePassword = signingValue("fxfg.storePassword", "FXFG_STORE_PASSWORD")
val releaseKeyAlias = signingValue("fxfg.keyAlias", "FXFG_KEY_ALIAS")
val releaseKeyPassword = signingValue("fxfg.keyPassword", "FXFG_KEY_PASSWORD")

android {
    namespace = "com.bbfg.player"
    compileSdk = 35
    buildToolsVersion = "35.0.0"

    defaultConfig {
        applicationId = "com.bbfg.player"
        minSdk = 28
        targetSdk = 35
        versionCode = 46
        versionName = "1.3.13"
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    signingConfigs {
        create("release") {
            val configuredStore = releaseStoreFile?.let { rootProject.file(it) }
            if (
                configuredStore != null &&
                configuredStore.exists() &&
                releaseStorePassword != null &&
                releaseKeyAlias != null &&
                releaseKeyPassword != null
            ) {
                storeFile = configuredStore
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        getByName("debug") {
            isMinifyEnabled = false
        }
        getByName("release") {
            // [2027-01-01 R8 闪退已修复] 移除误加的 Compose 全量 keep 后，R8 混淆+资源裁剪默认开启；
            // 如需禁用可传 -Pbbfg.enableR8=false。
            val enableR8 = providers.gradleProperty("bbfg.enableR8")
                .map { it.equals("true", ignoreCase = true) }
                .getOrElse(true)
            isMinifyEnabled = enableR8
            isShrinkResources = enableR8
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // [2027-01-01 优化 01] 无独立 release 签名时使用与旧版一致的 debug 证书签名 Release，
            // 保证可覆盖安装且真正享受 R8/资源裁剪（与 Debug 包同一证书，便于无缝升级）。
            signingConfig = if (signingConfigs.getByName("release").storeFile?.exists() == true) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/DEPENDENCIES",
                "/META-INF/LICENSE*",
                "/META-INF/NOTICE*",
                "META-INF/*.kotlin_module"
            )
        }
        jniLibs {
            useLegacyPackaging = true
        }
        // [2027-01-02 APK 体积优化] 压缩 classes.dex，预计减少约 1.5 MB；Android 9+ 完整支持
        dex {
            useLegacyPackaging = true
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")

    implementation(platform("androidx.compose:compose-bom:2024.09.02"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    implementation("dev.jdtech.mpv:libmpv:1.1.0")

    // [2027-01-01 优化 15] JVM 单元测试
    testImplementation("junit:junit:4.13.2")
}
