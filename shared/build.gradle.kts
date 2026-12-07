import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
}

val localPropertiesFile = rootProject.layout.projectDirectory.file("local.properties")
val generatedBuildConfigDir = layout.buildDirectory.dir("generated/source/buildConfig/commonMain/kotlin")

val generateBuildConfig by tasks.registering {
    val propFile = localPropertiesFile
    val outDir = generatedBuildConfigDir
    inputs.file(propFile).optional()
    outputs.dir(outDir)

    doLast {
        val props = Properties()
        val file = propFile.asFile
        if (file.exists()) {
            file.inputStream().use { props.load(it) }
        }
        fun escapeKt(raw: String): String = raw
            .trim()
            .removeSurrounding("\"")
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("$", "\\$")

        val escapedKey = escapeKt(props.getProperty("GEMINI_API_KEY", ""))
        val escapedEndpoint = escapeKt(props.getProperty("JTRADUCTOR_ENDPOINT_URL", ""))
        val escapedToken = escapeKt(props.getProperty("JTRADUCTOR_APP_TOKEN", ""))

        val packageDir = outDir.get().asFile.resolve("org/example/project/config")
        packageDir.mkdirs()
        packageDir.resolve("AppBuildConfig.kt").writeText(
            """
            package org.example.project.config

            object AppBuildConfig {
                const val DEFAULT_GEMINI_API_KEY: String = "$escapedKey"
                const val DEFAULT_ENDPOINT_URL: String = "$escapedEndpoint"
                const val DEFAULT_APP_TOKEN: String = "$escapedToken"
            }
            """.trimIndent() + "\n"
        )
    }
}

kotlin {
    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }
    listOf(
        iosArm64(),
        iosSimulatorArm64()
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "Shared"
            isStatic = true
        }
    }
    jvm()
    android {
        namespace = "org.example.project.shared"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()
        compilerOptions {
            jvmTarget = JvmTarget.JVM_11
        }
        androidResources {
            enable = true
        }
        withHostTest {
            isIncludeAndroidResources = true
        }
        withDeviceTestBuilder {
            sourceSetTreeName = "test"
        }.configure {
            instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        }
    }

    sourceSets {
        commonMain {
            kotlin.srcDir(generateBuildConfig)
            dependencies {
                implementation(libs.compose.runtime)
                implementation(libs.compose.foundation)
                implementation(libs.compose.material3)
                implementation(libs.compose.ui)
                implementation(libs.compose.components.resources)
                implementation(libs.compose.uiToolingPreview)
                implementation(libs.androidx.lifecycle.viewmodelCompose)
                implementation(libs.androidx.lifecycle.runtimeCompose)

                // Coroutines & Serialization
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.serialization.json)

                // Ktor Client (shared REST client & JSON serialization)
                implementation(libs.ktor.client.core)
                implementation(libs.ktor.client.content.negotiation)
                implementation(libs.ktor.serialization.kotlinx.json)

                // Koin Multiplatform DI & ViewModel
                implementation(libs.koin.core)
                implementation(libs.koin.compose)
                implementation(libs.koin.compose.viewmodel)

                // Multiplatform Preferences Storage
                implementation(libs.multiplatform.settings.no.arg)
            }
        }
        androidMain.dependencies {
            implementation(libs.compose.uiToolingPreview)
            implementation(libs.compose.uiTooling)
            implementation(libs.androidx.core.ktx)
            implementation(libs.ktor.client.okhttp)
            implementation(libs.koin.android)
        }
        jvmMain.dependencies {
            implementation(libs.ktor.client.okhttp)
            implementation(libs.kotlinx.coroutinesSwing)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
            implementation(libs.multiplatform.settings.test)
        }
        getByName("androidDeviceTest").dependencies {
            implementation(libs.androidx.testRunner)
        }
    }
}

dependencies {
    androidRuntimeClasspath(libs.compose.uiTooling)
}
