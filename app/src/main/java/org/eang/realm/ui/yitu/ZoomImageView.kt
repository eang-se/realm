package org.eang.realm.ui.yitu

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Matrix
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.appcompat.widget.AppCompatImageView
import kotlin.math.min

class ZoomImageView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : AppCompatImageView(context, attrs, defStyleAttr) {

    private val matrixValues = FloatArray(9)
    private val imageMatrixLocal = Matrix()
    private val lastTouch = PointF()
    private var baseScale = 1f
    private var isDragging = false

    var onSingleTap: (() -> Unit)? = null

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val currentScale = currentScale()
                val minScale = baseScale
                val maxScale = baseScale * 4.5f
                val targetScale = (currentScale * detector.scaleFactor).coerceIn(minScale, maxScale)
                val factor = targetScale / currentScale
                imageMatrixLocal.postScale(factor, factor, detector.focusX, detector.focusY)
                clampTranslation()
                imageMatrix = imageMatrixLocal
                return true
            }
        }
    )

    private val gestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                onSingleTap?.invoke()
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                val current = currentScale()
                if (current > baseScale * 1.3f) {
                    fitImageToView()
                } else {
                    val target = baseScale * 2.5f
                    val factor = target / current
                    imageMatrixLocal.postScale(factor, factor, e.x, e.y)
                    clampTranslation()
                    imageMatrix = imageMatrixLocal
                }
                return true
            }
        }
    )

    init {
        scaleType = ScaleType.MATRIX
    }

    override fun setImageDrawable(drawable: Drawable?) {
        super.setImageDrawable(drawable)
        post { fitImageToView() }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        fitImageToView()
    }

    fun fitImageToView() {
        val d = drawable ?: return
        val vw = width.toFloat()
        val vh = height.toFloat()
        val dw = d.intrinsicWidth.toFloat()
        val dh = d.intrinsicHeight.toFloat()
        if (vw <= 0f || vh <= 0f || dw <= 0f || dh <= 0f) return

        val scale = min(vw / dw, vh / dh)
        baseScale = scale
        val dx = (vw - dw * scale) * 0.5f
        val dy = (vh - dh * scale) * 0.5f
        imageMatrixLocal.reset()
        imageMatrixLocal.postScale(scale, scale)
        imageMatrixLocal.postTranslate(dx, dy)
        imageMatrix = imageMatrixLocal
    }

    private fun currentScale(): Float {
        imageMatrixLocal.getValues(matrixValues)
        return matrixValues[Matrix.MSCALE_X]
    }

    private fun clampTranslation() {
        val d = drawable ?: return
        val rect = RectF(0f, 0f, d.intrinsicWidth.toFloat(), d.intrinsicHeight.toFloat())
        imageMatrixLocal.mapRect(rect)
        val vw = width.toFloat()
        val vh = height.toFloat()
        var dx = 0f
        var dy = 0f

        dx = when {
            rect.width() <= vw -> (vw - rect.width()) * 0.5f - rect.left
            rect.left > 0f -> -rect.left
            rect.right < vw -> vw - rect.right
            else -> 0f
        }
        dy = when {
            rect.height() <= vh -> (vh - rect.height()) * 0.5f - rect.top
            rect.top > 0f -> -rect.top
            rect.bottom < vh -> vh - rect.bottom
            else -> 0f
        }
        imageMatrixLocal.postTranslate(dx, dy)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        gestureDetector.onTouchEvent(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastTouch.set(event.x, event.y)
                isDragging = true
            }
            MotionEvent.ACTION_MOVE -> {
                if (isDragging && !scaleDetector.isInProgress && currentScale() > baseScale * 1.02f) {
                    val dx = event.x - lastTouch.x
                    val dy = event.y - lastTouch.y
                    imageMatrixLocal.postTranslate(dx, dy)
                    clampTranslation()
                    imageMatrix = imageMatrixLocal
                    lastTouch.set(event.x, event.y)
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isDragging = false
            }
        }
        return true
    }
}
