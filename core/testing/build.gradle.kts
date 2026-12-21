plugins {
    alias(libs.plugins.android.library)
}

// Shared test helpers (repository fakes, MainDispatcherRule) for the other modules' unit tests.
// Only ever added as testImplementation(project(":core:testing")).
android {
    namespace = "com.guri.core.testing"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        minSdk = 24
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    api(project(":core:model"))
    api(project(":core:data"))

    api(libs.junit)
    api(libs.kotlinx.coroutines.core)
    api(libs.kotlinx.coroutines.test)
}
