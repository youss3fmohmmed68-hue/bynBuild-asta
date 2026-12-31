package com.example

import androidx.compose.ui.unit.LayoutDirection
import com.example.engine.LauncherNotificationType
import com.example.engine.ProjectItem
import com.example.engine.SettingsRepository
import com.example.ui.EditorViewModel
import com.example.ui.launcher.LauncherLocalization
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import kotlin.io.path.createTempDirectory

@RunWith(RobolectricTestRunner::class)
class SettingsFunctionalBehaviorTest {

    @Test
    fun notificationSettingsGateRealToastDispatch() {
        val vm = EditorViewModel()
        vm.dispatchLauncherNotification(LauncherNotificationType.NEWS, "Title", "Body")
        assertNotNull(vm.uiState.value.activeToastNotification)
        assertEquals(1, vm.uiState.value.notificationHistory.size)

        // Turn off only news notifications
        vm.dismissToastNotification()
        vm.updateLauncherSettings(vm.uiState.value.launcherSettings.copy(notifyNews = false))
        vm.dispatchLauncherNotification(LauncherNotificationType.NEWS, "Blocked", "Should not show")
        assertNull(vm.uiState.value.activeToastNotification)

        // Download notifications still allowed
        vm.dispatchLauncherNotification(LauncherNotificationType.DOWNLOAD_COMPLETED, "Done", "Verified")
        assertNotNull(vm.uiState.value.activeToastNotification)

        // Master switch OFF blocks everything non-forced
        vm.dismissToastNotification()
        vm.updateLauncherSettings(vm.uiState.value.launcherSettings.copy(enableNotifications = false))
        vm.dispatchLauncherNotification(LauncherNotificationType.DOWNLOAD_COMPLETED, "Blocked2", "Nope")
        assertNull(vm.uiState.value.activeToastNotification)
    }

    @Test
    fun confirmBeforeDeletingProjectsTogglesDialogVsImmediateDelete() {
        val vm = EditorViewModel()
        assertTrue(vm.uiState.value.projects.isEmpty())
        vm.createNewProject("TestDeleteProj", "Blank 3D Scene")
        val first = vm.uiState.value.projects.first()

        // Default: confirm ON -> opens dialog, project remains
        vm.requestDeleteProject(first)
        assertEquals(first.id, vm.uiState.value.deletingProject?.id)
        assertTrue(vm.uiState.value.projects.any { it.id == first.id })
        vm.setDeletingProject(null)

        // Turn confirm OFF -> deletes immediately without dialog
        vm.updateLauncherSettings(vm.uiState.value.launcherSettings.copy(confirmBeforeDeletingProjects = false))
        vm.requestDeleteProject(first)
        assertNull(vm.uiState.value.deletingProject)
        assertFalse(vm.uiState.value.projects.any { it.id == first.id })
    }

    @Test
    fun confirmBeforeExitingTogglesDialogVsImmediateExit() {
        val vm = EditorViewModel()
        var exited = false

        // Default: confirm ON -> shows dialog
        vm.requestExitLauncher { exited = true }
        assertTrue(vm.uiState.value.showExitConfirmationDialog)
        assertFalse(exited)
        vm.dismissExitConfirmation()

        // Turn confirm OFF -> exits immediately
        vm.updateLauncherSettings(vm.uiState.value.launcherSettings.copy(confirmBeforeExiting = false))
        vm.requestExitLauncher { exited = true }
        assertFalse(vm.uiState.value.showExitConfirmationDialog)
        assertTrue(exited)
    }

    @Test
    fun speedLimitThrottlesTransferDelayProportionally() {
        assertTrue(SettingsRepository.speedLimitDelayMs("Unlimited") < SettingsRepository.speedLimitDelayMs("10 MB/s"))
        assertTrue(SettingsRepository.speedLimitDelayMs("10 MB/s") < SettingsRepository.speedLimitDelayMs("2 MB/s"))
    }

    @Test
    fun localizationSwitchesArabicRtlAndLabels() {
        val ar = LauncherLocalization.forLanguage("العربية (Arabic)")
        assertEquals(LayoutDirection.Rtl, ar.layoutDirection)
        assertEquals("الإعدادات", ar.settings)

        val en = LauncherLocalization.forLanguage("English (US)")
        assertEquals(LayoutDirection.Ltr, en.layoutDirection)
        assertEquals("Settings", en.settings)
    }

    @Test
    fun projectsJsonPersistenceRoundTripsForAutoSave() = runTest {
        val tempDir: File = createTempDirectory("asta_proj_persist").toFile()
        try {
            val repo = SettingsRepository(filesDir = tempDir)
            val saved = listOf(
                ProjectItem("id_1", "SavedLevel", "Internal/projects/SavedLevel.asta", "ASTA 0.6.5"),
            )
            assertTrue(repo.saveProjects(saved))
            val loaded = SettingsRepository(filesDir = tempDir).loadProjects()
            assertEquals(1, loaded?.size)
            assertEquals("SavedLevel", loaded?.first()?.name)
        } finally {
            tempDir.deleteRecursively()
        }
    }
    @Test
    fun systemNotificationDispatcherReceivesAllowedAlertsAndMapsChannels() {
        assertEquals(
            com.example.engine.AstaNotificationManager.CHANNEL_DOWNLOADS,
            com.example.engine.AstaNotificationManager.channelIdForType(LauncherNotificationType.DOWNLOAD_COMPLETED),
        )
        assertEquals(
            com.example.engine.AstaNotificationManager.CHANNEL_UPDATES,
            com.example.engine.AstaNotificationManager.channelIdForType(LauncherNotificationType.ENGINE_UPDATE),
        )
        assertEquals(
            com.example.engine.AstaNotificationManager.CHANNEL_NEWS,
            com.example.engine.AstaNotificationManager.channelIdForType(LauncherNotificationType.NEWS),
        )
        assertEquals(
            com.example.engine.AstaNotificationManager.CHANNEL_FEATURES,
            com.example.engine.AstaNotificationManager.channelIdForType(LauncherNotificationType.NEW_FEATURE),
        )

        val delivered = mutableListOf<LauncherNotificationType>()
        val vm = EditorViewModel()
        vm.attachSystemNotificationDispatcher { notif ->
            delivered.add(notif.type)
            true
        }

        vm.dispatchLauncherNotification(LauncherNotificationType.DOWNLOAD_COMPLETED, "Done", "Saved")
        assertEquals(listOf(LauncherNotificationType.DOWNLOAD_COMPLETED), delivered)

        vm.updateLauncherSettings(vm.uiState.value.launcherSettings.copy(notifyDownloadCompleted = false))
        vm.dispatchLauncherNotification(LauncherNotificationType.DOWNLOAD_COMPLETED, "Blocked", "Nope")
        assertEquals(1, delivered.size)
    }
}
