import java.net.URI
import java.security.MessageDigest
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    // alias(libs.plugins.kotlin.android) // 已内置，无需重复声明
    alias(libs.plugins.google.devtools.ksp)
    alias(libs.plugins.kotlin.compose)
}

// ── OCR dependency download task ──────────────────────────────────────────────
// Run:  ./gradlew :app:downloadOcrDeps
// This downloads Paddle-Lite SDK, OpenCV, OCR models and the character dict.
// Only downloads once; re-run if you delete the destination folders.
data class OcrArchive(val url: String, val dest: String)

val ocrArchives = listOf(
    OcrArchive(
        "https://paddleocr.bj.bcebos.com/libs/paddle_lite_libs_v2_10.tar.gz",
        "PaddleLite"
    ),
    OcrArchive(
        "https://paddlelite-demo.bj.bcebos.com/libs/android/opencv-4.2.0-android-sdk.tar.gz",
        "sdk"
    ),
    OcrArchive(
        "https://paddleocr.bj.bcebos.com/PP-OCRv2/lite/ch_PP-OCRv2.tar.gz",
        "src/main/assets/models"
    ),
    OcrArchive(
        "https://paddleocr.bj.bcebos.com/dygraph_v2.0/lite/ch_dict.tar.gz",
        "src/main/assets/labels"
    )
)

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

fun readLocalProp(name: String, default: String = ""): String {
    return localProps.getProperty(name)?.trim()?.takeIf { it.isNotEmpty() } ?: default
}

fun quoteForBuildConfig(value: String): String {
    val escaped = value.replace("\\", "\\\\").replace("\"", "\\\"")
    return "\"$escaped\""
}

tasks.register("downloadOcrDeps") {
    group = "paddle_ocr"
    description = "Download PaddleLite SDK, OpenCV, OCR models and character dict"

    doLast {
        val cacheDir = file("cache")
        cacheDir.mkdirs()

        fun isArchiveReady(archive: OcrArchive): Boolean {
            return when (archive.dest) {
                "PaddleLite" -> file("PaddleLite/cxx/libs/arm64-v8a/libpaddle_light_api_shared.so").exists()
                "sdk" -> file("sdk/native/jni/OpenCVConfig.cmake").exists()
                "src/main/assets/models" ->
                    file("src/main/assets/models/ch_PP-OCRv2/det_db.nb").exists() ||
                    file("src/main/assets/models/det_db.nb").exists()
                "src/main/assets/labels" -> file("src/main/assets/labels/ppocr_keys_v1.txt").exists()
                else -> file(archive.dest).exists()
            }
        }

        ocrArchives.forEach { archive ->
            val destDir = file(archive.dest)
            if (isArchiveReady(archive)) {
                println("Already exists, skipping: ${archive.dest}")
                return@forEach
            }

            // Use MD5 of URL as cache filename
            val md5 = MessageDigest.getInstance("MD5")
            md5.update(archive.url.toByteArray())
            val cacheName = md5.digest().joinToString("") { "%02x".format(it) }
            val cachedFile = file("cache/$cacheName.tar.gz")

            if (!cachedFile.exists()) {
                println("Downloading ${archive.url} ...")
                URI(archive.url).toURL().openStream().use { input ->
                    cachedFile.outputStream().use { output -> input.copyTo(output) }
                }
            }

            // Extract using the built-in tar command (Windows 10+ / macOS / Linux)
            destDir.mkdirs()
            println("Extracting to ${archive.dest} ...")
            val proc = ProcessBuilder(
                "tar", "-xzf", cachedFile.absolutePath,
                "-C", destDir.absolutePath, "--strip-components=1"
            ).inheritIO().start()
            val exit = proc.waitFor()
            if (!isArchiveReady(archive)) {
                // Some archives (e.g. label dict) contain files at root and cannot be stripped.
                val fallback = ProcessBuilder(
                    "tar", "-xzf", cachedFile.absolutePath,
                    "-C", destDir.absolutePath
                ).inheritIO().start()
                fallback.waitFor()
            }
            if (!isArchiveReady(archive)) {
                error("Extraction failed for ${archive.dest} (strip exit code: $exit)")
            }
        }
        println("downloadOcrDeps complete.")
    }
}
// ── End OCR download task ─────────────────────────────────────────────────────

android {
    namespace = "com.huawei.xiaoyistudy"
    ndkVersion = "21.4.7075529"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.huawei.xiaoyistudy"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField(
            "String",
            "DEEPSEEK_API_URL",
            quoteForBuildConfig(readLocalProp("DEEPSEEK_API_URL", "https://api.deepseek.com/v1/chat/completions"))
        )
        buildConfigField(
            "String",
            "DEEPSEEK_API_KEY",
            quoteForBuildConfig(readLocalProp("DEEPSEEK_API_KEY", ""))
        )
        buildConfigField(
            "String",
            "ALIYUN_ACCESS_KEY_ID",
            quoteForBuildConfig(readLocalProp("ALIYUN_ACCESS_KEY_ID", ""))
        )
        buildConfigField(
            "String",
            "ALIYUN_ACCESS_KEY_SECRET",
            quoteForBuildConfig(readLocalProp("ALIYUN_ACCESS_KEY_SECRET", ""))
        )
        buildConfigField(
            "String",
            "ALIYUN_OCR_ENDPOINT",
            quoteForBuildConfig(readLocalProp("ALIYUN_OCR_ENDPOINT", "ocr-api.cn-hangzhou.aliyuncs.com"))
        )

        // Native build flags for PaddleOCR
        externalNativeBuild {
            cmake {
                cppFlags += listOf("-std=c++11", "-frtti", "-fexceptions", "-Wno-format")
                arguments += listOf(
                    "-DANDROID_PLATFORM=android-24",
                    "-DANDROID_STL=c++_shared",
                    "-DANDROID_ARM_NEON=TRUE"
                )
                abiFilters += listOf("arm64-v8a")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            buildConfigField("Boolean", "ENABLE_HTTP_LOGGING", "false")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
            buildConfigField("Boolean", "ENABLE_HTTP_LOGGING", "true")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    // ── CMake native build ───────────────────────────────────────────────────
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
        }
    }

}

// [AGP 8.2+ 兼容性] 确保未使用 kotlin.sourceSets，仅用 android.sourceSets（无需更改，已符合要求）

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling) // Added to fix ClassNotFoundException: ComposeViewAdapter in Preview
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.coil.compose)
    implementation(libs.retrofit)
    implementation(libs.converter.moshi)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.accompanist.permissions)
    implementation(libs.play.services.location)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.androidx.camera.core)
    implementation(libs.logging.interceptor)
    implementation(libs.okhttp)
    implementation(libs.moshi.kotlin)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.material)
    // Logging
    implementation(libs.timber)
    // Dependency Injection
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    // Paging
    implementation(libs.androidx.paging.runtime)
    implementation(libs.androidx.paging.compose)
    implementation(libs.aliyun.ocr.api)
    // Room annotation processor for KSP
    ksp(libs.androidx.room.compiler)
    testImplementation(libs.junit)
    // Instrumented tests
    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.runner)
    androidTestImplementation(libs.androidx.core)
    androidTestImplementation(libs.kotlinx.coroutines.test)
}
