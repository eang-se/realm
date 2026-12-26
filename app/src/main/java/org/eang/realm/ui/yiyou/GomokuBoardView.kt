package org.eang.realm.ui.yiyou

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.min
import kotlin.math.roundToInt

class GomokuBoardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var engine: GomokuEngine = GomokuEngine()
    var onCellTapped: ((row: Int, col: Int) -> Unit)? = null

    private val boardRect = RectF()
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = 0xFF8C6239.toInt()
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF6B4C2C.toInt()
        strokeWidth = 2f
    }
    private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF5A3E20.toInt()
        style = Paint.Style.FILL
    }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x42000000
        style = Paint.Style.FILL
    }
    private val stonePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val lastMovePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFE8563A.toInt()
        style = Paint.Style.FILL
    }
    private val winRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFC107.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 5f
    }

    private var cellSize = 0f
    private var startX = 0f
    private var startY = 0f

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        val dim = if (h > 0 && MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
            min(w, h)
        } else {
            w
        }
        setMeasuredDimension(dim, dim)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val pad = w * 0.055f
        boardRect.set(0f, 0f, w.toFloat(), h.toFloat())
        bgPaint.shader = LinearGradient(
            0f, 0f, w.toFloat(), h.toFloat(),
            0xFFF1D49E.toInt(), 0xFFDAB171.toInt(),
            Shader.TileMode.CLAMP
        )
        cellSize = (w - pad * 2f) / (engine.size - 1)
        startX = pad
        startY = pad
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val radius = width * 0.045f
        canvas.drawRoundRect(boardRect, radius, radius, bgPaint)
        canvas.drawRoundRect(
            boardRect.left + 1.5f,
            boardRect.top + 1.5f,
            boardRect.right - 1.5f,
            boardRect.bottom - 1.5f,
            radius,
            radius,
            borderPaint
        )

        val endX = startX + cellSize * (engine.size - 1)
        val endY = startY + cellSize * (engine.size - 1)
        for (i in 0 until engine.size) {
            val x = startX + i * cellSize
            val y = startY + i * cellSize
            canvas.drawLine(startX, y, endX, y, gridPaint)
            canvas.drawLine(x, startY, x, endY, gridPaint)
        }

        val stars = listOf(3 to 3, 3 to 11, 7 to 7, 11 to 3, 11 to 11)
        val starR = cellSize * 0.13f
        for ((sr, sc) in stars) {
            canvas.drawCircle(startX + sc * cellSize, startY + sr * cellSize, starR, starPaint)
        }

        val stoneR = cellSize * 0.43f
        for (r in 0 until engine.size) {
            for (c in 0 until engine.size) {
                val cell = engine.cellAt(r, c)
                if (cell == GomokuEngine.EMPTY) continue
                val cx = startX + c * cellSize
                val cy = startY + r * cellSize
                canvas.drawCircle(cx + stoneR * 0.09f, cy + stoneR * 0.13f, stoneR, shadowPaint)
                stonePaint.shader = if (cell == GomokuEngine.BLACK) {
                    RadialGradient(
                        cx - stoneR * 0.3f, cy - stoneR * 0.3f, stoneR * 1.15f,
                        0xFF565E6B.toInt(), 0xFF101318.toInt(), Shader.TileMode.CLAMP
                    )
                } else {
                    RadialGradient(
                        cx - stoneR * 0.28f, cy - stoneR * 0.28f, stoneR * 1.15f,
                        0xFFFFFFFF.toInt(), 0xFFD5DCE6.toInt(), Shader.TileMode.CLAMP
                    )
                }
                canvas.drawCircle(cx, cy, stoneR, stonePaint)
            }
        }

        engine.lastMove()?.let { last ->
            val cx = startX + last.col * cellSize
            val cy = startY + last.row * cellSize
            canvas.drawCircle(cx, cy, cellSize * 0.12f, lastMovePaint)
        }

        for ((wr, wc) in engine.winningLine) {
            val cx = startX + wc * cellSize
            val cy = startY + wr * cellSize
            canvas.drawCircle(cx, cy, stoneR * 0.92f, winRingPaint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP && cellSize > 0f) {
            val col = ((event.x - startX) / cellSize).roundToInt()
            val row = ((event.y - startY) / cellSize).roundToInt()
            if (row in 0 until engine.size && col in 0 until engine.size) {
                onCellTapped?.invoke(row, col)
            }
        }
        return true
    }
}
