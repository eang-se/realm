package org.eang.realm.ui.yiyou

import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.eang.realm.R
import org.eang.realm.core.ui.SystemBarsHelper

class MinesweeperActivity : AppCompatActivity() {

    private var engine = MinesweeperEngine(10, 9, 14)
    private var flagMode = false
    private var elapsedSec = 0
    private val timerHandler = Handler(Looper.getMainLooper())
    private var timerRunning = false

    private lateinit var tvMinesLeft: TextView
    private lateinit var tvTimer: TextView
    private lateinit var btnFlagToggle: MaterialButton
    private lateinit var gridLayout: GridLayout
    private var cellViews: Array<Array<TextView?>> = emptyArray()

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (timerRunning && !engine.gameOver) {
                elapsedSec++
                tvTimer.text = "${elapsedSec}s"
                timerHandler.postDelayed(this, 1000L)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBarsHelper.setupEdgeToEdge(this)

        val dp = resources.displayMetrics.density
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ContextCompat.getColor(this@MinesweeperActivity, R.color.surfacePage))
        }

        val appBar = AppBarLayout(this).apply {
            setBackgroundColor(ContextCompat.getColor(this@MinesweeperActivity, R.color.surfaceCard))
            elevation = 0f
        }
        val toolbar = MaterialToolbar(this).apply {
            title = "扫雷"
            setTitleTextColor(ContextCompat.getColor(this@MinesweeperActivity, R.color.textColorPrimary))
            setNavigationIcon(R.drawable.ic_vec_arrow_back)
            setNavigationIconTint(ContextCompat.getColor(this@MinesweeperActivity, R.color.textColorPrimary))
            setNavigationOnClickListener { finish() }
        }
        appBar.addView(toolbar)
        root.addView(appBar)

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val p = (16 * dp).toInt()
            setPadding(p, (12 * dp).toInt(), p, p)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        val diffGroup = ChipGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
        val diffs = listOf(
            Triple("初级 9×10", 10 to 9, 14),
            Triple("中级 10×12", 12 to 10, 22),
            Triple("挑战 11×14", 14 to 11, 32)
        )
        diffs.forEachIndexed { idx, (label, dims, mines) ->
            val chip = Chip(this).apply {
                text = label
                isCheckable = true
                isCheckedIconVisible = false
                isChecked = idx == 0
                setOnClickListener {
                    engine = MinesweeperEngine(dims.first, dims.second, mines)
                    startNewGame()
                }
            }
            diffGroup.addView(chip)
        }
        body.addView(diffGroup)

        val infoCard = MaterialCardView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (10 * dp).toInt() }
            radius = 16 * dp
            cardElevation = 0f
            setCardBackgroundColor(ContextCompat.getColor(this@MinesweeperActivity, R.color.surfaceCard))
            strokeColor = ContextCompat.getColor(this@MinesweeperActivity, R.color.surfaceStroke)
            strokeWidth = (1 * dp).toInt()
        }
        val infoRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val p = (14 * dp).toInt()
            setPadding(p, (10 * dp).toInt(), p, (10 * dp).toInt())
        }
        tvMinesLeft = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            textSize = 15f
            paint.isFakeBoldText = true
            setTextColor(ContextCompat.getColor(this@MinesweeperActivity, R.color.textColorPrimary))
        }
        tvTimer = TextView(this).apply {
            textSize = 15f
            setTextColor(ContextCompat.getColor(this@MinesweeperActivity, R.color.brandPrimary))
            paint.isFakeBoldText = true
        }
        infoRow.addView(tvMinesLeft)
        infoRow.addView(tvTimer)
        infoCard.addView(infoRow)
        body.addView(infoCard)

        gridLayout = GridLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply {
                topMargin = (12 * dp).toInt()
                bottomMargin = (12 * dp).toInt()
            }
        }
        body.addView(gridLayout)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        btnFlagToggle = MaterialButton(this).apply {
            backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(this@MinesweeperActivity, R.color.brandPrimaryContainer)
            )
            setTextColor(ContextCompat.getColor(this@MinesweeperActivity, R.color.brandOnPrimaryContainer))
            elevation = 0f
            stateListAnimator = null
            layoutParams = LinearLayout.LayoutParams(0, (48 * dp).toInt(), 1f).apply {
                marginEnd = (8 * dp).toInt()
            }
            cornerRadius = (14 * dp).toInt()
            text = "模式：翻开"
            setOnClickListener {
                flagMode = !flagMode
                text = if (flagMode) "模式：插旗 ⚑" else "模式：翻开"
            }
        }
        val btnReset = MaterialButton(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, (48 * dp).toInt(), 1f)
            cornerRadius = (14 * dp).toInt()
            text = "重新开局"
            setOnClickListener { startNewGame() }
        }
        btnRow.addView(btnFlagToggle)
        btnRow.addView(btnReset)
        body.addView(btnRow)

        root.addView(body)
        setContentView(root)
        SystemBarsHelper.applyTopBarInsets(appBar)
        SystemBarsHelper.applyBottomInsetsPadding(body)

        startNewGame()
    }

    override fun onDestroy() {
        timerHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun startNewGame() {
        timerHandler.removeCallbacks(tickRunnable)
        timerRunning = false
        elapsedSec = 0
        tvTimer.text = "0s"
        engine.reset()
        buildGrid()
        renderBoard()
    }

    private fun buildGrid() {
        gridLayout.removeAllViews()
        gridLayout.rowCount = engine.rows
        gridLayout.columnCount = engine.cols
        cellViews = Array(engine.rows) { arrayOfNulls<TextView>(engine.cols) }

        val dp = resources.displayMetrics.density
        val gap = (2 * dp).toInt()
        val boardW = resources.displayMetrics.widthPixels - (36 * dp).toInt()
        val cellPx = (boardW / engine.cols - gap * 2).coerceIn((24 * dp).toInt(), (40 * dp).toInt())

        for (r in 0 until engine.rows) {
            for (c in 0 until engine.cols) {
                val tv = TextView(this).apply {
                    gravity = Gravity.CENTER
                    textSize = if (engine.cols >= 11) 12f else 14f
                    paint.isFakeBoldText = true
                    setOnClickListener { onCellTap(r, c) }
                    setOnLongClickListener {
                        if (engine.toggleFlag(r, c)) renderBoard()
                        true
                    }
                }
                val lp = GridLayout.LayoutParams(
                    GridLayout.spec(r, 1f),
                    GridLayout.spec(c, 1f)
                ).apply {
                    width = 0
                    height = cellPx
                    setMargins(gap, gap, gap, gap)
                }
                gridLayout.addView(tv, lp)
                cellViews[r][c] = tv
            }
        }
    }

    private fun onCellTap(r: Int, c: Int) {
        if (engine.gameOver) return
        if (!timerRunning) {
            timerRunning = true
            timerHandler.postDelayed(tickRunnable, 1000L)
        }
        val changed = if (flagMode) engine.toggleFlag(r, c) else engine.reveal(r, c)
        if (!changed) return
        renderBoard()
        if (engine.gameOver) {
            timerRunning = false
            timerHandler.removeCallbacks(tickRunnable)
            MaterialAlertDialogBuilder(this)
                .setTitle(if (engine.won) "扫雷成功" else "踩到地雷")
                .setMessage(if (engine.won) "用时 ${elapsedSec} 秒，全部安全排雷！" else "再试一次吧。")
                .setPositiveButton("再来一局") { _, _ -> startNewGame() }
                .setNegativeButton("查看棋盘", null)
                .show()
        }
    }

    private fun renderBoard() {
        val dp = resources.displayMetrics.density
        tvMinesLeft.text = "剩余地雷：${engine.flagsRemaining()}"

        val coveredBg = ContextCompat.getColor(this, R.color.brandPrimaryContainer)
        val openBg = ContextCompat.getColor(this, R.color.surfaceCard)
        val stroke = ContextCompat.getColor(this, R.color.surfaceStroke)
        val dangerBg = ContextCompat.getColor(this, R.color.dangerContainer)

        for (r in 0 until engine.rows) {
            for (c in 0 until engine.cols) {
                val tv = cellViews[r][c] ?: continue
                val revealed = engine.isRevealed(r, c)
                val flagged = engine.isFlagged(r, c)
                val isMine = engine.isMine(r, c)

                val bg = GradientDrawable().apply {
                    cornerRadius = 6 * dp
                    setStroke((1 * dp).toInt(), stroke)
                    setColor(
                        when {
                            revealed && isMine -> dangerBg
                            revealed -> openBg
                            else -> coveredBg
                        }
                    )
                }
                tv.background = bg

                when {
                    !revealed && flagged -> {
                        tv.text = "⚑"
                        tv.setTextColor(ContextCompat.getColor(this, R.color.accentYiyou))
                    }
                    !revealed -> {
                        tv.text = ""
                    }
                    isMine -> {
                        tv.text = "✹"
                        tv.setTextColor(ContextCompat.getColor(this, R.color.dangerColor))
                    }
                    else -> {
                        val n = engine.adjacentCount(r, c)
                        tv.text = if (n > 0) n.toString() else ""
                        tv.setTextColor(
                            when (n) {
                                1 -> 0xFF2F6BFF.toInt()
                                2 -> 0xFF1F9D68.toInt()
                                3 -> 0xFFD64045.toInt()
                                4 -> 0xFF6E56CF.toInt()
                                else -> 0xFFE0643A.toInt()
                            }
                        )
                    }
                }
            }
        }
    }
}
