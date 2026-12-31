package com.example.engine

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import androidx.annotation.Keep
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.snapshots
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.remoteConfig
import com.google.firebase.remoteconfig.remoteConfigSettings
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.storage
import com.google.firebase.storage.storageMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

// ==================== STRUCTURED FIRESTORE ERROR HANDLER ====================

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?,
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

// ==================== FIRESTORE MODELS ====================

@Keep
@IgnoreExtraProperties
data class UserCloudProfileDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val preferredChannel: String = "Production",
    val lastEngineVersion: String = ASTA_CURRENT_ENGINE_VERSION,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CloudNewsDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val description: String = "",
    val fullContent: String = "",
    val category: String = NewsCategory.ENGINE_UPDATES.name,
    val publishedAtMillis: Long = 0L,
    val imageSource: String = NewsImagePreset.RENDERING.imageUriKey,
    val storagePath: String? = null,
    val author: String = "ASTA Engine Team",
    val sample: Boolean = false,
    val published: Boolean = true,
    val official: Boolean = false,
    val engineVersion: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toNewsItemUi(): NewsItemUi {
        val cat = NewsCategory.entries.firstOrNull { it.name == category } ?: NewsCategory.ENGINE_UPDATES
        val timestampMs = if (publishedAtMillis > 0L) publishedAtMillis else (createdAt?.toDate()?.time ?: System.currentTimeMillis())
        return NewsItemUi(
            id = id.ifBlank { "cloud_${timestampMs}" },
            title = title.ifBlank { "ASTA ENGINE Cloud News" },
            description = description.ifBlank { title },
            date = formatNewsDate(timestampMs),
            tag = cat.badgeCode,
            category = cat,
            fullContent = fullContent.ifBlank { description },
            publishedAtMillis = timestampMs,
            imageSource = imageSource.ifBlank { NewsImagePreset.RENDERING.imageUriKey },
            isSample = sample,
            author = author.ifBlank { "ASTA Engine Team" },
            sourceType = NewsSourceType.FIREBASE,
            remoteDocumentId = id.ifBlank { null },
            storagePath = storagePath,
            engineVersion = engineVersion,
        )
    }
}

@Keep
@IgnoreExtraProperties
data class EngineReleaseDoc(
    @DocumentId val id: String = "",
    val version: String = "",
    val versionCode: Long = 0L,
    val title: String = "",
    val summary: String = "",
    val changelog: List<String> = emptyList(),
    val releaseDate: String = "",
    val imageSource: String = NewsImagePreset.RENDERING.imageUriKey,
    val downloadSizeLabel: String = "",
    val channel: String = "Production",
    val published: Boolean = true,
    val latest: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toReleaseNoteUi(): EngineReleaseNoteUi {
        return EngineReleaseNoteUi(
            id = id.ifBlank { "asta_${version.replace('.', '_')}" },
            version = version.ifBlank { "0.11" },
            versionCode = versionCode.toInt(),
            title = title.ifBlank { "ASTA ENGINE $version" },
            summary = summary,
            highlights = changelog,
            releaseDate = releaseDate,
            imageSource = imageSource.ifBlank { NewsImagePreset.RENDERING.imageUriKey },
            downloadSizeLabel = downloadSizeLabel,
            channel = channel.ifBlank { "Production" },
            isLatest = latest || version == "0.11",
            sourceLabel = "Firebase Cloud",
        )
    }
}

// ==================== REMOTE CONFIG & CACHE MODELS ====================

data class CloudRemoteConfigState(
    val latestEngineVersion: String = "0.11",
    val minSupportedVersion: String = "0.1",
    val releaseChannel: String = "Production",
    val newsSyncEnabled: Boolean = true,
    val launcherBannerText: String = "ASTA ENGINE 0.11 Cloud · Full Release Archive 0.1 – 0.11",
    val featureHighlightTitle: String = "Realistic Human Characters & Project Browser",
    val fetchedAtMillis: Long = 0L,
    val fromCache: Boolean = true,
) {
    companion object {
        const val KEY_LATEST_VERSION = "asta_latest_engine_version"
        const val KEY_MIN_SUPPORTED_VERSION = "asta_min_supported_version"
        const val KEY_RELEASE_CHANNEL = "asta_release_channel"
        const val KEY_NEWS_SYNC_ENABLED = "asta_news_sync_enabled"
        const val KEY_LAUNCHER_BANNER_TEXT = "asta_launcher_banner_text"
        const val KEY_FEATURE_HIGHLIGHT_TITLE = "asta_feature_highlight_title"

        fun defaultsMap(): Map<String, Any> = mapOf(
            KEY_LATEST_VERSION to "0.11",
            KEY_MIN_SUPPORTED_VERSION to "0.1",
            KEY_RELEASE_CHANNEL to "Production",
            KEY_NEWS_SYNC_ENABLED to true,
            KEY_LAUNCHER_BANNER_TEXT to "ASTA ENGINE 0.11 Cloud · Full Release Archive 0.1 – 0.11",
            KEY_FEATURE_HIGHLIGHT_TITLE to "Realistic Human Characters & Project Browser",
        )
    }
}

data class FirebaseUserSummary(
    val uid: String,
    val displayName: String,
    val email: String,
    val isEmailVerified: Boolean,
)

// ==================== CREDENTIAL MANAGER GOOGLE AUTH HELPER ====================

private tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

object FirebaseAuthHelper {

    fun authStateFlow(auth: FirebaseAuth = Firebase.auth): Flow<FirebaseUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser)
        }
        trySend(auth.currentUser)
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    fun currentUserSummary(auth: FirebaseAuth = Firebase.auth): FirebaseUserSummary? {
        val user = auth.currentUser ?: return null
        return FirebaseUserSummary(
            uid = user.uid,
            displayName = user.displayName?.takeIf { it.isNotBlank() }
                ?: user.email?.substringBefore('@')
                ?: "Asta Developer",
            email = user.email.orEmpty(),
            isEmailVerified = user.isEmailVerified,
        )
    }

    fun attemptAutoSignIn(
        context: Context,
        credentialManager: CredentialManager = CredentialManager.create(context),
        onAuthSuccess: (FirebaseUser?) -> Unit,
        onUnauthenticated: () -> Unit,
        scope: CoroutineScope,
    ) {
        if (Firebase.auth.currentUser != null) {
            onAuthSuccess(Firebase.auth.currentUser)
            return
        }
        val activity = context.findActivity() ?: run {
            onUnauthenticated()
            return
        }
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            onUnauthenticated()
            return
        }
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        scope.launch {
            try {
                val cred = credentialManager.getCredential(activity, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    val result = Firebase.auth
                        .signInWithCredential(GoogleAuthProvider.getCredential(token, null))
                        .await()
                    onAuthSuccess(result.user)
                } else {
                    onUnauthenticated()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                onUnauthenticated()
            }
        }
    }

    fun onGoogleSignInClicked(
        context: Context,
        credentialManager: CredentialManager = CredentialManager.create(context),
        onAuthSuccess: (FirebaseUser?) -> Unit,
        onAuthError: (String) -> Unit,
        scope: CoroutineScope,
        onAuthCancelled: () -> Unit = {},
    ) {
        val activity = context.findActivity() ?: run {
            onAuthError("Unable to launch Google Sign-In without an Activity context")
            return
        }
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
            return
        }
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        scope.launch {
            try {
                val cred = credentialManager.getCredential(activity, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    val result = Firebase.auth
                        .signInWithCredential(GoogleAuthProvider.getCredential(token, null))
                        .await()
                    onAuthSuccess(result.user)
                } else {
                    onAuthError("Unexpected Google credential type")
                }
            } catch (e: GetCredentialCancellationException) {
                Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
                onAuthCancelled()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("Auth", "Google Sign-In failed", e)
                onAuthError(e.localizedMessage ?: "Google Sign-In failed")
            }
        }
    }

    fun signOut(
        context: Context,
        credentialManager: CredentialManager = CredentialManager.create(context),
        scope: CoroutineScope,
        onSignOutComplete: () -> Unit = {},
    ) {
        scope.launch {
            withContext(NonCancellable) {
                try {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w("Auth", "Failed to clear credential state: ${e.message}")
                } finally {
                    runCatching { Firebase.auth.signOut() }
                    onSignOutComplete()
                }
            }
        }
    }
}

// ==================== ORGANIZED FIREBASE REPOSITORY ====================

class FirebaseRepository(
    context: Context,
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        context.applicationContext.getString(R.string.firestore_database_id)
    ),
    private val auth: FirebaseAuth = Firebase.auth,
    private val storage: FirebaseStorage = Firebase.storage,
    private val remoteConfig: FirebaseRemoteConfig = Firebase.remoteConfig,
    private val filesDir: File = context.applicationContext.filesDir,
) {
    private val appContext = context.applicationContext
    private val remoteConfigCacheFile: File get() = File(filesDir, "asta_remote_config_cache.json")
    private val releasesCacheFile: File get() = File(filesDir, "asta_releases_cache.json")
    private val resolvedUrlCache = mutableMapOf<String, String>()

    init {
        // Configure Firestore persistent disk cache cleanly when instance allows pre-use settings
        runCatching {
            val settings = firestoreSettings {
                setLocalCacheSettings(
                    PersistentCacheSettings.newBuilder()
                        .setSizeBytes(40L * 1024L * 1024L)
                        .build()
                )
            }
            db.firestoreSettings = settings
        }
        // Configure Remote Config defaults & fetch interval
        runCatching {
            remoteConfig.setConfigSettingsAsync(
                remoteConfigSettings {
                    minimumFetchIntervalInSeconds = 3600L
                }
            )
            remoteConfig.setDefaultsAsync(CloudRemoteConfigState.defaultsMap())
        }
    }

    val currentUser: FirebaseUser? get() = auth.currentUser
    val isSignedIn: Boolean get() = auth.currentUser != null

    fun observeAuthState(): Flow<FirebaseUser?> = FirebaseAuthHelper.authStateFlow(auth)

    fun getCurrentUserSummary(): FirebaseUserSummary? = FirebaseAuthHelper.currentUserSummary(auth)

    fun isNetworkAvailable(): Boolean {
        return runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return@runCatching false
            val network = cm.activeNetwork ?: return@runCatching false
            val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(false)
    }

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    // ==================== USER PROFILE SYNC ====================

    suspend fun syncUserProfile(
        preferredChannel: String = "Production",
        engineVersion: String = "0.11",
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: return@withContext Result.failure(IllegalStateException("Google Sign-In required"))
        val docPath = "users/$uid"
        val user = auth.currentUser
        val safeChannel = if (preferredChannel in setOf("Production", "Beta", "Legacy", "Dev", "Preview")) {
            preferredChannel
        } else "Production"
        val safeName = (user?.displayName?.takeIf { it.isNotBlank() } ?: "Asta Developer").take(80)
        val safeEmail = user?.email?.take(160)
        val safeVer = engineVersion.ifBlank { "0.11" }.take(24)

        try {
            val docRef = db.collection("users").document(uid)
            val existingSnap = runCatching { docRef.get(Source.DEFAULT).await() }.getOrNull()
            if (existingSnap != null && existingSnap.exists()) {
                val updateMap = mutableMapOf<String, Any?>(
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "preferredChannel" to safeChannel,
                    "lastEngineVersion" to safeVer,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                docRef.update(updateMap).await()
            } else {
                val createMap = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "preferredChannel" to safeChannel,
                    "lastEngineVersion" to safeVer,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                docRef.set(createMap, SetOptions.merge()).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    // ==================== REMOTE CONFIG (ONLINE + LOCAL CACHE) ====================

    fun loadCachedRemoteConfig(): CloudRemoteConfigState {
        return RemoteConfigCacheCodec.read(remoteConfigCacheFile)
    }

    suspend fun fetchAndCacheRemoteConfig(): Result<CloudRemoteConfigState> = withContext(Dispatchers.IO) {
        val cached = loadCachedRemoteConfig()
        if (!isNetworkAvailable()) {
            return@withContext Result.success(cached.copy(fromCache = true))
        }
        try {
            remoteConfig.fetchAndActivate().await()
            val latestVer = remoteConfig.getString(CloudRemoteConfigState.KEY_LATEST_VERSION)
                .ifBlank { cached.latestEngineVersion }
            val minVer = remoteConfig.getString(CloudRemoteConfigState.KEY_MIN_SUPPORTED_VERSION)
                .ifBlank { cached.minSupportedVersion }
            val channel = remoteConfig.getString(CloudRemoteConfigState.KEY_RELEASE_CHANNEL)
                .ifBlank { cached.releaseChannel }
            val newsSync = remoteConfig.getBoolean(CloudRemoteConfigState.KEY_NEWS_SYNC_ENABLED)
            val banner = remoteConfig.getString(CloudRemoteConfigState.KEY_LAUNCHER_BANNER_TEXT)
                .ifBlank { cached.launcherBannerText }
            val highlight = remoteConfig.getString(CloudRemoteConfigState.KEY_FEATURE_HIGHLIGHT_TITLE)
                .ifBlank { cached.featureHighlightTitle }

            val fresh = CloudRemoteConfigState(
                latestEngineVersion = latestVer,
                minSupportedVersion = minVer,
                releaseChannel = channel,
                newsSyncEnabled = newsSync,
                launcherBannerText = banner,
                featureHighlightTitle = highlight,
                fetchedAtMillis = System.currentTimeMillis(),
                fromCache = false,
            )
            RemoteConfigCacheCodec.write(remoteConfigCacheFile, fresh)
            Result.success(fresh)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("RemoteConfig", "Remote Config fetch failed, using offline cache: ${e.message}")
            Result.success(cached.copy(fromCache = true))
        }
    }

    // ==================== FIRESTORE NEWS QUERIES & OBSERVATION ====================

    fun observePersonalCloudNews(): Flow<List<NewsItemUi>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/news"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("news")
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        doc.toObject(
                            CloudNewsDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        )?.toNewsItemUi()
                    }.sortedByDescending { it.publishedAtMillis }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun fetchPublishedNews(): Result<List<NewsItemUi>> = withContext(Dispatchers.IO) {
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: return@withContext Result.failure(IllegalStateException("Google Sign-In required to sync cloud news"))
        val sharedPath = "asta_engine_news"
        val userPath = "users/$uid/news"
        val source = if (isNetworkAvailable()) Source.DEFAULT else Source.CACHE

        try {
            // Query aligned strictly with firestore.rules: published == true
            val sharedSnap = db.collection(sharedPath)
                .whereEqualTo("published", true)
                .get(source)
                .await()

            val sharedItems = sharedSnap.documents.mapNotNull { doc ->
                doc.toObject(
                    CloudNewsDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )?.toNewsItemUi()?.let { resolveImagesForUi(it) }
            }

            // Personal user cloud news under /users/{uid}/news
            val personalSnap = runCatching {
                db.collection("users")
                    .document(uid)
                    .collection("news")
                    .get(source)
                    .await()
            }.onFailure { err ->
                if (err is CancellationException) throw err
                handleFirestoreError(err, OperationType.LIST, userPath)
            }.getOrNull()

            val personalItems = personalSnap?.documents?.mapNotNull { doc ->
                doc.toObject(
                    CloudNewsDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )?.toNewsItemUi()?.let { resolveImagesForUi(it) }
            }.orEmpty()

            val merged = (sharedItems + personalItems)
                .distinctBy { it.id }
                .sortedByDescending { it.publishedAtMillis }
            Result.success(merged)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, sharedPath)
            Result.failure(e)
        }
    }

    suspend fun saveCloudNews(item: NewsItemUi): Result<NewsItemUi> = withContext(Dispatchers.IO) {
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: return@withContext Result.failure(IllegalStateException("Google Sign-In required to publish cloud news"))

        val safeDocId = sanitizeDocId(item.remoteDocumentId ?: item.id)
        val path = "asta_engine_news/$safeDocId"
        val personalPath = "users/$uid/news/$safeDocId"

        try {
            var resolvedImageSource = item.imageSource.ifBlank { NewsImagePreset.RENDERING.imageUriKey }
            var storagePath = item.storagePath

            // Upload local device image to Firebase Storage when online
            if (isNetworkAvailable() && (resolvedImageSource.startsWith("file:") || resolvedImageSource.startsWith("content://"))) {
                val uploaded = uploadNewsImageToStorage(uid, safeDocId, resolvedImageSource)
                if (uploaded != null) {
                    resolvedImageSource = uploaded.first
                    storagePath = uploaded.second
                }
            }

            val cleanTitle = item.title.trim().take(160).ifEmpty { "ASTA ENGINE News" }
            val cleanDesc = item.description.trim().take(400).ifEmpty { cleanTitle }
            val cleanBody = item.fullContent.trim().take(8000).ifEmpty { cleanDesc }
            val cleanAuthor = item.author.trim().take(80).ifEmpty {
                auth.currentUser?.displayName ?: "ASTA Engine Team"
            }
            val safePublishedMs = if (item.publishedAtMillis > 0L) item.publishedAtMillis else System.currentTimeMillis()
            val safeImageSource = resolvedImageSource.take(1000)
            val safeStoragePath = storagePath?.take(300)
            val safeEngineVersion = item.engineVersion?.take(24)

            // Save to personal cloud collection (/users/{uid}/news/{docId})
            val personalRef = db.collection("users").document(uid).collection("news").document(safeDocId)
            val existingPersonal = runCatching { personalRef.get(Source.DEFAULT).await() }.getOrNull()
            if (existingPersonal != null && existingPersonal.exists()) {
                val updatePersonal = mutableMapOf<String, Any?>(
                    "title" to cleanTitle,
                    "description" to cleanDesc,
                    "fullContent" to cleanBody,
                    "category" to item.category.name,
                    "publishedAtMillis" to safePublishedMs,
                    "imageSource" to safeImageSource,
                    "storagePath" to safeStoragePath,
                    "author" to cleanAuthor,
                    "sample" to item.isSample,
                    "published" to true,
                    "engineVersion" to safeEngineVersion,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                personalRef.update(updatePersonal).await()
            } else {
                val createPersonal = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "title" to cleanTitle,
                    "description" to cleanDesc,
                    "fullContent" to cleanBody,
                    "category" to item.category.name,
                    "publishedAtMillis" to safePublishedMs,
                    "imageSource" to safeImageSource,
                    "storagePath" to safeStoragePath,
                    "author" to cleanAuthor,
                    "sample" to item.isSample,
                    "published" to true,
                    "engineVersion" to safeEngineVersion,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                personalRef.set(createPersonal).await()
            }

            // Save to shared feed (/asta_engine_news/{docId}) with official=false for user posts
            val sharedRef = db.collection("asta_engine_news").document(safeDocId)
            val existingShared = runCatching { sharedRef.get(Source.DEFAULT).await() }.getOrNull()
            if (existingShared != null && existingShared.exists()) {
                val updateShared = mutableMapOf<String, Any?>(
                    "title" to cleanTitle,
                    "description" to cleanDesc,
                    "fullContent" to cleanBody,
                    "category" to item.category.name,
                    "publishedAtMillis" to safePublishedMs,
                    "imageSource" to safeImageSource,
                    "storagePath" to safeStoragePath,
                    "author" to cleanAuthor,
                    "sample" to item.isSample,
                    "published" to true,
                    "engineVersion" to safeEngineVersion,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                sharedRef.update(updateShared).await()
            } else {
                val createShared = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "title" to cleanTitle,
                    "description" to cleanDesc,
                    "fullContent" to cleanBody,
                    "category" to item.category.name,
                    "publishedAtMillis" to safePublishedMs,
                    "imageSource" to safeImageSource,
                    "storagePath" to safeStoragePath,
                    "author" to cleanAuthor,
                    "sample" to item.isSample,
                    "published" to true,
                    "official" to false,
                    "engineVersion" to safeEngineVersion,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                sharedRef.set(createShared).await()
            }

            Result.success(
                item.copy(
                    id = safeDocId,
                    imageSource = safeImageSource,
                    storagePath = safeStoragePath,
                    sourceType = NewsSourceType.FIREBASE,
                    remoteDocumentId = safeDocId,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val targetPath = if (e.message?.contains(personalPath) == true) personalPath else path
            handleFirestoreError(e, OperationType.WRITE, targetPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCloudNews(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: return@withContext Result.failure(IllegalStateException("Google Sign-In required"))
        val safeDocId = sanitizeDocId(id)
        val personalPath = "users/$uid/news/$safeDocId"
        val sharedPath = "asta_engine_news/$safeDocId"
        try {
            runCatching {
                db.collection("users").document(uid).collection("news").document(safeDocId).delete().await()
            }.onFailure { err ->
                if (err is CancellationException) throw err
                handleFirestoreError(err, OperationType.DELETE, personalPath)
            }
            val sharedDoc = db.collection("asta_engine_news").document(safeDocId)
            val snap = runCatching { sharedDoc.get(Source.DEFAULT).await() }.getOrNull()
            if (snap != null && snap.exists() && snap.getString("userId") == uid) {
                sharedDoc.delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, sharedPath)
            Result.failure(e)
        }
    }

    // ==================== FIREBASE STORAGE IMAGE PIPELINE ====================

    private suspend fun uploadNewsImageToStorage(
        uid: String,
        docId: String,
        localImageSource: String,
    ): Pair<String, String>? {
        return runCatching {
            val fileName = "cover_${docId}_${UUID.randomUUID().toString().take(8)}.jpg"
            val storagePath = "users/$uid/news_images/$fileName"
            val ref = storage.reference.child(storagePath)
            val metadata = storageMetadata { contentType = "image/jpeg" }

            when {
                localImageSource.startsWith("file:") -> {
                    val file = File(localImageSource.removePrefix("file:"))
                    if (!file.exists() || file.length() == 0L) return null
                    if (file.length() >= 5L * 1024L * 1024L) return null
                    ref.putBytes(file.readBytes(), metadata).await()
                }
                localImageSource.startsWith("content://") -> {
                    val uri = Uri.parse(localImageSource)
                    val bytes = appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: return null
                    if (bytes.isEmpty() || bytes.size >= 5 * 1024 * 1024) return null
                    ref.putBytes(bytes, metadata).await()
                }
                else -> return null
            }

            val downloadUrl = ref.downloadUrl.await().toString()
            resolvedUrlCache[storagePath] = downloadUrl
            downloadUrl to storagePath
        }.onFailure { err ->
            if (err is CancellationException) throw err
            Log.w("FirebaseStorage", "Image upload skipped/failed: ${err.message}")
        }.getOrNull()
    }

    suspend fun resolveStorageImageUrl(imageSource: String): String = withContext(Dispatchers.IO) {
        if (!imageSource.startsWith("gs://") && !imageSource.startsWith("storage:")) {
            return@withContext imageSource
        }
        val key = imageSource.removePrefix("storage:").trimStart('/')
        resolvedUrlCache[key]?.let { return@withContext it }
        if (!isNetworkAvailable()) return@withContext imageSource

        runCatching {
            val ref = if (imageSource.startsWith("gs://")) {
                storage.getReferenceFromUrl(imageSource)
            } else {
                storage.reference.child(key)
            }
            val url = ref.downloadUrl.await().toString()
            resolvedUrlCache[key] = url
            url
        }.getOrDefault(imageSource)
    }

    private suspend fun resolveImagesForUi(item: NewsItemUi): NewsItemUi {
        val resolved = resolveStorageImageUrl(item.imageSource)
        return if (resolved != item.imageSource) item.copy(imageSource = resolved) else item
    }

    // ==================== ENGINE RELEASES 0.1 - 0.11 (FIRESTORE + CACHE) ====================

    fun loadCachedOrDefaultReleases(): List<EngineReleaseNoteUi> {
        val cached = ReleasesCacheCodec.read(releasesCacheFile)
        val base = defaultReleaseCatalog01To011()
        return if (cached.isNotEmpty()) {
            mergeReleasesNewestFirst(cached, base)
        } else {
            base
        }
    }

    suspend fun fetchEngineReleases(): Result<List<EngineReleaseNoteUi>> = withContext(Dispatchers.IO) {
        val baseline = loadCachedOrDefaultReleases()
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() }
        if (uid == null || !isNetworkAvailable()) {
            return@withContext Result.success(baseline)
        }

        val path = "engine_releases"
        try {
            // Query aligned strictly with firestore.rules: published == true
            val snap = db.collection(path)
                .whereEqualTo("published", true)
                .get(Source.DEFAULT)
                .await()

            val remote = snap.documents.mapNotNull { doc ->
                doc.toObject(
                    EngineReleaseDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )?.toReleaseNoteUi()?.let { rel ->
                    val resolvedImg = resolveStorageImageUrl(rel.imageSource)
                    if (resolvedImg != rel.imageSource) rel.copy(imageSource = resolvedImg) else rel
                }
            }
            val merged = mergeReleasesNewestFirst(remote, baseline)
            ReleasesCacheCodec.write(releasesCacheFile, merged)
            Result.success(merged)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.success(baseline)
        }
    }

    companion object {
        internal fun sanitizeDocId(raw: String): String {
            val cleaned = raw.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(100)
            return cleaned.ifBlank { "news_${UUID.randomUUID().toString().replace('-', '_').take(16)}" }
        }

        fun mergeReleasesNewestFirst(
            primary: List<EngineReleaseNoteUi>,
            fallback: List<EngineReleaseNoteUi>,
        ): List<EngineReleaseNoteUi> {
            val byVersion = LinkedHashMap<String, EngineReleaseNoteUi>()
            (fallback + primary).forEach { entry ->
                byVersion[entry.version] = entry
            }
            return byVersion.values.sortedByDescending { it.versionCode }
        }

        /**
         * Complete built-in ASTA ENGINE changelog history from 0.1 up through 0.11
         * used for offline caching and merged with Firestore /engine_releases documents.
         */
        fun defaultReleaseCatalog01To011(): List<EngineReleaseNoteUi> = listOf(
            EngineReleaseNoteUi(
                id = "asta_0_11",
                version = "0.11",
                versionCode = 110,
                title = "ASTA ENGINE 0.11 — Project Browser, Realistic Characters & Cloud",
                summary = "UE5-inspired Project Browser, realistic humanoid skeletal characters, modular vehicle editor, and full Firebase Cloud integration.",
                highlights = listOf(
                    "Firebase Auth (Google Sign-In via Credential Manager), Firestore, Storage & Remote Config",
                    "Offline caching for News feed, Remote Config, and 0.1–0.11 Release Catalog",
                    "Realistic humanoid GLB/GLTF character rig & modular vehicle editor",
                    "Professional Unreal-style Project Browser with verified templates",
                ),
                releaseDate = "2026-12-31",
                imageSource = NewsImagePreset.ANIMATION.imageUriKey,
                downloadSizeLabel = "148 MB",
                channel = "Production",
                isLatest = true,
                sourceLabel = "Built-in · Cloud Ready",
            ),
            EngineReleaseNoteUi(
                id = "asta_0_10",
                version = "0.10",
                versionCode = 100,
                title = "ASTA ENGINE 0.10 — Open World, Landscape & Water Systems",
                summary = "Terrain sculpting, foliage instancing, physical water plane shaders, sky atmosphere, and AudioEngine integration.",
                highlights = listOf(
                    "Terrain sculpt & paint brush modes with heightmap tools",
                    "Foliage scattering, stylized water waves & volumetric cloud presets",
                    "Real-time Blueprint compiler validation & APK build report pipeline",
                ),
                releaseDate = "2026-11-18",
                imageSource = NewsImagePreset.RENDERING.imageUriKey,
                downloadSizeLabel = "134 MB",
                channel = "Production",
                isLatest = false,
                sourceLabel = "Built-in Archive",
            ),
            EngineReleaseNoteUi(
                id = "asta_0_9",
                version = "0.9",
                versionCode = 90,
                title = "ASTA ENGINE 0.9 — Skeletal Animation & Character Studio",
                summary = "Humanoid 12-bone skeleton assets, animation state machines, blend trees, and bone transform overrides.",
                highlights = listOf(
                    "Skeleton hierarchy inspector & joint transform overrides",
                    "Animation Blueprint state machine with Idle/Walk/Run/Jump transitions",
                    "Skeleton retargeting validation suite",
                ),
                releaseDate = "2026-10-04",
                imageSource = NewsImagePreset.ANIMATION.imageUriKey,
                downloadSizeLabel = "118 MB",
                channel = "Production",
                isLatest = false,
                sourceLabel = "Built-in Archive",
            ),
            EngineReleaseNoteUi(
                id = "asta_0_8",
                version = "0.8",
                versionCode = 80,
                title = "ASTA ENGINE 0.8 — Content Browser & Asset Registry",
                summary = "Structured Content folder navigation, SAF GLTF/texture importer, and persistent asset metadata registry.",
                highlights = listOf(
                    "Zero-permission SAF asset import for .glb, .obj, and textures",
                    "Searchable Content Browser with Back/Forward folder stack",
                    "Drag-and-drop scene entity asset assignment",
                ),
                releaseDate = "2026-08-22",
                imageSource = NewsImagePreset.EDITOR.imageUriKey,
                downloadSizeLabel = "102 MB",
                channel = "Production",
                isLatest = false,
                sourceLabel = "Built-in Archive",
            ),
            EngineReleaseNoteUi(
                id = "asta_0_7",
                version = "0.7",
                versionCode = 70,
                title = "ASTA ENGINE 0.7 — Blueprint Visual Scripting",
                summary = "Node graph editor with Event BeginPlay, Tick, Delay, Branch, PrintString, and Transform manipulation nodes.",
                highlights = listOf(
                    "Visual node canvas with wire routing and variable pins",
                    "Runtime blueprint interpreter integrated into PIE Play mode",
                    "Multi-window docking & undo/redo command stack",
                ),
                releaseDate = "2026-07-09",
                imageSource = NewsImagePreset.EDITOR.imageUriKey,
                downloadSizeLabel = "94 MB",
                channel = "Production",
                isLatest = false,
                sourceLabel = "Built-in Archive",
            ),
            EngineReleaseNoteUi(
                id = "asta_0_6",
                version = "0.6",
                versionCode = 60,
                title = "ASTA ENGINE 0.6 — Launcher Hub, News & Samples Downloader",
                summary = "Introduced ASTA Launcher workspace, News & Updates Center, SHA-256 HTTPS sample packages, and full Settings persistence.",
                highlights = listOf(
                    "Resumable HTTP Range downloader for 3D Khronos sample scenes",
                    "Persistent JSON Settings & Android status-bar notifications",
                    "News Center with local photo picker cover art & Firebase hooks",
                ),
                releaseDate = "2026-05-28",
                imageSource = NewsImagePreset.PERFORMANCE.imageUriKey,
                downloadSizeLabel = "86 MB",
                channel = "Production",
                isLatest = false,
                sourceLabel = "Built-in Archive",
            ),
            EngineReleaseNoteUi(
                id = "asta_0_5",
                version = "0.5",
                versionCode = 50,
                title = "ASTA ENGINE 0.5 — Vehicle Physics & Driving Track",
                summary = "Real-time suspension physics, gear transmission simulation, steering angles, and chase/hood camera profiles.",
                highlights = listOf(
                    "4-wheel suspension & torque curve calculation in C++",
                    "Keyboard and on-screen mobile driving HUD controls",
                    "Chase, Orbit, and Bumper vehicle camera modes",
                ),
                releaseDate = "2026-04-12",
                imageSource = NewsImagePreset.PHYSICS.imageUriKey,
                downloadSizeLabel = "72 MB",
                channel = "Production",
                isLatest = false,
                sourceLabel = "Built-in Archive",
            ),
            EngineReleaseNoteUi(
                id = "asta_0_4",
                version = "0.4",
                versionCode = 40,
                title = "ASTA ENGINE 0.4 — Physics World & Collision Detection",
                summary = "Introduced C++ PhysicsWorld with gravity simulation, AABB collision resolution, and impulse triggers.",
                highlights = listOf(
                    "Fixed-timestep C++ physics accumulator loop",
                    "Raycast viewport entity picking & snap grid alignment",
                    "Static vs Dynamic actor mobility toggles",
                ),
                releaseDate = "2026-03-01",
                imageSource = NewsImagePreset.PHYSICS.imageUriKey,
                downloadSizeLabel = "64 MB",
                channel = "Production",
                isLatest = false,
                sourceLabel = "Built-in Archive",
            ),
            EngineReleaseNoteUi(
                id = "asta_0_3",
                version = "0.3",
                versionCode = 30,
                title = "ASTA ENGINE 0.3 — PBR Rendering & Shadow Mapping",
                summary = "Added physically based metallic/roughness shading, directional/point/spot lights, and real-time shadow maps.",
                highlights = listOf(
                    "Configurable 512–2048 directional shadow cascades",
                    "PBR albedo, normal, metallic, roughness, and emissive slots",
                    "Frustum culling and GPU memory profiler overlay",
                ),
                releaseDate = "2026-01-20",
                imageSource = NewsImagePreset.RENDERING.imageUriKey,
                downloadSizeLabel = "58 MB",
                channel = "Production",
                isLatest = false,
                sourceLabel = "Built-in Archive",
            ),
            EngineReleaseNoteUi(
                id = "asta_0_2",
                version = "0.2",
                versionCode = 20,
                title = "ASTA ENGINE 0.2 — Scene Outliner & Transform Gizmos",
                summary = "Added interactive Scene Outliner, Details Inspector, and Move/Rotate/Scale transform gizmo axis locks.",
                highlights = listOf(
                    "Multi-entity selection & scene serialization (.asta)",
                    "Orbit, Top, Front, and Right camera presets",
                    "Solid, Wireframe, and Shaded+Wireframe debug modes",
                ),
                releaseDate = "2025-12-10",
                imageSource = NewsImagePreset.PERFORMANCE.imageUriKey,
                downloadSizeLabel = "44 MB",
                channel = "Production",
                isLatest = false,
                sourceLabel = "Built-in Archive",
            ),
            EngineReleaseNoteUi(
                id = "asta_0_1",
                version = "0.1",
                versionCode = 10,
                title = "ASTA ENGINE 0.1 — Foundation Release",
                summary = "Initial C++17 native runtime, OpenGL ES 3.0 viewport surface, JNI bridge, and Jetpack Compose editor shell.",
                highlights = listOf(
                    "Native C++17 engine loop running over EGL / OpenGL ES 3.0",
                    "Core math library (Vec3, Mat4, Frustum) & GPU timer telemetry",
                    "Android TextureView viewport embedded in Material 3 Compose UI",
                ),
                releaseDate = "2025-11-01",
                imageSource = NewsImagePreset.RENDERING.imageUriKey,
                downloadSizeLabel = "32 MB",
                channel = "Legacy",
                isLatest = false,
                sourceLabel = "Built-in Archive",
            ),
        )
    }
}

// ==================== PURE-JVM CACHE CODECS (TESTABLE IN ROBOLECTRIC) ====================

internal object RemoteConfigCacheCodec {
    fun read(file: File): CloudRemoteConfigState {
        if (!file.exists()) return CloudRemoteConfigState()
        return runCatching {
            val obj = JSONObject(file.readText(Charsets.UTF_8))
            CloudRemoteConfigState(
                latestEngineVersion = obj.optString("latestEngineVersion", "0.11"),
                minSupportedVersion = obj.optString("minSupportedVersion", "0.1"),
                releaseChannel = obj.optString("releaseChannel", "Production"),
                newsSyncEnabled = obj.optBoolean("newsSyncEnabled", true),
                launcherBannerText = obj.optString(
                    "launcherBannerText",
                    "ASTA ENGINE 0.11 Cloud · Full Release Archive 0.1 – 0.11",
                ),
                featureHighlightTitle = obj.optString(
                    "featureHighlightTitle",
                    "Realistic Human Characters & Project Browser",
                ),
                fetchedAtMillis = obj.optLong("fetchedAtMillis", 0L),
                fromCache = true,
            )
        }.getOrDefault(CloudRemoteConfigState())
    }

    fun write(file: File, config: CloudRemoteConfigState) {
        runCatching {
            file.parentFile?.mkdirs()
            val json = JSONObject().apply {
                put("latestEngineVersion", config.latestEngineVersion)
                put("minSupportedVersion", config.minSupportedVersion)
                put("releaseChannel", config.releaseChannel)
                put("newsSyncEnabled", config.newsSyncEnabled)
                put("launcherBannerText", config.launcherBannerText)
                put("featureHighlightTitle", config.featureHighlightTitle)
                put("fetchedAtMillis", config.fetchedAtMillis)
            }
            file.writeText(json.toString(2), Charsets.UTF_8)
        }
    }
}

internal object ReleasesCacheCodec {
    fun read(file: File): List<EngineReleaseNoteUi> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText(Charsets.UTF_8))
            List(arr.length()) { idx ->
                val obj = arr.getJSONObject(idx)
                val hlArr = obj.optJSONArray("highlights")
                val highlights = if (hlArr != null) {
                    List(hlArr.length()) { j -> hlArr.optString(j) }.filter { it.isNotBlank() }
                } else emptyList()
                EngineReleaseNoteUi(
                    id = obj.optString("id", "rel_$idx"),
                    version = obj.optString("version", "0.11"),
                    versionCode = obj.optInt("versionCode", 110),
                    title = obj.optString("title", "ASTA ENGINE Release"),
                    summary = obj.optString("summary", ""),
                    highlights = highlights,
                    releaseDate = obj.optString("releaseDate", ""),
                    imageSource = obj.optString("imageSource", NewsImagePreset.RENDERING.imageUriKey),
                    downloadSizeLabel = obj.optString("downloadSizeLabel", ""),
                    channel = obj.optString("channel", "Production"),
                    isLatest = obj.optBoolean("isLatest", false),
                    sourceLabel = obj.optString("sourceLabel", "Offline Cache"),
                )
            }.sortedByDescending { it.versionCode }
        }.getOrDefault(emptyList())
    }

    fun write(file: File, releases: List<EngineReleaseNoteUi>) {
        runCatching {
            file.parentFile?.mkdirs()
            val arr = JSONArray()
            releases.forEach { rel ->
                arr.put(
                    JSONObject().apply {
                        put("id", rel.id)
                        put("version", rel.version)
                        put("versionCode", rel.versionCode)
                        put("title", rel.title)
                        put("summary", rel.summary)
                        put("highlights", JSONArray(rel.highlights))
                        put("releaseDate", rel.releaseDate)
                        put("imageSource", rel.imageSource)
                        put("downloadSizeLabel", rel.downloadSizeLabel)
                        put("channel", rel.channel)
                        put("isLatest", rel.isLatest)
                        put("sourceLabel", rel.sourceLabel)
                    }
                )
            }
            file.writeText(arr.toString(2), Charsets.UTF_8)
        }
    }
}
