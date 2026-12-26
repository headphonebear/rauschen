package de.headphonebear.rauschen

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

enum class NoiseColor { WHITE, PINK, BROWN, BLUE, VIOLET, GREEN, VELVET }

/**
 * Noise generator. Pure maths without any Android class, so it can be measured
 * on a PC. Every colour comes out at about -20 dBFS RMS.
 */
class Noise(sampleRate: Int, var color: NoiseColor) {

    private val left = Channel(sampleRate)
    private val right = Channel(sampleRate)

    /** Fills [out] with interleaved stereo; both channels are independent. */
    fun fill(out: FloatArray) {
        var i = 0
        while (i < out.size - 1) {
            out[i++] = left.next(color).coerceIn(-1.0, 1.0).toFloat()
            out[i++] = right.next(color).coerceIn(-1.0, 1.0).toFloat()
        }
    }

    private class Channel(sampleRate: Int) {
        // xoshiro128**: period 2^128 - 1, so nothing ever repeats
        private var s0 = seed()
        private var s1 = seed()
        private var s2 = seed()
        private var s3 = seed()

        // pink filter
        private var b0 = 0.0
        private var b1 = 0.0
        private var b2 = 0.0
        private var b3 = 0.0
        private var b4 = 0.0
        private var b5 = 0.0
        private var b6 = 0.0

        private var brown = 0.0
        private var lastPink = 0.0
        private var lastWhite = 0.0

        // green: peaking EQ (RBJ), +9 dB at 500 Hz, Q 0.8
        private val e0: Double
        private val e1: Double
        private val e2: Double
        private val f2: Double
        private var x1 = 0.0
        private var x2 = 0.0
        private var y1 = 0.0
        private var y2 = 0.0

        // velvet: 2000 impulses per second, one at a random place per period
        private val period = sampleRate / 2000
        private var tick = 0
        private var hit = 0
        private var sign = 1.0

        init {
            val a = 10.0.pow(9.0 / 40)
            val w = 2 * PI * 500 / sampleRate
            val alpha = sin(w) / (2 * 0.8)
            val norm = 1 + alpha / a
            e0 = (1 + alpha * a) / norm
            e1 = -2 * cos(w) / norm
            e2 = (1 - alpha * a) / norm
            f2 = (1 - alpha / a) / norm
        }

        fun next(color: NoiseColor): Double = when (color) {
            NoiseColor.WHITE -> white() * 0.1
            NoiseColor.PINK -> pink(white()) * 0.0328
            NoiseColor.BROWN -> {
                brown = 0.998 * brown + white() // leaky integrator, corner ~15 Hz
                brown * 0.0063
            }
            NoiseColor.BLUE -> {
                val p = pink(white())
                val d = p - lastPink
                lastPink = p
                d * 0.0551
            }
            NoiseColor.VIOLET -> {
                val w = white()
                val d = w - lastWhite
                lastWhite = w
                d * 0.0707
            }
            NoiseColor.GREEN -> {
                val x = pink(white())
                val y = e0 * x + e1 * x1 + e2 * x2 - e1 * y1 - f2 * y2
                x2 = x1; x1 = x
                y2 = y1; y1 = y
                y * 0.0249
            }
            NoiseColor.VELVET -> velvet() * 0.49
        }

        private fun random(): Int {
            val result = (s1 * 5).rotateLeft(7) * 9
            val t = s1 shl 9
            s2 = s2 xor s0
            s3 = s3 xor s1
            s1 = s1 xor s2
            s0 = s0 xor s3
            s2 = s2 xor t
            s3 = s3.rotateLeft(11)
            return result
        }

        /** Nearly normal, standard deviation 1: the sum of four 16-bit uniforms. */
        private fun white(): Double {
            val u = random()
            val v = random()
            val sum = (u and 0xffff) + (u ushr 16) + (v and 0xffff) + (v ushr 16)
            return (sum - 131070) * 2.6429e-5
        }

        /** Paul Kellet's refined pink filter. */
        private fun pink(w: Double): Double {
            b0 = 0.99886 * b0 + w * 0.0555179
            b1 = 0.99332 * b1 + w * 0.0750759
            b2 = 0.96900 * b2 + w * 0.1538520
            b3 = 0.86650 * b3 + w * 0.3104856
            b4 = 0.55000 * b4 + w * 0.5329522
            b5 = -0.7616 * b5 - w * 0.0168980
            val p = b0 + b1 + b2 + b3 + b4 + b5 + b6 + w * 0.5362
            b6 = w * 0.115926
            return p
        }

        private fun velvet(): Double {
            if (tick == 0) {
                val r = random()
                hit = (r ushr 1) % period
                sign = if (r and 1 == 0) 1.0 else -1.0
            }
            val v = if (tick == hit) sign else 0.0
            if (++tick >= period) tick = 0
            return v
        }

        private fun seed(): Int = Random.nextInt().let { if (it == 0) 1 else it }
    }
}
