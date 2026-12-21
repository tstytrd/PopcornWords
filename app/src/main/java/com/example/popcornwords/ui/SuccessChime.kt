package com.example.popcornwords.ui

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/**
 * A short, bright "correct answer" chime, synthesized in code so no audio asset is needed.
 * Create one per screen and call [release] when the screen goes away.
 */
class SuccessChime {
    private val sampleRate = 44100
    private val pcm: ShortArray = buildChime()

    private val track: AudioTrack = AudioTrack.Builder()
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .setAudioFormat(
            AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(sampleRate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()
        )
        .setTransferMode(AudioTrack.MODE_STATIC)
        .setBufferSizeInBytes(pcm.size * 2)
        .build()
        .also { it.write(pcm, 0, pcm.size) }

    /** Length of the chime, for waiting before speaking so the two don't overlap. */
    val durationMs: Long = pcm.size * 1000L / sampleRate

    fun play() {
        try {
            // A static track must be stopped and rewound before it can play again.
            track.stop()
            track.reloadStaticData()
            track.play()
        } catch (_: IllegalStateException) {
            // Track was released or failed to initialize; skip the sound rather than crash.
        }
    }

    fun release() = track.release()

    private fun buildChime(): ShortArray {
        // Rising C6 – E6 – G6 arpeggio; each note rings out with a soft decay and overlaps the next.
        val notes = doubleArrayOf(1046.50, 1318.51, 1567.98)
        val noteGapMs = 90
        val ringMs = 380
        val noteLen = sampleRate * ringMs / 1000
        val total = sampleRate * (noteGapMs * (notes.size - 1) + ringMs) / 1000
        val mix = DoubleArray(total)
        notes.forEachIndexed { i, freq ->
            val start = sampleRate * noteGapMs * i / 1000
            for (n in 0 until noteLen) {
                val t = n.toDouble() / sampleRate
                val attack = minOf(1.0, n / (sampleRate * 0.005)) // 5 ms fade-in avoids a click
                val envelope = attack * exp(-t * 12.0)
                val tone = sin(2 * PI * freq * t) + 0.3 * sin(4 * PI * freq * t) // bell-like overtone
                mix[start + n] += envelope * tone
            }
        }
        val peak = mix.maxOf { abs(it) }
        return ShortArray(total) { (mix[it] / peak * 0.6 * Short.MAX_VALUE).toInt().toShort() }
    }
}
