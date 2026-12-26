package de.headphonebear.rauschen

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Turns sound into the curve: [columns] levels, evenly spread over the octaves
 * from [LOW] to [HIGH]. Pure maths without any Android class, and update()
 * allocates nothing, so it can run for every frame on the screen.
 */
class Spectrum(rate: Int, val columns: Int) {

    /** Interleaved stereo to analyse, to be filled before update(). */
    val input = FloatArray(SIZE * 2)

    /** The curve in dB per bin. */
    val db = FloatArray(columns) { FLOOR }

    private val magnitude = FloatArray(columns)
    private val re = FloatArray(SIZE)
    private val im = FloatArray(SIZE)
    private val power = FloatArray(SIZE / 2)
    private val window = FloatArray(SIZE) { (0.5 - 0.5 * cos(2 * PI * it / SIZE)).toFloat() }
    private val scale = 1f / (2 * SIZE * window.sumOf { it.toDouble() * it }.toFloat())
    private val cosine = FloatArray(SIZE / 2) { cos(2 * PI * it / SIZE).toFloat() }
    private val sine = FloatArray(SIZE / 2) { -sin(2 * PI * it / SIZE).toFloat() }
    private val reversed = IntArray(SIZE) { Integer.reverse(it) ushr (32 - BITS) }

    /** Column i covers the bins from edge i to edge i + 1. */
    private val edges = FloatArray(columns + 1) { (frequency(it - 0.5) * SIZE / rate).toFloat() }

    fun frequency(column: Double): Double = LOW * (HIGH / LOW).pow(column / (columns - 1))

    /** [keep] is how much of the previous curve stays: 0 = none, 1 = all. */
    fun update(keep: Float) {
        for (i in 0 until SIZE) {
            // Left as the real and right as the imaginary part: one
            // transform does both channels.
            re[reversed[i]] = input[2 * i] * window[i]
            im[reversed[i]] = input[2 * i + 1] * window[i]
        }
        transform()
        for (k in 1 until SIZE / 2) {
            val m = SIZE - k
            // Mean power of left and right.
            power[k] = (re[k] * re[k] + im[k] * im[k] + re[m] * re[m] + im[m] * im[m]) * scale / 2
        }
        for (c in 0 until columns) {
            val now = sqrt(mean(edges[c], edges[c + 1]))
            magnitude[c] = keep * magnitude[c] + (1 - keep) * now
            db[c] = maxOf(FLOOR, 20 * log10(magnitude[c] + 1e-12f))
        }
    }

    /** Mean power between two bin positions, which need not be whole numbers. */
    private fun mean(from: Float, to: Float): Float {
        if (to - from < 1f) { // low tones: several columns share one bin
            val x = (from + to) / 2
            val k = x.toInt()
            return power[k] + (power[k + 1] - power[k]) * (x - k)
        }
        var sum = 0f
        val last = minOf(to.toInt(), power.size - 1)
        for (k in from.toInt()..last) sum += power[k]
        return sum / (last - from.toInt() + 1)
    }

    private fun transform() {
        var length = 2
        while (length <= SIZE) {
            val half = length / 2
            val stride = SIZE / length
            var start = 0
            while (start < SIZE) {
                for (k in 0 until half) {
                    val c = cosine[k * stride]
                    val s = sine[k * stride]
                    val a = start + k
                    val b = a + half
                    val x = re[b] * c - im[b] * s
                    val y = re[b] * s + im[b] * c
                    re[b] = re[a] - x
                    im[b] = im[a] - y
                    re[a] += x
                    im[a] += y
                }
                start += length
            }
            length *= 2
        }
    }

    companion object {
        const val LOW = 20.0
        const val HIGH = 20000.0
        const val FLOOR = -140f
        private const val BITS = 13
        const val SIZE = 1 shl BITS // 0.17 s at 48 kHz
    }
}
