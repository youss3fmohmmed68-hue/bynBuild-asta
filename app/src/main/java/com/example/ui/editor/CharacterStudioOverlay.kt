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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Grid4x4
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.CharacterBodyType
import com.example.engine.CharacterPartCategory
import com.example.engine.CharacterStudioMode
import com.example.engine.EditorUiState
import com.example.engine.EntityType
import com.example.engine.SceneEntityUi
import com.example.engine.SkeletonAssetDef
import com.example.engine.SkeletonRetargetValidator
import com.example.engine.Vec3Data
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
import com.example.ui.theme.SurfaceInput
import com.example.ui.theme.SurfacePanel
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

/**
 * Full-screen Unreal-inspired Character Studio shell layered over the REAL OpenGL ES 3.0 viewport.
 * The center pane stays transparent so live orbit, zoom, grid, lighting, PBR materials, skeleton
 * debug bones, and GPU-skinned animation run directly on the existing engine renderer.
 */
@Composable
fun CharacterStudioOverlay(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    onImportFile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val mode = uiState.characterStudioMode
    if (mode == CharacterStudioMode.NONE) return

    BackHandler { viewModel.closeCharacterStudio() }

    Column(modifier = modifier.fillMaxSize()) {
        val activeCharEntity: SceneEntityUi? = uiState.selectedEntity
            ?.takeIf { it.characterEnabled || it.type == EntityType.SKINNED_MESH }
            ?: uiState.entities.firstOrNull { it.characterEnabled || it.type == EntityType.SKINNED_MESH }
        // Top Studio Chrome Bar with all 11 Character Editor actions
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .background(EditorBarBg)
                .border(0.5.dp, BorderHairline)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "CHARACTER STUDIO",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = CyanBright,
                maxLines = 1,
            )
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StudioTabButton(Icons.Outlined.PersonAdd, "Add Character", mode == CharacterStudioMode.CREATE_CHARACTER, "studio_tab_create") {
                    viewModel.openCharacterStudio(CharacterStudioMode.CREATE_CHARACTER)
                }
                StudioTabButton(Icons.Outlined.FolderOpen, "Import Character", false, "studio_import_glb_button", tintOverride = AmberTertiary) {
                    onImportFile()
                }
                StudioTabButton(Icons.Outlined.AccessibilityNew, "Edit Character", mode == CharacterStudioMode.CHARACTER_EDITOR && !uiState.characterPreviewMode, "studio_tab_editor") {
                    if (uiState.characterPreviewMode) viewModel.toggleCharacterPreviewMode()
                    viewModel.openCharacterStudio(CharacterStudioMode.CHARACTER_EDITOR)
                }
                StudioTabButton(Icons.Outlined.Visibility, "Character Preview", uiState.characterPreviewMode, "studio_tab_preview") {
                    viewModel.toggleCharacterPreviewMode()
                }
                StudioTabButton(Icons.Outlined.ViewInAr, "Mesh Editor", mode == CharacterStudioMode.CHARACTER_EDITOR, "studio_tab_mesh_editor", enabled = activeCharEntity != null) {
                    if (uiState.characterPreviewMode) viewModel.toggleCharacterPreviewMode()
                    viewModel.openCharacterStudio(CharacterStudioMode.CHARACTER_EDITOR)
                }
                StudioTabButton(Icons.Outlined.AutoFixHigh, "Skeleton Editor", mode == CharacterStudioMode.SKELETON_EDITOR, "studio_tab_skeleton") {
                    if (uiState.characterPreviewMode) viewModel.toggleCharacterPreviewMode()
                    viewModel.openCharacterStudio(CharacterStudioMode.SKELETON_EDITOR)
                }
                StudioTabButton(Icons.Outlined.Animation, "Animation Editor", mode == CharacterStudioMode.ANIMATION_BLUEPRINT, "studio_tab_blueprint") {
                    if (uiState.characterPreviewMode) viewModel.toggleCharacterPreviewMode()
                    viewModel.openCharacterStudio(CharacterStudioMode.ANIMATION_BLUEPRINT)
                }
                StudioTabButton(Icons.Outlined.Palette, "Material Editor", false, "studio_tab_material_editor") {
                    viewModel.setBottomDockTab(3)
                    viewModel.closeCharacterStudio()
                }
                StudioTabButton(Icons.Outlined.Restore, "Reset Character", false, "studio_btn_reset_character", enabled = activeCharEntity != null, tintOverride = AmberTertiary) {
                    if (activeCharEntity != null) viewModel.resetCharacterToDefaults(activeCharEntity.id)
                }
                StudioTabButton(Icons.Outlined.Save, "Save Character", false, "studio_btn_save_character", enabled = activeCharEntity != null, tintOverride = StatusLive) {
                    viewModel.saveSelectedCharacterAsset()
                }
                StudioTabButton(Icons.Outlined.Download, "Export Character", false, "studio_btn_export_character", enabled = activeCharEntity != null) {
                    viewModel.exportSelectedCharacterAsset()
                }
                StudioTabButton(Icons.Outlined.Repeat, "Retarget", mode == CharacterStudioMode.RETARGET_ANIMATION, "studio_tab_retarget") {
                    if (uiState.characterPreviewMode) viewModel.toggleCharacterPreviewMode()
                    viewModel.openCharacterStudio(CharacterStudioMode.RETARGET_ANIMATION)
                }
            }
            Surface(
                color = StatusDanger.copy(alpha = 0.22f),
                shape = RoundedCornerShape(4.dp),
                border = BorderStroke(1.dp, StatusDanger.copy(alpha = 0.65f)),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable { viewModel.closeCharacterStudio() }
                    .testTag("studio_close_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close Character Studio", tint = TextPrimary, modifier = Modifier.size(14.dp))
                    Text("Close", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                }
            }
        }

        if (uiState.studioLastError.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AmberTertiary.copy(alpha = 0.16f))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = uiState.studioLastError,
                    fontSize = 9.sp,
                    color = AmberTertiary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Studio Body
        when (mode) {
            CharacterStudioMode.CREATE_CHARACTER -> CreateCharacterPane(
                uiState = uiState,
                viewModel = viewModel,
                onImportFile = onImportFile,
                modifier = Modifier.weight(1f),
            )
            CharacterStudioMode.CHARACTER_EDITOR -> CharacterEditorPane(
                uiState = uiState,
                viewModel = viewModel,
                onImportFile = onImportFile,
                modifier = Modifier.weight(1f),
            )
            CharacterStudioMode.SKELETON_EDITOR -> SkeletonEditorPane(
                uiState = uiState,
                viewModel = viewModel,
                modifier = Modifier.weight(1f),
            )
            CharacterStudioMode.ANIMATION_BLUEPRINT -> AnimBlueprintPane(
                uiState = uiState,
                viewModel = viewModel,
                modifier = Modifier.weight(1f),
            )
            CharacterStudioMode.RETARGET_ANIMATION -> RetargetAnimationPane(
                uiState = uiState,
                viewModel = viewModel,
                modifier = Modifier.weight(1f),
            )
            CharacterStudioMode.NONE -> Unit
        }
    }
}

@Composable
private fun StudioTabButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    testTag: String,
    enabled: Boolean = true,
    tintOverride: Color? = null,
    onClick: () -> Unit,
) {
    val contentTint = when {
        !enabled -> TextMuted.copy(alpha = 0.45f)
        active -> CyanBright
        tintOverride != null -> tintOverride
        else -> TextSecondary
    }
    Surface(
        color = when {
            !enabled -> SurfaceChip.copy(alpha = 0.3f)
            active -> CyanPrimary.copy(alpha = 0.25f)
            else -> SurfaceChip.copy(alpha = 0.65f)
        },
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(1.dp, if (active && enabled) CyanPrimary else BorderSubtle),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = label, tint = contentTint, modifier = Modifier.size(13.dp))
            Text(
                text = label,
                fontSize = 9.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                color = contentTint,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun CreateCharacterPane(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    onImportFile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var charName by remember { mutableStateOf("Hero_${uiState.characterAssets.size + 1}") }
    var scaleVal by remember { mutableFloatStateOf(1.0f) }
    var posX by remember { mutableFloatStateOf(0f) }
    var posY by remember { mutableFloatStateOf(0.25f) }
    var posZ by remember { mutableFloatStateOf(2f) }
    var rotY by remember { mutableFloatStateOf(0f) }
    var selectedSkelId by remember(uiState.skeletonAssets) { mutableStateOf(uiState.skeletonAssets.firstOrNull()?.id ?: "Skel_Humanoid12") }
    var selectedAbpId by remember(uiState.animBlueprints) { mutableStateOf(uiState.animBlueprints.firstOrNull()?.id ?: "ABP_Humanoid_Default") }
    var selectedMatId by remember(uiState.materials) { mutableIntStateOf(uiState.materials.firstOrNull()?.id ?: 1) }

    var selectedBodyType by remember { mutableStateOf(CharacterBodyType.MALE) }
    val hasImportedHuman = remember(uiState.characterAssets) { uiState.characterAssets.any { it.isImportedAsset } }

    Row(modifier = modifier.fillMaxWidth()) {
        if (!uiState.characterPreviewMode) {
        // Left Form Panel
        Column(
            modifier = Modifier
                .width(290.dp)
                .fillMaxHeight()
                .background(SurfacePanel.copy(alpha = 0.96f))
                .border(0.5.dp, BorderHairline)
                .verticalScroll(rememberScrollState())
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Text("CREATE NEW CHARACTER", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = CyanBright)
            if (!hasImportedHuman) {
                Text(
                    "No realistic human GLB/GLTF imported yet. Import a rigged humanoid model below — primitive shapes are not used as final human appearances.",
                    fontSize = 8.sp,
                    color = AmberTertiary,
                )
            } else {
                Text(
                    "Supports GLB & GLTF skeletal models with embedded textures, multi-material slots, and morph targets.",
                    fontSize = 8.sp,
                    color = TextMuted,
                )
            }
            StudioTextField("Character Name", charName, "creator_char_name_input") { charName = it }

            Text("Body Type", fontSize = 8.5.sp, fontWeight = FontWeight.SemiBold, color = TextSecondary)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(CharacterBodyType.MALE, CharacterBodyType.FEMALE, CharacterBodyType.CUSTOM).forEach { bt ->
                    StudioChip(bt.label, selectedBodyType == bt) { selectedBodyType = bt }
                }
            }

            StudioMiniActionButton("Import Real Human GLB / GLTF", AmberTertiary, "creator_import_model_button") {
                onImportFile()
            }

            StudioSlider("Uniform Scale", scaleVal, 0.3f..3.0f) { scaleVal = it }
            StudioSlider("Location X", posX, -20f..20f) { posX = it }
            StudioSlider("Location Y", posY, 0f..10f) { posY = it }
            StudioSlider("Location Z", posZ, -20f..20f) { posZ = it }
            StudioSlider("Rotation Yaw", rotY, -180f..180f) { rotY = it }

            Text("Assign Skeleton", fontSize = 8.5.sp, fontWeight = FontWeight.SemiBold, color = TextSecondary)
            uiState.skeletonAssets.forEach { skel ->
                val sel = skel.id == selectedSkelId
                StudioListRow(
                    title = "${skel.name} (${skel.bones.size} bones)",
                    selected = sel,
                    badge = skel.sourceFormat,
                ) { selectedSkelId = skel.id }
            }

            Text("Assign Animation Blueprint", fontSize = 8.5.sp, fontWeight = FontWeight.SemiBold, color = TextSecondary)
            uiState.animBlueprints.forEach { bp ->
                StudioListRow(
                    title = bp.name,
                    selected = bp.id == selectedAbpId,
                    badge = "${bp.states.size} states",
                ) { selectedAbpId = bp.id }
            }

            if (uiState.materials.isNotEmpty()) {
                Text("Assign Material", fontSize = 8.5.sp, fontWeight = FontWeight.SemiBold, color = TextSecondary)
                uiState.materials.take(6).forEach { mat ->
                    StudioListRow(
                        title = mat.name,
                        selected = mat.id == selectedMatId,
                        badge = "PBR",
                    ) { selectedMatId = mat.id }
                }
            }

            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                StudioMiniActionButton(
                    label = "Save Asset",
                    accent = CyanBright,
                    testTag = "creator_save_asset_button",
                    modifier = Modifier.weight(1f),
                ) {
                    viewModel.createCharacterFromCreator(
                        name = charName,
                        scale = Vec3Data(scaleVal, scaleVal, scaleVal),
                        location = Vec3Data(posX, posY, posZ),
                        rotationDeg = Vec3Data(0f, rotY, 0f),
                        skeletonRef = selectedSkelId,
                        animBlueprintRef = selectedAbpId,
                        materialId = selectedMatId,
                        addToScene = false,
                        saveAsset = true,
                    )
                }
                StudioMiniActionButton(
                    label = "Add to Scene",
                    accent = StatusLive,
                    testTag = "creator_add_to_scene_button",
                    modifier = Modifier.weight(1f),
                ) {
                    viewModel.createCharacterFromCreator(
                        name = charName,
                        scale = Vec3Data(scaleVal, scaleVal, scaleVal),
                        location = Vec3Data(posX, posY, posZ),
                        rotationDeg = Vec3Data(0f, rotY, 0f),
                        skeletonRef = selectedSkelId,
                        animBlueprintRef = selectedAbpId,
                        materialId = selectedMatId,
                        addToScene = true,
                        saveAsset = true,
                    )
                    viewModel.openCharacterStudio(CharacterStudioMode.CHARACTER_EDITOR)
                }
            }
        }
        }

        // Transparent Live 3D Preview Viewport Area
        LivePreviewViewportFrame(
            uiState = uiState,
            viewModel = viewModel,
            title = "Live 3D GLES 3.0 Preview · Drag to Orbit · Pinch to Zoom",
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
    }
}

@Composable
private fun CharacterEditorPane(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    onImportFile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeEntity: SceneEntityUi? = uiState.selectedEntity?.takeIf { it.characterEnabled || it.type == EntityType.SKINNED_MESH }
        ?: uiState.entities.firstOrNull { it.characterEnabled || it.type == EntityType.SKINNED_MESH }
    var leftTab by remember { mutableIntStateOf(0) } // 0=Chars, 1=Skeletons, 2=Anims, 3=Mats

    Column(modifier = modifier.fillMaxWidth()) {
        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (!uiState.characterPreviewMode) {
            // LEFT PANEL: Assets Browser
            Column(
                modifier = Modifier
                    .width(200.dp)
                    .fillMaxHeight()
                    .background(SurfacePanel.copy(alpha = 0.95f))
                    .border(0.5.dp, BorderHairline),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceHeader)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    listOf("Chars", "Skel", "Anim", "Mats").forEachIndexed { idx, lbl ->
                        StudioChip(lbl, leftTab == idx) { leftTab = idx }
                    }
                }
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    when (leftTab) {
                        0 -> {
                            uiState.entities.filter { it.characterEnabled || it.type == EntityType.SKINNED_MESH }.forEach { ent ->
                                StudioListRow(ent.name, ent.id == activeEntity?.id, "Scene") {
                                    viewModel.selectEntity(ent.id)
                                }
                            }
                            uiState.characterAssets.forEach { asset ->
                                StudioListRow(asset.name, false, "Asset") {
                                    viewModel.createCharacterFromCreator(
                                        asset.name, asset.scale, asset.location, asset.rotationDeg,
                                        asset.skeletonRef, asset.animBlueprintRef, 1, addToScene = true, saveAsset = false,
                                    )
                                }
                            }
                            if (uiState.entities.none { it.characterEnabled || it.type == EntityType.SKINNED_MESH }) {
                                Text("No character in scene yet.", fontSize = 8.5.sp, color = TextMuted)
                                StudioMiniActionButton("+ Spawn Character", CyanBright, "editor_spawn_char") {
                                    viewModel.createPlayableCharacter()
                                }
                            }
                        }
                        1 -> {
                            uiState.skeletonAssets.forEach { skel ->
                                StudioListRow(skel.name, activeEntity?.characterSkeletonRef == skel.id, "${skel.bones.size}b") {
                                    if (activeEntity != null) viewModel.assignSkeletonToEntity(activeEntity.id, skel.id)
                                }
                            }
                            StudioMiniActionButton("+ New Skeleton", CyanBright, "editor_new_skel") {
                                viewModel.createNewSkeletonAsset("Skel_Custom_${uiState.skeletonAssets.size + 1}")
                            }
                        }
                        2 -> {
                            if (uiState.animClips.isEmpty()) {
                                Text("No animation clips loaded.", fontSize = 8.5.sp, color = AmberTertiary)
                            }
                            uiState.animClips.forEach { clip ->
                                StudioListRow(clip.name, activeEntity?.animClipId == clip.id, String.format(Locale.US, "%.1fs", clip.durationSec)) {
                                    if (activeEntity != null) {
                                        viewModel.updateEntityAnimation(
                                            activeEntity.copy(animEnabled = true, animClipId = clip.id, animUseStateMachine = false, animPlaying = true),
                                            recordUndo = false,
                                        )
                                    }
                                }
                            }
                        }
                        else -> {
                            uiState.materials.forEach { mat ->
                                StudioListRow(mat.name, activeEntity?.materialId == mat.id, "PBR") {
                                    if (activeEntity != null) viewModel.assignEntityMaterial(activeEntity.id, mat.id)
                                }
                            }
                        }
                    }
                }
            }
            }

            // CENTER: Live 3D OpenGL ES 3.0 Viewport Window
            LivePreviewViewportFrame(
                uiState = uiState,
                viewModel = viewModel,
                title = activeEntity?.let { "${it.name} · ${it.characterSkeletonRef} · LOD${it.characterLodLevel} · Live GPU Skinning" }
                    ?: "No Character Selected",
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )

            if (!uiState.characterPreviewMode) {
            // RIGHT PANEL: Character, Customization & Physics Properties
            Column(
                modifier = Modifier
                    .width(250.dp)
                    .fillMaxHeight()
                    .background(SurfacePanel.copy(alpha = 0.95f))
                    .border(0.5.dp, BorderHairline)
                    .verticalScroll(rememberScrollState())
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (activeEntity == null) {
                    Text("Select or create a character to customize.", fontSize = 9.sp, color = TextSecondary)
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                        StudioMiniActionButton("Save", CyanBright, "char_editor_save", Modifier.weight(1f)) {
                            viewModel.saveSelectedCharacterAsset()
                        }
                        StudioMiniActionButton("Reset Pose", AmberTertiary, "char_editor_reset_pose", Modifier.weight(1f)) {
                            viewModel.resetSkeletonPose(activeEntity.id)
                        }
                    }
                    StudioMiniActionButton("Import Mesh (GLB/GLTF)", AmberTertiary, "char_editor_import_mesh") {
                        onImportFile()
                    }
                    // Honest imported model status & skeleton compatibility check
                    val activeSkel = uiState.skeletonAssets.firstOrNull { it.id == activeEntity.characterSkeletonRef }
                    val compatReport = remember(activeSkel) {
                        if (activeSkel != null && activeSkel.bones.isNotEmpty()) {
                            SkeletonRetargetValidator.analyze(activeSkel, SkeletonAssetDef.defaultHumanoid12())
                        } else null
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (activeEntity.isImportedAsset) StatusLive.copy(alpha = 0.14f) else AmberTertiary.copy(alpha = 0.14f),
                                RoundedCornerShape(4.dp),
                            )
                            .border(
                                1.dp,
                                if (activeEntity.isImportedAsset) StatusLive.copy(alpha = 0.45f) else AmberTertiary.copy(alpha = 0.45f),
                                RoundedCornerShape(4.dp),
                            )
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = if (activeEntity.isImportedAsset) {
                                "Imported GLB/GLTF · ${activeEntity.meshAssetRef.ifBlank { "Custom Mesh" }}"
                            } else {
                                "Placeholder Rig · Import a real humanoid .glb/.gltf"
                            },
                            fontSize = 7.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (activeEntity.isImportedAsset) StatusLive else AmberTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (compatReport != null) {
                            Text(
                                text = "Rig: ${activeSkel?.bones?.size ?: 0} bones · Humanoid12 match ${compatReport.compatibilityPercent}%",
                                fontSize = 7.sp,
                                color = TextSecondary,
                            )
                        }
                    }

                    Text("BODY TYPE & MODULAR SLOTS", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = CyanBright)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        listOf(CharacterBodyType.MALE, CharacterBodyType.FEMALE, CharacterBodyType.CUSTOM).forEach { bt ->
                            val isSel = activeEntity.characterBodyType.equals(bt.name, ignoreCase = true)
                            StudioChip(bt.label, isSel) {
                                viewModel.updateCharacterCustomization(activeEntity.id, bodyType = bt.name)
                            }
                        }
                    }
                    ModularPartSelectorRow(
                        label = "Head",
                        currentRef = activeEntity.characterHeadRef,
                        options = uiState.characterAssets.filter { it.partCategory == CharacterPartCategory.HEAD },
                    ) { viewModel.updateCharacterCustomization(activeEntity.id, headRef = it) }
                    ModularPartSelectorRow(
                        label = "Hair",
                        currentRef = activeEntity.characterHairRef,
                        options = uiState.characterAssets.filter { it.partCategory == CharacterPartCategory.HAIR },
                    ) { viewModel.updateCharacterCustomization(activeEntity.id, hairRef = it) }
                    ModularPartSelectorRow(
                        label = "Clothing",
                        currentRef = activeEntity.characterClothingRef,
                        options = uiState.characterAssets.filter { it.partCategory == CharacterPartCategory.CLOTHING },
                    ) { viewModel.updateCharacterCustomization(activeEntity.id, clothingRef = it) }
                    ModularPartSelectorRow(
                        label = "Body",
                        currentRef = activeEntity.characterBodyRef,
                        options = uiState.characterAssets.filter { it.partCategory == CharacterPartCategory.BODY },
                    ) { viewModel.updateCharacterCustomization(activeEntity.id, bodyRef = it) }

                    Text("FACE & MORPH TARGETS", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = CyanBright)
                    if (activeEntity.characterMorphTargetNames.isNotEmpty()) {
                        activeEntity.characterMorphTargetNames.forEach { morphName ->
                            val w = activeEntity.characterMorphTargetWeights[morphName] ?: 0f
                            StudioSlider(morphName.take(10), w, 0f..1f) {
                                viewModel.updateCharacterMorphWeight(activeEntity.id, morphName, it)
                            }
                        }
                    } else {
                        Text(
                            "No morph targets embedded in this asset. Import a GLB/GLTF with blend shapes to enable face customization.",
                            fontSize = 7.5.sp,
                            color = TextMuted,
                        )
                    }

                    Text("MATERIAL SLOTS & PBR", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = CyanBright)
                    if (uiState.materials.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            uiState.materials.forEach { slotMat ->
                                StudioChip(slotMat.name, activeEntity.materialId == slotMat.id) {
                                    viewModel.assignEntityMaterial(activeEntity.id, slotMat.id)
                                }
                            }
                        }
                    }
                    val mat = uiState.materials.firstOrNull { it.id == activeEntity.materialId }
                    if (mat != null) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            CharPbrBadge("ALB", mat.albedoTextureId > 0, Modifier.weight(1f))
                            CharPbrBadge("NRM", mat.normalTextureId > 0, Modifier.weight(1f))
                            CharPbrBadge("MR", mat.metallicRoughnessTextureId > 0, Modifier.weight(1f))
                            CharPbrBadge("AO", mat.occlusionTextureId > 0, Modifier.weight(1f))
                            CharPbrBadge("EMI", mat.emissiveTextureId > 0, Modifier.weight(1f))
                        }
                        StudioSlider("Base R", mat.baseColor.x, 0f..1f) { viewModel.updateMaterial(mat.copy(baseColor = mat.baseColor.copy(x = it))) }
                        StudioSlider("Base G", mat.baseColor.y, 0f..1f) { viewModel.updateMaterial(mat.copy(baseColor = mat.baseColor.copy(y = it))) }
                        StudioSlider("Base B", mat.baseColor.z, 0f..1f) { viewModel.updateMaterial(mat.copy(baseColor = mat.baseColor.copy(z = it))) }
                        StudioSlider("Metallic", mat.metallic, 0f..1f) { viewModel.updateMaterial(mat.copy(metallic = it)) }
                        StudioSlider("Roughness", mat.roughness, 0.05f..1f) { viewModel.updateMaterial(mat.copy(roughness = it)) }
                        StudioSlider("Normal Str", mat.normalStrength, 0f..2.5f) { viewModel.updateMaterial(mat.copy(normalStrength = it)) }
                        StudioSlider("Opacity", mat.alpha, 0.05f..1f) { viewModel.updateMaterial(mat.copy(alpha = it)) }
                        StudioSlider("Alpha Cut", mat.alphaCutoff, 0f..1f) { viewModel.updateMaterial(mat.copy(alphaCutoff = it)) }
                        StudioSlider("Tex Scale", mat.uvTiling, 0.25f..8.0f) { viewModel.updateMaterial(mat.copy(uvTiling = it)) }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Double-Sided", fontSize = 8.sp, color = TextSecondary)
                            Switch(
                                checked = mat.doubleSided,
                                onCheckedChange = { viewModel.updateMaterial(mat.copy(doubleSided = it)) },
                            )
                        }
                    }
                    StudioSlider("Scale", activeEntity.scale.x, 0.3f..3.0f) { s ->
                        viewModel.updateEntityTransform(activeEntity, activeEntity.position, activeEntity.rotation, Vec3Data(s, s, s), recordUndo = false)
                    }
                    if (activeEntity.characterAvailableParts.isNotEmpty()) {
                        Text("MESH PARTS", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = CyanBright)
                        activeEntity.characterAvailableParts.forEach { part ->
                            val visible = part !in activeEntity.characterHiddenParts
                            StudioListRow(part, visible, if (visible) "ON" else "OFF") {
                                viewModel.toggleCharacterMeshPart(activeEntity.id, part)
                            }
                        }
                    }
                    Text("ANIMATION & LOD PERFORMANCE", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = CyanBright)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Root Motion", fontSize = 8.sp, color = TextSecondary)
                        Switch(
                            checked = activeEntity.characterRootMotion,
                            onCheckedChange = { viewModel.toggleCharacterRootMotion(activeEntity.id) },
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        (0..3).forEach { lod ->
                            StudioChip("LOD$lod", activeEntity.characterLodLevel == lod) {
                                viewModel.updateCharacterLodLevel(activeEntity.id, lod)
                            }
                        }
                    }
                    Text("MOVEMENT & PHYSICS", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = CyanBright)
                    StudioSlider("Walk Speed", activeEntity.characterMoveSpeed, 1f..15f) {
                        viewModel.updateCharacterComponent(activeEntity.copy(characterMoveSpeed = it), recordUndo = false)
                    }
                    StudioSlider("Run Mult", activeEntity.characterRunMult, 1f..3f) {
                        viewModel.updateCharacterComponent(activeEntity.copy(characterRunMult = it), recordUndo = false)
                    }
                    StudioSlider("Jump Vel", activeEntity.characterJumpVel, 2f..14f) {
                        viewModel.updateCharacterComponent(activeEntity.copy(characterJumpVel = it), recordUndo = false)
                    }
                    StudioSlider("Gravity", activeEntity.characterGravityScale, 0.2f..3.5f) {
                        viewModel.updateCharacterComponent(activeEntity.copy(characterGravityScale = it), recordUndo = false)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                        StudioMiniActionButton("Export", CyanBright, "char_editor_export", Modifier.weight(1f)) {
                            viewModel.exportSelectedCharacterAsset()
                        }
                        StudioMiniActionButton("Reset All", AmberTertiary, "char_editor_reset_all", Modifier.weight(1f)) {
                            viewModel.resetCharacterToDefaults(activeEntity.id)
                        }
                    }
                }
            }
            }
        }

        // BOTTOM: Animation Playback & Timeline Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .background(SurfaceHeader)
                .border(0.5.dp, BorderHairline)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (activeEntity == null) {
                Text("Select a character to preview skeletal animations.", fontSize = 9.sp, color = TextMuted)
            } else {
                val clip = uiState.animClips.firstOrNull { it.id == activeEntity.animClipId }
                val dur = (clip?.durationSec ?: 1f).coerceAtLeast(0.1f)
                StudioIconBtn(Icons.Outlined.PlayArrow, "Play", StatusLive) {
                    viewModel.updateEntityAnimation(activeEntity.copy(animEnabled = true, animPlaying = true), recordUndo = false)
                }
                StudioIconBtn(Icons.Outlined.Pause, "Pause", AmberTertiary) {
                    viewModel.updateEntityAnimation(activeEntity.copy(animPlaying = false), recordUndo = false)
                }
                StudioIconBtn(Icons.Outlined.Stop, "Stop", StatusDanger) {
                    viewModel.updateEntityAnimation(activeEntity.copy(animPlaying = false, animTimeSec = 0f), recordUndo = false)
                    viewModel.seekAnimationPlayhead(activeEntity.id, 0f)
                }
                StudioIconBtn(Icons.Outlined.Repeat, "Loop", if (activeEntity.animLoop) CyanBright else TextMuted) {
                    viewModel.updateEntityAnimation(activeEntity.copy(animLoop = !activeEntity.animLoop), recordUndo = false)
                }
                Slider(
                    value = activeEntity.animTimeSec.coerceIn(0f, dur),
                    onValueChange = { viewModel.seekAnimationPlayhead(activeEntity.id, it) },
                    valueRange = 0f..dur,
                    colors = SliderDefaults.colors(thumbColor = CyanBright, activeTrackColor = CyanPrimary),
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${clip?.name ?: "No Clip"} · ${String.format(Locale.US, "%.2f / %.2fs", activeEntity.animTimeSec, dur)}",
                    fontSize = 8.5.sp,
                    color = TextPrimary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun LivePreviewViewportFrame(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    title: String,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        // Transparent center lets real OpenGL ES 3.0 AstaGLTextureView shine right through!
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 6.dp)
                .background(SurfacePanel.copy(alpha = 0.82f), RoundedCornerShape(6.dp))
                .border(1.dp, BorderSubtle, RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, fontSize = 8.5.sp, color = TextPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1)
            StudioIconBtn(Icons.Outlined.Grid4x4, "Toggle Grid", if (uiState.showGrid) CyanBright else TextMuted) {
                viewModel.toggleGrid()
            }
            StudioIconBtn(Icons.Outlined.AccessibilityNew, "Toggle Bones", if (uiState.skeletonDebugVisible) AmberTertiary else TextMuted) {
                viewModel.toggleSkeletonDebug()
            }
            StudioIconBtn(Icons.Outlined.WbSunny, "Toggle Lighting", if (uiState.lightingEnabled) StatusLive else TextMuted) {
                viewModel.toggleLightingEnabled()
            }
            StudioIconBtn(Icons.Outlined.Refresh, "Focus Selected", CyanBright) {
                viewModel.focusSelected()
            }
        }
    }
}

@Composable
internal fun StudioChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .background(if (selected) CyanPrimary.copy(alpha = 0.25f) else SurfaceChip, RoundedCornerShape(3.dp))
            .border(1.dp, if (selected) CyanPrimary else BorderSubtle, RoundedCornerShape(3.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 4.dp),
    ) {
        Text(label, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = if (selected) CyanBright else TextSecondary)
    }
}

@Composable
internal fun StudioListRow(
    title: String,
    selected: Boolean,
    badge: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (selected) CyanPrimary.copy(alpha = 0.22f) else SurfaceChip.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
            .border(1.dp, if (selected) CyanPrimary else BorderSubtle, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, fontSize = 8.5.sp, color = if (selected) CyanBright else TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(badge, fontSize = 7.5.sp, color = if (selected) AmberTertiary else TextMuted)
    }
}

@Composable
internal fun StudioMiniActionButton(
    label: String,
    accent: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        color = accent.copy(alpha = 0.18f),
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.7f)),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Text(label, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = accent, maxLines = 1)
        }
    }
}

@Composable
internal fun StudioSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, fontSize = 8.sp, color = TextSecondary, modifier = Modifier.width(66.dp), maxLines = 1)
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = CyanBright, activeTrackColor = CyanPrimary),
            modifier = Modifier.weight(1f).height(24.dp),
        )
        Text(String.format(Locale.US, "%.2f", value), fontSize = 7.5.sp, color = TextPrimary, modifier = Modifier.width(30.dp))
    }
}

@Composable
internal fun StudioTextField(
    label: String,
    value: String,
    testTag: String,
    onValueChange: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, fontSize = 8.sp, color = TextSecondary)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = TextPrimary, fontSize = 9.5.sp),
            cursorBrush = SolidColor(CyanBright),
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceInput, RoundedCornerShape(4.dp))
                .border(1.dp, BorderSubtle, RoundedCornerShape(4.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .testTag(testTag),
        )
    }
}

@Composable
internal fun StudioIconBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(28.dp)
            .background(SurfaceChip, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick),
    ) {
        Icon(icon, contentDescription = desc, tint = tint, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun ModularPartSelectorRow(
    label: String,
    currentRef: String,
    options: List<com.example.engine.CharacterAssetDef>,
    onSelect: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, fontSize = 8.sp, color = TextSecondary)
            Text(
                text = currentRef.ifBlank { if (options.isEmpty()) "None imported" else "Default" },
                fontSize = 7.5.sp,
                color = if (currentRef.isNotBlank()) CyanBright else TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (options.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                StudioChip("Default", currentRef.isBlank()) { onSelect("") }
                options.forEach { opt ->
                    StudioChip(opt.name, currentRef == opt.id) { onSelect(opt.id) }
                }
            }
        }
    }
}

@Composable
private fun CharPbrBadge(label: String, bound: Boolean, modifier: Modifier = Modifier) {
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
