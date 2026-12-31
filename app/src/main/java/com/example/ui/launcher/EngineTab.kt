package com.example.ui.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.EditorUiState
import com.example.ui.EditorViewModel

@Composable
fun EngineTab(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
) {
    var checkingUpdates by remember { mutableStateOf(false) }
    var updateMsg by remember { mutableStateOf("ASTA Engine is up to date (v0.6.5)") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EpicContentBg)
            .padding(horizontal = 34.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Text("Engine Versions & Core Systems", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)

        // Engine Version Card
        Card(
            shape = RoundedCornerShape(6.dp),
            colors = CardDefaults.cardColors(containerColor = EpicCardBg),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("ASTA ENGINE 0.6.5", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text("C++17 Core / OpenGL ES 3.0 / Android NDK", color = EpicTextSecondary, fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            checkingUpdates = true
                            updateMsg = "Checking updates..."
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EpicGold),
                        shape = RoundedCornerShape(4.dp),
                        modifier = Modifier.height(40.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Check Updates", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
                Text(updateMsg, color = Color(0xFF4CAF50), fontSize = 13.sp)
            }
        }

        Text("Installed Subsystems & Modules", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            val systems = listOf(
                Pair("PBR Materials & Lighting", "Directional, Point, Spot Lights, Normal Maps, and Shadow Mapping (512-2048)."),
                Pair("Physics World & AABB Collision", "Rigid body dynamics, gravity, impulse forces, and raycast picking."),
                Pair("Vehicle Physics System", "Engine torque, transmission, gear shifting, suspension, and steering simulation."),
                Pair("Skeletal & Keyframe Animation", "Bone hierarchy, skinning, blend spaces, and animation state machine."),
                Pair("Frustum Culling & Render Batching", "Bounding box/sphere culling, static mesh batching, and instanced rendering."),
                Pair("Spatial Grid & Large Scene Management", "Optimized spatial partitioning for thousands of active actors."),
            )
            items(systems.size) { index ->
                val sys = systems[index]
                Card(
                    shape = RoundedCornerShape(6.dp),
                    colors = CardDefaults.cardColors(containerColor = EpicCardBg),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = EpicOnlineGreen, modifier = Modifier.size(24.dp))
                        Column {
                            Text(sys.first, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(sys.second, color = EpicTextSecondary, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}
