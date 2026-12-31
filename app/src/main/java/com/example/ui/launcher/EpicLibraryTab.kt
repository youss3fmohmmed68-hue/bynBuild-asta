package com.example.ui.launcher

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.DirectionsRun
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.EditorUiState
import com.example.engine.LauncherTab
import com.example.engine.ProjectItem
import com.example.ui.EditorViewModel

/**
 * Exact Epic Games / Unreal Engine Launcher "Library" tab:
 * - ENGINE VERSIONS header + orange info icon + gold + button + subtle right links
 * - Signature blue chamfered-corner 0.6.5 card with gold border, circular A emblem, inner Launch split button
 * - Underlined "Installed Plugins" link
 * - MY PROJECTS header + horizontal divider + dark "Search Projects" input
 * - 5-column square thumbnail project grid with bottom-right version pill
 */
@Composable
fun EpicLibraryTab(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    onImportClicked: () -> Unit,
) {
    var searchQuery by remember { mutableStateOf("") }
    var cardLaunchMenuOpen by remember { mutableStateOf(false) }

    val filteredProjects = remember(uiState.projects, searchQuery) {
        if (searchQuery.isBlank()) uiState.projects
        else uiState.projects.filter { it.name.contains(searchQuery, ignoreCase = true) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EpicContentBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 34.dp, vertical = 28.dp),
    ) {
        // ==================== ENGINE VERSIONS HEADER ====================
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "ENGINE VERSIONS",
                color = EpicTextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.6.sp,
            )
            // Orange circular 'i' info icon
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(EpicAmberDot)
                    .clickable { viewModel.setLauncherTab(LauncherTab.PLUGINS) },
                contentAlignment = Alignment.Center,
            ) {
                Text("i", color = Color(0xFF141414), fontSize = 15.sp, fontWeight = FontWeight.Black)
            }
            // Gold rounded-square '+' button (New Project)
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(EpicGold)
                    .clickable { viewModel.setShowNewProjectDialog(true) }
                    .testTag("library_new_project_plus"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.Add, contentDescription = "New Project", tint = Color(0xFF141414), modifier = Modifier.size(18.dp))
            }
            // Horizontal hairline
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(1.dp)
                    .background(EpicDivider)
            )
        }

        // Right-aligned metadata links row (GITHUB SOURCE · RELEASE NOTES · Cloud size)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, end = 6.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "ENGINE MODULES",
                color = EpicTextSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clickable { viewModel.setLauncherTab(LauncherTab.PLUGINS) }
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
            Text(
                text = "RELEASE NOTES",
                color = EpicTextSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clickable { viewModel.setLauncherTab(LauncherTab.NEWS) }
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(start = 10.dp),
            ) {
                Icon(Icons.Outlined.Cloud, contentDescription = null, tint = EpicTextSecondary, modifier = Modifier.size(14.dp))
                Text("C++17 · GLES 3.0", color = EpicTextSecondary, fontSize = 11.5.sp)
            }
        }

        Spacer(Modifier.height(6.dp))

        // ==================== SIGNATURE CHAMFERED BLUE & GOLD ENGINE CARD ====================
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .width(236.dp)
                    .height(126.dp)
            ) {
                // Chamfered cut-corner card shape matching reference screenshot
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val cut = 18.dp.toPx()
                    val cardPath = Path().apply {
                        moveTo(0f, 0f)
                        lineTo(w, 0f)
                        lineTo(w, h)
                        lineTo(cut, h)
                        lineTo(0f, h - cut)
                        close()
                    }
                    drawPath(cardPath, color = EpicBlueCard)
                    drawPath(cardPath, color = EpicGold, style = Stroke(width = 2.dp.toPx()))
                }

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    // Left circular black A emblem
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .border(2.5.dp, Color(0xFF0A0F1A), CircleShape)
                            .background(Color.Transparent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "A",
                            color = Color(0xFF0A0F1A),
                            fontSize = 48.sp,
                            fontWeight = FontWeight.Black,
                        )
                    }

                    // Right version number + gold split Launch button
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        Text(
                            text = "0.6.5",
                            color = Color.White,
                            fontSize = 27.sp,
                            fontWeight = FontWeight.Light,
                        )
                        Box {
                            Row(
                                modifier = Modifier
                                    .height(30.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(EpicGold),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clickable {
                                            val first = uiState.projects.firstOrNull()
                                            if (first != null) viewModel.openProject(first)
                                            else viewModel.setShowNewProjectDialog(true)
                                        }
                                        .padding(horizontal = 14.dp, vertical = 4.dp)
                                        .testTag("library_card_launch_button"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("Launch", color = Color(0xFF141414), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Box(Modifier.width(1.dp).height(30.dp).background(Color(0xFFC49200)))
                                Box(
                                    modifier = Modifier
                                        .width(24.dp)
                                        .height(30.dp)
                                        .clickable { cardLaunchMenuOpen = true },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Outlined.ArrowDropDown, null, tint = Color(0xFF141414), modifier = Modifier.size(16.dp))
                                }
                            }
                            DropdownMenu(
                                expanded = cardLaunchMenuOpen,
                                onDismissRequest = { cardLaunchMenuOpen = false },
                                modifier = Modifier.background(Color(0xFF242424)),
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Create New Project...", color = EpicTextPrimary) },
                                    onClick = {
                                        cardLaunchMenuOpen = false
                                        viewModel.setShowNewProjectDialog(true)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Import Asset / Project...", color = EpicTextPrimary) },
                                    onClick = {
                                        cardLaunchMenuOpen = false
                                        onImportClicked()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Installed Plugins", color = EpicTextPrimary) },
                                    onClick = {
                                        cardLaunchMenuOpen = false
                                        viewModel.setLauncherTab(LauncherTab.PLUGINS)
                                    },
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = "Installed Plugins",
                color = EpicAmberDot,
                fontSize = 13.sp,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier
                    .clickable { viewModel.setLauncherTab(LauncherTab.PLUGINS) }
                    .testTag("library_installed_plugins_link"),
            )
        }

        Spacer(Modifier.height(44.dp))

        // ==================== MY PROJECTS HEADER ====================
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "MY PROJECTS",
                color = EpicTextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.6.sp,
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(1.dp)
                    .background(EpicDivider)
            )
        }

        Spacer(Modifier.height(16.dp))

        // Search Projects bar right-aligned + compact Import shortcut
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(0xFF282828))
                    .clickable { onImportClicked() }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Outlined.UploadFile, null, tint = EpicTextSecondary, modifier = Modifier.size(16.dp))
                Text("Import", color = EpicTextSecondary, fontSize = 12.5.sp)
            }
            Spacer(Modifier.width(12.dp))
            Row(
                modifier = Modifier
                    .width(290.dp)
                    .height(36.dp)
                    .background(Color(0xFF2A2A2A), RoundedCornerShape(3.dp))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Search, null, tint = EpicTextMuted, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(8.dp))
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    textStyle = TextStyle(color = EpicTextPrimary, fontSize = 13.sp),
                    cursorBrush = SolidColor(EpicGold),
                    decorationBox = { inner ->
                        if (searchQuery.isEmpty()) Text("Search Projects", color = EpicTextMuted, fontSize = 13.sp)
                        inner()
                    },
                    modifier = Modifier.fillMaxWidth().testTag("library_search_projects"),
                )
            }
        }

        Spacer(Modifier.height(22.dp))

        // ==================== 5-ACROSS PROJECT THUMBNAIL GRID ====================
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
                            viewModel.setActiveSettingsSection(com.example.engine.SettingsSection.PROJECTS)
                            viewModel.setLauncherTab(LauncherTab.SETTINGS)
                        },
                        shape = RoundedCornerShape(4.dp),
                    ) {
                        Text("Open Project Settings", color = EpicGold, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        } else if (filteredProjects.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .background(Color(0xFF202020), RoundedCornerShape(6.dp))
                    .border(1.dp, EpicDivider, RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = if (uiState.projects.isEmpty()) {
                            "No projects yet. Create a new project or clone one from Samples."
                        } else {
                            "No projects match your search."
                        },
                        color = EpicTextSecondary,
                        fontSize = 14.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { viewModel.setShowNewProjectDialog(true) },
                            colors = ButtonDefaults.buttonColors(containerColor = EpicGold),
                            shape = RoundedCornerShape(4.dp),
                        ) {
                            Text("+ Create Project", color = Color(0xFF141414), fontWeight = FontWeight.Bold)
                        }
                        if (uiState.projects.isEmpty()) {
                            OutlinedButton(
                                onClick = { viewModel.setLauncherTab(LauncherTab.SAMPLES) },
                                shape = RoundedCornerShape(4.dp),
                            ) {
                                Text("Browse Samples", color = EpicTextPrimary, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        } else {
            val rows = filteredProjects.chunked(5)
            Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                rows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                    ) {
                        rowItems.forEachIndexed { idx, proj ->
                            EpicProjectThumbnailTile(
                                project = proj,
                                variantIndex = idx,
                                onOpen = { viewModel.openProject(proj) },
                                onDelete = { viewModel.requestDeleteProject(proj) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        repeat(5 - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EpicProjectThumbnailTile(
    project: ProjectItem,
    variantIndex: Int,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bgBrush = when (variantIndex % 5) {
        0 -> Brush.linearGradient(listOf(Color(0xFF3E4652), Color(0xFF1D2430), Color(0xFF0E131B)))
        1 -> Brush.linearGradient(listOf(Color(0xFF424242), Color(0xFF2B2B2B), Color(0xFF1F1F1F)))
        2 -> Brush.verticalGradient(listOf(Color(0xFF53698A), Color(0xFF7B858E), Color(0xFF4B4947)))
        3 -> Brush.linearGradient(listOf(Color(0xFF1B2B49), Color(0xFF0E182B), Color(0xFF070C16)))
        else -> Brush.linearGradient(listOf(Color(0xFF354656), Color(0xFF1E2D3D), Color(0xFF101820)))
    }
    val versionTag = project.engineVersion.removePrefix("ASTA ").trim().ifBlank { "0.6.5" }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onOpen),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(2.dp))
                .background(bgBrush),
        ) {
            // Subtle perspective grid lines echoing real 3D viewport thumbnails
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val lineColor = Color.White.copy(alpha = 0.08f)
                for (i in 1..4) {
                    val y = h * (0.55f + i * 0.1f)
                    drawLine(lineColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                }
                for (i in 0..5) {
                    val xBottom = w * (i / 5f)
                    drawLine(lineColor, Offset(w * 0.5f, h * 0.55f), Offset(xBottom, h), strokeWidth = 1f)
                }
            }

            // Center emblem
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .align(Alignment.Center)
                    .clip(CircleShape)
                    .border(2.5.dp, Color.White.copy(alpha = 0.55f), CircleShape)
                    .background(Color.Black.copy(alpha = 0.25f)),
                contentAlignment = Alignment.Center,
            ) {
                Text("A", color = Color.White.copy(alpha = 0.8f), fontSize = 28.sp, fontWeight = FontWeight.Black)
            }

            // Subtle top-right delete icon
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.5f))
                    .clickable(onClick = onDelete),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.DeleteOutline, "Delete Project", tint = Color.White.copy(alpha = 0.78f), modifier = Modifier.size(14.dp))
            }

            // Bottom-right version badge matching reference screenshot
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = 0.dp, end = 0.dp)
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = versionTag,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        Text(
            text = project.name,
            color = EpicTextSecondary,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

private data class SampleSceneDef(
    val title: String,
    val tag: String,
    val description: String,
    val icon: ImageVector,
    val accent: Color,
    val load: (EditorViewModel) -> Unit,
)

@Composable
fun SamplesTab(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
) {
    val samples = remember {
        listOf(
            SampleSceneDef(
                "Vehicle Driving Track",
                "VEHICLE PHYSICS 0.5",
                "Drivable chassis with 4-wheel suspension, steering, reverse gear, handbrake, and live HUD speedometer.",
                Icons.Outlined.DirectionsCar,
                Color(0xFF4AA3FF),
            ) { vm -> vm.loadVehicleValidationScene() },
            SampleSceneDef(
                "Animation Showcase",
                "SKELETAL RIG 0.6",
                "Humanoid rigged character with Idle/Walk/Run state machine, keyframe timeline, and bone hierarchy viewer.",
                Icons.Outlined.DirectionsRun,
                Color(0xFFF2B705),
            ) { vm -> vm.loadAnimationValidationScene() },
            SampleSceneDef(
                "Physics Playground",
                "PHYSICS 0.4",
                "Rigid bodies, gravity, AABB/sphere collision detection, impulse testing, and raycast ground checks.",
                Icons.Outlined.Science,
                Color(0xFF4CC355),
            ) { vm -> vm.loadPhysicsValidationScene() },
            SampleSceneDef(
                "PBR & Shadows Scene",
                "GRAPHICS 0.3",
                "Directional, Point, and Spot lighting with real-time shadow mapping and PBR metallic/roughness spheres.",
                Icons.Outlined.ViewInAr,
                Color(0xFFC084FC),
            ) { vm -> vm.loadGraphicsValidationScene() },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EpicContentBg)
            .padding(horizontal = 34.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text("SAMPLES & TEMPLATES", color = EpicTextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.6.sp)
        Box(Modifier.fillMaxWidth().height(1.dp).background(EpicDivider))

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            contentPadding = PaddingValues(top = 4.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(samples) { sample ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(EpicCardBg)
                        .border(1.dp, EpicDivider, RoundedCornerShape(6.dp))
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(sample.icon, null, tint = sample.accent, modifier = Modifier.size(28.dp))
                            Column {
                                Text(sample.tag, color = sample.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                Text(sample.title, color = EpicTextPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    Text(sample.description, color = EpicTextSecondary, fontSize = 13.sp, maxLines = 2)
                    Button(
                        onClick = {
                            val p = uiState.projects.firstOrNull()
                            if (p != null) viewModel.openProject(p.copy(name = sample.title))
                            else viewModel.createNewProject(sample.title, sample.tag)
                            sample.load(viewModel)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EpicGold),
                        shape = RoundedCornerShape(4.dp),
                        modifier = Modifier.height(38.dp),
                    ) {
                        Icon(Icons.Outlined.PlayArrow, null, tint = Color(0xFF141414), modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Open Sample", color = Color(0xFF141414), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun TwinmotionStudioTab(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EpicContentBg)
            .padding(horizontal = 34.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text("REAL-TIME STUDIO & SIMULATION", color = EpicTextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.6.sp)
        Box(Modifier.fillMaxWidth().height(1.dp).background(EpicDivider))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            StudioActionCard(
                title = "Vehicle Physics Studio",
                subtitle = "Test torque curves, gear shifting, suspension stiffness, and camera follow modes directly in the 3D viewport.",
                buttonLabel = "Launch Vehicle Scene",
                icon = Icons.Outlined.DirectionsCar,
                modifier = Modifier.weight(1f),
            ) {
                uiState.projects.firstOrNull()?.let { viewModel.openProject(it.copy(name = "Vehicle Studio")) }
                    ?: viewModel.createNewProject("Vehicle Studio", "Vehicle")
                viewModel.loadVehicleValidationScene()
            }
            StudioActionCard(
                title = "Animation & Rig Studio",
                subtitle = "Inspect humanoid bone hierarchies, blend Idle/Walk/Run states, and edit keyframe timelines.",
                buttonLabel = "Launch Animation Scene",
                icon = Icons.Outlined.DirectionsRun,
                modifier = Modifier.weight(1f),
            ) {
                uiState.projects.firstOrNull()?.let { viewModel.openProject(it.copy(name = "Animation Studio")) }
                    ?: viewModel.createNewProject("Animation Studio", "Animation")
                viewModel.loadAnimationValidationScene()
            }
        }
    }
}

@Composable
fun RealityCaptureTab(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    onImportClicked: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EpicContentBg)
            .padding(horizontal = 34.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text("ASSET & MESH CAPTURE IMPORTER", color = EpicTextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.6.sp)
        Box(Modifier.fillMaxWidth().height(1.dp).background(EpicDivider))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            StudioActionCard(
                title = "Import 3D Models & Textures",
                subtitle = "Load OBJ meshes, PNG/JPG PBR textures, audio clips, or .asta scenes directly into your Content Browser.",
                buttonLabel = "Import File",
                icon = Icons.Outlined.UploadFile,
                modifier = Modifier.weight(1f),
                onClick = onImportClicked,
            )
            StudioActionCard(
                title = "Browse Project Library",
                subtitle = "Open any existing project or create a clean empty level with full PBR and shadow support.",
                buttonLabel = "Go to Library",
                icon = Icons.Outlined.FolderOpen,
                modifier = Modifier.weight(1f),
                onClick = { viewModel.setLauncherTab(LauncherTab.LIBRARY) },
            )
        }
    }
}

@Composable
private fun StudioActionCard(
    title: String,
    subtitle: String,
    buttonLabel: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(EpicCardBg)
            .border(1.dp, EpicDivider, RoundedCornerShape(6.dp))
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, tint = EpicGold, modifier = Modifier.size(34.dp))
        Text(title, color = EpicTextPrimary, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
        Text(subtitle, color = EpicTextSecondary, fontSize = 13.5.sp)
        Button(
            onClick = onClick,
            colors = ButtonDefaults.buttonColors(containerColor = EpicGold),
            shape = RoundedCornerShape(4.dp),
            modifier = Modifier.height(40.dp),
        ) {
            Text(buttonLabel, color = Color(0xFF141414), fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
    }
}
