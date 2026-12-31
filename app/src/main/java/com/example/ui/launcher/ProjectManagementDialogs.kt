package com.example.ui.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.ProjectItem
import com.example.engine.TargetPlatformOption
import java.io.File

@Composable
private fun darkFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = EpicGold,
    unfocusedBorderColor = Color(0xFF3A3A3A),
    focusedLabelColor = EpicGold,
    unfocusedLabelColor = EpicTextSecondary,
    focusedTextColor = EpicTextPrimary,
    unfocusedTextColor = EpicTextPrimary,
    cursorColor = EpicGold,
)

@Composable
fun OpenProjectDialog(
    projects: List<ProjectItem>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    onOpen: (ProjectItem) -> Unit,
    onImportClicked: () -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(projects, query) {
        if (query.isBlank()) projects
        else projects.filter {
            it.name.contains(query, ignoreCase = true) ||
                it.templateType.contains(query, ignoreCase = true) ||
                it.path.contains(query, ignoreCase = true)
        }
    }
    val active = filtered.firstOrNull { it.id == selectedId } ?: filtered.firstOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1E1E1E),
        title = { Text("Open Project", color = EpicTextPrimary, fontWeight = FontWeight.Bold, fontSize = 19.sp) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search existing projects...", color = EpicTextMuted) },
                    leadingIcon = { Icon(Icons.Outlined.Search, null, tint = EpicTextSecondary) },
                    singleLine = true,
                    colors = darkFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("open_project_search"),
                )

                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .background(Color(0xFF151515), RoundedCornerShape(6.dp))
                            .border(1.dp, EpicDivider, RoundedCornerShape(6.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (projects.isEmpty()) "No projects created yet. Create or import a project." else "No matching projects.",
                            color = EpicTextSecondary,
                            fontSize = 13.sp,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(filtered, key = { it.id }) { proj ->
                            val isSelected = active?.id == proj.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (isSelected) Color(0xFF2D2716) else Color(0xFF252525))
                                    .border(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) EpicGold else EpicDivider,
                                        shape = RoundedCornerShape(6.dp),
                                    )
                                    .clickable { onSelect(proj.id) }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                TemplatePreviewArtwork(
                                    previewKey = proj.thumbnailName,
                                    contentDescription = proj.name,
                                    modifier = Modifier
                                        .size(width = 72.dp, height = 44.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(proj.name, color = EpicTextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${proj.templateType} · ${proj.engineVersion}", color = EpicTextSecondary, fontSize = 11.5.sp, maxLines = 1)
                                    Text(compactProjectLocation(proj.path), color = EpicTextMuted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onImportClicked,
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier.height(48.dp).testTag("open_dialog_import_button"),
                ) {
                    Icon(Icons.Outlined.UploadFile, null, tint = EpicTextPrimary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import", color = EpicTextPrimary)
                }
                Button(
                    onClick = { active?.let(onOpen) },
                    enabled = active != null,
                    colors = ButtonDefaults.buttonColors(containerColor = EpicGold),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier.height(48.dp).testTag("open_dialog_open_button"),
                ) {
                    Icon(Icons.Outlined.FolderOpen, null, tint = Color(0xFF141414), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open", color = Color(0xFF141414), fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("Cancel", color = EpicTextSecondary)
            }
        },
    )
}

@Composable
fun ProjectSettingsEditorDialog(
    project: ProjectItem,
    onSave: (ProjectItem) -> String?,
    onDismiss: () -> Unit,
) {
    var name by remember(project.id) { mutableStateOf(project.name) }
    var projectVersion by remember(project.id) { mutableStateOf(project.projectVersion) }
    var engineVersion by remember(project.id) { mutableStateOf(project.engineVersion) }
    var defaultMap by remember(project.id) { mutableStateOf(project.defaultMap) }
    var targetPlatform by remember(project.id) { mutableStateOf(project.targetPlatform) }
    var description by remember(project.id) { mutableStateOf(project.description) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var platformMenuOpen by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1E1E1E),
        title = {
            Text("Project Settings", color = EpicTextPrimary, fontWeight = FontWeight.Bold, fontSize = 19.sp)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorText = null },
                    label = { Text("Project Name") },
                    singleLine = true,
                    colors = darkFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("project_settings_name_input"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = projectVersion,
                        onValueChange = { projectVersion = it },
                        label = { Text("Project Version") },
                        singleLine = true,
                        colors = darkFieldColors(),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = engineVersion,
                        onValueChange = { engineVersion = it },
                        label = { Text("Engine Version") },
                        singleLine = true,
                        colors = darkFieldColors(),
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = project.path,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Project Directory") },
                    singleLine = true,
                    colors = darkFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = defaultMap,
                        onValueChange = { defaultMap = it },
                        label = { Text("Default Map") },
                        singleLine = true,
                        colors = darkFieldColors(),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = "OpenGL ES 3.0",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Rendering Backend") },
                        singleLine = true,
                        colors = darkFieldColors(),
                        modifier = Modifier.weight(1f),
                    )
                }
                Box {
                    OutlinedTextField(
                        value = targetPlatform,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Target Platform") },
                        singleLine = true,
                        colors = darkFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { platformMenuOpen = true },
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clickable { platformMenuOpen = true }
                    )
                    DropdownMenu(
                        expanded = platformMenuOpen,
                        onDismissRequest = { platformMenuOpen = false },
                        modifier = Modifier.background(Color(0xFF262626)),
                    ) {
                        TargetPlatformOption.entries.forEach { opt ->
                            DropdownMenuItem(
                                text = { Text(opt.label, color = EpicTextPrimary) },
                                onClick = {
                                    targetPlatform = opt.label
                                    platformMenuOpen = false
                                },
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Project Description") },
                    minLines = 2,
                    maxLines = 4,
                    colors = darkFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (errorText != null) {
                    Text(errorText.orEmpty(), color = Color(0xFFEF5350), fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = name.trim()
                    if (cleanName.isEmpty()) {
                        errorText = "Project name cannot be empty."
                        return@Button
                    }
                    val err = onSave(
                        project.copy(
                            name = cleanName,
                            projectVersion = projectVersion.trim().ifBlank { "1.0.0" },
                            engineVersion = engineVersion.trim().ifBlank { project.engineVersion },
                            defaultMap = defaultMap.trim().ifBlank { "MainLevel" },
                            renderingBackend = "OpenGL ES 3.0",
                            targetPlatform = targetPlatform,
                            description = description.trim(),
                        )
                    )
                    if (err != null) errorText = err
                },
                colors = ButtonDefaults.buttonColors(containerColor = EpicGold),
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.height(48.dp).testTag("project_settings_save_button"),
            ) {
                Text("Save Settings", color = Color(0xFF141414), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("Cancel", color = EpicTextSecondary)
            }
        },
    )
}

@Composable
fun RenameProjectDialog(
    project: ProjectItem,
    onRename: (String) -> String?,
    onDismiss: () -> Unit,
) {
    var name by remember(project.id) { mutableStateOf(project.name) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1E1E1E),
        title = { Text("Rename Project", color = EpicTextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text("New Project Name") },
                    singleLine = true,
                    isError = error != null,
                    colors = darkFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("rename_project_input"),
                )
                error?.let { Text(it, color = Color(0xFFEF5350), fontSize = 12.sp) }
            }
        },
        confirmButton = {
            Button(
                onClick = { error = onRename(name) },
                colors = ButtonDefaults.buttonColors(containerColor = EpicGold),
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.height(48.dp).testTag("rename_project_confirm"),
            ) {
                Text("Rename", color = Color(0xFF141414), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("Cancel", color = EpicTextSecondary)
            }
        },
    )
}

@Composable
fun DuplicateProjectDialog(
    project: ProjectItem,
    onDuplicate: (String) -> String?,
    onDismiss: () -> Unit,
) {
    var name by remember(project.id) { mutableStateOf("${project.name}_Copy") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1E1E1E),
        title = { Text("Duplicate Project", color = EpicTextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Create an independent copy of '${project.name}' with its own Project.astaproj and AssetRegistry.", color = EpicTextSecondary, fontSize = 13.sp)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text("Duplicate Name") },
                    singleLine = true,
                    isError = error != null,
                    colors = darkFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("duplicate_project_input"),
                )
                error?.let { Text(it, color = Color(0xFFEF5350), fontSize = 12.sp) }
            }
        },
        confirmButton = {
            Button(
                onClick = { error = onDuplicate(name) },
                colors = ButtonDefaults.buttonColors(containerColor = EpicGold),
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.height(48.dp).testTag("duplicate_project_confirm"),
            ) {
                Text("Duplicate", color = Color(0xFF141414), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("Cancel", color = EpicTextSecondary)
            }
        },
    )
}

@Composable
fun ShowInFolderDialog(
    project: ProjectItem,
    treeEntries: List<String>,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1E1E1E),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.FolderOpen, null, tint = EpicGold)
                Text(project.name, color = EpicTextPrimary, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = Color(0xFF141414),
                    modifier = Modifier.fillMaxWidth().border(1.dp, EpicDivider, RoundedCornerShape(4.dp)),
                ) {
                    Text(
                        text = project.path,
                        color = EpicGold,
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(10.dp),
                    )
                }
                if (treeEntries.isEmpty()) {
                    Text("No folder contents found at this path (legacy or missing directory).", color = EpicTextSecondary, fontSize = 12.5.sp)
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .background(Color(0xFF141414), RoundedCornerShape(4.dp))
                            .border(1.dp, EpicDivider, RoundedCornerShape(4.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(treeEntries) { entry ->
                            val isDir = entry.endsWith("/")
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = if (isDir) Icons.Outlined.Folder else Icons.Outlined.InsertDriveFile,
                                    contentDescription = null,
                                    tint = if (isDir) EpicGold else EpicTextSecondary,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = entry,
                                    color = if (isDir) EpicTextPrimary else EpicTextSecondary,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = EpicGold),
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.height(48.dp),
            ) {
                Text("Close", color = Color(0xFF141414), fontWeight = FontWeight.Bold)
            }
        },
    )
}

@Composable
fun FolderBrowserDialog(
    initialPath: String,
    managedRootPath: String,
    onSelectFolder: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val rootFile = remember(managedRootPath) { File(managedRootPath.ifBlank { initialPath }) }
    var currentDir by remember(initialPath) {
        val f = File(initialPath)
        mutableStateOf(if (f.exists() && f.isDirectory) f else rootFile.also { it.mkdirs() })
    }
    var newFolderName by remember { mutableStateOf("") }
    var folderError by remember { mutableStateOf<String?>(null) }

    val subfolders = remember(currentDir, folderError) {
        currentDir.listFiles()
            ?.filter { it.isDirectory && !it.name.startsWith(".") }
            ?.sortedBy { it.name.lowercase() }
            .orEmpty()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1E1E1E),
        title = { Text("Choose Project Location", color = EpicTextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = currentDir.path,
                    color = EpicGold,
                    fontSize = 11.5.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val parent = currentDir.parentFile
                    val canGoUp = parent != null && parent.canonicalPath.startsWith(rootFile.parentFile?.canonicalPath ?: rootFile.canonicalPath)
                    OutlinedButton(
                        onClick = { if (canGoUp && parent != null) currentDir = parent },
                        enabled = canGoUp,
                        shape = RoundedCornerShape(4.dp),
                        modifier = Modifier.height(48.dp),
                    ) {
                        Text("Up Folder", color = if (canGoUp) EpicTextPrimary else EpicTextMuted)
                    }
                    OutlinedButton(
                        onClick = { currentDir = rootFile.also { it.mkdirs() } },
                        shape = RoundedCornerShape(4.dp),
                        modifier = Modifier.height(48.dp),
                    ) {
                        Text("ASTAProjects", color = EpicTextPrimary)
                    }
                }
                HorizontalDivider(color = EpicDivider)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 100.dp, max = 180.dp)
                        .background(Color(0xFF141414), RoundedCornerShape(4.dp))
                        .border(1.dp, EpicDivider, RoundedCornerShape(4.dp))
                        .padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (subfolders.isEmpty()) {
                        item {
                            Text("No subfolders here yet. You can create one below or use this directory.", color = EpicTextMuted, fontSize = 12.sp, modifier = Modifier.padding(8.dp))
                        }
                    } else {
                        items(subfolders) { dir ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable { currentDir = dir }
                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Outlined.Folder, null, tint = EpicGold, modifier = Modifier.size(18.dp))
                                Text(dir.name, color = EpicTextPrimary, fontSize = 13.sp)
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = newFolderName,
                        onValueChange = { newFolderName = it; folderError = null },
                        placeholder = { Text("New folder name...", color = EpicTextMuted, fontSize = 12.sp) },
                        singleLine = true,
                        colors = darkFieldColors(),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(
                        onClick = {
                            val clean = newFolderName.trim().replace(Regex("[/\\\\:*?\"<>|]"), "")
                            if (clean.isEmpty()) {
                                folderError = "Enter a valid folder name."
                            } else {
                                val next = File(currentDir, clean)
                                if (next.mkdirs() || next.exists()) {
                                    currentDir = next
                                    newFolderName = ""
                                } else {
                                    folderError = "Failed to create folder."
                                }
                            }
                        },
                        shape = RoundedCornerShape(4.dp),
                        modifier = Modifier.height(48.dp),
                    ) {
                        Icon(Icons.Outlined.CreateNewFolder, null, tint = EpicGold, modifier = Modifier.size(18.dp))
                    }
                }
                folderError?.let { Text(it, color = Color(0xFFEF5350), fontSize = 11.5.sp) }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSelectFolder(currentDir.path) },
                colors = ButtonDefaults.buttonColors(containerColor = EpicGold),
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.height(48.dp).testTag("folder_browser_select_button"),
            ) {
                Text("Select Folder", color = Color(0xFF141414), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("Cancel", color = EpicTextSecondary)
            }
        },
    )
}

@Composable
fun ProjectDeleteConfirmDialog(
    project: ProjectItem,
    deleteFromDisk: Boolean,
    onToggleDeleteFromDisk: (Boolean) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1E1E1E),
        titleContentColor = Color.White,
        textContentColor = EpicTextSecondary,
        title = { Text("Delete Project?", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Are you sure you want to remove '${project.name}' from ASTA ENGINE?")
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .clickable { onToggleDeleteFromDisk(!deleteFromDisk) }
                        .padding(vertical = 4.dp),
                ) {
                    Checkbox(
                        checked = deleteFromDisk,
                        onCheckedChange = onToggleDeleteFromDisk,
                        colors = CheckboxDefaults.colors(checkedColor = Color(0xFFE53935)),
                    )
                    Text(
                        "Also delete project directory from device storage",
                        color = EpicTextPrimary,
                        fontSize = 13.sp,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE53935)),
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.height(48.dp).testTag("delete_project_confirm_button"),
            ) {
                Text("Delete", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("Cancel", color = EpicTextSecondary)
            }
        },
    )
}
