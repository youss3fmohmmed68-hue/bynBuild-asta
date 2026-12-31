package com.example

import com.example.engine.LauncherSettingsUi
import com.example.engine.SettingsRepository
import com.example.engine.SettingsSection
import com.example.ui.EditorViewModel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import kotlin.io.path.createTempDirectory

@RunWith(RobolectricTestRunner::class)
class SettingsRepositoryTest {

    @Test
    fun allSevenSettingsSectionsExist() {
        assertEquals(
            listOf(
                SettingsSection.GENERAL,
                SettingsSection.DOWNLOADS,
                SettingsSection.INSTALL_LOCATIONS,
                SettingsSection.PROJECTS,
                SettingsSection.ENGINE_UPDATES,
                SettingsSection.NOTIFICATIONS,
                SettingsSection.ABOUT,
            ),
            SettingsSection.entries,
        )
    }

    @Test
    fun saveAndReloadPersistsAllSettingsAcrossRestarts() = runTest {
        val tempDir: File = createTempDirectory("asta_settings_test").toFile()
        try {
            val repo = SettingsRepository(filesDir = tempDir)
            val custom = LauncherSettingsUi(
                language = "العربية (Arabic)",
                projectSavePath = "Documents/AstaProjects",
                raycastPreviewEnabled = false,
                startOnStartup = true,
                minimizeToTray = false,
                enableNotifications = false,
                showNewsAndAnnouncements = false,
                confirmBeforeExiting = false,
                defaultDownloadLocation = "Downloads/Asta",
                downloadSpeedLimit = "20 MB/s",
                showDownloadNotifications = false,
                autoResumeInterruptedDownloads = false,
                engineInstallDir = "Storage/ASTA_0.6.5",
                additionalInstallLocations = listOf("SDCard/AstaLib", "Documents/AstaSamples"),
                autoSaveProjectInfo = false,
                showRecentProjects = false,
                confirmBeforeDeletingProjects = false,
                autoCheckUpdates = false,
                autoEngineUpdates = true,
                notifyWhenUpdatesAvailable = false,
                lastUpdateCheckTimestamp = 1_750_000_000_000L,
                lastUpdateCheckMessage = "Checked OK",
                notifyNews = false,
                notifyEngineUpdates = false,
                notifyDownloadCompleted = false,
                notifyNewFeatures = false,
            )
            assertTrue(repo.saveSettings(custom))

            // Simulate fresh app restart with new SettingsRepository instance
            val reloaded = SettingsRepository(filesDir = tempDir).loadSettings()
            assertEquals(custom, reloaded)

            val reset = repo.resetDefaults()
            assertEquals(LauncherSettingsUi(), reset)
            assertEquals(LauncherSettingsUi(), SettingsRepository(filesDir = tempDir).loadSettings())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun downloadCacheMeasureAndClearDeletesRealFiles() = runTest {
        val filesDir: File = createTempDirectory("asta_cache_files").toFile()
        val cacheDir: File = createTempDirectory("asta_cache_tmp").toFile()
        try {
            val dlDir = File(filesDir, "samples/downloads").apply { mkdirs() }
            File(dlDir, "test_sample.zip").writeBytes(ByteArray(4096) { 1 })
            val tmpDl = File(cacheDir, "asta_downloads").apply { mkdirs() }
            File(tmpDl, "partial.tmp").writeBytes(ByteArray(1024) { 2 })

            val repo = SettingsRepository(filesDir = filesDir, cacheDir = cacheDir)
            assertEquals(5120L, repo.measureDownloadCacheBytes())

            val freed = repo.clearDownloadCache()
            assertEquals(5120L, freed)
            assertEquals(0L, repo.measureDownloadCacheBytes())
            assertEquals("5 KB", SettingsRepository.formatBytes(5120L))
        } finally {
            filesDir.deleteRecursively()
            cacheDir.deleteRecursively()
        }
    }

    @Test
    fun viewModelInstallLocationAndClearRecentProjectsWork() {
        val vm = EditorViewModel()
        assertTrue(vm.uiState.value.projects.isEmpty())
        vm.createNewProject("RecentProj", "Blank 3D Scene")
        assertTrue(vm.uiState.value.projects.isNotEmpty())

        vm.addEngineInstallLocation("Documents/ExtraAsta")
        assertTrue(vm.uiState.value.launcherSettings.additionalInstallLocations.contains("Documents/ExtraAsta"))

        vm.removeEngineInstallLocation("Documents/ExtraAsta")
        assertFalse(vm.uiState.value.launcherSettings.additionalInstallLocations.contains("Documents/ExtraAsta"))

        vm.clearRecentProjects()
        assertTrue(vm.uiState.value.projects.isEmpty())
    }
}
