package de.headphonebear.rauschen

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock

/**
 * Keeps the noise alive while the screen is off. As a foreground service of
 * type mediaPlayback, Android treats it like any music player.
 */
class NoiseService : Service() {

    enum class State { IDLE, PLAYING, WAITING }

    private lateinit var audio: AudioManager
    private lateinit var session: MediaSession
    private lateinit var wakeLock: PowerManager.WakeLock

    private val focus: AudioFocusRequest by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(Engine.ATTRIBUTES)
            .setOnAudioFocusChangeListener({ change ->
                when (change) {
                    AudioManager.AUDIOFOCUS_GAIN -> if (state == State.WAITING) resume()
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> if (state == State.PLAYING) pause()
                    AudioManager.AUDIOFOCUS_LOSS -> end()
                }
            }, main)
            .build()
    }

    /** Headphones gone: stop instead of filling the bedroom from the speaker. */
    private val unplugged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = end()
    }

    override fun onCreate() {
        super.onCreate()
        running = this
        audio = getSystemService(AudioManager::class.java)
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "rauschen:play")
        wakeLock.setReferenceCounted(false)
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.channel), NotificationManager.IMPORTANCE_LOW)
        )
        session = MediaSession(this, "rauschen").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPause() = end()
                override fun onStop() = end()
            }, main)
            isActive = true
        }
        registerReceiver(unplugged, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            end()
        } else {
            begin()
        }
        return START_NOT_STICKY
    }

    private fun begin() {
        engine.mix = mix(this)
        // Must come first: Android expects it right after startForegroundService().
        announce()
        if (state == State.PLAYING) return
        error = null
        if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            end()
            return
        }
        since = SystemClock.elapsedRealtime()
        resume()
    }

    /** Shows the current mix in the notification and on the lock screen. */
    private fun announce() {
        session.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title())
                .putString(MediaMetadata.METADATA_KEY_ARTIST, getString(R.string.app_name))
                .build()
        )
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(1, notification())
        }
    }

    private fun title() = Look.title(this, engine.mix)

    private fun resume() {
        wakeLock.acquire()
        engine.start()
        setState(State.PLAYING)
    }

    private fun pause() {
        engine.stop()
        wakeLock.release()
        setState(State.WAITING)
    }

    private fun end() {
        engine.stop()
        audio.abandonAudioFocusRequest(focus)
        setState(State.IDLE)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun setState(s: State) {
        state = s
        val code = when (s) {
            State.PLAYING -> PlaybackState.STATE_PLAYING
            State.WAITING -> PlaybackState.STATE_PAUSED
            State.IDLE -> PlaybackState.STATE_STOPPED
        }
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_STOP)
                .setState(code, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
                .build()
        )
    }

    private fun notification(): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, NoiseService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_wave)
            .setContentTitle(title())
            .setContentText(getString(R.string.app_name))
            .setContentIntent(open)
            .setOngoing(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, R.drawable.ic_wave), getString(R.string.stop), stop
                ).build()
            )
            .setStyle(
                Notification.MediaStyle()
                    .setMediaSession(session.sessionToken)
                    .setShowActionsInCompactView(0)
            )
            .build()
    }

    override fun onDestroy() {
        engine.stop()
        state = State.IDLE
        running = null
        unregisterReceiver(unplugged)
        session.release()
        wakeLock.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_STOP = "de.headphonebear.rauschen.STOP"
        private const val CHANNEL = "playback"

        // What the screen shows. Written and read on the main thread only.
        var state = State.IDLE
            private set
        var since = 0L
            private set
        var error: String? = null
            private set
        val underruns get() = engine.underruns
        val scope get() = engine.scope

        /** The last mix, remembered across restarts. */
        fun mix(context: Context): Mix {
            Mix.parse(prefs(context).getString("mix", null))?.let { return it }
            // Up to 0.3.0 there was just one colour.
            val name = prefs(context).getString("color", null)
            return Mix.only(NoiseColor.entries.find { it.name == name } ?: NoiseColor.BROWN)
        }

        /** Makes [mix] audible at once. Not remembered yet: a finger may still be moving. */
        fun tryOut(mix: Mix) {
            engine.mix = mix
        }

        /** The finger is gone: remember [mix] and show it in the notification. */
        fun choose(context: Context, mix: Mix) {
            engine.mix = mix
            prefs(context).edit().putString("mix", mix.toString()).apply()
            if (state != State.IDLE) running?.announce()
        }

        private fun prefs(context: Context): SharedPreferences =
            context.getSharedPreferences("rauschen", Context.MODE_PRIVATE)

        private val main = Handler(Looper.getMainLooper())
        private var running: NoiseService? = null

        // One engine for the whole app, not one per service: Android may
        // replace the service within milliseconds, and the old sound would
        // still be fading out while a second engine starts.
        private val engine = Engine(onError = { message ->
            main.post {
                error = message
                running?.end()
            }
        })
    }
}
