package de.headphonebear.rauschen

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MixerTest {
    private val rate = 48000
    private val block = FloatArray(2048 * 2)

    private fun rms(samples: FloatArray) = sqrt(samples.sumOf { it.toDouble() * it } / samples.size)

    /** The level must neither dip nor jump while one colour becomes another. */
    @Test fun crossfadeKeepsTheLevel() {
        val mixer = Mixer(rate, Mix.only(NoiseColor.WHITE))
        repeat(50) { mixer.fill(block, Mix.only(NoiseColor.WHITE)) }
        val levels = (0 until 40).map { // 1.7 s, the fade takes 1 s
            mixer.fill(block, Mix.only(NoiseColor.VIOLET))
            20 * log10(rms(block) / 0.1)
        }
        println("dB during the fade: " + levels.joinToString(" ") { "%.1f".format(it) })
        for (l in levels) assertEquals(0.0, l, 0.8)
    }

    /** Switching must not click: no step larger than the noise makes anyway. */
    @Test fun changingColourDoesNotClick() {
        fun biggestStep(change: Boolean): Double {
            val mixer = Mixer(rate, Mix.only(NoiseColor.BROWN))
            var last = 0f
            var biggest = 0.0
            for (i in 0 until 1500) {
                val target = Mix.only(if (change && (i / 7) % 2 == 1) NoiseColor.PINK else NoiseColor.BROWN)
                mixer.fill(block, target)
                for (n in block.indices step 2) {
                    if (n > 0 || i > 0) biggest = maxOf(biggest, abs(block[n] - last).toDouble())
                    last = block[n]
                }
            }
            return biggest
        }
        val pinkAlone = Mixer(rate, Mix.only(NoiseColor.PINK)).let { m ->
            var last = 0f; var b = 0.0
            repeat(1500) { m.fill(block, Mix.only(NoiseColor.PINK)); for (n in block.indices step 2) { b = maxOf(b, abs(block[n] - last).toDouble()); last = block[n] } }
            b
        }
        val switching = biggestStep(change = true)
        println("biggest step: brown %.3f, pink %.3f, switching %.3f".format(biggestStep(false), pinkAlone, switching))
        assertTrue("$switching", switching < pinkAlone * 1.15)
    }

    /** Racing through all colours must never overdrive the output. */
    @Test fun racingThroughTheColoursStaysInRange() {
        val mixer = Mixer(rate, Mix.only(NoiseColor.BROWN))
        var peak = 0f
        for (i in 0 until 3000) {
            mixer.fill(block, Mix.only(NoiseColor.entries[(i / 3) % NoiseColor.entries.size]))
            for (x in block) peak = maxOf(peak, abs(x))
        }
        println("peak while racing: %.3f".format(peak))
        assertTrue("$peak", peak < 0.95f)
    }

    /** After the fade only the new colour is left. */
    @Test fun fadeEndsCompletely() {
        val mixer = Mixer(rate, Mix.only(NoiseColor.WHITE))
        repeat(150) { mixer.fill(block, Mix.only(NoiseColor.VELVET)) }
        mixer.fill(block, Mix.only(NoiseColor.VELVET))
        assertTrue("velvet alone is mostly exact silence", block.count { it == 0f } > block.size * 0.9)
    }

    /**
     * A finger racing over the faders must not change the loudness. Brown surges
     * by itself, so that is the yardstick, and not a perfectly flat level.
     */
    @Test fun movingFadersKeepsTheLevel() {
        val random = kotlin.random.Random(1)
        var peak = 0f
        fun levels(next: () -> Mix): List<Double> {
            val mixer = Mixer(rate, next())
            return (0 until 3000).map {
                mixer.fill(block, next())
                for (x in block) peak = maxOf(peak, abs(x))
                20 * log10(rms(block) / 0.1)
            }
        }
        fun mean(db: List<Double>) = 10 * log10(db.map { Math.pow(10.0, it / 10) }.average())
        val brown = Mix.only(NoiseColor.BROWN)
        val still = levels { brown }
        var mix = brown
        val racing = levels { mix = mix.with(NoiseColor.entries.random(random), random.nextFloat()); mix }
        println("level in dB: brown alone %.2f to %.2f, mean %.2f; faders racing %.2f to %.2f, mean %.2f; peak %.3f".format(
            still.min(), still.max(), mean(still), racing.min(), racing.max(), mean(racing), peak))
        assertEquals(0.0, mean(racing), 0.15)
        assertTrue(racing.max() < still.max() + 0.5 && racing.min() > still.min() - 0.5)
        assertTrue("$peak", peak < 0.95f)
    }

    /** A mix must contain exactly the shares that the faders promise. */
    @Test fun mixIsTheSumOfItsColours() {
        val mix = Mix.only(NoiseColor.BROWN).with(NoiseColor.WHITE, 0.4f)
        assertEquals(0.2, mix.share(NoiseColor.WHITE), 1e-6)
        fun curve(m: Mix): FloatArray {
            val mixer = Mixer(rate, m)
            val spectrum = Spectrum(rate, 200)
            repeat(400) { mixer.fill(spectrum.input, m); spectrum.update(0.99f) }
            return spectrum.db
        }
        val brown = curve(Mix.only(NoiseColor.BROWN))
        val white = curve(Mix.only(NoiseColor.WHITE))
        val both = curve(mix)
        for (c in 40..190 step 10) {
            val expected = 10 * log10(0.8 * Math.pow(10.0, brown[c] / 10.0) + 0.2 * Math.pow(10.0, white[c] / 10.0))
            assertEquals("column $c", expected, both[c].toDouble(), 1.2)
        }
    }

    @Test fun speedWithAllColours() {
        var mix = Mix.only(NoiseColor.BROWN)
        for (c in NoiseColor.entries) mix = mix.with(c, 0.5f)
        val mixer = Mixer(rate, mix)
        repeat(300) { mixer.fill(block, mix) }
        val t = System.nanoTime()
        repeat(600) { mixer.fill(block, mix) }
        println("all seven colours: %.0f times faster than needed on this computer".format(600 * 2048.0 / rate / ((System.nanoTime() - t) / 1e9)))
    }
}
