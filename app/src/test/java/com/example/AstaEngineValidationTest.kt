package com.example

import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.engine.AstaNativeBridge
import com.example.engine.ContentBrowserRepository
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
}
