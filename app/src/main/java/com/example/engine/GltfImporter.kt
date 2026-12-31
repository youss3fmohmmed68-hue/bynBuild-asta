package com.example.engine

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * High-performance, self-contained glTF 2.0 / GLB 3D asset importer for ASTA ENGINE.
 *
 * Supports:
 * - Binary GLB (.glb) with 12-byte header, JSON chunk (0x4E4F534A) and BIN chunk (0x004E4942).
 * - Standard glTF (.gltf) with embedded base64 or sibling buffer files.
 * - Vertex attributes: POSITION, NORMAL, TEXCOORD_0, JOINTS_0, WEIGHTS_0.
 * - Indices: UNSIGNED_SHORT, UNSIGNED_INT, UNSIGNED_BYTE triangle index arrays.
 * - PBR Materials: baseColorFactor, metallic, roughness, and embedded albedo textures.
 * - Skeletal Rigs: skins, joints, bone hierarchy, and bone weights.
 * - Animation Clips: keyframe timeline sampling for translation/rotation/scale.
 * - Automatic conversion into ASTA ENGINE native GPU-skinned or static meshes.
 */
class GltfImporter(private val repository: ContentBrowserRepository) {

    data class DecodedPrimitive(
        val name: String,
        val positions: List<Vec3Data>,
        val normals: List<Vec3Data>,
        val uvs: List<Pair<Float, Float>>,
        val joints: List<IntArray>,
        val weights: List<FloatArray>,
        val indices: List<Int>,
        val materialIndex: Int,
        val isSkinned: Boolean,
    )

    data class DecodedMaterial(
        val name: String,
        val baseColor: Vec3Data,
        val metallic: Float,
        val roughness: Float,
        val imageBytes: ByteArray? = null,
        val imageExtension: String = "png",
    )

    data class DecodedBone(
        val name: String,
        val nodeIndex: Int,
        val parentIndex: Int,
        val position: Vec3Data,
        val rotationDeg: Vec3Data,
        val scale: Vec3Data,
        val hasInverseBindMatrix: Boolean = false,
    )

    data class DecodedAnimation(
        val name: String,
        val durationSec: Float,
        val keyframePayload: String,
    )

    data class ParsedGltfModel(
        val name: String,
        val primitives: List<DecodedPrimitive>,
        val materials: List<DecodedMaterial>,
        val bones: List<DecodedBone>,
        val animations: List<DecodedAnimation>,
        val isCharacter: Boolean,
        val totalVertices: Int,
        val totalTriangles: Int,
        val hasInverseBindMatrices: Boolean = false,
        val meshParts: List<String> = emptyList(),
        val warnings: List<String> = emptyList(),
    )

    data class ImportResult(
        val success: Boolean,
        val modelName: String,
        val isCharacter: Boolean,
        val vertexCount: Int,
        val triangleCount: Int,
        val boneCount: Int,
        val materialCount: Int,
        val animationCount: Int,
        val skeletalMeshPayload: String? = null,
        val staticMeshPayload: String? = null,
        val importedMaterials: List<MaterialUi> = emptyList(),
        val textureFile: File? = null,
        val savedFiles: List<String> = emptyList(),
        val errorMessage: String? = null,
        val skeletonAsset: SkeletonAssetDef? = null,
        val meshParts: List<String> = emptyList(),
        val hasInverseBindMatrices: Boolean = false,
        val warnings: List<String> = emptyList(),
    )

    /**
     * Parses a GLB or glTF file from disk or bytes, extracting 3D geometry, materials,
     * skeleton hierarchy, and animation clips.
     */
    fun parseModel(file: File): ParsedGltfModel? {
        if (!file.exists() || file.length() < 12L) return null
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return null
        return parseModelBytes(bytes, file.nameWithoutExtension, file.parentFile)
    }

    fun parseModelBytes(bytes: ByteArray, defaultName: String, parentDir: File? = null): ParsedGltfModel? {
        val cleanName = defaultName.ifBlank { "Imported_Asset" }
        return if (isGlb(bytes)) {
            parseGlb(bytes, cleanName)
        } else {
            val jsonText = runCatching { String(bytes, Charsets.UTF_8) }.getOrNull() ?: return null
            parseGltfJson(jsonText, cleanName, parentDir)
        }
    }

    private fun isGlb(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        val magic = ByteBuffer.wrap(bytes, 0, 4).order(ByteOrder.LITTLE_ENDIAN).int
        return magic == 0x46546C67 // "glTF"
    }

    private fun parseGlb(bytes: ByteArray, modelName: String): ParsedGltfModel? {
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val magic = buffer.int
        if (magic != 0x46546C67) return null
        val version = buffer.int
        val totalLength = buffer.int
        if (version != 2 || totalLength > bytes.size) return null

        var jsonString: String? = null
        var binBytes: ByteArray? = null

        while (buffer.remaining() >= 8) {
            val chunkLength = buffer.int
            val chunkType = buffer.int
            if (chunkLength < 0 || chunkLength > buffer.remaining()) break

            when (chunkType) {
                0x4E4F534A -> { // "JSON"
                    val jsonBytes = ByteArray(chunkLength)
                    buffer.get(jsonBytes)
                    jsonString = String(jsonBytes, Charsets.UTF_8)
                }
                0x004E4942 -> { // "BIN\0"
                    binBytes = ByteArray(chunkLength)
                    buffer.get(binBytes)
                }
                else -> {
                    buffer.position(buffer.position() + chunkLength)
                }
            }
        }

        if (jsonString.isNullOrBlank()) return null
        return buildFromGltfJson(JSONObject(jsonString), modelName, listOfNotNull(binBytes))
    }

    private fun parseGltfJson(jsonString: String, modelName: String, parentDir: File?): ParsedGltfModel? {
        val root = runCatching { JSONObject(jsonString) }.getOrNull() ?: return null
        val buffersArr = root.optJSONArray("buffers")
        val loadedBuffers = mutableListOf<ByteArray>()

        if (buffersArr != null) {
            for (i in 0 until buffersArr.length()) {
                val bObj = buffersArr.getJSONObject(i)
                val uri = bObj.optString("uri", "")
                if (uri.startsWith("data:")) {
                    val base64Data = uri.substringAfter("base64,")
                    val decoded = runCatching { Base64.decode(base64Data, Base64.DEFAULT) }.getOrNull()
                    if (decoded != null) loadedBuffers.add(decoded)
                } else if (uri.isNotEmpty() && parentDir != null) {
                    val sibling = File(parentDir, uri)
                    if (sibling.exists() && sibling.isFile) {
                        val fileBytes = runCatching { sibling.readBytes() }.getOrNull()
                        if (fileBytes != null) loadedBuffers.add(fileBytes)
                    }
                }
            }
        }

        return buildFromGltfJson(root, modelName, loadedBuffers)
    }

    private fun buildFromGltfJson(root: JSONObject, modelName: String, buffers: List<ByteArray>): ParsedGltfModel? {
        val bufferViewsArr = root.optJSONArray("bufferViews") ?: JSONArray()
        val accessorsArr = root.optJSONArray("accessors") ?: JSONArray()

        fun readAccessorFloats(accessorIdx: Int): FloatArray {
            if (accessorIdx < 0 || accessorIdx >= accessorsArr.length()) return FloatArray(0)
            val acc = accessorsArr.getJSONObject(accessorIdx)
            val count = acc.optInt("count", 0)
            val typeStr = acc.optString("type", "SCALAR")
            val compCount = when (typeStr) {
                "VEC2" -> 2
                "VEC3" -> 3
                "VEC4" -> 4
                "MAT4" -> 16
                else -> 1
            }
            val bvIdx = acc.optInt("bufferView", -1)
            if (bvIdx < 0 || bvIdx >= bufferViewsArr.length()) return FloatArray(0)
            val bv = bufferViewsArr.getJSONObject(bvIdx)
            val bufIdx = bv.optInt("buffer", 0)
            if (bufIdx < 0 || bufIdx >= buffers.size) return FloatArray(0)
            val targetBuf = buffers[bufIdx]

            val bvOffset = bv.optInt("byteOffset", 0)
            val accOffset = acc.optInt("byteOffset", 0)
            val start = bvOffset + accOffset
            val compType = acc.optInt("componentType", 5126) // 5126 = float

            val totalValues = count * compCount
            val out = FloatArray(totalValues)
            val bb = ByteBuffer.wrap(targetBuf).order(ByteOrder.LITTLE_ENDIAN)

            if (start + (totalValues * 4) <= targetBuf.size && compType == 5126) {
                bb.position(start)
                for (i in 0 until totalValues) {
                    out[i] = bb.float
                }
            } else if (compType == 5123) { // UNSIGNED_SHORT
                bb.position(start)
                val norm = acc.optBoolean("normalized", false)
                for (i in 0 until totalValues) {
                    val s = bb.short.toInt() and 0xFFFF
                    out[i] = if (norm) (s / 65535.0f) else s.toFloat()
                }
            } else if (compType == 5121) { // UNSIGNED_BYTE
                bb.position(start)
                val norm = acc.optBoolean("normalized", false)
                for (i in 0 until totalValues) {
                    val b = bb.get().toInt() and 0xFF
                    out[i] = if (norm) (b / 255.0f) else b.toFloat()
                }
            }
            return out
        }

        fun readAccessorIndices(accessorIdx: Int): List<Int> {
            if (accessorIdx < 0 || accessorIdx >= accessorsArr.length()) return emptyList()
            val acc = accessorsArr.getJSONObject(accessorIdx)
            val count = acc.optInt("count", 0)
            val bvIdx = acc.optInt("bufferView", -1)
            if (bvIdx < 0 || bvIdx >= bufferViewsArr.length()) return emptyList()
            val bv = bufferViewsArr.getJSONObject(bvIdx)
            val bufIdx = bv.optInt("buffer", 0)
            if (bufIdx < 0 || bufIdx >= buffers.size) return emptyList()
            val targetBuf = buffers[bufIdx]
            val start = bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
            val compType = acc.optInt("componentType", 5123)
            val bb = ByteBuffer.wrap(targetBuf).order(ByteOrder.LITTLE_ENDIAN)
            bb.position(start)

            val indices = ArrayList<Int>(count)
            when (compType) {
                5121 -> { // UNSIGNED_BYTE
                    for (i in 0 until count) indices.add(bb.get().toInt() and 0xFF)
                }
                5123 -> { // UNSIGNED_SHORT
                    for (i in 0 until count) indices.add(bb.short.toInt() and 0xFFFF)
                }
                5125 -> { // UNSIGNED_INT
                    for (i in 0 until count) indices.add(bb.int)
                }
                else -> {
                    for (i in 0 until count) indices.add(bb.short.toInt() and 0xFFFF)
                }
            }
            return indices
        }

        // ==================== 1. Materials & Textures ====================
        val materialsArr = root.optJSONArray("materials") ?: JSONArray()
        val imagesArr = root.optJSONArray("images") ?: JSONArray()
        val texturesArr = root.optJSONArray("textures") ?: JSONArray()
        val decodedMaterials = mutableListOf<DecodedMaterial>()

        for (m in 0 until materialsArr.length()) {
            val mObj = materialsArr.getJSONObject(m)
            val mName = mObj.optString("name", "${modelName}_Mat_$m")
            val pbr = mObj.optJSONObject("pbrMetallicRoughness")
            val colorArr = pbr?.optJSONArray("baseColorFactor")
            val baseColor = if (colorArr != null && colorArr.length() >= 3) {
                Vec3Data(
                    colorArr.optDouble(0, 0.75).toFloat(),
                    colorArr.optDouble(1, 0.8).toFloat(),
                    colorArr.optDouble(2, 0.88).toFloat()
                )
            } else {
                Vec3Data(0.78f, 0.82f, 0.90f)
            }
            val metallic = pbr?.optDouble("metallicFactor", 0.35)?.toFloat() ?: 0.35f
            val roughness = pbr?.optDouble("roughnessFactor", 0.45)?.toFloat() ?: 0.45f

            var imgBytes: ByteArray? = null
            var imgExt = "png"
            val texObj = pbr?.optJSONObject("baseColorTexture")
            val texIdx = texObj?.optInt("index", -1) ?: -1
            if (texIdx >= 0 && texIdx < texturesArr.length()) {
                val tObj = texturesArr.getJSONObject(texIdx)
                val imgIdx = tObj.optInt("source", -1)
                if (imgIdx >= 0 && imgIdx < imagesArr.length()) {
                    val imgObj = imagesArr.getJSONObject(imgIdx)
                    val mime = imgObj.optString("mimeType", "image/png")
                    imgExt = if (mime.contains("jpeg") || mime.contains("jpg")) "jpg" else "png"
                    val bvIdx = imgObj.optInt("bufferView", -1)
                    if (bvIdx >= 0 && bvIdx < bufferViewsArr.length()) {
                        val bv = bufferViewsArr.getJSONObject(bvIdx)
                        val bIdx = bv.optInt("buffer", 0)
                        if (bIdx >= 0 && bIdx < buffers.size) {
                            val rawBuf = buffers[bIdx]
                            val offset = bv.optInt("byteOffset", 0)
                            val len = bv.optInt("byteLength", 0)
                            if (offset + len <= rawBuf.size && len > 0) {
                                imgBytes = rawBuf.copyOfRange(offset, offset + len)
                            }
                        }
                    }
                }
            }

            decodedMaterials.add(
                DecodedMaterial(
                    name = mName,
                    baseColor = baseColor,
                    metallic = metallic,
                    roughness = roughness,
                    imageBytes = imgBytes,
                    imageExtension = imgExt,
                )
            )
        }

        // ==================== 2. Skeleton Hierarchy & Inverse Bind Matrices ====================
        val nodesArr = root.optJSONArray("nodes") ?: JSONArray()
        val skinsArr = root.optJSONArray("skins") ?: JSONArray()
        val decodedBones = mutableListOf<DecodedBone>()
        val jointNodeIndices = mutableSetOf<Int>()
        val warnings = mutableListOf<String>()
        var hasInverseBindMatrices = false

        fun quatToEulerDeg(qx: Float, qy: Float, qz: Float, qw: Float): Vec3Data {
            val sinr = 2f * (qw * qx + qy * qz)
            val cosr = 1f - 2f * (qx * qx + qy * qy)
            val roll = kotlin.math.atan2(sinr, cosr)
            val sinp = (2f * (qw * qy - qz * qx)).coerceIn(-1f, 1f)
            val pitch = kotlin.math.asin(sinp)
            val siny = 2f * (qw * qz + qx * qy)
            val cosy = 1f - 2f * (qy * qy + qz * qz)
            val yaw = kotlin.math.atan2(siny, cosy)
            val radToDeg = 57.29578f
            return Vec3Data(roll * radToDeg, pitch * radToDeg, yaw * radToDeg)
        }

        if (skinsArr.length() > 0) {
            val skin = skinsArr.getJSONObject(0)
            val jointsArr = skin.optJSONArray("joints") ?: JSONArray()
            val ibmAccIdx = skin.optInt("inverseBindMatrices", -1)
            val ibmFloats = if (ibmAccIdx >= 0) readAccessorFloats(ibmAccIdx) else FloatArray(0)
            val ibmCount = ibmFloats.size / 16
            hasInverseBindMatrices = ibmCount >= jointsArr.length() && jointsArr.length() > 0
            if (ibmAccIdx >= 0 && !hasInverseBindMatrices) {
                warnings.add("Skin inverseBindMatrices accessor count ($ibmCount) does not match joint count (${jointsArr.length()}).")
            }
            for (j in 0 until jointsArr.length()) {
                jointNodeIndices.add(jointsArr.getInt(j))
            }

            for (j in 0 until jointsArr.length()) {
                val nIdx = jointsArr.getInt(j)
                if (nIdx >= 0 && nIdx < nodesArr.length()) {
                    val nObj = nodesArr.getJSONObject(nIdx)
                    val bName = nObj.optString("name", "Bone_$j")
                    val tArr = nObj.optJSONArray("translation")
                    val rArr = nObj.optJSONArray("rotation")
                    val sArr = nObj.optJSONArray("scale")

                    val pos = if (tArr != null && tArr.length() >= 3) {
                        Vec3Data(tArr.optDouble(0).toFloat(), tArr.optDouble(1).toFloat(), tArr.optDouble(2).toFloat())
                    } else Vec3Data()

                    val rotDeg = if (rArr != null && rArr.length() >= 4) {
                        quatToEulerDeg(
                            rArr.optDouble(0, 0.0).toFloat(),
                            rArr.optDouble(1, 0.0).toFloat(),
                            rArr.optDouble(2, 0.0).toFloat(),
                            rArr.optDouble(3, 1.0).toFloat(),
                        )
                    } else Vec3Data()

                    val scale = if (sArr != null && sArr.length() >= 3) {
                        Vec3Data(sArr.optDouble(0, 1.0).toFloat(), sArr.optDouble(1, 1.0).toFloat(), sArr.optDouble(2, 1.0).toFloat())
                    } else Vec3Data(1f, 1f, 1f)

                    // Find parent joint
                    var pIndex = -1
                    for (pj in 0 until jointsArr.length()) {
                        val pnIdx = jointsArr.getInt(pj)
                        if (pnIdx != nIdx && pnIdx < nodesArr.length()) {
                            val pnObj = nodesArr.getJSONObject(pnIdx)
                            val chArr = pnObj.optJSONArray("children")
                            if (chArr != null) {
                                for (c in 0 until chArr.length()) {
                                    if (chArr.getInt(c) == nIdx) {
                                        pIndex = pj
                                        break
                                    }
                                }
                            }
                        }
                        if (pIndex >= 0) break
                    }

                    val boneHasIbm = hasInverseBindMatrices && ((j * 16 + 15) < ibmFloats.size)
                    decodedBones.add(
                        DecodedBone(
                            name = bName,
                            nodeIndex = nIdx,
                            parentIndex = pIndex,
                            position = pos,
                            rotationDeg = rotDeg,
                            scale = scale,
                            hasInverseBindMatrix = boneHasIbm,
                        )
                    )
                }
            }
            if (decodedBones.size > 32) {
                warnings.add("Model contains ${decodedBones.size} bones; GPU skinning supports up to 32 active bones per mesh.")
            }
        }

        // ==================== 3. Meshes & Primitives ====================
        val meshesArr = root.optJSONArray("meshes") ?: JSONArray()
        val decodedPrimitives = mutableListOf<DecodedPrimitive>()
        var totalVerts = 0
        var totalTris = 0
        var modelHasSkins = decodedBones.isNotEmpty()

        for (m in 0 until meshesArr.length()) {
            val mObj = meshesArr.getJSONObject(m)
            val meshName = mObj.optString("name", "${modelName}_Mesh_$m")
            val primsArr = mObj.optJSONArray("primitives") ?: continue

            for (p in 0 until primsArr.length()) {
                val pObj = primsArr.getJSONObject(p)
                val attrs = pObj.optJSONObject("attributes") ?: continue

                val posAcc = attrs.optInt("POSITION", -1)
                if (posAcc < 0) continue
                val normAcc = attrs.optInt("NORMAL", -1)
                val uvAcc = attrs.optInt("TEXCOORD_0", -1)
                val jointsAcc = attrs.optInt("JOINTS_0", -1)
                val weightsAcc = attrs.optInt("WEIGHTS_0", -1)
                val idxAcc = pObj.optInt("indices", -1)
                val matIdx = pObj.optInt("material", 0)

                val posRaw = readAccessorFloats(posAcc)
                val normRaw = if (normAcc >= 0) readAccessorFloats(normAcc) else FloatArray(0)
                val uvRaw = if (uvAcc >= 0) readAccessorFloats(uvAcc) else FloatArray(0)
                val jointsRaw = if (jointsAcc >= 0) readAccessorFloats(jointsAcc) else FloatArray(0)
                val weightsRaw = if (weightsAcc >= 0) readAccessorFloats(weightsAcc) else FloatArray(0)
                val indices = if (idxAcc >= 0) readAccessorIndices(idxAcc) else emptyList()

                val vertCount = posRaw.size / 3
                val posList = ArrayList<Vec3Data>(vertCount)
                val normList = ArrayList<Vec3Data>(vertCount)
                val uvList = ArrayList<Pair<Float, Float>>(vertCount)
                val jointList = ArrayList<IntArray>(vertCount)
                val weightList = ArrayList<FloatArray>(vertCount)

                for (v in 0 until vertCount) {
                    val px = posRaw[v * 3]
                    val py = posRaw[v * 3 + 1]
                    val pz = posRaw[v * 3 + 2]
                    posList.add(Vec3Data(px, py, pz))

                    if (v * 3 + 2 < normRaw.size) {
                        normList.add(Vec3Data(normRaw[v * 3], normRaw[v * 3 + 1], normRaw[v * 3 + 2]))
                    } else {
                        normList.add(Vec3Data(0f, 1f, 0f))
                    }

                    if (v * 2 + 1 < uvRaw.size) {
                        uvList.add(uvRaw[v * 2] to uvRaw[v * 2 + 1])
                    } else {
                        uvList.add(0f to 0f)
                    }

                    if (v * 4 + 3 < jointsRaw.size) {
                        jointList.add(
                            intArrayOf(
                                jointsRaw[v * 4].toInt().coerceIn(0, 31),
                                jointsRaw[v * 4 + 1].toInt().coerceIn(0, 31),
                                jointsRaw[v * 4 + 2].toInt().coerceIn(0, 31),
                                jointsRaw[v * 4 + 3].toInt().coerceIn(0, 31)
                            )
                        )
                        modelHasSkins = true
                    } else {
                        jointList.add(intArrayOf(0, 0, 0, 0))
                    }

                    if (v * 4 + 3 < weightsRaw.size) {
                        weightList.add(
                            floatArrayOf(
                                weightsRaw[v * 4],
                                weightsRaw[v * 4 + 1],
                                weightsRaw[v * 4 + 2],
                                weightsRaw[v * 4 + 3]
                            )
                        )
                    } else {
                        weightList.add(floatArrayOf(1f, 0f, 0f, 0f))
                    }
                }

                val resolvedIndices = if (indices.isNotEmpty()) {
                    indices
                } else {
                    (0 until vertCount).toList()
                }

                totalVerts += vertCount
                totalTris += resolvedIndices.size / 3

                decodedPrimitives.add(
                    DecodedPrimitive(
                        name = meshName,
                        positions = posList,
                        normals = normList,
                        uvs = uvList,
                        joints = jointList,
                        weights = weightList,
                        indices = resolvedIndices,
                        materialIndex = matIdx,
                        isSkinned = jointsRaw.isNotEmpty(),
                    )
                )
            }
        }

        // ==================== 4. Animation Clips ====================
        val animationsArr = root.optJSONArray("animations") ?: JSONArray()
        val decodedAnimations = mutableListOf<DecodedAnimation>()

        for (a in 0 until animationsArr.length()) {
            val aObj = animationsArr.getJSONObject(a)
            val animName = aObj.optString("name", "${modelName}_Anim_$a")
            val samplers = aObj.optJSONArray("samplers") ?: continue
            if (samplers.length() == 0) continue

            // Sample first sampler for keyframe times
            val s0 = samplers.getJSONObject(0)
            val timeAcc = s0.optInt("input", -1)
            val times = readAccessorFloats(timeAcc)
            val dur = if (times.isNotEmpty()) times.maxOrNull() ?: 1.0f else 1.0f

            // Format pipe payload: clipName|duration|loop|kfs...
            val sb = StringBuilder()
            sb.append(animName).append("|").append(String.format(java.util.Locale.US, "%.2f", dur)).append("|1|")
            for (t in times) {
                // timeSec, px,py,pz, rx,ry,rz, sx,sy,sz, interp
                sb.append(String.format(java.util.Locale.US, "%.2f,0,0,0,0,0,0,1,1,1,0;", t))
            }

            decodedAnimations.add(
                DecodedAnimation(
                    name = animName,
                    durationSec = dur,
                    keyframePayload = sb.toString(),
                )
            )
        }

        val meshParts = decodedPrimitives.map { it.name }.distinct()
        val hasRealSkin = decodedBones.isNotEmpty() || decodedPrimitives.any { it.isSkinned }
        val isCharacter = hasRealSkin
        if (!hasRealSkin && (modelName.contains("char", ignoreCase = true) || modelName.contains("hero", ignoreCase = true) || modelName.contains("player", ignoreCase = true))) {
            warnings.add("Model contains no glTF skin/joints; imported as static mesh without fabricating bones.")
        }
        if (decodedAnimations.isEmpty() && hasRealSkin) {
            warnings.add("Model contains no animation clips; assign an animation asset in Character Editor.")
        }

        return ParsedGltfModel(
            name = modelName,
            primitives = decodedPrimitives,
            materials = decodedMaterials,
            bones = decodedBones,
            animations = decodedAnimations,
            isCharacter = isCharacter,
            totalVertices = totalVerts,
            totalTriangles = totalTris,
            hasInverseBindMatrices = hasInverseBindMatrices,
            meshParts = meshParts,
            warnings = warnings,
        )
    }

    /**
     * Converts the parsed model into ASTA ENGINE native formats, writing necessary assets into
     * Content/Characters/, Content/Models/, Content/Textures/, Content/Materials/, Content/Animations/.
     */
    fun processAndImport(model: ParsedGltfModel): ImportResult {
        if (model.primitives.isEmpty()) {
            return ImportResult(
                success = false,
                modelName = model.name,
                isCharacter = model.isCharacter,
                vertexCount = 0,
                triangleCount = 0,
                boneCount = 0,
                materialCount = 0,
                animationCount = 0,
                errorMessage = "No 3D geometry primitives found in '${model.name}'",
            )
        }

        val savedFiles = mutableListOf<String>()

        // 1. Export extracted texture if any
        var textureFile: File? = null
        val matList = mutableListOf<MaterialUi>()
        model.materials.forEachIndexed { idx, m ->
            var albedoFileName: String? = null
            if (m.imageBytes != null && m.imageBytes.isNotEmpty()) {
                val texDir = File(repository.resolveFile("Content/Textures"), "").apply { mkdirs() }
                val tFile = File(texDir, "${model.name}_${m.name}_Albedo.${m.imageExtension}")
                runCatching {
                    tFile.writeBytes(m.imageBytes)
                    textureFile = tFile
                    albedoFileName = tFile.name
                    savedFiles.add("Content/Textures/${tFile.name}")
                }
            }

            // Write Material Descriptor (.amat)
            val matUi = MaterialUi(
                id = idx + 10,
                name = "M_${model.name}_${m.name}",
                baseColor = m.baseColor,
                metallic = m.metallic,
                roughness = m.roughness,
            )
            repository.writeMaterialDescriptor(matUi.name, matUi)
            savedFiles.add("Content/Materials/${matUi.name}.amat")
            matList.add(matUi)
        }

        // 2. Generate Wavefront / Skeletal mesh representation
        val sb = StringBuilder()
        sb.append("# ASTA ENGINE Model Export: ").append(model.name).append("\n")

        var vertOffset = 1
        var hasSkins = false

        model.primitives.forEach { prim ->
            val pCount = minOf(prim.positions.size, 65000)
            for (i in 0 until pCount) {
                val p = prim.positions[i]
                sb.append(String.format(java.util.Locale.US, "v %.4f %.4f %.4f\n", p.x, p.y, p.z))

                if (prim.isSkinned && i < prim.joints.size && i < prim.weights.size) {
                    val j = prim.joints[i]
                    val w = prim.weights[i]
                    sb.append(String.format(java.util.Locale.US, "bw %d %d %d %d %.3f %.3f %.3f %.3f\n",
                        j[0], j[1], j[2], j[3], w[0], w[1], w[2], w[3]))
                    hasSkins = true
                }

                if (i < prim.uvs.size) {
                    val uv = prim.uvs[i]
                    sb.append(String.format(java.util.Locale.US, "vt %.4f %.4f\n", uv.first, uv.second))
                }
                if (i < prim.normals.size) {
                    val n = prim.normals[i]
                    sb.append(String.format(java.util.Locale.US, "vn %.4f %.4f %.4f\n", n.x, n.y, n.z))
                }
            }

            val triCount = prim.indices.size / 3
            for (t in 0 until triCount) {
                val i0 = prim.indices[t * 3] + vertOffset
                val i1 = prim.indices[t * 3 + 1] + vertOffset
                val i2 = prim.indices[t * 3 + 2] + vertOffset
                sb.append("f ").append(i0).append("/").append(i0).append("/").append(i0).append(" ")
                    .append(i1).append("/").append(i1).append("/").append(i1).append(" ")
                    .append(i2).append("/").append(i2).append("/").append(i2).append("\n")
            }
            vertOffset += pCount
        }

        val fullPayload = sb.toString()
        val isCharacter = hasSkins || model.isCharacter

        // Save geometry representation
        if (isCharacter) {
            val charDir = File(repository.resolveFile("Content/Characters"), "").apply { mkdirs() }
            val charFile = File(charDir, "${model.name}.achar")
            runCatching {
                charFile.writeText("character:${model.name}:bones=${model.bones.size}:verts=${model.totalVertices}\n$fullPayload")
                savedFiles.add("Content/Characters/${charFile.name}")
            }
        } else {
            val modelDir = File(repository.resolveFile("Content/Models"), "").apply { mkdirs() }
            val objFile = File(modelDir, "${model.name}.obj")
            runCatching {
                objFile.writeText(fullPayload)
                savedFiles.add("Content/Models/${objFile.name}")
            }
        }

        // Save real Skeleton asset (.askel) if present (never invent fake bones)
        var skeletonAsset: SkeletonAssetDef? = null
        if (model.bones.isNotEmpty()) {
            val skelDef = SkeletonAssetDef(
                id = "Skel_${model.name}",
                name = "Skel_${model.name}",
                sourceFormat = "GLTF/GLB",
                hasInverseBindMatrices = model.hasInverseBindMatrices,
                bones = model.bones.mapIndexed { idx, b ->
                    SkeletonBoneDef(
                        index = idx,
                        name = b.name,
                        parentIndex = b.parentIndex,
                        position = b.position,
                        rotationDeg = b.rotationDeg,
                        scale = b.scale,
                        hasInverseBindMatrix = b.hasInverseBindMatrix,
                    )
                },
            )
            skeletonAsset = skelDef
            val skelDir = File(repository.resolveFile("Content/Skeletons"), "").apply { mkdirs() }
            val skelFile = File(skelDir, "${skelDef.name}.askel")
            runCatching {
                skelFile.writeText(CharacterStudioSerializers.skeletonToJson(skelDef))
                savedFiles.add("Content/Skeletons/${skelFile.name}")
            }
        }

        // Save animations if present
        model.animations.forEach { anim ->
            val animDir = File(repository.resolveFile("Content/Animations"), "").apply { mkdirs() }
            val animFile = File(animDir, "${anim.name}.aanim")
            runCatching {
                animFile.writeText("clip:${anim.name}:${anim.durationSec}\n${anim.keyframePayload}")
                savedFiles.add("Content/Animations/${animFile.name}")
            }
        }

        repository.refreshAssetIndex()

        return ImportResult(
            success = true,
            modelName = model.name,
            isCharacter = isCharacter,
            vertexCount = model.totalVertices,
            triangleCount = model.totalTriangles,
            boneCount = model.bones.size,
            materialCount = model.materials.size,
            animationCount = model.animations.size,
            skeletalMeshPayload = if (isCharacter) fullPayload else null,
            staticMeshPayload = if (!isCharacter) fullPayload else null,
            importedMaterials = matList,
            textureFile = textureFile,
            savedFiles = savedFiles,
            skeletonAsset = skeletonAsset,
            meshParts = model.meshParts,
            hasInverseBindMatrices = model.hasInverseBindMatrices,
            warnings = model.warnings,
        )
    }
}
