package com.example.ui.editor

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.engine.EditorDialogType
import com.example.engine.EditorUiState
import com.example.engine.ShadowQuality
import com.example.engine.Vec3Data
import com.example.ui.EditorViewModel
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyanBright
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.SurfaceChip
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceInput
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun EditorDialogHost(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
) {
    when (uiState.activeDialog) {
        EditorDialogType.NONE -> Unit

        EditorDialogType.SETTINGS -> SettingsDialog(uiState, viewModel)

        EditorDialogType.EDITOR_PREFERENCES -> EditorPreferencesDialog(uiState, viewModel)

        EditorDialogType.SAVE_SCENE -> TextInputDialog(
            title = "Save Scene",
            label = "Scene Name",
            initialValue = uiState.currentSceneName,
            confirmText = "Save .asta",
            onDismiss = { viewModel.closeDialog() },
            onConfirm = { viewModel.saveScene(it) },
        )

        EditorDialogType.OPEN_SCENE -> OpenSceneDialog(uiState, viewModel)

        EditorDialogType.CREATE_FOLDER -> TextInputDialog(
            title = "Create Folder",
            label = "Folder Name",
            initialValue = "NewFolder",
            confirmText = "Create",
            onDismiss = { viewModel.closeDialog() },
            onConfirm = { viewModel.createFolder(it) },
        )

        EditorDialogType.CREATE_MATERIAL -> CreateMaterialDialog(viewModel)

        EditorDialogType.RENAME_ASSET -> TextInputDialog(
            title = "Rename Asset",
            label = "New Name",
            initialValue = uiState.selectedAssetPath?.substringAfterLast('/')?.substringBeforeLast('.') ?: "",
            confirmText = "Rename",
            onDismiss = { viewModel.closeDialog() },
            onConfirm = { viewModel.renameSelectedAsset(it) },
        )

        EditorDialogType.RENAME_ENTITY -> TextInputDialog(
            title = "Rename Actor",
            label = "Actor Name",
            initialValue = uiState.selectedEntity?.name ?: "",
            confirmText = "Rename",
            onDismiss = { viewModel.closeDialog() },
            onConfirm = { viewModel.renameSelectedEntity(it) },
        )

        EditorDialogType.CONFIRM_DELETE_ENTITY -> ConfirmDeleteEntitiesDialog(uiState, viewModel)

        EditorDialogType.CONFIRM_DELETE_ASSET -> ConfirmDeleteAssetDialog(uiState, viewModel)

        EditorDialogType.ASSET_PREVIEW -> AssetPreviewDialog(uiState, viewModel)

        EditorDialogType.PROJECT_BACKUP_RECOVER -> ProjectBackupRecoverDialog(uiState, viewModel)

        EditorDialogType.BUILD_REPORT -> InfoDialog(
            title = "Build & Shader Report",
            body = uiState.buildReportText,
            onDismiss = { viewModel.closeDialog() },
        )

        EditorDialogType.PERF_MONITOR -> PerfMonitorDialog(uiState, viewModel)

        EditorDialogType.DIAGNOSTICS -> DiagnosticsDialog(uiState, viewModel)

        EditorDialogType.STRESS_VALIDATION -> StressValidationDialog(uiState, viewModel)

        EditorDialogType.DOCUMENTATION -> InfoDialog(
            title = "ASTA ENGINE Documentation",
            body = "Top Menus\n" +
                "• File: New/Open/Save/Save All/Backup & Recover/Import/Export/Settings/Exit\n" +
                "• Edit: Undo/Redo/Cut/Copy/Paste/Duplicate/Delete/Preferences\n" +
                "• Window: Toggle Viewport, Outliner, Details, Content Browser, Output Log, Console, Material/Blueprint/Animation Editors\n" +
                "• Tools: Modeling, Material, Animation, Physics, Terrain, Asset Tools\n" +
                "• Build: Build All, Lighting, Geometry, Navigation (report), Project\n" +
                "• Select: All, None, Invert, Similar, By Type\n" +
                "• Actor: Empty, Camera, Lights, Character, Vehicle, Primitives\n\n" +
                "Console Commands\n" +
                "• help · stat fps · stat unit · list actors · clear\n" +
                "• spawn cube|sphere|capsule|light|camera|empty|character|vehicle\n" +
                "• select all|none|invert · copy · cut · paste · delete\n" +
                "• lighting on|off · axes on|off · lit · unlit · wireframe · step\n" +
                "• save · saveall · backup · recover\n\n" +
                "Asset Pipeline\n" +
                "• Supported 3D mesh importers: .obj (including skeletal bw weights), .gltf, .glb\n" +
                "• Supported textures: .png, .jpg, .jpeg, .webp\n" +
                "• Project assets: .asta (scenes), .amat (materials), .abp (blueprints)\n" +
                "• Storage only (no parser/playback engine yet): .fbx (convert to .glb or .obj for 3D rendering), .wav/.mp3/.ogg (audio playback pending)",
            onDismiss = { viewModel.closeDialog() },
        )

        EditorDialogType.TUTORIALS -> InfoDialog(
            title = "ASTA ENGINE Quick-Start Tutorials",
            body = "1. Building a Scene\n" +
                "Use Actor → Add Cube/Light/Camera or the + icon in the toolbar. Select actors in the Viewport or Outliner, and scrub or tap numeric values in Details.\n\n" +
                "2. Actor Locking & Mobility\n" +
                "Lock important actors in World Outliner or Details to prevent accidental edits or deletion. Switch Mobility between Static, Stationary, and Movable.\n\n" +
                "3. Physics, Vehicles & Animation\n" +
                "Use Build → Load Vehicle Driving Track or Load Animation Showcase, then press Play. Use Step Frame while paused to inspect logic one frame at a time.\n\n" +
                "4. Blueprints & Materials\n" +
                "Open the Blueprints or Materials dock tabs to create .abp event graphs and PBR materials. Use Trigger to test graph actions live.\n\n" +
                "5. Saving, Auto-Save & Backups\n" +
                "Dirty changes show 'Unsaved*' in the status bar. Tap it or use File → Save All. Auto-Save runs every 60 seconds while editing, and File → Backup & Recover stores up to 20 snapshots.",
            onDismiss = { viewModel.closeDialog() },
        )

        EditorDialogType.ABOUT_ENGINE -> InfoDialog(
            title = "About ASTA ENGINE",
            body = "ASTA ENGINE 0.7 — Mobile & Tablet 3D Game Editor\n\n" +
                "Core Stack\n" +
                "• Native Runtime: C++17 · Android NDK · JNI\n" +
                "• Graphics: OpenGL ES 3.0 · PBR Materials (Color/Metallic/Roughness/Opacity) · Directional Shadow Mapping\n" +
                "• Viewport: Perspective / Top / Front / Side Views · X/Y/Z Axis-Locked Transform Gizmo · Capsule Primitive\n" +
                "• Subsystems: Scene Graph · Raycasting · Physics · Vehicles · Skeletal Animation · Procedural Terrain · Blueprint Scripting\n" +
                "• UI Layer: Kotlin · Jetpack Compose · Material 3\n\n" +
                "Active Session Renderer\n" +
                "• GPU: ${uiState.telemetry.gpuRenderer}\n" +
                "• API: ${uiState.telemetry.glVersion}",
            onDismiss = { viewModel.closeDialog() },
        )

        EditorDialogType.HELP -> InfoDialog(
            title = "ASTA ENGINE 0.7 · Controls, Physics, Vehicles & Animation",
            body = "• Tap actor in viewport: Raycast Select\n" +
                "• Viewport Cam Presets: Persp / Top / Front / Side + Reset Camera\n" +
                "• 1-Finger / Stylus / Left Mouse Drag (Select tool): Orbit Camera\n" +
                "• 1-Finger / Stylus / Left Mouse Drag (Move/Rotate/Scale + All/X/Y/Z Lock): Transform Selected Actor\n" +
                "• 2-Finger Pinch + Drag: Zoom & Pan Camera\n" +
                "• Build → Load Vehicle Driving Track & press Play: Drive with Touch HUD or WASD / Arrows, Space = Handbrake, C = Camera (Chase/Hood/Orbit), R = Reset\n" +
                "• Build → Load Animation Showcase & Bottom Dock (Timeline / Skeleton): Scrub playhead, record Linear/Step/Cubic keyframes, inspect 12-bone Skeleton & toggle SkelDbg\n" +
                "• Details → ANIMATION & RIG / Materials: Adjust Base Color, Metallic, Roughness, Opacity, or run Animation State Machine",
            onDismiss = { viewModel.closeDialog() },
        )
    }
}

@Composable
private fun SettingsDialog(uiState: EditorUiState, viewModel: EditorViewModel) {
    EditorModalFrame(title = "Project & Renderer Settings", onDismiss = { viewModel.closeDialog() }) {
        Text("Real-Time Shadow Map Quality", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ShadowQuality.entries.forEach { q ->
                val active = uiState.shadowQuality == q
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (active) CyanContainer else SurfaceChip)
                        .border(1.dp, if (active) CyanPrimary else BorderSubtle, RoundedCornerShape(6.dp))
                        .clickable { viewModel.setShadowQuality(q) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("${q.label} ${if (q.resolution > 0) "${q.resolution}" else ""}", style = MaterialTheme.typography.labelSmall, color = if (active) CyanBright else TextSecondary)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text("Ambient Lighting Intensity: ${"%.2f".format(uiState.ambientIntensity)}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        Slider(
            value = uiState.ambientIntensity,
            onValueChange = { viewModel.setAmbientLighting(uiState.ambientColor, it) },
            valueRange = 0f..1.5f,
            colors = SliderDefaults.colors(thumbColor = CyanPrimary, activeTrackColor = CyanPrimary),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Auto-Save Dirty Scenes (60s)", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Switch(
                checked = uiState.autoSaveEnabled,
                onCheckedChange = { viewModel.setAutoSaveEnabled(it) },
                colors = SwitchDefaults.colors(checkedThumbColor = CyanPrimary, checkedTrackColor = CyanContainer),
                modifier = Modifier.testTag("settings_autosave_switch"),
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Show Viewport Stats Overlay", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Switch(
                checked = uiState.showStatsOverlay,
                onCheckedChange = { viewModel.toggleStatsOverlay() },
                colors = SwitchDefaults.colors(checkedThumbColor = CyanPrimary, checkedTrackColor = CyanContainer),
            )
        }
        Text(
            "GPU: ${uiState.telemetry.gpuRenderer}\nAPI: ${uiState.telemetry.glVersion}",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
        )
    }
}

@Composable
private fun EditorPreferencesDialog(uiState: EditorUiState, viewModel: EditorViewModel) {
    val snap = uiState.snapSettings
    EditorModalFrame(title = "Editor Preferences", onDismiss = { viewModel.closeDialog() }) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PrefToggleRow("Auto-Save Dirty Scenes (60s)", uiState.autoSaveEnabled) {
                viewModel.setAutoSaveEnabled(it)
            }
            PrefToggleRow("Viewport Lighting Enabled", uiState.lightingEnabled) {
                viewModel.toggleLightingEnabled()
            }
            PrefToggleRow("Show Viewport Stats Overlay", uiState.showStatsOverlay) {
                viewModel.toggleStatsOverlay()
            }
            PrefToggleRow("Grid Snap (${snap.gridSnapSize}m)", snap.gridSnapEnabled) {
                viewModel.setGridSnap(it)
            }
            PrefToggleRow("Rotation Snap (${snap.rotSnapDeg.toInt()}°)", snap.rotSnapEnabled) {
                viewModel.setRotSnap(it)
            }
            PrefToggleRow("Scale Snap (${snap.scaleSnapStep})", snap.scaleSnapEnabled) {
                viewModel.setScaleSnap(it)
            }
            Text(
                text = "Active Layout: ${uiState.activeLayoutPreset}",
                style = MaterialTheme.typography.labelSmall,
                color = CyanBright,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun PrefToggleRow(label: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceChip, RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
        Switch(
            checked = checked,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(checkedThumbColor = CyanPrimary, checkedTrackColor = CyanContainer),
        )
    }
}

@Composable
private fun ConfirmDeleteEntitiesDialog(uiState: EditorUiState, viewModel: EditorViewModel) {
    val targetIds = uiState.pendingDeleteEntityIds
    val targetNames = remember(targetIds, uiState.entities) {
        uiState.entities.filter { it.id in targetIds }.map { it.name }
    }
    EditorModalFrame(title = "Confirm Delete Actor", onDismiss = { viewModel.cancelPendingDelete() }) {
        Text(
            text = if (targetNames.size <= 1) {
                "Delete actor '${targetNames.firstOrNull() ?: "selected"}' from the scene? You can Undo immediately after deleting."
            } else {
                "Delete ${targetNames.size} actors (${targetNames.take(4).joinToString(", ")}${if (targetNames.size > 4) "…" else ""})? You can Undo immediately after deleting."
            },
            style = MaterialTheme.typography.bodySmall,
            color = TextPrimary,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { viewModel.cancelPendingDelete() }) { Text("Cancel", color = TextSecondary) }
            Button(
                onClick = { viewModel.confirmDeletePendingEntities() },
                colors = ButtonDefaults.buttonColors(containerColor = StatusDanger, contentColor = Color.White),
                modifier = Modifier.testTag("confirm_delete_entity_button"),
            ) {
                Text("Delete")
            }
        }
    }
}

@Composable
private fun ConfirmDeleteAssetDialog(uiState: EditorUiState, viewModel: EditorViewModel) {
    val path = uiState.pendingDeleteAssetPath ?: ""
    val label = path.substringAfterLast('/').ifBlank { path }
    EditorModalFrame(title = "Confirm Delete Asset", onDismiss = { viewModel.cancelPendingDelete() }) {
        Text(
            text = "Permanently delete '$label' from disk?\nPath: $path",
            style = MaterialTheme.typography.bodySmall,
            color = TextPrimary,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { viewModel.cancelPendingDelete() }) { Text("Cancel", color = TextSecondary) }
            Button(
                onClick = { viewModel.confirmDeletePendingAsset() },
                colors = ButtonDefaults.buttonColors(containerColor = StatusDanger, contentColor = Color.White),
                modifier = Modifier.testTag("confirm_delete_asset_button"),
            ) {
                Text("Delete")
            }
        }
    }
}

@Composable
private fun AssetPreviewDialog(uiState: EditorUiState, viewModel: EditorViewModel) {
    val entry = uiState.previewAssetEntry
    EditorModalFrame(title = "Asset Preview", onDismiss = { viewModel.closeDialog() }) {
        if (entry == null) {
            Text("No asset selected for preview.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MetricRow("Name", entry.name)
                MetricRow("Type", if (entry.isDirectory) "Folder" else entry.extension.uppercase().ifBlank { "FILE" })
                MetricRow("Path", entry.path)
                if (!entry.isDirectory) {
                    val kb = entry.sizeBytes / 1024f
                    MetricRow("Size", if (kb >= 1f) String.format(java.util.Locale.US, "%.1f KB (%d B)", kb, entry.sizeBytes) else "${entry.sizeBytes} B")
                }
                if (uiState.previewAssetText.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 80.dp, max = 220.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(SurfaceInput)
                            .border(1.dp, BorderSubtle, RoundedCornerShape(6.dp))
                            .verticalScroll(rememberScrollState())
                            .padding(8.dp),
                    ) {
                        Text(
                            text = uiState.previewAssetText,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = TextPrimary,
                        )
                    }
                } else {
                    Text(
                        text = "Binary asset (${entry.extension.uppercase()}). Stored on disk; text preview is available for .asta, .abp, .json, .txt, and .obj files.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProjectBackupRecoverDialog(uiState: EditorUiState, viewModel: EditorViewModel) {
    EditorModalFrame(title = "Project Backup & Recovery", onDismiss = { viewModel.closeDialog() }) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { viewModel.createProjectBackup() },
                    colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary, contentColor = ObsidianBg),
                    modifier = Modifier.weight(1f).testTag("create_backup_button"),
                ) {
                    Text("Backup Now", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = { viewModel.recoverFromAutoSave() },
                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceChip, contentColor = CyanBright),
                    modifier = Modifier.weight(1f).testTag("recover_autosave_button"),
                ) {
                    Text("Recover Auto-Save", fontSize = 11.sp)
                }
            }
            Text(
                text = "Auto-Save: ${if (uiState.autoSaveEnabled) "ON (60s)" else "OFF"}" +
                    if (uiState.lastAutoSaveTimeMs > 0L) " · Saved recently" else "",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
            )
            Box(Modifier.fillMaxWidth().height(1.dp).background(BorderSubtle))
            Text("Saved Backups (${uiState.projectBackups.size})", style = MaterialTheme.typography.bodySmall, color = TextPrimary, fontWeight = FontWeight.SemiBold)
            if (uiState.projectBackups.isEmpty()) {
                Text("No backups yet. Tap 'Backup Now' to create a snapshot.", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    uiState.projectBackups.forEach { fileName ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(SurfaceChip)
                                .border(1.dp, BorderSubtle, RoundedCornerShape(6.dp))
                                .clickable { viewModel.restoreProjectBackup(fileName) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(fileName, style = MaterialTheme.typography.labelSmall, color = TextPrimary, modifier = Modifier.weight(1f))
                            Text("Restore", style = MaterialTheme.typography.labelSmall, color = CyanBright, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OpenSceneDialog(uiState: EditorUiState, viewModel: EditorViewModel) {
    val scenes = remember { viewModel.listSavedScenes() }
    EditorModalFrame(title = "Open Scene (.asta)", onDismiss = { viewModel.closeDialog() }) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (uiState.recentSceneFiles.isNotEmpty()) {
                Text("Recent Scenes", style = MaterialTheme.typography.labelSmall, color = CyanBright, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    uiState.recentSceneFiles.forEach { recent ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(CyanContainer)
                                .border(1.dp, CyanPrimary, RoundedCornerShape(5.dp))
                                .clickable { viewModel.openScene(recent) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Text("$recent.asta", style = MaterialTheme.typography.labelSmall, color = CyanBright)
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(BorderSubtle))
            }
            Text("All Saved Scenes", style = MaterialTheme.typography.labelSmall, color = TextSecondary, fontWeight = FontWeight.SemiBold)
            if (scenes.isEmpty()) {
                Text("No saved scenes found.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            } else {
                Column(
                    modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    scenes.forEach { sceneName ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(SurfaceChip)
                                .border(1.dp, BorderSubtle, RoundedCornerShape(6.dp))
                                .clickable { viewModel.openScene(sceneName) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("$sceneName.asta", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                            Text("Open", style = MaterialTheme.typography.labelSmall, color = CyanBright)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateMaterialDialog(viewModel: EditorViewModel) {
    var name by remember { mutableStateOf("M_CustomMetal") }
    var metallic by remember { mutableFloatStateOf(0.8f) }
    var roughness by remember { mutableFloatStateOf(0.28f) }

    EditorModalFrame(title = "New PBR Material", onDismiss = { viewModel.closeDialog() }) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Material Name") },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = CyanPrimary,
                unfocusedBorderColor = BorderSubtle,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Text("Metallic: ${"%.2f".format(metallic)}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        Slider(value = metallic, onValueChange = { metallic = it }, valueRange = 0f..1f)
        Text("Roughness: ${"%.2f".format(roughness)}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        Slider(value = roughness, onValueChange = { roughness = it }, valueRange = 0.04f..1f)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { viewModel.closeDialog() }) { Text("Cancel", color = TextSecondary) }
            Button(
                onClick = { viewModel.createMaterial(name, Vec3Data(0.28f, 0.72f, 0.94f), metallic, roughness) },
                colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary, contentColor = ObsidianBg),
            ) {
                Text("Create & Assign")
            }
        }
    }
}

@Composable
private fun TextInputDialog(
    title: String,
    label: String,
    initialValue: String,
    confirmText: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var value by remember(initialValue) { mutableStateOf(initialValue) }
    EditorModalFrame(title = title, onDismiss = onDismiss) {
        OutlinedTextField(
            value = value,
            onValueChange = { value = it },
            label = { Text(label) },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = CyanPrimary,
                unfocusedBorderColor = BorderSubtle,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
            Button(
                onClick = { onConfirm(value) },
                colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary, contentColor = ObsidianBg),
            ) {
                Text(confirmText)
            }
        }
    }
}

@Composable
private fun PerfMonitorDialog(uiState: EditorUiState, viewModel: EditorViewModel) {
    val t = uiState.telemetry
    val p = uiState.perfStats
    EditorModalFrame(title = "Performance Monitor (Real Telemetry)", onDismiss = { viewModel.closeDialog() }) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MetricRow(
                "Live FPS / Frame Time",
                if (p.sampleCount > 0) String.format(java.util.Locale.US, "%.1f FPS (%.2f ms)", p.liveFps, p.liveFrameTimeMs) else "Waiting for frames...",
            )
            MetricRow(
                "Average / Min / Peak",
                if (p.sampleCount > 0) String.format(java.util.Locale.US, "%.1f / %.1f / %.1f FPS", p.avgFps, p.minFps, p.peakFps) else "NOT MEASURED",
            )
            MetricRow(
                "Samples / Duration",
                String.format(java.util.Locale.US, "%d samples · %.1f s", p.sampleCount, p.elapsedSec),
            )
            MetricRow(
                "CPU Render / GPU Timer",
                if (t.gpuFrameTimeMs >= 0f) {
                    String.format(java.util.Locale.US, "CPU %.2f ms · GPU %.2f ms", t.cpuFrameTimeMs, t.gpuFrameTimeMs)
                } else {
                    String.format(java.util.Locale.US, "CPU %.2f ms · GPU N/A (unsupported)", t.cpuFrameTimeMs)
                },
            )
            MetricRow(
                "Visible / Culled Objects",
                "${t.visibleObjects} visible · ${t.culledObjects} culled",
            )
            MetricRow(
                "Batches / Instanced",
                "${t.batchCount} batches · ${t.instancedObjects} instanced",
            )
            MetricRow(
                "Draw Calls / Triangles",
                "DC ${t.drawCalls} · Tris ${t.triangles} · Lights ${t.lightCount}",
            )
            MetricRow(
                "GPU Memory (tracked)",
                String.format(java.util.Locale.US, "%d KB (%.2f MB) · Tex %d", t.gpuMemoryKb, t.gpuMemoryKb / 1024f, t.textureCount),
            )
            MetricRow(
                "Asset Cache / Dirty Transforms",
                "Hits ${t.assetCacheHits} · Dirty ${t.dirtyTransformUpdates}",
            )
            MetricRow(
                "Physics Bodies / Collisions",
                "${t.physicsBodies} total (${t.activePhysicsBodies} dyn) · ${t.collisionCount} col",
            )
            MetricRow(
                "Physics Step / Substeps (60Hz)",
                String.format(java.util.Locale.US, "%.2f ms · %d substeps", t.physicsStepMs, t.physicsSubsteps),
            )
            MetricRow(
                "Spatial Grid / Terrain",
                "${t.spatialCells} cells · Terrain ${if (t.terrainEnabled) "ON" else "OFF"}",
            )
            MetricRow(
                "Vehicles / Active ID / Cam",
                "${t.vehicleCount} active (#${t.activeVehicleId}) · Cam ${t.vehicleCameraMode.label}",
            )
            MetricRow(
                "Speed / Gear / RPM / Ground",
                String.format(
                    java.util.Locale.US,
                    "%.1f km/h · G%s · %.0f RPM · W %d/4 (%.2f ms)",
                    t.vehicleSpeedKmh,
                    if (t.vehicleGear < 0) "R" else t.vehicleGear.toString(),
                    t.vehicleRpm,
                    t.vehicleGroundedWheels,
                    t.vehicleStepMs,
                ),
            )
            MetricRow(
                "Animations / Skinned Meshes",
                "${t.animatedEntities} anim · ${t.skinnedMeshes} skinned · ${t.activeAnimBones} bones (${t.animClipCount} clips)",
            )
            MetricRow(
                "Anim State / Blend / Time",
                String.format(
                    java.util.Locale.US,
                    "%s · blend %.2f · %.2f/%.2fs (%.2f ms)",
                    t.animStateId.label,
                    t.animBlendWeight,
                    t.animPlayheadSec,
                    t.animDurationSec,
                    t.animStepMs,
                ),
            )
            MetricRow(
                "Java Heap (used / max)",
                String.format(java.util.Locale.US, "%.1f / %.1f MB", p.javaHeapUsedMb, p.javaHeapMaxMb),
            )
            MetricRow(
                "Native Heap Allocated",
                String.format(java.util.Locale.US, "%.1f MB", p.nativeHeapMb),
            )
            MetricRow("GPU Renderer", t.gpuRenderer)
            MetricRow("OpenGL ES", t.glVersion)
            MetricRow("Shadow Map", if (t.shadowMapSize > 0) "${t.shadowMapSize} x ${t.shadowMapSize}" else "Off")
            MetricRow("Surface Lifecycle", "Created ${p.surfaceCreatedCount} · Destroyed ${p.surfaceDestroyedCount}")
            MetricRow("EGL / GL Errors", "EGL ${p.eglErrorCount} · GL ${t.glErrorCount} (0x${t.lastGlError.toString(16)})")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceChip, RoundedCornerShape(5.dp))
                    .padding(horizontal = 10.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Frustum Culling (A/B)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Switch(
                    checked = uiState.frustumCullingEnabled,
                    onCheckedChange = { viewModel.toggleFrustumCulling() },
                    colors = SwitchDefaults.colors(checkedThumbColor = CyanPrimary, checkedTrackColor = CyanContainer),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceChip, RoundedCornerShape(5.dp))
                    .padding(horizontal = 10.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Batching & Instancing (A/B)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Switch(
                    checked = uiState.batchingEnabled,
                    onCheckedChange = { viewModel.toggleBatching() },
                    colors = SwitchDefaults.colors(checkedThumbColor = CyanPrimary, checkedTrackColor = CyanContainer),
                )
            }
            p.lastReportPath?.let { path ->
                Text(
                    text = "Last report: ${path.substringAfterLast('/')}",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyanBright,
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { viewModel.releaseUnusedAssets() }) {
                    Text("Free Unused", color = CyanBright)
                }
                TextButton(onClick = { viewModel.openDialog(EditorDialogType.STRESS_VALIDATION) }) {
                    Text("Stress Suite", color = CyanBright)
                }
                TextButton(onClick = { viewModel.resetPerformanceStats() }) {
                    Text("Reset", color = TextSecondary)
                }
                Button(
                    onClick = { viewModel.exportPerformanceReport() },
                    colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary, contentColor = ObsidianBg),
                ) {
                    Text("Export")
                }
            }
        }
    }
}

@Composable
private fun DiagnosticsDialog(uiState: EditorUiState, viewModel: EditorViewModel) {
    EditorModalFrame(title = "Graphics & EGL Diagnostics", onDismiss = { viewModel.closeDialog() }) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = uiState.diagnosticsText.ifBlank { "No diagnostic snapshot available." },
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                color = TextPrimary,
            )
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(BorderSubtle))
            Text(
                text = "Logcat Note:\nSurfaceSyncGroup and BLASTBufferQueue messages can originate from Android HWUI/emulator compositing rather than the engine. Confirm real engine/EGL errors only using tags ASTA_ENGINE and ASTA_EGL on hardware.",
                style = MaterialTheme.typography.labelSmall.copy(lineHeight = 16.sp),
                color = TextSecondary,
            )
        }
    }
}

@Composable
private fun MetricRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceChip, RoundedCornerShape(5.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = TextPrimary,
        )
    }
}

@Composable
private fun InfoDialog(title: String, body: String, onDismiss: () -> Unit) {
    EditorModalFrame(title = title, onDismiss = onDismiss) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                color = TextPrimary,
            )
        }
    }
}

@Composable
private fun EditorModalFrame(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = SurfaceElevated,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, BorderSubtle),
            modifier = Modifier.widthIn(min = 320.dp, max = 460.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = CyanBright)
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(BorderSubtle))
                content()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Close", color = TextSecondary) }
                }
            }
        }
    }
}
