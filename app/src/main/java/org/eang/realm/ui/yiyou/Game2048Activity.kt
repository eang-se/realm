package org.eang.realm.ui.yiyou

import android.annotation.SuppressLint
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.widget.GridLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.eang.realm.R
import org.eang.realm.core.storage.PreferencesManager
import org.eang.realm.core.ui.SystemBarsHelper
import org.eang.realm.databinding.ActivityGame2048Binding
import kotlin.math.abs

class Game2048Activity : AppCompatActivity() {

    private lateinit var binding: ActivityGame2048Binding
    private val engine = Game2048Engine(4)
    private val cells = Array(4) { arrayOfNulls<TextView>(4) }
    private var winNotified = false

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBarsHelper.setupEdgeToEdge(this)
        binding = ActivityGame2048Binding.inflate(layoutInflater)
        setContentView(binding.root)

        SystemBarsHelper.applyTopBarInsets(binding.appBarLayout)
        SystemBarsHelper.applyBottomInsetsPadding(binding.rootBody)

        setSupportActionBar(binding.toolbar)
        binding.toolbar.setNavigationOnClickListener { finish() }

        buildGrid()
        setupSwipe()

        binding.btnUndo.setOnClickListener {
            if (engine.undo()) renderBoard()
        }
        binding.btnRestart.setOnClickListener {
            winNotified = false
            engine.reset()
            renderBoard()
        }

        renderBoard()
    }

    private fun buildGrid() {
        val grid = binding.grid2048
        grid.removeAllViews()
        val dp = resources.displayMetrics.density
        val margin = (5 * dp).toInt()
        val screenW = resources.displayMetrics.widthPixels
        val cellPx = ((screenW - (68 * dp).toInt()) / 4).coerceIn((62 * dp).toInt(), (92 * dp).toInt())

        for (r in 0 until 4) {
            for (c in 0 until 4) {
                val tv = TextView(this).apply {
                    gravity = Gravity.CENTER
                    paint.isFakeBoldText = true
                }
                val lp = GridLayout.LayoutParams(
                    GridLayout.spec(r, 1f),
                    GridLayout.spec(c, 1f)
                ).apply {
                    width = 0
                    height = cellPx
                    setMargins(margin, margin, margin, margin)
                }
                grid.addView(tv, lp)
                cells[r][c] = tv
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupSwipe() {
        val detector = GestureDetector(
            this,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onDown(e: MotionEvent): Boolean = true

                override fun onFling(
                    e1: MotionEvent?,
                    e2: MotionEvent,
                    velocityX: Float,
                    velocityY: Float
                ): Boolean {
                    val start = e1 ?: return false
                    val dx = e2.x - start.x
                    val dy = e2.y - start.y
                    if (abs(dx) < 35f && abs(dy) < 35f) return false
                    val dir = if (abs(dx) > abs(dy)) {
                        if (dx > 0) Game2048Engine.Direction.RIGHT else Game2048Engine.Direction.LEFT
                    } else {
                        if (dy > 0) Game2048Engine.Direction.DOWN else Game2048Engine.Direction.UP
                    }
                    performMove(dir)
                    return true
                }
            }
        )
        binding.boardTouchArea.setOnTouchListener { _, event ->
            detector.onTouchEvent(event)
            true
        }
    }

    private fun performMove(dir: Game2048Engine.Direction) {
        if (!engine.move(dir)) return
        PreferencesManager.saveBest2048Score(this, engine.score)
        renderBoard()
        if (!winNotified && engine.hasReached2048()) {
            winNotified = true
            MaterialAlertDialogBuilder(this)
                .setTitle("达成 2048")
                .setMessage("当前得分 ${engine.score}，可继续挑战更高分。")
                .setPositiveButton("继续", null)
                .show()
        } else if (engine.isGameOver()) {
            MaterialAlertDialogBuilder(this)
                .setTitle("游戏结束")
                .setMessage("本局得分：${engine.score}")
                .setPositiveButton("再来一局") { _, _ ->
                    winNotified = false
                    engine.reset()
                    renderBoard()
                }
                .setNegativeButton("取消", null)
                .show()
        }
    }

    private fun renderBoard() {
        val dp = resources.displayMetrics.density
        binding.tvScore.text = engine.score.toString()
        binding.tvBestScore.text = maxOf(
            engine.score,
            PreferencesManager.getBest2048Score(this)
        ).toString()
        binding.btnUndo.isEnabled = engine.canUndo()

        for (r in 0 until 4) {
            for (c in 0 until 4) {
                val v = engine.valueAt(r, c)
                val tv = cells[r][c] ?: continue
                tv.text = if (v == 0) "" else v.toString()
                tv.textSize = when {
                    v >= 1024 -> 18f
                    v >= 128 -> 21f
                    else -> 25f
                }
                val (bg, fg) = tileColors(v)
                tv.setTextColor(fg)
                tv.background = GradientDrawable().apply {
                    cornerRadius = 12 * dp
                    setColor(bg)
                }
            }
        }
    }

    private fun tileColors(value: Int): Pair<Int, Int> {
        return when (value) {
            0 -> ContextCompat.getColor(this, R.color.surfaceCard) to 0x00000000
            2 -> 0xFFEBF2FF.toInt() to 0xFF1F3B6D.toInt()
            4 -> 0xFFD9E7FF.toInt() to 0xFF1A3466.toInt()
            8 -> 0xFFFFB284.toInt() to 0xFFFFFFFF.toInt()
            16 -> 0xFFF78E5D.toInt() to 0xFFFFFFFF.toInt()
            32 -> 0xFFED6B4B.toInt() to 0xFFFFFFFF.toInt()
            64 -> 0xFFE0483A.toInt() to 0xFFFFFFFF.toInt()
            128 -> 0xFF7C6AE6.toInt() to 0xFFFFFFFF.toInt()
            256 -> 0xFF6352DB.toInt() to 0xFFFFFFFF.toInt()
            512 -> 0xFF476EF2.toInt() to 0xFFFFFFFF.toInt()
            1024 -> 0xFF2855E8.toInt() to 0xFFFFFFFF.toInt()
            else -> 0xFF162033.toInt() to 0xFFFFD54F.toInt()
        }
    }
}
