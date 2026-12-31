package com.example.ui.launcher

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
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
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.engine.EditorUiState
import com.example.engine.NewsCategory
import com.example.engine.NewsImagePreset
import com.example.engine.NewsItemUi
import com.example.engine.NewsRepository
import com.example.engine.formatNewsDate
import com.example.engine.resolveNewsImageModel
import com.example.ui.EditorViewModel
import kotlinx.coroutines.launch

@Composable
internal fun categoryAccentColor(category: NewsCategory): Color = when (category) {
    NewsCategory.NEW_FEATURES -> EpicGold
    NewsCategory.ENGINE_UPDATES -> Color(0xFF4F8FF7)
    NewsCategory.DEVELOPMENT_NEWS -> Color(0xFF9E7BF5)
    NewsCategory.BUG_FIXES -> Color(0xFFEF6C57)
    NewsCategory.PERFORMANCE_IMPROVEMENTS -> Color(0xFF45C486)
    NewsCategory.NEW_TOOLS -> Color(0xFFEBA634)
    NewsCategory.TUTORIALS -> Color(0xFF3FB8D6)
    NewsCategory.COMMUNITY_NEWS -> Color(0xFFE073A8)
}

@Composable
internal fun NewsCoverImage(
    imageSource: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    resolveStorageUrl: (suspend (String) -> String)? = null,
) {
    var effectiveSource by remember(imageSource) { mutableStateOf(imageSource) }
    LaunchedEffect(imageSource, resolveStorageUrl) {
        if ((imageSource.startsWith("gs://") || imageSource.startsWith("storage:")) && resolveStorageUrl != null) {
            effectiveSource = resolveStorageUrl(imageSource)
        } else {
            effectiveSource = imageSource
        }
    }
    val model = remember(effectiveSource) { resolveNewsImageModel(effectiveSource) }
    val previewPainter = if (LocalInspectionMode.current && model is Int) {
        painterResource(id = model)
    } else {
        null
    }
    Box(modifier = modifier.background(Color(0xFF161616))) {
        AsyncImage(
            model = model,
            contentDescription = contentDescription,
            placeholder = previewPainter,
            error = painterResource(id = NewsImagePreset.RENDERING.drawableRes),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
internal fun NewsCard(
    item: NewsItemUi,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    resolveStorageUrl: (suspend (String) -> String)? = null,
) {
    val accent = categoryAccentColor(item.category)
    Card(
        shape = RoundedCornerShape(6.dp),
        colors = CardDefaults.cardColors(containerColor = EpicCardBg),
        modifier = modifier
            .border(1.dp, EpicDivider, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .testTag("news_card_${item.id}"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 16:9 Original Cover Image with Category & Sample Badges + Quick Manage Actions
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            ) {
                NewsCoverImage(
                    imageSource = item.imageSource,
                    contentDescription = item.title,
                    modifier = Modifier.fillMaxSize(),
                    resolveStorageUrl = resolveStorageUrl,
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0x66000000), Color.Transparent, Color(0xAA000000))
                            )
                        )
                )
                // Top-left badges
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(3.dp),
                        color = accent,
                    ) {
                        Text(
                            text = item.category.badgeCode,
                            color = Color(0xFF111111),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                    if (item.isSample) {
                        Surface(
                            shape = RoundedCornerShape(3.dp),
                            color = Color(0xCC121212),
                            modifier = Modifier.border(0.75.dp, EpicAmberDot, RoundedCornerShape(3.dp)),
                        ) {
                            Text(
                                text = "SAMPLE",
                                color = EpicAmberDot,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                // Top-right quick edit/delete icons (48.dp touch targets, compact icons)
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy((-8).dp),
                ) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.testTag("news_edit_${item.id}"),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(0xB3121212)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = "Edit News",
                                tint = EpicTextPrimary,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("news_delete_${item.id}"),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(0xB3121212)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Delete News",
                                tint = Color(0xFFFF7A6A),
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
                // Bottom-left date pill
                Text(
                    text = item.date,
                    color = EpicTextPrimary,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                )
            }

            // Text content area
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = item.category.displayName,
                    color = accent,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                Text(
                    text = item.title,
                    color = Color.White,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 19.sp,
                )
                Text(
                    text = item.description,
                    color = EpicTextSecondary,
                    fontSize = 11.5.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 16.sp,
                )
            }
        }
    }
}

@Composable
internal fun SampleNewsNoticeBanner(
    onAddRealNews: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(5.dp))
            .background(Color(0xFF262218))
            .border(1.dp, Color(0xFF5A4517), RoundedCornerShape(5.dp))
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
        ) {
            Icon(
                Icons.Default.Info,
                contentDescription = null,
                tint = EpicGold,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = "Preview Mode: Entries marked SAMPLE are demo placeholders until official news are added or synced from Firebase.",
                color = Color(0xFFEBD9A8),
                fontSize = 11.5.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        TextButton(
            onClick = onAddRealNews,
            modifier = Modifier.testTag("news_banner_add_button"),
        ) {
            Text("+ Publish News", color = EpicGold, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
internal fun AllNewsScreen(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
) {
    BackHandler { viewModel.setShowAllNewsView(false) }

    val selectedCat = uiState.selectedNewsCategoryFilter
    val filteredItems = remember(uiState.newsItems, selectedCat) {
        val sorted = NewsRepository.sortNewestFirst(uiState.newsItems)
        if (selectedCat == null) sorted else sorted.filter { it.category == selectedCat }
    }
    val hasSamples = remember(uiState.newsItems) { uiState.newsItems.any { it.isSample } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EpicContentBg)
            .padding(horizontal = 34.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                IconButton(
                    onClick = { viewModel.setShowAllNewsView(false) },
                    modifier = Modifier.testTag("news_all_back_button"),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to News Overview",
                        tint = EpicTextPrimary,
                    )
                }
                Column {
                    Text(
                        text = "Engine News & Updates",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "${filteredItems.size} articles · Sorted newest first · ${uiState.newsSyncStatus}",
                        color = EpicTextSecondary,
                        fontSize = 11.5.sp,
                    )
                }
            }

            val context = LocalContext.current
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (!uiState.firebaseSignedIn) {
                    OutlinedButton(
                        onClick = { viewModel.signInWithGoogle(context) },
                        enabled = !uiState.isAuthenticatingCloud,
                        shape = RoundedCornerShape(4.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("news_google_signin_button"),
                    ) {
                        Icon(Icons.Default.Person, contentDescription = null, tint = EpicGold, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (uiState.isAuthenticatingCloud) "Signing in..." else "Google Sign-In",
                            color = EpicGold,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                OutlinedButton(
                    onClick = { viewModel.syncNewsFromFirebase() },
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("news_sync_firebase_button"),
                ) {
                    Icon(Icons.Default.CloudSync, contentDescription = null, tint = EpicTextPrimary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (uiState.isSyncingNews) "Syncing..." else "Sync Firebase",
                        color = EpicTextPrimary,
                        fontSize = 12.sp,
                    )
                }
                Button(
                    onClick = { viewModel.openAddNewsDialog() },
                    colors = ButtonDefaults.buttonColors(containerColor = EpicGold),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("news_all_add_button"),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add News", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                }
            }
        }

        if (hasSamples) {
            SampleNewsNoticeBanner(onAddRealNews = { viewModel.openAddNewsDialog() })
        }

        // Category Filter Row (All + 8 Categories)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CategoryFilterChip(
                label = "All (${uiState.newsItems.size})",
                selected = selectedCat == null,
                accentColor = EpicGold,
                onClick = { viewModel.setNewsCategoryFilter(null) },
                testTag = "news_filter_all",
            )
            NewsCategory.entries.forEach { cat ->
                val count = uiState.newsItems.count { it.category == cat }
                CategoryFilterChip(
                    label = "${cat.displayName} ($count)",
                    selected = selectedCat == cat,
                    accentColor = categoryAccentColor(cat),
                    onClick = { viewModel.setNewsCategoryFilter(cat) },
                    testTag = "news_filter_${cat.name.lowercase()}",
                )
            }
        }

        if (filteredItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        Icons.Default.Newspaper,
                        contentDescription = null,
                        tint = EpicTextMuted,
                        modifier = Modifier.size(48.dp),
                    )
                    Text(
                        text = if (selectedCat == null) "No news articles yet." else "No articles in ${selectedCat.displayName}.",
                        color = EpicTextSecondary,
                        fontSize = 15.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { viewModel.openAddNewsDialog() },
                            colors = ButtonDefaults.buttonColors(containerColor = EpicGold),
                            shape = RoundedCornerShape(4.dp),
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Create Article", color = Color.Black, fontWeight = FontWeight.Bold)
                        }
                        if (uiState.newsItems.isEmpty()) {
                            OutlinedButton(
                                onClick = { viewModel.resetSampleNews() },
                                shape = RoundedCornerShape(4.dp),
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, tint = EpicTextPrimary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Load Samples", color = EpicTextPrimary)
                            }
                        }
                    }
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(290.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) {
                items(filteredItems, key = { it.id }) { news ->
                    NewsCard(
                        item = news,
                        onClick = { viewModel.openNewsDetail(news) },
                        onEdit = { viewModel.openEditNewsDialog(news) },
                        onDelete = { viewModel.setDeletingNewsItem(news) },
                        resolveStorageUrl = { viewModel.resolveNewsImageUrl(it) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryFilterChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = if (selected) accentColor else EpicCardBg,
        modifier = Modifier
            .height(34.dp)
            .border(1.dp, if (selected) accentColor else EpicDivider, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 13.dp),
        ) {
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

@Composable
internal fun NewsDetailScreen(
    item: NewsItemUi,
    allNews: List<NewsItemUi>,
    viewModel: EditorViewModel,
) {
    BackHandler { viewModel.closeNewsDetail() }

    val accent = categoryAccentColor(item.category)
    val related = remember(allNews, item.id) {
        NewsRepository.sortNewestFirst(allNews).filter { it.id != item.id }.take(3)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EpicContentBg)
            .verticalScroll(rememberScrollState()),
    ) {
        // Large Hero Image Banner with Overlay Back / Edit / Delete Controls
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(310.dp),
        ) {
            NewsCoverImage(
                imageSource = item.imageSource,
                contentDescription = item.title,
                modifier = Modifier.fillMaxSize(),
                resolveStorageUrl = { viewModel.resolveNewsImageUrl(it) },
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

            // Top bar overlay
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 24.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = Color(0xCC121212),
                    modifier = Modifier
                        .clickable { viewModel.closeNewsDetail() }
                        .testTag("news_detail_back_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(18.dp))
                        Text("Back", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.openEditNewsDialog(item) },
                        shape = RoundedCornerShape(4.dp),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = Color(0xCC121212)),
                        modifier = Modifier.height(38.dp).testTag("news_detail_edit_button"),
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, tint = EpicGold, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Edit", color = Color.White, fontSize = 12.5.sp)
                    }
                    OutlinedButton(
                        onClick = { viewModel.setDeletingNewsItem(item) },
                        shape = RoundedCornerShape(4.dp),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = Color(0xCC121212)),
                        modifier = Modifier.height(38.dp).testTag("news_detail_delete_button"),
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFFF7A6A), modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Delete", color = Color(0xFFFF9A8E), fontSize = 12.5.sp)
                    }
                }
            }

            // Bottom meta chips
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 38.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(shape = RoundedCornerShape(3.dp), color = accent) {
                    Text(
                        text = item.category.displayName.uppercase(),
                        color = Color(0xFF111111),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                    )
                }
                if (item.isSample) {
                    Surface(
                        shape = RoundedCornerShape(3.dp),
                        color = Color(0xFF2B2212),
                        modifier = Modifier.border(1.dp, EpicAmberDot, RoundedCornerShape(3.dp)),
                    ) {
                        Text(
                            text = "SAMPLE / DEMO ARTICLE",
                            color = EpicAmberDot,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
                Surface(shape = RoundedCornerShape(3.dp), color = EpicCardBg) {
                    Text(
                        text = "Source: ${item.sourceType.label}",
                        color = EpicTextSecondary,
                        fontSize = 10.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
        }

        // Article Content Body
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 980.dp)
                .padding(horizontal = 38.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = item.title,
                color = Color.White,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 34.sp,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Published: ${item.date}", color = EpicGold, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                Text("•", color = EpicTextMuted, fontSize = 12.5.sp)
                Text("By ${item.author}", color = EpicTextSecondary, fontSize = 12.5.sp)
            }
            Surface(
                shape = RoundedCornerShape(5.dp),
                color = EpicCardBg,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = item.description,
                    color = EpicTextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 22.sp,
                    modifier = Modifier.padding(18.dp),
                )
            }
            HorizontalDivider(color = EpicDivider)
            Text(
                text = item.fullContent,
                color = Color(0xFFD5D5D5),
                fontSize = 14.5.sp,
                lineHeight = 24.sp,
            )

            if (related.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = EpicDivider)
                Text(
                    text = "More Engine News",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(related, key = { it.id }) { rel ->
                        NewsCard(
                            item = rel,
                            onClick = { viewModel.openNewsDetail(rel) },
                            onEdit = { viewModel.openEditNewsDialog(rel) },
                            onDelete = { viewModel.setDeletingNewsItem(rel) },
                            modifier = Modifier.width(290.dp),
                            resolveStorageUrl = { viewModel.resolveNewsImageUrl(it) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
internal fun NewsEditorDialog(
    editingItem: NewsItemUi?,
    viewModel: EditorViewModel,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var title by remember(editingItem) { mutableStateOf(editingItem?.title.orEmpty()) }
    var description by remember(editingItem) { mutableStateOf(editingItem?.description.orEmpty()) }
    var fullContent by remember(editingItem) { mutableStateOf(editingItem?.fullContent.orEmpty()) }
    var author by remember(editingItem) { mutableStateOf(editingItem?.author ?: "ASTA Engine Team") }
    var category by remember(editingItem) { mutableStateOf(editingItem?.category ?: NewsCategory.NEW_FEATURES) }
    var imageSource by remember(editingItem) { mutableStateOf(editingItem?.imageSource ?: NewsImagePreset.RENDERING.imageUriKey) }
    var isSample by remember(editingItem) { mutableStateOf(editingItem?.isSample ?: false) }
    var engineVersion by remember(editingItem) { mutableStateOf(editingItem?.engineVersion ?: "0.11") }
    var publishedAtMillis by remember(editingItem) { mutableLongStateOf(editingItem?.publishedAtMillis ?: System.currentTimeMillis()) }
    var categoryDropdownOpen by remember { mutableStateOf(false) }
    var versionDropdownOpen by remember { mutableStateOf(false) }
    var isImportingImage by remember { mutableStateOf(false) }

    // Zero-permission Android Photo Picker (Play Policy compliant)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            isImportingImage = true
            scope.launch {
                val savedPath = viewModel.importNewsCoverImage(uri)
                if (savedPath != null) {
                    imageSource = savedPath
                } else {
                    imageSource = uri.toString()
                }
                isImportingImage = false
            }
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = EpicGold,
        unfocusedBorderColor = EpicDivider,
        focusedTextColor = Color.White,
        unfocusedTextColor = EpicTextPrimary,
        focusedLabelColor = EpicGold,
        unfocusedLabelColor = EpicTextSecondary,
        cursorColor = EpicGold,
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = Color(0xFF1E1E1E),
            modifier = Modifier
                .fillMaxWidth(0.76f)
                .border(1.dp, EpicDivider, RoundedCornerShape(8.dp)),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (editingItem == null) "Publish New Engine News" else "Edit Engine News",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Date: ${formatNewsDate(publishedAtMillis)}",
                        color = EpicGold,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                // Cover Image Preview + Upload / Built-in Presets
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    NewsCoverImage(
                        imageSource = imageSource,
                        contentDescription = "Selected news cover",
                        modifier = Modifier
                            .width(240.dp)
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(6.dp))
                            .border(1.dp, EpicDivider, RoundedCornerShape(6.dp)),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = EpicCardBg),
                            shape = RoundedCornerShape(4.dp),
                            modifier = Modifier.border(1.dp, EpicGold, RoundedCornerShape(4.dp)).testTag("news_editor_upload_image"),
                        ) {
                            Icon(Icons.Default.Upload, contentDescription = null, tint = EpicGold, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isImportingImage) "Importing Image..." else "Upload Image from Device",
                                color = EpicGold,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Text("Or choose built-in ASTA cover art:", color = EpicTextSecondary, fontSize = 11.sp)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                        ) {
                            NewsImagePreset.entries.forEach { preset ->
                                val selected = imageSource == preset.imageUriKey
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .border(
                                            width = if (selected) 2.dp else 1.dp,
                                            color = if (selected) EpicGold else EpicDivider,
                                            shape = RoundedCornerShape(4.dp),
                                        )
                                        .clickable { imageSource = preset.imageUriKey }
                                        .padding(3.dp),
                                ) {
                                    NewsCoverImage(
                                        imageSource = preset.imageUriKey,
                                        contentDescription = preset.label,
                                        modifier = Modifier.width(66.dp).height(38.dp).clip(RoundedCornerShape(3.dp)),
                                    )
                                    Text(
                                        text = preset.label.substringBefore(' '),
                                        color = if (selected) EpicGold else EpicTextSecondary,
                                        fontSize = 9.5.sp,
                                    )
                                }
                            }
                        }
                    }
                }

                // Title & Category row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Headline Title *") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1.4f).testTag("news_editor_title_input"),
                    )
                    Box(modifier = Modifier.weight(0.9f)) {
                        OutlinedButton(
                            onClick = { categoryDropdownOpen = true },
                            shape = RoundedCornerShape(4.dp),
                            modifier = Modifier.fillMaxWidth().height(54.dp).testTag("news_editor_category_button"),
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null, tint = categoryAccentColor(category), modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(category.displayName, color = Color.White, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        DropdownMenu(
                            expanded = categoryDropdownOpen,
                            onDismissRequest = { categoryDropdownOpen = false },
                            modifier = Modifier.background(Color(0xFF262626)),
                        ) {
                            NewsCategory.entries.forEach { cat ->
                                DropdownMenuItem(
                                    text = { Text(cat.displayName, color = Color.White, fontSize = 13.sp) },
                                    onClick = {
                                        category = cat
                                        categoryDropdownOpen = false
                                    },
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Short Summary") },
                    maxLines = 2,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth().testTag("news_editor_summary_input"),
                )

                OutlinedTextField(
                    value = fullContent,
                    onValueChange = { fullContent = it },
                    label = { Text("Full Article Content") },
                    minLines = 4,
                    maxLines = 7,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth().testTag("news_editor_content_input"),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = author,
                        onValueChange = { author = it },
                        label = { Text("Author / Team") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.width(240.dp),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("Mark as Sample / Demo", color = EpicTextSecondary, fontSize = 12.5.sp)
                        Switch(
                            checked = isSample,
                            onCheckedChange = { isSample = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = EpicAmberDot,
                                checkedTrackColor = Color(0xFF4A3614),
                            ),
                        )
                    }
                }

                    // Publish Date + Engine Version selector (0.1 - 0.11)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("Publish Date:", color = EpicTextSecondary, fontSize = 11.5.sp)
                            listOf("Today" to 0L, "Yesterday" to 1L, "7 Days Ago" to 7L).forEach { (lbl, daysAgo) ->
                                OutlinedButton(
                                    onClick = { publishedAtMillis = System.currentTimeMillis() - daysAgo * 86_400_000L },
                                    shape = RoundedCornerShape(4.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text(lbl, color = EpicTextPrimary, fontSize = 11.sp)
                                }
                            }
                        }

                        Box {
                            OutlinedButton(
                                onClick = { versionDropdownOpen = true },
                                shape = RoundedCornerShape(4.dp),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("news_editor_version_button"),
                            ) {
                                Text(
                                    text = "Version: ${engineVersion.ifBlank { "General" }}",
                                    color = EpicGold,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            DropdownMenu(
                                expanded = versionDropdownOpen,
                                onDismissRequest = { versionDropdownOpen = false },
                                modifier = Modifier.background(Color(0xFF262626)),
                            ) {
                                val versions = listOf(
                                    "0.11", "0.10", "0.9", "0.8", "0.7",
                                    "0.6", "0.5", "0.4", "0.3", "0.2", "0.1", "General"
                                )
                                versions.forEach { ver ->
                                    DropdownMenuItem(
                                        text = { Text("ASTA $ver", color = Color.White, fontSize = 12.5.sp) },
                                        onClick = {
                                            engineVersion = if (ver == "General") "" else ver
                                            versionDropdownOpen = false
                                        },
                                    )
                                }
                            }
                        }
                    }

                HorizontalDivider(color = EpicDivider)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = EpicTextSecondary)
                    }
                    Spacer(Modifier.width(10.dp))
                    Button(
                        onClick = {
                            viewModel.saveNewsItem(
                                existingId = editingItem?.id,
                                title = title,
                                description = description,
                                fullContent = fullContent,
                                category = category,
                                publishedAtMillis = publishedAtMillis,
                                imageSource = imageSource,
                                author = author,
                                isSample = isSample,
                                engineVersion = engineVersion,
                            )
                        },
                        enabled = title.isNotBlank() && !isImportingImage,
                        colors = ButtonDefaults.buttonColors(containerColor = EpicGold),
                        shape = RoundedCornerShape(4.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("news_editor_save_button"),
                    ) {
                        Text(
                            text = if (editingItem == null) "Publish News" else "Save Changes",
                            color = Color.Black,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun DeleteNewsDialog(
    item: NewsItemUi,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF232323),
        title = { Text("Delete News Article?", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Text(
                "Are you sure you want to remove \"${item.title}\" from Engine News & Updates?",
                color = EpicTextSecondary,
                fontSize = 13.5.sp,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD64545)),
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.testTag("news_delete_confirm_button"),
            ) {
                Text("Delete", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = EpicTextSecondary)
            }
        },
    )
}
