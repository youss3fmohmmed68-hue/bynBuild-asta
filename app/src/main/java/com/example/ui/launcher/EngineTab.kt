package com.example.ui.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.ASTA_CURRENT_ENGINE_VERSION
import com.example.engine.EditorUiState
import com.example.engine.FirebaseRepository
import com.example.ui.EditorViewModel

@Composable
fun EngineTab(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
) {
    val rc = uiState.cloudRemoteConfig
    val releases = uiState.engineReleasesCatalog.ifEmpty {
        FirebaseRepository.defaultReleaseCatalog01To011()
    }
    val updateStatus = uiState.launcherSettings.lastUpdateCheckMessage

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EpicContentBg)
            .padding(horizontal = 34.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text(
            text = "ASTA ENGINE Releases (0.1 – 0.11) & Cloud Systems",
            color = Color.White,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
        )

        // Engine Version + Remote Config Card
        Card(
            shape = RoundedCornerShape(6.dp),
            colors = CardDefaults.cardColors(containerColor = EpicCardBg),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, EpicDivider, RoundedCornerShape(6.dp)),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "ASTA ENGINE $ASTA_CURRENT_ENGINE_VERSION",
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Surface(
                                shape = RoundedCornerShape(3.dp),
                                color = if (uiState.isNetworkOnline) Color(0xFF1D3324) else Color(0xFF2E2718),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = if (uiState.isNetworkOnline) Icons.Default.CloudDone else Icons.Default.CloudOff,
                                        contentDescription = null,
                                        tint = if (uiState.isNetworkOnline) EpicOnlineGreen else EpicAmberDot,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Text(
                                        text = if (uiState.isNetworkOnline && !rc.fromCache) {
                                            "Remote Config Live"
                                        } else {
                                            "Offline Cache"
                                        },
                                        color = if (uiState.isNetworkOnline) EpicOnlineGreen else EpicAmberDot,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Latest Cloud Release: ${rc.latestEngineVersion} · Channel: ${rc.releaseChannel} · C++17 / OpenGL ES 3.0",
                            color = EpicTextSecondary,
                            fontSize = 12.sp,
                        )
                    }
                    Button(
                        onClick = { viewModel.checkForEngineUpdates() },
                        enabled = !uiState.isCheckingEngineUpdates,
                        colors = ButtonDefaults.buttonColors(containerColor = EpicGold),
                        shape = RoundedCornerShape(4.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("engine_tab_check_updates_button"),
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (uiState.isCheckingEngineUpdates) "Syncing..." else "Check Updates",
                            color = Color.Black,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                        )
                    }
                }
                Text(
                    text = updateStatus,
                    color = EpicOnlineGreen,
                    fontSize = 12.5.sp,
                )
            }
        }

        Text(
            text = "Release Changelog Archive (0.1 to 0.11)",
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
        )

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            items(releases, key = { it.id }) { release ->
                Card(
                    shape = RoundedCornerShape(6.dp),
                    colors = CardDefaults.cardColors(containerColor = EpicCardBg),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = 1.dp,
                            color = if (release.isLatest) EpicGold else EpicDivider,
                            shape = RoundedCornerShape(6.dp),
                        )
                        .testTag("release_card_${release.version}"),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = if (release.isLatest) EpicGold else EpicOnlineGreen,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = release.title,
                                    color = Color.White,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (release.isLatest) {
                                    Surface(shape = RoundedCornerShape(3.dp), color = EpicGold) {
                                        Text(
                                            text = "LATEST ${release.version}",
                                            color = Color.Black,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Black,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                        )
                                    }
                                } else {
                                    Surface(shape = RoundedCornerShape(3.dp), color = Color(0xFF333333)) {
                                        Text(
                                            text = "v${release.version}",
                                            color = EpicTextPrimary,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                                Surface(shape = RoundedCornerShape(3.dp), color = Color(0xFF282828)) {
                                    Text(
                                        text = release.releaseDate,
                                        color = EpicTextSecondary,
                                        fontSize = 9.5.sp,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }

                        Text(
                            text = release.summary,
                            color = EpicTextSecondary,
                            fontSize = 12.5.sp,
                        )

                        release.highlights.forEach { hl ->
                            Text(
                                text = "• $hl",
                                color = Color(0xFFD5D5D5),
                                fontSize = 11.5.sp,
                            )
                        }

                        Text(
                            text = "${release.channel} · ${release.downloadSizeLabel.ifBlank { "Package" }} · ${release.sourceLabel}",
                            color = EpicTextMuted,
                            fontSize = 10.5.sp,
                        )
                    }
                }
            }
        }
    }
}
