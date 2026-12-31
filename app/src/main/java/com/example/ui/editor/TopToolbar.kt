package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine.EditorDialogType
import com.example.engine.EditorUiState
import com.example.engine.EntityType
import com.example.engine.ShadowQuality
import com.example.ui.EditorViewModel
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyanBright
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EditorBarBg
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusLive
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun TopToolbar(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    onImportFile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = EditorBarBg,
        border = BorderStroke(0.dp, Color.Transparent),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            // Logo + Brand
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(end = 8.dp),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.asta_logo_small),
                    contentDescription = "ASTA ENGINE Logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(5.dp)),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "ASTA",
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp, letterSpacing = 1.4.sp),
                    color = TextPrimary,
                    maxLines = 1,
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "UE·STYLE",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = CyanBright,
                    modifier = Modifier
                        .background(CyanContainer, RoundedCornerShape(3.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                )
            }

            VerticalDividerLine()

            // Desktop Menus: File, Edit, Window, Tools, Build, Help
            MenuDropdownButton(
                title = "File",
                itemsProvider = {
                    listOf(
                        InWindowMenuEntry.Action("New Scene") { viewModel.newEmptyScene() },
                        InWindowMenuEntry.Action("Open Scene...") { viewModel.openDialog(EditorDialogType.OPEN_SCENE) },
                        InWindowMenuEntry.Action("Save Scene (${uiState.currentSceneName})") { viewModel.saveScene(uiState.currentSceneName) },
                        InWindowMenuEntry.Action("Save Scene As...") { viewModel.openDialog(EditorDialogType.SAVE_SCENE) },
                        InWindowMenuEntry.Divider,
                        InWindowMenuEntry.Action("Import Texture / OBJ...") { onImportFile() },
                        InWindowMenuEntry.Action("Reset Showcase Scene") { viewModel.resetShowcaseScene() },
                    )
                },
            )

            MenuDropdownButton(
                title = "Edit",
                itemsProvider = {
                    listOf(
                        InWindowMenuEntry.Action("Undo", enabled = uiState.canUndo) { viewModel.undo() },
                        InWindowMenuEntry.Action("Redo", enabled = uiState.canRedo) { viewModel.redo() },
                        InWindowMenuEntry.Divider,
                        InWindowMenuEntry.Action("Duplicate Selected") { viewModel.duplicateSelected() },
                        InWindowMenuEntry.Action("Rename Selected...") { viewModel.openDialog(EditorDialogType.RENAME_ENTITY) },
                        InWindowMenuEntry.Action("Delete Selected") {
                            uiState.selectedEntity?.let { viewModel.deleteEntity(it.id) }
                        },
                        InWindowMenuEntry.Divider,
                        InWindowMenuEntry.Action("Project Settings...") { viewModel.openDialog(EditorDialogType.SETTINGS) },
                    )
                },
            )

            MenuDropdownButton(
                title = "Window",
                itemsProvider = {
                    listOf(
                        InWindowMenuEntry.Action("${if (uiState.showRightPanel) "✓ " else "   "}Outliner & Details") { viewModel.toggleRightPanel() },
                        InWindowMenuEntry.Action("${if (uiState.showBottomPanel && uiState.bottomDockTab == 0) "✓ " else "   "}Content Browser") {
                            viewModel.setBottomDockTab(0)
                        },
                        InWindowMenuEntry.Action("${if (uiState.showBottomPanel && uiState.bottomDockTab == 1) "✓ " else "   "}Animation Timeline") {
                            viewModel.setBottomDockTab(1)
                        },
                        InWindowMenuEntry.Action("${if (uiState.showBottomPanel && uiState.bottomDockTab == 2) "✓ " else "   "}Skeleton Viewer") {
                            viewModel.setBottomDockTab(2)
                        },
                        InWindowMenuEntry.Action("${if (uiState.showStatsOverlay) "✓ " else "   "}Viewport Stats") { viewModel.toggleStatsOverlay() },
                        InWindowMenuEntry.Action("Performance Monitor...") { viewModel.openDialog(EditorDialogType.PERF_MONITOR) },
                        InWindowMenuEntry.Divider,
                        InWindowMenuEntry.Action(if (uiState.isViewportMaximized) "Restore Editor Layout" else "Maximize Viewport") {
                            viewModel.toggleMaximizeViewport()
                        },
                        InWindowMenuEntry.Action("Reset Layout") { viewModel.resetWindowLayout() },
                    )
                },
            )

            MenuDropdownButton(
                title = "Tools",
                itemsProvider = {
                    listOf(
                        InWindowMenuEntry.Action("Add Cube") { viewModel.createEntity(EntityType.CUBE) },
                        InWindowMenuEntry.Action("Add Sphere") { viewModel.createEntity(EntityType.SPHERE) },
                        InWindowMenuEntry.Action("Add Plane") { viewModel.createEntity(EntityType.PLANE) },
                        InWindowMenuEntry.Action("Add Cylinder") { viewModel.createEntity(EntityType.CYLINDER) },
                        InWindowMenuEntry.Action("Add Cone") { viewModel.createEntity(EntityType.CONE) },
                        InWindowMenuEntry.Divider,
                        InWindowMenuEntry.Action("Add Point Light") { viewModel.createEntity(EntityType.POINT_LIGHT) },
                        InWindowMenuEntry.Action("Add Spot Light") { viewModel.createEntity(EntityType.SPOT_LIGHT) },
                        InWindowMenuEntry.Action("Add Group Folder") { viewModel.createEntity(EntityType.GROUP) },
                        InWindowMenuEntry.Action("Add Drivable Vehicle") { viewModel.createVehicleActor() },
                        InWindowMenuEntry.Action("Add Skinned Character") { viewModel.createSkinnedCharacter() },
                        InWindowMenuEntry.Divider,
                        InWindowMenuEntry.Action("New PBR Material...") { viewModel.openDialog(EditorDialogType.CREATE_MATERIAL) },
                    )
                },
            )

            MenuDropdownButton(
                title = "Build",
                itemsProvider = {
                    buildList {
                        add(InWindowMenuEntry.Action("Recompile GLSL Shaders") { viewModel.recompileShadersAndBuild() })
                        add(InWindowMenuEntry.Action("Load Graphics Test Scene") { viewModel.loadGraphicsValidationScene() })
                        add(InWindowMenuEntry.Action("Load Physics Test Scene") { viewModel.loadPhysicsValidationScene() })
                        add(InWindowMenuEntry.Action("Run C++ Physics Self-Tests") { viewModel.runPhysicsSelfTests() })
                        add(InWindowMenuEntry.Action("Load Vehicle Driving Track") { viewModel.loadVehicleValidationScene() })
                        add(InWindowMenuEntry.Action("Run C++ Vehicle Self-Tests") { viewModel.runVehicleSelfTests() })
                        add(InWindowMenuEntry.Action("Load Animation Showcase") { viewModel.loadAnimationValidationScene() })
                        add(InWindowMenuEntry.Action("Run C++ Animation Self-Tests") { viewModel.runAnimationSelfTests() })
                        add(InWindowMenuEntry.Action("${if (uiState.physicsDebugVisible) "✓ " else "   "}Physics Debug Wireframe") { viewModel.togglePhysicsDebug() })
                        add(InWindowMenuEntry.Action("${if (uiState.vehicleDebugVisible) "✓ " else "   "}Vehicle Debug Wireframe") { viewModel.toggleVehicleDebug() })
                        add(InWindowMenuEntry.Action("${if (uiState.skeletonDebugVisible) "✓ " else "   "}Skeleton Debug Wireframe") { viewModel.toggleSkeletonDebug() })
                        add(InWindowMenuEntry.Action("${if (uiState.terrainEnabled) "✓ " else "   "}Procedural Terrain Ground") { viewModel.toggleTerrainEnabled() })
                        add(InWindowMenuEntry.Divider)
                        add(InWindowMenuEntry.Action("Graphics & Physics Diagnostics...") { viewModel.openGraphicsDiagnostics() })
                        add(InWindowMenuEntry.Action("GPU Stress Validation...") { viewModel.openDialog(EditorDialogType.STRESS_VALIDATION) })
                        add(InWindowMenuEntry.Divider)
                        ShadowQuality.entries.forEach { q ->
                            add(
                                InWindowMenuEntry.Action("${if (uiState.shadowQuality == q) "● " else "   "}Shadows: ${q.label} (${q.resolution}px)") {
                                    viewModel.setShadowQuality(q)
                                }
                            )
                        }
                    }
                },
            )

            MenuDropdownButton(
                title = "Help",
                itemsProvider = {
                    listOf(
                        InWindowMenuEntry.Action("Controls & Engine Guide") { viewModel.openDialog(EditorDialogType.HELP) },
                        InWindowMenuEntry.Action("About ASTA ENGINE") {
                            viewModel.setStatus("ASTA ENGINE v0.6 · C++17 · OpenGL ES 3.0 PBR + Physics + Vehicles + Animation")
                        },
                    )
                },
            )

            Spacer(modifier = Modifier.width(12.dp))
            VerticalDividerLine()
            Spacer(modifier = Modifier.width(6.dp))

            // Quick Actions: Save, Undo, Redo
            ToolbarActionButton(
                icon = Icons.Outlined.Save,
                label = "Save",
                testTag = "toolbar_save_button",
                onClick = { viewModel.saveScene(uiState.currentSceneName) },
            )
            ToolbarActionButton(
                icon = Icons.AutoMirrored.Outlined.Undo,
                label = "Undo",
                enabled = uiState.canUndo,
                testTag = "toolbar_undo_button",
                onClick = { viewModel.undo() },
            )
            ToolbarActionButton(
                icon = Icons.AutoMirrored.Outlined.Redo,
                label = "Redo",
                enabled = uiState.canRedo,
                testTag = "toolbar_redo_button",
                onClick = { viewModel.redo() },
            )

            Spacer(modifier = Modifier.width(8.dp))
            VerticalDividerLine()
            Spacer(modifier = Modifier.width(8.dp))

            // Play / Stop Button
            Surface(
                color = if (uiState.isPlaying) StatusDanger.copy(alpha = 0.2f) else StatusLive.copy(alpha = 0.18f),
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, if (uiState.isPlaying) StatusDanger else StatusLive),
                modifier = Modifier
                    .height(30.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { viewModel.togglePlayStop() }
                    .testTag("toolbar_play_stop_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = if (uiState.isPlaying) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                        contentDescription = if (uiState.isPlaying) "Stop" else "Play",
                        tint = if (uiState.isPlaying) StatusDanger else StatusLive,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = if (uiState.isPlaying) "Stop" else "Play",
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                        color = if (uiState.isPlaying) StatusDanger else StatusLive,
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Settings
            ToolbarActionButton(
                icon = Icons.Outlined.Settings,
                label = "Settings",
                testTag = "toolbar_settings_button",
                onClick = { viewModel.openDialog(EditorDialogType.SETTINGS) },
            )
        }
    }
}

@Composable
private fun MenuDropdownButton(
    title: String,
    itemsProvider: () -> List<InWindowMenuEntry>,
) {
    val menuController = LocalEditorMenuController.current
    val menuKey = "toolbar_$title"
    val expanded = menuController?.activeKey == menuKey
    var anchorBounds by remember { mutableStateOf(Rect.Zero) }

    Box(
        modifier = Modifier
            .height(30.dp)
            .clip(RoundedCornerShape(5.dp))
            .onGloballyPositioned { anchorBounds = it.boundsInRoot() }
            .clickable {
                menuController?.open(
                    key = menuKey,
                    anchor = anchorBounds,
                    items = itemsProvider(),
                    minWidthDp = 196f,
                )
            }
            .padding(horizontal = 8.dp)
            .testTag("menu_${title.lowercase()}"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
            color = if (expanded) CyanBright else TextSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun ToolbarActionButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    testTag: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .height(30.dp)
            .clip(RoundedCornerShape(5.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 7.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (enabled) TextPrimary else TextMuted.copy(alpha = 0.5f),
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
            color = if (enabled) TextSecondary else TextMuted.copy(alpha = 0.5f),
            maxLines = 1,
        )
    }
}

@Composable
private fun VerticalDividerLine() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(22.dp)
            .background(BorderSubtle)
    )
}
