package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.engine.CharacterAssetDef
import com.example.engine.CharacterBodyType
import com.example.engine.CharacterCameraModeUi
import com.example.engine.CharacterPartCategory
import com.example.engine.CharacterStudioSerializers
import com.example.engine.ContentBrowserRepository
import com.example.engine.EntityType
import com.example.engine.GltfImporter
import com.example.engine.MaterialUi
import com.example.engine.SceneEntityUi
import com.example.engine.SceneSerializer
import com.example.engine.ShadowQuality
import com.example.engine.Vec3Data
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CharacterSystem011Test {

    private lateinit var context: Context
    private lateinit var repo: ContentBrowserRepository
    private lateinit var importer: GltfImporter

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        repo = ContentBrowserRepository(context)
        repo.ensureDefaultDirectories()
        importer = GltfImporter(repo)
    }

    private fun packGlb(jsonObj: JSONObject, binBytes: ByteArray): ByteArray {
        val rawJson = jsonObj.toString().toByteArray(Charsets.UTF_8)
        val jsonPad = (4 - (rawJson.size % 4)) % 4
        val jsonChunk = ByteArray(rawJson.size + jsonPad) { idx ->
            if (idx < rawJson.size) rawJson[idx] else 0x20.toByte()
        }
        val binPad = (4 - (binBytes.size % 4)) % 4
        val binChunk = ByteArray(binBytes.size + binPad) { idx ->
            if (idx < binBytes.size) binBytes[idx] else 0x00.toByte()
        }
        val hasBin = binChunk.isNotEmpty()
        val totalLen = 12 + 8 + jsonChunk.size + (if (hasBin) 8 + binChunk.size else 0)
        val bb = ByteBuffer.allocate(totalLen).order(ByteOrder.LITTLE_ENDIAN)
        bb.putInt(0x46546C67)
        bb.putInt(2)
        bb.putInt(totalLen)
        bb.putInt(jsonChunk.size)
        bb.putInt(0x4E4F534A)
        bb.put(jsonChunk)
        if (hasBin) {
            bb.putInt(binChunk.size)
            bb.putInt(0x004E4942)
            bb.put(binChunk)
        }
        return bb.array()
    }

    private fun appendAligned(out: ByteArrayOutputStream, data: ByteArray): Pair<Int, Int> {
        val pad = (4 - (out.size() % 4)) % 4
        repeat(pad) { out.write(0) }
        val offset = out.size()
        out.write(data)
        return offset to data.size
    }

    private fun floatsToBytes(values: FloatArray): ByteArray {
        val bb = ByteBuffer.allocate(values.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        values.forEach { bb.putFloat(it) }
        return bb.array()
    }

    private fun shortsToBytes(values: IntArray): ByteArray {
        val bb = ByteBuffer.allocate(values.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        values.forEach { bb.putShort(it.toShort()) }
        return bb.array()
    }

    private fun identityMat4Bytes(): ByteArray = floatsToBytes(
        floatArrayOf(
            1f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f,
            0f, 0f, 1f, 0f,
            0f, 0f, 0f, 1f,
        )
    )

    private fun tinyPngBytes(): ByteArray = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
        0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
        0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01,
        0x08, 0x06, 0x00, 0x00, 0x00, 0x1F, 0x15, 0xC4.toByte(),
        0x89.toByte(), 0x00, 0x00, 0x00, 0x0D, 0x49, 0x44, 0x41,
        0x54, 0x78, 0x9C.toByte(), 0x63, 0xF8.toByte(), 0xCF.toByte(), 0xC0.toByte(), 0xF0.toByte(),
        0x1F, 0x00, 0x05, 0x00, 0x01, 0xFF.toByte(), 0x89.toByte(), 0x99.toByte(),
        0x3D, 0x1D, 0x00, 0x00, 0x00, 0x00, 0x49, 0x45,
        0x4E, 0x44, 0xAE.toByte(), 0x42, 0x60, 0x82.toByte(),
    )

    private fun buildCharacterGlb(
        modelName: String,
        includeSkin: Boolean,
        includeMorphTargets: Boolean,
        includeRootMotionClip: Boolean,
        includeInPlaceClip: Boolean,
        includeAlbedoTexture: Boolean,
    ): ByteArray {
        val bin = ByteArrayOutputStream()
        val (posOff, posLen) = appendAligned(bin, floatsToBytes(floatArrayOf(0f, 0f, 0f, 1f, 0f, 0f, 0f, 1.8f, 0f)))
        val (normOff, normLen) = appendAligned(bin, floatsToBytes(floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f)))
        val (idxOff, idxLen) = appendAligned(bin, shortsToBytes(intArrayOf(0, 1, 2)))

        val bufferViews = JSONArray()
            .put(JSONObject().put("buffer", 0).put("byteOffset", posOff).put("byteLength", posLen))
            .put(JSONObject().put("buffer", 0).put("byteOffset", normOff).put("byteLength", normLen))
            .put(JSONObject().put("buffer", 0).put("byteOffset", idxOff).put("byteLength", idxLen))
        val accessors = JSONArray()
            .put(JSONObject().put("bufferView", 0).put("componentType", 5126).put("count", 3).put("type", "VEC3"))
            .put(JSONObject().put("bufferView", 1).put("componentType", 5126).put("count", 3).put("type", "VEC3"))
            .put(JSONObject().put("bufferView", 2).put("componentType", 5123).put("count", 3).put("type", "SCALAR"))

        val attrs = JSONObject().put("POSITION", 0).put("NORMAL", 1)

        var jointsAccessor = -1
        var weightsAccessor = -1
        var ibmAccessor = -1
        if (includeSkin) {
            val (jOff, jLen) = appendAligned(bin, shortsToBytes(intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)))
            val (wOff, wLen) = appendAligned(bin, floatsToBytes(floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f)))
            val (mOff, mLen) = appendAligned(bin, identityMat4Bytes())
            val jView = bufferViews.length()
            bufferViews.put(JSONObject().put("buffer", 0).put("byteOffset", jOff).put("byteLength", jLen))
            val wView = bufferViews.length()
            bufferViews.put(JSONObject().put("buffer", 0).put("byteOffset", wOff).put("byteLength", wLen))
            val mView = bufferViews.length()
            bufferViews.put(JSONObject().put("buffer", 0).put("byteOffset", mOff).put("byteLength", mLen))

            jointsAccessor = accessors.length()
            accessors.put(JSONObject().put("bufferView", jView).put("componentType", 5123).put("count", 3).put("type", "VEC4"))
            weightsAccessor = accessors.length()
            accessors.put(JSONObject().put("bufferView", wView).put("componentType", 5126).put("count", 3).put("type", "VEC4"))
            ibmAccessor = accessors.length()
            accessors.put(JSONObject().put("bufferView", mView).put("componentType", 5126).put("count", 1).put("type", "MAT4"))
            attrs.put("JOINTS_0", jointsAccessor).put("WEIGHTS_0", weightsAccessor)
        }

        val prim = JSONObject().put("attributes", attrs).put("indices", 2)
        if (includeAlbedoTexture) {
            prim.put("material", 0)
        }

        val meshObj = JSONObject().put("name", modelName)
        if (includeMorphTargets) {
            val (tOff, tLen) = appendAligned(bin, floatsToBytes(floatArrayOf(0f, 0.05f, 0f, 0f, 0.05f, 0f, 0f, 0.05f, 0f)))
            val tView = bufferViews.length()
            bufferViews.put(JSONObject().put("buffer", 0).put("byteOffset", tOff).put("byteLength", tLen))
            val tAcc = accessors.length()
            accessors.put(JSONObject().put("bufferView", tView).put("componentType", 5126).put("count", 3).put("type", "VEC3"))
            prim.put(
                "targets", JSONArray()
                    .put(JSONObject().put("POSITION", tAcc))
                    .put(JSONObject().put("POSITION", tAcc))
            )
            meshObj.put("extras", JSONObject().put("targetNames", JSONArray().put("Smile").put("Blink")))
        }
        meshObj.put("primitives", JSONArray().put(prim))

        val nodes = JSONArray()
        val meshNode = JSONObject().put("name", modelName).put("mesh", 0)
        if (includeSkin) {
            nodes.put(JSONObject().put("name", "Hips").put("translation", JSONArray().put(0.0).put(0.95).put(0.0)))
            meshNode.put("skin", 0)
            nodes.put(meshNode)
        } else {
            nodes.put(meshNode)
        }

        val root = JSONObject()
            .put("asset", JSONObject().put("version", "2.0"))
            .put("buffers", JSONArray().put(JSONObject().put("byteLength", bin.size())))
            .put("bufferViews", bufferViews)
            .put("accessors", accessors)
            .put("meshes", JSONArray().put(meshObj))
            .put("nodes", nodes)
            .put("scenes", JSONArray().put(JSONObject().put("nodes", JSONArray().put(0))))
            .put("scene", 0)

        if (includeSkin) {
            root.put(
                "skins", JSONArray().put(
                    JSONObject()
                        .put("name", "${modelName}_Rig")
                        .put("joints", JSONArray().put(0))
                        .put("inverseBindMatrices", ibmAccessor)
                )
            )
        }

        if (includeAlbedoTexture) {
            val (imgOff, imgLen) = appendAligned(bin, tinyPngBytes())
            val imgView = bufferViews.length()
            bufferViews.put(JSONObject().put("buffer", 0).put("byteOffset", imgOff).put("byteLength", imgLen))
            root.put("images", JSONArray().put(JSONObject().put("bufferView", imgView).put("mimeType", "image/png")))
            root.put("textures", JSONArray().put(JSONObject().put("source", 0)))
            root.put(
                "materials", JSONArray().put(
                    JSONObject()
                        .put("name", "${modelName}_SkinMat")
                        .put("pbrMetallicRoughness", JSONObject().put("baseColorTexture", JSONObject().put("index", 0)))
                )
            )
            // Update buffer length after image append
            root.getJSONArray("buffers").getJSONObject(0).put("byteLength", bin.size())
        }

        val animations = JSONArray()
        if (includeSkin && includeRootMotionClip) {
            val (timeOff, timeLen) = appendAligned(bin, floatsToBytes(floatArrayOf(0f, 1.0f)))
            val (trOff, trLen) = appendAligned(bin, floatsToBytes(floatArrayOf(0f, 0.95f, 0f, 0f, 0.95f, 1.4f)))
            val timeView = bufferViews.length()
            bufferViews.put(JSONObject().put("buffer", 0).put("byteOffset", timeOff).put("byteLength", timeLen))
            val trView = bufferViews.length()
            bufferViews.put(JSONObject().put("buffer", 0).put("byteOffset", trOff).put("byteLength", trLen))
            val timeAcc = accessors.length()
            accessors.put(JSONObject().put("bufferView", timeView).put("componentType", 5126).put("count", 2).put("type", "SCALAR"))
            val trAcc = accessors.length()
            accessors.put(JSONObject().put("bufferView", trView).put("componentType", 5126).put("count", 2).put("type", "VEC3"))
            animations.put(
                JSONObject()
                    .put("name", "Walk_Forward")
                    .put("samplers", JSONArray().put(JSONObject().put("input", timeAcc).put("output", trAcc).put("interpolation", "LINEAR")))
                    .put("channels", JSONArray().put(JSONObject().put("sampler", 0).put("target", JSONObject().put("node", 0).put("path", "translation"))))
            )
        }
        if (includeSkin && includeInPlaceClip) {
            val (timeOff, timeLen) = appendAligned(bin, floatsToBytes(floatArrayOf(0f, 1.0f)))
            val (trOff, trLen) = appendAligned(bin, floatsToBytes(floatArrayOf(0f, 0.95f, 0f, 0f, 0.97f, 0.01f)))
            val timeView = bufferViews.length()
            bufferViews.put(JSONObject().put("buffer", 0).put("byteOffset", timeOff).put("byteLength", timeLen))
            val trView = bufferViews.length()
            bufferViews.put(JSONObject().put("buffer", 0).put("byteOffset", trOff).put("byteLength", trLen))
            val timeAcc = accessors.length()
            accessors.put(JSONObject().put("bufferView", timeView).put("componentType", 5126).put("count", 2).put("type", "SCALAR"))
            val trAcc = accessors.length()
            accessors.put(JSONObject().put("bufferView", trView).put("componentType", 5126).put("count", 2).put("type", "VEC3"))
            animations.put(
                JSONObject()
                    .put("name", "Idle_Breathing")
                    .put("samplers", JSONArray().put(JSONObject().put("input", timeAcc).put("output", trAcc).put("interpolation", "LINEAR")))
                    .put("channels", JSONArray().put(JSONObject().put("sampler", 0).put("target", JSONObject().put("node", 0).put("path", "translation"))))
            )
        }
        if (animations.length() > 0) {
            root.put("animations", animations)
            root.getJSONArray("buffers").getJSONObject(0).put("byteLength", bin.size())
        }

        return packGlb(root, bin.toByteArray())
    }

    @Test
    fun glbMorphTargetParsingAndHonestMissingMorphWarning() {
        val withMorphs = File(context.cacheDir, "Female_Hero_Morphs.glb")
        withMorphs.writeBytes(
            buildCharacterGlb(
                modelName = "Female_Hero_Morphs",
                includeSkin = true,
                includeMorphTargets = true,
                includeRootMotionClip = false,
                includeInPlaceClip = true,
                includeAlbedoTexture = false,
            )
        )
        val parsedWithMorphs = requireNotNull(importer.parseModel(withMorphs))
        assertEquals(listOf("Smile", "Blink"), parsedWithMorphs.morphTargetNames)
        assertEquals(CharacterBodyType.FEMALE, parsedWithMorphs.characterBodyType)
        withMorphs.delete()

        val noMorphs = File(context.cacheDir, "Male_Soldier.glb")
        noMorphs.writeBytes(
            buildCharacterGlb(
                modelName = "Male_Soldier",
                includeSkin = true,
                includeMorphTargets = false,
                includeRootMotionClip = false,
                includeInPlaceClip = false,
                includeAlbedoTexture = false,
            )
        )
        val parsedNoMorphs = requireNotNull(importer.parseModel(noMorphs))
        assertTrue(parsedNoMorphs.morphTargetNames.isEmpty())
        assertTrue(parsedNoMorphs.warnings.any { it.contains("morph", ignoreCase = true) })
        assertEquals(CharacterBodyType.MALE, parsedNoMorphs.characterBodyType)
        noMorphs.delete()
    }

    @Test
    fun unriggedHumanStatueDoesNotFabricateSkeletonOrWeights() {
        val statue = File(context.cacheDir, "HumanStatues.glb")
        statue.writeBytes(
            buildCharacterGlb(
                modelName = "HumanStatues",
                includeSkin = false,
                includeMorphTargets = false,
                includeRootMotionClip = false,
                includeInPlaceClip = false,
                includeAlbedoTexture = false,
            )
        )
        val parsed = requireNotNull(importer.parseModel(statue))
        assertFalse(parsed.isCharacter)
        assertTrue(parsed.bones.isEmpty())
        assertTrue(parsed.primitives.all { !it.isSkinned })
        statue.delete()
    }

    @Test
    fun rootMotionDetectionDistinguishesLocomotionFromInPlaceClip() {
        val glb = File(context.cacheDir, "Male_Runner.glb")
        glb.writeBytes(
            buildCharacterGlb(
                modelName = "Male_Runner",
                includeSkin = true,
                includeMorphTargets = false,
                includeRootMotionClip = true,
                includeInPlaceClip = true,
                includeAlbedoTexture = false,
            )
        )
        val parsed = requireNotNull(importer.parseModel(glb))
        val walk = requireNotNull(parsed.animations.firstOrNull { it.name == "Walk_Forward" })
        val idle = requireNotNull(parsed.animations.firstOrNull { it.name == "Idle_Breathing" })
        assertTrue("Expected horizontal root motion delta > 0.05m to flag hasRootMotion=true", walk.hasRootMotion)
        assertFalse("Expected in-place idle clip to have hasRootMotion=false", idle.hasRootMotion)
        glb.delete()
    }

    @Test
    fun characterSubcategoryRoutingAndThumbnailExtractionWork() {
        val cases = listOf(
            "Male_Guard_Jacket" to CharacterPartCategory.CLOTHING,
            "Female_Hair_Long" to CharacterPartCategory.HAIR,
            "Female_Head_Base" to CharacterPartCategory.HEAD,
            "Male_Body_Athletic" to CharacterPartCategory.BODY,
            "Female_Character_Full" to CharacterPartCategory.FULL_CHARACTER,
        )
        cases.forEach { (name, expectedCategory) ->
            val glb = File(context.cacheDir, "$name.glb")
            glb.writeBytes(
                buildCharacterGlb(
                    modelName = name,
                    includeSkin = true,
                    includeMorphTargets = false,
                    includeRootMotionClip = false,
                    includeInPlaceClip = false,
                    includeAlbedoTexture = name == "Female_Character_Full",
                )
            )
            val parsed = requireNotNull(importer.parseModel(glb))
            val result = importer.processAndImport(parsed)
            assertEquals("Category mismatch for $name", expectedCategory, result.characterPartCategory)

            if (name == "Female_Character_Full") {
                val thumb = requireNotNull(result.thumbnailFile)
                assertTrue(thumb.exists())
                assertTrue(thumb.name.contains("_thumb"))
                val bmp = repo.loadAssetThumbnail("Content/Characters/${thumb.name}")
                assertNotNull("Expected embedded thumbnail bitmap to decode cleanly", bmp)
                val bmpByChar = repo.loadAssetThumbnail("Content/Characters/${name}.achar.json")
                assertNotNull("Expected character descriptor thumbnail lookup to decode cleanly", bmpByChar)
            }
            glb.delete()
        }

        val discovered = repo.loadCharacterAssets()
        assertTrue(
            "Expected recursive loadCharacterAssets() to discover subcategory character descriptors",
            discovered.any { it.name == "Female_Character_Full" } &&
                discovered.any { it.name == "Female_Hair_Long" } &&
                discovered.any { it.name == "Male_Guard_Jacket" },
        )
    }

    @Test
    fun characterAssetSerializerRoundTripAndExportBundle() {
        val def = CharacterAssetDef(
            id = "Hero_Female_01",
            name = "Hero_Female_01",
            meshRef = "Content/SkeletalMeshes/Hero_Female_01.obj",
            skeletonRef = "Skel_Humanoid12",
            animBlueprintRef = "ABP_Humanoid_Default",
            bodyType = CharacterBodyType.FEMALE,
            partCategory = CharacterPartCategory.FULL_CHARACTER,
            clothingRef = "Female_Jacket_01",
            hairRef = "Female_Hair_01",
            headRef = "Female_Head_01",
            bodyRef = "Female_Body_01",
            morphTargetNames = listOf("Smile", "Blink"),
            morphTargetWeights = mapOf("Smile" to 0.7f, "Blink" to 0.25f),
            rootMotionEnabled = true,
            lodLevel = 2,
            thumbnailPath = "Content/Characters/Hero_Female_01_thumb.png",
            isImportedAsset = true,
        )
        val json = CharacterStudioSerializers.characterAssetToJson(def)
        val restored = requireNotNull(CharacterStudioSerializers.characterAssetFromJson(json))
        assertEquals(CharacterBodyType.FEMALE, restored.bodyType)
        assertEquals(CharacterPartCategory.FULL_CHARACTER, restored.partCategory)
        assertEquals("Female_Jacket_01", restored.clothingRef)
        assertEquals("Female_Hair_01", restored.hairRef)
        assertEquals("Female_Head_01", restored.headRef)
        assertEquals("Female_Body_01", restored.bodyRef)
        assertEquals(listOf("Smile", "Blink"), restored.morphTargetNames)
        assertEquals(0.7f, restored.morphTargetWeights["Smile"] ?: 0f, 0.001f)
        assertTrue(restored.rootMotionEnabled)
        assertEquals(2, restored.lodLevel)
        assertTrue(restored.isImportedAsset)

        val exported = requireNotNull(repo.exportCharacterBundle(def))
        assertTrue(exported.exists())
        assertTrue(exported.absolutePath.contains("Saved/Exports"))
        val reRead = requireNotNull(CharacterStudioSerializers.characterAssetFromJson(exported.readText()))
        assertEquals(def.id, reRead.id)
    }

    @Test
    fun sceneSerializerV10RoundTripAndV9BackwardCompatibility() {
        val hero = SceneEntityUi(
            id = 42,
            parentId = 0,
            name = "Hero_Male",
            type = EntityType.SKINNED_MESH,
            materialId = 1,
            position = Vec3Data(1f, 0f, 2f),
            rotation = Vec3Data(0f, 90f, 0f),
            scale = Vec3Data(1f, 1f, 1f),
            characterEnabled = true,
            characterMoveSpeed = 5.2f,
            characterRunMult = 1.8f,
            characterJumpVel = 6.5f,
            characterGravityScale = 1.1f,
            characterCapsuleRadius = 0.42f,
            characterCapsuleHeight = 1.82f,
            characterCameraMode = CharacterCameraModeUi.THIRD_PERSON,
            characterFollowDistance = 4.6f,
            characterFollowHeight = 1.75f,
            characterBodyType = "MALE",
            characterClothingRef = "Male_Jacket_01",
            characterHairRef = "Male_Hair_Short",
            characterHeadRef = "Male_Head_01",
            characterBodyRef = "Male_Body_01",
            characterMorphTargetNames = listOf("JawWidth", "Smile"),
            characterMorphTargetWeights = mapOf("JawWidth" to 0.4f, "Smile" to 0.8f),
            characterRootMotion = true,
            characterLodLevel = 1,
            characterThumbnailPath = "Content/Characters/Hero_Male_thumb.png",
        )
        val rawV10 = SceneSerializer.toJson(
            sceneName = "CharTestScene",
            entities = listOf(hero),
            materials = listOf(MaterialUi(id = 1, name = "SkinMat")),
            ambientColor = Vec3Data(0.2f, 0.25f, 0.3f),
            ambientIntensity = 0.5f,
            shadowQuality = ShadowQuality.MEDIUM,
        )
        val loadedV10 = requireNotNull(SceneSerializer.fromJson(rawV10))
        val restoredHero = requireNotNull(loadedV10.entities.firstOrNull { it.name == "Hero_Male" })
        assertEquals("MALE", restoredHero.characterBodyType)
        assertEquals("Male_Jacket_01", restoredHero.characterClothingRef)
        assertEquals("Male_Hair_Short", restoredHero.characterHairRef)
        assertEquals("Male_Head_01", restoredHero.characterHeadRef)
        assertEquals("Male_Body_01", restoredHero.characterBodyRef)
        assertEquals(listOf("JawWidth", "Smile"), restoredHero.characterMorphTargetNames)
        assertEquals(0.8f, restoredHero.characterMorphTargetWeights["Smile"] ?: 0f, 0.001f)
        assertTrue(restoredHero.characterRootMotion)
        assertEquals(1, restoredHero.characterLodLevel)
        assertEquals(CharacterCameraModeUi.THIRD_PERSON, restoredHero.characterCameraMode)
        assertEquals(4.6f, restoredHero.characterFollowDistance, 0.01f)
        assertEquals(5.2f, restoredHero.characterMoveSpeed, 0.01f)

        // Simulate a legacy v9 scene without the new ASTA 0.11 character fields
        val legacyJson = JSONObject(rawV10).apply {
            put("version", 9)
            val arr = getJSONArray("entities")
            for (i in 0 until arr.length()) {
                val e = arr.getJSONObject(i)
                e.remove("characterBodyType")
                e.remove("characterClothingRef")
                e.remove("characterHairRef")
                e.remove("characterHeadRef")
                e.remove("characterBodyRef")
                e.remove("characterMorphTargetNames")
                e.remove("characterMorphTargetWeights")
                e.remove("characterRootMotion")
                e.remove("characterLodLevel")
                e.remove("characterThumbnailPath")
            }
        }.toString()
        val loadedV9 = requireNotNull(SceneSerializer.fromJson(legacyJson))
        val legacyHero = requireNotNull(loadedV9.entities.firstOrNull { it.name == "Hero_Male" })
        assertEquals("UNSPECIFIED", legacyHero.characterBodyType)
        assertTrue(legacyHero.characterMorphTargetNames.isEmpty())
        assertFalse(legacyHero.characterRootMotion)
        assertEquals(0, legacyHero.characterLodLevel)
    }
}
