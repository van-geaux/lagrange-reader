import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

val releaseKeystorePropertiesFile = rootProject.file("keystore.properties")

val releaseKeystoreProperties = Properties().apply {
    if (releaseKeystorePropertiesFile.exists()) {
        load(releaseKeystorePropertiesFile.inputStream())
    }
}

val issue379EmulatorAbi = providers.gradleProperty("issue379EmulatorAbi").orNull

android {
    namespace = "com.vangeaux.lagrange"
    compileSdk = 37
    // Builds the small library that reads PDF page text for read aloud.
    ndkVersion = "27.0.12077973"

    defaultConfig {
        applicationId = "com.vangeaux.lagrange"
        minSdk = 26
        targetSdk = 36
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Release marker: update versionCode and versionName together for every distributed build.
        versionCode = 42
        versionName = "2.3.2-issue-379-test.1"
    }

    signingConfigs {
        create("release") {
            if (releaseKeystorePropertiesFile.exists()) {
                storeFile = rootProject.file(releaseKeystoreProperties["storeFile"] as String)
                storePassword = releaseKeystoreProperties["storePassword"] as String
                keyAlias = releaseKeystoreProperties["keyAlias"] as String
                keyPassword = releaseKeystoreProperties["keyPassword"] as String
            }
        }
    }

    buildTypes {
        getByName("debug") {
            ndk {
                abiFilters.clear()
                abiFilters += issue379EmulatorAbi ?: "arm64-v8a"
            }
        }
        getByName("release") {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        create("perfControl") {
            initWith(getByName("release"))
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            ndk {
                abiFilters.clear()
                abiFilters += issue379EmulatorAbi ?: "arm64-v8a"
            }
        }
        create("perfR8") {
            initWith(getByName("perfControl"))
            matchingFallbacks += listOf("release")
            isMinifyEnabled = true
            isShrinkResources = false
        }
    }

    val releaseAbiSplits = providers.gradleProperty("releaseAbiSplits").isPresent

    splits {
        abi {
            isEnable = releaseAbiSplits
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
            isUniversalApk = true
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }


    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }


    lint {
        disable.add("MissingOnPlayFromSearch")
        baseline = file("lint-baseline.xml")
        disable.add("MissingTranslation")
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

}

val copyPerfR8ApkWithTimestamp = tasks.register("copyPerfR8ApkWithTimestamp") {
    dependsOn("packagePerfR8")
    mustRunAfter("packageDebug", "assembleDebug", "assembleDebugAndroidTest")

    doLast {
        val sourceApk = layout.buildDirectory.file("outputs/apk/perfR8/app-perfR8.apk").get().asFile
        check(sourceApk.isFile) { "Expected R8 handoff APK was not produced: ${sourceApk.absolutePath}" }
        val mappingFile = layout.buildDirectory.file("outputs/mapping/perfR8/mapping.txt").get().asFile
        check(mappingFile.isFile && mappingFile.length() > 0L) {
            "Expected nonempty R8 mapping was not produced: ${mappingFile.absolutePath}"
        }

        val timestamp = SimpleDateFormat("yyyyMMddHHmm", Locale.ROOT).format(Date())
        val handoffDirectory = layout.buildDirectory.dir("outputs/apk/debug").get().asFile
        handoffDirectory.mkdirs()
        val timestampedApk = handoffDirectory.resolve("Lagrange-debug-$timestamp.apk")
        sourceApk.copyTo(timestampedApk, overwrite = true)
        logger.lifecycle("Timestamped R8 debug handoff APK: ${timestampedApk.absolutePath}")
    }
}

tasks.matching { it.name == "assemblePerfR8" }.configureEach {
    finalizedBy(copyPerfR8ApkWithTimestamp)
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")

    implementation("org.readium.kotlin-toolkit:readium-shared:3.4.0")
    implementation("org.readium.kotlin-toolkit:readium-streamer:3.4.0")
    implementation("org.readium.kotlin-toolkit:readium-navigator:3.4.0")
    implementation("org.readium.kotlin-toolkit:readium-navigator-web-reflowable:3.4.0")
    implementation("org.readium.kotlin-toolkit:readium-navigator-media-audio:3.4.0")
    implementation("org.readium.kotlin-toolkit:readium-navigator-media-tts:3.4.0")
    implementation("org.readium.kotlin-toolkit:readium-adapter-exoplayer-audio:3.4.0")
    implementation("org.readium.kotlin-toolkit:readium-adapter-pdfium:3.4.0") {
        exclude(group = "com.github.barteksc", module = "pdfium-android")
    }
    implementation("com.github.marain87:AndroidPdfViewer:3.2.8") {
        exclude(group = "com.github.marain87", module = "PdfiumAndroid")
    }
    implementation("com.github.marain87:PdfiumAndroid:1.9.8")

    implementation(platform("androidx.compose:compose-bom:2026.06.00"))

    implementation("androidx.activity:activity-compose:1.9.1")
    implementation("androidx.compose.material3:material3")
    implementation("com.mikepenz:multiplatform-markdown-renderer-m3:0.24.0")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.documentfile:documentfile:1.1.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.4")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    implementation("androidx.webkit:webkit:1.11.0")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("androidx.window:window:1.5.1")
    implementation("androidx.media3:media3-exoplayer:1.11.0")
    implementation("androidx.media3:media3-datasource-okhttp:1.11.0")
    implementation("androidx.media3:media3-ui:1.11.0")
    implementation("androidx.media3:media3-session:1.11.0")
    implementation("androidx.media:media:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("com.github.junrar:junrar:8.0.0")
    implementation("org.apache.commons:commons-compress:1.28.0")
    implementation("org.tukaani:xz:1.10")

    add("ksp", "androidx.room:room-compiler:2.8.5")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    testImplementation("junit:junit:4.13.2")
    testImplementation("net.sf.kxml:kxml2:2.3.0")
    testImplementation("com.ibm.icu:icu4j:77.1")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
    testImplementation("org.json:json:20240303")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    androidTestImplementation(platform("androidx.compose:compose-bom:2026.06.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.window:window-testing:1.5.1")
    androidTestImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    androidTestImplementation("androidx.work:work-testing:2.9.1")
}
