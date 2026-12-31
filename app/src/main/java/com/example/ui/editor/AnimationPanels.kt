package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.AnimInterpModeUi
import com.example.engine.BoneUi
import com.example.engine.EditorUiState
import com.example.engine.EntityType
import com.example.ui.EditorViewModel
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.BorderStrong
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyanBright
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanPrimary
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

@Composable
fun BottomDockPanel(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    onImportFile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(SurfacePanel)
    ) {
        // UE5 Compact Document Tab Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .background(SurfaceHeader)
                .padding(horizontal = 5.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                UeDockTab(Icons.Outlined.FolderOpen, "Content Browser", uiState.bottomDockTab == 0, "dock_tab_content_browser") {
                    viewModel.setBottomDockTab(0)
                }
                UeDockTab(Icons.Outlined.Animation, "Sequencer", uiState.bottomDockTab == 1, "dock_tab_timeline") {
                    viewModel.setBottomDockTab(1)
                }
                UeDockTab(Icons.Outlined.AccessibilityNew, "Skeleton", uiState.bottomDockTab == 2, "dock_tab_skeleton") {
                    viewModel.setBottomDockTab(2)
                }
                UeDockTab(Icons.Outlined.Add, "Materials", uiState.bottomDockTab == 3, "dock_tab_materials") {
                    viewModel.setBottomDockTab(3)
                }
                UeDockTab(Icons.Outlined.PlayArrow, "Blueprints", uiState.bottomDockTab == 4, "dock_tab_blueprints") {
                    viewModel.setBottomDockTab(4)
                }
                val errCount = uiState.outputLogs.count { it.level == "ERR" || it.level == "ERROR" }
                val logLabel = if (errCount > 0) "Output Log ($errCount)" else "Output Log"
                UeDockTab(Icons.Outlined.Repeat, logLabel, uiState.bottomDockTab == 5, "dock_tab_output_log") {
                    viewModel.setBottomDockTab(5)
                }
                UeDockTab(Icons.Outlined.Stop, "Console", uiState.bottomDockTab == 6, "dock_tab_console") {
                    viewModel.setBottomDockTab(6)
                }
            }

            if (uiState.recentAnimEvents.isNotBlank() && uiState.bottomDockTab == 1) {
                Text(
                    text = uiState.recentAnimEvents,
                    fontSize = 9.5.sp,
                    color = AmberTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 6.dp, bottom = 4.dp),
                )
            }
        }

        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            when (uiState.bottomDockTab) {
                1 -> AnimationTimelineDock(uiState = uiState, viewModel = viewModel)
                2 -> SkeletonViewerDock(uiState = uiState, viewModel = viewModel)
                3 -> MaterialEditorDock(uiState = uiState, viewModel = viewModel, onImportTexture = onImportFile)
                4 -> BlueprintEditorDock(uiState = uiState, viewModel = viewModel)
                5 -> OutputLogDock(uiState = uiState, viewModel = viewModel)
                6 -> ConsoleDock(uiState = uiState, viewModel = viewModel)
                else -> ContentBrowserPanel(
                    uiState = uiState,
                    viewModel = viewModel,
                    onImportFile = onImportFile,
                )
            }
        }
    }
}

@Composable
private fun UeDockTab(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .height(23.dp)
            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
            .background(if (selected) Color(0xFF242424) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) TextPrimary else TextMuted,
            modifier = Modifier.size(13.dp),
        )
        Text(
            text = label,
            fontSize = 10.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) TextPrimary else TextSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun AnimationTimelineDock(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
) {
    val entity = uiState.selectedEntity ?: uiState.entities.firstOrNull { it.animEnabled }
    if (entity == null || entity.type == EntityType.GROUP || entity.type.isLight) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .padding(12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Select a mesh or skinned character to edit keyframes & scrub animation.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                DockActionChip(
                    label = "+ Spawn Character",
                    accent = CyanBright,
                    testTag = "timeline_spawn_character",
                    onClick = { viewModel.createSkinnedCharacter() },
                )
                DockActionChip(
                    label = "Load Animation Showcase",
                    accent = AmberTertiary,
                    testTag = "timeline_load_showcase",
                    onClick = { viewModel.loadAnimationValidationScene() },
                )
            }
        }
        return
    }

    val activeClip = uiState.animClips.firstOrNull { it.id == entity.animClipId }
    val durationSec = (activeClip?.durationSec ?: uiState.telemetry.animDurationSec).coerceAtLeast(0.5f)
    val keyframes = uiState.entityKeyframes
    val playhead = entity.animTimeSec.coerceIn(0f, durationSec)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Transport + Keyframe Controls Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "${entity.name} · ${activeClip?.name ?: (if (entity.animUseStateMachine) "StateMachine" else "No Clip")}",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = CyanBright,
                maxLines = 1,
            )

            // Play / Pause Preview
            DockIconChip(
                icon = if (entity.animPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                label = if (entity.animPlaying) "Pause" else "Preview",
                active = entity.animPlaying,
                accent = if (entity.animPlaying) StatusLive else CyanBright,
                testTag = "anim_preview_play_pause",
                onClick = {
                    viewModel.updateEntityAnimation(
                        entity.copy(animEnabled = true, animPlaying = !entity.animPlaying),
                        recordUndo = false,
                    )
                },
            )
            // Stop & Reset Playhead
            DockIconChip(
                icon = Icons.Outlined.Stop,
                label = "0.0s",
                active = false,
                accent = StatusDanger,
                testTag = "anim_preview_stop",
                onClick = {
                    viewModel.updateEntityAnimation(
                        entity.copy(animPlaying = false, animTimeSec = 0f),
                        recordUndo = false,
                    )
                    viewModel.seekAnimationPlayhead(entity.id, 0f)
                },
            )
            // Loop toggle
            DockIconChip(
                icon = Icons.Outlined.Repeat,
                label = "Loop",
                active = entity.animLoop,
                accent = CyanBright,
                testTag = "anim_loop_toggle",
                onClick = {
                    viewModel.updateEntityAnimation(entity.copy(animLoop = !entity.animLoop), recordUndo = false)
                },
            )

            // Playback speed presets
            listOf(0.5f, 1.0f, 2.0f).forEach { spd ->
                val active = kotlin.math.abs(entity.animPlaybackSpeed - spd) < 0.05f
                DockActionChip(
                    label = "${spd}x",
                    accent = if (active) CyanBright else TextSecondary,
                    selected = active,
                    testTag = "anim_speed_${spd.toString().replace('.', '_')}",
                    onClick = {
                        viewModel.updateEntityAnimation(entity.copy(animPlaybackSpeed = spd), recordUndo = false)
                    },
                )
            }

            // Keyframe Add / Remove + Interp Mode
            DockIconChip(
                icon = Icons.Outlined.Add,
                label = "+ Keyframe",
                active = false,
                accent = StatusLive,
                testTag = "anim_add_keyframe",
                onClick = { viewModel.addKeyframeAtPlayhead(entity.id) },
            )
            DockIconChip(
                icon = Icons.Outlined.Delete,
                label = "- Keyframe",
                active = false,
                accent = StatusDanger,
                testTag = "anim_remove_keyframe",
                onClick = { viewModel.removeKeyframeAtPlayhead(entity.id) },
            )

            AnimInterpModeUi.entries.forEach { mode ->
                val active = uiState.selectedInterpMode == mode
                DockActionChip(
                    label = mode.label,
                    accent = if (active) AmberTertiary else TextSecondary,
                    selected = active,
                    testTag = "anim_interp_${mode.name.lowercase()}",
                    onClick = { viewModel.setSelectedInterpMode(mode) },
                )
            }
        }

        // Timeline Scrub Slider + Keyframe Diamond Track
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = String.format(Locale.US, "%.2f / %.2f s", playhead, durationSec),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = TextPrimary,
                modifier = Modifier.width(78.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Slider(
                    value = playhead,
                    onValueChange = { viewModel.seekAnimationPlayhead(entity.id, it) },
                    valueRange = 0f..durationSec,
                    colors = SliderDefaults.colors(
                        thumbColor = CyanBright,
                        activeTrackColor = CyanPrimary,
                        inactiveTrackColor = BorderSubtle,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp)
                        .testTag("anim_timeline_slider"),
                )
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(16.dp)
                        .background(SurfaceInput, RoundedCornerShape(3.dp))
                        .border(1.dp, BorderSubtle, RoundedCornerShape(3.dp))
                ) {
                    val ticks = 10
                    for (i in 0..ticks) {
                        val x = size.width * (i.toFloat() / ticks.toFloat())
                        drawLine(
                            color = BorderStrong,
                            start = Offset(x, 0f),
                            end = Offset(x, if (i % 5 == 0) size.height else size.height * 0.45f),
                            strokeWidth = 1f,
                        )
                    }
                    // Playhead vertical line
                    val phRatio = (playhead / durationSec).coerceIn(0f, 1f)
                    val phX = size.width * phRatio
                    drawLine(
                        color = CyanBright,
                        start = Offset(phX, 0f),
                        end = Offset(phX, size.height),
                        strokeWidth = 2f,
                    )
                    // Keyframe diamonds
                    keyframes.forEach { kf ->
                        val ratio = (kf.timeSec / durationSec).coerceIn(0f, 1f)
                        val cx = size.width * ratio
                        val cy = size.height * 0.5f
                        val r = 4.5.dp.toPx()
                        val path = Path().apply {
                            moveTo(cx, cy - r)
                            lineTo(cx + r, cy)
                            lineTo(cx, cy + r)
                            lineTo(cx - r, cy)
                            close()
                        }
                        val col = when (kf.interp) {
                            AnimInterpModeUi.CUBIC -> Color(0xFF38BDF8)
                            AnimInterpModeUi.STEP -> Color(0xFFFBBF24)
                            AnimInterpModeUi.LINEAR -> Color(0xFF4ADE80)
                        }
                        drawPath(path, color = col)
                    }
                }
            }
        }

        // Recorded Keyframe Pills (tap to jump to keyframe)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (keyframes.isEmpty()) "No custom keyframes (move actor & press + Keyframe)" else "Keyframes (${keyframes.size}):",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                color = TextMuted,
            )
            keyframes.forEachIndexed { idx, kf ->
                val near = kotlin.math.abs(kf.timeSec - playhead) < 0.08f
                DockActionChip(
                    label = String.format(Locale.US, "%.2fs · %s", kf.timeSec, kf.interp.label.take(3)),
                    accent = if (near) CyanBright else TextSecondary,
                    selected = near,
                    testTag = "timeline_kf_chip_$idx",
                    onClick = { viewModel.seekAnimationPlayhead(entity.id, kf.timeSec) },
                )
            }
        }
    }
}

@Composable
private fun SkeletonViewerDock(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
) {
    val depths = remember(uiState.skeletonBones) {
        val byIdx = uiState.skeletonBones.associateBy { it.index }
        fun depth(bone: BoneUi): Int {
            var d = 0
            var p = bone.parentIndex
            while (p >= 0 && d < 16) {
                val parent = byIdx[p] ?: break
                d++
                p = parent.parentIndex
            }
            return d
        }
        uiState.skeletonBones.map { it to depth(it) }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Left: Hierarchical Bone Tree + Debug Wireframe Toggle
        Column(
            modifier = Modifier
                .weight(0.55f)
                .fillMaxHeight()
                .background(SurfaceInput, RoundedCornerShape(6.dp))
                .border(1.dp, BorderSubtle, RoundedCornerShape(6.dp))
                .padding(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "HUMANOID SKELETON (${uiState.skeletonBones.size} BONES)",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold),
                    color = CyanBright,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Viewport Lines", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = TextSecondary)
                    Switch(
                        checked = uiState.skeletonDebugVisible,
                        onCheckedChange = { viewModel.toggleSkeletonDebug() },
                        colors = SwitchDefaults.colors(checkedThumbColor = CyanPrimary, checkedTrackColor = CyanContainer),
                        modifier = Modifier.testTag("anim_skeleton_debug_switch"),
                    )
                }
            }
            if (depths.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        "Skeleton data populates once the OpenGL viewport initializes.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(depths, key = { it.first.index }) { (bone, depth) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = (4 + depth * 12).dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "└ [${bone.index}] ${bone.name}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = if (depth == 0) AmberTertiary else TextPrimary,
                                maxLines = 1,
                            )
                            Text(
                                text = String.format(Locale.US, "(%.2f, %.2f, %.2f)", bone.bindPosition.x, bone.bindPosition.y, bone.bindPosition.z),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = TextMuted,
                            )
                        }
                    }
                }
            }
        }

        // Right: Clip Library & Quick Animation Actions
        Column(
            modifier = Modifier
                .weight(0.45f)
                .fillMaxHeight()
                .background(SurfaceInput, RoundedCornerShape(6.dp))
                .border(1.dp, BorderSubtle, RoundedCornerShape(6.dp))
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "CLIPS & EVENTS",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold),
                    color = AmberTertiary,
                )
                DockActionChip(
                    label = "+ Character",
                    accent = CyanBright,
                    testTag = "skeleton_spawn_character",
                    onClick = { viewModel.createSkinnedCharacter() },
                )
            }
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                items(uiState.animClips, key = { it.id }) { clip ->
                    val selectedEnt = uiState.selectedEntity
                    val isAssigned = selectedEnt?.animClipId == clip.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (isAssigned) CyanContainer else SurfaceChip)
                            .border(1.dp, if (isAssigned) CyanPrimary else BorderSubtle, RoundedCornerShape(4.dp))
                            .clickable(enabled = selectedEnt != null) {
                                selectedEnt?.let {
                                    viewModel.updateEntityAnimation(
                                        it.copy(
                                            animEnabled = true,
                                            animClipId = clip.id,
                                            animPlaying = true,
                                            animUseStateMachine = false,
                                        )
                                    )
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("skeleton_clip_item_${clip.id}"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = clip.name,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = if (isAssigned) CyanBright else TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = String.format(Locale.US, "%.1fs · %s", clip.durationSec, if (clip.isObjectClip) "Obj" else "Skel"),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = TextMuted,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DockTabChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(24.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (selected) CyanContainer else Color.Transparent)
            .border(1.dp, if (selected) CyanPrimary else BorderSubtle, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, label, tint = if (selected) CyanBright else TextMuted, modifier = Modifier.size(13.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold),
            color = if (selected) CyanBright else TextSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun DockIconChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    accent: Color,
    testTag: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(26.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) accent.copy(alpha = 0.22f) else SurfaceChip)
            .border(1.dp, if (active) accent else BorderSubtle, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(icon, label, tint = accent, modifier = Modifier.size(13.dp))
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp), color = if (active) TextPrimary else accent, maxLines = 1)
    }
}

@Composable
private fun DockActionChip(
    label: String,
    accent: Color,
    selected: Boolean = false,
    testTag: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(26.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (selected) AmberContainer else SurfaceChip)
            .border(1.dp, if (selected) accent else BorderSubtle, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp), color = accent, maxLines = 1)
    }
}

@Composable
fun AnimationInspectorSection(
    entity: com.example.engine.SceneEntityUi,
    uiState: EditorUiState,
    viewModel: EditorViewModel,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceInput, RoundedCornerShape(6.dp))
            .border(1.dp, BorderSubtle, RoundedCornerShape(6.dp))
            .padding(7.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "ANIMATION & RIG (0.6)",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, letterSpacing = 0.8.sp),
                color = TextMuted,
            )
            if (entity.animUseStateMachine) {
                Text(
                    text = uiState.telemetry.animStateId.label,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                    color = StatusLive,
                    modifier = Modifier
                        .background(StatusLive.copy(alpha = 0.16f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 1.dp)
                        .testTag("anim_live_state_badge"),
                )
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Enable Animation", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Switch(
                checked = entity.animEnabled,
                onCheckedChange = { enabled ->
                    val defaultClip = if (entity.animClipId > 0) entity.animClipId else uiState.animClips.firstOrNull()?.id ?: 1
                    viewModel.updateEntityAnimation(
                        entity.copy(animEnabled = enabled, animClipId = defaultClip),
                    )
                },
                colors = SwitchDefaults.colors(checkedThumbColor = CyanPrimary, checkedTrackColor = CyanContainer),
                modifier = Modifier.testTag("anim_enable_switch"),
            )
        }

        if (entity.animEnabled) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("State Machine (Idle/Walk/Run)", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Switch(
                    checked = entity.animUseStateMachine,
                    onCheckedChange = { sm ->
                        viewModel.updateEntityAnimation(
                            entity.copy(
                                animUseStateMachine = sm,
                                animPlaying = if (sm) true else entity.animPlaying,
                            ),
                        )
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = CyanPrimary, checkedTrackColor = CyanContainer),
                    modifier = Modifier.testTag("anim_sm_switch"),
                )
            }

            if (entity.animUseStateMachine) {
                AnimCompactSliderRow(
                    label = "Speed Param",
                    value = entity.animStateSpeedParam,
                    range = 0f..10f,
                    decimals = 1,
                ) { nextSpeed ->
                    viewModel.updateEntityAnimation(entity.copy(animStateSpeedParam = nextSpeed), recordUndo = false)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Link Speed to Vehicle", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Switch(
                        checked = entity.animBindToVehicle,
                        onCheckedChange = { bind ->
                            viewModel.updateEntityAnimation(entity.copy(animBindToVehicle = bind))
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = CyanPrimary, checkedTrackColor = CyanContainer),
                        modifier = Modifier.testTag("anim_bind_vehicle_switch"),
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .height(28.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(AmberContainer)
                        .border(1.dp, AmberTertiary, RoundedCornerShape(4.dp))
                        .clickable { viewModel.triggerAnimationAction(entity.id) }
                        .testTag("anim_trigger_action_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Trigger Action State", style = MaterialTheme.typography.labelSmall, color = AmberTertiary)
                }
            }

            if (uiState.animClips.isNotEmpty()) {
                Text("Primary Clip", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = TextSecondary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    uiState.animClips.forEach { clip ->
                        val active = entity.animClipId == clip.id
                        DockActionChip(
                            label = clip.name,
                            accent = if (active) CyanBright else TextSecondary,
                            selected = active,
                            testTag = "anim_primary_clip_${clip.id}",
                            onClick = {
                                viewModel.updateEntityAnimation(
                                    entity.copy(animEnabled = true, animClipId = clip.id),
                                )
                            },
                        )
                    }
                }

                Text("Blend Secondary Clip", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = TextSecondary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    DockActionChip(
                        label = "None",
                        accent = if (entity.animSecondaryClipId == 0) CyanBright else TextSecondary,
                        selected = entity.animSecondaryClipId == 0,
                        testTag = "anim_secondary_clip_0",
                        onClick = {
                            viewModel.updateEntityAnimation(entity.copy(animSecondaryClipId = 0, animBlendWeight = 0f))
                        },
                    )
                    uiState.animClips.forEach { clip ->
                        val active = entity.animSecondaryClipId == clip.id
                        DockActionChip(
                            label = clip.name,
                            accent = if (active) CyanBright else TextSecondary,
                            selected = active,
                            testTag = "anim_secondary_clip_${clip.id}",
                            onClick = {
                                viewModel.updateEntityAnimation(
                                    entity.copy(
                                        animSecondaryClipId = clip.id,
                                        animBlendWeight = if (entity.animBlendWeight <= 0.01f) 0.5f else entity.animBlendWeight,
                                    ),
                                )
                            },
                        )
                    }
                }
            }

            if (entity.animSecondaryClipId > 0) {
                AnimCompactSliderRow(
                    label = "Blend Weight",
                    value = entity.animBlendWeight,
                    range = 0f..1f,
                    decimals = 2,
                ) { w ->
                    viewModel.updateEntityAnimation(entity.copy(animBlendWeight = w), recordUndo = false)
                }
            }

            AnimCompactSliderRow(
                label = "Speed Mult",
                value = entity.animPlaybackSpeed,
                range = 0.2f..3.0f,
                decimals = 2,
            ) { spd ->
                viewModel.updateEntityAnimation(entity.copy(animPlaybackSpeed = spd), recordUndo = false)
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Loop Playback", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Switch(
                    checked = entity.animLoop,
                    onCheckedChange = { loop -> viewModel.updateEntityAnimation(entity.copy(animLoop = loop)) },
                    colors = SwitchDefaults.colors(checkedThumbColor = CyanPrimary, checkedTrackColor = CyanContainer),
                    modifier = Modifier.testTag("anim_inspector_loop_switch"),
                )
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
                        .clickable { viewModel.setBottomDockTab(1) }
                        .testTag("anim_open_timeline_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Open Timeline", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = CyanBright)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .height(28.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(SurfaceChip)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(4.dp))
                        .clickable { viewModel.setBottomDockTab(2) }
                        .testTag("anim_open_skeleton_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Skeleton View", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = AmberTertiary)
                }
            }
        }
    }
}

@Composable
private fun AnimCompactSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    decimals: Int = 2,
    onChange: (Float) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(24.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = TextSecondary,
            modifier = Modifier.width(72.dp),
            maxLines = 1,
        )
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = CyanPrimary,
                activeTrackColor = CyanPrimary,
                inactiveTrackColor = BorderSubtle,
            ),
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

