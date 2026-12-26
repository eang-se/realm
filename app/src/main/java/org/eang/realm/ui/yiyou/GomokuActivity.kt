package org.eang.realm.ui.yiyou

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.eang.realm.core.ui.SystemBarsHelper
import org.eang.realm.databinding.ActivityGomokuBinding

class GomokuActivity : AppCompatActivity() {

    private lateinit var binding: ActivityGomokuBinding
    private val engine = GomokuEngine(15)
    private val handler = Handler(Looper.getMainLooper())
    private var vsAi = true
    private var aiThinking = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBarsHelper.setupEdgeToEdge(this)
        binding = ActivityGomokuBinding.inflate(layoutInflater)
        setContentView(binding.root)

        SystemBarsHelper.applyTopBarInsets(binding.appBarLayout)
        SystemBarsHelper.applyBottomInsetsPadding(binding.rootBody)

        setSupportActionBar(binding.toolbar)
        binding.toolbar.setNavigationOnClickListener { finish() }

        binding.boardView.engine = engine
        binding.boardView.onCellTapped = { row, col -> handleCellTap(row, col) }

        binding.chipModeAi.setOnClickListener {
            if (!vsAi) {
                vsAi = true
                resetGame()
            }
        }
        binding.chipModePvp.setOnClickListener {
            if (vsAi) {
                vsAi = false
                resetGame()
            }
        }
        binding.btnUndo.setOnClickListener {
            if (aiThinking) return@setOnClickListener
            val steps = if (vsAi && engine.currentPlayer == GomokuEngine.BLACK && engine.moveCount() >= 2) 2 else 1
            if (engine.undo(steps)) {
                updateUi()
            }
        }
        binding.btnRestart.setOnClickListener { resetGame() }

        updateUi()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun handleCellTap(row: Int, col: Int) {
        if (aiThinking || engine.isGameOver()) return
        if (!engine.place(row, col)) return
        updateUi()
        if (engine.isGameOver()) {
            showResultDialog()
            return
        }
        if (vsAi && engine.currentPlayer == GomokuEngine.WHITE) {
            aiThinking = true
            binding.tvStatus.text = "白方（AI）思考中…"
            handler.postDelayed({
                val move = engine.chooseAiMove()
                if (move != null) {
                    engine.place(move.first, move.second)
                }
                aiThinking = false
                updateUi()
                if (engine.isGameOver()) {
                    showResultDialog()
                }
            }, 180L)
        }
    }

    private fun resetGame() {
        handler.removeCallbacksAndMessages(null)
        aiThinking = false
        engine.reset()
        updateUi()
    }

    private fun updateUi() {
        binding.boardView.invalidate()
        binding.tvMoves.text = "第 ${engine.moveCount()} 手"
        binding.btnUndo.isEnabled = engine.moveCount() > 0 && !aiThinking
        binding.tvStatus.text = when {
            engine.winner == GomokuEngine.BLACK -> if (vsAi) "黑方（你）获胜" else "黑方获胜"
            engine.winner == GomokuEngine.WHITE -> if (vsAi) "白方（AI）获胜" else "白方获胜"
            engine.isDraw() -> "平局"
            engine.currentPlayer == GomokuEngine.BLACK -> if (vsAi) "黑方（你）落子" else "黑方落子"
            else -> if (vsAi) "白方（AI）落子" else "白方落子"
        }
    }

    private fun showResultDialog() {
        val msg = when {
            engine.winner == GomokuEngine.BLACK -> if (vsAi) "黑方五子连珠，你赢了！" else "黑方五子连珠获胜！"
            engine.winner == GomokuEngine.WHITE -> if (vsAi) "白方（AI）五子连珠获胜。" else "白方五子连珠获胜！"
            else -> "棋盘已满，本局和棋。"
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("对局结束")
            .setMessage(msg)
            .setPositiveButton("再来一局") { _, _ -> resetGame() }
            .setNegativeButton("查看棋盘", null)
            .show()
    }
}
