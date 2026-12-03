plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "io.github.yz8023.aghmanager"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "io.github.yz8023.aghmanager"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 14
        versionName = "2.8.1"

        // 只出 arm64：root 场景下 2026 年的真机几乎全是 arm64，
        // 四套 ABI 的 libandroidx.graphics.path.so（37KB）只留这一套（10KB）。
        // 如果要在 armv7 老机器 / x86 模拟器上跑，把它们加回列表即可。
        ndk {
            abiFilters += listOf("arm64-v8a")
        }

        // 只要中文。material3 / miuix 自带七八十种语言的字符串，
        // resources.arsc 里绝大部分条目我们一个都用不到 ——
        // 这一行能把 arsc 从 360KB 砍到 150KB 上下。
        resourceConfigurations += listOf("zh", "zh-rCN")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            // 这些只给编译器 / 构建工具看，运行时用不到：
            //   - kotlin/*.kotlin_builtins 是 kotlin-reflect 的元数据，本项目不反射
            //   - META-INF 下的 LICENSE / NOTICE 只是法律文本
            // 加起来 130KB 上下，纯属白占体积。
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/**/LICENSE.txt"
            excludes += "/META-INF/**/LICENSE.md"
            excludes += "/META-INF/**/LICENSE"
            excludes += "/META-INF/**/NOTICE.txt"
            excludes += "/META-INF/**/NOTICE.md"
            excludes += "/META-INF/**/NOTICE"
            excludes += "/kotlin/**"
            excludes += "/kotlinx/**"
            excludes += "/*.txt"
            excludes += "/*.md"
            excludes += "/*.version"
            excludes += "/META-INF/*.kotlin_module"
        }
    }

    // lint 在分析 Kotlin 时很吃内存，小内存机器上会直接 OOM；
    // 它不影响 APK，关掉。你本地内存够的话可以把这段删掉。
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    implementation(project(":kit"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    debugImplementation(libs.compose.ui.tooling.preview)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.miuix.blur)
    implementation(libs.materialkolor.utilities)
    implementation(libs.kyant.backdrop)
    implementation(libs.kyant.shapes)
}

composeCompiler {
    stabilityConfigurationFiles.add(layout.projectDirectory.file("stability_config.conf"))
}
