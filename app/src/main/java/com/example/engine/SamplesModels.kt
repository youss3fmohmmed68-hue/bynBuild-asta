package com.example.engine

enum class SampleCategory(val displayName: String, val badgeCode: String) {
    GAME_SAMPLES("Game Samples", "GAME"),
    ENVIRONMENT_SAMPLES("Environment Samples", "ENV"),
    CHARACTER_SAMPLES("Character Samples", "CHAR"),
    ANIMATION_SAMPLES("Animation Samples", "ANIM"),
    PHYSICS_SAMPLES("Physics Samples", "PHYSICS"),
    VEHICLE_SAMPLES("Vehicle Samples", "VEHICLE"),
    LIGHTING_MATERIALS("Lighting & Materials", "PBR"),
    BLUEPRINT_SAMPLES("Blueprint Samples", "BLUEPRINT"),
}

enum class SampleSceneLoaderType {
    GRAPHICS,
    PHYSICS,
    VEHICLE,
    ANIMATION,
    BLUEPRINT,
}

enum class SampleInstallStatus {
    NOT_DOWNLOADED,
    DOWNLOADING,
    PAUSED,
    VERIFYING,
    DOWNLOADED,
    ERROR,
}

data class SampleDownloadState(
    val sampleId: String,
    val status: SampleInstallStatus = SampleInstallStatus.NOT_DOWNLOADED,
    val progress: Float = 0f,
    val statusMessage: String = "",
    val checksumSha256: String = "",
    val extractedPath: String = "",
    val archiveBytes: Long = 0L,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val localFilePath: String = "",
    val errorMessage: String? = null,
)

data class SampleProjectItem(
    val id: String,
    val name: String,
    val shortDescription: String,
    val fullDescription: String,
    val category: SampleCategory,
    val isFeatured: Boolean = false,
    val sizeMb: Float,
    val requiredEngineVersion: String = CURRENT_ASTA_ENGINE_VERSION,
    val packageVersion: String = "1.0.0",
    val sceneLoaderType: SampleSceneLoaderType,
    val coverImageKey: String,
    val galleryImageKeys: List<String>,
    val systemsUsed: List<String>,
    val sceneTemplateName: String,
    val remoteDownloadUrl: String = "",
    val remoteFileName: String = "",
    val packageNote: String = "Direct HTTPS 3D Asset (Khronos glTF-Sample-Assets · SHA-256 verified)",
)

const val CURRENT_ASTA_ENGINE_VERSION = "0.6.5"

object SampleCompatibility {
    /**
     * Returns true when [requiredVersion] <= [currentEngineVersion] using numeric semver comparison.
     */
    fun isCompatible(
        requiredVersion: String,
        currentEngineVersion: String = CURRENT_ASTA_ENGINE_VERSION,
    ): Boolean {
        val reqParts = parseVersion(requiredVersion)
        val curParts = parseVersion(currentEngineVersion)
        for (i in 0 until 3) {
            if (reqParts[i] < curParts[i]) return true
            if (reqParts[i] > curParts[i]) return false
        }
        return true
    }

    private fun parseVersion(raw: String): IntArray {
        val clean = raw.replace(Regex("[^0-9.]"), "").trim('.')
        val parts = clean.split(".").mapNotNull { it.toIntOrNull() }
        return intArrayOf(
            parts.getOrElse(0) { 0 },
            parts.getOrElse(1) { 0 },
            parts.getOrElse(2) { 0 },
        )
    }
}
