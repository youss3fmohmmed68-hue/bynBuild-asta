package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.BlueprintNodeType
import com.example.engine.EditorDialogType
import com.example.engine.EditorUiState
import com.example.engine.Vec3Data
import com.example.ui.EditorViewModel
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyanBright
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EditorBarBg
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusLive
import com.example.ui.theme.SurfaceChip
import com.example.ui.theme.SurfaceInput
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.UeAddGreen
import com.example.ui.theme.UeContentGridBg
import com.example.ui.theme.UeToolbarBg
import com.example.ui.theme.UeTreeBg

@Composable
fun OutputLogDock(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    modifier: Modifier = Modifier,
) {
    var filterLevel by remember { mutableStateOf("ALL") }
    var searchQuery by remember { mutableStateOf("") }
    var cmdInput by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val filtered = remember(uiState.outputLogs, filterLevel, searchQuery) {
        uiState.outputLogs.filter { entry ->
            val levelOk = filterLevel == "ALL" || entry.level.equals(filterLevel, ignoreCase = true)
            val textOk = searchQuery.isBlank() ||
                entry.message.contains(searchQuery, ignoreCase = true) ||
                entry.source.contains(searchQuery, ignoreCase = true)
            levelOk && textOk
        }
    }

    LaunchedEffect(filtered.size) {
        if (filtered.isNotEmpty()) {
            listState.scrollToItem(filtered.lastIndex)
        }
    }

    Column(modifier = modifier.fillMaxSize().background(SurfaceInput)) {
        // Filter + Search Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .background(UeToolbarBg)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf("ALL", "INFO", "WARN", "ERR", "CMD").forEach { lvl ->
                val active = filterLevel == lvl
                Box(
                    modifier = Modifier
                        .height(16.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (active) CyanPrimary else SurfaceChip)
                        .clickable { filterLevel = lvl }
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = lvl,
                        fontSize = 8.5.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        color = if (active) Color.White else TextSecondary,
                    )
                }
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(17.dp)
                    .background(SurfaceInput, RoundedCornerShape(3.dp))
                    .border(1.dp, BorderSubtle, RoundedCornerShape(3.dp))
                    .padding(horizontal = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Search, null, tint = TextMuted, modifier = Modifier.size(11.dp))
                Spacer(Modifier.width(4.dp))
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    textStyle = TextStyle(color = TextPrimary, fontSize = 9.5.sp),
                    cursorBrush = SolidColor(CyanBright),
                    decorationBox = { inner ->
                        if (searchQuery.isEmpty()) Text("Filter Output Log", color = TextMuted, fontSize = 9.sp)
                        inner()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Box(
                modifier = Modifier
                    .height(16.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(SurfaceChip)
                    .clickable { viewModel.clearLogs() }
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("Clear", fontSize = 8.5.sp, color = TextSecondary)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(BorderHairline))

        // Log Stream
        if (filtered.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("No log messages match the current filter.", fontSize = 10.sp, color = TextMuted)
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                items(filtered, key = { it.id }) { entry ->
                    val lvlColor = when (entry.level.uppercase()) {
                        "ERR", "ERROR" -> StatusDanger
                        "WARN" -> AmberTertiary
                        "CMD" -> CyanBright
                        else -> TextSecondary
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(entry.timestamp, fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = TextMuted)
                        Text(entry.source, fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = lvlColor, fontWeight = FontWeight.SemiBold)
                        Text(entry.message, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace, color = if (entry.level == "ERR") StatusDanger else TextPrimary)
                    }
                }
            }
        }

        // Inline command bar
        Box(Modifier.fillMaxWidth().height(1.dp).background(BorderHairline))
        Row(
            modifier = Modifier.fillMaxWidth().height(21.dp).background(EditorBarBg).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(Icons.Outlined.Terminal, null, tint = CyanBright, modifier = Modifier.size(12.dp))
            BasicTextField(
                value = cmdInput,
                onValueChange = { cmdInput = it },
                singleLine = true,
                textStyle = TextStyle(color = TextPrimary, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace),
                cursorBrush = SolidColor(CyanBright),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = {
                    if (cmdInput.isNotBlank()) {
                        viewModel.executeConsoleCommand(cmdInput)
                        cmdInput = ""
                    }
                }),
                decorationBox = { inner ->
                    if (cmdInput.isEmpty()) Text("Enter Console Command (try: help, stat fps, spawn cube)", color = TextMuted, fontSize = 9.sp)
                    inner()
                },
                modifier = Modifier.weight(1f),
            )
            Text(
                "Run",
                fontSize = 9.sp,
                color = CyanBright,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clickable {
                        if (cmdInput.isNotBlank()) {
                            viewModel.executeConsoleCommand(cmdInput)
                            cmdInput = ""
                        }
                    }
                    .padding(horizontal = 6.dp),
            )
        }
    }
}

@Composable
fun ConsoleDock(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    modifier: Modifier = Modifier,
) {
    var input by remember { mutableStateOf("") }
    var historyIdx by remember { mutableStateOf(-1) }
    val listState = rememberLazyListState()

    LaunchedEffect(uiState.consoleHistory.size) {
        val visibleCount = uiState.consoleHistory.takeLast(80).size
        if (visibleCount > 0) {
            listState.scrollToItem(visibleCount - 1)
        }
    }

    val submitCommand = {
        if (input.isNotBlank()) {
            viewModel.executeConsoleCommand(input)
            input = ""
            historyIdx = -1
        }
    }

    Column(modifier = modifier.fillMaxSize().background(SurfaceInput)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .background(UeToolbarBg)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("Quick:", fontSize = 9.sp, color = TextMuted)
            listOf(
                "help",
                "stat fps",
                "spawn cube",
                "spawn capsule",
                "spawn light",
                "spawn character",
                "spawn vehicle",
                "lighting off",
                "lighting on",
                "saveall",
                "backup",
                "list actors",
                "test character",
                "clear",
            ).forEach { q ->
                Box(
                    modifier = Modifier
                        .height(16.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(SurfaceChip)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(3.dp))
                        .clickable {
                            viewModel.executeConsoleCommand(q)
                            historyIdx = -1
                        }
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(q, fontSize = 8.5.sp, color = CyanBright, fontFamily = FontFamily.Monospace)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(BorderHairline))

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp, vertical = 3.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            items(uiState.consoleHistory.takeLast(80)) { line ->
                val lineColor = when {
                    line.startsWith(">") -> CyanBright
                    line.contains("[ERR]", ignoreCase = true) || line.contains("Unsupported", ignoreCase = true) -> StatusDanger
                    else -> TextPrimary
                }
                Text(
                    text = line,
                    fontSize = 9.5.sp,
                    fontFamily = FontFamily.Monospace,
                    color = lineColor,
                )
            }
        }

        Box(Modifier.fillMaxWidth().height(1.dp).background(BorderHairline))
        Row(
            modifier = Modifier.fillMaxWidth().height(24.dp).background(EditorBarBg).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("Cmd >", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = StatusLive, fontFamily = FontFamily.Monospace)
            Box(
                modifier = Modifier
                    .height(18.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(SurfaceChip)
                    .border(1.dp, BorderSubtle, RoundedCornerShape(3.dp))
                    .clickable(enabled = uiState.consoleCommandHistory.isNotEmpty()) {
                        val hist = uiState.consoleCommandHistory
                        if (hist.isNotEmpty()) {
                            val nextIdx = (historyIdx + 1).coerceAtMost(hist.lastIndex)
                            historyIdx = nextIdx
                            input = hist[hist.lastIndex - nextIdx]
                        }
                    }
                    .padding(horizontal = 5.dp)
                    .testTag("console_history_up"),
                contentAlignment = Alignment.Center,
            ) {
                Text("↑", fontSize = 9.5.sp, color = if (uiState.consoleCommandHistory.isNotEmpty()) TextPrimary else TextMuted)
            }
            Box(
                modifier = Modifier
                    .height(18.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(SurfaceChip)
                    .border(1.dp, BorderSubtle, RoundedCornerShape(3.dp))
                    .clickable(enabled = historyIdx >= 0) {
                        val hist = uiState.consoleCommandHistory
                        if (historyIdx > 0) {
                            historyIdx -= 1
                            input = hist[hist.lastIndex - historyIdx]
                        } else {
                            historyIdx = -1
                            input = ""
                        }
                    }
                    .padding(horizontal = 5.dp)
                    .testTag("console_history_down"),
                contentAlignment = Alignment.Center,
            ) {
                Text("↓", fontSize = 9.5.sp, color = if (historyIdx >= 0) TextPrimary else TextMuted)
            }
            BasicTextField(
                value = input,
                onValueChange = {
                    input = it
                    if (historyIdx != -1) historyIdx = -1
                },
                singleLine = true,
                textStyle = TextStyle(color = TextPrimary, fontSize = 10.sp, fontFamily = FontFamily.Monospace),
                cursorBrush = SolidColor(CyanBright),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { submitCommand() }),
                decorationBox = { inner ->
                    if (input.isEmpty()) Text("Type command & press Enter (↑/↓ history)...", color = TextMuted, fontSize = 9.sp)
                    inner()
                },
                modifier = Modifier.weight(1f).testTag("console_command_input"),
            )
            Box(
                modifier = Modifier
                    .height(17.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(CyanPrimary)
                    .clickable { submitCommand() }
                    .padding(horizontal = 8.dp)
                    .testTag("console_exec_button"),
                contentAlignment = Alignment.Center,
            ) {
                Text("Exec", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

@Composable
fun BlueprintEditorDock(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    modifier: Modifier = Modifier,
) {
    val menuController = LocalEditorMenuController.current
    var addNodeAnchor by remember { mutableStateOf(Rect.Zero) }
    var targetAnchor by remember { mutableStateOf(Rect.Zero) }
    val activeBp = uiState.blueprintAssets.firstOrNull { it.id == uiState.selectedBlueprintId }
        ?: uiState.blueprintAssets.firstOrNull()

    Row(modifier = modifier.fillMaxSize().background(UeContentGridBg)) {
        // Left: Blueprint List
        Column(
            modifier = Modifier
                .width(150.dp)
                .fillMaxHeight()
                .background(UeTreeBg),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().height(22.dp).background(UeToolbarBg).padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Blueprints", fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                Box(
                    modifier = Modifier
                        .height(16.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(UeAddGreen)
                        .clickable {
                            viewModel.createNewBlueprint("BP_Actor_${uiState.blueprintAssets.size + 1}")
                        }
                        .padding(horizontal = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("+ New", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(BorderHairline))
            LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(3.dp)) {
                items(uiState.blueprintAssets, key = { it.id }) { bp ->
                    val sel = bp.id == activeBp?.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(21.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (sel) CyanPrimary else Color.Transparent)
                            .clickable { viewModel.selectBlueprint(bp.id) }
                            .padding(horizontal = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Outlined.Bolt, null, tint = if (sel) Color.White else CyanBright, modifier = Modifier.size(11.dp))
                        Text(bp.name, fontSize = 9.5.sp, color = if (sel) Color.White else TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(BorderHairline))

        // Right: Node Graph Editor
        if (activeBp == null) {
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                Text("Select or create a Blueprint (.abp) asset.", fontSize = 10.sp, color = TextMuted)
            }
        } else {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(24.dp).background(UeToolbarBg).padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(activeBp.name, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    // Target Actor Picker
                    Box(
                        modifier = Modifier
                            .height(17.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(SurfaceInput)
                            .border(1.dp, BorderSubtle, RoundedCornerShape(3.dp))
                            .onGloballyPositioned { targetAnchor = it.boundsInRoot() }
                            .clickable {
                                menuController?.open(
                                    key = "bp_target",
                                    anchor = targetAnchor,
                                    items = uiState.entities.map { e ->
                                        InWindowMenuEntry.Action("${e.name} (${e.type.label})") {
                                            viewModel.assignBlueprintTarget(activeBp.id, e.id, e.name)
                                        }
                                    }.ifEmpty { listOf(InWindowMenuEntry.Action("No actors in scene", enabled = false) {}) },
                                    minWidthDp = 170f,
                                )
                            }
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "Target: ${activeBp.targetEntityName.ifBlank { "Auto" }} ▾",
                            fontSize = 8.5.sp,
                            color = TextSecondary,
                        )
                    }
                    // Add Node
                    Box(
                        modifier = Modifier
                            .height(17.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(SurfaceChip)
                            .border(1.dp, BorderSubtle, RoundedCornerShape(3.dp))
                            .onGloballyPositioned { addNodeAnchor = it.boundsInRoot() }
                            .clickable {
                                menuController?.open(
                                    key = "bp_add_node",
                                    anchor = addNodeAnchor,
                                    items = BlueprintNodeType.entries.map { nt ->
                                        InWindowMenuEntry.Action(nt.label) {
                                            viewModel.addBlueprintNode(activeBp.id, nt)
                                        }
                                    },
                                    minWidthDp = 160f,
                                )
                            }
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("+ Node", fontSize = 8.5.sp, color = CyanBright, fontWeight = FontWeight.SemiBold)
                    }
                    // Compile Blueprint (real typed BlueprintCompiler)
                    val compileRes = uiState.lastBlueprintCompileResult
                    val compileColor = when {
                        compileRes == null -> CyanBright
                        compileRes.success -> StatusLive
                        else -> StatusDanger
                    }
                    Box(
                        modifier = Modifier
                            .height(17.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(SurfaceChip)
                            .border(1.dp, compileColor.copy(alpha = 0.6f), RoundedCornerShape(3.dp))
                            .clickable { viewModel.compileSelectedBlueprint() }
                            .padding(horizontal = 6.dp)
                            .testTag("bp_compile_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Compile", fontSize = 8.5.sp, color = compileColor, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        if (activeBp.enabled) "Active" else "Muted",
                        fontSize = 8.5.sp,
                        color = if (activeBp.enabled) StatusLive else TextMuted,
                        modifier = Modifier
                            .clickable { viewModel.toggleBlueprintEnabled(activeBp.id) }
                            .padding(horizontal = 4.dp),
                    )
                    // Trigger Now
                    Row(
                        modifier = Modifier
                            .height(17.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(UeAddGreen.copy(alpha = 0.2f))
                            .border(1.dp, UeAddGreen, RoundedCornerShape(3.dp))
                            .clickable { viewModel.triggerBlueprint(activeBp.id) }
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Icon(Icons.Outlined.PlayArrow, null, tint = UeAddGreen, modifier = Modifier.size(11.dp))
                        Text("Trigger", fontSize = 8.5.sp, color = UeAddGreen, fontWeight = FontWeight.Bold)
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(BorderHairline))

                // Horizontal graph node lane
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    activeBp.nodes.forEachIndexed { idx, node ->
                        val headerColor = if (node.type.isEvent) Color(0xFF8B1E24) else CyanContainer
                        Column(
                            modifier = Modifier
                                .width(152.dp)
                                .background(Color(0xFF141414), RoundedCornerShape(4.dp))
                                .border(1.dp, if (node.enabled) BorderSubtle else BorderHairline, RoundedCornerShape(4.dp)),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(headerColor, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                    .padding(horizontal = 6.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(node.type.label, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Box(
                                        Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(if (node.enabled) StatusLive else TextMuted)
                                            .clickable { viewModel.toggleBlueprintNode(activeBp.id, node.id) }
                                    )
                                    Icon(
                                        Icons.Outlined.Delete,
                                        null,
                                        tint = Color.White.copy(alpha = 0.7f),
                                        modifier = Modifier.size(12.dp).clickable { viewModel.removeBlueprintNode(activeBp.id, node.id) },
                                    )
                                }
                            }
                            Column(Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Node #${node.id}", fontSize = 8.sp, color = TextMuted)
                                if (node.stringParam.isNotBlank()) {
                                    Text(node.stringParam, fontSize = 8.5.sp, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                } else if (node.type == BlueprintNodeType.ACTION_ROTATE_ACTOR || node.type == BlueprintNodeType.ACTION_MOVE_ACTOR) {
                                    Text("Vec(${node.vecParam.x}, ${node.vecParam.y}, ${node.vecParam.z})", fontSize = 8.5.sp, color = CyanBright)
                                } else if (node.type == BlueprintNodeType.ACTION_PLAY_ANIMATION) {
                                    Text("Clip #${node.floatParam.toInt()}", fontSize = 8.5.sp, color = AmberTertiary)
                                }
                            }
                        }
                        if (idx < activeBp.nodes.lastIndex) {
                            Box(Modifier.width(14.dp).height(2.dp).background(TextSecondary))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MaterialEditorDock(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    onImportTexture: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val mat = uiState.selectedMaterial
    Row(modifier = modifier.fillMaxSize().background(UeContentGridBg)) {
        // Material list
        Column(Modifier.width(136.dp).fillMaxHeight().background(UeTreeBg)) {
            Row(
                modifier = Modifier.fillMaxWidth().height(22.dp).background(UeToolbarBg).padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Materials", fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                Icon(
                    Icons.Outlined.Add,
                    "New Material",
                    tint = UeAddGreen,
                    modifier = Modifier.size(14.dp).clickable { viewModel.openDialog(EditorDialogType.CREATE_MATERIAL) },
                )
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(BorderHairline))
            LazyColumn(Modifier.weight(1f).padding(3.dp)) {
                items(uiState.materials, key = { it.id }) { m ->
                    val sel = m.id == mat?.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(21.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (sel) CyanPrimary else Color.Transparent)
                            .clickable { uiState.selectedEntity?.let { viewModel.assignEntityMaterial(it.id, m.id) } }
                            .padding(horizontal = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            Modifier
                                .size(11.dp)
                                .clip(CircleShape)
                                .background(Color(m.baseColor.x, m.baseColor.y, m.baseColor.z))
                                .border(1.dp, BorderSubtle, CircleShape)
                        )
                        Text(m.name, fontSize = 9.5.sp, color = if (sel) Color.White else TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(BorderHairline))

        if (mat == null) {
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                Text("Create a PBR Material to edit properties.", fontSize = 10.sp, color = TextMuted)
            }
        } else {
            // Sphere Preview
            Box(
                modifier = Modifier.width(110.dp).fillMaxHeight().background(Color(0xFF121212)),
                contentAlignment = Alignment.Center,
            ) {
                val base = Color(mat.baseColor.x, mat.baseColor.y, mat.baseColor.z)
                val highlight = Color(
                    (mat.baseColor.x + (1f - mat.roughness) * 0.6f).coerceIn(0f, 1f),
                    (mat.baseColor.y + (1f - mat.roughness) * 0.6f).coerceIn(0f, 1f),
                    (mat.baseColor.z + (1f - mat.roughness) * 0.6f).coerceIn(0f, 1f),
                )
                Box(
                    Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(Brush.radialGradient(colors = listOf(highlight, base, Color(0xFF0A0A0A))))
                        .border(1.dp, BorderSubtle, CircleShape)
                )
            }
            Box(Modifier.width(1.dp).fillMaxHeight().background(BorderHairline))

            // Controls
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(mat.name, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(3.dp))
                                .background(SurfaceChip)
                                .border(1.dp, BorderSubtle, RoundedCornerShape(3.dp))
                                .clickable { onImportTexture() }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text("Import Map", fontSize = 8.5.sp, color = CyanBright)
                        }
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(3.dp))
                                .background(if (mat.useCheckerPattern) AmberContainer else SurfaceChip)
                                .border(1.dp, BorderSubtle, RoundedCornerShape(3.dp))
                                .clickable { viewModel.updateMaterial(mat.copy(useCheckerPattern = !mat.useCheckerPattern)) }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(if (mat.useCheckerPattern) "Checker ON" else "Checker OFF", fontSize = 8.5.sp, color = if (mat.useCheckerPattern) AmberTertiary else TextSecondary)
                        }
                    }
                }
                MatSlider("Metallic", mat.metallic, 0f..1f) { viewModel.updateMaterial(mat.copy(metallic = it)) }
                MatSlider("Roughness", mat.roughness, 0.04f..1f) { viewModel.updateMaterial(mat.copy(roughness = it)) }
                MatSlider("Opacity", mat.alpha, 0.05f..1f) { viewModel.updateMaterial(mat.copy(alpha = it)) }
                MatSlider("Normal", mat.normalStrength, 0f..2f) { viewModel.updateMaterial(mat.copy(normalStrength = it)) }
                MatSlider("UV Tiling", mat.uvTiling, 0.5f..8f) { viewModel.updateMaterial(mat.copy(uvTiling = it)) }
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Albedo", fontSize = 9.sp, color = TextSecondary, modifier = Modifier.width(54.dp))
                    listOf(
                        Vec3Data(0.22f, 0.56f, 0.82f),
                        Vec3Data(0.78f, 0.82f, 0.88f),
                        Vec3Data(0.94f, 0.72f, 0.28f),
                        Vec3Data(0.86f, 0.30f, 0.32f),
                        Vec3Data(0.18f, 0.76f, 0.56f),
                        Vec3Data(0.62f, 0.38f, 0.88f),
                    ).forEach { col ->
                        Box(
                            Modifier
                                .size(16.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color(col.x, col.y, col.z))
                                .border(1.dp, BorderSubtle, RoundedCornerShape(2.dp))
                                .clickable { viewModel.updateMaterial(mat.copy(baseColor = col)) }
                        )
                    }
                }
            }
        }
    }
}

private val AmberContainer = Color(0xFF3F3005)

@Composable
private fun MatSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Row(Modifier.fillMaxWidth().height(18.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 9.sp, color = TextSecondary, modifier = Modifier.width(56.dp))
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = CyanPrimary, activeTrackColor = CyanPrimary, inactiveTrackColor = BorderSubtle),
            modifier = Modifier.weight(1f),
        )
        Text("%.2f".format(value), fontSize = 8.5.sp, color = TextPrimary, modifier = Modifier.width(30.dp))
    }
}
