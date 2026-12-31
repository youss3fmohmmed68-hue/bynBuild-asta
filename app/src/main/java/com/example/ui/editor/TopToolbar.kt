package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CropSquare
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Minimize
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.MovieCreation
import androidx.compose.material.icons.outlined.NearMe
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.EditorDialogType
import com.example.engine.EditorUiState
import com.example.engine.EntityType
import com.example.engine.ShadowQuality
import com.example.ui.EditorViewModel
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyanBright
import com.example.ui.theme.EditorBarBg
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.UeAddGreen
import com.example.ui.theme.UeToolbarBg

@Composable
fun TopToolbar(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    onImportFile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val menuController = LocalEditorMenuController.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(EditorBarBg)
    ) {
        // ==================== TIER 1: UE5 MENU & TITLE BAR ====================
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .background(EditorBarBg)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Circular Engine Emblem (returns to Launcher)
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF0A0A0A))
                    .border(1.dp, Color(0xFF6A6A6A), CircleShape)
                    .clickable { viewModel.returnToLauncher() }
                    .testTag("ue_logo_launcher_button"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "A",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    color = TextPrimary,
                )
            }

            Spacer(Modifier.width(6.dp))

            // Exact UE5 Menu Order: File Edit Window Tools Build Select Actor Help
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                UeMenuButton("File") {
                    listOf(
                        InWindowMenuEntry.Action("New Empty Level") { viewModel.newEmptyScene() },
                        InWindowMenuEntry.Action("Open Level...") { viewModel.openDialog(EditorDialogType.OPEN_SCENE) },
                        InWindowMenuEntry.Action("Save Current (${uiState.currentSceneName})") { viewModel.saveScene(uiState.currentSceneName) },
                        InWindowMenuEntry.Action("Save As...") { viewModel.openDialog(EditorDialogType.SAVE_SCENE) },
                        InWindowMenuEntry.Divider,
                        InWindowMenuEntry.Action("Import Asset (PNG/JPG/OBJ)...") { onImportFile() },
                        InWindowMenuEntry.Action("Load Showcase Scene") { viewModel.resetShowcaseScene() },
                        InWindowMenuEntry.Divider,
                        InWindowMenuEntry.Action("Return to Launcher") { viewModel.returnToLauncher() },
                    )
                }
                UeMenuButton("Edit") {
                    listOf(
                        InWindowMenuEntry.Action("Undo", enabled = uiState.canUndo) { viewModel.undo() },
                        InWindowMenuEntry.Action("Redo", enabled = uiState.canRedo) { viewModel.redo() },
                        InWindowMenuEntry.Divider,
                        InWindowMenuEntry.Action("Duplicate Selected") { viewModel.duplicateSelected() },
                        InWindowMenuEntry.Action("Rename Selected...") { viewModel.openDialog(EditorDialogType.RENAME_ENTITY) },
                        InWindowMenuEntry.Action("Delete Selected") { viewModel.deleteSelected() },
                        InWindowMenuEntry.Divider,
                        InWindowMenuEntry.Action("Project Settings...") { viewModel.openDialog(EditorDialogType.SETTINGS) },
                    )
                }
                UeMenuButton("Window") {
                    listOf(
                        InWindowMenuEntry.Action("${if (uiState.showPlaceActorsPanel) "✓ " else "   "}Place Actors") { viewModel.togglePlaceActorsPanel() },
                        InWindowMenuEntry.Action("${if (uiState.showRightPanel) "✓ " else "   "}Outliner & Details") { viewModel.toggleRightPanel() },
                        InWindowMenuEntry.Action("${if (uiState.showBottomPanel && uiState.bottomDockTab == 0) "✓ " else "   "}Content Browser") { viewModel.setBottomDockTab(0) },
                        InWindowMenuEntry.Action("${if (uiState.showBottomPanel && uiState.bottomDockTab == 1) "✓ " else "   "}Sequencer") { viewModel.setBottomDockTab(1) },
                        InWindowMenuEntry.Action("${if (uiState.showBottomPanel && uiState.bottomDockTab == 2) "✓ " else "   "}Skeleton Viewer") { viewModel.setBottomDockTab(2) },
                        InWindowMenuEntry.Action("${if (uiState.showBottomPanel && uiState.bottomDockTab == 3) "✓ " else "   "}Material Editor") { viewModel.setBottomDockTab(3) },
                        InWindowMenuEntry.Action("${if (uiState.showBottomPanel && uiState.bottomDockTab == 4) "✓ " else "   "}Blueprint Editor") { viewModel.setBottomDockTab(4) },
                        InWindowMenuEntry.Action("${if (uiState.showBottomPanel && uiState.bottomDockTab == 5) "✓ " else "   "}Output Log") { viewModel.setBottomDockTab(5) },
                        InWindowMenuEntry.Action("${if (uiState.showBottomPanel && uiState.bottomDockTab == 6) "✓ " else "   "}Console") { viewModel.setBottomDockTab(6) },
                        InWindowMenuEntry.Divider,
                        InWindowMenuEntry.Action("${if (uiState.showStatsOverlay) "✓ " else "   "}Show FPS / Stats") { viewModel.toggleStatsOverlay() },
                        InWindowMenuEntry.Action("Performance Monitor...") { viewModel.openDialog(EditorDialogType.PERF_MONITOR) },
                        InWindowMenuEntry.Divider,
                        InWindowMenuEntry.Action(if (uiState.isViewportMaximized) "Restore Layout" else "Maximize Viewport") { viewModel.toggleMaximizeViewport() },
                        InWindowMenuEntry.Action("Reset Layout") { viewModel.resetWindowLayout() },
                    )
                }
                UeMenuButton("Tools") {
                    listOf(
                        InWindowMenuEntry.Action("New PBR Material...") { viewModel.openDialog(EditorDialogType.CREATE_MATERIAL) },
                        InWindowMenuEntry.Action("New Blueprint (.abp)") {
                            viewModel.createNewBlueprint("BP_New_${uiState.blueprintAssets.size + 1}")
                            viewModel.setBottomDockTab(4)
                        },
                        InWindowMenuEntry.Divider,
                        InWindowMenuEntry.Action("Graphics Diagnostics...") { viewModel.openGraphicsDiagnostics() },
                        InWindowMenuEntry.Action("GPU Stress Validation...") { viewModel.openDialog(EditorDialogType.STRESS_VALIDATION) },
                    )
                }
                UeMenuButton("Build") {
                    buildList {
                        add(InWindowMenuEntry.Action("Recompile GLSL Shaders") { viewModel.recompileShadersAndBuild() })
                        add(InWindowMenuEntry.Action("Load Graphics Test Scene") { viewModel.loadGraphicsValidationScene() })
                        add(InWindowMenuEntry.Action("Load Physics Test Scene") { viewModel.loadPhysicsValidationScene() })
                        add(InWindowMenuEntry.Action("Load Vehicle Driving Track") { viewModel.loadVehicleValidationScene() })
                        add(InWindowMenuEntry.Action("Load Animation Showcase") { viewModel.loadAnimationValidationScene() })
                        add(InWindowMenuEntry.Divider)
                        add(InWindowMenuEntry.Action("Run C++ Physics Self-Tests") { viewModel.runPhysicsSelfTests() })
                        add(InWindowMenuEntry.Action("Run C++ Vehicle Self-Tests") { viewModel.runVehicleSelfTests() })
                        add(InWindowMenuEntry.Action("Run C++ Animation Self-Tests") { viewModel.runAnimationSelfTests() })
                        add(InWindowMenuEntry.Action("Run Character Self-Tests") { viewModel.runCharacterSelfTests() })
                        add(InWindowMenuEntry.Divider)
                        ShadowQuality.entries.forEach { q ->
                            add(
                                InWindowMenuEntry.Action("${if (uiState.shadowQuality == q) "● " else "   "}Shadows: ${q.label} (${q.resolution}px)") {
                                    viewModel.setShadowQuality(q)
                                }
                            )
                        }
                    }
                }
                UeMenuButton("Select") {
                    listOf(
                        InWindowMenuEntry.Action("Select All Mesh Actors") { viewModel.selectAllMeshActors() },
                        InWindowMenuEntry.Action("${if (uiState.multiSelectMode) "✓ " else "   "}Multi-Select Mode") { viewModel.toggleMultiSelectMode() },
                        InWindowMenuEntry.Action("Focus Selected (F)") { viewModel.focusSelected() },
                        InWindowMenuEntry.Action("Hide Selected") { viewModel.hideSelected() },
                        InWindowMenuEntry.Action("Reset Camera") { viewModel.resetCamera() },
                    )
                }
                UeMenuButton("Actor") {
                    listOf(
                        InWindowMenuEntry.Action("Duplicate") { viewModel.duplicateSelected() },
                        InWindowMenuEntry.Action("Rename...") { viewModel.openDialog(EditorDialogType.RENAME_ENTITY) },
                        InWindowMenuEntry.Action("Delete") { viewModel.deleteSelected() },
                        InWindowMenuEntry.Divider,
                        InWindowMenuEntry.Action("Toggle Visibility") {
                            uiState.selectedEntity?.let { viewModel.toggleEntityVisible(it.id, it.visible) }
                        },
                        InWindowMenuEntry.Action("Apply Impulse +Y") {
                            uiState.selectedEntity?.let { viewModel.applyPhysicsImpulse(it.id, com.example.engine.Vec3Data(0f, 5.5f * it.mass, 0f)) }
                        },
                        InWindowMenuEntry.Action("Raycast Ground Down") {
                            uiState.selectedEntity?.let { viewModel.raycastEntityDown(it.id) }
                        },
                        InWindowMenuEntry.Action("Attach 4 Vehicle Wheels") {
                            uiState.selectedEntity?.let { viewModel.attachVehicleWheels(it.id) }
                        },
                    )
                }
                UeMenuButton("Help") {
                    listOf(
                        InWindowMenuEntry.Action("Controls & Engine Guide") { viewModel.openDialog(EditorDialogType.HELP) },
                        InWindowMenuEntry.Action("About ASTA ENGINE") {
                            viewModel.setStatus("ASTA ENGINE · C++17 · OpenGL ES 3.0 · PBR + Physics + Vehicles + Animation")
                        },
                    )
                }
            }

            // Right: Project Title + Desktop Window Buttons
            Text(
                text = uiState.currentSceneName,
                fontSize = 11.sp,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
            UeWindowGlyph(Icons.Outlined.Minimize, "Toggle Bottom Drawer") { viewModel.toggleBottomPanel() }
            UeWindowGlyph(Icons.Outlined.CropSquare, "Maximize Viewport") { viewModel.toggleMaximizeViewport() }
            UeWindowGlyph(Icons.Outlined.Close, "Return to Launcher") { viewModel.returnToLauncher() }
        }

        // ==================== TIER 2: LEVEL TAB STRIP ====================
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .background(EditorBarBg)
                .padding(start = 28.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Row(
                modifier = Modifier
                    .height(21.dp)
                    .background(UeToolbarBg, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Outlined.Layers, null, tint = AmberTertiary, modifier = Modifier.size(13.dp))
                Text(
                    text = uiState.currentSceneName.ifBlank { "Untitled" },
                    fontSize = 11.sp,
                    color = TextPrimary,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }

        // ==================== TIER 3: MAIN ACTION TOOLBAR ====================
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .background(UeToolbarBg)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            // Save & Open icons
            UeToolbarIconBtn(Icons.Outlined.Save, "Save Current Level", "toolbar_save_button") {
                viewModel.saveScene(uiState.currentSceneName)
            }
            UeToolbarIconBtn(Icons.Outlined.FolderOpen, "Open Level", "toolbar_open_button") {
                viewModel.openDialog(EditorDialogType.OPEN_SCENE)
            }
            UeToolbarDivider()

            // Selection Mode dropdown pill (matches UE5 recessed pill)
            UeDropdownChip(
                menuKey = "tb_selection_mode",
                icon = Icons.Outlined.NearMe,
                iconTint = TextPrimary,
                label = if (uiState.showPlaceActorsPanel) "Place Actors" else "Selection Mode",
                recessed = true,
                itemsProvider = {
                    listOf(
                        InWindowMenuEntry.Action("${if (!uiState.showPlaceActorsPanel) "● " else "   "}Selection Mode") {
                            if (uiState.showPlaceActorsPanel) viewModel.togglePlaceActorsPanel()
                        },
                        InWindowMenuEntry.Action("${if (uiState.showPlaceActorsPanel) "● " else "   "}Place Actors Panel") {
                            if (!uiState.showPlaceActorsPanel) viewModel.togglePlaceActorsPanel()
                        },
                        InWindowMenuEntry.Divider,
                        InWindowMenuEntry.Action("${if (uiState.physicsDebugVisible) "✓ " else "   "}Physics Debug") { viewModel.togglePhysicsDebug() },
                        InWindowMenuEntry.Action("${if (uiState.vehicleDebugVisible) "✓ " else "   "}Vehicle Debug") { viewModel.toggleVehicleDebug() },
                        InWindowMenuEntry.Action("${if (uiState.skeletonDebugVisible) "✓ " else "   "}Skeleton Debug") { viewModel.toggleSkeletonDebug() },
                        InWindowMenuEntry.Action("${if (uiState.terrainEnabled) "✓ " else "   "}Terrain Sculpt Mode") { viewModel.toggleTerrainEnabled() },
                    )
                },
            )
            UeToolbarDivider()

            // + Add Actor button (green icon)
            UeDropdownChip(
                menuKey = "tb_add_actor",
                icon = Icons.Outlined.AddBox,
                iconTint = UeAddGreen,
                label = "",
                itemsProvider = {
                    listOf(
                        InWindowMenuEntry.Action("Cube") { viewModel.createEntity(EntityType.CUBE) },
                        InWindowMenuEntry.Action("Sphere") { viewModel.createEntity(EntityType.SPHERE) },
                        InWindowMenuEntry.Action("Plane") { viewModel.createEntity(EntityType.PLANE) },
                        InWindowMenuEntry.Action("Cylinder") { viewModel.createEntity(EntityType.CYLINDER) },
                        InWindowMenuEntry.Action("Cone") { viewModel.createEntity(EntityType.CONE) },
                        InWindowMenuEntry.Divider,
                        InWindowMenuEntry.Action("Directional Light") { viewModel.createEntity(EntityType.DIRECTIONAL_LIGHT) },
                        InWindowMenuEntry.Action("Point Light") { viewModel.createEntity(EntityType.POINT_LIGHT) },
                        InWindowMenuEntry.Action("Spot Light") { viewModel.createEntity(EntityType.SPOT_LIGHT) },
                        InWindowMenuEntry.Divider,
                        InWindowMenuEntry.Action("Empty Folder / Group") { viewModel.createEntity(EntityType.GROUP) },
                        InWindowMenuEntry.Action("Playable Character") { viewModel.createPlayableCharacter() },
                        InWindowMenuEntry.Action("Drivable Vehicle") { viewModel.createVehicleActor() },
                        InWindowMenuEntry.Divider,
                        InWindowMenuEntry.Action("Import Asset...") { onImportFile() },
                    )
                },
            )

            // Blueprints dropdown
            UeDropdownChip(
                menuKey = "tb_blueprints",
                icon = Icons.Outlined.AccountTree,
                iconTint = TextPrimary,
                label = "",
                itemsProvider = {
                    listOf(
                        InWindowMenuEntry.Action("Open Blueprint Editor") { viewModel.setBottomDockTab(4) },
                        InWindowMenuEntry.Action("New Blueprint (.abp)") {
                            viewModel.createNewBlueprint("BP_Actor_${uiState.blueprintAssets.size + 1}")
                            viewModel.setBottomDockTab(4)
                        },
                        InWindowMenuEntry.Action("Trigger Active Blueprint") {
                            uiState.blueprintAssets.firstOrNull { it.id == uiState.selectedBlueprintId || it.enabled }
                                ?.let { viewModel.triggerBlueprint(it.id) }
                        },
                    )
                },
            )

            // Sequencer / Cinematics dropdown
            UeDropdownChip(
                menuKey = "tb_sequencer",
                icon = Icons.Outlined.MovieCreation,
                iconTint = TextPrimary,
                label = "",
                itemsProvider = {
                    listOf(
                        InWindowMenuEntry.Action("Open Sequencer / Timeline") { viewModel.setBottomDockTab(1) },
                        InWindowMenuEntry.Action("Open Skeleton Viewer") { viewModel.setBottomDockTab(2) },
                        InWindowMenuEntry.Action("Load Animation Showcase") { viewModel.loadAnimationValidationScene() },
                        InWindowMenuEntry.Action("Run Animation Self-Tests") { viewModel.runAnimationSelfTests() },
                    )
                },
            )
            UeToolbarDivider()

            // Play Control Recessed Group (exact UE5 green play / pause / stop / step / menu)
            var moreAnchor by remember { mutableStateOf(Rect.Zero) }
            Row(
                modifier = Modifier
                    .height(26.dp)
                    .background(Color(0xFF1A1A1A), RoundedCornerShape(4.dp))
                    .border(1.dp, BorderSubtle, RoundedCornerShape(4.dp))
                    .padding(horizontal = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                // Play (Green triangle)
                Box(
                    modifier = Modifier
                        .size(26.dp, 24.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .clickable {
                            if (!uiState.isPlaying) viewModel.togglePlayStop()
                            else if (uiState.simPaused) viewModel.togglePauseSimulation()
                        }
                        .testTag("toolbar_play_stop_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.PlayArrow,
                        contentDescription = "Play",
                        tint = if (uiState.isPlaying && !uiState.simPaused) UeAddGreen.copy(alpha = 0.45f) else UeAddGreen,
                        modifier = Modifier.size(19.dp),
                    )
                }
                // Pause
                Box(
                    modifier = Modifier
                        .size(24.dp, 24.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .clickable(enabled = uiState.isPlaying) { viewModel.togglePauseSimulation() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.Pause,
                        contentDescription = "Pause",
                        tint = if (uiState.isPlaying) (if (uiState.simPaused) AmberTertiary else TextPrimary) else TextMuted.copy(alpha = 0.4f),
                        modifier = Modifier.size(16.dp),
                    )
                }
                // Stop
                Box(
                    modifier = Modifier
                        .size(24.dp, 24.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .clickable(enabled = uiState.isPlaying) { viewModel.togglePlayStop() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.Stop,
                        contentDescription = "Stop",
                        tint = if (uiState.isPlaying) StatusDanger else TextMuted.copy(alpha = 0.4f),
                        modifier = Modifier.size(16.dp),
                    )
                }
                // Frame / Focus
                Box(
                    modifier = Modifier
                        .size(24.dp, 24.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .clickable { viewModel.focusSelected() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.SkipNext,
                        contentDescription = "Focus Active",
                        tint = TextSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
                // Play Options Menu
                Box(
                    modifier = Modifier
                        .size(18.dp, 24.dp)
                        .onGloballyPositioned { moreAnchor = it.boundsInRoot() }
                        .clickable {
                            menuController?.open(
                                key = "tb_play_opts",
                                anchor = moreAnchor,
                                items = listOf(
                                    InWindowMenuEntry.Action(if (uiState.isGamePreviewMode) "Exit Game Viewport" else "Game Resolution Preview") {
                                        viewModel.toggleGamePreviewMode()
                                    },
                                    InWindowMenuEntry.Action("${if (uiState.showStatsOverlay) "✓ " else "   "}Show Viewport FPS") {
                                        viewModel.toggleStatsOverlay()
                                    },
                                    InWindowMenuEntry.Action("Cycle Vehicle Cam (${uiState.vehicleCameraMode.label})") {
                                        viewModel.cycleVehicleCameraMode()
                                    },
                                ),
                                minWidthDp = 190f,
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.MoreVert, "Play Options", tint = TextSecondary, modifier = Modifier.size(12.dp))
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(BorderHairline))
    }
}

@Composable
private fun UeMenuButton(
    title: String,
    itemsProvider: () -> List<InWindowMenuEntry>,
) {
    val menuController = LocalEditorMenuController.current
    val key = "ue_menu_$title"
    val active = menuController?.activeKey == key
    var anchor by remember { mutableStateOf(Rect.Zero) }

    Box(
        modifier = Modifier
            .height(24.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(if (active) Color(0xFF2D2D2D) else Color.Transparent)
            .onGloballyPositioned { anchor = it.boundsInRoot() }
            .clickable {
                menuController?.open(key, anchor, itemsProvider(), minWidthDp = 210f)
            }
            .padding(horizontal = 8.dp)
            .testTag("menu_${title.lowercase()}"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = title,
            fontSize = 11.sp,
            color = if (active) TextPrimary else TextSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun UeWindowGlyph(icon: ImageVector, desc: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(26.dp, 24.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, desc, tint = TextSecondary, modifier = Modifier.size(14.dp))
    }
}

@Composable
private fun UeToolbarIconBtn(
    icon: ImageVector,
    desc: String,
    testTag: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(28.dp, 26.dp)
            .clip(RoundedCornerShape(3.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, desc, tint = TextSecondary, modifier = Modifier.size(17.dp))
    }
}

@Composable
private fun UeDropdownChip(
    menuKey: String,
    icon: ImageVector,
    iconTint: Color,
    label: String,
    recessed: Boolean = false,
    itemsProvider: () -> List<InWindowMenuEntry>,
) {
    val menuController = LocalEditorMenuController.current
    val active = menuController?.activeKey == menuKey
    var anchor by remember { mutableStateOf(Rect.Zero) }

    Surface(
        color = when {
            active -> Color(0xFF333333)
            recessed -> Color(0xFF151515)
            else -> Color.Transparent
        },
        shape = RoundedCornerShape(4.dp),
        border = if (recessed) BorderStroke(1.dp, BorderSubtle) else null,
        modifier = Modifier
            .height(26.dp)
            .onGloballyPositioned { anchor = it.boundsInRoot() }
            .clickable {
                menuController?.open(menuKey, anchor, itemsProvider(), minWidthDp = 215f)
            },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (label.isEmpty()) 6.dp else 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, label.ifEmpty { menuKey }, tint = iconTint, modifier = Modifier.size(15.dp))
            if (label.isNotEmpty()) {
                Text(label, fontSize = 11.sp, color = TextPrimary, maxLines = 1)
            }
            Icon(Icons.Outlined.ArrowDropDown, null, tint = TextSecondary, modifier = Modifier.size(14.dp))
        }
    }
}

@Composable
private fun UeToolbarDivider() {
    Box(
        modifier = Modifier
            .padding(horizontal = 4.dp)
            .width(1.dp)
            .height(20.dp)
            .background(Color(0xFF3A3A3A))
    )
}
