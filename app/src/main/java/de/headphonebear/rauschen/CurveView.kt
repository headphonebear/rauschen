package de.headphonebear.rauschen

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.view.View
import kotlin.math.ln
import kotlin.math.pow

/**
 * The live curve: low tones on the left, high ones on the right. It draws only
 * while it is on screen and there is something to see, then it goes to sleep
 * until wake() is called.
 */
class CurveView(context: Context) : View(context) {

    private val scope = NoiseService.scope
    private val spectrum = Spectrum(Engine.RATE, COLUMNS)
    private val density = resources.displayMetrics.density
    private val labelHeight = 24 * density

    private val marks = listOf(100.0 to R.string.hz_100, 1000.0 to R.string.khz_1, 10000.0 to R.string.khz_10)
        .map { (hertz, name) -> hertz to context.getString(name) }

    private val curve = FloatArray((COLUMNS - 1) * 4) // one line per step
    private val area = Path()
    private val grid = Paint().apply {
        color = context.getColor(R.color.grid)
        strokeWidth = density
    }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.soft)
        textSize = 13 * resources.displayMetrics.scaledDensity
        textAlign = Paint.Align.CENTER
    }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2 * density
        strokeCap = Paint.Cap.ROUND
    }
    private val fill = Paint() // its rough edge is hidden under the line

    /** Where the colour is heading; it gets there as fast as the sound does. */
    var tint = Color.WHITE
        set(value) {
            field = value
            if (!awake) shown = value
        }
    private var shown = Color.WHITE

    private var visible = false
    private var awake = false
    private var last = 0L

    init {
        minimumHeight = (120 * density).toInt()
        contentDescription = context.getString(R.string.curve)
        background = GradientDrawable().apply {
            cornerRadius = 12 * density
            setColor(context.getColor(R.color.panel))
        }
        clipToOutline = true
    }

    /** Call when the screen appears or disappears. */
    fun show(on: Boolean) {
        visible = on
        if (on) wake()
    }

    /** Call when there may be sound; does nothing if it is already moving. */
    fun wake() {
        if (!visible || awake) return
        awake = true
        last = SystemClock.uptimeMillis()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (awake) move()
        val bottom = height - labelHeight
        for ((hertz, name) in marks) {
            val x = (width * ln(hertz / Spectrum.LOW) / ln(Spectrum.HIGH / Spectrum.LOW)).toFloat()
            canvas.drawLine(x, 0f, x, bottom, grid)
            val half = label.measureText(name) / 2 + 6 * density
            canvas.drawText(name, x.coerceIn(half, maxOf(half, width - half)), height - 7 * density, label)
        }
        if (awake) {
            trace(bottom)
            fill.color = shown
            fill.alpha = 0x55
            line.color = shown
            canvas.drawPath(area, fill)
            canvas.drawLines(curve, line)
            postInvalidateOnAnimation()
        } else {
            canvas.drawText(context.getString(R.string.curve_idle), width / 2f, bottom / 2, label)
        }
    }

    private fun move() {
        val now = SystemClock.uptimeMillis()
        val passed = now - last
        if (passed < 12) return // 60 steps per second are plenty on fast screens
        last = now
        val sounding = scope.read(spectrum.input)
        val keep = 0.85f.pow(passed * 0.06f) // the same calm on slow and fast screens
        spectrum.update(keep)
        shown = blend(tint, shown, 0.95f.pow(passed * 0.06f))
        // Everything played and the curve has sunk out of sight: sleep.
        if (!visible || (!sounding && spectrum.db.all { it <= BOTTOM })) {
            awake = false
            shown = tint
        }
    }

    private fun trace(bottom: Float) {
        area.rewind()
        area.moveTo(0f, bottom)
        for (c in 0 until COLUMNS) {
            val x = width * c / (COLUMNS - 1f)
            // Lets the line itself disappear below the edge at the very bottom.
            val y = minOf(bottom * (TOP - spectrum.db[c]) / (TOP - BOTTOM), bottom)
            area.lineTo(x, y)
            if (c > 0) {
                curve[4 * c - 2] = x
                curve[4 * c - 1] = y
            }
            if (c < COLUMNS - 1) {
                curve[4 * c] = x
                curve[4 * c + 1] = y
            }
        }
        area.lineTo(width.toFloat(), bottom)
        area.close()
    }

    private fun blend(to: Int, from: Int, keep: Float): Int {
        fun part(a: Int, b: Int): Int {
            val step = (a - b) * (1 - keep)
            // Always at least one step, or rounding would stop it halfway.
            return if (a == b) a else b + if (step > 0) maxOf(1, step.toInt()) else minOf(-1, step.toInt())
        }
        return Color.rgb(
            part(Color.red(to), Color.red(from)),
            part(Color.green(to), Color.green(from)),
            part(Color.blue(to), Color.blue(from))
        )
    }

    companion object {
        private const val COLUMNS = 200
        private const val TOP = -26f
        private const val BOTTOM = -118f
    }
}
