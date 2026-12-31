package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CropSquare
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Minimize
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PersonAdd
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.CharacterStudioMode
import com.example.engine.ComponentTypeUi
import com.example.engine.EditorDialogType
import com.example.engine.EditorUiState
import com.example.engine.EntityType
import com.example.engine.GameResolutionProfile
import com.example.engine.ShadowQuality
import com.example.ui.EditorViewModel
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.BorderHairline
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
        // ==================== TIER 1 + TIER 2 WITH LARGE LEFT ENGINE EMBLEM ====================
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .background(EditorBarBg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Far-left circular engine crest spanning Tier 1 & 2 (exact UE5 placement)
            Box(
                modifier = Modifier
                    .padding(start = 6.dp, end = 4.dp)
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable { viewModel.returnToLauncher() }
                    .testTag("ue_logo_launcher_button"),
                contentAlignment = Alignment.Center,
            ) {
                UeEngineCrestIcon(modifier = Modifier.size(32.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                // TIER 1: Menu Bar + Project Title + Window Glyphs
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(24.dp)
                        .padding(end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        UeMenuButton("File") {
                            listOf(
                                InWindowMenuEntry.Action("New Level") { viewModel.newEmptyScene() },
                                InWindowMenuEntry.Action("Open Project (Launcher)...") { viewModel.returnToLauncher() },
                                InWindowMenuEntry.Action("Open Level...") { viewModel.openDialog(EditorDialogType.OPEN_SCENE) },
                                InWindowMenuEntry.Action("Reload Level (${uiState.currentSceneName})") { viewModel.reloadScene() },
                                InWindowMenuEntry.Divider,
                                InWindowMenuEntry.Action("Save (${uiState.currentSceneName})") { viewModel.saveScene(uiState.currentSceneName) },
                                InWindowMenuEntry.Action("Save All") { viewModel.saveAllProjectAssets() },
                                InWindowMenuEntry.Action("Save As...") { viewModel.openDialog(EditorDialogType.SAVE_SCENE) },
                                InWindowMenuEntry.Divider,
                                InWindowMenuEntry.Action("Import Assets...") { onImportFile() },
                                InWindowMenuEntry.Action("Export / Backup Snapshot...") {
                                    viewModel.refreshProjectBackups()
                                    viewModel.openDialog(EditorDialogType.PROJECT_BACKUP_RECOVER)
                                },
                                InWindowMenuEntry.Action("Load Showcase Scene") { viewModel.resetShowcaseScene() },
                                InWindowMenuEntry.Divider,
                                InWindowMenuEntry.Action("Project Settings...") { viewModel.openDialog(EditorDialogType.SETTINGS) },
                                InWindowMenuEntry.Action("Exit Editor") { viewModel.returnToLauncher() },
                            )
                        }
                        UeMenuButton("Edit") {
                            listOf(
                                InWindowMenuEntry.Action("Undo", enabled = uiState.canUndo) { viewModel.undo() },
                                InWindowMenuEntry.Action("Redo", enabled = uiState.canRedo) { viewModel.redo() },
                                InWindowMenuEntry.Divider,
                                InWindowMenuEntry.Action("Cut", enabled = uiState.selectedEntity != null) { viewModel.cutSelectedEntities() },
                                InWindowMenuEntry.Action("Copy", enabled = uiState.selectedEntity != null) { viewModel.copySelectedEntities() },
                                InWindowMenuEntry.Action("Paste", enabled = uiState.clipboardEntities.isNotEmpty()) { viewModel.pasteEntities() },
                                InWindowMenuEntry.Action("Duplicate", enabled = uiState.selectedEntity != null) { viewModel.duplicateSelected() },
                                InWindowMenuEntry.Action("Delete", enabled = uiState.selectedEntity != null) { viewModel.requestDeleteSelectedEntity() },
                                InWindowMenuEntry.Divider,
                                InWindowMenuEntry.Action("Editor Preferences...") { viewModel.openDialog(EditorDialogType.EDITOR_PREFERENCES) },
                            )
                        }
                        UeMenuButton("World") {
                            listOf(
                                InWindowMenuEntry.Action("World Editor & Partition...") { viewModel.openWorldStudio(com.example.engine.WorldStudioMode.WORLD_EDITOR) },
                                InWindowMenuEntry.Action("Landscape Sculpt / Paint...") { viewModel.openWorldStudio(com.example.engine.WorldStudioMode.LANDSCAPE) },
                                InWindowMenuEntry.Action("Foliage Scatter / Erase...") { viewModel.openWorldStudio(com.example.engine.WorldStudioMode.FOLIAGE) },
                                InWindowMenuEntry.Action("Water Plane System...") { viewModel.openWorldStudio(com.example.engine.WorldStudioMode.WATER) },
                                InWindowMenuEntry.Action("Time of Day & Environment...") { viewModel.openWorldStudio(com.example.engine.WorldStudioMode.ENVIRONMENT) },
                                InWindowMenuEntry.Divider,
                                InWindowMenuEntry.Action("Frame All Actors") { viewModel.frameAllEntities() },
                                InWindowMenuEntry.Action("Toggle Landscape") { viewModel.setLandscapeEnabled(!uiState.landscapeState.enabled && !uiState.terrainEnabled) },
                            )
                        }
                        UeMenuButton("Actor") {
                            listOf(
                                InWindowMenuEntry.Action("Add Actor (Cube)") { viewModel.createEntity(EntityType.CUBE) },
                                InWindowMenuEntry.Action("Add Sphere") { viewModel.createEntity(EntityType.SPHERE) },
                                InWindowMenuEntry.Action("Add Cylinder") { viewModel.createEntity(EntityType.CYLINDER) },
                                InWindowMenuEntry.Action("Add Plane") { viewModel.createEntity(EntityType.PLANE) },
                                InWindowMenuEntry.Action("Add Cone") { viewModel.createEntity(EntityType.CONE) },
                                InWindowMenuEntry.Action("Add Capsule") { viewModel.createEntity(EntityType.CAPSULE) },
                                InWindowMenuEntry.Action("Add Camera") { viewModel.createCameraActor() },
                                InWindowMenuEntry.Action("Add Light (Point Light)") { viewModel.createEntity(EntityType.POINT_LIGHT) },
                                InWindowMenuEntry.Action("Add Spot Light") { viewModel.createEntity(EntityType.SPOT_LIGHT) },
                                InWindowMenuEntry.Action("Add Directional Light") { viewModel.createEntity(EntityType.DIRECTIONAL_LIGHT) },
                                InWindowMenuEntry.Action("Add Sky Light") { viewModel.createEntity(EntityType.SKY_LIGHT) },
                                InWindowMenuEntry.Action("Add Sky Atmosphere") { viewModel.createEntity(EntityType.SKY_ATMOSPHERE) },
                                InWindowMenuEntry.Action("Add Volumetric Cloud") { viewModel.createEntity(EntityType.VOLUMETRIC_CLOUD) },
                                InWindowMenuEntry.Action("Add Height Fog") { viewModel.createEntity(EntityType.EXPONENTIAL_HEIGHT_FOG) },
                                InWindowMenuEntry.Action("Add Player Start") { viewModel.createEntity(EntityType.PLAYER_START) },
                                InWindowMenuEntry.Action("Add Character") { viewModel.createPlayableCharacter() },
                                InWindowMenuEntry.Action("Add Vehicle") { viewModel.createVehicleActor() },
                                InWindowMenuEntry.Action("Add Empty Actor") { viewModel.createEntity(EntityType.GROUP) },
                                InWindowMenuEntry.Divider,
                                InWindowMenuEntry.Action("Duplicate", enabled = uiState.selectedEntity != null) { viewModel.duplicateSelected() },
                                InWindowMenuEntry.Action("Rename...", enabled = uiState.selectedEntity != null) { viewModel.openDialog(EditorDialogType.RENAME_ENTITY) },
                                InWindowMenuEntry.Action("Delete...", enabled = uiState.selectedEntity != null) { viewModel.requestDeleteSelectedEntity() },
                                InWindowMenuEntry.Divider,
                                InWindowMenuEntry.Action("Toggle Lock", enabled = uiState.selectedEntity != null) {
                                    uiState.selectedEntity?.let { viewModel.toggleEntityLocked(it.id) }
                                },
                                InWindowMenuEntry.Action("Toggle Visibility", enabled = uiState.selectedEntity != null) {
                                    uiState.selectedEntity?.let { viewModel.toggleEntityVisible(it.id, it.visible) }
                                },
                                InWindowMenuEntry.Action("Apply Impulse +Y", enabled = uiState.selectedEntity != null) {
                                    uiState.selectedEntity?.let { viewModel.applyPhysicsImpulse(it.id, com.example.engine.Vec3Data(0f, 5.5f * it.mass, 0f)) }
                                },
                                InWindowMenuEntry.Action("Raycast Ground Down", enabled = uiState.selectedEntity != null) {
                                    uiState.selectedEntity?.let { viewModel.raycastEntityDown(it.id) }
                                },
                            )
                        }
                        UeMenuButton("Tools") {
                            listOf(
                                InWindowMenuEntry.Action("Modeling Tools (Place Actors)") {
                                    if (!uiState.showPlaceActorsPanel) viewModel.togglePlaceActorsPanel()
                                },
                                InWindowMenuEntry.Action("Landscape Editor...") { viewModel.openWorldStudio(com.example.engine.WorldStudioMode.LANDSCAPE) },
                                InWindowMenuEntry.Action("Foliage Editor...") { viewModel.openWorldStudio(com.example.engine.WorldStudioMode.FOLIAGE) },
                                InWindowMenuEntry.Action("Water System...") { viewModel.openWorldStudio(com.example.engine.WorldStudioMode.WATER) },
                                InWindowMenuEntry.Action("Audio Mixer & Playback...") { viewModel.openWorldStudio(com.example.engine.WorldStudioMode.AUDIO) },
                                InWindowMenuEntry.Divider,
                                InWindowMenuEntry.Action("Material Tools (New Material)") {
                                    viewModel.setBottomDockTab(3)
                                    viewModel.openDialog(EditorDialogType.CREATE_MATERIAL)
                                },
                                InWindowMenuEntry.Action("Animation Tools (Sequencer)") { viewModel.setBottomDockTab(1) },
                                InWindowMenuEntry.Action("Compile Selected Blueprint") { viewModel.compileSelectedBlueprint() },
                                InWindowMenuEntry.Action("Physics Tools (Toggle Debug)") {
                                    viewModel.togglePhysicsDebug()
                                    if (!uiState.showRightPanel) viewModel.toggleRightPanel()
                                    viewModel.setDetailsTab(0)
                                },
                                InWindowMenuEntry.Action("Asset Tools (Content Browser)") {
                                    viewModel.setBottomDockTab(0)
                                    viewModel.refreshContentBrowserFull()
                                },
                                InWindowMenuEntry.Divider,
                                InWindowMenuEntry.Action("New Blueprint (.abp)") {
                                    viewModel.createNewBlueprint("BP_New_${uiState.blueprintAssets.size + 1}")
                                    viewModel.setBottomDockTab(4)
                                },
                                InWindowMenuEntry.Action("Graphics Diagnostics...") { viewModel.openGraphicsDiagnostics() },
                                InWindowMenuEntry.Action("GPU Stress Validation...") { viewModel.openDialog(EditorDialogType.STRESS_VALIDATION) },
                            )
                        }
                        UeMenuButton("Window") {
                            listOf(
                                InWindowMenuEntry.Action("${if (!uiState.isViewportMaximized) "✓ " else "   "}Viewport") {
                                    if (uiState.isViewportMaximized) viewModel.toggleMaximizeViewport()
                                },
                                InWindowMenuEntry.Action("${if (uiState.showRightPanel) "✓ " else "   "}World Outliner") { viewModel.toggleRightPanel() },
                                InWindowMenuEntry.Action("${if (uiState.showRightPanel && uiState.detailsTab == 0) "✓ " else "   "}Details") {
                                    if (!uiState.showRightPanel) viewModel.toggleRightPanel()
                                    viewModel.setDetailsTab(0)
                                },
                                InWindowMenuEntry.Action("${if (uiState.showBottomPanel && uiState.bottomDockTab == 0) "✓ " else "   "}Content Browser") { viewModel.setBottomDockTab(0) },
                                InWindowMenuEntry.Action("${if (uiState.showBottomPanel && uiState.bottomDockTab == 5) "✓ " else "   "}Output Log") { viewModel.setBottomDockTab(5) },
                                InWindowMenuEntry.Action("${if (uiState.showBottomPanel && uiState.bottomDockTab == 6) "✓ " else "   "}Console") { viewModel.setBottomDockTab(6) },
                                InWindowMenuEntry.Action("${if (uiState.showRightPanel && uiState.detailsTab == 2) "✓ " else "   "}World Settings") {
                                    if (!uiState.showRightPanel) viewModel.toggleRightPanel()
                                    viewModel.setDetailsTab(2)
                                },
                                InWindowMenuEntry.Divider,
                                InWindowMenuEntry.Action("${if (uiState.showBottomPanel && uiState.bottomDockTab == 3) "✓ " else "   "}Material Editor") { viewModel.setBottomDockTab(3) },
                                InWindowMenuEntry.Action("${if (uiState.showBottomPanel && uiState.bottomDockTab == 1) "✓ " else "   "}Animation Editor") { viewModel.setBottomDockTab(1) },
                                InWindowMenuEntry.Action("${if (uiState.showBottomPanel && uiState.bottomDockTab == 2) "✓ " else "   "}Skeleton Viewer") { viewModel.setBottomDockTab(2) },
                                InWindowMenuEntry.Action("${if (uiState.showBottomPanel && uiState.bottomDockTab == 4) "✓ " else "   "}Blueprint Editor") { viewModel.setBottomDockTab(4) },
                                InWindowMenuEntry.Action("${if (uiState.showPlaceActorsPanel) "✓ " else "   "}Place Actors") { viewModel.togglePlaceActorsPanel() },
                                InWindowMenuEntry.Divider,
                                InWindowMenuEntry.Action("${if (uiState.showStatsOverlay) "✓ " else "   "}Show FPS / Stats") { viewModel.toggleStatsOverlay() },
                                InWindowMenuEntry.Action("Performance Monitor...") { viewModel.openDialog(EditorDialogType.PERF_MONITOR) },
                                InWindowMenuEntry.Action(if (uiState.isViewportMaximized) "Restore Layout" else "Maximize Viewport") { viewModel.toggleMaximizeViewport() },
                                InWindowMenuEntry.Action("Reset Layout") { viewModel.resetWindowLayout() },
                            )
                        }
                        UeMenuButton("Build") {
                            buildList {
                                add(InWindowMenuEntry.Action("Build & Export Center...") { viewModel.openWorldStudio(com.example.engine.WorldStudioMode.BUILD_EXPORT) })
                                add(InWindowMenuEntry.Action("Validate Project & Assets") { viewModel.runBuildProjectValidation() })
                                add(InWindowMenuEntry.Action("Build All") { viewModel.buildAllSystems() })
                                add(InWindowMenuEntry.Action("Build Lighting") { viewModel.buildLightingReport() })
                                add(InWindowMenuEntry.Action("Build Geometry") { viewModel.buildGeometryReport() })
                                add(InWindowMenuEntry.Action("Build Navigation") { viewModel.buildNavigationReport() })
                                add(InWindowMenuEntry.Action("Build Project (Save & Validate)") { viewModel.buildProjectReport() })
                                add(InWindowMenuEntry.Action("Standalone APK Export Info...") { viewModel.requestStandaloneGameExport() })
                                add(InWindowMenuEntry.Divider)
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
                        UeMenuButton("Settings") {
                            listOf(
                                InWindowMenuEntry.Action("Project Settings (v10)...") { viewModel.openWorldStudio(com.example.engine.WorldStudioMode.PROJECT_SETTINGS) },
                                InWindowMenuEntry.Action("Editor Preferences...") { viewModel.openDialog(EditorDialogType.EDITOR_PREFERENCES) },
                                InWindowMenuEntry.Action("Environment & Time of Day...") { viewModel.openWorldStudio(com.example.engine.WorldStudioMode.ENVIRONMENT) },
                                InWindowMenuEntry.Action("Audio Master Settings...") { viewModel.openWorldStudio(com.example.engine.WorldStudioMode.AUDIO) },
                            )
                        }
                        UeMenuButton("Help") {
                            listOf(
                                InWindowMenuEntry.Action("Documentation") { viewModel.openDialog(EditorDialogType.DOCUMENTATION) },
                                InWindowMenuEntry.Action("Tutorials") { viewModel.openDialog(EditorDialogType.TUTORIALS) },
                                InWindowMenuEntry.Action("Controls & Engine Guide") { viewModel.openDialog(EditorDialogType.HELP) },
                                InWindowMenuEntry.Divider,
                                InWindowMenuEntry.Action("About ASTA ENGINE 1.0") { viewModel.openDialog(EditorDialogType.ABOUT_ENGINE) },
                            )
                        }
                    }

                    Text(
                        text = uiState.currentSceneName,
                        fontSize = 11.sp,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                    UeWindowGlyph(Icons.Outlined.Minimize, "Toggle Bottom Drawer") { viewModel.toggleBottomPanel() }
                    UeWindowGlyph(Icons.Outlined.CropSquare, "Maximize Viewport") { viewModel.toggleMaximizeViewport() }
                    UeWindowGlyph(Icons.Outlined.Close, "Return to Launcher") { viewModel.returnToLauncher() }
                }

                // TIER 2: Seamless Level Tab Strip ([▲ Untitled] seamlessly docked into Tier 3)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(24.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Row(
                        modifier = Modifier
                            .width(178.dp)
                            .height(23.dp)
                            .background(UeToolbarBg, RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        UeLevelMountainIcon(modifier = Modifier.size(13.dp))
                        Text(
                            text = uiState.currentSceneName.ifBlank { "Untitled" },
                            fontSize = 11.sp,
                            color = TextPrimary,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(modifier = Modifier.weight(1f).height(1.dp).background(Color(0xFF1E1E1E)))
                }
            }
        }

        // ==================== TIER 3: MAIN ACTION TOOLBAR (LITERAL COPY OF REFERENCE) ====================
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(35.dp)
                .background(UeToolbarBg)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // 1. Save icon
            val saveInteraction = remember { MutableInteractionSource() }
            val savePressed by saveInteraction.collectIsPressedAsState()
            Box(
                modifier = Modifier
                    .size(28.dp, 26.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (savePressed) Color(0xFF343434) else Color.Transparent)
                    .then(
                        if (savePressed) Modifier.border(1.dp, Color(0xFF606060), RoundedCornerShape(3.dp))
                        else Modifier
                    )
                    .clickable(interactionSource = saveInteraction, indication = null) {
                        viewModel.saveScene(uiState.currentSceneName)
                    }
                    .testTag("toolbar_save_button"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Save,
                    contentDescription = "Save Current Level",
                    tint = if (uiState.isDirty) AmberTertiary else if (savePressed) Color.White else Color(0xFFC8C8C8),
                    modifier = Modifier.size(17.dp),
                )
            }

            // 2. Folder + Magnifier Open icon
            val openInteraction = remember { MutableInteractionSource() }
            val openPressed by openInteraction.collectIsPressedAsState()
            Box(
                modifier = Modifier
                    .size(28.dp, 26.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (openPressed) Color(0xFF343434) else Color.Transparent)
                    .then(
                        if (openPressed) Modifier.border(1.dp, Color(0xFF606060), RoundedCornerShape(3.dp))
                        else Modifier
                    )
                    .clickable(interactionSource = openInteraction, indication = null) {
                        viewModel.openDialog(EditorDialogType.OPEN_SCENE)
                    }
                    .testTag("toolbar_open_button"),
                contentAlignment = Alignment.Center,
            ) {
                UeFolderSearchIcon(modifier = Modifier.size(18.dp))
            }

            // Undo & Redo buttons
            UeToolbarIconAction(
                icon = Icons.AutoMirrored.Filled.Undo,
                desc = "Undo",
                enabled = uiState.canUndo,
                testTag = "toolbar_undo_button",
                onClick = { viewModel.undo() },
            )
            UeToolbarIconAction(
                icon = Icons.AutoMirrored.Filled.Redo,
                desc = "Redo",
                enabled = uiState.canRedo,
                testTag = "toolbar_redo_button",
                onClick = { viewModel.redo() },
            )

            UeToolbarDivider()

            // 3. [Cube+Pointer] Selection Mode ⌄ (dark recessed pill)
            UeCustomDropdownChip(
                menuKey = "tb_selection_mode",
                label = if (uiState.showPlaceActorsPanel) "Place Actors" else "Selection Mode",
                active = uiState.showPlaceActorsPanel,
                recessed = true,
                leadingIcon = { UeCubePointerIcon(modifier = Modifier.size(15.dp)) },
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

            // 4. [3D Cube + Green Plus] Create ⌄
            UeCustomDropdownChip(
                menuKey = "tb_add_actor",
                label = "Create",
                leadingIcon = { UeCubeAddGreenIcon(modifier = Modifier.size(17.dp)) },
                itemsProvider = {
                    buildList {
                        add(InWindowMenuEntry.Action("Cube") { viewModel.createEntity(EntityType.CUBE) })
                        add(InWindowMenuEntry.Action("Sphere") { viewModel.createEntity(EntityType.SPHERE) })
                        add(InWindowMenuEntry.Action("Plane") { viewModel.createEntity(EntityType.PLANE) })
                        add(InWindowMenuEntry.Action("Cylinder") { viewModel.createEntity(EntityType.CYLINDER) })
                        add(InWindowMenuEntry.Action("Cone") { viewModel.createEntity(EntityType.CONE) })
                        add(InWindowMenuEntry.Action("Capsule") { viewModel.createEntity(EntityType.CAPSULE) })
                        add(InWindowMenuEntry.Divider)
                        add(InWindowMenuEntry.Action("Directional Light") { viewModel.createEntity(EntityType.DIRECTIONAL_LIGHT) })
                        add(InWindowMenuEntry.Action("Sky Light") { viewModel.createEntity(EntityType.SKY_LIGHT) })
                        add(InWindowMenuEntry.Action("Point Light") { viewModel.createEntity(EntityType.POINT_LIGHT) })
                        add(InWindowMenuEntry.Action("Spot Light") { viewModel.createEntity(EntityType.SPOT_LIGHT) })
                        add(InWindowMenuEntry.Action("Sky Atmosphere") { viewModel.createEntity(EntityType.SKY_ATMOSPHERE) })
                        add(InWindowMenuEntry.Action("Volumetric Cloud") { viewModel.createEntity(EntityType.VOLUMETRIC_CLOUD) })
                        add(InWindowMenuEntry.Action("Exponential Height Fog") { viewModel.createEntity(EntityType.EXPONENTIAL_HEIGHT_FOG) })
                        add(InWindowMenuEntry.Divider)
                        add(InWindowMenuEntry.Action("Player Start") { viewModel.createEntity(EntityType.PLAYER_START) })
                        add(InWindowMenuEntry.Action("Empty Actor / Folder") { viewModel.createEntity(EntityType.GROUP) })
                        add(InWindowMenuEntry.Action("Camera Actor") { viewModel.createCameraActor() })
                        add(InWindowMenuEntry.Action("Playable Character") { viewModel.createPlayableCharacter() })
                        add(InWindowMenuEntry.Action("Character Creator...") { viewModel.openCharacterStudio(CharacterStudioMode.CREATE_CHARACTER) })
                        add(InWindowMenuEntry.Action("Skeletal Mesh") { viewModel.createSkinnedCharacter() })
                        add(InWindowMenuEntry.Action("Skeleton Asset") {
                            viewModel.createNewSkeletonAsset("Skel_Custom_${uiState.skeletonAssets.size + 1}")
                            viewModel.openCharacterStudio(CharacterStudioMode.SKELETON_EDITOR)
                        })
                        add(InWindowMenuEntry.Action("Animation Blueprint") {
                            viewModel.createAnimBlueprint("ABP_Custom_${uiState.animBlueprints.size + 1}")
                            viewModel.openCharacterStudio(CharacterStudioMode.ANIMATION_BLUEPRINT)
                        })
                        add(InWindowMenuEntry.Action("Drivable Vehicle") { viewModel.createVehicleActor() })
                        val sel = uiState.selectedEntity
                        if (sel != null) {
                            val attached = sel.attachedComponents()
                            val missing = ComponentTypeUi.entries.filter { it !in attached }
                            if (missing.isNotEmpty()) {
                                add(InWindowMenuEntry.Divider)
                                missing.take(4).forEach { ct ->
                                    add(InWindowMenuEntry.Action("+ Component: ${ct.label}") { viewModel.addComponentToEntity(sel.id, ct) })
                                }
                            }
                        }
                        add(InWindowMenuEntry.Divider)
                        add(InWindowMenuEntry.Action("Import Asset...") { onImportFile() })
                    }
                },
            )

            // Quick Create Character button (ASTA 0.9)
            Surface(
                color = Color(0xFF173046),
                shape = RoundedCornerShape(4.dp),
                border = BorderStroke(1.dp, Color(0xFF389BFF)),
                modifier = Modifier
                    .height(27.dp)
                    .clickable { viewModel.openCharacterStudio(CharacterStudioMode.CREATE_CHARACTER) }
                    .testTag("toolbar_create_character_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.Outlined.PersonAdd, contentDescription = "Create Character", tint = Color(0xFF9CD0FF), modifier = Modifier.size(13.dp))
                    Text("Create Character", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1)
                }
            }

            // Character Studio Dropdown (exposes all 9 ASTA 0.9 tools cleanly on phones & tablets)
            UeCustomDropdownChip(
                menuKey = "tb_character_studio",
                label = "Character",
                active = uiState.characterStudioMode != CharacterStudioMode.NONE,
                leadingIcon = { Icon(Icons.Outlined.AccessibilityNew, contentDescription = null, tint = Color(0xFF9CD0FF), modifier = Modifier.size(15.dp)) },
                itemsProvider = {
                    listOf(
                        InWindowMenuEntry.Action("Create Character") { viewModel.openCharacterStudio(CharacterStudioMode.CREATE_CHARACTER) },
                        InWindowMenuEntry.Action("Character Editor") { viewModel.openCharacterStudio(CharacterStudioMode.CHARACTER_EDITOR) },
                        InWindowMenuEntry.Action("Skeleton Editor") { viewModel.openCharacterStudio(CharacterStudioMode.SKELETON_EDITOR) },
                        InWindowMenuEntry.Action("Animation Blueprint") { viewModel.openCharacterStudio(CharacterStudioMode.ANIMATION_BLUEPRINT) },
                        InWindowMenuEntry.Action("Retarget Animation") { viewModel.openCharacterStudio(CharacterStudioMode.RETARGET_ANIMATION) },
                        InWindowMenuEntry.Divider,
                        InWindowMenuEntry.Action("Animation Editor (Sequencer)") { viewModel.setBottomDockTab(1) },
                        InWindowMenuEntry.Action("Import Character (GLB / glTF)") { onImportFile() },
                        InWindowMenuEntry.Action("Add Animation") { viewModel.setBottomDockTab(1) },
                        InWindowMenuEntry.Action("Preview Animation") {
                            val ch = uiState.entities.firstOrNull { it.characterEnabled || it.type == EntityType.SKINNED_MESH }
                            if (ch != null) {
                                viewModel.selectEntity(ch.id)
                                viewModel.openCharacterStudio(CharacterStudioMode.CHARACTER_EDITOR)
                            } else {
                                viewModel.setBottomDockTab(1)
                            }
                        },
                    )
                },
            )

            // 5. [Blueprint Node Graph] ⌄
            UeCustomDropdownChip(
                menuKey = "tb_blueprints",
                label = "",
                active = uiState.showBottomPanel && uiState.bottomDockTab == 4,
                leadingIcon = { UeBlueprintNodesIcon(modifier = Modifier.size(16.dp)) },
                itemsProvider = {
                    buildList {
                        add(InWindowMenuEntry.Action("Open Blueprint Editor") { viewModel.setBottomDockTab(4) })
                        add(InWindowMenuEntry.Action("New Blueprint (.abp)") {
                            viewModel.createNewBlueprint("BP_Actor_${uiState.blueprintAssets.size + 1}")
                            viewModel.setBottomDockTab(4)
                        })
                        add(InWindowMenuEntry.Action("Trigger Active Blueprint") {
                            uiState.blueprintAssets.firstOrNull { it.id == uiState.selectedBlueprintId || it.enabled }
                                ?.let { viewModel.triggerBlueprint(it.id) }
                        })
                        val sel = uiState.selectedEntity
                        if (sel != null) {
                            val attached = sel.attachedComponents()
                            val missing = ComponentTypeUi.entries.filter { it !in attached }
                            if (missing.isNotEmpty()) {
                                add(InWindowMenuEntry.Divider)
                                missing.forEach { ct ->
                                    add(InWindowMenuEntry.Action("+ Add ${ct.label}") { viewModel.addComponentToEntity(sel.id, ct) })
                                }
                            }
                        }
                    }
                },
            )

            // 6. [Clapperboard] ⌄ Sequencer / Cinematics
            UeCustomDropdownChip(
                menuKey = "tb_sequencer",
                label = "",
                active = uiState.showBottomPanel && (uiState.bottomDockTab == 1 || uiState.bottomDockTab == 2),
                leadingIcon = { UeClapperboardIcon(modifier = Modifier.size(16.dp)) },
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

            // 7. Play Control Recessed Pill: [▶] [|▶] [■] [⏏▶] [⋮]
            var moreAnchor by remember { mutableStateOf(Rect.Zero) }
            val playRunning = uiState.isPlaying && !uiState.simPaused
            val playPaused = uiState.isPlaying && uiState.simPaused
            val playOptsOpen = menuController?.activeKey == "tb_play_opts"
            Row(
                modifier = Modifier
                    .height(27.dp)
                    .background(Color(0xFF1A1A1A), RoundedCornerShape(4.dp))
                    .border(1.dp, if (uiState.isPlaying) Color(0xFF3E6B3E) else Color(0xFF2D2D2D), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                // Play (Green filled triangle)
                Box(
                    modifier = Modifier
                        .size(26.dp, 22.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (playRunning) Color(0xFF1F4717) else Color.Transparent)
                        .then(
                            if (playRunning) Modifier.border(1.dp, Color(0xFF62CE46), RoundedCornerShape(3.dp))
                            else Modifier
                        )
                        .clickable {
                            if (!uiState.isPlaying) viewModel.togglePlayStop()
                            else if (uiState.simPaused) viewModel.togglePauseSimulation()
                        }
                        .testTag("toolbar_play_stop_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = "Play",
                        tint = if (playRunning) Color(0xFF7BFF5C) else Color(0xFF62CE46),
                        modifier = Modifier.size(21.dp),
                    )
                }

                // Pause / Frame Skip (|▶ glyph matching screenshot)
                Box(
                    modifier = Modifier
                        .size(24.dp, 22.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (playPaused) Color(0xFF473614) else Color.Transparent)
                        .then(
                            if (playPaused) Modifier.border(1.dp, AmberTertiary, RoundedCornerShape(3.dp))
                            else Modifier
                        )
                        .clickable(enabled = uiState.isPlaying) { viewModel.togglePauseSimulation() },
                    contentAlignment = Alignment.Center,
                ) {
                    UePauseResumeGlyph(
                        tint = if (uiState.isPlaying) (if (playPaused) AmberTertiary else Color(0xFFDCDCDC)) else Color(0xFF6E6E6E),
                        modifier = Modifier.size(15.dp),
                    )
                }

                // Stop (■)
                Box(
                    modifier = Modifier
                        .size(22.dp, 22.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .clickable(enabled = uiState.isPlaying) { viewModel.togglePlayStop() },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(
                                color = if (uiState.isPlaying) StatusDanger else Color(0xFF6E6E6E),
                                shape = RoundedCornerShape(1.5.dp),
                            )
                    )
                }

                // Step Frame / Eject (triangle over base bar matching screenshot)
                Box(
                    modifier = Modifier
                        .size(24.dp, 22.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .clickable(enabled = uiState.isPlaying) { viewModel.stepSimulationFrame() }
                        .testTag("toolbar_step_frame_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    UeStepEjectGlyph(
                        tint = if (uiState.isPlaying) TextPrimary else Color(0xFF9C9C9C),
                        modifier = Modifier.size(16.dp),
                    )
                }

                // Play options ⋮
                Box(
                    modifier = Modifier
                        .size(16.dp, 22.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (playOptsOpen) Color(0xFF233B57) else Color.Transparent)
                        .then(if (playOptsOpen) Modifier.border(1.dp, Color(0xFF389BFF), RoundedCornerShape(3.dp)) else Modifier)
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
                    Icon(
                        Icons.Outlined.MoreVert,
                        "Play Options",
                        tint = if (playOptsOpen) Color.White else TextSecondary,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }

            UeToolbarDivider()

            // Build All button
            Surface(
                color = Color(0xFF1A1A1A),
                shape = RoundedCornerShape(4.dp),
                border = BorderStroke(1.dp, Color(0xFF2D2D2D)),
                modifier = Modifier
                    .height(27.dp)
                    .clickable { viewModel.buildAllSystems() }
                    .testTag("toolbar_build_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(Icons.Filled.Build, contentDescription = "Build All", tint = AmberTertiary, modifier = Modifier.size(13.dp))
                    Text("Build", fontSize = 11.sp, color = Color(0xFFE0E0E0), maxLines = 1)
                }
            }

            // 8. [Screen+Controller] Platforms ⌄
            UeCustomDropdownChip(
                menuKey = "tb_platforms",
                label = "Platforms",
                active = uiState.isGamePreviewMode,
                leadingIcon = { UePlatformsMonitorGamepadIcon(modifier = Modifier.size(16.dp)) },
                itemsProvider = {
                    buildList {
                        GameResolutionProfile.entries.forEach { profile ->
                            add(
                                InWindowMenuEntry.Action("${if (uiState.gameResolution == profile) "● " else "   "}${profile.label}") {
                                    viewModel.setGameResolution(profile)
                                }
                            )
                        }
                        add(InWindowMenuEntry.Divider)
                        add(InWindowMenuEntry.Action(if (uiState.isGamePreviewMode) "✓ Game Preview Mode" else "   Enable Game Preview Mode") {
                            viewModel.toggleGamePreviewMode()
                        })
                        add(InWindowMenuEntry.Action("Build & Save Project") { viewModel.buildProjectReport() })
                        add(InWindowMenuEntry.Action("Project Settings...") { viewModel.openDialog(EditorDialogType.SETTINGS) })
                    }
                },
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(BorderHairline))
    }
}

@Composable
private fun UeToolbarIconAction(
    icon: ImageVector,
    desc: String,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Box(
        modifier = Modifier
            .size(26.dp, 26.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(if (pressed && enabled) Color(0xFF343434) else Color.Transparent)
            .then(
                if (pressed && enabled) Modifier.border(1.dp, Color(0xFF606060), RoundedCornerShape(3.dp))
                else Modifier
            )
            .clickable(enabled = enabled, interactionSource = interactionSource, indication = null, onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = desc,
            tint = when {
                !enabled -> Color(0xFF565656)
                pressed -> Color.White
                else -> Color(0xFFC8C8C8)
            },
            modifier = Modifier.size(16.dp),
        )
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
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    Box(
        modifier = Modifier
            .height(22.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(
                when {
                    active -> Color(0xFF233B57)
                    pressed -> Color(0xFF343434)
                    else -> Color.Transparent
                }
            )
            .then(
                if (active) Modifier.border(1.dp, Color(0xFF389BFF), RoundedCornerShape(3.dp))
                else Modifier
            )
            .onGloballyPositioned { anchor = it.boundsInRoot() }
            .clickable(interactionSource = interactionSource, indication = null) {
                menuController?.open(key, anchor, itemsProvider(), minWidthDp = 210f)
            }
            .padding(horizontal = 8.dp)
            .testTag("menu_${title.lowercase()}"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = title,
            fontSize = 11.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            color = if (active || pressed) TextPrimary else Color(0xFFB5B5B5),
            maxLines = 1,
        )
    }
}

@Composable
private fun UeWindowGlyph(icon: ImageVector, desc: String, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Box(
        modifier = Modifier
            .size(28.dp, 24.dp)
            .background(if (pressed) Color(0xFF343434) else Color.Transparent)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, desc, tint = if (pressed) Color.White else TextSecondary, modifier = Modifier.size(14.dp))
    }
}

@Composable
private fun UeCustomDropdownChip(
    menuKey: String,
    label: String,
    active: Boolean = false,
    recessed: Boolean = false,
    leadingIcon: @Composable () -> Unit,
    itemsProvider: () -> List<InWindowMenuEntry>,
) {
    val menuController = LocalEditorMenuController.current
    val isOpen = menuController?.activeKey == menuKey
    var anchor by remember { mutableStateOf(Rect.Zero) }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    Surface(
        color = when {
            isOpen -> Color(0xFF233B57)
            active -> Color(0xFF18314B)
            pressed -> Color(0xFF343434)
            recessed -> Color(0xFF141414)
            else -> Color.Transparent
        },
        shape = RoundedCornerShape(4.dp),
        border = when {
            isOpen || active -> BorderStroke(1.dp, Color(0xFF389BFF))
            pressed -> BorderStroke(1.dp, Color(0xFF606060))
            recessed -> BorderStroke(1.dp, Color(0xFF2A2A2A))
            else -> null
        },
        modifier = Modifier
            .height(27.dp)
            .onGloballyPositioned { anchor = it.boundsInRoot() }
            .clickable(interactionSource = interactionSource, indication = null) {
                menuController?.open(menuKey, anchor, itemsProvider(), minWidthDp = 215f)
            },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (label.isEmpty()) 6.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            leadingIcon()
            if (label.isNotEmpty()) {
                Text(
                    label,
                    fontSize = 11.sp,
                    fontWeight = if (active || isOpen) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (active || isOpen) Color.White else Color(0xFFE0E0E0),
                    maxLines = 1,
                )
            }
            Icon(
                Icons.Outlined.KeyboardArrowDown,
                null,
                tint = if (active || isOpen) Color(0xFF9CD0FF) else Color(0xFFA0A0A0),
                modifier = Modifier.size(13.dp),
            )
        }
    }
}

@Composable
private fun UeToolbarDivider() {
    Box(
        modifier = Modifier
            .padding(horizontal = 3.dp)
            .width(1.dp)
            .height(22.dp)
            .background(Color(0xFF383838))
    )
}

// ==================== EXACT UE5 CUSTOM VECTOR GLYPHS ====================

@Composable
private fun UeEngineCrestIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val r = size.minDimension / 2f
        val c = center
        drawCircle(color = Color(0xFF0A0A0A), radius = r)
        drawCircle(color = Color(0xFF7A7A7A), radius = r - 1.dp.toPx(), style = Stroke(width = 1.6.dp.toPx()))
        drawCircle(color = Color(0xFF333333), radius = r - 3.dp.toPx(), style = Stroke(width = 0.8.dp.toPx()))
        // Stylized metallic ASTA spire crest inside circle
        val crest = Path().apply {
            moveTo(c.x, c.y - r * 0.56f)
            lineTo(c.x + r * 0.44f, c.y + r * 0.42f)
            lineTo(c.x + r * 0.19f, c.y + r * 0.42f)
            lineTo(c.x, c.y - r * 0.04f)
            lineTo(c.x - r * 0.19f, c.y + r * 0.42f)
            lineTo(c.x - r * 0.44f, c.y + r * 0.42f)
            close()
        }
        drawPath(crest, color = Color(0xFFE6E6E6))
        drawLine(
            color = Color(0xFF0A0A0A),
            start = Offset(c.x - r * 0.2f, c.y + r * 0.16f),
            end = Offset(c.x + r * 0.2f, c.y + r * 0.16f),
            strokeWidth = 1.8.dp.toPx(),
        )
    }
}

@Composable
private fun UeLevelMountainIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.05f, h * 0.85f)
            lineTo(w * 0.38f, h * 0.20f)
            lineTo(w * 0.60f, h * 0.62f)
            lineTo(w * 0.74f, h * 0.38f)
            lineTo(w * 0.95f, h * 0.85f)
            close()
        }
        drawPath(path, color = Color(0xFFE59D24))
    }
}

@Composable
private fun UeFolderSearchIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // Back folder tab
        val folder = Path().apply {
            moveTo(w * 0.06f, h * 0.22f)
            lineTo(w * 0.38f, h * 0.22f)
            lineTo(w * 0.48f, h * 0.32f)
            lineTo(w * 0.82f, h * 0.32f)
            lineTo(w * 0.82f, h * 0.78f)
            lineTo(w * 0.06f, h * 0.78f)
            close()
        }
        drawPath(folder, color = Color(0xFF686868))
        // Magnifier circle bottom-right
        val lensCenter = Offset(w * 0.66f, h * 0.63f)
        val radius = w * 0.17f
        drawCircle(color = UeToolbarBg, radius = radius)
        drawCircle(color = Color(0xFFDCDCDC), radius = radius, style = Stroke(width = 1.5.dp.toPx()))
        drawLine(
            color = Color(0xFFDCDCDC),
            start = Offset(lensCenter.x + radius * 0.7f, lensCenter.y + radius * 0.7f),
            end = Offset(w * 0.94f, h * 0.91f),
            strokeWidth = 1.8.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

@Composable
fun UeCubePointerIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // Left/top/right faces of isometric cube
        val cube = Path().apply {
            moveTo(w * 0.44f, h * 0.08f)
            lineTo(w * 0.78f, h * 0.25f)
            lineTo(w * 0.78f, h * 0.66f)
            lineTo(w * 0.44f, h * 0.84f)
            lineTo(w * 0.10f, h * 0.66f)
            lineTo(w * 0.10f, h * 0.25f)
            close()
        }
        drawPath(cube, color = Color(0xFFE0E0E0))
        drawLine(Color(0xFF222222), Offset(w * 0.44f, h * 0.45f), Offset(w * 0.10f, h * 0.25f), strokeWidth = 1.dp.toPx())
        drawLine(Color(0xFF222222), Offset(w * 0.44f, h * 0.45f), Offset(w * 0.78f, h * 0.25f), strokeWidth = 1.dp.toPx())
        drawLine(Color(0xFF222222), Offset(w * 0.44f, h * 0.45f), Offset(w * 0.44f, h * 0.84f), strokeWidth = 1.dp.toPx())
        // Small pointer cursor bottom-right
        val arrow = Path().apply {
            moveTo(w * 0.52f, h * 0.46f)
            lineTo(w * 0.52f, h * 0.94f)
            lineTo(w * 0.67f, h * 0.80f)
            lineTo(w * 0.92f, h * 0.80f)
            close()
        }
        drawPath(arrow, color = Color(0xFF141414), style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round))
        drawPath(arrow, color = Color.White)
    }
}

@Composable
private fun UeCubeAddGreenIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val top = Path().apply {
            moveTo(w * 0.42f, h * 0.08f)
            lineTo(w * 0.76f, h * 0.24f)
            lineTo(w * 0.42f, h * 0.40f)
            lineTo(w * 0.08f, h * 0.24f)
            close()
        }
        val left = Path().apply {
            moveTo(w * 0.08f, h * 0.24f)
            lineTo(w * 0.42f, h * 0.40f)
            lineTo(w * 0.42f, h * 0.80f)
            lineTo(w * 0.08f, h * 0.64f)
            close()
        }
        val right = Path().apply {
            moveTo(w * 0.76f, h * 0.24f)
            lineTo(w * 0.42f, h * 0.40f)
            lineTo(w * 0.42f, h * 0.80f)
            lineTo(w * 0.76f, h * 0.64f)
            close()
        }
        drawPath(top, color = Color(0xFFE0E0E0))
        drawPath(left, color = Color(0xFFB4B4B4))
        drawPath(right, color = Color(0xFF8C8C8C))
        // Bright green '+' overlay bottom-right
        val cx = w * 0.72f
        val cy = h * 0.74f
        val arm = w * 0.20f
        drawLine(Color(0xFF1A1A1A), Offset(cx - arm, cy), Offset(cx + arm, cy), strokeWidth = 4.2.dp.toPx(), cap = StrokeCap.Butt)
        drawLine(Color(0xFF1A1A1A), Offset(cx, cy - arm), Offset(cx, cy + arm), strokeWidth = 4.2.dp.toPx(), cap = StrokeCap.Butt)
        drawLine(UeAddGreen, Offset(cx - arm, cy), Offset(cx + arm, cy), strokeWidth = 2.4.dp.toPx(), cap = StrokeCap.Butt)
        drawLine(UeAddGreen, Offset(cx, cy - arm), Offset(cx, cy + arm), strokeWidth = 2.4.dp.toPx(), cap = StrokeCap.Butt)
    }
}

@Composable
private fun UeBlueprintNodesIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val col = Color(0xFFD8D8D8)
        drawLine(col, Offset(w * 0.28f, h * 0.50f), Offset(w * 0.52f, h * 0.50f), strokeWidth = 1.4.dp.toPx())
        drawLine(col, Offset(w * 0.52f, h * 0.24f), Offset(w * 0.52f, h * 0.76f), strokeWidth = 1.4.dp.toPx())
        drawLine(col, Offset(w * 0.52f, h * 0.24f), Offset(w * 0.72f, h * 0.24f), strokeWidth = 1.4.dp.toPx())
        drawLine(col, Offset(w * 0.52f, h * 0.76f), Offset(w * 0.72f, h * 0.76f), strokeWidth = 1.4.dp.toPx())
        drawRoundRect(col, Offset(w * 0.08f, h * 0.36f), Size(w * 0.26f, h * 0.28f), CornerRadius(1.5.dp.toPx()))
        drawRoundRect(col, Offset(w * 0.68f, h * 0.12f), Size(w * 0.24f, h * 0.24f), CornerRadius(1.5.dp.toPx()))
        drawRoundRect(col, Offset(w * 0.68f, h * 0.64f), Size(w * 0.24f, h * 0.24f), CornerRadius(1.5.dp.toPx()))
    }
}

@Composable
private fun UeClapperboardIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val col = Color(0xFFD2D2D2)
        // Lower slate body
        drawRoundRect(
            color = col,
            topLeft = Offset(w * 0.12f, h * 0.42f),
            size = Size(w * 0.76f, h * 0.46f),
            cornerRadius = CornerRadius(1.5.dp.toPx()),
            style = Stroke(width = 1.4.dp.toPx()),
        )
        // Angled upper clapper bar
        drawLine(col, Offset(w * 0.10f, h * 0.34f), Offset(w * 0.84f, h * 0.14f), strokeWidth = 2.6.dp.toPx(), cap = StrokeCap.Round)
        // Clap stripes
        drawLine(col, Offset(w * 0.32f, h * 0.42f), Offset(w * 0.40f, h * 0.60f), strokeWidth = 1.2.dp.toPx())
        drawLine(col, Offset(w * 0.58f, h * 0.42f), Offset(w * 0.66f, h * 0.60f), strokeWidth = 1.2.dp.toPx())
    }
}

@Composable
private fun UePauseResumeGlyph(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRect(tint, topLeft = Offset(w * 0.14f, h * 0.16f), size = Size(w * 0.16f, h * 0.68f))
        val tri = Path().apply {
            moveTo(w * 0.42f, h * 0.16f)
            lineTo(w * 0.86f, h * 0.50f)
            lineTo(w * 0.42f, h * 0.84f)
            close()
        }
        drawPath(tri, color = tint)
    }
}

@Composable
private fun UeStepEjectGlyph(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val tri = Path().apply {
            moveTo(w * 0.16f, h * 0.16f)
            lineTo(w * 0.82f, h * 0.48f)
            lineTo(w * 0.16f, h * 0.80f)
            close()
        }
        drawPath(tri, color = tint)
        drawLine(
            color = tint,
            start = Offset(w * 0.14f, h * 0.86f),
            end = Offset(w * 0.86f, h * 0.86f),
            strokeWidth = 1.8.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun UePlatformsMonitorGamepadIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val col = Color(0xFFD0D0D0)
        // Monitor frame
        drawRoundRect(
            color = col,
            topLeft = Offset(w * 0.22f, h * 0.14f),
            size = Size(w * 0.68f, h * 0.50f),
            cornerRadius = CornerRadius(1.5.dp.toPx()),
            style = Stroke(width = 1.3.dp.toPx()),
        )
        drawLine(col, Offset(w * 0.56f, h * 0.64f), Offset(w * 0.56f, h * 0.78f), strokeWidth = 1.3.dp.toPx())
        drawLine(col, Offset(w * 0.42f, h * 0.78f), Offset(w * 0.70f, h * 0.78f), strokeWidth = 1.3.dp.toPx())
        // Foreground small controller on bottom-left
        drawRoundRect(
            color = Color(0xFF242424),
            topLeft = Offset(w * 0.04f, h * 0.50f),
            size = Size(w * 0.46f, h * 0.34f),
            cornerRadius = CornerRadius(3.dp.toPx()),
        )
        drawRoundRect(
            color = Color(0xFFEAEAEA),
            topLeft = Offset(w * 0.06f, h * 0.52f),
            size = Size(w * 0.42f, h * 0.30f),
            cornerRadius = CornerRadius(3.dp.toPx()),
        )
        drawCircle(Color(0xFF242424), radius = 1.2.dp.toPx(), center = Offset(w * 0.18f, h * 0.67f))
        drawCircle(Color(0xFF242424), radius = 1.2.dp.toPx(), center = Offset(w * 0.36f, h * 0.67f))
    }
}
