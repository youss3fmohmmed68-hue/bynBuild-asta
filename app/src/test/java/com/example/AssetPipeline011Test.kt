package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.engine.ContentBrowserRepository
import com.example.engine.EntityType
import com.example.engine.GltfImporter
import com.example.engine.ImportedAssetKind
import com.example.engine.MaterialUi
import com.example.engine.SceneEntityUi
import com.example.engine.SceneSerializer
import com.example.engine.ShadowQuality
import com.example.engine.Vec3Data
import com.example.engine.VehiclePartRole
import org.json.JSONArray
import org.json.JSONObject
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
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AssetPipeline011Test {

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
            if (idx < binBytes.size) binBytes[idx] else 0
        }
        val hasBin = binChunk.isNotEmpty()
        val totalLen = 12 + 8 + jsonChunk.size + (if (hasBin) 8 + binChunk.size else 0)
        val bb = ByteBuffer.allocate(totalLen).order(ByteOrder.LITTLE_ENDIAN)
        bb.putInt(0x46546C67) // glTF
        bb.putInt(2)          // version 2
        bb.putInt(totalLen)
        bb.putInt(jsonChunk.size)
        bb.putInt(0x4E4F534A) // JSON
        bb.put(jsonChunk)
        if (hasBin) {
            bb.putInt(binChunk.size)
            bb.putInt(0x004E4942) // BIN
            bb.put(binChunk)
        }
        return bb.array()
    }

    private fun tinyPngBytes(): ByteArray {
        // Minimal valid 1x1 RGBA PNG
        return byteArrayOf(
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

    @Test
    fun validationRejectsCorruptTruncatedWrongVersionAndDraco() {
        // Too short
        assertFalse(importer.validateBytes(byteArrayOf(1, 2, 3)).isValid)

        // Wrong GLB version
        val badVer = ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(0x46546C67).putInt(1).putInt(20).putInt(0).putInt(0x4E4F534A).array()
        val badVerReport = importer.validateBytes(badVer)
        assertFalse(badVerReport.isValid)
        assertTrue(badVerReport.error!!.contains("version", ignoreCase = true))

        // Truncated chunk
        val trunc = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(0x46546C67).putInt(2).putInt(24).putInt(100).putInt(0x4E4F534A).putInt(0).array()
        assertFalse(importer.validateBytes(trunc).isValid)

        // Draco-compressed glTF should report an honest unsupported error
        val dracoJson = JSONObject()
            .put("asset", JSONObject().put("version", "2.0"))
            .put("extensionsRequired", JSONArray().put("KHR_draco_mesh_compression"))
            .put("meshes", JSONArray())
        val dracoFile = File(context.cacheDir, "draco_test.glb")
        dracoFile.writeBytes(packGlb(dracoJson, ByteArray(0)))
        val (parsed, err) = importer.parseModelWithError(dracoFile)
        assertNull(parsed)
        assertNotNull(err)
        assertTrue(err!!.contains("draco", ignoreCase = true))
        dracoFile.delete()
    }

    @Test
    fun interleavedByteStrideAndFullPbrMaterialExtractionWorks() {
        val bin = ByteArrayOutputStream()
        // Interleaved buffer: 3 verts * (pos3f + norm3f + uv2f) = 32 bytes stride
        val stride = 32
        val vbuf = ByteBuffer.allocate(3 * stride).order(ByteOrder.LITTLE_ENDIAN)
        val verts = arrayOf(
            floatArrayOf(0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f),
            floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 1f, 0f),
            floatArrayOf(0f, 1f, 0f, 0f, 0f, 1f, 0f, 1f),
        )
        verts.forEach { v -> v.forEach { vbuf.putFloat(it) } }
        val (vOff, vLen) = appendAligned(bin, vbuf.array())
        val (iOff, iLen) = appendAligned(bin, shortsToBytes(intArrayOf(0, 1, 2)))
        val png = tinyPngBytes()
        val (imgOff, imgLen) = appendAligned(bin, png)

        val json = JSONObject()
            .put("asset", JSONObject().put("version", "2.0"))
            .put("buffers", JSONArray().put(JSONObject().put("byteLength", bin.size())))
            .put(
                "bufferViews", JSONArray()
                    .put(JSONObject().put("buffer", 0).put("byteOffset", vOff).put("byteLength", vLen).put("byteStride", stride))
                    .put(JSONObject().put("buffer", 0).put("byteOffset", iOff).put("byteLength", iLen))
                    .put(JSONObject().put("buffer", 0).put("byteOffset", imgOff).put("byteLength", imgLen))
            )
            .put(
                "accessors", JSONArray()
                    .put(JSONObject().put("bufferView", 0).put("byteOffset", 0).put("componentType", 5126).put("count", 3).put("type", "VEC3"))
                    .put(JSONObject().put("bufferView", 0).put("byteOffset", 12).put("componentType", 5126).put("count", 3).put("type", "VEC3"))
                    .put(JSONObject().put("bufferView", 0).put("byteOffset", 24).put("componentType", 5126).put("count", 3).put("type", "VEC2"))
                    .put(JSONObject().put("bufferView", 1).put("componentType", 5123).put("count", 3).put("type", "SCALAR"))
            )
            .put("images", JSONArray().put(JSONObject().put("bufferView", 2).put("mimeType", "image/png")))
            .put("textures", JSONArray().put(JSONObject().put("source", 0)))
            .put(
                "materials", JSONArray().put(
                    JSONObject()
                        .put("name", "PbrSteel")
                        .put("alphaMode", "MASK")
                        .put("alphaCutoff", 0.45)
                        .put("doubleSided", true)
                        .put("emissiveFactor", JSONArray().put(0.1).put(0.2).put(0.3))
                        .put(
                            "pbrMetallicRoughness", JSONObject()
                                .put("baseColorFactor", JSONArray().put(0.8).put(0.5).put(0.2).put(0.9))
                                .put("baseColorTexture", JSONObject().put("index", 0))
                                .put("metallicRoughnessTexture", JSONObject().put("index", 0))
                                .put("metallicFactor", 0.75)
                                .put("roughnessFactor", 0.32)
                        )
                        .put("normalTexture", JSONObject().put("index", 0).put("scale", 1.35))
                        .put("occlusionTexture", JSONObject().put("index", 0))
                        .put("emissiveTexture", JSONObject().put("index", 0))
                )
            )
            .put(
                "meshes", JSONArray().put(
                    JSONObject().put("name", "InterleavedPanel").put(
                        "primitives", JSONArray().put(
                            JSONObject()
                                .put(
                                    "attributes", JSONObject()
                                        .put("POSITION", 0)
                                        .put("NORMAL", 1)
                                        .put("TEXCOORD_0", 2)
                                )
                                .put("indices", 3)
                                .put("material", 0)
                        )
                    )
                )
            )
            .put("nodes", JSONArray().put(JSONObject().put("name", "PanelNode").put("mesh", 0)))

        val file = File(context.cacheDir, "interleaved_pbr.glb")
        file.writeBytes(packGlb(json, bin.toByteArray()))
        val (parsed, err) = importer.parseModelWithError(file)
        assertNull(err)
        assertNotNull(parsed)
        assertEquals(3, parsed!!.totalVertices)
        assertEquals(1, parsed.totalTriangles)
        assertEquals(1f, parsed.primitives[0].positions[1].x, 0.001f)
        assertEquals(1f, parsed.primitives[0].uvs[1].first, 0.001f)

        val mat = parsed.materials[0]
        assertEquals("PbrSteel", mat.name)
        assertEquals(0.75f, mat.metallic, 0.001f)
        assertEquals(0.32f, mat.roughness, 0.001f)
        assertEquals(1.35f, mat.normalStrength, 0.001f)
        assertEquals(0.45f, mat.alphaCutoff, 0.001f)
        assertTrue(mat.doubleSided)
        assertNotNull(mat.imageBytes)
        assertNotNull(mat.normalImage)
        assertNotNull(mat.metallicRoughnessImage)
        assertNotNull(mat.occlusionImage)
        assertNotNull(mat.emissiveImage)

        val res = importer.processAndImport(parsed)
        assertTrue(res.success)
        assertEquals(ImportedAssetKind.STATIC_MESH, res.assetKind)
        assertTrue(res.savedFiles.any { it.contains("StaticMeshes/") })
        assertTrue(res.savedFiles.any { it.contains("Materials/") })
        assertTrue(res.savedFiles.any { it.contains("Textures/") })
        assertEquals(1, res.materialTextures.size)
        assertNotNull(res.materialTextures[0].normalFile)
        assertNotNull(res.materialTextures[0].metallicRoughnessFile)
        assertNotNull(res.materialTextures[0].occlusionFile)
        assertNotNull(res.materialTextures[0].emissiveFile)
        file.delete()
    }

    @Test
    fun vehicleGlbDetectsChassisWheelsDoorsAndInteriorWithModularParts() {
        val bin = ByteArrayOutputStream()
        val triPos = floatsToBytes(floatArrayOf(0f, 0f, 0f, 0.5f, 0f, 0f, 0f, 0.5f, 0f))
        val triIdx = shortsToBytes(intArrayOf(0, 1, 2))
        val (pOff, pLen) = appendAligned(bin, triPos)
        val (iOff, iLen) = appendAligned(bin, triIdx)

        val partNames = listOf(
            "Chassis_Body", "Wheel_FL", "Wheel_FR", "Wheel_RL", "Wheel_RR", "Door_Left", "Interior_Dash"
        )
        val meshes = JSONArray()
        val nodes = JSONArray()
        val children = JSONArray()
        partNames.forEachIndexed { idx, name ->
            meshes.put(
                JSONObject().put("name", name).put(
                    "primitives", JSONArray().put(
                        JSONObject()
                            .put("attributes", JSONObject().put("POSITION", 0))
                            .put("indices", 1)
                            .put("material", if (name.startsWith("Wheel")) 1 else 0)
                    )
                )
            )
            nodes.put(
                JSONObject().put("name", name).put("mesh", idx)
                    .put("translation", JSONArray().put(idx.toDouble() * 0.5).put(0.35).put(0.0))
            )
            children.put(idx)
        }
        nodes.put(JSONObject().put("name", "CityMicrobus").put("children", children))

        val json = JSONObject()
            .put("asset", JSONObject().put("version", "2.0"))
            .put("buffers", JSONArray().put(JSONObject().put("byteLength", bin.size())))
            .put(
                "bufferViews", JSONArray()
                    .put(JSONObject().put("buffer", 0).put("byteOffset", pOff).put("byteLength", pLen))
                    .put(JSONObject().put("buffer", 0).put("byteOffset", iOff).put("byteLength", iLen))
            )
            .put(
                "accessors", JSONArray()
                    .put(JSONObject().put("bufferView", 0).put("componentType", 5126).put("count", 3).put("type", "VEC3"))
                    .put(JSONObject().put("bufferView", 1).put("componentType", 5123).put("count", 3).put("type", "SCALAR"))
            )
            .put(
                "materials", JSONArray()
                    .put(JSONObject().put("name", "Paint").put("pbrMetallicRoughness", JSONObject().put("metallicFactor", 0.6).put("roughnessFactor", 0.25)))
                    .put(JSONObject().put("name", "Rubber").put("pbrMetallicRoughness", JSONObject().put("metallicFactor", 0.0).put("roughnessFactor", 0.9)))
            )
            .put("meshes", meshes)
            .put("nodes", nodes)

        val file = File(context.cacheDir, "city_microbus.glb")
        file.writeBytes(packGlb(json, bin.toByteArray()))
        val (parsed, err) = importer.parseModelWithError(file)
        assertNull(err)
        assertNotNull(parsed)
        assertTrue(parsed!!.isVehicle)
        assertEquals(ImportedAssetKind.VEHICLE, parsed.assetKind)
        assertEquals(7, parsed.primitives.size)

        val roles = parsed.primitives.associate { it.name to it.vehiclePartRole }
        assertEquals(VehiclePartRole.CHASSIS, roles["Chassis_Body"])
        assertEquals(VehiclePartRole.WHEEL_FL, roles["Wheel_FL"])
        assertEquals(VehiclePartRole.WHEEL_FR, roles["Wheel_FR"])
        assertEquals(VehiclePartRole.WHEEL_RL, roles["Wheel_RL"])
        assertEquals(VehiclePartRole.WHEEL_RR, roles["Wheel_RR"])
        assertEquals(VehiclePartRole.DOOR, roles["Door_Left"])
        assertEquals(VehiclePartRole.INTERIOR, roles["Interior_Dash"])

        val res = importer.processAndImport(parsed)
        assertTrue(res.success)
        assertTrue(res.isVehicle)
        assertEquals(7, res.primitiveBundles.size)
        assertEquals(2, res.materialCount)
        assertTrue(res.savedFiles.any { it.contains("Vehicles/") && it.endsWith(".aveh") })
        // Material slot assignment preserved per primitive
        assertEquals(1, res.primitiveBundles.first { it.vehiclePartRole == VehiclePartRole.WHEEL_FL }.materialSlotIndex)
        assertEquals(0, res.primitiveBundles.first { it.vehiclePartRole == VehiclePartRole.CHASSIS }.materialSlotIndex)
        file.delete()
    }

    @Test
    fun skinnedCharacterDecodesSkeletonHierarchyAndRealAnimationKeyframes() {
        val bin = ByteArrayOutputStream()
        val pos = floatsToBytes(floatArrayOf(0f, 0f, 0f, 0.3f, 1.0f, 0f, -0.3f, 1.0f, 0f))
        val norm = floatsToBytes(floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f))
        val joints = byteArrayOf(
            0, 0, 0, 0,
            1, 0, 0, 0,
            1, 0, 0, 0,
        )
        val weights = floatsToBytes(
            floatArrayOf(
                1f, 0f, 0f, 0f,
                0.7f, 0.3f, 0f, 0f,
                0.8f, 0.2f, 0f, 0f,
            )
        )
        val idxBytes = shortsToBytes(intArrayOf(0, 1, 2))
        val ibm = ByteArrayOutputStream().apply {
            write(identityMat4Bytes())
            write(identityMat4Bytes())
        }.toByteArray()
        val animTimes = floatsToBytes(floatArrayOf(0f, 0.5f, 1.0f))
        val animTrans = floatsToBytes(
            floatArrayOf(
                0f, 0f, 0f,
                0f, 0.25f, 0.5f,
                0f, 0f, 1.0f,
            )
        )
        // 90 deg rotation around Y at keyframe 1
        val s = 0.70710677f
        val animRot = floatsToBytes(
            floatArrayOf(
                0f, 0f, 0f, 1f,
                0f, s, 0f, s,
                0f, 0f, 0f, 1f,
            )
        )

        val (pOff, pLen) = appendAligned(bin, pos)
        val (nOff, nLen) = appendAligned(bin, norm)
        val (jOff, jLen) = appendAligned(bin, joints)
        val (wOff, wLen) = appendAligned(bin, weights)
        val (iOff, iLen) = appendAligned(bin, idxBytes)
        val (ibmOff, ibmLen) = appendAligned(bin, ibm)
        val (tOff, tLen) = appendAligned(bin, animTimes)
        val (trOff, trLen) = appendAligned(bin, animTrans)
        val (rtOff, rtLen) = appendAligned(bin, animRot)

        val json = JSONObject()
            .put("asset", JSONObject().put("version", "2.0"))
            .put("buffers", JSONArray().put(JSONObject().put("byteLength", bin.size())))
            .put(
                "bufferViews", JSONArray()
                    .put(JSONObject().put("buffer", 0).put("byteOffset", pOff).put("byteLength", pLen))
                    .put(JSONObject().put("buffer", 0).put("byteOffset", nOff).put("byteLength", nLen))
                    .put(JSONObject().put("buffer", 0).put("byteOffset", jOff).put("byteLength", jLen))
                    .put(JSONObject().put("buffer", 0).put("byteOffset", wOff).put("byteLength", wLen))
                    .put(JSONObject().put("buffer", 0).put("byteOffset", iOff).put("byteLength", iLen))
                    .put(JSONObject().put("buffer", 0).put("byteOffset", ibmOff).put("byteLength", ibmLen))
                    .put(JSONObject().put("buffer", 0).put("byteOffset", tOff).put("byteLength", tLen))
                    .put(JSONObject().put("buffer", 0).put("byteOffset", trOff).put("byteLength", trLen))
                    .put(JSONObject().put("buffer", 0).put("byteOffset", rtOff).put("byteLength", rtLen))
            )
            .put(
                "accessors", JSONArray()
                    .put(JSONObject().put("bufferView", 0).put("componentType", 5126).put("count", 3).put("type", "VEC3"))
                    .put(JSONObject().put("bufferView", 1).put("componentType", 5126).put("count", 3).put("type", "VEC3"))
                    .put(JSONObject().put("bufferView", 2).put("componentType", 5121).put("count", 3).put("type", "VEC4"))
                    .put(JSONObject().put("bufferView", 3).put("componentType", 5126).put("count", 3).put("type", "VEC4"))
                    .put(JSONObject().put("bufferView", 4).put("componentType", 5123).put("count", 3).put("type", "SCALAR"))
                    .put(JSONObject().put("bufferView", 5).put("componentType", 5126).put("count", 2).put("type", "MAT4"))
                    .put(JSONObject().put("bufferView", 6).put("componentType", 5126).put("count", 3).put("type", "SCALAR"))
                    .put(JSONObject().put("bufferView", 7).put("componentType", 5126).put("count", 3).put("type", "VEC3"))
                    .put(JSONObject().put("bufferView", 8).put("componentType", 5126).put("count", 3).put("type", "VEC4"))
            )
            .put(
                "nodes", JSONArray()
                    .put(JSONObject().put("name", "Hips").put("children", JSONArray().put(1)))
                    .put(JSONObject().put("name", "Spine").put("translation", JSONArray().put(0.0).put(0.45).put(0.0)))
                    .put(JSONObject().put("name", "HeroMesh").put("mesh", 0).put("skin", 0))
            )
            .put(
                "skins", JSONArray().put(
                    JSONObject()
                        .put("joints", JSONArray().put(0).put(1))
                        .put("inverseBindMatrices", 5)
                )
            )
            .put(
                "meshes", JSONArray().put(
                    JSONObject().put("name", "Body").put(
                        "primitives", JSONArray().put(
                            JSONObject()
                                .put(
                                    "attributes", JSONObject()
                                        .put("POSITION", 0)
                                        .put("NORMAL", 1)
                                        .put("JOINTS_0", 2)
                                        .put("WEIGHTS_0", 3)
                                )
                                .put("indices", 4)
                        )
                    )
                )
            )
            .put(
                "animations", JSONArray().put(
                    JSONObject()
                        .put("name", "Walk")
                        .put(
                            "samplers", JSONArray()
                                .put(JSONObject().put("input", 6).put("output", 7).put("interpolation", "LINEAR"))
                                .put(JSONObject().put("input", 6).put("output", 8).put("interpolation", "LINEAR"))
                        )
                        .put(
                            "channels", JSONArray()
                                .put(JSONObject().put("sampler", 0).put("target", JSONObject().put("node", 0).put("path", "translation")))
                                .put(JSONObject().put("sampler", 1).put("target", JSONObject().put("node", 1).put("path", "rotation")))
                        )
                )
            )

        val file = File(context.cacheDir, "hero_rig.glb")
        file.writeBytes(packGlb(json, bin.toByteArray()))
        val (parsed, err) = importer.parseModelWithError(file)
        assertNull(err)
        assertNotNull(parsed)
        assertTrue(parsed!!.isCharacter)
        assertEquals(ImportedAssetKind.CHARACTER, parsed.assetKind)
        assertTrue(parsed.hasInverseBindMatrices)
        assertEquals(2, parsed.bones.size)
        assertEquals(-1, parsed.bones[0].parentIndex)
        assertEquals(0, parsed.bones[1].parentIndex)
        assertTrue(parsed.skeletonValidationSummary.contains("Humanoid12"))

        assertEquals(1, parsed.animations.size)
        val walk = parsed.animations[0]
        assertEquals("Walk", walk.name)
        assertEquals(1.0f, walk.durationSec, 0.001f)
        assertEquals(2, walk.boneChannels.size)
        assertTrue(walk.nativeBoneTracksPayload.contains("Hips:"))
        assertTrue(walk.nativeBoneTracksPayload.contains("Spine:"))

        val hipsMid = walk.boneChannels.first { it.boneName == "Hips" }.keyframes[1]
        val hipsPos = requireNotNull(hipsMid.position)
        assertEquals(0.25f, hipsPos.y, 0.001f)
        assertEquals(0.5f, hipsPos.z, 0.001f)

        val spineMid = walk.boneChannels.first { it.boneName == "Spine" }.keyframes[1]
        val spineRot = requireNotNull(spineMid.rotationDeg)
        assertTrue("Expected ~90° Y rotation, got ${spineRot.y}", abs(spineRot.y - 90f) < 2f)

        val res = importer.processAndImport(parsed)
        assertTrue(res.success)
        assertTrue(res.savedFiles.any { it.contains("Characters/") })
        assertTrue(res.savedFiles.any { it.contains("SkeletalMeshes/") })
        assertTrue(res.savedFiles.any { it.contains("Skeletons/") })
        assertTrue(res.savedFiles.any { it.contains("Animations/") })
        assertNotNull(res.skeletalMeshPayload)
        assertTrue(res.skeletalMeshPayload!!.contains("bw "))
        file.delete()
    }

    @Test
    fun sceneSerializerRoundTripsAsta011MetadataAndPreservesLegacyScenes() {
        val mat = MaterialUi(
            id = 5,
            name = "GlassTrim",
            baseColor = Vec3Data(0.2f, 0.6f, 0.9f),
            metallic = 0.1f,
            roughness = 0.15f,
            alphaCutoff = 0.42f,
            doubleSided = true,
        )
        val ent = SceneEntityUi(
            id = 12,
            parentId = 1,
            name = "Wheel_FL",
            type = EntityType.CUBE,
            materialId = 5,
            meshAssetRef = "Content/Vehicles/CityMicrobus.aveh",
            meshPartRole = "WHEEL_FL",
            isImportedAsset = true,
        )
        val json = SceneSerializer.toJson(
            sceneName = "AssetTestScene",
            entities = listOf(ent),
            materials = listOf(mat),
            ambientColor = Vec3Data(0.5f, 0.6f, 0.7f),
            ambientIntensity = 0.7f,
            shadowQuality = ShadowQuality.HIGH,
        )
        val loaded = SceneSerializer.fromJson(json)
        assertNotNull(loaded)
        assertEquals(0.42f, loaded!!.materials[0].alphaCutoff, 0.001f)
        assertTrue(loaded.materials[0].doubleSided)
        assertEquals("Content/Vehicles/CityMicrobus.aveh", loaded.entities[0].meshAssetRef)
        assertEquals("WHEEL_FL", loaded.entities[0].meshPartRole)
        assertTrue(loaded.entities[0].isImportedAsset)

        // Legacy scene without ASTA 0.11 fields loads cleanly with defaults
        val legacy = JSONObject(json)
        legacy.getJSONArray("materials").getJSONObject(0).remove("alphaCutoff")
        legacy.getJSONArray("materials").getJSONObject(0).remove("doubleSided")
        legacy.getJSONArray("entities").getJSONObject(0).remove("meshAssetRef")
        legacy.getJSONArray("entities").getJSONObject(0).remove("meshPartRole")
        legacy.getJSONArray("entities").getJSONObject(0).remove("isImportedAsset")
        val loadedLegacy = SceneSerializer.fromJson(legacy.toString())
        assertNotNull(loadedLegacy)
        assertEquals(0f, loadedLegacy!!.materials[0].alphaCutoff, 0.001f)
        assertFalse(loadedLegacy.materials[0].doubleSided)
        assertFalse(loadedLegacy.entities[0].isImportedAsset)
    }

    @Test
    fun parsePerformanceIsFastFor1000TriangleMesh() {
        val triCount = 1000
        val vertCount = triCount * 3
        val pos = FloatArray(vertCount * 3) { i -> (i % 17) * 0.1f }
        val idx = IntArray(vertCount) { it }
        val bin = ByteArrayOutputStream()
        val (pOff, pLen) = appendAligned(bin, floatsToBytes(pos))
        val (iOff, iLen) = appendAligned(bin, shortsToBytes(idx))

        val json = JSONObject()
            .put("asset", JSONObject().put("version", "2.0"))
            .put("buffers", JSONArray().put(JSONObject().put("byteLength", bin.size())))
            .put(
                "bufferViews", JSONArray()
                    .put(JSONObject().put("buffer", 0).put("byteOffset", pOff).put("byteLength", pLen))
                    .put(JSONObject().put("buffer", 0).put("byteOffset", iOff).put("byteLength", iLen))
            )
            .put(
                "accessors", JSONArray()
                    .put(JSONObject().put("bufferView", 0).put("componentType", 5126).put("count", vertCount).put("type", "VEC3"))
                    .put(JSONObject().put("bufferView", 1).put("componentType", 5123).put("count", vertCount).put("type", "SCALAR"))
            )
            .put(
                "meshes", JSONArray().put(
                    JSONObject().put("name", "PerfMesh").put(
                        "primitives", JSONArray().put(
                            JSONObject().put("attributes", JSONObject().put("POSITION", 0)).put("indices", 1)
                        )
                    )
                )
            )
            .put("nodes", JSONArray().put(JSONObject().put("name", "PerfNode").put("mesh", 0)))

        val bytes = packGlb(json, bin.toByteArray())
        val t0 = System.nanoTime()
        val parsed = importer.parseModelBytes(bytes, "PerfMesh")
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
        assertNotNull(parsed)
        assertEquals(triCount, parsed!!.totalTriangles)
        assertTrue("Expected parse < 2000ms, took ${elapsedMs}ms", elapsedMs < 2000L)
    }
}
