import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Puzzles: the bundled library, solving rules, ratings, puzzle runs and imports. Pure Kotlin.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

dependencies {
    api(project(":core:chess"))

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
