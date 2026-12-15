import java.util.Properties
import java.time.Instant as JavaInstant
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
fun secret(key: String) = "\"" + (localProps.getProperty(key) ?: "") + "\""
// Check builds only: an ISO-8601 instant that moves the notes start (see docs/R1-CHECK.md). Blank or absent = 1 Jan 2027.
val jarStart = localProps.getProperty("JAR_START")?.trim().orEmpty()
if (jarStart.isNotEmpty()) JavaInstant.parse(jarStart) // a typo fails the build, not the app at launch

// One source of truth: gradle.properties appVersion=MAJOR.MINOR.PATCH; code = MAJOR*10000 + MINOR*100 + PATCH (see versionCodeOf in shared).
val appVersion = providers.gradleProperty("appVersion").get()
val appCode = Regex("""^(\d{1,2})\.(\d{1,2})\.(\d{1,2})$""").matchEntire(appVersion)
    ?.destructured?.let { (a, b, c) -> a.toInt() * 10000 + b.toInt() * 100 + c.toInt() }
    ?: error("appVersion '$appVersion' in gradle.properties must be MAJOR.MINOR.PATCH, each 0-99")

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}
dependencies {
    implementation(project(":shared"))

    implementation(libs.androidx.activity.compose)
    implementation(libs.compose.runtime)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.datetime)

    implementation(libs.compose.uiToolingPreview)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play)
    implementation(libs.googleid)
    implementation(libs.maps.compose)
    implementation(libs.play.services.location)
    debugImplementation(libs.compose.uiTooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.compose.animation.core)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.work.testing)
    testImplementation(libs.androidx.compose.ui.test.junit4)
}

android {
    namespace = "app.jar"
    compileSdk {
        version = release(libs.versions.android.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        applicationId = "app.jar"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = appCode
        versionName = appVersion
        buildConfigField("String", "SUPABASE_URL", secret("SUPABASE_URL"))
        buildConfigField("String", "SUPABASE_ANON_KEY", secret("SUPABASE_ANON_KEY"))
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", secret("GOOGLE_WEB_CLIENT_ID"))
        buildConfigField("String", "JAR_START", "\"$jarStart\"")
        manifestPlaceholders["mapsApiKey"] = localProps.getProperty("MAPS_API_KEY") ?: ""
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    // Signed only when all four keys are in local.properties; otherwise assembleRelease still builds, unsigned.
    val releaseKeys = listOf("RELEASE_STORE_FILE", "RELEASE_STORE_PASSWORD", "RELEASE_KEY_ALIAS", "RELEASE_KEY_PASSWORD")
    val canSign = releaseKeys.all { !localProps.getProperty(it).isNullOrBlank() }
    if (canSign) check(file(localProps.getProperty("RELEASE_STORE_FILE")).isFile) {
        "RELEASE_STORE_FILE must be an absolute path to an existing .jks (no ~): ${localProps.getProperty("RELEASE_STORE_FILE")}"
    }
    signingConfigs {
        if (canSign) create("release") {
            storeFile = file(localProps.getProperty("RELEASE_STORE_FILE"))
            storePassword = localProps.getProperty("RELEASE_STORE_PASSWORD")
            keyAlias = localProps.getProperty("RELEASE_KEY_ALIAS")
            keyPassword = localProps.getProperty("RELEASE_KEY_PASSWORD")
        }
    }
    buildTypes {
        release {
            if (canSign) signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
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
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}
