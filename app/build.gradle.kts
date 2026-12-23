/*
 * Copyright © 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

import java.io.File
import java.util.Base64
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val localSigningProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.isFile) file.inputStream().use { load(it) }
}

fun signingValue(envName: String, propertyName: String): String? =
    System.getenv(envName)?.takeIf { it.isNotBlank() }
        ?: localSigningProperties.getProperty(propertyName)?.takeIf { it.isNotBlank() }

val releaseStorePath = signingValue("CRYNDAL_STORE_FILE", "storeFile")

// Hyper: fixed signing key from the previous Hyper base, stored as base64
// text in the repo (binary files cannot go through the snapshot push) and
// decoded at build time. Never change the keystore: updates must install
// over the previous version.
val hyperKeystoreFile = layout.buildDirectory.file("hyper/hyper-debug.keystore").get().asFile
val hyperIconDir = layout.buildDirectory.dir("generated/hyperRes").get().asFile
val hyperAssetsDir = layout.buildDirectory.dir("generated/hyperAssets").get().asFile

val decodeHyperKeystore = tasks.register("decodeHyperKeystore") {
    val keystoreOut = hyperKeystoreFile
    val iconDirOut = hyperIconDir
    val assetsDirOut = hyperAssetsDir
    val keystoreIn = file("hyper-debug.keystore.b64")
    val iconIn = file("hyper-launcher.webp.b64")
    inputs.file(keystoreIn)
    inputs.file(iconIn)
    outputs.file(keystoreOut)
    outputs.dir(iconDirOut)
    outputs.dir(assetsDirOut)
    doLast {
        keystoreOut.parentFile.mkdirs()
        keystoreOut.writeBytes(Base64.getMimeDecoder().decode(keystoreIn.readText()))
        val drawableDir = File(iconDirOut, "drawable-nodpi").apply { mkdirs() }
        val iconBytes = Base64.getMimeDecoder().decode(iconIn.readText())
        File(drawableDir, "hyper_launcher.webp").writeBytes(iconBytes)
        assetsDirOut.mkdirs()
        File(assetsDirOut, "icon.webp").writeBytes(iconBytes)
    }
}
tasks.configureEach {
    if (name.startsWith("merge") && name.endsWith("Resources") || name.startsWith("process") && name.endsWith("Resources") || name == "preBuild" || name.startsWith("merge") && name.endsWith("Assets") || name.startsWith("validateSigning")) {
        dependsOn(decodeHyperKeystore)
    }
}

// Decode eagerly at configuration time too: signing validation must never
// race the decode task on a clean checkout.
run {
    hyperKeystoreFile.parentFile.mkdirs()
    val keystoreBytes = Base64.getMimeDecoder()
        .decode(file("hyper-debug.keystore.b64").readText())
    if (!hyperKeystoreFile.exists() || !hyperKeystoreFile.readBytes().contentEquals(keystoreBytes)) {
        hyperKeystoreFile.writeBytes(keystoreBytes)
    }
    val drawableDir = File(hyperIconDir, "drawable-nodpi").apply { mkdirs() }
    val iconFile = File(drawableDir, "hyper_launcher.webp")
    val iconBytes = Base64.getMimeDecoder()
        .decode(file("hyper-launcher.webp.b64").readText())
    if (!iconFile.exists() || !iconFile.readBytes().contentEquals(iconBytes)) {
        iconFile.writeBytes(iconBytes)
    }
    hyperAssetsDir.mkdirs()
    val assetIconFile = File(hyperAssetsDir, "icon.webp")
    if (!assetIconFile.exists() || !assetIconFile.readBytes().contentEquals(iconBytes)) {
        assetIconFile.writeBytes(iconBytes)
    }
}

android {
    namespace = "com.cryndal.browser"
    compileSdk = 36

    sourceSets {
        getByName("main") {
            res.srcDir(hyperIconDir)
            assets.srcDir(hyperAssetsDir)
        }
    }

    defaultConfig {
        applicationId = "com.hyper.browser"
        minSdk = 21
        targetSdk = 36
        versionCode = 160812
        versionName = "2.2.0"
        resourceConfigurations += listOf("en", "bn", "pt")
    }

    signingConfigs {
        create("debugConfig") {
            storeFile = hyperKeystoreFile
            storePassword = "android"
            keyAlias = "hyper"
            keyPassword = "android"
        }
        create("releaseConfig") {
            if (releaseStorePath != null) {
                storeFile = rootProject.file(releaseStorePath)
                storePassword = signingValue("CRYNDAL_STORE_PASSWORD", "storePassword")
                keyAlias = signingValue("CRYNDAL_KEY_ALIAS", "keyAlias")
                keyPassword = signingValue("CRYNDAL_KEY_PASSWORD", "keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debugConfig")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (releaseStorePath != null) {
                signingConfig = signingConfigs.getByName("releaseConfig")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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

    packaging {
        resources {
            excludes += listOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "META-INF/*.version",
                "META-INF/*.kotlin_module",
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/INDEX.LIST",
                "DebugProbesKt.bin",
                "kotlin-tooling-metadata.json"
            )
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    // implementation(libs.androidx.compose.material.icons.extended) - removed for size optimization
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.exoplayer.dash)
    implementation(libs.androidx.media3.exoplayer.hls)
    implementation(libs.androidx.media3.common)
    implementation(libs.androidx.media3.datasource)
    implementation(libs.androidx.biometric)
    implementation(libs.zxing.core)
    // Motor torrent (libtorrent) para link magnetico, estilo UC/ADM.
    implementation("org.libtorrent4j:libtorrent4j:2.1.0-38")
    implementation("org.libtorrent4j:libtorrent4j-android-arm64:2.1.0-38")

    debugImplementation(libs.androidx.compose.ui.tooling)
}
