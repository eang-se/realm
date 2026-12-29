package org.eang.realm.ui.yiyou

import android.annotation.SuppressLint
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.SystemClock
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Native virtual gamepad overlay for web/WASM/GameMaker/x86 runtimes.
 * Supports smooth 8-way thumb-sliding D-pad and multi-touch action keys.
 */
@SuppressLint("ClickableViewAccessibility")
class GamePad(private val target: WebView) : FrameLayout(target.context) {
    private val active = mutableMapOf<View, Pair<Int, Long>>()
    private val dpadActive = mutableMapOf<Int, Pair<View, Long>>()
    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()

    fun releaseKeys() {
        active.keys.toList().forEach(::release)
        releaseDpad()
    }

    private fun release(v: View) {
        val (code, start) = active.remove(v) ?: return
        v.isPressed = false
        dispatch(code, start, KeyEvent.ACTION_UP)
    }

    private fun releaseDpad() {
        dpadActive.keys.toList().forEach { code ->
            val (view, start) = dpadActive.remove(code) ?: return@forEach
            view.isPressed = false
            dispatch(code, start, KeyEvent.ACTION_UP)
        }
    }

    private fun dispatch(code: Int, start: Long, action: Int) {
        val shift = active.values.any { it.first == KeyEvent.KEYCODE_SHIFT_LEFT }
        target.dispatchKeyEvent(
            KeyEvent(
                start,
                SystemClock.uptimeMillis(),
                action,
                code,
                0,
                if (shift) KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON else 0
            )
        )
    }

    private fun keyBackground(isAccent: Boolean = false): StateListDrawable {
        fun circle(fill: Int, stroke: Int) = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(fill)
            setStroke(dp(1), stroke)
        }
        return StateListDrawable().apply {
            addState(
                intArrayOf(android.R.attr.state_pressed),
                circle(0xE63C92B0.toInt(), 0xCCBCEEFF.toInt())
            )
            addState(
                intArrayOf(),
                circle(
                    if (isAccent) 0xCC182B3D.toInt() else 0xB80E1623.toInt(),
                    if (isAccent) 0x7776C9E6 else 0x55FFFFFF
                )
            )
        }
    }

    fun configure(scheme: Controls, size: Int, opacity: Int) {
        releaseKeys()
        removeAllViews()
        alpha = opacity / 100f
        isMotionEventSplittingEnabled = true
        if (scheme.actions.isEmpty()) return

        val cell = dp(size)
        val keySize = cell - dp(4)

        // Left: unified 8-way sliding D-Pad container (3x3 cells)
        val dpadSpan = cell * 3
        val dpadBox = FrameLayout(context).apply {
            isFocusable = false
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0x360C1320)
                setStroke(dp(1), 0x26FFFFFF)
            }
        }

        val (upCode, leftCode, rightCode, downCode) = if (scheme == Controls.WASD) {
            listOf(KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_S)
        } else {
            listOf(
                KeyEvent.KEYCODE_DPAD_UP,
                KeyEvent.KEYCODE_DPAD_LEFT,
                KeyEvent.KEYCODE_DPAD_RIGHT,
                KeyEvent.KEYCODE_DPAD_DOWN
            )
        }
        val (upLbl, leftLbl, rightLbl, downLbl) = if (scheme == Controls.WASD) {
            listOf("W", "A", "D", "S")
        } else {
            listOf("▲", "◀", "▶", "▼")
        }

        fun makeDirKey(label: String, gx: Int, gy: Int): TextView {
            val tv = TextView(context).apply {
                text = label
                textSize = if (scheme == Controls.WASD) 14f else 15f
                paint.isFakeBoldText = true
                setTextColor(0xF2FFFFFF.toInt())
                gravity = Gravity.CENTER
                isFocusable = false
                background = keyBackground()
            }
            dpadBox.addView(
                tv,
                LayoutParams(keySize, keySize, Gravity.TOP or Gravity.START).apply {
                    marginStart = gx * cell + dp(2)
                    topMargin = gy * cell + dp(2)
                }
            )
            return tv
        }

        val vUp = makeDirKey(upLbl, 1, 0)
        val vLeft = makeDirKey(leftLbl, 0, 1)
        val vRight = makeDirKey(rightLbl, 2, 1)
        val vDown = makeDirKey(downLbl, 1, 2)
        val codeToView = mapOf(upCode to vUp, leftCode to vLeft, rightCode to vRight, downCode to vDown)

        fun updateDpad(x: Float, y: Float, eventTime: Long) {
            val cx = dpadSpan / 2f
            val cy = dpadSpan / 2f
            val dx = x - cx
            val dy = y - cy
            val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
            val deadZone = cell * 0.28f
            val desired = mutableSetOf<Int>()
            if (dist >= deadZone) {
                val diagThreshold = 0.42f
                if (abs(dx) >= dist * diagThreshold) {
                    desired += if (dx < 0) leftCode else rightCode
                }
                if (abs(dy) >= dist * diagThreshold) {
                    desired += if (dy < 0) upCode else downCode
                }
            }
            // Release keys no longer active
            val toRelease = dpadActive.keys.filter { it !in desired }
            toRelease.forEach { code ->
                val (v, start) = dpadActive.remove(code) ?: return@forEach
                v.isPressed = false
                dispatch(code, start, KeyEvent.ACTION_UP)
            }
            // Press newly entered keys
            var newlyPressed = false
            desired.forEach { code ->
                if (code !in dpadActive) {
                    val v = codeToView[code] ?: return@forEach
                    v.isPressed = true
                    dpadActive[code] = v to eventTime
                    dispatch(code, eventTime, KeyEvent.ACTION_DOWN)
                    newlyPressed = true
                }
            }
            if (newlyPressed) {
                dpadBox.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            }
        }

        dpadBox.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    target.requestFocus()
                    updateDpad(event.x, event.y, event.eventTime)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> releaseDpad()
            }
            true
        }

        addView(
            dpadBox,
            LayoutParams(dpadSpan, dpadSpan, Gravity.BOTTOM or Gravity.START).apply {
                marginStart = dp(14)
                bottomMargin = dp(16)
            }
        )

        // Right: multi-touch action keys
        scheme.actions.forEachIndexed { i, label ->
            val code = when (label) {
                "Esc" -> KeyEvent.KEYCODE_ESCAPE
                "Shift" -> KeyEvent.KEYCODE_SHIFT_LEFT
                else -> KeyEvent.keyCodeFromString("KEYCODE_" + label.uppercase())
            }
            val isPrimary = label in setOf("Z", "Space", "Enter")
            val key = TextView(context).apply {
                text = label
                textSize = if (label.length > 1) 11f else 15.5f
                paint.isFakeBoldText = true
                setTextColor(0xF5FFFFFF.toInt())
                gravity = Gravity.CENTER
                isFocusable = false
                background = keyBackground(isAccent = isPrimary)
                setOnTouchListener { view, event ->
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            target.requestFocus()
                            view.isPressed = true
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            active[view] = code to event.eventTime
                            dispatch(code, event.eventTime, KeyEvent.ACTION_DOWN)
                        }
                        MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_UP -> release(view)
                    }
                    true
                }
            }
            val gx = i % 3
            val gy = 1 - i / 3
            addView(
                key,
                LayoutParams(keySize, keySize, Gravity.BOTTOM or Gravity.END).apply {
                    marginEnd = dp(14) + (2 - gx) * cell
                    bottomMargin = dp(16) + gy * cell
                }
            )
        }
    }
}
