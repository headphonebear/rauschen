package de.headphonebear.rauschen

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Process
import android.util.Log

/**
 * Owns the one audio thread. start() and stop() may be called in any order and
 * as often as you like: there is never more than one thread filling a track.
 */
class Engine(private val onError: (String) -> Unit) {

    /** May be changed at any time; the sound glides after it. */
    @Volatile var mix = Mix.only(NoiseColor.BROWN)

    /** What the screen may look at. */
    val scope = Scope(RATE)

    @Volatile private var wanted = false
    private var thread: Thread? = null

    /** Gaps in the sound, counted by Android itself. */
    @Volatile var underruns = 0
        private set

    @Synchronized fun start() {
        wanted = true
        if (thread == null) {
            underruns = 0
            thread = Thread(::run, "noise").also { it.start() }
        }
    }

    /** Fades out, then the thread ends by itself. */
    @Synchronized fun stop() {
        wanted = false
    }

    /** True once the thread may end; checked under the same lock as start(). */
    @Synchronized private fun finish(force: Boolean): Boolean {
        if (wanted && !force) return false
        wanted = false
        thread = null
        return true
    }

    private fun run() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        val mixer = Mixer(RATE, mix)
        val block = FloatArray(BLOCK_FRAMES * 2)
        var gain = 0f
        var earlier = 0 // underruns of tracks that had to be replaced
        var track: AudioTrack? = null
        try {
            track = open()
            while (true) {
                if (!wanted && gain <= 0f && finish(force = false)) break
                mixer.fill(block, mix)
                val step = if (wanted) FADE_IN_STEP else -FADE_OUT_STEP
                for (i in block.indices step 2) {
                    gain = (gain + step).coerceIn(0f, 1f)
                    block[i] *= gain * gain
                    block[i + 1] *= gain * gain
                }
                // Blocks until there is room, which is what sets the pace.
                val n = track!!.write(block, 0, block.size, AudioTrack.WRITE_BLOCKING)
                if (n == AudioTrack.ERROR_DEAD_OBJECT) {
                    // The output went away, e.g. headphones changed: open a new one.
                    Log.w(TAG, "audio output lost, reopening")
                    earlier = underruns
                    track.release()
                    track = open()
                } else if (n < 0) {
                    error("write: $n")
                } else {
                    scope.push(block)
                    underruns = earlier + track.underrunCount
                }
            }
            track?.stop() // plays out what is still buffered
        } catch (e: Exception) {
            Log.e(TAG, "audio thread failed", e)
            finish(force = true)
            onError(e.message ?: e.javaClass.simpleName)
        } finally {
            track?.release()
        }
    }

    private fun open(): AudioTrack {
        val min = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT)
        check(min > 0) { "getMinBufferSize: $min" }
        val track = AudioTrack.Builder()
            .setAudioAttributes(ATTRIBUTES)
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            // Noise has no latency to care about, so take half a second of reserve.
            .setBufferSizeInBytes(maxOf(min, RATE / 2 * 2 * Float.SIZE_BYTES))
            .build()
        check(track.state == AudioTrack.STATE_INITIALIZED) { "AudioTrack state ${track.state}" }
        track.play()
        scope.begin(track.bufferSizeInFrames)
        Log.i(TAG, "opened: ${track.bufferSizeInFrames} frames buffer at $RATE Hz")
        return track
    }

    companion object {
        private const val TAG = "Rauschen"
        const val RATE = 48000
        private const val BLOCK_FRAMES = 2048
        private const val FADE_IN_STEP = 1f / (3 * RATE)
        private const val FADE_OUT_STEP = 1f / (RATE / 2)

        val ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
    }
}
