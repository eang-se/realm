package org.eang.realm.ui.yiyou

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.eang.realm.R
import org.eang.realm.core.ui.SystemBarsHelper
import kotlin.math.abs
import kotlin.math.min
import kotlin.random.Random

class SnakeActivity : AppCompatActivity() {

    enum class Dir { UP, DOWN, LEFT, RIGHT }

    private val cols = 18
    private val rows = 18
    private val snake = ArrayDeque<Pair<Int, Int>>()
    private var dir = Dir.RIGHT
    private var nextDir = Dir.RIGHT
    private var food = 10 to 9
    private var score = 0
    private var running = false
    private var gameOver = false

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var tvScore: TextView
    private lateinit var canvasView: SnakeCanvasView
    private lateinit var btnPause: MaterialButton

    private val stepRunnable = object : Runnable {
        override fun run() {
            if (!running || gameOver) return
            step()
            canvasView.invalidate()
            if (!gameOver) {
                val delay = (155L - score * 2L).coerceAtLeast(75L)
                handler.postDelayed(this, delay)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBarsHelper.setupEdgeToEdge(this)

        val dp = resources.displayMetrics.density
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ContextCompat.getColor(this@SnakeActivity, R.color.surfacePage))
        }

        val appBar = AppBarLayout(this).apply {
            setBackgroundColor(ContextCompat.getColor(this@SnakeActivity, R.color.surfaceCard))
            elevation = 0f
        }
        val toolbar = MaterialToolbar(this).apply {
            title = "贪吃蛇"
            setTitleTextColor(ContextCompat.getColor(this@SnakeActivity, R.color.textColorPrimary))
            setNavigationIcon(R.drawable.ic_vec_arrow_back)
            setNavigationIconTint(ContextCompat.getColor(this@SnakeActivity, R.color.textColorPrimary))
            setNavigationOnClickListener { finish() }
        }
        appBar.addView(toolbar)
        root.addView(appBar)

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val p = (16 * dp).toInt()
            setPadding(p, (10 * dp).toInt(), p, p)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }

        val scoreCard = MaterialCardView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            radius = 16 * dp
            cardElevation = 0f
            setCardBackgroundColor(ContextCompat.getColor(this@SnakeActivity, R.color.surfaceCard))
            strokeColor = ContextCompat.getColor(this@SnakeActivity, R.color.surfaceStroke)
            strokeWidth = (1 * dp).toInt()
        }
        tvScore = TextView(this).apply {
            gravity = Gravity.CENTER
            val p = (12 * dp).toInt()
            setPadding(p, p, p, p)
            textSize = 16f
            paint.isFakeBoldText = true
            setTextColor(ContextCompat.getColor(this@SnakeActivity, R.color.textColorPrimary))
        }
        scoreCard.addView(tvScore)
        body.addView(scoreCard)

        canvasView = SnakeCanvasView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply {
                topMargin = (12 * dp).toInt()
                bottomMargin = (12 * dp).toInt()
            }
        }
        val gesture = GestureDetector(
            this,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onDown(e: MotionEvent) = true
                override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                    val s = e1 ?: return false
                    val dx = e2.x - s.x
                    val dy = e2.y - s.y
                    if (abs(dx) < 25 && abs(dy) < 25) return false
                    if (abs(dx) > abs(dy)) {
                        requestDir(if (dx > 0) Dir.RIGHT else Dir.LEFT)
                    } else {
                        requestDir(if (dy > 0) Dir.DOWN else Dir.UP)
                    }
                    return true
                }
            }
        )
        canvasView.setOnTouchListener { _, ev ->
            gesture.onTouchEvent(ev)
            true
        }
        body.addView(canvasView)

        // D-pad controls for one-hand mobile play
        val dpad = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        fun dirBtn(label: String, d: Dir) = MaterialButton(this).apply {
            backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(this@SnakeActivity, R.color.brandPrimaryContainer)
            )
            setTextColor(ContextCompat.getColor(this@SnakeActivity, R.color.brandOnPrimaryContainer))
            elevation = 0f
            stateListAnimator = null
            text = label
            layoutParams = LinearLayout.LayoutParams((64 * dp).toInt(), (44 * dp).toInt()).apply {
                setMargins((4 * dp).toInt(), (2 * dp).toInt(), (4 * dp).toInt(), (2 * dp).toInt())
            }
            cornerRadius = (12 * dp).toInt()
            setOnClickListener { requestDir(d) }
        }
        dpad.addView(dirBtn("▲", Dir.UP))
        val midRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        midRow.addView(dirBtn("◀", Dir.LEFT))
        midRow.addView(dirBtn("▼", Dir.DOWN))
        midRow.addView(dirBtn("▶", Dir.RIGHT))
        dpad.addView(midRow)
        body.addView(dpad)

        val bottomRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (10 * dp).toInt() }
        }
        btnPause = MaterialButton(this).apply {
            backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(this@SnakeActivity, R.color.brandPrimaryContainer)
            )
            setTextColor(ContextCompat.getColor(this@SnakeActivity, R.color.brandOnPrimaryContainer))
            elevation = 0f
            stateListAnimator = null
            layoutParams = LinearLayout.LayoutParams(0, (46 * dp).toInt(), 1f).apply {
                marginEnd = (8 * dp).toInt()
            }
            cornerRadius = (14 * dp).toInt()
            text = "暂停"
            setOnClickListener { togglePause() }
        }
        val btnRestart = MaterialButton(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, (46 * dp).toInt(), 1f)
            cornerRadius = (14 * dp).toInt()
            text = "重新开始"
            setOnClickListener { resetGame() }
        }
        bottomRow.addView(btnPause)
        bottomRow.addView(btnRestart)
        body.addView(bottomRow)

        root.addView(body)
        setContentView(root)
        SystemBarsHelper.applyTopBarInsets(appBar)
        SystemBarsHelper.applyBottomInsetsPadding(body)

        resetGame()
    }

    override fun onPause() {
        super.onPause()
        running = false
        handler.removeCallbacks(stepRunnable)
        btnPause.text = "继续"
    }

    private fun requestDir(d: Dir) {
        val opposite = (dir == Dir.UP && d == Dir.DOWN) || (dir == Dir.DOWN && d == Dir.UP) ||
            (dir == Dir.LEFT && d == Dir.RIGHT) || (dir == Dir.RIGHT && d == Dir.LEFT)
        if (!opposite) nextDir = d
    }

    private fun togglePause() {
        if (gameOver) return
        running = !running
        btnPause.text = if (running) "暂停" else "继续"
        if (running) {
            handler.removeCallbacks(stepRunnable)
            handler.postDelayed(stepRunnable, 130L)
        } else {
            handler.removeCallbacks(stepRunnable)
        }
    }

    private fun resetGame() {
        handler.removeCallbacks(stepRunnable)
        snake.clear()
        snake.addLast(6 to 9)
        snake.addLast(5 to 9)
        snake.addLast(4 to 9)
        dir = Dir.RIGHT
        nextDir = Dir.RIGHT
        score = 0
        gameOver = false
        running = true
        btnPause.text = "暂停"
        spawnFood()
        tvScore.text = "当前得分：0"
        canvasView.invalidate()
        handler.postDelayed(stepRunnable, 160L)
    }

    private fun spawnFood() {
        val occupied = snake.toHashSet()
        val free = mutableListOf<Pair<Int, Int>>()
        for (x in 0 until cols) for (y in 0 until rows) {
            if ((x to y) !in occupied) free.add(x to y)
        }
        if (free.isNotEmpty()) food = free[Random.nextInt(free.size)]
    }

    private fun step() {
        dir = nextDir
        val (hx, hy) = snake.first()
        val nx = when (dir) {
            Dir.LEFT -> hx - 1
            Dir.RIGHT -> hx + 1
            else -> hx
        }
        val ny = when (dir) {
            Dir.UP -> hy - 1
            Dir.DOWN -> hy + 1
            else -> hy
        }
        if (nx !in 0 until cols || ny !in 0 until rows || (nx to ny) in snake) {
            gameOver = true
            running = false
            MaterialAlertDialogBuilder(this)
                .setTitle("游戏结束")
                .setMessage("本局得分：$score")
                .setPositiveButton("再来一局") { _, _ -> resetGame() }
                .setNegativeButton("取消", null)
                .show()
            return
        }
        snake.addFirst(nx to ny)
        if (nx == food.first && ny == food.second) {
            score++
            tvScore.text = "当前得分：$score"
            spawnFood()
        } else {
            snake.removeLast()
        }
    }

    private inner class SnakeCanvasView(ctx: Context) : View(ctx) {
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ContextCompat.getColor(ctx, R.color.surfaceCard)
        }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = ContextCompat.getColor(ctx, R.color.surfaceStroke)
        }
        private val headPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ContextCompat.getColor(ctx, R.color.accentHanqi)
        }
        private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ContextCompat.getColor(ctx, R.color.brandPrimary)
        }
        private val foodPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ContextCompat.getColor(ctx, R.color.accentYiyou)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val dim = min(width, height).toFloat()
            val left = (width - dim) / 2f
            val top = (height - dim) / 2f
            val cell = dim / cols
            val rect = RectF(left, top, left + dim, top + dim)
            canvas.drawRoundRect(rect, 28f, 28f, bgPaint)
            canvas.drawRoundRect(rect, 28f, 28f, strokePaint)

            val fx = left + food.first * cell + cell * 0.5f
            val fy = top + food.second * cell + cell * 0.5f
            canvas.drawCircle(fx, fy, cell * 0.36f, foodPaint)

            snake.forEachIndexed { idx, (x, y) ->
                val pad = cell * 0.1f
                val r = RectF(
                    left + x * cell + pad,
                    top + y * cell + pad,
                    left + (x + 1) * cell - pad,
                    top + (y + 1) * cell - pad
                )
                canvas.drawRoundRect(r, cell * 0.28f, cell * 0.28f, if (idx == 0) headPaint else bodyPaint)
            }
        }
    }
}
