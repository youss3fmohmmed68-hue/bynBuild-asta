package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Schema
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.AssetEntry
import com.example.engine.EditorDialogType
import com.example.engine.EditorUiState
import com.example.ui.EditorViewModel
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyanBright
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.SurfaceChip
import com.example.ui.theme.SurfaceHeader
import com.example.ui.theme.SurfaceInput
import com.example.ui.theme.SurfacePanel
import com.example.ui.theme.TealSecondary
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun ContentBrowserPanel(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    onImportFile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(SurfacePanel)
            .border(BorderStroke(1.dp, BorderSubtle))
    ) {
        // Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .background(SurfaceHeader)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "CONTENT BROWSER",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.9.sp, fontWeight = FontWeight.SemiBold),
                    color = TextPrimary,
                )
                Text(
                    text = uiState.currentFolder,
                    style = MaterialTheme.typography.labelSmall,
                    color = CyanBright,
                    maxLines = 1,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                BrowserChipButton(Icons.Outlined.UploadFile, "Import", "cb_import_button", onImportFile)
                BrowserChipButton(Icons.Outlined.CreateNewFolder, "Folder", "cb_new_folder_button") {
                    viewModel.openDialog(EditorDialogType.CREATE_FOLDER)
                }
                BrowserChipButton(Icons.Outlined.Palette, "Material", "cb_new_material_button") {
                    viewModel.openDialog(EditorDialogType.CREATE_MATERIAL)
                }
                if (uiState.selectedAssetPath != null) {
                    BrowserChipButton(Icons.Outlined.DriveFileRenameOutline, "Rename", "cb_rename_button") {
                        viewModel.openDialog(EditorDialogType.RENAME_ASSET)
                    }
                    BrowserChipButton(Icons.Outlined.Delete, "Delete", "cb_delete_button") {
                        viewModel.deleteSelectedAsset()
                    }
                }
            }
        }

        // Body: Folder tree left + Asset tiles grid right
        Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
            // Folder tree
            LazyColumn(
                modifier = Modifier
                    .width(156.dp)
                    .fillMaxHeight()
                    .background(SurfaceInput)
                    .padding(vertical = 4.dp, horizontal = 4.dp),
            ) {
                items(uiState.assetFolders) { folder ->
                    val depth = folder.count { it == '/' }
                    val label = folder.substringAfterLast('/')
                    val active = uiState.currentFolder == folder
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(24.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (active) CyanContainer else Color.Transparent)
                            .clickable { viewModel.openFolder(folder) }
                            .padding(start = (6 + depth * 10).dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            Icons.Outlined.Folder,
                            null,
                            tint = if (active) CyanPrimary else AmberTertiary.copy(alpha = 0.8f),
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = if (active) TextPrimary else TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(BorderSubtle))

            // Asset grid
            if (uiState.assetEntries.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    Text(
                        "Empty folder · Import PNG/JPG/OBJ or create a folder/material.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 84.dp),
                    contentPadding = PaddingValues(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) {
                    items(uiState.assetEntries, key = { it.path }) { entry ->
                        AssetTile(
                            entry = entry,
                            selected = uiState.selectedAssetPath == entry.path,
                            onSelect = { viewModel.selectAsset(entry.path) },
                            onActivate = { viewModel.activateAsset(entry) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AssetTile(
    entry: AssetEntry,
    selected: Boolean,
    onSelect: () -> Unit,
    onActivate: () -> Unit,
) {
    val (icon, tint) = when {
        entry.isDirectory -> Icons.Outlined.Folder to AmberTertiary
        entry.extension in listOf("png", "jpg", "jpeg", "webp") -> Icons.Outlined.Image to TealSecondary
        entry.extension in listOf("amesh", "obj") -> Icons.Outlined.ViewInAr to CyanPrimary
        entry.extension == "aanim" -> Icons.Outlined.Animation to Color(0xFF38BDF8)
        entry.extension == "askel" -> Icons.Outlined.AccessibilityNew to AmberTertiary
        entry.extension == "amat" -> Icons.Outlined.Palette to Color(0xFFC084FC)
        entry.extension == "asta" -> Icons.Outlined.Schema to Color(0xFF4ADE80)
        entry.extension in listOf("mp3", "wav", "ogg") -> Icons.Outlined.AudioFile to Color(0xFFFB923C)
        else -> Icons.Outlined.Description to TextSecondary
    }

    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) CyanContainer else SurfaceChip)
            .border(1.dp, if (selected) CyanPrimary else BorderSubtle, RoundedCornerShape(6.dp))
            .clickable {
                if (selected) onActivate() else onSelect()
            }
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, entry.name, tint = tint, modifier = Modifier.size(26.dp))
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = entry.name,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun BrowserChipButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    testTag: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .height(22.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(SurfaceChip)
            .border(1.dp, BorderSubtle, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(icon, label, tint = CyanBright, modifier = Modifier.size(12.dp))
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp), color = TextPrimary, maxLines = 1)
    }
}
