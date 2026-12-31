package com.example.ui.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.EditorUiState
import com.example.ui.EditorViewModel

@Composable
fun LearnTab(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF14171C))
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Text("ASTA Engine Documentation & Tutorials", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            val guides = listOf(
                Pair("Getting Started with ASTA Editor", "Learn the Unreal-inspired interface, viewport navigation, gizmos, and outliner hierarchy."),
                Pair("PBR Materials & Lighting Setup", "Configuring Metallic, Roughness, Normal maps, and real-time shadow maps."),
                Pair("Vehicle Physics & Driving Simulation", "Setting up 4-wheeled vehicles, suspension, steering angles, and gear transmissions."),
                Pair("Skeletal Animation & State Machines", "Importing FBX/glTF models, bones weights, blend spaces, and runtime clip playback."),
                Pair("Blueprint Visual Scripting", "Creating interactive gameplay logic using node graphs and event triggers."),
            )
            items(guides.size) { index ->
                val g = guides[index]
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E2229)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(g.first, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(g.second, color = Color(0xFF90A4AE), fontSize = 13.sp)
                    }
                }
            }
        }
    }
}
