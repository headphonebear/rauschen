package de.headphonebear.rauschen

import android.content.Context
import android.graphics.Color
import kotlin.math.roundToInt

/** How a colour is presented. The generator itself knows nothing about names. */
class Look(val color: NoiseColor, val name: Int, val short: Int, val text: Int, val tint: Int) {
    companion object {
        /** In the order shown on screen. */
        val all = listOf(
            Look(NoiseColor.PINK, R.string.pink, R.string.pink_short, R.string.pink_text, 0xFFF4A3C0.toInt()),
            Look(NoiseColor.BROWN, R.string.brown, R.string.brown_short, R.string.brown_text, 0xFFB07D58.toInt()),
            Look(NoiseColor.WHITE, R.string.white, R.string.white_short, R.string.white_text, 0xFFF2F2F2.toInt()),
            Look(NoiseColor.GREEN, R.string.green, R.string.green_short, R.string.green_text, 0xFF8FCF8A.toInt()),
            Look(NoiseColor.BLUE, R.string.blue, R.string.blue_short, R.string.blue_text, 0xFF6FA8FF.toInt()),
            Look(NoiseColor.VIOLET, R.string.violet, R.string.violet_short, R.string.violet_text, 0xFFB48CFF.toInt()),
            Look(NoiseColor.VELVET, R.string.velvet, R.string.velvet_short, R.string.velvet_text, 0xFFE0657F.toInt()),
        )

        fun of(color: NoiseColor) = all.first { it.color == color }

        /** "Brown", "Brown + Pink" or "Brown + Pink + 2 more", strongest first. */
        fun title(context: Context, mix: Mix): String {
            val names = mix.colors.map { context.getString(of(it).name) }
            if (names.size <= 3) return names.joinToString(" + ")
            return context.getString(R.string.more, names[0], names[1], names.size - 2)
        }

        fun text(context: Context, mix: Mix): String =
            context.getString(if (mix.colors.size == 1) of(mix.colors[0]).text else R.string.mix_text)

        /** The colour of the mix, blended like the sound. */
        fun tint(mix: Mix): Int {
            fun part(pick: (Int) -> Int) = all.sumOf { pick(it.tint) * mix.share(it.color) }.roundToInt()
            return Color.rgb(part(Color::red), part(Color::green), part(Color::blue))
        }
    }
}
