package com.example.ui.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.DownloadItemUi
import com.example.engine.EditorUiState
import com.example.engine.LauncherTab
import com.example.engine.SettingsRepository
import com.example.ui.EditorViewModel

@Composable
fun DownloadsTab(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
) {
    var urlInput by remember { mutableStateOf("") }
    var titleInput by remember { mutableStateOf("") }
    val speedLimit = uiState.launcherSettings.downloadSpeedLimit

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EpicContentBg)
            .padding(horizontal = 32.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "Downloads & Network Transfers",
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Real OkHttp HTTP/HTTPS streaming · Speed limit: $speedLimit · Range resume enabled",
                    color = EpicTextSecondary,
                    fontSize = 12.sp,
                )
            }
            OutlinedButton(
                onClick = { viewModel.setLauncherTab(LauncherTab.SAMPLES) },
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.testTag("downloads_open_samples_btn"),
            ) {
                Text("Browse Samples", color = EpicGold, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            }
        }

        // Direct HTTPS URL Downloader Card
        Card(
            shape = RoundedCornerShape(6.dp),
            colors = CardDefaults.cardColors(containerColor = EpicCardBg),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, EpicDivider, RoundedCornerShape(6.dp)),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Download from Direct URL (HTTP / HTTPS)",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Paste any direct file link (.glb, .zip, .obj, .png, etc.) to download real bytes from the internet into app storage.",
                    color = EpicTextSecondary,
                    fontSize = 11.5.sp,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        placeholder = { Text("https://example.com/model.glb", color = EpicTextMuted, fontSize = 12.5.sp) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EpicGold,
                            unfocusedBorderColor = EpicDivider,
                            focusedContainerColor = Color(0xFF232323),
                            unfocusedContainerColor = Color(0xFF232323),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = EpicTextPrimary,
                            cursorColor = EpicGold,
                        ),
                        modifier = Modifier.weight(2.2f).testTag("downloads_url_input"),
                    )
                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        placeholder = { Text("Name (optional)", color = EpicTextMuted, fontSize = 12.5.sp) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EpicGold,
                            unfocusedBorderColor = EpicDivider,
                            focusedContainerColor = Color(0xFF232323),
                            unfocusedContainerColor = Color(0xFF232323),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = EpicTextPrimary,
                            cursorColor = EpicGold,
                        ),
                        modifier = Modifier.weight(1f).testTag("downloads_title_input"),
                    )
                    Button(
                        onClick = {
                            if (urlInput.isNotBlank()) {
                                viewModel.downloadCustomUrl(urlInput, titleInput)
                                urlInput = ""
                                titleInput = ""
                            }
                        },
                        enabled = urlInput.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = EpicGold),
                        shape = RoundedCornerShape(4.dp),
                        modifier = Modifier.height(52.dp).testTag("downloads_start_url_btn"),
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, tint = Color(0xFF141414), modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Download", color = Color(0xFF141414), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Downloads Queue List
        if (uiState.downloadsList.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(6.dp))
                    .background(EpicCardBg)
                    .border(1.dp, EpicDivider, RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, tint = EpicTextMuted, modifier = Modifier.size(34.dp))
                    Text("No active or completed downloads yet", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "Start a real download from the Samples tab or paste an HTTPS URL above.",
                        color = EpicTextSecondary,
                        fontSize = 12.sp,
                    )
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) {
                items(uiState.downloadsList, key = { it.id }) { d ->
                    DownloadQueueRow(
                        item = d,
                        onPause = {
                            if (d.sampleId != null) viewModel.pauseSampleDownload(d.sampleId)
                            else viewModel.cancelDownloadItem(d.id)
                        },
                        onResume = {
                            if (d.sampleId != null) viewModel.resumeSampleDownload(d.sampleId)
                            else if (d.sourceUrl.isNotBlank()) viewModel.downloadCustomUrl(d.sourceUrl, d.title)
                        },
                        onCancel = { viewModel.cancelDownloadItem(d.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadQueueRow(
    item: DownloadItemUi,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
) {
    val isDownloading = item.status == "Downloading..." || item.status == "Verifying..."
    val isDone = item.status == "Installed"
    val isError = item.status == "Error"
    val statusColor = when {
        isDone -> EpicOnlineGreen
        isError -> Color(0xFFFF7A6A)
        else -> EpicGold
    }

    Card(
        shape = RoundedCornerShape(6.dp),
        colors = CardDefaults.cardColors(containerColor = EpicCardBg),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, EpicDivider, RoundedCornerShape(6.dp)),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(item.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (item.sourceUrl.isNotBlank()) {
                        Text(item.sourceUrl, color = EpicTextMuted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isDownloading) {
                        Text(item.speed, color = EpicGold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Surface(shape = RoundedCornerShape(3.dp), color = Color(0xFF232323)) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (isDone) {
                                Icon(Icons.Default.CheckCircle, null, tint = EpicOnlineGreen, modifier = Modifier.size(13.dp))
                            }
                            Text(item.status, color = statusColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (item.status == "Downloading...") {
                        IconButton(onClick = onPause) {
                            Icon(Icons.Default.Pause, contentDescription = "Pause download", tint = EpicGold)
                        }
                    } else if (item.isPaused || isError) {
                        IconButton(onClick = onResume) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Resume or retry download", tint = EpicGold)
                        }
                    }
                    IconButton(onClick = onCancel) {
                        Icon(Icons.Default.Close, contentDescription = "Remove download", tint = EpicTextSecondary)
                    }
                }
            }

            if (isDownloading || item.isPaused) {
                LinearProgressIndicator(
                    progress = { item.progress },
                    color = EpicGold,
                    trackColor = EpicDivider,
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val bytesText = when {
                    item.totalBytes > 0L -> "${SettingsRepository.formatBytes(item.downloadedBytes)} / ${SettingsRepository.formatBytes(item.totalBytes)}"
                    item.downloadedBytes > 0L -> SettingsRepository.formatBytes(item.downloadedBytes)
                    else -> if (isDone) "Ready on disk" else "Waiting for response..."
                }
                Text(bytesText, color = EpicTextSecondary, fontSize = 11.sp)
                if (isError && !item.errorMessage.isNullOrBlank()) {
                    Text(item.errorMessage, color = Color(0xFFFF7A6A), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                } else if (isDone && item.filePath.isNotBlank()) {
                    Text(item.filePath, color = EpicTextMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                } else if (isDownloading) {
                    Text("${(item.progress * 100).toInt()}%", color = EpicGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
