package org.eang.realm.core.ui

import android.content.Context
import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.util.AttributeSet
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.annotation.RequiresApi

/** The panel samples only its own portion of the cover. Text stays outside the blur node. */
class FrostedQuote(context: Context, attrs: AttributeSet) : LinearLayout(context, attrs) {
    var artwork: ImageView? = null
    var sampled: BitmapDrawable? = null
    private val surface = background
    private val here = IntArray(2)
    private val origin = IntArray(2)
    private val matrix = Matrix()
    private val mask = Path()
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var frost: FrostNode? = null

    init {
        background = null
        setWillNotDraw(false)
        if (Build.VERSION.SDK_INT >= 31) frost = FrostNode(context.px(13).toFloat())
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val radius = context.px(18).toFloat()
        mask.reset()
        mask.addRoundRect(0f, 0f, w.toFloat(), h.toFloat(), radius, radius, Path.Direction.CW)
        surface.setBounds(0, 0, w, h)
    }

    override fun onDraw(canvas: Canvas) {
        val view = artwork
        val drawable = view?.drawable as? BitmapDrawable ?: sampled
        canvas.save()
        canvas.clipPath(mask)
        if (Build.VERSION.SDK_INT >= 31 && view != null && drawable != null && canvas.isHardwareAccelerated) {
            getLocationInWindow(here)
            view.getLocationInWindow(origin)
            matrix.setScale(view.drawable.intrinsicWidth.toFloat() / drawable.bitmap.width,
                view.drawable.intrinsicHeight.toFloat() / drawable.bitmap.height)
            matrix.postConcat(view.imageMatrix)
            matrix.postTranslate((origin[0] - here[0]).toFloat(), (origin[1] - here[1]).toFloat())
            frost?.render(canvas, drawable.bitmap, matrix, paint, width, height)
        }
        surface.draw(canvas)
        canvas.restore()
        super.onDraw(canvas)
    }

    @RequiresApi(31)
    private class FrostNode(radius: Float) {
        private val node = RenderNode("Cover glass").apply {
            setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP))
        }
        private val old = Matrix()
        private var previous: Bitmap? = null
        fun render(canvas: Canvas, image: Bitmap, transform: Matrix, paint: Paint, width: Int, height: Int) {
            if (!node.hasDisplayList() || previous !== image || !transform.equals(old) || width != node.width || height != node.height) {
                node.setPosition(0, 0, width, height)
                node.beginRecording().drawBitmap(image, transform, paint)
                node.endRecording()
                previous = image
                old.set(transform)
            }
            canvas.drawRenderNode(node)
        }
    }
}

// The photograph must never determine the header height when the scroll view measures its content.
class CoverImage(context: Context, attrs: AttributeSet) : androidx.appcompat.widget.AppCompatImageView(context, attrs) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        } else setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), 0)
    }
}
