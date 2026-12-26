package org.eang.realm.ui.yiyou

import kotlin.random.Random

class MinesweeperEngine(
    val rows: Int = 10,
    val cols: Int = 9,
    val mineCount: Int = 14,
    private val random: Random = Random.Default
) {
    private val mines = Array(rows) { BooleanArray(cols) }
    private val revealed = Array(rows) { BooleanArray(cols) }
    private val flagged = Array(rows) { BooleanArray(cols) }
    private val adjacent = Array(rows) { IntArray(cols) }

    var generated = false
        private set
    var gameOver = false
        private set
    var won = false
        private set

    fun isMine(r: Int, c: Int) = mines[r][c]
    fun isRevealed(r: Int, c: Int) = revealed[r][c]
    fun isFlagged(r: Int, c: Int) = flagged[r][c]
    fun adjacentCount(r: Int, c: Int) = adjacent[r][c]

    fun flagsRemaining(): Int {
        var used = 0
        for (r in 0 until rows) for (c in 0 until cols) if (flagged[r][c]) used++
        return mineCount - used
    }

    fun reset() {
        for (r in 0 until rows) {
            mines[r].fill(false)
            revealed[r].fill(false)
            flagged[r].fill(false)
            adjacent[r].fill(0)
        }
        generated = false
        gameOver = false
        won = false
    }

    fun toggleFlag(r: Int, c: Int): Boolean {
        if (gameOver || revealed[r][c]) return false
        flagged[r][c] = !flagged[r][c]
        return true
    }

    fun reveal(r: Int, c: Int): Boolean {
        if (gameOver || revealed[r][c] || flagged[r][c]) return false
        if (!generated) {
            generateMinesAvoiding(r, c)
            generated = true
        }
        if (mines[r][c]) {
            revealed[r][c] = true
            gameOver = true
            won = false
            for (i in 0 until rows) for (j in 0 until cols) if (mines[i][j]) revealed[i][j] = true
            return true
        }
        floodReveal(r, c)
        checkWin()
        return true
    }

    private fun generateMinesAvoiding(safeR: Int, safeC: Int) {
        val pool = mutableListOf<Pair<Int, Int>>()
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                if (kotlin.math.abs(r - safeR) <= 1 && kotlin.math.abs(c - safeC) <= 1) continue
                pool.add(r to c)
            }
        }
        pool.shuffle(random)
        val count = mineCount.coerceAtMost(pool.size)
        for (i in 0 until count) {
            val (mr, mc) = pool[i]
            mines[mr][mc] = true
        }
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                if (mines[r][c]) continue
                var n = 0
                for (dr in -1..1) for (dc in -1..1) {
                    val nr = r + dr
                    val nc = c + dc
                    if (nr in 0 until rows && nc in 0 until cols && mines[nr][nc]) n++
                }
                adjacent[r][c] = n
            }
        }
    }

    private fun floodReveal(startR: Int, startC: Int) {
        val queue = ArrayDeque<Pair<Int, Int>>()
        queue.addLast(startR to startC)
        revealed[startR][startC] = true
        while (queue.isNotEmpty()) {
            val (r, c) = queue.removeFirst()
            if (adjacent[r][c] != 0) continue
            for (dr in -1..1) {
                for (dc in -1..1) {
                    val nr = r + dr
                    val nc = c + dc
                    if (nr in 0 until rows && nc in 0 until cols &&
                        !revealed[nr][nc] && !flagged[nr][nc] && !mines[nr][nc]
                    ) {
                        revealed[nr][nc] = true
                        queue.addLast(nr to nc)
                    }
                }
            }
        }
    }

    private fun checkWin() {
        var safeUnrevealed = 0
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                if (!mines[r][c] && !revealed[r][c]) safeUnrevealed++
            }
        }
        if (safeUnrevealed == 0) {
            gameOver = true
            won = true
        }
    }
}
