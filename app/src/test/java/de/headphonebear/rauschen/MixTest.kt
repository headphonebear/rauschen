package de.headphonebear.rauschen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MixTest {
    private val brown = Mix.only(NoiseColor.BROWN)

    @Test fun sharesAddUpToOne() {
        val mix = brown.with(NoiseColor.PINK, 0.3f).with(NoiseColor.VIOLET, 1f).with(NoiseColor.VELVET, 0.07f)
        assertEquals(1.0, NoiseColor.entries.sumOf { mix.share(it) }, 1e-9)
        assertEquals(listOf(NoiseColor.VIOLET, NoiseColor.BROWN, NoiseColor.PINK, NoiseColor.VELVET), mix.colors)
    }

    @Test fun fadersCloseButNeverAllOfThem() {
        val both = brown.with(NoiseColor.GREEN, 0.5f)
        assertEquals(listOf(NoiseColor.GREEN), both.with(NoiseColor.BROWN, 0.01f).colors)
        val last = brown.with(NoiseColor.BROWN, 0f)
        assertEquals(listOf(NoiseColor.BROWN), last.colors)
        assertEquals(1.0, last.share(NoiseColor.BROWN), 1e-9)
    }

    @Test fun surviveBeingStored() {
        val mix = brown.with(NoiseColor.PINK, 0.12345f).with(NoiseColor.BLUE, 1f)
        val back = Mix.parse(mix.toString())!!
        for (c in NoiseColor.entries) assertEquals(mix[c], back[c], 0f)
    }

    @Test fun nonsenseIsIgnored() {
        for (text in listOf(null, "", "BROWN", "BROWN:", "BROWN:x", "MAUVE:0.5", "BROWN:0", "BROWN:NaN", "BROWN:7", ":::")) {
            assertNull("$text", Mix.parse(text))
        }
        assertEquals(listOf(NoiseColor.PINK), Mix.parse("MAUVE:0.5 PINK:0.4 BROWN:NaN")!!.colors)
    }
}
