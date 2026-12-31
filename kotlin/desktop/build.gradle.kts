import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose)
}

dependencies {
    implementation(project(":core"))
    implementation(libs.compose.material3)
    implementation(libs.compose.foundation)
    implementation(compose.desktop.currentOs)
    implementation(libs.jna)
    testImplementation(kotlin("test-junit"))
}

kotlin { jvmToolchain(21) }
sourceSets.main {
    kotlin.srcDir("../ui/src")
    resources.srcDir("../ui/res")
}

sourceSets.test { kotlin.srcDir("../ui/demo") }
// O motivo de uma falha aparece no registro do GitHub.
tasks.test { testLogging { showStandardStreams = true; exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL } }

compose.desktop.application {
    mainClass = "MainKt"
    nativeDistributions {
        targetFormats(TargetFormat.Msi)
        packageName = "Prumo"
        packageVersion = "1.0.${System.getenv("GITHUB_RUN_NUMBER") ?: "0"}"
        windows {
            shortcut = true
            menu = true
            perUserInstall = true
            upgradeUuid = "4f0f4f1c-6a35-4c8a-9d0e-7f6a2b6a1c55"
            iconFile.set(file("icon.ico"))
        }
    }
}
