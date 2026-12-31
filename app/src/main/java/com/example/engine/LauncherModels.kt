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
    val description: String = "",
    val projectVersion: String = "1.0.0",
    val defaultMap: String = "MainLevel",
    val renderingBackend: String = "OpenGL ES 3.0",
    val targetPlatform: String = "Android Mobile",
    val graphicsQuality: String = "High",
    val templateId: String = "BLANK",
    val createdAt: Long = lastModified,
    val status: String = "Ready",
    val schemaVersion: Int = 1,
)

enum class NewsCategory(val displayName: String, val badgeCode: String) {
    NEW_FEATURES("New Features", "FEATURE"),
    ENGINE_UPDATES("Engine Updates", "UPDATE"),
    DEVELOPMENT_NEWS("Development News", "DEV NEWS"),
    BUG_FIXES("Bug Fixes", "BUG FIX"),
    PERFORMANCE_IMPROVEMENTS("Performance Improvements", "PERF"),
    NEW_TOOLS("New Tools", "TOOLS"),
    TUTORIALS("Tutorials", "TUTORIAL"),
    COMMUNITY_NEWS("Community News", "COMMUNITY"),
}

enum class NewsSourceType(val label: String) {
    LOCAL("Local"),
    SAMPLE("Demo Sample"),
    FIREBASE("Firebase"),
}

data class NewsItemUi(
    val id: String,
    val title: String,
    val description: String,
    val date: String,
    val tag: String = "UPDATE",
    val category: NewsCategory = NewsCategory.ENGINE_UPDATES,
    val fullContent: String = description,
    val publishedAtMillis: Long = System.currentTimeMillis(),
    val imageSource: String = "preset:rendering",
    val isSample: Boolean = false,
    val author: String = "ASTA Engine Team",
    val sourceType: NewsSourceType = if (isSample) NewsSourceType.SAMPLE else NewsSourceType.LOCAL,
    val remoteDocumentId: String? = null,
    val storagePath: String? = null,
    val engineVersion: String? = null,
)

data class EngineReleaseNoteUi(
    val id: String,
    val version: String,
    val versionCode: Int,
    val title: String,
    val summary: String,
    val highlights: List<String> = emptyList(),
    val releaseDate: String,
    val imageSource: String = "preset:rendering",
    val downloadSizeLabel: String = "",
    val channel: String = "Production",
    val isLatest: Boolean = false,
    val sourceLabel: String = "Built-in Archive",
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
    val sampleId: String? = null,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val sourceUrl: String = "",
    val filePath: String = "",
    val errorMessage: String? = null,
    val isPaused: Boolean = false,
)

enum class LauncherNotificationType {
    NEWS,
    ENGINE_UPDATE,
    DOWNLOAD_COMPLETED,
    NEW_FEATURE,
    SYSTEM,
}

data class LauncherNotificationUi(
    val id: String,
    val title: String,
    val message: String,
    val type: LauncherNotificationType,
    val timestampMillis: Long = System.currentTimeMillis(),
)

enum class SettingsSection(val title: String) {
    GENERAL("General"),
    DOWNLOADS("Downloads"),
    INSTALL_LOCATIONS("Install Locations"),
    PROJECTS("Projects"),
    ENGINE_UPDATES("Engine Updates"),
    NOTIFICATIONS("Notifications"),
    ABOUT("About"),
}

data class LauncherSettingsUi(
    // Preserved legacy fields
    val language: String = "English (US)",
    val theme: String = "ASTA Dark",
    val projectSavePath: String = "Internal/projects",
    val performanceMode: String = "Balanced (60 FPS)",
    val raycastPreviewEnabled: Boolean = true,
    // General
    val startOnStartup: Boolean = false,
    val minimizeToTray: Boolean = false,
    val enableNotifications: Boolean = true,
    val showNewsAndAnnouncements: Boolean = true,
    val confirmBeforeExiting: Boolean = true,
    // Downloads
    val defaultDownloadLocation: String = "Internal/samples/downloads",
    val defaultDownloadTreeUri: String = "",
    val downloadSpeedLimit: String = "Unlimited",
    val showDownloadNotifications: Boolean = true,
    val autoResumeInterruptedDownloads: Boolean = true,
    // Install Locations
    val engineInstallDir: String = "Internal/engine/ASTA_0.6.5",
    val engineInstallTreeUri: String = "",
    val additionalInstallLocations: List<String> = listOf("Internal/samples/extracted"),
    // Projects
    val projectSaveTreeUri: String = "",
    val autoSaveProjectInfo: Boolean = true,
    val showRecentProjects: Boolean = true,
    val confirmBeforeDeletingProjects: Boolean = true,
    // Engine Updates
    val autoCheckUpdates: Boolean = true,
    val autoEngineUpdates: Boolean = false,
    val notifyWhenUpdatesAvailable: Boolean = true,
    val lastUpdateCheckTimestamp: Long = 0L,
    val lastUpdateCheckMessage: String = "Up to date (local build · no remote update feed configured)",
    // Notifications
    val notifyNews: Boolean = true,
    val notifyEngineUpdates: Boolean = true,
    val notifyDownloadCompleted: Boolean = true,
    val notifyNewFeatures: Boolean = true,
)
