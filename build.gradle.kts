// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    // AGP 9 compiles Kotlin itself ("built-in Kotlin"), so modules don't apply this plugin.
    // Declaring it here only pins the Kotlin version AGP uses to the one in libs.versions.toml.
    alias(libs.plugins.jetbrains.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.google.services) apply false
}

// A crashed Robolectric run can hang instead of failing (it sat for 40 minutes in CI once):
// stop any test task that runs this long, so the build fails quickly with a reason.
subprojects {
    tasks.withType<Test>().configureEach {
        timeout.set(java.time.Duration.ofMinutes(15))
    }
}
