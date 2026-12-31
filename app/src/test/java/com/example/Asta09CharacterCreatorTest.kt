package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.engine.AnimBlueprintDef
import com.example.engine.AnimCondOp
import com.example.engine.AnimCondParam
import com.example.engine.AssetDatabase
import com.example.engine.AssetTypeTag
import com.example.engine.CharacterCameraModeUi
import com.example.engine.CharacterStudioMode
import com.example.engine.CharacterStudioSerializers
import com.example.engine.ContentBrowserRepository
import com.example.engine.EntityType
import com.example.engine.GltfImporter
import com.example.engine.SceneEntityUi
import com.example.engine.SceneSerializer
import com.example.engine.ShadowQuality
import com.example.engine.SkeletonAssetDef
import com.example.engine.SkeletonBoneDef
import com.example.engine.SkeletonRetargetValidator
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
class Asta09CharacterCreatorTest {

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
    fun `character creator creates asset and spawns character with refs`() {
        val def = viewModel.createCharacterFromCreator(
            name = "HeroKnight",
            scale = Vec3Data(1.2f, 1.2f, 1.2f),
            location = Vec3Data(1.0f, 0.5f, 3.0f),
            rotationDeg = Vec3Data(0f, 45f, 0f),
            skeletonRef = "Skel_Humanoid12",
            animBlueprintRef = "ABP_Humanoid_Default",
            materialId = 1,
            addToScene = true,
            saveAsset = true,
        )

        assertEquals("HeroKnight", def.name)
        assertEquals("Skel_Humanoid12", def.skeletonRef)
        assertEquals("ABP_Humanoid_Default", def.animBlueprintRef)
        assertEquals(12, def.boneCount)

        val entity = viewModel.uiState.value.entities.firstOrNull { it.name == "HeroKnight" }
        assertNotNull("Character entity should be spawned in scene", entity)
        assertEquals(EntityType.SKINNED_MESH, entity!!.type)
        assertTrue(entity.characterEnabled)
        assertEquals("Skel_Humanoid12", entity.characterSkeletonRef)
        assertEquals("ABP_Humanoid_Default", entity.characterAnimBlueprintRef)
        assertEquals(1.2f, entity.scale.x, 0.001f)
        assertEquals(45f, entity.rotation.y, 0.001f)
        assertTrue(viewModel.uiState.value.characterAssets.any { it.name == "HeroKnight" })
    }

    @Test
    fun `scene serializer v9 round trips character refs and preserves v8 compatibility`() {
        val character = SceneEntityUi(
            id = 7,
            parentId = 0,
            name = "Ranger",
            type = EntityType.SKINNED_MESH,
            materialId = 2,
            position = Vec3Data(2f, 0f, -1f),
            rotation = Vec3Data(0f, 90f, 0f),
            scale = Vec3Data(1.1f, 1.1f, 1.1f),
            characterEnabled = true,
            characterCameraMode = CharacterCameraModeUi.FIRST_PERSON,
            characterMoveSpeed = 5.5f,
            characterCrouchHeight = 1.05f,
            characterMeshRef = "Content/Characters/Ranger.achar",
            characterSkeletonRef = "Skel_Humanoid12",
            characterAnimBlueprintRef = "ABP_Ranger",
            characterAvailableParts = listOf("Body", "Helmet", "Cape"),
            characterHiddenParts = setOf("Cape"),
            characterMaterialSlotRefs = mapOf("Armor" to "M_Steel", "Trim" to "M_Gold"),
        )

        val v9Json = SceneSerializer.toJson(
            sceneName = "StudioLevel",
            entities = listOf(character),
            materials = emptyList(),
            ambientColor = Vec3Data(0.5f, 0.6f, 0.7f),
            ambientIntensity = 0.3f,
            shadowQuality = ShadowQuality.HIGH,
        )
        assertTrue("Serialized scene must declare version 10", v9Json.contains("\"version\": 10"))

        val loadedV9 = SceneSerializer.fromJson(v9Json)
        assertNotNull(loadedV9)
        val c = loadedV9!!.entities.single()
        assertEquals("Content/Characters/Ranger.achar", c.characterMeshRef)
        assertEquals("Skel_Humanoid12", c.characterSkeletonRef)
        assertEquals("ABP_Ranger", c.characterAnimBlueprintRef)
        assertEquals(listOf("Body", "Helmet", "Cape"), c.characterAvailableParts)
        assertEquals(setOf("Cape"), c.characterHiddenParts)
        assertEquals("M_Steel", c.characterMaterialSlotRefs["Armor"])
        assertEquals(CharacterCameraModeUi.FIRST_PERSON, c.characterCameraMode)
        assertEquals(5.5f, c.characterMoveSpeed, 0.001f)

        // Verify v8 backward compatibility
        val legacyV8 = """
            {
              "sceneName": "LegacyV8",
              "version": 8,
              "entities": [
                {
                  "id": 1,
                  "name": "OldHero",
                  "type": "SKINNED_MESH",
                  "characterEnabled": true,
                  "characterMoveSpeed": 4.8,
                  "characterCameraMode": 0
                }
              ]
            }
        """.trimIndent()
        val loadedV8 = SceneSerializer.fromJson(legacyV8)
        assertNotNull("Legacy v8 scene must still load", loadedV8)
        assertEquals("OldHero", loadedV8!!.entities.single().name)
        assertEquals(4.8f, loadedV8.entities.single().characterMoveSpeed, 0.001f)
    }

    @Test
    fun `skeleton asset serializer and native payload preserve hierarchy`() {
        val skel = SkeletonAssetDef.defaultHumanoid12()
        assertEquals(12, skel.bones.size)
        val payload = skel.toNativePayload()
        assertTrue(payload.contains("Root,-1,"))
        assertTrue(payload.contains("Hips,0,"))
        assertTrue(payload.contains("Foot_L,9,"))

        val json = CharacterStudioSerializers.skeletonToJson(skel)
        val restored = CharacterStudioSerializers.skeletonFromJson(json)
        assertNotNull(restored)
        assertEquals(skel.name, restored!!.name)
        assertEquals(skel.bones.size, restored.bones.size)
        assertEquals(skel.bones[4].name, restored.bones[4].name)
        assertEquals(skel.bones[4].parentIndex, restored.bones[4].parentIndex)
    }

    @Test
    fun `bone transform override and reset pose are non destructive`() {
        val def = viewModel.createCharacterFromCreator(
            name = "PoseTester",
            scale = Vec3Data(1f, 1f, 1f),
            location = Vec3Data(),
            rotationDeg = Vec3Data(),
            skeletonRef = "Skel_Humanoid12",
            animBlueprintRef = "ABP_Humanoid_Default",
            materialId = 1,
            addToScene = true,
            saveAsset = false,
        )
        val entity = viewModel.uiState.value.entities.first { it.name == def.name }
        val originalSkel = viewModel.uiState.value.skeletonAssets.first { it.id == "Skel_Humanoid12" }

        viewModel.selectSkeletonBone(entity.id, 4)
        assertEquals(4, viewModel.uiState.value.selectedBoneIndex)

        viewModel.setBoneTransformOverride(
            entityId = entity.id,
            boneIndex = 4,
            posOffset = Vec3Data(0f, 0.1f, 0f),
            rotOffsetDeg = Vec3Data(15f, -20f, 0f),
            scaleMul = Vec3Data(1.2f, 1.2f, 1.2f),
        )
        val ov = viewModel.uiState.value.boneOverridesByEntity[entity.id]?.get(4)
        assertNotNull(ov)
        assertEquals(15f, ov!!.rotOffsetDeg.x, 0.001f)
        // Base skeleton asset remains untouched (non-destructive)
        assertEquals(0f, originalSkel.bones[4].rotationDeg.x, 0.001f)

        viewModel.resetBoneOverride(entity.id, 4)
        assertNull(viewModel.uiState.value.boneOverridesByEntity[entity.id]?.get(4))

        viewModel.setBoneTransformOverride(entity.id, 2, Vec3Data(), Vec3Data(5f, 0f, 0f), Vec3Data(1f, 1f, 1f))
        viewModel.resetSkeletonPose(entity.id)
        assertTrue(viewModel.uiState.value.boneOverridesByEntity[entity.id].isNullOrEmpty())
    }

    @Test
    fun `animation blueprint crud and json round trip work cleanly`() {
        val bp = viewModel.createAnimBlueprint("ABP_TestSoldier")
        assertEquals(5, bp.states.size)

        viewModel.addAnimState(bp.id, "CrouchWalk", "")
        var updated = viewModel.uiState.value.animBlueprints.first { it.id == bp.id }
        assertEquals(6, updated.states.size)
        val newState = updated.states.last()

        viewModel.connectAnimStates(
            bpId = bp.id,
            fromStateId = "state_crouch",
            toStateId = newState.id,
            param = AnimCondParam.SPEED,
            op = AnimCondOp.GTE,
            threshold = 0.6f,
            blendSec = 0.18f,
        )
        updated = viewModel.uiState.value.animBlueprints.first { it.id == bp.id }
        assertTrue(updated.transitions.any { it.toStateId == newState.id })

        viewModel.setDefaultAnimState(bp.id, "state_walk")
        updated = viewModel.uiState.value.animBlueprints.first { it.id == bp.id }
        assertEquals("state_walk", updated.defaultStateId)
        assertEquals(1, updated.defaultStateNativeIndex())

        val serialized = CharacterStudioSerializers.animBlueprintToJson(updated)
        val deserialized = CharacterStudioSerializers.animBlueprintFromJson(serialized)
        assertNotNull(deserialized)
        assertEquals(updated.id, deserialized!!.id)
        assertEquals(updated.states.size, deserialized.states.size)
        assertEquals(updated.transitions.size, deserialized.transitions.size)

        viewModel.deleteAnimState(bp.id, newState.id)
        updated = viewModel.uiState.value.animBlueprints.first { it.id == bp.id }
        assertEquals(5, updated.states.size)
        assertFalse(updated.transitions.any { it.toStateId == newState.id })
    }

    @Test
    fun `retarget validator accurately reports exact alias and incompatible skeletons`() {
        val src = SkeletonAssetDef.defaultHumanoid12()
        // 1. Exact match -> 100% compatible
        val exact = SkeletonRetargetValidator.analyze(src, src)
        assertTrue(exact.isCompatible)
        assertEquals(100, exact.compatibilityPercent)
        assertTrue(exact.missingTargetBones.isEmpty())

        // 2. Alias match (Mixamo-style naming) -> compatible
        val mixamo = SkeletonAssetDef(
            id = "Skel_Mixamo",
            name = "Skel_Mixamo",
            bones = listOf(
                SkeletonBoneDef(0, "Armature", -1),
                SkeletonBoneDef(1, "mixamorig:Hips", 0),
                SkeletonBoneDef(2, "mixamorig:Spine", 1),
                SkeletonBoneDef(3, "mixamorig:Spine2", 2),
                SkeletonBoneDef(4, "mixamorig:Head", 3),
                SkeletonBoneDef(5, "mixamorig:LeftShoulder", 3),
                SkeletonBoneDef(6, "mixamorig:LeftArm", 5),
                SkeletonBoneDef(7, "mixamorig:RightShoulder", 3),
                SkeletonBoneDef(8, "mixamorig:RightArm", 7),
                SkeletonBoneDef(9, "mixamorig:LeftUpLeg", 1),
                SkeletonBoneDef(10, "mixamorig:RightUpLeg", 1),
                SkeletonBoneDef(11, "mixamorig:LeftFoot", 9),
            ),
        )
        val aliasReport = SkeletonRetargetValidator.analyze(src, mixamo)
        assertTrue("Mixamo aliases should be compatible", aliasReport.isCompatible)
        assertEquals(100, aliasReport.compatibilityPercent)
        assertTrue(aliasReport.mappings.none { it.exactMatch && it.sourceBone == "Hips" })

        // 3. Incompatible non-humanoid skeleton -> honestly rejected!
        val spider = SkeletonAssetDef(
            id = "Skel_Spider",
            name = "Skel_Spider",
            bones = listOf(
                SkeletonBoneDef(0, "Thorax", -1),
                SkeletonBoneDef(1, "Mandible_L", 0),
                SkeletonBoneDef(2, "Mandible_R", 0),
                SkeletonBoneDef(3, "Abdomen_Tip", 0),
            ),
        )
        val badReport = SkeletonRetargetValidator.analyze(src, spider)
        assertFalse("Unrelated skeleton must be rejected honestly", badReport.isCompatible)
        assertEquals(0, badReport.compatibilityPercent)
        assertEquals(4, badReport.missingTargetBones.size)
        assertEquals(12, badReport.unmappedSourceBones.size)
    }

    @Test
    fun `toggle character mesh part and studio open close work`() {
        viewModel.openCharacterStudio(CharacterStudioMode.SKELETON_EDITOR)
        assertEquals(CharacterStudioMode.SKELETON_EDITOR, viewModel.uiState.value.characterStudioMode)
        assertTrue(viewModel.uiState.value.skeletonDebugVisible)

        viewModel.closeCharacterStudio()
        assertEquals(CharacterStudioMode.NONE, viewModel.uiState.value.characterStudioMode)

        viewModel.createCharacterFromCreator(
            name = "ModularChar",
            scale = Vec3Data(1f, 1f, 1f),
            location = Vec3Data(),
            rotationDeg = Vec3Data(),
            skeletonRef = "Skel_Humanoid12",
            animBlueprintRef = "ABP_Humanoid_Default",
            materialId = 1,
            addToScene = true,
            saveAsset = false,
        )
        val ent = viewModel.uiState.value.entities.first { it.name == "ModularChar" }
        assertTrue(ent.characterHiddenParts.isEmpty())
        viewModel.toggleCharacterMeshPart(ent.id, "Helmet")
        assertTrue("Helmet" in viewModel.uiState.value.entities.first { it.id == ent.id }.characterHiddenParts)
        viewModel.toggleCharacterMeshPart(ent.id, "Helmet")
        assertFalse("Helmet" in viewModel.uiState.value.entities.first { it.id == ent.id }.characterHiddenParts)
    }

    @Test
    fun `gltf importer rejects invalid bytes and asset database classifies v9 types`() {
        val importer = GltfImporter(repo)
        assertNull(importer.parseModelBytes(byteArrayOf(), "Empty"))
        assertNull(importer.parseModelBytes("not a gltf or glb".toByteArray(), "Invalid"))

        assertEquals(AssetTypeTag.SKELETON, AssetTypeTag.infer("Content/Skeletons/Skel_Humanoid12.askel", "askel"))
        assertEquals(AssetTypeTag.ANIM_BLUEPRINT, AssetTypeTag.infer("Content/AnimationBlueprints/ABP_Hero.aabp", "aabp"))
        assertEquals(AssetTypeTag.CHARACTER, AssetTypeTag.infer("Content/Characters/Hero.achar.json", "json"))
        assertEquals(AssetTypeTag.ANIMATION, AssetTypeTag.infer("Content/RetargetConfigs/RT_A_to_B.aretarget", "aretarget"))
        val db = AssetDatabase(repo.resolveFile("."))
        assertNotNull(db)
    }
}
