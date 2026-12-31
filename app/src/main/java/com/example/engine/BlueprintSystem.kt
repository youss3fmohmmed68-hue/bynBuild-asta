package com.example.engine

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class BlueprintPinType(val label: String) {
    EXEC("Exec"),
    FLOAT("Float"),
    BOOL("Bool"),
    VEC3("Vector3"),
    STRING("String"),
    ACTOR("Actor");

    companion object {
        fun fromName(name: String): BlueprintPinType =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: EXEC
    }
}

enum class BlueprintNodeCategory(val label: String) {
    EVENT("Events"),
    FLOW("Flow Control"),
    MATH("Math"),
    ACTOR("Actor"),
    CHARACTER("Character"),
    ACTION("Legacy Actions"),
}

enum class BlueprintNodeType(
    val label: String,
    val isEvent: Boolean,
    val category: BlueprintNodeCategory = BlueprintNodeCategory.ACTION,
    val outputPinType: BlueprintPinType = BlueprintPinType.EXEC,
    val inputPinType: BlueprintPinType = BlueprintPinType.EXEC,
) {
    // Events (existing 0.9 + new 1.0)
    EVENT_BEGIN_PLAY("Event BeginPlay", true, BlueprintNodeCategory.EVENT, BlueprintPinType.EXEC, BlueprintPinType.EXEC),
    EVENT_ON_TICK("Event Tick", true, BlueprintNodeCategory.EVENT, BlueprintPinType.EXEC, BlueprintPinType.EXEC),
    EVENT_MANUAL_TRIGGER("On Trigger", true, BlueprintNodeCategory.EVENT, BlueprintPinType.EXEC, BlueprintPinType.EXEC),
    EVENT_INPUT_ACTION("Input Action", true, BlueprintNodeCategory.EVENT, BlueprintPinType.EXEC, BlueprintPinType.EXEC),
    EVENT_ON_COLLISION("On Collision", true, BlueprintNodeCategory.EVENT, BlueprintPinType.EXEC, BlueprintPinType.EXEC),
    EVENT_ON_DESTROY("On Destroy", true, BlueprintNodeCategory.EVENT, BlueprintPinType.EXEC, BlueprintPinType.EXEC),

    // Flow Control (1.0)
    FLOW_BRANCH("Branch (If/Else)", false, BlueprintNodeCategory.FLOW, BlueprintPinType.EXEC, BlueprintPinType.BOOL),
    FLOW_SEQUENCE("Sequence", false, BlueprintNodeCategory.FLOW, BlueprintPinType.EXEC, BlueprintPinType.EXEC),
    FLOW_DELAY("Delay", false, BlueprintNodeCategory.FLOW, BlueprintPinType.EXEC, BlueprintPinType.FLOAT),
    FLOW_DO_ONCE("Do Once", false, BlueprintNodeCategory.FLOW, BlueprintPinType.EXEC, BlueprintPinType.EXEC),

    // Math (1.0)
    MATH_ADD("Add (+)", false, BlueprintNodeCategory.MATH, BlueprintPinType.FLOAT, BlueprintPinType.FLOAT),
    MATH_SUBTRACT("Subtract (-)", false, BlueprintNodeCategory.MATH, BlueprintPinType.FLOAT, BlueprintPinType.FLOAT),
    MATH_MULTIPLY("Multiply (*)", false, BlueprintNodeCategory.MATH, BlueprintPinType.FLOAT, BlueprintPinType.FLOAT),
    MATH_DIVIDE("Divide (/)", false, BlueprintNodeCategory.MATH, BlueprintPinType.FLOAT, BlueprintPinType.FLOAT),
    MATH_CLAMP("Clamp", false, BlueprintNodeCategory.MATH, BlueprintPinType.FLOAT, BlueprintPinType.FLOAT),

    // Actor (1.0)
    ACTOR_SPAWN("Spawn Actor", false, BlueprintNodeCategory.ACTOR, BlueprintPinType.ACTOR, BlueprintPinType.EXEC),
    ACTOR_DESTROY("Destroy Actor", false, BlueprintNodeCategory.ACTOR, BlueprintPinType.EXEC, BlueprintPinType.ACTOR),
    ACTOR_SET_LOCATION("Set Location", false, BlueprintNodeCategory.ACTOR, BlueprintPinType.EXEC, BlueprintPinType.VEC3),
    ACTOR_SET_ROTATION("Set Rotation", false, BlueprintNodeCategory.ACTOR, BlueprintPinType.EXEC, BlueprintPinType.VEC3),
    ACTOR_SET_SCALE("Set Scale", false, BlueprintNodeCategory.ACTOR, BlueprintPinType.EXEC, BlueprintPinType.VEC3),
    ACTOR_GET_LOCATION("Get Location", false, BlueprintNodeCategory.ACTOR, BlueprintPinType.VEC3, BlueprintPinType.ACTOR),

    // Character (1.0)
    CHAR_MOVE("Character Move", false, BlueprintNodeCategory.CHARACTER, BlueprintPinType.EXEC, BlueprintPinType.VEC3),
    CHAR_JUMP("Character Jump", false, BlueprintNodeCategory.CHARACTER, BlueprintPinType.EXEC, BlueprintPinType.EXEC),
    CHAR_SET_SPEED("Set Movement Speed", false, BlueprintNodeCategory.CHARACTER, BlueprintPinType.EXEC, BlueprintPinType.FLOAT),

    // Existing 0.9 Actions (preserved for full backward compatibility)
    ACTION_MOVE_ACTOR("Move Actor", false, BlueprintNodeCategory.ACTION, BlueprintPinType.EXEC, BlueprintPinType.VEC3),
    ACTION_ROTATE_ACTOR("Rotate Actor", false, BlueprintNodeCategory.ACTION, BlueprintPinType.EXEC, BlueprintPinType.VEC3),
    ACTION_SET_VISIBLE("Set Visibility", false, BlueprintNodeCategory.ACTION, BlueprintPinType.EXEC, BlueprintPinType.BOOL),
    ACTION_PLAY_ANIMATION("Play Animation", false, BlueprintNodeCategory.ACTION, BlueprintPinType.EXEC, BlueprintPinType.FLOAT),
    ACTION_APPLY_IMPULSE("Apply Impulse", false, BlueprintNodeCategory.ACTION, BlueprintPinType.EXEC, BlueprintPinType.VEC3),
    ACTION_LOG_MESSAGE("Print String", false, BlueprintNodeCategory.ACTION, BlueprintPinType.EXEC, BlueprintPinType.STRING);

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
    val floatParamB: Float = 0.0f,
    val boolParam: Boolean = true,
    val stringParam: String = "",
    val posX: Float = 0f,
    val posY: Float = 0f,
)

data class BlueprintLinkUi(
    val fromNodeId: Int,
    val toNodeId: Int,
    val pinType: BlueprintPinType = BlueprintPinType.EXEC,
)

data class BlueprintVariableUi(
    val name: String,
    val type: BlueprintPinType = BlueprintPinType.FLOAT,
    val defaultValue: String = "0",
)

data class BlueprintFunctionUi(
    val name: String,
    val entryNodeId: Int = 0,
    val description: String = "",
)

data class BlueprintAssetUi(
    val id: String,
    val name: String,
    val filePath: String,
    val targetEntityName: String = "",
    val targetEntityId: Int = 0,
    val enabled: Boolean = true,
    val nodes: List<BlueprintNodeUi> = emptyList(),
    val links: List<BlueprintLinkUi> = emptyList(),
    val variables: List<BlueprintVariableUi> = emptyList(),
    val functions: List<BlueprintFunctionUi> = emptyList(),
)

data class BlueprintCompileResult(
    val success: Boolean,
    val errors: List<String>,
    val warnings: List<String>,
    val lastMathResult: Float? = null,
)

sealed interface BlueprintActionCommand {
    data class MoveActor(val entityId: Int, val delta: Vec3Data) : BlueprintActionCommand
    data class RotateActor(val entityId: Int, val deltaDeg: Vec3Data) : BlueprintActionCommand
    data class SetVisible(val entityId: Int, val visible: Boolean) : BlueprintActionCommand
    data class PlayAnimation(val entityId: Int, val clipId: Int) : BlueprintActionCommand
    data class ApplyImpulse(val entityId: Int, val impulse: Vec3Data) : BlueprintActionCommand
    data class LogMessage(val source: String, val message: String) : BlueprintActionCommand

    // ASTA 1.0 commands
    data class SpawnActor(val typeName: String, val location: Vec3Data) : BlueprintActionCommand
    data class DestroyActor(val entityId: Int) : BlueprintActionCommand
    data class SetLocation(val entityId: Int, val location: Vec3Data) : BlueprintActionCommand
    data class SetRotation(val entityId: Int, val rotationDeg: Vec3Data) : BlueprintActionCommand
    data class SetScale(val entityId: Int, val scale: Vec3Data) : BlueprintActionCommand
    data class CharacterMove(val entityId: Int, val direction: Vec3Data, val speed: Float) : BlueprintActionCommand
    data class CharacterJump(val entityId: Int) : BlueprintActionCommand
    data class CharacterSetSpeed(val entityId: Int, val speed: Float) : BlueprintActionCommand
    data class DelayMarker(val source: String, val seconds: Float) : BlueprintActionCommand
}

object BlueprintCompiler {
    fun compile(bp: BlueprintAssetUi): BlueprintCompileResult {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (bp.nodes.isEmpty()) {
            warnings.add("Blueprint '${bp.name}' has no nodes.")
            return BlueprintCompileResult(success = true, errors = errors, warnings = warnings)
        }

        val nodeById = bp.nodes.associateBy { it.id }
        val dupNodeIds = bp.nodes.groupBy { it.id }.filter { it.value.size > 1 }.keys
        if (dupNodeIds.isNotEmpty()) {
            errors.add("Duplicate node IDs detected: ${dupNodeIds.joinToString(", ")}")
        }

        val dupVarNames = bp.variables.groupBy { it.name.trim().lowercase() }.filter { it.key.isNotEmpty() && it.value.size > 1 }.keys
        if (dupVarNames.isNotEmpty()) {
            errors.add("Duplicate variable names detected: ${dupVarNames.joinToString(", ")}")
        }

        val eventCount = bp.nodes.count { it.enabled && it.type.isEvent }
        if (eventCount == 0) {
            warnings.add("No enabled Event node found; blueprint will never trigger automatically.")
        }

        // Validate node parameters
        bp.nodes.forEach { n ->
            if (!n.enabled) return@forEach
            if (n.type == BlueprintNodeType.MATH_DIVIDE && n.floatParamB == 0f) {
                errors.add("Node #${n.id} (Divide): division by zero literal (floatParamB == 0).")
            }
            if (n.type == BlueprintNodeType.ACTOR_SET_SCALE &&
                (n.vecParam.x == 0f || n.vecParam.y == 0f || n.vecParam.z == 0f)
            ) {
                warnings.add("Node #${n.id} (Set Scale): zero scale axis will flatten the actor.")
            }
            if (n.type == BlueprintNodeType.FLOW_DELAY && n.floatParam < 0f) {
                errors.add("Node #${n.id} (Delay): negative delay duration (${n.floatParam}s).")
            }
            if (n.type == BlueprintNodeType.CHAR_SET_SPEED && n.floatParam < 0f) {
                errors.add("Node #${n.id} (Set Movement Speed): negative speed (${n.floatParam}).")
            }
        }

        // Validate explicit links & pin type compatibility
        bp.links.forEachIndexed { idx, link ->
            val from = nodeById[link.fromNodeId]
            val to = nodeById[link.toNodeId]
            if (from == null) {
                errors.add("Link #$idx references missing source node #${link.fromNodeId}.")
                return@forEachIndexed
            }
            if (to == null) {
                errors.add("Link #$idx references missing target node #${link.toNodeId}.")
                return@forEachIndexed
            }
            if (link.fromNodeId == link.toNodeId) {
                errors.add("Link #$idx forms an illegal self-loop on node #${link.fromNodeId}.")
            }
            val compatible = link.pinType == BlueprintPinType.EXEC ||
                from.type.outputPinType == to.type.inputPinType ||
                from.type.outputPinType == link.pinType ||
                to.type.inputPinType == BlueprintPinType.EXEC
            if (!compatible) {
                errors.add(
                    "Type mismatch on link #$idx: ${from.type.label} (${from.type.outputPinType.label}) -> " +
                        "${to.type.label} (${to.type.inputPinType.label})."
                )
            }
        }

        return BlueprintCompileResult(
            success = errors.isEmpty(),
            errors = errors,
            warnings = warnings,
        )
    }

    fun evaluateMathNode(node: BlueprintNodeUi): Float = when (node.type) {
        BlueprintNodeType.MATH_ADD -> node.floatParam + node.floatParamB
        BlueprintNodeType.MATH_SUBTRACT -> node.floatParam - node.floatParamB
        BlueprintNodeType.MATH_MULTIPLY -> node.floatParam * node.floatParamB
        BlueprintNodeType.MATH_DIVIDE -> if (node.floatParamB != 0f) node.floatParam / node.floatParamB else 0f
        BlueprintNodeType.MATH_CLAMP -> node.floatParam.coerceIn(
            minOf(node.vecParam.x, node.vecParam.y),
            maxOf(node.vecParam.x, node.vecParam.y),
        )
        else -> node.floatParam
    }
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
                    .put("floatParamB", n.floatParamB.toDouble())
                    .put("boolParam", n.boolParam)
                    .put("stringParam", n.stringParam)
                    .put("posX", n.posX.toDouble())
                    .put("posY", n.posY.toDouble())
            )
        }
        val linksArr = JSONArray()
        bp.links.forEach { l ->
            linksArr.put(
                JSONObject()
                    .put("from", l.fromNodeId)
                    .put("to", l.toNodeId)
                    .put("pinType", l.pinType.name)
            )
        }
        val varsArr = JSONArray()
        bp.variables.forEach { v ->
            varsArr.put(
                JSONObject()
                    .put("name", v.name)
                    .put("type", v.type.name)
                    .put("defaultValue", v.defaultValue)
            )
        }
        val funcsArr = JSONArray()
        bp.functions.forEach { f ->
            funcsArr.put(
                JSONObject()
                    .put("name", f.name)
                    .put("entryNodeId", f.entryNodeId)
                    .put("description", f.description)
            )
        }
        return JSONObject()
            .put("version", 2)
            .put("id", bp.id)
            .put("name", bp.name)
            .put("filePath", bp.filePath)
            .put("targetEntityName", bp.targetEntityName)
            .put("targetEntityId", bp.targetEntityId)
            .put("enabled", bp.enabled)
            .put("nodes", nodesArr)
            .put("links", linksArr)
            .put("variables", varsArr)
            .put("functions", funcsArr)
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
                        floatParamB = no.optDouble("floatParamB", 0.0).toFloat(),
                        boolParam = no.optBoolean("boolParam", true),
                        stringParam = no.optString("stringParam", ""),
                        posX = no.optDouble("posX", 0.0).toFloat(),
                        posY = no.optDouble("posY", 0.0).toFloat(),
                    )
                )
            }
            val linksArr = root.optJSONArray("links") ?: JSONArray()
            val links = mutableListOf<BlueprintLinkUi>()
            for (i in 0 until linksArr.length()) {
                val lo = linksArr.getJSONObject(i)
                links.add(
                    BlueprintLinkUi(
                        fromNodeId = lo.optInt("from", 0),
                        toNodeId = lo.optInt("to", 0),
                        pinType = BlueprintPinType.fromName(lo.optString("pinType", BlueprintPinType.EXEC.name)),
                    )
                )
            }
            val varsArr = root.optJSONArray("variables") ?: JSONArray()
            val vars = mutableListOf<BlueprintVariableUi>()
            for (i in 0 until varsArr.length()) {
                val vo = varsArr.getJSONObject(i)
                vars.add(
                    BlueprintVariableUi(
                        name = vo.optString("name", "Var$i"),
                        type = BlueprintPinType.fromName(vo.optString("type", BlueprintPinType.FLOAT.name)),
                        defaultValue = vo.optString("defaultValue", "0"),
                    )
                )
            }
            val funcsArr = root.optJSONArray("functions") ?: JSONArray()
            val funcs = mutableListOf<BlueprintFunctionUi>()
            for (i in 0 until funcsArr.length()) {
                val fo = funcsArr.getJSONObject(i)
                funcs.add(
                    BlueprintFunctionUi(
                        name = fo.optString("name", "Func$i"),
                        entryNodeId = fo.optInt("entryNodeId", 0),
                        description = fo.optString("description", ""),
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
                links = links,
                variables = vars,
                functions = funcs,
            )
        }.getOrNull()
    }
}

object BlueprintRuntime {
    private val doOnceFired = mutableSetOf<String>()

    fun resetRuntimeState() {
        doOnceFired.clear()
    }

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
            var skipRemaining = false
            var lastMathVal: Float? = null

            bp.nodes.filter { it.enabled && !it.type.isEvent }.forEach { node ->
                if (skipRemaining) return@forEach
                when (node.type) {
                    BlueprintNodeType.FLOW_BRANCH -> {
                        if (!node.boolParam) {
                            skipRemaining = true
                        }
                    }
                    BlueprintNodeType.FLOW_DO_ONCE -> {
                        val key = "${bp.id}:${node.id}"
                        if (!doOnceFired.add(key)) {
                            skipRemaining = true
                        }
                    }
                    BlueprintNodeType.FLOW_DELAY -> {
                        commands.add(BlueprintActionCommand.DelayMarker(bp.name, node.floatParam.coerceAtLeast(0f)))
                    }
                    BlueprintNodeType.FLOW_SEQUENCE -> Unit
                    BlueprintNodeType.MATH_ADD,
                    BlueprintNodeType.MATH_SUBTRACT,
                    BlueprintNodeType.MATH_MULTIPLY,
                    BlueprintNodeType.MATH_DIVIDE,
                    BlueprintNodeType.MATH_CLAMP,
                    -> {
                        lastMathVal = BlueprintCompiler.evaluateMathNode(node)
                    }
                    BlueprintNodeType.ACTOR_SPAWN -> {
                        commands.add(BlueprintActionCommand.SpawnActor(node.stringParam.ifBlank { "CUBE" }, node.vecParam))
                    }
                    BlueprintNodeType.ACTOR_DESTROY -> target?.let {
                        commands.add(BlueprintActionCommand.DestroyActor(it.id))
                    }
                    BlueprintNodeType.ACTOR_SET_LOCATION -> target?.let {
                        commands.add(BlueprintActionCommand.SetLocation(it.id, node.vecParam))
                    }
                    BlueprintNodeType.ACTOR_SET_ROTATION -> target?.let {
                        commands.add(BlueprintActionCommand.SetRotation(it.id, node.vecParam))
                    }
                    BlueprintNodeType.ACTOR_SET_SCALE -> target?.let {
                        commands.add(BlueprintActionCommand.SetScale(it.id, node.vecParam))
                    }
                    BlueprintNodeType.ACTOR_GET_LOCATION -> target?.let {
                        commands.add(
                            BlueprintActionCommand.LogMessage(
                                bp.name,
                                "Location(${it.name}) = (%.2f, %.2f, %.2f)".format(it.position.x, it.position.y, it.position.z)
                            )
                        )
                    }
                    BlueprintNodeType.CHAR_MOVE -> target?.let {
                        commands.add(BlueprintActionCommand.CharacterMove(it.id, node.vecParam, (lastMathVal ?: node.floatParam).coerceAtLeast(0f)))
                    }
                    BlueprintNodeType.CHAR_JUMP -> target?.let {
                        commands.add(BlueprintActionCommand.CharacterJump(it.id))
                    }
                    BlueprintNodeType.CHAR_SET_SPEED -> target?.let {
                        commands.add(BlueprintActionCommand.CharacterSetSpeed(it.id, (lastMathVal ?: node.floatParam).coerceAtLeast(0f)))
                    }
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
                        val mathSuffix = if (lastMathVal != null) " [math=%.2f]".format(lastMathVal) else ""
                        val msg = (node.stringParam.ifBlank { "${bp.name} executed ${eventFilter.label}" }) + mathSuffix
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
            variables = listOf(
                BlueprintVariableUi("SpinSpeed", BlueprintPinType.FLOAT, "36.0"),
            ),
            nodes = listOf(
                BlueprintNodeUi(1, BlueprintNodeType.EVENT_BEGIN_PLAY, stringParam = "Start turntable"),
                BlueprintNodeUi(2, BlueprintNodeType.EVENT_ON_TICK),
                BlueprintNodeUi(3, BlueprintNodeType.ACTION_ROTATE_ACTOR, vecParam = Vec3Data(0f, 36f, 0f)),
                BlueprintNodeUi(4, BlueprintNodeType.ACTION_LOG_MESSAGE, stringParam = "BP_HeroTurntable tick active"),
            ),
            links = listOf(
                BlueprintLinkUi(2, 3, BlueprintPinType.EXEC),
                BlueprintLinkUi(3, 4, BlueprintPinType.EXEC),
            ),
        ),
        BlueprintAssetUi(
            id = "BP_DoorTrigger",
            name = "BP_DoorTrigger",
            filePath = "Content/Blueprints/BP_DoorTrigger.abp",
            targetEntityName = "Door_Hinged",
            enabled = true,
            variables = listOf(
                BlueprintVariableUi("IsOpen", BlueprintPinType.BOOL, "true"),
            ),
            nodes = listOf(
                BlueprintNodeUi(1, BlueprintNodeType.EVENT_MANUAL_TRIGGER),
                BlueprintNodeUi(2, BlueprintNodeType.FLOW_BRANCH, boolParam = true),
                BlueprintNodeUi(3, BlueprintNodeType.ACTION_PLAY_ANIMATION, floatParam = 5f),
                BlueprintNodeUi(4, BlueprintNodeType.ACTION_ROTATE_ACTOR, vecParam = Vec3Data(0f, 75f, 0f)),
                BlueprintNodeUi(5, BlueprintNodeType.ACTION_LOG_MESSAGE, stringParam = "Door Triggered -> Swing 75 deg"),
            ),
            links = listOf(
                BlueprintLinkUi(1, 2, BlueprintPinType.EXEC),
                BlueprintLinkUi(2, 3, BlueprintPinType.EXEC),
                BlueprintLinkUi(3, 4, BlueprintPinType.EXEC),
            ),
        ),
        BlueprintAssetUi(
            id = "BP_CharacterBooster",
            name = "BP_CharacterBooster",
            filePath = "Content/Blueprints/BP_CharacterBooster.abp",
            targetEntityName = "Hero_Character",
            enabled = true,
            variables = listOf(
                BlueprintVariableUi("BoostSpeed", BlueprintPinType.FLOAT, "7.2"),
            ),
            nodes = listOf(
                BlueprintNodeUi(1, BlueprintNodeType.EVENT_MANUAL_TRIGGER),
                BlueprintNodeUi(2, BlueprintNodeType.MATH_MULTIPLY, floatParam = 4.4f, floatParamB = 1.6f),
                BlueprintNodeUi(3, BlueprintNodeType.CHAR_SET_SPEED, floatParam = 7.0f),
                BlueprintNodeUi(4, BlueprintNodeType.CHAR_JUMP),
                BlueprintNodeUi(5, BlueprintNodeType.ACTION_LOG_MESSAGE, stringParam = "Character Jump Boost Triggered"),
            ),
            links = listOf(
                BlueprintLinkUi(1, 2, BlueprintPinType.EXEC),
                BlueprintLinkUi(2, 3, BlueprintPinType.FLOAT),
                BlueprintLinkUi(3, 4, BlueprintPinType.EXEC),
                BlueprintLinkUi(4, 5, BlueprintPinType.EXEC),
            ),
        ),
    )
}
