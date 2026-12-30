package com.example.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import kotlin.math.roundToInt

/**
 * Entries rendered inside an in-window editor dropdown menu.
 * Rendering menus inside the main window hierarchy avoids creating/destroying
 * separate Android Popup windows (eliminating BLASTBufferQueue teardown warnings).
 */
sealed interface InWindowMenuEntry {
    data class Action(
        val text: String,
        val enabled: Boolean = true,
        val onClick: () -> Unit,
    ) : InWindowMenuEntry

    data object Divider : InWindowMenuEntry
}

@Stable
class EditorMenuController {
    var activeKey by mutableStateOf<String?>(null)
        private set
    var anchorRect by mutableStateOf(Rect.Zero)
        private set
    var entries by mutableStateOf<List<InWindowMenuEntry>>(emptyList())
        private set
    var minWidthDp by mutableStateOf(196f)
        private set

    val isOpen: Boolean
        get() = activeKey != null

    fun open(
        key: String,
        anchor: Rect,
        items: List<InWindowMenuEntry>,
        minWidthDp: Float = 196f,
    ) {
        if (activeKey == key) {
            dismiss()
            return
        }
        anchorRect = anchor
        entries = items
        this.minWidthDp = minWidthDp
        activeKey = key
    }

    fun dismiss() {
        activeKey = null
        entries = emptyList()
    }
}

val LocalEditorMenuController = compositionLocalOf<EditorMenuController?> { null }

@Composable
fun rememberEditorMenuController(): EditorMenuController = remember { EditorMenuController() }

@Composable
fun EditorMenuOverlay(
    controller: EditorMenuController,
    modifier: Modifier = Modifier,
) {
    if (!controller.isOpen) return

    BackHandler { controller.dismiss() }

    val density = LocalDensity.current
    val marginPx = with(density) { 8.dp.roundToPx() }
    val gapPx = with(density) { 4.dp.roundToPx() }
    var menuWidthPx by remember { mutableIntStateOf(0) }
    var menuHeightPx by remember { mutableIntStateOf(0) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val containerWidthPx = with(density) { maxWidth.roundToPx() }
        val containerHeightPx = with(density) { maxHeight.roundToPx() }
        val maxMenuHeightDp = (maxHeight - 24.dp).coerceAtLeast(120.dp)

        // Transparent scrim catches outside taps without spawning a new OS window
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Transparent)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { controller.dismiss() },
                )
        )

        val anchor = controller.anchorRect
        val rawX = anchor.left.roundToInt()
        val rawY = (anchor.bottom + gapPx).roundToInt()
        val maxX = (containerWidthPx - menuWidthPx - marginPx).coerceAtLeast(marginPx)
        val clampedX = rawX.coerceIn(marginPx, maxX)
        val clampedY = if (menuHeightPx > 0 && rawY + menuHeightPx + marginPx > containerHeightPx) {
            (anchor.top.roundToInt() - menuHeightPx - gapPx).coerceAtLeast(marginPx)
        } else {
            rawY.coerceAtLeast(marginPx)
        }

        Surface(
            color = SurfaceElevated,
            shape = RoundedCornerShape(6.dp),
            border = BorderStroke(1.dp, BorderSubtle),
            shadowElevation = 8.dp,
            modifier = Modifier
                .offset { IntOffset(clampedX, clampedY) }
                .widthIn(min = controller.minWidthDp.dp, max = 280.dp)
                .heightIn(max = maxMenuHeightDp)
                .onSizeChanged {
                    menuWidthPx = it.width
                    menuHeightPx = it.height
                },
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 4.dp),
            ) {
                controller.entries.forEach { entry ->
                    when (entry) {
                        InWindowMenuEntry.Divider -> HorizontalDivider(
                            color = BorderSubtle,
                            modifier = Modifier.padding(vertical = 3.dp),
                        )

                        is InWindowMenuEntry.Action -> Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 34.dp)
                                .clickable(enabled = entry.enabled) {
                                    controller.dismiss()
                                    entry.onClick()
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(
                                text = entry.text,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                color = if (entry.enabled) TextPrimary else TextMuted,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}
