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
 * Manages the Unreal-inspired ASTA ENGINE project directory tree (`filesDir/asta_project/...`),
 * non-destructive migration of legacy `Assets/` into `Content/`, `AssetDatabase` (`Saved/AssetRegistry.json`),
 * `.asta` SceneSerializer v7 (with v1..v6 compatibility), layout persistence, blueprints, and PNG/JPG/OBJ I/O.
 */
class ContentBrowserRepository(private val context: Context) {

    private val projectRoot: File = File(context.filesDir, "asta_project")
    private val contentRoot: File = File(projectRoot, "Content")
    private val configRoot: File = File(projectRoot, "Config")
    private val savedRoot: File = File(projectRoot, "Saved")
    private val assetsRoot: File = File(projectRoot, "Assets") // Legacy compatibility root

    val assetDatabase: AssetDatabase = AssetDatabase(projectRoot)

    private val contentSubfolders = listOf(
        "Maps",
        "Blueprints",
        "Materials",
        "Textures",
        "Meshes",
        "StaticMeshes",
        "SkeletalMeshes",
        "Skeletons",
        "Models",
        "Characters",
        "Characters/Male",
        "Characters/Female",
        "Characters/Clothing",
        "Characters/Hair",
        "Characters/Heads",
        "Characters/Bodies",
        "Characters/Materials",
        "Animations",
        "AnimationBlueprints",
        "RetargetConfigs",
        "Audio",
        "Vehicles",
        "UI",
    )

    private val savedSubfolders = listOf("Logs", "Reports", "Config", "AutoSaves", "Backups")
    private val topLevelFolders = listOf("Config", "Content", "Plugins", "Scripts", "Source", "Saved", "Builds")

    fun ensureDefaultDirectories() {
        // 1. Provision UE-structured project tree
        topLevelFolders.forEach { top ->
            File(projectRoot, top).apply { if (!exists()) mkdirs() }
        }
        contentSubfolders.forEach { sub ->
            File(contentRoot, sub).apply { if (!exists()) mkdirs() }
        }
        savedSubfolders.forEach { sub ->
            File(savedRoot, sub).apply { if (!exists()) mkdirs() }
        }

        // 2. Preserve legacy Assets/ hierarchy so v0.2..v0.6 callers and projects remain 100% compatible
        AssetCategory.entries.forEach { cat ->
            val dir = if (cat == AssetCategory.ASSETS) assetsRoot else File(assetsRoot, cat.folderName)
            if (!dir.exists()) dir.mkdirs()
        }

        // 3. Migrate any legacy user files from Assets/* -> Content/* non-destructively
        migrateLegacyAssetsNonDestructively()

        // 4. Seed starter project files across Content/, Config/, Scripts/, Plugins/
        seedContentIfMissing("Materials/M_AstaSlate.amat", "material:M_AstaSlate")
        seedContentIfMissing("Materials/M_BrushedSteel.amat", "material:M_BrushedSteel")
        seedContentIfMissing("Materials/M_GoldAlloy.amat", "material:M_GoldAlloy")
        seedContentIfMissing("Meshes/PR_Cube.amesh", "primitive:Cube")
        seedContentIfMissing("Meshes/PR_Sphere.amesh", "primitive:Sphere")
        seedContentIfMissing("Meshes/PR_Cylinder.amesh", "primitive:Cylinder")
        seedContentIfMissing("Meshes/PR_Cone.amesh", "primitive:Cone")
        seedContentIfMissing("Meshes/PR_Capsule.amesh", "primitive:Capsule")
        seedContentIfMissing("Meshes/PR_Plane.amesh", "primitive:Plane")
        seedContentIfMissing("Characters/Char_Humanoid12.achar", "character:Playable_Humanoid12:bones=12")
        seedContentIfMissing("Characters/Skel_Humanoid12.askel", "skeleton:Skel_Humanoid12:bones=12")
        seedContentIfMissing("Animations/Skel_Humanoid12.askel", "skeleton:Skel_Humanoid12:bones=12")
        seedContentIfMissing("Animations/Clip_Idle.aanim", "clip:Clip_Idle:1")
        seedContentIfMissing("Animations/Clip_Walk.aanim", "clip:Clip_Walk:2")
        seedContentIfMissing("Animations/Clip_Run.aanim", "clip:Clip_Run:3")
        seedContentIfMissing("Animations/Clip_ActionJump.aanim", "clip:Clip_ActionJump:4")
        seedContentIfMissing("Animations/Anim_DoorSwing.aanim", "clip:Anim_DoorSwing:5")
        seedContentIfMissing("Animations/Anim_WheelSpin.aanim", "clip:Anim_WheelSpin:6")
        seedContentIfMissing("Animations/Anim_PatrolBob.aanim", "clip:Anim_PatrolBob:7")
        seedContentIfMissing("Audio/Ambient_Wind.wav", "asta-audio-placeholder:ambient_wind:44100hz")
        seedContentIfMissing("Audio/Footstep_Concrete.wav", "asta-audio-placeholder:footstep:44100hz")
        seedContentIfMissing("Vehicles/VP_SportCoupe.aveh", "vehicle:ASTA_Vehicle:mass=1250:gears=5")
        seedContentIfMissing("Maps/ShowcaseScene.asta", """{"sceneName":"ShowcaseScene","version":7}""")

        // Mirror starter descriptors into legacy Assets/ so legacy path tests continue passing cleanly
        seedLegacyIfMissing("Materials/M_AstaSlate.amat", "material:M_AstaSlate")
        seedLegacyIfMissing("Materials/M_BrushedSteel.amat", "material:M_BrushedSteel")
        seedLegacyIfMissing("Materials/M_GoldAlloy.amat", "material:M_GoldAlloy")
        seedLegacyIfMissing("Meshes/PR_Cube.amesh", "primitive:Cube")
        seedLegacyIfMissing("Meshes/PR_Sphere.amesh", "primitive:Sphere")
        seedLegacyIfMissing("Meshes/PR_Cylinder.amesh", "primitive:Cylinder")
        seedLegacyIfMissing("Meshes/PR_Cone.amesh", "primitive:Cone")
        seedLegacyIfMissing("Meshes/PR_Capsule.amesh", "primitive:Capsule")
        seedLegacyIfMissing("Meshes/PR_Plane.amesh", "primitive:Plane")
        seedLegacyIfMissing("Animations/Skel_Humanoid12.askel", "skeleton:Skel_Humanoid12:bones=12")
        seedLegacyIfMissing("Animations/Clip_Idle.aanim", "clip:Clip_Idle:1")
        seedLegacyIfMissing("Animations/Clip_Walk.aanim", "clip:Clip_Walk:2")
        seedLegacyIfMissing("Animations/Clip_Run.aanim", "clip:Clip_Run:3")
        seedLegacyIfMissing("Animations/Clip_ActionJump.aanim", "clip:Clip_ActionJump:4")
        seedLegacyIfMissing("Animations/Anim_DoorSwing.aanim", "clip:Anim_DoorSwing:5")
        seedLegacyIfMissing("Animations/Anim_WheelSpin.aanim", "clip:Anim_WheelSpin:6")
        seedLegacyIfMissing("Animations/Anim_PatrolBob.aanim", "clip:Anim_PatrolBob:7")
        seedLegacyIfMissing("Scenes/ShowcaseScene.asta", """{"sceneName":"ShowcaseScene","version":7}""")

        // Seed Config & Scripts & Blueprints
        val engIni = File(configRoot, "Engine.ini")
        if (!engIni.exists()) {
            runCatching { engIni.writeText("[AstaEngine]\nRenderer=OpenGLES3.0\nVersion=0.6.5\nDefaultMap=Content/Maps/ShowcaseScene.asta\n") }
        }
        val starterScript = File(File(projectRoot, "Scripts"), "DefaultGameMode.kts")
        if (!starterScript.exists()) {
            runCatching { starterScript.writeText("// ASTA ENGINE GameMode Script Hook\nfun onBeginPlay() = println(\"ASTA Play Mode Active\")\n") }
        }
        val bpDir = File(contentRoot, "Blueprints")
        BlueprintRuntime.starterBlueprints().forEach { bp ->
            val target = File(bpDir, "${bp.id}.abp")
            if (!target.exists()) {
                runCatching { target.writeText(BlueprintSerializer.toJson(bp)) }
            }
        }
        // Seed starter ASTA 0.9 Skeleton & Animation Blueprint JSON descriptors
        val skelDir = File(contentRoot, "Skeletons").apply { mkdirs() }
        val defaultSkelFile = File(skelDir, "Skel_Humanoid12.askel")
        if (!defaultSkelFile.exists()) {
            runCatching { defaultSkelFile.writeText(CharacterStudioSerializers.skeletonToJson(SkeletonAssetDef.defaultHumanoid12())) }
        }
        val abpDir = File(contentRoot, "AnimationBlueprints").apply { mkdirs() }
        val defaultAbpFile = File(abpDir, "ABP_Humanoid_Default.aabp")
        if (!defaultAbpFile.exists()) {
            runCatching { defaultAbpFile.writeText(CharacterStudioSerializers.animBlueprintToJson(AnimBlueprintDef.defaultHumanoid())) }
        }

        // Index everything in Saved/AssetRegistry.json
        assetDatabase.rebuildIndex()
    }

    /**
     * Copies any legacy `Assets/` files non-destructively into the new UE `Content/` structure
     * (`Assets/Scenes -> Content/Maps`, matching category folders otherwise).
     * Never deletes legacy files so old scenes/projects remain readable.
     */
    fun migrateLegacyAssetsNonDestructively(): Int {
        if (!assetsRoot.exists()) return 0
        var migratedCount = 0
        val mapping = mapOf(
            "Scenes" to "Maps",
            "Materials" to "Materials",
            "Textures" to "Textures",
            "Meshes" to "Meshes",
            "Models" to "Models",
            "Animations" to "Animations",
            "Audio" to "Audio",
            "Blueprints" to "Blueprints",
            "Reports" to "../Saved/Reports",
        )
        mapping.forEach { (srcSub, dstSub) ->
            val srcDir = File(assetsRoot, srcSub)
            if (!srcDir.exists() || !srcDir.isDirectory) return@forEach
            val dstDir = File(contentRoot, dstSub)
            srcDir.walkTopDown().filter { it.isFile }.forEach { srcFile ->
                val rel = srcFile.relativeTo(srcDir).path
                val dstFile = File(dstDir, rel)
                if (!dstFile.exists()) {
                    dstFile.parentFile?.mkdirs()
                    runCatching {
                        srcFile.copyTo(dstFile, overwrite = false)
                        migratedCount++
                    }
                }
            }
        }
        return migratedCount
    }

    private fun seedContentIfMissing(relativePath: String, content: String) {
        val f = File(contentRoot, relativePath)
        if (!f.exists()) {
            f.parentFile?.mkdirs()
            runCatching { f.writeText(content) }
        }
    }

    private fun seedLegacyIfMissing(relativePath: String, content: String) {
        val f = File(assetsRoot, relativePath)
        if (!f.exists()) {
            f.parentFile?.mkdirs()
            runCatching { f.writeText(content) }
        }
    }

    fun listFolders(): List<String> {
        val result = mutableListOf<String>()
        fun walk(dir: File, prefix: String) {
            if (!dir.exists() || !dir.isDirectory) return
            result.add(prefix)
            dir.listFiles()
                ?.filter { it.isDirectory }
                ?.sortedBy { it.name.lowercase() }
                ?.forEach { sub ->
                    walk(sub, "$prefix/${sub.name}")
                }
        }
        // UE Project Hierarchy first, then legacy Assets/ compatibility folders
        listOf("Content", "Config", "Plugins", "Scripts", "Source", "Saved", "Builds", "Assets").forEach { rootName ->
            walk(File(projectRoot, rootName), rootName)
        }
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
        if (!isWithinRoot(src) || !src.exists() ||
            src.canonicalPath == assetsRoot.canonicalPath ||
            src.canonicalPath == contentRoot.canonicalPath
        ) return false
        val targetName = if (!src.isDirectory && !clean.contains('.') && src.extension.isNotEmpty()) "$clean.${src.extension}" else clean
        val dst = File(src.parentFile, targetName)
        if (!isWithinRoot(dst) || dst.exists()) return false
        val ok = src.renameTo(dst)
        if (ok) {
            val newRel = dst.relativeTo(projectRoot).path.replace('\\', '/')
            assetDatabase.updateReferencesOnRename(relativePath, newRel)
        }
        return ok
    }

    fun duplicateAsset(relativePath: String): AssetEntry? {
        val src = File(projectRoot, relativePath)
        if (!isWithinRoot(src) || !src.exists() || src.isDirectory) return null
        val base = src.nameWithoutExtension
        val ext = if (src.extension.isNotEmpty()) ".${src.extension}" else ""
        var idx = 1
        var dst = File(src.parentFile, "${base}_Copy$ext")
        while (dst.exists() && idx < 100) {
            idx++
            dst = File(src.parentFile, "${base}_Copy$idx$ext")
        }
        if (!isWithinRoot(dst) || dst.exists()) return null
        val copied = runCatching {
            src.copyTo(dst, overwrite = false)
            true
        }.getOrDefault(false)
        if (!copied) return null
        assetDatabase.rebuildIndex()
        val rel = dst.relativeTo(projectRoot).path.replace('\\', '/')
        return AssetEntry(
            path = rel,
            name = dst.name,
            isDirectory = false,
            extension = dst.extension.lowercase(),
            sizeBytes = dst.length(),
        )
    }

    fun deleteAsset(relativePath: String): Boolean {
        val target = File(projectRoot, relativePath)
        if (!isWithinRoot(target) || !target.exists() ||
            target.canonicalPath == assetsRoot.canonicalPath ||
            target.canonicalPath == contentRoot.canonicalPath ||
            target.canonicalPath == projectRoot.canonicalPath
        ) return false
        val ok = if (target.isDirectory) target.deleteRecursively() else target.delete()
        if (ok) assetDatabase.rebuildIndex()
        return ok
    }

    fun moveAsset(srcRelativePath: String, destFolderRelative: String): AssetEntry? {
        val rawDest = File(projectRoot, destFolderRelative)
        if (!isWithinRoot(rawDest)) return null
        val src = File(projectRoot, srcRelativePath)
        val destDir = resolveFolder(destFolderRelative).apply { mkdirs() }
        if (!isWithinRoot(src) || !isWithinRoot(destDir) || !src.exists() ||
            src.canonicalPath == assetsRoot.canonicalPath ||
            src.canonicalPath == contentRoot.canonicalPath ||
            src.canonicalPath == projectRoot.canonicalPath
        ) return null
        if (src.isDirectory && destDir.canonicalPath.startsWith(src.canonicalPath + File.separator)) return null
        val dst = uniqueDestinationFile(destDir, src.name)
        if (!isWithinRoot(dst)) return null
        val ok = src.renameTo(dst) || runCatching {
            if (src.isDirectory) src.copyRecursively(dst, overwrite = false) else src.copyTo(dst, overwrite = false)
            if (src.isDirectory) src.deleteRecursively() else src.delete()
        }.getOrDefault(false)
        if (!ok) return null
        val newRel = dst.relativeTo(projectRoot).path.replace('\\', '/')
        assetDatabase.updateReferencesOnRename(srcRelativePath, newRel)
        assetDatabase.rebuildIndex()
        return AssetEntry(
            path = newRel,
            name = dst.name,
            isDirectory = dst.isDirectory,
            extension = if (dst.isDirectory) "" else dst.extension.lowercase(),
            sizeBytes = if (dst.isDirectory) 0L else dst.length(),
        )
    }

    fun copyAssetToFolder(srcRelativePath: String, destFolderRelative: String): AssetEntry? {
        val rawDest = File(projectRoot, destFolderRelative)
        if (!isWithinRoot(rawDest)) return null
        val src = File(projectRoot, srcRelativePath)
        val destDir = resolveFolder(destFolderRelative).apply { mkdirs() }
        if (!isWithinRoot(src) || !isWithinRoot(destDir) || !src.exists()) return null
        val dst = uniqueDestinationFile(destDir, src.name)
        if (!isWithinRoot(dst)) return null
        val ok = runCatching {
            if (src.isDirectory) src.copyRecursively(dst, overwrite = false) else src.copyTo(dst, overwrite = false)
            true
        }.getOrDefault(false)
        if (!ok) return null
        assetDatabase.rebuildIndex()
        val newRel = dst.relativeTo(projectRoot).path.replace('\\', '/')
        return AssetEntry(
            path = newRel,
            name = dst.name,
            isDirectory = dst.isDirectory,
            extension = if (dst.isDirectory) "" else dst.extension.lowercase(),
            sizeBytes = if (dst.isDirectory) 0L else dst.length(),
        )
    }

    private fun uniqueDestinationFile(destDir: File, originalName: String): File {
        var candidate = File(destDir, originalName)
        if (!candidate.exists()) return candidate
        val dotIdx = originalName.lastIndexOf('.')
        val base = if (dotIdx > 0) originalName.substring(0, dotIdx) else originalName
        val ext = if (dotIdx > 0) originalName.substring(dotIdx) else ""
        var idx = 1
        while (candidate.exists() && idx < 200) {
            candidate = File(destDir, "${base}_Copy$idx$ext")
            idx++
        }
        return candidate
    }

    fun refreshAssetIndex(): Int {
        assetDatabase.rebuildIndex()
        return assetDatabase.getAll().size
    }

    fun saveAutoSave(sceneName: String, json: String): Boolean {
        val clean = sanitizeName(sceneName).removeSuffix(".asta").ifEmpty { "Untitled" }
        val dir = File(savedRoot, "AutoSaves").apply { mkdirs() }
        return runCatching {
            File(dir, "${clean}_AutoSave.asta").writeText(json)
            File(dir, "LatestAutoSave.asta").writeText(json)
            true
        }.getOrDefault(false)
    }

    fun loadAutoSave(sceneName: String? = null): String? {
        val dir = File(savedRoot, "AutoSaves")
        if (!dir.exists()) return null
        val target = if (!sceneName.isNullOrBlank()) {
            val clean = sanitizeName(sceneName).removeSuffix(".asta")
            File(dir, "${clean}_AutoSave.asta").takeIf { it.exists() } ?: File(dir, "LatestAutoSave.asta")
        } else {
            File(dir, "LatestAutoSave.asta")
        }
        return if (target.exists() && isWithinRoot(target)) runCatching { target.readText() }.getOrNull() else null
    }

    fun listAutoSaves(): List<String> {
        val dir = File(savedRoot, "AutoSaves")
        if (!dir.exists()) return emptyList()
        return dir.listFiles()
            ?.filter { it.isFile && it.extension.equals("asta", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?.map { it.name }
            .orEmpty()
    }

    fun createBackup(sceneName: String, json: String): String? {
        val clean = sanitizeName(sceneName).removeSuffix(".asta").ifEmpty { "Untitled" }
        val dir = File(savedRoot, "Backups").apply { mkdirs() }
        val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US).format(java.util.Date())
        var file = File(dir, "${clean}_$stamp.asta")
        var seq = 1
        while (file.exists() && seq < 50) {
            file = File(dir, "${clean}_${stamp}_$seq.asta")
            seq++
        }
        return runCatching {
            file.writeText(json)
            // Keep most recent 20 backups to avoid unbounded growth
            dir.listFiles()
                ?.filter { it.isFile && it.extension.equals("asta", ignoreCase = true) }
                ?.sortedByDescending { it.lastModified() }
                ?.drop(20)
                ?.forEach { it.delete() }
            file.name
        }.getOrNull()
    }

    fun listBackups(): List<String> {
        val dir = File(savedRoot, "Backups")
        if (!dir.exists()) return emptyList()
        return dir.listFiles()
            ?.filter { it.isFile && it.extension.equals("asta", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?.map { it.name }
            .orEmpty()
    }

    fun loadBackup(backupFileName: String): String? {
        val clean = sanitizeName(backupFileName)
        if (clean.isEmpty()) return null
        val file = File(File(savedRoot, "Backups"), clean)
        return if (isWithinRoot(file) && file.exists() && file.isFile) runCatching { file.readText() }.getOrNull() else null
    }

    fun saveRecentScenes(recent: List<String>): Boolean {
        val file = File(configRoot.apply { mkdirs() }, "RecentScenes.json")
        return runCatching {
            val arr = JSONArray()
            recent.distinct().take(12).forEach { arr.put(it) }
            file.writeText(arr.toString(2))
            true
        }.getOrDefault(false)
    }

    fun loadRecentScenes(): List<String> {
        val file = File(configRoot, "RecentScenes.json")
        if (!file.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText())
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
        }.getOrDefault(emptyList())
    }

    fun exportAssetToUri(relativePath: String, destinationUri: Uri): Boolean {
        val src = resolveFile(relativePath)
        if (!src.exists() || !src.isFile) return false
        return runCatching {
            context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                src.inputStream().use { input -> input.copyTo(out) }
            } ?: return false
            true
        }.getOrDefault(false)
    }

    fun saveSceneJson(sceneName: String, json: String): Boolean {
        val clean = sanitizeName(sceneName).removeSuffix(".asta")
        if (clean.isEmpty()) return false
        val mapsDir = File(contentRoot, "Maps").apply { mkdirs() }
        val legacyScenesDir = File(assetsRoot, "Scenes").apply { mkdirs() }
        val ok = runCatching {
            File(mapsDir, "$clean.asta").writeText(json)
            File(legacyScenesDir, "$clean.asta").writeText(json)
            true
        }.getOrDefault(false)
        if (ok) assetDatabase.rebuildIndex()
        return ok
    }

    /** Automatically creates a safe backup inside Saved/Backups before upgrading a v1–v9 scene to v10. */
    fun backupLegacySceneBeforeUpgrade(sceneName: String, oldVersion: Int, rawJson: String): File? {
        if (oldVersion >= 10 || rawJson.isBlank()) return null
        val clean = sanitizeName(sceneName).removeSuffix(".asta").ifEmpty { "scene" }
        val backupDir = File(savedRoot, "Backups").apply { mkdirs() }
        return runCatching {
            val out = File(backupDir, "${clean}_v${oldVersion}.asta.bak")
            if (!isWithinRoot(out)) return null
            if (!out.exists()) {
                out.writeText(rawJson)
            }
            out
        }.getOrNull()
    }

    fun saveProjectSettingsJson(json: String): Boolean = runCatching {
        val dir = File(savedRoot, "Config").apply { mkdirs() }
        val out = File(dir, "project_settings.json")
        if (!isWithinRoot(out)) return@runCatching false
        out.writeText(json)
        true
    }.getOrDefault(false)

    fun loadProjectSettingsJson(): String? = runCatching {
        val file = File(File(savedRoot, "Config"), "project_settings.json")
        if (file.exists() && file.isFile) file.readText() else null
    }.getOrNull()

    fun saveWorldAssetCsv(category: String, assetName: String, csv: String): Boolean {
        val cleanCat = sanitizeName(category).ifEmpty { "Landscape" }
        val cleanName = sanitizeName(assetName).removeSuffix(".csv").ifEmpty { "world_data" }
        return runCatching {
            val dir = File(contentRoot, cleanCat).apply { mkdirs() }
            val out = File(dir, "$cleanName.csv")
            if (!isWithinRoot(out)) return@runCatching false
            out.writeText(csv)
            assetDatabase.rebuildIndex()
            true
        }.getOrDefault(false)
    }

    fun loadWorldAssetCsv(category: String, assetName: String): String? {
        val cleanCat = sanitizeName(category).ifEmpty { "Landscape" }
        val cleanName = sanitizeName(assetName).removeSuffix(".csv").ifEmpty { "world_data" }
        return runCatching {
            val f = File(File(contentRoot, cleanCat), "$cleanName.csv")
            if (f.exists() && f.isFile) f.readText() else null
        }.getOrNull()
    }

    fun loadSceneJson(sceneFileName: String): String? {
        val name = if (sceneFileName.endsWith(".asta")) sceneFileName else "$sceneFileName.asta"
        val mapFile = File(File(contentRoot, "Maps"), name)
        if (mapFile.exists()) return runCatching { mapFile.readText() }.getOrNull()
        val legacyFile = File(File(assetsRoot, "Scenes"), name)
        return if (legacyFile.exists()) runCatching { legacyFile.readText() }.getOrNull() else null
    }

    fun listSavedScenes(): List<String> {
        val fromMaps = File(contentRoot, "Maps").listFiles()
            ?.filter { it.isFile && it.extension.equals("asta", ignoreCase = true) }
            ?.map { it.nameWithoutExtension }
            .orEmpty()
        val fromLegacy = File(assetsRoot, "Scenes").listFiles()
            ?.filter { it.isFile && it.extension.equals("asta", ignoreCase = true) }
            ?.map { it.nameWithoutExtension }
            .orEmpty()
        return (fromMaps + fromLegacy).distinct().sorted()
    }

    fun savePerformanceReport(fileName: String, content: String): File? {
        val cleanBase = sanitizeName(fileName).ifEmpty { "asta_perf_report" }
        val finalName = if (cleanBase.endsWith(".md") || cleanBase.endsWith(".txt")) cleanBase else "$cleanBase.md"
        val savedReportsDir = File(savedRoot, "Reports")
        val legacyReportsDir = File(assetsRoot, "Reports")
        return runCatching {
            if (!savedReportsDir.exists()) savedReportsDir.mkdirs()
            if (!legacyReportsDir.exists()) legacyReportsDir.mkdirs()
            val savedOut = File(savedReportsDir, finalName)
            val legacyOut = File(legacyReportsDir, finalName)
            if (!isWithinRoot(savedOut) || !isWithinRoot(legacyOut)) return null
            savedOut.writeText(content)
            legacyOut.writeText(content)
            legacyOut
        }.getOrNull()
    }

    fun writeMaterialDescriptor(materialName: String, material: MaterialUi) {
        val clean = sanitizeName(materialName)
        if (clean.isEmpty()) return
        val json = JSONObject()
            .put("name", material.name)
            .put("r", material.baseColor.x)
            .put("g", material.baseColor.y)
            .put("b", material.baseColor.z)
            .put("metallic", material.metallic)
            .put("roughness", material.roughness)
            .put("alpha", material.alpha.toDouble())
            .put("alphaCutoff", material.alphaCutoff.toDouble())
            .put("doubleSided", material.doubleSided)
            .put("normalStrength", material.normalStrength.toDouble())
            .toString()
        runCatching {
            File(File(contentRoot, "Materials").apply { mkdirs() }, "$clean.amat").writeText(json)
            File(File(assetsRoot, "Materials").apply { mkdirs() }, "$clean.amat").writeText(json)
        }
        assetDatabase.rebuildIndex()
    }

    fun loadBlueprints(): List<BlueprintAssetUi> {
        val bpDir = File(contentRoot, "Blueprints")
        if (!bpDir.exists()) return emptyList()
        return bpDir.listFiles()
            ?.filter { it.isFile && it.extension.equals("abp", ignoreCase = true) }
            ?.sortedBy { it.name.lowercase() }
            ?.mapNotNull { file ->
                val rel = file.relativeTo(projectRoot).path.replace('\\', '/')
                runCatching { BlueprintSerializer.fromJson(file.readText(), rel) }.getOrNull()
            }
            ?: emptyList()
    }

    fun saveBlueprint(bp: BlueprintAssetUi): Boolean {
        val clean = sanitizeName(bp.id).ifEmpty { "BP_Custom" }
        val file = File(File(contentRoot, "Blueprints").apply { mkdirs() }, "$clean.abp")
        val ok = runCatching {
            file.writeText(BlueprintSerializer.toJson(bp.copy(filePath = "Content/Blueprints/$clean.abp")))
            true
        }.getOrDefault(false)
        if (ok) assetDatabase.rebuildIndex()
        return ok
    }

    fun saveEditorLayout(windows: List<WindowConfigUi>, floatingWindow: EditorWindowId?): Boolean {
        val layoutFile = File(configRoot.apply { mkdirs() }, "EditorLayout.json")
        return runCatching {
            val arr = JSONArray()
            windows.forEach { w ->
                arr.put(
                    JSONObject()
                        .put("windowId", w.windowId.name)
                        .put("isOpen", w.isOpen)
                        .put("dockSlot", w.dockSlot.name)
                        .put("order", w.order)
                )
            }
            val root = JSONObject()
                .put("version", 1)
                .put("floatingWindowId", floatingWindow?.name ?: "")
                .put("windows", arr)
            layoutFile.writeText(root.toString(2))
            true
        }.getOrDefault(false)
    }

    fun loadEditorLayout(): Pair<List<WindowConfigUi>, EditorWindowId?>? {
        val layoutFile = File(configRoot, "EditorLayout.json")
        if (!layoutFile.exists()) return null
        return runCatching {
            val root = JSONObject(layoutFile.readText())
            val floatName = root.optString("floatingWindowId", "")
            val floating = EditorWindowId.entries.firstOrNull { it.name == floatName }
            val arr = root.optJSONArray("windows") ?: return null
            val loaded = mutableListOf<WindowConfigUi>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val wid = EditorWindowId.entries.firstOrNull { it.name == o.optString("windowId") } ?: continue
                val dock = DockSlot.entries.firstOrNull { it.name == o.optString("dockSlot") } ?: wid.defaultDock
                loaded.add(
                    WindowConfigUi(
                        windowId = wid,
                        isOpen = o.optBoolean("isOpen", true),
                        dockSlot = dock,
                        order = o.optInt("order", wid.ordinal),
                    )
                )
            }
            // Ensure any new windows missing from an older layout file are included
            EditorWindowId.entries.forEach { wid ->
                if (loaded.none { it.windowId == wid }) {
                    loaded.add(WindowConfigUi(wid))
                }
            }
            loaded.sortedBy { it.order } to floating
        }.getOrNull()
    }

    fun saveMobileControlsConfig(config: MobileControlsConfig): Boolean {
        val cfgFile = File(configRoot.apply { mkdirs() }, "MobileControls.json")
        return runCatching {
            val root = JSONObject()
                .put("version", 1)
                .put("joystickOffsetX", config.joystickOffsetX.toDouble())
                .put("joystickOffsetY", config.joystickOffsetY.toDouble())
                .put("joystickScale", config.joystickScale.toDouble())
                .put("actionsOffsetX", config.actionsOffsetX.toDouble())
                .put("actionsOffsetY", config.actionsOffsetY.toDouble())
                .put("actionsScale", config.actionsScale.toDouble())
                .put("opacity", config.opacity.toDouble())
            cfgFile.writeText(root.toString(2))
            true
        }.getOrDefault(false)
    }

    fun loadMobileControlsConfig(): MobileControlsConfig {
        val cfgFile = File(configRoot, "MobileControls.json")
        if (!cfgFile.exists()) return MobileControlsConfig()
        return runCatching {
            val root = JSONObject(cfgFile.readText())
            fun safe(key: String, def: Double): Float {
                val d = root.optDouble(key, def)
                return if (d.isNaN() || d.isInfinite()) def.toFloat() else d.toFloat()
            }
            MobileControlsConfig(
                joystickOffsetX = safe("joystickOffsetX", 0.0).coerceIn(-120f, 180f),
                joystickOffsetY = safe("joystickOffsetY", 0.0).coerceIn(-180f, 60f),
                joystickScale = safe("joystickScale", 1.0).coerceIn(0.7f, 1.5f),
                actionsOffsetX = safe("actionsOffsetX", 0.0).coerceIn(-180f, 120f),
                actionsOffsetY = safe("actionsOffsetY", 0.0).coerceIn(-180f, 60f),
                actionsScale = safe("actionsScale", 1.0).coerceIn(0.7f, 1.5f),
                opacity = safe("opacity", 0.90).coerceIn(0.35f, 1.0f),
            )
        }.getOrDefault(MobileControlsConfig())
    }

    // ==================== ASTA 0.9 Character Studio Asset Persistence ====================
    fun saveCharacterAsset(def: CharacterAssetDef): Boolean = runCatching {
        val dir = File(contentRoot, "Characters").apply { mkdirs() }
        File(dir, "${sanitizeName(def.id)}.achar.json").writeText(CharacterStudioSerializers.characterAssetToJson(def))
        true
    }.getOrDefault(false)

    fun exportCharacterBundle(def: CharacterAssetDef): File? = runCatching {
        val exportDir = File(savedRoot, "Exports").apply { mkdirs() }
        val outFile = File(exportDir, "${sanitizeName(def.name).ifBlank { "Character" }}_export.achar.json")
        outFile.writeText(CharacterStudioSerializers.characterAssetToJson(def))
        outFile
    }.getOrNull()

    fun loadAssetThumbnail(assetPath: String): Bitmap? = runCatching {
        val f = resolveFile(assetPath)
        val thumbCandidate = when {
            f.extension.lowercase() in listOf("png", "jpg", "jpeg", "webp") && f.exists() -> f
            f.extension.lowercase() in listOf("achar", "glb", "gltf") || f.name.endsWith(".achar.json", true) -> {
                val base = f.name.removeSuffix(".achar.json").substringBeforeLast('.')
                listOf("png", "jpg", "jpeg", "webp")
                    .map { File(File(contentRoot, "Characters"), "${base}_thumb.$it") }
                    .firstOrNull { it.exists() && it.isFile }
            }
            else -> null
        } ?: return@runCatching null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(thumbCandidate.absolutePath, opts)
        var sample = 1
        while (opts.outWidth / sample > 128 || opts.outHeight / sample > 128) sample *= 2
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeFile(thumbCandidate.absolutePath, decodeOpts)
    }.getOrNull()

    fun loadCharacterAssets(): List<CharacterAssetDef> {
        val dir = File(contentRoot, "Characters")
        if (!dir.exists()) return emptyList()
        return dir.walkTopDown()
            .filter { it.isFile && it.name.endsWith(".achar.json") }
            .mapNotNull { runCatching { CharacterStudioSerializers.characterAssetFromJson(it.readText()) }.getOrNull() }
            .distinctBy { it.id }
            .toList()
    }

    fun saveSkeletonAsset(skel: SkeletonAssetDef): Boolean = runCatching {
        val dir = File(contentRoot, "Skeletons").apply { mkdirs() }
        File(dir, "${sanitizeName(skel.id)}.askel").writeText(CharacterStudioSerializers.skeletonToJson(skel))
        true
    }.getOrDefault(false)

    fun loadSkeletonAssets(): List<SkeletonAssetDef> {
        val dir = File(contentRoot, "Skeletons")
        if (!dir.exists()) return listOf(SkeletonAssetDef.defaultHumanoid12())
        val loaded = dir.listFiles { f -> f.isFile && f.extension.equals("askel", true) }
            ?.mapNotNull { runCatching { CharacterStudioSerializers.skeletonFromJson(it.readText()) }.getOrNull() }
            .orEmpty()
        return if (loaded.any { it.id == "Skel_Humanoid12" }) loaded
        else listOf(SkeletonAssetDef.defaultHumanoid12()) + loaded
    }

    fun saveAnimBlueprint(bp: AnimBlueprintDef): Boolean = runCatching {
        val dir = File(contentRoot, "AnimationBlueprints").apply { mkdirs() }
        File(dir, "${sanitizeName(bp.id)}.aabp").writeText(CharacterStudioSerializers.animBlueprintToJson(bp))
        true
    }.getOrDefault(false)

    fun loadAnimBlueprints(): List<AnimBlueprintDef> {
        val dir = File(contentRoot, "AnimationBlueprints")
        if (!dir.exists()) return listOf(AnimBlueprintDef.defaultHumanoid())
        val loaded = dir.listFiles { f -> f.isFile && f.extension.equals("aabp", true) }
            ?.mapNotNull { runCatching { CharacterStudioSerializers.animBlueprintFromJson(it.readText()) }.getOrNull() }
            .orEmpty()
        return if (loaded.any { it.id == "ABP_Humanoid_Default" }) loaded
        else listOf(AnimBlueprintDef.defaultHumanoid()) + loaded
    }

    fun saveRetargetConfig(cfg: RetargetConfigDef): Boolean = runCatching {
        val dir = File(contentRoot, "RetargetConfigs").apply { mkdirs() }
        File(dir, "${sanitizeName(cfg.id)}.aretarget").writeText(CharacterStudioSerializers.retargetConfigToJson(cfg))
        true
    }.getOrDefault(false)

    fun loadRetargetConfigs(): List<RetargetConfigDef> {
        val dir = File(contentRoot, "RetargetConfigs")
        if (!dir.exists()) return emptyList()
        return dir.listFiles { f -> f.isFile && f.extension.equals("aretarget", true) }
            ?.mapNotNull { runCatching { CharacterStudioSerializers.retargetConfigFromJson(it.readText()) }.getOrNull() }
            .orEmpty()
    }

    fun appendSavedLogLine(line: String) {
        runCatching {
            val logsDir = File(savedRoot, "Logs").apply { mkdirs() }
            File(logsDir, "asta_editor.log").appendText(line + "\n")
        }
    }

    fun importFileToCurrentFolder(uri: Uri, displayName: String, targetFolder: String): File? {
        val folder = resolveFolder(targetFolder).apply { mkdirs() }
        val safeName = sanitizeName(displayName).ifEmpty { "imported_asset_${System.currentTimeMillis()}" }
        val dst = File(folder, safeName)
        val result = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                dst.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            dst
        }.getOrNull()
        if (result != null) assetDatabase.rebuildIndex()
        return result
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
        val norm = relativePath.trim('/').replace('\\', '/')
        val candidate = File(projectRoot, norm)
        if (isWithinRoot(candidate) && candidate.exists()) return candidate
        // Legacy fallback resolution between Assets/ and Content/
        if (norm.startsWith("Assets/")) {
            val mapped = norm.removePrefix("Assets/").let { sub ->
                if (sub.startsWith("Scenes/")) "Content/Maps/${sub.removePrefix("Scenes/")}" else "Content/$sub"
            }
            val contentCand = File(projectRoot, mapped)
            if (isWithinRoot(contentCand) && contentCand.exists()) return contentCand
        }
        return if (isWithinRoot(candidate)) candidate else contentRoot
    }

    private fun resolveFolder(relativeFolder: String): File {
        val clean = relativeFolder.trim('/').replace('\\', '/')
        if (clean.isEmpty()) return contentRoot
        if (clean == "Assets") return assetsRoot
        if (clean == "Content") return contentRoot
        val candidate = File(projectRoot, clean)
        return if (isWithinRoot(candidate)) candidate else contentRoot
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
        customClips: List<CustomAnimClipData> = emptyList(),
        entityCustomClipNames: Map<Int, String> = emptyMap(),
        environment: EnvironmentStateUi = EnvironmentStateUi(),
        waterState: WaterStateUi = WaterStateUi(),
        envLighting: EnvironmentLightingUi = EnvironmentLightingUi(),
        worldPartition: WorldPartitionConfigUi = WorldPartitionConfigUi(),
        landscapeEnabled: Boolean = false,
        landscapeCsv: String = "",
        foliageCsv: String = "",
    ): String {
        val root = JSONObject()
        root.put("sceneName", sceneName)
        root.put("version", 10)
        root.put("ambientColor", vecToJson(ambientColor))
        root.put("ambientIntensity", ambientIntensity.toDouble())
        root.put("shadowQuality", shadowQuality.resolution)
        root.put("water", Asta10Serializers.waterToJson(waterState))
        root.put("envLighting", Asta10Serializers.envLightingToJson(envLighting))
        root.put("worldPartition", Asta10Serializers.worldPartitionToJson(worldPartition))
        root.put("landscapeEnabled", landscapeEnabled)
        if (landscapeCsv.isNotBlank()) root.put("landscapeCsv", landscapeCsv)
        if (foliageCsv.isNotBlank()) root.put("foliageCsv", foliageCsv)
        root.put(
            "skyAtmosphere",
            JSONObject()
                .put("zenithColor", vecToJson(environment.sky.zenithColor))
                .put("horizonColor", vecToJson(environment.sky.horizonColor))
                .put("rayleighScatter", environment.sky.rayleighScatter.toDouble())
                .put("mieScatter", environment.sky.mieScatter.toDouble())
                .put("sunDiscSize", environment.sky.sunDiscSize.toDouble())
                .put("sunGlowIntensity", environment.sky.sunGlowIntensity.toDouble())
        )
        root.put(
            "volumetricCloud",
            JSONObject()
                .put("coverage", environment.clouds.coverage.toDouble())
                .put("density", environment.clouds.density.toDouble())
                .put("altitude", environment.clouds.altitude.toDouble())
                .put("cloudScale", environment.clouds.cloudScale.toDouble())
                .put("windSpeed", environment.clouds.windSpeed.toDouble())
        )
        root.put(
            "exponentialHeightFog",
            JSONObject()
                .put("fogColor", vecToJson(environment.fog.fogColor))
                .put("density", environment.fog.density.toDouble())
                .put("startDistance", environment.fog.startDistance.toDouble())
                .put("horizonFalloff", environment.fog.horizonFalloff.toDouble())
        )

        val clipArr = JSONArray()
        customClips.forEach { c ->
            val kfArr = JSONArray()
            c.keyframes.forEach { kf ->
                kfArr.put(
                    JSONObject()
                        .put("timeSec", kf.timeSec.toDouble())
                        .put("interp", kf.interp.nativeValue)
                        .put("position", vecToJson(kf.position))
                        .put("rotation", vecToJson(kf.rotation))
                        .put("scale", vecToJson(kf.scale))
                )
            }
            clipArr.put(
                JSONObject()
                    .put("name", c.name)
                    .put("durationSec", c.durationSec.toDouble())
                    .put("loop", c.loop)
                    .put("keyframes", kfArr)
            )
        }
        root.put("customClips", clipArr)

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
                    .put("alpha", m.alpha.toDouble())
                    .put("alphaCutoff", m.alphaCutoff.toDouble())
                    .put("doubleSided", m.doubleSided)
            )
        }
        root.put("materials", matArr)

        val entArr = JSONArray()
        entities.forEach { e ->
            val obj = JSONObject()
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
                .put("physicsEnabled", e.physicsEnabled)
                .put("mass", e.mass.toDouble())
                .put("density", e.density.toDouble())
                .put("gravityEnabled", e.gravityEnabled)
                .put("isStatic", e.isStatic)
                .put("isKinematic", e.isKinematic)
                .put("collisionEnabled", e.collisionEnabled)
                .put("collisionShape", e.collisionShape.nativeValue)
                .put("vehicleEnabled", e.vehicleEnabled)
                .put("vehicleMass", e.vehicleMass.toDouble())
                .put("engineForce", e.engineForce.toDouble())
                .put("brakeForce", e.brakeForce.toDouble())
                .put("maxSteerAngleDeg", e.maxSteerAngleDeg.toDouble())
                .put("maxSpeedKmh", e.maxSpeedKmh.toDouble())
                .put("gearCount", e.gearCount)
                .put("wheelRadius", e.wheelRadius.toDouble())
                .put("suspensionStrength", e.suspensionStrength.toDouble())
                .put("suspensionDamping", e.suspensionDamping.toDouble())
                .put("animEnabled", e.animEnabled)
                .put("animSkeletonId", e.animSkeletonId)
                .put("animClipId", e.animClipId)
                .put("animSecondaryClipId", e.animSecondaryClipId)
                .put("animBlendWeight", e.animBlendWeight.toDouble())
                .put("animPlaybackSpeed", e.animPlaybackSpeed.toDouble())
                .put("animTimeSec", e.animTimeSec.toDouble())
                .put("animPlaying", e.animPlaying)
                .put("animLoop", e.animLoop)
                .put("animUseStateMachine", e.animUseStateMachine)
                .put("animStateSpeedParam", e.animStateSpeedParam.toDouble())
                .put("animBindToVehicle", e.animBindToVehicle)
                // v7 Dynamic Components
                .put("hasStaticMeshComponent", e.hasStaticMeshComponent)
                .put("hasLightComponent", e.hasLightComponent)
                .put("lightKind", e.lightKind.nativeValue)
                .put("cameraEnabled", e.cameraEnabled)
                .put("cameraFovDeg", e.cameraFovDeg.toDouble())
                .put("cameraActivePreview", e.cameraActivePreview)
                .put("audioEnabled", e.audioEnabled)
                .put("audioClipPath", e.audioClipPath)
                .put("audioVolume", e.audioVolume.toDouble())
                .put("audioLoop", e.audioLoop)
                .put("audioSpatial3D", e.audioSpatial3D)
                .put("audioMaxDistance", e.audioMaxDistance.toDouble())
                .put("audioPlaying", e.audioPlaying)
                .put("characterEnabled", e.characterEnabled)
                .put("characterMoveSpeed", e.characterMoveSpeed.toDouble())
                .put("characterRunMult", e.characterRunMult.toDouble())
                .put("characterCrouchSpeedMult", e.characterCrouchSpeedMult.toDouble())
                .put("characterJumpVel", e.characterJumpVel.toDouble())
                .put("characterCapsuleRadius", e.characterCapsuleRadius.toDouble())
                .put("characterCapsuleHeight", e.characterCapsuleHeight.toDouble())
                .put("characterCrouchHeight", e.characterCrouchHeight.toDouble())
                .put("characterGravityScale", e.characterGravityScale.toDouble())
                .put("characterFollowCam", e.characterFollowCam)
                .put("characterCameraMode", e.characterCameraMode.nativeValue)
                .put("characterCameraCollision", e.characterCameraCollision)
                .put("characterFollowDistance", e.characterFollowDistance.toDouble())
                .put("characterFollowHeight", e.characterFollowHeight.toDouble())
                // v9 Character Creator & Customization Refs
                .put("characterMeshRef", e.characterMeshRef)
                .put("characterSkeletonRef", e.characterSkeletonRef)
                .put("characterAnimBlueprintRef", e.characterAnimBlueprintRef)
                .put("characterHiddenParts", JSONArray(e.characterHiddenParts.toList()))
                .put("characterAvailableParts", JSONArray(e.characterAvailableParts))
                .put("characterMaterialSlotRefs", JSONObject(e.characterMaterialSlotRefs))
                // v10 ASTA 0.11 Realistic Human Character Customization
                .put("characterBodyType", e.characterBodyType)
                .put("characterClothingRef", e.characterClothingRef)
                .put("characterHairRef", e.characterHairRef)
                .put("characterHeadRef", e.characterHeadRef)
                .put("characterBodyRef", e.characterBodyRef)
                .put("characterMorphTargetNames", JSONArray(e.characterMorphTargetNames))
                .put("characterMorphTargetWeights", JSONObject(e.characterMorphTargetWeights.mapValues { it.value.toDouble() }))
                .put("characterRootMotion", e.characterRootMotion)
                .put("characterLodLevel", e.characterLodLevel)
                .put("characterThumbnailPath", e.characterThumbnailPath)
                .put("movementEnabled", e.movementEnabled)
                .put("movementLinearSpeed", e.movementLinearSpeed.toDouble())
                .put("movementRotateY", e.movementRotateY.toDouble())
                .put("locked", e.locked)
                .put("mobility", e.effectiveMobility().name)
                .put("meshAssetRef", e.meshAssetRef)
                .put("meshPartRole", e.meshPartRole)
                .put("isImportedAsset", e.isImportedAsset)
            entityCustomClipNames[e.id]?.let { clipName ->
                obj.put("animCustomClipName", clipName)
            }
            entArr.put(obj)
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
        val customClips: List<CustomAnimClipData> = emptyList(),
        val entityCustomClipNames: Map<Int, String> = emptyMap(),
        val schemaVersion: Int = 10,
        val environment: EnvironmentStateUi = EnvironmentStateUi(),
        val waterState: WaterStateUi = WaterStateUi(),
        val envLighting: EnvironmentLightingUi = EnvironmentLightingUi(),
        val worldPartition: WorldPartitionConfigUi = WorldPartitionConfigUi(),
        val landscapeEnabled: Boolean = false,
        val landscapeCsv: String = "",
        val foliageCsv: String = "",
    )

    fun fromJson(rawJson: String): LoadedScene? {
        return runCatching {
            val root = JSONObject(rawJson)
            val version = root.optInt("version", 2)
            if (version < 1 || version > 10) return@runCatching null
            if (root.has("entities") && root.optJSONArray("entities") == null) return@runCatching null
            val entArrRequired = root.optJSONArray("entities") ?: JSONArray()
            val sceneName = root.optString("sceneName", "LoadedScene").ifBlank { "LoadedScene" }
            val ambientColor = jsonToVec(root.optJSONArray("ambientColor"), Vec3Data(0.58f, 0.72f, 0.90f))
            val ambientIntensity = safeFloat(root.optDouble("ambientIntensity", 0.62), 0.62f).coerceIn(0f, 5f)
            val sqRes = root.optInt("shadowQuality", 1024)
            val shadowQuality = ShadowQuality.entries.firstOrNull { it.resolution == sqRes } ?: ShadowQuality.MEDIUM
            val skyObj = root.optJSONObject("skyAtmosphere")
            val sky = if (skyObj != null) {
                SkyAtmosphereUi(
                    zenithColor = jsonToVec(skyObj.optJSONArray("zenithColor"), Vec3Data(0.13f, 0.35f, 0.74f)),
                    horizonColor = jsonToVec(skyObj.optJSONArray("horizonColor"), Vec3Data(0.48f, 0.67f, 0.89f)),
                    rayleighScatter = skyObj.optDouble("rayleighScatter", 1.0).toFloat(),
                    mieScatter = skyObj.optDouble("mieScatter", 0.95).toFloat(),
                    sunDiscSize = skyObj.optDouble("sunDiscSize", 1.0).toFloat(),
                    sunGlowIntensity = skyObj.optDouble("sunGlowIntensity", 1.35).toFloat(),
                )
            } else SkyAtmosphereUi()
            val cloudObj = root.optJSONObject("volumetricCloud")
            val clouds = if (cloudObj != null) {
                VolumetricCloudUi(
                    coverage = cloudObj.optDouble("coverage", 0.52).toFloat(),
                    density = cloudObj.optDouble("density", 0.92).toFloat(),
                    altitude = cloudObj.optDouble("altitude", 1.80).toFloat(),
                    cloudScale = cloudObj.optDouble("cloudScale", 1.0).toFloat(),
                    windSpeed = cloudObj.optDouble("windSpeed", 0.016).toFloat(),
                )
            } else VolumetricCloudUi()
            val fogObj = root.optJSONObject("exponentialHeightFog")
            val fog = if (fogObj != null) {
                ExponentialHeightFogUi(
                    fogColor = jsonToVec(fogObj.optJSONArray("fogColor"), Vec3Data(0.54f, 0.71f, 0.90f)),
                    density = fogObj.optDouble("density", 0.0022).toFloat(),
                    startDistance = fogObj.optDouble("startDistance", 16.0).toFloat(),
                    horizonFalloff = fogObj.optDouble("horizonFalloff", 0.42).toFloat(),
                )
            } else ExponentialHeightFogUi()
            val environment = EnvironmentStateUi(sky = sky, clouds = clouds, fog = fog)

            val customClips = mutableListOf<CustomAnimClipData>()
            val clipArr = root.optJSONArray("customClips")
            if (clipArr != null) {
                for (i in 0 until clipArr.length()) {
                    val co = clipArr.getJSONObject(i)
                    val kfs = mutableListOf<KeyframeUi>()
                    val kfArr = co.optJSONArray("keyframes")
                    if (kfArr != null) {
                        for (k in 0 until kfArr.length()) {
                            val ko = kfArr.getJSONObject(k)
                            kfs.add(
                                KeyframeUi(
                                    timeSec = ko.optDouble("timeSec", 0.0).toFloat(),
                                    interp = AnimInterpModeUi.fromNative(ko.optInt("interp", 0)),
                                    position = jsonToVec(ko.optJSONArray("position")),
                                    rotation = jsonToVec(ko.optJSONArray("rotation")),
                                    scale = jsonToVec(ko.optJSONArray("scale"), Vec3Data(1f, 1f, 1f)),
                                )
                            )
                        }
                    }
                    customClips.add(
                        CustomAnimClipData(
                            name = co.optString("name", "CustomClip_${i + 1}"),
                            durationSec = co.optDouble("durationSec", 2.0).toFloat(),
                            loop = co.optBoolean("loop", true),
                            keyframes = kfs,
                        )
                    )
                }
            }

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
                            alpha = o.optDouble("alpha", 1.0).toFloat().coerceIn(0.05f, 1f),
                            alphaCutoff = safeFloat(o.optDouble("alphaCutoff", 0.0), 0f).coerceIn(0f, 1f),
                            doubleSided = o.optBoolean("doubleSided", false),
                        )
                    )
                }
            }

            val entities = mutableListOf<SceneEntityUi>()
            val entityCustomClipNames = mutableMapOf<Int, String>()
            for (i in 0 until entArrRequired.length()) {
                val o = entArrRequired.getJSONObject(i)
                val id = o.getInt("id")
                if (id <= 0) return@runCatching null
                val entName = o.getString("name").ifBlank { return@runCatching null }
                val type = EntityType.fromNative(o.optInt("type", 1))
                val customClipName = o.optString("animCustomClipName", "")
                if (customClipName.isNotBlank()) {
                    entityCustomClipNames[id] = customClipName
                }
                val defaultLightKind = when (type) {
                    EntityType.DIRECTIONAL_LIGHT -> LightKindUi.DIRECTIONAL
                    EntityType.SPOT_LIGHT -> LightKindUi.SPOT
                    else -> LightKindUi.POINT
                }
                entities.add(
                    SceneEntityUi(
                        id = id,
                        parentId = o.optInt("parentId", 0),
                        name = entName,
                        type = type,
                        visible = o.optBoolean("visible", true),
                        castShadows = o.optBoolean("castShadows", true),
                        receiveShadows = o.optBoolean("receiveShadows", true),
                        materialId = o.optInt("materialId", 1),
                        autoRotate = o.optBoolean("autoRotate", false),
                        position = jsonToVec(o.optJSONArray("position")),
                        rotation = jsonToVec(o.optJSONArray("rotation")),
                        scale = jsonToVec(o.optJSONArray("scale"), Vec3Data(1f, 1f, 1f)),
                        lightColor = jsonToVec(o.optJSONArray("lightColor"), Vec3Data(1f, 0.96f, 0.9f)),
                        lightIntensity = safeFloat(o.optDouble("lightIntensity", 2.4), 2.4f),
                        lightRange = safeFloat(o.optDouble("lightRange", 10.0), 10f),
                        lightInnerCone = safeFloat(o.optDouble("lightInnerCone", 18.0), 18f),
                        lightOuterCone = safeFloat(o.optDouble("lightOuterCone", 32.0), 32f),
                        lightCastShadows = o.optBoolean("lightCastShadows", true),
                        physicsEnabled = o.optBoolean("physicsEnabled", false),
                        mass = safeFloat(o.optDouble("mass", 1.0), 1f),
                        density = safeFloat(o.optDouble("density", 1.0), 1f),
                        gravityEnabled = o.optBoolean("gravityEnabled", true),
                        isStatic = o.optBoolean("isStatic", false),
                        isKinematic = o.optBoolean("isKinematic", false),
                        collisionEnabled = o.optBoolean("collisionEnabled", true),
                        collisionShape = CollisionShapeUi.fromNative(o.optInt("collisionShape", 0)),
                        vehicleEnabled = o.optBoolean("vehicleEnabled", false),
                        vehicleMass = safeFloat(o.optDouble("vehicleMass", 1250.0), 1250f),
                        engineForce = safeFloat(o.optDouble("engineForce", 5600.0), 5600f),
                        brakeForce = safeFloat(o.optDouble("brakeForce", 8500.0), 8500f),
                        maxSteerAngleDeg = safeFloat(o.optDouble("maxSteerAngleDeg", 32.0), 32f),
                        maxSpeedKmh = safeFloat(o.optDouble("maxSpeedKmh", 120.0), 120f),
                        gearCount = o.optInt("gearCount", 5),
                        wheelRadius = safeFloat(o.optDouble("wheelRadius", 0.36), 0.36f),
                        suspensionStrength = safeFloat(o.optDouble("suspensionStrength", 28000.0), 28000f),
                        suspensionDamping = safeFloat(o.optDouble("suspensionDamping", 4200.0), 4200f),
                        animEnabled = o.optBoolean("animEnabled", false),
                        animSkeletonId = o.optInt("animSkeletonId", 0),
                        animClipId = o.optInt("animClipId", 0),
                        animSecondaryClipId = o.optInt("animSecondaryClipId", 0),
                        animBlendWeight = safeFloat(o.optDouble("animBlendWeight", 0.0), 0f),
                        animPlaybackSpeed = safeFloat(o.optDouble("animPlaybackSpeed", 1.0), 1f),
                        animTimeSec = safeFloat(o.optDouble("animTimeSec", 0.0), 0f),
                        animPlaying = o.optBoolean("animPlaying", false),
                        animLoop = o.optBoolean("animLoop", true),
                        animUseStateMachine = o.optBoolean("animUseStateMachine", false),
                        animStateSpeedParam = safeFloat(o.optDouble("animStateSpeedParam", 0.0), 0f),
                        animBindToVehicle = o.optBoolean("animBindToVehicle", false),
                        hasStaticMeshComponent = o.optBoolean("hasStaticMeshComponent", type.isMesh),
                        hasLightComponent = o.optBoolean("hasLightComponent", type.isLight),
                        lightKind = LightKindUi.fromNative(o.optInt("lightKind", defaultLightKind.nativeValue)),
                        cameraEnabled = o.optBoolean("cameraEnabled", false),
                        cameraFovDeg = safeFloat(o.optDouble("cameraFovDeg", 60.0), 60f),
                        cameraActivePreview = o.optBoolean("cameraActivePreview", false),
                        audioEnabled = o.optBoolean("audioEnabled", false),
                        audioClipPath = o.optString("audioClipPath", "Content/Audio/Ambient_Wind.wav"),
                        audioVolume = safeFloat(o.optDouble("audioVolume", 1.0), 1f),
                        audioLoop = o.optBoolean("audioLoop", true),
                        audioSpatial3D = o.optBoolean("audioSpatial3D", true),
                        audioMaxDistance = safeFloat(o.optDouble("audioMaxDistance", 18.0), 18f),
                        audioPlaying = o.optBoolean("audioPlaying", false),
                        characterEnabled = o.optBoolean("characterEnabled", false),
                        characterMoveSpeed = safeFloat(o.optDouble("characterMoveSpeed", 4.4), 4.4f),
                        characterRunMult = safeFloat(o.optDouble("characterRunMult", 1.65), 1.65f),
                        characterCrouchSpeedMult = safeFloat(o.optDouble("characterCrouchSpeedMult", 0.55), 0.55f).coerceIn(0.2f, 0.95f),
                        characterJumpVel = safeFloat(o.optDouble("characterJumpVel", 5.8), 5.8f),
                        characterCapsuleRadius = safeFloat(o.optDouble("characterCapsuleRadius", 0.38), 0.38f).coerceIn(0.15f, 1.2f),
                        characterCapsuleHeight = safeFloat(o.optDouble("characterCapsuleHeight", 1.78), 1.78f).coerceIn(0.9f, 3.0f),
                        characterCrouchHeight = safeFloat(o.optDouble("characterCrouchHeight", 1.05), 1.05f).coerceIn(0.65f, 2.5f),
                        characterGravityScale = safeFloat(o.optDouble("characterGravityScale", 1.0), 1.0f).coerceIn(0.2f, 3.5f),
                        characterFollowCam = o.optBoolean("characterFollowCam", true),
                        characterCameraMode = CharacterCameraModeUi.fromNative(o.optInt("characterCameraMode", CharacterCameraModeUi.THIRD_PERSON.nativeValue)),
                        characterCameraCollision = o.optBoolean("characterCameraCollision", true),
                        characterFollowDistance = safeFloat(o.optDouble("characterFollowDistance", 4.4), 4.4f).coerceIn(1.8f, 12.0f),
                        characterFollowHeight = safeFloat(o.optDouble("characterFollowHeight", 1.75), 1.75f).coerceIn(0.8f, 3.2f),
                        characterMeshRef = o.optString("characterMeshRef", ""),
                        characterSkeletonRef = o.optString("characterSkeletonRef", "Skel_Humanoid12").ifBlank { "Skel_Humanoid12" },
                        characterAnimBlueprintRef = o.optString("characterAnimBlueprintRef", "ABP_Humanoid_Default").ifBlank { "ABP_Humanoid_Default" },
                        characterHiddenParts = buildSet {
                            o.optJSONArray("characterHiddenParts")?.let { arr ->
                                for (idx in 0 until arr.length()) {
                                    val s = arr.optString(idx, "")
                                    if (s.isNotBlank()) add(s)
                                }
                            }
                        },
                        characterAvailableParts = buildList {
                            o.optJSONArray("characterAvailableParts")?.let { arr ->
                                for (idx in 0 until arr.length()) {
                                    val s = arr.optString(idx, "")
                                    if (s.isNotBlank()) add(s)
                                }
                            }
                        },
                        characterMaterialSlotRefs = buildMap {
                            o.optJSONObject("characterMaterialSlotRefs")?.let { mo ->
                                mo.keys().forEach { k -> put(k, mo.optString(k, "")) }
                            }
                        },
                        characterBodyType = o.optString("characterBodyType", "UNSPECIFIED").ifBlank { "UNSPECIFIED" },
                        characterClothingRef = o.optString("characterClothingRef", ""),
                        characterHairRef = o.optString("characterHairRef", ""),
                        characterHeadRef = o.optString("characterHeadRef", ""),
                        characterBodyRef = o.optString("characterBodyRef", ""),
                        characterMorphTargetNames = buildList {
                            o.optJSONArray("characterMorphTargetNames")?.let { arr ->
                                for (idx in 0 until arr.length()) {
                                    val s = arr.optString(idx, "")
                                    if (s.isNotBlank()) add(s)
                                }
                            }
                        },
                        characterMorphTargetWeights = buildMap {
                            o.optJSONObject("characterMorphTargetWeights")?.let { mo ->
                                mo.keys().forEach { k -> put(k, safeFloat(mo.optDouble(k, 0.0), 0f).coerceIn(0f, 1f)) }
                            }
                        },
                        characterRootMotion = o.optBoolean("characterRootMotion", false),
                        characterLodLevel = o.optInt("characterLodLevel", 0).coerceIn(0, 3),
                        characterThumbnailPath = o.optString("characterThumbnailPath", ""),
                        movementEnabled = o.optBoolean("movementEnabled", false),
                        movementLinearSpeed = safeFloat(o.optDouble("movementLinearSpeed", 2.0), 2f),
                        movementRotateY = safeFloat(o.optDouble("movementRotateY", 25.0), 25f),
                        locked = o.optBoolean("locked", false),
                        mobility = ActorMobility.fromName(
                            o.optString("mobility", "").ifBlank {
                                when {
                                    o.optBoolean("isStatic", false) -> "STATIC"
                                    o.optBoolean("isKinematic", false) -> "STATIONARY"
                                    else -> "MOVABLE"
                                }
                            }
                        ),
                        meshAssetRef = o.optString("meshAssetRef", ""),
                        meshPartRole = o.optString("meshPartRole", ""),
                        isImportedAsset = o.optBoolean("isImportedAsset", false),
                    )
                )
            }

            LoadedScene(
                sceneName = sceneName,
                entities = entities,
                materials = materials,
                ambientColor = ambientColor,
                ambientIntensity = ambientIntensity,
                shadowQuality = shadowQuality,
                customClips = customClips,
                entityCustomClipNames = entityCustomClipNames,
                schemaVersion = version,
                environment = environment,
                waterState = Asta10Serializers.waterFromJson(root.optJSONObject("water")),
                envLighting = Asta10Serializers.envLightingFromJson(root.optJSONObject("envLighting")),
                worldPartition = Asta10Serializers.worldPartitionFromJson(root.optJSONObject("worldPartition")),
                landscapeEnabled = root.optBoolean("landscapeEnabled", false),
                landscapeCsv = root.optString("landscapeCsv", ""),
                foliageCsv = root.optString("foliageCsv", ""),
            )
        }.getOrNull()
    }

    private fun safeFloat(value: Double, fallback: Float): Float {
        return if (value.isNaN() || value.isInfinite()) fallback else value.toFloat()
    }
    private fun vecToJson(v: Vec3Data): JSONArray = JSONArray().put(v.x.toDouble()).put(v.y.toDouble()).put(v.z.toDouble())
    private fun jsonToVec(arr: JSONArray?, fallback: Vec3Data = Vec3Data()): Vec3Data {
        if (arr == null || arr.length() < 3) return fallback
        return Vec3Data(
            safeFloat(arr.optDouble(0), fallback.x),
            safeFloat(arr.optDouble(1), fallback.y),
            safeFloat(arr.optDouble(2), fallback.z),
        )
    }
}
