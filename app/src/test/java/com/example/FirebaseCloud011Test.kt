package com.example

import com.example.engine.CloudNewsDoc
import com.example.engine.CloudRemoteConfigState
import com.example.engine.EngineReleaseDoc
import com.example.engine.EngineReleaseNoteUi
import com.example.engine.FirebaseNewsDataSource
import com.example.engine.FirebaseRepository
import com.example.engine.LocalNewsDataSource
import com.example.engine.NewsCategory
import com.example.engine.NewsItemUi
import com.example.engine.NewsRepository
import com.example.engine.NewsSourceType
import com.example.engine.ReleasesCacheCodec
import com.example.engine.RemoteConfigCacheCodec
import com.example.ui.EditorViewModel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.io.path.createTempDirectory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FirebaseCloud011Test {

    @Test
    fun defaultReleaseCatalogCoversAllVersionsFrom01To011NewestFirst() {
        val releases = FirebaseRepository.defaultReleaseCatalog01To011()
        val expectedVersions = listOf(
            "0.11", "0.10", "0.9", "0.8", "0.7",
            "0.6", "0.5", "0.4", "0.3", "0.2", "0.1",
        )
        assertEquals(11, releases.size)
        assertEquals(expectedVersions, releases.map { it.version })
        assertTrue(releases.first().isLatest)
        assertTrue(releases.drop(1).none { it.isLatest })
        assertTrue(releases.all { it.highlights.isNotEmpty() && it.summary.isNotBlank() })
    }

    @Test
    fun remoteConfigCacheCodecRoundTripsAndFallsBackSafely() {
        val tempDir: File = createTempDirectory("asta_rc_cache").toFile()
        try {
            val cacheFile = File(tempDir, "asta_remote_config_cache.json")
            // Missing file returns built-in defaults
            val fallback = RemoteConfigCacheCodec.read(cacheFile)
            assertEquals("0.11", fallback.latestEngineVersion)
            assertEquals("0.1", fallback.minSupportedVersion)
            assertTrue(fallback.fromCache)

            // Write and re-read persisted Remote Config
            val fetched = CloudRemoteConfigState(
                latestEngineVersion = "0.11.2",
                minSupportedVersion = "0.1",
                releaseChannel = "Production",
                newsSyncEnabled = false,
                launcherBannerText = "ASTA ENGINE 0.11.2 Cloud Hotfix",
                featureHighlightTitle = "Realistic Skeletal Pipeline",
                fetchedAtMillis = 1_780_000_000_000L,
                fromCache = false,
            )
            RemoteConfigCacheCodec.write(cacheFile, fetched)
            val restored = RemoteConfigCacheCodec.read(cacheFile)
            assertEquals("0.11.2", restored.latestEngineVersion)
            assertEquals("0.1", restored.minSupportedVersion)
            assertEquals("Production", restored.releaseChannel)
            assertFalse(restored.newsSyncEnabled)
            assertEquals("ASTA ENGINE 0.11.2 Cloud Hotfix", restored.launcherBannerText)
            assertEquals(1_780_000_000_000L, restored.fetchedAtMillis)
            assertTrue(restored.fromCache)

            // Corrupted JSON falls back cleanly without crashing
            cacheFile.writeText("{invalid-json", Charsets.UTF_8)
            val recovered = RemoteConfigCacheCodec.read(cacheFile)
            assertEquals("0.11", recovered.latestEngineVersion)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun releasesCacheCodecAndMergePreserveNewestCloudOverrides() {
        val tempDir: File = createTempDirectory("asta_rel_cache").toFile()
        try {
            val cacheFile = File(tempDir, "asta_releases_cache.json")
            val cloudPatch = EngineReleaseNoteUi(
                id = "asta_0_11",
                version = "0.11",
                versionCode = 110,
                title = "ASTA ENGINE 0.11 — Cloud Updated Title",
                summary = "Updated summary fetched from Firestore.",
                highlights = listOf("Cloud highlight 1", "Cloud highlight 2"),
                releaseDate = "2026-12-31",
                imageSource = "https://firebasestorage.googleapis.com/v0/b/demo/o/011.png",
                downloadSizeLabel = "150 MB",
                channel = "Production",
                isLatest = true,
                sourceLabel = "Firebase Cloud",
            )
            val merged = FirebaseRepository.mergeReleasesNewestFirst(
                primary = listOf(cloudPatch),
                fallback = FirebaseRepository.defaultReleaseCatalog01To011(),
            )
            assertEquals(11, merged.size)
            assertEquals("ASTA ENGINE 0.11 — Cloud Updated Title", merged.first().title)
            assertEquals("Firebase Cloud", merged.first().sourceLabel)

            ReleasesCacheCodec.write(cacheFile, merged)
            val restored = ReleasesCacheCodec.read(cacheFile)
            assertEquals(11, restored.size)
            assertEquals("0.11", restored.first().version)
            assertEquals("0.1", restored.last().version)
            assertEquals("Firebase Cloud", restored.first().sourceLabel)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun cloudNewsDocAndEngineReleaseDocMapSafelyToUiModels() {
        val doc = CloudNewsDoc(
            id = "cloud_news_011",
            userId = "user_123",
            title = "ASTA 0.11 Cloud Sync Live",
            description = "Firestore news and Firebase Storage images.",
            fullContent = "Full changelog details for 0.11.",
            category = "UNKNOWN_FUTURE_CATEGORY",
            publishedAtMillis = 1_790_000_000_000L,
            imageSource = "storage:news_images/banner_011.jpg",
            storagePath = "news_images/banner_011.jpg",
            author = "ASTA Team",
            sample = false,
            published = true,
            official = true,
            engineVersion = "0.11",
        )
        val ui = doc.toNewsItemUi()
        assertEquals("cloud_news_011", ui.id)
        assertEquals(NewsCategory.ENGINE_UPDATES, ui.category)
        assertEquals(NewsSourceType.FIREBASE, ui.sourceType)
        assertEquals("news_images/banner_011.jpg", ui.storagePath)
        assertEquals("0.11", ui.engineVersion)
        assertFalse(ui.isSample)

        val relDoc = EngineReleaseDoc(
            id = "rel_0_9",
            version = "0.9",
            versionCode = 90L,
            title = "ASTA ENGINE 0.9",
            summary = "Skeletal studio",
            changelog = listOf("Bones", "State Machine"),
            releaseDate = "2026-10-04",
            imageSource = "gs://gen-lang-client-0966447795.firebasestorage.app/releases/0_9.png",
            downloadSizeLabel = "118 MB",
            channel = "Production",
            published = true,
            latest = false,
        )
        val relUi = relDoc.toReleaseNoteUi()
        assertEquals("0.9", relUi.version)
        assertEquals(90, relUi.versionCode)
        assertEquals(listOf("Bones", "State Machine"), relUi.highlights)
        assertEquals("Firebase Cloud", relUi.sourceLabel)
    }

    @Test
    fun localNewsDataSourcePersistsStoragePathAndEngineVersionOffline() = runTest {
        val tempDir: File = createTempDirectory("asta_news_cloud_cache").toFile()
        try {
            val local = LocalNewsDataSource(tempDir)
            val cachedRemoteArticle = NewsItemUi(
                id = "cached_011",
                title = "Cached Release Banner",
                description = "Works offline too",
                fullContent = "Detailed offline cached news.",
                date = "Dec 31, 2026",
                category = NewsCategory.ENGINE_UPDATES,
                publishedAtMillis = System.currentTimeMillis() + 50_000L,
                imageSource = "https://firebasestorage.googleapis.com/v0/b/test/o/news.png",
                isSample = false,
                author = "ASTA Cloud",
                sourceType = NewsSourceType.FIREBASE,
                remoteDocumentId = "cached_011",
                storagePath = "news_images/news.png",
                engineVersion = "0.11",
            )
            local.saveItem(cachedRemoteArticle)

            val repo = NewsRepository(localSource = local, remoteSource = FirebaseNewsDataSource())
            repo.addNews(
                NewsItemUi(
                    id = "local_draft_011",
                    title = "Local Offline Draft",
                    description = "Queued locally while offline",
                    date = "Dec 31, 2026",
                    category = NewsCategory.NEW_FEATURES,
                    publishedAtMillis = System.currentTimeMillis() + 60_000L,
                    isSample = false,
                    engineVersion = "0.11",
                )
            )

            val reloaded = NewsRepository(localSource = LocalNewsDataSource(tempDir)).loadNews()
            val cached = reloaded.first { it.id == "cached_011" }
            assertEquals("news_images/news.png", cached.storagePath)
            assertEquals("0.11", cached.engineVersion)
            assertEquals(NewsSourceType.FIREBASE, cached.sourceType)

            val draft = reloaded.first { it.id == "local_draft_011" }
            assertEquals("0.11", draft.engineVersion)
            assertEquals(NewsSourceType.LOCAL, draft.sourceType)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun editorViewModelInitializesCloudDefaultsAndFull01To011Archive() {
        val viewModel = EditorViewModel()
        val state = viewModel.uiState.value
        assertEquals(11, state.engineReleasesCatalog.size)
        assertEquals("0.11", state.engineReleasesCatalog.first().version)
        assertEquals("0.1", state.engineReleasesCatalog.last().version)
        assertEquals("0.11", state.cloudRemoteConfig.latestEngineVersion)
        assertFalse(state.firebaseSignedIn)
    }
}
