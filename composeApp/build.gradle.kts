import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask
import java.util.Properties

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
}

val buildKonfigDir = layout.buildDirectory.dir("generated/buildkonfig/commonMain/kotlin")

val generateBuildKonfig = tasks.register("generateBuildKonfig") {
    val outputDir = buildKonfigDir
    val localPropsFile = rootProject.file("local.properties")
    outputs.dir(outputDir)
    if (localPropsFile.exists()) {
        inputs.file(localPropsFile)
    }
    val envUrl = System.getenv("SUPABASE_URL").orEmpty()
    val envKey = System.getenv("SUPABASE_ANON_KEY").orEmpty()
    inputs.property("envUrl", envUrl)
    inputs.property("envKey", envKey)
    val envMapboxToken = System.getenv("MAPBOX_ACCESS_TOKEN").orEmpty()
    inputs.property("envMapboxToken", envMapboxToken)

    doLast {
        val props = Properties()
        if (localPropsFile.exists()) {
            localPropsFile.inputStream().use { props.load(it) }
        }
        val supabaseUrl = props.getProperty("SUPABASE_URL")?.trim()?.takeIf { it.isNotEmpty() } ?: envUrl
        val supabaseAnonKey = props.getProperty("SUPABASE_ANON_KEY")?.trim()?.takeIf { it.isNotEmpty() } ?: envKey
        val mapboxAccessToken = props.getProperty("MAPBOX_ACCESS_TOKEN")?.trim()?.takeIf { it.isNotEmpty() } ?: envMapboxToken

        fun escapeKotlinLiteral(value: String): String =
            value.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$")

        val targetFile = outputDir.get().file("com/letsdrive/app/BuildKonfig.kt").asFile
        targetFile.parentFile.mkdirs()
        targetFile.writeText(
            """
            |package com.letsdrive.app
            |
            |object BuildKonfig {
            |    const val SUPABASE_URL: String = "${escapeKotlinLiteral(supabaseUrl)}"
            |    const val SUPABASE_ANON_KEY: String = "${escapeKotlinLiteral(supabaseAnonKey)}"
            |    const val MAPBOX_ACCESS_TOKEN: String = "${escapeKotlinLiteral(mapboxAccessToken)}"
            |}
            |""".trimMargin()
        )
    }
}

kotlin {
    androidTarget {
        @OptIn(ExperimentalKotlinGradlePluginApi::class)
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    listOf(
        iosX64(),
        iosArm64(),
        iosSimulatorArm64()
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
        }
    }

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        outputModuleName.set("composeApp")
        browser {
            commonWebpackConfig {
                outputFileName = "composeApp.js"
            }
        }
        binaries.executable()
    }

    sourceSets {
        androidMain.dependencies {
            implementation(compose.preview)
            implementation(libs.androidx.activity.compose)
            implementation(libs.kotlinx.coroutines.android)
            implementation(libs.ktor.client.okhttp)
            implementation(libs.play.services.code.scanner)
            implementation(libs.mapbox.maps.android)
            implementation(libs.mapbox.navigation.core)
            implementation(libs.mapbox.navigation.ui.maps)
            implementation(libs.mapbox.navigation.tripdata)
            implementation(libs.mapbox.navigation.voice)
            implementation(libs.play.services.location)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
        wasmJsMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation(libs.ktor.client.js)
        }
        commonMain {
            kotlin.srcDir(generateBuildKonfig)
            dependencies {
                implementation(compose.runtime)
                implementation(compose.foundation)
                implementation(compose.material3)
                implementation(compose.materialIconsExtended)
                implementation(compose.ui)
                implementation(compose.components.resources)
                implementation(compose.components.uiToolingPreview)
                implementation(libs.androidx.lifecycle.viewmodel)
                implementation(libs.androidx.lifecycle.runtime.compose)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.serialization.json)
                implementation(project.dependencies.platform(libs.supabase.bom))
                implementation(libs.supabase.postgrest)
                implementation(libs.supabase.auth)
                implementation(libs.supabase.realtime)
                implementation(libs.ktor.client.core)
            }
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

tasks.withType<KotlinCompilationTask<*>>().configureEach {
    dependsOn(generateBuildKonfig)
}

compose.resources {
    packageOfResClass = "com.letsdrive.app.generated.resources"
    generateResClass = always
}

android {
    namespace = "com.letsdrive.app"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.letsdrive.app"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 17
        versionName = "1.5.6"
        if (!project.hasProperty("includeEmulatorAbis")) {
            ndk {
                abiFilters += listOf("arm64-v8a", "armeabi-v7a")
            }
        }
    }
    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/LICENSE*",
                "/META-INF/NOTICE*"
            )
        }
        jniLibs {
            useLegacyPackaging = true
        }
    }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    debugImplementation(compose.uiTooling)
}
