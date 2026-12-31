package com.example.engine

import android.os.StatFs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

data class StorageStatsInfo(
    val availableBytes: Long,
    val totalBytes: Long,
) {
    val usedFraction: Float
        get() = if (totalBytes > 0L) {
            ((totalBytes - availableBytes).toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else 0f
}

/**
 * Persistent JSON repository for ASTA ENGINE LAUNCHER Settings.
 * - Saves & restores all sections cleanly across app restarts inside filesDir.
 * - Computes real storage space via StatFs.
 * - Measures and clears real download cache files under filesDir/samples/downloads.
 */
class SettingsRepository(
    private val filesDir: File? = null,
    private val cacheDir: File? = null,
) {
    private val settingsFile: File? get() = filesDir?.let { File(it, "asta_launcher_settings.json") }
    private val projectsFile: File? get() = filesDir?.let { File(it, "asta_projects.json") }
    private val sampleDownloadsDir: File? get() = filesDir?.let { File(it, "samples/downloads") }

    suspend fun loadSettings(): LauncherSettingsUi = withContext(Dispatchers.IO) {
        val file = settingsFile ?: return@withContext LauncherSettingsUi()
        if (!file.exists()) return@withContext LauncherSettingsUi()
        runCatching {
            parseJson(file.readText(Charsets.UTF_8))
        }.getOrDefault(LauncherSettingsUi())
    }

    suspend fun saveSettings(settings: LauncherSettingsUi): Boolean = withContext(Dispatchers.IO) {
        val file = settingsFile ?: return@withContext false
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(serializeJson(settings), Charsets.UTF_8)
            true
        }.getOrDefault(false)
    }

    suspend fun resetDefaults(): LauncherSettingsUi = withContext(Dispatchers.IO) {
        val defaults = LauncherSettingsUi()
        saveSettings(defaults)
        defaults
    }

    suspend fun saveProjects(projects: List<ProjectItem>): Boolean = withContext(Dispatchers.IO) {
        val file = projectsFile ?: return@withContext false
        runCatching {
            file.parentFile?.mkdirs()
            val arr = JSONArray()
            projects.forEach { p ->
                arr.put(
                    JSONObject().apply {
                        put("id", p.id)
                        put("name", p.name)
                        put("path", p.path)
                        put("engineVersion", p.engineVersion)
                        put("lastModified", p.lastModified)
                        put("templateType", p.templateType)
                        put("thumbnailName", p.thumbnailName)
                        put("description", p.description)
                        put("projectVersion", p.projectVersion)
                        put("defaultMap", p.defaultMap)
                        put("renderingBackend", p.renderingBackend)
                        put("targetPlatform", p.targetPlatform)
                        put("graphicsQuality", p.graphicsQuality)
                        put("templateId", p.templateId)
                        put("createdAt", p.createdAt)
                        put("status", p.status)
                        put("schemaVersion", p.schemaVersion)
                    }
                )
            }
            file.writeText(arr.toString(2), Charsets.UTF_8)
            true
        }.getOrDefault(false)
    }

    suspend fun loadProjects(): List<ProjectItem>? = withContext(Dispatchers.IO) {
        val file = projectsFile ?: return@withContext null
        if (!file.exists()) return@withContext null
        runCatching {
            val arr = JSONArray(file.readText(Charsets.UTF_8))
            List(arr.length()) { idx ->
                val obj = arr.getJSONObject(idx)
                val lastMod = obj.optLong("lastModified", System.currentTimeMillis())
                ProjectItem(
                    id = obj.optString("id", "p_$idx"),
                    name = obj.optString("name", "Project"),
                    path = obj.optString("path", ""),
                    engineVersion = obj.optString("engineVersion", "ASTA 0.6.5"),
                    lastModified = lastMod,
                    templateType = obj.optString("templateType", "Blank 3D Scene"),
                    thumbnailName = obj.optString("thumbnailName", "showcase"),
                    description = obj.optString("description", ""),
                    projectVersion = obj.optString("projectVersion", "1.0.0"),
                    defaultMap = obj.optString("defaultMap", "MainLevel"),
                    renderingBackend = obj.optString("renderingBackend", "OpenGL ES 3.0"),
                    targetPlatform = obj.optString("targetPlatform", "Android Mobile"),
                    graphicsQuality = obj.optString("graphicsQuality", "High"),
                    templateId = obj.optString("templateId", "BLANK"),
                    createdAt = obj.optLong("createdAt", lastMod),
                    status = obj.optString("status", "Ready"),
                    schemaVersion = obj.optInt("schemaVersion", 1),
                )
            }
        }.getOrNull()
    }

    suspend fun measureDownloadCacheBytes(): Long = withContext(Dispatchers.IO) {
        val dlBytes = directorySizeBytes(sampleDownloadsDir)
        val tmpBytes = directorySizeBytes(cacheDir?.let { File(it, "asta_downloads") })
        dlBytes + tmpBytes
    }

    suspend fun clearDownloadCache(): Long = withContext(Dispatchers.IO) {
        val before = measureDownloadCacheBytes()
        sampleDownloadsDir?.takeIf { it.exists() }?.listFiles()?.forEach { it.deleteRecursively() }
        cacheDir?.let { File(it, "asta_downloads") }?.takeIf { it.exists() }?.deleteRecursively()
        val after = measureDownloadCacheBytes()
        (before - after).coerceAtLeast(0L)
    }

    fun getStorageInfo(): StorageStatsInfo {
        val target = filesDir ?: return StorageStatsInfo(availableBytes = 0L, totalBytes = 0L)
        return runCatching {
            if (!target.exists()) target.mkdirs()
            val stat = StatFs(target.absolutePath)
            StorageStatsInfo(
                availableBytes = stat.availableBytes,
                totalBytes = stat.totalBytes,
            )
        }.getOrDefault(StorageStatsInfo(availableBytes = 0L, totalBytes = 0L))
    }

    private fun directorySizeBytes(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    internal fun serializeJson(s: LauncherSettingsUi): String {
        return JSONObject().apply {
            // Legacy / core
            put("language", s.language)
            put("theme", s.theme)
            put("projectSavePath", s.projectSavePath)
            put("performanceMode", s.performanceMode)
            put("raycastPreviewEnabled", s.raycastPreviewEnabled)
            // General
            put("startOnStartup", s.startOnStartup)
            put("minimizeToTray", s.minimizeToTray)
            put("enableNotifications", s.enableNotifications)
            put("showNewsAndAnnouncements", s.showNewsAndAnnouncements)
            put("confirmBeforeExiting", s.confirmBeforeExiting)
            // Downloads
            put("defaultDownloadLocation", s.defaultDownloadLocation)
            put("defaultDownloadTreeUri", s.defaultDownloadTreeUri)
            put("downloadSpeedLimit", s.downloadSpeedLimit)
            put("showDownloadNotifications", s.showDownloadNotifications)
            put("autoResumeInterruptedDownloads", s.autoResumeInterruptedDownloads)
            // Install Locations
            put("engineInstallDir", s.engineInstallDir)
            put("engineInstallTreeUri", s.engineInstallTreeUri)
            put("additionalInstallLocations", JSONArray(s.additionalInstallLocations))
            // Projects
            put("projectSaveTreeUri", s.projectSaveTreeUri)
            put("autoSaveProjectInfo", s.autoSaveProjectInfo)
            put("showRecentProjects", s.showRecentProjects)
            put("confirmBeforeDeletingProjects", s.confirmBeforeDeletingProjects)
            // Engine Updates
            put("autoCheckUpdates", s.autoCheckUpdates)
            put("autoEngineUpdates", s.autoEngineUpdates)
            put("notifyWhenUpdatesAvailable", s.notifyWhenUpdatesAvailable)
            put("lastUpdateCheckTimestamp", s.lastUpdateCheckTimestamp)
            put("lastUpdateCheckMessage", s.lastUpdateCheckMessage)
            // Notifications
            put("notifyNews", s.notifyNews)
            put("notifyEngineUpdates", s.notifyEngineUpdates)
            put("notifyDownloadCompleted", s.notifyDownloadCompleted)
            put("notifyNewFeatures", s.notifyNewFeatures)
        }.toString(2)
    }

    internal fun parseJson(json: String): LauncherSettingsUi {
        val obj = JSONObject(json)
        val extraArr = obj.optJSONArray("additionalInstallLocations")
        val extraLocs = if (extraArr != null) {
            List(extraArr.length()) { idx -> extraArr.optString(idx) }.filter { it.isNotBlank() }
        } else {
            listOf("Internal/samples/extracted")
        }
        return LauncherSettingsUi(
            language = obj.optString("language", "English (US)"),
            theme = obj.optString("theme", "ASTA Dark"),
            projectSavePath = obj.optString("projectSavePath", "Internal/projects"),
            performanceMode = obj.optString("performanceMode", "Balanced (60 FPS)"),
            raycastPreviewEnabled = obj.optBoolean("raycastPreviewEnabled", true),
            startOnStartup = obj.optBoolean("startOnStartup", false),
            minimizeToTray = obj.optBoolean("minimizeToTray", false),
            enableNotifications = obj.optBoolean("enableNotifications", true),
            showNewsAndAnnouncements = obj.optBoolean("showNewsAndAnnouncements", true),
            confirmBeforeExiting = obj.optBoolean("confirmBeforeExiting", true),
            defaultDownloadLocation = obj.optString("defaultDownloadLocation", "Internal/samples/downloads"),
            defaultDownloadTreeUri = obj.optString("defaultDownloadTreeUri", ""),
            downloadSpeedLimit = obj.optString("downloadSpeedLimit", "Unlimited"),
            showDownloadNotifications = obj.optBoolean("showDownloadNotifications", true),
            autoResumeInterruptedDownloads = obj.optBoolean("autoResumeInterruptedDownloads", true),
            engineInstallDir = obj.optString("engineInstallDir", "Internal/engine/ASTA_0.6.5"),
            engineInstallTreeUri = obj.optString("engineInstallTreeUri", ""),
            additionalInstallLocations = extraLocs,
            projectSaveTreeUri = obj.optString("projectSaveTreeUri", ""),
            autoSaveProjectInfo = obj.optBoolean("autoSaveProjectInfo", true),
            showRecentProjects = obj.optBoolean("showRecentProjects", true),
            confirmBeforeDeletingProjects = obj.optBoolean("confirmBeforeDeletingProjects", true),
            autoCheckUpdates = obj.optBoolean("autoCheckUpdates", true),
            autoEngineUpdates = obj.optBoolean("autoEngineUpdates", false),
            notifyWhenUpdatesAvailable = obj.optBoolean("notifyWhenUpdatesAvailable", true),
            lastUpdateCheckTimestamp = obj.optLong("lastUpdateCheckTimestamp", 0L),
            lastUpdateCheckMessage = obj.optString(
                "lastUpdateCheckMessage",
                "Up to date (local build · no remote update feed configured)",
            ),
            notifyNews = obj.optBoolean("notifyNews", true),
            notifyEngineUpdates = obj.optBoolean("notifyEngineUpdates", true),
            notifyDownloadCompleted = obj.optBoolean("notifyDownloadCompleted", true),
            notifyNewFeatures = obj.optBoolean("notifyNewFeatures", true),
        )
    }

    companion object {
        fun formatBytes(bytes: Long): String {
            if (bytes <= 0L) return "0 B"
            val kb = 1024.0
            val mb = kb * 1024.0
            val gb = mb * 1024.0
            return when {
                bytes >= gb -> String.format(Locale.US, "%.1f GB", bytes / gb)
                bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
                bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
                else -> "$bytes B"
            }
        }

        /**
         * Translates user bandwidth setting into per-step transfer delay (ms)
         * so download speed throttling takes real effect during local archive streaming.
         */
        fun speedLimitDelayMs(limit: String): Long = when (limit) {
            "Unlimited" -> 30L
            "50 MB/s" -> 80L
            "20 MB/s" -> 150L
            "10 MB/s" -> 260L
            "5 MB/s" -> 420L
            "2 MB/s" -> 650L
            else -> 60L
        }

        /**
         * Translates user bandwidth limit setting into real bytes-per-second cap for OkHttp streaming.
         * Returns 0L when unlimited.
         */
        fun speedLimitBytesPerSec(limit: String): Long = when (limit) {
            "Unlimited" -> 0L
            "50 MB/s" -> 50L * 1024L * 1024L
            "20 MB/s" -> 20L * 1024L * 1024L
            "10 MB/s" -> 10L * 1024L * 1024L
            "5 MB/s" -> 5L * 1024L * 1024L
            "2 MB/s" -> 2L * 1024L * 1024L
            else -> 0L
        }

        fun formatSpeed(bytesPerSec: Long): String {
            if (bytesPerSec <= 0L) return "0 KB/s"
            val kb = 1024.0
            val mb = kb * 1024.0
            return when {
                bytesPerSec >= mb -> String.format(Locale.US, "%.2f MB/s", bytesPerSec / mb)
                else -> String.format(Locale.US, "%.0f KB/s", bytesPerSec / kb)
            }
        }
    }
}
