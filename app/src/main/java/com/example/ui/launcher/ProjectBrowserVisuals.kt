package com.example.ui.launcher

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.Architecture
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.DirectionsRun
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.MovieCreation
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Terrain
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.engine.ProjectBrowserCategory
import com.example.engine.ProjectTemplateId
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun categoryVectorIcon(category: ProjectBrowserCategory): ImageVector = when (category) {
    ProjectBrowserCategory.RECENT -> Icons.Outlined.History
    ProjectBrowserCategory.GAMES -> Icons.Outlined.SportsEsports
    ProjectBrowserCategory.ARCHITECTURE -> Icons.Outlined.Architecture
    ProjectBrowserCategory.FILM_VIDEO -> Icons.Outlined.MovieCreation
    ProjectBrowserCategory.OTHER -> Icons.Outlined.Layers
}

internal fun templateVectorIcon(id: ProjectTemplateId): ImageVector = when (id) {
    ProjectTemplateId.BLANK -> Icons.Outlined.CropFree
    ProjectTemplateId.THIRD_PERSON -> Icons.Outlined.DirectionsRun
    ProjectTemplateId.FIRST_PERSON -> Icons.Outlined.Visibility
    ProjectTemplateId.TOP_DOWN -> Icons.Outlined.GridView
    ProjectTemplateId.SIDE_SCROLLER -> Icons.Outlined.PersonOutline
    ProjectTemplateId.VEHICLE -> Icons.Outlined.DirectionsCar
    ProjectTemplateId.OPEN_WORLD -> Icons.Outlined.Terrain
    ProjectTemplateId.ARCH_VIZ -> Icons.Outlined.Architecture
    ProjectTemplateId.INTERIOR_VIZ -> Icons.Outlined.Apartment
    ProjectTemplateId.EXTERIOR_VIZ -> Icons.Outlined.Public
    ProjectTemplateId.CINEMATIC -> Icons.Outlined.Videocam
    ProjectTemplateId.VIRTUAL_PRODUCTION -> Icons.Outlined.MovieCreation
    ProjectTemplateId.EMPTY_PROJECT -> Icons.Outlined.FolderOpen
    ProjectTemplateId.CUSTOM_TEMPLATE -> Icons.Outlined.Build
}

internal fun drawableForPreviewKey(previewKey: String): Int? = when (previewKey.lowercase()) {
    "blank" -> R.drawable.img_tpl_blank_1798747212185
    "third_person" -> R.drawable.img_tpl_third_person_1798747213240
    "first_person" -> R.drawable.img_tpl_first_person_1798747212723
    "vehicle" -> R.drawable.img_tpl_vehicle_1798747213438
    "open_world" -> R.drawable.img_tpl_open_world_1798747213380
    else -> null
}

/**
 * Renders an original template preview thumbnail or banner.
 * Uses Coil AsyncImage for the 5 generated 3D viewport renders and crisp vector Canvas
 * schematics for auxiliary / unavailable templates — zero fake gameplay screenshots.
 */
@Composable
fun TemplatePreviewArtwork(
    previewKey: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    isUnavailable: Boolean = false,
) {
    val drawableRes = drawableForPreviewKey(previewKey)
    Box(
        modifier = modifier.background(Color(0xFF181A1F)),
        contentAlignment = Alignment.Center,
    ) {
        if (drawableRes != null) {
            val previewPainter = if (LocalInspectionMode.current) {
                painterResource(drawableRes)
            } else {
                null
            }
            AsyncImage(
                model = drawableRes,
                contentDescription = contentDescription,
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            ProceduralTemplateSchematic(
                previewKey = previewKey,
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (isUnavailable) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.56f))
            )
        }
    }
}

@Composable
private fun ProceduralTemplateSchematic(
    previewKey: String,
    modifier: Modifier = Modifier,
) {
    val key = previewKey.lowercase()
    val bgBrush = when (key) {
        "top_down" -> Brush.linearGradient(listOf(Color(0xFF202731), Color(0xFF13171D)))
        "cinematic" -> Brush.linearGradient(listOf(Color(0xFF2A2117), Color(0xFF121214)))
        "empty" -> Brush.linearGradient(listOf(Color(0xFF25272C), Color(0xFF16171A)))
        "arch_viz", "interior_viz", "exterior_viz" -> Brush.linearGradient(listOf(Color(0xFF1E2633), Color(0xFF13161B)))
        else -> Brush.linearGradient(listOf(Color(0xFF242426), Color(0xFF141416)))
    }
    Box(modifier = modifier.background(bgBrush)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val grid = Color.White.copy(alpha = 0.08f)
            val accent = Color(0xFFF2B705)
            val muted = Color(0xFF7D8594)

            when (key) {
                "top_down" -> {
                    val cols = 8
                    val rows = 5
                    for (i in 1 until cols) {
                        val x = w * i / cols
                        drawLine(grid, Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
                    }
                    for (j in 1 until rows) {
                        val y = h * j / rows
                        drawLine(grid, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                    }
                    // Overhead camera frustum cone + center player marker
                    drawRect(
                        color = accent.copy(alpha = 0.14f),
                        topLeft = Offset(w * 0.28f, h * 0.20f),
                        size = Size(w * 0.44f, h * 0.60f),
                    )
                    drawRect(
                        color = accent.copy(alpha = 0.85f),
                        topLeft = Offset(w * 0.28f, h * 0.20f),
                        size = Size(w * 0.44f, h * 0.60f),
                        style = Stroke(width = 2f),
                    )
                    drawCircle(accent, radius = minOf(w, h) * 0.08f, center = Offset(w * 0.5f, h * 0.5f))
                    drawCircle(Color.White.copy(alpha = 0.6f), radius = minOf(w, h) * 0.14f, center = Offset(w * 0.5f, h * 0.5f), style = Stroke(1.6f))
                }
                "cinematic" -> {
                    // Studio stage floor arc + 3-point lighting beams
                    val keyBeam = Path().apply {
                        moveTo(w * 0.12f, h * 0.14f)
                        lineTo(w * 0.58f, h * 0.88f)
                        lineTo(w * 0.34f, h * 0.88f)
                        close()
                    }
                    drawPath(keyBeam, color = accent.copy(alpha = 0.16f))
                    val rimBeam = Path().apply {
                        moveTo(w * 0.86f, h * 0.16f)
                        lineTo(w * 0.66f, h * 0.88f)
                        lineTo(w * 0.44f, h * 0.88f)
                        close()
                    }
                    drawPath(rimBeam, color = Color(0xFF69A8FF).copy(alpha = 0.14f))
                    drawOval(
                        color = Color.White.copy(alpha = 0.16f),
                        topLeft = Offset(w * 0.30f, h * 0.66f),
                        size = Size(w * 0.40f, h * 0.20f),
                        style = Stroke(width = 1.6f),
                    )
                    // Hero sphere silhouette on pedestal
                    drawCircle(
                        color = accent.copy(alpha = 0.85f),
                        radius = minOf(w, h) * 0.14f,
                        center = Offset(w * 0.50f, h * 0.56f),
                    )
                    drawCircle(color = accent, radius = 4f, center = Offset(w * 0.12f, h * 0.14f))
                    drawCircle(color = Color(0xFF69A8FF), radius = 4f, center = Offset(w * 0.86f, h * 0.16f))
                }
                "empty" -> {
                    // Clean perspective horizon grid
                    val horizonY = h * 0.54f
                    drawLine(muted.copy(alpha = 0.35f), Offset(0f, horizonY), Offset(w, horizonY), strokeWidth = 1.4f)
                    for (i in 0..8) {
                        val xBottom = w * i / 8f
                        drawLine(grid, Offset(w * 0.5f, horizonY), Offset(xBottom, h), strokeWidth = 1f)
                    }
                    for (j in 1..3) {
                        val y = horizonY + (h - horizonY) * (j * 0.26f)
                        drawLine(grid, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                    }
                    drawRoundRect(
                        color = accent.copy(alpha = 0.8f),
                        topLeft = Offset(w * 0.42f, h * 0.36f),
                        size = Size(w * 0.16f, h * 0.20f),
                        cornerRadius = CornerRadius(4f, 4f),
                        style = Stroke(width = 2f),
                    )
                }
                else -> {
                    // Clean technical drafting blueprint lines for unavailable templates
                    for (i in 1..5) {
                        val y = h * i / 6f
                        drawLine(grid, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                    }
                    for (j in 1..7) {
                        val x = w * j / 8f
                        drawLine(grid, Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
                    }
                    drawRoundRect(
                        color = muted.copy(alpha = 0.45f),
                        topLeft = Offset(w * 0.22f, h * 0.24f),
                        size = Size(w * 0.56f, h * 0.52f),
                        cornerRadius = CornerRadius(6f, 6f),
                        style = Stroke(width = 1.5f),
                    )
                }
            }
        }
        // Subtle schematic badge in corner for procedural previews
        val badgeText = when (key) {
            "top_down" -> "CAMERA RIG"
            "cinematic" -> "3-PT STAGE"
            "empty" -> "MINIMAL"
            else -> "BLUEPRINT"
        }
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
                .background(Color.Black.copy(alpha = 0.58f), RoundedCornerShape(3.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = badgeText,
                color = Color(0xFFD0D5DC),
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.5.sp,
            )
        }
    }
}

internal fun formatProjectTimestamp(millis: Long): String {
    if (millis <= 0L) return "Unknown"
    return SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.getDefault()).format(Date(millis))
}

internal fun compactProjectLocation(path: String): String {
    val clean = path.replace('\\', '/')
    val marker = "/ASTAProjects"
    val idx = clean.indexOf(marker, ignoreCase = true)
    return if (idx >= 0) clean.substring(idx + 1) else clean
}
