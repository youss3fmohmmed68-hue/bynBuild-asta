package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.CollisionShapeUi
import com.example.engine.EditorDialogType
import com.example.engine.EditorUiState
import com.example.engine.EntityType
import com.example.engine.MaterialUi
import com.example.engine.SceneEntityUi
import com.example.engine.ShadowQuality
import com.example.engine.Vec3Data
import com.example.engine.VehicleCameraModeUi
import com.example.ui.EditorViewModel
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.AxisBlue
import com.example.ui.theme.AxisGreen
import com.example.ui.theme.AxisRed
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyanBright
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.SurfaceChip
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceHeader
import com.example.ui.theme.SurfaceInput
import com.example.ui.theme.SurfacePanel
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun RightInspectorPanel(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    onImportTexture: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(SurfacePanel)
            .border(BorderStroke(1.dp, BorderSubtle))
    ) {
        // ==================== WORLD OUTLINER ====================
        WorldOutlinerSection(
            uiState = uiState,
            viewModel = viewModel,
            modifier = Modifier.weight(uiState.outlinerWeight),
        )

        HorizontalDivider(color = BorderSubtle, thickness = 2.dp)

        // ==================== DETAILS PANEL ====================
        DetailsInspectorSection(
            uiState = uiState,
            viewModel = viewModel,
            onImportTexture = onImportTexture,
            modifier = Modifier.weight(1f - uiState.outlinerWeight),
        )
    }
}

@Composable
private fun WorldOutlinerSection(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    modifier: Modifier = Modifier,
) {
    val menuController = LocalEditorMenuController.current
    var addAnchorBounds by remember { mutableStateOf(Rect.Zero) }

    Column(modifier = modifier.fillMaxWidth()) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .background(SurfaceHeader)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "WORLD OUTLINER",
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.9.sp, fontWeight = FontWeight.SemiBold),
                color = TextPrimary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.onGloballyPositioned { addAnchorBounds = it.boundsInRoot() }) {
                    SmallPanelIcon(Icons.Outlined.Add, "Create Actor", "outliner_add_button") {
                        val targetGroup = uiState.selectedEntity?.let { if (it.type == EntityType.GROUP) it.id else it.parentId } ?: 0
                        val actorTypes = listOf(
                            EntityType.CUBE, EntityType.SPHERE, EntityType.PLANE,
                            EntityType.CYLINDER, EntityType.CONE, EntityType.SKINNED_MESH,
                            EntityType.POINT_LIGHT, EntityType.SPOT_LIGHT, EntityType.DIRECTIONAL_LIGHT,
                            EntityType.GROUP,
                        )
                        menuController?.open(
                            key = "outliner_add",
                            anchor = addAnchorBounds,
                            items = actorTypes.map { type ->
                                InWindowMenuEntry.Action("+ ${type.label}") {
                                    if (type == EntityType.SKINNED_MESH) {
                                        viewModel.createSkinnedCharacter()
                                    } else {
                                        viewModel.createEntity(type, if (type == EntityType.GROUP) 0 else targetGroup)
                                    }
                                }
                            },
                            minWidthDp = 176f,
                        )
                    }
                }
                SmallPanelIcon(Icons.Outlined.ContentCopy, "Duplicate", "outliner_duplicate_button") {
                    viewModel.duplicateSelected()
                }
                SmallPanelIcon(Icons.Outlined.Delete, "Delete", "outliner_delete_button") {
                    uiState.selectedEntity?.let { viewModel.deleteEntity(it.id) }
                }
            }
        }

        // Search input
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp)
                .height(26.dp)
                .background(SurfaceInput, RoundedCornerShape(4.dp))
                .border(1.dp, BorderSubtle, RoundedCornerShape(4.dp))
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Search, null, tint = TextMuted, modifier = Modifier.size(13.dp))
            Spacer(modifier = Modifier.width(5.dp))
            BasicTextField(
                value = uiState.outlinerSearch,
                onValueChange = { viewModel.setOutlinerSearch(it) },
                singleLine = true,
                textStyle = TextStyle(color = TextPrimary, fontSize = 11.sp),
                cursorBrush = SolidColor(CyanPrimary),
                decorationBox = { inner ->
                    if (uiState.outlinerSearch.isEmpty()) {
                        Text("Search actors...", color = TextMuted, fontSize = 11.sp)
                    }
                    inner()
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Hierarchical entity list
        val ordered = remember(uiState.entities, uiState.outlinerSearch) {
            val q = uiState.outlinerSearch.trim().lowercase()
            if (q.isNotEmpty()) {
                uiState.entities.filter { it.name.lowercase().contains(q) }.map { it to 0 }
            } else {
                buildHierarchyOrder(uiState.entities)
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 4.dp),
        ) {
            items(ordered, key = { it.first.id }) { (entity, depth) ->
                val selected = entity.id == uiState.selectedEntityId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(26.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (selected) CyanContainer else Color.Transparent)
                        .clickable { viewModel.selectEntity(entity.id) }
                        .padding(start = (6 + depth * 12).dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        val icon = when {
                            entity.type == EntityType.GROUP -> Icons.Outlined.Folder
                            entity.type == EntityType.SKINNED_MESH -> Icons.Outlined.AccessibilityNew
                            entity.type.isLight -> Icons.Outlined.LightMode
                            else -> Icons.Outlined.ViewInAr
                        }
                        val tint = when {
                            selected -> CyanBright
                            entity.type.isLight -> AmberTertiary
                            entity.type == EntityType.GROUP -> TextSecondary
                            else -> CyanPrimary.copy(alpha = 0.85f)
                        }
                        Icon(icon, null, tint = tint, modifier = Modifier.size(13.dp))
                        Text(
                            text = entity.name,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = if (selected) TextPrimary else if (entity.visible) TextSecondary else TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .clickable { viewModel.toggleEntityVisible(entity.id, entity.visible) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (entity.visible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                            contentDescription = "Toggle Visibility",
                            tint = if (entity.visible) TextMuted else StatusDanger.copy(alpha = 0.7f),
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun buildHierarchyOrder(entities: List<SceneEntityUi>): List<Pair<SceneEntityUi, Int>> {
    val result = mutableListOf<Pair<SceneEntityUi, Int>>()
    val visited = mutableSetOf<Int>()
    fun dfs(parentId: Int, depth: Int) {
        entities.filter { it.parentId == parentId }.forEach { e ->
            if (visited.add(e.id)) {
                result.add(e to depth)
                dfs(e.id, depth + 1)
            }
        }
    }
    dfs(0, 0)
    // Append any orphans safely
    entities.filter { it.id !in visited }.forEach { result.add(it to 0) }
    return result
}

@Composable
private fun DetailsInspectorSection(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    onImportTexture: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        // Tab bar: Object | Material | Lighting
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .background(SurfaceHeader)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            InspectorTab("DETAILS", uiState.detailsTab == 0) { viewModel.setDetailsTab(0) }
            InspectorTab("MATERIAL", uiState.detailsTab == 1) { viewModel.setDetailsTab(1) }
            InspectorTab("LIGHTING", uiState.detailsTab == 2) { viewModel.setDetailsTab(2) }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (uiState.detailsTab) {
                0 -> ObjectDetailsContent(uiState, viewModel)
                1 -> MaterialInspectorContent(uiState, viewModel, onImportTexture)
                else -> LightingInspectorContent(uiState, viewModel)
            }
        }
    }
}

@Composable
private fun InspectorTab(title: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(22.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (selected) CyanContainer else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold),
            color = if (selected) CyanBright else TextMuted,
        )
    }
}

@Composable
private fun ObjectDetailsContent(uiState: EditorUiState, viewModel: EditorViewModel) {
    val entity = uiState.selectedEntity
    if (entity == null) {
        Text("Select an actor in the Outliner or Viewport.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
        return
    }

    // Name & Type badge
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = entity.name,
            style = MaterialTheme.typography.titleSmall.copy(fontSize = 12.sp),
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = entity.type.label,
            style = MaterialTheme.typography.labelSmall,
            color = CyanBright,
            modifier = Modifier
                .background(CyanContainer, RoundedCornerShape(4.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }

    if (entity.type != EntityType.GROUP) {
        InspectorSectionCard("TRANSFORM") {
            Vec3SliderRow("Location", entity.position, -8f..8f, AxisRed, AxisGreen, AxisBlue) { next ->
                viewModel.updateEntityTransform(entity, next, entity.rotation, entity.scale)
            }
            Vec3SliderRow("Rotation", entity.rotation, -180f..180f, AxisRed, AxisGreen, AxisBlue) { next ->
                viewModel.updateEntityTransform(entity, entity.position, next, entity.scale)
            }
            Vec3SliderRow("Scale", entity.scale, 0.2f..4f, AxisRed, AxisGreen, AxisBlue) { next ->
                viewModel.updateEntityTransform(entity, entity.position, entity.rotation, next)
            }
        }
    }

    if (entity.type.isMesh) {
        InspectorSectionCard("MESH & SHADOWS") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Cast Shadows", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Switch(
                    checked = entity.castShadows,
                    onCheckedChange = { viewModel.updateEntityShadows(entity.id, it, entity.receiveShadows) },
                    colors = SwitchDefaults.colors(checkedThumbColor = CyanPrimary, checkedTrackColor = CyanContainer),
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Receive Shadows", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Switch(
                    checked = entity.receiveShadows,
                    onCheckedChange = { viewModel.updateEntityShadows(entity.id, entity.castShadows, it) },
                    colors = SwitchDefaults.colors(checkedThumbColor = CyanPrimary, checkedTrackColor = CyanContainer),
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Play Auto-Rotate", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Switch(
                    checked = entity.autoRotate,
                    onCheckedChange = { viewModel.toggleEntityAutoRotate(entity.id, it) },
                    colors = SwitchDefaults.colors(checkedThumbColor = CyanPrimary, checkedTrackColor = CyanContainer),
                )
            }
        }

        // Quick material selector
        InspectorSectionCard("ASSIGNED MATERIAL") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                uiState.materials.take(3).forEach { mat ->
                    val isAssigned = entity.materialId == mat.id
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(24.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (isAssigned) CyanContainer else SurfaceChip)
                            .border(1.dp, if (isAssigned) CyanPrimary else BorderSubtle, RoundedCornerShape(4.dp))
                            .clickable { viewModel.assignEntityMaterial(entity.id, mat.id) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            mat.name.removePrefix("M_"),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = if (isAssigned) CyanBright else TextSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // ASTA 0.4 Physics & Collision Inspector
        InspectorSectionCard("PHYSICS & COLLISION") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Enable Physics", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Switch(
                    checked = entity.physicsEnabled,
                    onCheckedChange = { viewModel.updateEntityPhysics(entity.copy(physicsEnabled = it)) },
                    colors = SwitchDefaults.colors(checkedThumbColor = CyanPrimary, checkedTrackColor = CyanContainer),
                    modifier = Modifier.testTag("phys_enable_switch"),
                )
            }
            CompactSliderRow("Mass (kg)", entity.mass, 0.2f..50f) {
                viewModel.updateEntityPhysics(entity.copy(mass = it), recordUndo = false)
            }
            Text(
                text = String.format(
                    Locale.US,
                    "Density: %.2f kg/m³ · State: %s",
                    entity.density,
                    if (entity.isStatic) "Static" else if (entity.isKinematic) "Kinematic" else if (entity.isGrounded) "Grounded" else "Dynamic",
                ),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                color = TextMuted,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Gravity Enabled", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Switch(
                    checked = entity.gravityEnabled,
                    onCheckedChange = { viewModel.updateEntityPhysics(entity.copy(gravityEnabled = it)) },
                    colors = SwitchDefaults.colors(checkedThumbColor = CyanPrimary, checkedTrackColor = CyanContainer),
                    modifier = Modifier.testTag("phys_gravity_switch"),
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Is Static", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Switch(
                    checked = entity.isStatic,
                    onCheckedChange = { nextStatic ->
                        viewModel.updateEntityPhysics(
                            entity.copy(
                                isStatic = nextStatic,
                                isKinematic = if (nextStatic) false else entity.isKinematic,
                            )
                        )
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = CyanPrimary, checkedTrackColor = CyanContainer),
                    modifier = Modifier.testTag("phys_static_switch"),
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Is Kinematic", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Switch(
                    checked = entity.isKinematic,
                    onCheckedChange = { nextKin ->
                        viewModel.updateEntityPhysics(
                            entity.copy(
                                isKinematic = nextKin,
                                isStatic = if (nextKin) false else entity.isStatic,
                            )
                        )
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = CyanPrimary, checkedTrackColor = CyanContainer),
                    modifier = Modifier.testTag("phys_kinematic_switch"),
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Collision Enabled", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Switch(
                    checked = entity.collisionEnabled,
                    onCheckedChange = { viewModel.updateEntityPhysics(entity.copy(collisionEnabled = it)) },
                    colors = SwitchDefaults.colors(checkedThumbColor = CyanPrimary, checkedTrackColor = CyanContainer),
                    modifier = Modifier.testTag("phys_collision_switch"),
                )
            }
            Text("Collision Shape", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = TextSecondary)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                CollisionShapeUi.entries.forEach { shape ->
                    val active = entity.collisionShape == shape
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(24.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (active) CyanContainer else SurfaceChip)
                            .border(1.dp, if (active) CyanPrimary else BorderSubtle, RoundedCornerShape(4.dp))
                            .clickable { viewModel.updateEntityPhysics(entity.copy(collisionShape = shape)) }
                            .testTag("phys_shape_${shape.name.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            shape.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                            color = if (active) CyanBright else TextSecondary,
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(24.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(SurfaceChip)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(4.dp))
                        .clickable { viewModel.applyPhysicsImpulse(entity.id, Vec3Data(0f, 5.5f * entity.mass, 0f)) }
                        .testTag("phys_impulse_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Impulse +Y", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = CyanBright)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(24.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(SurfaceChip)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(4.dp))
                        .clickable { viewModel.raycastEntityDown(entity.id) }
                        .testTag("phys_raycast_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Raycast Down", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = AmberTertiary)
                }
            }
            if (uiState.lastRaycastInfo.isNotBlank()) {
                Text(
                    text = uiState.lastRaycastInfo,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = CyanBright,
                )
            }
        }

        // ASTA 0.5 Vehicle Physics & Driving Inspector
        InspectorSectionCard("VEHICLE PHYSICS & DRIVING") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Vehicle Physics Enabled", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Switch(
                    checked = entity.vehicleEnabled,
                    onCheckedChange = { enabled ->
                        viewModel.updateEntityVehicle(
                            entity.copy(
                                vehicleEnabled = enabled,
                                physicsEnabled = if (enabled) true else entity.physicsEnabled,
                            )
                        )
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = CyanPrimary, checkedTrackColor = CyanContainer),
                    modifier = Modifier.testTag("vehicle_enable_switch"),
                )
            }
            if (entity.vehicleEnabled) {
                CompactSliderRow("Veh Mass (kg)", entity.vehicleMass, 400f..5000f, decimals = 0) {
                    viewModel.updateEntityVehicle(entity.copy(vehicleMass = it), recordUndo = false)
                }
                CompactSliderRow("Engine Force", entity.engineForce, 1000f..15000f, decimals = 0) {
                    viewModel.updateEntityVehicle(entity.copy(engineForce = it), recordUndo = false)
                }
                CompactSliderRow("Brake Force", entity.brakeForce, 1000f..20000f, decimals = 0) {
                    viewModel.updateEntityVehicle(entity.copy(brakeForce = it), recordUndo = false)
                }
                CompactSliderRow("Steer Angle", entity.maxSteerAngleDeg, 10f..48f, decimals = 0) {
                    viewModel.updateEntityVehicle(entity.copy(maxSteerAngleDeg = it), recordUndo = false)
                }
                CompactSliderRow("Max Speed", entity.maxSpeedKmh, 30f..240f, decimals = 0) {
                    viewModel.updateEntityVehicle(entity.copy(maxSpeedKmh = it), recordUndo = false)
                }
                Text("Forward Gears (${entity.gearCount})", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = TextSecondary)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(3, 4, 5, 6).forEach { gears ->
                        val active = entity.gearCount == gears
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .height(26.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (active) CyanContainer else SurfaceChip)
                                .border(1.dp, if (active) CyanPrimary else BorderSubtle, RoundedCornerShape(4.dp))
                                .clickable { viewModel.updateEntityVehicle(entity.copy(gearCount = gears)) }
                                .testTag("vehicle_gear_count_$gears"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("${gears}G", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp), color = if (active) CyanBright else TextSecondary)
                        }
                    }
                }
                CompactSliderRow("Wheel Radius", entity.wheelRadius, 0.22f..0.75f, decimals = 2) {
                    viewModel.updateEntityVehicle(entity.copy(wheelRadius = it), recordUndo = false)
                }
                CompactSliderRow("Susp Stiffness", entity.suspensionStrength, 6000f..80000f, decimals = 0) {
                    viewModel.updateEntityVehicle(entity.copy(suspensionStrength = it), recordUndo = false)
                }
                CompactSliderRow("Susp Damping", entity.suspensionDamping, 600f..14000f, decimals = 0) {
                    viewModel.updateEntityVehicle(entity.copy(suspensionDamping = it), recordUndo = false)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .height(28.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(SurfaceChip)
                            .border(1.dp, BorderSubtle, RoundedCornerShape(4.dp))
                            .clickable { viewModel.attachVehicleWheels(entity.id) }
                            .testTag("vehicle_attach_wheels_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Attach 4 Wheels", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = CyanBright)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .height(28.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(SurfaceChip)
                            .border(1.dp, BorderSubtle, RoundedCornerShape(4.dp))
                            .clickable { viewModel.resetActiveVehicle(entity.id) }
                            .testTag("vehicle_reset_inspector_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Reset Vehicle", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = AmberTertiary)
                    }
                }
                Text("Driving Camera Mode", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = TextSecondary)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    VehicleCameraModeUi.entries.forEach { cam ->
                        val active = uiState.vehicleCameraMode == cam
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .height(26.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (active) CyanContainer else SurfaceChip)
                                .border(1.dp, if (active) CyanPrimary else BorderSubtle, RoundedCornerShape(4.dp))
                                .clickable { viewModel.setVehicleCameraMode(cam) }
                                .testTag("vehicle_cam_${cam.name.lowercase()}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(cam.label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = if (active) CyanBright else TextSecondary)
                        }
                    }
                }
                CompactSliderRow("Cam Distance", uiState.vehicleCameraDistance, 2.8f..14f, decimals = 1) {
                    viewModel.updateVehicleCameraConfig(it, uiState.vehicleCameraHeight)
                }
                CompactSliderRow("Cam Height", uiState.vehicleCameraHeight, 0.8f..5.0f, decimals = 1) {
                    viewModel.updateVehicleCameraConfig(uiState.vehicleCameraDistance, it)
                }
            }
        }

        // ASTA 0.6 Advanced Animation & Rig Inspector
        AnimationInspectorSection(
            entity = entity,
            uiState = uiState,
            viewModel = viewModel,
        )
    }

    if (entity.type.isLight) {
        LightActorControls(entity, viewModel)
    }

    // Group parenting dropdown shortcut
    val groups = uiState.entities.filter { it.type == EntityType.GROUP && it.id != entity.id }
    if (groups.isNotEmpty() && entity.type != EntityType.GROUP) {
        InspectorSectionCard("GROUP") {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                groups.take(3).forEach { g ->
                    val active = entity.parentId == g.id
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (active) AmberContainer else SurfaceChip)
                            .clickable { viewModel.moveEntityToGroup(entity.id, if (active) 0 else g.id) }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    ) {
                        Text(
                            g.name,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = if (active) AmberTertiary else TextSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MaterialInspectorContent(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    onImportTexture: () -> Unit,
) {
    val mat = uiState.selectedMaterial
    if (mat == null) {
        Text("No material available.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
        return
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(mat.name, style = MaterialTheme.typography.titleSmall.copy(fontSize = 12.sp), color = TextPrimary)
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(CyanContainer)
                .clickable { viewModel.openDialog(EditorDialogType.CREATE_MATERIAL) }
                .padding(horizontal = 7.dp, vertical = 3.dp),
        ) {
            Text("+ New", style = MaterialTheme.typography.labelSmall, color = CyanBright)
        }
    }

    // Material list switcher
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        uiState.materials.take(4).forEach { m ->
            val selected = m.id == mat.id
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color(m.baseColor.x, m.baseColor.y, m.baseColor.z))
                    .border(if (selected) 2.dp else 1.dp, if (selected) CyanBright else BorderSubtle, CircleShape)
                    .clickable { uiState.selectedEntity?.let { viewModel.assignEntityMaterial(it.id, m.id) } }
            )
        }
    }

    InspectorSectionCard("PBR PARAMETERS") {
        CompactSliderRow("Metallic", mat.metallic, 0f..1f) {
            viewModel.updateMaterial(mat.copy(metallic = it))
        }
        CompactSliderRow("Roughness", mat.roughness, 0.04f..1f) {
            viewModel.updateMaterial(mat.copy(roughness = it))
        }
        CompactSliderRow("Normal Str", mat.normalStrength, 0f..2f) {
            viewModel.updateMaterial(mat.copy(normalStrength = it))
        }
        CompactSliderRow("UV Tiling", mat.uvTiling, 0.5f..8f) {
            viewModel.updateMaterial(mat.copy(uvTiling = it))
        }
    }

    InspectorSectionCard("BASE COLOR") {
        val swatches = listOf(
            Vec3Data(0.22f, 0.56f, 0.82f),
            Vec3Data(0.78f, 0.82f, 0.88f),
            Vec3Data(0.94f, 0.72f, 0.28f),
            Vec3Data(0.86f, 0.30f, 0.32f),
            Vec3Data(0.18f, 0.76f, 0.56f),
            Vec3Data(0.62f, 0.38f, 0.88f),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            swatches.forEach { col ->
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(col.x, col.y, col.z))
                        .border(1.dp, BorderSubtle, RoundedCornerShape(4.dp))
                        .clickable { viewModel.updateMaterial(mat.copy(baseColor = col)) }
                )
            }
        }
        CompactSliderRow("Red", mat.baseColor.x, 0f..1f) { viewModel.updateMaterial(mat.copy(baseColor = mat.baseColor.copy(x = it))) }
        CompactSliderRow("Green", mat.baseColor.y, 0f..1f) { viewModel.updateMaterial(mat.copy(baseColor = mat.baseColor.copy(y = it))) }
        CompactSliderRow("Blue", mat.baseColor.z, 0f..1f) { viewModel.updateMaterial(mat.copy(baseColor = mat.baseColor.copy(z = it))) }
    }

    InspectorSectionCard("TEXTURES") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(26.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(CyanContainer)
                    .clickable { onImportTexture() },
                contentAlignment = Alignment.Center,
            ) {
                Text("Import Map", style = MaterialTheme.typography.labelSmall, color = CyanBright)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(26.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (mat.useCheckerPattern) AmberContainer else SurfaceChip)
                    .clickable { viewModel.updateMaterial(mat.copy(useCheckerPattern = !mat.useCheckerPattern)) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (mat.useCheckerPattern) "Checker: ON" else "Checker: OFF",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (mat.useCheckerPattern) AmberTertiary else TextSecondary,
                )
            }
        }
        if (uiState.uploadedTextures.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            uiState.uploadedTextures.forEach { (texId, name) ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(name, style = MaterialTheme.typography.labelSmall, color = TextSecondary, maxLines = 1, modifier = Modifier.weight(1f))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Albedo",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanBright,
                            modifier = Modifier.clickable { viewModel.assignTextureToSelectedMaterial(texId, false) }.padding(2.dp),
                        )
                        Text(
                            "Norm",
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberTertiary,
                            modifier = Modifier.clickable { viewModel.assignTextureToSelectedMaterial(texId, true) }.padding(2.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LightingInspectorContent(uiState: EditorUiState, viewModel: EditorViewModel) {
    val lightEntities = uiState.entities.filter { it.type.isLight }
    val selectedLight = uiState.selectedEntity?.takeIf { it.type.isLight } ?: lightEntities.firstOrNull()

    InspectorSectionCard("AMBIENT & SHADOWS") {
        CompactSliderRow("Ambient Int", uiState.ambientIntensity, 0f..1.5f) {
            viewModel.setAmbientLighting(uiState.ambientColor, it)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            ShadowQuality.entries.forEach { q ->
                val active = uiState.shadowQuality == q
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(24.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (active) CyanContainer else SurfaceChip)
                        .border(1.dp, if (active) CyanPrimary else BorderSubtle, RoundedCornerShape(4.dp))
                        .clickable { viewModel.setShadowQuality(q) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(q.label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = if (active) CyanBright else TextSecondary)
                }
            }
        }
    }

    if (selectedLight != null) {
        LightActorControls(selectedLight, viewModel)
    } else {
        Text("No lights in scene. Use + to add Directional, Point, or Spot light.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
    }
}

@Composable
private fun LightActorControls(entity: SceneEntityUi, viewModel: EditorViewModel) {
    InspectorSectionCard("LIGHT: ${entity.name}") {
        CompactSliderRow("Intensity", entity.lightIntensity, 0f..20f) {
            viewModel.updateEntityLight(entity.copy(lightIntensity = it))
        }
        if (entity.type == EntityType.POINT_LIGHT || entity.type == EntityType.SPOT_LIGHT) {
            CompactSliderRow("Range", entity.lightRange, 1f..30f) {
                viewModel.updateEntityLight(entity.copy(lightRange = it))
            }
        }
        if (entity.type == EntityType.SPOT_LIGHT) {
            CompactSliderRow("Outer Cone", entity.lightOuterCone, 10f..80f) {
                viewModel.updateEntityLight(entity.copy(lightOuterCone = it))
            }
        }
        val lightPresets = listOf(
            Vec3Data(1f, 0.96f, 0.90f),
            Vec3Data(1f, 0.68f, 0.36f),
            Vec3Data(0.32f, 0.82f, 1f),
            Vec3Data(0.96f, 0.34f, 0.48f),
            Vec3Data(0.45f, 0.95f, 0.58f),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            lightPresets.forEach { c ->
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Color(c.x, c.y, c.z))
                        .border(1.dp, BorderSubtle, CircleShape)
                        .clickable { viewModel.updateEntityLight(entity.copy(lightColor = c)) }
                )
            }
        }
        if (entity.type == EntityType.DIRECTIONAL_LIGHT) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Cast Real-Time Shadows", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Switch(
                    checked = entity.lightCastShadows,
                    onCheckedChange = { viewModel.updateEntityLight(entity.copy(lightCastShadows = it)) },
                    colors = SwitchDefaults.colors(checkedThumbColor = CyanPrimary, checkedTrackColor = CyanContainer),
                )
            }
        }
    }
}

@Composable
private fun InspectorSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceInput, RoundedCornerShape(6.dp))
            .border(1.dp, BorderSubtle, RoundedCornerShape(6.dp))
            .padding(7.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, letterSpacing = 0.8.sp),
            color = TextMuted,
        )
        content()
    }
}

@Composable
private fun Vec3SliderRow(
    label: String,
    value: Vec3Data,
    range: ClosedFloatingPointRange<Float>,
    colorX: Color,
    colorY: Color,
    colorZ: Color,
    onChange: (Vec3Data) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = TextSecondary)
        AxisSlider("X", value.x, range, colorX) { onChange(value.copy(x = it)) }
        AxisSlider("Y", value.y, range, colorY) { onChange(value.copy(y = it)) }
        AxisSlider("Z", value.z, range, colorZ) { onChange(value.copy(z = it)) }
    }
}

@Composable
private fun AxisSlider(
    axis: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    color: Color,
    onChange: (Float) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(22.dp)) {
        Text(axis, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold), color = color, modifier = Modifier.width(12.dp))
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = color, activeTrackColor = color, inactiveTrackColor = BorderSubtle),
            modifier = Modifier.weight(1f),
        )
        Text(
            String.format(Locale.US, "%.1f", value),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = TextSecondary,
            modifier = Modifier.width(34.dp),
        )
    }
}

@Composable
private fun CompactSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    decimals: Int = 2,
    onChange: (Float) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(24.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = TextSecondary, modifier = Modifier.width(72.dp), maxLines = 1)
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = CyanPrimary, activeTrackColor = CyanPrimary, inactiveTrackColor = BorderSubtle),
            modifier = Modifier.weight(1f),
        )
        Text(
            String.format(Locale.US, "%.${decimals}f", value),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = TextPrimary,
            modifier = Modifier.width(42.dp),
            maxLines = 1,
        )
    }
}

@Composable
private fun SmallPanelIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, testTag: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, desc, tint = TextSecondary, modifier = Modifier.size(14.dp))
    }
}
