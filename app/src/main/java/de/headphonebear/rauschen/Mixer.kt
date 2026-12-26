package de.headphonebear.rauschen

import kotlin.math.exp
import kotlin.math.sqrt

/**
 * Blends the colours. Each one has its own generator and its own share of the
 * total power. Independent noises add up in power, so as long as the shares add
 * up to 1, the loudness stays the same. Every change glides: all shares move
 * the same fraction of their way, which keeps that sum at any moment, even if
 * the target changes halfway.
 */
class Mixer(private val sampleRate: Int, start: Mix) {

    private class Voice(sampleRate: Int, val color: NoiseColor) {
        val noise = Noise(sampleRate, color)
        var share = 0.0
    }

    private val voices = NoiseColor.entries.map { color ->
        Voice(sampleRate, color).also { it.share = start.share(color) }
    }
    private var scratch = FloatArray(0)

    /** Fills [out] with interleaved stereo, gliding towards [target]. */
    fun fill(out: FloatArray, target: Mix) {
        if (scratch.size != out.size) scratch = FloatArray(out.size)
        out.fill(0f)
        val frames = out.size / 2
        val part = 1 - exp(-frames / (GLIDE_SECONDS * sampleRate))
        for (voice in voices) {
            val goal = target.share(voice.color)
            val from = voice.share
            if (from == 0.0 && goal == 0.0) continue // silent colours cost nothing
            var to = from + (goal - from) * part
            if (goal == 0.0 && to < INAUDIBLE) to = 0.0
            voice.share = to
            voice.noise.fill(scratch)
            val a = sqrt(from)
            val slope = (sqrt(to) - a) / frames
            for (n in 0 until frames) {
                val gain = (a + slope * n).toFloat()
                out[2 * n] += scratch[2 * n] * gain
                out[2 * n + 1] += scratch[2 * n + 1] * gain
            }
        }
    }

    companion object {
        /** After this time two thirds of a change are done, after three times all of it. */
        private const val GLIDE_SECONDS = 0.3
        private const val INAUDIBLE = 1e-7 // 70 dB below the rest
    }
}
