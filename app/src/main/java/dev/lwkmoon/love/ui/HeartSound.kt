package dev.lwkmoon.love.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.*

/** A soft heartbeat for the thumb kiss, in time with the vibration, for phones whose motor can't be felt. Follows the media volume. */
class HeartSound {
    private val track = runCatching {
        val w = wave()
        AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(w.size * 2).build().apply { write(w, 0, w.size) }
    }.getOrNull()

    /** A missing sound must never break the kiss. */
    fun play() { runCatching { track?.run { if (playState == AudioTrack.PLAYSTATE_PLAYING) stop(); reloadStaticData(); play() } } }
    fun release() { runCatching { track?.release() } }

    companion object {
        const val RATE = 22_050
        /** When the second beat starts, the same as in [Haptics.beat]. */
        const val DUB = .38

        fun wave(): ShortArray {
            val out = DoubleArray((RATE * .85).toInt())
            // Small speakers can't play a real 60 Hz thump, so the overtones carry it
            fun thump(at: Double, pitch: Double, power: Double, fade: Double) {
                var phase = 0.0
                for (i in (at * RATE).toInt() until out.size) {
                    val t = i / RATE.toDouble() - at
                    phase += 2 * PI * pitch * (1 + .6 * exp(-t / .03)) / RATE
                    val shape = (1 - exp(-t / .006)) * exp(-t / fade)
                    out[i] += power * shape * (sin(phase) + .55 * sin(2 * phase) * exp(-t / .09) + .35 * sin(3 * phase) * exp(-t / .06))
                }
            }
            thump(0.0, 62.0, 1.0, .095); thump(DUB, 74.0, .72, .075)
            val top = out.maxOf { abs(it) }; val end = (RATE * .04).toInt()
            return ShortArray(out.size) { (out[it] / top * .85 * min(1.0, (out.size - 1 - it) / end.toDouble()) * Short.MAX_VALUE).roundToInt().toShort() }
        }

        private fun prefs(c: Context) = c.getSharedPreferences("feel", Context.MODE_PRIVATE)
        fun on(c: Context) = prefs(c).getBoolean("sound", true)
        fun set(c: Context, on: Boolean) = prefs(c).edit().putBoolean("sound", on).apply()
    }
}
