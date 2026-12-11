plugins {
    alias(libs.plugins.ritune.android.library)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.ritune.core.testing"
}

dependencies {
    api(project(":core:domain"))
    api(libs.junit)
    api(libs.kotlin.test)
    api(libs.kotlinx.coroutines.test)
    api(libs.turbine)

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.runner)
    implementation(libs.hilt.android.testing)
}
