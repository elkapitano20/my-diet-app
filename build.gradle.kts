plugins {
    id("com.android.application") version "9.1.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.0" apply false
}

buildscript {
    dependencies {
        // AGP 9 kompiluje Kotlina sam; wersja musi być zgodna z wtyczką Compose.
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.3.0")
    }
}
