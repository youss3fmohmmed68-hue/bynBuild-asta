package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.engine.ActorMobility
import com.example.engine.ContentBrowserRepository
import com.example.engine.EditorDialogType
import com.example.engine.EntityType
import com.example.engine.EnvironmentStateUi
import com.example.engine.ExponentialHeightFogUi
import com.example.engine.MaterialUi
import com.example.engine.SceneEntityUi
import com.example.engine.SceneSerializer
import com.example.engine.ShadowQuality
import com.example.engine.SkyAtmosphereUi
import com.example.engine.Vec3Data
import com.example.engine.VolumetricCloudUi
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
class EditorUpgradeTest {

    private lateinit var context: Context
    private lateinit var repo: ContentBrowserRepository
    private lateinit var viewModel: EditorViewModel

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        File(context.filesDir, "asta_project").deleteRecursively()
        repo = ContentBrowserRepository(context)
        repo.ensureDefaultDirectories()
        viewModel = EditorViewModel()
        viewModel.attachEnvironment(repo, null)
    }

    @Test
    fun `lock prevents transform edits and blocks delete confirmation`() {
        viewModel.executeConsoleCommand("spawn cube")
        val cube = viewModel.uiState.value.entities.firstOrNull { it.type == EntityType.CUBE }
        assertNotNull(cube)
        val initialPos = cube!!.position

        viewModel.toggleEntityLocked(cube.id)
        val lockedCube = viewModel.uiState.value.entities.first { it.id == cube.id }
        assertTrue(lockedCube.locked)

        viewModel.updateEntityTransform(
            lockedCube,
            Vec3Data(99f, 50f, -12f),
            lockedCube.rotation,
            lockedCube.scale,
            recordUndo = true,
        )
        val afterTransformAttempt = viewModel.uiState.value.entities.first { it.id == cube.id }
        assertEquals(initialPos.x, afterTransformAttempt.position.x, 0.0001f)
        assertEquals(initialPos.y, afterTransformAttempt.position.y, 0.0001f)

        viewModel.requestDeleteEntities(listOf(cube.id))
        assertEquals(EditorDialogType.NONE, viewModel.uiState.value.activeDialog)
        assertTrue(viewModel.uiState.value.entities.any { it.id == cube.id })
    }

    @Test
    fun `mobility updates static and kinematic flags consistently`() {
        viewModel.executeConsoleCommand("spawn cube")
        val cube = viewModel.uiState.value.entities.first { it.type == EntityType.CUBE }

        viewModel.updateEntityMobility(cube.id, ActorMobility.STATIC)
        val asStatic = viewModel.uiState.value.entities.first { it.id == cube.id }
        assertTrue(asStatic.isStatic)
        assertFalse(asStatic.isKinematic)
        assertEquals(ActorMobility.STATIC, asStatic.effectiveMobility())

        viewModel.updateEntityMobility(cube.id, ActorMobility.STATIONARY)
        val asStationary = viewModel.uiState.value.entities.first { it.id == cube.id }
        assertFalse(asStationary.isStatic)
        assertTrue(asStationary.isKinematic)
        assertEquals(ActorMobility.STATIONARY, asStationary.effectiveMobility())

        viewModel.updateEntityMobility(cube.id, ActorMobility.MOVABLE)
        val asMovable = viewModel.uiState.value.entities.first { it.id == cube.id }
        assertFalse(asMovable.isStatic)
        assertFalse(asMovable.isKinematic)
        assertEquals(ActorMobility.MOVABLE, asMovable.effectiveMobility())
    }

    @Test
    fun `scene serializer round-trips locked and mobility and handles legacy json`() {
        val entities = listOf(
            SceneEntityUi(
                id = 10,
                parentId = 0,
                name = "LockedPillar",
                type = EntityType.CYLINDER,
                locked = true,
                mobility = ActorMobility.STATIC,
                isStatic = true,
            ),
            SceneEntityUi(
                id = 11,
                parentId = 0,
                name = "MovingCrate",
                type = EntityType.CUBE,
                locked = false,
                mobility = ActorMobility.MOVABLE,
            ),
        )
        val json = SceneSerializer.toJson(
            sceneName = "UpgradeTestScene",
            entities = entities,
            materials = listOf(MaterialUi(id = 1, name = "M_Default")),
            ambientColor = Vec3Data(0.5f, 0.5f, 0.6f),
            ambientIntensity = 0.35f,
            shadowQuality = ShadowQuality.MEDIUM,
        )
        val loaded = SceneSerializer.fromJson(json)
        assertNotNull(loaded)
        val loadedPillar = loaded!!.entities.first { it.id == 10 }
        assertTrue(loadedPillar.locked)
        assertEquals(ActorMobility.STATIC, loadedPillar.effectiveMobility())
        val loadedCrate = loaded.entities.first { it.id == 11 }
        assertFalse(loadedCrate.locked)
        assertEquals(ActorMobility.MOVABLE, loadedCrate.effectiveMobility())

        val legacyJson = """
            {"sceneName":"Legacy","version":6,"ambientColor":[0.5,0.5,0.5],"ambientIntensity":0.3,"shadowQuality":1024,
             "entities":[{"id":1,"parentId":0,"name":"OldCube","type":1,"visible":true,"castShadows":true,"receiveShadows":true,
              "materialId":1,"autoRotate":false,"position":[0,0,0],"rotation":[0,0,0],"scale":[1,1,1]}],
             "materials":[]}
        """.trimIndent()
        val legacyLoaded = SceneSerializer.fromJson(legacyJson)
        assertNotNull(legacyLoaded)
        assertFalse(legacyLoaded!!.entities.first().locked)
        assertEquals(ActorMobility.MOVABLE, legacyLoaded.entities.first().effectiveMobility())
    }

    @Test
    fun `selection suite supports all none invert similar and by type`() {
        viewModel.executeConsoleCommand("spawn cube")
        viewModel.executeConsoleCommand("spawn sphere")
        viewModel.executeConsoleCommand("spawn light")

        val allSelectable = viewModel.uiState.value.entities.filter { it.type != EntityType.GROUP }.map { it.id }.toSet()
        assertTrue(allSelectable.size >= 3)

        viewModel.selectAllMeshActors()
        assertEquals(allSelectable, viewModel.uiState.value.multiSelectIds)

        viewModel.selectNone()
        assertTrue(viewModel.uiState.value.multiSelectIds.isEmpty())
        assertEquals(0, viewModel.uiState.value.selectedEntityId)

        viewModel.selectByType(EntityType.CUBE)
        val cubeIds = viewModel.uiState.value.entities.filter { it.type == EntityType.CUBE }.map { it.id }.toSet()
        assertEquals(cubeIds, viewModel.uiState.value.multiSelectIds)

        viewModel.invertSelection()
        val invertedIds = viewModel.uiState.value.multiSelectIds
        assertTrue(cubeIds.none { it in invertedIds })
        assertTrue(invertedIds.isNotEmpty())

        val sphere = viewModel.uiState.value.entities.first { it.type == EntityType.SPHERE }
        viewModel.selectEntity(sphere.id, additive = false)
        viewModel.selectSimilar()
        val sphereIds = viewModel.uiState.value.entities.filter { it.type == EntityType.SPHERE }.map { it.id }.toSet()
        assertEquals(sphereIds, viewModel.uiState.value.multiSelectIds)
    }

    @Test
    fun `actor clipboard copy cut and paste create independent actors`() {
        viewModel.executeConsoleCommand("spawn cube")
        val initialCount = viewModel.uiState.value.entities.size
        val cube = viewModel.uiState.value.entities.first { it.type == EntityType.CUBE }
        viewModel.selectEntity(cube.id, additive = false)

        viewModel.copySelectedEntities()
        assertFalse(viewModel.uiState.value.clipboardIsCut)
        assertEquals(1, viewModel.uiState.value.clipboardEntities.size)

        viewModel.pasteEntities()
        assertEquals(initialCount + 1, viewModel.uiState.value.entities.size)

        viewModel.selectEntity(cube.id, additive = false)
        viewModel.cutSelectedEntities()
        assertTrue(viewModel.uiState.value.clipboardIsCut)
        assertEquals(initialCount, viewModel.uiState.value.entities.size)

        viewModel.pasteEntities()
        assertEquals(initialCount + 1, viewModel.uiState.value.entities.size)
    }

    @Test
    fun `delete confirmation cancel preserves actor and confirm removes actor`() {
        viewModel.executeConsoleCommand("spawn cube")
        val cube = viewModel.uiState.value.entities.first { it.type == EntityType.CUBE }
        viewModel.selectEntity(cube.id, additive = false)

        viewModel.requestDeleteSelectedEntity()
        assertEquals(EditorDialogType.CONFIRM_DELETE_ENTITY, viewModel.uiState.value.activeDialog)
        assertEquals(listOf(cube.id), viewModel.uiState.value.pendingDeleteEntityIds)

        viewModel.cancelPendingDelete()
        assertEquals(EditorDialogType.NONE, viewModel.uiState.value.activeDialog)
        assertTrue(viewModel.uiState.value.entities.any { it.id == cube.id })

        viewModel.requestDeleteSelectedEntity()
        viewModel.confirmDeletePendingEntities()
        assertEquals(EditorDialogType.NONE, viewModel.uiState.value.activeDialog)
        assertFalse(viewModel.uiState.value.entities.any { it.id == cube.id })
    }

    @Test
    fun `console executes valid commands tracks history and rejects unknown commands honestly`() {
        viewModel.executeConsoleCommand("spawn camera")
        assertTrue(viewModel.uiState.value.entities.any { it.cameraEnabled })

        viewModel.executeConsoleCommand("spawn empty")
        assertTrue(viewModel.uiState.value.entities.any { it.type == EntityType.GROUP })

        viewModel.executeConsoleCommand("lighting off")
        assertFalse(viewModel.uiState.value.lightingEnabled)
        assertEquals(0f, viewModel.uiState.value.ambientIntensity, 0.0001f)

        viewModel.executeConsoleCommand("lighting on")
        assertTrue(viewModel.uiState.value.lightingEnabled)
        assertTrue(viewModel.uiState.value.ambientIntensity > 0f)

        viewModel.executeConsoleCommand("invalid_unknown_command_xyz")
        val history = viewModel.uiState.value.consoleHistory
        val cmdHistory = viewModel.uiState.value.consoleCommandHistory
        assertTrue(cmdHistory.contains("invalid_unknown_command_xyz"))
        assertTrue(history.any { it.contains("[ERR]") && it.contains("Unsupported command") })
        assertTrue(viewModel.uiState.value.outputLogs.any { it.level == "ERR" && it.message.contains("Unsupported command") })
    }

    @Test
    fun `content browser disk ops support move copy backup autosave recent and block traversal`() {
        val sampleFile = File(context.filesDir, "asta_project/Content/Meshes/test_move.txt")
        sampleFile.parentFile?.mkdirs()
        sampleFile.writeText("mesh-data")

        val copied = repo.copyAssetToFolder("Content/Meshes/test_move.txt", "Content/Models")
        assertNotNull(copied)
        assertTrue(copied!!.path.startsWith("Content/Models/"))
        assertTrue(sampleFile.exists())

        val moved = repo.moveAsset("Content/Meshes/test_move.txt", "Content/Audio")
        assertNotNull(moved)
        assertTrue(moved!!.path.startsWith("Content/Audio/"))
        assertFalse(sampleFile.exists())

        assertNull(repo.moveAsset("../outside.txt", "Content/Audio"))
        assertNull(repo.copyAssetToFolder("Content/Audio/test_move.txt", "../../outside"))

        assertTrue(repo.saveAutoSave("MyScene", "{\"sceneName\":\"MyScene\"}"))
        assertEquals("{\"sceneName\":\"MyScene\"}", repo.loadAutoSave("MyScene"))
        assertTrue(repo.listAutoSaves().isNotEmpty())

        val backupName = repo.createBackup("MyScene", "{\"sceneName\":\"MyScene\",\"v\":1}")
        assertNotNull(backupName)
        assertTrue(repo.listBackups().contains(backupName))
        assertEquals("{\"sceneName\":\"MyScene\",\"v\":1}", repo.loadBackup(backupName!!))

        assertTrue(repo.saveRecentScenes(listOf("Alpha", "Beta")))
        assertEquals(listOf("Alpha", "Beta"), repo.loadRecentScenes())
    }

    @Test
    fun `lighting toggle layout preset and save all update editor state`() {
        val origAmbient = viewModel.uiState.value.ambientIntensity
        assertTrue(viewModel.uiState.value.lightingEnabled)

        viewModel.toggleLightingEnabled()
        assertFalse(viewModel.uiState.value.lightingEnabled)
        assertEquals(0f, viewModel.uiState.value.ambientIntensity, 0.0001f)

        viewModel.toggleLightingEnabled()
        assertTrue(viewModel.uiState.value.lightingEnabled)
        assertEquals(origAmbient, viewModel.uiState.value.ambientIntensity, 0.001f)

        viewModel.setEditorLayoutPreset("Wide Viewport")
        assertEquals("Wide Viewport", viewModel.uiState.value.activeLayoutPreset)
        assertTrue(viewModel.uiState.value.showRightPanel)
        assertEquals(250f, viewModel.uiState.value.rightPanelWidthDp, 0.01f)
        assertFalse(viewModel.uiState.value.showBottomPanel)

        viewModel.setEditorLayoutPreset("Default")
        assertEquals("Default", viewModel.uiState.value.activeLayoutPreset)
        assertTrue(viewModel.uiState.value.showRightPanel)
        assertTrue(viewModel.uiState.value.showBottomPanel)

        viewModel.executeConsoleCommand("spawn cube")
        assertTrue(viewModel.uiState.value.isDirty)
        viewModel.saveAllProjectAssets()
        assertFalse(viewModel.uiState.value.isDirty)
    }

    @Test
    fun `default level provides unreal environment actors and persists sky clouds fog`() {
        viewModel.newEmptyScene()
        val entities = viewModel.uiState.value.entities
        assertEquals("Untitled", viewModel.uiState.value.currentSceneName)
        assertTrue(entities.any { it.name == "Lighting" && it.type == EntityType.GROUP })
        assertTrue(entities.any { it.name == "DirectionalLight" && it.type == EntityType.DIRECTIONAL_LIGHT })
        assertTrue(entities.any { it.name == "ExponentialHeightFog" && it.type == EntityType.EXPONENTIAL_HEIGHT_FOG })
        assertTrue(entities.any { it.name == "SkyAtmosphere" && it.type == EntityType.SKY_ATMOSPHERE })
        assertTrue(entities.any { it.name == "SkyLight" && it.type == EntityType.SKY_LIGHT })
        assertTrue(entities.any { it.name == "VolumetricCloud" && it.type == EntityType.VOLUMETRIC_CLOUD })
        assertTrue(entities.any { it.name == "Floor" && it.type == EntityType.PLANE && it.scale.x >= 100f })
        assertTrue(entities.any { it.name == "PlayerStart" && it.type == EntityType.PLAYER_START })

        val sunsetSky = SkyAtmosphereUi(
            zenithColor = Vec3Data(0.14f, 0.22f, 0.48f),
            horizonColor = Vec3Data(0.92f, 0.56f, 0.36f),
            rayleighScatter = 1.25f,
            mieScatter = 1.4f,
            sunDiscSize = 1.3f,
            sunGlowIntensity = 1.9f,
        )
        viewModel.updateSkyAtmosphere(sunsetSky, recordUndo = true)
        viewModel.updateVolumetricCloud(VolumetricCloudUi(coverage = 0.72f, density = 1.3f, altitude = 2.1f, cloudScale = 1.2f, windSpeed = 0.03f))
        viewModel.updateExponentialHeightFog(ExponentialHeightFogUi(fogColor = Vec3Data(0.7f, 0.6f, 0.5f), density = 0.0045f, startDistance = 24f, horizonFalloff = 0.6f))

        val envBeforeSave = viewModel.uiState.value.environment
        val json = SceneSerializer.toJson(
            sceneName = "EnvTest",
            entities = entities,
            materials = listOf(MaterialUi(id = 1, name = "M_Default")),
            ambientColor = Vec3Data(0.58f, 0.72f, 0.90f),
            ambientIntensity = 0.62f,
            shadowQuality = ShadowQuality.MEDIUM,
            environment = envBeforeSave,
        )
        val loaded = SceneSerializer.fromJson(json)
        assertNotNull(loaded)
        assertEquals(0.92f, loaded!!.environment.sky.horizonColor.x, 0.001f)
        assertEquals(0.72f, loaded.environment.clouds.coverage, 0.001f)
        assertEquals(0.0045f, loaded.environment.fog.density, 0.0001f)

        viewModel.undo()
        assertEquals(EnvironmentStateUi().sky.horizonColor.x, viewModel.uiState.value.environment.sky.horizonColor.x, 0.001f)
    }
}
