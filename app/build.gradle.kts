/**

# CORE AI OPERATING RULES

<!-- Push message: compare with latest `git log -1` subject on every task; if identical, previous work was pushed -> write a new message; otherwise merge the new changes into this one. -->

**HIGHEST PRIORITY: READ `AGENTS.md` FIRST.**

1. **Read First:** Before every response, task, execution, command, code change, or operation, read the relevant `AGENTS.md` file(s). Understand the project, your role, responsibilities, constraints, and instructions before proceeding.

2. **Never Assume:** Never blindly accept a task, execute commands, or make changes without understanding the context and requirements.

3. **Follow Instructions:** Treat `AGENTS.md` as the primary source of project-specific instructions. Follow all applicable rules strictly.

4. **Verify Before Acting:** Inspect relevant files, dependencies, and existing implementations before making decisions or changes.

5. **Preserve Context:** Never ignore existing architecture, conventions, workflows, or previous decisions.

6. **Execute Responsibly:** Avoid unnecessary changes, destructive operations, guesswork, and unrelated modifications.

7. **Verify Results:** After execution or modification, check the results and report any failures or unresolved issues honestly.

**GOLDEN RULE:** Understand first. Decide second. Execute third. Verify last. Never work blindly.

**/

import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.naira.assistant"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.naira.assistant"
        minSdk = 26
        // Android 10+ forbids execve() on files in the app's home directory once an app targets
        // API 29+, and the PRoot terminal executes its Linux rootfs from filesDir/<distro>-rootfs.
        // Raising this silently breaks every shell command, apk and apt call in the sandbox.
        targetSdk = 28
        versionCode = 10011
        versionName = "0.0.11-shagor"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        val localProperties = Properties()
        val localPropertiesFile = rootProject.file("local.properties")
        if (localPropertiesFile.isFile) {
            localPropertiesFile.inputStream().use { localProperties.load(it) }
        }

        fun supabaseProperty(name: String): String =
            providers.gradleProperty(name).orNull
                ?: providers.environmentVariable(name).orNull
                ?: localProperties.getProperty(name)
                ?: ""

        fun buildConfigString(value: String): String {
            val escapedValue = value
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\r", "\\r")
                .replace("\n", "\\n")
            return "\"$escapedValue\""
        }

        buildConfigField("String", "SUPABASE_URL", buildConfigString(supabaseProperty("SUPABASE_URL")))
        buildConfigField(
            "String",
            "SUPABASE_ANON_KEY",
            buildConfigString(supabaseProperty("SUPABASE_ANON_KEY")),
        )
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
            isUniversalApk = false
        }
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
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

    // Ktor-এর META-INF ডুপ্লিকেট ক্ল্যাশ ঠেকায়
    packaging {
        jniLibs {
            // Extract native libraries (PROot exec/loader/talloc) to disk so ProcessBuilder can run them.
            useLegacyPackaging = true
        }
        resources {
            excludes += setOf(
                "META-INF/INDEX.LIST",
                "META-INF/DEPENDENCIES",
                "META-INF/io.netty.versions.properties"
            )
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        // Exposes the bundled wake-word assets to WakeWordKeywordsTest; unit tests do not see
        // merged module assets, and the keyword/token contract must fail the build before shipping.
        unitTests.all {
            val wakeWordAssets = rootProject.projectDir.resolve("onnx/src/main/assets/wake-word")
            it.systemProperty("wakeWord.assetsDir", wakeWordAssets.absolutePath)
            // Declare the assets as an input so editing keywords.txt/tokens.txt re-runs the test
            // instead of leaving it UP-TO-DATE.
            it.inputs.dir(wakeWordAssets)
                .withPropertyName("wakeWordAssets")
                .withPathSensitivity(org.gradle.api.tasks.PathSensitivity.RELATIVE)
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        optIn.add("kotlin.uuid.ExperimentalUuidApi")
        optIn.add("kotlin.time.ExperimentalTime")
    }
}

dependencies {
    implementation(project(":speech"))
    implementation(project(":onnx"))

    implementation(libs.newpipeextractor)
    implementation(libs.koog.agents)
    implementation(libs.koog.longterm.memory)
    implementation(libs.koog.google.client)
    implementation(libs.koog.openrouter.client)
    implementation(libs.okhttp)
    implementation(libs.okhttp.sse)
    implementation(libs.okhttp.logging)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.datetime)
    implementation(libs.commons.text)
    implementation(libs.commons.compress)
    implementation(libs.quickjs)

    // এটা মিসিং ছিল — @Serializable চালাতে runtime লাগে
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.ktor.client.android)
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(platform(libs.supabase.bom))
    implementation(libs.supabase.auth)
    implementation(libs.supabase.postgrest)
    implementation(libs.supabase.realtime)
    implementation(libs.supabase.storage)
    implementation(libs.supabase.functions)
    implementation(libs.ktor.client.cio)
    implementation(libs.jetbrains.navigation3.ui)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.coil.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.media3.common)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.exifinterface)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
