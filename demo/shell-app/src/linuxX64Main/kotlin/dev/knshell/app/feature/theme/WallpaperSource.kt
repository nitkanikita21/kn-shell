package dev.knshell.app.feature.theme

fun interface WallpaperSource {
    suspend fun query(): String?
}