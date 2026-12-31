package com.example.engine

import android.content.Context
import android.net.Uri
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Built-in original cover art presets bundled under res/drawable/.
 * Keys are stored in JSON / future Firestore documents as "preset:<key>".
 */
enum class NewsImagePreset(
    val key: String,
    val label: String,
    val drawableRes: Int,
) {
    RENDERING("rendering", "PBR Rendering", R.drawable.img_news_rendering_1798712489617),
    EDITOR("editor", "Editor & Nodes", R.drawable.img_news_editor_1798712488338),
    PHYSICS("physics", "Vehicle Physics", R.drawable.img_news_physics_1798712489824),
    ANIMATION("animation", "Skeletal Rig", R.drawable.img_news_animation_1798712490230),
    PERFORMANCE("performance", "GPU Performance", R.drawable.img_news_performance_1798712489669);

    val imageUriKey: String get() = "preset:$key"

    companion object {
        fun fromKey(key: String): NewsImagePreset {
            return entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: RENDERING
        }
    }
}

/**
 * Resolves a stored [imageSource] string to a Coil image model:
 * - "preset:<key>" -> bundled R.drawable.* int
 * - "file:<absPath>" -> local copied java.io.File (uploaded via Photo Picker)
 * - "http(s)://..." -> remote URL (ready for future Firebase Storage downloads)
 */
fun resolveNewsImageModel(imageSource: String): Any {
    return when {
        imageSource.startsWith("preset:") -> {
            NewsImagePreset.fromKey(imageSource.removePrefix("preset:")).drawableRes
        }
        imageSource.startsWith("file:") -> {
            val file = File(imageSource.removePrefix("file:"))
            if (file.exists()) file else NewsImagePreset.RENDERING.drawableRes
        }
        imageSource.startsWith("http://") || imageSource.startsWith("https://") -> {
            imageSource
        }
        imageSource.startsWith("content://") -> {
            Uri.parse(imageSource)
        }
        else -> NewsImagePreset.RENDERING.drawableRes
    }
}

fun formatNewsDate(millis: Long): String {
    return SimpleDateFormat("MMM dd, yyyy", Locale.US).format(Date(millis))
}

/**
 * Remote/Local data source contract so Firebase Firestore + Storage can be plugged
 * in cleanly later without changing UI screens or EditorViewModel.
 */
interface NewsDataSource {
    val isRemoteConfigured: Boolean
    suspend fun fetchAll(): List<NewsItemUi>
    suspend fun saveItem(item: NewsItemUi)
    suspend fun deleteItem(id: String)
}

/**
 * Placeholder adapter prepared for future Firebase Firestore integration.
 *
 * Expected Firestore collection: "asta_engine_news"
 * Expected document fields:
 * - id: String
 * - title: String
 * - description: String
 * - fullContent: String
 * - category: String (NewsCategory.name)
 * - publishedAtMillis: Long
 * - imageSource: String (Firebase Storage HTTPS download URL or "preset:<key>")
 * - author: String
 * - isSample: Boolean
 */
class FirebaseNewsDataSource(
    private val firebaseRepository: FirebaseRepository? = null,
    val collectionPath: String = "asta_engine_news",
) : NewsDataSource {
    val isFirebaseAttached: Boolean get() = firebaseRepository != null
    val isOnline: Boolean get() = firebaseRepository?.isNetworkAvailable() ?: false
    override val isRemoteConfigured: Boolean
        get() = firebaseRepository != null && firebaseRepository.isSignedIn

    override suspend fun fetchAll(): List<NewsItemUi> {
        val repo = firebaseRepository ?: return emptyList()
        if (!repo.isSignedIn) return emptyList()
        return repo.fetchPublishedNews().getOrDefault(emptyList())
    }

    override suspend fun saveItem(item: NewsItemUi) {
        val repo = firebaseRepository ?: return
        if (!repo.isSignedIn) return
        repo.saveCloudNews(item)
    }

    suspend fun saveItemWithResult(item: NewsItemUi): Result<NewsItemUi> {
        val repo = firebaseRepository
            ?: return Result.failure(IllegalStateException("Firebase not attached"))
        return repo.saveCloudNews(item)
    }

    override suspend fun deleteItem(id: String) {
        val repo = firebaseRepository ?: return
        if (!repo.isSignedIn) return
        repo.deleteCloudNews(id)
    }
}

/**
 * On-device JSON persistence + internal storage image importer.
 * Zero storage permissions required (uses Android Photo Picker URI streams).
 */
class LocalNewsDataSource(
    private val filesDir: File,
    private val context: Context? = null,
) : NewsDataSource {
    override val isRemoteConfigured: Boolean = false

    private val storageFile: File get() = File(filesDir, "asta_news_feed.json")
    private val imagesDir: File get() = File(filesDir, "news_images").apply { mkdirs() }

    override suspend fun fetchAll(): List<NewsItemUi> = withContext(Dispatchers.IO) {
        if (!storageFile.exists()) return@withContext emptyList()
        runCatching {
            parseJsonArray(storageFile.readText(Charsets.UTF_8))
        }.getOrDefault(emptyList())
    }

    override suspend fun saveItem(item: NewsItemUi) = withContext(Dispatchers.IO) {
        val current = fetchAll().toMutableList()
        val idx = current.indexOfFirst { it.id == item.id }
        if (idx >= 0) current[idx] = item else current.add(item)
        writeList(current)
    }

    override suspend fun deleteItem(id: String) = withContext(Dispatchers.IO) {
        val current = fetchAll().filterNot { it.id == id }
        writeList(current)
    }

    suspend fun replaceAll(items: List<NewsItemUi>) = withContext(Dispatchers.IO) {
        writeList(items)
    }

    /**
     * Copies a Photo Picker URI into app-private internal storage so the image stays
     * readable across app restarts without requesting storage permissions.
     */
    suspend fun copyPickedImageToInternalStorage(uri: Uri): String? = withContext(Dispatchers.IO) {
        val resolver = context?.contentResolver ?: return@withContext null
        runCatching {
            val destFile = File(imagesDir, "news_${UUID.randomUUID()}.jpg")
            resolver.openInputStream(uri)?.use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext null
            if (destFile.length() > 0L) "file:${destFile.absolutePath}" else null
        }.getOrNull()
    }

    private fun writeList(items: List<NewsItemUi>) {
        if (!filesDir.exists()) filesDir.mkdirs()
        val sorted = items.sortedByDescending { it.publishedAtMillis }
        storageFile.writeText(serializeList(sorted), Charsets.UTF_8)
    }

    internal fun serializeList(items: List<NewsItemUi>): String {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("description", item.description)
                    put("date", item.date)
                    put("tag", item.tag)
                    put("category", item.category.name)
                    put("fullContent", item.fullContent)
                    put("publishedAtMillis", item.publishedAtMillis)
                    put("imageSource", item.imageSource)
                    put("isSample", item.isSample)
                    put("author", item.author)
                    put("sourceType", item.sourceType.name)
                    if (item.remoteDocumentId != null) {
                        put("remoteDocumentId", item.remoteDocumentId)
                    }
                    if (item.storagePath != null) {
                        put("storagePath", item.storagePath)
                    }
                    if (item.engineVersion != null) {
                        put("engineVersion", item.engineVersion)
                    }
                }
            )
        }
        return arr.toString(2)
    }

    internal fun parseJsonArray(json: String): List<NewsItemUi> {
        val arr = JSONArray(json)
        val result = ArrayList<NewsItemUi>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val categoryName = obj.optString("category", NewsCategory.ENGINE_UPDATES.name)
            val category = NewsCategory.entries.firstOrNull { it.name == categoryName }
                ?: NewsCategory.ENGINE_UPDATES
            val isSample = obj.optBoolean("isSample", false)
            val sourceName = obj.optString("sourceType", if (isSample) NewsSourceType.SAMPLE.name else NewsSourceType.LOCAL.name)
            val sourceType = NewsSourceType.entries.firstOrNull { it.name == sourceName }
                ?: if (isSample) NewsSourceType.SAMPLE else NewsSourceType.LOCAL
            val publishedAt = obj.optLong("publishedAtMillis", 0L).let {
                if (it > 0L) it else System.currentTimeMillis()
            }
            val desc = obj.optString("description", "")
            result.add(
                NewsItemUi(
                    id = obj.optString("id", "news_${i}_${publishedAt}"),
                    title = obj.optString("title", "Untitled News"),
                    description = desc,
                    date = obj.optString("date", formatNewsDate(publishedAt)),
                    tag = obj.optString("tag", category.badgeCode),
                    category = category,
                    fullContent = obj.optString("fullContent", desc),
                    publishedAtMillis = publishedAt,
                    imageSource = obj.optString("imageSource", NewsImagePreset.RENDERING.imageUriKey),
                    isSample = isSample,
                    author = obj.optString("author", "ASTA Engine Team"),
                    sourceType = sourceType,
                    remoteDocumentId = if (obj.has("remoteDocumentId")) obj.optString("remoteDocumentId") else null,
                    storagePath = if (obj.has("storagePath")) obj.optString("storagePath") else null,
                    engineVersion = if (obj.has("engineVersion")) obj.optString("engineVersion") else null,
                )
            )
        }
        return result.sortedByDescending { it.publishedAtMillis }
    }
}

/**
 * Single source of truth for Engine News & Updates.
 * - Always returns news sorted newest-to-oldest.
 * - Seeds clearly labeled demo/sample entries only when local storage is empty.
 * - Supports future remote sync from [remoteSource] (FirebaseNewsDataSource).
 */
class NewsRepository(
    private val localSource: LocalNewsDataSource? = null,
    private val remoteSource: NewsDataSource = FirebaseNewsDataSource(),
) {
    val isRemoteSyncReady: Boolean get() = remoteSource.isRemoteConfigured

    suspend fun loadNews(): List<NewsItemUi> {
        val local = localSource?.fetchAll().orEmpty()
        val items = if (local.isNotEmpty()) {
            local
        } else {
            val samples = defaultSampleNews()
            localSource?.replaceAll(samples)
            samples
        }
        return sortNewestFirst(items)
    }

    suspend fun addNews(item: NewsItemUi): List<NewsItemUi> {
        val normalized = item.copy(
            id = item.id.ifBlank { "news_${UUID.randomUUID()}" },
            tag = item.category.badgeCode,
            date = item.date.ifBlank { formatNewsDate(item.publishedAtMillis) },
            sourceType = if (item.isSample) NewsSourceType.SAMPLE else NewsSourceType.LOCAL,
        )
        localSource?.saveItem(normalized)
        if (remoteSource.isRemoteConfigured) {
            if (remoteSource is FirebaseNewsDataSource) {
                val synced = remoteSource.saveItemWithResult(normalized).getOrNull()
                if (synced != null) {
                    localSource?.saveItem(synced)
                }
            } else {
                remoteSource.saveItem(normalized)
            }
        }
        return loadNews()
    }

    suspend fun updateNews(item: NewsItemUi): List<NewsItemUi> {
        val normalized = item.copy(
            tag = item.category.badgeCode,
            date = item.date.ifBlank { formatNewsDate(item.publishedAtMillis) },
            sourceType = if (item.isSample) NewsSourceType.SAMPLE else item.sourceType,
        )
        localSource?.saveItem(normalized)
        if (remoteSource.isRemoteConfigured) {
            if (remoteSource is FirebaseNewsDataSource) {
                val synced = remoteSource.saveItemWithResult(normalized).getOrNull()
                if (synced != null) {
                    localSource?.saveItem(synced)
                }
            } else {
                remoteSource.saveItem(normalized)
            }
        }
        return loadNews()
    }

    suspend fun deleteNews(id: String): List<NewsItemUi> {
        localSource?.deleteItem(id)
        if (remoteSource.isRemoteConfigured) {
            remoteSource.deleteItem(id)
        }
        val remaining = localSource?.fetchAll().orEmpty()
        return sortNewestFirst(remaining)
    }

    suspend fun syncFromRemote(): Pair<List<NewsItemUi>, String> {
        val firebaseSource = remoteSource as? FirebaseNewsDataSource
        if (firebaseSource != null && firebaseSource.isFirebaseAttached && !remoteSource.isRemoteConfigured) {
            return loadNews() to if (firebaseSource.isOnline) {
                "Sign in with Google to sync ASTA Cloud news. Showing offline cache."
            } else {
                "Offline mode · showing locally cached news feed."
            }
        }
        if (!remoteSource.isRemoteConfigured) {
            return loadNews() to "Firebase feed is ready for connection. Showing local & demo news."
        }
        if (firebaseSource != null && !firebaseSource.isOnline) {
            return loadNews() to "Offline mode · showing locally cached Firebase news."
        }
        val remoteItems = remoteSource.fetchAll()
        if (remoteItems.isNotEmpty()) {
            val localOnly = localSource?.fetchAll().orEmpty().filter { localItem ->
                !localItem.isSample &&
                    localItem.sourceType == NewsSourceType.LOCAL &&
                    remoteItems.none { it.id == localItem.id }
            }
            val merged = sortNewestFirst(remoteItems + localOnly)
            localSource?.replaceAll(merged)
            return merged to "Synced ${remoteItems.size} cloud articles from Firestore & Storage."
        }
        return loadNews() to "Firebase connected, no remote news published yet."
    }

    suspend fun restoreSampleNews(): List<NewsItemUi> {
        val samples = sortNewestFirst(defaultSampleNews())
        localSource?.replaceAll(samples)
        return samples
    }

    suspend fun importImage(uri: Uri): String? {
        return localSource?.copyPickedImageToInternalStorage(uri)
    }

    fun filterByCategory(items: List<NewsItemUi>, category: NewsCategory?): List<NewsItemUi> {
        val sorted = sortNewestFirst(items)
        return if (category == null) sorted else sorted.filter { it.category == category }
    }

    companion object {
        fun sortNewestFirst(items: List<NewsItemUi>): List<NewsItemUi> {
            return items.sortedWith(
                compareByDescending<NewsItemUi> { it.publishedAtMillis }
                    .thenBy { it.title }
            )
        }

        /**
         * Clearly labeled DEMO/SAMPLE entries demonstrating all 8 news categories.
         * These are illustrative placeholders until real official news are added
         * manually or synced from Firebase Firestore.
         */
        fun defaultSampleNews(baseTimeMillis: Long = System.currentTimeMillis()): List<NewsItemUi> {
            val day = 86_400_000L
            return listOf(
                NewsItemUi(
                    id = "sample_01",
                    title = "[Sample] Volumetric Lighting & PBR Material Preview",
                    description = "Demo article illustrating how new rendering features and visual showcases appear inside ASTA ENGINE.",
                    fullContent = "DEMO PREVIEW ARTICLE — Replace this entry with an official announcement from the News Manager or via Firebase Firestore.\n\nThis sample showcases the New Features layout inside ASTA ENGINE LAUNCHER. Official posts can include cover photography or engine screenshots, high-level release summaries, technical deep dives, and step-by-step migration notes.\n\nTo edit, replace its cover image, or remove this sample item, tap the Edit or Delete button in the header above.",
                    category = NewsCategory.NEW_FEATURES,
                    tag = NewsCategory.NEW_FEATURES.badgeCode,
                    publishedAtMillis = baseTimeMillis - day * 1,
                    date = formatNewsDate(baseTimeMillis - day * 1),
                    imageSource = NewsImagePreset.RENDERING.imageUriKey,
                    isSample = true,
                    author = "Demo Feed · ASTA Team",
                    sourceType = NewsSourceType.SAMPLE,
                ),
                NewsItemUi(
                    id = "sample_02",
                    title = "[Sample] ASTA Engine Workspace & Update Notes Format",
                    description = "Example update post demonstrating version highlights, editor improvements, and release summaries.",
                    fullContent = "DEMO PREVIEW ARTICLE — This is placeholder sample content, not a live release announcement.\n\nUse the Engine Updates category whenever publishing official engine versions, toolchain updates, OpenGL ES 3.0 shader revisions, or NDK compatibility notes.\n\nWhen connected to Firebase Firestore in the future, documents stored in the 'asta_engine_news' collection will automatically populate this feed ordered newest-to-oldest.",
                    category = NewsCategory.ENGINE_UPDATES,
                    tag = NewsCategory.ENGINE_UPDATES.badgeCode,
                    publishedAtMillis = baseTimeMillis - day * 3,
                    date = formatNewsDate(baseTimeMillis - day * 3),
                    imageSource = NewsImagePreset.EDITOR.imageUriKey,
                    isSample = true,
                    author = "Demo Feed · Release Notes",
                    sourceType = NewsSourceType.SAMPLE,
                ),
                NewsItemUi(
                    id = "sample_03",
                    title = "[Sample] Vehicle Suspension & Physics Test Track Log",
                    description = "Sample developer diary entry showcasing behind-the-scenes physics and gameplay prototyping progress.",
                    fullContent = "DEMO PREVIEW ARTICLE — Illustrative development journal entry.\n\nThe Development News category is ideal for weekly progress snapshots, architecture experiments, vehicle suspension tuning notes, and upcoming roadmap previews.\n\nYou can attach your own local screenshots directly from your device gallery using the Android Photo Picker when creating or editing any article.",
                    category = NewsCategory.DEVELOPMENT_NEWS,
                    tag = NewsCategory.DEVELOPMENT_NEWS.badgeCode,
                    publishedAtMillis = baseTimeMillis - day * 5,
                    date = formatNewsDate(baseTimeMillis - day * 5),
                    imageSource = NewsImagePreset.PHYSICS.imageUriKey,
                    isSample = true,
                    author = "Demo Feed · Physics Lab",
                    sourceType = NewsSourceType.SAMPLE,
                ),
                NewsItemUi(
                    id = "sample_04",
                    title = "[Sample] Render Batching & Frustum Culling Guide",
                    description = "Example performance improvement article covering draw-call reductions and mobile frame-pacing targets.",
                    fullContent = "DEMO PREVIEW ARTICLE — Sample technical write-up.\n\nUse the Performance Improvements category to share verified profiler captures, GPU memory optimizations, shadow map tuning tips, and batching benchmarks measured on target Android hardware.\n\nAll cards automatically remain sorted from the newest publication date to the oldest.",
                    category = NewsCategory.PERFORMANCE_IMPROVEMENTS,
                    tag = NewsCategory.PERFORMANCE_IMPROVEMENTS.badgeCode,
                    publishedAtMillis = baseTimeMillis - day * 8,
                    date = formatNewsDate(baseTimeMillis - day * 8),
                    imageSource = NewsImagePreset.PERFORMANCE.imageUriKey,
                    isSample = true,
                    author = "Demo Feed · Graphics Core",
                    sourceType = NewsSourceType.SAMPLE,
                ),
                NewsItemUi(
                    id = "sample_05",
                    title = "[Sample] Skeletal Rigging & Blend Space Walkthrough",
                    description = "Placeholder tutorial post illustrating how learning guides and animation workflows appear in the hub.",
                    fullContent = "DEMO PREVIEW ARTICLE — Sample tutorial format.\n\nThe Tutorials category helps developers discover structured guides for bone hierarchies, keyframe editing, blueprint graphs, material setup, and scene lighting.\n\nOpen 'View All' to filter strictly by Tutorials or add your own custom learning guides.",
                    category = NewsCategory.TUTORIALS,
                    tag = NewsCategory.TUTORIALS.badgeCode,
                    publishedAtMillis = baseTimeMillis - day * 11,
                    date = formatNewsDate(baseTimeMillis - day * 11),
                    imageSource = NewsImagePreset.ANIMATION.imageUriKey,
                    isSample = true,
                    author = "Demo Feed · Learning Hub",
                    sourceType = NewsSourceType.SAMPLE,
                ),
                NewsItemUi(
                    id = "sample_06",
                    title = "[Sample] New Node & Scene Authoring Tools Preview",
                    description = "Demo post showcasing how newly added editor tools and workflow utilities can be announced.",
                    fullContent = "DEMO PREVIEW ARTICLE — Placeholder tools update.\n\nAnnounce newly shipped inspectors, snapping helpers, gizmo improvements, importers, and blueprint nodes under the New Tools category so teams can quickly adopt them.",
                    category = NewsCategory.NEW_TOOLS,
                    tag = NewsCategory.NEW_TOOLS.badgeCode,
                    publishedAtMillis = baseTimeMillis - day * 14,
                    date = formatNewsDate(baseTimeMillis - day * 14),
                    imageSource = NewsImagePreset.EDITOR.imageUriKey,
                    isSample = true,
                    author = "Demo Feed · Tools Team",
                    sourceType = NewsSourceType.SAMPLE,
                ),
                NewsItemUi(
                    id = "sample_07",
                    title = "[Sample] Stability & Bug Fix Patch Summary Template",
                    description = "Example patch-notes entry listing resolved issues, crash fixes, and regression checks.",
                    fullContent = "DEMO PREVIEW ARTICLE — Template for patch notes.\n\nUse the Bug Fixes category to record verified defect resolutions, reproduction summaries, and affected subsystems clearly for developers upgrading projects.",
                    category = NewsCategory.BUG_FIXES,
                    tag = NewsCategory.BUG_FIXES.badgeCode,
                    publishedAtMillis = baseTimeMillis - day * 18,
                    date = formatNewsDate(baseTimeMillis - day * 18),
                    imageSource = NewsImagePreset.PERFORMANCE.imageUriKey,
                    isSample = true,
                    author = "Demo Feed · QA Team",
                    sourceType = NewsSourceType.SAMPLE,
                ),
                NewsItemUi(
                    id = "sample_08",
                    title = "[Sample] Creator Showcase & Community Highlights Format",
                    description = "Demo community post demonstrating how creator scenes, events, and showcases can be featured.",
                    fullContent = "DEMO PREVIEW ARTICLE — Sample community highlight.\n\nWhen real community submissions or events are available, feature them here under Community News with custom uploaded artwork and creator credits.",
                    category = NewsCategory.COMMUNITY_NEWS,
                    tag = NewsCategory.COMMUNITY_NEWS.badgeCode,
                    publishedAtMillis = baseTimeMillis - day * 21,
                    date = formatNewsDate(baseTimeMillis - day * 21),
                    imageSource = NewsImagePreset.RENDERING.imageUriKey,
                    isSample = true,
                    author = "Demo Feed · Community",
                    sourceType = NewsSourceType.SAMPLE,
                ),
            )
        }
    }
}
