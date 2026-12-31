package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Grid4x4
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.OpenWith
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.CameraViewPreset
import com.example.engine.CharacterCameraModeUi
import com.example.engine.EditorDialogType
import com.example.engine.EditorUiState
import com.example.engine.GizmoAxisLock
import com.example.engine.MobileControlsConfig
import com.example.engine.ProjectionMode
import com.example.engine.RenderMode
import com.example.engine.TransformTool
import kotlin.math.hypot
import kotlin.math.roundToInt
import com.example.ui.EditorViewModel
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.AxisBlue
import com.example.ui.theme.AxisGreen
import com.example.ui.theme.AxisRed
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyanBright
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusLive
import com.example.ui.theme.SurfaceChip
import com.example.ui.theme.SurfacePanel
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.UeToolbarBg
import java.util.Locale

private val UeActiveBlue = Color(0xFF389BFF)

/**
 * Literal Unreal Engine 5 Viewport Header Bar docked ABOVE the OpenGL ES 3.0 surface.
 */
@Composable
fun ViewportHeaderBar(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    modifier: Modifier = Modifier,
) {
    val menuController = LocalEditorMenuController.current
    val snap = uiState.snapSettings

    Column(modifier = modifier.fillMaxWidth().background(UeToolbarBg)) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val minRowWidth = maxWidth
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .widthIn(min = minRowWidth)
                    .height(29.dp)
                    .background(Color(0xFF202020))
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // LEFT CLUSTER: [Cube+Arrow ⌄] [↖] [✥] [↻] [⊡] | [🌐] ⋮ [🧲 ⌄] [📐 0 ⌄] [🟦 10 ⌄] [↻ 90° ⌄]
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    // Viewport Options [Cube+Pointer ⌄]
                    VpCustomDropdownButton(
                        menuKey = "vp_options_cube",
                        label = "",
                        active = false,
                        recessed = false,
                        testTag = "viewport_options_menu",
                        leadingIcon = { UeCubePointerIcon(modifier = Modifier.size(15.dp)) },
                        itemsProvider = {
                            buildList {
                                add(InWindowMenuEntry.Action("${if (uiState.lightingEnabled) "✓ " else "   "}Lighting") { viewModel.toggleLightingEnabled() })
                                add(InWindowMenuEntry.Action("${if (uiState.showGrid) "✓ " else "   "}Show Grid") { viewModel.toggleGrid() })
                                add(InWindowMenuEntry.Action("${if (uiState.showAxes) "✓ " else "   "}Show World Axes") { viewModel.toggleAxes() })
                                add(InWindowMenuEntry.Action("${if (uiState.showStatsOverlay) "✓ " else "   "}Show FPS") { viewModel.toggleStatsOverlay() })
                                add(InWindowMenuEntry.Divider)
                                add(InWindowMenuEntry.Action("Focus Selected (F)") { viewModel.focusSelected() })
                                add(InWindowMenuEntry.Action("Frame All Actors") { viewModel.frameAllEntities() })
                                add(InWindowMenuEntry.Action("Reset Camera") { viewModel.resetCamera() })
                                add(InWindowMenuEntry.Divider)
                                listOf(0.5f, 1.0f, 2.0f, 4.0f).forEach { spd ->
                                    add(
                                        InWindowMenuEntry.Action("${if (kotlin.math.abs(uiState.cameraSpeedMultiplier - spd) < 0.05f) "● " else "   "}Camera Speed: ${spd}x") {
                                            viewModel.setCameraSpeedMultiplier(spd)
                                        }
                                    )
                                }
                                add(InWindowMenuEntry.Divider)
                                listOf("Default", "Wide Viewport", "Tall Inspector", "Animation Focus").forEach { preset ->
                                    add(
                                        InWindowMenuEntry.Action("${if (uiState.activeLayoutPreset == preset) "● " else "   "}Layout: $preset") {
                                            viewModel.setEditorLayoutPreset(preset)
                                        }
                                    )
                                }
                            }
                        },
                    )

                    // Select (Up-left pointer arrow)
                    VpCustomToolBox(
                        active = uiState.transformTool == TransformTool.SELECT,
                        testTag = "tool_select",
                        onClick = { viewModel.setTransformTool(TransformTool.SELECT) },
                    ) { tint -> UePointerArrowIcon(tint = tint, modifier = Modifier.size(14.dp)) }

                    // Move (4-way arrow, blue when active)
                    VpToolIcon(
                        icon = Icons.Outlined.OpenWith,
                        desc = "Move",
                        active = uiState.transformTool == TransformTool.TRANSLATE,
                        testTag = "tool_translate",
                        onClick = { viewModel.setTransformTool(TransformTool.TRANSLATE) },
                    )

                    // Rotate (Circular arc arrow)
                    VpCustomToolBox(
                        active = uiState.transformTool == TransformTool.ROTATE,
                        testTag = "tool_rotate",
                        onClick = { viewModel.setTransformTool(TransformTool.ROTATE) },
                    ) { tint -> UeRotateArcIcon(tint = tint, modifier = Modifier.size(14.dp)) }

                    // Scale (Cornered inner box)
                    VpCustomToolBox(
                        active = uiState.transformTool == TransformTool.SCALE,
                        testTag = "tool_scale",
                        onClick = { viewModel.setTransformTool(TransformTool.SCALE) },
                    ) { tint -> UeScaleBoxIcon(tint = tint, modifier = Modifier.size(14.dp)) }

                    // Gizmo Axis Lock pills (All / X / Y / Z) when Move/Rotate/Scale is active
                    if (uiState.transformTool != TransformTool.SELECT) {
                        VpDivider()
                        GizmoAxisLock.entries.forEach { axis ->
                            val axisActive = uiState.gizmoAxisLock == axis
                            val axisColor = when (axis) {
                                GizmoAxisLock.FREE -> UeActiveBlue
                                GizmoAxisLock.X -> AxisRed
                                GizmoAxisLock.Y -> AxisGreen
                                GizmoAxisLock.Z -> AxisBlue
                            }
                            Box(
                                modifier = Modifier
                                    .height(21.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(if (axisActive) axisColor.copy(alpha = 0.28f) else Color(0xFF151515))
                                    .border(
                                        1.dp,
                                        if (axisActive) axisColor else Color(0xFF2C2C2C),
                                        RoundedCornerShape(3.dp),
                                    )
                                    .clickable { viewModel.setGizmoAxisLock(axis) }
                                    .padding(horizontal = 6.dp)
                                    .testTag("axis_lock_${axis.name.lowercase()}"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = axis.label,
                                    fontSize = 9.5.sp,
                                    fontWeight = if (axisActive) FontWeight.Bold else FontWeight.Medium,
                                    color = if (axisActive) Color.White else axisColor.copy(alpha = 0.85f),
                                )
                            }
                        }
                    }

                    VpDivider()

                    // World / Local coordinate space toggle (Globe)
                    VpToolIcon(
                        icon = Icons.Outlined.Public,
                        desc = if (snap.localSpace) "Local Space" else "World Space",
                        active = snap.localSpace,
                        testTag = "viewport_space_toggle",
                        onClick = { viewModel.setLocalSpace(!snap.localSpace) },
                    )

                    // Small 3-dot grip divider matching UE5
                    Icon(
                        Icons.Outlined.MoreVert,
                        contentDescription = null,
                        tint = Color(0xFF5E5E5E),
                        modifier = Modifier.size(11.dp),
                    )

                    // Surface / Actor Snap Magnet [🧲 ⌄]
                    VpCustomDropdownButton(
                        menuKey = "vp_surface_snap",
                        label = "",
                        active = snap.gridSnapEnabled || snap.rotSnapEnabled || snap.scaleSnapEnabled,
                        recessed = true,
                        testTag = "viewport_surface_snap",
                        leadingIcon = { tint -> UeMagnetIcon(tint = tint, modifier = Modifier.size(13.dp)) },
                        itemsProvider = {
                            listOf(
                                InWindowMenuEntry.Action(
                                    "${if (snap.gridSnapEnabled && snap.rotSnapEnabled) "✓ " else "   "}Enable All Snapping"
                                ) {
                                    val enable = !(snap.gridSnapEnabled && snap.rotSnapEnabled)
                                    viewModel.setGridSnap(enable, snap.gridSnapSize)
                                    viewModel.setRotSnap(enable, snap.rotSnapDeg)
                                },
                                InWindowMenuEntry.Action(
                                    "${if (snap.gridSnapEnabled) "✓ " else "   "}Grid Position Snap"
                                ) { viewModel.setGridSnap(!snap.gridSnapEnabled, snap.gridSnapSize) },
                                InWindowMenuEntry.Action(
                                    "${if (snap.rotSnapEnabled) "✓ " else "   "}Angle Rotation Snap"
                                ) { viewModel.setRotSnap(!snap.rotSnapEnabled, snap.rotSnapDeg) },
                                InWindowMenuEntry.Action(
                                    "${if (snap.scaleSnapEnabled) "✓ " else "   "}Scale Snap"
                                ) { viewModel.setScaleSnap(!snap.scaleSnapEnabled, snap.scaleSnapStep) },
                            )
                        },
                    )

                    // Scale / Vertex Snap (`0 ⌄`)
                    VpCustomDropdownButton(
                        menuKey = "vp_scale_snap",
                        label = if (snap.scaleSnapEnabled) formatSnap(snap.scaleSnapStep) else "0",
                        active = snap.scaleSnapEnabled,
                        recessed = false,
                        testTag = "viewport_scale_snap",
                        leadingIcon = { tint -> UeSnapAngleHookIcon(tint = tint, modifier = Modifier.size(13.dp)) },
                        itemsProvider = {
                            buildList {
                                add(
                                    InWindowMenuEntry.Action(
                                        if (snap.scaleSnapEnabled) "✓ Scale Snap Enabled" else "   Enable Scale Snap"
                                    ) { viewModel.setScaleSnap(!snap.scaleSnapEnabled, snap.scaleSnapStep) }
                                )
                                add(InWindowMenuEntry.Divider)
                                listOf(0.1f, 0.25f, 0.5f, 1f).forEach { step ->
                                    add(
                                        InWindowMenuEntry.Action(
                                            "${if (snap.scaleSnapStep == step) "● " else "   "}${formatSnap(step)}"
                                        ) { viewModel.setScaleSnap(true, step) }
                                    )
                                }
                            }
                        },
                    )

                    // Grid Snap (`10 ⌄` with blue grid icon)
                    VpDropdownButton(
                        menuKey = "vp_grid_snap",
                        icon = Icons.Outlined.Grid4x4,
                        label = if (snap.gridSnapEnabled) formatSnap(snap.gridSnapSize) else "10",
                        active = snap.gridSnapEnabled,
                        recessed = false,
                        testTag = "viewport_grid_snap",
                        itemsProvider = {
                            buildList {
                                add(
                                    InWindowMenuEntry.Action(
                                        if (snap.gridSnapEnabled) "✓ Grid Snap Enabled" else "   Enable Grid Snap"
                                    ) { viewModel.setGridSnap(!snap.gridSnapEnabled, snap.gridSnapSize) }
                                )
                                add(InWindowMenuEntry.Divider)
                                listOf(0.25f, 0.5f, 1f, 2f, 5f, 10f).forEach { sz ->
                                    add(
                                        InWindowMenuEntry.Action(
                                            "${if (snap.gridSnapSize == sz) "● " else "   "}${formatSnap(sz)}"
                                        ) { viewModel.setGridSnap(true, sz) }
                                    )
                                }
                            }
                        },
                    )

                    // Rotation Snap (`90° ⌄` with blue arc icon)
                    VpCustomDropdownButton(
                        menuKey = "vp_rot_snap",
                        label = "${snap.rotSnapDeg.toInt()}°",
                        active = snap.rotSnapEnabled,
                        recessed = false,
                        testTag = "viewport_rot_snap",
                        leadingIcon = { tint -> UeRotateArcIcon(tint = tint, modifier = Modifier.size(13.dp)) },
                        itemsProvider = {
                            buildList {
                                add(
                                    InWindowMenuEntry.Action(
                                        if (snap.rotSnapEnabled) "✓ Rotation Snap Enabled" else "   Enable Rotation Snap"
                                    ) { viewModel.setRotSnap(!snap.rotSnapEnabled, snap.rotSnapDeg) }
                                )
                                add(InWindowMenuEntry.Divider)
                                listOf(5f, 10f, 15f, 30f, 45f, 90f).forEach { deg ->
                                    add(
                                        InWindowMenuEntry.Action(
                                            "${if (snap.rotSnapDeg == deg) "● " else "   "}${deg.toInt()}°"
                                        ) { viewModel.setRotSnap(true, deg) }
                                    )
                                }
                            }
                        },
                    )
                }

                Spacer(Modifier.weight(1f).widthIn(min = 10.dp))

                // RIGHT CLUSTER: [📹 Perspective ⌄] [🌗 Lit ⌄] [👁 ⌄] [⏱ ⌄] [✨] [⚙ ⌄] [⋮] [⊞]
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    VpDropdownButton(
                        menuKey = "vp_projection",
                        icon = Icons.Outlined.Videocam,
                        label = uiState.cameraPreset.label,
                        active = uiState.projectionMode != ProjectionMode.PERSPECTIVE || uiState.cameraPreset != CameraViewPreset.PERSPECTIVE,
                        recessed = true,
                        testTag = "viewport_projection_toggle",
                        itemsProvider = {
                            buildList {
                                CameraViewPreset.entries.forEach { preset ->
                                    add(
                                        InWindowMenuEntry.Action(
                                            "${if (uiState.cameraPreset == preset) "● " else "   "}${preset.label}"
                                        ) { viewModel.setCameraViewPreset(preset) }
                                    )
                                }
                                add(InWindowMenuEntry.Divider)
                                ProjectionMode.entries.forEach { mode ->
                                    add(
                                        InWindowMenuEntry.Action(
                                            "${if (uiState.projectionMode == mode) "● " else "   "}${mode.label}"
                                        ) { viewModel.setProjectionMode(mode) }
                                    )
                                }
                            }
                        },
                    )

                    // Direct 1-tap Camera View Presets: Top | Front | Side | Persp
                    CameraViewPreset.entries.forEach { preset ->
                        val activePreset = uiState.cameraPreset == preset
                        Box(
                            modifier = Modifier
                                .height(22.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(if (activePreset) Color(0xFF18314B) else Color(0xFF151515))
                                .border(
                                    1.dp,
                                    if (activePreset) UeActiveBlue else Color(0xFF2C2C2C),
                                    RoundedCornerShape(3.dp),
                                )
                                .clickable { viewModel.setCameraViewPreset(preset) }
                                .padding(horizontal = 6.dp)
                                .testTag("cam_preset_${preset.name.lowercase()}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = preset.label,
                                fontSize = 9.5.sp,
                                fontWeight = if (activePreset) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (activePreset) Color.White else Color(0xFFD0D0D0),
                                maxLines = 1,
                            )
                        }
                    }

                    VpCustomDropdownButton(
                        menuKey = "vp_lit",
                        label = if (!uiState.lightingEnabled && uiState.renderMode == RenderMode.LIT) "Lit (Off)" else uiState.renderMode.label,
                        active = uiState.renderMode != RenderMode.LIT || !uiState.lightingEnabled,
                        recessed = true,
                        testTag = "viewport_lit_menu",
                        leadingIcon = { tint -> UeLitSphereIcon(tint = tint, modifier = Modifier.size(13.dp)) },
                        itemsProvider = {
                            buildList {
                                RenderMode.entries.forEach { mode ->
                                    add(
                                        InWindowMenuEntry.Action(
                                            "${if (uiState.renderMode == mode) "● " else "   "}${mode.label}"
                                        ) { viewModel.setRenderMode(mode) }
                                    )
                                }
                                add(InWindowMenuEntry.Divider)
                                add(
                                    InWindowMenuEntry.Action(
                                        "${if (uiState.lightingEnabled) "✓ " else "   "}Scene Lighting"
                                    ) { viewModel.toggleLightingEnabled() }
                                )
                            }
                        },
                    )

                    VpDropdownButton(
                        menuKey = "vp_show",
                        icon = Icons.Outlined.Visibility,
                        label = "",
                        active = !uiState.showGrid || !uiState.showAxes || !uiState.showGizmos ||
                            uiState.physicsDebugVisible || uiState.vehicleDebugVisible ||
                            uiState.skeletonDebugVisible || uiState.showStatsOverlay,
                        recessed = true,
                        testTag = "viewport_show_menu",
                        itemsProvider = {
                            listOf(
                                InWindowMenuEntry.Action("${if (uiState.lightingEnabled) "✓ " else "   "}Lighting") { viewModel.toggleLightingEnabled() },
                                InWindowMenuEntry.Action("${if (uiState.showGrid) "✓ " else "   "}Grid") { viewModel.toggleGrid() },
                                InWindowMenuEntry.Action("${if (uiState.showAxes) "✓ " else "   "}World Axes") { viewModel.toggleAxes() },
                                InWindowMenuEntry.Action("${if (uiState.showGizmos) "✓ " else "   "}Transform Gizmo") { viewModel.toggleGizmos() },
                                InWindowMenuEntry.Divider,
                                InWindowMenuEntry.Action("${if (uiState.physicsDebugVisible) "✓ " else "   "}Physics Debug") { viewModel.togglePhysicsDebug() },
                                InWindowMenuEntry.Action("${if (uiState.vehicleDebugVisible) "✓ " else "   "}Vehicle Debug") { viewModel.toggleVehicleDebug() },
                                InWindowMenuEntry.Action("${if (uiState.skeletonDebugVisible) "✓ " else "   "}Skeleton Debug") { viewModel.toggleSkeletonDebug() },
                                InWindowMenuEntry.Action("${if (uiState.terrainEnabled) "✓ " else "   "}Terrain") { viewModel.toggleTerrainEnabled() },
                                InWindowMenuEntry.Divider,
                                InWindowMenuEntry.Action("${if (uiState.showStatsOverlay) "✓ " else "   "}Show FPS") { viewModel.toggleStatsOverlay() },
                            )
                        },
                    )

                    VpDropdownButton(
                        menuKey = "vp_cam",
                        icon = Icons.Outlined.Speed,
                        label = "",
                        active = false,
                        recessed = true,
                        testTag = "viewport_camera_menu",
                        itemsProvider = {
                            listOf(
                                InWindowMenuEntry.Action("Focus Selected (F)") { viewModel.focusSelected() },
                                InWindowMenuEntry.Action("Reset Camera") { viewModel.resetCamera() },
                                InWindowMenuEntry.Divider,
                                InWindowMenuEntry.Action("Vehicle Cam: ${uiState.vehicleCameraMode.label}") { viewModel.cycleVehicleCameraMode() },
                                InWindowMenuEntry.Action("Performance Monitor...") { viewModel.openDialog(EditorDialogType.PERF_MONITOR) },
                            )
                        },
                    )

                    // Gold square with curved arrow + sparkles (literal copy of UE5 icon)
                    Box(
                        modifier = Modifier
                            .size(23.dp, 22.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (uiState.isGamePreviewMode) Color(0xFFFFCA3A) else Color(0xFFF7B519))
                            .then(
                                if (uiState.isGamePreviewMode) Modifier.border(1.5.dp, Color.White, RoundedCornerShape(4.dp))
                                else Modifier
                            )
                            .clickable { viewModel.toggleGamePreviewMode() }
                            .testTag("viewport_realtime_gold_toggle"),
                        contentAlignment = Alignment.Center,
                    ) {
                        UeGoldSparkleArrowIcon(modifier = Modifier.size(15.dp))
                    }

                    // Settings gear with dropdown chevron [⚙ ⌄]
                    VpDropdownButton(
                        menuKey = "vp_settings",
                        icon = Icons.Outlined.Settings,
                        label = "",
                        active = false,
                        recessed = true,
                        testTag = "viewport_settings_button",
                        itemsProvider = {
                            listOf(
                                InWindowMenuEntry.Action("Project Settings...") { viewModel.openDialog(EditorDialogType.SETTINGS) },
                                InWindowMenuEntry.Action("Editor Preferences...") { viewModel.openDialog(EditorDialogType.EDITOR_PREFERENCES) },
                                InWindowMenuEntry.Divider,
                                InWindowMenuEntry.Action("${if (uiState.lightingEnabled) "✓ " else "   "}Scene Lighting") { viewModel.toggleLightingEnabled() },
                                InWindowMenuEntry.Action("${if (uiState.showStatsOverlay) "✓ " else "   "}Show Viewport FPS") { viewModel.toggleStatsOverlay() },
                                InWindowMenuEntry.Action("Reset Camera") { viewModel.resetCamera() },
                            )
                        },
                    )

                    // 3 vertical dots
                    var vpMoreAnchor by remember { mutableStateOf(Rect.Zero) }
                    val moreOpen = menuController?.activeKey == "vp_more_menu"
                    Box(
                        modifier = Modifier
                            .size(18.dp, 22.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(if (moreOpen) Color(0xFF233B57) else Color.Transparent)
                            .then(if (moreOpen) Modifier.border(1.dp, UeActiveBlue, RoundedCornerShape(3.dp)) else Modifier)
                            .onGloballyPositioned { vpMoreAnchor = it.boundsInRoot() }
                            .clickable {
                                menuController?.open(
                                    key = "vp_more_menu",
                                    anchor = vpMoreAnchor,
                                    items = buildList {
                                        add(InWindowMenuEntry.Action("${if (uiState.lightingEnabled) "✓ " else "   "}Lighting Enabled") { viewModel.toggleLightingEnabled() })
                                        add(InWindowMenuEntry.Divider)
                                        listOf("Default", "Wide Viewport", "Tall Inspector", "Animation Focus").forEach { preset ->
                                            add(
                                                InWindowMenuEntry.Action("${if (uiState.activeLayoutPreset == preset) "● " else "   "}Layout: $preset") {
                                                    viewModel.setEditorLayoutPreset(preset)
                                                }
                                            )
                                        }
                                        add(InWindowMenuEntry.Divider)
                                        add(InWindowMenuEntry.Action("Editor Preferences...") { viewModel.openDialog(EditorDialogType.EDITOR_PREFERENCES) })
                                    },
                                    minWidthDp = 195f,
                                )
                            }
                            .testTag("viewport_more_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Outlined.MoreVert,
                            "Viewport Layout & Options",
                            tint = if (moreOpen) Color.White else TextSecondary,
                            modifier = Modifier.size(13.dp),
                        )
                    }

                    // 4-pane / Maximize toggle [⊞]
                    VpToolIcon(
                        icon = Icons.Outlined.GridView,
                        desc = "Maximize Viewport",
                        active = uiState.isViewportMaximized,
                        testTag = "viewport_maximize_button",
                        onClick = { viewModel.toggleMaximizeViewport() },
                    )
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(BorderHairline))
    }
}

/**
 * Clean Unreal Engine 5 Viewport Overlay rendered ON top of the GLES surface.
 */
@Composable
fun ViewportOverlay(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        if (uiState.showStatsOverlay) {
            val t = uiState.telemetry
            Text(
                text = String.format(
                    Locale.US,
                    "%.0f FPS  %.1f ms  DC %d  TR %d  PH %d  VH %d",
                    t.fps, t.frameTimeMs, t.drawCalls, t.triangles, t.physicsBodies, t.vehicleCount
                ),
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                color = if (uiState.isPlaying) StatusLive else Color(0xFF7BE87E),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
                    .background(Color.Black.copy(alpha = 0.42f), RoundedCornerShape(2.dp))
                    .clickable { viewModel.openDialog(EditorDialogType.PERF_MONITOR) }
                    .padding(horizontal = 4.dp, vertical = 1.dp)
                    .testTag("viewport_stats_pill"),
            )
        }

        // Exact UE5 bottom-left Z / Y / X coordinate axis gizmo triad
        AxisTriadOverlay(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 10.dp, bottom = 10.dp)
                .size(46.dp),
        )

        val hasActiveVehicle = uiState.isPlaying && (uiState.telemetry.vehicleCount > 0 || uiState.entities.any { it.vehicleEnabled })
        if (hasActiveVehicle) {
            var leftPressed by remember { mutableStateOf(false) }
            var rightPressed by remember { mutableStateOf(false) }
            var gasPressed by remember { mutableStateOf(false) }
            var brakePressed by remember { mutableStateOf(false) }
            var handbrakePressed by remember { mutableStateOf(false) }

            LaunchedEffect(leftPressed, rightPressed, gasPressed, brakePressed, handbrakePressed) {
                val steer = (if (rightPressed) 1f else 0f) - (if (leftPressed) 1f else 0f)
                val throttle = if (gasPressed) 1f else 0f
                val brake = if (brakePressed) 1f else 0f
                viewModel.setVehicleTouchInput(throttle, brake, steer, handbrakePressed)
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 62.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                HoldDrivingButton(
                    label = "◀ L",
                    active = leftPressed,
                    accent = CyanPrimary,
                    testTag = "drive_steer_left",
                    onHoldChange = { leftPressed = it },
                )
                HoldDrivingButton(
                    label = "R ▶",
                    active = rightPressed,
                    accent = CyanPrimary,
                    testTag = "drive_steer_right",
                    onHoldChange = { rightPressed = it },
                )
            }

            val t = uiState.telemetry
            val gearText = when {
                t.vehicleGear < 0 -> "R"
                t.vehicleGear == 0 -> "N"
                else -> "G${t.vehicleGear}"
            }
            Surface(
                color = SurfacePanel.copy(alpha = 0.88f),
                shape = RoundedCornerShape(4.dp),
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp)
                    .testTag("vehicle_speedometer_hud"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = String.format(Locale.US, "%.0f", t.vehicleSpeedKmh),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = CyanBright,
                        )
                        Text("km/h", fontSize = 8.sp, color = TextSecondary)
                    }
                    VpDivider()
                    Text(
                        text = gearText,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (t.vehicleGear < 0) AmberTertiary else StatusLive,
                    )
                    Text(
                        text = String.format(Locale.US, "%.0f RPM", t.vehicleRpm),
                        fontSize = 9.sp,
                        color = TextPrimary,
                    )
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(3.dp))
                            .background(SurfaceChip)
                            .border(1.dp, BorderSubtle, RoundedCornerShape(3.dp))
                            .clickable { viewModel.resetActiveVehicle() }
                            .padding(horizontal = 7.dp, vertical = 4.dp)
                            .testTag("drive_reset_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Reset", fontSize = 9.sp, color = AmberTertiary)
                    }
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 8.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                HoldDrivingButton(
                    label = "HB",
                    active = handbrakePressed,
                    accent = AmberTertiary,
                    testTag = "drive_handbrake",
                    onHoldChange = { handbrakePressed = it },
                )
                HoldDrivingButton(
                    label = "BRK",
                    active = brakePressed,
                    accent = StatusDanger,
                    testTag = "drive_brake_reverse",
                    onHoldChange = { brakePressed = it },
                )
                HoldDrivingButton(
                    label = "GAS",
                    active = gasPressed,
                    accent = StatusLive,
                    testTag = "drive_throttle",
                    onHoldChange = { gasPressed = it },
                )
            }
        }

        val activeChar = uiState.entities.firstOrNull { it.characterEnabled }
        val hasActiveCharacter = uiState.isPlaying && !hasActiveVehicle && activeChar != null
        if (hasActiveCharacter) {
            val hudCfg = uiState.mobileControlsConfig
            val editingHud = uiState.editingMobileControls
            val density = LocalDensity.current

            var joyX by remember { mutableFloatStateOf(0f) }
            var joyY by remember { mutableFloatStateOf(0f) }
            var runToggled by remember { mutableStateOf(false) }
            var crouchToggled by remember { mutableStateOf(false) }
            var jumpPressed by remember { mutableStateOf(false) }

            DisposableEffect(Unit) {
                onDispose {
                    viewModel.setCharacterTouchInput(0f, 0f, false, false, false)
                }
            }

            LaunchedEffect(joyX, joyY, runToggled, crouchToggled, jumpPressed, editingHud) {
                if (editingHud) {
                    viewModel.setCharacterTouchInput(0f, 0f, false, false, false)
                } else {
                    viewModel.setCharacterTouchInput(
                        moveX = joyX,
                        moveY = joyY,
                        sprint = runToggled && !crouchToggled,
                        jump = jumpPressed,
                        crouch = crouchToggled,
                    )
                    if (jumpPressed) {
                        kotlinx.coroutines.delay(140L)
                        jumpPressed = false
                    }
                }
            }

            val liveSpeed = uiState.telemetry.activeCharSpeed
            val liveGrounded = uiState.telemetry.activeCharGrounded
            val liveCrouching = uiState.telemetry.activeCharCrouching || crouchToggled
            val moving = hypot(joyX, joyY) > 0.1f || liveSpeed > 0.15f
            val liveStateLabel = when {
                !liveGrounded && uiState.telemetry.activeCharSpeed > 0.05f -> "JUMP"
                !liveGrounded -> "AIR"
                liveCrouching -> "CROUCH"
                (runToggled && moving) || liveSpeed > (activeChar.characterMoveSpeed * 1.15f) -> "RUN"
                moving -> "WALK"
                else -> "IDLE"
            }
            val liveStateColor = when (liveStateLabel) {
                "JUMP", "AIR" -> CyanBright
                "CROUCH" -> AmberTertiary
                "RUN" -> AmberTertiary
                "WALK" -> StatusLive
                else -> TextSecondary
            }

            // Left Analog Virtual Joystick (Draggable in HUD Edit Mode)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 18.dp, bottom = 14.dp)
                    .offset {
                        IntOffset(
                            (hudCfg.joystickOffsetX * density.density).roundToInt(),
                            (hudCfg.joystickOffsetY * density.density).roundToInt(),
                        )
                    }
                    .scale(hudCfg.joystickScale)
                    .alpha(if (editingHud) 1f else hudCfg.opacity)
                    .then(
                        if (editingHud) {
                            Modifier
                                .border(1.5.dp, AmberTertiary, CircleShape)
                                .pointerInput(hudCfg) {
                                    detectDragGestures { change, drag ->
                                        change.consume()
                                        val dxDp = drag.x / density.density
                                        val dyDp = drag.y / density.density
                                        viewModel.updateMobileControlsConfig(
                                            hudCfg.copy(
                                                joystickOffsetX = hudCfg.joystickOffsetX + dxDp,
                                                joystickOffsetY = hudCfg.joystickOffsetY + dyDp,
                                            ),
                                            persist = true,
                                        )
                                    }
                                }
                        } else {
                            Modifier
                        }
                    )
                    .testTag("char_virtual_joystick"),
            ) {
                VirtualJoystickPad(
                    enabled = !editingHud,
                    accent = if (crouchToggled) AmberTertiary else if (runToggled) AmberTertiary else CyanPrimary,
                    onStickChange = { x, y ->
                        joyX = x
                        joyY = y
                    },
                )
            }

            // Center Character Telemetry + Camera Switch + HUD Layout Edit Toggle
            Surface(
                color = SurfacePanel.copy(alpha = 0.90f),
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, if (editingHud) AmberTertiary else BorderSubtle),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp)
                    .testTag("char_locomotion_hud"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = String.format(Locale.US, "%.1f", liveSpeed),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = CyanBright,
                        )
                        Text("m/s", fontSize = 8.sp, color = TextSecondary)
                    }
                    VpDivider()
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = liveStateLabel,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = liveStateColor,
                        )
                        Text(
                            text = if (liveGrounded) "GROUND" else "AIR",
                            fontSize = 7.5.sp,
                            color = if (liveGrounded) StatusLive else CyanBright,
                        )
                    }
                    VpDivider()
                    Surface(
                        color = SurfaceChip,
                        shape = RoundedCornerShape(4.dp),
                        border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { viewModel.cycleCharacterCameraMode() }
                            .testTag("char_hud_camera_cycle"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Videocam,
                                contentDescription = "Switch Character Camera Mode",
                                tint = CyanBright,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = activeChar.characterCameraMode.label,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = CyanBright,
                            )
                        }
                    }
                    Surface(
                        color = if (editingHud) AmberTertiary.copy(alpha = 0.25f) else SurfaceChip,
                        shape = RoundedCornerShape(4.dp),
                        border = BorderStroke(1.dp, if (editingHud) AmberTertiary else BorderSubtle),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { viewModel.setEditingMobileControls(!editingHud) }
                            .testTag("char_hud_layout_toggle"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.OpenWith,
                                contentDescription = "Customize Mobile Controls Layout",
                                tint = if (editingHud) AmberTertiary else TextPrimary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = if (editingHud) "DONE" else "HUD",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (editingHud) AmberTertiary else TextPrimary,
                            )
                        }
                    }
                }
            }

            // Right Action Cluster: RUN (toggle), CROUCH (toggle), JUMP (press)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 14.dp)
                    .offset {
                        IntOffset(
                            (hudCfg.actionsOffsetX * density.density).roundToInt(),
                            (hudCfg.actionsOffsetY * density.density).roundToInt(),
                        )
                    }
                    .scale(hudCfg.actionsScale)
                    .alpha(if (editingHud) 1f else hudCfg.opacity)
                    .then(
                        if (editingHud) {
                            Modifier
                                .border(1.5.dp, AmberTertiary, RoundedCornerShape(8.dp))
                                .padding(4.dp)
                                .pointerInput(hudCfg) {
                                    detectDragGestures { change, drag ->
                                        change.consume()
                                        val dxDp = drag.x / density.density
                                        val dyDp = drag.y / density.density
                                        viewModel.updateMobileControlsConfig(
                                            hudCfg.copy(
                                                actionsOffsetX = hudCfg.actionsOffsetX + dxDp,
                                                actionsOffsetY = hudCfg.actionsOffsetY + dyDp,
                                            ),
                                            persist = true,
                                        )
                                    }
                                }
                        } else {
                            Modifier
                        }
                    )
                    .testTag("char_action_cluster"),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ToggleActionButton(
                        label = if (crouchToggled) "CROUCH ●" else "CROUCH",
                        active = crouchToggled,
                        accent = AmberTertiary,
                        enabled = !editingHud,
                        testTag = "char_crouch_button",
                        onToggle = {
                            crouchToggled = !crouchToggled
                            if (crouchToggled) runToggled = false
                        },
                    )
                    ToggleActionButton(
                        label = if (runToggled) "RUN ●" else "RUN",
                        active = runToggled,
                        accent = StatusLive,
                        enabled = !editingHud,
                        testTag = "char_sprint_button",
                        onToggle = {
                            runToggled = !runToggled
                            if (runToggled) crouchToggled = false
                        },
                    )
                }
                HoldDrivingButton(
                    label = "JUMP ⇧",
                    active = jumpPressed,
                    accent = CyanPrimary,
                    testTag = "char_jump_button",
                    onHoldChange = { pressed ->
                        if (!editingHud) {
                            jumpPressed = pressed
                            if (pressed) crouchToggled = false
                        }
                    },
                )
            }

            // HUD Customization Panel (shown only when editingHud is active in Play Mode)
            if (editingHud) {
                Surface(
                    color = SurfacePanel.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, AmberTertiary),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 48.dp)
                        .widthIn(min = 250.dp, max = 330.dp)
                        .testTag("char_hud_customize_panel"),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "HUD Layout Editor · Drag Joystick or Buttons",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = AmberTertiary,
                        )
                        HudScaleSliderRow(
                            label = "Joystick Size",
                            value = hudCfg.joystickScale,
                            range = 0.7f..1.5f,
                            testTag = "hud_joystick_scale_slider",
                            onChange = { viewModel.updateMobileControlsConfig(hudCfg.copy(joystickScale = it), persist = true) },
                        )
                        HudScaleSliderRow(
                            label = "Buttons Size",
                            value = hudCfg.actionsScale,
                            range = 0.7f..1.5f,
                            testTag = "hud_actions_scale_slider",
                            onChange = { viewModel.updateMobileControlsConfig(hudCfg.copy(actionsScale = it), persist = true) },
                        )
                        HudScaleSliderRow(
                            label = "HUD Opacity",
                            value = hudCfg.opacity,
                            range = 0.35f..1.0f,
                            testTag = "hud_opacity_slider",
                            onChange = { viewModel.updateMobileControlsConfig(hudCfg.copy(opacity = it), persist = true) },
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Surface(
                                color = SurfaceChip,
                                shape = RoundedCornerShape(4.dp),
                                border = BorderStroke(1.dp, BorderSubtle),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .clickable { viewModel.resetMobileControlsConfig() }
                                    .testTag("hud_reset_defaults_button"),
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                                    Text("Reset", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                                }
                            }
                            Surface(
                                color = AmberTertiary.copy(alpha = 0.25f),
                                shape = RoundedCornerShape(4.dp),
                                border = BorderStroke(1.dp, AmberTertiary),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .clickable { viewModel.setEditingMobileControls(false) }
                                    .testTag("hud_done_button"),
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                                    Text("Done", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = AmberTertiary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AxisTriadOverlay(modifier: Modifier = Modifier) {
    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val origin = Offset(size.width * 0.28f, size.height * 0.72f)
            val len = size.minDimension * 0.48f
            val stroke = 1.6.dp.toPx()

            drawLine(AxisBlue, origin, Offset(origin.x, origin.y - len), strokeWidth = stroke, cap = StrokeCap.Round)
            drawLine(AxisGreen, origin, Offset(origin.x + len, origin.y), strokeWidth = stroke, cap = StrokeCap.Round)
            drawLine(AxisRed, origin, Offset(origin.x - len * 0.42f, origin.y + len * 0.34f), strokeWidth = stroke, cap = StrokeCap.Round)
            drawCircle(color = Color.White.copy(alpha = 0.85f), radius = 1.6.dp.toPx(), center = origin)
        }
        Text("Z", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = AxisBlue, modifier = Modifier.align(Alignment.TopStart).padding(start = 10.dp))
        Text("Y", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = AxisGreen, modifier = Modifier.align(Alignment.BottomEnd).padding(bottom = 8.dp, end = 2.dp))
        Text("X", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = AxisRed, modifier = Modifier.align(Alignment.BottomStart).padding(start = 1.dp))
    }
}

@Composable
private fun VpToolIcon(
    icon: ImageVector,
    desc: String,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val bgColor = when {
        active -> Color(0xFF1A3A5C)
        pressed -> Color(0xFF3A3A3A)
        else -> Color.Transparent
    }
    val borderColor = when {
        active -> UeActiveBlue
        pressed -> Color(0xFF6A6A6A)
        else -> Color.Transparent
    }

    Box(
        modifier = Modifier
            .size(24.dp, 22.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(bgColor)
            .then(
                if (borderColor != Color.Transparent) Modifier.border(1.dp, borderColor, RoundedCornerShape(3.dp))
                else Modifier
            )
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = desc,
            tint = if (active) Color(0xFF61B2FF) else if (pressed) Color.White else Color(0xFFB8B8B8),
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun VpCustomToolBox(
    active: Boolean,
    testTag: String,
    onClick: () -> Unit,
    iconContent: @Composable (Color) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val bgColor = when {
        active -> Color(0xFF1A3A5C)
        pressed -> Color(0xFF3A3A3A)
        else -> Color.Transparent
    }
    val borderColor = when {
        active -> UeActiveBlue
        pressed -> Color(0xFF6A6A6A)
        else -> Color.Transparent
    }

    Box(
        modifier = Modifier
            .size(24.dp, 22.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(bgColor)
            .then(
                if (borderColor != Color.Transparent) Modifier.border(1.dp, borderColor, RoundedCornerShape(3.dp))
                else Modifier
            )
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        iconContent(if (active) Color(0xFF61B2FF) else if (pressed) Color.White else Color(0xFFB8B8B8))
    }
}

@Composable
private fun VpDropdownButton(
    menuKey: String,
    icon: ImageVector,
    label: String,
    active: Boolean,
    recessed: Boolean = false,
    testTag: String,
    itemsProvider: () -> List<InWindowMenuEntry>,
) {
    val menuController = LocalEditorMenuController.current
    val isOpen = menuController?.activeKey == menuKey
    var anchor by remember { mutableStateOf(Rect.Zero) }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val bgColor = when {
        isOpen -> Color(0xFF233B57)
        active -> Color(0xFF18314B)
        pressed -> Color(0xFF343434)
        recessed -> Color(0xFF151515)
        else -> Color.Transparent
    }
    val borderColor = when {
        isOpen || active -> UeActiveBlue
        pressed -> Color(0xFF606060)
        recessed -> Color(0xFF2C2C2C)
        else -> Color.Transparent
    }

    Row(
        modifier = Modifier
            .height(22.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(bgColor)
            .then(
                if (borderColor != Color.Transparent) Modifier.border(1.dp, borderColor, RoundedCornerShape(3.dp))
                else Modifier
            )
            .onGloballyPositioned { anchor = it.boundsInRoot() }
            .clickable(interactionSource = interactionSource, indication = null) {
                menuController?.open(menuKey, anchor, itemsProvider(), minWidthDp = 195f)
            }
            .padding(horizontal = if (label.isEmpty()) 5.dp else 6.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            icon,
            label.ifEmpty { menuKey },
            tint = when {
                isOpen -> Color.White
                active -> Color(0xFF52ACFF)
                pressed -> Color.White
                else -> Color(0xFFB8B8B8)
            },
            modifier = Modifier.size(13.dp),
        )
        if (label.isNotEmpty()) {
            Text(
                label,
                fontSize = 10.5.sp,
                fontWeight = if (active || isOpen) FontWeight.SemiBold else FontWeight.Normal,
                color = if (active || isOpen) Color.White else Color(0xFFE0E0E0),
                maxLines = 1,
            )
        }
        Icon(
            Icons.Outlined.KeyboardArrowDown,
            null,
            tint = if (active || isOpen) Color(0xFF9CD0FF) else Color(0xFF9E9E9E),
            modifier = Modifier.size(12.dp),
        )
    }
}

@Composable
private fun VpCustomDropdownButton(
    menuKey: String,
    label: String,
    active: Boolean,
    recessed: Boolean = false,
    testTag: String,
    leadingIcon: @Composable (Color) -> Unit,
    itemsProvider: () -> List<InWindowMenuEntry>,
) {
    val menuController = LocalEditorMenuController.current
    val isOpen = menuController?.activeKey == menuKey
    var anchor by remember { mutableStateOf(Rect.Zero) }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val bgColor = when {
        isOpen -> Color(0xFF233B57)
        active -> Color(0xFF18314B)
        pressed -> Color(0xFF343434)
        recessed -> Color(0xFF151515)
        else -> Color.Transparent
    }
    val borderColor = when {
        isOpen || active -> UeActiveBlue
        pressed -> Color(0xFF606060)
        recessed -> Color(0xFF2C2C2C)
        else -> Color.Transparent
    }
    val iconTint = when {
        isOpen -> Color.White
        active -> Color(0xFF52ACFF)
        pressed -> Color.White
        else -> Color(0xFFB8B8B8)
    }

    Row(
        modifier = Modifier
            .height(22.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(bgColor)
            .then(
                if (borderColor != Color.Transparent) Modifier.border(1.dp, borderColor, RoundedCornerShape(3.dp))
                else Modifier
            )
            .onGloballyPositioned { anchor = it.boundsInRoot() }
            .clickable(interactionSource = interactionSource, indication = null) {
                menuController?.open(menuKey, anchor, itemsProvider(), minWidthDp = 195f)
            }
            .padding(horizontal = if (label.isEmpty()) 5.dp else 6.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        leadingIcon(iconTint)
        if (label.isNotEmpty()) {
            Text(
                label,
                fontSize = 10.5.sp,
                fontWeight = if (active || isOpen) FontWeight.SemiBold else FontWeight.Normal,
                color = if (active || isOpen) Color.White else Color(0xFFE0E0E0),
                maxLines = 1,
            )
        }
        Icon(
            Icons.Outlined.KeyboardArrowDown,
            null,
            tint = if (active || isOpen) Color(0xFF9CD0FF) else Color(0xFF9E9E9E),
            modifier = Modifier.size(12.dp),
        )
    }
}

@Composable
private fun VpDivider() {
    Box(
        modifier = Modifier
            .padding(horizontal = 3.dp)
            .width(1.dp)
            .height(16.dp)
            .background(Color(0xFF363636))
    )
}

// ==================== LITERAL UE5 VIEWPORT GLYPHS ====================

@Composable
private fun UePointerArrowIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.24f, h * 0.14f)
            lineTo(w * 0.24f, h * 0.84f)
            lineTo(w * 0.46f, h * 0.64f)
            lineTo(w * 0.82f, h * 0.64f)
            close()
        }
        drawPath(path, color = tint)
    }
}

@Composable
private fun UeRotateArcIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val pad = size.minDimension * 0.18f
        drawArc(
            color = tint,
            startAngle = -55f,
            sweepAngle = 285f,
            useCenter = false,
            topLeft = Offset(pad, pad),
            size = Size(size.width - pad * 2f, size.height - pad * 2f),
            style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round),
        )
        // Arrowhead at top-right of arc
        val w = size.width
        val h = size.height
        val tip = Path().apply {
            moveTo(w * 0.72f, h * 0.12f)
            lineTo(w * 0.86f, h * 0.34f)
            lineTo(w * 0.62f, h * 0.36f)
            close()
        }
        drawPath(tip, color = tint)
    }
}

@Composable
private fun UeScaleBoxIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.16f, h * 0.16f),
            size = Size(w * 0.68f, h * 0.68f),
            cornerRadius = CornerRadius(1.5.dp.toPx()),
            style = Stroke(width = 1.4.dp.toPx()),
        )
        drawRect(
            color = tint,
            topLeft = Offset(w * 0.22f, h * 0.50f),
            size = Size(w * 0.28f, h * 0.28f),
        )
    }
}

@Composable
private fun UeMagnetIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 2.0.dp.toPx()
        // Inverted U-magnet tilted slightly like UE5 screenshot
        drawArc(
            color = tint,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.20f, h * 0.16f),
            size = Size(w * 0.60f, h * 0.56f),
            style = Stroke(width = stroke, cap = StrokeCap.Butt),
        )
        drawLine(tint, Offset(w * 0.20f, h * 0.44f), Offset(w * 0.20f, h * 0.80f), strokeWidth = stroke)
        drawLine(tint, Offset(w * 0.80f, h * 0.44f), Offset(w * 0.80f, h * 0.80f), strokeWidth = stroke)
    }
}

@Composable
private fun UeSnapAngleHookIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawLine(tint, Offset(w * 0.18f, h * 0.78f), Offset(w * 0.78f, h * 0.18f), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.44f, h * 0.84f), Offset(w * 0.86f, h * 0.42f), strokeWidth = 1.3.dp.toPx(), cap = StrokeCap.Round)
    }
}

@Composable
private fun UeLitSphereIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val r = size.minDimension * 0.38f
        drawCircle(color = tint.copy(alpha = 0.3f), radius = r, center = center)
        drawArc(
            color = tint,
            startAngle = 90f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = Offset(center.x - r, center.y - r),
            size = Size(r * 2f, r * 2f),
        )
        drawCircle(color = tint, radius = r, center = center, style = Stroke(width = 1.1.dp.toPx()))
    }
}

@Composable
private fun UeGoldSparkleArrowIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val dark = Color(0xFF1A1400)
        // Curved refresh-style arrow on left/bottom
        drawArc(
            color = dark,
            startAngle = 150f,
            sweepAngle = 215f,
            useCenter = false,
            topLeft = Offset(w * 0.14f, h * 0.22f),
            size = Size(w * 0.56f, h * 0.56f),
            style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round),
        )
        // Arrowhead
        val arrow = Path().apply {
            moveTo(w * 0.62f, h * 0.22f)
            lineTo(w * 0.78f, h * 0.36f)
            lineTo(w * 0.54f, h * 0.40f)
            close()
        }
        drawPath(arrow, color = dark)
        // Sparkle stars on top-right
        drawCircle(dark, radius = 1.4.dp.toPx(), center = Offset(w * 0.78f, h * 0.22f))
        drawCircle(dark, radius = 1.0.dp.toPx(), center = Offset(w * 0.84f, h * 0.52f))
    }
}

@Composable
private fun VirtualJoystickPad(
    enabled: Boolean,
    accent: Color,
    onStickChange: (Float, Float) -> Unit,
) {
    var thumbOffset by remember { mutableStateOf(Offset.Zero) }
    val padSize = 112.dp
    val maxRadiusDp = 38.dp
    val density = LocalDensity.current
    val maxRadiusPx = with(density) { maxRadiusDp.toPx() }
    val deadzone = 0.08f

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(padSize)
            .clip(CircleShape)
            .background(SurfacePanel.copy(alpha = 0.62f))
            .border(1.5.dp, accent.copy(alpha = 0.65f), CircleShape)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectDragGestures(
                    onDragStart = { startPos ->
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val delta = startPos - center
                        val dist = hypot(delta.x, delta.y)
                        val clamped = if (dist > maxRadiusPx) delta * (maxRadiusPx / dist) else delta
                        thumbOffset = clamped
                        val nx = (clamped.x / maxRadiusPx).coerceIn(-1f, 1f)
                        val ny = (-clamped.y / maxRadiusPx).coerceIn(-1f, 1f)
                        val mag = hypot(nx, ny)
                        if (mag < deadzone) onStickChange(0f, 0f) else onStickChange(nx, ny)
                    },
                    onDragEnd = {
                        thumbOffset = Offset.Zero
                        onStickChange(0f, 0f)
                    },
                    onDragCancel = {
                        thumbOffset = Offset.Zero
                        onStickChange(0f, 0f)
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val raw = thumbOffset + dragAmount
                        val dist = hypot(raw.x, raw.y)
                        val clamped = if (dist > maxRadiusPx) raw * (maxRadiusPx / dist) else raw
                        thumbOffset = clamped
                        val nx = (clamped.x / maxRadiusPx).coerceIn(-1f, 1f)
                        val ny = (-clamped.y / maxRadiusPx).coerceIn(-1f, 1f)
                        val mag = hypot(nx, ny)
                        if (mag < deadzone) onStickChange(0f, 0f) else onStickChange(nx, ny)
                    },
                )
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height / 2f)
            drawCircle(
                color = BorderSubtle.copy(alpha = 0.5f),
                radius = size.minDimension * 0.34f,
                center = c,
                style = Stroke(width = 1.dp.toPx()),
            )
            // Subtle directional ticks
            drawLine(TextMuted.copy(alpha = 0.45f), Offset(c.x, 8.dp.toPx()), Offset(c.x, 14.dp.toPx()), 1.5.dp.toPx())
            drawLine(TextMuted.copy(alpha = 0.45f), Offset(c.x, size.height - 14.dp.toPx()), Offset(c.x, size.height - 8.dp.toPx()), 1.5.dp.toPx())
            drawLine(TextMuted.copy(alpha = 0.45f), Offset(8.dp.toPx(), c.y), Offset(14.dp.toPx(), c.y), 1.5.dp.toPx())
            drawLine(TextMuted.copy(alpha = 0.45f), Offset(size.width - 14.dp.toPx(), c.y), Offset(size.width - 8.dp.toPx(), c.y), 1.5.dp.toPx())
        }
        Box(
            modifier = Modifier
                .offset { IntOffset(thumbOffset.x.roundToInt(), thumbOffset.y.roundToInt()) }
                .size(44.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.42f))
                .border(2.dp, accent, CircleShape),
        )
    }
}

@Composable
private fun ToggleActionButton(
    label: String,
    active: Boolean,
    accent: Color,
    enabled: Boolean,
    testTag: String,
    onToggle: () -> Unit,
) {
    Surface(
        color = if (active) accent.copy(alpha = 0.36f) else SurfacePanel.copy(alpha = 0.85f),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, if (active) accent else BorderSubtle),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .widthIn(min = 66.dp)
            .height(48.dp)
            .clickable(enabled = enabled) { onToggle() }
            .testTag(testTag),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp),
        ) {
            Text(
                text = label,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                color = if (active) TextPrimary else accent,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun HudScaleSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    testTag: String,
    onChange: (Float) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(label, fontSize = 9.sp, color = TextSecondary, modifier = Modifier.width(74.dp))
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = AmberTertiary, activeTrackColor = AmberTertiary),
            modifier = Modifier.weight(1f).height(28.dp).testTag(testTag),
        )
        Text(
            text = String.format(Locale.US, "%.2f", value),
            fontSize = 8.5.sp,
            color = TextPrimary,
            modifier = Modifier.width(30.dp),
        )
    }
}

@Composable
private fun HoldDrivingButton(
    label: String,
    active: Boolean,
    accent: Color,
    testTag: String,
    onHoldChange: (Boolean) -> Unit,
) {
    Surface(
        color = if (active) accent.copy(alpha = 0.35f) else SurfacePanel.copy(alpha = 0.85f),
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(1.dp, if (active) accent else BorderSubtle),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .widthIn(min = 56.dp)
            .height(48.dp)
            .pointerInput(testTag) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    onHoldChange(true)
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        onHoldChange(false)
                    }
                }
            }
            .testTag(testTag),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp),
        ) {
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = if (active) TextPrimary else accent,
                maxLines = 1,
            )
        }
    }
}

private fun formatSnap(value: Float): String =
    if (value == value.toInt().toFloat()) value.toInt().toString() else String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
