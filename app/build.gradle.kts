import java.net.URI
import java.security.MessageDigest

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.google.devtools.ksp)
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
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.huawei.xiaoyistudy"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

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
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        compose = true
    }

    // ── CMake native build ───────────────────────────────────────────────────
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
        }
    }
}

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
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.core)
    testImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.runner)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    "ksp"(libs.androidx.room.compiler)
    "ksp"(libs.moshi.kotlin.codegen)
}