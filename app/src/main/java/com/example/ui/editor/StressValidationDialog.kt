package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.engine.EditorUiState
import com.example.engine.GpuStressTestSuite
import com.example.engine.StressRunStatus
import com.example.ui.EditorViewModel
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CyanBright
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusLive
import com.example.ui.theme.SurfaceChip
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun StressValidationDialog(
    uiState: EditorUiState,
    viewModel: EditorViewModel,
) {
    val s = uiState.stressState
    val t = uiState.telemetry
    val p = uiState.perfStats

    Dialog(onDismissRequest = { viewModel.closeDialog() }) {
        Surface(
            color = SurfaceElevated,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, BorderSubtle),
            modifier = Modifier
                .widthIn(min = 420.dp, max = 680.dp)
                .heightIn(max = 520.dp),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "GPU Stress Validation · ASTA 0.2",
                        style = MaterialTheme.typography.titleSmall,
                        color = CyanBright,
                    )
                    Text(
                        text = s.status.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = when (s.status) {
                            StressRunStatus.RUNNING_MATRIX, StressRunStatus.RUNNING_SOAK -> StatusLive
                            StressRunStatus.CANCELLED -> StatusDanger
                            else -> TextSecondary
                        },
                    )
                }

                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(BorderSubtle))

                if (s.isRunning) {
                    val detailText = if (s.status == StressRunStatus.RUNNING_SOAK) {
                        val phase = if (s.isWarmingUp) "Warm-up" else "Soak"
                        "$phase · ${s.soakElapsedSec}s / ${s.soakTargetSec}s · ${String.format(Locale.US, "%.1f FPS (%.2f ms)", t.fps, t.frameTimeMs)}"
                    } else {
                        val phase = if (s.isWarmingUp) "Warm-up" else "Measuring"
                        "${s.stageIndex + 1}/${s.totalStages} · ${s.activeStageLabel} ($phase)"
                    }
                    Text(detailText, style = MaterialTheme.typography.labelSmall, color = CyanBright)
                    LinearProgressIndicator(
                        progress = { s.overallProgress },
                        color = CyanPrimary,
                        trackColor = SurfaceChip,
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                    )
                }

                Text(
                    text = String.format(
                        Locale.US,
                        "Live: %.1f FPS · %.2f ms · Java %.1f MB · Native %.1f MB · GL Err %d · EGL Err %d",
                        t.fps, t.frameTimeMs, p.javaHeapUsedMb, p.nativeHeapMb, t.glErrorCount, p.eglErrorCount,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text("Stress Matrix (100 / 500 / 1000 · Shadows 512 / 1024 / 2048 · PBR)", style = MaterialTheme.typography.labelSmall, color = CyanBright)
                    s.results.forEach { r ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(SurfaceChip, RoundedCornerShape(5.dp))
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = r.spec.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = TextPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = if (!r.measured) {
                                    "NOT MEASURED"
                                } else {
                                    val tag = if (r.partial) "PARTIAL " else ""
                                    String.format(
                                        Locale.US,
                                        "%s%.1f/%.1f FPS · %.1fms · ΔJ%+.1f ΔN%+.1fMB · GL%d EGL%d",
                                        tag, r.avgFps, r.minFps, r.avgFrameTimeMs,
                                        r.javaHeapGrowthMb, r.nativeHeapGrowthMb,
                                        r.glErrorDelta, r.eglErrorDelta,
                                    )
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                color = if (r.measured) CyanBright else TextSecondary,
                            )
                        }
                    }

                    if (s.soakCheckpoints.isNotEmpty()) {
                        val first = s.soakCheckpoints.first()
                        val last = s.soakCheckpoints.last()
                        val drop = GpuStressTestSuite.computeFpsDropPercent(first.avgFpsWindow, last.avgFpsWindow)
                        Text(
                            text = if (drop != null) {
                                String.format(
                                    Locale.US,
                                    "10-Min Soak Checkpoints (%d) · FPS Change: %+.1f%% · ΔJ%+.1fMB · ΔN%+.1fMB",
                                    s.soakCheckpoints.size,
                                    drop,
                                    last.javaHeapMb - s.soakStartJavaMb,
                                    last.nativeHeapMb - s.soakStartNativeMb,
                                )
                            } else {
                                "10-Min Soak Checkpoints (${s.soakCheckpoints.size})"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanBright,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                        s.soakCheckpoints.forEach { cp ->
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "• %ds — %.1f FPS (min %.1f) · %.2fms · J %.1fMB · N %.1fMB · GL%d EGL%d",
                                    cp.elapsedSec, cp.avgFpsWindow, cp.minFpsWindow, cp.avgFrameTimeMsWindow,
                                    cp.javaHeapMb, cp.nativeHeapMb, cp.glErrorTotal, cp.eglErrorTotal,
                                ),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                color = TextSecondary,
                            )
                        }
                    }

                    s.lastReportPath?.let { path ->
                        Text(
                            text = "Saved Report: Assets/Reports/${path.substringAfterLast('/')}",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusLive,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }

                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(BorderSubtle))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (s.isRunning) {
                        OutlinedButton(
                            onClick = { viewModel.stopStressValidation() },
                            border = BorderStroke(1.dp, StatusDanger),
                            modifier = Modifier.testTag("stress_stop_button"),
                        ) {
                            Text("Stop", color = StatusDanger)
                        }
                    } else {
                        Button(
                            onClick = { viewModel.startStressMatrix() },
                            colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary, contentColor = ObsidianBg),
                            modifier = Modifier.testTag("stress_run_matrix_button"),
                        ) {
                            Text("Run Matrix")
                        }
                        OutlinedButton(
                            onClick = { viewModel.startSoakTest() },
                            border = BorderStroke(1.dp, CyanPrimary),
                            modifier = Modifier.testTag("stress_run_soak_button"),
                        ) {
                            Text("10m Soak", color = CyanBright)
                        }
                    }
                    TextButton(
                        onClick = { viewModel.exportStressReport() },
                        modifier = Modifier.testTag("stress_export_report_button"),
                    ) {
                        Text("Export Report", color = CyanBright)
                    }
                    TextButton(onClick = { viewModel.closeDialog() }) {
                        Text("Close", color = TextSecondary)
                    }
                }
            }
        }
    }
}
