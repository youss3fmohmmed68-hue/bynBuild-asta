package com.example.ui.launcher

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.ASTA_CURRENT_ENGINE_VERSION
import com.example.engine.EditorUiState
import com.example.engine.GraphicsQualityPreset
import com.example.engine.ProjectBrowserCategory
import com.example.engine.ProjectItem
import com.example.engine.ProjectTemplateDef
import com.example.engine.ProjectTemplates
import com.example.engine.ProjectTypeOption
import com.example.engine.TargetPlatformOption
import com.example.ui.EditorViewModel

private val BrowserBg = Color(0xFF141414)
private val BrowserPanelBg = Color(0xFF1B1B1B)
private val BrowserCardBg = Color(0xFF232323)
private val BrowserHeaderBg = Color(0xFF101010)
private val BrowserBorder = Color(0xFF303030)

/**
 * Full-screen Unreal Engine 5-inspired ASTA Project Browser.
 * Layout:
 * - Top navigation bar
 * - Left category sidebar (Recent Projects, Games, Architecture, Film & Video, Other)
 * - Center scrollable template gallery (or existing projects grid when Recent is selected)
 * - Right scrollable project configuration panel
 * - Bottom action bar with Location, Name validation, Progress, Cancel/Back/Import/Open/Create
 */
@Composable
fun ProjectBrowserScreen(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    onImportProjectClicked: () -> Unit,
) {
    val draft = uiState.projectBrowserDraft
    val validation = uiState.projectBrowserValidation
    val selectedTemplate = remember(draft.selectedTemplateId) { ProjectTemplates.byId(draft.selectedTemplateId) }
    val selectedExistingProject = remember(uiState.projects, uiState.selectedExistingProjectId) {
        uiState.projects.firstOrNull { it.id == uiState.selectedExistingProjectId }
            ?: uiState.projects.firstOrNull()
    }
    var showFolderBrowser by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BrowserBg)
            .testTag("project_browser_screen"),
    ) {
        // ==================== TOP NAVIGATION BAR ====================
        ProjectBrowserTopBar(
            categoryTitle = draft.category.title,
            onClose = { viewModel.closeProjectBrowser() },
        )

        // ==================== RESPONSIVE 3-COLUMN WORKSPACE ====================
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(BrowserBg),
        ) {
            val isWideLayout = maxWidth >= 820.dp
            if (isWideLayout) {
                Row(modifier = Modifier.fillMaxSize()) {
                    // Left Category Sidebar
                    CategorySidebar(
                        activeCategory = draft.category,
                        recentCount = uiState.projects.size,
                        onSelectCategory = { viewModel.selectProjectCategory(it) },
                        modifier = Modifier
                            .width(236.dp)
                            .fillMaxHeight(),
                    )
                    Box(Modifier.width(1.dp).fillMaxHeight().background(BrowserBorder))

                    // Center Template Gallery / Recent Projects
                    CenterGalleryPane(
                        uiState = uiState,
                        selectedTemplate = selectedTemplate,
                        selectedExistingProject = selectedExistingProject,
                        onSelectTemplate = { viewModel.selectProjectTemplate(it.id) },
                        onSelectExisting = { viewModel.setSelectedExistingProject(it.id) },
                        onOpenExisting = { viewModel.openProject(it) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    Box(Modifier.width(1.dp).fillMaxHeight().background(BrowserBorder))

                    // Right Project Configuration Inspector
                    RightConfigurationPanel(
                        uiState = uiState,
                        template = selectedTemplate,
                        selectedExistingProject = selectedExistingProject,
                        onUpdateDraft = { viewModel.updateProjectBrowserDraft(it) },
                        onBrowseLocation = { showFolderBrowser = true },
                        modifier = Modifier
                            .width(340.dp)
                            .fillMaxHeight(),
                    )
                }
            } else {
                // Compact adaptive layout for narrower screens / split view
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(BrowserPanelBg)
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ProjectBrowserCategory.entries.forEach { cat ->
                            val active = draft.category == cat
                            Surface(
                                onClick = { viewModel.selectProjectCategory(cat) },
                                shape = RoundedCornerShape(6.dp),
                                color = if (active) Color(0xFF2E260D) else BrowserCardBg,
                                modifier = Modifier
                                    .height(48.dp)
                                    .border(
                                        width = if (active) 1.5.dp else 1.dp,
                                        color = if (active) EpicGold else BrowserBorder,
                                        shape = RoundedCornerShape(6.dp),
                                    ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(categoryVectorIcon(cat), null, tint = if (active) EpicGold else EpicTextSecondary, modifier = Modifier.size(18.dp))
                                    Text(cat.title, color = if (active) EpicGold else EpicTextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        CenterGalleryPane(
                            uiState = uiState,
                            selectedTemplate = selectedTemplate,
                            selectedExistingProject = selectedExistingProject,
                            onSelectTemplate = { viewModel.selectProjectTemplate(it.id) },
                            onSelectExisting = { viewModel.setSelectedExistingProject(it.id) },
                            onOpenExisting = { viewModel.openProject(it) },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                        Box(Modifier.width(1.dp).fillMaxHeight().background(BrowserBorder))
                        RightConfigurationPanel(
                            uiState = uiState,
                            template = selectedTemplate,
                            selectedExistingProject = selectedExistingProject,
                            onUpdateDraft = { viewModel.updateProjectBrowserDraft(it) },
                            onBrowseLocation = { showFolderBrowser = true },
                            modifier = Modifier.width(280.dp).fillMaxHeight(),
                        )
                    }
                }
            }
        }

        // ==================== BOTTOM ACTION BAR ====================
        ProjectBrowserBottomBar(
            uiState = uiState,
            isRecentTab = draft.category == ProjectBrowserCategory.RECENT,
            canCreate = validation.isValid && !uiState.isCreatingProject && draft.category != ProjectBrowserCategory.RECENT,
            canOpen = selectedExistingProject != null && !uiState.isCreatingProject,
            onLocationChange = { viewModel.updateProjectBrowserLocation(it) },
            onNameChange = { name -> viewModel.updateProjectBrowserDraft { it.copy(projectName = name) } },
            onBrowse = { showFolderBrowser = true },
            onCancel = { viewModel.closeProjectBrowser() },
            onBack = { viewModel.navigateProjectBrowserBack() },
            onImport = onImportProjectClicked,
            onOpen = { selectedExistingProject?.let { viewModel.openProject(it) } },
            onCreate = { viewModel.createProjectFromBrowser() },
        )
    }

    if (showFolderBrowser) {
        FolderBrowserDialog(
            initialPath = draft.projectLocation,
            managedRootPath = uiState.projectsRootPath.ifBlank { draft.projectLocation },
            onSelectFolder = { chosen ->
                viewModel.updateProjectBrowserLocation(chosen)
                showFolderBrowser = false
            },
            onDismiss = { showFolderBrowser = false },
        )
    }
}

@Composable
private fun ProjectBrowserTopBar(
    categoryTitle: String,
    onClose: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .background(BrowserHeaderBg)
            .border(width = 1.dp, color = BrowserBorder)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AstaShieldEmblem(modifier = Modifier.size(width = 24.dp, height = 28.dp))
            Text(
                text = "ASTA Project Browser",
                color = EpicTextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = Color(0xFF28220D),
            ) {
                Text(
                    text = "v$ASTA_CURRENT_ENGINE_VERSION",
                    color = EpicGold,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
            Text(
                text = "· $categoryTitle",
                color = EpicTextSecondary,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(
            onClick = onClose,
            modifier = Modifier.testTag("project_browser_close_button"),
        ) {
            Icon(Icons.Outlined.Close, contentDescription = "Close Project Browser", tint = EpicTextSecondary)
        }
    }
}

@Composable
private fun CategorySidebar(
    activeCategory: ProjectBrowserCategory,
    recentCount: Int,
    onSelectCategory: (ProjectBrowserCategory) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .background(BrowserPanelBg)
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ProjectBrowserCategory.entries.forEach { category ->
            val selected = category == activeCategory
            val availableCount = if (category == ProjectBrowserCategory.RECENT) {
                recentCount
            } else {
                ProjectTemplates.forCategory(category).count { it.isAvailable }
            }
            val totalCount = if (category == ProjectBrowserCategory.RECENT) {
                recentCount
            } else {
                ProjectTemplates.forCategory(category).size
            }
            val bgPreviewKey = when (category) {
                ProjectBrowserCategory.RECENT -> "empty"
                ProjectBrowserCategory.GAMES -> "third_person"
                ProjectBrowserCategory.ARCHITECTURE -> "arch_viz"
                ProjectBrowserCategory.FILM_VIDEO -> "cinematic"
                ProjectBrowserCategory.OTHER -> "blank"
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(82.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .border(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) EpicGold else BrowserBorder,
                        shape = RoundedCornerShape(6.dp),
                    )
                    .clickable { onSelectCategory(category) }
                    .testTag("project_category_${category.name.lowercase()}"),
            ) {
                TemplatePreviewArtwork(
                    previewKey = bgPreviewKey,
                    contentDescription = category.title,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color.Black.copy(alpha = if (selected) 0.74f else 0.84f),
                                    Color.Black.copy(alpha = if (selected) 0.36f else 0.56f),
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = categoryVectorIcon(category),
                            contentDescription = null,
                            tint = if (selected) EpicGold else EpicTextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = Color.Black.copy(alpha = 0.65f),
                        ) {
                            Text(
                                text = if (category == ProjectBrowserCategory.RECENT) "$recentCount" else "$availableCount/$totalCount",
                                color = if (selected) EpicGold else EpicTextSecondary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Text(
                        text = category.title.uppercase(),
                        color = if (selected) Color.White else EpicTextPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.4.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun CenterGalleryPane(
    uiState: EditorUiState,
    selectedTemplate: ProjectTemplateDef,
    selectedExistingProject: ProjectItem?,
    onSelectTemplate: (ProjectTemplateDef) -> Unit,
    onSelectExisting: (ProjectItem) -> Unit,
    onOpenExisting: (ProjectItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val category = uiState.projectBrowserDraft.category
    Column(
        modifier = modifier
            .background(BrowserBg)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = category.title,
                    color = EpicTextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = category.subtitle,
                    color = EpicTextSecondary,
                    fontSize = 12.sp,
                )
            }
        }

        if (category == ProjectBrowserCategory.RECENT) {
            if (uiState.projects.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(BrowserPanelBg, RoundedCornerShape(8.dp))
                        .border(1.dp, BrowserBorder, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.FolderOpen, null, tint = EpicTextMuted, modifier = Modifier.size(40.dp))
                        Text("No recent projects yet", color = EpicTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text("Select a category like Games or Film & Video to create your first project.", color = EpicTextSecondary, fontSize = 12.5.sp)
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 190.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(uiState.projects, key = { it.id }) { proj ->
                        val isSelected = selectedExistingProject?.id == proj.id
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isSelected) Color(0xFF2D2510) else BrowserCardBg)
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) EpicGold else BrowserBorder,
                                    shape = RoundedCornerShape(6.dp),
                                )
                                .clickable { onSelectExisting(proj) }
                                .testTag("browser_recent_project_${proj.name.lowercase()}"),
                        ) {
                            TemplatePreviewArtwork(
                                previewKey = proj.thumbnailName,
                                contentDescription = proj.name,
                                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 10f),
                            )
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(proj.name, color = EpicTextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${proj.templateType} · ${proj.engineVersion}", color = EpicTextSecondary, fontSize = 11.sp, maxLines = 1)
                                Text(formatProjectTimestamp(proj.lastModified), color = EpicTextMuted, fontSize = 10.sp)
                                Button(
                                    onClick = { onOpenExisting(proj) },
                                    colors = ButtonDefaults.buttonColors(containerColor = if (isSelected) EpicGold else Color(0xFF343434)),
                                    shape = RoundedCornerShape(4.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    modifier = Modifier.fillMaxWidth().height(48.dp).padding(top = 6.dp),
                                ) {
                                    Text("Open Project", color = if (isSelected) Color(0xFF141414) else EpicTextPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val templates = remember(category) { ProjectTemplates.forCategory(category) }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 175.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(templates, key = { it.id.code }) { tpl ->
                    TemplateGalleryCard(
                        template = tpl,
                        selected = selectedTemplate.id == tpl.id,
                        onClick = { onSelectTemplate(tpl) },
                    )
                }
            }
        }
    }
}

@Composable
private fun TemplateGalleryCard(
    template: ProjectTemplateDef,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val borderColor = when {
        selected && template.isAvailable -> EpicGold
        selected && !template.isAvailable -> Color(0xFFEF9A3C)
        else -> BrowserBorder
    }
    val cardBg = when {
        selected && template.isAvailable -> Color(0xFF32280B)
        selected && !template.isAvailable -> Color(0xFF282018)
        else -> BrowserCardBg
    }

    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(cardBg)
            .border(width = if (selected) 2.dp else 1.dp, color = borderColor, shape = RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .testTag("template_card_${template.id.code.lowercase()}"),
    ) {
        Box(modifier = Modifier.fillMaxWidth().aspectRatio(16f / 10f)) {
            TemplatePreviewArtwork(
                previewKey = template.previewKey,
                contentDescription = template.name,
                isUnavailable = !template.isAvailable,
                modifier = Modifier.fillMaxSize(),
            )
            // Status badge
            if (!template.isAvailable) {
                Surface(
                    shape = RoundedCornerShape(3.dp),
                    color = Color(0xCC24180A),
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(Icons.Outlined.Lock, null, tint = Color(0xFFFFB74D), modifier = Modifier.size(11.dp))
                        Text("UNAVAILABLE", color = Color(0xFFFFB74D), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                }
            } else if (selected) {
                Icon(
                    Icons.Outlined.CheckCircle,
                    contentDescription = "Selected template",
                    tint = EpicGold,
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp),
                )
            }
        }
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = templateVectorIcon(template.id),
                    contentDescription = null,
                    tint = if (template.isAvailable) (if (selected) EpicGold else EpicTextSecondary) else EpicTextMuted,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = template.name,
                    color = if (template.isAvailable) Color.White else EpicTextSecondary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = template.shortDescription,
                color = EpicTextSecondary,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = template.supportedFeatures.take(2).joinToString(" · "),
                color = if (template.isAvailable) EpicGold.copy(alpha = 0.85f) else EpicTextMuted,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = template.compatibility,
                color = EpicTextMuted,
                fontSize = 9.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun RightConfigurationPanel(
    uiState: EditorUiState,
    template: ProjectTemplateDef,
    selectedExistingProject: ProjectItem?,
    onUpdateDraft: ((com.example.engine.ProjectBrowserDraft) -> com.example.engine.ProjectBrowserDraft) -> Unit,
    onBrowseLocation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val draft = uiState.projectBrowserDraft
    val validation = uiState.projectBrowserValidation
    var qualityExpanded by remember { mutableStateOf(false) }
    var platformExpanded by remember { mutableStateOf(false) }
    var typeExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .background(BrowserPanelBg)
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (draft.category == ProjectBrowserCategory.RECENT && selectedExistingProject != null) {
            TemplatePreviewArtwork(
                previewKey = selectedExistingProject.thumbnailName,
                contentDescription = selectedExistingProject.name,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(6.dp))
                    .border(1.dp, BrowserBorder, RoundedCornerShape(6.dp)),
            )
            Text(selectedExistingProject.name, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(selectedExistingProject.description.ifBlank { selectedExistingProject.templateType }, color = EpicTextSecondary, fontSize = 12.5.sp)
            HorizontalDivider(color = BrowserBorder)
            MetaRow("Template", selectedExistingProject.templateType)
            MetaRow("Engine Version", selectedExistingProject.engineVersion)
            MetaRow("Default Map", selectedExistingProject.defaultMap)
            MetaRow("Renderer", selectedExistingProject.renderingBackend)
            MetaRow("Platform", selectedExistingProject.targetPlatform)
            MetaRow("Status", selectedExistingProject.status)
            MetaRow("Modified", formatProjectTimestamp(selectedExistingProject.lastModified))
            MetaRow("Location", compactProjectLocation(selectedExistingProject.path))
            return@Column
        }

        // 16:9 Template Hero Preview Banner
        TemplatePreviewArtwork(
            previewKey = template.previewKey,
            contentDescription = template.name,
            isUnavailable = !template.isAvailable,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(6.dp))
                .border(1.dp, BrowserBorder, RoundedCornerShape(6.dp)),
        )

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(template.name, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Text(template.fullDescription, color = EpicTextSecondary, fontSize = 12.sp, lineHeight = 16.sp)
        }

        if (!template.isAvailable) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color(0xFF2B1F0F),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, Color(0xFFFFB74D).copy(alpha = 0.6f), RoundedCornerShape(6.dp)),
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(Icons.Outlined.Lock, null, tint = Color(0xFFFFB74D), modifier = Modifier.size(18.dp))
                    Text(
                        text = template.unavailableReason ?: "This template is not yet implemented.",
                        color = Color(0xFFFFD8A6),
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp,
                    )
                }
            }
        }

        // Supported features pills
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            template.supportedFeatures.forEach { feat ->
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = Color(0xFF262626),
                    modifier = Modifier.border(1.dp, BrowserBorder, RoundedCornerShape(4.dp)),
                ) {
                    Text(feat, color = EpicTextPrimary, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                }
            }
        }

        // PROJECT INFORMATION
        SectionHeader("PROJECT INFORMATION")
        MetaRow("Project Folder", validation.normalizedFolderName.ifBlank { "—" })
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Location", color = EpicTextMuted, fontSize = 10.5.sp)
                Text(
                    text = compactProjectLocation(draft.projectLocation),
                    color = EpicTextPrimary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(onClick = onBrowseLocation, modifier = Modifier.height(48.dp)) {
                Text("Browse", color = EpicGold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        OutlinedTextField(
            value = draft.projectDescription,
            onValueChange = { desc -> onUpdateDraft { it.copy(projectDescription = desc) } },
            label = { Text("Project Description", fontSize = 12.sp) },
            placeholder = { Text(template.shortDescription, fontSize = 11.sp, color = EpicTextMuted) },
            minLines = 2,
            maxLines = 3,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = EpicGold,
                unfocusedBorderColor = BrowserBorder,
                focusedTextColor = EpicTextPrimary,
                unfocusedTextColor = EpicTextPrimary,
                focusedLabelColor = EpicGold,
                unfocusedLabelColor = EpicTextSecondary,
                cursorColor = EpicGold,
            ),
            modifier = Modifier.fillMaxWidth().testTag("browser_description_input"),
        )

        // PROJECT TYPE
        SectionHeader("PROJECT TYPE")
        DropdownField(
            label = "Category Type",
            value = draft.projectType.label,
            expanded = typeExpanded,
            onExpandChange = { typeExpanded = it },
        ) {
            ProjectTypeOption.entries.forEach { pt ->
                DropdownMenuItem(
                    text = { Text(pt.label, color = EpicTextPrimary) },
                    onClick = {
                        onUpdateDraft { it.copy(projectType = pt) }
                        typeExpanded = false
                    },
                )
            }
        }

        // PROJECT OPTIONS (UE5-style Blueprint / C++ segmented toggle + real flags)
        SectionHeader("PROJECT OPTIONS")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color(0xFF121212))
                .border(1.dp, BrowserBorder, RoundedCornerShape(4.dp)),
        ) {
            val bpActive = draft.options.blueprintSupport
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(if (bpActive) EpicGold else Color.Transparent)
                    .clickable {
                        onUpdateDraft { it.copy(options = it.options.copy(blueprintSupport = true, cppSupport = false)) }
                    }
                    .testTag("option_blueprint_toggle"),
                contentAlignment = Alignment.Center,
            ) {
                Text("BLUEPRINT", color = if (bpActive) Color(0xFF141414) else EpicTextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(if (draft.options.cppSupport) EpicGold else Color.Transparent)
                    .clickable {
                        onUpdateDraft { it.copy(options = it.options.copy(blueprintSupport = true, cppSupport = true)) }
                    }
                    .testTag("option_cpp_toggle"),
                contentAlignment = Alignment.Center,
            ) {
                Text("C++ + BP", color = if (draft.options.cppSupport) Color(0xFF141414) else EpicTextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
            }
        }

        OptionSwitchRow(
            label = "Starter Content",
            checked = draft.options.starterContent,
            onCheckedChange = { v -> onUpdateDraft { it.copy(options = it.options.copy(starterContent = v)) } },
        )
        OptionSwitchRow(
            label = "Default Lighting",
            checked = draft.options.defaultLighting,
            onCheckedChange = { v -> onUpdateDraft { it.copy(options = it.options.copy(defaultLighting = v)) } },
        )
        if (template.supportsCharacterToggle) {
            OptionSwitchRow(
                label = "Default Character",
                checked = draft.options.defaultCharacter,
                onCheckedChange = { v -> onUpdateDraft { it.copy(options = it.options.copy(defaultCharacter = v)) } },
            )
        }
        if (template.supportsEnvironmentToggle) {
            OptionSwitchRow(
                label = "Default Environment",
                checked = draft.options.defaultEnvironment,
                onCheckedChange = { v -> onUpdateDraft { it.copy(options = it.options.copy(defaultEnvironment = v)) } },
            )
        }

        // RENDERING SETTINGS
        SectionHeader("RENDERING SETTINGS")
        MetaRow("Backend", "OpenGL ES 3.0 (Native C++17)")
        OptionSwitchRow(
            label = "Mobile Rendering",
            checked = draft.options.mobileRendering,
            onCheckedChange = { v -> onUpdateDraft { it.copy(options = it.options.copy(mobileRendering = v)) } },
        )
        DropdownField(
            label = "Target Platform",
            value = draft.options.targetPlatform.label,
            expanded = platformExpanded,
            onExpandChange = { platformExpanded = it },
        ) {
            TargetPlatformOption.entries.forEach { p ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(p.label, color = EpicTextPrimary, fontSize = 13.sp)
                            Text(p.abiSummary, color = EpicTextMuted, fontSize = 10.sp)
                        }
                    },
                    onClick = {
                        onUpdateDraft { it.copy(options = it.options.copy(targetPlatform = p)) }
                        platformExpanded = false
                    },
                )
            }
        }
        DropdownField(
            label = "Graphics Quality",
            value = draft.options.graphicsQuality.label,
            expanded = qualityExpanded,
            onExpandChange = { qualityExpanded = it },
        ) {
            GraphicsQualityPreset.entries.forEach { q ->
                DropdownMenuItem(
                    text = { Text(q.label, color = EpicTextPrimary, fontSize = 13.sp) },
                    onClick = {
                        onUpdateDraft { it.copy(options = it.options.copy(graphicsQuality = q)) }
                        qualityExpanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun ProjectBrowserBottomBar(
    uiState: EditorUiState,
    isRecentTab: Boolean,
    canCreate: Boolean,
    canOpen: Boolean,
    onLocationChange: (String) -> Unit,
    onNameChange: (String) -> Unit,
    onBrowse: () -> Unit,
    onCancel: () -> Unit,
    onBack: () -> Unit,
    onImport: () -> Unit,
    onOpen: () -> Unit,
    onCreate: () -> Unit,
) {
    val draft = uiState.projectBrowserDraft
    val validation = uiState.projectBrowserValidation
    val activeError = uiState.projectBrowserError
        ?: validation.templateError
        ?: validation.nameError
        ?: validation.locationError
        ?: validation.duplicateError

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(BrowserHeaderBg)
            .border(width = 1.dp, color = BrowserBorder)
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        // Live Creation Progress Indicator
        AnimatedVisibility(visible = uiState.isCreatingProject) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1F1A0A))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(uiState.projectCreationStage.ifBlank { "Creating project..." }, color = EpicGold, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Text("${(uiState.projectCreationProgress * 100).toInt()}%", color = EpicGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                LinearProgressIndicator(
                    progress = { uiState.projectCreationProgress.coerceIn(0f, 1f) },
                    color = EpicGold,
                    trackColor = Color(0xFF332A12),
                    modifier = Modifier.fillMaxWidth().height(4.dp),
                )
            }
        }

        // Validation / Creation Error Strip
        AnimatedVisibility(visible = !uiState.isCreatingProject && activeError != null && !isRecentTab) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF2B1414))
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Outlined.ErrorOutline, null, tint = Color(0xFFEF5350), modifier = Modifier.size(16.dp))
                Text(activeError.orEmpty(), color = Color(0xFFFFB4B4), fontSize = 12.sp, modifier = Modifier.testTag("browser_validation_error"))
            }
        }

        // Bottom Controls Row: Project Location + Browse + Project Name + Action Buttons
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!isRecentTab) {
                OutlinedTextField(
                    value = draft.projectLocation,
                    onValueChange = onLocationChange,
                    label = { Text("Project Location", fontSize = 11.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EpicGold,
                        unfocusedBorderColor = BrowserBorder,
                        focusedTextColor = EpicTextPrimary,
                        unfocusedTextColor = EpicTextPrimary,
                        focusedLabelColor = EpicGold,
                        unfocusedLabelColor = EpicTextSecondary,
                        cursorColor = EpicGold,
                    ),
                    modifier = Modifier.weight(1.2f).testTag("browser_location_input"),
                )
                IconButton(
                    onClick = onBrowse,
                    modifier = Modifier
                        .background(BrowserCardBg, RoundedCornerShape(6.dp))
                        .border(1.dp, BrowserBorder, RoundedCornerShape(6.dp))
                        .testTag("browser_browse_button"),
                ) {
                    Icon(Icons.Outlined.Folder, contentDescription = "Browse Project Folder", tint = EpicGold)
                }
                OutlinedTextField(
                    value = draft.projectName,
                    onValueChange = onNameChange,
                    label = { Text("Project Name", fontSize = 11.sp) },
                    singleLine = true,
                    isError = validation.nameError != null || validation.duplicateError != null,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EpicGold,
                        unfocusedBorderColor = BrowserBorder,
                        errorBorderColor = Color(0xFFEF5350),
                        focusedTextColor = EpicTextPrimary,
                        unfocusedTextColor = EpicTextPrimary,
                        focusedLabelColor = EpicGold,
                        unfocusedLabelColor = EpicTextSecondary,
                        cursorColor = EpicGold,
                    ),
                    modifier = Modifier.weight(0.95f).testTag("browser_project_name_input"),
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }

            // Action Buttons (all minimum 48dp touch height!)
            OutlinedButton(
                onClick = onBack,
                enabled = !uiState.isCreatingProject,
                shape = RoundedCornerShape(4.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier.height(48.dp).testTag("browser_back_button"),
            ) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null, tint = EpicTextPrimary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Back", color = EpicTextPrimary, fontSize = 12.5.sp)
            }
            OutlinedButton(
                onClick = onImport,
                enabled = !uiState.isCreatingProject,
                shape = RoundedCornerShape(4.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier.height(48.dp).testTag("browser_import_button"),
            ) {
                Icon(Icons.Outlined.UploadFile, contentDescription = null, tint = EpicTextPrimary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Import", color = EpicTextPrimary, fontSize = 12.5.sp)
            }
            if (isRecentTab) {
                Button(
                    onClick = onOpen,
                    enabled = canOpen,
                    colors = ButtonDefaults.buttonColors(containerColor = EpicGold),
                    shape = RoundedCornerShape(4.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    modifier = Modifier.height(48.dp).testTag("browser_open_button"),
                ) {
                    Icon(Icons.Outlined.FolderOpen, contentDescription = null, tint = Color(0xFF141414), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open", color = Color(0xFF141414), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            } else {
                Button(
                    onClick = onCreate,
                    enabled = canCreate,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EpicGold,
                        disabledContainerColor = Color(0xFF3A341E),
                    ),
                    shape = RoundedCornerShape(4.dp),
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    modifier = Modifier.height(48.dp).testTag("browser_create_button"),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, tint = if (canCreate) Color(0xFF141414) else EpicTextMuted, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Create", color = if (canCreate) Color(0xFF141414) else EpicTextMuted, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
            TextButton(
                onClick = onCancel,
                enabled = !uiState.isCreatingProject,
                modifier = Modifier.height(48.dp).testTag("browser_cancel_button"),
            ) {
                Text("Cancel", color = EpicTextSecondary, fontSize = 12.5.sp)
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            color = EpicGold,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
        )
        HorizontalDivider(color = BrowserBorder)
    }
}

@Composable
private fun MetaRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = EpicTextMuted, fontSize = 11.5.sp)
        Text(
            text = value,
            color = EpicTextPrimary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun OptionSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clickable { onCheckedChange(!checked) },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = EpicTextPrimary, fontSize = 12.5.sp)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF141414),
                checkedTrackColor = EpicGold,
                uncheckedThumbColor = EpicTextSecondary,
                uncheckedTrackColor = Color(0xFF2B2B2B),
            ),
        )
    }
}

@Composable
private fun DropdownField(
    label: String,
    value: String,
    expanded: Boolean,
    onExpandChange: (Boolean) -> Unit,
    menuItems: @Composable () -> Unit,
) {
    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(BrowserCardBg)
                .border(1.dp, BrowserBorder, RoundedCornerShape(4.dp))
                .clickable { onExpandChange(true) }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, color = EpicTextMuted, fontSize = 9.5.sp)
                Text(value, color = EpicTextPrimary, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Outlined.ArrowDropDown, null, tint = EpicTextSecondary)
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandChange(false) },
            modifier = Modifier.background(Color(0xFF262626)),
        ) {
            menuItems()
        }
    }
}
