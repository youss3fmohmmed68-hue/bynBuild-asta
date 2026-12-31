package com.example.engine

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

enum class AssetTypeTag(val label: String) {
    MAP("Map"),
    BLUEPRINT("Blueprint"),
    MATERIAL("Material"),
    TEXTURE("Texture"),
    MESH("Mesh"),
    MODEL("Model"),
    CHARACTER("Character"),
    SKELETAL_MESH("Skeletal Mesh"),
    SKELETON("Skeleton"),
    ANIMATION("Animation"),
    ANIM_BLUEPRINT("Anim Blueprint"),
    AUDIO("Audio"),
    VEHICLE("Vehicle"),
    UI("UI"),
    SCRIPT("Script"),
    CONFIG("Config"),
    OTHER("Asset");

    companion object {
        fun infer(path: String, ext: String): AssetTypeTag {
            val lowerPath = path.lowercase()
            val e = ext.lowercase()
            return when {
                e == "asta" || lowerPath.contains("/maps/") || lowerPath.contains("/scenes/") -> MAP
                e == "aabp" || lowerPath.contains("/animationblueprints/") -> ANIM_BLUEPRINT
                e == "abp" || lowerPath.contains("/blueprints/") -> BLUEPRINT
                e == "amat" || lowerPath.contains("/materials/") -> MATERIAL
                e in setOf("png", "jpg", "jpeg", "webp") || lowerPath.contains("/textures/") -> TEXTURE
                e == "askel" || lowerPath.contains("/skeletons/") -> SKELETON
                e == "aretarget" || lowerPath.contains("/retargetconfigs/") -> ANIMATION
                lowerPath.endsWith(".achar.json") || e == "achar" || lowerPath.contains("/characters/") -> CHARACTER
                lowerPath.contains("/skeletalmeshes/") || (e in setOf("glb", "gltf") && lowerPath.contains("skel")) -> SKELETAL_MESH
                e == "aanim" || lowerPath.contains("/animations/") -> ANIMATION
                e == "amesh" || lowerPath.contains("/meshes/") -> MESH
                e in setOf("obj", "glb", "gltf") || lowerPath.contains("/models/") -> MODEL
                e in setOf("wav", "ogg", "mp3") || lowerPath.contains("/audio/") -> AUDIO
                lowerPath.contains("/vehicles/") -> VEHICLE
                lowerPath.contains("/ui/") -> UI
                lowerPath.startsWith("scripts/") || e == "kts" -> SCRIPT
                lowerPath.startsWith("config/") || e == "json" || e == "ini" -> CONFIG
                else -> OTHER
            }
        }
    }
}

data class AssetRecordUi(
    val guid: String,
    val path: String,
    val name: String,
    val type: AssetTypeTag,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val summary: String,
    val references: List<String> = emptyList(),
)

/**
 * Persistent AssetDatabase stored in `Saved/AssetRegistry.json`.
 * Tracks GUIDs, asset metadata, dependency references, fast search/filtering, and safe rename ref updates.
 */
class AssetDatabase(private val projectRoot: File) {

    private val registryFile = File(File(projectRoot, "Saved"), "AssetRegistry.json")
    private val lock = Any()
    private val records = linkedMapOf<String, AssetRecordUi>()

    fun rebuildIndex(scanRoots: List<String> = listOf("Content", "Config", "Scripts", "Plugins", "Source", "Assets")): List<AssetRecordUi> = synchronized(lock) {
        val existingByPath = loadExistingGuidMap()
        val nextRecords = linkedMapOf<String, AssetRecordUi>()

        val allFiles = mutableListOf<File>()
        scanRoots.forEach { rel ->
            val dir = File(projectRoot, rel)
            if (dir.exists() && dir.isDirectory) {
                dir.walkTopDown()
                    .filter { it.isFile && !it.name.startsWith(".") }
                    .forEach { allFiles.add(it) }
            }
        }

        // First pass: register records
        allFiles.sortedBy { it.path }.forEach { file ->
            val relPath = file.relativeTo(projectRoot).path.replace('\\', '/')
            val ext = file.extension.lowercase()
            val type = AssetTypeTag.infer(relPath, ext)
            val guid = existingByPath[relPath] ?: UUID.nameUUIDFromBytes(relPath.toByteArray()).toString()
            val summary = summarizeFile(file, type)
            nextRecords[relPath] = AssetRecordUi(
                guid = guid,
                path = relPath,
                name = file.name,
                type = type,
                sizeBytes = file.length(),
                lastModifiedMs = file.lastModified(),
                summary = summary,
                references = emptyList(),
            )
        }

        // Second pass: compute asset references (which maps/blueprints/materials point to each asset)
        val refMap = mutableMapOf<String, MutableList<String>>()
        val targetPaths = nextRecords.keys.toList()
        allFiles.forEach { srcFile ->
            val srcRel = srcFile.relativeTo(projectRoot).path.replace('\\', '/')
            val ext = srcFile.extension.lowercase()
            if (ext in setOf("asta", "abp", "aabp", "amat", "json", "txt", "aveh", "achar", "askel", "aretarget")) {
                val content = runCatching { srcFile.readText() }.getOrNull() ?: return@forEach
                targetPaths.forEach { targetPath ->
                    if (targetPath != srcRel) {
                        val baseName = File(targetPath).nameWithoutExtension
                        val fullName = File(targetPath).name
                        if (content.contains(targetPath) ||
                            content.contains(fullName) ||
                            (baseName.length >= 4 && content.contains(baseName))
                        ) {
                            refMap.getOrPut(targetPath) { mutableListOf() }.add(srcRel)
                        }
                    }
                }
            }
        }

        refMap.forEach { (path, refs) ->
            nextRecords[path]?.let { rec ->
                nextRecords[path] = rec.copy(references = refs.distinct().sorted())
            }
        }

        records.clear()
        records.putAll(nextRecords)
        saveRegistry()
        return@synchronized records.values.toList()
    }

    fun getAll(): List<AssetRecordUi> = synchronized(lock) { records.values.toList() }

    fun findByPath(relativePath: String): AssetRecordUi? = synchronized(lock) {
        records[relativePath.replace('\\', '/')]
    }

    fun search(query: String, typeFilter: String = "All"): List<AssetRecordUi> = synchronized(lock) {
        val q = query.trim().lowercase()
        val f = typeFilter.trim().lowercase()
        return@synchronized records.values.filter { rec ->
            val matchesType = when (f) {
                "", "all" -> true
                "characters", "character" -> rec.type == AssetTypeTag.CHARACTER
                "skeletal meshes", "skeletal mesh", "skeletal" -> rec.type == AssetTypeTag.SKELETAL_MESH
                "skeletons", "skeleton" -> rec.type == AssetTypeTag.SKELETON
                "animations", "animation" -> rec.type == AssetTypeTag.ANIMATION
                "animation blueprints", "anim blueprint", "animblueprints" -> rec.type == AssetTypeTag.ANIM_BLUEPRINT
                "materials", "material" -> rec.type == AssetTypeTag.MATERIAL
                else -> rec.type.label.equals(typeFilter, ignoreCase = true)
            }
            val matchesQuery = q.isEmpty() ||
                rec.name.lowercase().contains(q) ||
                rec.path.lowercase().contains(q) ||
                rec.summary.lowercase().contains(q)
            matchesType && matchesQuery
        }
    }

    fun updateReferencesOnRename(oldRelativePath: String, newRelativePath: String) = synchronized(lock) {
        val oldNorm = oldRelativePath.replace('\\', '/')
        val newNorm = newRelativePath.replace('\\', '/')
        val oldName = File(oldNorm).name
        val newName = File(newNorm).name
        val oldBase = File(oldNorm).nameWithoutExtension
        val newBase = File(newNorm).nameWithoutExtension

        val refFiles = records.keys.filter { p ->
            val ext = File(p).extension.lowercase()
            ext in setOf("asta", "abp", "aabp", "amat", "json", "aveh", "achar", "askel", "aretarget")
        }
        refFiles.forEach { rel ->
            val f = File(projectRoot, rel)
            if (f.exists() && f.isFile) {
                val raw = runCatching { f.readText() }.getOrNull() ?: return@forEach
                var updated = raw.replace(oldNorm, newNorm)
                if (oldName != newName) updated = updated.replace(oldName, newName)
                if (oldBase.length >= 4 && oldBase != newBase) updated = updated.replace("\"$oldBase\"", "\"$newBase\"")
                if (updated != raw) {
                    runCatching { f.writeText(updated) }
                }
            }
        }
        rebuildIndex()
    }

    fun saveRegistry() = synchronized(lock) {
        runCatching {
            registryFile.parentFile?.mkdirs()
            val arr = JSONArray()
            records.values.forEach { r ->
                arr.put(
                    JSONObject()
                        .put("guid", r.guid)
                        .put("path", r.path)
                        .put("name", r.name)
                        .put("type", r.type.label)
                        .put("sizeBytes", r.sizeBytes)
                        .put("lastModifiedMs", r.lastModifiedMs)
                        .put("summary", r.summary)
                        .put("references", JSONArray(r.references))
                )
            }
            val root = JSONObject()
                .put("schemaVersion", 1)
                .put("assetCount", records.size)
                .put("assets", arr)
            registryFile.writeText(root.toString(2))
        }
    }

    private fun loadExistingGuidMap(): Map<String, String> {
        if (!registryFile.exists()) return emptyMap()
        return runCatching {
            val root = JSONObject(registryFile.readText())
            val arr = root.optJSONArray("assets") ?: return emptyMap()
            buildMap {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val p = o.optString("path", "")
                    val g = o.optString("guid", "")
                    if (p.isNotEmpty() && g.isNotEmpty()) put(p, g)
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun summarizeFile(file: File, type: AssetTypeTag): String {
        return when (type) {
            AssetTypeTag.MAP -> {
                val txt = runCatching { file.readText() }.getOrDefault("")
                val obj = runCatching { JSONObject(txt) }.getOrNull()
                val ver = obj?.optInt("version", 2) ?: 2
                val count = obj?.optJSONArray("entities")?.length() ?: 0
                "Map v$ver · $count actors"
            }
            AssetTypeTag.BLUEPRINT -> {
                val txt = runCatching { file.readText() }.getOrDefault("")
                val obj = runCatching { JSONObject(txt) }.getOrNull()
                val nodes = obj?.optJSONArray("nodes")?.length() ?: 0
                "Blueprint Graph · $nodes nodes"
            }
            AssetTypeTag.MATERIAL -> "PBR Material Descriptor"
            AssetTypeTag.CHARACTER -> "Character Asset (${file.extension.uppercase()})"
            AssetTypeTag.SKELETAL_MESH -> "Skeletal Mesh Asset (${file.extension.uppercase()})"
            AssetTypeTag.SKELETON -> {
                val txt = runCatching { file.readText() }.getOrDefault("")
                val obj = runCatching { JSONObject(txt) }.getOrNull()
                val bones = obj?.optJSONArray("bones")?.length() ?: 0
                if (bones > 0) "Skeleton Rig · $bones bones" else "Skeleton Asset"
            }
            AssetTypeTag.ANIM_BLUEPRINT -> {
                val txt = runCatching { file.readText() }.getOrDefault("")
                val obj = runCatching { JSONObject(txt) }.getOrNull()
                val states = obj?.optJSONArray("states")?.length() ?: 0
                "Anim Blueprint · $states states"
            }
            AssetTypeTag.ANIMATION -> if (file.extension.equals("aretarget", ignoreCase = true)) {
                "Animation Retarget Config"
            } else {
                "Animation Clip Asset"
            }
            AssetTypeTag.MODEL -> "3D Geometry Asset (${file.extension.uppercase()})"
            AssetTypeTag.MESH -> "Engine Primitive Mesh"
            AssetTypeTag.TEXTURE -> "2D Image Texture (${file.extension.uppercase()})"
            AssetTypeTag.AUDIO -> "Audio Clip (${file.extension.uppercase()})"
            else -> "${type.label} (${file.length()} B)"
        }
    }
}
