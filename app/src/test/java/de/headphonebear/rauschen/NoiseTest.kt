package de.headphonebear.rauschen

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Level, peak and slope of every colour, measured on the finished samples. */
class NoiseTest {
    private val rate = 48000
    private val size = 1 shl 15

    private class Result(val rms: Double, val peak: Double, val db: (Int) -> Double, val sameSides: Double)

    private fun measure(color: NoiseColor): Result {
        val noise = Noise(rate, color)
        val block = FloatArray(size * 2)
        repeat(10) { noise.fill(block) }
        val power = DoubleArray(size / 2)
        var squares = 0.0
        var cross = 0.0
        var peak = 0.0
        val rounds = 40
        repeat(rounds) {
            noise.fill(block)
            val re = DoubleArray(size) { block[2 * it] * (0.5 - 0.5 * cos(2 * PI * it / size)) }
            val im = DoubleArray(size)
            for (i in 0 until size) {
                val l = block[2 * i].toDouble()
                squares += l * l
                cross += l * block[2 * i + 1]
                peak = maxOf(peak, abs(l))
            }
            fft(re, im)
            for (i in power.indices) power[i] += re[i] * re[i] + im[i] * im[i]
        }
        fun density(f: Int): Double {
            val lo = (f / sqrt(2.0) * size / rate).toInt()
            val hi = (f * sqrt(2.0) * size / rate).toInt()
            return (lo until hi).sumOf { power[it] } / (hi - lo)
        }
        return Result(
            sqrt(squares / (rounds * size)), peak,
            { 10 * log10(density(it) / density(1000)) }, cross / squares
        )
    }

    private fun fft(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) {
                re[i] = re[j].also { re[j] = re[i] }
                im[i] = im[j].also { im[j] = im[i] }
            }
        }
        var len = 2
        while (len <= n) {
            val half = len / 2
            for (k in 0 until half) {
                val wr = cos(-2 * PI * k / len)
                val wi = sin(-2 * PI * k / len)
                var i = k
                while (i < n) {
                    val vr = re[i + half] * wr - im[i + half] * wi
                    val vi = re[i + half] * wi + im[i + half] * wr
                    re[i + half] = re[i] - vr; im[i + half] = im[i] - vi
                    re[i] += vr; im[i] += vi
                    i += len
                }
            }
            len *= 2
        }
    }

    @Test fun levels() {
        for (color in NoiseColor.entries) {
            val r = measure(color)
            println("%-7s rms %.4f peak %.3f left/right %.3f  dB vs 1k: %s".format(
                color, r.rms, r.peak, r.sameSides,
                listOf(63, 125, 250, 500, 1000, 2000, 4000, 8000).joinToString(" ") { "%.1f".format(r.db(it)) }))
            assertEquals("$color level", 0.1, r.rms, 0.005)
            assertTrue("$color peak ${r.peak}", r.peak < 0.8)
            assertEquals("$color sides must differ", 0.0, r.sameSides, 0.05)
        }
    }

    @Test fun slopes() {
        val slopes = mapOf(
            NoiseColor.WHITE to 0.0, NoiseColor.VELVET to 0.0, NoiseColor.PINK to -3.01,
            NoiseColor.BROWN to -6.02, NoiseColor.BLUE to 3.01, NoiseColor.VIOLET to 6.02
        )
        for ((color, slope) in slopes) {
            val r = measure(color)
            for (f in listOf(125, 250, 500, 2000, 4000)) {
                assertEquals("$color at $f Hz", slope * log2(f / 1000.0), r.db(f), 0.7)
            }
        }
    }

    @Test fun greenHasItsHumpAt500Hz() {
        val r = measure(NoiseColor.GREEN)
        assertEquals(7.0, r.db(500), 0.7) // our own tuning, please keep it
        assertTrue(r.db(500) > r.db(250))
    }
}
