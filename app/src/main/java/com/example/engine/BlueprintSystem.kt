package com.example.engine

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class BlueprintNodeType(val label: String, val isEvent: Boolean) {
    EVENT_BEGIN_PLAY("Event BeginPlay", true),
    EVENT_ON_TICK("Event Tick", true),
    EVENT_MANUAL_TRIGGER("On Trigger", true),
    ACTION_MOVE_ACTOR("Move Actor", false),
    ACTION_ROTATE_ACTOR("Rotate Actor", false),
    ACTION_SET_VISIBLE("Set Visibility", false),
    ACTION_PLAY_ANIMATION("Play Animation", false),
    ACTION_APPLY_IMPULSE("Apply Impulse", false),
    ACTION_LOG_MESSAGE("Print String", false);

    companion object {
        fun fromName(name: String): BlueprintNodeType =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: ACTION_LOG_MESSAGE
    }
}

data class BlueprintNodeUi(
    val id: Int,
    val type: BlueprintNodeType,
    val enabled: Boolean = true,
    val vecParam: Vec3Data = Vec3Data(),
    val floatParam: Float = 1.0f,
    val boolParam: Boolean = true,
    val stringParam: String = "",
)

data class BlueprintAssetUi(
    val id: String,
    val name: String,
    val filePath: String,
    val targetEntityName: String = "",
    val targetEntityId: Int = 0,
    val enabled: Boolean = true,
    val nodes: List<BlueprintNodeUi> = emptyList(),
)

sealed interface BlueprintActionCommand {
    data class MoveActor(val entityId: Int, val delta: Vec3Data) : BlueprintActionCommand
    data class RotateActor(val entityId: Int, val deltaDeg: Vec3Data) : BlueprintActionCommand
    data class SetVisible(val entityId: Int, val visible: Boolean) : BlueprintActionCommand
    data class PlayAnimation(val entityId: Int, val clipId: Int) : BlueprintActionCommand
    data class ApplyImpulse(val entityId: Int, val impulse: Vec3Data) : BlueprintActionCommand
    data class LogMessage(val source: String, val message: String) : BlueprintActionCommand
}

object BlueprintSerializer {
    fun toJson(bp: BlueprintAssetUi): String {
        val nodesArr = JSONArray()
        bp.nodes.forEach { n ->
            nodesArr.put(
                JSONObject()
                    .put("id", n.id)
                    .put("type", n.type.name)
                    .put("enabled", n.enabled)
                    .put("vec", JSONArray().put(n.vecParam.x.toDouble()).put(n.vecParam.y.toDouble()).put(n.vecParam.z.toDouble()))
                    .put("floatParam", n.floatParam.toDouble())
                    .put("boolParam", n.boolParam)
                    .put("stringParam", n.stringParam)
            )
        }
        return JSONObject()
            .put("id", bp.id)
            .put("name", bp.name)
            .put("filePath", bp.filePath)
            .put("targetEntityName", bp.targetEntityName)
            .put("targetEntityId", bp.targetEntityId)
            .put("enabled", bp.enabled)
            .put("nodes", nodesArr)
            .toString(2)
    }

    fun fromJson(raw: String, fallbackPath: String): BlueprintAssetUi? {
        return runCatching {
            val root = JSONObject(raw)
            val id = root.optString("id", File(fallbackPath).nameWithoutExtension)
            val name = root.optString("name", id)
            val nodesArr = root.optJSONArray("nodes") ?: JSONArray()
            val nodes = mutableListOf<BlueprintNodeUi>()
            for (i in 0 until nodesArr.length()) {
                val no = nodesArr.getJSONObject(i)
                val va = no.optJSONArray("vec")
                val vec = if (va != null && va.length() >= 3) {
                    Vec3Data(va.optDouble(0).toFloat(), va.optDouble(1).toFloat(), va.optDouble(2).toFloat())
                } else {
                    Vec3Data()
                }
                nodes.add(
                    BlueprintNodeUi(
                        id = no.optInt("id", i + 1),
                        type = BlueprintNodeType.fromName(no.optString("type", "")),
                        enabled = no.optBoolean("enabled", true),
                        vecParam = vec,
                        floatParam = no.optDouble("floatParam", 1.0).toFloat(),
                        boolParam = no.optBoolean("boolParam", true),
                        stringParam = no.optString("stringParam", ""),
                    )
                )
            }
            BlueprintAssetUi(
                id = id,
                name = name,
                filePath = root.optString("filePath", fallbackPath),
                targetEntityName = root.optString("targetEntityName", ""),
                targetEntityId = root.optInt("targetEntityId", 0),
                enabled = root.optBoolean("enabled", true),
                nodes = nodes,
            )
        }.getOrNull()
    }
}

object BlueprintRuntime {
    fun evaluate(
        blueprints: List<BlueprintAssetUi>,
        entities: List<SceneEntityUi>,
        eventFilter: BlueprintNodeType,
        deltaTimeSec: Float = 0.016f,
        onlyBlueprintId: String? = null,
    ): List<BlueprintActionCommand> {
        val commands = mutableListOf<BlueprintActionCommand>()
        blueprints.forEach { bp ->
            if (!bp.enabled) return@forEach
            if (onlyBlueprintId != null && bp.id != onlyBlueprintId) return@forEach

            val hasMatchingEvent = bp.nodes.any { it.enabled && it.type == eventFilter }
            if (!hasMatchingEvent) return@forEach

            val target = entities.firstOrNull {
                (bp.targetEntityId != 0 && it.id == bp.targetEntityId) ||
                    (bp.targetEntityName.isNotBlank() && it.name.equals(bp.targetEntityName, ignoreCase = true))
            } ?: entities.firstOrNull { it.type.isMesh }

            val scaleDt = if (eventFilter == BlueprintNodeType.EVENT_ON_TICK) deltaTimeSec else 1.0f
            bp.nodes.filter { it.enabled && !it.type.isEvent }.forEach { node ->
                when (node.type) {
                    BlueprintNodeType.ACTION_MOVE_ACTOR -> target?.let {
                        commands.add(
                            BlueprintActionCommand.MoveActor(
                                it.id,
                                Vec3Data(
                                    node.vecParam.x * scaleDt,
                                    node.vecParam.y * scaleDt,
                                    node.vecParam.z * scaleDt,
                                )
                            )
                        )
                    }
                    BlueprintNodeType.ACTION_ROTATE_ACTOR -> target?.let {
                        commands.add(
                            BlueprintActionCommand.RotateActor(
                                it.id,
                                Vec3Data(
                                    node.vecParam.x * scaleDt,
                                    node.vecParam.y * scaleDt,
                                    node.vecParam.z * scaleDt,
                                )
                            )
                        )
                    }
                    BlueprintNodeType.ACTION_SET_VISIBLE -> target?.let {
                        commands.add(BlueprintActionCommand.SetVisible(it.id, node.boolParam))
                    }
                    BlueprintNodeType.ACTION_PLAY_ANIMATION -> target?.let {
                        commands.add(BlueprintActionCommand.PlayAnimation(it.id, node.floatParam.toInt().coerceAtLeast(1)))
                    }
                    BlueprintNodeType.ACTION_APPLY_IMPULSE -> target?.let {
                        commands.add(BlueprintActionCommand.ApplyImpulse(it.id, node.vecParam))
                    }
                    BlueprintNodeType.ACTION_LOG_MESSAGE -> {
                        val msg = node.stringParam.ifBlank { "${bp.name} executed ${eventFilter.label}" }
                        commands.add(BlueprintActionCommand.LogMessage(bp.name, msg))
                    }
                    else -> Unit
                }
            }
        }
        return commands
    }

    fun starterBlueprints(): List<BlueprintAssetUi> = listOf(
        BlueprintAssetUi(
            id = "BP_HeroTurntable",
            name = "BP_HeroTurntable",
            filePath = "Content/Blueprints/BP_HeroTurntable.abp",
            targetEntityName = "ASTA_HeroCube",
            enabled = true,
            nodes = listOf(
                BlueprintNodeUi(1, BlueprintNodeType.EVENT_BEGIN_PLAY, stringParam = "Start turntable"),
                BlueprintNodeUi(2, BlueprintNodeType.EVENT_ON_TICK),
                BlueprintNodeUi(3, BlueprintNodeType.ACTION_ROTATE_ACTOR, vecParam = Vec3Data(0f, 36f, 0f)),
                BlueprintNodeUi(4, BlueprintNodeType.ACTION_LOG_MESSAGE, stringParam = "BP_HeroTurntable tick active"),
            ),
        ),
        BlueprintAssetUi(
            id = "BP_DoorTrigger",
            name = "BP_DoorTrigger",
            filePath = "Content/Blueprints/BP_DoorTrigger.abp",
            targetEntityName = "Door_Hinged",
            enabled = true,
            nodes = listOf(
                BlueprintNodeUi(1, BlueprintNodeType.EVENT_MANUAL_TRIGGER),
                BlueprintNodeUi(2, BlueprintNodeType.ACTION_PLAY_ANIMATION, floatParam = 5f),
                BlueprintNodeUi(3, BlueprintNodeType.ACTION_ROTATE_ACTOR, vecParam = Vec3Data(0f, 75f, 0f)),
                BlueprintNodeUi(4, BlueprintNodeType.ACTION_LOG_MESSAGE, stringParam = "Door Triggered -> Swing 75 deg"),
            ),
        ),
        BlueprintAssetUi(
            id = "BP_CharacterBooster",
            name = "BP_CharacterBooster",
            filePath = "Content/Blueprints/BP_CharacterBooster.abp",
            targetEntityName = "Hero_Character",
            enabled = true,
            nodes = listOf(
                BlueprintNodeUi(1, BlueprintNodeType.EVENT_MANUAL_TRIGGER),
                BlueprintNodeUi(2, BlueprintNodeType.ACTION_PLAY_ANIMATION, floatParam = 4f),
                BlueprintNodeUi(3, BlueprintNodeType.ACTION_MOVE_ACTOR, vecParam = Vec3Data(0f, 0.5f, 1.2f)),
                BlueprintNodeUi(4, BlueprintNodeType.ACTION_LOG_MESSAGE, stringParam = "Character Jump Boost Triggered"),
            ),
        ),
    )
}
