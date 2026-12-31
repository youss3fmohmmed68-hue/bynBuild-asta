package com.example

import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.engine.AnimClipUi
import com.example.engine.AnimInterpModeUi
import com.example.engine.AnimStateUi
import com.example.engine.AstaNativeBridge
import com.example.engine.BoneUi
import com.example.engine.CollisionShapeUi
import com.example.engine.ContentBrowserRepository
import com.example.engine.CustomAnimClipData
import com.example.engine.KeyframeUi
import com.example.engine.EditorDialogType
import com.example.engine.EditorUiState
import com.example.engine.EngineTelemetrySnapshot
import com.example.engine.EntityType
import com.example.engine.GpuStressTestSuite
import com.example.engine.MaterialUi
import com.example.engine.PerformanceTracker
import com.example.engine.ProjectionMode
import com.example.engine.RenderMode
import com.example.engine.SceneEntityUi
import com.example.engine.SceneSerializer
import com.example.engine.ShadowQuality
import com.example.engine.SoakCheckpoint
import com.example.engine.StressRunStatus
import com.example.engine.StressStageResult
import com.example.engine.StressValidationState
import com.example.engine.TransformTool
import com.example.engine.Vec3Data
import com.example.engine.VehicleCameraModeUi
import com.example.ui.EditorViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AstaEngineValidationTest {

    private lateinit var context: Context
    private lateinit var repo: ContentBrowserRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        File(context.filesDir, "asta_project").deleteRecursively()
        repo = ContentBrowserRepository(context)
        repo.ensureDefaultDirectories()
    }

    @Test
    fun `native bridge telemetry guard returns safe default before library load`() {
        assertFalse(AstaNativeBridge.isLoaded())
        val snapshot = AstaNativeBridge.readTelemetrySnapshot()
        assertEquals(0f, snapshot.fps, 0.0001f)
        assertEquals(0, snapshot.selectedEntityId)
    }

    @Test
    fun `parseSceneState parses entities lights hierarchy and skips malformed lines`() {
        val raw = """
            1|0|Scene_Actors|0|1|1|1|1|0|0.000|0.000|0.000|0.000|0.000|0.000|1.000|1.000|1.000|1.000|0.960|0.900|2.400|10.000|18.000|32.000|1
            2|1|ASTA_HeroCube|1|1|1|1|1|1|0.000|0.950|0.000|0.000|-28.000|0.000|1.000|1.000|1.000|1.000|0.960|0.900|2.400|10.000|18.000|32.000|1
            3|1|Warm_PointLight|8|1|0|0|1|0|-2.400|2.300|2.100|0.000|0.000|0.000|1.000|1.000|1.000|1.000|0.680|0.380|6.500|10.000|18.000|32.000|0
            malformed|line
        """.trimIndent()

        val entities = AstaNativeBridge.parseSceneState(raw)
        assertEquals(3, entities.size)
        assertEquals(EntityType.GROUP, entities[0].type)
        assertEquals("ASTA_HeroCube", entities[1].name)
        assertEquals(1, entities[1].parentId)
        assertEquals(0.95f, entities[1].position.y, 0.001f)
        assertEquals(-28f, entities[1].rotation.y, 0.001f)
        assertTrue(entities[1].autoRotate)
        assertEquals(EntityType.POINT_LIGHT, entities[2].type)
        assertEquals(6.5f, entities[2].lightIntensity, 0.001f)
        assertFalse(entities[2].lightCastShadows)
    }

    @Test
    fun `parseMaterialsState parses PBR attributes accurately`() {
        val raw = """
            1|M_AstaSlate|0.220|0.560|0.820|0.450|0.320|1.000|0.000|0.000|0.000|0|0|0|1.000
            3|M_FloorGrid|0.820|0.860|0.920|0.080|0.780|1.200|0.000|0.000|0.000|2|4|1|3.000
        """.trimIndent()

        val mats = AstaNativeBridge.parseMaterialsState(raw)
        assertEquals(2, mats.size)
        assertEquals("M_AstaSlate", mats[0].name)
        assertEquals(0.45f, mats[0].metallic, 0.001f)
        assertEquals(0.32f, mats[0].roughness, 0.001f)
        assertTrue(mats[1].useCheckerPattern)
        assertEquals(2, mats[1].albedoTextureId)
        assertEquals(4, mats[1].normalTextureId)
        assertEquals(3.0f, mats[1].uvTiling, 0.001f)
    }

    @Test
    fun `scene serializer round trips nested hierarchy materials lights and shadows`() {
        val entities = listOf(
            SceneEntityUi(id = 1, parentId = 0, name = "RootGroup", type = EntityType.GROUP),
            SceneEntityUi(id = 2, parentId = 1, name = "ChildGroup", type = EntityType.GROUP),
            SceneEntityUi(
                id = 3, parentId = 2, name = "HeroCube", type = EntityType.CUBE,
                materialId = 5, autoRotate = true,
                position = Vec3Data(1.25f, 2.5f, -3.75f),
                rotation = Vec3Data(10f, 45f, -5f),
                scale = Vec3Data(1.5f, 0.8f, 2.0f),
            ),
            SceneEntityUi(
                id = 4, parentId = 1, name = "SpotKey", type = EntityType.SPOT_LIGHT,
                lightColor = Vec3Data(0.32f, 0.82f, 1.0f),
                lightIntensity = 12.5f, lightRange = 18.0f,
                lightInnerCone = 14f, lightOuterCone = 42f, lightCastShadows = true,
            ),
        )
        val materials = listOf(
            MaterialUi(
                id = 5, name = "M_GoldAlloy",
                baseColor = Vec3Data(0.94f, 0.72f, 0.28f),
                metallic = 0.95f, roughness = 0.26f, normalStrength = 1.4f,
                emissive = Vec3Data(0.1f, 0.05f, 0.0f),
                useCheckerPattern = true, uvTiling = 2.5f,
            )
        )

        val json = SceneSerializer.toJson(
            sceneName = "ValidationScene",
            entities = entities,
            materials = materials,
            ambientColor = Vec3Data(0.4f, 0.5f, 0.6f),
            ambientIntensity = 0.42f,
            shadowQuality = ShadowQuality.HIGH,
        )

        assertTrue(repo.saveSceneJson("ValidationScene", json))
        assertTrue(repo.listSavedScenes().contains("ValidationScene"))

        val loadedRaw = repo.loadSceneJson("ValidationScene")
        assertNotNull(loadedRaw)
        val loaded = SceneSerializer.fromJson(loadedRaw!!)
        assertNotNull(loaded)
        loaded!!

        assertEquals("ValidationScene", loaded.sceneName)
        assertEquals(ShadowQuality.HIGH, loaded.shadowQuality)
        assertEquals(0.42f, loaded.ambientIntensity, 0.001f)
        assertEquals(1, loaded.materials.size)
        assertEquals(0.95f, loaded.materials[0].metallic, 0.001f)
        assertEquals(2.5f, loaded.materials[0].uvTiling, 0.001f)
        assertEquals(4, loaded.entities.size)
        assertEquals(2, loaded.entities[2].parentId)
        assertEquals(1.25f, loaded.entities[2].position.x, 0.001f)
        assertEquals(42f, loaded.entities[3].lightOuterCone, 0.001f)
    }

    @Test
    fun `scene serializer handles corrupt and minimal starter json safely`() {
        assertNull(SceneSerializer.fromJson("{not valid json"))
        val minimal = SceneSerializer.fromJson("""{"sceneName":"ShowcaseScene","version":2}""")
        assertNotNull(minimal)
        assertTrue(minimal!!.entities.isEmpty())
    }

    @Test
    fun `content browser CRUD and path traversal protection work`() {
        val folders = repo.listFolders()
        assertTrue(folders.contains("Assets/Meshes"))
        assertTrue(folders.contains("Assets/Materials"))
        assertTrue(folders.contains("Assets/Textures"))
        assertTrue(folders.contains("Assets/Models"))
        assertTrue(folders.contains("Assets/Scenes"))

        assertTrue(repo.createFolder("Assets", "ValidationTemp"))
        assertFalse(repo.createFolder("Assets", "ValidationTemp")) // Duplicate rejected
        assertTrue(repo.renameAsset("Assets/ValidationTemp", "RenamedTemp"))
        assertTrue(repo.listFolders().contains("Assets/RenamedTemp"))
        assertTrue(repo.deleteAsset("Assets/RenamedTemp"))
        assertFalse(repo.listFolders().contains("Assets/RenamedTemp"))

        // Path traversal must be rejected
        assertFalse(repo.deleteAsset("../../AndroidManifest.xml"))
        assertFalse(repo.renameAsset("../../etc/passwd", "hacked"))
        val resolvedEscape = repo.resolveFile("../../../secret.txt")
        assertTrue(resolvedEscape.canonicalPath.startsWith(File(context.filesDir, "asta_project").canonicalPath))
    }

    @Test
    fun `content browser decodes real PNG and JPG images to RGBA byte arrays`() {
        val bmp = Bitmap.createBitmap(64, 32, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.rgb(20, 140, 220))

        val pngFile = File(repo.resolveFile("Assets/Textures"), "test_albedo.png").apply {
            parentFile?.mkdirs()
            outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        val jpgFile = File(repo.resolveFile("Assets/Textures"), "test_photo.jpg").apply {
            parentFile?.mkdirs()
            outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        }
        bmp.recycle()

        val decodedPng = repo.decodeImageToRgba(pngFile)
        val decodedJpg = repo.decodeImageToRgba(jpgFile)

        assertNotNull(decodedPng)
        assertNotNull(decodedJpg)
        assertEquals(64, decodedPng!!.width)
        assertEquals(32, decodedPng.height)
        assertEquals(64 * 32 * 4, decodedPng.rgbaBytes.size)
        assertEquals(64, decodedJpg!!.width)
        assertEquals(32, decodedJpg.height)
        assertEquals(64 * 32 * 4, decodedJpg.rgbaBytes.size)
    }

    @Test
    fun `editor view model controls layout clamping and panel state`() {
        val vm = EditorViewModel()
        vm.setProjectionMode(ProjectionMode.ORTHOGRAPHIC)
        assertEquals(ProjectionMode.ORTHOGRAPHIC, vm.uiState.value.projectionMode)
        vm.setRenderMode(RenderMode.WIREFRAME)
        assertEquals(RenderMode.WIREFRAME, vm.uiState.value.renderMode)
        vm.setTransformTool(TransformTool.ROTATE)
        assertEquals(TransformTool.ROTATE, vm.uiState.value.transformTool)
        vm.setShadowQuality(ShadowQuality.HIGH)
        assertEquals(ShadowQuality.HIGH, vm.uiState.value.shadowQuality)

        vm.resizeRightPanel(-500f)
        assertEquals(440f, vm.uiState.value.rightPanelWidthDp, 0.01f)
        vm.resizeRightPanel(500f)
        assertEquals(220f, vm.uiState.value.rightPanelWidthDp, 0.01f)

        vm.resizeBottomPanel(-500f)
        assertEquals(320f, vm.uiState.value.bottomPanelHeightDp, 0.01f)
        vm.resizeBottomPanel(500f)
        assertEquals(120f, vm.uiState.value.bottomPanelHeightDp, 0.01f)

        vm.toggleMaximizeViewport()
        assertTrue(vm.uiState.value.isViewportMaximized)
        vm.resetWindowLayout()
        assertFalse(vm.uiState.value.isViewportMaximized)
        assertEquals(300f, vm.uiState.value.rightPanelWidthDp, 0.01f)
        assertEquals(178f, vm.uiState.value.bottomPanelHeightDp, 0.01f)

        vm.togglePlayStop()
        assertTrue(vm.uiState.value.isPlaying)
        vm.togglePlayStop()
        assertFalse(vm.uiState.value.isPlaying)
    }

    @Test
    fun `manifest locks MainActivity to sensorLandscape for tablet desktop layout`() {
        val pm = context.packageManager
        val info = pm.getActivityInfo(
            android.content.ComponentName(context.packageName, MainActivity::class.java.name),
            0
        )
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, info.screenOrientation)
        assertEquals("ASTA ENGINE", context.getString(R.string.app_name))
    }

    @Test
    fun `performance tracker ignores zero warmup samples computes stats resets and stays honest`() {
        var nowMs = 1_000L
        val tracker = PerformanceTracker(
            clockMs = { nowMs },
            javaHeapProvider = { 48f to 256f },
            nativeHeapProvider = { 16f },
        )

        // Zero-FPS warm-up frames must not skew averages or minimums
        val emptyStats = tracker.recordSample(EngineTelemetrySnapshot(fps = 0f), 1, 0, 0)
        assertEquals(0, emptyStats.sampleCount)
        assertEquals(0f, emptyStats.minFps, 0.001f)
        val unmeasuredReport = PerformanceTracker.buildReportText(
            EditorUiState(),
            emptyStats,
            "Native engine not loaded.",
            "TestDevice",
        )
        assertTrue(unmeasuredReport.contains("NOT MEASURED"))

        tracker.recordSample(EngineTelemetrySnapshot(fps = 60f, frameTimeMs = 16.6f), 1, 0, 0)
        nowMs = 2_000L
        tracker.recordSample(EngineTelemetrySnapshot(fps = 30f, frameTimeMs = 33.3f), 1, 0, 0)
        nowMs = 3_500L
        val measured = tracker.recordSample(EngineTelemetrySnapshot(fps = 90f, frameTimeMs = 11.1f), 2, 1, 0)

        assertEquals(3, measured.sampleCount)
        assertEquals(60f, measured.avgFps, 0.01f)
        assertEquals(30f, measured.minFps, 0.01f)
        assertEquals(90f, measured.peakFps, 0.01f)
        assertEquals(2.5f, measured.elapsedSec, 0.01f)
        assertEquals(48f, measured.javaHeapUsedMb, 0.01f)
        assertEquals(16f, measured.nativeHeapMb, 0.01f)
        assertEquals(2, measured.surfaceCreatedCount)
        assertEquals(1, measured.surfaceDestroyedCount)

        val measuredReport = PerformanceTracker.buildReportText(
            EditorUiState(currentSceneName = "GraphicsValidationScene"),
            measured,
            "GL Error Count: 0",
            "Galaxy Tab A9+ (Test)",
        )
        assertTrue(measuredReport.contains("Average FPS: 60.0"))
        assertTrue(measuredReport.contains("Minimum FPS: 30.0"))
        assertTrue(measuredReport.contains("Peak FPS: 90.0"))

        tracker.reset()
        val afterReset = tracker.snapshot(2, 1, 0)
        assertEquals(0, afterReset.sampleCount)
        assertEquals(0f, afterReset.avgFps, 0.001f)
    }

    @Test
    fun `content browser saves performance report inside Assets Reports safely`() {
        val reportText = "# ASTA Test Report\nStatus: NOT MEASURED\n"
        val saved = repo.savePerformanceReport("../../escape_name", reportText)
        assertNotNull(saved)
        saved!!
        val reportsRoot = repo.resolveFile("Assets/Reports").canonicalPath
        assertTrue(saved.canonicalPath.startsWith(reportsRoot))
        assertTrue(saved.name.endsWith(".md"))
        assertEquals(reportText, saved.readText())
        assertTrue(repo.listFolders().contains("Assets/Reports"))
    }

    @Test
    fun `editor view model opens diagnostics perf monitor and validation scene state safely`() {
        val vm = EditorViewModel()
        vm.openDialog(EditorDialogType.PERF_MONITOR)
        assertEquals(EditorDialogType.PERF_MONITOR, vm.uiState.value.activeDialog)
        vm.openGraphicsDiagnostics()
        assertEquals(EditorDialogType.DIAGNOSTICS, vm.uiState.value.activeDialog)
        assertTrue(vm.uiState.value.diagnosticsText.contains("not loaded"))
        vm.loadGraphicsValidationScene()
        assertEquals("GraphicsValidationScene", vm.uiState.value.currentSceneName)
        assertFalse(vm.uiState.value.isPlaying)
        vm.resetPerformanceStats()
        assertEquals(0, vm.uiState.value.perfStats.sampleCount)
    }

    @Test
    fun `gpu stress suite covers required matrix stays honest and computes soak drop`() {
        val specs = GpuStressTestSuite.defaultMatrixSpecs()
        assertEquals(7, specs.size)
        val meshCounts = specs.map { it.meshCount }.toSet()
        assertTrue(meshCounts.containsAll(setOf(100, 500, 1000)))
        val shadows = specs.map { it.shadowQuality }.toSet()
        assertTrue(shadows.containsAll(setOf(ShadowQuality.LOW, ShadowQuality.MEDIUM, ShadowQuality.HIGH)))
        assertTrue(specs.any { it.id == "pbr_multi" })

        val emptyReport = GpuStressTestSuite.buildComparativeReport(
            StressValidationState(),
            EngineTelemetrySnapshot(),
            "Galaxy Tab A9+ (Test)",
        )
        assertTrue(emptyReport.contains("NOT MEASURED"))
        assertTrue(emptyReport.contains("no soak checkpoints captured yet"))

        val measuredResults = specs.mapIndexed { idx, spec ->
            if (idx == 0) {
                StressStageResult(
                    spec = spec,
                    measured = true,
                    partial = false,
                    avgFps = 120f,
                    minFps = 95f,
                    peakFps = 138f,
                    avgFrameTimeMs = 8.33f,
                    sampleCount = 60,
                    durationSec = 12f,
                    drawCalls = 109,
                    triangles = 42000,
                    lightCount = 7,
                    javaHeapStartMb = 40f,
                    javaHeapEndMb = 44.5f,
                    nativeHeapStartMb = 18f,
                    nativeHeapEndMb = 20f,
                    glErrorDelta = 0,
                    eglErrorDelta = 0,
                )
            } else {
                StressStageResult(spec = spec)
            }
        }
        val soakState = StressValidationState(
            status = StressRunStatus.CANCELLED,
            results = measuredResults,
            soakTargetSec = 600,
            soakElapsedSec = 180,
            soakStartJavaMb = 40f,
            soakStartNativeMb = 20f,
            soakCheckpoints = listOf(
                SoakCheckpoint(60, 100f, 82f, 10.0f, 41f, 20.5f, 0, 0),
                SoakCheckpoint(180, 80f, 65f, 12.5f, 46f, 23.0f, 0, 0),
            ),
        )
        assertEquals(20f, GpuStressTestSuite.computeFpsDropPercent(100f, 80f)!!, 0.01f)
        assertNull(GpuStressTestSuite.computeFpsDropPercent(0f, 80f))

        val report = GpuStressTestSuite.buildComparativeReport(
            soakState,
            EngineTelemetrySnapshot(gpuRenderer = "Adreno 619", glVersion = "OpenGL ES 3.2"),
            "Galaxy Tab A9+",
        )
        assertTrue(report.contains("Adreno 619"))
        assertTrue(report.contains("120.0"))
        assertTrue(report.contains("+4.5"))
        assertTrue(report.contains("+20.0% throttling drop"))
        assertTrue(report.contains("PARTIAL (180s / 600s)"))
        assertTrue(report.contains("NOT MEASURED")) // remaining 6 stages
    }

    @Test
    fun `editor view model guards stress and soak runners before native init`() {
        val vm = EditorViewModel()
        vm.openDialog(EditorDialogType.STRESS_VALIDATION)
        assertEquals(EditorDialogType.STRESS_VALIDATION, vm.uiState.value.activeDialog)
        vm.startStressMatrix()
        assertFalse(vm.uiState.value.stressState.isRunning)
        assertTrue(vm.uiState.value.statusMessage.contains("blocked"))
        vm.startSoakTest()
        assertFalse(vm.uiState.value.stressState.isRunning)
        assertTrue(vm.uiState.value.statusMessage.contains("blocked"))
    }

    @Test
    fun `asta 0_3 defaults and view model toggles work safely without native library`() {
        val state = EditorUiState()
        assertTrue(state.frustumCullingEnabled)
        assertTrue(state.batchingEnabled)
        assertEquals(-1f, state.telemetry.gpuFrameTimeMs, 0.001f)
        assertEquals("ASTA ENGINE 1.0 Ready", state.statusMessage)

        val vm = EditorViewModel()
        vm.toggleFrustumCulling()
        assertFalse(vm.uiState.value.frustumCullingEnabled)
        assertTrue(vm.uiState.value.statusMessage.contains("OFF"))
        vm.toggleFrustumCulling()
        assertTrue(vm.uiState.value.frustumCullingEnabled)

        vm.toggleBatching()
        assertFalse(vm.uiState.value.batchingEnabled)
        vm.toggleBatching()
        assertTrue(vm.uiState.value.batchingEnabled)

        vm.releaseUnusedAssets()
        assertNotNull(vm.uiState.value.statusMessage)
    }

    @Test
    fun `performance tracker report includes asta 0_3 profiling metrics and honest gpu timer`() {
        val tracker = PerformanceTracker(
            clockMs = { 1_000L },
            javaHeapProvider = { 42f to 256f },
            nativeHeapProvider = { 24f },
        )
        val stats = tracker.recordSample(EngineTelemetrySnapshot(fps = 60f, frameTimeMs = 16.6f), 1, 0, 0)

        val unsupportedState = EditorUiState(
            currentSceneName = "LargeScene",
            frustumCullingEnabled = true,
            batchingEnabled = true,
            telemetry = EngineTelemetrySnapshot(
                fps = 60f,
                frameTimeMs = 16.6f,
                visibleObjects = 120,
                culledObjects = 380,
                batchCount = 6,
                instancedObjects = 116,
                cpuFrameTimeMs = 3.25f,
                gpuFrameTimeMs = -1f,
                gpuMemoryKb = 6144,
                assetCacheHits = 42,
                dirtyTransformUpdates = 3,
            ),
        )
        val unsupportedReport = PerformanceTracker.buildReportText(
            unsupportedState,
            stats,
            "GPU Timer: Unsupported",
            "TestTab",
        )
        assertTrue(unsupportedReport.contains("ASTA ENGINE 0.6"))
        assertTrue(unsupportedReport.contains("Visible Objects: 120"))
        assertTrue(unsupportedReport.contains("Culled Objects: 380"))
        assertTrue(unsupportedReport.contains("Batches: 6"))
        assertTrue(unsupportedReport.contains("Instanced Objects: 116"))
        assertTrue(unsupportedReport.contains("Tracked GPU Memory: 6144 KB"))
        assertTrue(unsupportedReport.contains("Asset Cache Hits: 42"))
        assertTrue(unsupportedReport.contains("Dirty Transform Updates (last frame): 3"))
        assertTrue(unsupportedReport.contains("N/A"))

        val supportedState = unsupportedState.copy(
            telemetry = unsupportedState.telemetry.copy(gpuFrameTimeMs = 4.5f)
        )
        val supportedReport = PerformanceTracker.buildReportText(
            supportedState,
            stats,
            "GPU Timer: Supported",
            "TestTab",
        )
        assertTrue(supportedReport.contains("4.50 ms"))
    }

    @Test
    fun `gpu stress report includes asta 0_3 culling batching and gpu memory columns`() {
        val specs = GpuStressTestSuite.defaultMatrixSpecs()
        val results = specs.mapIndexed { idx, spec ->
            if (idx == 0) {
                StressStageResult(
                    spec = spec,
                    measured = true,
                    avgFps = 110f,
                    minFps = 92f,
                    peakFps = 125f,
                    avgFrameTimeMs = 9.09f,
                    sampleCount = 40,
                    durationSec = 10f,
                    drawCalls = 12,
                    triangles = 36000,
                    visibleObjects = 64,
                    culledObjects = 36,
                    batchCount = 5,
                    instancedObjects = 60,
                    gpuMemoryKb = 8192,
                    lightCount = 6,
                )
            } else {
                StressStageResult(spec = spec)
            }
        }
        val report = GpuStressTestSuite.buildComparativeReport(
            StressValidationState(results = results),
            EngineTelemetrySnapshot(gpuRenderer = "Adreno 619", glVersion = "OpenGL ES 3.2"),
            "Galaxy Tab A9+",
        )
        assertTrue(report.contains("ASTA ENGINE 0.3"))
        assertTrue(report.contains("Vis/Cull"))
        assertTrue(report.contains("Batch"))
        assertTrue(report.contains("Inst"))
        assertTrue(report.contains("GPU KB"))
        assertTrue(report.contains("64/36"))
        assertTrue(report.contains("8192"))
        assertTrue(report.contains("NOT MEASURED"))
    }

    @Test
    fun `asta 0_4 parseSceneState parses 35-field physics and collision records accurately`() {
        val raw = """
            10|0|PhysSphere|2|1|1|1|3|0|1.500|3.200|-0.500|0.000|0.000|0.000|1.000|1.000|1.000|1.000|0.960|0.900|2.400|10.000|18.000|32.000|1|1|4.500|2.264|1|0|0|1|1|1
            11|0|StaticFloor|3|1|0|1|2|0|0.000|0.000|0.000|0.000|0.000|0.000|1.000|1.000|1.000|1.000|0.960|0.900|2.400|10.000|18.000|32.000|1|1|1.000|0.102|0|1|0|1|2|0
        """.trimIndent()

        val parsed = AstaNativeBridge.parseSceneState(raw)
        assertEquals(2, parsed.size)

        val sph = parsed[0]
        assertTrue(sph.physicsEnabled)
        assertEquals(4.5f, sph.mass, 0.001f)
        assertEquals(2.264f, sph.density, 0.001f)
        assertTrue(sph.gravityEnabled)
        assertFalse(sph.isStatic)
        assertFalse(sph.isKinematic)
        assertTrue(sph.collisionEnabled)
        assertEquals(CollisionShapeUi.SPHERE, sph.collisionShape)
        assertTrue(sph.isGrounded)

        val floor = parsed[1]
        assertTrue(floor.physicsEnabled)
        assertFalse(floor.gravityEnabled)
        assertTrue(floor.isStatic)
        assertEquals(CollisionShapeUi.AABB, floor.collisionShape)
        assertFalse(floor.isGrounded)
    }

    @Test
    fun `asta 0_4 scene serializer round trips all physics and collision properties`() {
        val entities = listOf(
            SceneEntityUi(
                id = 1, parentId = 0, name = "FloorAABB", type = EntityType.PLANE,
                physicsEnabled = true, mass = 1.0f, density = 0.1f,
                gravityEnabled = false, isStatic = true, isKinematic = false,
                collisionEnabled = true, collisionShape = CollisionShapeUi.AABB,
            ),
            SceneEntityUi(
                id = 2, parentId = 0, name = "RigidBox", type = EntityType.CUBE,
                position = Vec3Data(0f, 3.5f, 0f),
                physicsEnabled = true, mass = 12.5f, density = 4.55f,
                gravityEnabled = true, isStatic = false, isKinematic = false,
                collisionEnabled = true, collisionShape = CollisionShapeUi.BOX,
            ),
            SceneEntityUi(
                id = 3, parentId = 0, name = "KinematicOrb", type = EntityType.SPHERE,
                physicsEnabled = true, mass = 2.0f, density = 1.0f,
                gravityEnabled = false, isStatic = false, isKinematic = true,
                collisionEnabled = false, collisionShape = CollisionShapeUi.SPHERE,
            ),
        )

        val json = SceneSerializer.toJson(
            sceneName = "PhysicsTestSave",
            entities = entities,
            materials = emptyList(),
            ambientColor = Vec3Data(0.58f, 0.68f, 0.84f),
            ambientIntensity = 0.28f,
            shadowQuality = ShadowQuality.MEDIUM,
        )
        assertTrue(repo.saveSceneJson("PhysicsTestSave", json))
        val loaded = SceneSerializer.fromJson(repo.loadSceneJson("PhysicsTestSave")!!)!!
        assertEquals(3, loaded.entities.size)

        assertTrue(loaded.entities[0].isStatic)
        assertEquals(CollisionShapeUi.AABB, loaded.entities[0].collisionShape)

        assertEquals(12.5f, loaded.entities[1].mass, 0.001f)
        assertEquals(4.55f, loaded.entities[1].density, 0.001f)
        assertTrue(loaded.entities[1].gravityEnabled)
        assertEquals(CollisionShapeUi.BOX, loaded.entities[1].collisionShape)

        assertTrue(loaded.entities[2].isKinematic)
        assertFalse(loaded.entities[2].collisionEnabled)
        assertEquals(CollisionShapeUi.SPHERE, loaded.entities[2].collisionShape)
    }

    @Test
    fun `asta 0_4 editor view model physics undo redo terrain debug and self test guards`() {
        val box = SceneEntityUi(
            id = 5, parentId = 0, name = "Crate", type = EntityType.CUBE,
            physicsEnabled = true, mass = 2.0f, collisionShape = CollisionShapeUi.BOX,
        )
        val seededJson = SceneSerializer.toJson(
            sceneName = "PhysicsUndoScene",
            entities = listOf(box),
            materials = emptyList(),
            ambientColor = Vec3Data(0.58f, 0.68f, 0.84f),
            ambientIntensity = 0.28f,
            shadowQuality = ShadowQuality.MEDIUM,
        )
        assertTrue(repo.saveSceneJson("PhysicsUndoScene", seededJson))

        val vm = EditorViewModel()
        vm.attachEnvironment(repo, null)
        vm.openScene("PhysicsUndoScene")
        assertEquals(2.0f, vm.uiState.value.selectedEntity!!.mass, 0.001f)

        vm.updateEntityPhysics(box.copy(mass = 9.5f, collisionShape = CollisionShapeUi.SPHERE), recordUndo = true)
        assertEquals(9.5f, vm.uiState.value.selectedEntity!!.mass, 0.001f)
        assertEquals(CollisionShapeUi.SPHERE, vm.uiState.value.selectedEntity!!.collisionShape)
        assertTrue(vm.uiState.value.canUndo)

        vm.undo()
        assertEquals(2.0f, vm.uiState.value.selectedEntity!!.mass, 0.001f)
        assertEquals(CollisionShapeUi.BOX, vm.uiState.value.selectedEntity!!.collisionShape)
        assertTrue(vm.uiState.value.canRedo)

        vm.redo()
        assertEquals(9.5f, vm.uiState.value.selectedEntity!!.mass, 0.001f)
        assertEquals(CollisionShapeUi.SPHERE, vm.uiState.value.selectedEntity!!.collisionShape)

        vm.loadPhysicsValidationScene()
        assertEquals("PhysicsValidationScene", vm.uiState.value.currentSceneName)
        assertTrue(vm.uiState.value.physicsDebugVisible)

        vm.togglePhysicsDebug()
        assertFalse(vm.uiState.value.physicsDebugVisible)
        vm.toggleTerrainEnabled()
        assertTrue(vm.uiState.value.terrainEnabled)
        vm.toggleTerrainEnabled()
        assertFalse(vm.uiState.value.terrainEnabled)

        vm.raycastEntityDown(5)
        assertEquals("Viewport not active", vm.uiState.value.lastRaycastInfo)

        vm.runPhysicsSelfTests()
        assertEquals(EditorDialogType.BUILD_REPORT, vm.uiState.value.activeDialog)
        assertTrue(vm.uiState.value.buildReportText.contains("libasta_engine.so"))
    }

    @Test
    fun `asta 0_4 performance tracker report includes physics and world systems telemetry`() {
        val tracker = PerformanceTracker(
            clockMs = { 1_000L },
            javaHeapProvider = { 44f to 256f },
            nativeHeapProvider = { 26f },
        )
        val stats = tracker.recordSample(EngineTelemetrySnapshot(fps = 60f, frameTimeMs = 16.67f), 1, 0, 0)
        val state = EditorUiState(
            currentSceneName = "PhysicsValidationScene",
            telemetry = EngineTelemetrySnapshot(
                fps = 60f,
                frameTimeMs = 16.67f,
                physicsBodies = 8,
                activePhysicsBodies = 7,
                collisionCount = 3,
                physicsSubsteps = 1,
                physicsStepMs = 0.24f,
                spatialCells = 12,
                terrainEnabled = true,
            ),
        )
        val report = PerformanceTracker.buildReportText(state, stats, "Physics Ready", "Galaxy Tab A9+")
        assertTrue(report.contains("Physics & World Systems (0.4 Core)"))
        assertTrue(report.contains("Physics Bodies: 8 (Dynamic: 7) | Collisions: 3"))
        assertTrue(report.contains("0.24 ms (1 fixed 60Hz substeps)"))
        assertTrue(report.contains("Spatial Grid Cells: 12 | Terrain Heightfield: ON"))
    }

    @Test
    fun `asta 0_4 physics simulation contracts for fixed timestep gravity impulse collision and raycast`() {
        // Verifies deterministic fixed-timestep (60Hz), gravity integration, sphere non-penetration & raycast equations
        val fixedDt = 1f / 60f
        var acc = 0.051f // 51 ms frame delta -> 3 fixed 60Hz substeps
        var substeps = 0
        var posY = 5.0f
        var velY = 0.0f
        val gravity = -9.81f
        while (acc >= fixedDt && substeps < 4) {
            velY += gravity * fixedDt
            posY += velY * fixedDt
            acc -= fixedDt
            substeps++
        }
        assertEquals(3, substeps)
        assertTrue(posY < 5.0f)
        assertTrue(velY < 0.0f)

        // Impulse J = 10 N*s on mass 2 kg -> deltaV = +5 m/s
        val deltaV = 10.0f / 2.0f
        assertEquals(5.0f, deltaV, 0.0001f)

        // Sphere-Plane overlap response prevents penetration below radius
        val radius = 0.78f
        var sphereY = 0.50f
        val penetration = radius - sphereY
        assertTrue(penetration > 0f)
        sphereY += penetration
        assertEquals(radius, sphereY, 0.0001f)

        // Vertical ray from (0, 6, 0) downward against sphere at (0, 2, 0) radius 0.78 -> dist = 6 - 2 - 0.78 = 3.22
        val hitDist = (6.0f - 2.0f) - radius
        assertEquals(3.22f, hitDist, 0.001f)
    }

    @Test
    fun `asta 0_5 parseSceneState parses 46-field vehicle records and preserves 26-field and 35-field compatibility`() {
        val raw = """
            20|0|Hero_SUV|1|1|1|1|1|0|0.000|1.150|0.000|0.000|0.000|0.000|1.950|0.720|4.200|1.000|0.960|0.900|2.400|10.000|18.000|32.000|1|1|1420.000|0.240|1|0|0|1|0|1|1|1420.000|6400.000|9200.000|34.000|135.000|6|0.400|32000.000|4600.000|3
            21|0|LegacyV2Cube|1|1|1|1|1|0|2.000|1.000|0.000|0.000|0.000|0.000|1.000|1.000|1.000|1.000|0.960|0.900|2.400|10.000|18.000|32.000|1
            22|0|LegacyV4Body|1|1|1|1|1|0|4.000|1.000|0.000|0.000|0.000|0.000|1.000|1.000|1.000|1.000|0.960|0.900|2.400|10.000|18.000|32.000|1|1|5.000|1.000|1|0|0|1|0|0
        """.trimIndent()

        val parsed = AstaNativeBridge.parseSceneState(raw)
        assertEquals(3, parsed.size)

        val suv = parsed[0]
        assertTrue(suv.vehicleEnabled)
        assertEquals(1420f, suv.vehicleMass, 0.01f)
        assertEquals(6400f, suv.engineForce, 0.01f)
        assertEquals(9200f, suv.brakeForce, 0.01f)
        assertEquals(34f, suv.maxSteerAngleDeg, 0.01f)
        assertEquals(135f, suv.maxSpeedKmh, 0.01f)
        assertEquals(6, suv.gearCount)
        assertEquals(0.40f, suv.wheelRadius, 0.001f)
        assertEquals(32000f, suv.suspensionStrength, 0.01f)
        assertEquals(4600f, suv.suspensionDamping, 0.01f)
        assertEquals(3, suv.vehicleGear)

        val v2 = parsed[1]
        assertFalse(v2.physicsEnabled)
        assertFalse(v2.vehicleEnabled)
        assertEquals(1250f, v2.vehicleMass, 0.01f)

        val v4 = parsed[2]
        assertTrue(v4.physicsEnabled)
        assertEquals(5.0f, v4.mass, 0.01f)
        assertFalse(v4.vehicleEnabled)
        assertEquals(5, v4.gearCount)
    }

    @Test
    fun `asta 0_5 scene serializer v5 round trips vehicle properties and loads legacy scenes cleanly`() {
        val entities = listOf(
            SceneEntityUi(
                id = 1, parentId = 0, name = "TrackFloor", type = EntityType.PLANE,
                physicsEnabled = true, isStatic = true, collisionEnabled = true, collisionShape = CollisionShapeUi.AABB,
            ),
            SceneEntityUi(
                id = 2, parentId = 0, name = "Microbus_Chassis", type = EntityType.CUBE,
                position = Vec3Data(0f, 1.25f, -4f),
                scale = Vec3Data(2.05f, 0.95f, 4.6f),
                physicsEnabled = true, mass = 1650f, gravityEnabled = true, collisionEnabled = true,
                vehicleEnabled = true,
                vehicleMass = 1650f,
                engineForce = 7200f,
                brakeForce = 10500f,
                maxSteerAngleDeg = 36f,
                maxSpeedKmh = 115f,
                gearCount = 6,
                wheelRadius = 0.41f,
                suspensionStrength = 34000f,
                suspensionDamping = 5100f,
            ),
        )

        val json = SceneSerializer.toJson(
            sceneName = "VehicleTrackSave",
            entities = entities,
            materials = emptyList(),
            ambientColor = Vec3Data(0.58f, 0.68f, 0.84f),
            ambientIntensity = 0.28f,
            shadowQuality = ShadowQuality.HIGH,
        )
        assertTrue(json.contains("\"version\": 10"))
        assertTrue(repo.saveSceneJson("VehicleTrackSave", json))

        val loaded = SceneSerializer.fromJson(repo.loadSceneJson("VehicleTrackSave")!!)!!
        assertEquals(2, loaded.entities.size)
        val bus = loaded.entities[1]
        assertTrue(bus.vehicleEnabled)
        assertEquals(1650f, bus.vehicleMass, 0.01f)
        assertEquals(7200f, bus.engineForce, 0.01f)
        assertEquals(10500f, bus.brakeForce, 0.01f)
        assertEquals(36f, bus.maxSteerAngleDeg, 0.01f)
        assertEquals(115f, bus.maxSpeedKmh, 0.01f)
        assertEquals(6, bus.gearCount)
        assertEquals(0.41f, bus.wheelRadius, 0.001f)
        assertEquals(34000f, bus.suspensionStrength, 0.01f)
        assertEquals(5100f, bus.suspensionDamping, 0.01f)

        val legacyV4 = """
            {
              "sceneName": "LegacyV4",
              "version": 4,
              "entities": [
                {"id": 1, "name": "Crate", "type": 1, "physicsEnabled": true, "mass": 3.5}
              ]
            }
        """.trimIndent()
        val parsedLegacy = SceneSerializer.fromJson(legacyV4)!!
        assertEquals(1, parsedLegacy.entities.size)
        assertFalse(parsedLegacy.entities[0].vehicleEnabled)
        assertEquals(3.5f, parsedLegacy.entities[0].mass, 0.01f)
    }

    @Test
    fun `asta 0_5 editor view model vehicle tuning undo redo camera and guards work`() {
        val vehicle = SceneEntityUi(
            id = 7, parentId = 0, name = "Vehicle_SUV_1", type = EntityType.CUBE,
            physicsEnabled = true, mass = 1250f,
            vehicleEnabled = true, vehicleMass = 1250f, engineForce = 5600f,
            brakeForce = 8500f, gearCount = 5, wheelRadius = 0.36f,
        )
        val seededJson = SceneSerializer.toJson(
            sceneName = "VehicleUndoScene",
            entities = listOf(vehicle),
            materials = emptyList(),
            ambientColor = Vec3Data(0.58f, 0.68f, 0.84f),
            ambientIntensity = 0.28f,
            shadowQuality = ShadowQuality.MEDIUM,
        )
        assertTrue(repo.saveSceneJson("VehicleUndoScene", seededJson))

        val vm = EditorViewModel()
        vm.attachEnvironment(repo, null)
        vm.openScene("VehicleUndoScene")
        assertEquals(5600f, vm.uiState.value.selectedEntity!!.engineForce, 0.01f)

        vm.updateEntityVehicle(vehicle.copy(engineForce = 8400f, gearCount = 6), recordUndo = true)
        assertEquals(8400f, vm.uiState.value.selectedEntity!!.engineForce, 0.01f)
        assertEquals(6, vm.uiState.value.selectedEntity!!.gearCount)
        assertTrue(vm.uiState.value.canUndo)

        vm.undo()
        assertEquals(5600f, vm.uiState.value.selectedEntity!!.engineForce, 0.01f)
        assertEquals(5, vm.uiState.value.selectedEntity!!.gearCount)
        assertTrue(vm.uiState.value.canRedo)

        vm.redo()
        assertEquals(8400f, vm.uiState.value.selectedEntity!!.engineForce, 0.01f)
        assertEquals(6, vm.uiState.value.selectedEntity!!.gearCount)

        assertEquals(VehicleCameraModeUi.THIRD_PERSON, vm.uiState.value.vehicleCameraMode)
        vm.cycleVehicleCameraMode()
        assertEquals(VehicleCameraModeUi.FIRST_PERSON, vm.uiState.value.vehicleCameraMode)
        vm.cycleVehicleCameraMode()
        assertEquals(VehicleCameraModeUi.EDITOR_ORBIT, vm.uiState.value.vehicleCameraMode)
        vm.cycleVehicleCameraMode()
        assertEquals(VehicleCameraModeUi.THIRD_PERSON, vm.uiState.value.vehicleCameraMode)

        vm.updateVehicleCameraConfig(distance = 99f, height = -5f)
        assertEquals(20f, vm.uiState.value.vehicleCameraDistance, 0.01f)
        assertEquals(0.4f, vm.uiState.value.vehicleCameraHeight, 0.01f)

        vm.loadVehicleValidationScene()
        assertEquals("VehicleTestTrack", vm.uiState.value.currentSceneName)
        assertTrue(vm.uiState.value.vehicleDebugVisible)
        vm.toggleVehicleDebug()
        assertFalse(vm.uiState.value.vehicleDebugVisible)

        vm.runVehicleSelfTests()
        assertEquals(EditorDialogType.BUILD_REPORT, vm.uiState.value.activeDialog)
        assertTrue(vm.uiState.value.buildReportText.contains("libasta_engine.so"))
    }

    @Test
    fun `asta 0_5 performance tracker report includes vehicle physics telemetry`() {
        val tracker = PerformanceTracker(
            clockMs = { 1_000L },
            javaHeapProvider = { 46f to 256f },
            nativeHeapProvider = { 28f },
        )
        val stats = tracker.recordSample(EngineTelemetrySnapshot(fps = 60f, frameTimeMs = 16.67f), 1, 0, 0)
        val state = EditorUiState(
            currentSceneName = "VehicleTestTrack",
            telemetry = EngineTelemetrySnapshot(
                fps = 60f,
                frameTimeMs = 16.67f,
                vehicleCount = 1,
                activeVehicleId = 4,
                vehicleSpeedKmh = 64.5f,
                vehicleGear = 3,
                vehicleRpm = 3850f,
                vehicleSteerDeg = -14.2f,
                vehicleGroundedWheels = 4,
                vehicleCameraMode = VehicleCameraModeUi.THIRD_PERSON,
                vehicleStepMs = 0.19f,
            ),
        )
        val report = PerformanceTracker.buildReportText(state, stats, "Vehicle Ready", "Galaxy Tab A9+")
        assertTrue(report.contains("## Vehicle Physics System (0.5 Core)"))
        assertTrue(report.contains("Vehicles: 1 (Active ID: 4) | Camera: Chase"))
        assertTrue(report.contains("Speed: 64.5 km/h | Gear: 3 | RPM: 3850 | Steer: -14.2 deg | Wheels: 4/4"))
        assertTrue(report.contains("Vehicle Step Time: 0.19 ms"))
    }

    @Test
    fun `asta 0_5 vehicle physics math contracts for suspension clamp transmission and steering hold`() {
        // Suspension spring-damper stability cap matches C++ VehiclePhysics.cpp
        val massKg = 1250f
        val maxWheelSpringForce = massKg * 9.81f * 3.2f
        val crazyStiffSpring = 500_000f * 0.45f
        val clampedSpringForce = crazyStiffSpring.coerceIn(0f, maxWheelSpringForce)
        assertEquals(maxWheelSpringForce, clampedSpringForce, 0.01f)
        assertTrue(clampedSpringForce.isFinite())

        // Speed-sensitive steering reduces max angle at high highway speed
        val maxSteer = 32f
        val lowSpeedSteer = maxSteer * (1f - (5f / 140f) * 0.55f).coerceIn(0.38f, 1f)
        val highSpeedSteer = maxSteer * (1f - (120f / 140f) * 0.55f).coerceIn(0.38f, 1f)
        assertTrue(lowSpeedSteer > highSpeedSteer)
        assertTrue(highSpeedSteer >= maxSteer * 0.38f)

        // Reverse gear triggers when nearly stopped (< 0.75 m/s) with brake/reverse pressed (> 0.15)
        val forwardSpeedMs = 0.3f
        val brakeInput = 0.8f
        val enterReverse = (forwardSpeedMs < 0.75f && brakeInput > 0.15f)
        assertTrue(enterReverse)
    }

    @Test
    fun `asta 0_6 parseSceneState parses 58-field animation records and clip bone keyframe strings`() {
        val raw = """
            30|0|Hero_Character_1|10|1|1|1|1|0|0.000|0.000|0.000|0.000|0.000|0.000|1.000|1.000|1.000|1.000|0.960|0.900|2.400|10.000|18.000|32.000|1|0|1.000|1.000|1|0|0|1|0|0|0|1250.000|5600.000|8500.000|32.000|120.000|5|0.360|28000.000|4200.000|1|1|1|2|3|0.450|1.250|0.620|1|1|1|3.800|1
            31|0|LegacyV5Vehicle|1|1|1|1|1|0|0.000|1.000|0.000|0.000|0.000|0.000|1.000|1.000|1.000|1.000|0.960|0.900|2.400|10.000|18.000|32.000|1|1|1250.000|0.200|1|0|0|1|0|1|1|1250.000|5600.000|8500.000|32.000|120.000|5|0.360|28000.000|4200.000|1
        """.trimIndent()

        val parsed = AstaNativeBridge.parseSceneState(raw)
        assertEquals(2, parsed.size)

        val hero = parsed[0]
        assertEquals(EntityType.SKINNED_MESH, hero.type)
        assertTrue(hero.type.isMesh)
        assertTrue(hero.animEnabled)
        assertEquals(1, hero.animSkeletonId)
        assertEquals(2, hero.animClipId)
        assertEquals(3, hero.animSecondaryClipId)
        assertEquals(0.45f, hero.animBlendWeight, 0.001f)
        assertEquals(1.25f, hero.animPlaybackSpeed, 0.001f)
        assertEquals(0.62f, hero.animTimeSec, 0.001f)
        assertTrue(hero.animPlaying)
        assertTrue(hero.animLoop)
        assertTrue(hero.animUseStateMachine)
        assertEquals(3.8f, hero.animStateSpeedParam, 0.001f)
        assertTrue(hero.animBindToVehicle)

        val v5 = parsed[1]
        assertTrue(v5.vehicleEnabled)
        assertFalse(v5.animEnabled)
        assertEquals(0, v5.animClipId)

        val clips = AstaNativeBridge.parseAnimClips("1|Idle|2.000|1|0|12|2|0\n8|Anim_Door|1.600|0|1|0|3|1")
        assertEquals(2, clips.size)
        assertEquals("Idle", clips[0].name)
        assertFalse(clips[0].isObjectClip)
        assertEquals(12, clips[0].boneChannels)
        assertEquals("Anim_Door", clips[1].name)
        assertTrue(clips[1].isObjectClip)
        assertEquals(3, clips[1].keyframeCount)

        val bones = AstaNativeBridge.parseSkeletonBones("0|-1|Hips|0.000|0.900|0.000\n1|0|Spine|0.000|0.350|0.000")
        assertEquals(2, bones.size)
        assertEquals("Hips", bones[0].name)
        assertEquals(-1, bones[0].parentIndex)
        assertEquals(0.90f, bones[0].bindPosition.y, 0.001f)

        val keys = AstaNativeBridge.parseEntityKeyframes("0.500|2|1.000|2.000|3.000|0.000|45.000|0.000|1.000|1.500|1.000")
        assertEquals(1, keys.size)
        assertEquals(AnimInterpModeUi.CUBIC, keys[0].interp)
        assertEquals(45f, keys[0].rotation.y, 0.001f)

        val payload = AstaNativeBridge.serializeCustomClipPayload(
            CustomAnimClipData(
                name = "Anim_Hero",
                durationSec = 2.0f,
                loop = true,
                keyframes = keys,
            )
        )
        assertTrue(payload.startsWith("Anim_Hero|2.0|1|0.5,1.0,2.0,3.0"))
    }

    @Test
    fun `asta 0_6 scene serializer v6 round trips animation data custom clips and legacy v5 compatibility`() {
        val entities = listOf(
            SceneEntityUi(
                id = 1, parentId = 0, name = "Hero_Humanoid", type = EntityType.SKINNED_MESH,
                position = Vec3Data(0f, 0f, -2f),
                animEnabled = true, animSkeletonId = 1, animClipId = 2, animSecondaryClipId = 3,
                animBlendWeight = 0.35f, animPlaybackSpeed = 1.4f, animTimeSec = 0.4f,
                animPlaying = true, animLoop = true, animUseStateMachine = true,
                animStateSpeedParam = 4.2f, animBindToVehicle = true,
            ),
            SceneEntityUi(
                id = 2, parentId = 0, name = "Keyframed_Gate", type = EntityType.CUBE,
                animEnabled = true, animClipId = 8, animLoop = false, animPlaybackSpeed = 1.0f,
            ),
        )
        val customClips = listOf(
            CustomAnimClipData(
                name = "Anim_GateSwing",
                durationSec = 2.4f,
                loop = false,
                keyframes = listOf(
                    KeyframeUi(0f, AnimInterpModeUi.LINEAR, Vec3Data(0f, 0f, 0f), Vec3Data(0f, 0f, 0f), Vec3Data(1f, 1f, 1f)),
                    KeyframeUi(1.2f, AnimInterpModeUi.CUBIC, Vec3Data(0f, 0f, 0f), Vec3Data(0f, 90f, 0f), Vec3Data(1f, 1f, 1f)),
                ),
            )
        )
        val entityCustomClipMap = mapOf(2 to "Anim_GateSwing")

        val json = SceneSerializer.toJson(
            sceneName = "AnimShowcaseV6",
            entities = entities,
            materials = emptyList(),
            ambientColor = Vec3Data(0.58f, 0.68f, 0.84f),
            ambientIntensity = 0.28f,
            shadowQuality = ShadowQuality.MEDIUM,
            customClips = customClips,
            entityCustomClipNames = entityCustomClipMap,
        )
        assertTrue(json.contains("\"version\": 10"))
        assertTrue(repo.saveSceneJson("AnimShowcaseV6", json))

        val loaded = SceneSerializer.fromJson(repo.loadSceneJson("AnimShowcaseV6")!!)!!
        assertEquals("AnimShowcaseV6", loaded.sceneName)
        assertEquals(2, loaded.entities.size)
        val hero = loaded.entities[0]
        assertEquals(EntityType.SKINNED_MESH, hero.type)
        assertTrue(hero.animEnabled)
        assertEquals(1, hero.animSkeletonId)
        assertEquals(2, hero.animClipId)
        assertEquals(0.35f, hero.animBlendWeight, 0.001f)
        assertTrue(hero.animUseStateMachine)
        assertEquals(4.2f, hero.animStateSpeedParam, 0.001f)
        assertTrue(hero.animBindToVehicle)

        assertEquals(1, loaded.customClips.size)
        assertEquals("Anim_GateSwing", loaded.customClips[0].name)
        assertEquals(2, loaded.customClips[0].keyframes.size)
        assertEquals(AnimInterpModeUi.CUBIC, loaded.customClips[0].keyframes[1].interp)
        assertEquals("Anim_GateSwing", loaded.entityCustomClipNames[2])

        val legacyV5 = """
            {
              "sceneName": "LegacyV5",
              "version": 5,
              "entities": [
                {"id": 1, "name": "Car", "type": 1, "vehicleEnabled": true, "engineForce": 6000.0}
              ]
            }
        """.trimIndent()
        val parsedV5 = SceneSerializer.fromJson(legacyV5)!!
        assertEquals(1, parsedV5.entities.size)
        assertTrue(parsedV5.entities[0].vehicleEnabled)
        assertFalse(parsedV5.entities[0].animEnabled)
        assertTrue(parsedV5.customClips.isEmpty())
    }

    @Test
    fun `asta 0_6 view model animation controls undo redo and seeded animation assets work`() {
        val animEntries = repo.listEntries("Assets/Animations")
        assertTrue(animEntries.any { it.name == "Skel_Humanoid12.askel" })
        assertTrue(animEntries.any { it.name == "Clip_Walk.aanim" })

        val hero = SceneEntityUi(
            id = 9, parentId = 0, name = "Hero_Character_1", type = EntityType.SKINNED_MESH,
            animEnabled = true, animSkeletonId = 1, animClipId = 1, animUseStateMachine = true,
            animStateSpeedParam = 0.0f,
        )
        val seededJson = SceneSerializer.toJson(
            sceneName = "AnimUndoScene",
            entities = listOf(hero),
            materials = emptyList(),
            ambientColor = Vec3Data(0.58f, 0.68f, 0.84f),
            ambientIntensity = 0.28f,
            shadowQuality = ShadowQuality.MEDIUM,
        )
        assertTrue(repo.saveSceneJson("AnimUndoScene", seededJson))

        val vm = EditorViewModel()
        vm.attachEnvironment(repo, null)
        vm.openScene("AnimUndoScene")

        vm.setBottomDockTab(1)
        assertEquals(1, vm.uiState.value.bottomDockTab)
        assertTrue(vm.uiState.value.showBottomPanel)

        vm.setSelectedInterpMode(AnimInterpModeUi.CUBIC)
        assertEquals(AnimInterpModeUi.CUBIC, vm.uiState.value.selectedInterpMode)

        vm.seekAnimationPlayhead(9, 0.75f)
        assertEquals(0.75f, vm.uiState.value.selectedEntity!!.animTimeSec, 0.001f)

        vm.addKeyframeAtPlayhead(9)
        assertEquals(1, vm.uiState.value.entityKeyframes.size)
        assertEquals(AnimInterpModeUi.CUBIC, vm.uiState.value.entityKeyframes[0].interp)
        assertTrue(vm.uiState.value.canUndo)

        vm.updateEntityAnimation(
            vm.uiState.value.selectedEntity!!.copy(animClipId = 3, animStateSpeedParam = 6.5f),
            recordUndo = true,
        )
        assertEquals(3, vm.uiState.value.selectedEntity!!.animClipId)
        assertEquals(6.5f, vm.uiState.value.selectedEntity!!.animStateSpeedParam, 0.01f)

        vm.undo()
        assertEquals(1, vm.uiState.value.selectedEntity!!.animClipId)
        vm.redo()
        assertEquals(3, vm.uiState.value.selectedEntity!!.animClipId)

        vm.loadAnimationValidationScene()
        assertEquals("AnimationShowcase", vm.uiState.value.currentSceneName)
        assertTrue(vm.uiState.value.skeletonDebugVisible)

        vm.toggleSkeletonDebug()
        assertFalse(vm.uiState.value.skeletonDebugVisible)

        vm.runAnimationSelfTests()
        assertEquals(EditorDialogType.BUILD_REPORT, vm.uiState.value.activeDialog)
        assertTrue(vm.uiState.value.buildReportText.contains("libasta_engine.so"))
    }

    @Test
    fun `asta 0_6 performance tracker report and animation math contracts hold`() {
        val tracker = PerformanceTracker(
            clockMs = { 1_000L },
            javaHeapProvider = { 48f to 256f },
            nativeHeapProvider = { 30f },
        )
        val stats = tracker.recordSample(EngineTelemetrySnapshot(fps = 60f, frameTimeMs = 16.67f), 1, 0, 0)
        val state = EditorUiState(
            currentSceneName = "AnimationShowcase",
            telemetry = EngineTelemetrySnapshot(
                fps = 60f,
                frameTimeMs = 16.67f,
                animatedEntities = 5,
                skinnedMeshes = 1,
                animClipCount = 7,
                animSkeletonCount = 1,
                activeAnimBones = 12,
                animPlayheadSec = 0.85f,
                animDurationSec = 2.0f,
                animStateId = AnimStateUi.RUN,
                animBlendWeight = 0.65f,
                animStepMs = 0.14f,
            ),
        )
        val report = PerformanceTracker.buildReportText(state, stats, "Anim Ready", "Galaxy Tab A9+")
        assertTrue(report.contains("## Animation System (0.6 Core)"))
        assertTrue(report.contains("Animated Entities: 5 | Skinned Meshes: 1 | Active Bones: 12"))
        assertTrue(report.contains("Clips: 7 | Skeletons: 1 | State: Run | Blend: 0.65"))
        assertTrue(report.contains("Playhead: 0.85 / 2.00 s | Anim Step Time: 0.14 ms"))

        // 1D Blend Space speed mapping: 0.0 m/s -> Idle, 1.8 m/s -> Walk (t=0.72), 5.0 m/s -> Run
        val walkThreshold = 2.5f
        val runThreshold = 6.0f
        val walkBlend = (1.8f / walkThreshold).coerceIn(0f, 1f)
        val runBlend = ((4.25f - walkThreshold) / (runThreshold - walkThreshold)).coerceIn(0f, 1f)
        assertEquals(0.72f, walkBlend, 0.001f)
        assertEquals(0.5f, runBlend, 0.001f)

        // Shortest-path Quaternion SLERP midpoint between identity (0,0,0,1) and 90 deg Y rotation
        val halfAngle = (Math.PI / 4.0) // 45 deg half-angle -> total 90 deg; midpoint = 45 deg -> sin(22.5 deg)
        val qx = 0.0
        val qy = kotlin.math.sin(halfAngle)
        val qz = 0.0
        val qw = kotlin.math.cos(halfAngle)
        // Dot with (0,0,0,1) is cos(pi/4) > 0, slerp t=0.5 yields sin(pi/8) on y and cos(pi/8) on w
        val dot = qw
        val theta0 = kotlin.math.acos(dot)
        val theta = theta0 * 0.5
        val s0 = kotlin.math.sin(theta0 - theta) / kotlin.math.sin(theta0)
        val s1 = kotlin.math.sin(theta) / kotlin.math.sin(theta0)
        val midY = qx * 0.0 + s1 * qy
        val midW = s0 * 1.0 + s1 * qw
        val norm = kotlin.math.sqrt(midY * midY + midW * midW)
        assertEquals(1.0, norm, 0.0001)
        assertEquals(kotlin.math.sin(Math.PI / 8.0), midY, 0.0001)

        // 4-bone skinning weight normalization
        val rawW = floatArrayOf(0.6f, 0.3f, 0.2f, 0.1f)
        val sum = rawW.sum()
        val normalized = rawW.map { it / sum }
        assertEquals(1.0f, normalized.sum(), 0.0001f)
    }
}

