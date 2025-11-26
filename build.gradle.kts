// Root build.gradle.kts (share2/build.gradle.kts)
plugins {
    id("com.android.application") version "8.6.0" apply false
    id("com.android.library") version "8.6.0" apply false
    id("org.jetbrains.kotlin.android") version "1.9.0" apply false
}

allprojects {
    // 🚫 Do NOT add repositories here (use settings.gradle.kts)
}

tasks.register<Delete>("clean") {
    delete(rootProject.buildDir)
}
