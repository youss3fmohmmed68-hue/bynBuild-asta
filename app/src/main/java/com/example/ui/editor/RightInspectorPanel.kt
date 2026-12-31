package com.example.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.ArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.ListAlt
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.ActorMobility
import com.example.engine.CharacterCameraModeUi
import com.example.engine.CharacterStudioMode
import com.example.engine.CollisionShapeUi
import com.example.engine.ComponentTypeUi
import com.example.engine.EditorDialogType
import com.example.engine.EditorUiState
import com.example.engine.EntityType
import com.example.engine.ExponentialHeightFogUi
import com.example.engine.GameResolutionProfile
import com.example.engine.SceneEntityUi
import com.example.engine.ShadowQuality
import com.example.engine.SkyAtmosphereUi
import com.example.engine.Vec3Data
import com.example.engine.VehicleCameraModeUi
import com.example.engine.VolumetricCloudUi
import com.example.ui.EditorViewModel
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.AxisBlue
import com.example.ui.theme.AxisGreen
import com.example.ui.theme.AxisRed
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyanBright
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EditorBarBg
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusLive
import com.example.ui.theme.SurfaceChip
import com.example.ui.theme.SurfaceInput
import com.example.ui.theme.SurfacePanel
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.UeAddGreen
import com.example.ui.theme.UeFolderGold
import com.example.ui.theme.UeToolbarBg
import java.util.Locale

@Composable
fun RightInspectorPanel(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    onImportTexture: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var columnHeightPx by remember { mutableFloatStateOf(1f) }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(SurfacePanel)
            .onSizeChanged { if (it.height > 0) columnHeightPx = it.height.toFloat() }
    ) {
        // ==================== TOP: UE5 OUTLINER ====================
        WorldOutlinerSection(
            uiState = uiState,
            viewModel = viewModel,
            modifier = Modifier.weight(uiState.outlinerWeight.coerceIn(0.24f, 0.78f)),
        )

        // Draggable 3.dp black split handle
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(BorderHairline)
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        if (columnHeightPx > 40f) {
                            viewModel.resizeOutlinerWeight(dragAmount.y / columnHeightPx)
                        }
                    }
                }
        )

        // ==================== BOTTOM: DETAILS / WORLD SETTINGS / MATERIAL ====================
        DetailsInspectorSection(
            uiState = uiState,
            viewModel = viewModel,
            onImportTexture = onImportTexture,
            modifier = Modifier.weight((1f - uiState.outlinerWeight).coerceIn(0.22f, 0.76f)),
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
    var sortAsc by remember { mutableStateOf(true) }

    Column(modifier = modifier.fillMaxWidth().background(SurfacePanel)) {
        // Tab header: [≡ Outliner         x]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(25.dp)
                .background(EditorBarBg)
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Row(
                modifier = Modifier
                    .width(136.dp)
                    .height(24.dp)
                    .background(UeToolbarBg, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                    .padding(horizontal = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Outlined.ListAlt, null, tint = TextPrimary, modifier = Modifier.size(13.dp))
                Text(
                    "Outliner",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    Icons.Outlined.Close,
                    "Toggle Right Panel",
                    tint = TextMuted,
                    modifier = Modifier.size(11.dp).clickable { viewModel.toggleRightPanel() },
                )
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(BorderHairline))

        // Search row: Filter | Search... | + Add Actor | Gear
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .background(SurfacePanel)
                .padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(Icons.Outlined.FilterAlt, null, tint = TextSecondary, modifier = Modifier.size(14.dp))
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(21.dp)
                    .background(SurfaceInput, RoundedCornerShape(10.dp))
                    .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                    .padding(horizontal = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Search, null, tint = TextMuted, modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(5.dp))
                BasicTextField(
                    value = uiState.outlinerSearch,
                    onValueChange = { viewModel.setOutlinerSearch(it) },
                    singleLine = true,
                    textStyle = TextStyle(color = TextPrimary, fontSize = 10.5.sp),
                    cursorBrush = SolidColor(CyanPrimary),
                    decorationBox = { inner ->
                        if (uiState.outlinerSearch.isEmpty()) Text("Search...", color = TextMuted, fontSize = 10.sp)
                        inner()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Box(modifier = Modifier.onGloballyPositioned { addAnchorBounds = it.boundsInRoot() }) {
                Icon(
                    Icons.Outlined.AddBox,
                    contentDescription = "Create Actor",
                    tint = TextSecondary,
                    modifier = Modifier
                        .size(14.dp)
                        .clickable {
                            val targetGroup = uiState.selectedEntity?.let { if (it.type == EntityType.GROUP) it.id else it.parentId } ?: 0
                            val actorTypes = listOf(
                                EntityType.CUBE, EntityType.SPHERE, EntityType.PLANE,
                                EntityType.CYLINDER, EntityType.CONE, EntityType.CAPSULE, EntityType.SKINNED_MESH,
                                EntityType.PLAYER_START,
                                EntityType.DIRECTIONAL_LIGHT, EntityType.SKY_LIGHT,
                                EntityType.POINT_LIGHT, EntityType.SPOT_LIGHT,
                                EntityType.SKY_ATMOSPHERE, EntityType.VOLUMETRIC_CLOUD, EntityType.EXPONENTIAL_HEIGHT_FOG,
                                EntityType.GROUP,
                            )
                            menuController?.open(
                                key = "outliner_add",
                                anchor = addAnchorBounds,
                                items = actorTypes.map { type ->
                                    InWindowMenuEntry.Action("+ ${type.label}") {
                                        if (type == EntityType.SKINNED_MESH) viewModel.createSkinnedCharacter()
                                        else viewModel.createEntity(type, if (type == EntityType.GROUP) 0 else targetGroup)
                                    }
                                },
                                minWidthDp = 165f,
                            )
                        }
                        .testTag("outliner_add_button"),
                )
            }
            var outlinerMenuAnchor by remember { mutableStateOf(Rect.Zero) }
            Box(modifier = Modifier.onGloballyPositioned { outlinerMenuAnchor = it.boundsInRoot() }) {
                Icon(
                    Icons.Outlined.Settings,
                    contentDescription = "Outliner Actions",
                    tint = TextMuted,
                    modifier = Modifier
                        .size(13.dp)
                        .clickable {
                            val sel = uiState.selectedEntity
                            val folders = uiState.entities.filter { it.type == EntityType.GROUP && it.id != sel?.id }
                            menuController?.open(
                                key = "outliner_actions",
                                anchor = outlinerMenuAnchor,
                                items = buildList {
                                    add(InWindowMenuEntry.Action("Create Folder") { viewModel.createEntity(EntityType.GROUP) })
                                    if (sel != null) {
                                        add(InWindowMenuEntry.Action("Rename ${sel.name}...") { viewModel.openDialog(EditorDialogType.RENAME_ENTITY) })
                                        add(InWindowMenuEntry.Action("Duplicate") { viewModel.duplicateSelected() })
                                        add(InWindowMenuEntry.Action(if (sel.locked) "Unlock Actor" else "Lock Actor") { viewModel.toggleEntityLocked(sel.id) })
                                        add(InWindowMenuEntry.Divider)
                                        add(InWindowMenuEntry.Action("Move to Root") { viewModel.moveEntityToGroup(sel.id, 0) })
                                        folders.forEach { fld ->
                                            add(InWindowMenuEntry.Action("Move -> ${fld.name}") { viewModel.moveEntityToGroup(sel.id, fld.id) })
                                        }
                                        add(InWindowMenuEntry.Divider)
                                        add(InWindowMenuEntry.Action("Delete...") { viewModel.requestDeleteSelectedEntity() })
                                    }
                                    add(InWindowMenuEntry.Divider)
                                    add(InWindowMenuEntry.Action("${if (uiState.multiSelectMode) "✓ " else "   "}Multi-Select Mode") { viewModel.toggleMultiSelectMode() })
                                },
                                minWidthDp = 175f,
                            )
                        }
                        .testTag("outliner_duplicate_button"),
                )
            }
        }

        // Table Header: [Eye] [*] [Item Label ▲] [Type]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .background(Color(0xFF1F1F1F))
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Visibility, null, tint = TextSecondary, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(6.dp))
            Text("★", fontSize = 10.sp, color = TextMuted, modifier = Modifier.width(12.dp))
            Row(
                modifier = Modifier.weight(0.64f).clickable { sortAsc = !sortAsc },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (sortAsc) "Item Label ▲" else "Item Label ▼",
                    fontSize = 10.sp,
                    color = TextSecondary,
                    maxLines = 1,
                )
            }
            Text("Type", fontSize = 10.sp, color = TextSecondary, modifier = Modifier.weight(0.36f))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(BorderHairline))

        // Outliner rows
        val ordered = remember(uiState.entities, uiState.outlinerSearch, sortAsc) {
            val q = uiState.outlinerSearch.trim().lowercase()
            val list = if (q.isNotEmpty()) {
                uiState.entities.filter { it.name.lowercase().contains(q) }.map { it to 0 }
            } else {
                buildHierarchyOrder(uiState.entities)
            }
            if (sortAsc) list else list.reversed()
        }

        LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f).background(Color(0xFF161616))) {
            // World root row matching UE5 screenshot
            item(key = "__world_root__") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(23.dp)
                        .background(Color(0xFF191919))
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Spacer(Modifier.width(30.dp))
                    Icon(Icons.Outlined.Public, null, tint = TextPrimary, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        "${uiState.currentSceneName.ifBlank { "Untitled" }} (Editor)",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(0.64f),
                    )
                    Text("World", fontSize = 10.sp, color = TextMuted, modifier = Modifier.weight(0.36f))
                }
            }

            items(ordered, key = { it.first.id }) { (entity, depth) ->
                val isPrimary = entity.id == uiState.selectedEntityId
                val isMultiSelected = entity.id in uiState.multiSelectIds
                val rowBg = when {
                    isPrimary -> CyanPrimary
                    isMultiSelected -> CyanPrimary.copy(alpha = 0.42f)
                    else -> Color.Transparent
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(23.dp)
                        .background(rowBg)
                        .clickable {
                            viewModel.selectEntity(entity.id, additive = uiState.multiSelectMode)
                        }
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (entity.visible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                        contentDescription = "Toggle Visibility",
                        tint = when {
                            isPrimary -> Color.White
                            entity.visible -> TextMuted
                            else -> StatusDanger.copy(alpha = 0.8f)
                        },
                        modifier = Modifier
                            .size(13.dp)
                            .clickable { viewModel.toggleEntityVisible(entity.id, entity.visible) },
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = if (entity.locked) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                        contentDescription = if (entity.locked) "Unlock Actor" else "Lock Actor",
                        tint = when {
                            entity.locked && isPrimary -> AmberTertiary
                            entity.locked -> AmberTertiary.copy(alpha = 0.85f)
                            isPrimary -> Color.White.copy(alpha = 0.55f)
                            else -> TextMuted.copy(alpha = 0.35f)
                        },
                        modifier = Modifier
                            .size(11.dp)
                            .clickable { viewModel.toggleEntityLocked(entity.id) }
                            .testTag("outliner_lock_${entity.id}"),
                    )
                    Spacer(Modifier.width(4.dp))
                    val selected = isPrimary || isMultiSelected
                    Row(
                        modifier = Modifier
                            .weight(0.64f)
                            .padding(start = (6 + depth * 12).dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        val icon = when {
                            entity.type == EntityType.GROUP -> Icons.Outlined.Folder
                            entity.type == EntityType.SKINNED_MESH -> Icons.Outlined.AccessibilityNew
                            entity.type == EntityType.DIRECTIONAL_LIGHT || entity.type == EntityType.SKY_LIGHT -> Icons.Outlined.WbSunny
                            entity.type == EntityType.VOLUMETRIC_CLOUD || entity.type == EntityType.EXPONENTIAL_HEIGHT_FOG -> Icons.Outlined.Cloud
                            entity.type == EntityType.SKY_ATMOSPHERE -> Icons.Outlined.Public
                            entity.type == EntityType.PLAYER_START -> Icons.Outlined.Flag
                            entity.type.isLight -> Icons.Outlined.LightMode
                            else -> Icons.Outlined.ViewInAr
                        }
                        val tint = when {
                            selected -> Color.White
                            entity.type == EntityType.GROUP -> UeFolderGold
                            entity.type.isLight || entity.type == EntityType.SKY_LIGHT -> AmberTertiary
                            entity.type == EntityType.VOLUMETRIC_CLOUD || entity.type == EntityType.EXPONENTIAL_HEIGHT_FOG || entity.type == EntityType.SKY_ATMOSPHERE -> CyanBright
                            entity.type == EntityType.PLAYER_START -> UeAddGreen
                            else -> TextSecondary
                        }
                        Icon(icon, null, tint = tint, modifier = Modifier.size(13.dp))
                        Text(
                            text = entity.name,
                            fontSize = 10.5.sp,
                            color = if (selected) Color.White else if (entity.visible) TextPrimary else TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = ueActorTypeLabel(entity),
                        fontSize = 10.sp,
                        color = if (selected) Color.White.copy(alpha = 0.88f) else TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(0.36f),
                    )
                }
            }
        }

        // Bottom actor count footer
        Box(Modifier.fillMaxWidth().height(1.dp).background(BorderHairline))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(21.dp)
                .background(Color(0xFF161616))
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "${uiState.entities.size} ${if (uiState.entities.size == 1) "actor" else "actors"}",
                fontSize = 10.sp,
                color = TextSecondary,
            )
            if (uiState.selectedEntity != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.Edit,
                        contentDescription = "Rename Selected",
                        tint = TextMuted,
                        modifier = Modifier
                            .size(12.dp)
                            .clickable { viewModel.openDialog(EditorDialogType.RENAME_ENTITY) }
                            .testTag("outliner_rename_button"),
                    )
                    Icon(
                        Icons.Outlined.Delete,
                        contentDescription = "Delete Selected",
                        tint = StatusDanger.copy(alpha = 0.85f),
                        modifier = Modifier
                            .size(13.dp)
                            .clickable { viewModel.requestDeleteSelectedEntity() }
                            .testTag("outliner_delete_button"),
                    )
                }
            }
        }
    }
}

private fun ueActorTypeLabel(entity: SceneEntityUi): String = when {
    entity.vehicleEnabled -> "VehiclePawn"
    entity.characterEnabled -> "Character"
    entity.type == EntityType.GROUP -> "Folder"
    entity.type == EntityType.DIRECTIONAL_LIGHT -> "DirectionalLight"
    entity.type == EntityType.POINT_LIGHT -> "PointLight"
    entity.type == EntityType.SPOT_LIGHT -> "SpotLight"
    entity.type == EntityType.SKY_LIGHT -> "SkyLight"
    entity.type == EntityType.SKY_ATMOSPHERE -> "SkyAtmosphere"
    entity.type == EntityType.VOLUMETRIC_CLOUD -> "VolumetricCloud"
    entity.type == EntityType.EXPONENTIAL_HEIGHT_FOG -> "ExponentialHeightFog"
    entity.type == EntityType.PLAYER_START -> "PlayerStart"
    entity.type == EntityType.SKINNED_MESH -> "SkeletalMesh"
    else -> "StaticMeshActor"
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
    var searchQuery by remember { mutableStateOf("") }

    Column(modifier = modifier.fillMaxWidth().background(SurfacePanel)) {
        // UE5 Tab Bar: Details | World Settings | Material
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .background(EditorBarBg)
                .padding(horizontal = 5.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            UeDetailsTab(Icons.Outlined.Edit, "Details", uiState.detailsTab == 0) { viewModel.setDetailsTab(0) }
            UeDetailsTab(Icons.Outlined.Public, "World Settings", uiState.detailsTab == 2) { viewModel.setDetailsTab(2) }
            UeDetailsTab(Icons.Outlined.Palette, "Material", uiState.detailsTab == 1) { viewModel.setDetailsTab(1) }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(BorderHairline))

        // Search row matching screenshot
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(27.dp)
                .background(SurfacePanel)
                .padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(20.dp)
                    .background(SurfaceInput, RoundedCornerShape(10.dp))
                    .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                    .padding(horizontal = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Search, null, tint = TextMuted, modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(5.dp))
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    textStyle = TextStyle(color = TextPrimary, fontSize = 10.5.sp),
                    cursorBrush = SolidColor(CyanPrimary),
                    decorationBox = { inner ->
                        if (searchQuery.isEmpty()) Text("Search", color = TextMuted, fontSize = 10.sp)
                        inner()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Icon(Icons.Outlined.Settings, null, tint = TextMuted, modifier = Modifier.size(14.dp))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(BorderHairline))

        // Accordion Body
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Color(0xFF171717))
                .verticalScroll(rememberScrollState()),
        ) {
            when (uiState.detailsTab) {
                0 -> ObjectDetailsAccordions(uiState, viewModel, searchQuery)
                1 -> MaterialInspectorAccordions(uiState, viewModel, onImportTexture)
                else -> WorldSettingsAccordions(uiState, viewModel)
            }
        }
    }
}

@Composable
private fun UeDetailsTab(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .height(23.dp)
            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
            .background(if (selected) UeToolbarBg else Color.Transparent)
            .drawBehind {
                if (selected) {
                    val stroke = 1.5.dp.toPx()
                    drawRect(
                        color = CyanPrimary,
                        topLeft = Offset(0f, size.height - stroke),
                        size = Size(size.width, stroke),
                    )
                }
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, null, tint = if (selected) TextPrimary else TextMuted, modifier = Modifier.size(12.dp))
        Text(
            label,
            fontSize = 10.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) TextPrimary else TextSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun ObjectDetailsAccordions(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    searchQuery: String,
) {
    val entity = uiState.selectedEntity
    if (entity == null) {
        Box(Modifier.fillMaxWidth().padding(14.dp), contentAlignment = Alignment.Center) {
            Text("Select an actor in the Outliner or Viewport.", fontSize = 9.5.sp, color = TextMuted)
        }
        return
    }
    val q = searchQuery.trim().lowercase()
    fun match(section: String): Boolean = q.isEmpty() || section.lowercase().contains(q)

    // Selected actor name header (clickable rename) + Type badge
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF1D1D1D))
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f).clickable { viewModel.openDialog(EditorDialogType.RENAME_ENTITY) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(entity.name, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Outlined.Edit, "Rename Actor", tint = TextMuted, modifier = Modifier.size(10.dp))
        }
        Text(ueActorTypeLabel(entity), fontSize = 8.5.sp, color = CyanBright)
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(BorderHairline))

    if (entity.type != EntityType.GROUP && match("transform location rotation scale mobility")) {
        UeAccordion("Transform", initiallyExpanded = true) {
            if (entity.locked) {
                Text(
                    "Actor is locked — unlock in Outliner or below to transform.",
                    fontSize = 7.5.sp,
                    color = AmberTertiary,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            UeVec3Row("Location", entity.position, -50f..50f) { next ->
                viewModel.updateEntityTransform(entity, next, entity.rotation, entity.scale)
            }
            UeVec3Row("Rotation", entity.rotation, -360f..360f) { next ->
                viewModel.updateEntityTransform(entity, entity.position, next, entity.scale)
            }
            val maxScale = if (entity.scale.x > 10f || entity.scale.z > 10f || entity.name.equals("Floor", ignoreCase = true)) 300f else 10f
            UeVec3Row("Scale", entity.scale, 0.05f..maxScale) { next ->
                viewModel.updateEntityTransform(entity, entity.position, entity.rotation, next)
            }
            // Mobility selector (Static / Stationary / Movable)
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text("Mobility", fontSize = 8.sp, color = TextSecondary, modifier = Modifier.width(42.dp))
                val currentMob = entity.effectiveMobility()
                ActorMobility.entries.forEach { mob ->
                    val active = currentMob == mob
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(17.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (active) CyanPrimary else SurfaceChip)
                            .clickable { viewModel.updateEntityMobility(entity.id, mob) }
                            .testTag("details_mobility_${mob.name.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(mob.label, fontSize = 7.5.sp, color = if (active) Color.White else TextSecondary, maxLines = 1)
                    }
                }
            }
        }
    }

    if (match("properties visibility lock")) {
        UeAccordion("Properties", initiallyExpanded = true) {
            UeBoolRow("Visible", entity.visible, "details_visible_switch") {
                if (it != entity.visible) viewModel.toggleEntityVisible(entity.id, entity.visible)
            }
            UeBoolRow("Locked", entity.locked, "details_locked_switch") {
                if (it != entity.locked) viewModel.toggleEntityLocked(entity.id)
            }
        }
    }

    if (entity.type.isMesh && match("materials color opacity metallic roughness")) {
        UeAccordion("Materials", initiallyExpanded = true) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                uiState.materials.forEach { mat ->
                    val isAssigned = entity.materialId == mat.id
                    Box(
                        modifier = Modifier
                            .height(20.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (isAssigned) CyanPrimary else SurfaceChip)
                            .border(1.dp, if (isAssigned) CyanBright else BorderSubtle, RoundedCornerShape(2.dp))
                            .clickable { viewModel.assignEntityMaterial(entity.id, mat.id) }
                            .padding(horizontal = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            mat.name.removePrefix("M_"),
                            fontSize = 8.5.sp,
                            color = if (isAssigned) Color.White else TextSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }
            val assignedMat = uiState.materials.firstOrNull { it.id == entity.materialId }
            if (assignedMat != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Color", fontSize = 8.sp, color = TextSecondary, modifier = Modifier.width(36.dp))
                    listOf(
                        Vec3Data(0.22f, 0.56f, 0.82f),
                        Vec3Data(0.78f, 0.82f, 0.88f),
                        Vec3Data(0.94f, 0.72f, 0.28f),
                        Vec3Data(0.86f, 0.30f, 0.32f),
                        Vec3Data(0.18f, 0.76f, 0.56f),
                        Vec3Data(0.62f, 0.38f, 0.88f),
                    ).forEach { col ->
                        Box(
                            Modifier
                                .size(15.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color(col.x, col.y, col.z))
                                .border(1.dp, BorderSubtle, RoundedCornerShape(2.dp))
                                .clickable { viewModel.updateMaterial(assignedMat.copy(baseColor = col)) }
                        )
                    }
                }
                UeSliderRow("Metallic", assignedMat.metallic, 0f..1f, 2) {
                    viewModel.updateMaterial(assignedMat.copy(metallic = it))
                }
                UeSliderRow("Roughness", assignedMat.roughness, 0.04f..1f, 2) {
                    viewModel.updateMaterial(assignedMat.copy(roughness = it))
                }
                UeSliderRow("Opacity", assignedMat.alpha, 0.05f..1f, 2) {
                    viewModel.updateMaterial(assignedMat.copy(alpha = it))
                }
            }
        }
    }

    if (entity.type.isMesh && match("rendering shadows")) {
        UeAccordion("Rendering", initiallyExpanded = false) {
            UeBoolRow("Cast Shadows", entity.castShadows) {
                viewModel.updateEntityShadows(entity.id, it, entity.receiveShadows)
            }
            UeBoolRow("Receive Shadows", entity.receiveShadows) {
                viewModel.updateEntityShadows(entity.id, entity.castShadows, it)
            }
            UeBoolRow("Play Auto-Rotate", entity.autoRotate) {
                viewModel.toggleEntityAutoRotate(entity.id, it)
            }
        }
    }

    if (entity.type.isMesh && match("physics collision")) {
        UeAccordion("Physics & Collision", initiallyExpanded = false) {
            UeBoolRow("Simulate Physics", entity.physicsEnabled, "phys_enable_switch") {
                viewModel.updateEntityPhysics(entity.copy(physicsEnabled = it))
            }
            UeSliderRow("Mass (kg)", entity.mass, 0.2f..50f, 1) {
                viewModel.updateEntityPhysics(entity.copy(mass = it), recordUndo = false)
            }
            UeBoolRow("Enable Gravity", entity.gravityEnabled, "phys_gravity_switch") {
                viewModel.updateEntityPhysics(entity.copy(gravityEnabled = it))
            }
            UeBoolRow("Is Static", entity.isStatic, "phys_static_switch") { nextStatic ->
                viewModel.updateEntityMobility(entity.id, if (nextStatic) ActorMobility.STATIC else ActorMobility.MOVABLE)
            }
            UeBoolRow("Collision", entity.collisionEnabled, "phys_collision_switch") {
                viewModel.updateEntityPhysics(entity.copy(collisionEnabled = it))
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                CollisionShapeUi.entries.forEach { shape ->
                    val active = entity.collisionShape == shape
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(18.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (active) CyanPrimary else SurfaceChip)
                            .clickable { viewModel.updateEntityPhysics(entity.copy(collisionShape = shape)) }
                            .testTag("phys_shape_${shape.name.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(shape.label, fontSize = 8.sp, color = if (active) Color.White else TextSecondary)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Box(
                    Modifier.weight(1f).height(18.dp).background(SurfaceChip, RoundedCornerShape(2.dp))
                        .clickable { viewModel.applyPhysicsImpulse(entity.id, Vec3Data(0f, 5.5f * entity.mass, 0f)) }
                        .testTag("phys_impulse_button"),
                    contentAlignment = Alignment.Center,
                ) { Text("Impulse +Y", fontSize = 8.sp, color = CyanBright) }
                Box(
                    Modifier.weight(1f).height(18.dp).background(SurfaceChip, RoundedCornerShape(2.dp))
                        .clickable { viewModel.raycastEntityDown(entity.id) }
                        .testTag("phys_raycast_button"),
                    contentAlignment = Alignment.Center,
                ) { Text("Raycast Down", fontSize = 8.sp, color = AmberTertiary) }
            }
        }
    }

    if (entity.type.isMesh && match("vehicle driving")) {
        UeAccordion("Vehicle Physics", initiallyExpanded = entity.vehicleEnabled) {
            UeBoolRow("Enable Vehicle", entity.vehicleEnabled, "vehicle_enable_switch") { enabled ->
                viewModel.updateEntityVehicle(entity.copy(vehicleEnabled = enabled, physicsEnabled = if (enabled) true else entity.physicsEnabled))
            }
            if (entity.vehicleEnabled) {
                UeSliderRow("Mass (kg)", entity.vehicleMass, 400f..5000f, 0) {
                    viewModel.updateEntityVehicle(entity.copy(vehicleMass = it), recordUndo = false)
                }
                UeSliderRow("Engine Force", entity.engineForce, 1000f..15000f, 0) {
                    viewModel.updateEntityVehicle(entity.copy(engineForce = it), recordUndo = false)
                }
                UeSliderRow("Max Speed", entity.maxSpeedKmh, 30f..240f, 0) {
                    viewModel.updateEntityVehicle(entity.copy(maxSpeedKmh = it), recordUndo = false)
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    VehicleCameraModeUi.entries.forEach { cam ->
                        val active = uiState.vehicleCameraMode == cam
                        Box(
                            Modifier.weight(1f).height(18.dp).background(if (active) CyanPrimary else SurfaceChip, RoundedCornerShape(2.dp))
                                .clickable { viewModel.setVehicleCameraMode(cam) },
                            contentAlignment = Alignment.Center,
                        ) { Text(cam.label, fontSize = 7.5.sp, color = if (active) Color.White else TextSecondary) }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Box(
                        Modifier.weight(1f).height(18.dp).background(SurfaceChip, RoundedCornerShape(2.dp))
                            .clickable { viewModel.attachVehicleWheels(entity.id) },
                        contentAlignment = Alignment.Center,
                    ) { Text("Attach Wheels", fontSize = 8.sp, color = CyanBright) }
                    Box(
                        Modifier.weight(1f).height(18.dp).background(SurfaceChip, RoundedCornerShape(2.dp))
                            .clickable { viewModel.resetActiveVehicle(entity.id) },
                        contentAlignment = Alignment.Center,
                    ) { Text("Reset", fontSize = 8.sp, color = AmberTertiary) }
                    Box(
                        Modifier.weight(1f).height(18.dp).background(CyanPrimary.copy(alpha = 0.25f), RoundedCornerShape(2.dp))
                            .border(1.dp, CyanPrimary, RoundedCornerShape(2.dp))
                            .clickable { viewModel.openVehicleEditor(entity.id) }
                            .testTag("open_vehicle_editor_button"),
                        contentAlignment = Alignment.Center,
                    ) { Text("Vehicle Ed", fontSize = 7.5.sp, color = CyanBright) }
                }
            }
        }
    }

    if ((entity.characterEnabled || entity.type == EntityType.SKINNED_MESH) && match("character locomotion movement camera capsule crouch")) {
        UeAccordion("Character Component", initiallyExpanded = true) {
            UeBoolRow("Enable Character", entity.characterEnabled, "char_enable_switch") {
                viewModel.updateCharacterComponent(entity.copy(characterEnabled = it))
            }
            if (entity.characterEnabled) {
                // Camera Mode Selector
                Text(
                    text = "Camera Mode",
                    fontSize = 8.5.sp,
                    color = TextSecondary,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    CharacterCameraModeUi.entries.forEach { mode ->
                        val selected = entity.characterCameraMode == mode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(22.dp)
                                .background(
                                    if (selected) CyanPrimary.copy(alpha = 0.25f) else SurfaceChip,
                                    RoundedCornerShape(3.dp),
                                )
                                .border(
                                    1.dp,
                                    if (selected) CyanPrimary else BorderSubtle,
                                    RoundedCornerShape(3.dp),
                                )
                                .clickable { viewModel.setCharacterCameraMode(entity.id, mode) }
                                .testTag("char_cam_mode_${mode.name.lowercase()}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = mode.label,
                                fontSize = 8.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) CyanBright else TextSecondary,
                                maxLines = 1,
                            )
                        }
                    }
                }
                UeBoolRow("Camera Collision", entity.characterCameraCollision, "char_cam_collision_switch") {
                    viewModel.updateCharacterComponent(entity.copy(characterCameraCollision = it))
                }
                if (entity.characterCameraMode == CharacterCameraModeUi.THIRD_PERSON) {
                    UeSliderRow("Follow Distance", entity.characterFollowDistance, 1.8f..12.0f, 1) {
                        viewModel.updateCharacterComponent(entity.copy(characterFollowDistance = it), recordUndo = false)
                    }
                }
                UeSliderRow("Camera Height", entity.characterFollowHeight, 0.8f..3.2f, 2) {
                    viewModel.updateCharacterComponent(entity.copy(characterFollowHeight = it), recordUndo = false)
                }
                UeSliderRow("Move Speed", entity.characterMoveSpeed, 1f..15f, 1) {
                    viewModel.updateCharacterComponent(entity.copy(characterMoveSpeed = it), recordUndo = false)
                }
                UeSliderRow("Run Multiplier", entity.characterRunMult, 1f..3f, 2) {
                    viewModel.updateCharacterComponent(entity.copy(characterRunMult = it), recordUndo = false)
                }
                UeSliderRow("Crouch Speed Mult", entity.characterCrouchSpeedMult, 0.2f..0.95f, 2) {
                    viewModel.updateCharacterComponent(entity.copy(characterCrouchSpeedMult = it), recordUndo = false)
                }
                UeSliderRow("Jump Velocity", entity.characterJumpVel, 2f..14f, 1) {
                    viewModel.updateCharacterComponent(entity.copy(characterJumpVel = it), recordUndo = false)
                }
                UeSliderRow("Gravity Scale", entity.characterGravityScale, 0.2f..3.5f, 2) {
                    viewModel.updateCharacterComponent(entity.copy(characterGravityScale = it), recordUndo = false)
                }
                UeSliderRow("Capsule Radius", entity.characterCapsuleRadius, 0.15f..1.2f, 2) {
                    viewModel.updateCharacterComponent(entity.copy(characterCapsuleRadius = it), recordUndo = false)
                }
                UeSliderRow("Capsule Height", entity.characterCapsuleHeight, 0.9f..3.0f, 2) {
                    viewModel.updateCharacterComponent(entity.copy(characterCapsuleHeight = it), recordUndo = false)
                }
                UeSliderRow("Crouch Height", entity.characterCrouchHeight, 0.65f..2.2f, 2) {
                    viewModel.updateCharacterComponent(entity.copy(characterCrouchHeight = it), recordUndo = false)
                }
                // Honest Animation Status note
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                        .background(SurfaceChip.copy(alpha = 0.65f), RoundedCornerShape(3.dp))
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("char_anim_honesty_note"),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Anim Clips: Idle / Walk / Run / Jump (imported GLB/GLTF matching active)",
                        fontSize = 7.5.sp,
                        color = StatusLive,
                    )
                    Text(
                        text = "Morph Targets: ${entity.characterMorphTargetNames.size} · Root Motion: ${if (entity.characterRootMotion) "ON" else "OFF"}",
                        fontSize = 7.5.sp,
                        color = if (entity.characterMorphTargetNames.isNotEmpty()) CyanBright else TextSecondary,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(22.dp)
                            .background(SurfaceChip, RoundedCornerShape(2.dp))
                            .clickable { viewModel.triggerAnimationAction(entity.id) }
                            .testTag("char_action_jump_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Trigger Jump", fontSize = 8.sp, color = CyanBright)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(22.dp)
                            .background(SurfaceChip, RoundedCornerShape(2.dp))
                            .clickable { viewModel.toggleSkeletonDebug() }
                            .testTag("char_toggle_skel_debug"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(if (uiState.skeletonDebugVisible) "Hide Bones" else "Show Bones", fontSize = 8.sp, color = AmberTertiary)
                    }
                }
            }
        }
    }

    if ((entity.type == EntityType.SKINNED_MESH || entity.animSkeletonId > 0 || entity.characterEnabled) && match("skeletal mesh skeleton bones parts blueprint")) {
        val assignedSkel = uiState.skeletonAssets.firstOrNull { it.id == entity.characterSkeletonRef }
            ?: uiState.skeletonAssets.firstOrNull()
        val assignedBp = uiState.animBlueprints.firstOrNull { it.id == entity.characterAnimBlueprintRef }
        val boneCount = assignedSkel?.bones?.size ?: 0
        val activeClipName = uiState.animClips.firstOrNull { it.id == entity.animClipId }?.name
            ?: when (entity.animClipId) {
                1 -> "Idle"
                2 -> "Walk"
                3 -> "Run"
                4 -> "Jump"
                else -> "None"
            }
        val activeMatName = uiState.materials.firstOrNull { it.id == entity.materialId }?.name ?: "Default"
        val matSlotCount = entity.characterMaterialSlotRefs.size.coerceAtLeast(1)
        val runSpeed = entity.characterMoveSpeed * entity.characterRunMult
        UeAccordion("Skeletal Mesh", initiallyExpanded = true) {
            DetailInfoRow("Character Mesh", entity.characterMeshRef.ifBlank { "No imported mesh" })
            DetailInfoRow("Body Type", entity.characterBodyType.ifBlank { "UNSPECIFIED" })
            DetailInfoRow(
                "Skeleton Rig",
                "${assignedSkel?.name ?: "None"} ($boneCount bones)",
                valueColor = if (boneCount > 0) CyanBright else AmberTertiary,
            )
            DetailInfoRow("Anim Blueprint", assignedBp?.name ?: "Default State Machine", valueColor = CyanBright)
            DetailInfoRow("Active Animation", activeClipName, valueColor = StatusLive)
            DetailInfoRow("Material Slots", "$matSlotCount ($activeMatName)")
            DetailInfoRow(
                "GPU Skinning",
                if (boneCount > 0) "GLES 3.0 · LOD${entity.characterLodLevel}" else "No Skin Data",
                valueColor = if (boneCount > 0) StatusLive else AmberTertiary,
            )
            DetailInfoRow(
                "Movement",
                String.format(java.util.Locale.US, "Walk %.1f · Run %.1f · Jump %.1f", entity.characterMoveSpeed, runSpeed, entity.characterJumpVel),
            )
            DetailInfoRow(
                "Capsule / Gravity",
                String.format(java.util.Locale.US, "R%.2f H%.2f · G%.2f", entity.characterCapsuleRadius, entity.characterCapsuleHeight, entity.characterGravityScale),
            )
            DetailInfoRow(
                "Camera",
                String.format(java.util.Locale.US, "%s · D%.1f H%.1f", entity.characterCameraMode.label, entity.characterFollowDistance, entity.characterFollowHeight),
            )
            if (entity.characterAvailableParts.isNotEmpty()) {
                Text("Mesh Parts", fontSize = 8.sp, color = TextSecondary, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                entity.characterAvailableParts.forEach { part ->
                    val isVisible = part !in entity.characterHiddenParts
                    UeBoolRow(part, isVisible, "details_part_${part.lowercase()}") {
                        viewModel.toggleCharacterMeshPart(entity.id, part)
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(20.dp)
                        .background(Color(0xFF173046), RoundedCornerShape(2.dp))
                        .border(1.dp, CyanPrimary, RoundedCornerShape(2.dp))
                        .clickable { viewModel.openCharacterStudio(CharacterStudioMode.CHARACTER_EDITOR) }
                        .testTag("open_character_editor_btn"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Char Editor", fontSize = 7.5.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(20.dp)
                        .background(SurfaceChip, RoundedCornerShape(2.dp))
                        .clickable { viewModel.openCharacterStudio(CharacterStudioMode.SKELETON_EDITOR) }
                        .testTag("open_skeleton_tab"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Skeleton", fontSize = 7.5.sp, color = CyanBright)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(20.dp)
                        .background(SurfaceChip, RoundedCornerShape(2.dp))
                        .clickable { viewModel.openCharacterStudio(CharacterStudioMode.ANIMATION_BLUEPRINT) }
                        .testTag("open_anim_bp_btn"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Anim BP", fontSize = 7.5.sp, color = AmberTertiary)
                }
            }
        }
    }

    if (entity.cameraEnabled && match("camera fov")) {
        UeAccordion("Camera", initiallyExpanded = true) {
            UeSliderRow("FOV Deg", entity.cameraFovDeg, 25f..110f, 0) {
                viewModel.updateCameraComponent(entity.copy(cameraFovDeg = it), recordUndo = false)
            }
            UeBoolRow("Active Preview", entity.cameraActivePreview) {
                viewModel.updateCameraComponent(entity.copy(cameraActivePreview = it))
            }
        }
    }

    if (entity.movementEnabled && match("movement patrol locomotion")) {
        UeAccordion("Movement", initiallyExpanded = true) {
            UeSliderRow("Linear Speed", entity.movementLinearSpeed, 0f..12f, 1) {
                viewModel.updateMovementComponent(entity.copy(movementLinearSpeed = it), recordUndo = false)
            }
            UeSliderRow("Rotate Y", entity.movementRotateY, -90f..90f, 0) {
                viewModel.updateMovementComponent(entity.copy(movementRotateY = it), recordUndo = false)
            }
        }
    }

    if (entity.type.isMesh && match("animation skeleton")) {
        val currentClipLabel = uiState.animClips.firstOrNull { it.id == entity.animClipId }?.name
            ?: when (entity.animClipId) {
                1 -> "Idle"
                2 -> "Walk"
                3 -> "Run"
                4 -> "Jump"
                else -> "None"
            }
        UeAccordion("Animation", initiallyExpanded = entity.animEnabled) {
            UeBoolRow("Enable Animation", entity.animEnabled, "anim_enable_switch") {
                viewModel.updateEntityAnimation(entity.copy(animEnabled = it, animClipId = if (entity.animClipId > 0) entity.animClipId else 1))
            }
            if (entity.animEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(18.dp).padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Active Clip", fontSize = 8.sp, color = TextSecondary)
                    Text(currentClipLabel, fontSize = 8.sp, color = CyanBright, fontWeight = FontWeight.SemiBold)
                }
                Row(
                    modifier = Modifier.fillMaxWidth().height(18.dp).padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Playback", fontSize = 8.sp, color = TextSecondary)
                    Text(if (entity.animPlaying) "Playing" else "Paused", fontSize = 8.sp, color = if (entity.animPlaying) StatusLive else AmberTertiary)
                }
                UeBoolRow("Looping", entity.animLoop, "anim_loop_switch") {
                    viewModel.updateEntityAnimation(entity.copy(animLoop = it))
                }
                UeBoolRow("State Machine", entity.animUseStateMachine, "anim_sm_switch") {
                    viewModel.updateEntityAnimation(entity.copy(animUseStateMachine = it, animPlaying = if (it) true else entity.animPlaying))
                }
                UeSliderRow("Speed", entity.animPlaybackSpeed, 0.2f..3f, 2) {
                    viewModel.updateEntityAnimation(entity.copy(animPlaybackSpeed = it), recordUndo = false)
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Box(
                        Modifier.weight(1f).height(18.dp).background(SurfaceChip, RoundedCornerShape(2.dp)).clickable { viewModel.setBottomDockTab(1) },
                        contentAlignment = Alignment.Center,
                    ) { Text("Sequencer", fontSize = 7.5.sp, color = CyanBright) }
                    Box(
                        Modifier.weight(1f).height(18.dp).background(SurfaceChip, RoundedCornerShape(2.dp)).clickable { viewModel.openCharacterStudio(CharacterStudioMode.SKELETON_EDITOR) },
                        contentAlignment = Alignment.Center,
                    ) { Text("Skeleton", fontSize = 7.5.sp, color = AmberTertiary) }
                    Box(
                        Modifier.weight(1f).height(18.dp).background(SurfaceChip, RoundedCornerShape(2.dp)).clickable { viewModel.openCharacterStudio(CharacterStudioMode.RETARGET_ANIMATION) },
                        contentAlignment = Alignment.Center,
                    ) { Text("Retarget", fontSize = 7.5.sp, color = TextPrimary) }
                }
            }
        }
    }

    if (entity.type.isLight && match("light sun directional point spot color intensity")) {
        UeAccordion("Light", initiallyExpanded = true) {
            UeSliderRow("Intensity", entity.lightIntensity, 0f..20f, 1) {
                viewModel.updateEntityLight(entity.copy(lightIntensity = it))
            }
            if (entity.type == EntityType.POINT_LIGHT || entity.type == EntityType.SPOT_LIGHT) {
                UeSliderRow("Range", entity.lightRange, 1f..30f, 1) {
                    viewModel.updateEntityLight(entity.copy(lightRange = it))
                }
            }
            if (entity.type == EntityType.SPOT_LIGHT) {
                UeSliderRow("Inner Cone", entity.lightInnerCone, 5f..60f, 0) {
                    val outer = maxOf(entity.lightOuterCone, it + 2f)
                    viewModel.updateEntityLight(entity.copy(lightInnerCone = it, lightOuterCone = outer))
                }
                UeSliderRow("Outer Cone", entity.lightOuterCone, 10f..80f, 0) {
                    val inner = minOf(entity.lightInnerCone, it - 2f)
                    viewModel.updateEntityLight(entity.copy(lightInnerCone = inner, lightOuterCone = it))
                }
            }
            if (entity.type == EntityType.DIRECTIONAL_LIGHT || entity.type == EntityType.SPOT_LIGHT) {
                UeSliderRow("Dir Pitch", entity.rotation.x, -89f..89f, 0) {
                    viewModel.updateEntityTransform(entity, entity.position, entity.rotation.copy(x = it), entity.scale)
                }
                UeSliderRow("Dir Yaw", entity.rotation.y, -180f..180f, 0) {
                    viewModel.updateEntityTransform(entity, entity.position, entity.rotation.copy(y = it), entity.scale)
                }
            }
            if (entity.type == EntityType.DIRECTIONAL_LIGHT) {
                UeBoolRow("Cast Shadows", entity.lightCastShadows) {
                    viewModel.updateEntityLight(entity.copy(lightCastShadows = it))
                }
            } else {
                Text(
                    "Mobile GLES: DirectionalLight casts shadow map; Point/Spot provide real-time PBR illumination.",
                    fontSize = 7.5.sp,
                    color = TextMuted,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                listOf(
                    "Daylight" to Vec3Data(1.0f, 0.97f, 0.92f),
                    "Golden" to Vec3Data(1.0f, 0.78f, 0.52f),
                    "Cool" to Vec3Data(0.86f, 0.93f, 1.0f),
                ).forEach { (label, col) ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(17.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(SurfaceChip)
                            .clickable { viewModel.updateEntityLight(entity.copy(lightColor = col)) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, fontSize = 7.5.sp, color = TextPrimary)
                    }
                }
            }
            UeSliderRow("Color R", entity.lightColor.x, 0f..1f, 2) {
                viewModel.updateEntityLight(entity.copy(lightColor = entity.lightColor.copy(x = it)))
            }
            UeSliderRow("Color G", entity.lightColor.y, 0f..1f, 2) {
                viewModel.updateEntityLight(entity.copy(lightColor = entity.lightColor.copy(y = it)))
            }
            UeSliderRow("Color B", entity.lightColor.z, 0f..1f, 2) {
                viewModel.updateEntityLight(entity.copy(lightColor = entity.lightColor.copy(z = it)))
            }
        }
    }

    if (entity.type == EntityType.SKY_LIGHT && match("skylight sky light ambient color intensity")) {
        UeAccordion("Sky Light", initiallyExpanded = true) {
            UeSliderRow("Intensity", entity.lightIntensity, 0f..2.5f, 2) {
                viewModel.updateEntityLight(entity.copy(lightIntensity = it))
            }
            UeSliderRow("Sky R", entity.lightColor.x, 0f..1f, 2) {
                viewModel.updateEntityLight(entity.copy(lightColor = entity.lightColor.copy(x = it)))
            }
            UeSliderRow("Sky G", entity.lightColor.y, 0f..1f, 2) {
                viewModel.updateEntityLight(entity.copy(lightColor = entity.lightColor.copy(y = it)))
            }
            UeSliderRow("Sky B", entity.lightColor.z, 0f..1f, 2) {
                viewModel.updateEntityLight(entity.copy(lightColor = entity.lightColor.copy(z = it)))
            }
        }
    }

    if (entity.type == EntityType.SKY_ATMOSPHERE && match("sky atmosphere sun zenith horizon rayleigh mie")) {
        val sky = uiState.environment.sky
        UeAccordion("Sky Atmosphere", initiallyExpanded = true) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                listOf(
                    "Unreal Day" to SkyAtmosphereUi(),
                    "Sunset" to SkyAtmosphereUi(
                        zenithColor = Vec3Data(0.14f, 0.22f, 0.48f),
                        horizonColor = Vec3Data(0.92f, 0.56f, 0.36f),
                        rayleighScatter = 1.15f,
                        mieScatter = 1.45f,
                        sunDiscSize = 1.25f,
                        sunGlowIntensity = 1.85f,
                    ),
                    "Overcast" to SkyAtmosphereUi(
                        zenithColor = Vec3Data(0.32f, 0.43f, 0.58f),
                        horizonColor = Vec3Data(0.62f, 0.70f, 0.80f),
                        rayleighScatter = 0.75f,
                        mieScatter = 0.55f,
                        sunDiscSize = 0.70f,
                        sunGlowIntensity = 0.65f,
                    ),
                ).forEach { (presetName, presetSky) ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(17.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(SurfaceChip)
                            .clickable { viewModel.updateSkyAtmosphere(presetSky, recordUndo = true) }
                            .testTag("sky_preset_${presetName.lowercase().replace(" ", "_")}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(presetName, fontSize = 7.5.sp, color = CyanBright, maxLines = 1)
                    }
                }
            }
            UeSliderRow("Rayleigh", sky.rayleighScatter, 0.2f..2.2f, 2) {
                viewModel.updateSkyAtmosphere(sky.copy(rayleighScatter = it))
            }
            UeSliderRow("Mie Glow", sky.mieScatter, 0.1f..2.2f, 2) {
                viewModel.updateSkyAtmosphere(sky.copy(mieScatter = it))
            }
            UeSliderRow("Sun Size", sky.sunDiscSize, 0.4f..2.2f, 2) {
                viewModel.updateSkyAtmosphere(sky.copy(sunDiscSize = it))
            }
            UeSliderRow("Sun Glow", sky.sunGlowIntensity, 0.2f..3.0f, 2) {
                viewModel.updateSkyAtmosphere(sky.copy(sunGlowIntensity = it))
            }
            UeSliderRow("Zenith R", sky.zenithColor.x, 0f..1f, 2) {
                viewModel.updateSkyAtmosphere(sky.copy(zenithColor = sky.zenithColor.copy(x = it)))
            }
            UeSliderRow("Zenith G", sky.zenithColor.y, 0f..1f, 2) {
                viewModel.updateSkyAtmosphere(sky.copy(zenithColor = sky.zenithColor.copy(y = it)))
            }
            UeSliderRow("Zenith B", sky.zenithColor.z, 0f..1f, 2) {
                viewModel.updateSkyAtmosphere(sky.copy(zenithColor = sky.zenithColor.copy(z = it)))
            }
            UeSliderRow("Horizon R", sky.horizonColor.x, 0f..1f, 2) {
                viewModel.updateSkyAtmosphere(sky.copy(horizonColor = sky.horizonColor.copy(x = it)))
            }
            UeSliderRow("Horizon G", sky.horizonColor.y, 0f..1f, 2) {
                viewModel.updateSkyAtmosphere(sky.copy(horizonColor = sky.horizonColor.copy(y = it)))
            }
            UeSliderRow("Horizon B", sky.horizonColor.z, 0f..1f, 2) {
                viewModel.updateSkyAtmosphere(sky.copy(horizonColor = sky.horizonColor.copy(z = it)))
            }
        }
    }

    if (entity.type == EntityType.VOLUMETRIC_CLOUD && match("volumetric cloud coverage density wind scale")) {
        val clouds = uiState.environment.clouds
        UeAccordion("Volumetric Cloud", initiallyExpanded = true) {
            UeSliderRow("Coverage", clouds.coverage, 0f..1f, 2) {
                viewModel.updateVolumetricCloud(clouds.copy(coverage = it))
            }
            UeSliderRow("Density", clouds.density, 0f..2f, 2) {
                viewModel.updateVolumetricCloud(clouds.copy(density = it))
            }
            UeSliderRow("Altitude", clouds.altitude, 0.8f..4.0f, 2) {
                viewModel.updateVolumetricCloud(clouds.copy(altitude = it))
            }
            UeSliderRow("Cloud Scale", clouds.cloudScale, 0.4f..2.5f, 2) {
                viewModel.updateVolumetricCloud(clouds.copy(cloudScale = it))
            }
            UeSliderRow("Wind Speed", clouds.windSpeed, 0f..0.1f, 3) {
                viewModel.updateVolumetricCloud(clouds.copy(windSpeed = it))
            }
        }
    }

    if (entity.type == EntityType.EXPONENTIAL_HEIGHT_FOG && match("exponential height fog horizon distance density")) {
        val fog = uiState.environment.fog
        UeAccordion("Exponential Height Fog", initiallyExpanded = true) {
            UeSliderRow("Density", fog.density, 0f..0.02f, 4) {
                viewModel.updateExponentialHeightFog(fog.copy(density = it))
            }
            UeSliderRow("Start Dist", fog.startDistance, 0f..80f, 1) {
                viewModel.updateExponentialHeightFog(fog.copy(startDistance = it))
            }
            UeSliderRow("Horizon Blend", fog.horizonFalloff, 0f..1f, 2) {
                viewModel.updateExponentialHeightFog(fog.copy(horizonFalloff = it))
            }
            UeSliderRow("Fog R", fog.fogColor.x, 0f..1f, 2) {
                viewModel.updateExponentialHeightFog(fog.copy(fogColor = fog.fogColor.copy(x = it)))
            }
            UeSliderRow("Fog G", fog.fogColor.y, 0f..1f, 2) {
                viewModel.updateExponentialHeightFog(fog.copy(fogColor = fog.fogColor.copy(y = it)))
            }
            UeSliderRow("Fog B", fog.fogColor.z, 0f..1f, 2) {
                viewModel.updateExponentialHeightFog(fog.copy(fogColor = fog.fogColor.copy(z = it)))
            }
        }
    }

    if (entity.type == EntityType.PLAYER_START && match("player start spawn")) {
        UeAccordion("Player Start", initiallyExpanded = true) {
            Row(
                modifier = Modifier.fillMaxWidth().height(20.dp).padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Auto Possess", fontSize = 8.5.sp, color = TextSecondary)
                Text("Player 0", fontSize = 8.5.sp, fontWeight = FontWeight.SemiBold, color = StatusLive)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 3.dp)
                    .height(19.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(SurfaceChip)
                    .clickable { viewModel.createPlayableCharacter() },
                contentAlignment = Alignment.Center,
            ) {
                Text("Spawn Playable Character", fontSize = 8.sp, color = CyanBright)
            }
        }
    }

    if (match("components camera audio character movement")) {
        val menuController = LocalEditorMenuController.current
        var addCompAnchor by remember { mutableStateOf(Rect.Zero) }
        val attached = entity.attachedComponents()
        UeAccordion("Components (${attached.size})", initiallyExpanded = false) {
            // Add Component Button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 3.dp)
                    .height(19.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(UeAddGreen.copy(alpha = 0.2f))
                    .border(1.dp, UeAddGreen.copy(alpha = 0.7f), RoundedCornerShape(2.dp))
                    .onGloballyPositioned { addCompAnchor = it.boundsInRoot() }
                    .clickable {
                        val missing = ComponentTypeUi.entries.filter { it !in attached }
                        menuController?.open(
                            key = "add_component",
                            anchor = addCompAnchor,
                            items = missing.map { ct ->
                                InWindowMenuEntry.Action("+ ${ct.label}") {
                                    viewModel.addComponentToEntity(entity.id, ct)
                                }
                            }.ifEmpty { listOf(InWindowMenuEntry.Action("All components attached", enabled = false) {}) },
                            minWidthDp = 160f,
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text("+ Add Component", fontSize = 8.5.sp, fontWeight = FontWeight.SemiBold, color = UeAddGreen)
            }

            attached.forEach { ct ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(19.dp)
                        .background(Color(0xFF1C1C1C))
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(ct.label, fontSize = 8.5.sp, color = TextPrimary)
                    Text(
                        "Remove",
                        fontSize = 8.sp,
                        color = StatusDanger,
                        modifier = Modifier.clickable { viewModel.removeComponentFromEntity(entity.id, ct) },
                    )
                }
            }

            if (entity.cameraEnabled) {
                UeSliderRow("Cam FOV", entity.cameraFovDeg, 25f..110f, 0) {
                    viewModel.updateCameraComponent(entity.copy(cameraFovDeg = it), recordUndo = false)
                }
                UeBoolRow("Active Cam", entity.cameraActivePreview) {
                    viewModel.updateCameraComponent(entity.copy(cameraActivePreview = it))
                }
            }
            if (entity.audioEnabled) {
                UeSliderRow("Volume", entity.audioVolume, 0f..1f, 2) {
                    viewModel.updateAudioComponent(entity.copy(audioVolume = it), recordUndo = false)
                }
                UeBoolRow("Playing", entity.audioPlaying) {
                    viewModel.updateAudioComponent(entity.copy(audioPlaying = it))
                }
            }
            if (entity.characterEnabled) {
                UeSliderRow("Move Spd", entity.characterMoveSpeed, 1f..15f, 1) {
                    viewModel.updateCharacterComponent(entity.copy(characterMoveSpeed = it), recordUndo = false)
                }
                UeBoolRow("Follow Cam", entity.characterFollowCam) {
                    viewModel.updateCharacterComponent(entity.copy(characterFollowCam = it))
                }
            }
            if (entity.movementEnabled) {
                UeSliderRow("Linear Spd", entity.movementLinearSpeed, 0f..12f, 1) {
                    viewModel.updateMovementComponent(entity.copy(movementLinearSpeed = it), recordUndo = false)
                }
            }
        }
    }
}

@Composable
private fun WorldSettingsAccordions(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
) {
    val menuController = LocalEditorMenuController.current
    var resAnchor by remember { mutableStateOf(Rect.Zero) }

    // Exact UE5 Screenshot World Settings categories!
    UeAccordion("Game Mode", initiallyExpanded = true) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Target Resolution", fontSize = 8.5.sp, color = TextSecondary, modifier = Modifier.weight(0.48f))
            Row(
                modifier = Modifier
                    .weight(0.52f)
                    .height(17.dp)
                    .background(SurfaceInput, RoundedCornerShape(2.dp))
                    .border(1.dp, BorderSubtle, RoundedCornerShape(2.dp))
                    .onGloballyPositioned { resAnchor = it.boundsInRoot() }
                    .clickable {
                        menuController?.open(
                            key = "ws_res_profile",
                            anchor = resAnchor,
                            items = GameResolutionProfile.entries.map { p ->
                                InWindowMenuEntry.Action("${if (uiState.gameResolution == p) "● " else "   "}${p.label}") {
                                    viewModel.setGameResolution(p)
                                }
                            },
                            minWidthDp = 175f,
                        )
                    }
                    .padding(horizontal = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(uiState.gameResolution.label, fontSize = 8.sp, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Outlined.ArrowDropDown, null, tint = TextSecondary, modifier = Modifier.size(11.dp))
            }
        }
        UeBoolRow("Game Preview Frame", uiState.isGamePreviewMode) {
            if (it != uiState.isGamePreviewMode) viewModel.toggleGamePreviewMode()
        }
    }

    UeAccordion("Lightmass", initiallyExpanded = false) {
        UeSliderRow("Ambient Int", uiState.ambientIntensity, 0f..1.5f, 2) {
            viewModel.setAmbientLighting(uiState.ambientColor, it)
        }
        UeSliderRow("Cloud Cover", uiState.environment.clouds.coverage, 0f..1f, 2) {
            viewModel.updateVolumetricCloud(uiState.environment.clouds.copy(coverage = it))
        }
        UeSliderRow("Fog Density", uiState.environment.fog.density, 0f..0.02f, 4) {
            viewModel.updateExponentialHeightFog(uiState.environment.fog.copy(density = it))
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            ShadowQuality.entries.forEach { q ->
                val active = uiState.shadowQuality == q
                Box(
                    Modifier
                        .weight(1f)
                        .height(18.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (active) CyanPrimary else SurfaceChip)
                        .clickable { viewModel.setShadowQuality(q) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("${q.resolution}px", fontSize = 8.sp, color = if (active) Color.White else TextSecondary)
                }
            }
        }
    }

    UeAccordion("World", initiallyExpanded = true) {
        UeBoolRow("Enable Terrain System", uiState.terrainEnabled) {
            if (it != uiState.terrainEnabled) viewModel.toggleTerrainEnabled()
        }
        UeBoolRow("Frustum Culling", uiState.frustumCullingEnabled) {
            if (it != uiState.frustumCullingEnabled) viewModel.toggleFrustumCulling()
        }
        UeBoolRow("Material Batching", uiState.batchingEnabled) {
            if (it != uiState.batchingEnabled) viewModel.toggleBatching()
        }
        UeBoolRow("Physics Debug Lines", uiState.physicsDebugVisible) {
            if (it != uiState.physicsDebugVisible) viewModel.togglePhysicsDebug()
        }
        UeBoolRow("Vehicle Debug Vectors", uiState.vehicleDebugVisible) {
            if (it != uiState.vehicleDebugVisible) viewModel.toggleVehicleDebug()
        }
        UeBoolRow("Skeleton Debug Bones", uiState.skeletonDebugVisible) {
            if (it != uiState.skeletonDebugVisible) viewModel.toggleSkeletonDebug()
        }
        // Kill Z readout matching screenshot
        Row(
            modifier = Modifier.fillMaxWidth().height(21.dp).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Kill Z", fontSize = 8.5.sp, color = TextSecondary, modifier = Modifier.weight(0.48f))
            Box(
                modifier = Modifier
                    .weight(0.52f)
                    .height(16.dp)
                    .background(SurfaceInput, RoundedCornerShape(2.dp))
                    .border(1.dp, BorderSubtle, RoundedCornerShape(2.dp))
                    .padding(horizontal = 5.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text("-1048575.0", fontSize = 8.5.sp, color = TextPrimary)
            }
        }
    }

    UeAccordion("Advanced", initiallyExpanded = false) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Box(
                Modifier.weight(1f).height(20.dp).background(SurfaceChip, RoundedCornerShape(2.dp))
                    .clickable { viewModel.recompileShadersAndBuild() },
                contentAlignment = Alignment.Center,
            ) { Text("Recompile Shaders", fontSize = 8.sp, color = CyanBright) }
            Box(
                Modifier.weight(1f).height(20.dp).background(SurfaceChip, RoundedCornerShape(2.dp))
                    .clickable { viewModel.openDialog(EditorDialogType.PERF_MONITOR) },
                contentAlignment = Alignment.Center,
            ) { Text("Perf Monitor", fontSize = 8.sp, color = TextPrimary) }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 2.dp)
                .height(20.dp)
                .background(SurfaceChip, RoundedCornerShape(2.dp))
                .clickable { viewModel.openDialog(EditorDialogType.STRESS_VALIDATION) },
            contentAlignment = Alignment.Center,
        ) { Text("GPU Stress Validation", fontSize = 8.sp, color = AmberTertiary) }
    }
}

@Composable
private fun MaterialInspectorAccordions(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    onImportTexture: () -> Unit,
) {
    val mat = uiState.selectedMaterial
    if (mat == null) {
        Box(Modifier.fillMaxWidth().padding(14.dp), contentAlignment = Alignment.Center) {
            Text("No material selected.", fontSize = 9.5.sp, color = TextMuted)
        }
        return
    }
    Row(
        modifier = Modifier.fillMaxWidth().background(Color(0xFF1D1D1D)).padding(horizontal = 6.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(mat.name, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
        Text("+ New", fontSize = 8.5.sp, color = UeAddGreen, modifier = Modifier.clickable { viewModel.openDialog(EditorDialogType.CREATE_MATERIAL) })
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(BorderHairline))

    UeAccordion("PBR Parameters", initiallyExpanded = true) {
        UeSliderRow("Metallic", mat.metallic, 0f..1f, 2) { viewModel.updateMaterial(mat.copy(metallic = it)) }
        UeSliderRow("Roughness", mat.roughness, 0.04f..1f, 2) { viewModel.updateMaterial(mat.copy(roughness = it)) }
        UeSliderRow("Opacity", mat.alpha, 0.05f..1f, 2) { viewModel.updateMaterial(mat.copy(alpha = it)) }
        UeSliderRow("Normal Str", mat.normalStrength, 0f..2f, 2) { viewModel.updateMaterial(mat.copy(normalStrength = it)) }
        UeSliderRow("UV Tiling", mat.uvTiling, 0.5f..8f, 1) { viewModel.updateMaterial(mat.copy(uvTiling = it)) }
    }

    UeAccordion("Base Color", initiallyExpanded = true) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf(
                Vec3Data(0.22f, 0.56f, 0.82f),
                Vec3Data(0.78f, 0.82f, 0.88f),
                Vec3Data(0.94f, 0.72f, 0.28f),
                Vec3Data(0.86f, 0.30f, 0.32f),
                Vec3Data(0.18f, 0.76f, 0.56f),
                Vec3Data(0.62f, 0.38f, 0.88f),
            ).forEach { col ->
                Box(
                    Modifier.size(18.dp).clip(RoundedCornerShape(2.dp))
                        .background(Color(col.x, col.y, col.z))
                        .border(1.dp, BorderSubtle, RoundedCornerShape(2.dp))
                        .clickable { viewModel.updateMaterial(mat.copy(baseColor = col)) }
                )
            }
        }
        UeSliderRow("Red", mat.baseColor.x, 0f..1f, 2) { viewModel.updateMaterial(mat.copy(baseColor = mat.baseColor.copy(x = it))) }
        UeSliderRow("Green", mat.baseColor.y, 0f..1f, 2) { viewModel.updateMaterial(mat.copy(baseColor = mat.baseColor.copy(y = it))) }
        UeSliderRow("Blue", mat.baseColor.z, 0f..1f, 2) { viewModel.updateMaterial(mat.copy(baseColor = mat.baseColor.copy(z = it))) }
    }

    UeAccordion("Textures", initiallyExpanded = false) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                Modifier.weight(1f).height(20.dp).background(SurfaceChip, RoundedCornerShape(2.dp))
                    .clickable { onImportTexture() },
                contentAlignment = Alignment.Center,
            ) { Text("Import Map", fontSize = 8.sp, color = CyanBright) }
            Box(
                Modifier.weight(1f).height(20.dp).background(SurfaceChip, RoundedCornerShape(2.dp))
                    .clickable { viewModel.updateMaterial(mat.copy(useCheckerPattern = !mat.useCheckerPattern)) },
                contentAlignment = Alignment.Center,
            ) { Text(if (mat.useCheckerPattern) "Checker: ON" else "Checker: OFF", fontSize = 8.sp, color = TextPrimary) }
        }
    }
}

@Composable
private fun UeAccordion(
    title: String,
    initiallyExpanded: Boolean = true,
    content: @Composable () -> Unit,
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(20.dp)
                .background(UeToolbarBg)
                .clickable { expanded = !expanded }
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (expanded) Icons.Outlined.ArrowDropDown else Icons.Outlined.ArrowRight,
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier.size(13.dp),
            )
            Text(title, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(BorderHairline))
        if (expanded) {
            Column(
                modifier = Modifier.fillMaxWidth().background(Color(0xFF171717)).padding(vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                content()
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(BorderHairline))
        }
    }
}

@Composable
private fun UeVec3Row(
    label: String,
    value: Vec3Data,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Vec3Data) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 1.dp)) {
        Text(label, fontSize = 8.sp, color = TextSecondary)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            UeAxisValueChip("X", AxisRed, value.x, range) { onChange(value.copy(x = it)) }
            UeAxisValueChip("Y", AxisGreen, value.y, range) { onChange(value.copy(y = it)) }
            UeAxisValueChip("Z", AxisBlue, value.z, range) { onChange(value.copy(z = it)) }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.UeAxisValueChip(
    axis: String,
    color: Color,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    val step = ((range.endInclusive - range.start) / 40f).coerceAtLeast(0.1f)
    var editing by remember { mutableStateOf(false) }
    var textBuf by remember(value) { mutableStateOf(String.format(Locale.US, "%.2f", value)) }

    Row(
        modifier = Modifier
            .weight(1f)
            .height(17.dp)
            .background(SurfaceInput, RoundedCornerShape(2.dp))
            .border(1.dp, if (editing) CyanBright else BorderSubtle, RoundedCornerShape(2.dp))
            .clickable {
                textBuf = String.format(Locale.US, "%.2f", value)
                editing = true
            }
            .pointerInput(axis, value, editing) {
                if (!editing) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        val next = (value + dragAmount.x * step * 0.15f).coerceIn(range.start, range.endInclusive)
                        onChange(next)
                    }
                }
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.width(3.dp).fillMaxHeight().background(color))
        if (editing) {
            BasicTextField(
                value = textBuf,
                onValueChange = { textBuf = it },
                singleLine = true,
                textStyle = TextStyle(color = TextPrimary, fontSize = 8.sp),
                cursorBrush = SolidColor(CyanBright),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
                    imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                ),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                    onDone = {
                        textBuf.toFloatOrNull()?.let { parsed ->
                            onChange(parsed.coerceIn(range.start, range.endInclusive))
                        }
                        editing = false
                    }
                ),
                modifier = Modifier.weight(1f).padding(horizontal = 3.dp),
            )
            Text(
                "✓",
                fontSize = 8.sp,
                color = CyanBright,
                modifier = Modifier
                    .clickable {
                        textBuf.toFloatOrNull()?.let { parsed ->
                            onChange(parsed.coerceIn(range.start, range.endInclusive))
                        }
                        editing = false
                    }
                    .padding(end = 3.dp),
            )
        } else {
            Text(
                String.format(Locale.US, "%.2f", value),
                fontSize = 8.sp,
                color = TextPrimary,
                maxLines = 1,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
    }
}

@Composable
private fun UeBoolRow(
    label: String,
    checked: Boolean,
    testTag: String? = null,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(19.dp)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, fontSize = 8.5.sp, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Checkbox(
            checked = checked,
            onCheckedChange = onChange,
            colors = CheckboxDefaults.colors(
                checkedColor = CyanPrimary,
                uncheckedColor = TextMuted,
                checkmarkColor = Color.White,
            ),
            modifier = Modifier.size(18.dp).let { if (testTag != null) it.testTag(testTag) else it },
        )
    }
}

@Composable
private fun UeSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    decimals: Int,
    onChange: (Float) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(19.dp).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 8.sp, color = TextSecondary, modifier = Modifier.width(64.dp), maxLines = 1)
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = CyanPrimary, activeTrackColor = CyanPrimary, inactiveTrackColor = BorderSubtle),
            modifier = Modifier.weight(1f),
        )
        Text(String.format(Locale.US, "%.${decimals}f", value), fontSize = 8.sp, color = TextPrimary, modifier = Modifier.width(34.dp))
    }
}

@Composable
private fun DetailInfoRow(
    label: String,
    value: String,
    valueColor: Color = TextPrimary,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(20.dp)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, fontSize = 8.5.sp, color = TextSecondary, maxLines = 1)
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            fontSize = 8.sp,
            fontWeight = FontWeight.Medium,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

