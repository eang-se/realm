package org.eang.realm.ui.yanyin

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import org.eang.realm.R
import org.eang.realm.core.ui.px
import kotlin.math.abs
import kotlin.math.sin

/** Draw the moving sheet over the next page. Vertical drags stay with the text scroller. */
class LeafCard(context: Context, attrs: AttributeSet) : FrameLayout(context, attrs) {
    var turn: ((Int) -> Boolean)? = null
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val path = Path()
    private var startX = 0f
    private var startY = 0f
    private var moving = false
    private var frame: Bitmap? = null
    private var animator: ValueAnimator? = null
    private var direction = 1
    private var fraction = 0f

    init {
        clipToOutline = true
        isClickable = true
        isFocusable = true

    }

    override fun performClick(): Boolean {
        super.performClick()
        flip(1)
        return true
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (animator != null) return true
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = ev.x
                startY = ev.y
                moving = false
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = ev.x - startX
                if (abs(dx) > slop && abs(dx) > abs(ev.y - startY) * 1.3f) {
                    moving = true
                    return true
                }
            }
        }
        return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (animator != null) return true
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - startX
                if (abs(dx) > slop && abs(dx) > abs(event.y - startY)) moving = true
                if (moving) {
                    parent.requestDisallowInterceptTouchEvent(true)
                    rotation = (dx / width * 6f).coerceIn(-3.5f, 3.5f)
                    translationX = dx * .12f
                    translationY = -abs(rotation) * resources.displayMetrics.density
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val dx = event.x - startX
                val valid = event.actionMasked == MotionEvent.ACTION_UP
                parent.requestDisallowInterceptTouchEvent(false)
                animate().rotation(0f).translationX(0f).translationY(0f).setDuration(190).start()
                if (valid && moving && abs(dx) > width * .14f) flip(if (dx < 0) 1 else -1)
                else if (valid && !moving && abs(event.y - startY) < slop) performClick()
                moving = false
            }
        }
        return true
    }

    fun flip(step: Int) {
        if (animator != null || width == 0 || height == 0) return
        val scale = minOf(1f, 1080f / width, 1700f / height)
        val snapshot = Bitmap.createBitmap((width * scale).toInt().coerceAtLeast(1),
            (height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(snapshot)
        canvas.scale(scale, scale)
        canvas.drawColor(context.getColor(R.color.surfacePage))
        draw(canvas)
        if (turn?.invoke(step) != true) {
            snapshot.recycle()
            return
        }
        frame = snapshot
        direction = step
        fraction = 0f
        val transition = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 480
            interpolator = PathInterpolator(.24f, .08f, .15f, 1f)
            addUpdateListener { fraction = it.animatedValue as Float; invalidate() }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    frame = null
                    animator = null
                    invalidate()
                }
            })
        }
        animator = transition
        transition.start()
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        val page = frame ?: return
        val w = width.toFloat()
        val h = height.toFloat()
        val wave = sin(fraction * Math.PI).toFloat()
        val fold = w * (1 - fraction)
        val curl = w * wave * .17f
        val top = fold + curl * .5f
        val bottom = fold - curl * .5f
        canvas.save()
        if (direction < 0) canvas.scale(-1f, 1f, w / 2, h / 2)
        path.reset()
        path.lineTo(top, 0f)
        path.quadTo(fold - curl * .65f, h * .5f, bottom, h)
        path.lineTo(0f, h)
        path.close()
        canvas.save()
        canvas.clipPath(path)
        if (direction < 0) canvas.scale(-1f, 1f, w / 2, h / 2)
        canvas.drawBitmap(page, null, RectF(0f, 0f, w, h), paint)
        canvas.restore()
        if (curl > 1) {
            path.reset()
            path.moveTo(top, 0f)
            path.quadTo(fold - curl * .65f, h * .5f, bottom, h)
            path.lineTo(bottom + curl * 1.45f, h)
            path.quadTo(top + curl * .9f, h * .5f, top, 0f)
            path.close()
            paint.shader = LinearGradient(fold - curl * .25f, h * .5f, fold + curl, h * .5f,
                intArrayOf(0x66112133, 0xDABBD3E0.toInt(), 0xFFF4FCFF.toInt(), 0x4412263B, Color.TRANSPARENT),
                floatArrayOf(0f, .18f, .49f, .62f, 1f), Shader.TileMode.CLAMP)
            canvas.drawPath(path, paint)
            paint.shader = null
        }
        canvas.restore()
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }
}
