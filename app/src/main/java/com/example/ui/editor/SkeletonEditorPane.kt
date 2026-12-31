package com.example.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.BoneTransformOverrideUi
import com.example.engine.EditorUiState
import com.example.engine.EntityType
import com.example.engine.SkeletonAssetDef
import com.example.engine.Vec3Data
import com.example.ui.EditorViewModel
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyanBright
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.StatusLive
import com.example.ui.theme.SurfaceChip
import com.example.ui.theme.SurfacePanel
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Interactive Skeleton Editor with live 3D bone highlighting and non-destructive bone pose overrides.
 */
@Composable
fun SkeletonEditorPane(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    modifier: Modifier = Modifier,
) {
    val activeEntity = uiState.selectedEntity?.takeIf { it.characterEnabled || it.type == EntityType.SKINNED_MESH }
        ?: uiState.entities.firstOrNull { it.characterEnabled || it.type == EntityType.SKINNED_MESH }
    val activeSkel: SkeletonAssetDef = uiState.skeletonAssets.firstOrNull {
        it.id == (activeEntity?.characterSkeletonRef ?: uiState.selectedSkeletonAssetId)
    } ?: SkeletonAssetDef.defaultHumanoid12()

    val selectedIdx = uiState.selectedBoneIndex.takeIf { it in activeSkel.bones.indices } ?: 0
    val selectedBone = activeSkel.bones.getOrNull(selectedIdx)
    val entityOverrides = activeEntity?.let { uiState.boneOverridesByEntity[it.id] }.orEmpty()
    val currentOv = entityOverrides[selectedIdx] ?: BoneTransformOverrideUi(selectedIdx)

    // Compute bone hierarchy depth for clean tree indentation
    val depthByIdx = mutableMapOf<Int, Int>()
    activeSkel.bones.forEach { b ->
        var d = 0
        var p = b.parentIndex
        var guard = 0
        while (p >= 0 && guard < 32) {
            d++
            p = activeSkel.bones.getOrNull(p)?.parentIndex ?: -1
            guard++
        }
        depthByIdx[b.index] = d
    }

    Row(modifier = modifier.fillMaxWidth()) {
        // LEFT: Skeleton Hierarchy Tree Panel
        Column(
            modifier = Modifier
                .width(240.dp)
                .fillMaxHeight()
                .background(SurfacePanel.copy(alpha = 0.96f))
                .border(0.5.dp, BorderHairline)
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text("SKELETON TREE · ${activeSkel.name}", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = CyanBright)
            Text(
                text = "${activeSkel.bones.size} Bones · IBM: ${if (activeSkel.hasInverseBindMatrices) "Valid" else "Missing"} · Source: ${activeSkel.sourceFormat}",
                fontSize = 7.5.sp,
                color = if (activeSkel.hasInverseBindMatrices) StatusLive else AmberTertiary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                StudioMiniActionButton(
                    label = if (uiState.skeletonDebugVisible) "Hide Bones" else "Show Bones",
                    accent = AmberTertiary,
                    testTag = "skel_editor_toggle_bones",
                    modifier = Modifier.weight(1f),
                ) { viewModel.toggleSkeletonDebug() }
                if (activeEntity != null) {
                    StudioMiniActionButton(
                        label = "Reset Pose",
                        accent = CyanBright,
                        testTag = "skel_editor_reset_pose",
                        modifier = Modifier.weight(1f),
                    ) { viewModel.resetSkeletonPose(activeEntity.id) }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .testTag("skeleton_tree_list"),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                activeSkel.bones.forEach { bone ->
                    val depth = depthByIdx[bone.index] ?: 0
                    val isSelected = bone.index == selectedIdx
                    val hasOverride = entityOverrides.containsKey(bone.index)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (depth * 10).dp)
                            .background(
                                if (isSelected) CyanPrimary.copy(alpha = 0.25f) else SurfaceChip.copy(alpha = 0.55f),
                                RoundedCornerShape(4.dp),
                            )
                            .border(1.dp, if (isSelected) CyanPrimary else BorderSubtle, RoundedCornerShape(4.dp))
                            .clickable {
                                if (activeEntity != null) viewModel.selectSkeletonBone(activeEntity.id, bone.index)
                            }
                            .padding(horizontal = 6.dp, vertical = 5.dp)
                            .testTag("skel_bone_row_${bone.index}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = (if (depth > 0) "└ " else "") + bone.name,
                            fontSize = 8.5.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) CyanBright else TextPrimary,
                        )
                        Text(
                            text = if (hasOverride) "MOD" else "#${bone.index}",
                            fontSize = 7.5.sp,
                            color = if (hasOverride) AmberTertiary else TextMuted,
                        )
                    }
                }
            }
        }

        // CENTER: Live 3D GLES 3.0 Viewport showing highlighted bone!
        LivePreviewViewportFrame(
            uiState = uiState,
            viewModel = viewModel,
            title = "Live Bone Preview · Selected: ${selectedBone?.name ?: "None"}",
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )

        // RIGHT: Non-Destructive Bone Transform Override Inspector
        Column(
            modifier = Modifier
                .width(245.dp)
                .fillMaxHeight()
                .background(SurfacePanel.copy(alpha = 0.96f))
                .border(0.5.dp, BorderHairline)
                .verticalScroll(rememberScrollState())
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text("BONE INSPECTOR", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = CyanBright)
            if (activeEntity == null || selectedBone == null) {
                Text("Spawn or select a character to edit live bone transforms.", fontSize = 8.5.sp, color = TextMuted)
            } else {
                val parentName = activeSkel.bones.getOrNull(selectedBone.parentIndex)?.name ?: "Root (None)"
                Text("Bone: ${selectedBone.name} (#${selectedBone.index})", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                Text("Parent: $parentName", fontSize = 8.sp, color = TextSecondary)
                Text(
                    "Non-destructive runtime pose override (source model file is never modified).",
                    fontSize = 7.5.sp,
                    color = AmberTertiary,
                )

                Text("POSITION OFFSET (m)", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = CyanBright)
                StudioSlider("Pos X", currentOv.posOffset.x, -0.5f..0.5f) {
                    viewModel.setBoneTransformOverride(activeEntity.id, selectedIdx, currentOv.posOffset.copy(x = it), currentOv.rotOffsetDeg, currentOv.scaleMul)
                }
                StudioSlider("Pos Y", currentOv.posOffset.y, -0.5f..0.5f) {
                    viewModel.setBoneTransformOverride(activeEntity.id, selectedIdx, currentOv.posOffset.copy(y = it), currentOv.rotOffsetDeg, currentOv.scaleMul)
                }
                StudioSlider("Pos Z", currentOv.posOffset.z, -0.5f..0.5f) {
                    viewModel.setBoneTransformOverride(activeEntity.id, selectedIdx, currentOv.posOffset.copy(z = it), currentOv.rotOffsetDeg, currentOv.scaleMul)
                }

                Text("ROTATION OFFSET (deg)", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = CyanBright)
                StudioSlider("Rot X", currentOv.rotOffsetDeg.x, -120f..120f) {
                    viewModel.setBoneTransformOverride(activeEntity.id, selectedIdx, currentOv.posOffset, currentOv.rotOffsetDeg.copy(x = it), currentOv.scaleMul)
                }
                StudioSlider("Rot Y", currentOv.rotOffsetDeg.y, -120f..120f) {
                    viewModel.setBoneTransformOverride(activeEntity.id, selectedIdx, currentOv.posOffset, currentOv.rotOffsetDeg.copy(y = it), currentOv.scaleMul)
                }
                StudioSlider("Rot Z", currentOv.rotOffsetDeg.z, -120f..120f) {
                    viewModel.setBoneTransformOverride(activeEntity.id, selectedIdx, currentOv.posOffset, currentOv.rotOffsetDeg.copy(z = it), currentOv.scaleMul)
                }

                Text("SCALE MULTIPLIER", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = CyanBright)
                StudioSlider("Scale", currentOv.scaleMul.x, 0.3f..2.5f) { s ->
                    viewModel.setBoneTransformOverride(activeEntity.id, selectedIdx, currentOv.posOffset, currentOv.rotOffsetDeg, Vec3Data(s, s, s))
                }

                StudioMiniActionButton("Reset Bone Transform", AmberTertiary, "skel_reset_single_bone") {
                    viewModel.resetBoneOverride(activeEntity.id, selectedIdx)
                }
            }
        }
    }
}
