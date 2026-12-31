package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.engine.CharacterCameraModeUi
import com.example.engine.ContentBrowserRepository
import com.example.engine.EntityType
import com.example.engine.MobileControlsConfig
import com.example.engine.SceneEntityUi
import com.example.engine.SceneSerializer
import com.example.engine.ShadowQuality
import com.example.engine.Vec3Data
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
class Asta08CharacterTest {

    @Test
    fun `scene serializer v8 round-trips full character camera and capsule settings`() {
        val player = SceneEntityUi(
            id = 42,
            parentId = 0,
            name = "Hero_08",
            type = EntityType.SKINNED_MESH,
            position = Vec3Data(1f, 0.2f, -4f),
            physicsEnabled = true,
            collisionEnabled = true,
            animEnabled = true,
            animUseStateMachine = true,
            characterEnabled = true,
            characterMoveSpeed = 5.2f,
            characterRunMult = 1.85f,
            characterCrouchSpeedMult = 0.45f,
            characterJumpVel = 6.9f,
            characterCapsuleRadius = 0.42f,
            characterCapsuleHeight = 1.92f,
            characterCrouchHeight = 1.10f,
            characterGravityScale = 1.35f,
            characterFollowCam = true,
            characterCameraMode = CharacterCameraModeUi.FIRST_PERSON,
            characterCameraCollision = false,
            characterFollowDistance = 6.2f,
            characterFollowHeight = 2.05f,
        )

        val json = SceneSerializer.toJson(
            sceneName = "CharacterArena",
            entities = listOf(player),
            materials = emptyList(),
            ambientColor = Vec3Data(0.4f, 0.45f, 0.5f),
            ambientIntensity = 0.6f,
            shadowQuality = ShadowQuality.MEDIUM,
        )
        val loaded = SceneSerializer.fromJson(json)
        assertNotNull(loaded)
        loaded!!
        assertEquals(10, loaded.schemaVersion)
        assertEquals(1, loaded.entities.size)
        val e = loaded.entities.first()
        assertTrue(e.characterEnabled)
        assertEquals(5.2f, e.characterMoveSpeed, 0.001f)
        assertEquals(1.85f, e.characterRunMult, 0.001f)
        assertEquals(0.45f, e.characterCrouchSpeedMult, 0.001f)
        assertEquals(6.9f, e.characterJumpVel, 0.001f)
        assertEquals(0.42f, e.characterCapsuleRadius, 0.001f)
        assertEquals(1.92f, e.characterCapsuleHeight, 0.001f)
        assertEquals(1.10f, e.characterCrouchHeight, 0.001f)
        assertEquals(1.35f, e.characterGravityScale, 0.001f)
        assertEquals(CharacterCameraModeUi.FIRST_PERSON, e.characterCameraMode)
        assertFalse(e.characterCameraCollision)
        assertEquals(6.2f, e.characterFollowDistance, 0.001f)
        assertEquals(2.05f, e.characterFollowHeight, 0.001f)
    }

    @Test
    fun `scene serializer remains backward compatible with v7 character payloads`() {
        val v7Json = """
            {
              "version": 7,
              "sceneName": "Legacy07",
              "entities": [
                {
                  "id": 7,
                  "name": "LegacyPlayer",
                  "type": 14,
                  "characterEnabled": true,
                  "characterMoveSpeed": 4.8,
                  "characterRunMult": 1.6,
                  "characterJumpVel": 5.5,
                  "characterFollowCam": true
                }
              ]
            }
        """.trimIndent()
        val loaded = SceneSerializer.fromJson(v7Json)
        assertNotNull(loaded)
        val e = loaded!!.entities.first()
        assertEquals(7, loaded.schemaVersion)
        assertEquals(CharacterCameraModeUi.THIRD_PERSON, e.characterCameraMode)
        assertTrue(e.characterCameraCollision)
        assertEquals(0.55f, e.characterCrouchSpeedMult, 0.001f)
        assertEquals(1.05f, e.characterCrouchHeight, 0.001f)
        assertEquals(1.78f, e.characterCapsuleHeight, 0.001f)
        assertEquals(0.38f, e.characterCapsuleRadius, 0.001f)
        assertEquals(1.0f, e.characterGravityScale, 0.001f)
    }

    @Test
    fun `createPlayableCharacter configures physics animation camera and cycles camera modes`() {
        val vm = EditorViewModel()
        vm.createPlayableCharacter()
        val player = vm.uiState.value.entities.firstOrNull { it.characterEnabled }
        assertNotNull(player)
        player!!
        assertTrue(player.physicsEnabled)
        assertTrue(player.collisionEnabled)
        assertTrue(player.animEnabled)
        assertTrue(player.animUseStateMachine)
        assertTrue(player.cameraEnabled)
        assertEquals(CharacterCameraModeUi.THIRD_PERSON, player.characterCameraMode)
        assertTrue(player.characterFollowCam)

        vm.cycleCharacterCameraMode()
        var current = vm.uiState.value.entities.first { it.id == player.id }
        assertEquals(CharacterCameraModeUi.FIRST_PERSON, current.characterCameraMode)
        assertTrue(current.characterFollowCam)

        vm.cycleCharacterCameraMode()
        current = vm.uiState.value.entities.first { it.id == player.id }
        assertEquals(CharacterCameraModeUi.FREE, current.characterCameraMode)
        assertFalse(current.characterFollowCam)

        vm.cycleCharacterCameraMode()
        current = vm.uiState.value.entities.first { it.id == player.id }
        assertEquals(CharacterCameraModeUi.THIRD_PERSON, current.characterCameraMode)
        assertTrue(current.characterFollowCam)
    }

    @Test
    fun `updateCharacterComponent keeps crouch height strictly below capsule height`() {
        val vm = EditorViewModel()
        vm.createPlayableCharacter()
        val player = vm.uiState.value.entities.first { it.characterEnabled }
        vm.updateCharacterComponent(
            player.copy(characterCapsuleHeight = 1.40f, characterCrouchHeight = 2.00f),
            recordUndo = false,
        )
        val updated = vm.uiState.value.entities.first { it.id == player.id }
        assertTrue(updated.characterCrouchHeight < updated.characterCapsuleHeight)
    }

    @Test
    fun `mobile controls config persists clamps and resets cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = ContentBrowserRepository(context)
        val custom = MobileControlsConfig(
            joystickOffsetX = 48f,
            joystickOffsetY = -24f,
            joystickScale = 1.25f,
            actionsOffsetX = -30f,
            actionsOffsetY = -12f,
            actionsScale = 1.15f,
            opacity = 0.72f,
        )
        assertTrue(repo.saveMobileControlsConfig(custom))
        val loaded = repo.loadMobileControlsConfig()
        assertEquals(48f, loaded.joystickOffsetX, 0.001f)
        assertEquals(-24f, loaded.joystickOffsetY, 0.001f)
        assertEquals(1.25f, loaded.joystickScale, 0.001f)
        assertEquals(0.72f, loaded.opacity, 0.001f)

        val vm = EditorViewModel()
        vm.updateMobileControlsConfig(
            MobileControlsConfig(joystickScale = 9.0f, actionsScale = 0.1f, opacity = 0.0f),
            persist = false,
        )
        val clamped = vm.uiState.value.mobileControlsConfig
        assertEquals(1.5f, clamped.joystickScale, 0.001f)
        assertEquals(0.7f, clamped.actionsScale, 0.001f)
        assertEquals(0.35f, clamped.opacity, 0.001f)

        vm.resetMobileControlsConfig()
        assertEquals(MobileControlsConfig(), vm.uiState.value.mobileControlsConfig)
    }

    @Test
    fun `play pause stop resets editingMobileControls and guards hud editor to play mode`() {
        val vm = EditorViewModel()
        vm.createPlayableCharacter()

        // HUD editor cannot open outside Play Mode
        vm.setEditingMobileControls(true)
        assertFalse(vm.uiState.value.editingMobileControls)

        // Play Mode
        vm.togglePlayStop()
        assertTrue(vm.uiState.value.isPlaying)
        assertFalse(vm.uiState.value.simPaused)

        // Open HUD editor in Play Mode
        vm.setEditingMobileControls(true)
        assertTrue(vm.uiState.value.editingMobileControls)

        // Pause
        vm.togglePauseSimulation()
        assertTrue(vm.uiState.value.simPaused)

        // Stop restores clean Editor state
        vm.togglePlayStop()
        assertFalse(vm.uiState.value.isPlaying)
        assertFalse(vm.uiState.value.simPaused)
        assertFalse(vm.uiState.value.editingMobileControls)
    }
}
