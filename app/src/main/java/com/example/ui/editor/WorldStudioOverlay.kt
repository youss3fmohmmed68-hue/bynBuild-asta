package com.example.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Forest
import androidx.compose.material.icons.outlined.Landscape
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material.icons.outlined.Water
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import com.example.engine.BuildLogSeverity
import com.example.engine.EditorUiState
import com.example.engine.EnvironmentLightingUi
import com.example.engine.EnvironmentPresetUi
import com.example.engine.FoliageTypeUi
import com.example.engine.LandscapePaintLayerUi
import com.example.engine.ShadowQuality
import com.example.engine.TerrainBrushModeUi
import com.example.engine.WorldStudioMode
import com.example.ui.EditorViewModel
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.EditorBarBg
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusLive
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.UeAddGreen

private val StudioPanelBg = Color(0xEC1A1D24)
private val UeActiveBlue = Color(0xFF0070E0)

/**
 * Full-screen Unreal-inspired ASTA 1.0 World & Systems overlay.
 * Keeps the center viewport open so users see live GLES 3.0 updates for Landscape, Foliage, Water,
 * Time-of-Day/Exposure, Audio, World Partition, Project Settings, and Build Validation.
 */
@Composable
fun WorldStudioOverlay(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    modifier: Modifier = Modifier,
) {
    BackHandler { viewModel.closeWorldStudio() }

    val mode = uiState.worldStudioMode
    val isFullPanel = mode == WorldStudioMode.PROJECT_SETTINGS || mode == WorldStudioMode.BUILD_EXPORT

    Box(modifier = modifier.fillMaxSize()) {
        // Top Header Navigation Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .background(EditorBarBg.copy(alpha = 0.96f))
                .padding(horizontal = 8.dp)
                .align(Alignment.TopCenter),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = Color(0xFF282D38),
                border = BorderStroke(1.dp, BorderHairline),
                modifier = Modifier
                    .height(32.dp)
                    .clickable { viewModel.closeWorldStudio() }
                    .testTag("world_studio_back_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary, modifier = Modifier.size(15.dp))
                    Text("Editor", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WorldStudioMode.entries.filter { it != WorldStudioMode.NONE }.forEach { tab ->
                    val active = tab == mode
                    val icon = when (tab) {
                        WorldStudioMode.WORLD_EDITOR -> Icons.Outlined.Public
                        WorldStudioMode.LANDSCAPE -> Icons.Outlined.Landscape
                        WorldStudioMode.FOLIAGE -> Icons.Outlined.Forest
                        WorldStudioMode.WATER -> Icons.Outlined.Water
                        WorldStudioMode.ENVIRONMENT -> Icons.Outlined.WbSunny
                        WorldStudioMode.AUDIO -> Icons.Outlined.VolumeUp
                        WorldStudioMode.PROJECT_SETTINGS -> Icons.Outlined.Settings
                        WorldStudioMode.BUILD_EXPORT -> Icons.Outlined.Build
                        WorldStudioMode.NONE -> Icons.Outlined.Public
                    }
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = if (active) UeActiveBlue.copy(alpha = 0.28f) else Color(0xFF232730),
                        border = BorderStroke(1.dp, if (active) UeActiveBlue else BorderHairline),
                        modifier = Modifier
                            .height(30.dp)
                            .clickable { viewModel.openWorldStudio(tab) }
                            .testTag("world_tab_${tab.name.lowercase()}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(icon, contentDescription = null, tint = if (active) Color.White else TextSecondary, modifier = Modifier.size(14.dp))
                            Text(
                                tab.label,
                                color = if (active) Color.White else TextSecondary,
                                fontSize = 10.5.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        // Right docked tool panel OR centered wide modal for Settings / Build
        if (isFullPanel) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = StudioPanelBg,
                border = BorderStroke(1.dp, BorderHairline),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(top = 52.dp, bottom = 16.dp, start = 16.dp, end = 16.dp)
                    .widthIn(max = 700.dp)
                    .fillMaxWidth()
                    .fillMaxHeight(0.86f),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    when (mode) {
                        WorldStudioMode.PROJECT_SETTINGS -> ProjectSettingsPanel(uiState, viewModel)
                        WorldStudioMode.BUILD_EXPORT -> BuildExportPanel(uiState, viewModel)
                        else -> Unit
                    }
                }
            }
        } else {
            Surface(
                shape = RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp),
                color = StudioPanelBg,
                border = BorderStroke(1.dp, BorderHairline),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(top = 48.dp, bottom = 8.dp, end = 4.dp)
                    .width(292.dp)
                    .fillMaxHeight(0.88f),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    when (mode) {
                        WorldStudioMode.WORLD_EDITOR -> WorldEditorPanel(uiState, viewModel)
                        WorldStudioMode.LANDSCAPE -> LandscapeEditorPanel(uiState, viewModel)
                        WorldStudioMode.FOLIAGE -> FoliageEditorPanel(uiState, viewModel)
                        WorldStudioMode.WATER -> WaterEditorPanel(uiState, viewModel)
                        WorldStudioMode.ENVIRONMENT -> EnvironmentLightingPanel(uiState, viewModel)
                        WorldStudioMode.AUDIO -> AudioMixerPanel(uiState, viewModel)
                        else -> Unit
                    }
                }
            }

            // Live mini telemetry badge bottom-left
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = StudioPanelBg,
                border = BorderStroke(1.dp, BorderHairline),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp),
            ) {
                Text(
                    text = "FPS %.0f  |  Actors %d  |  Foliage %d  |  Water %s  |  EV %+.1f".format(
                        uiState.telemetry.fps,
                        uiState.entities.size,
                        uiState.foliageState.instanceCount,
                        if (uiState.waterState.enabled) "ON" else "OFF",
                        uiState.envLighting.exposureEV,
                    ),
                    color = TextSecondary,
                    fontSize = 10.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
    }
}

@Composable
private fun PanelHeader(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = TextMuted, fontSize = 10.5.sp)
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = TextSecondary, fontSize = 11.sp)
            Text(valueText, color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
        Slider(value = value.coerceIn(range.start, range.endInclusive), onValueChange = onChange, valueRange = range)
    }
}

@Composable
private fun WorldEditorPanel(uiState: EditorUiState, viewModel: EditorViewModel) {
    val wp = uiState.worldPartition
    var newWorldName by remember { mutableStateOf("") }

    PanelHeader("World Editor", "Multi-world & streaming configuration (v10)")
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("World Partition Streaming", color = TextPrimary, fontSize = 11.5.sp)
        Switch(
            checked = wp.enableStreaming,
            onCheckedChange = { v -> viewModel.updateWorldPartition { it.copy(enableStreaming = v) } },
        )
    }
    LabeledSlider("Cell Size (m)", "%.0f m".format(wp.cellSizeMeters), wp.cellSizeMeters, 16f..256f) { v ->
        viewModel.updateWorldPartition { it.copy(cellSizeMeters = v) }
    }
    LabeledSlider("Loading Radius (m)", "%.0f m".format(wp.loadingRadiusMeters), wp.loadingRadiusMeters, 32f..512f) { v ->
        viewModel.updateWorldPartition { it.copy(loadingRadiusMeters = v) }
    }
    Spacer(Modifier.height(4.dp))
    Text("Worlds", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    wp.availableWorlds.forEach { wName ->
        val active = wName == wp.activeWorldName
        Surface(
            shape = RoundedCornerShape(4.dp),
            color = if (active) UeActiveBlue.copy(alpha = 0.25f) else Color(0xFF232730),
            border = BorderStroke(1.dp, if (active) UeActiveBlue else BorderHairline),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { viewModel.switchWorld(wName) },
        ) {
            Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(wName, color = TextPrimary, fontSize = 11.5.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                if (active) Text("Active", color = UeActiveBlue, fontSize = 10.sp)
            }
        }
    }
    OutlinedTextField(
        value = newWorldName,
        onValueChange = { newWorldName = it },
        label = { Text("New World Name", fontSize = 10.5.sp) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Button(
        onClick = {
            viewModel.createNewWorld(newWorldName)
            newWorldName = ""
        },
        modifier = Modifier.fillMaxWidth().testTag("create_world_button"),
        colors = ButtonDefaults.buttonColors(containerColor = UeAddGreen),
    ) {
        Text("Create & Save World", fontSize = 11.5.sp)
    }
}

@Composable
private fun LandscapeEditorPanel(uiState: EditorUiState, viewModel: EditorViewModel) {
    val ls = uiState.landscapeState
    PanelHeader("Landscape Editor", "Real C++ heightmap sculpt, splat paint & undo/redo")

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Enable Landscape", color = TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
        Switch(checked = ls.enabled || uiState.terrainEnabled, onCheckedChange = { viewModel.setLandscapeEnabled(it) })
    }

    Text("Brush Mode", color = TextSecondary, fontSize = 11.sp)
    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        TerrainBrushModeUi.entries.forEach { m ->
            val active = ls.brushMode == m
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = if (active) UeActiveBlue.copy(alpha = 0.3f) else Color(0xFF232730),
                border = BorderStroke(1.dp, if (active) UeActiveBlue else BorderHairline),
                modifier = Modifier.clickable { viewModel.updateLandscapeState { it.copy(brushMode = m) } },
            ) {
                Text(m.label, color = if (active) Color.White else TextSecondary, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
            }
        }
    }

    if (ls.brushMode == TerrainBrushModeUi.PAINT) {
        Text("Paint Layer", color = TextSecondary, fontSize = 11.sp)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            LandscapePaintLayerUi.entries.forEach { layer ->
                val active = ls.paintLayer == layer
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = if (active) UeAddGreen.copy(alpha = 0.3f) else Color(0xFF232730),
                    border = BorderStroke(1.dp, if (active) UeAddGreen else BorderHairline),
                    modifier = Modifier.weight(1f).clickable { viewModel.updateLandscapeState { it.copy(paintLayer = layer) } },
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 6.dp)) {
                        Text(layer.label, color = if (active) Color.White else TextSecondary, fontSize = 10.sp)
                    }
                }
            }
        }
    }

    LabeledSlider("Brush Size", "%.1f m".format(ls.brushRadius), ls.brushRadius, 1f..14f) { v ->
        viewModel.updateLandscapeState { it.copy(brushRadius = v) }
    }
    LabeledSlider("Brush Strength", "%.2f".format(ls.brushStrength), ls.brushStrength, 0.05f..2.0f) { v ->
        viewModel.updateLandscapeState { it.copy(brushStrength = v) }
    }
    LabeledSlider("Cursor X", "%.1f m".format(ls.lastCursorX), ls.lastCursorX, -22f..22f) { v ->
        viewModel.updateLandscapeState { it.copy(lastCursorX = v) }
    }
    LabeledSlider("Cursor Z", "%.1f m".format(ls.lastCursorZ), ls.lastCursorZ, -22f..22f) { v ->
        viewModel.updateLandscapeState { it.copy(lastCursorZ = v) }
    }
    if (ls.brushMode == TerrainBrushModeUi.FLATTEN) {
        LabeledSlider("Target Height", "%.1f m".format(ls.targetFlattenHeight), ls.targetFlattenHeight, -6f..8f) { v ->
            viewModel.updateLandscapeState { it.copy(targetFlattenHeight = v) }
        }
    }

    Button(
        onClick = { viewModel.applyTerrainBrush() },
        modifier = Modifier.fillMaxWidth().testTag("apply_landscape_brush"),
    ) {
        Text("Apply ${ls.brushMode.label} Stroke", fontSize = 11.5.sp)
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(onClick = { viewModel.terrainUndo() }, modifier = Modifier.weight(1f)) { Text("Undo", fontSize = 11.sp) }
        OutlinedButton(onClick = { viewModel.terrainRedo() }, modifier = Modifier.weight(1f)) { Text("Redo", fontSize = 11.sp) }
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(onClick = { viewModel.flattenTerrain(0f) }, modifier = Modifier.weight(1f)) { Text("Flatten 0", fontSize = 10.5.sp) }
        OutlinedButton(onClick = { viewModel.resetTerrainProcedural() }, modifier = Modifier.weight(1f)) { Text("Procedural", fontSize = 10.5.sp) }
    }
    OutlinedButton(onClick = { viewModel.saveLandscapeAsset() }, modifier = Modifier.fillMaxWidth()) {
        Text("Save Heightmap CSV", fontSize = 11.sp)
    }
}

@Composable
private fun FoliageEditorPanel(uiState: EditorUiState, viewModel: EditorViewModel) {
    val fs = uiState.foliageState
    PanelHeader("Foliage Editor", "Scatter instanced meshes snapped to terrain (${fs.instanceCount} placed)")

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(
            shape = RoundedCornerShape(4.dp),
            color = if (!fs.eraseMode) UeAddGreen.copy(alpha = 0.28f) else Color(0xFF232730),
            border = BorderStroke(1.dp, if (!fs.eraseMode) UeAddGreen else BorderHairline),
            modifier = Modifier.weight(1f).clickable { viewModel.updateFoliageState { it.copy(eraseMode = false) } },
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 7.dp)) {
                Text("Paint", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Surface(
            shape = RoundedCornerShape(4.dp),
            color = if (fs.eraseMode) StatusDanger.copy(alpha = 0.28f) else Color(0xFF232730),
            border = BorderStroke(1.dp, if (fs.eraseMode) StatusDanger else BorderHairline),
            modifier = Modifier.weight(1f).clickable { viewModel.updateFoliageState { it.copy(eraseMode = true) } },
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 7.dp)) {
                Text("Erase", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }

    Text("Foliage Type", color = TextSecondary, fontSize = 11.sp)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        FoliageTypeUi.entries.forEach { t ->
            val active = fs.selectedType == t
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = if (active) UeActiveBlue.copy(alpha = 0.3f) else Color(0xFF232730),
                border = BorderStroke(1.dp, if (active) UeActiveBlue else BorderHairline),
                modifier = Modifier.weight(1f).clickable { viewModel.updateFoliageState { it.copy(selectedType = t) } },
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 6.dp)) {
                    Text(t.label, color = if (active) Color.White else TextSecondary, fontSize = 10.sp)
                }
            }
        }
    }

    LabeledSlider("Brush Radius", "%.1f m".format(fs.brushRadius), fs.brushRadius, 1f..16f) { v ->
        viewModel.updateFoliageState { it.copy(brushRadius = v) }
    }
    LabeledSlider("Density", "${fs.density} / stroke", fs.density.toFloat(), 1f..40f) { v ->
        viewModel.updateFoliageState { it.copy(density = v.toInt()) }
    }
    LabeledSlider("Cursor X", "%.1f m".format(fs.lastCursorX), fs.lastCursorX, -22f..22f) { v ->
        viewModel.updateFoliageState { it.copy(lastCursorX = v) }
    }
    LabeledSlider("Cursor Z", "%.1f m".format(fs.lastCursorZ), fs.lastCursorZ, -22f..22f) { v ->
        viewModel.updateFoliageState { it.copy(lastCursorZ = v) }
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Random Rotation", color = TextPrimary, fontSize = 11.sp)
        Switch(checked = fs.randomRotation, onCheckedChange = { v -> viewModel.updateFoliageState { it.copy(randomRotation = v) } })
    }
    Button(
        onClick = { viewModel.paintFoliageBrush() },
        modifier = Modifier.fillMaxWidth().testTag("apply_foliage_brush"),
    ) {
        Text(if (fs.eraseMode) "Erase Foliage Here" else "Scatter ${fs.selectedType.label}", fontSize = 11.5.sp)
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(onClick = { viewModel.saveFoliageAsset() }, modifier = Modifier.weight(1f)) { Text("Save CSV", fontSize = 10.5.sp) }
        OutlinedButton(onClick = { viewModel.clearAllFoliage() }, modifier = Modifier.weight(1f)) { Text("Clear All", fontSize = 10.5.sp) }
    }
}

@Composable
private fun WaterEditorPanel(uiState: EditorUiState, viewModel: EditorViewModel) {
    val w = uiState.waterState
    PanelHeader("Water System", "Animated GLSL ES 3.0 plane with sky-horizon Fresnel blend (no SSR/raytracing)")

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Enable Water Plane", color = TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
        Switch(checked = w.enabled, onCheckedChange = { v -> viewModel.updateWaterSettings { it.copy(enabled = v) } })
    }
    LabeledSlider("Water Level Y", "%.2f m".format(w.levelY), w.levelY, -8f..8f) { v ->
        viewModel.updateWaterSettings { it.copy(levelY = v) }
    }
    LabeledSlider("Extent", "%.0f m".format(w.extent), w.extent, 8f..96f) { v ->
        viewModel.updateWaterSettings { it.copy(extent = v) }
    }
    LabeledSlider("Opacity", "%.2f".format(w.opacity), w.opacity, 0.25f..0.96f) { v ->
        viewModel.updateWaterSettings { it.copy(opacity = v) }
    }
    LabeledSlider("Wave Height", "%.2f m".format(w.waveHeight), w.waveHeight, 0f..0.9f) { v ->
        viewModel.updateWaterSettings { it.copy(waveHeight = v) }
    }
    LabeledSlider("Wave Speed", "%.2fx".format(w.waveSpeed), w.waveSpeed, 0f..4.0f) { v ->
        viewModel.updateWaterSettings { it.copy(waveSpeed = v) }
    }
    LabeledSlider("Sky Fresnel Blend", "%.2f".format(w.reflectionStrength), w.reflectionStrength, 0f..1.0f) { v ->
        viewModel.updateWaterSettings { it.copy(reflectionStrength = v) }
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Buoyancy / Collision Flag", color = TextPrimary, fontSize = 11.sp)
        Switch(checked = w.collisionEnabled, onCheckedChange = { v -> viewModel.updateWaterSettings { it.copy(collisionEnabled = v) } })
    }
}

@Composable
private fun EnvironmentLightingPanel(uiState: EditorUiState, viewModel: EditorViewModel) {
    val env = uiState.envLighting
    PanelHeader("Lighting & Environment", "Drives live sun direction, sky atmosphere, fog & exposure EV")

    Text("Presets", color = TextSecondary, fontSize = 11.sp)
    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        EnvironmentPresetUi.entries.forEach { preset ->
            val active = env.preset == preset
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = if (active) UeActiveBlue.copy(alpha = 0.3f) else Color(0xFF232730),
                border = BorderStroke(1.dp, if (active) UeActiveBlue else BorderHairline),
                modifier = Modifier.clickable { viewModel.applyEnvironmentPreset(preset) },
            ) {
                Text(preset.label, color = if (active) Color.White else TextSecondary, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
            }
        }
    }

    LabeledSlider(
        "Time of Day",
        EnvironmentLightingUi.formatTimeOfDay(env.timeOfDayHours) + if (env.moonVisible) " (Moon)" else " (Sun)",
        env.timeOfDayHours,
        0f..24f,
    ) { h -> viewModel.setTimeOfDay(h) }

    LabeledSlider("Exposure (EV)", "%+.2f EV".format(env.exposureEV), env.exposureEV, -3f..3f) { ev ->
        viewModel.setExposureEV(ev)
    }

    Text("Shadow Map Quality", color = TextSecondary, fontSize = 11.sp)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        ShadowQuality.entries.forEach { q ->
            val active = uiState.shadowQuality == q
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = if (active) UeActiveBlue.copy(alpha = 0.3f) else Color(0xFF232730),
                border = BorderStroke(1.dp, if (active) UeActiveBlue else BorderHairline),
                modifier = Modifier.weight(1f).clickable { viewModel.setShadowQuality(q) },
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 6.dp)) {
                    Text(q.label, color = if (active) Color.White else TextSecondary, fontSize = 10.sp)
                }
            }
        }
    }

    Text(
        "Note: Real-time PBR + PCF shadows + SkyAtmosphere + VolumetricCloud + HeightFog. Dynamic ray-traced GI is not enabled.",
        color = TextMuted,
        fontSize = 9.5.sp,
    )
}

@Composable
private fun AudioMixerPanel(uiState: EditorUiState, viewModel: EditorViewModel) {
    PanelHeader("Audio System", "Android MediaPlayer playback & 3D spatial attenuation")

    LabeledSlider("Master Volume", "${(uiState.audioMasterVolume * 100).toInt()}%", uiState.audioMasterVolume, 0f..1.5f) { v ->
        viewModel.setAudioMasterVolume(v)
    }
    OutlinedButton(onClick = { viewModel.stopAllAudio() }, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Outlined.Stop, contentDescription = null, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(6.dp))
        Text("Stop All Active Sources (${uiState.activeAudioSourceIds.size})", fontSize = 11.sp)
    }

    Text("Audio Actors", color = TextSecondary, fontSize = 11.sp)
    val audioActors = uiState.entities.filter { it.audioEnabled }
    if (audioActors.isEmpty()) {
        Text("No actors have an Audio component enabled yet. Add one in Details -> + Add Component -> Audio.", color = TextMuted, fontSize = 10.5.sp)
    } else {
        audioActors.forEach { actor ->
            val playing = actor.id.toString() in uiState.activeAudioSourceIds
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = Color(0xFF232730),
                border = BorderStroke(1.dp, BorderHairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(actor.name, color = TextPrimary, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(actor.audioClipPath.substringAfterLast('/'), color = TextMuted, fontSize = 9.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = if (playing) StatusDanger.copy(alpha = 0.28f) else UeAddGreen.copy(alpha = 0.28f),
                        modifier = Modifier.clickable {
                            if (playing) {
                                viewModel.stopAudioClip(actor.id.toString())
                            } else {
                                viewModel.playAudioClip(
                                    sourceId = actor.id.toString(),
                                    clipPath = actor.audioClipPath,
                                    volume = actor.audioVolume,
                                    loop = actor.audioLoop,
                                    spatial3D = actor.audioSpatial3D,
                                )
                            }
                        },
                    ) {
                        Icon(
                            if (playing) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                            contentDescription = if (playing) "Stop" else "Play",
                            tint = Color.White,
                            modifier = Modifier.padding(6.dp).size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProjectSettingsPanel(uiState: EditorUiState, viewModel: EditorViewModel) {
    val ps = uiState.projectSettings
    PanelHeader("Project Settings", "Saved locally under Saved/Config/project_settings.json")

    Text("General", color = UeActiveBlue, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    OutlinedTextField(
        value = ps.projectName,
        onValueChange = { v -> viewModel.updateProjectSettings { it.copy(projectName = v) } },
        label = { Text("Project Name", fontSize = 11.sp) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )

    Text("Rendering & Performance", color = UeActiveBlue, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    LabeledSlider("Target FPS", "${ps.targetFps} FPS", ps.targetFps.toFloat(), 24f..120f) { v ->
        viewModel.updateProjectSettings { it.copy(targetFps = v.toInt()) }
    }
    LabeledSlider("Default Exposure (EV)", "%+.2f EV".format(ps.defaultExposureEV), ps.defaultExposureEV, -3f..3f) { v ->
        viewModel.updateProjectSettings { it.copy(defaultExposureEV = v) }
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Frustum Culling", color = TextPrimary, fontSize = 11.5.sp)
        Switch(checked = ps.frustumCulling, onCheckedChange = { v -> viewModel.updateProjectSettings { it.copy(frustumCulling = v) } })
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Instanced Batching", color = TextPrimary, fontSize = 11.5.sp)
        Switch(checked = ps.instancedBatching, onCheckedChange = { v -> viewModel.updateProjectSettings { it.copy(instancedBatching = v) } })
    }

    Text("Physics & Input", color = UeActiveBlue, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    LabeledSlider("Gravity Y", "%.2f m/s²".format(ps.gravityY), ps.gravityY, -25f..0f) { v ->
        viewModel.updateProjectSettings { it.copy(gravityY = v) }
    }
    LabeledSlider("Touch Look Sensitivity", "%.2fx".format(ps.touchLookSensitivity), ps.touchLookSensitivity, 0.25f..2.5f) { v ->
        viewModel.updateProjectSettings { it.copy(touchLookSensitivity = v) }
    }
    LabeledSlider("Master Audio Volume", "${(ps.masterVolume * 100).toInt()}%", ps.masterVolume, 0f..1.5f) { v ->
        viewModel.updateProjectSettings { it.copy(masterVolume = v) }
    }
}

@Composable
private fun BuildExportPanel(uiState: EditorUiState, viewModel: EditorViewModel) {
    PanelHeader("Build & Export", "Validate real project assets/blueprints or view standalone APK status")

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = { viewModel.runBuildProjectValidation() },
            modifier = Modifier.weight(1f).testTag("run_build_validation_button"),
            colors = ButtonDefaults.buttonColors(containerColor = UeAddGreen),
        ) {
            Text("Validate Project & Assets", fontSize = 11.5.sp)
        }
        OutlinedButton(
            onClick = { viewModel.requestStandaloneGameExport() },
            modifier = Modifier.weight(1f).testTag("standalone_apk_status_button"),
        ) {
            Text("Standalone APK Info", fontSize = 11.5.sp)
        }
    }

    val report = uiState.lastBuildReport
    if (report != null) {
        val statusColor = when {
            report.isStandaloneApkExport -> Color(0xFFFFB74D)
            report.succeeded -> StatusLive
            else -> StatusDanger
        }
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = statusColor.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, statusColor),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (report.succeeded) Icons.Outlined.CheckCircle else Icons.Outlined.Warning,
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(18.dp),
                )
                Text(report.summary, color = TextPrimary, fontSize = 11.sp)
            }
        }
        report.logs.forEach { entry ->
            val col = when (entry.severity) {
                BuildLogSeverity.ERROR -> StatusDanger
                BuildLogSeverity.WARNING -> Color(0xFFFFB74D)
                BuildLogSeverity.INFO -> TextSecondary
            }
            Text("[${entry.severity.name}] ${entry.stage}: ${entry.message}", color = col, fontSize = 10.5.sp)
        }
    } else {
        Text(
            "Run 'Validate Project & Assets' to verify OpenGL ES 3.0 shaders, actor references, audio formats, and compile every Gameplay Blueprint.",
            color = TextMuted,
            fontSize = 11.sp,
        )
    }
}
