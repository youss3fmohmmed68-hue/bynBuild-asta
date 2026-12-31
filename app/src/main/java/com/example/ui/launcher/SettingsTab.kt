package com.example.ui.launcher

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.BuildConfig
import com.example.engine.AstaNotificationManager
import com.example.engine.CURRENT_ASTA_ENGINE_VERSION
import com.example.engine.EditorUiState
import com.example.engine.LauncherSettingsUi
import com.example.engine.SettingsRepository
import com.example.engine.SettingsSection
import com.example.engine.formatNewsDate
import com.example.ui.EditorViewModel

private enum class FolderPickTarget {
    DOWNLOAD_FOLDER,
    ENGINE_INSTALL_DIR,
    ADD_INSTALL_LOCATION,
    PROJECT_DIRECTORY,
}

@Composable
fun SettingsTab(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
) {
    val context = LocalContext.current
    val settings = uiState.launcherSettings
    val activeSection = uiState.activeSettingsSection
    val strings = remember(settings.language) { LauncherLocalization.forLanguage(settings.language) }

    var pendingPickTarget by remember { mutableStateOf<FolderPickTarget?>(null) }
    var showClearRecentDialog by remember { mutableStateOf(false) }
    var showResetDefaultsDialog by remember { mutableStateOf(false) }
    var showLicenseDialog by remember { mutableStateOf(false) }
    var showClearCacheDialog by remember { mutableStateOf(false) }

    // Refresh real storage & cache statistics when opening Settings
    LaunchedEffect(Unit) {
        viewModel.refreshSettingsStorageStats()
    }

    // Zero-permission Android Storage Access Framework (SAF) folder picker
    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri: Uri? ->
        val target = pendingPickTarget
        pendingPickTarget = null
        if (uri != null && target != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            val displayPath = formatPickedFolderLabel(uri)
            val uriStr = uri.toString()
            when (target) {
                FolderPickTarget.DOWNLOAD_FOLDER -> viewModel.updateLauncherSettings(
                    settings.copy(defaultDownloadLocation = displayPath, defaultDownloadTreeUri = uriStr)
                )
                FolderPickTarget.ENGINE_INSTALL_DIR -> viewModel.updateLauncherSettings(
                    settings.copy(engineInstallDir = displayPath, engineInstallTreeUri = uriStr)
                )
                FolderPickTarget.ADD_INSTALL_LOCATION -> viewModel.addEngineInstallLocation(displayPath)
                FolderPickTarget.PROJECT_DIRECTORY -> viewModel.updateLauncherSettings(
                    settings.copy(projectSavePath = displayPath, projectSaveTreeUri = uriStr)
                )
            }
        }
    }

    fun launchFolderPicker(target: FolderPickTarget) {
        pendingPickTarget = target
        runCatching {
            folderPicker.launch(null)
        }.onFailure {
            pendingPickTarget = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EpicContentBg),
    ) {
        // Top Settings Header matching Unreal Launcher aesthetic
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF1A1A1A))
                .padding(horizontal = 32.dp, vertical = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = strings.settingsTitle,
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                )
                Surface(
                    shape = RoundedCornerShape(3.dp),
                    color = Color(0xFF1E2B22),
                    modifier = Modifier.border(0.75.dp, EpicOnlineGreen, RoundedCornerShape(3.dp)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(Icons.Outlined.CheckCircle, null, tint = EpicOnlineGreen, modifier = Modifier.size(12.dp))
                        Text(strings.autoSaved, color = EpicOnlineGreen, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            OutlinedButton(
                onClick = { showResetDefaultsDialog = true },
                shape = RoundedCornerShape(3.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                modifier = Modifier.height(36.dp).testTag("settings_reset_defaults_button"),
            ) {
                Icon(Icons.Outlined.Refresh, null, tint = EpicTextPrimary, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text(strings.resetDefaults, color = EpicTextPrimary, fontSize = 12.sp)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(EpicDivider))

        // Two-Column Epic/Unreal Launcher Settings Body
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            // Left Section Rail
            Column(
                modifier = Modifier
                    .width(214.dp)
                    .fillMaxHeight()
                    .background(Color(0xFF151515))
                    .padding(vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                SettingsSection.entries.forEach { section ->
                    val active = activeSection == section
                    val icon = sectionIcon(section)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .background(if (active) Color(0xFF232323) else Color.Transparent)
                            .clickable { viewModel.setActiveSettingsSection(section) }
                            .testTag("settings_nav_${section.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .background(if (active) EpicGold else Color.Transparent)
                        )
                        Spacer(Modifier.width(18.dp))
                        Icon(
                            imageVector = icon,
                            contentDescription = section.title,
                            tint = if (active) EpicGold else EpicTextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = strings.sectionLabels[section] ?: section.title,
                            color = if (active) Color.White else EpicTextSecondary,
                            fontSize = 13.5.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                        )
                    }
                }
            }
            Box(Modifier.width(1.dp).fillMaxHeight().background(EpicDivider))

            // Right Content Panel
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 36.dp, vertical = 26.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 860.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    when (activeSection) {
                        SettingsSection.GENERAL -> GeneralSettingsContent(
                            uiState = uiState,
                            settings = settings,
                            onChange = { viewModel.updateLauncherSettings(it) },
                            onGoogleSignIn = { viewModel.signInWithGoogle(context) },
                            onGoogleSignOut = { viewModel.signOutFromCloud(context) },
                            onSyncCloudNow = { viewModel.syncNewsFromFirebase() },
                        )
                        SettingsSection.DOWNLOADS -> DownloadsSettingsContent(
                            settings = settings,
                            cacheBytes = uiState.downloadCacheBytes,
                            onChange = { viewModel.updateLauncherSettings(it) },
                            onBrowseDownloadFolder = { launchFolderPicker(FolderPickTarget.DOWNLOAD_FOLDER) },
                            onClearCacheClicked = { showClearCacheDialog = true },
                        )
                        SettingsSection.INSTALL_LOCATIONS -> InstallLocationsSettingsContent(
                            settings = settings,
                            storageStats = uiState.storageStats,
                            onBrowsePrimaryDir = { launchFolderPicker(FolderPickTarget.ENGINE_INSTALL_DIR) },
                            onAddLocation = { launchFolderPicker(FolderPickTarget.ADD_INSTALL_LOCATION) },
                            onRemoveLocation = { viewModel.removeEngineInstallLocation(it) },
                        )
                        SettingsSection.PROJECTS -> ProjectsSettingsContent(
                            settings = settings,
                            recentProjectCount = uiState.projects.size,
                            onChange = { viewModel.updateLauncherSettings(it) },
                            onBrowseProjectDir = { launchFolderPicker(FolderPickTarget.PROJECT_DIRECTORY) },
                            onClearRecentClicked = { showClearRecentDialog = true },
                        )
                        SettingsSection.ENGINE_UPDATES -> EngineUpdatesSettingsContent(
                            uiState = uiState,
                            settings = settings,
                            isChecking = uiState.isCheckingEngineUpdates,
                            onChange = { viewModel.updateLauncherSettings(it) },
                            onCheckUpdates = { viewModel.checkForEngineUpdates() },
                        )
                        SettingsSection.NOTIFICATIONS -> NotificationsSettingsContent(
                            settings = settings,
                            historyCount = uiState.notificationHistory.size,
                            testButtonLabel = strings.testNotification,
                            onChange = { viewModel.updateLauncherSettings(it) },
                            onSendTest = { viewModel.sendTestNotification() },
                        )
                        SettingsSection.ABOUT -> AboutSettingsContent(
                            onShowLicense = { showLicenseDialog = true },
                            onOpenWebsite = {
                                val opened = runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse("https://astaengine.dev"))
                                    )
                                }.isSuccess
                                if (!opened) {
                                    viewModel.dispatchLauncherNotification(
                                        type = com.example.engine.LauncherNotificationType.SYSTEM,
                                        title = "Official Website",
                                        message = "No browser available to open https://astaengine.dev",
                                        forceShow = true,
                                    )
                                }
                            },
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showClearRecentDialog) {
        SettingsConfirmDialog(
            title = "Clear Recent Projects?",
            message = "This removes all shortcuts from your Recent Projects list in the launcher. Saved scene files on disk remain untouched.",
            confirmLabel = "Clear List",
            destructive = true,
            onConfirm = {
                viewModel.clearRecentProjects()
                showClearRecentDialog = false
            },
            onDismiss = { showClearRecentDialog = false },
        )
    }

    if (showClearCacheDialog) {
        SettingsConfirmDialog(
            title = "Clear Download Cache?",
            message = "Removes ${SettingsRepository.formatBytes(uiState.downloadCacheBytes)} of cached sample archives and temporary download files.",
            confirmLabel = "Clear Cache",
            destructive = true,
            onConfirm = {
                viewModel.clearLauncherDownloadCache()
                showClearCacheDialog = false
            },
            onDismiss = { showClearCacheDialog = false },
        )
    }

    if (showResetDefaultsDialog) {
        SettingsConfirmDialog(
            title = "Reset Settings to Defaults?",
            message = "Restores all launcher preferences (General, Downloads, Projects, Updates, and Notifications) to their default values.",
            confirmLabel = "Reset",
            destructive = false,
            onConfirm = {
                viewModel.resetLauncherSettings()
                showResetDefaultsDialog = false
            },
            onDismiss = { showResetDefaultsDialog = false },
        )
    }

    if (showLicenseDialog) {
        AlertDialog(
            onDismissRequest = { showLicenseDialog = false },
            containerColor = Color(0xFF232323),
            title = { Text("License Information", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "ASTA ENGINE Launcher & Editor (${CURRENT_ASTA_ENGINE_VERSION})\n\n" +
                        "Core Runtime: C++17 / OpenGL ES 3.0 / Android NDK\n" +
                        "UI Framework: Jetpack Compose & Material 3 (Apache 2.0)\n" +
                        "Image Loading: Coil Compose (Apache 2.0)\n" +
                        "All project assets and user scenes remain the property of their respective creators.",
                    color = EpicTextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            },
            confirmButton = {
                Button(
                    onClick = { showLicenseDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = EpicGold),
                    shape = RoundedCornerShape(3.dp),
                ) {
                    Text("Close", color = Color(0xFF141414), fontWeight = FontWeight.Bold)
                }
            },
        )
    }
}

private fun sectionIcon(section: SettingsSection): ImageVector = when (section) {
    SettingsSection.GENERAL -> Icons.Outlined.Settings
    SettingsSection.DOWNLOADS -> Icons.Outlined.Download
    SettingsSection.INSTALL_LOCATIONS -> Icons.Outlined.Storage
    SettingsSection.PROJECTS -> Icons.Outlined.Folder
    SettingsSection.ENGINE_UPDATES -> Icons.Outlined.SystemUpdate
    SettingsSection.NOTIFICATIONS -> Icons.Outlined.Notifications
    SettingsSection.ABOUT -> Icons.Outlined.Info
}

private fun formatPickedFolderLabel(uri: Uri): String {
    val raw = uri.lastPathSegment ?: uri.toString()
    return raw.substringAfter("primary:", raw)
        .replace("%2F", "/")
        .replace("%20", " ")
        .ifBlank { uri.toString() }
}

@Composable
private fun GeneralSettingsContent(
    uiState: EditorUiState,
    settings: LauncherSettingsUi,
    onChange: (LauncherSettingsUi) -> Unit,
    onGoogleSignIn: () -> Unit,
    onGoogleSignOut: () -> Unit,
    onSyncCloudNow: () -> Unit,
) {
    SettingsSectionHeader(
        title = "ASTA ENGINE CLOUD ACCOUNT",
        subtitle = "Sign in with Google via Jetpack Credential Manager to sync News (Firestore), cover art (Firebase Storage), and Remote Config.",
    )
    SettingsCardContainer {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = if (uiState.firebaseSignedIn) {
                        "${uiState.firebaseUserName} (${uiState.firebaseUserEmail.ifBlank { "Google Account" }})"
                    } else {
                        "Not signed in to ASTA Cloud"
                    },
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = when {
                        uiState.cloudErrorMessage != null -> uiState.cloudErrorMessage
                        uiState.firebaseSignedIn && uiState.isNetworkOnline -> "Connected · Auth, Firestore, Storage & Remote Config active"
                        uiState.firebaseSignedIn -> "Signed in (Offline · Using local cached Cloud data)"
                        else -> "Sign in with Google to publish and sync Cloud news across devices."
                    },
                    color = if (uiState.cloudErrorMessage != null) Color(0xFFFF8A7A) else EpicTextSecondary,
                    fontSize = 12.sp,
                )
            }
            Spacer(Modifier.width(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onSyncCloudNow,
                    shape = RoundedCornerShape(3.dp),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("setting_sync_cloud_button"),
                ) {
                    Text("Sync", color = EpicTextPrimary, fontSize = 12.sp)
                }
                if (uiState.firebaseSignedIn) {
                    OutlinedButton(
                        onClick = onGoogleSignOut,
                        shape = RoundedCornerShape(3.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("setting_google_signout_button"),
                    ) {
                        Text("Sign Out", color = Color(0xFFFF8A7A), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(
                        onClick = onGoogleSignIn,
                        enabled = !uiState.isAuthenticatingCloud,
                        colors = ButtonDefaults.buttonColors(containerColor = EpicGold),
                        shape = RoundedCornerShape(3.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("setting_google_signin_button"),
                    ) {
                        Text(
                            text = if (uiState.isAuthenticatingCloud) "Signing in..." else "Sign in with Google",
                            color = Color(0xFF141414),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }

    SettingsSectionHeader(
        title = "GENERAL",
        subtitle = "Control launcher startup behavior, language, interface preferences, and notifications.",
    )
    SettingsCardContainer {
        SettingToggleRow(
            title = "Start ASTA on device startup",
            description = "Saved preference for launching automatically. Note: Android restricts silent background auto-start for user-installed apps.",
            checked = settings.startOnStartup,
            badgeText = "OS Restricted",
            onCheckedChange = { onChange(settings.copy(startOnStartup = it)) },
            testTag = "setting_start_on_startup",
        )
        SettingsDivider()
        SettingToggleRow(
            title = "Minimize to system tray",
            description = "Keep launcher running in a desktop system tray when closing the window. Not supported on Android.",
            checked = false,
            enabled = false,
            badgeText = "Desktop Only",
            onCheckedChange = {},
            testTag = "setting_minimize_to_tray",
        )
        SettingsDivider()
        SettingToggleRow(
            title = "Enable notifications",
            description = "Master switch controlling alerts across news, updates, and completed downloads.",
            checked = settings.enableNotifications,
            onCheckedChange = { onChange(settings.copy(enableNotifications = it)) },
            testTag = "setting_enable_notifications",
        )
        SettingsDivider()
        SettingToggleRow(
            title = "Show news and announcements",
            description = "Display Engine News & Updates highlights inside the launcher News tab.",
            checked = settings.showNewsAndAnnouncements,
            onCheckedChange = { onChange(settings.copy(showNewsAndAnnouncements = it)) },
            testTag = "setting_show_news",
        )
        SettingsDivider()
        SettingToggleRow(
            title = "Confirm before exiting",
            description = "Prompt for confirmation before leaving the launcher or closing an active session.",
            checked = settings.confirmBeforeExiting,
            onCheckedChange = { onChange(settings.copy(confirmBeforeExiting = it)) },
            testTag = "setting_confirm_exit",
        )
        SettingsDivider()
        SettingDropdownRow(
            title = "Language",
            description = "Choose the display language preference for ASTA ENGINE LAUNCHER.",
            selectedValue = settings.language,
            options = listOf("English (US)", "العربية (Arabic)", "Français", "Deutsch", "Español"),
            onSelect = { onChange(settings.copy(language = it)) },
            testTag = "setting_language_dropdown",
        )
        SettingsDivider()
        SettingDropdownRow(
            title = "Performance Mode",
            description = "Target frame-pacing profile for launcher previews and editor viewport.",
            selectedValue = settings.performanceMode,
            options = listOf("Battery Saver (30 FPS)", "Balanced (60 FPS)", "High Performance (Max FPS)"),
            onSelect = { onChange(settings.copy(performanceMode = it)) },
            testTag = "setting_performance_mode_dropdown",
        )
        SettingsDivider()
        SettingToggleRow(
            title = "Raycast wireframe gizmo preview",
            description = "Show raycast preview lines when selecting and manipulating actors inside the editor viewport.",
            checked = settings.raycastPreviewEnabled,
            onCheckedChange = { onChange(settings.copy(raycastPreviewEnabled = it)) },
            testTag = "setting_raycast_preview",
        )
    }
}

@Composable
private fun DownloadsSettingsContent(
    settings: LauncherSettingsUi,
    cacheBytes: Long,
    onChange: (LauncherSettingsUi) -> Unit,
    onBrowseDownloadFolder: () -> Unit,
    onClearCacheClicked: () -> Unit,
) {
    SettingsSectionHeader(
        title = "DOWNLOADS",
        subtitle = "Configure download folder paths, cache management, bandwidth limits, and resume behavior.",
    )
    SettingsCardContainer {
        SettingPathBrowseRow(
            title = "Default Download Location",
            description = "Folder used to store downloaded sample archives and asset packages.",
            pathValue = settings.defaultDownloadLocation,
            buttonLabel = "Browse",
            onBrowse = onBrowseDownloadFolder,
            testTag = "setting_download_browse",
        )
        SettingsDivider()
        SettingActionRow(
            title = "Clear Download Cache",
            description = "Delete cached sample archives and temporary download files (${SettingsRepository.formatBytes(cacheBytes)} currently used).",
            buttonLabel = "Clear Cache",
            onClick = onClearCacheClicked,
            testTag = "setting_clear_download_cache",
        )
        SettingsDivider()
        SettingDropdownRow(
            title = "Limit Download Speed",
            description = "Set the maximum bandwidth allowance for package transfers.",
            selectedValue = settings.downloadSpeedLimit,
            options = listOf("Unlimited", "50 MB/s", "20 MB/s", "10 MB/s", "5 MB/s", "2 MB/s"),
            onSelect = { onChange(settings.copy(downloadSpeedLimit = it)) },
            testTag = "setting_speed_limit_dropdown",
        )
        SettingsDivider()
        SettingToggleRow(
            title = "Show download notifications",
            description = "Display status alerts when package downloads complete or encounter errors.",
            checked = settings.showDownloadNotifications,
            onCheckedChange = { onChange(settings.copy(showDownloadNotifications = it)) },
            testTag = "setting_download_notifications",
        )
        SettingsDivider()
        SettingToggleRow(
            title = "Automatically resume interrupted downloads",
            description = "Attempt to resume paused or interrupted package archives when reopening the launcher.",
            checked = settings.autoResumeInterruptedDownloads,
            onCheckedChange = { onChange(settings.copy(autoResumeInterruptedDownloads = it)) },
            testTag = "setting_auto_resume_downloads",
        )
    }
}

@Composable
private fun InstallLocationsSettingsContent(
    settings: LauncherSettingsUi,
    storageStats: com.example.engine.StorageStatsInfo,
    onBrowsePrimaryDir: () -> Unit,
    onAddLocation: () -> Unit,
    onRemoveLocation: (String) -> Unit,
) {
    SettingsSectionHeader(
        title = "INSTALL LOCATIONS",
        subtitle = "Manage engine installation directories, inspect available device storage, and review installed versions.",
    )
    SettingsCardContainer {
        SettingPathBrowseRow(
            title = "Engine Installation Directory",
            description = "Primary root directory registered for ASTA ENGINE runtime assets and templates.",
            pathValue = settings.engineInstallDir,
            buttonLabel = "Browse",
            onBrowse = onBrowsePrimaryDir,
            testTag = "setting_engine_dir_browse",
        )
        SettingsDivider()
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Additional Installation Locations", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("Register extra SAF-authorized folders for extracted samples and libraries.", color = EpicTextSecondary, fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = onAddLocation,
                    shape = RoundedCornerShape(3.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.height(34.dp).testTag("setting_add_install_location"),
                ) {
                    Icon(Icons.Outlined.Add, null, tint = EpicGold, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Add Location", color = EpicTextPrimary, fontSize = 12.sp)
                }
            }
            if (settings.additionalInstallLocations.isEmpty()) {
                Text("No extra installation locations added.", color = EpicTextMuted, fontSize = 12.sp)
            } else {
                settings.additionalInstallLocations.forEach { loc ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFF1A1A1A))
                            .border(1.dp, EpicDivider, RoundedCornerShape(4.dp))
                            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Outlined.FolderOpen, null, tint = EpicGold, modifier = Modifier.size(16.dp))
                            Text(loc, color = EpicTextPrimary, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(
                            onClick = { onRemoveLocation(loc) },
                            modifier = Modifier.testTag("setting_remove_location"),
                        ) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove location", tint = Color(0xFFFF867A), modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
        SettingsDivider()
        // Real Available Storage bar via StatFs
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Available Storage", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    text = if (storageStats.totalBytes > 0L) {
                        "${SettingsRepository.formatBytes(storageStats.availableBytes)} free of ${SettingsRepository.formatBytes(storageStats.totalBytes)}"
                    } else {
                        "Unavailable"
                    },
                    color = EpicGold,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            LinearProgressIndicator(
                progress = { storageStats.usedFraction },
                color = EpicGold,
                trackColor = EpicDivider,
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
            )
            Text("Measured directly from app internal storage via Android StatFs.", color = EpicTextMuted, fontSize = 11.sp)
        }
        SettingsDivider()
        // Installed Engine Versions
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Installed Engine Versions", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFF1B2434))
                    .border(1.dp, Color(0xFF2D4774), RoundedCornerShape(4.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("ASTA ENGINE $CURRENT_ASTA_ENGINE_VERSION", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text("OpenGL ES 3.0 · C++17 · Android NDK 28.2 · JNI", color = Color(0xFFB5C7E4), fontSize = 11.5.sp)
                }
                Surface(shape = RoundedCornerShape(3.dp), color = EpicGold) {
                    Text(
                        text = "CURRENT",
                        color = Color(0xFF141414),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ProjectsSettingsContent(
    settings: LauncherSettingsUi,
    recentProjectCount: Int,
    onChange: (LauncherSettingsUi) -> Unit,
    onBrowseProjectDir: () -> Unit,
    onClearRecentClicked: () -> Unit,
) {
    SettingsSectionHeader(
        title = "PROJECTS",
        subtitle = "Control default project paths, metadata auto-saving, recent project visibility, and deletion prompts.",
    )
    SettingsCardContainer {
        SettingPathBrowseRow(
            title = "Default Project Location",
            description = "Directory selected by default when creating new projects or cloning samples.",
            pathValue = settings.projectSavePath,
            buttonLabel = "Browse",
            onBrowse = onBrowseProjectDir,
            testTag = "setting_project_browse",
        )
        SettingsDivider()
        SettingToggleRow(
            title = "Automatically save project information",
            description = "Persist project metadata and launcher timestamps whenever projects are modified.",
            checked = settings.autoSaveProjectInfo,
            onCheckedChange = { onChange(settings.copy(autoSaveProjectInfo = it)) },
            testTag = "setting_auto_save_project",
        )
        SettingsDivider()
        SettingToggleRow(
            title = "Show recent projects",
            description = "Display recently opened projects inside the Library grid and launcher shortcuts.",
            checked = settings.showRecentProjects,
            onCheckedChange = { onChange(settings.copy(showRecentProjects = it)) },
            testTag = "setting_show_recent_projects",
        )
        SettingsDivider()
        SettingActionRow(
            title = "Clear Recent Projects",
            description = "Remove all $recentProjectCount shortcut entries from the launcher without deleting saved files.",
            buttonLabel = "Clear List",
            enabled = recentProjectCount > 0,
            onClick = onClearRecentClicked,
            testTag = "setting_clear_recent_projects",
        )
        SettingsDivider()
        SettingToggleRow(
            title = "Confirm before deleting projects",
            description = "Show a confirmation dialog before permanently removing any project entry.",
            checked = settings.confirmBeforeDeletingProjects,
            onCheckedChange = { onChange(settings.copy(confirmBeforeDeletingProjects = it)) },
            testTag = "setting_confirm_delete_project",
        )
    }
}

@Composable
private fun EngineUpdatesSettingsContent(
    uiState: EditorUiState,
    settings: LauncherSettingsUi,
    isChecking: Boolean,
    onChange: (LauncherSettingsUi) -> Unit,
    onCheckUpdates: () -> Unit,
) {
    val rc = uiState.cloudRemoteConfig
    SettingsSectionHeader(
        title = "ENGINE UPDATES & REMOTE CONFIG",
        subtitle = "Manage Firebase Remote Config update checks, offline caching, and browse releases 0.1 through 0.11.",
    )
    SettingsCardContainer {
        SettingToggleRow(
            title = "Automatically check for updates",
            description = "Fetch ASTA ENGINE Remote Config and 0.1–0.11 release updates when online.",
            checked = settings.autoCheckUpdates,
            onCheckedChange = { onChange(settings.copy(autoCheckUpdates = it)) },
            testTag = "setting_auto_check_updates",
        )
        SettingsDivider()
        SettingToggleRow(
            title = "Automatic engine updates",
            description = "Queue compatible patch updates automatically when published to Remote Config.",
            checked = settings.autoEngineUpdates,
            onCheckedChange = { onChange(settings.copy(autoEngineUpdates = it)) },
            testTag = "setting_auto_engine_updates",
        )
        SettingsDivider()
        SettingToggleRow(
            title = "Notify when updates are available",
            description = "Show an amber badge and notification when a newer version is published.",
            checked = settings.notifyWhenUpdatesAvailable,
            onCheckedChange = { onChange(settings.copy(notifyWhenUpdatesAvailable = it)) },
            testTag = "setting_notify_updates",
        )
        SettingsDivider()
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("ASTA ENGINE 0.11 · Remote Config (${rc.releaseChannel})", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "Latest: v${rc.latestEngineVersion} (Archive 0.1–0.11: ${uiState.engineReleasesCatalog.size} releases) · ${settings.lastUpdateCheckMessage}",
                    color = EpicTextSecondary,
                    fontSize = 12.sp,
                )
                if (settings.lastUpdateCheckTimestamp > 0L) {
                    Text(
                        text = "Last checked: ${formatNewsDate(settings.lastUpdateCheckTimestamp)}",
                        color = EpicTextMuted,
                        fontSize = 11.sp,
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            Button(
                onClick = onCheckUpdates,
                enabled = !isChecking,
                colors = ButtonDefaults.buttonColors(containerColor = EpicGold),
                shape = RoundedCornerShape(3.dp),
                modifier = Modifier.heightIn(min = 48.dp).testTag("setting_check_updates_button"),
            ) {
                Icon(Icons.Outlined.Refresh, null, tint = Color(0xFF141414), modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isChecking) "Checking..." else "Check for Updates",
                    color = Color(0xFF141414),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun NotificationsSettingsContent(
    settings: LauncherSettingsUi,
    historyCount: Int,
    testButtonLabel: String,
    onChange: (LauncherSettingsUi) -> Unit,
    onSendTest: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val notifManager = remember(context) { AstaNotificationManager(context) }
    var osPermissionGranted by remember { mutableStateOf(notifManager.hasNotificationPermission()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                osPermissionGranted = notifManager.hasNotificationPermission()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        osPermissionGranted = granted || notifManager.hasNotificationPermission()
    }

    SettingsSectionHeader(
        title = "NOTIFICATIONS",
        subtitle = "Control Android OS notification permissions and choose which launcher events trigger real alerts.",
    )
    // Live Android OS Notification Permission Status Card
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = if (osPermissionGranted) Color(0xFF192B1E) else Color(0xFF2B2212),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, if (osPermissionGranted) EpicOnlineGreen else EpicAmberDot, RoundedCornerShape(4.dp)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (osPermissionGranted) "Android Notifications Allowed" else "Android Notification Permission Required",
                    color = if (osPermissionGranted) EpicOnlineGreen else EpicAmberDot,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = if (osPermissionGranted) {
                        "System channels active: Downloads, Engine Updates, News, and New Features."
                    } else {
                        "Grant notification permission to receive real status-bar alerts when downloads finish or updates arrive."
                    },
                    color = EpicTextSecondary,
                    fontSize = 11.5.sp,
                )
            }
            Spacer(Modifier.width(12.dp))
            if (osPermissionGranted) {
                OutlinedButton(
                    onClick = { AstaNotificationManager.openAppNotificationSettings(context) },
                    shape = RoundedCornerShape(3.dp),
                    modifier = Modifier.height(36.dp).testTag("setting_notification_system_settings"),
                ) {
                    Text("System Settings", color = EpicTextPrimary, fontSize = 11.5.sp)
                }
            } else {
                Button(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            AstaNotificationManager.openAppNotificationSettings(context)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EpicGold),
                    shape = RoundedCornerShape(3.dp),
                    modifier = Modifier.height(36.dp).testTag("setting_allow_notifications_button"),
                ) {
                    Text("Allow Notifications", color = Color(0xFF141414), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    if (!settings.enableNotifications) {
        Surface(
            shape = RoundedCornerShape(4.dp),
            color = Color(0xFF2B2212),
            modifier = Modifier.fillMaxWidth().border(1.dp, EpicAmberDot, RoundedCornerShape(4.dp)),
        ) {
            Text(
                text = "Master notifications are currently turned off under General Settings.",
                color = EpicAmberDot,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }
    }
    SettingsCardContainer {
        SettingToggleRow(
            title = "News notifications",
            description = "Alerts for new announcements, dev logs, and community highlights.",
            checked = settings.notifyNews,
            enabled = settings.enableNotifications,
            onCheckedChange = { onChange(settings.copy(notifyNews = it)) },
            testTag = "setting_notify_news",
        )
        SettingsDivider()
        SettingToggleRow(
            title = "Engine update notifications",
            description = "Alerts when engine patches, SDK changes, or release notes are available.",
            checked = settings.notifyEngineUpdates,
            enabled = settings.enableNotifications,
            onCheckedChange = { onChange(settings.copy(notifyEngineUpdates = it)) },
            testTag = "setting_notify_engine_updates",
        )
        SettingsDivider()
        SettingToggleRow(
            title = "Download completed notifications",
            description = "Alerts when sample downloads and direct URL transfers complete and pass SHA-256 verification.",
            checked = settings.notifyDownloadCompleted,
            enabled = settings.enableNotifications,
            onCheckedChange = { onChange(settings.copy(notifyDownloadCompleted = it)) },
            testTag = "setting_notify_download_completed",
        )
        SettingsDivider()
        SettingToggleRow(
            title = "New features notifications",
            description = "Highlights showcasing major new editor tools, rendering systems, and workflows.",
            checked = settings.notifyNewFeatures,
            enabled = settings.enableNotifications,
            onCheckedChange = { onChange(settings.copy(notifyNewFeatures = it)) },
            testTag = "setting_notify_new_features",
        )
        SettingsDivider()
        SettingActionRow(
            title = "Send Test Notification",
            description = "Delivers a real Android status-bar alert and in-app banner ($historyCount delivered this session).",
            buttonLabel = testButtonLabel,
            enabled = settings.enableNotifications && settings.notifyNewFeatures,
            onClick = {
                if (!osPermissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                onSendTest()
            },
            testTag = "setting_test_notification_button",
        )
    }
}

@Composable
private fun AboutSettingsContent(
    onShowLicense: () -> Unit,
    onOpenWebsite: () -> Unit,
) {
    SettingsSectionHeader(
        title = "ABOUT",
        subtitle = "Version details, engine architecture information, licensing, and official links.",
    )
    SettingsCardContainer {
        Row(
            modifier = Modifier.fillMaxWidth().padding(22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            AstaShieldEmblem(modifier = Modifier.size(width = 48.dp, height = 56.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("ASTA ENGINE LAUNCHER", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Professional Mobile & Tablet 3D Game Engine Workspace",
                    color = EpicTextSecondary,
                    fontSize = 12.5.sp,
                )
            }
        }
        SettingsDivider()
        SettingInfoRow("Current Version", "ASTA ENGINE $CURRENT_ASTA_ENGINE_VERSION")
        SettingsDivider()
        SettingInfoRow("Build Number", "Build ${BuildConfig.VERSION_CODE} (${BuildConfig.VERSION_NAME}) · 2026.12.31-gles3")
        SettingsDivider()
        SettingInfoRow("Engine Information", "C++17 Core · OpenGL ES 3.0 · Android NDK 28.2 · JNI · Jetpack Compose")
        SettingsDivider()
        SettingActionRow(
            title = "License Information",
            description = "Review open-source libraries, engine runtime terms, and asset ownership notices.",
            buttonLabel = "View License",
            onClick = onShowLicense,
            testTag = "setting_about_license",
        )
        SettingsDivider()
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Official Website", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("astaengine.dev", color = EpicTextSecondary, fontSize = 12.sp)
            }
            OutlinedButton(
                onClick = onOpenWebsite,
                shape = RoundedCornerShape(3.dp),
                modifier = Modifier.height(36.dp).testTag("setting_about_website"),
            ) {
                Icon(Icons.Outlined.OpenInNew, null, tint = EpicGold, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("Open Site", color = EpicTextPrimary, fontSize = 12.sp)
            }
        }
    }
}

// ==================== Reusable Unreal-Style Setting Rows ====================

@Composable
private fun SettingsSectionHeader(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
        )
        Text(text = subtitle, color = EpicTextSecondary, fontSize = 12.5.sp)
    }
}

@Composable
private fun SettingsCardContainer(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(5.dp),
        color = EpicCardBg,
        modifier = Modifier.fillMaxWidth().border(1.dp, EpicDivider, RoundedCornerShape(5.dp)),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(color = EpicDivider, thickness = 1.dp)
}

@Composable
private fun SettingToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean = true,
    badgeText: String? = null,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 22.dp, vertical = 15.dp)
            .testTag(testTag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = title,
                    color = if (enabled) Color.White else EpicTextMuted,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                if (badgeText != null) {
                    Surface(
                        shape = RoundedCornerShape(3.dp),
                        color = Color(0xFF2E2A1E),
                        modifier = Modifier.border(0.75.dp, Color(0xFF665322), RoundedCornerShape(3.dp)),
                    ) {
                        Text(
                            text = badgeText,
                            color = EpicAmberDot,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            Text(
                text = description,
                color = if (enabled) EpicTextSecondary else EpicTextMuted,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
        }
        Spacer(Modifier.width(18.dp))
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = EpicGold,
                checkedTrackColor = Color(0xFF523F0B),
                uncheckedThumbColor = Color(0xFF8C8C8C),
                uncheckedTrackColor = Color(0xFF333333),
            ),
        )
    }
}

@Composable
private fun SettingDropdownRow(
    title: String,
    description: String,
    selectedValue: String,
    options: List<String>,
    onSelect: (String) -> Unit,
    testTag: String,
) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp, vertical = 15.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(description, color = EpicTextSecondary, fontSize = 12.sp)
        }
        Spacer(Modifier.width(18.dp))
        Box {
            OutlinedButton(
                onClick = { expanded = true },
                shape = RoundedCornerShape(3.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.height(38.dp).testTag(testTag),
            ) {
                Text(selectedValue, color = Color.White, fontSize = 12.5.sp)
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Outlined.ArrowDropDown, null, tint = EpicGold, modifier = Modifier.size(18.dp))
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.background(Color(0xFF282828)),
            ) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = option,
                                color = if (option == selectedValue) EpicGold else Color.White,
                                fontWeight = if (option == selectedValue) FontWeight.Bold else FontWeight.Normal,
                            )
                        },
                        onClick = {
                            expanded = false
                            onSelect(option)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingPathBrowseRow(
    title: String,
    description: String,
    pathValue: String,
    buttonLabel: String,
    onBrowse: () -> Unit,
    testTag: String,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 15.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text(description, color = EpicTextSecondary, fontSize = 12.sp)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(0xFF181818))
                    .border(1.dp, EpicDivider, RoundedCornerShape(3.dp))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Outlined.Folder, null, tint = EpicGold, modifier = Modifier.size(16.dp))
                Text(pathValue, color = EpicTextPrimary, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
                onClick = onBrowse,
                shape = RoundedCornerShape(3.dp),
                modifier = Modifier.height(38.dp).testTag(testTag),
            ) {
                Text(buttonLabel, color = EpicGold, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun SettingActionRow(
    title: String,
    description: String,
    buttonLabel: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 15.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(description, color = EpicTextSecondary, fontSize = 12.sp)
        }
        Spacer(Modifier.width(18.dp))
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            shape = RoundedCornerShape(3.dp),
            modifier = Modifier.height(36.dp).testTag(testTag),
        ) {
            Text(buttonLabel, color = if (enabled) EpicTextPrimary else EpicTextMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun SettingInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(16.dp))
        Text(value, color = EpicTextSecondary, fontSize = 12.5.sp)
    }
}

@Composable
private fun SettingsConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    destructive: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF232323),
        title = { Text(title, color = Color.White, fontWeight = FontWeight.Bold) },
        text = { Text(message, color = EpicTextSecondary, fontSize = 13.5.sp) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (destructive) Color(0xFFD64545) else EpicGold
                ),
                shape = RoundedCornerShape(3.dp),
            ) {
                Text(
                    text = confirmLabel,
                    color = if (destructive) Color.White else Color(0xFF141414),
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = EpicTextSecondary)
            }
        },
    )
}
