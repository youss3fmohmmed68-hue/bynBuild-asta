package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer

data class DecodedRgbaImage(
    val name: String,
    val width: Int,
    val height: Int,
    val rgbaBytes: ByteArray,
)

/**
 * Manages the on-device ASTA ENGINE project directory tree (`filesDir/asta_project/Assets/...`).
 * Supports real folder/file CRUD, `.asta` scene serialization, PNG/JPG texture decoding, and `.obj` import.
 */
class ContentBrowserRepository(private val context: Context) {

    private val projectRoot: File = File(context.filesDir, "asta_project")
    private val assetsRoot: File = File(projectRoot, "Assets")

    fun ensureDefaultDirectories() {
        AssetCategory.entries.forEach { cat ->
            val dir = if (cat == AssetCategory.ASSETS) assetsRoot else File(assetsRoot, cat.folderName)
            if (!dir.exists()) dir.mkdirs()
        }
        // Seed starter descriptor files if empty so the Content Browser feels immediately productive
        seedIfMissing("Materials/M_AstaSlate.amat", "material:M_AstaSlate")
        seedIfMissing("Materials/M_BrushedSteel.amat", "material:M_BrushedSteel")
        seedIfMissing("Materials/M_GoldAlloy.amat", "material:M_GoldAlloy")
        seedIfMissing("Meshes/PR_Cube.amesh", "primitive:Cube")
        seedIfMissing("Meshes/PR_Sphere.amesh", "primitive:Sphere")
        seedIfMissing("Meshes/PR_Cylinder.amesh", "primitive:Cylinder")
        seedIfMissing("Meshes/PR_Cone.amesh", "primitive:Cone")
        seedIfMissing("Meshes/PR_Plane.amesh", "primitive:Plane")
        seedIfMissing("Scenes/ShowcaseScene.asta", """{"sceneName":"ShowcaseScene","version":2}""")
    }

    private fun seedIfMissing(relativePath: String, content: String) {
        val f = File(assetsRoot, relativePath)
        if (!f.exists()) {
            f.parentFile?.mkdirs()
            runCatching { f.writeText(content) }
        }
    }

    fun listFolders(): List<String> {
        val result = mutableListOf("Assets")
        fun walk(dir: File, prefix: String) {
            dir.listFiles()
                ?.filter { it.isDirectory }
                ?.sortedBy { it.name.lowercase() }
                ?.forEach { sub ->
                    val path = "$prefix/${sub.name}"
                    result.add(path)
                    walk(sub, path)
                }
        }
        walk(assetsRoot, "Assets")
        return result
    }

    fun listEntries(relativeFolder: String): List<AssetEntry> {
        val targetDir = resolveFolder(relativeFolder)
        if (!targetDir.exists() || !targetDir.isDirectory) return emptyList()
        return targetDir.listFiles()
            ?.sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })
            ?.map { file ->
                AssetEntry(
                    path = file.relativeTo(projectRoot).path.replace('\\', '/'),
                    name = file.name,
                    isDirectory = file.isDirectory,
                    extension = if (file.isDirectory) "" else file.extension.lowercase(),
                    sizeBytes = if (file.isDirectory) 0L else file.length(),
                )
            }
            ?: emptyList()
    }

    fun createFolder(parentRelative: String, folderName: String): Boolean {
        val clean = sanitizeName(folderName)
        if (clean.isEmpty()) return false
        val target = File(resolveFolder(parentRelative), clean)
        return if (!target.exists()) target.mkdirs() else false
    }

    fun renameAsset(relativePath: String, newName: String): Boolean {
        val clean = sanitizeName(newName)
        if (clean.isEmpty() || clean == "." || clean == "..") return false
        val src = File(projectRoot, relativePath)
        if (!isWithinRoot(src) || !src.exists() || src.canonicalPath == assetsRoot.canonicalPath) return false
        val targetName = if (!src.isDirectory && !clean.contains('.') && src.extension.isNotEmpty()) "$clean.${src.extension}" else clean
        val dst = File(src.parentFile, targetName)
        if (!isWithinRoot(dst)) return false
        return src.renameTo(dst)
    }

    fun deleteAsset(relativePath: String): Boolean {
        val target = File(projectRoot, relativePath)
        if (!isWithinRoot(target) || !target.exists() || target.canonicalPath == assetsRoot.canonicalPath) return false
        return if (target.isDirectory) target.deleteRecursively() else target.delete()
    }

    fun saveSceneJson(sceneName: String, json: String): Boolean {
        val clean = sanitizeName(sceneName).removeSuffix(".asta")
        if (clean.isEmpty()) return false
        val scenesDir = File(assetsRoot, "Scenes")
        scenesDir.mkdirs()
        return runCatching {
            File(scenesDir, "$clean.asta").writeText(json)
            true
        }.getOrDefault(false)
    }

    fun loadSceneJson(sceneFileName: String): String? {
        val name = if (sceneFileName.endsWith(".asta")) sceneFileName else "$sceneFileName.asta"
        val f = File(File(assetsRoot, "Scenes"), name)
        return if (f.exists()) runCatching { f.readText() }.getOrNull() else null
    }

    fun listSavedScenes(): List<String> {
        val scenesDir = File(assetsRoot, "Scenes")
        return scenesDir.listFiles()
            ?.filter { it.isFile && it.extension.equals("asta", ignoreCase = true) }
            ?.map { it.nameWithoutExtension }
            ?.sorted()
            ?: emptyList()
    }

    fun savePerformanceReport(fileName: String, content: String): File? {
        val cleanBase = sanitizeName(fileName).ifEmpty { "asta_perf_report" }
        val finalName = if (cleanBase.endsWith(".md") || cleanBase.endsWith(".txt")) cleanBase else "$cleanBase.md"
        val reportsDir = File(assetsRoot, "Reports")
        return runCatching {
            if (!reportsDir.exists()) reportsDir.mkdirs()
            val out = File(reportsDir, finalName)
            if (!isWithinRoot(out)) return null
            out.writeText(content)
            out
        }.getOrNull()
    }

    fun writeMaterialDescriptor(materialName: String, material: MaterialUi) {
        val dir = File(assetsRoot, "Materials").apply { mkdirs() }
        val clean = sanitizeName(materialName)
        if (clean.isEmpty()) return
        runCatching {
            File(dir, "$clean.amat").writeText(
                JSONObject()
                    .put("name", material.name)
                    .put("r", material.baseColor.x)
                    .put("g", material.baseColor.y)
                    .put("b", material.baseColor.z)
                    .put("metallic", material.metallic)
                    .put("roughness", material.roughness)
                    .toString()
            )
        }
    }

    fun importFileToCurrentFolder(uri: Uri, displayName: String, targetFolder: String): File? {
        val folder = resolveFolder(targetFolder).apply { mkdirs() }
        val safeName = sanitizeName(displayName).ifEmpty { "imported_asset_${System.currentTimeMillis()}" }
        val dst = File(folder, safeName)
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                dst.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            dst
        }.getOrNull()
    }

    fun decodeImageToRgba(file: File, maxDim: Int = 512): DecodedRgbaImage? {
        return runCatching {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

            var sampleSize = 1
            while (boundsOpts.outWidth / sampleSize > maxDim || boundsOpts.outHeight / sampleSize > maxDim) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bitmap = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return null
            val argb = if (bitmap.config != Bitmap.Config.ARGB_8888) {
                bitmap.copy(Bitmap.Config.ARGB_8888, false).also { bitmap.recycle() }
            } else {
                bitmap
            }
            val byteCount = argb.byteCount
            val buffer = ByteBuffer.allocateDirect(byteCount)
            argb.copyPixelsToBuffer(buffer)
            buffer.rewind()
            val bytes = ByteArray(byteCount)
            buffer.get(bytes)
            val result = DecodedRgbaImage(file.nameWithoutExtension, argb.width, argb.height, bytes)
            argb.recycle()
            result
        }.getOrNull()
    }

    fun readFileText(relativePath: String): String? {
        val file = resolveFile(relativePath)
        return if (file.exists() && file.isFile) runCatching { file.readText() }.getOrNull() else null
    }

    fun resolveFile(relativePath: String): File {
        val candidate = File(projectRoot, relativePath)
        return if (isWithinRoot(candidate)) candidate else assetsRoot
    }

    private fun resolveFolder(relativeFolder: String): File {
        val clean = relativeFolder.trim('/').replace('\\', '/')
        if (clean.isEmpty() || clean == "Assets") return assetsRoot
        val candidate = File(projectRoot, clean)
        return if (isWithinRoot(candidate)) candidate else assetsRoot
    }

    private fun isWithinRoot(candidate: File): Boolean {
        return runCatching {
            val rootPath = projectRoot.canonicalPath
            val candPath = candidate.canonicalPath
            candPath == rootPath || candPath.startsWith(rootPath + File.separator)
        }.getOrDefault(false)
    }

    private fun sanitizeName(raw: String): String {
        return raw.trim().replace(Regex("[/\\\\:*?\"<>|]"), "_").replace("..", "_")
    }
}

object SceneSerializer {

    fun toJson(
        sceneName: String,
        entities: List<SceneEntityUi>,
        materials: List<MaterialUi>,
        ambientColor: Vec3Data,
        ambientIntensity: Float,
        shadowQuality: ShadowQuality,
    ): String {
        val root = JSONObject()
        root.put("sceneName", sceneName)
        root.put("version", 2)
        root.put("ambientColor", vecToJson(ambientColor))
        root.put("ambientIntensity", ambientIntensity.toDouble())
        root.put("shadowQuality", shadowQuality.resolution)

        val matArr = JSONArray()
        materials.forEach { m ->
            matArr.put(
                JSONObject()
                    .put("id", m.id)
                    .put("name", m.name)
                    .put("baseColor", vecToJson(m.baseColor))
                    .put("metallic", m.metallic.toDouble())
                    .put("roughness", m.roughness.toDouble())
                    .put("normalStrength", m.normalStrength.toDouble())
                    .put("emissive", vecToJson(m.emissive))
                    .put("useCheckerPattern", m.useCheckerPattern)
                    .put("uvTiling", m.uvTiling.toDouble())
            )
        }
        root.put("materials", matArr)

        val entArr = JSONArray()
        entities.forEach { e ->
            entArr.put(
                JSONObject()
                    .put("id", e.id)
                    .put("parentId", e.parentId)
                    .put("name", e.name)
                    .put("type", e.type.nativeValue)
                    .put("visible", e.visible)
                    .put("castShadows", e.castShadows)
                    .put("receiveShadows", e.receiveShadows)
                    .put("materialId", e.materialId)
                    .put("autoRotate", e.autoRotate)
                    .put("position", vecToJson(e.position))
                    .put("rotation", vecToJson(e.rotation))
                    .put("scale", vecToJson(e.scale))
                    .put("lightColor", vecToJson(e.lightColor))
                    .put("lightIntensity", e.lightIntensity.toDouble())
                    .put("lightRange", e.lightRange.toDouble())
                    .put("lightInnerCone", e.lightInnerCone.toDouble())
                    .put("lightOuterCone", e.lightOuterCone.toDouble())
                    .put("lightCastShadows", e.lightCastShadows)
            )
        }
        root.put("entities", entArr)
        return root.toString(2)
    }

    data class LoadedScene(
        val sceneName: String,
        val entities: List<SceneEntityUi>,
        val materials: List<MaterialUi>,
        val ambientColor: Vec3Data,
        val ambientIntensity: Float,
        val shadowQuality: ShadowQuality,
    )

    fun fromJson(rawJson: String): LoadedScene? {
        return runCatching {
            val root = JSONObject(rawJson)
            val sceneName = root.optString("sceneName", "LoadedScene")
            val ambientColor = jsonToVec(root.optJSONArray("ambientColor"), Vec3Data(0.58f, 0.68f, 0.84f))
            val ambientIntensity = root.optDouble("ambientIntensity", 0.28).toFloat()
            val sqRes = root.optInt("shadowQuality", 1024)
            val shadowQuality = ShadowQuality.entries.firstOrNull { it.resolution == sqRes } ?: ShadowQuality.MEDIUM

            val materials = mutableListOf<MaterialUi>()
            val matArr = root.optJSONArray("materials")
            if (matArr != null) {
                for (i in 0 until matArr.length()) {
                    val o = matArr.getJSONObject(i)
                    materials.add(
                        MaterialUi(
                            id = o.getInt("id"),
                            name = o.getString("name"),
                            baseColor = jsonToVec(o.optJSONArray("baseColor"), Vec3Data(0.75f, 0.8f, 0.88f)),
                            metallic = o.optDouble("metallic", 0.25).toFloat(),
                            roughness = o.optDouble("roughness", 0.42).toFloat(),
                            normalStrength = o.optDouble("normalStrength", 1.0).toFloat(),
                            emissive = jsonToVec(o.optJSONArray("emissive"), Vec3Data()),
                            useCheckerPattern = o.optBoolean("useCheckerPattern", false),
                            uvTiling = o.optDouble("uvTiling", 1.0).toFloat(),
                        )
                    )
                }
            }

            val entities = mutableListOf<SceneEntityUi>()
            val entArr = root.optJSONArray("entities")
            if (entArr != null) {
                for (i in 0 until entArr.length()) {
                    val o = entArr.getJSONObject(i)
                    entities.add(
                        SceneEntityUi(
                            id = o.getInt("id"),
                            parentId = o.optInt("parentId", 0),
                            name = o.getString("name"),
                            type = EntityType.fromNative(o.optInt("type", 1)),
                            visible = o.optBoolean("visible", true),
                            castShadows = o.optBoolean("castShadows", true),
                            receiveShadows = o.optBoolean("receiveShadows", true),
                            materialId = o.optInt("materialId", 1),
                            autoRotate = o.optBoolean("autoRotate", false),
                            position = jsonToVec(o.optJSONArray("position")),
                            rotation = jsonToVec(o.optJSONArray("rotation")),
                            scale = jsonToVec(o.optJSONArray("scale"), Vec3Data(1f, 1f, 1f)),
                            lightColor = jsonToVec(o.optJSONArray("lightColor"), Vec3Data(1f, 0.96f, 0.9f)),
                            lightIntensity = o.optDouble("lightIntensity", 2.4).toFloat(),
                            lightRange = o.optDouble("lightRange", 10.0).toFloat(),
                            lightInnerCone = o.optDouble("lightInnerCone", 18.0).toFloat(),
                            lightOuterCone = o.optDouble("lightOuterCone", 32.0).toFloat(),
                            lightCastShadows = o.optBoolean("lightCastShadows", true),
                        )
                    )
                }
            }

            LoadedScene(sceneName, entities, materials, ambientColor, ambientIntensity, shadowQuality)
        }.getOrNull()
    }

    private fun vecToJson(v: Vec3Data): JSONArray = JSONArray().put(v.x.toDouble()).put(v.y.toDouble()).put(v.z.toDouble())
    private fun jsonToVec(arr: JSONArray?, fallback: Vec3Data = Vec3Data()): Vec3Data {
        if (arr == null || arr.length() < 3) return fallback
        return Vec3Data(arr.optDouble(0).toFloat(), arr.optDouble(1).toFloat(), arr.optDouble(2).toFloat())
    }
}
