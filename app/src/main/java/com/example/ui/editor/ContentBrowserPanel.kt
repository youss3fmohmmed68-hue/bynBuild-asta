package com.example.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.ArrowForward
import androidx.compose.material.icons.outlined.ArrowRight
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Schema
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SortByAlpha
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.AssetEntry
import com.example.engine.CharacterStudioMode
import com.example.engine.EditorDialogType
import com.example.engine.EditorUiState
import com.example.ui.EditorViewModel
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyanBright
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.SurfaceChip
import com.example.ui.theme.SurfaceInput
import com.example.ui.theme.TealSecondary
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.UeAddGreen
import com.example.ui.theme.UeContentGridBg
import com.example.ui.theme.UeFolderGold
import com.example.ui.theme.UeToolbarBg
import com.example.ui.theme.UeTreeBg

/**
 * Unreal Engine 5 Content Browser layout:
 * Left: Favorites / Project Tree (All blue-highlighted + indented gold folders) / Collections.
 * Right: + Add / Import / Save All / nav arrows / breadcrumbs / lock / gear,
 * Filter + Search All bar, flat-tab gold folder tiles + asset tiles, N items footer.
 */
@Composable
fun ContentBrowserPanel(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    onImportFile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val menuController = LocalEditorMenuController.current
    var addAnchor by remember { mutableStateOf(Rect.Zero) }
    var filterAnchor by remember { mutableStateOf(Rect.Zero) }
    var breadcrumbAnchor by remember { mutableStateOf(Rect.Zero) }
    var cbSettingsAnchor by remember { mutableStateOf(Rect.Zero) }
    var sortAscending by remember { mutableStateOf(true) }
    var navLocked by remember { mutableStateOf(false) }

    val displayedEntries = remember(uiState.assetEntries, sortAscending) {
        val sorted = uiState.assetEntries.sortedWith(
            compareByDescending<AssetEntry> { it.isDirectory }.thenBy { it.name.lowercase() }
        )
        if (sortAscending) sorted else sorted.reversed()
    }

    Row(
        modifier = modifier
            .fillMaxSize()
            .background(UeContentGridBg)
    ) {
        // ==================== LEFT FOLDER TREE ====================
        Column(
            modifier = Modifier
                .weight(0.21f)
                .fillMaxHeight()
                .background(UeTreeBg),
        ) {
            // Favorites header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(25.dp)
                    .background(Color(0xFF1A1A1A))
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.ArrowRight, null, tint = TextSecondary, modifier = Modifier.size(15.dp))
                    Text("Favorites", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                }
                Icon(Icons.Outlined.Search, null, tint = TextMuted, modifier = Modifier.size(13.dp))
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(BorderHairline))

            // Project tree header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(25.dp)
                    .background(Color(0xFF1A1A1A))
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.ArrowDropDown, null, tint = TextSecondary, modifier = Modifier.size(15.dp))
                    Text(
                        uiState.currentSceneName.ifBlank { "AstaProject" },
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(Icons.Outlined.Search, null, tint = TextMuted, modifier = Modifier.size(13.dp))
            }

            // Tree items
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 2.dp),
            ) {
                // "All" highlighted row matching UE5 screenshot
                item {
                    val allActive = uiState.currentFolder == "Content"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(22.dp)
                            .background(if (allActive) CyanPrimary else Color.Transparent)
                            .clickable { viewModel.openFolder("Content") }
                            .padding(start = 10.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            Icons.Outlined.Folder,
                            null,
                            tint = if (allActive) Color.White else UeFolderGold,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            "All",
                            fontSize = 10.5.sp,
                            fontWeight = if (allActive) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (allActive) Color.White else TextPrimary,
                        )
                    }
                }

                items(uiState.assetFolders) { folder ->
                    val depth = folder.count { it == '/' }
                    val label = folder.substringAfterLast('/')
                    val active = uiState.currentFolder == folder && folder != "Content"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(21.dp)
                            .background(if (active) CyanPrimary else Color.Transparent)
                            .clickable { viewModel.openFolder(folder) }
                            .padding(start = (16 + depth * 12).dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            Icons.Outlined.Folder,
                            null,
                            tint = if (active) Color.White else UeFolderGold,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = label,
                            fontSize = 10.sp,
                            color = if (active) Color.White else TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Collections footer bar
            Box(Modifier.fillMaxWidth().height(1.dp).background(BorderHairline))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(21.dp)
                    .background(Color(0xFF1A1A1A))
                    .padding(horizontal = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.ArrowRight, null, tint = TextSecondary, modifier = Modifier.size(13.dp))
                    Text("Collections", fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(
                        Icons.Outlined.Add,
                        "New Folder",
                        tint = TextSecondary,
                        modifier = Modifier.size(12.dp).clickable { viewModel.openDialog(EditorDialogType.CREATE_FOLDER) },
                    )
                    Icon(Icons.Outlined.Search, null, tint = TextMuted, modifier = Modifier.size(11.dp))
                }
            }
        }

        Box(Modifier.width(1.dp).fillMaxHeight().background(BorderHairline))

        // ==================== RIGHT ASSET AREA ====================
        Column(
            modifier = Modifier
                .weight(0.79f)
                .fillMaxHeight()
                .background(UeContentGridBg),
        ) {
            // Top Action & Breadcrumb Toolbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(30.dp)
                    .background(UeToolbarBg)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                // Green + Add button
                Row(
                    modifier = Modifier
                        .height(23.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color(0xFF1F2D1F))
                        .border(1.dp, Color(0xFF3E6B3E), RoundedCornerShape(3.dp))
                        .onGloballyPositioned { addAnchor = it.boundsInRoot() }
                        .clickable {
                            menuController?.open(
                                key = "cb_add_menu",
                                anchor = addAnchor,
                                items = listOf(
                                    InWindowMenuEntry.Action("New Folder...") { viewModel.openDialog(EditorDialogType.CREATE_FOLDER) },
                                    InWindowMenuEntry.Action("Create Character...") { viewModel.openCharacterStudio(CharacterStudioMode.CREATE_CHARACTER) },
                                    InWindowMenuEntry.Action("Open Vehicle Editor...") { viewModel.openVehicleEditor() },
                                    InWindowMenuEntry.Action("New Third Person Character") { viewModel.createPlayableCharacter() },
                                    InWindowMenuEntry.Action("New Skeleton (.askel)") {
                                        viewModel.createNewSkeletonAsset("Skel_Custom_${uiState.skeletonAssets.size + 1}")
                                        viewModel.openCharacterStudio(CharacterStudioMode.SKELETON_EDITOR)
                                    },
                                    InWindowMenuEntry.Action("New Animation Blueprint (.aabp)") {
                                        viewModel.createAnimBlueprint("ABP_Custom_${uiState.animBlueprints.size + 1}")
                                        viewModel.openCharacterStudio(CharacterStudioMode.ANIMATION_BLUEPRINT)
                                    },
                                    InWindowMenuEntry.Action("New PBR Material...") { viewModel.openDialog(EditorDialogType.CREATE_MATERIAL) },
                                    InWindowMenuEntry.Action("New Blueprint (.abp)") {
                                        viewModel.createNewBlueprint("BP_Asset_${uiState.blueprintAssets.size + 1}")
                                        viewModel.setBottomDockTab(4)
                                    },
                                    InWindowMenuEntry.Divider,
                                    InWindowMenuEntry.Action("Import 3D Asset (GLB / glTF / OBJ)...") { onImportFile() },
                                ),
                                minWidthDp = 220f,
                            )
                        }
                        .padding(horizontal = 8.dp)
                        .testTag("cb_new_folder_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(Icons.Filled.Add, null, tint = UeAddGreen, modifier = Modifier.size(14.dp))
                    Text("Add", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                }

                // Import
                CbToolbarButton(
                    icon = Icons.Outlined.UploadFile,
                    label = "Import",
                    testTag = "cb_import_button",
                    onClick = onImportFile,
                )

                // Save All
                CbToolbarButton(
                    icon = Icons.Filled.Save,
                    label = "Save All",
                    testTag = "cb_save_all_button",
                    onClick = { viewModel.saveAllProjectAssets() },
                )

                // Paste chip when clipboard holds an asset
                if (uiState.clipboardAssetPath != null) {
                    CbToolbarButton(
                        icon = Icons.Filled.Add,
                        label = if (uiState.clipboardAssetIsCut) "Move Here" else "Paste",
                        testTag = "cb_paste_button",
                        onClick = { viewModel.pasteAssetToCurrentFolder() },
                    )
                }

                // Circled Nav back / forward matching UE5 screenshot (←) (→)
                val canBack = !navLocked && (uiState.folderNavBackStack.isNotEmpty() || uiState.currentFolder.contains("/"))
                val canFwd = !navLocked && uiState.folderNavForwardStack.isNotEmpty()
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF202020))
                        .border(1.dp, if (canBack) Color(0xFF525252) else Color(0xFF323232), CircleShape)
                        .clickable(enabled = canBack) { viewModel.navigateFolderBack() }
                        .testTag("cb_back_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.ArrowBack,
                        contentDescription = "Back",
                        tint = if (canBack) TextPrimary else TextMuted.copy(alpha = 0.45f),
                        modifier = Modifier.size(11.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF202020))
                        .border(1.dp, if (canFwd) Color(0xFF525252) else Color(0xFF323232), CircleShape)
                        .clickable(enabled = canFwd) { viewModel.navigateFolderForward() }
                        .testTag("cb_forward_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.ArrowForward,
                        contentDescription = "Forward",
                        tint = if (canFwd) TextPrimary else TextMuted.copy(alpha = 0.45f),
                        modifier = Modifier.size(11.dp),
                    )
                }

                // Breadcrumb path well [All > ... ▾]
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(21.dp)
                        .background(SurfaceInput, RoundedCornerShape(3.dp))
                        .border(1.dp, BorderSubtle, RoundedCornerShape(3.dp))
                        .onGloballyPositioned { breadcrumbAnchor = it.boundsInRoot() }
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        val parts = uiState.currentFolder.split("/").filter { it.isNotBlank() }
                        Text(
                            "All",
                            fontSize = 9.sp,
                            color = TextPrimary,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.clickable(enabled = !navLocked) { viewModel.openFolder("Content") },
                        )
                        parts.drop(1).forEachIndexed { idx, seg ->
                            Text("›", fontSize = 9.5.sp, color = TextMuted)
                            val target = (listOf(parts.first()) + parts.drop(1).take(idx + 1)).joinToString("/")
                            Text(
                                seg,
                                fontSize = 9.sp,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.clickable(enabled = !navLocked) { viewModel.openFolder(target) },
                            )
                        }
                    }
                    Icon(
                        Icons.Outlined.ArrowDropDown,
                        contentDescription = "Browse Folders",
                        tint = TextSecondary,
                        modifier = Modifier
                            .size(14.dp)
                            .clickable(enabled = !navLocked) {
                                val folders = (listOf("Content") + uiState.assetFolders).distinct().take(16)
                                menuController?.open(
                                    key = "cb_breadcrumb_jump",
                                    anchor = breadcrumbAnchor,
                                    items = folders.map { folder ->
                                        val label = if (folder == "Content") "All (Content)" else folder.removePrefix("Content/")
                                        InWindowMenuEntry.Action("${if (uiState.currentFolder == folder) "● " else "   "}$label") {
                                            viewModel.openFolder(folder)
                                        }
                                    },
                                    minWidthDp = 175f,
                                )
                            },
                    )
                }

                // Lock & Settings gear icons
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (navLocked) Color(0xFF18314B) else Color.Transparent)
                        .then(if (navLocked) Modifier.border(1.dp, Color(0xFF389BFF), RoundedCornerShape(3.dp)) else Modifier)
                        .clickable { navLocked = !navLocked },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (navLocked) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                        contentDescription = "Lock Navigation",
                        tint = if (navLocked) Color(0xFF52ACFF) else TextSecondary,
                        modifier = Modifier.size(14.dp),
                    )
                }
                val cbGearOpen = menuController?.activeKey == "cb_settings_menu"
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (cbGearOpen) Color(0xFF233B57) else Color.Transparent)
                        .then(if (cbGearOpen) Modifier.border(1.dp, Color(0xFF389BFF), RoundedCornerShape(3.dp)) else Modifier)
                        .onGloballyPositioned { cbSettingsAnchor = it.boundsInRoot() }
                        .clickable {
                            menuController?.open(
                                key = "cb_settings_menu",
                                anchor = cbSettingsAnchor,
                                items = listOf(
                                    InWindowMenuEntry.Action("Refresh Asset Index") { viewModel.refreshContentBrowserFull() },
                                    InWindowMenuEntry.Divider,
                                    InWindowMenuEntry.Action("New Folder...") { viewModel.openDialog(EditorDialogType.CREATE_FOLDER) },
                                    InWindowMenuEntry.Action("New PBR Material...") { viewModel.openDialog(EditorDialogType.CREATE_MATERIAL) },
                                    InWindowMenuEntry.Action("New Blueprint (.abp)") {
                                        viewModel.createNewBlueprint("BP_Asset_${uiState.blueprintAssets.size + 1}")
                                        viewModel.setBottomDockTab(4)
                                    },
                                    InWindowMenuEntry.Divider,
                                    InWindowMenuEntry.Action("Sort Order: ${if (sortAscending) "A -> Z" else "Z -> A"}") {
                                        sortAscending = !sortAscending
                                    },
                                ),
                                minWidthDp = 185f,
                            )
                        }
                        .testTag("cb_settings_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.Settings,
                        contentDescription = "Content Browser Settings",
                        tint = if (cbGearOpen) Color.White else TextSecondary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }

            // Filter & Search Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(23.dp)
                    .background(UeContentGridBg)
                    .padding(horizontal = 5.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val filterActive = uiState.assetTypeFilter != "All" || menuController?.activeKey == "cb_filter"
                Row(
                    modifier = Modifier
                        .height(18.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (filterActive) Color(0xFF18314B) else SurfaceChip)
                        .then(if (filterActive) Modifier.border(1.dp, Color(0xFF389BFF), RoundedCornerShape(3.dp)) else Modifier)
                        .onGloballyPositioned { filterAnchor = it.boundsInRoot() }
                        .clickable {
                            menuController?.open(
                                key = "cb_filter",
                                anchor = filterAnchor,
                                items = listOf(
                                    "All",
                                    "Characters",
                                    "Vehicles",
                                    "Skeletal Meshes",
                                    "Static Meshes",
                                    "Skeletons",
                                    "Animations",
                                    "Animation Blueprints",
                                    "Materials",
                                    "Mesh",
                                    "Texture",
                                    "Blueprint",
                                    "Audio",
                                    "Scene",
                                ).map { f ->
                                    InWindowMenuEntry.Action("${if (uiState.assetTypeFilter == f) "● " else "   "}$f") {
                                        viewModel.setAssetTypeFilter(f)
                                    }
                                },
                                minWidthDp = 165f,
                            )
                        }
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.FilterAlt, "Filter", tint = if (filterActive) Color(0xFF52ACFF) else TextSecondary, modifier = Modifier.size(11.dp))
                    if (uiState.assetTypeFilter != "All") {
                        Text(uiState.assetTypeFilter, fontSize = 8.sp, color = Color.White, modifier = Modifier.padding(start = 2.dp))
                    }
                    Icon(Icons.Outlined.ArrowDropDown, null, tint = if (filterActive) Color(0xFF9CD0FF) else TextMuted, modifier = Modifier.size(10.dp))
                }

                // Search All dark pill well
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(18.dp)
                        .background(SurfaceInput, RoundedCornerShape(9.dp))
                        .border(1.dp, BorderSubtle, RoundedCornerShape(9.dp))
                        .padding(horizontal = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Search, null, tint = TextMuted, modifier = Modifier.size(10.dp))
                    Spacer(Modifier.width(4.dp))
                    BasicTextField(
                        value = uiState.assetSearchQuery,
                        onValueChange = { viewModel.setAssetSearch(it) },
                        singleLine = true,
                        textStyle = TextStyle(color = TextPrimary, fontSize = 9.sp),
                        cursorBrush = SolidColor(CyanPrimary),
                        decorationBox = { inner ->
                            if (uiState.assetSearchQuery.isEmpty()) Text("Search All", color = TextMuted, fontSize = 8.5.sp)
                            inner()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (!sortAscending) Color(0xFF18314B) else Color.Transparent)
                        .then(if (!sortAscending) Modifier.border(1.dp, Color(0xFF389BFF), RoundedCornerShape(3.dp)) else Modifier)
                        .clickable { sortAscending = !sortAscending },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.SortByAlpha,
                        contentDescription = "Sort Order",
                        tint = if (!sortAscending) Color(0xFF52ACFF) else TextSecondary,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }

            // ASTA 0.11 Quick Asset Categories Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1A1A1A))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 5.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val quickCats = listOf(
                    "Characters" to "Content/Characters",
                    "Male" to "Content/Characters/Male",
                    "Female" to "Content/Characters/Female",
                    "Clothing" to "Content/Characters/Clothing",
                    "Hair" to "Content/Characters/Hair",
                    "Heads" to "Content/Characters/Heads",
                    "Bodies" to "Content/Characters/Bodies",
                    "Skeletons" to "Content/Skeletons",
                    "Animations" to "Content/Animations",
                    "Character Materials" to "Content/Characters/Materials",
                    "Materials" to "Content/Materials",
                    "Textures" to "Content/Textures",
                )
                quickCats.forEach { (label, folder) ->
                    val selected = uiState.currentFolder.equals(folder, ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .height(20.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(if (selected) CyanPrimary.copy(alpha = 0.25f) else SurfaceChip)
                            .border(
                                1.dp,
                                if (selected) CyanBright else BorderSubtle,
                                RoundedCornerShape(3.dp),
                            )
                            .clickable { viewModel.openFolder(folder) }
                            .padding(horizontal = 7.dp)
                            .testTag("cb_cat_${label.lowercase().replace(' ', '_')}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            fontSize = 8.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) CyanBright else TextSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(BorderHairline))

            // Asset / Folder Grid
            if (displayedEntries.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        "Empty folder · Click + Add or Import to add assets.",
                        fontSize = 9.5.sp,
                        color = TextMuted,
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 68.dp),
                    contentPadding = PaddingValues(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) {
                    items(displayedEntries, key = { it.path }) { entry ->
                        UeAssetTile(
                            entry = entry,
                            selected = uiState.selectedAssetPath == entry.path,
                            thumbnailLoader = { path -> viewModel.loadAssetThumbnailBitmap(path) },
                            onSelect = { viewModel.selectAsset(entry.path) },
                            onActivate = { viewModel.activateAsset(entry) },
                        )
                    }
                }
            }

            // Inline selected asset action strip (shows only when an asset is selected)
            if (uiState.selectedAssetPath != null) {
                val selEntry = uiState.assetEntries.firstOrNull { it.path == uiState.selectedAssetPath }
                var moveAnchor by remember { mutableStateOf(Rect.Zero) }
                Box(Modifier.fillMaxWidth().height(1.dp).background(BorderHairline))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(19.dp)
                        .background(Color(0xFF171717))
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        uiState.selectedAssetPath.substringAfterLast('/'),
                        fontSize = 8.5.sp,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (selEntry != null && !selEntry.isDirectory) {
                        Text(
                            "Preview",
                            fontSize = 8.sp,
                            color = TextSecondary,
                            modifier = Modifier.clickable { viewModel.openAssetPreview(selEntry) }.testTag("cb_preview_button"),
                        )
                        Text(
                            "Drop",
                            fontSize = 8.sp,
                            color = CyanBright,
                            modifier = Modifier.clickable {
                                viewModel.startAssetDrag(uiState.selectedAssetPath)
                                viewModel.dropAssetIntoViewport()
                            },
                        )
                    }
                    Text(
                        "Copy",
                        fontSize = 8.sp,
                        color = TextSecondary,
                        modifier = Modifier.clickable { viewModel.copyAssetToClipboard(uiState.selectedAssetPath) }.testTag("cb_copy_button"),
                    )
                    Text(
                        "Cut",
                        fontSize = 8.sp,
                        color = TextSecondary,
                        modifier = Modifier.clickable { viewModel.cutAssetToClipboard(uiState.selectedAssetPath) }.testTag("cb_cut_button"),
                    )
                    Box(modifier = Modifier.onGloballyPositioned { moveAnchor = it.boundsInRoot() }) {
                        Text(
                            "Move ▾",
                            fontSize = 8.sp,
                            color = TextSecondary,
                            modifier = Modifier.clickable {
                                val targets = uiState.assetFolders.filter { it.startsWith("Content/") && it != uiState.currentFolder }.take(12)
                                menuController?.open(
                                    key = "cb_move_to",
                                    anchor = moveAnchor,
                                    items = targets.map { dst ->
                                        InWindowMenuEntry.Action("-> $dst") {
                                            viewModel.moveAssetToFolder(uiState.selectedAssetPath, dst)
                                        }
                                    }.ifEmpty { listOf(InWindowMenuEntry.Action("No target folders", enabled = false) {}) },
                                    minWidthDp = 175f,
                                )
                            }.testTag("cb_move_button"),
                        )
                    }
                    Text(
                        "Rename",
                        fontSize = 8.sp,
                        color = TextSecondary,
                        modifier = Modifier.clickable { viewModel.openDialog(EditorDialogType.RENAME_ASSET) }.testTag("cb_rename_button"),
                    )
                    Text(
                        "Spawn",
                        fontSize = 8.sp,
                        color = CyanBright,
                        modifier = Modifier.clickable {
                            val entry = displayedEntries.firstOrNull { it.path == uiState.selectedAssetPath }
                            if (entry != null) viewModel.activateAsset(entry)
                        }.testTag("cb_spawn_button"),
                    )
                    Text(
                        "Dup",
                        fontSize = 8.sp,
                        color = TextSecondary,
                        modifier = Modifier.clickable { viewModel.duplicateSelectedAsset() },
                    )
                    Text(
                        "Delete",
                        fontSize = 8.sp,
                        color = StatusDanger,
                        modifier = Modifier.clickable { viewModel.requestDeleteAsset(uiState.selectedAssetPath) }.testTag("cb_delete_button"),
                    )
                }
            }

            // Footer item count matching UE5 screenshot
            Box(Modifier.fillMaxWidth().height(1.dp).background(BorderHairline))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(17.dp)
                    .background(Color(0xFF161616))
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${displayedEntries.size} ${if (displayedEntries.size == 1) "item" else "items"}",
                    fontSize = 8.5.sp,
                    color = TextSecondary,
                )
            }
        }
    }
}

@Composable
private fun CbToolbarButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    testTag: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .height(23.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(Color(0xFF282828))
            .border(1.dp, Color(0xFF3A3A3A), RoundedCornerShape(3.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, label, tint = TextPrimary.copy(alpha = 0.9f), modifier = Modifier.size(13.dp))
        Text(label, fontSize = 10.sp, color = TextPrimary, maxLines = 1)
    }
}

@Composable
private fun UeAssetTile(
    entry: AssetEntry,
    selected: Boolean,
    thumbnailLoader: ((String) -> android.graphics.Bitmap?)? = null,
    onSelect: () -> Unit,
    onActivate: () -> Unit,
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(3.dp))
            .background(if (selected) CyanPrimary.copy(alpha = 0.28f) else Color.Transparent)
            .border(
                width = if (selected) 1.dp else 0.dp,
                color = if (selected) CyanPrimary else Color.Transparent,
                shape = RoundedCornerShape(3.dp),
            )
            .clickable { if (selected) onActivate() else onSelect() }
            .padding(vertical = 4.dp, horizontal = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (entry.isDirectory) {
            // Flat-tab UE5 gold folder icon matching screenshot
            Canvas(modifier = Modifier.size(width = 58.dp, height = 46.dp)) {
                val w = size.width
                val h = size.height
                val tabPath = Path().apply {
                    moveTo(0f, h * 0.22f)
                    lineTo(0f, h * 0.08f)
                    lineTo(w * 0.40f, h * 0.08f)
                    lineTo(w * 0.50f, h * 0.22f)
                    lineTo(w, h * 0.22f)
                    lineTo(w, h * 0.94f)
                    lineTo(0f, h * 0.94f)
                    close()
                }
                drawPath(tabPath, color = Color(0xFF9C763C))
                drawRoundRect(
                    color = UeFolderGold,
                    topLeft = Offset(0f, h * 0.26f),
                    size = Size(w, h * 0.68f),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                )
            }
        } else {
            val thumbnailBitmap = remember(entry.path) {
                thumbnailLoader?.invoke(entry.path)?.asImageBitmap()
            }
            val (icon, tint) = when {
                entry.extension in listOf("png", "jpg", "jpeg", "webp") -> Icons.Outlined.Image to TealSecondary
                entry.extension in listOf("amesh", "obj", "gltf", "glb") -> Icons.Outlined.ViewInAr to CyanBright
                entry.extension in listOf("aanim", "aretarget") -> Icons.Outlined.Animation to Color(0xFF38BDF8)
                entry.extension == "askel" -> Icons.Outlined.AccessibilityNew to UeFolderGold
                entry.extension == "achar" || entry.name.endsWith(".achar.json", ignoreCase = true) -> Icons.Outlined.AccessibilityNew to CyanBright
                entry.extension == "aabp" -> Icons.Outlined.Schema to Color(0xFF38BDF8)
                entry.extension == "amat" -> Icons.Outlined.Palette to Color(0xFFC084FC)
                entry.extension == "asta" -> Icons.Outlined.Schema to Color(0xFF4ADE80)
                entry.extension == "abp" -> Icons.Outlined.Schema to CyanPrimary
                entry.extension in listOf("mp3", "wav", "ogg") -> Icons.Outlined.AudioFile to Color(0xFFFB923C)
                else -> Icons.Outlined.Description to TextSecondary
            }
            Box(
                modifier = Modifier
                    .size(width = 58.dp, height = 46.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(0xFF141414))
                    .border(1.dp, BorderSubtle, RoundedCornerShape(3.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (thumbnailBitmap != null) {
                    Image(
                        bitmap = thumbnailBitmap,
                        contentDescription = entry.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(icon, entry.name, tint = tint, modifier = Modifier.size(26.dp))
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = entry.name,
            fontSize = 10.sp,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}
