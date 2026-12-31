package com.example.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.AnimBlueprintDef
import com.example.engine.AnimCondOp
import com.example.engine.AnimCondParam
import com.example.engine.EditorUiState
import com.example.engine.EntityType
import com.example.engine.SkeletonAssetDef
import com.example.ui.EditorViewModel
import com.example.ui.theme.AmberTertiary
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
import kotlin.math.roundToInt

/**
 * Node-based Animation Blueprint / State Machine editor connected directly
 * to the C++ runtime AnimationController (Speed, IsGrounded, IsJumping, IsCrouching).
 */
@Composable
fun AnimBlueprintPane(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    modifier: Modifier = Modifier,
) {
    val activeBp: AnimBlueprintDef = uiState.animBlueprints.firstOrNull { it.id == uiState.selectedAnimBlueprintId }
        ?: uiState.animBlueprints.firstOrNull()
        ?: AnimBlueprintDef.defaultHumanoid()
    val activeEntity = uiState.selectedEntity?.takeIf { it.characterEnabled || it.type == EntityType.SKINNED_MESH }
        ?: uiState.entities.firstOrNull { it.characterEnabled || it.type == EntityType.SKINNED_MESH }

    var selectedStateId by remember(activeBp.id) { mutableStateOf(activeBp.defaultStateId) }
    var connectFromId by remember(activeBp.id) { mutableStateOf(activeBp.states.firstOrNull()?.id.orEmpty()) }
    var newStateName by remember { mutableStateOf("Dodge") }
    var newCondParam by remember { mutableStateOf(AnimCondParam.SPEED) }
    var newCondThreshold by remember { mutableFloatStateOf(2.5f) }

    Row(modifier = modifier.fillMaxWidth().background(SurfacePanel.copy(alpha = 0.96f))) {
        // LEFT: Blueprint list & States CRUD
        Column(
            modifier = Modifier
                .width(210.dp)
                .fillMaxHeight()
                .border(0.5.dp, BorderHairline)
                .verticalScroll(rememberScrollState())
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text("ANIM BLUEPRINTS", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = CyanBright)
            uiState.animBlueprints.forEach { bp ->
                StudioListRow(bp.name, bp.id == activeBp.id, "${bp.states.size}s") {
                    viewModel.selectAnimBlueprint(bp.id)
                }
            }
            StudioMiniActionButton("+ New Blueprint", CyanBright, "abp_new_button") {
                viewModel.createAnimBlueprint("ABP_Custom_${uiState.animBlueprints.size + 1}")
            }
            if (activeEntity != null) {
                StudioMiniActionButton("Assign to ${activeEntity.name}", StatusLive, "abp_assign_button") {
                    viewModel.assignAnimBlueprintToEntity(activeEntity.id, activeBp.id)
                }
            }

            Text("ADD / EDIT STATE", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = CyanBright)
            StudioTextField("State Name", newStateName, "abp_new_state_input") { newStateName = it }
            StudioMiniActionButton("+ Create State", CyanBright, "abp_create_state_button") {
                viewModel.addAnimState(activeBp.id, newStateName)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                StudioMiniActionButton("Set Default", AmberTertiary, "abp_set_default_button", Modifier.weight(1f)) {
                    viewModel.setDefaultAnimState(activeBp.id, selectedStateId)
                }
                StudioMiniActionButton("Delete", StatusDanger, "abp_delete_state_button", Modifier.weight(1f)) {
                    viewModel.deleteAnimState(activeBp.id, selectedStateId)
                }
            }
        }

        // CENTER: Visual State Machine Node Graph
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(Color(0xFF141820))
                .border(0.5.dp, BorderHairline)
                .testTag("abp_node_graph"),
        ) {
            val wPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val hPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

            // Draw transition links
            Canvas(modifier = Modifier.fillMaxSize()) {
                activeBp.transitions.forEach { tr ->
                    val a = activeBp.states.firstOrNull { it.id == tr.fromStateId } ?: return@forEach
                    val b = activeBp.states.firstOrNull { it.id == tr.toStateId } ?: return@forEach
                    val p0 = Offset(a.posX * size.width + 58.dp.toPx(), a.posY * size.height + 22.dp.toPx())
                    val p1 = Offset(b.posX * size.width + 58.dp.toPx(), b.posY * size.height + 22.dp.toPx())
                    drawLine(
                        color = if (tr.param == AnimCondParam.IS_JUMPING) AmberTertiary else CyanPrimary,
                        start = p0,
                        end = p1,
                        strokeWidth = 2.dp.toPx(),
                    )
                    drawCircle(color = CyanBright, radius = 3.5.dp.toPx(), center = p1)
                }
            }

            // State Nodes
            activeBp.states.forEach { node ->
                val isSelected = node.id == selectedStateId
                val isDefault = node.id == activeBp.defaultStateId
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (node.posX * wPx).roundToInt(),
                                (node.posY * hPx).roundToInt(),
                            )
                        }
                        .width(116.dp)
                        .background(
                            if (isSelected) CyanPrimary.copy(alpha = 0.30f) else SurfacePanel.copy(alpha = 0.94f),
                            RoundedCornerShape(6.dp),
                        )
                        .border(
                            if (isSelected || isDefault) 1.5.dp else 1.dp,
                            if (isDefault) StatusLive else if (isSelected) CyanBright else BorderSubtle,
                            RoundedCornerShape(6.dp),
                        )
                        .clickable {
                            selectedStateId = node.id
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .testTag("abp_state_${node.name.lowercase()}"),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (isDefault) "★ ${node.name}" else node.name,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isDefault) StatusLive else TextPrimary,
                        )
                        Text(
                            text = node.clipName.ifBlank { "No clip (physical)" },
                            fontSize = 7.5.sp,
                            color = if (node.clipName.isBlank()) AmberTertiary else TextSecondary,
                        )
                    }
                }
            }
        }

        // RIGHT: Live Transition Rules & Runtime Thresholds
        Column(
            modifier = Modifier
                .width(245.dp)
                .fillMaxHeight()
                .border(0.5.dp, BorderHairline)
                .verticalScroll(rememberScrollState())
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text("RUNTIME PARAMETERS", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = CyanBright)
            StudioSlider("Walk >= ", activeBp.walkSpeedThreshold, 0.1f..4.0f) { v ->
                viewModel.updateAnimBlueprint(activeBp.copy(walkSpeedThreshold = v))
            }
            StudioSlider("Run >= ", activeBp.runSpeedThreshold, 1.5f..10.0f) { v ->
                viewModel.updateAnimBlueprint(activeBp.copy(runSpeedThreshold = v))
            }
            StudioSlider("Blend (s)", activeBp.transitionDurationSec, 0.05f..1.2f) { v ->
                viewModel.updateAnimBlueprint(activeBp.copy(transitionDurationSec = v))
            }
            Text("CONNECT STATES", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = CyanBright)
            Text("From: ${activeBp.states.firstOrNull { it.id == connectFromId }?.name ?: "-"} → To: ${activeBp.states.firstOrNull { it.id == selectedStateId }?.name ?: "-"}", fontSize = 8.sp, color = TextSecondary)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                AnimCondParam.entries.forEach { p ->
                    StudioChip(p.label, newCondParam == p) { newCondParam = p }
                }
            }
            StudioSlider("Threshold", newCondThreshold, 0f..10f) { newCondThreshold = it }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                StudioMiniActionButton("Mark From", AmberTertiary, "abp_mark_from", Modifier.weight(1f)) {
                    connectFromId = selectedStateId
                }
                StudioMiniActionButton("Connect", StatusLive, "abp_connect_states", Modifier.weight(1f)) {
                    viewModel.connectAnimStates(activeBp.id, connectFromId, selectedStateId, newCondParam, AnimCondOp.GTE, newCondThreshold)
                }
            }
            Text("TRANSITIONS (${activeBp.transitions.size})", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = CyanBright)
            activeBp.transitions.forEach { tr ->
                val fName = activeBp.states.firstOrNull { it.id == tr.fromStateId }?.name ?: "?"
                val tName = activeBp.states.firstOrNull { it.id == tr.toStateId }?.name ?: "?"
                Text(
                    text = "$fName → $tName (${tr.summary()})",
                    fontSize = 7.5.sp,
                    color = TextPrimary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceChip.copy(alpha = 0.55f), RoundedCornerShape(3.dp))
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                )
            }
            StudioMiniActionButton("Save State Machine (.aabp)", CyanBright, "abp_save_button") {
                viewModel.updateAnimBlueprint(activeBp, saveDisk = true)
            }
        }
    }
}

/**
 * Honest Skeleton Retargeting validator and configuration creator.
 * Never claims two skeletons are compatible when bones are missing or mismatched.
 */
@Composable
fun RetargetAnimationPane(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    modifier: Modifier = Modifier,
) {
    val skels = uiState.skeletonAssets.ifEmpty { listOf(SkeletonAssetDef.defaultHumanoid12()) }
    var srcId by remember(skels) { mutableStateOf(skels.first().id) }
    var dstId by remember(skels) { mutableStateOf(skels.getOrNull(1)?.id ?: skels.first().id) }
    var selectedClipId by remember(uiState.animClips) { mutableStateOf(uiState.animClips.firstOrNull()?.id ?: 1) }
    var resultText by remember { mutableStateOf("") }

    val report = remember(srcId, dstId, skels) {
        viewModel.analyzeRetargetCompatibility(srcId, dstId)
    }

    Row(modifier = modifier.fillMaxWidth().background(SurfacePanel.copy(alpha = 0.96f)).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        // Column 1: Source Skeleton
        Column(
            modifier = Modifier.weight(1f).fillMaxHeight().border(0.5.dp, BorderHairline).padding(8.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("SOURCE SKELETON", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = CyanBright)
            skels.forEach { s ->
                StudioListRow("${s.name} (${s.bones.size})", s.id == srcId, s.sourceFormat) { srcId = s.id }
            }
            val srcSkel = skels.firstOrNull { it.id == srcId }
            Text("Source Bones:", fontSize = 8.sp, color = TextSecondary, fontWeight = FontWeight.SemiBold)
            srcSkel?.bones?.forEach { b ->
                Text("• ${b.name}", fontSize = 7.5.sp, color = TextPrimary)
            }
        }

        // Column 2: Validation & Action
        Column(
            modifier = Modifier.weight(1.2f).fillMaxHeight().border(0.5.dp, BorderHairline).padding(8.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("COMPATIBILITY VALIDATION", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = if (report.isCompatible) StatusLive else AmberTertiary)
            Text(
                text = "Score: ${report.compatibilityPercent}% · ${if (report.isCompatible) "COMPATIBLE" else "INCOMPATIBLE"} (${report.mappings.size} mapped)",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = if (report.isCompatible) StatusLive else StatusDanger,
            )
            if (report.missingTargetBones.isNotEmpty()) {
                Text(
                    text = "Missing target bones: ${report.missingTargetBones.joinToString(", ")}",
                    fontSize = 7.5.sp,
                    color = AmberTertiary,
                )
            }
            if (report.unmappedSourceBones.isNotEmpty()) {
                Text(
                    text = "Unmapped source bones: ${report.unmappedSourceBones.joinToString(", ")}",
                    fontSize = 7.5.sp,
                    color = StatusDanger,
                )
            }
            Text("Select Clip to Retarget:", fontSize = 8.sp, color = TextSecondary)
            uiState.animClips.take(6).forEach { clip ->
                StudioListRow(clip.name, clip.id == selectedClipId, "${clip.durationSec}s") { selectedClipId = clip.id }
            }
            StudioMiniActionButton("Retarget & Save Config", if (report.isCompatible) StatusLive else AmberTertiary, "retarget_execute_button") {
                val clipName = uiState.animClips.firstOrNull { it.id == selectedClipId }?.name ?: "Clip_Idle"
                resultText = viewModel.executeRetargetAnimation(srcId, dstId, selectedClipId, clipName, "${clipName}_Retargeted")
            }
            if (resultText.isNotBlank()) {
                Text(resultText, fontSize = 8.sp, color = if (resultText.startsWith("ERROR") || resultText.startsWith("Incomp")) StatusDanger else StatusLive)
            }
        }

        // Column 3: Target Skeleton
        Column(
            modifier = Modifier.weight(1f).fillMaxHeight().border(0.5.dp, BorderHairline).padding(8.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("TARGET SKELETON", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = CyanBright)
            skels.forEach { s ->
                StudioListRow("${s.name} (${s.bones.size})", s.id == dstId, s.sourceFormat) { dstId = s.id }
            }
            val dstSkel = skels.firstOrNull { it.id == dstId }
            Text("Target Bones:", fontSize = 8.sp, color = TextSecondary, fontWeight = FontWeight.SemiBold)
            dstSkel?.bones?.forEach { b ->
                Text("• ${b.name}", fontSize = 7.5.sp, color = TextPrimary)
            }
        }
    }
}
