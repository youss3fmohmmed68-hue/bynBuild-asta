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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.EditorUiState
import com.example.engine.EngineReleaseNoteUi
import com.example.engine.FirebaseRepository
import com.example.engine.LauncherTab
import com.example.engine.NewsCategory
import com.example.engine.NewsImagePreset
import com.example.engine.NewsItemUi
import com.example.engine.NewsRepository
import com.example.engine.ProjectItem
import com.example.ui.EditorViewModel

@Composable
fun HomeTab(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
) {
    val selectedArticle = uiState.selectedNewsItem
    when {
        selectedArticle != null -> {
            NewsDetailScreen(
                item = selectedArticle,
                allNews = uiState.newsItems,
                viewModel = viewModel,
            )
        }
        uiState.showAllNewsView -> {
            AllNewsScreen(
                uiState = uiState,
                viewModel = viewModel,
            )
        }
        !uiState.launcherSettings.showNewsAndAnnouncements -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(EpicContentBg)
                    .padding(34.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = EpicCardBg,
                    modifier = Modifier.border(1.dp, EpicDivider, RoundedCornerShape(6.dp)),
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "News & Announcements Hidden",
                            color = Color.White,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "You turned off \"Show news and announcements\" under Settings > General.",
                            color = EpicTextSecondary,
                            fontSize = 13.sp,
                        )
                        Button(
                            onClick = {
                                viewModel.updateLauncherSettings(
                                    uiState.launcherSettings.copy(showNewsAndAnnouncements = true)
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = EpicGold),
                            shape = RoundedCornerShape(3.dp),
                        ) {
                            Text("Show News Again", color = Color(0xFF141414), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        else -> {
            UnrealStyleNewsOverview(uiState = uiState, viewModel = viewModel)
        }
    }

    if (uiState.showNewsEditorDialog) {
        NewsEditorDialog(
            editingItem = uiState.editingNewsItem,
            viewModel = viewModel,
            onDismiss = { viewModel.closeNewsEditorDialog() },
        )
    }

    uiState.deletingNewsItem?.let { itemToDelete ->
        DeleteNewsDialog(
            item = itemToDelete,
            onConfirm = { viewModel.confirmDeleteNewsItem(itemToDelete) },
            onDismiss = { viewModel.setDeletingNewsItem(null) },
        )
    }
}

/**
 * Exact Epic Games / Unreal Engine Launcher "News" layout:
 * 1. Top 50/50 Split Hero Spotlight Banner (artwork left, charcoal summary panel right + OpenInNew icon)
 * 2. Centered Icon Quick-Links Row (News / YouTube / Q&A / Forums / Roadmap)
 * 3. Two-Column Magazine Grid:
 *    - Left (Featured Content): 2-column image cards with signature gold ribbon star badge
 *    - Right (Featured Screenshot + Weekly Spotlights): sleek stacked visual cards
 */
@Composable
private fun UnrealStyleNewsOverview(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
) {
    val sortedNews = remember(uiState.newsItems) {
        NewsRepository.sortNewestFirst(uiState.newsItems)
    }
    val heroItem = sortedNews.firstOrNull()
    val featuredCards = remember(sortedNews) {
        if (sortedNews.size > 1) sortedNews.drop(1) else emptyList()
    }
    val featuredScreenshotItem = remember(sortedNews) {
        sortedNews.firstOrNull { it.category == NewsCategory.PERFORMANCE_IMPROVEMENTS }
            ?: sortedNews.getOrNull(3)
            ?: sortedNews.firstOrNull()
    }
    val spotlightItems = remember(sortedNews, featuredScreenshotItem) {
        sortedNews.filter { it.id != featuredScreenshotItem?.id && it.id != heroItem?.id }.take(3)
    }
    val hasSamples = remember(sortedNews) { sortedNews.any { it.isSample } }

    val context = LocalContext.current
    val releases = remember(uiState.engineReleasesCatalog) {
        uiState.engineReleasesCatalog.ifEmpty { FirebaseRepository.defaultReleaseCatalog01To011() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EpicContentBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // 0. ASTA ENGINE CLOUD STATUS & REMOTE CONFIG BAR
        AstaCloudNewsStatusBar(
            uiState = uiState,
            onSyncCloud = { viewModel.syncNewsFromFirebase() },
            onSignIn = { viewModel.signInWithGoogle(context) },
            onOpenReleases = { viewModel.setLauncherTab(LauncherTab.PLUGINS) },
        )

        // 1. TOP 50/50 SPLIT HERO SPOTLIGHT BANNER
        if (heroItem != null) {
            HeroNewsBanner(
                item = heroItem,
                onClick = { viewModel.openNewsDetail(heroItem) },
                onEdit = { viewModel.openEditNewsDialog(heroItem) },
                onDelete = { viewModel.setDeletingNewsItem(heroItem) },
                resolveStorageUrl = { viewModel.resolveNewsImageUrl(it) },
            )
        } else {
            EmptyHeroNewsCard(
                onAddNews = { viewModel.openAddNewsDialog() },
                onLoadSamples = { viewModel.resetSampleNews() },
            )
        }

        // 1b. ASTA ENGINE RELEASES ARCHIVE (0.1 -> 0.11)
        AstaReleasesCarousel(
            releases = releases,
            onOpenArchive = { viewModel.setLauncherTab(LauncherTab.PLUGINS) },
        )

        // 2. CENTERED ICON QUICK-LINKS BAR (News · YouTube · Q&A · Forums · Roadmap)
        NewsQuickLinksStrip(
            onNewsClick = {
                viewModel.setNewsCategoryFilter(null)
                viewModel.setShowAllNewsView(true)
            },
            onYoutubeClick = {
                viewModel.setNewsCategoryFilter(NewsCategory.TUTORIALS)
                viewModel.setShowAllNewsView(true)
            },
            onQaClick = {
                viewModel.setNewsCategoryFilter(NewsCategory.DEVELOPMENT_NEWS)
                viewModel.setShowAllNewsView(true)
            },
            onForumsClick = {
                viewModel.setNewsCategoryFilter(NewsCategory.COMMUNITY_NEWS)
                viewModel.setShowAllNewsView(true)
            },
            onRoadmapClick = {
                viewModel.setLauncherTab(LauncherTab.PLUGINS)
            },
        )

        // Subtle inline sample disclaimer bar only when demo items exist
        if (hasSamples) {
            SampleNewsNoticeBanner(onAddRealNews = { viewModel.openAddNewsDialog() })
        }

        // 3. TWO-COLUMN MAGAZINE LAYOUT (Featured Content | Featured Screenshot + Weekly Spotlights)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.Top,
        ) {
            // LEFT COLUMN (~72%): Featured Content (2-column news grid)
            Column(
                modifier = Modifier.weight(0.72f),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Featured Content",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        TextButton(
                            onClick = { viewModel.openAddNewsDialog() },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("news_home_add_button"),
                        ) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = null,
                                tint = EpicGold,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Add News",
                                color = EpicTextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        TextButton(
                            onClick = {
                                viewModel.setNewsCategoryFilter(null)
                                viewModel.setShowAllNewsView(true)
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("news_view_all_button"),
                        ) {
                            Text(
                                text = "View All (${sortedNews.size})",
                                color = EpicGold,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                // 2-column rows matching the screenshot
                val rows = remember(featuredCards) { featuredCards.chunked(2) }
                if (rows.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(3.dp),
                        color = Color(0xFF232323),
                        modifier = Modifier.fillMaxWidth().border(1.dp, EpicDivider, RoundedCornerShape(3.dp)),
                    ) {
                        Text(
                            text = "Add more news articles to populate Featured Content.",
                            color = EpicTextSecondary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(20.dp),
                        )
                    }
                } else {
                    rows.forEachIndexed { rowIdx, pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            pair.forEachIndexed { colIdx, item ->
                                val showGoldRibbon = rowIdx == 0 && colIdx == 0
                                UnrealFeaturedContentCard(
                                    item = item,
                                    showGoldRibbon = showGoldRibbon,
                                    onClick = { viewModel.openNewsDetail(item) },
                                    onEdit = { viewModel.openEditNewsDialog(item) },
                                    onDelete = { viewModel.setDeletingNewsItem(item) },
                                    modifier = Modifier.weight(1f),
                                    resolveStorageUrl = { viewModel.resolveNewsImageUrl(it) },
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // RIGHT COLUMN (~28%): Featured Screenshot + Weekly Spotlights
            Column(
                modifier = Modifier.weight(0.28f),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Featured Screenshot",
                        color = Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    if (featuredScreenshotItem != null) {
                        RightSpotlightImageCard(
                            title = featuredScreenshotItem.title.removePrefix("[Sample] "),
                            imageSource = featuredScreenshotItem.imageSource,
                            isSample = featuredScreenshotItem.isSample,
                            onClick = { viewModel.openNewsDetail(featuredScreenshotItem) },
                            testTag = "news_featured_screenshot",
                            resolveStorageUrl = { viewModel.resolveNewsImageUrl(it) },
                        )
                    } else {
                        RightSpotlightImageCard(
                            title = "PBR Viewport Showcase",
                            imageSource = NewsImagePreset.RENDERING.imageUriKey,
                            isSample = true,
                            onClick = { viewModel.openAddNewsDialog() },
                            testTag = "news_featured_screenshot",
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Weekly Spotlights",
                        color = Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    spotlightItems.forEach { spot ->
                        RightSpotlightImageCard(
                            title = spot.title.removePrefix("[Sample] "),
                            imageSource = spot.imageSource,
                            isSample = spot.isSample,
                            onClick = { viewModel.openNewsDetail(spot) },
                            testTag = "news_spotlight_${spot.id}",
                            resolveStorageUrl = { viewModel.resolveNewsImageUrl(it) },
                        )
                    }
                    if (spotlightItems.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(3.dp),
                            color = Color(0xFF232323),
                            modifier = Modifier.fillMaxWidth().border(1.dp, EpicDivider, RoundedCornerShape(3.dp)),
                        ) {
                            Text(
                                text = "New spotlights appear here automatically.",
                                color = EpicTextSecondary,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun AstaCloudNewsStatusBar(
    uiState: EditorUiState,
    onSyncCloud: () -> Unit,
    onSignIn: () -> Unit,
    onOpenReleases: () -> Unit,
) {
    val rc = uiState.cloudRemoteConfig
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = Color(0xFF1F2329),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Color(0xFF313946), RoundedCornerShape(4.dp))
            .testTag("asta_cloud_status_bar"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = if (uiState.isNetworkOnline) Icons.Default.CloudDone else Icons.Default.CloudOff,
                    contentDescription = "ASTA Cloud status",
                    tint = if (uiState.isNetworkOnline) EpicOnlineGreen else EpicAmberDot,
                    modifier = Modifier.size(20.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "ASTA ENGINE CLOUD",
                            color = EpicGold,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Black,
                        )
                        Surface(
                            shape = RoundedCornerShape(3.dp),
                            color = if (uiState.isNetworkOnline) Color(0xFF1B3321) else Color(0xFF332814),
                        ) {
                            Text(
                                text = if (uiState.isNetworkOnline) {
                                    "ONLINE · ${rc.releaseChannel} v${rc.latestEngineVersion}"
                                } else {
                                    "OFFLINE CACHE · v${rc.latestEngineVersion}"
                                },
                                color = if (uiState.isNetworkOnline) EpicOnlineGreen else EpicAmberDot,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Text(
                        text = rc.launcherBannerText,
                        color = EpicTextPrimary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!uiState.firebaseSignedIn) {
                    OutlinedButton(
                        onClick = onSignIn,
                        enabled = !uiState.isAuthenticatingCloud,
                        shape = RoundedCornerShape(4.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("home_google_signin_button"),
                    ) {
                        Icon(Icons.Default.Person, contentDescription = null, tint = EpicGold, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (uiState.isAuthenticatingCloud) "Signing in..." else "Google Sign-In",
                            color = EpicGold,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                OutlinedButton(
                    onClick = onOpenReleases,
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("home_releases_01_011_button"),
                ) {
                    Text(
                        text = "Releases 0.1–0.11",
                        color = EpicTextPrimary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Button(
                    onClick = onSyncCloud,
                    colors = ButtonDefaults.buttonColors(containerColor = EpicGold),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("home_sync_cloud_button"),
                ) {
                    Icon(Icons.Default.CloudSync, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = if (uiState.isSyncingNews) "Syncing..." else "Sync Cloud",
                        color = Color.Black,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun AstaReleasesCarousel(
    releases: List<EngineReleaseNoteUi>,
    onOpenArchive: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "ASTA ENGINE Versions (0.1 → 0.11)",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
            TextButton(
                onClick = onOpenArchive,
                modifier = Modifier.heightIn(min = 48.dp).testTag("home_view_all_releases_button"),
            ) {
                Text("Full Changelog", color = EpicGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            items(releases, key = { it.id }) { rel ->
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = EpicCardBg,
                    modifier = Modifier
                        .width(248.dp)
                        .border(
                            width = 1.dp,
                            color = if (rel.isLatest) EpicGold else EpicDivider,
                            shape = RoundedCornerShape(4.dp),
                        )
                        .clickable(onClick = onOpenArchive)
                        .testTag("home_release_chip_${rel.version}"),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(2.dp),
                                color = if (rel.isLatest) EpicGold else Color(0xFF333333),
                            ) {
                                Text(
                                    text = if (rel.isLatest) "v${rel.version} · LATEST" else "v${rel.version}",
                                    color = if (rel.isLatest) Color.Black else EpicTextPrimary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                            Text(
                                text = rel.releaseDate,
                                color = EpicTextMuted,
                                fontSize = 10.sp,
                            )
                        }
                        Text(
                            text = rel.title.substringAfter("— ").ifBlank { rel.title },
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = rel.summary,
                            color = EpicTextSecondary,
                            fontSize = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = 15.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroNewsBanner(
    item: NewsItemUi,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    resolveStorageUrl: (suspend (String) -> String)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(282.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(Color(0xFF252525))
            .clickable(onClick = onClick)
            .testTag("news_hero_banner"),
    ) {
        // Left 50%: Full-bleed dark engine artwork with subtle ASTA emblem overlay
        Box(
            modifier = Modifier
                .weight(0.50f)
                .fillMaxHeight()
                .background(Color(0xFF0B0E14)),
        ) {
            NewsCoverImage(
                imageSource = item.imageSource,
                contentDescription = item.title,
                modifier = Modifier.fillMaxSize(),
                resolveStorageUrl = resolveStorageUrl,
            )
            // Subtle bottom/side vignette to blend naturally into the right panel
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(Color(0x22000000), Color.Transparent, Color(0x55000000))
                        )
                    )
            )
            // Crisp category / sample pill at top-left
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(2.dp),
                    color = categoryAccentColor(item.category),
                ) {
                    Text(
                        text = item.category.badgeCode,
                        color = Color(0xFF111111),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                if (item.isSample) {
                    Surface(
                        shape = RoundedCornerShape(2.dp),
                        color = Color(0xCC121212),
                        modifier = Modifier.border(0.75.dp, EpicAmberDot, RoundedCornerShape(2.dp)),
                    ) {
                        Text(
                            text = "SAMPLE",
                            color = EpicAmberDot,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }

        // Right 50%: Clean charcoal summary panel matching GDC 2023 card in screenshot
        Box(
            modifier = Modifier
                .weight(0.50f)
                .fillMaxHeight()
                .background(Color(0xFF282828))
                .padding(horizontal = 32.dp, vertical = 28.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, end = 34.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = item.title,
                    color = Color.White,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 29.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.description,
                    color = Color(0xFFAEAEAE),
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${item.date}  ·  ${item.author}",
                    color = Color(0xFF7D7D7D),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                )
            }

            // Subtle Edit/Delete quick controls top-right (48.dp touch targets)
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 18.dp, y = (-16).dp),
                horizontalArrangement = Arrangement.spacedBy((-6).dp),
            ) {
                IconButton(onClick = onEdit, modifier = Modifier.testTag("news_hero_edit")) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit Featured News", tint = EpicTextSecondary, modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = onDelete, modifier = Modifier.testTag("news_hero_delete")) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete Featured News", tint = Color(0xFFCC7770), modifier = Modifier.size(16.dp))
                }
            }

            // Crisp white external/open-detail square icon bottom-right (exact match to screenshot)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 16.dp, y = 14.dp)
                    .size(20.dp)
                    .background(Color.White, RoundedCornerShape(2.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = "Open Article",
                    tint = Color(0xFF1A1A1A),
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
private fun EmptyHeroNewsCard(
    onAddNews: () -> Unit,
    onLoadSamples: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(Color(0xFF252525))
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "ASTA Engine News & Updates",
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Publish your first official announcement or load clearly labeled sample articles.",
                color = EpicTextSecondary,
                fontSize = 13.5.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onAddNews,
                    colors = ButtonDefaults.buttonColors(containerColor = EpicGold),
                    shape = RoundedCornerShape(3.dp),
                ) {
                    Text("+ Add News", color = Color.Black, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(onClick = onLoadSamples, shape = RoundedCornerShape(3.dp)) {
                    Text("Load Samples", color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun NewsQuickLinksStrip(
    onNewsClick: () -> Unit,
    onYoutubeClick: () -> Unit,
    onQaClick: () -> Unit,
    onForumsClick: () -> Unit,
    onRoadmapClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        QuickLinkItem(Icons.Outlined.Article, Color(0xFFEA7D4C), "News", onNewsClick, "quick_link_news")
        Spacer(Modifier.width(34.dp))
        QuickLinkItem(Icons.Outlined.PlayCircleOutline, Color(0xFFB57CFF), "YouTube", onYoutubeClick, "quick_link_youtube")
        Spacer(Modifier.width(34.dp))
        QuickLinkItem(Icons.Outlined.Lightbulb, Color(0xFFF2C94C), "Q&A", onQaClick, "quick_link_qa")
        Spacer(Modifier.width(34.dp))
        QuickLinkItem(Icons.Outlined.Forum, Color(0xFF6BC983), "Forums", onForumsClick, "quick_link_forums")
        Spacer(Modifier.width(34.dp))
        QuickLinkItem(Icons.Outlined.Map, Color(0xFF4CC4B0), "Roadmap", onRoadmapClick, "quick_link_roadmap")
    }
}

@Composable
private fun QuickLinkItem(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    onClick: () -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = iconTint,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = label,
            color = Color(0xFFADADAD),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun UnrealFeaturedContentCard(
    item: NewsItemUi,
    showGoldRibbon: Boolean,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    resolveStorageUrl: (suspend (String) -> String)? = null,
) {
    Column(
        modifier = modifier
            .clickable(onClick = onClick)
            .testTag("news_featured_card_${item.id}"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Sharp 16:9 thumbnail image
            NewsCoverImage(
                imageSource = item.imageSource,
                contentDescription = item.title,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(2.dp)),
                resolveStorageUrl = resolveStorageUrl,
            )

            // Signature Unreal Gold Star Ribbon overlapping left edge on first featured card
            if (showGoldRibbon) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(top = 18.dp)
                        .offset(x = (-4).dp)
                        .background(Color(0xFFE0B227), RoundedCornerShape(topEnd = 2.dp, bottomEnd = 2.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        Icons.Default.Star,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = item.date,
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            } else {
                // Clean subtle category pill on other cards
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(2.dp),
                        color = Color(0xCC121212),
                    ) {
                        Text(
                            text = item.category.badgeCode,
                            color = categoryAccentColor(item.category),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                    if (item.isSample) {
                        Surface(
                            shape = RoundedCornerShape(2.dp),
                            color = Color(0xCC121212),
                            modifier = Modifier.border(0.75.dp, EpicAmberDot, RoundedCornerShape(2.dp)),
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
            }

            // Subtle Edit/Delete icons top-right (48.dp touch targets)
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy((-8).dp),
            ) {
                IconButton(onClick = onEdit, modifier = Modifier.testTag("news_card_edit_${item.id}")) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(0xA6121212)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit News", tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                }
                IconButton(onClick = onDelete, modifier = Modifier.testTag("news_card_delete_${item.id}")) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(0xA6121212)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete News", tint = Color(0xFFFF867A), modifier = Modifier.size(14.dp))
                    }
                }
            }
        }

        // Clean borderless magazine typography underneath thumbnail
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = item.category.displayName,
                    color = categoryAccentColor(item.category),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text("·", color = EpicTextMuted, fontSize = 11.sp)
                Text(
                    text = item.date,
                    color = EpicTextMuted,
                    fontSize = 11.sp,
                )
                if (showGoldRibbon && item.isSample) {
                    Text(
                        text = "· SAMPLE",
                        color = EpicAmberDot,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Text(
                text = item.title,
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 23.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = item.description,
                color = EpicTextSecondary,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun RightSpotlightImageCard(
    title: String,
    imageSource: String,
    isSample: Boolean,
    onClick: () -> Unit,
    testTag: String,
    resolveStorageUrl: (suspend (String) -> String)? = null,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(2.dp))
            .background(Color(0xFF232323))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        NewsCoverImage(
            imageSource = imageSource,
            contentDescription = title,
            modifier = Modifier.fillMaxSize(),
            resolveStorageUrl = resolveStorageUrl,
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color(0x33000000), Color(0xD9000000))
                    )
                )
        )
        if (isSample) {
            Surface(
                shape = RoundedCornerShape(2.dp),
                color = Color(0xCC121212),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .border(0.75.dp, EpicAmberDot, RoundedCornerShape(2.dp)),
            ) {
                Text(
                    text = "SAMPLE",
                    color = EpicAmberDot,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.AutoMirrored.Filled.OpenInNew,
                contentDescription = "Open Spotlight",
                tint = Color.White,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
fun RecentProjectCard(project: ProjectItem, viewModel: EditorViewModel) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = EpicCardBg,
        modifier = Modifier
            .width(248.dp)
            .height(145.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    project.name,
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = RoundedCornerShape(3.dp),
                    color = EpicDivider,
                ) {
                    Text(
                        project.engineVersion,
                        color = EpicGold,
                        fontSize = 10.sp,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
            Text(project.templateType, color = EpicTextSecondary, fontSize = 13.sp, maxLines = 1)
            Button(
                onClick = { viewModel.openProject(project) },
                colors = ButtonDefaults.buttonColors(containerColor = EpicGold),
                modifier = Modifier.fillMaxWidth().height(38.dp),
                shape = RoundedCornerShape(4.dp),
            ) {
                Text("Open", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
    }
}
