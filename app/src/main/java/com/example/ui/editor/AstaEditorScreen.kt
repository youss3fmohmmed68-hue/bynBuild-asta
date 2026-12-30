package com.example.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.engine.AstaGLTextureView
import com.example.engine.EditorUiState
import com.example.ui.EditorViewModel
import com.example.ui.theme.BorderStrong
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyanBright
import com.example.ui.theme.EditorBarBg
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StatusPaused
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun AstaEditorScreen(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    glViewportView: AstaGLTextureView?,
    onImportFile: () -> Unit,
) {
    val density = LocalDensity.current
    val menuController = rememberEditorMenuController()

    CompositionLocalProvider(LocalEditorMenuController provides menuController) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBg)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
        // ==================== TOP TOOLBAR ====================
        TopToolbar(
            uiState = uiState,
            viewModel = viewModel,
            onImportFile = onImportFile,
        )
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(BorderSubtle))

        // ==================== MAIN DOCKED WORKSPACE ====================
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            // Left/Center column: 3D Viewport + Resizable Bottom Content Browser
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                // CENTER 3D VIEWPORT
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(ObsidianBg)
                ) {
                    if (uiState.gles3Supported && glViewportView != null) {
                        AndroidView(
                            factory = { glViewportView },
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("asta_gl_viewport"),
                        )
                    } else {
                        Column(
                            modifier = Modifier.align(Alignment.Center).padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Outlined.ViewInAr, null, tint = StatusPaused)
                            Text("OpenGL ES 3.0 is required for ASTA ENGINE.", color = TextPrimary)
                        }
                    }

                    ViewportOverlay(
                        uiState = uiState,
                        viewModel = viewModel,
                    )
                }

                // Bottom Content Browser with Draggable Height Handle
                if (uiState.showBottomPanel && !uiState.isViewportMaximized) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .background(BorderSubtle)
                            .pointerInput(density) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    val deltaDp = with(density) { dragAmount.y.toDp().value }
                                    viewModel.resizeBottomPanel(deltaDp)
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(36.dp)
                                .height(2.dp)
                                .background(BorderStrong)
                        )
                    }

                    ContentBrowserPanel(
                        uiState = uiState,
                        viewModel = viewModel,
                        onImportFile = onImportFile,
                        modifier = Modifier.height(uiState.bottomPanelHeightDp.dp),
                    )
                }
            }

            // Right Panel: World Outliner + Details/Material/Lighting with Draggable Width Handle
            if (uiState.showRightPanel && !uiState.isViewportMaximized) {
                Box(
                    modifier = Modifier
                        .width(6.dp)
                        .fillMaxHeight()
                        .background(BorderSubtle)
                        .pointerInput(density) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                val deltaDp = with(density) { dragAmount.x.toDp().value }
                                viewModel.resizeRightPanel(deltaDp)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .width(2.dp)
                            .height(36.dp)
                            .background(BorderStrong)
                    )
                }

                RightInspectorPanel(
                    uiState = uiState,
                    viewModel = viewModel,
                    onImportTexture = onImportFile,
                    modifier = Modifier.width(uiState.rightPanelWidthDp.dp),
                )
            }
        }

        // ==================== COMPACT STATUS BAR ====================
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(BorderSubtle))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .background(EditorBarBg)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = uiState.statusMessage,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = CyanBright,
                maxLines = 1,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Scene: ${uiState.currentSceneName}",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = TextSecondary,
                )
                Text(
                    text = "Actors: ${uiState.entities.size} · Materials: ${uiState.materials.size}",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = TextMuted,
                )
                Text(
                    text = uiState.telemetry.glVersion,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = TextMuted,
                )
            }
        }
            }

            EditorMenuOverlay(controller = menuController)
        }
    }

    EditorDialogHost(uiState = uiState, viewModel = viewModel)
}
