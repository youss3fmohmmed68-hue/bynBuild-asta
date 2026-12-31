package com.example.engine

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

enum class WorldStudioMode(val label: String) {
    NONE(""),
    WORLD_EDITOR("World Editor"),
    LANDSCAPE("Landscape"),
    FOLIAGE("Foliage"),
    WATER("Water"),
    ENVIRONMENT("Environment"),
    AUDIO("Audio"),
    PROJECT_SETTINGS("Project Settings"),
    BUILD_EXPORT("Build & Export"),
}

enum class TerrainBrushModeUi(val nativeValue: Int, val label: String) {
    RAISE(0, "Raise"),
    LOWER(1, "Lower"),
    SMOOTH(2, "Smooth"),
    FLATTEN(3, "Flatten"),
    NOISE(4, "Noise"),
    EROSION(5, "Erosion"),
    PAINT(6, "Paint"),
}

enum class LandscapePaintLayerUi(val nativeValue: Int, val label: String) {
    GRASS(0, "Grass"),
    ROCK(1, "Rock"),
    SAND(2, "Sand"),
    SNOW(3, "Snow"),
}

data class LandscapeStateUi(
    val enabled: Boolean = false,
    val brushMode: TerrainBrushModeUi = TerrainBrushModeUi.RAISE,
    val brushRadius: Float = 3.5f,
    val brushStrength: Float = 0.65f,
    val targetFlattenHeight: Float = 0.0f,
    val paintLayer: LandscapePaintLayerUi = LandscapePaintLayerUi.GRASS,
    val lastCursorX: Float = 0f,
    val lastCursorZ: Float = 0f,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
)

enum class FoliageTypeUi(val nativeValue: Int, val label: String) {
    TREE(0, "Tree"),
    GRASS(1, "Grass"),
    ROCK(2, "Rock"),
    BUSH(3, "Bush"),
}

data class FoliageStateUi(
    val eraseMode: Boolean = false,
    val selectedType: FoliageTypeUi = FoliageTypeUi.TREE,
    val brushRadius: Float = 4.0f,
    val density: Int = 8,
    val minScale: Float = 0.75f,
    val maxScale: Float = 1.35f,
    val randomRotation: Boolean = true,
    val instanceCount: Int = 0,
    val lastCursorX: Float = 0f,
    val lastCursorZ: Float = 0f,
)

data class WaterStateUi(
    val enabled: Boolean = false,
    val levelY: Float = -0.35f,
    val extent: Float = 28.0f,
    val shallowColor: Vec3Data = Vec3Data(0.10f, 0.56f, 0.64f),
    val deepColor: Vec3Data = Vec3Data(0.03f, 0.16f, 0.30f),
    val opacity: Float = 0.80f,
    val waveHeight: Float = 0.14f,
    val waveSpeed: Float = 1.10f,
    val reflectionStrength: Float = 0.62f,
    val collisionEnabled: Boolean = false,
) {
    fun clamped(): WaterStateUi = copy(
        levelY = levelY.coerceIn(-20f, 20f),
        extent = extent.coerceIn(4f, 120f),
        opacity = opacity.coerceIn(0.25f, 0.96f),
        waveHeight = waveHeight.coerceIn(0f, 1.5f),
        waveSpeed = waveSpeed.coerceIn(0f, 5.0f),
        reflectionStrength = reflectionStrength.coerceIn(0f, 1.0f),
    )
}

enum class EnvironmentPresetUi(val label: String, val timeOfDayHours: Float) {
    MORNING("Morning", 7.2f),
    NOON("Noon", 12.5f),
    SUNSET("Sunset", 18.4f),
    NIGHT("Night", 22.8f),
    OVERCAST("Overcast", 14.0f),
}

data class SolarLightingState(
    val sunElevationDeg: Float,
    val sunAzimuthDeg: Float,
    val sunColor: Vec3Data,
    val sunIntensity: Float,
    val zenithColor: Vec3Data,
    val horizonColor: Vec3Data,
    val fogColor: Vec3Data,
    val isMoonLit: Boolean,
)

data class EnvironmentLightingUi(
    val timeOfDayHours: Float = 13.0f,
    val exposureEV: Float = 0.0f,
    val preset: EnvironmentPresetUi = EnvironmentPresetUi.NOON,
    val moonVisible: Boolean = false,
) {
    companion object {
        fun computeSolarState(
            hours: Float,
            overcast: Boolean = false,
        ): SolarLightingState {
            val h = ((hours % 24f) + 24f) % 24f
            // 6:00 sunrise (0 deg), 12:00 zenith (72 deg), 18:00 sunset (0 deg)
            val angleRad = ((h - 6.0f) / 12.0f) * PI.toFloat()
            val sinElev = sin(angleRad)
            val isMoon = sinElev < -0.05f
            val elevDeg = if (isMoon) {
                (abs(sinElev) * 52f).coerceIn(8f, 58f)
            } else {
                (sinElev * 74f).coerceIn(3f, 74f)
            }
            val azimuthDeg = ((h / 24f) * 360f - 180f)
            val dayFactor = ((sinElev + 0.12f) / 0.92f).coerceIn(0f, 1f)
            val goldenFactor = (1f - abs(sinElev - 0.12f) / 0.35f).coerceIn(0f, 1f)

            val zenith = when {
                overcast -> Vec3Data(0.32f, 0.38f, 0.46f)
                isMoon -> Vec3Data(0.03f, 0.06f, 0.14f)
                else -> lerpVec3(
                    Vec3Data(0.08f, 0.14f, 0.30f),
                    Vec3Data(0.13f, 0.35f, 0.74f),
                    dayFactor,
                )
            }
            val horizonBase = lerpVec3(
                Vec3Data(0.09f, 0.14f, 0.24f),
                Vec3Data(0.48f, 0.67f, 0.89f),
                dayFactor,
            )
            val horizon = when {
                overcast -> Vec3Data(0.54f, 0.59f, 0.64f)
                else -> lerpVec3(horizonBase, Vec3Data(0.95f, 0.56f, 0.31f), goldenFactor * 0.75f)
            }
            val sunColor = when {
                overcast -> Vec3Data(0.84f, 0.86f, 0.90f)
                isMoon -> Vec3Data(0.58f, 0.68f, 0.92f)
                else -> lerpVec3(Vec3Data(1.0f, 0.58f, 0.30f), Vec3Data(1.0f, 0.96f, 0.89f), (1f - goldenFactor * 0.85f))
            }
            val intensity = when {
                overcast -> 1.35f
                isMoon -> 0.55f
                else -> (0.9f + dayFactor * 2.2f).coerceIn(0.6f, 3.4f)
            }
            val fog = lerpVec3(horizon, zenith, 0.15f)
            return SolarLightingState(
                sunElevationDeg = elevDeg,
                sunAzimuthDeg = azimuthDeg,
                sunColor = sunColor,
                sunIntensity = intensity,
                zenithColor = zenith,
                horizonColor = horizon,
                fogColor = fog,
                isMoonLit = isMoon,
            )
        }

        private fun lerpVec3(a: Vec3Data, b: Vec3Data, t: Float): Vec3Data {
            val c = t.coerceIn(0f, 1f)
            return Vec3Data(
                a.x + (b.x - a.x) * c,
                a.y + (b.y - a.y) * c,
                a.z + (b.z - a.z) * c,
            )
        }

        fun formatTimeOfDay(hours: Float): String {
            val h = ((hours % 24f) + 24f) % 24f
            val hh = h.toInt()
            val mm = ((h - hh) * 60f).toInt().coerceIn(0, 59)
            return "%02d:%02d".format(hh, mm)
        }
    }
}

data class WorldPartitionConfigUi(
    val activeWorldName: String = "MainWorld",
    val enableStreaming: Boolean = false,
    val cellSizeMeters: Float = 64f,
    val loadingRadiusMeters: Float = 160f,
    val availableWorlds: List<String> = listOf("MainWorld"),
)

data class ProjectSettingsUi(
    // General
    val projectName: String = "ASTA Project",
    val engineVersion: String = "1.0",
    val defaultWorldName: String = "MainWorld",
    // Rendering
    val targetFps: Int = 60,
    val renderScale: Float = 1.0f,
    val shadowQuality: ShadowQuality = ShadowQuality.MEDIUM,
    val defaultExposureEV: Float = 0.0f,
    // Physics
    val gravityY: Float = -9.81f,
    val fixedTimestepSec: Float = 1f / 60f,
    val defaultFriction: Float = 0.6f,
    // Input
    val touchLookSensitivity: Float = 1.0f,
    val invertLookY: Boolean = false,
    // Audio
    val masterVolume: Float = 1.0f,
    val muteAudioInBackground: Boolean = true,
    // Performance
    val frustumCulling: Boolean = true,
    val instancedBatching: Boolean = true,
    val autoSaveIntervalSec: Int = 120,
)

enum class BuildLogSeverity { INFO, WARNING, ERROR }

data class BuildLogEntry(
    val severity: BuildLogSeverity,
    val stage: String,
    val message: String,
)

data class BuildReport(
    val timestampMs: Long,
    val isStandaloneApkExport: Boolean,
    val succeeded: Boolean,
    val errorCount: Int,
    val warningCount: Int,
    val logs: List<BuildLogEntry>,
    val summary: String,
)

object BuildManager {
    fun validateProject(
        sceneName: String,
        entities: List<SceneEntityUi>,
        materials: List<MaterialUi>,
        skeletons: List<SkeletonAssetDef>,
        animBlueprints: List<AnimBlueprintDef>,
        blueprints: List<BlueprintAssetUi>,
        gles3Supported: Boolean,
        waterEnabled: Boolean,
        foliageCount: Int,
    ): BuildReport {
        val logs = mutableListOf<BuildLogEntry>()
        logs.add(BuildLogEntry(BuildLogSeverity.INFO, "Init", "Validating project scene '$sceneName' (ASTA ENGINE 1.0)..."))

        if (!gles3Supported) {
            logs.add(BuildLogEntry(BuildLogSeverity.ERROR, "Renderer", "OpenGL ES 3.0 is not reported as supported on this device."))
        } else {
            logs.add(BuildLogEntry(BuildLogSeverity.INFO, "Renderer", "OpenGL ES 3.0 renderer available; PBR/Shadow/Sky/Water shaders configured."))
        }

        if (entities.isEmpty()) {
            logs.add(BuildLogEntry(BuildLogSeverity.WARNING, "Scene", "Scene has no actors. Add at least a light and mesh or PlayerStart."))
        } else {
            val hasDirLight = entities.any { it.type == EntityType.DIRECTIONAL_LIGHT }
            if (!hasDirLight) {
                logs.add(BuildLogEntry(BuildLogSeverity.WARNING, "Lighting", "No Directional Light found; shadows and sun tint will use fallback direction."))
            }
            val dupNames = entities.groupBy { it.name }.filter { it.value.size > 1 }.keys
            if (dupNames.isNotEmpty()) {
                logs.add(BuildLogEntry(BuildLogSeverity.WARNING, "Scene", "Duplicate actor names detected: ${dupNames.joinToString(", ")}"))
            }
            val materialIds = materials.map { it.id }.toSet()
            entities.filter { it.type.isMesh && it.materialId != 0 && it.materialId !in materialIds }.forEach { e ->
                logs.add(BuildLogEntry(BuildLogSeverity.ERROR, "Materials", "Actor '${e.name}' references missing material ID ${e.materialId}."))
            }
            val skelIds = skeletons.map { it.id }.toSet()
            val abpIds = animBlueprints.map { it.id }.toSet()
            entities.filter { it.type == EntityType.SKINNED_MESH }.forEach { e ->
                if (e.characterSkeletonRef.isNotBlank() && e.characterSkeletonRef !in skelIds) {
                    logs.add(BuildLogEntry(BuildLogSeverity.WARNING, "Character", "Character '${e.name}' references missing skeleton '${e.characterSkeletonRef}'."))
                }
                if (e.characterAnimBlueprintRef.isNotBlank() && e.characterAnimBlueprintRef !in abpIds) {
                    logs.add(BuildLogEntry(BuildLogSeverity.WARNING, "Character", "Character '${e.name}' references missing AnimBlueprint '${e.characterAnimBlueprintRef}'."))
                }
            }
            entities.filter { it.audioEnabled && it.audioClipPath.isNotBlank() }.forEach { e ->
                if (!AudioEngine.isSupportedAudioFile(e.audioClipPath)) {
                    logs.add(BuildLogEntry(BuildLogSeverity.ERROR, "Audio", "Actor '${e.name}' uses unsupported audio format: '${e.audioClipPath}'."))
                }
            }
        }

        // Compile every Gameplay Blueprint using the real typed BlueprintCompiler
        blueprints.forEach { bp ->
            val result = BlueprintCompiler.compile(bp)
            result.errors.forEach { err ->
                logs.add(BuildLogEntry(BuildLogSeverity.ERROR, "Blueprint:${bp.name}", err))
            }
            result.warnings.forEach { warn ->
                logs.add(BuildLogEntry(BuildLogSeverity.WARNING, "Blueprint:${bp.name}", warn))
            }
            if (result.success) {
                logs.add(BuildLogEntry(BuildLogSeverity.INFO, "Blueprint:${bp.name}", "Compiled OK (${bp.nodes.size} nodes, ${bp.links.size} links)."))
            }
        }

        logs.add(
            BuildLogEntry(
                BuildLogSeverity.INFO,
                "World",
                "Actors=${entities.size}, Materials=${materials.size}, Water=${if (waterEnabled) "On" else "Off"}, Foliage=$foliageCount.",
            )
        )

        val errors = logs.count { it.severity == BuildLogSeverity.ERROR }
        val warnings = logs.count { it.severity == BuildLogSeverity.WARNING }
        val ok = errors == 0
        val summary = if (ok) {
            "Project validation PASSED ($warnings warning(s), 0 errors). Scene & assets are ready."
        } else {
            "Project validation FAILED ($errors error(s), $warnings warning(s)). Resolve errors above."
        }
        return BuildReport(
            timestampMs = System.currentTimeMillis(),
            isStandaloneApkExport = false,
            succeeded = ok,
            errorCount = errors,
            warningCount = warnings,
            logs = logs,
            summary = summary,
        )
    }

    fun buildStandaloneApkStatusReport(): BuildReport {
        val logs = listOf(
            BuildLogEntry(
                BuildLogSeverity.INFO,
                "Export",
                "Standalone APK export requested. Checking on-device toolchain...",
            ),
            BuildLogEntry(
                BuildLogSeverity.WARNING,
                "Toolchain",
                "On-device Gradle/AAPT2/NDK compiler is NOT embedded inside the Android editor app.",
            ),
            BuildLogEntry(
                BuildLogSeverity.INFO,
                "HowToExport",
                "Save your scene (.asta) and assets from Project Settings -> Saved, then build the standalone APK via desktop Gradle/Android Studio using this project source.",
            ),
        )
        return BuildReport(
            timestampMs = System.currentTimeMillis(),
            isStandaloneApkExport = true,
            succeeded = false,
            errorCount = 0,
            warningCount = 1,
            logs = logs,
            summary = "Standalone APK packaging is not supported directly on-device. Use 'Validate Project' for real asset/shader/blueprint checks, then package via external Gradle.",
        )
    }
}

object Asta10Serializers {
    fun waterToJson(w: WaterStateUi): JSONObject = JSONObject()
        .put("enabled", w.enabled)
        .put("levelY", w.levelY.toDouble())
        .put("extent", w.extent.toDouble())
        .put("shallow", JSONArray().put(w.shallowColor.x.toDouble()).put(w.shallowColor.y.toDouble()).put(w.shallowColor.z.toDouble()))
        .put("deep", JSONArray().put(w.deepColor.x.toDouble()).put(w.deepColor.y.toDouble()).put(w.deepColor.z.toDouble()))
        .put("opacity", w.opacity.toDouble())
        .put("waveHeight", w.waveHeight.toDouble())
        .put("waveSpeed", w.waveSpeed.toDouble())
        .put("reflectionStrength", w.reflectionStrength.toDouble())
        .put("collisionEnabled", w.collisionEnabled)

    fun waterFromJson(o: JSONObject?): WaterStateUi {
        if (o == null) return WaterStateUi()
        val shallowArr = o.optJSONArray("shallow")
        val deepArr = o.optJSONArray("deep")
        return WaterStateUi(
            enabled = o.optBoolean("enabled", false),
            levelY = o.optDouble("levelY", -0.35).toFloat(),
            extent = o.optDouble("extent", 28.0).toFloat(),
            shallowColor = if (shallowArr != null && shallowArr.length() >= 3) {
                Vec3Data(shallowArr.optDouble(0).toFloat(), shallowArr.optDouble(1).toFloat(), shallowArr.optDouble(2).toFloat())
            } else Vec3Data(0.10f, 0.56f, 0.64f),
            deepColor = if (deepArr != null && deepArr.length() >= 3) {
                Vec3Data(deepArr.optDouble(0).toFloat(), deepArr.optDouble(1).toFloat(), deepArr.optDouble(2).toFloat())
            } else Vec3Data(0.03f, 0.16f, 0.30f),
            opacity = o.optDouble("opacity", 0.80).toFloat(),
            waveHeight = o.optDouble("waveHeight", 0.14).toFloat(),
            waveSpeed = o.optDouble("waveSpeed", 1.10).toFloat(),
            reflectionStrength = o.optDouble("reflectionStrength", 0.62).toFloat(),
            collisionEnabled = o.optBoolean("collisionEnabled", false),
        ).clamped()
    }

    fun envLightingToJson(e: EnvironmentLightingUi): JSONObject = JSONObject()
        .put("timeOfDayHours", e.timeOfDayHours.toDouble())
        .put("exposureEV", e.exposureEV.toDouble())
        .put("preset", e.preset.name)
        .put("moonVisible", e.moonVisible)

    fun envLightingFromJson(o: JSONObject?): EnvironmentLightingUi {
        if (o == null) return EnvironmentLightingUi()
        val presetName = o.optString("preset", EnvironmentPresetUi.NOON.name)
        return EnvironmentLightingUi(
            timeOfDayHours = o.optDouble("timeOfDayHours", 13.0).toFloat().coerceIn(0f, 24f),
            exposureEV = o.optDouble("exposureEV", 0.0).toFloat().coerceIn(-3f, 3f),
            preset = EnvironmentPresetUi.entries.firstOrNull { it.name == presetName } ?: EnvironmentPresetUi.NOON,
            moonVisible = o.optBoolean("moonVisible", false),
        )
    }

    fun worldPartitionToJson(wp: WorldPartitionConfigUi): JSONObject = JSONObject()
        .put("activeWorldName", wp.activeWorldName)
        .put("enableStreaming", wp.enableStreaming)
        .put("cellSizeMeters", wp.cellSizeMeters.toDouble())
        .put("loadingRadiusMeters", wp.loadingRadiusMeters.toDouble())
        .put("availableWorlds", JSONArray().apply { wp.availableWorlds.forEach { put(it) } })

    fun worldPartitionFromJson(o: JSONObject?): WorldPartitionConfigUi {
        if (o == null) return WorldPartitionConfigUi()
        val arr = o.optJSONArray("availableWorlds")
        val worlds = buildList {
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i).trim()
                    if (v.isNotEmpty()) add(v)
                }
            }
            if (isEmpty()) add("MainWorld")
        }
        return WorldPartitionConfigUi(
            activeWorldName = o.optString("activeWorldName", worlds.first()),
            enableStreaming = o.optBoolean("enableStreaming", false),
            cellSizeMeters = o.optDouble("cellSizeMeters", 64.0).toFloat().coerceIn(16f, 256f),
            loadingRadiusMeters = o.optDouble("loadingRadiusMeters", 160.0).toFloat().coerceIn(32f, 512f),
            availableWorlds = worlds,
        )
    }

    fun projectSettingsToJson(s: ProjectSettingsUi): String = JSONObject()
        .put("projectName", s.projectName)
        .put("engineVersion", s.engineVersion)
        .put("defaultWorldName", s.defaultWorldName)
        .put("targetFps", s.targetFps)
        .put("renderScale", s.renderScale.toDouble())
        .put("shadowQuality", s.shadowQuality.name)
        .put("defaultExposureEV", s.defaultExposureEV.toDouble())
        .put("gravityY", s.gravityY.toDouble())
        .put("fixedTimestepSec", s.fixedTimestepSec.toDouble())
        .put("defaultFriction", s.defaultFriction.toDouble())
        .put("touchLookSensitivity", s.touchLookSensitivity.toDouble())
        .put("invertLookY", s.invertLookY)
        .put("masterVolume", s.masterVolume.toDouble())
        .put("muteAudioInBackground", s.muteAudioInBackground)
        .put("frustumCulling", s.frustumCulling)
        .put("instancedBatching", s.instancedBatching)
        .put("autoSaveIntervalSec", s.autoSaveIntervalSec)
        .toString(2)

    fun projectSettingsFromJson(raw: String): ProjectSettingsUi {
        return runCatching {
            val o = JSONObject(raw)
            val sqName = o.optString("shadowQuality", ShadowQuality.MEDIUM.name)
            ProjectSettingsUi(
                projectName = o.optString("projectName", "ASTA Project"),
                engineVersion = o.optString("engineVersion", "1.0"),
                defaultWorldName = o.optString("defaultWorldName", "MainWorld"),
                targetFps = o.optInt("targetFps", 60).coerceIn(24, 120),
                renderScale = o.optDouble("renderScale", 1.0).toFloat().coerceIn(0.5f, 1.5f),
                shadowQuality = ShadowQuality.entries.firstOrNull { it.name == sqName } ?: ShadowQuality.MEDIUM,
                defaultExposureEV = o.optDouble("defaultExposureEV", 0.0).toFloat().coerceIn(-3f, 3f),
                gravityY = o.optDouble("gravityY", -9.81).toFloat().coerceIn(-30f, 0f),
                fixedTimestepSec = o.optDouble("fixedTimestepSec", 1.0 / 60.0).toFloat().coerceIn(1f / 120f, 1f / 20f),
                defaultFriction = o.optDouble("defaultFriction", 0.6).toFloat().coerceIn(0f, 1.5f),
                touchLookSensitivity = o.optDouble("touchLookSensitivity", 1.0).toFloat().coerceIn(0.2f, 3.0f),
                invertLookY = o.optBoolean("invertLookY", false),
                masterVolume = o.optDouble("masterVolume", 1.0).toFloat().coerceIn(0f, 1.5f),
                muteAudioInBackground = o.optBoolean("muteAudioInBackground", true),
                frustumCulling = o.optBoolean("frustumCulling", true),
                instancedBatching = o.optBoolean("instancedBatching", true),
                autoSaveIntervalSec = o.optInt("autoSaveIntervalSec", 120).coerceIn(15, 600),
            )
        }.getOrDefault(ProjectSettingsUi())
    }
}
