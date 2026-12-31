package com.example.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.CharacterStudioMode
import com.example.engine.EditorUiState
import com.example.engine.EntityType
import com.example.ui.EditorViewModel
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EditorBarBg
import com.example.ui.theme.SurfaceChip
import com.example.ui.theme.SurfaceInput
import com.example.ui.theme.SurfacePanel
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.UeAddGreen
import com.example.ui.theme.UeToolbarBg

data class PlaceItemDef(val name: String, val type: EntityType, val category: String)

@Composable
fun PlaceActorsPanel(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    modifier: Modifier = Modifier,
) {
    var searchQuery by remember { mutableStateOf("") }
    val categories = listOf("Basic", "Lights", "Shapes", "Visual", "Character")

    val allItems = listOf(
        PlaceItemDef("Empty Actor", EntityType.GROUP, "Basic"),
        PlaceItemDef("Player Start", EntityType.PLAYER_START, "Basic"),
        PlaceItemDef("Static Mesh", EntityType.CUSTOM_MESH, "Basic"),
        PlaceItemDef("Cube", EntityType.CUBE, "Shapes"),
        PlaceItemDef("Sphere", EntityType.SPHERE, "Shapes"),
        PlaceItemDef("Plane", EntityType.PLANE, "Shapes"),
        PlaceItemDef("Cylinder", EntityType.CYLINDER, "Shapes"),
        PlaceItemDef("Cone", EntityType.CONE, "Shapes"),
        PlaceItemDef("Capsule", EntityType.CAPSULE, "Shapes"),
        PlaceItemDef("Directional", EntityType.DIRECTIONAL_LIGHT, "Lights"),
        PlaceItemDef("Sky Light", EntityType.SKY_LIGHT, "Lights"),
        PlaceItemDef("Point Light", EntityType.POINT_LIGHT, "Lights"),
        PlaceItemDef("Spot Light", EntityType.SPOT_LIGHT, "Lights"),
        PlaceItemDef("Sky Atmosphere", EntityType.SKY_ATMOSPHERE, "Visual"),
        PlaceItemDef("Volumetric Cloud", EntityType.VOLUMETRIC_CLOUD, "Visual"),
        PlaceItemDef("Height Fog", EntityType.EXPONENTIAL_HEIGHT_FOG, "Visual"),
        PlaceItemDef("Character", EntityType.SKINNED_MESH, "Character"),
        PlaceItemDef("Skeletal Mesh", EntityType.SKINNED_MESH, "Character"),
        PlaceItemDef("Skeleton", EntityType.GROUP, "Character"),
        PlaceItemDef("Anim Blueprint", EntityType.GROUP, "Character"),
    )

    val filtered = allItems.filter {
        (searchQuery.isNotBlank() || it.category == uiState.placeActorsCategory) &&
            it.name.contains(searchQuery, ignoreCase = true)
    }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(SurfacePanel),
    ) {
        // Header Tab
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .background(EditorBarBg)
                .padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Place Actors", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 9.5.sp)
            Icon(
                Icons.Outlined.Close,
                contentDescription = "Close Place Actors",
                tint = TextMuted,
                modifier = Modifier.size(13.dp).clickable { viewModel.togglePlaceActorsPanel() },
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(BorderHairline))

        // Search input well
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
                .height(20.dp)
                .background(SurfaceInput, RoundedCornerShape(3.dp))
                .border(1.dp, BorderSubtle, RoundedCornerShape(3.dp))
                .padding(horizontal = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Search, null, tint = TextMuted, modifier = Modifier.size(11.dp))
            Spacer(Modifier.width(4.dp))
            BasicTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                singleLine = true,
                textStyle = TextStyle(color = TextPrimary, fontSize = 9.5.sp),
                cursorBrush = SolidColor(CyanPrimary),
                decorationBox = { inner ->
                    if (searchQuery.isEmpty()) Text("Search Classes", color = TextMuted, fontSize = 9.sp)
                    inner()
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Compact category row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(UeToolbarBg)
                .padding(horizontal = 2.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            categories.forEach { cat ->
                val selected = uiState.placeActorsCategory == cat
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(18.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (selected) CyanPrimary else Color.Transparent)
                        .clickable { viewModel.setPlaceActorsCategory(cat) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        cat,
                        fontSize = 8.5.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (selected) Color.White else TextSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(BorderHairline))

        // Actors grid
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.weight(1f).fillMaxWidth().padding(4.dp),
        ) {
            items(filtered) { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(26.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(SurfaceChip)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(2.dp))
                        .clickable {
                            when (item.name) {
                                "Character" -> viewModel.createPlayableCharacter()
                                "Skeletal Mesh" -> viewModel.createSkinnedCharacter()
                                "Skeleton" -> {
                                    viewModel.createNewSkeletonAsset("Skel_Custom_${uiState.skeletonAssets.size + 1}")
                                    viewModel.openCharacterStudio(CharacterStudioMode.SKELETON_EDITOR)
                                }
                                "Anim Blueprint" -> {
                                    viewModel.createAnimBlueprint("ABP_Custom_${uiState.animBlueprints.size + 1}")
                                    viewModel.openCharacterStudio(CharacterStudioMode.ANIMATION_BLUEPRINT)
                                }
                                else -> viewModel.createEntity(item.type)
                            }
                        }
                        .padding(horizontal = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.Outlined.Add, null, tint = UeAddGreen, modifier = Modifier.size(11.dp))
                    Text(
                        item.name,
                        color = TextPrimary,
                        fontSize = 8.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
