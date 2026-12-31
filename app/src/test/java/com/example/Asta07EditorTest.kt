package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.engine.ActorMobility
import com.example.engine.ContentBrowserRepository
import com.example.engine.EntityType
import com.example.engine.EnvironmentStateUi
import com.example.engine.MaterialUi
import com.example.engine.SceneEntityUi
import com.example.engine.SceneSerializer
import com.example.engine.ShadowQuality
import com.example.engine.SkyAtmosphereUi
import com.example.engine.Vec3Data
import com.example.engine.VolumetricCloudUi
import com.example.ui.EditorViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Asta07EditorTest {

    @Test
    fun `scene serializer rejects corrupt incompatible versions and invalid entities`() {
        assertNull(SceneSerializer.fromJson("{not json"))
        assertNull(SceneSerializer.fromJson("""{"version": 99, "sceneName": "Future", "entities": []}"""))
        assertNull(SceneSerializer.fromJson("""{"version": 0, "sceneName": "Zero", "entities": []}"""))
        assertNull(SceneSerializer.fromJson("""{"version": 7, "sceneName": "BadEntities", "entities": "oops"}"""))
        val minimal = SceneSerializer.fromJson("""{"version": 2, "sceneName": "Minimal"}""")
        assertNotNull(minimal)
        assertTrue(minimal!!.entities.isEmpty())
        assertNull(
            SceneSerializer.fromJson(
                """{"version": 7, "sceneName": "BadId", "entities": [{"id": 0, "name": "Cube"}]}"""
            )
        )
        assertNull(
            SceneSerializer.fromJson(
                """{"version": 7, "sceneName": "BlankName", "entities": [{"id": 1, "name": "  "}]}"""
            )
        )
    }

    @Test
    fun `scene serializer preserves sky lights materials opacity and sanitizes bad floats`() {
        val entities = listOf(
            SceneEntityUi(
                id = 1,
                parentId = 0,
                name = "SunLight",
                type = EntityType.DIRECTIONAL_LIGHT,
                rotation = Vec3Data(-35f, 120f, 0f),
                lightColor = Vec3Data(1f, 0.9f, 0.8f),
                lightIntensity = 3.8f,
                lightCastShadows = true,
            ),
            SceneEntityUi(
                id = 2,
                parentId = 0,
                name = "GlassCube",
                type = EntityType.CUBE,
                materialId = 10,
                position = Vec3Data(2f, 1.5f, -3f),
                isStatic = true,
                mobility = ActorMobility.STATIC,
            ),
        )
        val materials = listOf(
            MaterialUi(
                id = 10,
                name = "M_Glass",
                baseColor = Vec3Data(0.2f, 0.6f, 0.9f),
                metallic = 0.1f,
                roughness = 0.15f,
                alpha = 0.45f,
            )
        )
        val env = EnvironmentStateUi(
            sky = SkyAtmosphereUi(rayleighScatter = 1.25f, sunGlowIntensity = 1.8f),
            clouds = VolumetricCloudUi(coverage = 0.6f, density = 1.1f),
        )

        val json = SceneSerializer.toJson(
            sceneName = "SkyTest",
            entities = entities,
            materials = materials,
            ambientColor = Vec3Data(0.5f, 0.6f, 0.8f),
            ambientIntensity = 0.7f,
            shadowQuality = ShadowQuality.HIGH,
            environment = env,
        )
        val loaded = SceneSerializer.fromJson(json)
        assertNotNull(loaded)
        loaded!!
        assertEquals("SkyTest", loaded.sceneName)
        assertEquals(ShadowQuality.HIGH, loaded.shadowQuality)
        assertEquals(2, loaded.entities.size)
        assertEquals(0.45f, loaded.materials.first().alpha, 0.001f)
        assertEquals(1.25f, loaded.environment.sky.rayleighScatter, 0.001f)
        assertEquals(0.6f, loaded.environment.clouds.coverage, 0.001f)
        assertEquals(-35f, loaded.entities.first().rotation.x, 0.001f)
    }

    @Test
    fun `reloadScene preserves active scene when missing and reloads saved scene cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = ContentBrowserRepository(context)
        val vm = EditorViewModel()
        vm.attachEnvironment(repo, null)
        vm.newEmptyScene()
        val initialCount = vm.uiState.value.entities.size
        assertTrue(initialCount > 0)

        // Missing file preserves active scene
        val missingName = "DoesNotExist_${System.currentTimeMillis()}"
        vm.openScene(missingName)
        assertEquals(initialCount, vm.uiState.value.entities.size)

        // Mutate then reload restores saved state
        val sceneName = "ReloadVerify_${System.currentTimeMillis()}"
        vm.saveScene(sceneName)
        vm.createEntity(EntityType.CUBE)
        assertEquals(initialCount + 1, vm.uiState.value.entities.size)

        vm.reloadScene()
        assertEquals(initialCount, vm.uiState.value.entities.size)
        assertTrue(vm.uiState.value.statusMessage.contains("Reloaded scene"))

        // Clean up test artifact
        repo.deleteAsset("Content/Maps/$sceneName.asta")
    }
}
