package com.example.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.automirrored.outlined.ViewSidebar
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.engine.AstaGLTextureView
import com.example.engine.CharacterStudioMode
import com.example.engine.EditorDialogType
import com.example.engine.EditorUiState
import com.example.ui.EditorViewModel
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyanBright
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EditorBarBg
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusLive
import com.example.ui.theme.StatusPaused
import com.example.ui.theme.SurfaceInput
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

/**
 * Full-screen fixed proportional Unreal Engine 5 Desktop Workspace.
 * Uses ZERO wasted margins or insets so phones and tablets both display
 * the exact same PC desktop proportions shown in the reference screenshot.
 */
@Composable
fun AstaEditorScreen(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    glViewportView: AstaGLTextureView?,
    onImportFile: () -> Unit,
) {
    val realDensity = LocalDensity.current
    val menuController = rememberEditorMenuController()

    // Fixed proportional desktop layout weights derived from existing ViewModel dp values
    val rightWeight = (uiState.rightPanelWidthDp / 1050f).coerceIn(0.20f, 0.42f)
    val leftPlaceWeight = 0.17f
    val centerWeight = (1f - (if (uiState.showRightPanel && !uiState.isViewportMaximized) rightWeight else 0f) -
        (if (uiState.showPlaceActorsPanel && !uiState.isViewportMaximized) leftPlaceWeight else 0f))
        .coerceAtLeast(0.40f)

    val bottomWeight = (uiState.bottomPanelHeightDp / 480f).coerceIn(0.22f, 0.56f)
    val viewportWeight = (1f - (if (uiState.showBottomPanel && !uiState.isViewportMaximized) bottomWeight else 0f))
        .coerceAtLeast(0.35f)

    // Render as a true full-size desktop workspace (minimum 1280x720 virtual dp) on ALL devices
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        val realWidthPx = with(realDensity) { maxWidth.toPx() }.coerceAtLeast(1f)
        val realHeightPx = with(realDensity) { maxHeight.toPx() }.coerceAtLeast(1f)
        val isTabletLandscape = maxWidth >= 840.dp && maxHeight >= 500.dp
        val desktopDensity = remember(realDensity, isTabletLandscape, realWidthPx, realHeightPx) {
            if (isTabletLandscape) {
                realDensity
            } else {
                val desktopScale = minOf(realWidthPx / 1280f, realHeightPx / 720f).coerceAtLeast(0.5f)
                Density(density = desktopScale, fontScale = 1f)
            }
        }
        val density = desktopDensity

        CompositionLocalProvider(
            LocalDensity provides desktopDensity,
            LocalEditorMenuController provides menuController,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianBg)
            ) {
                val inCharStudio = uiState.characterStudioMode != CharacterStudioMode.NONE
                val inWorldStudio = uiState.worldStudioMode != com.example.engine.WorldStudioMode.NONE
                val inVehicleEditor = uiState.showVehicleEditor
                val inStudio = inCharStudio || inWorldStudio || inVehicleEditor
                Column(modifier = Modifier.fillMaxSize()) {
                // ==================== TOP 3-TIER UE5 CHROME ====================
                if (!inStudio) {
                    TopToolbar(
                        uiState = uiState,
                        viewModel = viewModel,
                        onImportFile = onImportFile,
                    )
                }

                // ==================== MAIN DOCKED DESKTOP WORKSPACE ====================
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    // Optional Left Place Actors Panel
                    if (!inStudio && uiState.showPlaceActorsPanel && !uiState.isViewportMaximized) {
                        PlaceActorsPanel(
                            uiState = uiState,
                            viewModel = viewModel,
                            modifier = Modifier.weight(leftPlaceWeight),
                        )
                        Box(Modifier.width(3.dp).fillMaxHeight().background(BorderHairline))
                    }

                    // Center Column: ViewportHeaderBar + GL Surface + Bottom Dock
                    Column(
                        modifier = Modifier
                            .weight(if (inStudio) 1f else centerWeight)
                            .fillMaxHeight()
                    ) {
                        // Top Viewport area
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(if (inStudio) 1f else viewportWeight)
                                .background(ObsidianBg)
                        ) {
                            // Exact UE5 Viewport Toolbar docked ABOVE the GL surface
                            if (!inStudio) {
                                ViewportHeaderBar(
                                    uiState = uiState,
                                    viewModel = viewModel,
                                )
                            }

                            // GLES 3.0 3D Scene Surface
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .background(ObsidianBg),
                                contentAlignment = Alignment.Center,
                            ) {
                                val viewportContent = @Composable {
                                    Box(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
                                        if (uiState.gles3Supported && glViewportView != null) {
                                            AndroidView(
                                                factory = { glViewportView },
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .testTag("asta_gl_viewport"),
                                            )
                                        } else {
                                            Column(
                                                modifier = Modifier.align(Alignment.Center).padding(16.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Icon(Icons.Outlined.ViewInAr, null, tint = StatusPaused)
                                                Text("OpenGL ES 3.0 is required for ASTA ENGINE.", color = TextPrimary, fontSize = 11.sp)
                                            }
                                        }

                                        // Minimal clean UE5 Z/Y/X corner triad + optional FPS + play driving HUD
                                        if (!inStudio) {
                                            ViewportOverlay(
                                                uiState = uiState,
                                                viewModel = viewModel,
                                            )
                                        }
                                    }
                                }

                                if (uiState.isGamePreviewMode && !inStudio) {
                                    val prof = uiState.gameResolution
                                    val targetAspect = prof.width.toFloat() / prof.height.toFloat()
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color(0xFF0A0A0A))
                                            .border(1.dp, CyanPrimary.copy(alpha = 0.7f)),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(18.dp)
                                                .background(EditorBarBg)
                                                .padding(horizontal = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text("${prof.label} (${prof.width}×${prof.height})", color = CyanBright, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                                            Text(prof.aspectDesc, color = TextMuted, fontSize = 8.sp)
                                        }
                                        Box(
                                            modifier = Modifier.weight(1f).fillMaxWidth(),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .aspectRatio(targetAspect)
                                                    .fillMaxSize()
                                            ) {
                                                viewportContent()
                                            }
                                        }
                                    }
                                } else {
                                    viewportContent()
                                }
                            }
                        }

                        // Draggable Bottom Dock (Content Browser / Sequencer / Skeleton / Materials / Blueprints / Output Log / Console)
                        if (!inStudio && uiState.showBottomPanel && !uiState.isViewportMaximized) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .background(BorderHairline)
                                    .pointerInput(density) {
                                        detectDragGestures { change, dragAmount ->
                                            change.consume()
                                            val deltaDp = with(density) { dragAmount.y.toDp().value }
                                            viewModel.resizeBottomPanel(deltaDp)
                                        }
                                    }
                            )
                            BottomDockPanel(
                                uiState = uiState,
                                viewModel = viewModel,
                                onImportFile = onImportFile,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(bottomWeight),
                            )
                        }
                    }

                    // Right Column: Outliner + Details / World Settings / Material
                    if (!inStudio && uiState.showRightPanel && !uiState.isViewportMaximized) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .background(BorderHairline)
                                .pointerInput(density) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        val deltaDp = with(density) { dragAmount.x.toDp().value }
                                        viewModel.resizeRightPanel(deltaDp)
                                    }
                                }
                        )
                        RightInspectorPanel(
                            uiState = uiState,
                            viewModel = viewModel,
                            onImportTexture = onImportFile,
                            modifier = Modifier.weight(rightWeight),
                        )
                    }
                }

                // ==================== EXACT UE5 BOTTOM STATUS BAR ====================
                if (!inStudio) {
                    UeBottomStatusBar(
                        uiState = uiState,
                        viewModel = viewModel,
                    )
                }
                }

                if (inCharStudio) {
                    CharacterStudioOverlay(
                        uiState = uiState,
                        viewModel = viewModel,
                        onImportFile = onImportFile,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else if (inWorldStudio) {
                    WorldStudioOverlay(
                        uiState = uiState,
                        viewModel = viewModel,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else if (inVehicleEditor) {
                    VehicleEditorOverlay(
                        uiState = uiState,
                        viewModel = viewModel,
                        onImportFile = onImportFile,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                EditorMenuOverlay(controller = menuController)
            }
        }
    }

    EditorDialogHost(uiState = uiState, viewModel = viewModel)
}

@Composable
private fun UeBottomStatusBar(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
) {
    val menuController = LocalEditorMenuController.current
    var cmdInput by remember { mutableStateOf("") }
    var revAnchor by remember { mutableStateOf(Rect.Zero) }
    val errCount = uiState.outputLogs.count { it.level == "ERR" || it.level == "ERROR" }

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(BorderHairline))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .background(EditorBarBg)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Content Drawer button
            StatusBarButton(
                icon = Icons.Outlined.FolderOpen,
                label = "Content Drawer",
                active = uiState.showBottomPanel && uiState.bottomDockTab == 0,
                testTag = "status_content_drawer",
                onClick = {
                    if (uiState.showBottomPanel && uiState.bottomDockTab == 0) viewModel.toggleBottomPanel()
                    else {
                        if (!uiState.showBottomPanel) viewModel.toggleBottomPanel()
                        viewModel.setBottomDockTab(0)
                    }
                },
            )

            StatusDivider()

            // Output Log button
            StatusBarButton(
                icon = Icons.Outlined.Terminal,
                label = if (errCount > 0) "Output Log ($errCount)" else "Output Log",
                active = uiState.showBottomPanel && uiState.bottomDockTab == 5,
                tint = if (errCount > 0) StatusDanger else TextSecondary,
                testTag = "status_output_log",
                onClick = {
                    if (!uiState.showBottomPanel) viewModel.toggleBottomPanel()
                    viewModel.setBottomDockTab(5)
                },
            )

            StatusDivider()

            // Cmd ▾ + live Enter Console Command input box
            val cmdActive = uiState.showBottomPanel && uiState.bottomDockTab == 6
            Row(
                modifier = Modifier
                    .width(56.dp)
                    .height(22.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (cmdActive) Color(0xFF18314B) else Color.Transparent)
                    .then(
                        if (cmdActive) Modifier.border(1.dp, Color(0xFF389BFF), RoundedCornerShape(3.dp))
                        else Modifier
                    )
                    .clickable {
                        if (!uiState.showBottomPanel) viewModel.toggleBottomPanel()
                        viewModel.setBottomDockTab(6)
                    }
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    "Cmd",
                    fontSize = 10.5.sp,
                    color = if (cmdActive) Color.White else TextSecondary,
                    fontWeight = if (cmdActive) FontWeight.SemiBold else FontWeight.Medium,
                )
                Icon(
                    Icons.Outlined.ArrowDropDown,
                    null,
                    tint = if (cmdActive) Color(0xFF9CD0FF) else TextMuted,
                    modifier = Modifier.size(13.dp),
                )
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(20.dp)
                    .background(SurfaceInput, RoundedCornerShape(3.dp))
                    .border(1.dp, BorderSubtle, RoundedCornerShape(3.dp))
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicTextField(
                    value = cmdInput,
                    onValueChange = { cmdInput = it },
                    singleLine = true,
                    textStyle = TextStyle(color = TextPrimary, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace),
                    cursorBrush = SolidColor(CyanPrimary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        if (cmdInput.isNotBlank()) {
                            viewModel.executeConsoleCommand(cmdInput)
                            cmdInput = ""
                        }
                    }),
                    decorationBox = { inner ->
                        if (cmdInput.isEmpty()) Text("Enter Console Command", color = TextMuted, fontSize = 10.sp)
                        inner()
                    },
                    modifier = Modifier.fillMaxWidth().testTag("status_console_input"),
                )
            }

            StatusDivider()

            // Trace (Perf Monitor)
            StatusBarButton(
                icon = Icons.Outlined.Speed,
                label = "Trace",
                active = false,
                testTag = "status_trace",
                onClick = { viewModel.openDialog(EditorDialogType.PERF_MONITOR) },
            )

            // Diagnostics / Health icon
            Icon(
                Icons.Outlined.HealthAndSafety,
                contentDescription = "Graphics Diagnostics",
                tint = TextSecondary,
                modifier = Modifier
                    .size(16.dp)
                    .clickable { viewModel.openGraphicsDiagnostics() }
                    .padding(1.dp),
            )

            StatusDivider()

            // Green dot GL Engine live FPS badge
            Row(
                modifier = Modifier
                    .height(22.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (uiState.showStatsOverlay) Color(0xFF18314B) else Color.Transparent)
                    .then(
                        if (uiState.showStatsOverlay) Modifier.border(1.dp, Color(0xFF389BFF), RoundedCornerShape(3.dp))
                        else Modifier
                    )
                    .clickable { viewModel.toggleStatsOverlay() }
                    .padding(horizontal = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (uiState.telemetry.glErrorCount > 0) StatusDanger else StatusLive)
                )
                Text(
                    String.format(Locale.US, "GL Engine · %.0f fps", uiState.telemetry.fps),
                    fontSize = 10.5.sp,
                    fontWeight = if (uiState.showStatsOverlay) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (uiState.showStatsOverlay) Color.White else TextPrimary,
                    maxLines = 1,
                )
            }

            StatusDivider()

            StatusBarButton(
                icon = Icons.AutoMirrored.Outlined.ViewSidebar,
                label = "Inspector",
                active = uiState.showRightPanel && !uiState.isViewportMaximized,
                testTag = "status_inspector_toggle",
                onClick = {
                    if (uiState.isViewportMaximized) {
                        viewModel.toggleMaximizeViewport()
                        if (!uiState.showRightPanel) viewModel.toggleRightPanel()
                    } else {
                        viewModel.toggleRightPanel()
                    }
                },
            )

            StatusDivider()

            // All Saved / Unsaved* button
            StatusBarButton(
                icon = Icons.Outlined.Save,
                label = if (uiState.isDirty) "Unsaved*" else "All Saved",
                active = uiState.isDirty,
                tint = if (uiState.isDirty) StatusPaused else TextSecondary,
                testTag = "status_save_all",
                onClick = { viewModel.saveAllProjectAssets() },
            )

            // Revision Control (Undo/Redo menu)
            Box(modifier = Modifier.onGloballyPositioned { revAnchor = it.boundsInRoot() }) {
                StatusBarButton(
                    icon = Icons.Outlined.History,
                    label = "Revision Control",
                    active = menuController?.activeKey == "status_rev",
                    testTag = "status_revision_menu",
                    onClick = {
                        menuController?.open(
                            key = "status_rev",
                            anchor = revAnchor,
                            items = listOf(
                                InWindowMenuEntry.Action("Undo", enabled = uiState.canUndo) { viewModel.undo() },
                                InWindowMenuEntry.Action("Redo", enabled = uiState.canRedo) { viewModel.redo() },
                                InWindowMenuEntry.Divider,
                                InWindowMenuEntry.Action("Save Current Level") { viewModel.saveScene(uiState.currentSceneName) },
                            ),
                            minWidthDp = 180f,
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun StatusBarButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    tint: Color = TextSecondary,
    testTag: String,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val bgColor = when {
        active -> Color(0xFF18314B)
        pressed -> Color(0xFF343434)
        else -> Color.Transparent
    }
    Row(
        modifier = Modifier
            .height(22.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(bgColor)
            .then(
                if (active) Modifier.border(1.dp, Color(0xFF389BFF), RoundedCornerShape(3.dp))
                else if (pressed) Modifier.border(1.dp, Color(0xFF606060), RoundedCornerShape(3.dp))
                else Modifier
            )
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .padding(horizontal = 6.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, label, tint = if (active || pressed) Color.White else tint, modifier = Modifier.size(14.dp))
        Text(
            label,
            fontSize = 10.5.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            color = if (active || pressed) Color.White else TextSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun StatusDivider() {
    Box(Modifier.width(1.dp).height(16.dp).background(Color(0xFF2D2D2D)))
}
