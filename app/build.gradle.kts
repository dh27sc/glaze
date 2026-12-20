plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "dev.glaze"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.glaze"
        minSdk = 33          // AdaptiveIconDrawable.getMonochrome(), RenderEffect blur
        targetSdk = 35
        versionCode = 1
        versionName = "0.1"
    }

    buildFeatures { compose = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    packaging { resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}") }
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2025.10.01")
    implementation(bom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core:1.7.8")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    // Fold posture and hinge position, so two-pane layouts split on the fold
    implementation("androidx.window:window:1.5.1")
    // Backdrop blur for the glass surfaces (Apache 2.0)
    implementation("dev.chrisbanes.haze:haze:1.6.10")
    // Renders the bundled SVG glyphs (Apache 2.0)
    implementation("com.caverock:androidsvg-aar:1.4")
}
