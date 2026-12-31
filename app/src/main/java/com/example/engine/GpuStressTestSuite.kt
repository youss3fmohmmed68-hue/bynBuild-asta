package com.example.engine

import java.util.Locale

enum class StressRunStatus {
    IDLE,
    RUNNING_MATRIX,
    RUNNING_SOAK,
    COMPLETED,
    CANCELLED,
}

enum class StressStageKind {
    STRESS_GRID,
    VALIDATION_PBR,
}

data class StressStageSpec(
    val id: String,
    val label: String,
    val kind: StressStageKind,
    val meshCount: Int,
    val shadowQuality: ShadowQuality,
    val warmupSec: Int = 2,
    val measureSec: Int = 12,
    val animatePlay: Boolean = true,
)

data class StressStageResult(
    val spec: StressStageSpec,
    val measured: Boolean = false,
    val partial: Boolean = false,
    val avgFps: Float = 0f,
    val minFps: Float = 0f,
    val peakFps: Float = 0f,
    val avgFrameTimeMs: Float = 0f,
    val sampleCount: Int = 0,
    val durationSec: Float = 0f,
    val drawCalls: Int = 0,
    val triangles: Int = 0,
    val lightCount: Int = 0,
    val javaHeapStartMb: Float = 0f,
    val javaHeapEndMb: Float = 0f,
    val nativeHeapStartMb: Float = 0f,
    val nativeHeapEndMb: Float = 0f,
    val glErrorDelta: Int = 0,
    val eglErrorDelta: Int = 0,
    val visibleObjects: Int = 0,
    val culledObjects: Int = 0,
    val batchCount: Int = 0,
    val instancedObjects: Int = 0,
    val gpuMemoryKb: Int = 0,
) {
    val javaHeapGrowthMb: Float get() = javaHeapEndMb - javaHeapStartMb
    val nativeHeapGrowthMb: Float get() = nativeHeapEndMb - nativeHeapStartMb
}

data class SoakCheckpoint(
    val elapsedSec: Int,
    val avgFpsWindow: Float,
    val minFpsWindow: Float,
    val avgFrameTimeMsWindow: Float,
    val javaHeapMb: Float,
    val nativeHeapMb: Float,
    val glErrorTotal: Int,
    val eglErrorTotal: Int,
)

data class StressValidationState(
    val status: StressRunStatus = StressRunStatus.IDLE,
    val activeStageId: String? = null,
    val activeStageLabel: String = "",
    val stageIndex: Int = 0,
    val totalStages: Int = 0,
    val stageElapsedSec: Float = 0f,
    val stageTotalSec: Float = 0f,
    val isWarmingUp: Boolean = false,
    val results: List<StressStageResult> = GpuStressTestSuite.defaultMatrixSpecs().map { StressStageResult(it) },
    val soakCheckpoints: List<SoakCheckpoint> = emptyList(),
    val soakTargetSec: Int = GpuStressTestSuite.SOAK_DURATION_SEC,
    val soakElapsedSec: Int = 0,
    val soakMeshCount: Int = 500,
    val soakShadowQuality: ShadowQuality = ShadowQuality.MEDIUM,
    val soakStartJavaMb: Float = 0f,
    val soakStartNativeMb: Float = 0f,
    val lastReportPath: String? = null,
) {
    val isRunning: Boolean
        get() = status == StressRunStatus.RUNNING_MATRIX || status == StressRunStatus.RUNNING_SOAK

    val overallProgress: Float
        get() = when (status) {
            StressRunStatus.RUNNING_MATRIX -> {
                if (totalStages <= 0) 0f
                else {
                    val stageFrac = if (stageTotalSec > 0f) (stageElapsedSec / stageTotalSec).coerceIn(0f, 1f) else 0f
                    ((stageIndex + stageFrac) / totalStages.toFloat()).coerceIn(0f, 1f)
                }
            }
            StressRunStatus.RUNNING_SOAK -> {
                if (soakTargetSec <= 0) 0f
                else (soakElapsedSec.toFloat() / soakTargetSec.toFloat()).coerceIn(0f, 1f)
            }
            StressRunStatus.COMPLETED -> 1f
            else -> 0f
        }
}

object GpuStressTestSuite {
    const val SOAK_DURATION_SEC: Int = 600 // 10 minutes
    const val SOAK_CHECKPOINT_INTERVAL_SEC: Int = 60

    fun defaultMatrixSpecs(): List<StressStageSpec> = listOf(
        StressStageSpec(
            id = "obj_100",
            label = "100 Objects · 1024px · PBR+7L",
            kind = StressStageKind.STRESS_GRID,
            meshCount = 100,
            shadowQuality = ShadowQuality.MEDIUM,
        ),
        StressStageSpec(
            id = "obj_500",
            label = "500 Objects · 1024px · PBR+7L",
            kind = StressStageKind.STRESS_GRID,
            meshCount = 500,
            shadowQuality = ShadowQuality.MEDIUM,
        ),
        StressStageSpec(
            id = "obj_1000",
            label = "1000 Objects · 1024px · PBR+7L",
            kind = StressStageKind.STRESS_GRID,
            meshCount = 1000,
            shadowQuality = ShadowQuality.MEDIUM,
        ),
        StressStageSpec(
            id = "sh_512",
            label = "Shadow 512px · 500 Objects",
            kind = StressStageKind.STRESS_GRID,
            meshCount = 500,
            shadowQuality = ShadowQuality.LOW,
        ),
        StressStageSpec(
            id = "sh_1024",
            label = "Shadow 1024px · 500 Objects",
            kind = StressStageKind.STRESS_GRID,
            meshCount = 500,
            shadowQuality = ShadowQuality.MEDIUM,
        ),
        StressStageSpec(
            id = "sh_2048",
            label = "Shadow 2048px · 500 Objects",
            kind = StressStageKind.STRESS_GRID,
            meshCount = 500,
            shadowQuality = ShadowQuality.HIGH,
        ),
        StressStageSpec(
            id = "pbr_multi",
            label = "PBR Multi-Mat + Normal + 5L",
            kind = StressStageKind.VALIDATION_PBR,
            meshCount = 9,
            shadowQuality = ShadowQuality.MEDIUM,
        ),
    )

    fun computeFpsDropPercent(firstWindowAvgFps: Float, lastWindowAvgFps: Float): Float? {
        if (firstWindowAvgFps <= 0f || !firstWindowAvgFps.isFinite() || !lastWindowAvgFps.isFinite()) {
            return null
        }
        return ((firstWindowAvgFps - lastWindowAvgFps) / firstWindowAvgFps) * 100f
    }

    fun buildComparativeReport(
        state: StressValidationState,
        telemetry: EngineTelemetrySnapshot,
        deviceLabel: String,
    ): String {
        val sb = StringBuilder()
        sb.appendLine("# ASTA ENGINE 0.3 — GPU Stress Validation Report")
        sb.appendLine("Device: $deviceLabel")
        sb.appendLine("GPU Renderer: ${telemetry.gpuRenderer}")
        sb.appendLine("OpenGL ES Version: ${telemetry.glVersion}")
        sb.appendLine("Viewport: ${telemetry.viewportWidth} x ${telemetry.viewportHeight}")
        sb.appendLine("Run Status: ${state.status}")
        sb.appendLine()
        sb.appendLine("## 1. Stress Matrix Comparison")
        sb.appendLine("| Test | Status | Avg FPS | Min FPS | Peak FPS | Frame ms | DC | Vis/Cull | Batch | Inst | Tris | Lights | GPU KB | Java MB (Δ) | Native MB (Δ) | GL Err | EGL Err |")
        sb.appendLine("| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |")

        for (r in state.results) {
            if (!r.measured) {
                sb.appendLine("| ${r.spec.label} | NOT MEASURED | -- | -- | -- | -- | -- | -- | -- | -- | -- | -- | -- | -- | -- | -- | -- |")
            } else {
                val st = if (r.partial) "PARTIAL (${String.format(Locale.US, "%.1fs", r.durationSec)})" else "MEASURED"
                sb.appendLine(
                    String.format(
                        Locale.US,
                        "| %s | %s | %.1f | %.1f | %.1f | %.2f | %d | %d/%d | %d | %d | %d | %d | %d | %.1f (%+.1f) | %.1f (%+.1f) | %d | %d |",
                        r.spec.label,
                        st,
                        r.avgFps,
                        r.minFps,
                        r.peakFps,
                        r.avgFrameTimeMs,
                        r.drawCalls,
                        r.visibleObjects,
                        r.culledObjects,
                        r.batchCount,
                        r.instancedObjects,
                        r.triangles,
                        r.lightCount,
                        r.gpuMemoryKb,
                        r.javaHeapEndMb,
                        r.javaHeapGrowthMb,
                        r.nativeHeapEndMb,
                        r.nativeHeapGrowthMb,
                        r.glErrorDelta,
                        r.eglErrorDelta,
                    )
                )
            }
        }

        sb.appendLine()
        sb.appendLine("## 2. 10-Minute Thermal & Memory Soak Test (${state.soakMeshCount} Objects, Shadow ${state.soakShadowQuality.resolution}px)")
        if (state.soakCheckpoints.isEmpty()) {
            sb.appendLine("Status: NOT MEASURED (no soak checkpoints captured yet)")
        } else {
            val first = state.soakCheckpoints.first()
            val last = state.soakCheckpoints.last()
            val completion = if (state.soakElapsedSec >= state.soakTargetSec) "COMPLETE" else "PARTIAL (${state.soakElapsedSec}s / ${state.soakTargetSec}s)"
            val fpsDropPct = computeFpsDropPercent(first.avgFpsWindow, last.avgFpsWindow)
            val javaGrowth = last.javaHeapMb - state.soakStartJavaMb
            val nativeGrowth = last.nativeHeapMb - state.soakStartNativeMb

            sb.appendLine("Completion: $completion")
            sb.appendLine(
                if (fpsDropPct != null) {
                    String.format(Locale.US, "FPS Change (first vs last window): %+.1f%% throttling drop", fpsDropPct)
                } else {
                    "FPS Change: NOT MEASURED"
                }
            )
            sb.appendLine(
                String.format(
                    Locale.US,
                    "Memory Growth: Java %+.1f MB (%.1f -> %.1f) | Native %+.1f MB (%.1f -> %.1f)",
                    javaGrowth, state.soakStartJavaMb, last.javaHeapMb,
                    nativeGrowth, state.soakStartNativeMb, last.nativeHeapMb,
                )
            )
            sb.appendLine()
            sb.appendLine("| Elapsed | Avg FPS | Min FPS | Frame ms | Java MB | Native MB | GL Err Total | EGL Err Total |")
            sb.appendLine("| --- | --- | --- | --- | --- | --- | --- | --- |")
            for (cp in state.soakCheckpoints) {
                sb.appendLine(
                    String.format(
                        Locale.US,
                        "| %ds | %.1f | %.1f | %.2f | %.1f | %.1f | %d | %d |",
                        cp.elapsedSec,
                        cp.avgFpsWindow,
                        cp.minFpsWindow,
                        cp.avgFrameTimeMsWindow,
                        cp.javaHeapMb,
                        cp.nativeHeapMb,
                        cp.glErrorTotal,
                        cp.eglErrorTotal,
                    )
                )
            }
        }

        sb.appendLine()
        sb.appendLine("Note: All figures above are captured live from the running device. Unexecuted stages are explicitly marked NOT MEASURED.")
        return sb.toString()
    }
}
