package com.example.ui.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.EditorUiState
import com.example.engine.LauncherSettingsUi
import com.example.ui.EditorViewModel

@Composable
fun SettingsTab(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
) {
    var settings by remember { mutableStateOf(uiState.launcherSettings) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EpicContentBg)
            .padding(horizontal = 34.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Text("Launcher & Engine Settings", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)

        Card(
            shape = RoundedCornerShape(6.dp),
            colors = CardDefaults.cardColors(containerColor = EpicCardBg),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Raycast Wireframe Gizmo Preview", color = Color.White, fontSize = 14.sp)
                    Switch(
                        checked = settings.raycastPreviewEnabled,
                        onCheckedChange = {
                            settings = settings.copy(raycastPreviewEnabled = it)
                            viewModel.updateLauncherSettings(settings)
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = EpicGold, checkedTrackColor = Color(0xFF4A3B14))
                    )
                }
                HorizontalDivider(color = EpicDivider)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Theme Style", color = Color.White, fontSize = 14.sp)
                    Text(settings.theme, color = EpicGold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                HorizontalDivider(color = EpicDivider)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Project Storage Path", color = Color.White, fontSize = 14.sp)
                    Text(settings.projectSavePath, color = EpicTextSecondary, fontSize = 13.sp)
                }
            }
        }
    }
}
