package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Grid4x4
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.LensBlur
import androidx.compose.material.icons.outlined.NearMe
import androidx.compose.material.icons.outlined.OpenWith
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.EditorDialogType
import com.example.engine.EditorUiState
import com.example.engine.ProjectionMode
import com.example.engine.RenderMode
import com.example.engine.TransformTool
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
import java.util.Locale

/**
 * Exact Unreal Engine 5 Viewport Header Bar docked ABOVE the OpenGL ES 3.0 surface.
 * Contains transform gizmos, world/local space, snap controls, projection, view mode,
 * show flags, camera menu, gold realtime toggle, settings, and maximize viewport.
 */
@Composable
fun ViewportHeaderBar(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    modifier: Modifier = Modifier,
) {
    val menuController = LocalEditorMenuController.current
    val snap = uiState.snapSettings

    Column(modifier = modifier.fillMaxWidth().background(SurfacePanel)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .background(SurfacePanel)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // Left cluster: Transform Tools + Space + Snap controls (all visible on desktop canvas)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                VpToolIcon(
                    icon = Icons.Outlined.NearMe,
                    desc = "Select",
                    active = uiState.transformTool == TransformTool.SELECT,
                    testTag = "tool_select",
                    onClick = { viewModel.setTransformTool(TransformTool.SELECT) },
                )
                VpToolIcon(
                    icon = Icons.Outlined.OpenWith,
                    desc = "Move",
                    active = uiState.transformTool == TransformTool.TRANSLATE,
                    testTag = "tool_translate",
                    onClick = { viewModel.setTransformTool(TransformTool.TRANSLATE) },
                )
                VpToolIcon(
                    icon = Icons.Outlined.Sync,
                    desc = "Rotate",
                    active = uiState.transformTool == TransformTool.ROTATE,
                    testTag = "tool_rotate",
                    onClick = { viewModel.setTransformTool(TransformTool.ROTATE) },
                )
                VpToolIcon(
                    icon = Icons.Outlined.AspectRatio,
                    desc = "Scale",
                    active = uiState.transformTool == TransformTool.SCALE,
                    testTag = "tool_scale",
                    onClick = { viewModel.setTransformTool(TransformTool.SCALE) },
                )
                VpDivider()

                // World / Local coordinate space toggle
                VpToolIcon(
                    icon = Icons.Outlined.Public,
                    desc = if (snap.localSpace) "Local Space" else "World Space",
                    active = snap.localSpace,
                    testTag = "viewport_space_toggle",
                    onClick = { viewModel.setLocalSpace(!snap.localSpace) },
                )
                VpDivider()

                // Grid Snap dropdown
                VpDropdownButton(
                    menuKey = "vp_grid_snap",
                    icon = Icons.Outlined.Grid4x4,
                    label = if (snap.gridSnapEnabled) formatSnap(snap.gridSnapSize) else "10",
                    active = snap.gridSnapEnabled,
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

                // Rotation Snap dropdown
                VpDropdownButton(
                    menuKey = "vp_rot_snap",
                    icon = Icons.Outlined.Sync,
                    label = "${snap.rotSnapDeg.toInt()}°",
                    active = snap.rotSnapEnabled,
                    testTag = "viewport_rot_snap",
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

                // Scale Snap dropdown
                VpDropdownButton(
                    menuKey = "vp_scale_snap",
                    icon = Icons.Outlined.AspectRatio,
                    label = formatSnap(snap.scaleSnapStep),
                    active = snap.scaleSnapEnabled,
                    testTag = "viewport_scale_snap",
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
            }

            Spacer(Modifier.width(4.dp))

            // Right cluster: Perspective | Lit | Show | Camera | Gold Toggle | Gear | Maximize
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                VpDropdownButton(
                    menuKey = "vp_projection",
                    icon = Icons.Outlined.Videocam,
                    label = uiState.projectionMode.label,
                    active = false,
                    testTag = "viewport_projection_toggle",
                    itemsProvider = {
                        ProjectionMode.entries.map { mode ->
                            InWindowMenuEntry.Action(
                                "${if (uiState.projectionMode == mode) "● " else "   "}${mode.label}"
                            ) { viewModel.setProjectionMode(mode) }
                        }
                    },
                )

                VpDropdownButton(
                    menuKey = "vp_lit",
                    icon = Icons.Outlined.LensBlur,
                    label = uiState.renderMode.label,
                    active = false,
                    testTag = "viewport_lit_menu",
                    itemsProvider = {
                        RenderMode.entries.map { mode ->
                            InWindowMenuEntry.Action(
                                "${if (uiState.renderMode == mode) "● " else "   "}${mode.label}"
                            ) { viewModel.setRenderMode(mode) }
                        }
                    },
                )

                VpDropdownButton(
                    menuKey = "vp_show",
                    icon = Icons.Outlined.Visibility,
                    label = "",
                    active = false,
                    testTag = "viewport_show_menu",
                    itemsProvider = {
                        listOf(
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
                    testTag = "viewport_camera_menu",
                    itemsProvider = {
                        listOf(
                            InWindowMenuEntry.Action("Focus Selected (F)") { viewModel.focusSelected() },
                            InWindowMenuEntry.Action("Reset Camera") { viewModel.resetCamera() },
                            InWindowMenuEntry.Divider,
                            InWindowMenuEntry.Action("Vehicle Cam: ${uiState.vehicleCameraMode.label}") { viewModel.cycleVehicleCameraMode() },
                        )
                    },
                )

                // Exact UE5 Gold Realtime / Game Preview toggle pill
                Box(
                    modifier = Modifier
                        .size(26.dp, 22.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (uiState.isGamePreviewMode) AmberTertiary else AmberTertiary.copy(alpha = 0.85f))
                        .clickable { viewModel.toggleGamePreviewMode() }
                        .testTag("viewport_realtime_gold_toggle"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Bolt,
                        contentDescription = "Toggle Game Preview",
                        tint = Color(0xFF1A1400),
                        modifier = Modifier.size(16.dp),
                    )
                }

                // Settings gear
                VpToolIcon(
                    icon = Icons.Outlined.Settings,
                    desc = "Editor Settings",
                    active = false,
                    testTag = "viewport_settings_button",
                    onClick = { viewModel.openDialog(EditorDialogType.SETTINGS) },
                )

                // 4-pane / Maximize toggle
                VpToolIcon(
                    icon = Icons.Outlined.GridView,
                    desc = "Maximize Viewport",
                    active = uiState.isViewportMaximized,
                    testTag = "viewport_maximize_button",
                    onClick = { viewModel.toggleMaximizeViewport() },
                )
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(BorderHairline))
    }
}

/**
 * Clean Unreal Engine 5 Viewport Overlay rendered ON top of the GLES surface.
 * No floating toolbar pills — only bottom-left Z/Y/X axis triad, optional minimal FPS readout,
 * and Play-Mode vehicle driving HUD when driving a vehicle.
 */
@Composable
fun ViewportOverlay(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        // Optional subtle UE5 FPS readout in top-left (only when toggled on via Show > Show FPS)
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

        // Play-Mode Touch Driving HUD + Speedometer (shown ONLY when PIE is running and a vehicle exists)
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
    }
}

@Composable
private fun AxisTriadOverlay(modifier: Modifier = Modifier) {
    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val origin = Offset(size.width * 0.28f, size.height * 0.72f)
            val len = size.minDimension * 0.48f
            val stroke = 1.6.dp.toPx()

            // Z (Blue - Up)
            drawLine(
                color = AxisBlue,
                start = origin,
                end = Offset(origin.x, origin.y - len),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
            // Y (Green - Right)
            drawLine(
                color = AxisGreen,
                start = origin,
                end = Offset(origin.x + len, origin.y),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
            // X (Red - Diagonal down-left)
            drawLine(
                color = AxisRed,
                start = origin,
                end = Offset(origin.x - len * 0.42f, origin.y + len * 0.34f),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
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
    Box(
        modifier = Modifier
            .size(26.dp, 23.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(if (active) CyanPrimary else Color.Transparent)
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = desc,
            tint = if (active) Color.White else TextSecondary,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun VpDropdownButton(
    menuKey: String,
    icon: ImageVector,
    label: String,
    active: Boolean,
    testTag: String,
    itemsProvider: () -> List<InWindowMenuEntry>,
) {
    val menuController = LocalEditorMenuController.current
    val isOpen = menuController?.activeKey == menuKey
    var anchor by remember { mutableStateOf(Rect.Zero) }

    Row(
        modifier = Modifier
            .height(23.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(
                when {
                    isOpen -> Color(0xFF333333)
                    active -> CyanPrimary.copy(alpha = 0.3f)
                    else -> Color.Transparent
                }
            )
            .onGloballyPositioned { anchor = it.boundsInRoot() }
            .clickable {
                menuController?.open(menuKey, anchor, itemsProvider(), minWidthDp = 195f)
            }
            .padding(horizontal = 5.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(icon, label.ifEmpty { menuKey }, tint = if (active) CyanBright else TextSecondary, modifier = Modifier.size(15.dp))
        if (label.isNotEmpty()) {
            Text(label, fontSize = 10.5.sp, color = if (active) TextPrimary else TextSecondary, maxLines = 1)
        }
        Icon(Icons.Outlined.ArrowDropDown, null, tint = TextMuted, modifier = Modifier.size(13.dp))
    }
}

@Composable
private fun VpDivider() {
    Box(
        modifier = Modifier
            .padding(horizontal = 3.dp)
            .width(1.dp)
            .height(16.dp)
            .background(Color(0xFF383838))
    )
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
            .widthIn(min = 48.dp)
            .height(42.dp)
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
            modifier = Modifier.padding(horizontal = 10.dp),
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
