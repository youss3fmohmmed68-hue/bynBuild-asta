package com.example

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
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
import com.example.engine.ContentBrowserRepository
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
        supportsGles3 = detectOpenGlEs3Support()
        viewModel.setGles3Supported(supportsGles3)

        if (supportsGles3) {
            glViewportView = AstaGLTextureView(this)
        }
        viewModel.attachEnvironment(contentRepo, glViewportView)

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

                if (uiState.isInLauncher) {
                    AstaLauncherScreen(
                        uiState = uiState,
                        viewModel = viewModel,
                        onImportClicked = {
                            fileImporter.launch(arrayOf("*/*"))
                        }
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
                    viewModel.cycleVehicleCameraMode()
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
            KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_R, KeyEvent.KEYCODE_C -> true
            else -> false
        }
    }

    private fun dispatchDrivingKeys() {
        val fwd = KeyEvent.KEYCODE_W in heldDrivingKeys || KeyEvent.KEYCODE_DPAD_UP in heldDrivingKeys
        val back = KeyEvent.KEYCODE_S in heldDrivingKeys || KeyEvent.KEYCODE_DPAD_DOWN in heldDrivingKeys
        val left = KeyEvent.KEYCODE_A in heldDrivingKeys || KeyEvent.KEYCODE_DPAD_LEFT in heldDrivingKeys
        val right = KeyEvent.KEYCODE_D in heldDrivingKeys || KeyEvent.KEYCODE_DPAD_RIGHT in heldDrivingKeys
        val hb = KeyEvent.KEYCODE_SPACE in heldDrivingKeys
        viewModel.setVehicleKeyboardInput(fwd, back, left, right, hb)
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
