import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt.android)
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
fun String.asBuildConfigString(): String =
    "\"" + replace("\\", "\\\\").replace("\"", "\\\"") + "\""
val omitEmbeddedSecrets = (
    project.findProperty("KASAKU_OMIT_EMBEDDED_SECRETS")?.toString()
        ?: System.getenv("KASAKU_OMIT_EMBEDDED_SECRETS")
    ).equals("true", ignoreCase = true)
val devSheetsBridgeUrl = if (omitEmbeddedSecrets) "" else localProps.getProperty("KASAKU_SHEETS_BRIDGE_URL", "").trim()
val devSheetsBridgeSecret = if (omitEmbeddedSecrets) "" else localProps.getProperty("KASAKU_SHEETS_BRIDGE_SECRET", "").trim()
val devGithubToken = if (omitEmbeddedSecrets) "" else localProps.getProperty("KASAKU_GH_TOKEN", "").trim()

android {
    namespace = "id.kasaku.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "id.kasaku.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 33
        versionName = "0.6.3"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    flavorDimensions += "edition"
    productFlavors {
        create("dev") {
            dimension = "edition"
            buildConfigField("boolean", "ENABLE_SHEETS_SYNC", "true")
            buildConfigField("boolean", "ENABLE_DEV_PRESET", "true")
            buildConfigField(
                "String",
                "DEFAULT_UPDATE_URL",
                "\"https://api.github.com/repos/Mhoseaaa/kasaku-releases/releases/latest\"",
            )
            buildConfigField("String", "DEFAULT_SHEETS_BRIDGE_URL", devSheetsBridgeUrl.asBuildConfigString())
            buildConfigField("String", "DEFAULT_SHEETS_BRIDGE_SECRET", devSheetsBridgeSecret.asBuildConfigString())
            buildConfigField("String", "DEFAULT_GITHUB_UPDATE_TOKEN", devGithubToken.asBuildConfigString())
        }
        create("oss") {
            dimension = "edition"
            applicationIdSuffix = ".oss"
            buildConfigField("boolean", "ENABLE_SHEETS_SYNC", "false")
            buildConfigField("boolean", "ENABLE_DEV_PRESET", "false")
            buildConfigField(
                "String",
                "DEFAULT_UPDATE_URL",
                "\"https://api.github.com/repos/Mhoseaaa/kasaku-app/releases/latest\"",
            )
            buildConfigField("String", "DEFAULT_SHEETS_BRIDGE_URL", "\"\"")
            buildConfigField("String", "DEFAULT_SHEETS_BRIDGE_SECRET", "\"\"")
            buildConfigField("String", "DEFAULT_GITHUB_UPDATE_TOKEN", "\"\"")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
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
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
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
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)

    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.okhttp)
    implementation(libs.mlkit.text.recognition)
    implementation(libs.reorderable)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.room.testing)

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
