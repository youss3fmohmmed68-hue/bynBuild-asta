package com.example.ui.editor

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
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
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Save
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
                        .background(UeAddGreen.copy(alpha = 0.22f))
                        .border(1.dp, UeAddGreen.copy(alpha = 0.7f), RoundedCornerShape(3.dp))
                        .onGloballyPositioned { addAnchor = it.boundsInRoot() }
                        .clickable {
                            menuController?.open(
                                key = "cb_add_menu",
                                anchor = addAnchor,
                                items = listOf(
                                    InWindowMenuEntry.Action("New Folder...") { viewModel.openDialog(EditorDialogType.CREATE_FOLDER) },
                                    InWindowMenuEntry.Action("New PBR Material...") { viewModel.openDialog(EditorDialogType.CREATE_MATERIAL) },
                                    InWindowMenuEntry.Action("New Blueprint (.abp)") {
                                        viewModel.createNewBlueprint("BP_Asset_${uiState.blueprintAssets.size + 1}")
                                        viewModel.setBottomDockTab(4)
                                    },
                                    InWindowMenuEntry.Divider,
                                    InWindowMenuEntry.Action("Import Asset File...") { onImportFile() },
                                ),
                                minWidthDp = 180f,
                            )
                        }
                        .padding(horizontal = 8.dp)
                        .testTag("cb_new_folder_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(Icons.Outlined.Add, null, tint = UeAddGreen, modifier = Modifier.size(14.dp))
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
                    icon = Icons.Outlined.Save,
                    label = "Save All",
                    testTag = "cb_save_all_button",
                    onClick = { viewModel.saveScene(uiState.currentSceneName) },
                )

                // Nav back / forward
                Icon(
                    Icons.Outlined.ArrowBack,
                    contentDescription = "Parent Folder",
                    tint = if (uiState.currentFolder.contains("/")) TextSecondary else TextMuted.copy(alpha = 0.4f),
                    modifier = Modifier
                        .size(13.dp)
                        .clickable {
                            if (uiState.currentFolder.contains("/")) {
                                viewModel.openFolder(uiState.currentFolder.substringBeforeLast('/'))
                            }
                        },
                )
                Icon(
                    Icons.Outlined.ArrowForward,
                    contentDescription = "Forward",
                    tint = TextMuted.copy(alpha = 0.4f),
                    modifier = Modifier.size(13.dp),
                )

                // Breadcrumb path well
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(18.dp)
                        .background(SurfaceInput, RoundedCornerShape(3.dp))
                        .border(1.dp, BorderSubtle, RoundedCornerShape(3.dp))
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    val parts = uiState.currentFolder.split("/").filter { it.isNotBlank() }
                    Text(
                        "All",
                        fontSize = 8.5.sp,
                        color = TextPrimary,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.clickable { viewModel.openFolder("Content") },
                    )
                    parts.drop(1).forEachIndexed { idx, seg ->
                        Text("›", fontSize = 9.sp, color = TextMuted)
                        val target = (listOf(parts.first()) + parts.drop(1).take(idx + 1)).joinToString("/")
                        Text(
                            seg,
                            fontSize = 8.5.sp,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable { viewModel.openFolder(target) },
                        )
                    }
                }

                // Lock & gear icons
                Icon(
                    Icons.Outlined.Lock,
                    contentDescription = "Lock Navigation",
                    tint = if (navLocked) CyanBright else TextMuted,
                    modifier = Modifier.size(12.dp).clickable { navLocked = !navLocked },
                )
                Icon(
                    Icons.Outlined.Settings,
                    contentDescription = "Browser Settings",
                    tint = TextMuted,
                    modifier = Modifier.size(12.dp).clickable { viewModel.openDialog(EditorDialogType.CREATE_MATERIAL) },
                )
            }

            // Filter & Search Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
                    .background(UeContentGridBg)
                    .padding(horizontal = 5.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier
                        .height(17.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(SurfaceChip)
                        .onGloballyPositioned { filterAnchor = it.boundsInRoot() }
                        .clickable {
                            menuController?.open(
                                key = "cb_filter",
                                anchor = filterAnchor,
                                items = listOf("All", "Mesh", "Texture", "Material", "Blueprint", "Audio", "Scene").map { f ->
                                    InWindowMenuEntry.Action("${if (uiState.assetTypeFilter == f) "● " else "   "}$f") {
                                        viewModel.setAssetTypeFilter(f)
                                    }
                                },
                                minWidthDp = 120f,
                            )
                        }
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.FilterAlt, "Filter", tint = TextSecondary, modifier = Modifier.size(11.dp))
                    if (uiState.assetTypeFilter != "All") {
                        Text(uiState.assetTypeFilter, fontSize = 8.sp, color = CyanBright, modifier = Modifier.padding(start = 2.dp))
                    }
                    Icon(Icons.Outlined.ArrowDropDown, null, tint = TextMuted, modifier = Modifier.size(10.dp))
                }

                // Search All dark well
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(17.dp)
                        .background(SurfaceInput, RoundedCornerShape(3.dp))
                        .border(1.dp, BorderSubtle, RoundedCornerShape(3.dp))
                        .padding(horizontal = 5.dp),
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

                Icon(
                    Icons.Outlined.SortByAlpha,
                    contentDescription = "Sort Order",
                    tint = TextSecondary,
                    modifier = Modifier.size(13.dp).clickable { sortAscending = !sortAscending },
                )
            }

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
                            onSelect = { viewModel.selectAsset(entry.path) },
                            onActivate = { viewModel.activateAsset(entry) },
                        )
                    }
                }
            }

            // Inline selected asset action strip (shows only when an asset is selected)
            if (uiState.selectedAssetPath != null) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(BorderHairline))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(19.dp)
                        .background(Color(0xFF171717))
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        uiState.selectedAssetPath.substringAfterLast('/'),
                        fontSize = 8.5.sp,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "Drop",
                        fontSize = 8.5.sp,
                        color = CyanBright,
                        modifier = Modifier.clickable {
                            viewModel.startAssetDrag(uiState.selectedAssetPath)
                            viewModel.dropAssetIntoViewport()
                        },
                    )
                    Text(
                        "Rename",
                        fontSize = 8.5.sp,
                        color = TextSecondary,
                        modifier = Modifier.clickable { viewModel.openDialog(EditorDialogType.RENAME_ASSET) }.testTag("cb_rename_button"),
                    )
                    Text(
                        "Dup",
                        fontSize = 8.5.sp,
                        color = TextSecondary,
                        modifier = Modifier.clickable { viewModel.duplicateSelectedAsset() },
                    )
                    Text(
                        "Delete",
                        fontSize = 8.5.sp,
                        color = StatusDanger,
                        modifier = Modifier.clickable { viewModel.deleteSelectedAsset() }.testTag("cb_delete_button"),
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
            .background(SurfaceChip)
            .border(1.dp, BorderSubtle, RoundedCornerShape(3.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, label, tint = TextSecondary, modifier = Modifier.size(13.dp))
        Text(label, fontSize = 10.sp, color = TextPrimary, maxLines = 1)
    }
}

@Composable
private fun UeAssetTile(
    entry: AssetEntry,
    selected: Boolean,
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
            val (icon, tint) = when {
                entry.extension in listOf("png", "jpg", "jpeg", "webp") -> Icons.Outlined.Image to TealSecondary
                entry.extension in listOf("amesh", "obj") -> Icons.Outlined.ViewInAr to CyanBright
                entry.extension == "aanim" -> Icons.Outlined.Animation to Color(0xFF38BDF8)
                entry.extension == "askel" -> Icons.Outlined.AccessibilityNew to UeFolderGold
                entry.extension == "amat" -> Icons.Outlined.Palette to Color(0xFFC084FC)
                entry.extension == "asta" -> Icons.Outlined.Schema to Color(0xFF4ADE80)
                entry.extension == "abp" -> Icons.Outlined.Schema to CyanPrimary
                entry.extension in listOf("mp3", "wav", "ogg") -> Icons.Outlined.AudioFile to Color(0xFFFB923C)
                else -> Icons.Outlined.Description to TextSecondary
            }
            Box(
                modifier = Modifier
                    .size(width = 58.dp, height = 46.dp)
                    .background(Color(0xFF141414), RoundedCornerShape(3.dp))
                    .border(1.dp, BorderSubtle, RoundedCornerShape(3.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, entry.name, tint = tint, modifier = Modifier.size(26.dp))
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
