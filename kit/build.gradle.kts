plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.zeroui.kit"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()

        val lock = providers.gradleProperty("zeroui.style").orNull.orEmpty()
        require(lock in setOf("", "miuix", "material")) { "zeroui.style must be miuix, material or empty" }
        buildConfigField("boolean", "LOCK_MIUIX", (lock == "miuix").toString())
        buildConfigField("boolean", "LOCK_MATERIAL", (lock == "material").toString())
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    api(platform(libs.compose.bom))
    api(libs.compose.ui)
    api(libs.compose.ui.graphics)
    api(libs.compose.material3)
    api(libs.miuix.ui)
    api(libs.miuix.icons)
    api(libs.miuix.nav)
    api(libs.androidx.navigationevent.compose)

    implementation(libs.miuix.preference)
    implementation(libs.miuix.blur)
    implementation(libs.materialkolor.utilities)
    implementation(libs.kyant.backdrop)
    implementation(libs.kyant.shapes)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
}

composeCompiler {
    if (providers.gradleProperty("zeroui.composeReports").isPresent) {
        reportsDestination.set(layout.buildDirectory.dir("compose_reports"))
        metricsDestination.set(layout.buildDirectory.dir("compose_metrics"))
    }
}
