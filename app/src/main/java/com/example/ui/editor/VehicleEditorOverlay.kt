package com.example.ui.editor

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.EditorUiState
import com.example.engine.SceneEntityUi
import com.example.ui.EditorViewModel
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyanBright
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EditorBarBg
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusLive
import com.example.ui.theme.SurfaceChip
import com.example.ui.theme.SurfaceHeader
import com.example.ui.theme.SurfacePanel
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

/**
 * ASTA ENGINE 0.11 – Real-Time Vehicle Editor Overlay.
 *
 * Keeps the live OpenGL ES 3.0 viewport transparent in the center while providing:
 * - Left pane: scene vehicles, Import Vehicle GLB/GLTF, and modular component hierarchy (chassis, wheels, doors, interior, glass).
 * - Right pane: selected part PBR material editing (with texture map indicators, alpha cutoff, double-sided),
 *   drivetrain & suspension physics tuning, and live wheel spin/steering preview controls.
 * - Honest status banner indicating whether the active vehicle uses real imported GLB/GLTF geometry or primitive fallback.
 */
@Composable
fun VehicleEditorOverlay(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    onImportFile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!uiState.showVehicleEditor) return

    BackHandler { viewModel.closeVehicleEditor() }

    val vehicleRoots = remember(uiState.entities) {
        uiState.entities.filter { it.vehicleEnabled || it.meshPartRole == "VEHICLE_ROOT" }
    }
    val selectedEnt = uiState.selectedEntity
    val activeVehicle: SceneEntityUi? = remember(selectedEnt, vehicleRoots, uiState.entities) {
        when {
            selectedEnt != null && (selectedEnt.vehicleEnabled || selectedEnt.meshPartRole == "VEHICLE_ROOT") -> selectedEnt
            selectedEnt != null && selectedEnt.parentId > 0 ->
                vehicleRoots.firstOrNull { it.id == selectedEnt.parentId } ?: vehicleRoots.firstOrNull()
            else -> vehicleRoots.firstOrNull()
        }
    }
    val vehicleParts: List<SceneEntityUi> = remember(uiState.entities, activeVehicle) {
        if (activeVehicle == null) emptyList()
        else uiState.entities.filter { it.parentId == activeVehicle.id }
    }
    var selectedPartId by remember(activeVehicle?.id) {
        mutableStateOf(
            selectedEnt?.takeIf { it.parentId == activeVehicle?.id }?.id
                ?: vehicleParts.firstOrNull()?.id
                ?: activeVehicle?.id
                ?: 0
        )
    }
    val activePart: SceneEntityUi? = remember(uiState.entities, selectedPartId, activeVehicle) {
        uiState.entities.firstOrNull { it.id == selectedPartId } ?: activeVehicle
    }
    val activeMaterial = remember(uiState.materials, activePart) {
        val matId = activePart?.materialId ?: 0
        uiState.materials.firstOrNull { it.id == matId }
    }
    val isImportedVehicle = activeVehicle?.isImportedAsset == true || vehicleParts.any { it.isImportedAsset }

    Column(modifier = modifier.fillMaxSize()) {
        // Top Chrome Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .background(EditorBarBg)
                .border(0.5.dp, BorderHairline)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Outlined.DirectionsCar, contentDescription = "Vehicle Editor", tint = CyanBright, modifier = Modifier.size(16.dp))
            Text(
                text = "ASTA VEHICLE EDITOR",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = CyanBright,
                maxLines = 1,
            )
            Text(
                text = activeVehicle?.name ?: "No Vehicle Active",
                fontSize = 9.sp,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Surface(
                color = SurfaceChip,
                shape = RoundedCornerShape(4.dp),
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable { onImportFile() }
                    .testTag("vehicle_editor_import_glb"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.Outlined.FolderOpen, contentDescription = "Import Vehicle GLB/GLTF", tint = AmberTertiary, modifier = Modifier.size(14.dp))
                    Text("Import Vehicle GLB/GLTF", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = AmberTertiary)
                }
            }
            Surface(
                color = StatusDanger.copy(alpha = 0.22f),
                shape = RoundedCornerShape(4.dp),
                border = BorderStroke(1.dp, StatusDanger.copy(alpha = 0.65f)),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable { viewModel.closeVehicleEditor() }
                    .testTag("vehicle_editor_close"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close Vehicle Editor", tint = TextPrimary, modifier = Modifier.size(14.dp))
                    Text("Close", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                }
            }
        }

        // Honest Geometry Source Banner
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (isImportedVehicle) StatusLive.copy(alpha = 0.14f) else AmberTertiary.copy(alpha = 0.14f))
                .border(0.5.dp, if (isImportedVehicle) StatusLive.copy(alpha = 0.4f) else AmberTertiary.copy(alpha = 0.4f))
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = when {
                    activeVehicle == null -> "No vehicle in scene. Import a real car/bus/microbus GLB/GLTF file or spawn a physics rig."
                    isImportedVehicle -> "IMPORTED 3D VEHICLE · ${vehicleParts.size} modular part(s) · ${activeVehicle.meshAssetRef}"
                    else -> "PRIMITIVE PHYSICS FALLBACK · Import a real .glb/.gltf vehicle to replace placeholder chassis & wheels."
                },
                fontSize = 8.5.sp,
                color = if (isImportedVehicle) StatusLive else AmberTertiary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            // LEFT PANE: Scene Vehicles & Modular Component Hierarchy
            Column(
                modifier = Modifier
                    .width(220.dp)
                    .fillMaxHeight()
                    .background(SurfacePanel.copy(alpha = 0.95f))
                    .border(0.5.dp, BorderHairline),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceHeader)
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                ) {
                    Text("VEHICLES & HIERARCHY", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = CyanBright)
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    vehicleRoots.forEach { veh ->
                        val active = veh.id == activeVehicle?.id
                        StudioListRow(
                            title = veh.name,
                            selected = active,
                            badge = if (veh.isImportedAsset) "GLB" else "RIG",
                        ) {
                            viewModel.selectEntity(veh.id)
                            selectedPartId = veh.id
                        }
                    }
                    if (vehicleRoots.isEmpty()) {
                        Text(
                            "No vehicles yet.",
                            fontSize = 8.5.sp,
                            color = TextMuted,
                            modifier = Modifier.padding(vertical = 4.dp),
                        )
                    }
                    StudioMiniActionButton(
                        label = "Import Vehicle GLB/GLTF",
                        accent = AmberTertiary,
                        testTag = "vehicle_editor_import_left",
                        modifier = Modifier.fillMaxWidth(),
                    ) { onImportFile() }

                    Spacer(Modifier.height(6.dp))
                    Text("COMPONENT HIERARCHY", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = TextSecondary)
                    if (activeVehicle != null && vehicleParts.isEmpty()) {
                        Text(
                            "No child mesh parts detected. Attach wheels or import a multi-part GLB/GLTF vehicle.",
                            fontSize = 8.sp,
                            color = TextMuted,
                        )
                        StudioMiniActionButton(
                            label = "Attach Fallback Wheels",
                            accent = CyanBright,
                            testTag = "vehicle_editor_attach_wheels",
                            modifier = Modifier.fillMaxWidth(),
                        ) { viewModel.attachVehicleWheels(activeVehicle.id) }
                    } else {
                        vehicleParts.forEach { part ->
                            val isSelected = part.id == activePart?.id
                            val roleLabel = formatVehicleRoleBadge(part.meshPartRole)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        if (isSelected) CyanPrimary.copy(alpha = 0.22f) else SurfaceChip.copy(alpha = 0.55f),
                                        RoundedCornerShape(4.dp),
                                    )
                                    .border(1.dp, if (isSelected) CyanPrimary else BorderSubtle, RoundedCornerShape(4.dp))
                                    .clickable {
                                        selectedPartId = part.id
                                        viewModel.selectEntity(part.id)
                                    }
                                    .padding(start = 6.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = part.name,
                                    fontSize = 8.sp,
                                    color = if (isSelected) CyanBright else TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Box(
                                    modifier = Modifier
                                        .background(SurfaceHeader, RoundedCornerShape(3.dp))
                                        .padding(horizontal = 4.dp, vertical = 1.dp),
                                ) {
                                    Text(roleLabel, fontSize = 7.sp, color = AmberTertiary, fontWeight = FontWeight.SemiBold)
                                }
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clickable { viewModel.toggleVehiclePartVisibility(part.id) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = if (part.visible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                        contentDescription = if (part.visible) "Hide part" else "Show part",
                                        tint = if (part.visible) CyanBright else TextMuted,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // CENTER: Transparent Live 3D OpenGL ES 3.0 Viewport
            LivePreviewViewportFrame(
                uiState = uiState,
                viewModel = viewModel,
                title = activeVehicle?.let { "${it.name} · ${vehicleParts.size} Parts · Live GLES 3.0 Preview" }
                    ?: "Vehicle Preview · Drag to Orbit · Pinch to Zoom",
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )

            // RIGHT PANE: Selected Part Material & Vehicle Physics Properties
            Column(
                modifier = Modifier
                    .width(248.dp)
                    .fillMaxHeight()
                    .background(SurfacePanel.copy(alpha = 0.95f))
                    .border(0.5.dp, BorderHairline)
                    .verticalScroll(rememberScrollState())
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (activeVehicle == null) {
                    Text("Import a GLB/GLTF vehicle or select a scene vehicle to inspect parts, materials, and physics.", fontSize = 8.5.sp, color = TextSecondary)
                } else {
                    Text("PART MATERIAL · ${activePart?.name ?: "Root"}", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = CyanBright, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (activePart != null && uiState.materials.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            uiState.materials.forEach { matOption ->
                                StudioChip(matOption.name, activePart.materialId == matOption.id) {
                                    viewModel.assignEntityMaterial(activePart.id, matOption.id)
                                }
                            }
                        }
                    }
                    if (activeMaterial != null) {
                        // PBR Texture Map Indicators
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            PbrSlotBadge("ALB", activeMaterial.albedoTextureId > 0, Modifier.weight(1f))
                            PbrSlotBadge("NRM", activeMaterial.normalTextureId > 0, Modifier.weight(1f))
                            PbrSlotBadge("MR", activeMaterial.metallicRoughnessTextureId > 0, Modifier.weight(1f))
                            PbrSlotBadge("AO", activeMaterial.occlusionTextureId > 0, Modifier.weight(1f))
                            PbrSlotBadge("EMI", activeMaterial.emissiveTextureId > 0, Modifier.weight(1f))
                        }
                        StudioSlider("Base R", activeMaterial.baseColor.x, 0f..1f) {
                            viewModel.updateMaterial(activeMaterial.copy(baseColor = activeMaterial.baseColor.copy(x = it)))
                        }
                        StudioSlider("Base G", activeMaterial.baseColor.y, 0f..1f) {
                            viewModel.updateMaterial(activeMaterial.copy(baseColor = activeMaterial.baseColor.copy(y = it)))
                        }
                        StudioSlider("Base B", activeMaterial.baseColor.z, 0f..1f) {
                            viewModel.updateMaterial(activeMaterial.copy(baseColor = activeMaterial.baseColor.copy(z = it)))
                        }
                        StudioSlider("Metallic", activeMaterial.metallic, 0f..1f) {
                            viewModel.updateMaterial(activeMaterial.copy(metallic = it))
                        }
                        StudioSlider("Roughness", activeMaterial.roughness, 0.04f..1f) {
                            viewModel.updateMaterial(activeMaterial.copy(roughness = it))
                        }
                        StudioSlider("Normal Str", activeMaterial.normalStrength, 0f..2.5f) {
                            viewModel.updateMaterial(activeMaterial.copy(normalStrength = it))
                        }
                        StudioSlider("Alpha Cut", activeMaterial.alphaCutoff, 0f..1f) {
                            viewModel.updateMaterial(activeMaterial.copy(alphaCutoff = it))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Double-Sided", fontSize = 8.sp, color = TextSecondary)
                            Switch(
                                checked = activeMaterial.doubleSided,
                                onCheckedChange = { viewModel.updateMaterial(activeMaterial.copy(doubleSided = it)) },
                            )
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(BorderHairline))
                    Text("WHEEL PREVIEW", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = CyanBright)
                    StudioSlider("Steer (deg)", uiState.vehiclePreviewSteerDeg, -40f..40f) {
                        viewModel.setVehiclePreviewSteer(it, activeVehicle.id)
                    }
                    StudioSlider("Spin (deg)", uiState.vehiclePreviewWheelSpinDeg, 0f..360f) {
                        viewModel.setVehiclePreviewWheelSpin(it, activeVehicle.id)
                    }
                    StudioMiniActionButton(
                        label = "Reset Wheels & Vehicle",
                        accent = AmberTertiary,
                        testTag = "vehicle_editor_reset",
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        viewModel.setVehiclePreviewSteer(0f, activeVehicle.id)
                        viewModel.setVehiclePreviewWheelSpin(0f, activeVehicle.id)
                        viewModel.resetActiveVehicle(activeVehicle.id)
                    }

                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(BorderHairline))
                    Text("DRIVETRAIN & SUSPENSION", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = CyanBright)
                    StudioSlider("Mass (kg)", activeVehicle.vehicleMass, 400f..12000f) {
                        viewModel.updateEntityVehicle(activeVehicle.copy(vehicleMass = it), recordUndo = false)
                    }
                    StudioSlider("Engine N", activeVehicle.engineForce, 1000f..20000f) {
                        viewModel.updateEntityVehicle(activeVehicle.copy(engineForce = it), recordUndo = false)
                    }
                    StudioSlider("Max km/h", activeVehicle.maxSpeedKmh, 30f..260f) {
                        viewModel.updateEntityVehicle(activeVehicle.copy(maxSpeedKmh = it), recordUndo = false)
                    }
                    StudioSlider("Steer Max", activeVehicle.maxSteerAngleDeg, 15f..50f) {
                        viewModel.updateEntityVehicle(activeVehicle.copy(maxSteerAngleDeg = it), recordUndo = false)
                    }
                    StudioSlider("Wheel Rad", activeVehicle.wheelRadius, 0.2f..0.85f) {
                        viewModel.updateEntityVehicle(activeVehicle.copy(wheelRadius = it), recordUndo = false)
                    }
                    StudioSlider("Susp K", activeVehicle.suspensionStrength, 5000f..60000f) {
                        viewModel.updateEntityVehicle(activeVehicle.copy(suspensionStrength = it), recordUndo = false)
                    }
                }
            }
        }

        // Footer Info Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .background(SurfaceHeader)
                .border(0.5.dp, BorderHairline)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val wheelCount = vehicleParts.count { it.meshPartRole.startsWith("WHEEL_") }
            Text(
                text = "Wheels Detected: $wheelCount · Parts: ${vehicleParts.size} · Steer: ${String.format(Locale.US, "%.1f°", uiState.vehiclePreviewSteerDeg)}",
                fontSize = 8.5.sp,
                color = TextSecondary,
            )
            Text(
                text = "OpenGL ES 3.0 PBR Renderer",
                fontSize = 8.sp,
                color = CyanBright,
            )
        }
    }
}

@Composable
private fun PbrSlotBadge(label: String, bound: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .background(if (bound) StatusLive.copy(alpha = 0.22f) else SurfaceChip, RoundedCornerShape(3.dp))
            .border(1.dp, if (bound) StatusLive.copy(alpha = 0.65f) else BorderSubtle, RoundedCornerShape(3.dp))
            .padding(vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 7.sp, fontWeight = FontWeight.Bold, color = if (bound) StatusLive else TextMuted)
    }
}

private fun formatVehicleRoleBadge(role: String): String = when (role) {
    "CHASSIS" -> "BODY"
    "WHEEL_FL" -> "W-FL"
    "WHEEL_FR" -> "W-FR"
    "WHEEL_RL" -> "W-RL"
    "WHEEL_RR" -> "W-RR"
    "WHEEL_OTHER" -> "WHEEL"
    "DOOR" -> "DOOR"
    "INTERIOR" -> "INT"
    "GLASS" -> "GLASS"
    "STEERING_WHEEL" -> "STR"
    "HEADLIGHT" -> "LIGHT"
    else -> "PART"
}
