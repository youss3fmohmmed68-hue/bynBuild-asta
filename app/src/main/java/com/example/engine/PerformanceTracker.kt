package com.example.engine

import android.os.Debug
import java.util.Locale

/**
 * Accumulates real hardware runtime telemetry samples (ignoring warm-up zero-FPS frames)
 * and formats an honest plain-text diagnostic & performance report for export.
 */
class PerformanceTracker(
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val javaHeapProvider: () -> Pair<Float, Float> = {
        val rt = Runtime.getRuntime()
        val usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024f * 1024f)
        val maxMb = rt.maxMemory() / (1024f * 1024f)
        usedMb to maxMb
    },
    private val nativeHeapProvider: () -> Float = {
        Debug.getNativeHeapAllocatedSize() / (1024f * 1024f)
    },
) {
    private var startTimeMs: Long = 0L
    private var fpsSum: Double = 0.0
    private var minFps: Float = Float.POSITIVE_INFINITY
    private var peakFps: Float = 0f
    private var sampleCount: Int = 0
    private var lastFps: Float = 0f
    private var lastFrameMs: Float = 0f

    fun reset() {
        startTimeMs = 0L
        fpsSum = 0.0
        minFps = Float.POSITIVE_INFINITY
        peakFps = 0f
        sampleCount = 0
        lastFps = 0f
        lastFrameMs = 0f
    }

    fun recordSample(
        telemetry: EngineTelemetrySnapshot,
        surfaceCreatedCount: Int,
        surfaceDestroyedCount: Int,
        eglErrorCount: Int,
        lastReportPath: String? = null,
    ): PerformanceStatsUi {
        val now = clockMs()
        if (telemetry.fps > 0f && telemetry.fps.isFinite()) {
            if (startTimeMs == 0L) startTimeMs = now
            fpsSum += telemetry.fps.toDouble()
            if (telemetry.fps < minFps) minFps = telemetry.fps
            if (telemetry.fps > peakFps) peakFps = telemetry.fps
            sampleCount++
            lastFps = telemetry.fps
            lastFrameMs = telemetry.frameTimeMs
        }
        return snapshot(surfaceCreatedCount, surfaceDestroyedCount, eglErrorCount, lastReportPath, now)
    }

    fun snapshot(
        surfaceCreatedCount: Int,
        surfaceDestroyedCount: Int,
        eglErrorCount: Int,
        lastReportPath: String? = null,
        nowMs: Long = clockMs(),
    ): PerformanceStatsUi {
        val (javaUsed, javaMax) = javaHeapProvider()
        val nativeMb = nativeHeapProvider()
        val elapsedSec = if (startTimeMs > 0L && nowMs >= startTimeMs) {
            (nowMs - startTimeMs) / 1000f
        } else {
            0f
        }
        return PerformanceStatsUi(
            liveFps = lastFps,
            liveFrameTimeMs = lastFrameMs,
            avgFps = if (sampleCount > 0) (fpsSum / sampleCount).toFloat() else 0f,
            minFps = if (sampleCount > 0 && minFps.isFinite()) minFps else 0f,
            peakFps = if (sampleCount > 0) peakFps else 0f,
            sampleCount = sampleCount,
            elapsedSec = elapsedSec,
            javaHeapUsedMb = javaUsed,
            javaHeapMaxMb = javaMax,
            nativeHeapMb = nativeMb,
            surfaceCreatedCount = surfaceCreatedCount,
            surfaceDestroyedCount = surfaceDestroyedCount,
            eglErrorCount = eglErrorCount,
            lastReportPath = lastReportPath,
        )
    }

    companion object {
        fun buildReportText(
            uiState: EditorUiState,
            perf: PerformanceStatsUi,
            nativeDiagnostics: String,
            deviceLabel: String,
        ): String {
            val t = uiState.telemetry
            val sb = StringBuilder()
            sb.appendLine("# ASTA ENGINE 0.2 Hardware Performance Report")
            sb.appendLine("Device: $deviceLabel")
            sb.appendLine("Scene: ${uiState.currentSceneName}")
            sb.appendLine("Render Mode: ${uiState.renderMode.label} | Projection: ${uiState.projectionMode.label}")
            sb.appendLine("Shadow Quality: ${uiState.shadowQuality.label} (${t.shadowMapSize}x${t.shadowMapSize})")
            sb.appendLine("Viewport: ${t.viewportWidth} x ${t.viewportHeight}")
            sb.appendLine("GPU Renderer: ${t.gpuRenderer}")
            sb.appendLine("OpenGL ES Version: ${t.glVersion}")
            sb.appendLine()
            sb.appendLine("## Frame Performance")
            if (perf.sampleCount == 0) {
                sb.appendLine("Status: NOT MEASURED (no non-zero FPS samples captured yet)")
            } else {
                sb.appendLine(String.format(Locale.US, "Live FPS: %.1f", perf.liveFps))
                sb.appendLine(String.format(Locale.US, "Frame Time: %.2f ms", perf.liveFrameTimeMs))
                sb.appendLine(String.format(Locale.US, "Average FPS: %.1f", perf.avgFps))
                sb.appendLine(String.format(Locale.US, "Minimum FPS: %.1f", perf.minFps))
                sb.appendLine(String.format(Locale.US, "Peak FPS: %.1f", perf.peakFps))
                sb.appendLine(String.format(Locale.US, "Samples: %d over %.1f s", perf.sampleCount, perf.elapsedSec))
            }
            sb.appendLine()
            sb.appendLine("## Rendering Workload")
            sb.appendLine("Draw Calls: ${t.drawCalls}")
            sb.appendLine("Triangles: ${t.triangles}")
            sb.appendLine("Debug/Gizmo Lines: ${t.lines}")
            sb.appendLine("Active Lights: ${t.lightCount}")
            sb.appendLine("GPU Textures: ${t.textureCount}")
            sb.appendLine()
            sb.appendLine("## Memory & Stability")
            sb.appendLine(String.format(Locale.US, "Java Heap: %.1f MB / %.1f MB", perf.javaHeapUsedMb, perf.javaHeapMaxMb))
            sb.appendLine(String.format(Locale.US, "Native Heap Allocated: %.1f MB", perf.nativeHeapMb))
            sb.appendLine("Surface Created Count: ${perf.surfaceCreatedCount}")
            sb.appendLine("Surface Destroyed Count: ${perf.surfaceDestroyedCount}")
            sb.appendLine("EGL Errors Recorded: ${perf.eglErrorCount}")
            sb.appendLine(String.format(Locale.US, "GL Errors (sampled / 60 frames): %d (last=0x%X)", t.glErrorCount, t.lastGlError))
            if (nativeDiagnostics.isNotBlank()) {
                sb.appendLine()
                sb.appendLine("## Native Engine Diagnostics")
                sb.appendLine(nativeDiagnostics.trim())
            }
            return sb.toString()
        }
    }
}
