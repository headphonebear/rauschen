package de.headphonebear.rauschen

/**
 * Lets the screen look at the sound without disturbing it. The audio thread
 * drops a copy of every block here and never waits for anybody. A reader that
 * is slow or absent only affects the picture.
 */
class Scope(private val rate: Int) {

    private val ring = FloatArray(FRAMES * 2)
    @Volatile private var written = 0L // frames, ever
    @Volatile private var begin = 0L // where the current playback started
    @Volatile private var stamp = 0L // when the last block came in
    @Volatile private var latency = 0

    /** Audio thread: a new playback starts, with [buffer] frames of reserve. */
    fun begin(buffer: Int) {
        latency = minOf(buffer, FRAMES / 2)
        begin = written
    }

    /** Audio thread: these samples have just been handed to Android. */
    fun push(block: FloatArray, now: Long = System.nanoTime()) {
        val at = ((written % FRAMES) * 2).toInt()
        val first = minOf(block.size, ring.size - at)
        block.copyInto(ring, at, 0, first)
        block.copyInto(ring, 0, first, block.size)
        stamp = now
        written += block.size / 2
    }

    /**
     * Screen: fills [out] with the interleaved stereo that is being heard right
     * now. That is older than the newest block, because the buffer is played
     * first. Returns false once everything has been played.
     */
    fun read(out: FloatArray, now: Long = System.nanoTime()): Boolean {
        val end = written
        // Limited to 10 s: all is played by then, and days would overflow.
        val since = (now - stamp).coerceIn(0, 10_000_000_000) * rate / 1_000_000_000
        val from = maxOf(begin, end - latency + since) - out.size / 2
        for (i in 0 until out.size / 2) {
            val frame = from + i
            val known = frame in 0 until end
            val at = if (known) ((frame % FRAMES) * 2).toInt() else 0
            out[2 * i] = if (known) ring[at] else 0f
            out[2 * i + 1] = if (known) ring[at + 1] else 0f
        }
        return end > 0 && from < end
    }

    companion object {
        private const val FRAMES = 1 shl 16 // 1.4 s at 48 kHz
    }
}
