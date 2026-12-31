package com.example.engine

enum class LauncherTab(val title: String, val iconKey: String) {
    NEWS("News", "news"),
    SAMPLES("Samples", "samples"),
    MARKETPLACE("Marketplace", "marketplace"),
    LIBRARY("Library", "library"),
    TWINMOTION("Twinmotion", "twinmotion"),
    REALITY_CAPTURE("RealityCapture", "reality_capture"),
    DOWNLOADS("Downloads", "download"),
    SETTINGS("Settings", "settings"),
    PLUGINS("Installed Plugins", "plugins"),
}

data class ProjectItem(
    val id: String,
    val name: String,
    val path: String,
    val engineVersion: String = "0.6.5",
    val lastModified: Long = System.currentTimeMillis(),
    val templateType: String = "Blank 3D Scene",
    val thumbnailName: String = "showcase",
)

data class NewsItemUi(
    val id: String,
    val title: String,
    val description: String,
    val date: String,
    val tag: String = "ANNOUNCEMENT",
)

data class MarketplaceItemUi(
    val id: String,
    val title: String,
    val category: String,
    val price: String,
    val rating: Float,
    val description: String,
    val installed: Boolean = false,
)

data class DownloadItemUi(
    val id: String,
    val title: String,
    val progress: Float, // 0.0 to 1.0
    val speed: String,
    val status: String,
)

data class LauncherSettingsUi(
    val language: String = "English (US)",
    val theme: String = "ASTA Dark",
    val projectSavePath: String = "asta_project",
    val performanceMode: String = "Balanced (60 FPS)",
    val raycastPreviewEnabled: Boolean = true,
)
