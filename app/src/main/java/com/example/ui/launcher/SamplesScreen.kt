package com.example.ui.launcher

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.CURRENT_ASTA_ENGINE_VERSION
import com.example.engine.EditorUiState
import com.example.engine.SampleCategory
import com.example.engine.SampleCompatibility
import com.example.engine.SampleDownloadState
import com.example.engine.SampleInstallStatus
import com.example.engine.SampleProjectItem
import com.example.engine.SettingsRepository
import com.example.ui.EditorViewModel

@Composable
internal fun sampleCategoryAccent(category: SampleCategory): Color = when (category) {
    SampleCategory.GAME_SAMPLES -> EpicGold
    SampleCategory.ENVIRONMENT_SAMPLES -> Color(0xFF4F8FF7)
    SampleCategory.CHARACTER_SAMPLES -> Color(0xFFE073A8)
    SampleCategory.ANIMATION_SAMPLES -> Color(0xFF9E7BF5)
    SampleCategory.PHYSICS_SAMPLES -> Color(0xFF45C486)
    SampleCategory.VEHICLE_SAMPLES -> Color(0xFFEBA634)
    SampleCategory.LIGHTING_MATERIALS -> Color(0xFF3FB8D6)
    SampleCategory.BLUEPRINT_SAMPLES -> Color(0xFFEF6C57)
}

@Composable
fun SamplesCenterScreen(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
) {
    val detailSample = uiState.selectedSampleDetail
    if (detailSample != null) {
        SampleDetailScreen(
            sample = detailSample,
            downloadState = uiState.sampleDownloadStates[detailSample.id],
            onBack = { viewModel.closeSampleDetail() },
            onDownload = { viewModel.downloadSample(detailSample) },
            onPauseDownload = { viewModel.pauseSampleDownload(detailSample.id) },
            onCancelDownload = { viewModel.cancelSampleDownload(detailSample.id) },
            onRemoveDownload = { viewModel.removeDownloadedSample(detailSample) },
            onCreateProject = { viewModel.showCreateProjectFromSampleDialog(detailSample) },
        )
    } else {
        SamplesOverviewContent(uiState = uiState, viewModel = viewModel)
    }

    uiState.createProjectFromSampleTarget?.let { target ->
        CreateProjectFromSampleDialog(
            sample = target,
            isCreating = uiState.isCreatingSampleProject,
            isDownloaded = uiState.sampleDownloadStates[target.id]?.status == SampleInstallStatus.DOWNLOADED,
            onConfirm = { projectName ->
                viewModel.createProjectFromSample(target, projectName)
            },
            onDismiss = {
                if (!uiState.isCreatingSampleProject) {
                    viewModel.showCreateProjectFromSampleDialog(null)
                }
            },
        )
    }
}

@Composable
private fun SamplesOverviewContent(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
) {
    val query = uiState.sampleSearchQuery
    val selectedCategory = uiState.selectedSampleCategory

    val compatibleSamples = remember(uiState.samplesList) {
        uiState.samplesList.filter { SampleCompatibility.isCompatible(it.requiredEngineVersion, CURRENT_ASTA_ENGINE_VERSION) }
    }
    val featuredSamples = remember(compatibleSamples) {
        compatibleSamples.filter { it.isFeatured }
    }
    val filteredSamples = remember(compatibleSamples, query, selectedCategory) {
        val q = query.trim()
        compatibleSamples.filter { s ->
            val catOk = selectedCategory == null || s.category == selectedCategory
            val qOk = q.isEmpty() ||
                s.name.contains(q, ignoreCase = true) ||
                s.shortDescription.contains(q, ignoreCase = true) ||
                s.category.displayName.contains(q, ignoreCase = true) ||
                s.systemsUsed.any { it.contains(q, ignoreCase = true) }
            catOk && qOk
        }
    }
    val downloadedCount = remember(uiState.sampleDownloadStates) {
        uiState.sampleDownloadStates.values.count { it.status == SampleInstallStatus.DOWNLOADED }
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(295.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        contentPadding = PaddingValues(horizontal = 28.dp, vertical = 20.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(EpicContentBg),
    ) {
        // 1. Header & Search Toolbar
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "SAMPLES",
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp,
                        )
                        Surface(
                            shape = RoundedCornerShape(3.dp),
                            color = Color(0xFF1E2B22),
                            modifier = Modifier.border(0.75.dp, EpicOnlineGreen, RoundedCornerShape(3.dp)),
                        ) {
                            Text(
                                text = "ASTA $CURRENT_ASTA_ENGINE_VERSION COMPATIBLE",
                                color = EpicOnlineGreen,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            )
                        }
                        if (downloadedCount > 0) {
                            Surface(
                                shape = RoundedCornerShape(3.dp),
                                color = Color(0xFF282315),
                                modifier = Modifier.border(0.75.dp, EpicGold, RoundedCornerShape(3.dp)),
                            ) {
                                Text(
                                    text = "$downloadedCount DOWNLOADED",
                                    color = EpicGold,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text = "Direct HTTPS downloads (Khronos glTF-Sample-Assets) · Real network transfer, Range pause/resume & SHA-256 verification.",
                        color = EpicTextSecondary,
                        fontSize = 12.sp,
                    )
                }

                // Dark Search Field matching Unreal Launcher
                OutlinedTextField(
                    value = query,
                    onValueChange = { viewModel.setSampleSearchQuery(it) },
                    placeholder = { Text("Search Samples", color = EpicTextMuted, fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = EpicTextMuted, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { viewModel.setSampleSearchQuery("") }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search", tint = EpicTextSecondary, modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EpicGold,
                        unfocusedBorderColor = EpicDivider,
                        focusedContainerColor = Color(0xFF232323),
                        unfocusedContainerColor = Color(0xFF232323),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = EpicTextPrimary,
                        cursorColor = EpicGold,
                    ),
                    modifier = Modifier.width(290.dp).height(50.dp).testTag("samples_search_input"),
                )
            }
        }

        // 2. FEATURED SAMPLES Carousel (when not searching deeply)
        if (query.isBlank() && selectedCategory == null && featuredSamples.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Featured Samples",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "${featuredSamples.size} Highlighted Projects",
                            color = EpicTextMuted,
                            fontSize = 11.5.sp,
                        )
                    }
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        items(featuredSamples, key = { it.id }) { sample ->
                            FeaturedSampleCard(
                                sample = sample,
                                downloadState = uiState.sampleDownloadStates[sample.id],
                                onViewSample = { viewModel.openSampleDetail(sample) },
                            )
                        }
                    }
                }
            }
        }

        // 3. SAMPLE CATEGORIES Filter Strip (All + all 8 Categories)
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HorizontalDivider(color = EpicDivider)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SampleCategoryChip(
                        label = "All Samples (${compatibleSamples.size})",
                        selected = selectedCategory == null,
                        accent = EpicGold,
                        onClick = { viewModel.setSampleCategoryFilter(null) },
                        testTag = "samples_filter_all",
                    )
                    SampleCategory.entries.forEach { cat ->
                        val count = compatibleSamples.count { it.category == cat }
                        SampleCategoryChip(
                            label = "${cat.displayName} ($count)",
                            selected = selectedCategory == cat,
                            accent = sampleCategoryAccent(cat),
                            onClick = { viewModel.setSampleCategoryFilter(cat) },
                            testTag = "samples_filter_${cat.name.lowercase()}",
                        )
                    }
                }
            }
        }

        // 4. Sample Cards Grid (or empty search state)
        if (filteredSamples.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(EpicCardBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "No compatible samples match your filter.",
                            color = EpicTextSecondary,
                            fontSize = 15.sp,
                        )
                        OutlinedButton(
                            onClick = {
                                viewModel.setSampleSearchQuery("")
                                viewModel.setSampleCategoryFilter(null)
                            },
                            shape = RoundedCornerShape(4.dp),
                        ) {
                            Text("Reset Filters", color = EpicGold)
                        }
                    }
                }
            }
        } else {
            items(filteredSamples, key = { it.id }) { sample ->
                SampleGridCard(
                    sample = sample,
                    downloadState = uiState.sampleDownloadStates[sample.id],
                    onOpenDetail = { viewModel.openSampleDetail(sample) },
                    onDownload = { viewModel.downloadSample(sample) },
                    onPauseDownload = { viewModel.pauseSampleDownload(sample.id) },
                    onCancelDownload = { viewModel.cancelSampleDownload(sample.id) },
                    onRemoveDownload = { viewModel.removeDownloadedSample(sample) },
                    onCreateProject = { viewModel.showCreateProjectFromSampleDialog(sample) },
                )
            }
        }
    }
}

@Composable
private fun FeaturedSampleCard(
    sample: SampleProjectItem,
    downloadState: SampleDownloadState?,
    onViewSample: () -> Unit,
) {
    val accent = sampleCategoryAccent(sample.category)
    val isDownloaded = downloadState?.status == SampleInstallStatus.DOWNLOADED

    Box(
        modifier = Modifier
            .width(380.dp)
            .height(216.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(EpicCardBg)
            .border(1.dp, EpicDivider, RoundedCornerShape(4.dp))
            .clickable(onClick = onViewSample)
            .testTag("featured_sample_${sample.id}"),
    ) {
        NewsCoverImage(
            imageSource = sample.coverImageKey,
            contentDescription = sample.name,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0x55000000), Color(0x66000000), Color(0xE60D0D0D))
                    )
                )
        )

        // Top badges
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(shape = RoundedCornerShape(2.dp), color = accent) {
                Text(
                    text = sample.category.badgeCode,
                    color = Color(0xFF111111),
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
            if (isDownloaded) {
                Surface(shape = RoundedCornerShape(2.dp), color = Color(0xCC122818)) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Default.CheckCircle, null, tint = EpicOnlineGreen, modifier = Modifier.size(11.dp))
                        Text("DOWNLOADED", color = EpicOnlineGreen, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Bottom info + View Sample button
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = sample.name,
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = sample.shortDescription,
                color = Color(0xFFD0D0D0),
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 16.sp,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${sample.sizeMb} MB  ·  ASTA ${sample.requiredEngineVersion}",
                    color = Color(0xFFB4B4B4),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
                Button(
                    onClick = onViewSample,
                    colors = ButtonDefaults.buttonColors(containerColor = EpicGold),
                    shape = RoundedCornerShape(3.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp).testTag("featured_view_sample_${sample.id}"),
                ) {
                    Text("View Sample", color = Color(0xFF141414), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SampleGridCard(
    sample: SampleProjectItem,
    downloadState: SampleDownloadState?,
    onOpenDetail: () -> Unit,
    onDownload: () -> Unit,
    onPauseDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onRemoveDownload: () -> Unit,
    onCreateProject: () -> Unit,
) {
    val status = downloadState?.status ?: SampleInstallStatus.NOT_DOWNLOADED
    val isDownloading = status == SampleInstallStatus.DOWNLOADING || status == SampleInstallStatus.VERIFYING
    val isPaused = status == SampleInstallStatus.PAUSED
    val isDownloaded = status == SampleInstallStatus.DOWNLOADED
    val accent = sampleCategoryAccent(sample.category)

    Card(
        shape = RoundedCornerShape(5.dp),
        colors = CardDefaults.cardColors(containerColor = EpicCardBg),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, EpicDivider, RoundedCornerShape(5.dp))
            .clickable(onClick = onOpenDetail)
            .testTag("sample_card_${sample.id}"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Project Thumbnail
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f),
            ) {
                NewsCoverImage(
                    imageSource = sample.coverImageKey,
                    contentDescription = sample.name,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0x55000000), Color.Transparent, Color(0xBB000000))
                            )
                        )
                )
                Surface(
                    shape = RoundedCornerShape(2.dp),
                    color = accent,
                    modifier = Modifier.align(Alignment.TopStart).padding(10.dp),
                ) {
                    Text(
                        text = sample.category.badgeCode,
                        color = Color(0xFF111111),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
                if (isDownloaded) {
                    IconButton(
                        onClick = onRemoveDownload,
                        modifier = Modifier.align(Alignment.TopEnd).testTag("sample_remove_${sample.id}"),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(0xB3121212)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Remove download", tint = Color(0xFFFF867A), modifier = Modifier.size(15.dp))
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${sample.sizeMb} MB", color = EpicTextPrimary, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                    Text("ASTA ${sample.requiredEngineVersion}", color = EpicGold, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Details & Actions
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = sample.name,
                    color = Color.White,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = sample.shortDescription,
                    color = EpicTextSecondary,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 16.sp,
                )

                // Live Download / Pause / Verify Progress Bar
                if (isDownloading && downloadState != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(
                            progress = { downloadState.progress },
                            color = EpicGold,
                            trackColor = EpicDivider,
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${(downloadState.progress * 100).toInt()}% · ${downloadState.statusMessage}",
                                color = EpicGold,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "Cancel",
                                color = Color(0xFFFF867A),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clickable(onClick = onCancelDownload)
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                            )
                        }
                    }
                } else if (isPaused && downloadState != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Paused · ${SettingsRepository.formatBytes(downloadState.downloadedBytes)} saved",
                            color = EpicGold,
                            fontSize = 10.5.sp,
                            maxLines = 1,
                        )
                        Text(
                            text = "Cancel",
                            color = Color(0xFFFF867A),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clickable(onClick = onCancelDownload)
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                    }
                } else if (isDownloaded) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(Icons.Default.VerifiedUser, null, tint = EpicOnlineGreen, modifier = Modifier.size(13.dp))
                        val sizeText = if ((downloadState?.archiveBytes ?: 0L) > 0L) {
                            SettingsRepository.formatBytes(downloadState!!.archiveBytes)
                        } else "${sample.sizeMb} MB"
                        Text("Downloaded ($sizeText) · SHA-256 OK", color = EpicOnlineGreen, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                    }
                } else if (status == SampleInstallStatus.ERROR) {
                    Text(
                        text = downloadState?.errorMessage ?: "Download failed",
                        color = Color(0xFFFF7A6A),
                        fontSize = 10.5.sp,
                        maxLines = 2,
                    )
                }

                // Dual Action Buttons: Download/Pause/Resume + Create Project
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { if (isDownloading && status == SampleInstallStatus.DOWNLOADING) onPauseDownload() else onDownload() },
                        enabled = status != SampleInstallStatus.VERIFYING,
                        shape = RoundedCornerShape(3.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f).height(36.dp).testTag("sample_download_${sample.id}"),
                    ) {
                        Icon(
                            imageVector = when {
                                status == SampleInstallStatus.DOWNLOADING -> Icons.Default.Pause
                                isDownloaded -> Icons.Default.CheckCircle
                                else -> Icons.Default.Download
                            },
                            contentDescription = null,
                            tint = when {
                                status == SampleInstallStatus.DOWNLOADING || isPaused -> EpicGold
                                isDownloaded -> EpicOnlineGreen
                                else -> EpicTextPrimary
                            },
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = when {
                                status == SampleInstallStatus.DOWNLOADING -> "Pause"
                                status == SampleInstallStatus.VERIFYING -> "Verify..."
                                isPaused -> "Resume"
                                status == SampleInstallStatus.ERROR -> "Retry"
                                isDownloaded -> "Verified"
                                else -> "Download"
                            },
                            color = when {
                                status == SampleInstallStatus.DOWNLOADING || isPaused -> EpicGold
                                isDownloaded -> EpicOnlineGreen
                                else -> EpicTextPrimary
                            },
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                    Button(
                        onClick = onCreateProject,
                        enabled = !isDownloading,
                        colors = ButtonDefaults.buttonColors(containerColor = EpicGold),
                        shape = RoundedCornerShape(3.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1.25f).height(36.dp).testTag("sample_create_project_${sample.id}"),
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color(0xFF141414), modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Create Project",
                            color = Color(0xFF141414),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SampleCategoryChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = if (selected) accent else EpicCardBg,
        modifier = Modifier
            .height(34.dp)
            .border(1.dp, if (selected) accent else EpicDivider, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 13.dp)) {
            Text(
                text = label,
                color = if (selected) Color(0xFF111111) else EpicTextSecondary,
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SampleDetailScreen(
    sample: SampleProjectItem,
    downloadState: SampleDownloadState?,
    onBack: () -> Unit,
    onDownload: () -> Unit,
    onPauseDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onRemoveDownload: () -> Unit,
    onCreateProject: () -> Unit,
) {
    BackHandler(onBack = onBack)

    var activeImageKey by remember(sample.id) { mutableStateOf(sample.coverImageKey) }
    val status = downloadState?.status ?: SampleInstallStatus.NOT_DOWNLOADED
    val isDownloading = status == SampleInstallStatus.DOWNLOADING || status == SampleInstallStatus.VERIFYING
    val isPaused = status == SampleInstallStatus.PAUSED
    val isDownloaded = status == SampleInstallStatus.DOWNLOADED
    val accent = sampleCategoryAccent(sample.category)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EpicContentBg)
            .verticalScroll(rememberScrollState()),
    ) {
        // Large Hero Image Banner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(315.dp),
        ) {
            NewsCoverImage(
                imageSource = activeImageKey,
                contentDescription = sample.name,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0x99000000), Color(0x22000000), EpicContentBg)
                        )
                    )
            )
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = Color(0xCC121212),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(horizontal = 24.dp, vertical = 14.dp)
                    .clickable(onClick = onBack)
                    .testTag("sample_detail_back"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(18.dp))
                    Text("Back to Samples", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 36.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(shape = RoundedCornerShape(3.dp), color = accent) {
                    Text(
                        text = sample.category.displayName.uppercase(),
                        color = Color(0xFF111111),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                Surface(shape = RoundedCornerShape(3.dp), color = EpicCardBg) {
                    Text(
                        text = "Required: ASTA ${sample.requiredEngineVersion}",
                        color = EpicGold,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                Surface(shape = RoundedCornerShape(3.dp), color = EpicCardBg) {
                    Text(
                        text = "${sample.sizeMb} MB",
                        color = EpicTextPrimary,
                        fontSize = 10.5.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
        }

        // Gallery Thumbnails Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 36.dp, vertical = 10.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            sample.galleryImageKeys.forEachIndexed { idx, key ->
                val selected = activeImageKey == key
                NewsCoverImage(
                    imageSource = key,
                    contentDescription = "${sample.name} screenshot ${idx + 1}",
                    modifier = Modifier
                        .width(128.dp)
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(4.dp))
                        .border(if (selected) 2.dp else 1.dp, if (selected) EpicGold else EpicDivider, RoundedCornerShape(4.dp))
                        .clickable { activeImageKey = key },
                )
            }
        }

        // Main Info + Action Sidebar Split
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 36.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(28.dp),
            verticalAlignment = Alignment.Top,
        ) {
            // Left: Title, Full Description, Systems Used
            Column(
                modifier = Modifier.weight(0.65f).widthIn(max = 760.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(sample.name, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Text(sample.shortDescription, color = EpicTextPrimary, fontSize = 15.sp, lineHeight = 22.sp)
                HorizontalDivider(color = EpicDivider)
                Text("About This Sample", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(sample.fullDescription, color = Color(0xFFD2D2D2), fontSize = 14.sp, lineHeight = 22.sp)

                Text("Engine Systems Used", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    sample.systemsUsed.forEach { sys ->
                        Surface(
                            shape = RoundedCornerShape(3.dp),
                            color = EpicCardBg,
                            modifier = Modifier.border(1.dp, EpicDivider, RoundedCornerShape(3.dp)),
                        ) {
                            Text(
                                text = sys,
                                color = EpicTextPrimary,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }

            // Right: Action Card (Download Sample + Create Project + Integrity Status)
            Column(
                modifier = Modifier
                    .weight(0.35f)
                    .clip(RoundedCornerShape(6.dp))
                    .background(EpicCardBg)
                    .border(1.dp, EpicDivider, RoundedCornerShape(6.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("Sample Package", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                DetailMetaRow("Engine Version", "ASTA ${sample.requiredEngineVersion}")
                DetailMetaRow("Approx. Size", "${sample.sizeMb} MB")
                DetailMetaRow("Asset File", sample.remoteFileName.ifBlank { "Package" })
                DetailMetaRow("Distribution", "Direct HTTPS (OkHttp)")
                if (sample.remoteDownloadUrl.isNotBlank()) {
                    Text(
                        text = sample.remoteDownloadUrl,
                        color = EpicTextMuted,
                        fontSize = 9.5.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (isDownloading && downloadState != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            progress = { downloadState.progress },
                            color = EpicGold,
                            trackColor = EpicDivider,
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                        )
                        Text(
                            text = "${(downloadState.progress * 100).toInt()}% · ${downloadState.statusMessage}",
                            color = EpicGold,
                            fontSize = 11.sp,
                        )
                    }
                } else if (isPaused && downloadState != null) {
                    Text(
                        text = "Paused at ${SettingsRepository.formatBytes(downloadState.downloadedBytes)} — tap Resume to continue via HTTP Range.",
                        color = EpicGold,
                        fontSize = 11.sp,
                    )
                } else if (status == SampleInstallStatus.ERROR && downloadState != null) {
                    Text(
                        text = downloadState.errorMessage ?: "Network download failed.",
                        color = Color(0xFFFF7A6A),
                        fontSize = 11.sp,
                    )
                } else if (isDownloaded && downloadState != null) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = Color(0xFF192B1E),
                        modifier = Modifier.fillMaxWidth().border(1.dp, EpicOnlineGreen, RoundedCornerShape(4.dp)),
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.VerifiedUser, null, tint = EpicOnlineGreen, modifier = Modifier.size(16.dp))
                                Text("SHA-256 Verified (${SettingsRepository.formatBytes(downloadState.archiveBytes)})", color = EpicOnlineGreen, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                            Text(
                                text = "Hash: ${downloadState.checksumSha256.take(22)}...",
                                color = EpicTextSecondary,
                                fontSize = 10.sp,
                            )
                        }
                    }
                }

                Button(
                    onClick = onCreateProject,
                    enabled = !isDownloading,
                    colors = ButtonDefaults.buttonColors(containerColor = EpicGold),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier.fillMaxWidth().height(44.dp).testTag("sample_detail_create_project"),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = Color(0xFF141414), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Create Project", color = Color(0xFF141414), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }

                OutlinedButton(
                    onClick = { if (status == SampleInstallStatus.DOWNLOADING) onPauseDownload() else onDownload() },
                    enabled = status != SampleInstallStatus.VERIFYING,
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier.fillMaxWidth().height(42.dp).testTag("sample_detail_download"),
                ) {
                    Icon(
                        when {
                            status == SampleInstallStatus.DOWNLOADING -> Icons.Default.Pause
                            isDownloaded -> Icons.Default.CheckCircle
                            else -> Icons.Default.Download
                        },
                        contentDescription = null,
                        tint = when {
                            status == SampleInstallStatus.DOWNLOADING || isPaused -> EpicGold
                            isDownloaded -> EpicOnlineGreen
                            else -> EpicTextPrimary
                        },
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = when {
                            status == SampleInstallStatus.DOWNLOADING -> "Pause Download"
                            status == SampleInstallStatus.VERIFYING -> "Verifying SHA-256..."
                            isPaused -> "Resume Download"
                            status == SampleInstallStatus.ERROR -> "Retry Download"
                            isDownloaded -> "Re-Download & Verify"
                            else -> "Download Sample"
                        },
                        color = when {
                            status == SampleInstallStatus.DOWNLOADING || isPaused -> EpicGold
                            isDownloaded -> EpicOnlineGreen
                            else -> EpicTextPrimary
                        },
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                    )
                }

                if (status == SampleInstallStatus.DOWNLOADING || isPaused) {
                    TextButton(
                        onClick = onCancelDownload,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) {
                        Text("Cancel & Clear Partial File", color = Color(0xFFFF867A), fontSize = 11.5.sp)
                    }
                } else if (isDownloaded) {
                    TextButton(
                        onClick = onRemoveDownload,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) {
                        Text("Remove Local Download", color = Color(0xFFFF867A), fontSize = 11.5.sp)
                    }
                }
            }
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun DetailMetaRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, color = EpicTextSecondary, fontSize = 12.sp)
        Text(value, color = EpicTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun CreateProjectFromSampleDialog(
    sample: SampleProjectItem,
    isCreating: Boolean,
    isDownloaded: Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var projectName by remember(sample.id) { mutableStateOf("${sample.sceneTemplateName}_Copy") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF232323),
        title = {
            Text(
                text = "Create Project from Sample",
                color = Color.White,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = if (isDownloaded) {
                        "Creates an independent copy of \"${sample.name}\" inside your projects folder and opens it in ASTA ENGINE Editor."
                    } else {
                        "Downloads, verifies (SHA-256), extracts \"${sample.name}\", creates an independent project copy, and opens it in the Editor."
                    },
                    color = EpicTextSecondary,
                    fontSize = 13.sp,
                )
                OutlinedTextField(
                    value = projectName,
                    onValueChange = { projectName = it },
                    label = { Text("Project Name") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EpicGold,
                        unfocusedBorderColor = EpicDivider,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = EpicTextPrimary,
                        focusedLabelColor = EpicGold,
                        unfocusedLabelColor = EpicTextSecondary,
                        cursorColor = EpicGold,
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("sample_project_name_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(projectName) },
                enabled = projectName.isNotBlank() && !isCreating,
                colors = ButtonDefaults.buttonColors(containerColor = EpicGold),
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.testTag("sample_confirm_create_project"),
            ) {
                Text(
                    text = if (isCreating) "Creating..." else "Create & Open",
                    color = Color(0xFF141414),
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isCreating) {
                Text("Cancel", color = EpicTextSecondary)
            }
        },
    )
}
