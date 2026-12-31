package com.example

import com.example.engine.FirebaseNewsDataSource
import com.example.engine.LocalNewsDataSource
import com.example.engine.NewsCategory
import com.example.engine.NewsImagePreset
import com.example.engine.NewsItemUi
import com.example.engine.NewsRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import kotlin.io.path.createTempDirectory

@RunWith(RobolectricTestRunner::class)
class NewsRepositoryTest {

    @Test
    fun defaultSampleNewsCoversAllEightCategoriesAndMarksSamples() {
        val samples = NewsRepository.defaultSampleNews(baseTimeMillis = 1_700_000_000_000L)
        assertTrue(samples.all { it.isSample })
        val covered = samples.map { it.category }.toSet()
        assertEquals(NewsCategory.entries.toSet(), covered)
    }

    @Test
    fun sortNewestFirstOrdersDescendingByTimestamp() {
        val items = listOf(
            NewsItemUi("old", "Old", "d", "Jan 01", publishedAtMillis = 1_000L),
            NewsItemUi("new", "New", "d", "Jan 03", publishedAtMillis = 3_000L),
            NewsItemUi("mid", "Mid", "d", "Jan 02", publishedAtMillis = 2_000L),
        )
        val sorted = NewsRepository.sortNewestFirst(items)
        assertEquals(listOf("new", "mid", "old"), sorted.map { it.id })
    }

    @Test
    fun localCrudPersistsAddEditDeleteAndKeepsOrder() = runTest {
        val tempDir: File = createTempDirectory("asta_news_test").toFile()
        try {
            val local = LocalNewsDataSource(tempDir)
            val repo = NewsRepository(localSource = local, remoteSource = FirebaseNewsDataSource())

            val initial = repo.loadNews()
            assertEquals(8, initial.size)

            val added = repo.addNews(
                NewsItemUi(
                    id = "",
                    title = "Official Release Note",
                    description = "Summary text",
                    fullContent = "Detailed release content.",
                    date = "Dec 31, 2026",
                    category = NewsCategory.NEW_FEATURES,
                    publishedAtMillis = System.currentTimeMillis() + 10_000L,
                    imageSource = NewsImagePreset.PHYSICS.imageUriKey,
                    isSample = false,
                    author = "Release Engineer",
                )
            )
            assertEquals(9, added.size)
            assertEquals("Official Release Note", added.first().title)
            assertFalse(added.first().isSample)

            val createdId = added.first().id
            val updated = repo.updateNews(
                added.first().copy(
                    title = "Official Release Note (Updated)",
                    category = NewsCategory.BUG_FIXES,
                )
            )
            val editedItem = updated.first { it.id == createdId }
            assertEquals("Official Release Note (Updated)", editedItem.title)
            assertEquals(NewsCategory.BUG_FIXES, editedItem.category)

            // Re-instantiate repository to verify real JSON persistence on disk
            val reloaded = NewsRepository(localSource = LocalNewsDataSource(tempDir)).loadNews()
            assertEquals(9, reloaded.size)
            assertEquals("Official Release Note (Updated)", reloaded.first { it.id == createdId }.title)

            val afterDelete = repo.deleteNews(createdId)
            assertEquals(8, afterDelete.size)
            assertTrue(afterDelete.none { it.id == createdId })

            // Category filtering check
            val tutorials = repo.filterByCategory(afterDelete, NewsCategory.TUTORIALS)
            assertEquals(1, tutorials.size)
            assertEquals(NewsCategory.TUTORIALS, tutorials.first().category)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun syncFromRemoteReturnsReadyStatusWhenFirebaseNotConfigured() = runTest {
        val repo = NewsRepository(remoteSource = FirebaseNewsDataSource())
        assertFalse(repo.isRemoteSyncReady)
        val (items, message) = repo.syncFromRemote()
        assertTrue(items.isNotEmpty())
        assertTrue(message.contains("Firebase", ignoreCase = true))
    }
}
