package com.example.ui.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.EditorUiState
import com.example.engine.LauncherTab
import com.example.engine.ProjectItem
import com.example.engine.ProjectSortMode
import com.example.engine.ProjectViewMode
import com.example.engine.SettingsSection
import com.example.ui.EditorViewModel

/**
 * Reusable My Projects management section featuring search, sort, engine version filter,
 * Grid/List view switching, and full card actions (Open, Rename, Duplicate, Show in Folder,
 * Project Settings, Delete with confirmation).
 */
@Composable
fun MyProjectsManagementSection(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    onImportClicked: () -> Unit,
) {
    val searchQuery = uiState.myProjectsSearchQuery
    val sortMode = uiState.myProjectsSortMode
    val versionFilter = uiState.myProjectsVersionFilter
    val viewMode = uiState.myProjectsViewMode

    val availableVersions = remember(uiState.projects) {
        listOf("All") + uiState.projects.map { it.engineVersion.trim() }.filter { it.isNotBlank() }.distinct().sorted()
    }

    val filteredProjects = remember(uiState.projects, searchQuery, sortMode, versionFilter) {
        val base = uiState.projects.filter { p ->
            val matchesQuery = searchQuery.isBlank() ||
                p.name.contains(searchQuery, ignoreCase = true) ||
                p.templateType.contains(searchQuery, ignoreCase = true) ||
                p.path.contains(searchQuery, ignoreCase = true)
            val matchesVersion = versionFilter == "All" || p.engineVersion == versionFilter
            matchesQuery && matchesVersion
        }
        when (sortMode) {
            ProjectSortMode.DATE_NEWEST -> base.sortedByDescending { it.lastModified }
            ProjectSortMode.DATE_OLDEST -> base.sortedBy { it.lastModified }
            ProjectSortMode.NAME_ASC -> base.sortedBy { it.name.lowercase() }
            ProjectSortMode.NAME_DESC -> base.sortedByDescending { it.name.lowercase() }
        }
    }

    var sortMenuOpen by remember { mutableStateOf(false) }
    var versionMenuOpen by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Section Header + Action Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "MY PROJECTS",
                color = EpicTextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.6.sp,
            )
            Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFF282828)) {
                Text(
                    text = "${uiState.projects.size}",
                    color = EpicGold,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            Box(modifier = Modifier.weight(1f).height(1.dp).background(EpicDivider))
            OutlinedButton(
                onClick = { viewModel.openOpenProjectDialog() },
                shape = RoundedCornerShape(4.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier.height(48.dp).testTag("library_open_project_button"),
            ) {
                Icon(Icons.Outlined.FolderOpen, null, tint = EpicTextPrimary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Open Project", color = EpicTextPrimary, fontSize = 12.5.sp)
            }
            OutlinedButton(
                onClick = onImportClicked,
                shape = RoundedCornerShape(4.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier.height(48.dp).testTag("library_import_project_button"),
            ) {
                Icon(Icons.Outlined.UploadFile, null, tint = EpicTextPrimary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Import Project", color = EpicTextPrimary, fontSize = 12.5.sp)
            }
            Button(
                onClick = { viewModel.openProjectBrowser() },
                colors = ButtonDefaults.buttonColors(containerColor = EpicGold),
                shape = RoundedCornerShape(4.dp),
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier.height(48.dp).testTag("library_new_project_button"),
            ) {
                Icon(Icons.Outlined.Add, null, tint = Color(0xFF141414), modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("New Project", color = Color(0xFF141414), fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
            }
        }

        // Toolbar: Search, Sort, Version Filter, Grid/List toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .background(Color(0xFF262626), RoundedCornerShape(4.dp))
                    .border(1.dp, EpicDivider, RoundedCornerShape(4.dp))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Search, null, tint = EpicTextMuted, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { viewModel.setMyProjectsSearchQuery(it) },
                    singleLine = true,
                    textStyle = TextStyle(color = EpicTextPrimary, fontSize = 13.sp),
                    cursorBrush = SolidColor(EpicGold),
                    decorationBox = { inner ->
                        if (searchQuery.isEmpty()) Text("Search Projects...", color = EpicTextMuted, fontSize = 13.sp)
                        inner()
                    },
                    modifier = Modifier.fillMaxWidth().testTag("library_search_projects"),
                )
            }

            // Sort dropdown
            Box {
                OutlinedButton(
                    onClick = { sortMenuOpen = true },
                    shape = RoundedCornerShape(4.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier.height(48.dp).testTag("my_projects_sort_button"),
                ) {
                    Text("Sort: ${sortMode.label}", color = EpicTextPrimary, fontSize = 12.sp)
                    Icon(Icons.Outlined.ArrowDropDown, null, tint = EpicTextSecondary, modifier = Modifier.size(18.dp))
                }
                DropdownMenu(
                    expanded = sortMenuOpen,
                    onDismissRequest = { sortMenuOpen = false },
                    modifier = Modifier.background(Color(0xFF262626)),
                ) {
                    ProjectSortMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = { Text(mode.label, color = if (mode == sortMode) EpicGold else EpicTextPrimary) },
                            onClick = {
                                viewModel.setMyProjectsSortMode(mode)
                                sortMenuOpen = false
                            },
                        )
                    }
                }
            }

            // Engine version filter dropdown
            Box {
                OutlinedButton(
                    onClick = { versionMenuOpen = true },
                    shape = RoundedCornerShape(4.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier.height(48.dp).testTag("my_projects_version_filter_button"),
                ) {
                    Text("Version: $versionFilter", color = EpicTextPrimary, fontSize = 12.sp)
                    Icon(Icons.Outlined.ArrowDropDown, null, tint = EpicTextSecondary, modifier = Modifier.size(18.dp))
                }
                DropdownMenu(
                    expanded = versionMenuOpen,
                    onDismissRequest = { versionMenuOpen = false },
                    modifier = Modifier.background(Color(0xFF262626)),
                ) {
                    availableVersions.forEach { ver ->
                        DropdownMenuItem(
                            text = { Text(ver, color = if (ver == versionFilter) EpicGold else EpicTextPrimary) },
                            onClick = {
                                viewModel.setMyProjectsVersionFilter(ver)
                                versionMenuOpen = false
                            },
                        )
                    }
                }
            }

            // Grid / List Toggle
            Row(
                modifier = Modifier
                    .background(Color(0xFF262626), RoundedCornerShape(4.dp))
                    .border(1.dp, EpicDivider, RoundedCornerShape(4.dp)),
            ) {
                IconButton(
                    onClick = { viewModel.setMyProjectsViewMode(ProjectViewMode.GRID) },
                    modifier = Modifier
                        .background(if (viewMode == ProjectViewMode.GRID) Color(0xFF3A3114) else Color.Transparent)
                        .testTag("my_projects_grid_view_button"),
                ) {
                    Icon(Icons.Outlined.GridView, contentDescription = "Grid View", tint = if (viewMode == ProjectViewMode.GRID) EpicGold else EpicTextSecondary)
                }
                IconButton(
                    onClick = { viewModel.setMyProjectsViewMode(ProjectViewMode.LIST) },
                    modifier = Modifier
                        .background(if (viewMode == ProjectViewMode.LIST) Color(0xFF3A3114) else Color.Transparent)
                        .testTag("my_projects_list_view_button"),
                ) {
                    Icon(Icons.AutoMirrored.Outlined.ViewList, contentDescription = "List View", tint = if (viewMode == ProjectViewMode.LIST) EpicGold else EpicTextSecondary)
                }
            }
        }

        // Body
        if (!uiState.launcherSettings.showRecentProjects) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .background(Color(0xFF202020), RoundedCornerShape(6.dp))
                    .border(1.dp, EpicDivider, RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Recent Projects are hidden by Settings > Projects.", color = EpicTextSecondary, fontSize = 14.sp)
                    OutlinedButton(
                        onClick = {
                            viewModel.setActiveSettingsSection(SettingsSection.PROJECTS)
                            viewModel.setLauncherTab(LauncherTab.SETTINGS)
                        },
                        shape = RoundedCornerShape(4.dp),
                        modifier = Modifier.height(48.dp),
                    ) {
                        Text("Open Project Settings", color = EpicGold, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        } else if (filteredProjects.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .background(Color(0xFF202020), RoundedCornerShape(6.dp))
                    .border(1.dp, EpicDivider, RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Outlined.FolderOpen, null, tint = EpicTextMuted, modifier = Modifier.size(34.dp))
                    Text(
                        text = if (uiState.projects.isEmpty()) {
                            "No projects yet. Create a new project in Project Browser or import an existing one."
                        } else {
                            "No projects match your current search or filter."
                        },
                        color = EpicTextSecondary,
                        fontSize = 14.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { viewModel.openProjectBrowser() },
                            colors = ButtonDefaults.buttonColors(containerColor = EpicGold),
                            shape = RoundedCornerShape(4.dp),
                            modifier = Modifier.height(48.dp),
                        ) {
                            Icon(Icons.Outlined.Add, null, tint = Color(0xFF141414), modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Create Project", color = Color(0xFF141414), fontWeight = FontWeight.Bold)
                        }
                        if (uiState.projects.isEmpty()) {
                            OutlinedButton(
                                onClick = { viewModel.setLauncherTab(LauncherTab.SAMPLES) },
                                shape = RoundedCornerShape(4.dp),
                                modifier = Modifier.height(48.dp),
                            ) {
                                Text("Browse Samples", color = EpicTextPrimary, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        } else if (viewMode == ProjectViewMode.GRID) {
            val rows = filteredProjects.chunked(3)
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                rows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        rowItems.forEach { proj ->
                            ProfessionalProjectGridCard(
                                project = proj,
                                onOpen = { viewModel.openProject(proj) },
                                onRename = { viewModel.startRenameProject(proj) },
                                onDuplicate = { viewModel.startDuplicateProject(proj) },
                                onShowInFolder = { viewModel.inspectProjectFolder(proj) },
                                onSettings = { viewModel.openProjectSettingsDialog(proj) },
                                onDelete = { viewModel.requestDeleteProject(proj) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        repeat(3 - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                filteredProjects.forEach { proj ->
                    ProfessionalProjectListRow(
                        project = proj,
                        onOpen = { viewModel.openProject(proj) },
                        onRename = { viewModel.startRenameProject(proj) },
                        onDuplicate = { viewModel.startDuplicateProject(proj) },
                        onShowInFolder = { viewModel.inspectProjectFolder(proj) },
                        onSettings = { viewModel.openProjectSettingsDialog(proj) },
                        onDelete = { viewModel.requestDeleteProject(proj) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfessionalProjectGridCard(
    project: ProjectItem,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onShowInFolder: () -> Unit,
    onSettings: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val statusColor = when (project.status.lowercase()) {
        "ready" -> Color(0xFF4CAF50)
        "missing" -> Color(0xFFEF5350)
        else -> EpicAmberDot
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(EpicCardBg)
            .border(1.dp, EpicDivider, RoundedCornerShape(6.dp))
            .clickable(onClick = onOpen)
            .testTag("project_card_${project.name.lowercase()}"),
    ) {
        Box(modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
            TemplatePreviewArtwork(
                previewKey = project.thumbnailName,
                contentDescription = project.name,
                modifier = Modifier.fillMaxSize(),
            )
            Surface(
                shape = RoundedCornerShape(3.dp),
                color = Color.Black.copy(alpha = 0.72f),
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
            ) {
                Text(
                    text = project.engineVersion,
                    color = EpicGold,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                )
            }
            Surface(
                shape = RoundedCornerShape(3.dp),
                color = Color.Black.copy(alpha = 0.72f),
                modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
            ) {
                Text(
                    text = project.status,
                    color = statusColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
        }
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = project.name,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = project.templateType,
                        color = EpicTextSecondary,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                    )
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Outlined.MoreVert, contentDescription = "Project Actions", tint = EpicTextSecondary)
                    }
                    ProjectActionMenu(
                        expanded = menuOpen,
                        onDismiss = { menuOpen = false },
                        onOpen = onOpen,
                        onRename = onRename,
                        onDuplicate = onDuplicate,
                        onShowInFolder = onShowInFolder,
                        onSettings = onSettings,
                        onDelete = onDelete,
                    )
                }
            }
            Text(
                text = compactProjectLocation(project.path),
                color = EpicTextMuted,
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "Modified: ${formatProjectTimestamp(project.lastModified)}",
                color = EpicTextSecondary,
                fontSize = 10.5.sp,
            )
            HorizontalDivider(color = EpicDivider)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onSettings) {
                    Icon(Icons.Outlined.Settings, contentDescription = "Project Settings", tint = EpicTextSecondary, modifier = Modifier.size(18.dp))
                }
                Button(
                    onClick = onOpen,
                    colors = ButtonDefaults.buttonColors(containerColor = EpicGold),
                    shape = RoundedCornerShape(4.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    modifier = Modifier.height(48.dp),
                ) {
                    Icon(Icons.Outlined.PlayArrow, null, tint = Color(0xFF141414), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Open", color = Color(0xFF141414), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun ProfessionalProjectListRow(
    project: ProjectItem,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onShowInFolder: () -> Unit,
    onSettings: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(EpicCardBg)
            .border(1.dp, EpicDivider, RoundedCornerShape(6.dp))
            .clickable(onClick = onOpen)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TemplatePreviewArtwork(
            previewKey = project.thumbnailName,
            contentDescription = project.name,
            modifier = Modifier.size(width = 96.dp, height = 56.dp).clip(RoundedCornerShape(4.dp)),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(project.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Surface(shape = RoundedCornerShape(3.dp), color = Color(0xFF332B12)) {
                    Text(project.engineVersion, color = EpicGold, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                }
                Text(project.status, color = Color(0xFF4CAF50), fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
            }
            Text("${project.templateType} · ${formatProjectTimestamp(project.lastModified)}", color = EpicTextSecondary, fontSize = 11.5.sp)
            Text(compactProjectLocation(project.path), color = EpicTextMuted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Button(
            onClick = onOpen,
            colors = ButtonDefaults.buttonColors(containerColor = EpicGold),
            shape = RoundedCornerShape(4.dp),
            modifier = Modifier.height(48.dp),
        ) {
            Text("Open", color = Color(0xFF141414), fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(Icons.Outlined.MoreVert, contentDescription = "More Actions", tint = EpicTextSecondary)
            }
            ProjectActionMenu(
                expanded = menuOpen,
                onDismiss = { menuOpen = false },
                onOpen = onOpen,
                onRename = onRename,
                onDuplicate = onDuplicate,
                onShowInFolder = onShowInFolder,
                onSettings = onSettings,
                onDelete = onDelete,
            )
        }
    }
}

@Composable
private fun ProjectActionMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onShowInFolder: () -> Unit,
    onSettings: () -> Unit,
    onDelete: () -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier.background(Color(0xFF262626)),
    ) {
        DropdownMenuItem(
            text = { Text("Open Project", color = EpicTextPrimary) },
            leadingIcon = { Icon(Icons.Outlined.PlayArrow, null, tint = EpicGold) },
            onClick = { onDismiss(); onOpen() },
        )
        DropdownMenuItem(
            text = { Text("Rename", color = EpicTextPrimary) },
            leadingIcon = { Icon(Icons.Outlined.DriveFileRenameOutline, null, tint = EpicTextSecondary) },
            onClick = { onDismiss(); onRename() },
        )
        DropdownMenuItem(
            text = { Text("Duplicate", color = EpicTextPrimary) },
            leadingIcon = { Icon(Icons.Outlined.ContentCopy, null, tint = EpicTextSecondary) },
            onClick = { onDismiss(); onDuplicate() },
        )
        DropdownMenuItem(
            text = { Text("Show in Folder", color = EpicTextPrimary) },
            leadingIcon = { Icon(Icons.Outlined.FolderOpen, null, tint = EpicTextSecondary) },
            onClick = { onDismiss(); onShowInFolder() },
        )
        DropdownMenuItem(
            text = { Text("Project Settings", color = EpicTextPrimary) },
            leadingIcon = { Icon(Icons.Outlined.Settings, null, tint = EpicTextSecondary) },
            onClick = { onDismiss(); onSettings() },
        )
        HorizontalDivider(color = EpicDivider)
        DropdownMenuItem(
            text = { Text("Delete", color = Color(0xFFEF5350)) },
            leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null, tint = Color(0xFFEF5350)) },
            onClick = { onDismiss(); onDelete() },
        )
    }
}
