package de.headphonebear.rauschen

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
import kotlin.math.roundToInt

/**
 * One upright fader. It only reports where the finger wants it to be through
 * [onMove]; the second value is true once the finger is gone. Where it really
 * stands is decided outside and set through [level].
 */
@SuppressLint("ViewConstructor") // never used from an XML layout
class FaderView(
    context: Context,
    tint: Int,
    private val onMove: (Float, Boolean) -> Unit
) : View(context) {

    var level = 0f
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    private val density = resources.displayMetrics.density
    private val radius = 12 * density
    private val rail = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.rail)
        strokeWidth = 4 * density
        strokeCap = Paint.Cap.ROUND
    }
    private val active = Paint(rail).apply { color = tint }
    private val hole = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.night) }

    private val top get() = radius
    private val bottom get() = height - radius

    init {
        isFocusable = true
    }

    override fun onDraw(canvas: Canvas) {
        val x = width / 2f
        val y = bottom - (bottom - top) * level
        canvas.drawLine(x, top, x, bottom, rail)
        if (level > 0) canvas.drawLine(x, y, x, bottom, active)
        canvas.drawCircle(x, y, radius, active)
        // Closed faders are rings, so on and off differ in more than height.
        if (level == 0f) canvas.drawCircle(x, y, radius - 2.5f * density, hole)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val wanted = ((bottom - event.y) / (bottom - top)).coerceIn(0f, 1f)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent.requestDisallowInterceptTouchEvent(true) // or the page would scroll
                onMove(wanted, false)
            }
            MotionEvent.ACTION_MOVE -> onMove(wanted, false)
            MotionEvent.ACTION_UP -> {
                onMove(wanted, true)
                performClick()
            }
            MotionEvent.ACTION_CANCEL -> onMove(level, true)
        }
        return true
    }

    override fun performClick() = super.performClick()

    // For screen readers this is a normal slider in percent.
    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.className = "android.widget.SeekBar"
        info.rangeInfo = AccessibilityNodeInfo.RangeInfo.obtain(
            AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT, 0f, 100f, (level * 100).roundToInt().toFloat()
        )
        info.addAction(AccessibilityAction.ACTION_SCROLL_FORWARD)
        info.addAction(AccessibilityAction.ACTION_SCROLL_BACKWARD)
    }

    override fun performAccessibilityAction(action: Int, arguments: Bundle?): Boolean {
        val step = when (action) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD -> 0.1f
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD -> -0.1f
            else -> return super.performAccessibilityAction(action, arguments)
        }
        onMove((level + step).coerceIn(0f, 1f), true)
        return true
    }
}
