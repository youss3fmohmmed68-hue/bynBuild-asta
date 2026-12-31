package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.engine.AnimBlueprintDef
import com.example.engine.Asta10Serializers
import com.example.engine.AudioEngine
import com.example.engine.BlueprintActionCommand
import com.example.engine.BlueprintAssetUi
import com.example.engine.BlueprintCompiler
import com.example.engine.BlueprintLinkUi
import com.example.engine.BlueprintNodeType
import com.example.engine.BlueprintNodeUi
import com.example.engine.BlueprintPinType
import com.example.engine.BlueprintRuntime
import com.example.engine.BlueprintSerializer
import com.example.engine.BlueprintVariableUi
import com.example.engine.BuildManager
import com.example.engine.ContentBrowserRepository
import com.example.engine.EntityType
import com.example.engine.EnvironmentLightingUi
import com.example.engine.EnvironmentPresetUi
import com.example.engine.MaterialUi
import com.example.engine.ProjectSettingsUi
import com.example.engine.SceneEntityUi
import com.example.engine.SceneSerializer
import com.example.engine.ShadowQuality
import com.example.engine.SkeletonAssetDef
import com.example.engine.Vec3Data
import com.example.engine.EditorDialogType
import com.example.engine.WaterStateUi
import com.example.engine.WorldPartitionConfigUi
import com.example.ui.EditorViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Asta10FullEngineTest {

    @Test
    fun sceneSerializerV10_roundTripsWaterLightingWorldPartitionAndCsv() {
        val entities = listOf(
            SceneEntityUi(id = 1, parentId = 0, name = "Sun", type = EntityType.DIRECTIONAL_LIGHT),
            SceneEntityUi(id = 2, parentId = 0, name = "HeroCube", type = EntityType.CUBE),
        )
        val mats = listOf(MaterialUi(id = 1, name = "Mat_Default"))
        val water = WaterStateUi(
            enabled = true,
            levelY = -0.8f,
            extent = 42f,
            opacity = 0.72f,
            waveHeight = 0.28f,
            waveSpeed = 1.6f,
            reflectionStrength = 0.85f,
            collisionEnabled = true,
        )
        val lighting = EnvironmentLightingUi(
            timeOfDayHours = 18.2f,
            exposureEV = 0.75f,
            preset = EnvironmentPresetUi.SUNSET,
            moonVisible = false,
        )
        val wp = WorldPartitionConfigUi(
            activeWorldName = "IslandWorld",
            enableStreaming = true,
            cellSizeMeters = 96f,
            loadingRadiusMeters = 220f,
            availableWorlds = listOf("MainWorld", "IslandWorld"),
        )
        val json = SceneSerializer.toJson(
            sceneName = "IslandWorld",
            entities = entities,
            materials = mats,
            ambientColor = Vec3Data(0.5f, 0.6f, 0.8f),
            ambientIntensity = 0.7f,
            shadowQuality = ShadowQuality.HIGH,
            waterState = water,
            envLighting = lighting,
            worldPartition = wp,
            landscapeEnabled = true,
            landscapeCsv = "0.0,0.5,1.0",
            foliageCsv = "0,1.0,0.5,2.0,45.0,1.1",
        )
        assertTrue(json.contains("\"version\": 10"))
        val loaded = SceneSerializer.fromJson(json)
        assertNotNull(loaded)
        loaded!!
        assertEquals(10, loaded.schemaVersion)
        assertTrue(loaded.waterState.enabled)
        assertEquals(-0.8f, loaded.waterState.levelY, 0.001f)
        assertEquals(42f, loaded.waterState.extent, 0.001f)
        assertEquals(18.2f, loaded.envLighting.timeOfDayHours, 0.001f)
        assertEquals(0.75f, loaded.envLighting.exposureEV, 0.001f)
        assertEquals(EnvironmentPresetUi.SUNSET, loaded.envLighting.preset)
        assertTrue(loaded.worldPartition.enableStreaming)
        assertEquals("IslandWorld", loaded.worldPartition.activeWorldName)
        assertTrue(loaded.landscapeEnabled)
        assertEquals("0.0,0.5,1.0", loaded.landscapeCsv)
        assertEquals("0,1.0,0.5,2.0,45.0,1.1", loaded.foliageCsv)
    }

    @Test
    fun legacyV9Scene_createsAutomaticBackupBeforeUpgrade() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo = ContentBrowserRepository(ctx)
        val v9Json = """
            {"sceneName":"LegacyV9Test","version":9,"entities":[{"id":1,"name":"Cube1","type":1}],"materials":[]}
        """.trimIndent()
        val loaded = SceneSerializer.fromJson(v9Json)
        assertNotNull(loaded)
        assertEquals(9, loaded!!.schemaVersion)

        val backup = repo.backupLegacySceneBeforeUpgrade("LegacyV9Test", loaded.schemaVersion, v9Json)
        assertNotNull(backup)
        assertTrue(backup!!.exists())
        assertTrue(backup.name.contains("_v9.asta.bak"))
        assertTrue(backup.readText().contains("\"version\":9"))
    }

    @Test
    fun timeOfDayLighting_computesSunNoonAndMoonNightHonestly() {
        val noon = EnvironmentLightingUi.computeSolarState(12.0f)
        assertFalse(noon.isMoonLit)
        assertTrue(noon.sunElevationDeg > 60f)
        assertTrue(noon.sunIntensity > 2.0f)

        val sunset = EnvironmentLightingUi.computeSolarState(18.0f)
        assertTrue(sunset.horizonColor.x > sunset.horizonColor.z)

        val night = EnvironmentLightingUi.computeSolarState(23.5f)
        assertTrue(night.isMoonLit)
        assertTrue(night.sunIntensity < 1.0f)
    }

    @Test
    fun audioEngine_spatialMixAttenuatesAndPansCorrectly() {
        val listener = Vec3Data(0f, 0f, 0f)
        val forward = Vec3Data(0f, 0f, -1f) // right is +X

        val center = AudioEngine.computeSpatialMix(listener, forward, Vec3Data(0f, 0f, -1f), maxDistance = 20f)
        assertEquals(1.0f, center.distanceAttenuation, 0.001f)
        assertEquals(0.0f, center.pan, 0.01f)

        val rightSide = AudioEngine.computeSpatialMix(listener, forward, Vec3Data(6f, 0f, 0f), maxDistance = 20f)
        assertTrue(rightSide.rightGain > rightSide.leftGain)
        assertTrue(rightSide.distanceAttenuation in 0.1f..0.95f)

        val tooFar = AudioEngine.computeSpatialMix(listener, forward, Vec3Data(50f, 0f, 0f), maxDistance = 20f)
        assertEquals(0f, tooFar.distanceAttenuation, 0.0001f)
        assertEquals(0f, tooFar.leftGain, 0.0001f)
        assertEquals(0f, tooFar.rightGain, 0.0001f)
    }

    @Test
    fun blueprintCompilerV10_catchesDivideByZeroAndExecutesMathBranchCharacter() {
        val badBp = BlueprintAssetUi(
            id = "BP_Bad",
            name = "BP_Bad",
            filePath = "Content/Blueprints/BP_Bad.abp",
            nodes = listOf(
                BlueprintNodeUi(1, BlueprintNodeType.EVENT_BEGIN_PLAY),
                BlueprintNodeUi(2, BlueprintNodeType.MATH_DIVIDE, floatParam = 10f, floatParamB = 0f),
            ),
            links = listOf(
                BlueprintLinkUi(1, 1, BlueprintPinType.EXEC), // illegal self-loop
            ),
        )
        val badRes = BlueprintCompiler.compile(badBp)
        assertFalse(badRes.success)
        assertTrue(badRes.errors.any { it.contains("zero") })
        assertTrue(badRes.errors.any { it.contains("self-loop") })

        val goodBp = BlueprintAssetUi(
            id = "BP_Good",
            name = "BP_Good",
            filePath = "Content/Blueprints/BP_Good.abp",
            targetEntityName = "Hero",
            variables = listOf(BlueprintVariableUi("Speed", BlueprintPinType.FLOAT, "6.0")),
            nodes = listOf(
                BlueprintNodeUi(1, BlueprintNodeType.EVENT_MANUAL_TRIGGER),
                BlueprintNodeUi(2, BlueprintNodeType.FLOW_BRANCH, boolParam = true),
                BlueprintNodeUi(3, BlueprintNodeType.MATH_MULTIPLY, floatParam = 3.0f, floatParamB = 2.5f),
                BlueprintNodeUi(4, BlueprintNodeType.CHAR_SET_SPEED, floatParam = 4.0f),
                BlueprintNodeUi(5, BlueprintNodeType.CHAR_JUMP),
            ),
            links = listOf(
                BlueprintLinkUi(1, 2, BlueprintPinType.EXEC),
                BlueprintLinkUi(2, 3, BlueprintPinType.EXEC),
                BlueprintLinkUi(3, 4, BlueprintPinType.FLOAT),
                BlueprintLinkUi(4, 5, BlueprintPinType.EXEC),
            ),
        )
        val goodRes = BlueprintCompiler.compile(goodBp)
        assertTrue(goodRes.success)
        val roundTrip = BlueprintSerializer.fromJson(BlueprintSerializer.toJson(goodBp), goodBp.filePath)
        assertNotNull(roundTrip)
        assertEquals(4, roundTrip!!.links.size)
        assertEquals(1, roundTrip.variables.size)

        BlueprintRuntime.resetRuntimeState()
        val entities = listOf(SceneEntityUi(id = 10, parentId = 0, name = "Hero", type = EntityType.SKINNED_MESH))
        val cmds = BlueprintRuntime.evaluate(listOf(goodBp), entities, BlueprintNodeType.EVENT_MANUAL_TRIGGER)
        val setSpeed = cmds.filterIsInstance<BlueprintActionCommand.CharacterSetSpeed>().firstOrNull()
        assertNotNull(setSpeed)
        assertEquals(7.5f, setSpeed!!.speed, 0.001f)
        assertTrue(cmds.any { it is BlueprintActionCommand.CharacterJump })
    }

    @Test
    fun projectSettings_roundTripsJsonCleanly() {
        val src = ProjectSettingsUi(
            projectName = "DesertRunner",
            targetFps = 90,
            renderScale = 0.85f,
            shadowQuality = ShadowQuality.HIGH,
            defaultExposureEV = 0.5f,
            gravityY = -12.0f,
            masterVolume = 0.75f,
            frustumCulling = true,
            instancedBatching = false,
        )
        val back = Asta10Serializers.projectSettingsFromJson(Asta10Serializers.projectSettingsToJson(src))
        assertEquals("DesertRunner", back.projectName)
        assertEquals(90, back.targetFps)
        assertEquals(ShadowQuality.HIGH, back.shadowQuality)
        assertEquals(0.5f, back.defaultExposureEV, 0.001f)
        assertEquals(-12.0f, back.gravityY, 0.001f)
        assertEquals(0.75f, back.masterVolume, 0.001f)
        assertFalse(back.instancedBatching)
    }

    @Test
    fun buildManager_validatesRealIssuesAndReportsStandaloneApkHonestly() {
        val valid = BuildManager.validateProject(
            sceneName = "MainWorld",
            entities = listOf(
                SceneEntityUi(id = 1, parentId = 0, name = "Sun", type = EntityType.DIRECTIONAL_LIGHT),
                SceneEntityUi(id = 2, parentId = 0, name = "Box", type = EntityType.CUBE, materialId = 1),
            ),
            materials = listOf(MaterialUi(id = 1, name = "M_Box")),
            skeletons = listOf(SkeletonAssetDef.defaultHumanoid12()),
            animBlueprints = listOf(AnimBlueprintDef.defaultHumanoid()),
            blueprints = BlueprintRuntime.starterBlueprints(),
            gles3Supported = true,
            waterEnabled = true,
            foliageCount = 24,
        )
        assertTrue(valid.succeeded)
        assertEquals(0, valid.errorCount)

        val invalid = BuildManager.validateProject(
            sceneName = "Broken",
            entities = listOf(
                SceneEntityUi(id = 1, parentId = 0, name = "BadMat", type = EntityType.CUBE, materialId = 999),
                SceneEntityUi(id = 2, parentId = 0, name = "BadAudio", type = EntityType.CUBE, materialId = 0, audioEnabled = true, audioClipPath = "bad.xyz"),
            ),
            materials = emptyList(),
            skeletons = emptyList(),
            animBlueprints = emptyList(),
            blueprints = emptyList(),
            gles3Supported = true,
            waterEnabled = false,
            foliageCount = 0,
        )
        assertFalse(invalid.succeeded)
        assertEquals(2, invalid.errorCount)

        val apkStatus = BuildManager.buildStandaloneApkStatusReport()
        assertTrue(apkStatus.isStandaloneApkExport)
        assertFalse(apkStatus.succeeded)
        assertTrue(apkStatus.summary.contains("not supported directly on-device", ignoreCase = true))
    }

    @Test
    fun waterSettings_clampsUnsafeValues() {
        val clamped = WaterStateUi(
            enabled = true,
            levelY = 999f,
            extent = 5000f,
            opacity = 0.01f,
            waveHeight = -5f,
            waveSpeed = 99f,
            reflectionStrength = 3f,
        ).clamped()
        assertEquals(20f, clamped.levelY, 0.001f)
        assertEquals(120f, clamped.extent, 0.001f)
        assertEquals(0.25f, clamped.opacity, 0.001f)
        assertEquals(0f, clamped.waveHeight, 0.001f)
        assertEquals(5f, clamped.waveSpeed, 0.001f)
        assertEquals(1f, clamped.reflectionStrength, 0.001f)
    }

    @Test
    fun buildAllAndShaderBuild_handleInactiveViewportSafelyOffGlThread() {
        val vm = EditorViewModel()
        vm.buildAllSystems()
        val allState = vm.uiState.value
        assertEquals(EditorDialogType.BUILD_REPORT, allState.activeDialog)
        assertTrue(allState.buildReportText.contains("BUILD ALL"))
        assertTrue(allState.buildReportText.contains("SKIPPED"))

        vm.recompileShadersAndBuild()
        val shaderState = vm.uiState.value
        assertEquals(EditorDialogType.BUILD_REPORT, shaderState.activeDialog)
        assertTrue(shaderState.buildReportText.contains("BUILD SKIPPED"))
    }
}
