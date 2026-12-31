package com.example.engine

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

enum class CharacterStudioMode(val title: String) {
    NONE(""),
    CREATE_CHARACTER("Create Character"),
    CHARACTER_EDITOR("Character Editor"),
    SKELETON_EDITOR("Skeleton Editor"),
    ANIMATION_BLUEPRINT("Animation Blueprint"),
    RETARGET_ANIMATION("Retarget Animation"),
}

enum class CharacterBodyType(val label: String) {
    UNSPECIFIED("Custom / Unspecified"),
    MALE("Male"),
    FEMALE("Female"),
    CUSTOM("Custom"),
}

enum class CharacterPartCategory(val label: String, val folderName: String) {
    FULL_CHARACTER("Full Character", "Characters"),
    BODY("Body", "Characters/Bodies"),
    HEAD("Head", "Characters/Heads"),
    HAIR("Hair", "Characters/Hair"),
    CLOTHING("Clothing", "Characters/Clothing"),
    OTHER("Part", "Characters"),
}

data class SkeletonBoneDef(
    val index: Int,
    val name: String,
    val parentIndex: Int = -1,
    val position: Vec3Data = Vec3Data(),
    val rotationDeg: Vec3Data = Vec3Data(),
    val scale: Vec3Data = Vec3Data(1f, 1f, 1f),
    val hasInverseBindMatrix: Boolean = false,
)

data class SkeletonAssetDef(
    val id: String,
    val name: String,
    val bones: List<SkeletonBoneDef>,
    val sourceFormat: String = "ASTA",
    val hasInverseBindMatrices: Boolean = false,
    val nativeId: Int = 0,
) {
    fun toNativePayload(): String = buildString {
        bones.forEachIndexed { idx, b ->
            if (idx > 0) append(';')
            val safeName = b.name.replace(',', '_').replace(';', '_').replace('|', '_')
            append(
                String.format(
                    Locale.US,
                    "%s,%d,%.4f,%.4f,%.4f,%.2f,%.2f,%.2f,%.3f,%.3f,%.3f",
                    safeName, b.parentIndex,
                    b.position.x, b.position.y, b.position.z,
                    b.rotationDeg.x, b.rotationDeg.y, b.rotationDeg.z,
                    b.scale.x, b.scale.y, b.scale.z,
                )
            )
        }
    }

    companion object {
        fun defaultHumanoid12(): SkeletonAssetDef = SkeletonAssetDef(
            id = "Skel_Humanoid12",
            name = "Skel_Humanoid12",
            sourceFormat = "Built-in",
            hasInverseBindMatrices = true,
            nativeId = 1,
            bones = listOf(
                SkeletonBoneDef(0, "Root", -1, Vec3Data(0f, 0f, 0f), hasInverseBindMatrix = true),
                SkeletonBoneDef(1, "Hips", 0, Vec3Data(0f, 0.92f, 0f), hasInverseBindMatrix = true),
                SkeletonBoneDef(2, "Spine", 1, Vec3Data(0f, 0.28f, 0f), hasInverseBindMatrix = true),
                SkeletonBoneDef(3, "Chest", 2, Vec3Data(0f, 0.26f, 0f), hasInverseBindMatrix = true),
                SkeletonBoneDef(4, "Head", 3, Vec3Data(0f, 0.24f, 0f), hasInverseBindMatrix = true),
                SkeletonBoneDef(5, "Shoulder_L", 3, Vec3Data(0.18f, 0.12f, 0f), hasInverseBindMatrix = true),
                SkeletonBoneDef(6, "Arm_L", 5, Vec3Data(0.24f, -0.22f, 0f), hasInverseBindMatrix = true),
                SkeletonBoneDef(7, "Shoulder_R", 3, Vec3Data(-0.18f, 0.12f, 0f), hasInverseBindMatrix = true),
                SkeletonBoneDef(8, "Arm_R", 7, Vec3Data(-0.24f, -0.22f, 0f), hasInverseBindMatrix = true),
                SkeletonBoneDef(9, "Leg_L", 1, Vec3Data(0.12f, -0.45f, 0f), hasInverseBindMatrix = true),
                SkeletonBoneDef(10, "Leg_R", 1, Vec3Data(-0.12f, -0.45f, 0f), hasInverseBindMatrix = true),
                SkeletonBoneDef(11, "Foot_L", 9, Vec3Data(0f, -0.45f, 0.08f), hasInverseBindMatrix = true),
            ),
        )
    }
}

data class BoneTransformOverrideUi(
    val boneIndex: Int,
    val posOffset: Vec3Data = Vec3Data(),
    val rotOffsetDeg: Vec3Data = Vec3Data(),
    val scaleMul: Vec3Data = Vec3Data(1f, 1f, 1f),
)

data class CharacterAssetDef(
    val id: String,
    val name: String,
    val meshRef: String = "Content/Characters/Char_Humanoid12.achar",
    val skeletonRef: String = "Skel_Humanoid12",
    val animBlueprintRef: String = "ABP_Humanoid_Default",
    val defaultClipName: String = "Clip_Idle",
    val materialSlotRefs: Map<String, String> = emptyMap(),
    val hiddenMeshParts: Set<String> = emptySet(),
    val availableMeshParts: List<String> = emptyList(),
    val scale: Vec3Data = Vec3Data(1f, 1f, 1f),
    val location: Vec3Data = Vec3Data(0f, 0.25f, 2f),
    val rotationDeg: Vec3Data = Vec3Data(),
    val walkSpeed: Float = 4.4f,
    val runMult: Float = 1.65f,
    val crouchSpeedMult: Float = 0.55f,
    val jumpVelocity: Float = 5.8f,
    val gravityScale: Float = 1.0f,
    val cameraMode: CharacterCameraModeUi = CharacterCameraModeUi.THIRD_PERSON,
    val boneCount: Int = 12,
    val sourceFormat: String = "Built-in",
    // ASTA 0.11 Realistic Human Character System
    val bodyType: CharacterBodyType = CharacterBodyType.UNSPECIFIED,
    val partCategory: CharacterPartCategory = CharacterPartCategory.FULL_CHARACTER,
    val clothingRef: String = "",
    val hairRef: String = "",
    val headRef: String = "",
    val bodyRef: String = "",
    val morphTargetNames: List<String> = emptyList(),
    val morphTargetWeights: Map<String, Float> = emptyMap(),
    val rootMotionEnabled: Boolean = false,
    val lodLevel: Int = 0,
    val thumbnailPath: String = "",
    val isImportedAsset: Boolean = false,
)

enum class AnimCondParam(val label: String) {
    SPEED("Speed"),
    IS_GROUNDED("IsGrounded"),
    IS_JUMPING("IsJumping"),
    IS_CROUCHING("IsCrouching"),
}

enum class AnimCondOp(val symbol: String) {
    GT(">"),
    GTE(">="),
    LT("<"),
    LTE("<="),
    EQ("=="),
}

data class AnimStateNodeDef(
    val id: String,
    val name: String,
    val clipName: String = "",
    val isDefault: Boolean = false,
    val posX: Float = 0.2f,
    val posY: Float = 0.2f,
    val speedScale: Float = 1.0f,
    val loop: Boolean = true,
)

data class AnimTransitionDef(
    val id: String,
    val fromStateId: String,
    val toStateId: String,
    val param: AnimCondParam = AnimCondParam.SPEED,
    val op: AnimCondOp = AnimCondOp.GTE,
    val threshold: Float = 0.45f,
    val blendDurationSec: Float = 0.22f,
) {
    fun summary(): String = when (param) {
        AnimCondParam.SPEED -> "Speed ${op.symbol} ${String.format(Locale.US, "%.2f", threshold)}"
        AnimCondParam.IS_GROUNDED -> "Grounded == ${threshold >= 0.5f}"
        AnimCondParam.IS_JUMPING -> "Jumping == ${threshold >= 0.5f}"
        AnimCondParam.IS_CROUCHING -> "Crouching == ${threshold >= 0.5f}"
    }
}

data class AnimBlueprintDef(
    val id: String,
    val name: String,
    val defaultStateId: String = "state_idle",
    val states: List<AnimStateNodeDef> = emptyList(),
    val transitions: List<AnimTransitionDef> = emptyList(),
    val walkSpeedThreshold: Float = 0.45f,
    val runSpeedThreshold: Float = 4.2f,
    val transitionDurationSec: Float = 0.25f,
    val allowJump: Boolean = true,
    val allowCrouch: Boolean = true,
) {
    fun resolvedRuntimeWalkThreshold(): Float {
        val t = transitions.firstOrNull {
            it.param == AnimCondParam.SPEED &&
                (it.toStateId.contains("walk", true) || it.toStateId == "state_walk")
        }
        return (t?.threshold ?: walkSpeedThreshold).coerceIn(0.1f, 8.0f)
    }

    fun resolvedRuntimeRunThreshold(): Float {
        val walk = resolvedRuntimeWalkThreshold()
        val t = transitions.firstOrNull {
            it.param == AnimCondParam.SPEED &&
                (it.toStateId.contains("run", true) || it.toStateId == "state_run")
        }
        return (t?.threshold ?: runSpeedThreshold).coerceAtLeast(walk + 0.5f).coerceIn(0.8f, 15.0f)
    }

    fun defaultStateNativeIndex(): Int = when {
        defaultStateId.contains("walk", true) -> 1
        defaultStateId.contains("run", true) -> 2
        defaultStateId.contains("jump", true) -> 3
        defaultStateId.contains("crouch", true) -> 4
        else -> 0
    }

    companion object {
        fun defaultHumanoid(): AnimBlueprintDef = AnimBlueprintDef(
            id = "ABP_Humanoid_Default",
            name = "ABP_Humanoid_Default",
            defaultStateId = "state_idle",
            states = listOf(
                AnimStateNodeDef("state_idle", "Idle", "Clip_Idle", isDefault = true, posX = 0.14f, posY = 0.42f, loop = true),
                AnimStateNodeDef("state_walk", "Walk", "Clip_Walk", posX = 0.42f, posY = 0.20f, loop = true),
                AnimStateNodeDef("state_run", "Run", "Clip_Run", posX = 0.72f, posY = 0.20f, loop = true),
                AnimStateNodeDef("state_jump", "Jump", "Clip_ActionJump", posX = 0.72f, posY = 0.68f, loop = false),
                AnimStateNodeDef("state_crouch", "Crouch", "", posX = 0.42f, posY = 0.68f, loop = true),
            ),
            transitions = listOf(
                AnimTransitionDef("tr_idle_walk", "state_idle", "state_walk", AnimCondParam.SPEED, AnimCondOp.GTE, 0.45f, 0.20f),
                AnimTransitionDef("tr_walk_idle", "state_walk", "state_idle", AnimCondParam.SPEED, AnimCondOp.LT, 0.40f, 0.20f),
                AnimTransitionDef("tr_walk_run", "state_walk", "state_run", AnimCondParam.SPEED, AnimCondOp.GTE, 4.20f, 0.18f),
                AnimTransitionDef("tr_run_walk", "state_run", "state_walk", AnimCondParam.SPEED, AnimCondOp.LT, 3.80f, 0.22f),
                AnimTransitionDef("tr_any_jump", "state_idle", "state_jump", AnimCondParam.IS_JUMPING, AnimCondOp.EQ, 1f, 0.12f),
                AnimTransitionDef("tr_jump_idle", "state_jump", "state_idle", AnimCondParam.IS_GROUNDED, AnimCondOp.EQ, 1f, 0.18f),
                AnimTransitionDef("tr_idle_crouch", "state_idle", "state_crouch", AnimCondParam.IS_CROUCHING, AnimCondOp.EQ, 1f, 0.18f),
                AnimTransitionDef("tr_crouch_idle", "state_crouch", "state_idle", AnimCondParam.IS_CROUCHING, AnimCondOp.EQ, 0f, 0.18f),
            ),
        )
    }
}

data class RetargetBoneMapping(
    val sourceBone: String,
    val targetBone: String,
    val exactMatch: Boolean,
)

data class RetargetValidationReport(
    val sourceSkeletonName: String,
    val targetSkeletonName: String,
    val mappings: List<RetargetBoneMapping>,
    val missingTargetBones: List<String>,
    val unmappedSourceBones: List<String>,
    val compatibilityPercent: Int,
    val isCompatible: Boolean,
) {
    fun toNativeMapPayload(): String =
        mappings.filter { it.targetBone.isNotBlank() }
            .joinToString(";") { "${it.sourceBone}=${it.targetBone}" }
}

data class RetargetConfigDef(
    val id: String,
    val name: String,
    val sourceSkeletonName: String,
    val targetSkeletonName: String,
    val clipName: String,
    val mappings: List<RetargetBoneMapping>,
)

object SkeletonRetargetValidator {
    private val aliases = mapOf(
        "hips" to setOf("pelvis", "hip", "root_hips", "mixamorig:hips"),
        "spine" to setOf("spine1", "spine_01", "abdomen", "mixamorig:spine"),
        "chest" to setOf("spine2", "spine_02", "upperchest", "torso", "mixamorig:spine2"),
        "head" to setOf("neck", "skull", "mixamorig:head"),
        "shoulder_l" to setOf("clavicle_l", "leftshoulder", "mixamorig:leftshoulder"),
        "arm_l" to setOf("upperarm_l", "leftarm", "mixamorig:leftarm"),
        "shoulder_r" to setOf("clavicle_r", "rightshoulder", "mixamorig:rightshoulder"),
        "arm_r" to setOf("upperarm_r", "rightarm", "mixamorig:rightarm"),
        "leg_l" to setOf("thigh_l", "leftupleg", "mixamorig:leftupleg"),
        "leg_r" to setOf("thigh_r", "rightupleg", "mixamorig:rightupleg"),
        "foot_l" to setOf("leftfoot", "ankle_l", "mixamorig:leftfoot"),
        "foot_r" to setOf("rightfoot", "ankle_r", "mixamorig:rightfoot"),
        "root" to setOf("armature", "origin", "skeleton_root"),
    )

    private fun normalize(name: String): String = name.trim().lowercase(Locale.US)

    fun analyze(source: SkeletonAssetDef, target: SkeletonAssetDef, customOverrides: Map<String, String> = emptyMap()): RetargetValidationReport {
        if (source.bones.isEmpty() || target.bones.isEmpty()) {
            return RetargetValidationReport(
                sourceSkeletonName = source.name,
                targetSkeletonName = target.name,
                mappings = emptyList(),
                missingTargetBones = target.bones.map { it.name },
                unmappedSourceBones = source.bones.map { it.name },
                compatibilityPercent = 0,
                isCompatible = false,
            )
        }
        val targetByNorm = target.bones.associateBy { normalize(it.name) }
        val mappings = mutableListOf<RetargetBoneMapping>()
        val usedTargets = mutableSetOf<String>()
        val unmappedSource = mutableListOf<String>()

        source.bones.forEach { sb ->
            val explicit = customOverrides[sb.name]
            if (!explicit.isNullOrBlank() && target.bones.any { it.name == explicit }) {
                mappings.add(RetargetBoneMapping(sb.name, explicit, exactMatch = sb.name == explicit))
                usedTargets.add(explicit)
                return@forEach
            }
            val sNorm = normalize(sb.name)
            val exact = targetByNorm[sNorm]
            if (exact != null) {
                mappings.add(RetargetBoneMapping(sb.name, exact.name, exactMatch = true))
                usedTargets.add(exact.name)
                return@forEach
            }
            val aliasCandidates = aliases[sNorm] ?: aliases.entries.firstOrNull { sNorm in it.value }?.let { it.value + it.key }.orEmpty()
            val fuzzy = target.bones.firstOrNull { tb ->
                val tNorm = normalize(tb.name)
                tNorm in aliasCandidates || (aliasCandidates.any { it == sNorm } && tNorm == sNorm)
            }
            if (fuzzy != null && fuzzy.name !in usedTargets) {
                mappings.add(RetargetBoneMapping(sb.name, fuzzy.name, exactMatch = false))
                usedTargets.add(fuzzy.name)
            } else {
                unmappedSource.add(sb.name)
            }
        }
        val missingTargets = target.bones.map { it.name }.filter { it !in usedTargets }
        val pct = ((mappings.size.toFloat() / maxOf(source.bones.size, target.bones.size).toFloat()) * 100f).toInt().coerceIn(0, 100)
        // Honest threshold: never claim compatible if fewer than 50% of bones map
        val compatible = mappings.isNotEmpty() && pct >= 50
        return RetargetValidationReport(
            sourceSkeletonName = source.name,
            targetSkeletonName = target.name,
            mappings = mappings,
            missingTargetBones = missingTargets,
            unmappedSourceBones = unmappedSource,
            compatibilityPercent = pct,
            isCompatible = compatible,
        )
    }
}

object CharacterStudioSerializers {
    private fun vecToJson(v: Vec3Data): JSONArray = JSONArray().put(v.x.toDouble()).put(v.y.toDouble()).put(v.z.toDouble())
    private fun jsonToVec(arr: JSONArray?, fallback: Vec3Data = Vec3Data()): Vec3Data {
        if (arr == null || arr.length() < 3) return fallback
        return Vec3Data(
            arr.optDouble(0, fallback.x.toDouble()).toFloat(),
            arr.optDouble(1, fallback.y.toDouble()).toFloat(),
            arr.optDouble(2, fallback.z.toDouble()).toFloat(),
        )
    }

    fun animBlueprintToJson(bp: AnimBlueprintDef): String {
        val root = JSONObject()
            .put("version", 1)
            .put("id", bp.id)
            .put("name", bp.name)
            .put("defaultStateId", bp.defaultStateId)
            .put("walkSpeedThreshold", bp.walkSpeedThreshold.toDouble())
            .put("runSpeedThreshold", bp.runSpeedThreshold.toDouble())
            .put("transitionDurationSec", bp.transitionDurationSec.toDouble())
            .put("allowJump", bp.allowJump)
            .put("allowCrouch", bp.allowCrouch)
        val statesArr = JSONArray()
        bp.states.forEach { s ->
            statesArr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("name", s.name)
                    .put("clipName", s.clipName)
                    .put("isDefault", s.isDefault)
                    .put("posX", s.posX.toDouble())
                    .put("posY", s.posY.toDouble())
                    .put("speedScale", s.speedScale.toDouble())
                    .put("loop", s.loop)
            )
        }
        root.put("states", statesArr)
        val transArr = JSONArray()
        bp.transitions.forEach { t ->
            transArr.put(
                JSONObject()
                    .put("id", t.id)
                    .put("fromStateId", t.fromStateId)
                    .put("toStateId", t.toStateId)
                    .put("param", t.param.name)
                    .put("op", t.op.name)
                    .put("threshold", t.threshold.toDouble())
                    .put("blendDurationSec", t.blendDurationSec.toDouble())
            )
        }
        root.put("transitions", transArr)
        return root.toString(2)
    }

    fun animBlueprintFromJson(raw: String): AnimBlueprintDef? = runCatching {
        val root = JSONObject(raw)
        val states = mutableListOf<AnimStateNodeDef>()
        val sArr = root.optJSONArray("states") ?: JSONArray()
        for (i in 0 until sArr.length()) {
            val o = sArr.getJSONObject(i)
            states.add(
                AnimStateNodeDef(
                    id = o.optString("id", "state_$i"),
                    name = o.optString("name", "State_$i"),
                    clipName = o.optString("clipName", ""),
                    isDefault = o.optBoolean("isDefault", false),
                    posX = o.optDouble("posX", 0.2).toFloat().coerceIn(0.02f, 0.92f),
                    posY = o.optDouble("posY", 0.2).toFloat().coerceIn(0.02f, 0.92f),
                    speedScale = o.optDouble("speedScale", 1.0).toFloat().coerceIn(0.1f, 4.0f),
                    loop = o.optBoolean("loop", true),
                )
            )
        }
        val transitions = mutableListOf<AnimTransitionDef>()
        val tArr = root.optJSONArray("transitions") ?: JSONArray()
        for (i in 0 until tArr.length()) {
            val o = tArr.getJSONObject(i)
            val param = AnimCondParam.entries.firstOrNull { it.name == o.optString("param") } ?: AnimCondParam.SPEED
            val op = AnimCondOp.entries.firstOrNull { it.name == o.optString("op") } ?: AnimCondOp.GTE
            transitions.add(
                AnimTransitionDef(
                    id = o.optString("id", "tr_$i"),
                    fromStateId = o.optString("fromStateId", ""),
                    toStateId = o.optString("toStateId", ""),
                    param = param,
                    op = op,
                    threshold = o.optDouble("threshold", 0.45).toFloat(),
                    blendDurationSec = o.optDouble("blendDurationSec", 0.22).toFloat().coerceIn(0.05f, 2.0f),
                )
            )
        }
        AnimBlueprintDef(
            id = root.optString("id", "ABP_Custom"),
            name = root.optString("name", "ABP_Custom"),
            defaultStateId = root.optString("defaultStateId", states.firstOrNull()?.id ?: "state_idle"),
            states = states,
            transitions = transitions,
            walkSpeedThreshold = root.optDouble("walkSpeedThreshold", 0.45).toFloat().coerceIn(0.1f, 8f),
            runSpeedThreshold = root.optDouble("runSpeedThreshold", 4.2).toFloat().coerceIn(0.8f, 15f),
            transitionDurationSec = root.optDouble("transitionDurationSec", 0.25).toFloat().coerceIn(0.05f, 2f),
            allowJump = root.optBoolean("allowJump", true),
            allowCrouch = root.optBoolean("allowCrouch", true),
        )
    }.getOrNull()

    fun skeletonToJson(skel: SkeletonAssetDef): String {
        val root = JSONObject()
            .put("version", 1)
            .put("id", skel.id)
            .put("name", skel.name)
            .put("sourceFormat", skel.sourceFormat)
            .put("hasInverseBindMatrices", skel.hasInverseBindMatrices)
        val bArr = JSONArray()
        skel.bones.forEach { b ->
            bArr.put(
                JSONObject()
                    .put("index", b.index)
                    .put("name", b.name)
                    .put("parentIndex", b.parentIndex)
                    .put("position", vecToJson(b.position))
                    .put("rotationDeg", vecToJson(b.rotationDeg))
                    .put("scale", vecToJson(b.scale))
                    .put("hasIBM", b.hasInverseBindMatrix)
            )
        }
        root.put("bones", bArr)
        return root.toString(2)
    }

    fun skeletonFromJson(raw: String): SkeletonAssetDef? = runCatching {
        val root = JSONObject(raw)
        val bArr = root.optJSONArray("bones") ?: return@runCatching null
        val bones = mutableListOf<SkeletonBoneDef>()
        for (i in 0 until bArr.length()) {
            val o = bArr.getJSONObject(i)
            bones.add(
                SkeletonBoneDef(
                    index = o.optInt("index", i),
                    name = o.optString("name", "Bone_$i"),
                    parentIndex = o.optInt("parentIndex", -1),
                    position = jsonToVec(o.optJSONArray("position")),
                    rotationDeg = jsonToVec(o.optJSONArray("rotationDeg")),
                    scale = jsonToVec(o.optJSONArray("scale"), Vec3Data(1f, 1f, 1f)),
                    hasInverseBindMatrix = o.optBoolean("hasIBM", false),
                )
            )
        }
        if (bones.isEmpty()) return@runCatching null
        SkeletonAssetDef(
            id = root.optString("id", "Skel_Custom"),
            name = root.optString("name", "Skel_Custom"),
            bones = bones,
            sourceFormat = root.optString("sourceFormat", "ASTA"),
            hasInverseBindMatrices = root.optBoolean("hasInverseBindMatrices", false),
        )
    }.getOrNull()

    fun characterAssetToJson(def: CharacterAssetDef): String {
        val root = JSONObject()
            .put("version", 1)
            .put("id", def.id)
            .put("name", def.name)
            .put("meshRef", def.meshRef)
            .put("skeletonRef", def.skeletonRef)
            .put("animBlueprintRef", def.animBlueprintRef)
            .put("defaultClipName", def.defaultClipName)
            .put("scale", vecToJson(def.scale))
            .put("location", vecToJson(def.location))
            .put("rotationDeg", vecToJson(def.rotationDeg))
            .put("walkSpeed", def.walkSpeed.toDouble())
            .put("runMult", def.runMult.toDouble())
            .put("crouchSpeedMult", def.crouchSpeedMult.toDouble())
            .put("jumpVelocity", def.jumpVelocity.toDouble())
            .put("gravityScale", def.gravityScale.toDouble())
            .put("cameraMode", def.cameraMode.nativeValue)
            .put("boneCount", def.boneCount)
            .put("sourceFormat", def.sourceFormat)
            .put("bodyType", def.bodyType.name)
            .put("partCategory", def.partCategory.name)
            .put("clothingRef", def.clothingRef)
            .put("hairRef", def.hairRef)
            .put("headRef", def.headRef)
            .put("bodyRef", def.bodyRef)
            .put("rootMotionEnabled", def.rootMotionEnabled)
            .put("lodLevel", def.lodLevel)
            .put("thumbnailPath", def.thumbnailPath)
            .put("isImportedAsset", def.isImportedAsset)
        val matsObj = JSONObject()
        def.materialSlotRefs.forEach { (k, v) -> matsObj.put(k, v) }
        root.put("materialSlotRefs", matsObj)
        val hiddenArr = JSONArray()
        def.hiddenMeshParts.forEach { hiddenArr.put(it) }
        root.put("hiddenMeshParts", hiddenArr)
        val availArr = JSONArray()
        def.availableMeshParts.forEach { availArr.put(it) }
        root.put("availableMeshParts", availArr)
        val morphNamesArr = JSONArray()
        def.morphTargetNames.forEach { morphNamesArr.put(it) }
        root.put("morphTargetNames", morphNamesArr)
        val morphWeightsObj = JSONObject()
        def.morphTargetWeights.forEach { (k, v) -> morphWeightsObj.put(k, v.toDouble()) }
        root.put("morphTargetWeights", morphWeightsObj)
        return root.toString(2)
    }

    fun characterAssetFromJson(raw: String): CharacterAssetDef? = runCatching {
        val root = JSONObject(raw)
        val mats = mutableMapOf<String, String>()
        root.optJSONObject("materialSlotRefs")?.let { o ->
            o.keys().forEach { k -> mats[k] = o.optString(k, "") }
        }
        val hidden = mutableSetOf<String>()
        root.optJSONArray("hiddenMeshParts")?.let { arr ->
            for (i in 0 until arr.length()) hidden.add(arr.optString(i, ""))
        }
        val avail = mutableListOf<String>()
        root.optJSONArray("availableMeshParts")?.let { arr ->
            for (i in 0 until arr.length()) avail.add(arr.optString(i, ""))
        }
        CharacterAssetDef(
            id = root.optString("id", "Char_Custom"),
            name = root.optString("name", "Char_Custom"),
            meshRef = root.optString("meshRef", ""),
            skeletonRef = root.optString("skeletonRef", "Skel_Humanoid12"),
            animBlueprintRef = root.optString("animBlueprintRef", "ABP_Humanoid_Default"),
            defaultClipName = root.optString("defaultClipName", "Clip_Idle"),
            materialSlotRefs = mats,
            hiddenMeshParts = hidden.filter { it.isNotBlank() }.toSet(),
            availableMeshParts = avail.filter { it.isNotBlank() },
            scale = jsonToVec(root.optJSONArray("scale"), Vec3Data(1f, 1f, 1f)),
            location = jsonToVec(root.optJSONArray("location"), Vec3Data(0f, 0.25f, 2f)),
            rotationDeg = jsonToVec(root.optJSONArray("rotationDeg")),
            walkSpeed = root.optDouble("walkSpeed", 4.4).toFloat(),
            runMult = root.optDouble("runMult", 1.65).toFloat(),
            crouchSpeedMult = root.optDouble("crouchSpeedMult", 0.55).toFloat(),
            jumpVelocity = root.optDouble("jumpVelocity", 5.8).toFloat(),
            gravityScale = root.optDouble("gravityScale", 1.0).toFloat(),
            cameraMode = CharacterCameraModeUi.fromNative(root.optInt("cameraMode", 0)),
            boneCount = root.optInt("boneCount", 12),
            sourceFormat = root.optString("sourceFormat", "ASTA"),
            bodyType = runCatching { CharacterBodyType.valueOf(root.optString("bodyType", "UNSPECIFIED")) }.getOrDefault(CharacterBodyType.UNSPECIFIED),
            partCategory = runCatching { CharacterPartCategory.valueOf(root.optString("partCategory", "FULL_CHARACTER")) }.getOrDefault(CharacterPartCategory.FULL_CHARACTER),
            clothingRef = root.optString("clothingRef", ""),
            hairRef = root.optString("hairRef", ""),
            headRef = root.optString("headRef", ""),
            bodyRef = root.optString("bodyRef", ""),
            morphTargetNames = buildList {
                root.optJSONArray("morphTargetNames")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val s = arr.optString(i, "")
                        if (s.isNotBlank()) add(s)
                    }
                }
            },
            morphTargetWeights = buildMap {
                root.optJSONObject("morphTargetWeights")?.let { o ->
                    o.keys().forEach { k -> put(k, o.optDouble(k, 0.0).toFloat().coerceIn(0f, 1f)) }
                }
            },
            rootMotionEnabled = root.optBoolean("rootMotionEnabled", false),
            lodLevel = root.optInt("lodLevel", 0).coerceIn(0, 3),
            thumbnailPath = root.optString("thumbnailPath", ""),
            isImportedAsset = root.optBoolean("isImportedAsset", false),
        )
    }.getOrNull()

    fun retargetConfigToJson(cfg: RetargetConfigDef): String {
        val root = JSONObject()
            .put("version", 1)
            .put("id", cfg.id)
            .put("name", cfg.name)
            .put("sourceSkeletonName", cfg.sourceSkeletonName)
            .put("targetSkeletonName", cfg.targetSkeletonName)
            .put("clipName", cfg.clipName)
        val arr = JSONArray()
        cfg.mappings.forEach { m ->
            arr.put(
                JSONObject()
                    .put("sourceBone", m.sourceBone)
                    .put("targetBone", m.targetBone)
                    .put("exactMatch", m.exactMatch)
            )
        }
        root.put("mappings", arr)
        return root.toString(2)
    }

    fun retargetConfigFromJson(raw: String): RetargetConfigDef? = runCatching {
        val root = JSONObject(raw)
        val arr = root.optJSONArray("mappings") ?: JSONArray()
        val mappings = mutableListOf<RetargetBoneMapping>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            mappings.add(
                RetargetBoneMapping(
                    sourceBone = o.optString("sourceBone", ""),
                    targetBone = o.optString("targetBone", ""),
                    exactMatch = o.optBoolean("exactMatch", false),
                )
            )
        }
        RetargetConfigDef(
            id = root.optString("id", "RT_Custom"),
            name = root.optString("name", "RT_Custom"),
            sourceSkeletonName = root.optString("sourceSkeletonName", ""),
            targetSkeletonName = root.optString("targetSkeletonName", ""),
            clipName = root.optString("clipName", ""),
            mappings = mappings.filter { it.sourceBone.isNotBlank() },
        )
    }.getOrNull()
}
