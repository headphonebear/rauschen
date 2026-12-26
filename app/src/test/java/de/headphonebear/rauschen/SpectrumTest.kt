package de.headphonebear.rauschen

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.roundToInt
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpectrumTest {
    private val rate = 48000
    private val columns = 200

    private fun Spectrum.column(hertz: Double) =
        ((columns - 1) * log2(hertz / Spectrum.LOW) / log2(Spectrum.HIGH / Spectrum.LOW)).roundToInt()

    /** The curve on screen must show the slope that the noise really has. */
    @Test fun curveShowsTheRightSlope() {
        val slopes = mapOf(
            NoiseColor.WHITE to 0.0, NoiseColor.VELVET to 0.0, NoiseColor.PINK to -3.01,
            NoiseColor.BROWN to -6.02, NoiseColor.BLUE to 3.01, NoiseColor.VIOLET to 6.02
        )
        for ((color, slope) in slopes) {
            val noise = Noise(rate, color)
            val spectrum = Spectrum(rate, columns)
            repeat(400) { noise.fill(spectrum.input); spectrum.update(0.99f) }
            fun level(hertz: Double) = spectrum.column(hertz).let { c -> (c - 4..c + 4).map { spectrum.db[it] }.average() }
            println("%-7s %s".format(color, listOf(30, 60, 125, 250, 500, 1000, 2000, 4000, 8000, 16000).joinToString(" ") { "%.0f".format(level(it.toDouble())) }))
            for (f in listOf(125.0, 250.0, 500.0, 2000.0, 4000.0)) {
                assertEquals("$color at $f Hz", slope * log2(f / 1000), level(f) - level(1000.0), 1.0)
            }
        }
    }

    /** A pure tone must stand exactly where its frequency is, on both sides. */
    @Test fun toneStandsInTheRightPlace() {
        for (side in 0..1) for (hertz in listOf(50.0, 440.0, 1000.0, 10000.0)) {
            val spectrum = Spectrum(rate, columns)
            for (i in 0 until Spectrum.SIZE) spectrum.input[2 * i + side] = (0.1 * sin(2 * PI * hertz * i / rate)).toFloat()
            spectrum.update(0f)
            val top = spectrum.db.indices.maxByOrNull { spectrum.db[it] }!!
            assertTrue("$hertz Hz at column $top, not ${spectrum.column(hertz)}", abs(top - spectrum.column(hertz)) <= 2)
        }
    }

    @Test fun curveSinksInSilence() {
        val spectrum = Spectrum(rate, columns)
        Noise(rate, NoiseColor.BROWN).fill(spectrum.input)
        spectrum.update(0f)
        spectrum.input.fill(0f)
        var steps = 0
        while (spectrum.db.any { it > -118 }) { spectrum.update(0.85f); steps++ }
        println("sinks in $steps steps")
        assertTrue("$steps", steps in 20..120)
    }

    @Test fun speed() {
        val spectrum = Spectrum(rate, columns)
        Noise(rate, NoiseColor.PINK).fill(spectrum.input)
        repeat(500) { spectrum.update(0.85f) }
        val t = System.nanoTime()
        repeat(500) { spectrum.update(0.85f) }
        println("one curve takes %.3f ms on this computer".format((System.nanoTime() - t) / 500e6))
    }

    /** The screen shows what is heard now, not what was just generated. */
    @Test fun scopeFollowsTheEar() {
        val scope = Scope(rate)
        val out = FloatArray(200)
        val block = FloatArray(4096)
        fun ms(n: Int) = n * 1_000_000L
        var next = 0
        fun push(at: Long) { for (i in 0 until 2048) { block[2 * i] = (next + i).toFloat(); block[2 * i + 1] = -(next + i).toFloat() }; next += 2048; scope.push(block, at) }

        assertFalse("nothing yet", scope.read(out, 0))
        scope.begin(24000)
        repeat(12) { push(ms(100)) } // the buffer fills at once: 24576 frames
        scope.read(out, ms(100))
        assertEquals(575f, out[198]) // 24576 - 24000 - 1: the first of the sound
        assertEquals(-575f, out[199])
        scope.read(out, ms(110)) // 10 ms later = 480 frames
        assertEquals(1055f, out[198])
        repeat(100) { push(ms(200)) } // far beyond the ring's end
        scope.read(out, ms(200))
        assertEquals((112 * 2048 - 24000 - 1).toFloat(), out[198])
        assertTrue(scope.read(out, ms(690))) // the last bit of the buffer
        assertFalse(scope.read(out, ms(800))) // all played
        assertTrue(out.all { it == 0f })
        for (days in listOf(1L, 3L, 30L, 400L)) { // phones run for a long time
            assertFalse("$days days", scope.read(out, days * 86_400_000_000_000))
            assertFalse("fresh app, $days days", Scope(rate).read(out, days * 86_400_000_000_000))
        }
        // A new playback must not show the end of the old one again.
        scope.begin(24000)
        push(ms(5000))
        scope.read(out, ms(5000))
        assertTrue(out[198] >= 112 * 2048 - 1)
    }
}
