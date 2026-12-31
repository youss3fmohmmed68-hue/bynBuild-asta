package com.example.engine

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import java.io.File
import kotlin.math.sqrt

data class SpatialMixResult(
    val leftGain: Float,
    val rightGain: Float,
    val distanceAttenuation: Float,
    val pan: Float, // -1 left, +1 right
)

data class AudioPlaybackState(
    val sourceId: String,
    val clipPath: String,
    val volume: Float,
    val pitch: Float,
    val loop: Boolean,
    val spatial3D: Boolean,
    val maxDistance: Float,
    val isPlaying: Boolean,
)

/**
 * Real Android Audio Engine backing AudioSource / AudioListener entities and Content Browser previews.
 * Uses MediaPlayer (+ PlaybackParams for pitch) with graceful fallback when running in headless JVM/Robolectric tests.
 */
class AudioEngine {

    private data class ActivePlayer(
        val state: AudioPlaybackState,
        val mediaPlayer: MediaPlayer?,
    )

    private val activePlayers = LinkedHashMap<String, ActivePlayer>()
    @Volatile var masterVolume: Float = 1.0f
        private set

    fun setMasterVolume(volume: Float) {
        masterVolume = volume.coerceIn(0f, 1.5f)
        activePlayers.values.forEach { ap ->
            applyVolume(ap.mediaPlayer, ap.state.volume * masterVolume, ap.state.volume * masterVolume)
        }
    }

    fun play(
        sourceId: String,
        clipPath: String,
        volume: Float = 1.0f,
        pitch: Float = 1.0f,
        loop: Boolean = false,
        spatial3D: Boolean = false,
        maxDistance: Float = 18f,
        listenerPos: Vec3Data = Vec3Data(),
        listenerForward: Vec3Data = Vec3Data(0f, 0f, -1f),
        sourcePos: Vec3Data = Vec3Data(),
    ): Result<AudioPlaybackState> {
        stop(sourceId)
        val safeVolume = volume.coerceIn(0f, 1.5f)
        val safePitch = pitch.coerceIn(0.5f, 2.0f)
        val safeMaxDist = maxDistance.coerceAtLeast(1f)
        val file = File(clipPath)
        val exists = file.exists() && file.isFile

        val mix = if (spatial3D) {
            computeSpatialMix(listenerPos, listenerForward, sourcePos, safeMaxDist)
        } else {
            SpatialMixResult(1f, 1f, 1f, 0f)
        }

        val player: MediaPlayer? = if (exists) {
            runCatching {
                MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    setDataSource(file.absolutePath)
                    isLooping = loop
                    prepare()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && safePitch != 1.0f) {
                        playbackParams = PlaybackParams().setPitch(safePitch)
                    }
                    val l = (safeVolume * masterVolume * mix.leftGain).coerceIn(0f, 1f)
                    val r = (safeVolume * masterVolume * mix.rightGain).coerceIn(0f, 1f)
                    setVolume(l, r)
                    setOnCompletionListener {
                        if (!loop) {
                            stop(sourceId)
                        }
                    }
                    start()
                }
            }.getOrNull()
        } else {
            null
        }

        val state = AudioPlaybackState(
            sourceId = sourceId,
            clipPath = clipPath,
            volume = safeVolume,
            pitch = safePitch,
            loop = loop,
            spatial3D = spatial3D,
            maxDistance = safeMaxDist,
            isPlaying = exists && player != null,
        )
        if (player != null) {
            activePlayers[sourceId] = ActivePlayer(state, player)
            return Result.success(state)
        }
        return if (!exists) {
            Result.failure(IllegalArgumentException("Audio file not found: $clipPath"))
        } else {
            Result.failure(IllegalStateException("Unable to initialize audio decoder for $clipPath"))
        }
    }

    fun updateSpatialMix(
        sourceId: String,
        listenerPos: Vec3Data,
        listenerForward: Vec3Data,
        sourcePos: Vec3Data,
    ) {
        val ap = activePlayers[sourceId] ?: return
        if (!ap.state.spatial3D) return
        val mix = computeSpatialMix(listenerPos, listenerForward, sourcePos, ap.state.maxDistance)
        applyVolume(
            ap.mediaPlayer,
            ap.state.volume * masterVolume * mix.leftGain,
            ap.state.volume * masterVolume * mix.rightGain,
        )
    }

    fun stop(sourceId: String) {
        val removed = activePlayers.remove(sourceId) ?: return
        runCatching {
            removed.mediaPlayer?.apply {
                if (isPlaying) stop()
                reset()
                release()
            }
        }
    }

    fun stopAll() {
        val ids = activePlayers.keys.toList()
        ids.forEach { stop(it) }
    }

    fun activeSourceIds(): Set<String> = activePlayers.keys.toSet()

    fun activeStates(): List<AudioPlaybackState> = activePlayers.values.map { it.state }

    private fun applyVolume(mp: MediaPlayer?, left: Float, right: Float) {
        if (mp == null) return
        runCatching { mp.setVolume(left.coerceIn(0f, 1f), right.coerceIn(0f, 1f)) }
    }

    companion object {
        val SUPPORTED_EXTENSIONS = setOf("wav", "mp3", "ogg", "m4a", "flac", "aac")

        fun isSupportedAudioFile(path: String): Boolean {
            val ext = File(path).extension.lowercase()
            return ext in SUPPORTED_EXTENSIONS
        }

        /**
         * Pure-math 3D spatial attenuation + stereo panning relative to the active AudioListener.
         * Uses right = normalize(forward x up) with up = (0, 1, 0).
         */
        fun computeSpatialMix(
            listenerPos: Vec3Data,
            listenerForward: Vec3Data,
            sourcePos: Vec3Data,
            maxDistance: Float,
            minDistance: Float = 1.5f,
        ): SpatialMixResult {
            val dx = sourcePos.x - listenerPos.x
            val dy = sourcePos.y - listenerPos.y
            val dz = sourcePos.z - listenerPos.z
            val dist = sqrt(dx * dx + dy * dy + dz * dz)

            val safeMax = maxDistance.coerceAtLeast(minDistance + 0.5f)
            val atten = when {
                dist <= minDistance -> 1.0f
                dist >= safeMax -> 0.0f
                else -> {
                    val t = (dist - minDistance) / (safeMax - minDistance)
                    (1f - t) * (1f - t)
                }
            }.coerceIn(0f, 1f)

            val fLen = sqrt(
                listenerForward.x * listenerForward.x +
                    listenerForward.y * listenerForward.y +
                    listenerForward.z * listenerForward.z
            ).coerceAtLeast(1e-4f)
            val fx = listenerForward.x / fLen
            val fz = listenerForward.z / fLen

            // right = forward x (0, 1, 0) = (-fz, 0, fx)
            val rx = -fz
            val rz = fx
            val horizLen = sqrt(dx * dx + dz * dz)
            val pan = if (horizLen > 1e-4f) {
                ((dx / horizLen) * rx + (dz / horizLen) * rz).coerceIn(-1f, 1f)
            } else {
                0f
            }

            // Equal-power-inspired smooth stereo split
            val left = (atten * ((1f - pan) * 0.5f).coerceIn(0.15f, 1f)).coerceIn(0f, 1f)
            val right = (atten * ((1f + pan) * 0.5f).coerceIn(0.15f, 1f)).coerceIn(0f, 1f)
            return SpatialMixResult(
                leftGain = if (atten <= 0f) 0f else left,
                rightGain = if (atten <= 0f) 0f else right,
                distanceAttenuation = atten,
                pan = pan,
            )
        }
    }
}
