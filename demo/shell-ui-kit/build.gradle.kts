// The UI kit of the example shell: design system (theme), and components built on `framework`.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    // The catalog of the kit: stories in src/linuxX64Atlas/kotlin, goldens in atlas-goldens/.
    id("dev.knshell.atlas")
}

// The fonts of the theme (see `TypeScale`): goldens are drawn with these and no others. They are
// downloaded once from their releases.
atlas {
    title = "shell-ui-kit"
    // The canvases first; the categories of the stories follow by name, as the packages go.
    categories("Showcase")

    fonts {
        listOf(
            "Regular" to "8381c33b9a44f066f2b99dba3d416a2342891e28c956a35dfd8d16ee2987e6d4",
            "Italic" to "a3dc55af75f746756596dca37f3ff7c0f0b015f2fd2e87f2cf0ef4a69d4f3015",
        ).forEach { (style, sum) ->
            url("https://gitlab.gnome.org/GNOME/adwaita-fonts/-/raw/51.0/sans/AdwaitaSans-$style.ttf") {
                sha256 = sum
            }
        }
        // SIL Open Font License, as Adwaita Sans.
        url("https://github.com/ryanoasis/nerd-fonts/releases/download/v3.5.1/JetBrainsMono.tar.xz") {
            sha256 = "04d5e8f903693f9dd13e16f867e994834e681eb3c72c0d337a770dcda09010cf"
            include("JetBrainsMonoNerdFont-Regular.ttf", "JetBrainsMonoNerdFont-Bold.ttf")
        }
    }
}

kotlin {
    linuxX64 {
        // Test binaries resolve newer GTK/glibc symbols at runtime, like framework (see framework/build.gradle.kts).
        binaries.all { linkerOpts("--allow-shlib-undefined") }
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":framework"))
            implementation(libs.kotlinx.coroutines.core)
            implementation(project(":icons-packs:lucide"))
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

// `linuxX64Test` without a display, `linuxX64GraphicsTest` with one.
apply(from = rootProject.file("gradle/graphics-tests.gradle.kts"))
