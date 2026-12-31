package com.example.ui.launcher

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CropSquare
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Minimize
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.EditorUiState
import com.example.engine.LauncherNotificationUi
import com.example.engine.LauncherTab
import com.example.ui.EditorViewModel

// Exact Epic Games / Unreal Launcher Neutral Charcoal + Gold Palette
internal val EpicSidebarBg = Color(0xFF121212)
internal val EpicContentBg = Color(0xFF1A1A1A)
internal val EpicCardBg = Color(0xFF232323)
internal val EpicDivider = Color(0xFF2F2F2F)
internal val EpicGold = Color(0xFFF2B705)
internal val EpicAmberDot = Color(0xFFF28C1B)
internal val EpicBlueCard = Color(0xFF234078)
internal val EpicTextPrimary = Color(0xFFEDEDED)
internal val EpicTextSecondary = Color(0xFF9C9C9C)
internal val EpicTextMuted = Color(0xFF6B6B6B)
internal val EpicOnlineGreen = Color(0xFF4CAF50)

@Composable
fun AstaLauncherScreen(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    onImportClicked: () -> Unit,
    onImportProjectClicked: () -> Unit = onImportClicked,
    onConfirmExitApp: () -> Unit = {},
) {
    if (uiState.showProjectBrowser) {
        ProjectBrowserScreen(
            uiState = uiState,
            viewModel = viewModel,
            onImportProjectClicked = onImportProjectClicked,
        )
        return
    }

    val realDensity = LocalDensity.current
    val strings = remember(uiState.launcherSettings.language) {
        LauncherLocalization.forLanguage(uiState.launcherSettings.language)
    }

    // Full-screen edge-to-edge desktop workspace (minimum 1280x720 virtual dp) on ALL devices
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(EpicContentBg)
    ) {
        val realWidthPx = with(realDensity) { maxWidth.toPx() }.coerceAtLeast(1f)
        val realHeightPx = with(realDensity) { maxHeight.toPx() }.coerceAtLeast(1f)
        val desktopScale = minOf(realWidthPx / 1280f, realHeightPx / 720f).coerceAtLeast(0.5f)
        val desktopDensity = remember(desktopScale) {
            Density(density = desktopScale, fontScale = 1f)
        }

        val isEngineSection = uiState.launcherTab != LauncherTab.DOWNLOADS &&
            uiState.launcherTab != LauncherTab.SETTINGS

        CompositionLocalProvider(
            LocalDensity provides desktopDensity,
            LocalLayoutDirection provides strings.layoutDirection,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(EpicContentBg)
            ) {
                // ==================== LEFT SIDEBAR (Matches Reference Screenshot) ====================
                Column(
                    modifier = Modifier
                        .width(238.dp)
                        .fillMaxHeight()
                        .background(EpicSidebarBg)
                        .padding(horizontal = 22.dp, vertical = 28.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    // Top brand + single ASTA ENGINE item (Store & Library removed as requested)
                    Column(verticalArrangement = Arrangement.spacedBy(38.dp)) {
                        // White Shield Emblem + ASTA ENGINE brand title
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.padding(start = 6.dp),
                        ) {
                            AstaShieldEmblem(modifier = Modifier.size(width = 36.dp, height = 42.dp))
                            Text(
                                text = "ASTA ENGINE",
                                color = EpicTextPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.2.sp,
                            )
                        }

                        // Single main section: ASTA ENGINE (replaces Unreal Engine)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isEngineSection) Color(0xFF1E1E1E) else Color.Transparent)
                                .clickable {
                                    if (isEngineSection) viewModel.setLauncherTab(LauncherTab.LIBRARY)
                                    else viewModel.setLauncherTab(LauncherTab.LIBRARY)
                                }
                                .padding(horizontal = 12.dp)
                                .testTag("launcher_sidebar_asta_engine"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            AstaCircleGlyph(
                                modifier = Modifier.size(24.dp),
                                tint = if (isEngineSection) Color.White else EpicTextSecondary,
                            )
                            Text(
                                text = "ASTA ENGINE",
                                color = if (isEngineSection) Color.White else EpicTextSecondary,
                                fontSize = 16.sp,
                                fontWeight = if (isEngineSection) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }

                    // Bottom 3 items kept exactly as in reference screenshot: Downloads, Settings, User Profile
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        // 1. Downloads
                        val dlActive = uiState.launcherTab == LauncherTab.DOWNLOADS
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(38.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (dlActive) Color(0xFF1E1E1E) else Color.Transparent)
                                .clickable { viewModel.setLauncherTab(LauncherTab.DOWNLOADS) }
                                .padding(horizontal = 10.dp)
                                .testTag("launcher_sidebar_downloads"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Download,
                                contentDescription = "Downloads",
                                tint = if (dlActive) Color.White else EpicTextSecondary,
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = strings.downloads,
                                color = if (dlActive) Color.White else EpicTextSecondary,
                                fontSize = 15.sp,
                            )
                        }

                        // 2. Settings (with small amber dot like screenshot)
                        val setActive = uiState.launcherTab == LauncherTab.SETTINGS
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(38.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (setActive) Color(0xFF1E1E1E) else Color.Transparent)
                                .clickable { viewModel.setLauncherTab(LauncherTab.SETTINGS) }
                                .padding(horizontal = 10.dp)
                                .testTag("launcher_sidebar_settings"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                        ) {
                            Box(modifier = Modifier.size(24.dp)) {
                                Icon(
                                    imageVector = Icons.Outlined.Settings,
                                    contentDescription = "Settings",
                                    tint = if (setActive) Color.White else EpicTextSecondary,
                                    modifier = Modifier.size(22.dp).align(Alignment.CenterStart),
                                )
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(EpicAmberDot)
                                        .align(Alignment.TopEnd)
                                )
                            }
                            Text(
                                text = strings.settings,
                                color = if (setActive) Color.White else EpicTextSecondary,
                                fontSize = 15.sp,
                            )
                        }

                        // 3. User Profile / ASTA Cloud row (person icon + live cloud status dot + profile label)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { viewModel.setLauncherTab(LauncherTab.SETTINGS) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("launcher_sidebar_profile"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Box(modifier = Modifier.size(24.dp)) {
                                Icon(
                                    imageVector = Icons.Outlined.Person,
                                    contentDescription = "Developer Profile",
                                    tint = EpicTextPrimary,
                                    modifier = Modifier.size(22.dp).align(Alignment.CenterStart),
                                )
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                uiState.firebaseSignedIn && uiState.isNetworkOnline -> EpicOnlineGreen
                                                uiState.isNetworkOnline -> EpicAmberDot
                                                else -> EpicTextMuted
                                            }
                                        )
                                        .align(Alignment.TopEnd)
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(Color(0xFF3A3A3A))
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = uiState.firebaseUserName,
                                        color = EpicTextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                    )
                                }
                                Text(
                                    text = when {
                                        uiState.firebaseSignedIn && uiState.isNetworkOnline -> "ASTA Cloud · Online"
                                        uiState.firebaseSignedIn -> "ASTA Cloud · Cached"
                                        uiState.isNetworkOnline -> "Local · Cloud Ready"
                                        else -> "Offline Cache"
                                    },
                                    color = EpicTextSecondary,
                                    fontSize = 9.5.sp,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                // Vertical hairline divider
                Box(Modifier.width(1.dp).fillMaxHeight().background(Color(0xFF0A0A0A)))

                // ==================== RIGHT MAIN WORKSPACE ====================
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(EpicContentBg),
                ) {
                    if (isEngineSection) {
                        // Top Horizontal Navigation Bar (matches reference screenshot!)
                        EpicEngineTopBar(
                            uiState = uiState,
                            strings = strings,
                            viewModel = viewModel,
                            onImportClicked = onImportProjectClicked,
                        )
                    }

                    // Active Content Body
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .background(EpicContentBg),
                    ) {
                        when (uiState.launcherTab) {
                            LauncherTab.NEWS -> HomeTab(uiState, viewModel)
                            LauncherTab.SAMPLES -> SamplesCenterScreen(uiState, viewModel)
                            LauncherTab.MARKETPLACE -> MarketplaceTab(uiState, viewModel)
                            LauncherTab.LIBRARY -> EpicLibraryTab(uiState, viewModel, onImportProjectClicked)
                            LauncherTab.TWINMOTION -> TwinmotionStudioTab(uiState, viewModel)
                            LauncherTab.REALITY_CAPTURE -> RealityCaptureTab(uiState, viewModel, onImportClicked)
                            LauncherTab.PLUGINS -> EngineTab(uiState, viewModel)
                            LauncherTab.DOWNLOADS -> DownloadsTab(uiState, viewModel)
                            LauncherTab.SETTINGS -> SettingsTab(uiState, viewModel)
                        }
                    }
                }
            }

            // Floating In-App Notification Toast honoring Settings toggles
            uiState.activeToastNotification?.let { toast ->
                LauncherToastBanner(
                    notification = toast,
                    onDismiss = { viewModel.dismissToastNotification() },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 24.dp, bottom = 20.dp),
                )
            }
            }
        }
    }

    // Dialogs
    androidx.compose.runtime.LaunchedEffect(uiState.showNewProjectDialog) {
        if (uiState.showNewProjectDialog) {
            viewModel.openProjectBrowser()
        }
    }

    if (uiState.showOpenProjectDialog) {
        OpenProjectDialog(
            projects = uiState.projects,
            selectedId = uiState.selectedExistingProjectId,
            onSelect = { viewModel.setSelectedExistingProject(it) },
            onOpen = { viewModel.openProject(it) },
            onImportClicked = {
                viewModel.closeOpenProjectDialog()
                onImportProjectClicked()
            },
            onDismiss = { viewModel.closeOpenProjectDialog() },
        )
    }

    uiState.editingProjectSettingsTarget?.let { proj ->
        ProjectSettingsEditorDialog(
            project = proj,
            onSave = { updated -> viewModel.saveProjectSettingsFor(proj, updated) },
            onDismiss = { viewModel.closeProjectSettingsDialog() },
        )
    }

    uiState.renamingProjectTarget?.let { proj ->
        RenameProjectDialog(
            project = proj,
            onRename = { newName -> viewModel.commitRenameProject(proj, newName) },
            onDismiss = { viewModel.startRenameProject(null) },
        )
    }

    uiState.duplicatingProjectTarget?.let { proj ->
        DuplicateProjectDialog(
            project = proj,
            onDuplicate = { newName -> viewModel.commitDuplicateProject(proj, newName) },
            onDismiss = { viewModel.startDuplicateProject(null) },
        )
    }

    uiState.inspectingProjectFolderTarget?.let { proj ->
        ShowInFolderDialog(
            project = proj,
            treeEntries = uiState.inspectedProjectTree,
            onDismiss = { viewModel.closeInspectProjectFolder() },
        )
    }

    uiState.deletingProject?.let { proj ->
        ProjectDeleteConfirmDialog(
            project = proj,
            deleteFromDisk = uiState.deleteProjectFromDiskOption,
            onToggleDeleteFromDisk = { viewModel.setDeleteProjectFromDiskOption(it) },
            onConfirm = { viewModel.confirmDeleteProject(proj) },
            onDismiss = { viewModel.setDeletingProject(null) },
        )
    }

    if (uiState.showExitConfirmationDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissExitConfirmation() },
            containerColor = Color(0xFF232323),
            title = { Text("Exit ASTA ENGINE?", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Do you want to close ASTA ENGINE LAUNCHER? You can turn off this prompt under Settings > General.",
                    color = EpicTextSecondary,
                    fontSize = 13.5.sp,
                )
            },
            confirmButton = {
                Button(
                    onClick = onConfirmExitApp,
                    colors = ButtonDefaults.buttonColors(containerColor = EpicGold),
                    shape = RoundedCornerShape(3.dp),
                    modifier = Modifier.testTag("launcher_exit_confirm"),
                ) {
                    Text("Exit", color = Color(0xFF141414), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissExitConfirmation() }) {
                    Text("Stay", color = EpicTextSecondary)
                }
            },
        )
    }
}

@Composable
private fun LauncherToastBanner(
    notification: LauncherNotificationUi,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(5.dp),
        color = Color(0xFF242424),
        shadowElevation = 10.dp,
        modifier = modifier
            .width(360.dp)
            .border(1.dp, EpicGold, RoundedCornerShape(5.dp))
            .testTag("launcher_toast_notification"),
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Outlined.Notifications, contentDescription = null, tint = EpicGold, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(notification.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(notification.message, color = EpicTextSecondary, fontSize = 11.5.sp, maxLines = 2)
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Outlined.Close, contentDescription = "Dismiss notification", tint = EpicTextSecondary, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun EpicEngineTopBar(
    uiState: EditorUiState,
    strings: LocalizedLauncherStrings,
    viewModel: EditorViewModel,
    onImportClicked: () -> Unit,
) {
    val topTabs = listOf(
        LauncherTab.NEWS,
        LauncherTab.SAMPLES,
        LauncherTab.MARKETPLACE,
        LauncherTab.LIBRARY,
        LauncherTab.TWINMOTION,
        LauncherTab.REALITY_CAPTURE,
    )
    var launchMenuOpen by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF1A1A1A))
    ) {
        // Subtle window glyph row right edge matching screenshot
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .padding(end = 10.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Outlined.Minimize,
                contentDescription = "News",
                tint = EpicTextSecondary,
                modifier = Modifier
                    .size(18.dp)
                    .clickable { viewModel.setLauncherTab(LauncherTab.NEWS) }
                    .padding(2.dp),
            )
            Spacer(Modifier.width(10.dp))
            Icon(
                Icons.Outlined.CropSquare,
                contentDescription = "Library",
                tint = EpicTextSecondary,
                modifier = Modifier
                    .size(16.dp)
                    .clickable { viewModel.setLauncherTab(LauncherTab.LIBRARY) }
                    .padding(1.dp),
            )
            Spacer(Modifier.width(10.dp))
            Icon(
                Icons.Outlined.Close,
                contentDescription = "Settings",
                tint = EpicTextSecondary,
                modifier = Modifier
                    .size(17.dp)
                    .clickable { viewModel.setLauncherTab(LauncherTab.SETTINGS) }
                    .padding(1.dp),
            )
        }

        // Main Top Navigation Tabs + Gold Split Launch Button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .padding(start = 18.dp, end = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.fillMaxHeight(),
            ) {
                topTabs.forEach { tab ->
                    val active = uiState.launcherTab == tab ||
                        (uiState.launcherTab == LauncherTab.PLUGINS && tab == LauncherTab.LIBRARY)
                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .background(if (active) Color(0xFF282828) else Color.Transparent)
                            .clickable { viewModel.setLauncherTab(tab) }
                            .padding(horizontal = 20.dp)
                            .testTag("launcher_top_tab_${tab.name.lowercase()}"),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Spacer(Modifier.height(3.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Text(
                                text = strings.tabLabels[tab] ?: tab.title,
                                color = if (active) Color.White else EpicTextSecondary,
                                fontSize = 15.5.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                            )
                            if (tab == LauncherTab.LIBRARY) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(EpicAmberDot)
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .height(3.dp)
                                .width(if (active) 76.dp else 0.dp)
                                .background(if (active) EpicGold else Color.Transparent)
                        )
                    }
                }
            }

            // Gold Split Launch Button (Exact Match to Reference Screenshot!)
            Box {
                Row(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(EpicGold),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .clickable {
                                val firstProj = uiState.projects.firstOrNull()
                                if (firstProj != null) viewModel.openProject(firstProj)
                                else viewModel.setShowNewProjectDialog(true)
                            }
                            .padding(horizontal = 18.dp)
                            .testTag("launcher_top_launch_button"),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(strings.launch, color = Color(0xFF141414), fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                        Text("ASTA Engine 0.11", color = Color(0xFF282200), fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
                    }
                    Box(Modifier.width(1.dp).fillMaxHeight().background(Color(0xFFC49200)))
                    Box(
                        modifier = Modifier
                            .width(34.dp)
                            .fillMaxHeight()
                            .clickable { launchMenuOpen = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Outlined.ArrowDropDown,
                            contentDescription = "Launch Options",
                            tint = Color(0xFF141414),
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                DropdownMenu(
                    expanded = launchMenuOpen,
                    onDismissRequest = { launchMenuOpen = false },
                    modifier = Modifier.background(Color(0xFF242424)),
                ) {
                    DropdownMenuItem(
                        text = { Text("New Project (Project Browser)...", color = EpicTextPrimary) },
                        onClick = {
                            launchMenuOpen = false
                            viewModel.openProjectBrowser()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Open Project...", color = EpicTextPrimary) },
                        onClick = {
                            launchMenuOpen = false
                            viewModel.openOpenProjectDialog()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Import Project (.astaproj / .asta)...", color = EpicTextPrimary) },
                        onClick = {
                            launchMenuOpen = false
                            onImportClicked()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Open Vehicle Driving Track", color = EpicTextPrimary) },
                        onClick = {
                            launchMenuOpen = false
                            uiState.projects.firstOrNull()?.let { viewModel.openProject(it) }
                            viewModel.loadVehicleValidationScene()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Open Animation Showcase", color = EpicTextPrimary) },
                        onClick = {
                            launchMenuOpen = false
                            uiState.projects.firstOrNull()?.let { viewModel.openProject(it) }
                            viewModel.loadAnimationValidationScene()
                        },
                    )
                }
            }
        }

        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF2B2B2B)))
    }
}

@Composable
internal fun AstaShieldEmblem(modifier: Modifier = Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val shield = Path().apply {
                moveTo(w * 0.08f, h * 0.05f)
                lineTo(w * 0.92f, h * 0.05f)
                lineTo(w * 0.92f, h * 0.72f)
                lineTo(w * 0.50f, h * 0.97f)
                lineTo(w * 0.08f, h * 0.72f)
                close()
            }
            drawPath(shield, color = Color.White)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(bottom = 5.dp)) {
            Text("ASTA", color = Color(0xFF111111), fontSize = 8.5.sp, fontWeight = FontWeight.Black, lineHeight = 8.sp)
            Text("ENG", color = Color(0xFF111111), fontSize = 7.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 7.sp)
        }
    }
}

@Composable
internal fun AstaCircleGlyph(modifier: Modifier = Modifier, tint: Color = Color.White) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                color = tint,
                style = Stroke(width = size.minDimension * 0.09f),
            )
        }
        Text(
            text = "A",
            color = tint,
            fontSize = 13.sp,
            fontWeight = FontWeight.Black,
        )
    }
}
