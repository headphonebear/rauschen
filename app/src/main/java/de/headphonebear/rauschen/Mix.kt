package de.headphonebear.rauschen

/**
 * How far each fader is up, from 0 to 1. A mix never changes, so the screen and
 * the audio thread can share it. At least one colour is always audible: silence
 * is what the stop button is for.
 */
class Mix private constructor(private val levels: FloatArray) {

    private val total = levels.sumOf { it.toDouble() * it }

    operator fun get(color: NoiseColor): Float = levels[color.ordinal]

    /**
     * This colour's part of the total power. All shares add up to 1, so a mix is
     * as loud as a single colour, and the faders only set the proportions.
     * The square makes the lower end of a fader fine: 0.1 is 20 dB below 1.
     */
    fun share(color: NoiseColor): Double = this[color].toDouble().let { it * it } / total

    /** The audible colours, strongest first. */
    val colors: List<NoiseColor> = NoiseColor.entries.filter { this[it] > 0 }.sortedByDescending { this[it] }

    /** The same mix with one fader moved. */
    fun with(color: NoiseColor, level: Float): Mix {
        val moved = levels.copyOf()
        moved[color.ordinal] = if (level < OFF) 0f else minOf(level, 1f)
        if (moved.all { it == 0f }) moved[color.ordinal] = LOWEST
        return Mix(moved)
    }

    override fun toString() = colors.joinToString(" ") { "${it.name}:${this[it]}" }

    companion object {
        private const val OFF = 0.03f // so that a fader is easy to close
        private const val LOWEST = 0.05f
        private const val ALONE = 0.8f // leaves room to go up as well

        /** One colour alone. */
        fun only(color: NoiseColor) = Mix(FloatArray(NoiseColor.entries.size).also { it[color.ordinal] = ALONE })

        /** Reads what toString() wrote; null if there is nothing usable in it. */
        fun parse(text: String?): Mix? {
            val levels = FloatArray(NoiseColor.entries.size)
            for (part in text.orEmpty().split(" ")) {
                val color = NoiseColor.entries.find { it.name == part.substringBefore(":") } ?: continue
                val level = part.substringAfter(":", "").toFloatOrNull() ?: continue
                if (level >= OFF && level <= 1f) levels[color.ordinal] = level
            }
            return if (levels.any { it > 0 }) Mix(levels) else null
        }
    }
}
