package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.engine.AssetEntry
import com.example.engine.ContentBrowserRepository
import com.example.engine.EntityType
import com.example.engine.GltfImporter
import com.example.engine.Vec3Data
import com.example.ui.EditorViewModel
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
class CharacterAndGltfTest {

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
    fun `createPlayableCharacter spawns third person character with camera and anim state machine`() {
        viewModel.createPlayableCharacter()
        val charEntity = viewModel.uiState.value.entities.firstOrNull { it.characterEnabled }
        assertNotNull("Character actor must be present", charEntity)
        assertTrue(charEntity!!.characterEnabled)
        assertTrue(charEntity.characterFollowCam)
        assertTrue(charEntity.animEnabled)
        assertTrue(charEntity.animUseStateMachine)
        assertTrue(charEntity.animPlaying)
        assertEquals(EntityType.SKINNED_MESH, charEntity.type)

        // Tune Character Component parameters
        viewModel.updateCharacterComponent(
            charEntity.copy(
                characterMoveSpeed = 6.2f,
                characterRunMult = 1.85f,
                characterJumpVel = 7.5f,
                characterFollowCam = true,
            ),
            recordUndo = true,
        )

        val updated = viewModel.uiState.value.entities.first { it.id == charEntity.id }
        assertEquals(6.2f, updated.characterMoveSpeed, 0.001f)
        assertEquals(1.85f, updated.characterRunMult, 0.001f)
        assertEquals(7.5f, updated.characterJumpVel, 0.001f)
        assertTrue(updated.characterFollowCam)

        // Test character locomotion inputs
        viewModel.setCharacterTouchInput(0.5f, 1.0f, sprint = true, jump = true)
        viewModel.setCharacterKeyboardInput(forward = true, backward = false, left = false, right = true, sprint = true, jump = false)
    }

    @Test
    fun `gltf importer parses binary glb with positions normals and weights`() {
        val glbBytes = buildSampleGlb(
            isSkinned = true,
            positions = listOf(
                floatArrayOf(0f, 0f, 0f),
                floatArrayOf(1f, 0f, 0f),
                floatArrayOf(0f, 1f, 0f),
            ),
            indices = listOf(0, 1, 2),
        )

        val importer = GltfImporter(repo)
        val parsed = importer.parseModelBytes(glbBytes, "SampleHero")
        assertNotNull("Parsed GLB model must not be null", parsed)
        assertEquals("SampleHero", parsed!!.name)
        assertTrue("Skinned model should be identified as character", parsed.isCharacter)
        assertEquals(3, parsed.totalVertices)
        assertEquals(1, parsed.totalTriangles)

        val importResult = importer.processAndImport(parsed)
        assertTrue("Import result must be successful", importResult.success)
        assertTrue(importResult.isCharacter)
        assertNotNull("Skeletal mesh payload must be generated", importResult.skeletalMeshPayload)
        assertTrue(importResult.skeletalMeshPayload!!.contains("v 0.0000 0.0000 0.0000"))
        assertTrue(importResult.skeletalMeshPayload!!.contains("bw 0 1 0 0"))
        assertTrue(importResult.skeletalMeshPayload!!.contains("f 1/1/1 2/2/2 3/3/3"))

        // Check that character asset file was written into Content/Characters/
        val charAsset = repo.resolveFile("Content/Characters/SampleHero.achar")
        assertTrue("Character asset must exist on disk", charAsset.exists())
    }

    @Test
    fun `gltf importer parses static glb and writes material and mesh`() {
        val glbBytes = buildSampleGlb(
            isSkinned = false,
            positions = listOf(
                floatArrayOf(-1f, 0f, 0f),
                floatArrayOf(1f, 0f, 0f),
                floatArrayOf(0f, 2f, 0f),
            ),
            indices = listOf(0, 1, 2),
        )

        val importer = GltfImporter(repo)
        val parsed = importer.parseModelBytes(glbBytes, "PylonProp")
        assertNotNull(parsed)
        assertFalse(parsed!!.isCharacter)
        assertEquals(3, parsed.totalVertices)

        val res = importer.processAndImport(parsed)
        assertTrue(res.success)
        assertFalse(res.isCharacter)
        assertNotNull(res.staticMeshPayload)
        assertTrue(res.staticMeshPayload!!.contains("v -1.0000 0.0000 0.0000"))

        val modelFile = repo.resolveFile("Content/Models/PylonProp.obj")
        assertTrue("Model OBJ must exist in Content/Models", modelFile.exists())
    }

    @Test
    fun `content browser activates glb asset and updates scene`() {
        val glbBytes = buildSampleGlb(
            isSkinned = true,
            positions = listOf(
                floatArrayOf(0f, 0f, 0f),
                floatArrayOf(0.5f, 1f, 0f),
                floatArrayOf(-0.5f, 1f, 0f),
            ),
            indices = listOf(0, 1, 2),
        )
        val heroFile = File(repo.resolveFile("Content/Characters"), "GlbHero.glb")
        heroFile.parentFile?.mkdirs()
        heroFile.writeBytes(glbBytes)

        val entry = AssetEntry(
            path = "Content/Characters/GlbHero.glb",
            name = "GlbHero.glb",
            isDirectory = false,
            extension = "glb",
            sizeBytes = glbBytes.size.toLong(),
        )
        viewModel.activateAsset(entry)

        // Wait for background IO parse & main-thread status update
        val deadline = System.currentTimeMillis() + 3000L
        while (System.currentTimeMillis() < deadline) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            val cur = viewModel.uiState.value.statusMessage
            if (cur.contains("GlbHero") || cur.contains("Created Playable Character")) break
            Thread.sleep(20)
        }
        val st = viewModel.uiState.value.statusMessage
        assertTrue("Expected status to mention GlbHero, got: $st", st.contains("GlbHero") || st.contains("Created Playable Character"))
    }

    private fun buildSampleGlb(
        isSkinned: Boolean,
        positions: List<FloatArray>,
        indices: List<Int>,
    ): ByteArray {
        val binStream = ByteArrayOutputStream()

        // 1. Positions
        val posOffset = binStream.size()
        val posBuf = ByteBuffer.allocate(positions.size * 3 * 4).order(ByteOrder.LITTLE_ENDIAN)
        positions.forEach { p ->
            posBuf.putFloat(p[0])
            posBuf.putFloat(p[1])
            posBuf.putFloat(p[2])
        }
        binStream.write(posBuf.array())
        val posLength = binStream.size() - posOffset

        // 2. Normals
        val normOffset = binStream.size()
        val normBuf = ByteBuffer.allocate(positions.size * 3 * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (i in positions.indices) {
            normBuf.putFloat(0f); normBuf.putFloat(1f); normBuf.putFloat(0f)
        }
        binStream.write(normBuf.array())
        val normLength = binStream.size() - normOffset

        // 3. Joints & Weights (if skinned)
        var jointOffset = 0
        var jointLength = 0
        var weightOffset = 0
        var weightLength = 0

        if (isSkinned) {
            jointOffset = binStream.size()
            val jBuf = ByteBuffer.allocate(positions.size * 4 * 2).order(ByteOrder.LITTLE_ENDIAN)
            for (i in positions.indices) {
                jBuf.putShort(0.toShort()); jBuf.putShort(1.toShort())
                jBuf.putShort(0.toShort()); jBuf.putShort(0.toShort())
            }
            binStream.write(jBuf.array())
            jointLength = binStream.size() - jointOffset

            weightOffset = binStream.size()
            val wBuf = ByteBuffer.allocate(positions.size * 4 * 4).order(ByteOrder.LITTLE_ENDIAN)
            for (i in positions.indices) {
                wBuf.putFloat(0.7f); wBuf.putFloat(0.3f); wBuf.putFloat(0f); wBuf.putFloat(0f)
            }
            binStream.write(wBuf.array())
            weightLength = binStream.size() - weightOffset
        }

        // 4. Indices
        val idxOffset = binStream.size()
        val idxBuf = ByteBuffer.allocate(indices.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        indices.forEach { idxBuf.putShort(it.toShort()) }
        binStream.write(idxBuf.array())
        val idxLength = binStream.size() - idxOffset

        // Align BIN chunk to 4 bytes
        while (binStream.size() % 4 != 0) {
            binStream.write(0)
        }
        val binBytes = binStream.toByteArray()

        // Build glTF JSON
        val root = JSONObject()
        root.put("asset", JSONObject().put("version", "2.0"))

        val buffersArr = JSONArray().put(JSONObject().put("byteLength", binBytes.size))
        root.put("buffers", buffersArr)

        val bufferViews = JSONArray()
        // bv 0: positions
        bufferViews.put(JSONObject().put("buffer", 0).put("byteOffset", posOffset).put("byteLength", posLength))
        // bv 1: normals
        bufferViews.put(JSONObject().put("buffer", 0).put("byteOffset", normOffset).put("byteLength", normLength))

        var curBv = 2
        var jointBv = -1
        var weightBv = -1
        if (isSkinned) {
            jointBv = curBv++
            bufferViews.put(JSONObject().put("buffer", 0).put("byteOffset", jointOffset).put("byteLength", jointLength))
            weightBv = curBv++
            bufferViews.put(JSONObject().put("buffer", 0).put("byteOffset", weightOffset).put("byteLength", weightLength))
        }

        val idxBv = curBv
        bufferViews.put(JSONObject().put("buffer", 0).put("byteOffset", idxOffset).put("byteLength", idxLength))
        root.put("bufferViews", bufferViews)

        val accessors = JSONArray()
        // acc 0: pos (VEC3, FLOAT)
        accessors.put(JSONObject().put("bufferView", 0).put("componentType", 5126).put("count", positions.size).put("type", "VEC3"))
        // acc 1: norm (VEC3, FLOAT)
        accessors.put(JSONObject().put("bufferView", 1).put("componentType", 5126).put("count", positions.size).put("type", "VEC3"))

        var curAcc = 2
        var jointAcc = -1
        var weightAcc = -1
        if (isSkinned) {
            jointAcc = curAcc++
            accessors.put(JSONObject().put("bufferView", jointBv).put("componentType", 5123).put("count", positions.size).put("type", "VEC4"))
            weightAcc = curAcc++
            accessors.put(JSONObject().put("bufferView", weightBv).put("componentType", 5126).put("count", positions.size).put("type", "VEC4"))
        }

        val idxAcc = curAcc
        accessors.put(JSONObject().put("bufferView", idxBv).put("componentType", 5123).put("count", indices.size).put("type", "SCALAR"))
        root.put("accessors", accessors)

        val attributes = JSONObject().put("POSITION", 0).put("NORMAL", 1)
        if (isSkinned) {
            attributes.put("JOINTS_0", jointAcc)
            attributes.put("WEIGHTS_0", weightAcc)
        }

        val primitive = JSONObject().put("attributes", attributes).put("indices", idxAcc)
        val mesh = JSONObject().put("name", "TestMesh").put("primitives", JSONArray().put(primitive))
        root.put("meshes", JSONArray().put(mesh))

        if (isSkinned) {
            val skin = JSONObject().put("joints", JSONArray().put(0).put(1))
            root.put("skins", JSONArray().put(skin))
            val nodes = JSONArray()
                .put(JSONObject().put("name", "Pelvis").put("children", JSONArray().put(1)))
                .put(JSONObject().put("name", "Spine"))
            root.put("nodes", nodes)
        }

        val jsonBytes = root.toString().toByteArray(Charsets.UTF_8)
        val jsonPaddedLength = ((jsonBytes.size + 3) / 4) * 4
        val paddedJson = ByteArray(jsonPaddedLength) { if (it < jsonBytes.size) jsonBytes[it] else 0x20.toByte() }

        // Assemble GLB: 12-byte header + chunk 0 (JSON) + chunk 1 (BIN)
        val totalLength = 12 + 8 + paddedJson.size + 8 + binBytes.size
        val out = ByteBuffer.allocate(totalLength).order(ByteOrder.LITTLE_ENDIAN)

        // Header
        out.putInt(0x46546C67) // magic "glTF"
        out.putInt(2)          // version 2
        out.putInt(totalLength)

        // Chunk 0 (JSON)
        out.putInt(paddedJson.size)
        out.putInt(0x4E4F534A) // "JSON"
        out.put(paddedJson)

        // Chunk 1 (BIN)
        out.putInt(binBytes.size)
        out.putInt(0x004E4942) // "BIN\0"
        out.put(binBytes)

        return out.array()
    }
}
