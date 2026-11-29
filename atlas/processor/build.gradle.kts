// The symbol processor that writes the catalog and the `main` of an atlas from its declarations.
// It runs in the build; nothing of it is in the atlas.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    compileOnly(libs.ksp.api)
    testImplementation(kotlin("test"))
}

kotlin { jvmToolchain(21) }
