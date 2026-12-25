plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.roborazzi) apply false
}

// Build output lives outside the project so OneDrive doesn't sync thousands of files.
allprojects {
    layout.buildDirectory.set(File(System.getProperty("user.home"), ".lwk-build/LwkLove/${if (path == ":") "root" else name}"))
}
