package com.example.util

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Provides subtle, pleasant synthesized audio chimes for key accounting confirmations
 * (successful bill generation and payment recovery) with zero external audio assets.
 *
 * Respects both the user's in-app Sound Effects preference and the device ringer mode.
 */
object SoundEffectsManager {
    private const val PREFS_NAME = "travel_khata_sound_prefs"
    private const val KEY_SOUND_ENABLED = "sound_effects_enabled"
    private const val SAMPLE_RATE = 44100

    private val audioExecutor = Executors.newSingleThreadExecutor()

    fun isSoundEnabled(context: Context): Boolean {
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_SOUND_ENABLED, true)
    }

    fun setSoundEnabled(context: Context, enabled: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SOUND_ENABLED, enabled)
            .apply()
    }

    /** Soft ascending two-note chime played after a bill/invoice is successfully generated. */
    fun playBillGenerated(context: Context) {
        val appContext = context.applicationContext
        if (!canPlayAudio(appContext)) return
        audioExecutor.execute {
            val pcm = synthesizeChime(
                notes = listOf(
                    ToneNote(freqHz = 523.25, startSec = 0.00, durationSec = 0.14, gain = 0.24), // C5
                    ToneNote(freqHz = 783.99, startSec = 0.08, durationSec = 0.19, gain = 0.22)  // G5
                ),
                totalDurationSec = 0.30
            )
            playPcm(pcm)
        }
    }

    /** Warm ascending three-note bell chord played after a payment recovery is recorded. */
    fun playPaymentRecovery(context: Context) {
        val appContext = context.applicationContext
        if (!canPlayAudio(appContext)) return
        audioExecutor.execute {
            val pcm = synthesizeChime(
                notes = listOf(
                    ToneNote(freqHz = 659.25, startSec = 0.00, durationSec = 0.13, gain = 0.22), // E5
                    ToneNote(freqHz = 830.61, startSec = 0.07, durationSec = 0.15, gain = 0.20), // G#5
                    ToneNote(freqHz = 987.77, startSec = 0.14, durationSec = 0.22, gain = 0.24)  // B5
                ),
                totalDurationSec = 0.38
            )
            playPcm(pcm)
        }
    }

    private fun canPlayAudio(context: Context): Boolean {
        if (!isSoundEnabled(context)) return false
        return try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            audioManager == null || audioManager.ringerMode == AudioManager.RINGER_MODE_NORMAL
        } catch (_: Throwable) {
            true
        }
    }

    private data class ToneNote(
        val freqHz: Double,
        val startSec: Double,
        val durationSec: Double,
        val gain: Double
    )

    private fun synthesizeChime(notes: List<ToneNote>, totalDurationSec: Double): ShortArray {
        val totalSamples = (SAMPLE_RATE * totalDurationSec).toInt()
        val buffer = DoubleArray(totalSamples)

        for (note in notes) {
            val startIdx = (note.startSec * SAMPLE_RATE).toInt()
            val len = (note.durationSec * SAMPLE_RATE).toInt()
            val attackSamples = (0.008 * SAMPLE_RATE).toInt().coerceAtLeast(1)

            for (i in 0 until len) {
                val idx = startIdx + i
                if (idx >= totalSamples) break
                val t = i.toDouble() / SAMPLE_RATE
                val attack = if (i < attackSamples) i.toDouble() / attackSamples else 1.0
                val decay = exp(-t * 14.0)
                // Fundamental + subtle second harmonic for warm bell character
                val wave = sin(2.0 * PI * note.freqHz * t) +
                    0.18 * sin(2.0 * PI * note.freqHz * 2.0 * t)
                buffer[idx] += wave * note.gain * attack * decay
            }
        }

        return ShortArray(totalSamples) { idx ->
            val clamped = buffer[idx].coerceIn(-0.92, 0.92)
            (clamped * Short.MAX_VALUE).toInt().toShort()
        }
    }

    private fun playPcm(pcm: ShortArray) {
        var track: AudioTrack? = null
        try {
            val minBuffer = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val bufferBytes = (pcm.size * 2).coerceAtLeast(minBuffer)
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val format = AudioFormat.Builder()
                .setSampleRate(SAMPLE_RATE)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .build()

            track = AudioTrack.Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(format)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(bufferBytes)
                .build()

            track.write(pcm, 0, pcm.size)
            track.play()
            // Wait briefly so static AudioTrack finishes playback before release
            val sleepMs = ((pcm.size.toDouble() / SAMPLE_RATE) * 1000.0).toLong() + 60L
            Thread.sleep(sleepMs)
        } catch (_: Throwable) {
            // Silently ignore audio device errors so saving data is never interrupted
        } finally {
            try {
                track?.stop()
            } catch (_: Throwable) {
            }
            try {
                track?.release()
            } catch (_: Throwable) {
            }
        }
    }
}
