package com.example

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.engine.AstaGLTextureView
import com.example.engine.AstaNativeBridge
import com.example.engine.AstaNotificationManager
import com.example.engine.ContentBrowserRepository
import com.example.engine.FirebaseNewsDataSource
import com.example.engine.FirebaseRepository
import com.example.engine.LocalNewsDataSource
import com.example.engine.NewsRepository
import com.example.engine.SamplesRepository
import com.example.engine.SettingsRepository
import com.example.ui.EditorViewModel
import com.example.ui.editor.AstaEditorScreen
import com.example.ui.launcher.AstaLauncherScreen
import androidx.activity.compose.BackHandler
import com.example.ui.theme.AstaEngineTheme
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private val viewModel: EditorViewModel by viewModels()
    private var glViewportView: AstaGLTextureView? = null
    private lateinit var contentRepo: ContentBrowserRepository
    private lateinit var notificationManager: AstaNotificationManager
    private lateinit var firebaseRepo: FirebaseRepository
    private var supportsGles3: Boolean = false
    private val heldDrivingKeys = mutableSetOf<Int>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }

        contentRepo = ContentBrowserRepository(applicationContext)
        notificationManager = AstaNotificationManager(applicationContext)
        notificationManager.ensureChannels()
        viewModel.attachSystemNotificationDispatcher { notif ->
            notificationManager.showNotification(notif)
        }
        supportsGles3 = detectOpenGlEs3Support()
        viewModel.setGles3Supported(supportsGles3)

        if (supportsGles3) {
            glViewportView = AstaGLTextureView(this)
        }
        viewModel.attachEnvironment(contentRepo, glViewportView)
        firebaseRepo = FirebaseRepository(applicationContext)
        viewModel.attachNewsRepository(
            NewsRepository(
                localSource = LocalNewsDataSource(
                    filesDir = applicationContext.filesDir,
                    context = applicationContext,
                ),
                remoteSource = FirebaseNewsDataSource(firebaseRepository = firebaseRepo),
            )
        )
        viewModel.attachFirebaseRepository(firebaseRepo)
        viewModel.trySilentCloudSignIn(this)
        viewModel.attachSamplesRepository(SamplesRepository(filesDir = applicationContext.filesDir))
        viewModel.attachSettingsRepository(
            SettingsRepository(
                filesDir = applicationContext.filesDir,
                cacheDir = applicationContext.cacheDir,
            )
        )
        viewModel.attachProjectsRoot(applicationContext.filesDir)

        setContent {
            AstaEngineTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(uiState.stressState.isRunning) {
                    if (uiState.stressState.isRunning) {
                        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }

                // Zero-permission SAF document importer for PNG/JPG textures, OBJ models, audio, and scenes
                val fileImporter = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri: Uri? ->
                    if (uri != null) {
                        val displayName = resolveDisplayName(uri)
                        viewModel.importExternalFile(uri, displayName)
                    }
                }

                // Zero-permission SAF importer specifically for ASTA projects (.astaproj / .asta)
                val projectImporter = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri: Uri? ->
                    if (uri != null) {
                        val displayName = resolveDisplayName(uri)
                        viewModel.importProjectFromContentUri(applicationContext, uri, displayName)
                    }
                }

                // Runtime POST_NOTIFICATIONS request on Android 13+ (API 33+)
                val notificationPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { granted ->
                    if (granted) {
                        notificationManager.ensureChannels()
                    }
                }
                LaunchedEffect(Unit) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        !notificationManager.hasNotificationPermission() &&
                        uiState.launcherSettings.enableNotifications
                    ) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }

                // Poll native C++ telemetry cleanly while STARTED
                LaunchedEffect(supportsGles3) {
                    if (!supportsGles3) return@LaunchedEffect
                    lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                        delay(500L)
                        while (true) {
                            if (AstaNativeBridge.isLoaded()) {
                                viewModel.refreshTelemetry()
                            }
                            delay(200L)
                        }
                    }
                }

                // Periodic editor auto-save (every 60s when editing & autoSaveEnabled)
                LaunchedEffect(uiState.isInLauncher, uiState.autoSaveEnabled) {
                    if (uiState.isInLauncher || !uiState.autoSaveEnabled) return@LaunchedEffect
                    lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                        while (true) {
                            delay(60_000L)
                            viewModel.triggerAutoSaveIfDirty()
                        }
                    }
                }

                if (uiState.isInLauncher) {
                    BackHandler {
                        if (uiState.showProjectBrowser) {
                            viewModel.navigateProjectBrowserBack()
                        } else {
                            viewModel.requestExitLauncher { finish() }
                        }
                    }
                    AstaLauncherScreen(
                        uiState = uiState,
                        viewModel = viewModel,
                        onImportClicked = {
                            fileImporter.launch(arrayOf("*/*"))
                        },
                        onImportProjectClicked = {
                            projectImporter.launch(arrayOf("*/*"))
                        },
                        onConfirmExitApp = {
                            viewModel.dismissExitConfirmation()
                            finish()
                        },
                    )
                } else {
                    BackHandler {
                        viewModel.returnToLauncher()
                    }
                    AstaEditorScreen(
                        uiState = uiState,
                        viewModel = viewModel,
                        glViewportView = glViewportView,
                        onImportFile = {
                            fileImporter.launch(arrayOf("*/*"))
                        },
                    )
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        heldDrivingKeys.clear()
        viewModel.setVehicleKeyboardInput(false, false, false, false, false)
        viewModel.triggerAutoSaveIfDirty()
        glViewportView?.onPause()
    }

    override fun onResume() {
        super.onResume()
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        glViewportView?.onResume()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val state = viewModel.uiState.value
        if (state.isPlaying && isDrivingKey(keyCode)) {
            if (event?.repeatCount == 0) {
                if (keyCode == KeyEvent.KEYCODE_R) {
                    viewModel.resetActiveVehicle()
                    return true
                }
                if (keyCode == KeyEvent.KEYCODE_C) {
                    val hasVehicle = state.entities.any { it.vehicleEnabled }
                    if (hasVehicle) {
                        viewModel.cycleVehicleCameraMode()
                    } else {
                        viewModel.cycleCharacterCameraMode()
                    }
                    return true
                }
            }
            if (heldDrivingKeys.add(keyCode)) {
                dispatchDrivingKeys()
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (isDrivingKey(keyCode)) {
            if (heldDrivingKeys.remove(keyCode)) {
                dispatchDrivingKeys()
            }
            if (viewModel.uiState.value.isPlaying) return true
        }
        return super.onKeyUp(keyCode, event)
    }

    private fun isDrivingKey(keyCode: Int): Boolean {
        return when (keyCode) {
            KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_R, KeyEvent.KEYCODE_C,
            KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT,
            KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_CTRL_RIGHT -> true
            else -> false
        }
    }

    private fun dispatchDrivingKeys() {
        val fwd = KeyEvent.KEYCODE_W in heldDrivingKeys || KeyEvent.KEYCODE_DPAD_UP in heldDrivingKeys
        val back = KeyEvent.KEYCODE_S in heldDrivingKeys || KeyEvent.KEYCODE_DPAD_DOWN in heldDrivingKeys
        val left = KeyEvent.KEYCODE_A in heldDrivingKeys || KeyEvent.KEYCODE_DPAD_LEFT in heldDrivingKeys
        val right = KeyEvent.KEYCODE_D in heldDrivingKeys || KeyEvent.KEYCODE_DPAD_RIGHT in heldDrivingKeys
        val space = KeyEvent.KEYCODE_SPACE in heldDrivingKeys
        val sprint = KeyEvent.KEYCODE_SHIFT_LEFT in heldDrivingKeys || KeyEvent.KEYCODE_SHIFT_RIGHT in heldDrivingKeys
        val crouch = KeyEvent.KEYCODE_CTRL_LEFT in heldDrivingKeys || KeyEvent.KEYCODE_CTRL_RIGHT in heldDrivingKeys
        viewModel.setVehicleKeyboardInput(fwd, back, left, right, space)
        viewModel.setCharacterKeyboardInput(fwd, back, left, right, sprint, space, crouch)
    }

    override fun onDestroy() {
        super.onDestroy()
        glViewportView?.release()
        if (isFinishing && supportsGles3 && AstaNativeBridge.isLoaded()) {
            AstaNativeBridge.clearCachedInfo()
            AstaNativeBridge.nativeOnDestroy()
        }
        glViewportView = null
    }

    private fun resolveDisplayName(uri: Uri): String {
        runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val name = cursor.getString(0)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "imported_file"
    }

    private fun detectOpenGlEs3Support(): Boolean {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
        return am.deviceConfigurationInfo.reqGlEsVersion >= 0x30000
    }
}
