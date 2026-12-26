package org.eang.realm.ui.yiyou

import kotlin.math.abs

class GomokuEngine(val size: Int = 15) {

    companion object {
        const val EMPTY = 0
        const val BLACK = 1
        const val WHITE = 2
        private val DIRS = arrayOf(1 to 0, 0 to 1, 1 to 1, 1 to -1)
    }

    data class Move(val row: Int, val col: Int, val player: Int)

    private val board = Array(size) { IntArray(size) }
    private val history = ArrayDeque<Move>()

    var currentPlayer: Int = BLACK
        private set
    var winner: Int = EMPTY
        private set
    var winningLine: List<Pair<Int, Int>> = emptyList()
        private set

    fun cellAt(row: Int, col: Int): Int = board[row][col]

    fun lastMove(): Move? = history.lastOrNull()

    fun moveCount(): Int = history.size

    fun isDraw(): Boolean = winner == EMPTY && history.size >= size * size

    fun isGameOver(): Boolean = winner != EMPTY || isDraw()

    fun reset() {
        for (r in 0 until size) board[r].fill(EMPTY)
        history.clear()
        currentPlayer = BLACK
        winner = EMPTY
        winningLine = emptyList()
    }

    fun place(row: Int, col: Int): Boolean {
        if (isGameOver()) return false
        if (row !in 0 until size || col !in 0 until size) return false
        if (board[row][col] != EMPTY) return false

        val player = currentPlayer
        board[row][col] = player
        history.addLast(Move(row, col, player))

        val line = findWinningLine(row, col, player)
        if (line.size >= 5) {
            winner = player
            winningLine = line
        } else {
            currentPlayer = if (player == BLACK) WHITE else BLACK
        }
        return true
    }

    fun undo(steps: Int = 1): Boolean {
        if (history.isEmpty()) return false
        var undone = false
        repeat(steps) {
            val last = history.removeLastOrNull() ?: return@repeat
            board[last.row][last.col] = EMPTY
            currentPlayer = last.player
            undone = true
        }
        if (undone) {
            winner = EMPTY
            winningLine = emptyList()
        }
        return undone
    }

    fun chooseAiMove(): Pair<Int, Int>? {
        if (isGameOver()) return null
        if (history.isEmpty()) return (size / 2) to (size / 2)

        val ai = currentPlayer
        val human = if (ai == BLACK) WHITE else BLACK
        val candidates = collectCandidates()
        if (candidates.isEmpty()) return (size / 2) to (size / 2)

        var bestScore = Long.MIN_VALUE
        var bestPos = candidates.first()

        for ((r, c) in candidates) {
            val attack = evaluatePoint(r, c, ai)
            val defend = evaluatePoint(r, c, human)
            val centerBias = (size - abs(r - size / 2) - abs(c - size / 2)).toLong()
            val score = attack * 11L / 10L + defend + centerBias
            if (score > bestScore) {
                bestScore = score
                bestPos = r to c
            }
        }
        return bestPos
    }

    private fun collectCandidates(): List<Pair<Int, Int>> {
        val seen = Array(size) { BooleanArray(size) }
        val list = mutableListOf<Pair<Int, Int>>()
        for (r in 0 until size) {
            for (c in 0 until size) {
                if (board[r][c] != EMPTY) {
                    for (dr in -2..2) {
                        for (dc in -2..2) {
                            val nr = r + dr
                            val nc = c + dc
                            if (nr in 0 until size && nc in 0 until size &&
                                board[nr][nc] == EMPTY && !seen[nr][nc]
                            ) {
                                seen[nr][nc] = true
                                list.add(nr to nc)
                            }
                        }
                    }
                }
            }
        }
        return list
    }

    private fun evaluatePoint(row: Int, col: Int, player: Int): Long {
        var total = 0L
        for ((dr, dc) in DIRS) {
            var count = 1
            var openEnds = 0

            var r = row + dr
            var c = col + dc
            while (r in 0 until size && c in 0 until size && board[r][c] == player) {
                count++
                r += dr
                c += dc
            }
            if (r in 0 until size && c in 0 until size && board[r][c] == EMPTY) openEnds++

            r = row - dr
            c = col - dc
            while (r in 0 until size && c in 0 until size && board[r][c] == player) {
                count++
                r -= dr
                c -= dc
            }
            if (r in 0 until size && c in 0 until size && board[r][c] == EMPTY) openEnds++

            total += when {
                count >= 5 -> 1_000_000L
                count == 4 && openEnds == 2 -> 120_000L
                count == 4 && openEnds == 1 -> 14_000L
                count == 3 && openEnds == 2 -> 12_000L
                count == 3 && openEnds == 1 -> 1_500L
                count == 2 && openEnds == 2 -> 800L
                count == 2 && openEnds == 1 -> 120L
                else -> 10L
            }
        }
        return total
    }

    private fun findWinningLine(row: Int, col: Int, player: Int): List<Pair<Int, Int>> {
        for ((dr, dc) in DIRS) {
            val line = mutableListOf(row to col)
            var r = row + dr
            var c = col + dc
            while (r in 0 until size && c in 0 until size && board[r][c] == player) {
                line.add(r to c)
                r += dr
                c += dc
            }
            r = row - dr
            c = col - dc
            while (r in 0 until size && c in 0 until size && board[r][c] == player) {
                line.add(0, r to c)
                r -= dr
                c -= dc
            }
            if (line.size >= 5) return line
        }
        return emptyList()
    }
}
