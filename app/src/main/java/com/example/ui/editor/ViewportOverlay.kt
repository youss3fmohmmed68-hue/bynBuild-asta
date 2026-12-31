package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.CloseFullscreen
import androidx.compose.material.icons.outlined.Grid4x4
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.OpenWith
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.TouchApp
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.EditorDialogType
import com.example.engine.EditorUiState
import com.example.engine.ProjectionMode
import com.example.engine.RenderMode
import com.example.engine.TransformTool
import com.example.ui.EditorViewModel
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyanBright
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusLive
import com.example.ui.theme.SurfaceChip
import com.example.ui.theme.SurfacePanel
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun ViewportOverlay(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize().padding(6.dp)) {
        // Top-left: Camera Projection + Shading Mode Strip
        Surface(
            color = SurfacePanel.copy(alpha = 0.86f),
            shape = RoundedCornerShape(6.dp),
            border = BorderStroke(1.dp, BorderSubtle),
            modifier = Modifier.align(Alignment.TopStart),
        ) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 4.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                OverlayToggleChip(
                    label = uiState.projectionMode.label,
                    active = uiState.projectionMode == ProjectionMode.ORTHOGRAPHIC,
                    testTag = "viewport_projection_toggle",
                    onClick = {
                        val next = if (uiState.projectionMode == ProjectionMode.PERSPECTIVE) {
                            ProjectionMode.ORTHOGRAPHIC
                        } else {
                            ProjectionMode.PERSPECTIVE
                        }
                        viewModel.setProjectionMode(next)
                    },
                )
                TinyDivider()
                RenderMode.entries.forEach { mode ->
                    OverlayToggleChip(
                        label = mode.label,
                        active = uiState.renderMode == mode,
                        testTag = "shading_${mode.name.lowercase()}",
                        onClick = { viewModel.setRenderMode(mode) },
                    )
                }
            }
        }

        // Top-right: Transform Gizmo Tools + Viewport Helpers
        Surface(
            color = SurfacePanel.copy(alpha = 0.86f),
            shape = RoundedCornerShape(6.dp),
            border = BorderStroke(1.dp, BorderSubtle),
            modifier = Modifier.align(Alignment.TopEnd),
        ) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 4.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                OverlayIconTool(
                    icon = Icons.Outlined.TouchApp,
                    desc = "Select / Orbit",
                    active = uiState.transformTool == TransformTool.SELECT,
                    testTag = "tool_select",
                    onClick = { viewModel.setTransformTool(TransformTool.SELECT) },
                )
                OverlayIconTool(
                    icon = Icons.Outlined.OpenWith,
                    desc = "Translate",
                    active = uiState.transformTool == TransformTool.TRANSLATE,
                    testTag = "tool_translate",
                    onClick = { viewModel.setTransformTool(TransformTool.TRANSLATE) },
                )
                OverlayIconTool(
                    icon = Icons.Outlined.Sync,
                    desc = "Rotate",
                    active = uiState.transformTool == TransformTool.ROTATE,
                    testTag = "tool_rotate",
                    onClick = { viewModel.setTransformTool(TransformTool.ROTATE) },
                )
                OverlayIconTool(
                    icon = Icons.Outlined.AspectRatio,
                    desc = "Scale",
                    active = uiState.transformTool == TransformTool.SCALE,
                    testTag = "tool_scale",
                    onClick = { viewModel.setTransformTool(TransformTool.SCALE) },
                )
                TinyDivider()
                OverlayIconTool(
                    icon = Icons.Outlined.Grid4x4,
                    desc = "Toggle Grid",
                    active = uiState.showGrid,
                    testTag = "viewport_grid_toggle",
                    onClick = { viewModel.toggleGrid() },
                )
                OverlayToggleChip(
                    label = "Axes",
                    active = uiState.showAxes,
                    testTag = "viewport_axes_toggle",
                    onClick = { viewModel.toggleAxes() },
                )
                OverlayToggleChip(
                    label = "Gizmo",
                    active = uiState.showGizmos,
                    testTag = "viewport_gizmo_toggle",
                    onClick = { viewModel.toggleGizmos() },
                )
                OverlayToggleChip(
                    label = "PhysDbg",
                    active = uiState.physicsDebugVisible,
                    testTag = "viewport_physdbg_toggle",
                    onClick = { viewModel.togglePhysicsDebug() },
                )
                OverlayToggleChip(
                    label = "VehDbg",
                    active = uiState.vehicleDebugVisible,
                    testTag = "viewport_vehdbg_toggle",
                    onClick = { viewModel.toggleVehicleDebug() },
                )
                OverlayToggleChip(
                    label = "SkelDbg",
                    active = uiState.skeletonDebugVisible,
                    testTag = "viewport_skeldbg_toggle",
                    onClick = { viewModel.toggleSkeletonDebug() },
                )
                OverlayToggleChip(
                    label = "Cam:${uiState.vehicleCameraMode.label}",
                    active = uiState.vehicleCameraMode.nativeValue != 0,
                    testTag = "viewport_vehcam_toggle",
                    onClick = { viewModel.cycleVehicleCameraMode() },
                )
                OverlayToggleChip(
                    label = "Terrain",
                    active = uiState.terrainEnabled,
                    testTag = "viewport_terrain_toggle",
                    onClick = { viewModel.toggleTerrainEnabled() },
                )
                TinyDivider()
                OverlayIconTool(
                    icon = Icons.Outlined.CenterFocusStrong,
                    desc = "Focus Selected",
                    active = false,
                    testTag = "viewport_focus_button",
                    onClick = { viewModel.focusSelected() },
                )
                OverlayIconTool(
                    icon = Icons.Outlined.Refresh,
                    desc = "Reset Camera",
                    active = false,
                    testTag = "viewport_reset_camera_button",
                    onClick = { viewModel.resetCamera() },
                )
                OverlayIconTool(
                    icon = if (uiState.isViewportMaximized) Icons.Outlined.CloseFullscreen else Icons.Outlined.OpenInFull,
                    desc = "Maximize Viewport",
                    active = uiState.isViewportMaximized,
                    testTag = "viewport_maximize_button",
                    onClick = { viewModel.toggleMaximizeViewport() },
                )
            }
        }

        // Bottom-left: Compact Stats Telemetry Pill (tap to open Performance Monitor)
        if (uiState.showStatsOverlay) {
            Surface(
                color = SurfacePanel.copy(alpha = 0.84f),
                shape = RoundedCornerShape(5.dp),
                border = BorderStroke(1.dp, BorderSubtle.copy(alpha = 0.8f)),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .clip(RoundedCornerShape(5.dp))
                    .clickable { viewModel.openDialog(EditorDialogType.PERF_MONITOR) }
                    .testTag("viewport_stats_pill"),
            ) {
                val t = uiState.telemetry
                val p = uiState.perfStats
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = String.format(Locale.US, "%.0f FPS", t.fps),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (uiState.isPlaying) StatusLive else CyanBright,
                    )
                    Text(
                        text = if (p.sampleCount > 0) {
                            String.format(Locale.US, "Avg %.0f · Min %.0f", p.avgFps, p.minFps)
                        } else {
                            "Avg -- · Min --"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                    Text(
                        text = String.format(Locale.US, "%.1f ms", t.frameTimeMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                    Text(
                        text = String.format(Locale.US, "Mem %.0f+%.0f MB", p.javaHeapUsedMb, p.nativeHeapMb),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                    Text(
                        text = "DC ${t.drawCalls} · TR ${t.triangles} · VIS ${t.visibleObjects} · CULL ${t.culledObjects} · PH ${t.physicsBodies} · VH ${t.vehicleCount} · AN ${t.animatedEntities}(${t.animStateId.label}) · SH ${t.shadowMapSize}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                }
            }
        }

        // Play-Mode Touch Driving HUD + Speedometer (shown only when PIE is running and a vehicle exists)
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

            // Left Steer Pad (positioned cleanly above stats pill)
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(bottom = 34.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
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

            // Center Speedometer & Telemetry Pill
            val t = uiState.telemetry
            val gearText = when {
                t.vehicleGear < 0 -> "R"
                t.vehicleGear == 0 -> "N"
                else -> "G${t.vehicleGear}"
            }
            Surface(
                color = SurfacePanel.copy(alpha = 0.90f),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.55f)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (uiState.showStatsOverlay) 34.dp else 6.dp)
                    .testTag("vehicle_speedometer_hud"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = String.format(Locale.US, "%.0f", t.vehicleSpeedKmh),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = CyanBright,
                        )
                        Text("km/h", style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp), color = TextSecondary)
                    }
                    TinyDivider()
                    Text(
                        text = gearText,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (t.vehicleGear < 0) AmberTertiary else StatusLive,
                    )
                    Text(
                        text = String.format(Locale.US, "%.0f RPM · W %d/4", t.vehicleRpm, t.vehicleGroundedWheels),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextPrimary,
                    )
                    Surface(
                        color = SurfaceChip,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { viewModel.resetActiveVehicle() }
                            .testTag("drive_reset_button"),
                    ) {
                        Text(
                            "Reset",
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberTertiary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            // Right Driving Pedals: Handbrake, Brake/Reverse, Gas
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = 34.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                    label = "BRK / R",
                    active = brakePressed,
                    accent = StatusDanger,
                    testTag = "drive_brake_reverse",
                    onHoldChange = { brakePressed = it },
                )
                HoldDrivingButton(
                    label = "GAS ▲",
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
private fun HoldDrivingButton(
    label: String,
    active: Boolean,
    accent: Color,
    testTag: String,
    onHoldChange: (Boolean) -> Unit,
) {
    Surface(
        color = if (active) accent.copy(alpha = 0.34f) else SurfacePanel.copy(alpha = 0.88f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.5.dp, if (active) accent else BorderSubtle),
        modifier = Modifier
            .widthIn(min = 56.dp)
            .height(50.dp)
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
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                color = if (active) TextPrimary else accent,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun OverlayToggleChip(
    label: String,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .height(30.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) CyanContainer else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = if (active) CyanBright else TextSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun OverlayIconTool(
    icon: ImageVector,
    desc: String,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) CyanContainer else Color.Transparent)
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = desc,
            tint = if (active) CyanPrimary else TextPrimary,
            modifier = Modifier.size(17.dp),
        )
    }
}

@Composable
private fun TinyDivider() {
    Box(
        modifier = Modifier
            .padding(horizontal = 2.dp)
            .size(width = 1.dp, height = 16.dp)
            .background(BorderSubtle)
    )
}
