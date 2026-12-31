package com.example.engine

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Vehicle part classification detected automatically from glTF node/mesh names.
 */
enum class VehiclePartRole(val label: String) {
    OTHER("Part"),
    CHASSIS("Chassis / Body"),
    WHEEL_FL("Wheel Front-Left"),
    WHEEL_FR("Wheel Front-Right"),
    WHEEL_RL("Wheel Rear-Left"),
    WHEEL_RR("Wheel Rear-Right"),
    WHEEL_OTHER("Wheel"),
    DOOR("Door"),
    INTERIOR("Interior"),
    GLASS("Glass / Window"),
    STEERING_WHEEL("Steering Wheel"),
    HEADLIGHT("Headlight"),
}

enum class ImportedAssetKind(val label: String) {
    STATIC_MESH("Static Mesh"),
    CHARACTER("Skeletal Character"),
    VEHICLE("Vehicle"),
}

/**
 * Real glTF 2.0 / GLB 3D asset importer for ASTA ENGINE 0.11.
 *
 * Supports:
 * - Binary GLB (.glb) with strict header/version/chunk validation.
 * - Standard glTF (.gltf) with embedded base64 data URIs or sibling .bin / image files.
 * - Vertex attributes: POSITION, NORMAL, TEXCOORD_0, JOINTS_0, WEIGHTS_0.
 * - Interleaved buffers via bufferView.byteStride.
 * - Indices: UNSIGNED_BYTE, UNSIGNED_SHORT, UNSIGNED_INT.
 * - Full PBR materials: baseColorFactor/Texture, metallicRoughnessFactor/Texture,
 *   normalTexture, occlusionTexture, emissiveFactor/Texture, alphaMode/alphaCutoff, doubleSided.
 * - Node hierarchy preservation with full TRS & 4x4 matrix decomposition.
 * - Real skeletal rigs, joints, inverse bind matrices, and bone weight normalization.
 * - Real animation clip decoding: per-bone translation/rotation(quat->euler)/scale keyframes.
 * - Vehicle modular part detection (chassis, wheels, doors, interior, glass).
 * - Multi-primitive export preserving separate material slots & hierarchy.
 */
class GltfImporter(private val repository: ContentBrowserRepository) {

    data class DecodedPrimitive(
        val name: String,
        val nodeName: String = name,
        val nodeIndex: Int = -1,
        val parentNodeIndex: Int = -1,
        val positions: List<Vec3Data>,
        val normals: List<Vec3Data>,
        val uvs: List<Pair<Float, Float>>,
        val joints: List<IntArray>,
        val weights: List<FloatArray>,
        val indices: List<Int>,
        val materialIndex: Int,
        val isSkinned: Boolean,
        val localPosition: Vec3Data = Vec3Data(),
        val localRotationDeg: Vec3Data = Vec3Data(),
        val localScale: Vec3Data = Vec3Data(1f, 1f, 1f),
        val vehiclePartRole: VehiclePartRole = VehiclePartRole.OTHER,
        val morphTargetNames: List<String> = emptyList(),
    )

    data class DecodedImage(
        val bytes: ByteArray,
        val extension: String = "png",
        val label: String = "tex",
    )

    data class DecodedMaterial(
        val name: String,
        val baseColor: Vec3Data,
        val alpha: Float = 1.0f,
        val metallic: Float,
        val roughness: Float,
        val normalStrength: Float = 1.0f,
        val emissive: Vec3Data = Vec3Data(),
        val alphaCutoff: Float = 0.0f,
        val doubleSided: Boolean = false,
        val imageBytes: ByteArray? = null,
        val imageExtension: String = "png",
        val normalImage: DecodedImage? = null,
        val metallicRoughnessImage: DecodedImage? = null,
        val occlusionImage: DecodedImage? = null,
        val emissiveImage: DecodedImage? = null,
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

    data class DecodedBoneKeyframe(
        val timeSec: Float,
        val position: Vec3Data? = null,
        val rotationDeg: Vec3Data? = null,
        val scale: Vec3Data? = null,
        val interpMode: Int = 0, // 0=Linear, 1=Step, 2=Cubic
    )

    data class DecodedBoneChannel(
        val boneName: String,
        val nodeIndex: Int,
        val keyframes: List<DecodedBoneKeyframe>,
    )

    data class DecodedAnimation(
        val name: String,
        val durationSec: Float,
        val keyframePayload: String,
        val boneChannels: List<DecodedBoneChannel> = emptyList(),
        val nativeBoneTracksPayload: String = "",
        val hasRootMotion: Boolean = false,
    )

    data class DecodedNode(
        val index: Int,
        val name: String,
        val parentIndex: Int,
        val meshIndex: Int,
        val skinIndex: Int,
        val position: Vec3Data,
        val rotationDeg: Vec3Data,
        val scale: Vec3Data,
        val vehiclePartRole: VehiclePartRole,
    )

    data class ImportedPrimitiveBundle(
        val name: String,
        val nodeName: String,
        val nodeIndex: Int,
        val parentNodeIndex: Int,
        val objPayload: String,
        val materialSlotIndex: Int,
        val isSkinned: Boolean,
        val vertexCount: Int,
        val triangleCount: Int,
        val localPosition: Vec3Data,
        val localRotationDeg: Vec3Data,
        val localScale: Vec3Data,
        val vehiclePartRole: VehiclePartRole,
    )

    data class ImportedMaterialTextures(
        val materialIndex: Int,
        val materialName: String,
        val albedoFile: File? = null,
        val normalFile: File? = null,
        val metallicRoughnessFile: File? = null,
        val occlusionFile: File? = null,
        val emissiveFile: File? = null,
        val doubleSided: Boolean = false,
        val alphaCutoff: Float = 0f,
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
        val assetKind: ImportedAssetKind = if (isCharacter) ImportedAssetKind.CHARACTER else ImportedAssetKind.STATIC_MESH,
        val nodes: List<DecodedNode> = emptyList(),
        val isVehicle: Boolean = false,
        val vehiclePartCount: Int = 0,
        val skeletonValidationSummary: String = "",
        val morphTargetNames: List<String> = emptyList(),
        val characterBodyType: CharacterBodyType = CharacterBodyType.UNSPECIFIED,
        val characterPartCategory: CharacterPartCategory = CharacterPartCategory.FULL_CHARACTER,
        val hasRootMotionClips: Boolean = false,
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
        val assetKind: ImportedAssetKind = if (isCharacter) ImportedAssetKind.CHARACTER else ImportedAssetKind.STATIC_MESH,
        val isVehicle: Boolean = false,
        val primitiveBundles: List<ImportedPrimitiveBundle> = emptyList(),
        val materialTextures: List<ImportedMaterialTextures> = emptyList(),
        val animations: List<DecodedAnimation> = emptyList(),
        val skeletonValidationSummary: String = "",
        val morphTargetNames: List<String> = emptyList(),
        val characterBodyType: CharacterBodyType = CharacterBodyType.UNSPECIFIED,
        val characterPartCategory: CharacterPartCategory = CharacterPartCategory.FULL_CHARACTER,
        val thumbnailFile: File? = null,
        val hasRootMotionClips: Boolean = false,
    )

    data class ValidationReport(
        val isValid: Boolean,
        val format: String,
        val error: String? = null,
        val warnings: List<String> = emptyList(),
    )

    fun validateFile(file: File): ValidationReport {
        if (!file.exists()) return ValidationReport(false, "UNKNOWN", "File does not exist: ${file.name}")
        if (!file.isFile) return ValidationReport(false, "UNKNOWN", "Path is not a regular file: ${file.name}")
        if (file.length() < 12L) return ValidationReport(false, "UNKNOWN", "File '${file.name}' is too small (${file.length()} bytes) to be a valid glTF/GLB asset.")
        val bytes = runCatching { file.readBytes() }.getOrNull()
            ?: return ValidationReport(false, "UNKNOWN", "Unable to read bytes from '${file.name}'.")
        return validateBytes(bytes)
    }

    fun validateBytes(bytes: ByteArray): ValidationReport {
        if (bytes.size < 12) return ValidationReport(false, "UNKNOWN", "Asset is smaller than the 12-byte GLB header.")
        return if (isGlb(bytes)) {
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            bb.int // magic
            val version = bb.int
            val totalLen = bb.int
            if (version != 2) {
                return ValidationReport(false, "GLB", "Unsupported GLB version $version (only glTF 2.0 is supported).")
            }
            if (totalLen < 20 || totalLen > bytes.size) {
                return ValidationReport(false, "GLB", "Corrupt GLB length header ($totalLen bytes declared, ${bytes.size} bytes present).")
            }
            var hasJson = false
            var pos = 12
            while (pos + 8 <= bytes.size) {
                bb.position(pos)
                val chunkLen = bb.int
                val chunkType = bb.int
                if (chunkLen < 0 || pos + 8L + chunkLen.toLong() > bytes.size.toLong()) {
                    return ValidationReport(false, "GLB", "Truncated GLB chunk at offset $pos.")
                }
                if (chunkType == 0x4E4F534A) hasJson = true
                pos += 8 + chunkLen
            }
            if (!hasJson) return ValidationReport(false, "GLB", "GLB file is missing its JSON scene chunk.")
            ValidationReport(true, "GLB")
        } else {
            val text = runCatching { String(bytes, Charsets.UTF_8) }.getOrNull()
                ?: return ValidationReport(false, "GLTF", "Unable to decode glTF file as UTF-8 JSON.")
            val root = runCatching { JSONObject(text) }.getOrNull()
                ?: return ValidationReport(false, "GLTF", "Invalid JSON syntax in glTF file.")
            val assetVersion = root.optJSONObject("asset")?.optString("version", "") ?: ""
            val warnings = mutableListOf<String>()
            if (assetVersion.isNotEmpty() && !assetVersion.startsWith("2")) {
                return ValidationReport(false, "GLTF", "Unsupported glTF asset version '$assetVersion' (expected 2.x).")
            }
            if (!root.has("meshes") || (root.optJSONArray("meshes")?.length() ?: 0) == 0) {
                return ValidationReport(false, "GLTF", "glTF asset contains no 3D meshes.")
            }
            if (root.has("extensionsRequired")) {
                val req = root.optJSONArray("extensionsRequired")
                if (req != null) {
                    for (i in 0 until req.length()) {
                        val ext = req.optString(i)
                        if (ext == "KHR_draco_mesh_compression" || ext == "EXT_meshopt_compression") {
                            return ValidationReport(false, "GLTF", "Compressed glTF extension '$ext' is not yet supported. Export uncompressed glTF/GLB.")
                        } else if (ext.isNotBlank()) {
                            warnings.add("Required extension '$ext' may not be fully supported.")
                        }
                    }
                }
            }
            ValidationReport(true, "GLTF", warnings = warnings)
        }
    }

    /**
     * Parses a GLB or glTF file from disk or bytes, extracting full geometry, PBR materials/textures,
     * node hierarchy, skeleton/inverseBindMatrices, and real animation clip tracks.
     */
    fun parseModel(file: File): ParsedGltfModel? {
        if (!file.exists() || file.length() < 12L) return null
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return null
        return parseModelBytes(bytes, file.nameWithoutExtension, file.parentFile)
    }

    fun parseModelWithError(file: File): Pair<ParsedGltfModel?, String?> {
        val check = validateFile(file)
        if (!check.isValid) return null to check.error
        val bytes = runCatching { file.readBytes() }.getOrNull()
            ?: return null to "Unable to read '${file.name}'."
        val model = parseModelBytes(bytes, file.nameWithoutExtension, file.parentFile)
        return if (model == null) {
            null to "Failed to decode glTF/GLB scene data in '${file.name}'."
        } else if (model.primitives.isEmpty()) {
            null to "No renderable triangle primitives found in '${file.name}'."
        } else {
            model to null
        }
    }

    fun parseModelBytes(bytes: ByteArray, defaultName: String, parentDir: File? = null): ParsedGltfModel? {
        val cleanName = sanitizeFileBase(defaultName.ifBlank { "Imported_Asset" })
        return if (isGlb(bytes)) {
            parseGlb(bytes, cleanName, parentDir)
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

    private fun parseGlb(bytes: ByteArray, modelName: String, parentDir: File?): ParsedGltfModel? {
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val magic = buffer.int
        if (magic != 0x46546C67) return null
        val version = buffer.int
        val totalLength = buffer.int
        if (version != 2 || totalLength < 20 || totalLength > bytes.size) return null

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
        val root = runCatching { JSONObject(jsonString) }.getOrNull() ?: return null
        return buildFromGltfJson(root, modelName, listOfNotNull(binBytes), parentDir)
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

        return buildFromGltfJson(root, modelName, loadedBuffers, parentDir)
    }

    private fun buildFromGltfJson(
        root: JSONObject,
        modelName: String,
        buffers: List<ByteArray>,
        parentDir: File?,
    ): ParsedGltfModel? {
        val warnings = mutableListOf<String>()
        val reqExt = root.optJSONArray("extensionsRequired")
        if (reqExt != null) {
            for (i in 0 until reqExt.length()) {
                val ext = reqExt.optString(i)
                if (ext == "KHR_draco_mesh_compression" || ext == "EXT_meshopt_compression") {
                    warnings.add("Compressed extension '$ext' is unsupported; export uncompressed glTF/GLB.")
                    return null
                }
            }
        }

        val bufferViewsArr = root.optJSONArray("bufferViews") ?: JSONArray()
        val accessorsArr = root.optJSONArray("accessors") ?: JSONArray()

        fun componentByteSize(compType: Int): Int = when (compType) {
            5120, 5121 -> 1 // BYTE, UNSIGNED_BYTE
            5122, 5123 -> 2 // SHORT, UNSIGNED_SHORT
            5125, 5126 -> 4 // UNSIGNED_INT, FLOAT
            else -> 4
        }

        fun readAccessorFloats(accessorIdx: Int): FloatArray {
            if (accessorIdx < 0 || accessorIdx >= accessorsArr.length()) return FloatArray(0)
            val acc = accessorsArr.getJSONObject(accessorIdx)
            val count = acc.optInt("count", 0)
            if (count <= 0) return FloatArray(0)
            val typeStr = acc.optString("type", "SCALAR")
            val compCount = when (typeStr) {
                "VEC2" -> 2
                "VEC3" -> 3
                "VEC4" -> 4
                "MAT2" -> 4
                "MAT3" -> 9
                "MAT4" -> 16
                else -> 1
            }
            val bvIdx = acc.optInt("bufferView", -1)
            if (bvIdx < 0 || bvIdx >= bufferViewsArr.length()) return FloatArray(0)
            val bv = bufferViewsArr.getJSONObject(bvIdx)
            val bufIdx = bv.optInt("buffer", 0)
            if (bufIdx < 0 || bufIdx >= buffers.size) return FloatArray(0)
            val targetBuf = buffers[bufIdx]

            val compType = acc.optInt("componentType", 5126)
            val compSize = componentByteSize(compType)
            val elemSize = compCount * compSize
            val rawStride = bv.optInt("byteStride", 0)
            val stride = if (rawStride > 0) rawStride else elemSize
            val bvOffset = bv.optInt("byteOffset", 0)
            val accOffset = acc.optInt("byteOffset", 0)
            val baseStart = bvOffset + accOffset
            val normalized = acc.optBoolean("normalized", false)

            val out = FloatArray(count * compCount)
            val bb = ByteBuffer.wrap(targetBuf).order(ByteOrder.LITTLE_ENDIAN)

            for (i in 0 until count) {
                val elemPos = baseStart + i * stride
                if (elemPos < 0 || elemPos + elemSize > targetBuf.size) break
                bb.position(elemPos)
                val outBase = i * compCount
                for (c in 0 until compCount) {
                    val v = when (compType) {
                        5126 -> bb.float
                        5123 -> {
                            val s = bb.short.toInt() and 0xFFFF
                            if (normalized) s / 65535f else s.toFloat()
                        }
                        5122 -> {
                            val s = bb.short.toInt()
                            if (normalized) (s / 32767f).coerceAtLeast(-1f) else s.toFloat()
                        }
                        5121 -> {
                            val b = bb.get().toInt() and 0xFF
                            if (normalized) b / 255f else b.toFloat()
                        }
                        5120 -> {
                            val b = bb.get().toInt()
                            if (normalized) (b / 127f).coerceAtLeast(-1f) else b.toFloat()
                        }
                        5125 -> (bb.int.toLong() and 0xFFFFFFFFL).toFloat()
                        else -> bb.float
                    }
                    out[outBase + c] = if (v.isFinite()) v else 0f
                }
            }
            return out
        }

        fun readAccessorInts(accessorIdx: Int): IntArray {
            if (accessorIdx < 0 || accessorIdx >= accessorsArr.length()) return IntArray(0)
            val acc = accessorsArr.getJSONObject(accessorIdx)
            val count = acc.optInt("count", 0)
            if (count <= 0) return IntArray(0)
            val compCount = when (acc.optString("type", "SCALAR")) {
                "VEC2" -> 2
                "VEC3" -> 3
                "VEC4" -> 4
                else -> 1
            }
            val bvIdx = acc.optInt("bufferView", -1)
            if (bvIdx < 0 || bvIdx >= bufferViewsArr.length()) return IntArray(0)
            val bv = bufferViewsArr.getJSONObject(bvIdx)
            val bufIdx = bv.optInt("buffer", 0)
            if (bufIdx < 0 || bufIdx >= buffers.size) return IntArray(0)
            val targetBuf = buffers[bufIdx]
            val compType = acc.optInt("componentType", 5123)
            val elemSize = compCount * componentByteSize(compType)
            val rawStride = bv.optInt("byteStride", 0)
            val stride = if (rawStride > 0) rawStride else elemSize
            val baseStart = bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
            val out = IntArray(count * compCount)
            val bb = ByteBuffer.wrap(targetBuf).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until count) {
                val elemPos = baseStart + i * stride
                if (elemPos < 0 || elemPos + elemSize > targetBuf.size) break
                bb.position(elemPos)
                val outBase = i * compCount
                for (c in 0 until compCount) {
                    out[outBase + c] = when (compType) {
                        5121 -> bb.get().toInt() and 0xFF
                        5123 -> bb.short.toInt() and 0xFFFF
                        5125 -> bb.int
                        else -> bb.short.toInt() and 0xFFFF
                    }
                }
            }
            return out
        }

        // ==================== 1. Materials & Full PBR Textures ====================
        val materialsArr = root.optJSONArray("materials") ?: JSONArray()
        val imagesArr = root.optJSONArray("images") ?: JSONArray()
        val texturesArr = root.optJSONArray("textures") ?: JSONArray()

        fun decodeTextureImage(texObj: JSONObject?, label: String): DecodedImage? {
            if (texObj == null) return null
            val texIdx = texObj.optInt("index", -1)
            if (texIdx < 0 || texIdx >= texturesArr.length()) return null
            val imgIdx = texturesArr.getJSONObject(texIdx).optInt("source", -1)
            if (imgIdx < 0 || imgIdx >= imagesArr.length()) return null
            val imgObj = imagesArr.getJSONObject(imgIdx)
            val mime = imgObj.optString("mimeType", "")
            var ext = when {
                mime.contains("jpeg", true) || mime.contains("jpg", true) -> "jpg"
                mime.contains("webp", true) -> "webp"
                else -> "png"
            }

            // Embedded bufferView
            val bvIdx = imgObj.optInt("bufferView", -1)
            if (bvIdx >= 0 && bvIdx < bufferViewsArr.length()) {
                val bv = bufferViewsArr.getJSONObject(bvIdx)
                val bIdx = bv.optInt("buffer", 0)
                if (bIdx in buffers.indices) {
                    val rawBuf = buffers[bIdx]
                    val offset = bv.optInt("byteOffset", 0)
                    val len = bv.optInt("byteLength", 0)
                    if (offset >= 0 && len > 0 && offset + len <= rawBuf.size) {
                        return DecodedImage(rawBuf.copyOfRange(offset, offset + len), ext, label)
                    }
                }
            }

            // Data URI or sibling image file
            val uri = imgObj.optString("uri", "")
            if (uri.startsWith("data:")) {
                if (uri.contains("image/jpeg", true) || uri.contains("image/jpg", true)) ext = "jpg"
                else if (uri.contains("image/webp", true)) ext = "webp"
                val decoded = runCatching { Base64.decode(uri.substringAfter("base64,"), Base64.DEFAULT) }.getOrNull()
                if (decoded != null && decoded.isNotEmpty()) return DecodedImage(decoded, ext, label)
            } else if (uri.isNotEmpty() && parentDir != null) {
                val sibling = File(parentDir, uri)
                if (sibling.exists() && sibling.isFile) {
                    val fileExt = sibling.extension.lowercase(Locale.US).takeIf { it in listOf("png", "jpg", "jpeg", "webp") } ?: ext
                    val raw = runCatching { sibling.readBytes() }.getOrNull()
                    if (raw != null && raw.isNotEmpty()) return DecodedImage(raw, fileExt, label)
                }
            }
            return null
        }

        val decodedMaterials = mutableListOf<DecodedMaterial>()
        for (m in 0 until materialsArr.length()) {
            val mObj = materialsArr.getJSONObject(m)
            val mName = sanitizeFileBase(mObj.optString("name", "${modelName}_Mat_$m"))
            val pbr = mObj.optJSONObject("pbrMetallicRoughness")
            val colorArr = pbr?.optJSONArray("baseColorFactor")
            val baseColor = if (colorArr != null && colorArr.length() >= 3) {
                Vec3Data(
                    colorArr.optDouble(0, 0.78).toFloat().coerceIn(0f, 1f),
                    colorArr.optDouble(1, 0.80).toFloat().coerceIn(0f, 1f),
                    colorArr.optDouble(2, 0.84).toFloat().coerceIn(0f, 1f),
                )
            } else {
                Vec3Data(0.80f, 0.82f, 0.86f)
            }
            val alpha = if (colorArr != null && colorArr.length() >= 4) {
                colorArr.optDouble(3, 1.0).toFloat().coerceIn(0.05f, 1.0f)
            } else 1.0f
            val metallic = pbr?.optDouble("metallicFactor", 0.25)?.toFloat()?.coerceIn(0f, 1f) ?: 0.25f
            val roughness = pbr?.optDouble("roughnessFactor", 0.50)?.toFloat()?.coerceIn(0.04f, 1f) ?: 0.50f

            val albedoImg = decodeTextureImage(pbr?.optJSONObject("baseColorTexture"), "Albedo")
            val normObj = mObj.optJSONObject("normalTexture")
            val normalImg = decodeTextureImage(normObj, "Normal")
            val normalStrength = normObj?.optDouble("scale", 1.0)?.toFloat()?.coerceIn(0f, 4f) ?: 1.0f
            val mrImg = decodeTextureImage(pbr?.optJSONObject("metallicRoughnessTexture"), "ORM")
            val occImg = decodeTextureImage(mObj.optJSONObject("occlusionTexture"), "AO")
            val emImg = decodeTextureImage(mObj.optJSONObject("emissiveTexture"), "Emissive")

            val emArr = mObj.optJSONArray("emissiveFactor")
            val emissive = if (emArr != null && emArr.length() >= 3) {
                Vec3Data(
                    emArr.optDouble(0, 0.0).toFloat().coerceIn(0f, 4f),
                    emArr.optDouble(1, 0.0).toFloat().coerceIn(0f, 4f),
                    emArr.optDouble(2, 0.0).toFloat().coerceIn(0f, 4f),
                )
            } else Vec3Data()

            val alphaMode = mObj.optString("alphaMode", "OPAQUE")
            val alphaCutoff = if (alphaMode.equals("MASK", true)) {
                mObj.optDouble("alphaCutoff", 0.5).toFloat().coerceIn(0.01f, 0.99f)
            } else 0f
            val doubleSided = mObj.optBoolean("doubleSided", false)

            decodedMaterials.add(
                DecodedMaterial(
                    name = mName,
                    baseColor = baseColor,
                    alpha = alpha,
                    metallic = metallic,
                    roughness = roughness,
                    normalStrength = normalStrength,
                    emissive = emissive,
                    alphaCutoff = alphaCutoff,
                    doubleSided = doubleSided,
                    imageBytes = albedoImg?.bytes,
                    imageExtension = albedoImg?.extension ?: "png",
                    normalImage = normalImg,
                    metallicRoughnessImage = mrImg,
                    occlusionImage = occImg,
                    emissiveImage = emImg,
                )
            )
        }

        // ==================== 2. Full Node Hierarchy & Transform Decomposition ====================
        val nodesArr = root.optJSONArray("nodes") ?: JSONArray()
        val parentMap = IntArray(nodesArr.length()) { -1 }
        for (i in 0 until nodesArr.length()) {
            val ch = nodesArr.getJSONObject(i).optJSONArray("children") ?: continue
            for (c in 0 until ch.length()) {
                val childIdx = ch.optInt(c, -1)
                if (childIdx in parentMap.indices) parentMap[childIdx] = i
            }
        }

        val decodedNodes = mutableListOf<DecodedNode>()
        for (i in 0 until nodesArr.length()) {
            val nObj = nodesArr.getJSONObject(i)
            val nName = nObj.optString("name", "Node_$i")
            val (pos, rotDeg, scl) = extractNodeTrs(nObj)
            decodedNodes.add(
                DecodedNode(
                    index = i,
                    name = nName,
                    parentIndex = parentMap[i],
                    meshIndex = nObj.optInt("mesh", -1),
                    skinIndex = nObj.optInt("skin", -1),
                    position = pos,
                    rotationDeg = rotDeg,
                    scale = scl,
                    vehiclePartRole = classifyVehiclePart(nName),
                )
            )
        }

        // ==================== 3. Skeleton Hierarchy & Inverse Bind Matrices ====================
        val skinsArr = root.optJSONArray("skins") ?: JSONArray()
        val decodedBones = mutableListOf<DecodedBone>()
        var hasInverseBindMatrices = false
        val maxNativeBones = 48

        if (skinsArr.length() > 0) {
            val skin = skinsArr.getJSONObject(0)
            val jointsArr = skin.optJSONArray("joints") ?: JSONArray()
            val ibmAccIdx = skin.optInt("inverseBindMatrices", -1)
            val ibmFloats = if (ibmAccIdx >= 0) readAccessorFloats(ibmAccIdx) else FloatArray(0)
            val ibmCount = ibmFloats.size / 16
            hasInverseBindMatrices = ibmCount >= jointsArr.length() && jointsArr.length() > 0
            if (ibmAccIdx >= 0 && !hasInverseBindMatrices) {
                warnings.add("inverseBindMatrices count ($ibmCount) does not match joint count (${jointsArr.length()}).")
            }

            val jointNodeToBoneIdx = mutableMapOf<Int, Int>()
            for (j in 0 until jointsArr.length()) {
                jointNodeToBoneIdx[jointsArr.getInt(j)] = j
            }

            for (j in 0 until jointsArr.length()) {
                val nIdx = jointsArr.getInt(j)
                val node = decodedNodes.getOrNull(nIdx) ?: continue
                // Walk up parent chain to find nearest ancestor joint
                var pJointIdx = -1
                var cursor = node.parentIndex
                var guard = 0
                while (cursor >= 0 && guard++ < 128) {
                    val found = jointNodeToBoneIdx[cursor]
                    if (found != null && found != j) {
                        pJointIdx = found
                        break
                    }
                    cursor = decodedNodes.getOrNull(cursor)?.parentIndex ?: -1
                }
                val boneHasIbm = hasInverseBindMatrices && ((j * 16 + 15) < ibmFloats.size)
                decodedBones.add(
                    DecodedBone(
                        name = node.name.ifBlank { "Bone_$j" },
                        nodeIndex = nIdx,
                        parentIndex = pJointIdx,
                        position = node.position,
                        rotationDeg = node.rotationDeg,
                        scale = node.scale,
                        hasInverseBindMatrix = boneHasIbm,
                    )
                )
            }
            if (decodedBones.size > maxNativeBones) {
                warnings.add("Model contains ${decodedBones.size} bones; GPU skinning supports up to $maxNativeBones active bones per mesh.")
            }
        }

        // ==================== 4. Meshes & Multi-Primitive Node Mapping ====================
        val meshesArr = root.optJSONArray("meshes") ?: JSONArray()
        val meshToNodes = mutableMapOf<Int, MutableList<DecodedNode>>()
        decodedNodes.forEach { n ->
            if (n.meshIndex >= 0) {
                meshToNodes.getOrPut(n.meshIndex) { mutableListOf() }.add(n)
            }
        }

        val decodedPrimitives = mutableListOf<DecodedPrimitive>()
        var totalVerts = 0
        var totalTris = 0

        for (m in 0 until meshesArr.length()) {
            val mObj = meshesArr.getJSONObject(m)
            val meshName = mObj.optString("name", "${modelName}_Mesh_$m")
            val primsArr = mObj.optJSONArray("primitives") ?: continue
            val referencingNodes = meshToNodes[m] ?: listOf(
                DecodedNode(-1, meshName, -1, m, -1, Vec3Data(), Vec3Data(), Vec3Data(1f, 1f, 1f), classifyVehiclePart(meshName))
            )

            for (node in referencingNodes) {
                for (p in 0 until primsArr.length()) {
                    val pObj = primsArr.getJSONObject(p)
                    val mode = pObj.optInt("mode", 4) // 4 = TRIANGLES
                    if (mode != 4) {
                        warnings.add("Skipped non-triangle primitive '$meshName[$p]' (mode=$mode).")
                        continue
                    }
                    val attrs = pObj.optJSONObject("attributes") ?: continue
                    val posAcc = attrs.optInt("POSITION", -1)
                    if (posAcc < 0) continue

                    val normAcc = attrs.optInt("NORMAL", -1)
                    val uvAcc = attrs.optInt("TEXCOORD_0", -1)
                    val jointsAcc = attrs.optInt("JOINTS_0", -1)
                    val weightsAcc = attrs.optInt("WEIGHTS_0", -1)
                    val idxAcc = pObj.optInt("indices", -1)
                    val matIdx = pObj.optInt("material", 0).coerceAtLeast(0)

                    val posRaw = readAccessorFloats(posAcc)
                    val normRaw = if (normAcc >= 0) readAccessorFloats(normAcc) else FloatArray(0)
                    val uvRaw = if (uvAcc >= 0) readAccessorFloats(uvAcc) else FloatArray(0)
                    val jointsRaw = if (jointsAcc >= 0) readAccessorInts(jointsAcc) else IntArray(0)
                    val weightsRaw = if (weightsAcc >= 0) readAccessorFloats(weightsAcc) else FloatArray(0)
                    val idxRaw = if (idxAcc >= 0) readAccessorInts(idxAcc) else IntArray(0)

                    val vertCount = posRaw.size / 3
                    if (vertCount == 0) continue
                    if (vertCount > 65535) {
                        warnings.add("Primitive '$meshName' has $vertCount vertices (>65535 uint16 limit); mesh will be clamped at GPU upload.")
                    }

                    val posList = ArrayList<Vec3Data>(vertCount)
                    val normList = ArrayList<Vec3Data>(vertCount)
                    val uvList = ArrayList<Pair<Float, Float>>(vertCount)
                    val jointList = ArrayList<IntArray>(vertCount)
                    val weightList = ArrayList<FloatArray>(vertCount)
                    val hasSkinData = jointsRaw.size >= vertCount * 4 && weightsRaw.size >= vertCount * 4

                    for (v in 0 until vertCount) {
                        posList.add(Vec3Data(posRaw[v * 3], posRaw[v * 3 + 1], posRaw[v * 3 + 2]))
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
                        if (hasSkinData) {
                            val j0 = jointsRaw[v * 4].coerceIn(0, maxNativeBones - 1)
                            val j1 = jointsRaw[v * 4 + 1].coerceIn(0, maxNativeBones - 1)
                            val j2 = jointsRaw[v * 4 + 2].coerceIn(0, maxNativeBones - 1)
                            val j3 = jointsRaw[v * 4 + 3].coerceIn(0, maxNativeBones - 1)
                            val w0 = weightsRaw[v * 4].coerceAtLeast(0f)
                            val w1 = weightsRaw[v * 4 + 1].coerceAtLeast(0f)
                            val w2 = weightsRaw[v * 4 + 2].coerceAtLeast(0f)
                            val w3 = weightsRaw[v * 4 + 3].coerceAtLeast(0f)
                            val sum = w0 + w1 + w2 + w3
                            if (sum > 0.0001f) {
                                weightList.add(floatArrayOf(w0 / sum, w1 / sum, w2 / sum, w3 / sum))
                            } else {
                                weightList.add(floatArrayOf(1f, 0f, 0f, 0f))
                            }
                            jointList.add(intArrayOf(j0, j1, j2, j3))
                        } else {
                            jointList.add(intArrayOf(0, 0, 0, 0))
                            weightList.add(floatArrayOf(1f, 0f, 0f, 0f))
                        }
                    }

                    val resolvedIndices = if (idxRaw.isNotEmpty()) {
                        val valid = ArrayList<Int>(idxRaw.size)
                        for (idx in idxRaw) {
                            if (idx in 0 until vertCount) valid.add(idx)
                        }
                        valid
                    } else {
                        (0 until vertCount).toList()
                    }
                    if (resolvedIndices.size < 3) continue

                    val primLabel = if (primsArr.length() > 1) "${node.name}_P$p" else node.name
                    val role = if (node.vehiclePartRole != VehiclePartRole.OTHER) node.vehiclePartRole else classifyVehiclePart(meshName)

                    // Parse glTF morph target names if present (honest detection, never fabricate)
                    val targetsArr = pObj.optJSONArray("targets")
                    val meshTargetNamesArr = mObj.optJSONObject("extras")?.optJSONArray("targetNames")
                    val primMorphNames = if (targetsArr != null && targetsArr.length() > 0) {
                        List(targetsArr.length()) { tIdx ->
                            meshTargetNamesArr?.optString(tIdx, "")?.takeIf { it.isNotBlank() } ?: "Morph_$tIdx"
                        }
                    } else emptyList()

                    totalVerts += vertCount
                    totalTris += resolvedIndices.size / 3

                    decodedPrimitives.add(
                        DecodedPrimitive(
                            name = primLabel,
                            nodeName = node.name,
                            nodeIndex = node.index,
                            parentNodeIndex = node.parentIndex,
                            positions = posList,
                            normals = normList,
                            uvs = uvList,
                            joints = jointList,
                            weights = weightList,
                            indices = resolvedIndices,
                            materialIndex = matIdx,
                            isSkinned = hasSkinData || node.skinIndex >= 0,
                            localPosition = node.position,
                            localRotationDeg = node.rotationDeg,
                            localScale = node.scale,
                            vehiclePartRole = role,
                            morphTargetNames = primMorphNames,
                        )
                    )
                }
            }
        }

        // ==================== 5. REAL Animation Clip Decoding ====================
        val animationsArr = root.optJSONArray("animations") ?: JSONArray()
        val decodedAnimations = mutableListOf<DecodedAnimation>()

        for (a in 0 until animationsArr.length()) {
            val aObj = animationsArr.getJSONObject(a)
            val animName = sanitizePipe(aObj.optString("name", "${modelName}_Anim_$a"))
            val samplers = aObj.optJSONArray("samplers") ?: continue
            val channels = aObj.optJSONArray("channels") ?: continue
            if (samplers.length() == 0 || channels.length() == 0) continue

            var maxDur = 0.0f
            val channelBuckets = linkedMapOf<Int, MutableMap<Float, MutableKeyframeBuilder>>()

            for (c in 0 until channels.length()) {
                val chObj = channels.getJSONObject(c)
                val sIdx = chObj.optInt("sampler", -1)
                val target = chObj.optJSONObject("target") ?: continue
                val targetNode = target.optInt("node", -1)
                val path = target.optString("path", "")
                if (sIdx !in 0 until samplers.length() || targetNode < 0) continue
                if (path != "translation" && path != "rotation" && path != "scale") continue

                val sampler = samplers.getJSONObject(sIdx)
                val times = readAccessorFloats(sampler.optInt("input", -1))
                val values = readAccessorFloats(sampler.optInt("output", -1))
                val interpStr = sampler.optString("interpolation", "LINEAR")
                val interpMode = when {
                    interpStr.equals("STEP", true) -> 1
                    interpStr.equals("CUBICSPLINE", true) -> 2
                    else -> 0
                }
                if (times.isEmpty() || values.isEmpty()) continue
                val valueStride = if (path == "rotation") 4 else 3
                val isCubic = interpMode == 2
                val nodeMap = channelBuckets.getOrPut(targetNode) { sortedMapOf() }

                for (k in times.indices) {
                    val t = times[k].coerceAtLeast(0f)
                    if (t > maxDur) maxDur = t
                    val vOff = if (isCubic) (k * 3 + 1) * valueStride else k * valueStride
                    if (vOff + valueStride > values.size) break
                    val builder = nodeMap.getOrPut(t) { MutableKeyframeBuilder(t, interpMode) }
                    when (path) {
                        "translation" -> builder.pos = Vec3Data(values[vOff], values[vOff + 1], values[vOff + 2])
                        "rotation" -> builder.rotDeg = quatToEulerDeg(values[vOff], values[vOff + 1], values[vOff + 2], values[vOff + 3])
                        "scale" -> builder.scale = Vec3Data(values[vOff], values[vOff + 1], values[vOff + 2])
                    }
                }
            }

            if (maxDur < 0.05f) maxDur = 0.5f
            val boneChannels = channelBuckets.mapNotNull { (nodeIdx, kfMap) ->
                val boneName = decodedNodes.getOrNull(nodeIdx)?.name ?: "Node_$nodeIdx"
                val kfs = kfMap.values.map { it.build() }
                if (kfs.isEmpty()) null else DecodedBoneChannel(boneName, nodeIdx, kfs)
            }

            // Legacy object clip pipe string (real root/first-channel TRS keys!)
            val sbObj = StringBuilder()
            sbObj.append(animName).append("|").append(String.format(Locale.US, "%.3f", maxDur)).append("|1|")
            val primaryKfs = boneChannels.firstOrNull()?.keyframes.orEmpty()
            for (kf in primaryKfs) {
                val p = kf.position ?: Vec3Data()
                val r = kf.rotationDeg ?: Vec3Data()
                val s = kf.scale ?: Vec3Data(1f, 1f, 1f)
                sbObj.append(
                    String.format(
                        Locale.US,
                        "%.3f,%.4f,%.4f,%.4f,%.2f,%.2f,%.2f,%.3f,%.3f,%.3f,%d;",
                        kf.timeSec, p.x, p.y, p.z, r.x, r.y, r.z, s.x, s.y, s.z, kf.interpMode,
                    )
                )
            }

            // Native per-bone tracks payload: boneName:t,px,py,pz,rx,ry,rz,sx,sy,sz,interp;...|boneName2:...
            val sbBones = StringBuilder()
            boneChannels.forEachIndexed { chIdx, ch ->
                if (chIdx > 0) sbBones.append('#')
                sbBones.append(sanitizePipe(ch.boneName)).append(':')
                ch.keyframes.forEach { kf ->
                    val p = kf.position ?: Vec3Data()
                    val r = kf.rotationDeg ?: Vec3Data()
                    val s = kf.scale ?: Vec3Data(1f, 1f, 1f)
                    val hasMask = (if (kf.position != null) 1 else 0) or
                        (if (kf.rotationDeg != null) 2 else 0) or
                        (if (kf.scale != null) 4 else 0)
                    sbBones.append(
                        String.format(
                            Locale.US,
                            "%.3f,%.4f,%.4f,%.4f,%.2f,%.2f,%.2f,%.3f,%.3f,%.3f,%d,%d;",
                            kf.timeSec, p.x, p.y, p.z, r.x, r.y, r.z, s.x, s.y, s.z, kf.interpMode, hasMask,
                        )
                    )
                }
            }

            // Detect real root motion (horizontal X/Z translation delta > 0.05m on root/hips/pelvis)
            val hasRootMotion = boneChannels.any { ch ->
                val bn = ch.boneName.lowercase(Locale.US)
                val isRootBone = bn == "root" || bn.contains("hips") || bn.contains("pelvis")
                if (!isRootBone) return@any false
                val posKeys = ch.keyframes.mapNotNull { it.position }
                if (posKeys.size < 2) return@any false
                val dx = posKeys.maxOf { it.x } - posKeys.minOf { it.x }
                val dz = posKeys.maxOf { it.z } - posKeys.minOf { it.z }
                dx > 0.05f || dz > 0.05f
            }

            decodedAnimations.add(
                DecodedAnimation(
                    name = animName,
                    durationSec = maxDur,
                    keyframePayload = sbObj.toString(),
                    boneChannels = boneChannels,
                    nativeBoneTracksPayload = sbBones.toString(),
                    hasRootMotion = hasRootMotion,
                )
            )
        }

        // ==================== 6. Honest Classification & Skeleton Compatibility ====================
        val meshParts = decodedPrimitives.map { it.name }.distinct()
        val hasRealSkin = decodedBones.isNotEmpty() || decodedPrimitives.any { it.isSkinned }
        val vehiclePartRoles = decodedPrimitives.map { it.vehiclePartRole }.filter { it != VehiclePartRole.OTHER }
        val hasWheelPart = vehiclePartRoles.any {
            it == VehiclePartRole.WHEEL_FL || it == VehiclePartRole.WHEEL_FR ||
                it == VehiclePartRole.WHEEL_RL || it == VehiclePartRole.WHEEL_RR ||
                it == VehiclePartRole.WHEEL_OTHER
        }
        val nameHintsVehicle = modelName.contains("car", true) || modelName.contains("bus", true) ||
            modelName.contains("micro", true) || modelName.contains("van", true) ||
            modelName.contains("truck", true) || modelName.contains("vehicle", true) ||
            modelName.contains("coupe", true) || modelName.contains("sedan", true) ||
            modelName.contains("suv", true)
        val isVehicle = !hasRealSkin && (
            (vehiclePartRoles.size >= 2 && (hasWheelPart || nameHintsVehicle)) ||
                (nameHintsVehicle && decodedPrimitives.size >= 2)
            )
        val assetKind = when {
            hasRealSkin -> ImportedAssetKind.CHARACTER
            isVehicle -> ImportedAssetKind.VEHICLE
            else -> ImportedAssetKind.STATIC_MESH
        }

        val skeletonCompat = if (decodedBones.isNotEmpty()) {
            val importedSkel = SkeletonAssetDef(
                id = "Skel_$modelName",
                name = "Skel_$modelName",
                sourceFormat = "GLTF/GLB",
                hasInverseBindMatrices = hasInverseBindMatrices,
                bones = decodedBones.mapIndexed { idx, b ->
                    SkeletonBoneDef(idx, b.name, b.parentIndex, b.position, b.rotationDeg, b.scale, b.hasInverseBindMatrix)
                },
            )
            val report = SkeletonRetargetValidator.analyze(importedSkel, SkeletonAssetDef.defaultHumanoid12())
            "Humanoid12 compat: ${report.compatibilityPercent}% (${report.mappings.size}/${maxOf(importedSkel.bones.size, 12)} mapped)"
        } else ""

        if (!hasRealSkin && (modelName.contains("char", true) || modelName.contains("hero", true) || modelName.contains("human", true))) {
            warnings.add("Model contains no glTF skin/joints; imported as StaticMesh without fabricating bones.")
        }
        if (decodedAnimations.isEmpty() && hasRealSkin) {
            warnings.add("Model contains no embedded animation clips; assign or retarget clips in Character Studio.")
        }
        if (isVehicle && !hasWheelPart) {
            warnings.add("Vehicle detected, but no child wheel nodes matched naming rules (Wheel_FL/FR/RL/RR); bind wheels manually in Vehicle Editor.")
        }

        val allMorphNames = decodedPrimitives.flatMap { it.morphTargetNames }.distinct()
        val charBodyType = classifyCharacterBodyType(modelName)
        val charPartCat = classifyCharacterPartCategory(modelName, hasRealSkin)
        val hasRootMotionClips = decodedAnimations.any { it.hasRootMotion }
        if (allMorphNames.isEmpty() && hasRealSkin) {
            warnings.add("No facial/body morph targets embedded in this glTF/GLB.")
        }

        return ParsedGltfModel(
            name = modelName,
            primitives = decodedPrimitives,
            materials = decodedMaterials,
            bones = decodedBones,
            animations = decodedAnimations,
            isCharacter = hasRealSkin,
            totalVertices = totalVerts,
            totalTriangles = totalTris,
            hasInverseBindMatrices = hasInverseBindMatrices,
            meshParts = meshParts,
            warnings = warnings,
            assetKind = assetKind,
            nodes = decodedNodes,
            isVehicle = isVehicle,
            vehiclePartCount = vehiclePartRoles.size,
            skeletonValidationSummary = skeletonCompat,
            morphTargetNames = allMorphNames,
            characterBodyType = charBodyType,
            characterPartCategory = charPartCat,
            hasRootMotionClips = hasRootMotionClips,
        )
    }

    /**
     * Converts the parsed model into ASTA ENGINE native formats, saving organized assets into:
     * Content/Characters/, Content/Vehicles/, Content/SkeletalMeshes/, Content/StaticMeshes/,
     * Content/Skeletons/, Content/Animations/, Content/Materials/, Content/Textures/.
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
        val texDir = repository.resolveFile("Content/Textures").apply { mkdirs() }
        val matList = mutableListOf<MaterialUi>()
        val matTexturesList = mutableListOf<ImportedMaterialTextures>()
        var firstAlbedoFile: File? = null

        fun writeTex(bytes: ByteArray?, ext: String, suffix: String, matName: String): File? {
            if (bytes == null || bytes.isEmpty()) return null
            val tFile = File(texDir, "${model.name}_${matName}_${suffix}.$ext")
            return runCatching {
                tFile.writeBytes(bytes)
                savedFiles.add("Content/Textures/${tFile.name}")
                tFile
            }.getOrNull()
        }

        // 1. Export PBR materials & all embedded/sibling texture maps
        model.materials.forEachIndexed { idx, m ->
            val albedoFile = writeTex(m.imageBytes, m.imageExtension, "Albedo", m.name)
            if (firstAlbedoFile == null && albedoFile != null) firstAlbedoFile = albedoFile
            val normalFile = writeTex(m.normalImage?.bytes, m.normalImage?.extension ?: "png", "Normal", m.name)
            val mrFile = writeTex(m.metallicRoughnessImage?.bytes, m.metallicRoughnessImage?.extension ?: "png", "ORM", m.name)
            val occFile = writeTex(m.occlusionImage?.bytes, m.occlusionImage?.extension ?: "png", "AO", m.name)
            val emFile = writeTex(m.emissiveImage?.bytes, m.emissiveImage?.extension ?: "png", "Emissive", m.name)

            val matUi = MaterialUi(
                id = idx + 10,
                name = "M_${model.name}_${m.name}",
                baseColor = m.baseColor,
                metallic = m.metallic,
                roughness = m.roughness,
                normalStrength = m.normalStrength,
                emissive = m.emissive,
                alpha = m.alpha,
            )
            repository.writeMaterialDescriptor(matUi.name, matUi)
            savedFiles.add("Content/Materials/${matUi.name}.amat")
            matList.add(matUi)
            matTexturesList.add(
                ImportedMaterialTextures(
                    materialIndex = idx,
                    materialName = matUi.name,
                    albedoFile = albedoFile,
                    normalFile = normalFile,
                    metallicRoughnessFile = mrFile,
                    occlusionFile = occFile,
                    emissiveFile = emFile,
                    doubleSided = m.doubleSided,
                    alphaCutoff = m.alphaCutoff,
                )
            )
        }

        // 2. Build per-primitive OBJ payloads (preserves multi-material slots & modular vehicle parts)
        val primitiveBundles = model.primitives.mapIndexed { idx, prim ->
            val obj = buildObjForPrimitive(prim, includeBoneWeights = prim.isSkinned)
            ImportedPrimitiveBundle(
                name = prim.name,
                nodeName = prim.nodeName,
                nodeIndex = prim.nodeIndex,
                parentNodeIndex = prim.parentNodeIndex,
                objPayload = obj,
                materialSlotIndex = prim.materialIndex,
                isSkinned = prim.isSkinned,
                vertexCount = prim.positions.size,
                triangleCount = prim.indices.size / 3,
                localPosition = prim.localPosition,
                localRotationDeg = prim.localRotationDeg,
                localScale = prim.localScale,
                vehiclePartRole = prim.vehiclePartRole,
            )
        }

        // 3. Build combined OBJ fallback payload (backward compatible)
        val sbCombined = StringBuilder()
        sbCombined.append("# ASTA ENGINE 0.11 Model Export: ").append(model.name).append("\n")
        var vertOffset = 1
        var hasSkins = false
        model.primitives.forEach { prim ->
            sbCombined.append("o ").append(prim.name).append("\n")
            val pCount = minOf(prim.positions.size, 65000)
            for (i in 0 until pCount) {
                val p = prim.positions[i]
                sbCombined.append(String.format(Locale.US, "v %.4f %.4f %.4f\n", p.x, p.y, p.z))
                if (prim.isSkinned && i < prim.joints.size && i < prim.weights.size) {
                    val j = prim.joints[i]
                    val w = prim.weights[i]
                    sbCombined.append(
                        String.format(
                            Locale.US, "bw %d %d %d %d %.4f %.4f %.4f %.4f\n",
                            j[0], j[1], j[2], j[3], w[0], w[1], w[2], w[3]
                        )
                    )
                    hasSkins = true
                }
                if (i < prim.uvs.size) {
                    val uv = prim.uvs[i]
                    sbCombined.append(String.format(Locale.US, "vt %.4f %.4f\n", uv.first, uv.second))
                }
                if (i < prim.normals.size) {
                    val n = prim.normals[i]
                    sbCombined.append(String.format(Locale.US, "vn %.4f %.4f %.4f\n", n.x, n.y, n.z))
                }
            }
            val triCount = prim.indices.size / 3
            for (t in 0 until triCount) {
                val i0 = prim.indices[t * 3]
                val i1 = prim.indices[t * 3 + 1]
                val i2 = prim.indices[t * 3 + 2]
                if (i0 < pCount && i1 < pCount && i2 < pCount) {
                    val a = i0 + vertOffset
                    val b = i1 + vertOffset
                    val c = i2 + vertOffset
                    sbCombined.append("f $a/$a/$a $b/$b/$b $c/$c/$c\n")
                }
            }
            vertOffset += pCount
        }
        val fullPayload = sbCombined.toString()
        val isCharacter = hasSkins || model.isCharacter

        // 4. Write organized category files
        when (model.assetKind) {
            ImportedAssetKind.CHARACTER -> {
                val charDir = repository.resolveFile("Content/Characters").apply { mkdirs() }
                val charFile = File(charDir, "${model.name}.achar")
                runCatching {
                    charFile.writeText("character:${model.name}:bones=${model.bones.size}:verts=${model.totalVertices}:parts=${model.meshParts.size}:morphs=${model.morphTargetNames.size}:body=${model.characterBodyType.name}\n$fullPayload")
                    savedFiles.add("Content/Characters/${charFile.name}")
                }
                // Route into organized Character Studio subcategory folder
                val subFolder = when {
                    model.characterPartCategory != CharacterPartCategory.FULL_CHARACTER -> model.characterPartCategory.folderName
                    model.characterBodyType == CharacterBodyType.MALE -> "Characters/Male"
                    model.characterBodyType == CharacterBodyType.FEMALE -> "Characters/Female"
                    else -> null
                }
                if (subFolder != null) {
                    val subDir = repository.resolveFile("Content/$subFolder").apply { mkdirs() }
                    runCatching {
                        val subFile = File(subDir, "${model.name}.achar.json")
                        val charDef = CharacterAssetDef(
                            id = model.name,
                            name = model.name,
                            meshRef = "Content/Characters/${model.name}.achar",
                            skeletonRef = if (model.bones.isNotEmpty()) "Skel_${model.name}" else "",
                            availableMeshParts = model.meshParts,
                            boneCount = model.bones.size,
                            sourceFormat = "GLTF/GLB",
                            bodyType = model.characterBodyType,
                            partCategory = model.characterPartCategory,
                            morphTargetNames = model.morphTargetNames,
                            rootMotionEnabled = model.hasRootMotionClips,
                            thumbnailPath = firstAlbedoFile?.let { "Content/Characters/${model.name}_thumb.${it.extension}" }.orEmpty(),
                            isImportedAsset = true,
                        )
                        subFile.writeText(CharacterStudioSerializers.characterAssetToJson(charDef))
                        savedFiles.add("Content/$subFolder/${subFile.name}")
                    }
                }
                val skelMeshDir = repository.resolveFile("Content/SkeletalMeshes").apply { mkdirs() }
                val skelMeshFile = File(skelMeshDir, "${model.name}.obj")
                runCatching {
                    skelMeshFile.writeText(fullPayload)
                    savedFiles.add("Content/SkeletalMeshes/${skelMeshFile.name}")
                }
            }
            ImportedAssetKind.VEHICLE -> {
                val vehDir = repository.resolveFile("Content/Vehicles").apply { mkdirs() }
                val vehMeta = JSONObject()
                    .put("name", model.name)
                    .put("kind", "GLTF_VEHICLE")
                    .put("parts", JSONArray(model.primitives.map {
                        JSONObject()
                            .put("name", it.name)
                            .put("role", it.vehiclePartRole.name)
                            .put("materialSlot", it.materialIndex)
                            .put("vertices", it.positions.size)
                    }))
                val vehFile = File(vehDir, "${model.name}.aveh")
                runCatching {
                    vehFile.writeText(vehMeta.toString(2))
                    savedFiles.add("Content/Vehicles/${vehFile.name}")
                }
                val staticDir = repository.resolveFile("Content/StaticMeshes").apply { mkdirs() }
                val objFile = File(staticDir, "${model.name}.obj")
                runCatching {
                    objFile.writeText(fullPayload)
                    savedFiles.add("Content/StaticMeshes/${objFile.name}")
                }
            }
            ImportedAssetKind.STATIC_MESH -> {
                val staticDir = repository.resolveFile("Content/StaticMeshes").apply { mkdirs() }
                val staticFile = File(staticDir, "${model.name}.obj")
                runCatching {
                    staticFile.writeText(fullPayload)
                    savedFiles.add("Content/StaticMeshes/${staticFile.name}")
                }
                val legacyModelDir = repository.resolveFile("Content/Models").apply { mkdirs() }
                runCatching {
                    File(legacyModelDir, "${model.name}.obj").writeText(fullPayload)
                    savedFiles.add("Content/Models/${model.name}.obj")
                }
            }
        }

        // 5. Save real Skeleton asset (.askel) if present (never fabricate bones)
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
            val skelDir = repository.resolveFile("Content/Skeletons").apply { mkdirs() }
            val skelFile = File(skelDir, "${skelDef.name}.askel")
            runCatching {
                skelFile.writeText(CharacterStudioSerializers.skeletonToJson(skelDef))
                savedFiles.add("Content/Skeletons/${skelFile.name}")
            }
        }

        // 6. Save REAL decoded animation clips (.aanim)
        val animDir = repository.resolveFile("Content/Animations").apply { mkdirs() }
        model.animations.forEach { anim ->
            val safeAnim = sanitizeFileBase(anim.name)
            val animFile = File(animDir, "${safeAnim}.aanim")
            runCatching {
                val payload = if (anim.nativeBoneTracksPayload.isNotBlank()) {
                    "skelclip:${anim.name}:${anim.durationSec}:bones=${anim.boneChannels.size}\n${anim.nativeBoneTracksPayload}"
                } else {
                    "clip:${anim.name}:${anim.durationSec}\n${anim.keyframePayload}"
                }
                animFile.writeText(payload)
                savedFiles.add("Content/Animations/${animFile.name}")
            }
        }

        // Save real embedded albedo thumbnail next to character asset for Content Browser display
        var thumbnailFile: File? = null
        if (isCharacter && firstAlbedoFile != null && firstAlbedoFile.exists()) {
            val charDir = repository.resolveFile("Content/Characters").apply { mkdirs() }
            val thumbTarget = File(charDir, "${model.name}_thumb.${firstAlbedoFile.extension}")
            runCatching {
                firstAlbedoFile.copyTo(thumbTarget, overwrite = true)
                thumbnailFile = thumbTarget
                savedFiles.add("Content/Characters/${thumbTarget.name}")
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
            textureFile = firstAlbedoFile,
            savedFiles = savedFiles,
            skeletonAsset = skeletonAsset,
            meshParts = model.meshParts,
            hasInverseBindMatrices = model.hasInverseBindMatrices,
            warnings = model.warnings,
            assetKind = model.assetKind,
            isVehicle = model.isVehicle,
            primitiveBundles = primitiveBundles,
            materialTextures = matTexturesList,
            animations = model.animations,
            skeletonValidationSummary = model.skeletonValidationSummary,
            morphTargetNames = model.morphTargetNames,
            characterBodyType = model.characterBodyType,
            characterPartCategory = model.characterPartCategory,
            thumbnailFile = thumbnailFile,
            hasRootMotionClips = model.hasRootMotionClips,
        )
    }

    private fun classifyCharacterBodyType(name: String): CharacterBodyType {
        val n = name.lowercase(Locale.US)
        return when {
            n.contains("female") || n.contains("woman") || n.contains("girl") || n.contains("lady") -> CharacterBodyType.FEMALE
            n.contains("male") || n.contains("man") || n.contains("boy") || n.contains("guy") -> CharacterBodyType.MALE
            else -> CharacterBodyType.UNSPECIFIED
        }
    }

    private fun classifyCharacterPartCategory(name: String, isSkinned: Boolean): CharacterPartCategory {
        val n = name.lowercase(Locale.US)
        return when {
            n.contains("hair") || n.contains("beard") || n.contains("brow") -> CharacterPartCategory.HAIR
            n.contains("head") || n.contains("face") || n.contains("skull") -> CharacterPartCategory.HEAD
            n.contains("shirt") || n.contains("jacket") || n.contains("pants") ||
                n.contains("dress") || n.contains("cloth") || n.contains("outfit") ||
                n.contains("shoe") || n.contains("boot") || n.contains("suit") -> CharacterPartCategory.CLOTHING
            n.contains("body") || n.contains("torso") -> CharacterPartCategory.BODY
            isSkinned -> CharacterPartCategory.FULL_CHARACTER
            else -> CharacterPartCategory.OTHER
        }
    }

    private fun buildObjForPrimitive(prim: DecodedPrimitive, includeBoneWeights: Boolean): String {
        val sb = StringBuilder()
        sb.append("o ").append(prim.name).append("\n")
        val pCount = minOf(prim.positions.size, 65000)
        for (i in 0 until pCount) {
            val p = prim.positions[i]
            sb.append(String.format(Locale.US, "v %.4f %.4f %.4f\n", p.x, p.y, p.z))
            if (includeBoneWeights && i < prim.joints.size && i < prim.weights.size) {
                val j = prim.joints[i]
                val w = prim.weights[i]
                sb.append(
                    String.format(
                        Locale.US, "bw %d %d %d %d %.4f %.4f %.4f %.4f\n",
                        j[0], j[1], j[2], j[3], w[0], w[1], w[2], w[3]
                    )
                )
            }
            if (i < prim.uvs.size) {
                val uv = prim.uvs[i]
                sb.append(String.format(Locale.US, "vt %.4f %.4f\n", uv.first, uv.second))
            }
            if (i < prim.normals.size) {
                val n = prim.normals[i]
                sb.append(String.format(Locale.US, "vn %.4f %.4f %.4f\n", n.x, n.y, n.z))
            }
        }
        val triCount = prim.indices.size / 3
        for (t in 0 until triCount) {
            val i0 = prim.indices[t * 3]
            val i1 = prim.indices[t * 3 + 1]
            val i2 = prim.indices[t * 3 + 2]
            if (i0 < pCount && i1 < pCount && i2 < pCount) {
                val a = i0 + 1
                val b = i1 + 1
                val c = i2 + 1
                sb.append("f $a/$a/$a $b/$b/$b $c/$c/$c\n")
            }
        }
        return sb.toString()
    }

    private class MutableKeyframeBuilder(val timeSec: Float, val interpMode: Int) {
        var pos: Vec3Data? = null
        var rotDeg: Vec3Data? = null
        var scale: Vec3Data? = null
        fun build() = DecodedBoneKeyframe(timeSec, pos, rotDeg, scale, interpMode)
    }

    companion object {
        fun classifyVehiclePart(rawName: String): VehiclePartRole {
            val n = rawName.lowercase(Locale.US)
            val isWheel = n.contains("wheel") || n.contains("tire") || n.contains("tyre") || n.contains("rim")
            if (isWheel) {
                val front = n.contains("front") || n.contains("_f") || n.contains("fl") || n.contains("fr")
                val rear = n.contains("rear") || n.contains("back") || n.contains("_r") || n.contains("rl") || n.contains("rr")
                val left = n.contains("left") || n.contains("_l") || n.contains("fl") || n.contains("rl")
                val right = n.contains("right") || n.contains("_r") || n.contains("fr") || n.contains("rr")
                return when {
                    front && left -> VehiclePartRole.WHEEL_FL
                    front && right -> VehiclePartRole.WHEEL_FR
                    rear && left -> VehiclePartRole.WHEEL_RL
                    rear && right -> VehiclePartRole.WHEEL_RR
                    else -> VehiclePartRole.WHEEL_OTHER
                }
            }
            if (n.contains("steer")) return VehiclePartRole.STEERING_WHEEL
            if (n.contains("door")) return VehiclePartRole.DOOR
            if (n.contains("glass") || n.contains("window") || n.contains("windshield")) return VehiclePartRole.GLASS
            if (n.contains("interior") || n.contains("seat") || n.contains("dash") || n.contains("cockpit") || n.contains("cabin")) {
                return VehiclePartRole.INTERIOR
            }
            if (n.contains("headlight") || n.contains("taillight") || n.contains("lamp")) return VehiclePartRole.HEADLIGHT
            if (n.contains("chassis") || n.contains("body") || n.contains("frame") || n.contains("hull") || n.contains("car") || n.contains("bus") || n.contains("van")) {
                return VehiclePartRole.CHASSIS
            }
            return VehiclePartRole.OTHER
        }

        private fun quatToEulerDeg(qx: Float, qy: Float, qz: Float, qw: Float): Vec3Data {
            val sinr = 2f * (qw * qx + qy * qz)
            val cosr = 1f - 2f * (qx * qx + qy * qy)
            val roll = atan2(sinr, cosr)
            val sinp = (2f * (qw * qy - qz * qx)).coerceIn(-1f, 1f)
            val pitch = asin(sinp)
            val siny = 2f * (qw * qz + qx * qy)
            val cosy = 1f - 2f * (qy * qy + qz * qz)
            val yaw = atan2(siny, cosy)
            val radToDeg = 57.29578f
            return Vec3Data(roll * radToDeg, pitch * radToDeg, yaw * radToDeg)
        }

        private fun extractNodeTrs(nObj: JSONObject): Triple<Vec3Data, Vec3Data, Vec3Data> {
            val matArr = nObj.optJSONArray("matrix")
            if (matArr != null && matArr.length() == 16) {
                val m = FloatArray(16) { matArr.optDouble(it, 0.0).toFloat() }
                val pos = Vec3Data(m[12], m[13], m[14])
                val sx = sqrt(m[0] * m[0] + m[1] * m[1] + m[2] * m[2]).takeIf { it > 1e-5f } ?: 1f
                val sy = sqrt(m[4] * m[4] + m[5] * m[5] + m[6] * m[6]).takeIf { it > 1e-5f } ?: 1f
                val sz = sqrt(m[8] * m[8] + m[9] * m[9] + m[10] * m[10]).takeIf { it > 1e-5f } ?: 1f
                val r00 = m[0] / sx; val r10 = m[1] / sx; val r20 = m[2] / sx
                val r21 = m[6] / sy; val r22 = m[10] / sz
                val rx = atan2(r21, r22) * 57.29578f
                val ry = atan2(-r20, sqrt(r00 * r00 + r10 * r10)) * 57.29578f
                val rz = atan2(r10, r00) * 57.29578f
                return Triple(pos, Vec3Data(rx, ry, rz), Vec3Data(sx, sy, sz))
            }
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
            val scl = if (sArr != null && sArr.length() >= 3) {
                Vec3Data(sArr.optDouble(0, 1.0).toFloat(), sArr.optDouble(1, 1.0).toFloat(), sArr.optDouble(2, 1.0).toFloat())
            } else Vec3Data(1f, 1f, 1f)
            return Triple(pos, rotDeg, scl)
        }

        private fun sanitizeFileBase(raw: String): String =
            raw.trim().replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "Asset" }

        private fun sanitizePipe(raw: String): String =
            raw.replace('|', '_').replace(';', '_').replace('#', '_').replace(':', '_').replace('\n', '_')
    }
}
