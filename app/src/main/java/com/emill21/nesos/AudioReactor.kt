package com.emill21.nesos

import android.media.audiofx.Visualizer
import android.os.SystemClock
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/**
 * Listens to what the phone is playing (only loudness per frequency band, nothing is
 * recorded or stored) so the island's waveform can move with the music.
 */
class AudioReactor {

    companion object {
        const val BANDS = 6
    }

    /** 0..1 per band, low to high frequencies. Written on a background thread. */
    val levels = FloatArray(BANDS)
    @Volatile
    private var lastSoundAt = 0L
    private val peaks = FloatArray(BANDS) { 1f }
    private var viz: Visualizer? = null

    val running: Boolean get() = viz != null

    /** True while real audio data is arriving. */
    fun isLive(): Boolean = viz != null && SystemClock.uptimeMillis() - lastSoundAt < 1500

    fun start(): Boolean {
        if (viz != null) return true
        return try {
            val v = Visualizer(0)
            v.enabled = false
            val range = Visualizer.getCaptureSizeRange()
            v.captureSize = min(max(512, range[0]), range[1])
            v.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                override fun onWaveFormDataCapture(visualizer: Visualizer?, waveform: ByteArray?, samplingRate: Int) {}
                override fun onFftDataCapture(visualizer: Visualizer?, fft: ByteArray?, samplingRate: Int) {
                    if (fft != null) process(fft)
                }
            }, Visualizer.getMaxCaptureRate(), false, true)
            v.enabled = true
            viz = v
            true
        } catch (_: Throwable) {
            stop()
            false
        }
    }

    fun stop() {
        viz?.let { v ->
            runCatching { v.enabled = false }
            runCatching { v.release() }
        }
        viz = null
        levels.fill(0f)
    }

    private fun process(fft: ByteArray) {
        val bins = fft.size / 2
        if (bins < 8) return
        // Roughly log-spaced bands: bass, low-mid, mid, upper-mid, presence, air.
        val edges = intArrayOf(1, 3, 6, 12, 24, 48, bins)
        var total = 0f
        for (b in 0 until BANDS) {
            val lo = min(edges[b], bins - 1)
            val hi = max(lo + 1, min(edges[b + 1], bins))
            var sum = 0f
            for (k in lo until hi) {
                val re = fft[2 * k].toFloat()
                val im = fft[2 * k + 1].toFloat()
                sum += hypot(re, im)
            }
            val avg = sum / (hi - lo)
            val v = ln(1f + avg)
            total += avg
            // Automatic gain per band so quiet and loud songs both move nicely.
            peaks[b] = max(peaks[b] * 0.996f, v)
            levels[b] = if (peaks[b] > 0.05f) (v / peaks[b]).coerceIn(0f, 1f) else 0f
        }
        if (total > 2f) lastSoundAt = SystemClock.uptimeMillis()
    }
}
