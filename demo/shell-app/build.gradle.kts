import org.jetbrains.kotlin.gradle.plugin.mpp.Executable

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val paletteArchiveFile =
    rootProject.file(
        "palette-core/target/x86_64-unknown-linux-gnu/debug/libpalette_core.a",
    )

kotlin {
    linuxX64 {
        val main = compilations["main"]

        main.cinterops {
            create("palette") {
                definitionFile = rootProject.file("palette-core/palette.def")
                compilerOpts("-I${rootProject.file("palette-core").absolutePath}")
            }
        }

        // Test binaries resolve the newer glibc symbols of the system libraries at runtime, as the app does.
        // The Rust/palette archive is linked into every binary, the test ones included: the cinterop
        // wrappers of the main code reference its symbols, and a test binary is not an `Executable`.
        binaries.all {
            linkerOpts("--allow-shlib-undefined")
            linkerOpts(paletteArchiveFile.absolutePath)
        }

        binaries {
            executable {
                entryPoint = "main"
            }
        }
    }

    sourceSets {
        nativeTest.dependencies {
            implementation(kotlin("test"))
        }

        nativeMain {
            dependencies {
                implementation(project(":framework"))
                implementation(project(":demo:shell-ui-kit"))
                implementation(project(":icons-packs:lucide"))
                implementation(project(":rust-core"))
                implementation(libs.kotlinx.datetime)
                implementation(libs.kache)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.kotlinx.serialization.core)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.koin.core)
            }
        }
    }
}

// `run` is the release build (slow to link, optimised), `dev` the debug one.
tasks.register("run") {
    group = "application"
    description = "Builds the shell (Rust + UniFFI + Kotlin/Native) and launches the release build."
    dependsOn("runReleaseExecutableLinuxX64")
}

apply(from = rootProject.file("gradle/dev-run.gradle.kts"))

val rustArchive =
    rootProject.layout.projectDirectory.file(
        "rust-core/target/x86_64-unknown-linux-gnu/debug/libkn_shell_core.a",
    )

tasks.matching { it.name.startsWith("link") && it.name.contains("Executable") }.configureEach {
    inputs.file(rustArchive).optional()
    inputs.file(paletteArchiveFile).optional()
    dependsOn(project(":palette-core").tasks.matching { it.name.startsWith("cargoBuild") })
}
