package de.headphonebear.rauschen

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.format.DateUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Shows the live curve, one big button, a status line and a fader for each colour. The sound lives in the service. */
class MainActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var title: TextView
    private lateinit var text: TextView
    private lateinit var curve: CurveView
    private lateinit var button: Button
    private lateinit var status: TextView
    private val faders = mutableMapOf<NoiseColor, FaderView>()
    private val names = mutableMapOf<NoiseColor, TextView>()
    private val disc = GradientDrawable().apply { shape = GradientDrawable.OVAL }
    private lateinit var mix: Mix

    private val refresh = object : Runnable {
        override fun run() {
            showStatus()
            handler.postDelayed(this, 500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        volumeControlStream = AudioManager.STREAM_MUSIC

        mix = NoiseService.mix(this)
        title = label(40f, R.color.ink).apply {
            gravity = Gravity.CENTER
            fit(1, 12, 40)
        }
        text = label(17f, R.color.soft)
        val twoLines = text.lineHeight * 2
        text.fit(2, 10, 17)
        curve = CurveView(this)
        button = Button(this).apply {
            textSize = 20f
            isAllCaps = false
            stateListAnimator = null
            background = RippleDrawable(ColorStateList.valueOf(0x40000000), disc, null)
            setTextColor(getColor(R.color.night))
            setOnClickListener { toggle() }
        }
        status = label(16f, R.color.soft)
        val version = label(14f, R.color.soft).apply {
            this.text = getString(R.string.version, packageManager.getPackageInfo(packageName, 0).versionName)
        }

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(12), dp(20), dp(12))
            addView(title, MATCH_PARENT, dp(56))
            addView(text, MATCH_PARENT, twoLines)
            // The curve takes whatever height the phone has left.
            addView(curve, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply { topMargin = dp(12) })
            addView(button, LinearLayout.LayoutParams(dp(112), dp(112)).apply { setMargins(0, dp(16), 0, dp(12)) })
            addView(status, MATCH_PARENT, WRAP_CONTENT)
            addView(mixer(), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12) })
            addView(version, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        setContentView(ScrollView(this).apply {
            isFillViewport = true // centred when there is room, scrolls when not
            fitsSystemWindows = true
            addView(column, MATCH_PARENT, WRAP_CONTENT)
        })
        showMix()
    }

    /** Seven faders side by side, each above the name of its colour. */
    private fun mixer() = LinearLayout(this).apply {
        for (look in Look.all) {
            val fader = FaderView(this@MainActivity, look.tint) { level, done ->
                mix = mix.with(look.color, level)
                if (done) NoiseService.choose(this@MainActivity, mix) else NoiseService.tryOut(mix)
                showMix()
            }
            fader.contentDescription = getString(look.name)
            val name = label(13f, R.color.soft).apply {
                text = getString(look.short)
                gravity = Gravity.CENTER
                contentDescription = getString(R.string.only, getString(look.name))
                maxLines = 1
                setOnClickListener {
                    mix = Mix.only(look.color)
                    NoiseService.choose(this@MainActivity, mix)
                    showMix()
                }
            }
            faders[look.color] = fader
            names[look.color] = name
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                addView(fader, MATCH_PARENT, dp(136))
                addView(name, MATCH_PARENT, dp(44))
            }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
        // One size for all names: as large as the longest of them allows.
        val room = dp((resources.configuration.screenWidthDp - 40) / 7 - 4)
        val widest = names.values.maxOf { it.paint.measureText(it.text.toString()) }
        for (name in names.values) {
            name.setTextSize(TypedValue.COMPLEX_UNIT_PX, name.textSize * minOf(1f, room / widest))
        }
    }

    private fun showMix() {
        title.text = Look.title(this, mix)
        text.text = Look.text(this, mix)
        val tint = Look.tint(mix)
        curve.tint = tint
        disc.setColor(tint)
        for (look in Look.all) {
            faders.getValue(look.color).level = mix[look.color]
            names.getValue(look.color).setTextColor(getColor(if (mix[look.color] > 0) R.color.ink else R.color.soft))
        }
    }

    /** Shrinks the text until it fits; needs a view with a fixed height. */
    private fun TextView.fit(lines: Int, smallest: Int, largest: Int) {
        maxLines = lines
        setAutoSizeTextTypeUniformWithConfiguration(smallest, largest, 1, TypedValue.COMPLEX_UNIT_SP)
    }

    private fun toggle() {
        val intent = Intent(this, NoiseService::class.java)
        if (NoiseService.state == NoiseService.State.IDLE) {
            startForegroundService(intent)
        } else {
            startService(intent.setAction(NoiseService.ACTION_STOP))
        }
        handler.post(::showStatus)
    }

    private fun showStatus() {
        val state = NoiseService.state
        if (state == NoiseService.State.PLAYING) curve.wake()
        button.setText(if (state == NoiseService.State.IDLE) R.string.start else R.string.stop)
        val error = NoiseService.error
        status.text = when {
            state == NoiseService.State.PLAYING -> getString(
                R.string.playing,
                DateUtils.formatElapsedTime((SystemClock.elapsedRealtime() - NoiseService.since) / 1000),
                NoiseService.underruns
            )
            state == NoiseService.State.WAITING -> getString(R.string.waiting)
            error != null -> getString(R.string.failed, error)
            else -> getString(R.string.idle)
        }
    }

    private fun label(size: Float, color: Int) = TextView(this).apply {
        textSize = size
        gravity = Gravity.CENTER_HORIZONTAL
        setTextColor(getColor(color))
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onStart() {
        super.onStart()
        curve.show(true)
        handler.post(refresh)
    }

    override fun onStop() {
        handler.removeCallbacks(refresh)
        curve.show(false)
        super.onStop()
    }
}
