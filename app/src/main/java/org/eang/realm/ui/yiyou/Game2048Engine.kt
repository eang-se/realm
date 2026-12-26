package org.eang.realm.ui.yiyou

import kotlin.random.Random

class Game2048Engine(
    val size: Int = 4,
    private val random: Random = Random.Default
) {
    enum class Direction { LEFT, RIGHT, UP, DOWN }

    private var grid = Array(size) { IntArray(size) }
    private var prevGrid: Array<IntArray>? = null
    private var prevScore: Int = 0

    var score: Int = 0
        private set

    init {
        reset()
    }

    fun valueAt(row: Int, col: Int): Int = grid[row][col]

    fun canUndo(): Boolean = prevGrid != null

    fun reset() {
        grid = Array(size) { IntArray(size) }
        prevGrid = null
        prevScore = 0
        score = 0
        spawnTile()
        spawnTile()
    }

    fun loadBoard(values: Array<IntArray>, initialScore: Int = 0) {
        grid = Array(size) { r -> values[r].copyOf() }
        prevGrid = null
        score = initialScore
    }

    fun undo(): Boolean {
        val snap = prevGrid ?: return false
        grid = Array(size) { r -> snap[r].copyOf() }
        score = prevScore
        prevGrid = null
        return true
    }

    fun move(direction: Direction): Boolean {
        val snapshot = Array(size) { r -> grid[r].copyOf() }
        val oldScore = score
        var moved = false

        for (i in 0 until size) {
            val line = IntArray(size) { j ->
                when (direction) {
                    Direction.LEFT -> grid[i][j]
                    Direction.RIGHT -> grid[i][size - 1 - j]
                    Direction.UP -> grid[j][i]
                    Direction.DOWN -> grid[size - 1 - j][i]
                }
            }
            val merged = mergeLine(line)
            for (j in 0 until size) {
                val r = when (direction) {
                    Direction.LEFT, Direction.RIGHT -> i
                    Direction.UP -> j
                    Direction.DOWN -> size - 1 - j
                }
                val c = when (direction) {
                    Direction.LEFT -> j
                    Direction.RIGHT -> size - 1 - j
                    Direction.UP, Direction.DOWN -> i
                }
                if (grid[r][c] != merged[j]) {
                    moved = true
                    grid[r][c] = merged[j]
                }
            }
        }

        if (moved) {
            prevGrid = snapshot
            prevScore = oldScore
            spawnTile()
        }
        return moved
    }

    private fun mergeLine(line: IntArray): IntArray {
        val nonZero = line.filter { it != 0 }.toMutableList()
        val result = IntArray(size)
        var outIdx = 0
        var i = 0
        while (i < nonZero.size) {
            if (i + 1 < nonZero.size && nonZero[i] == nonZero[i + 1]) {
                val mergedVal = nonZero[i] * 2
                result[outIdx++] = mergedVal
                score += mergedVal
                i += 2
            } else {
                result[outIdx++] = nonZero[i]
                i += 1
            }
        }
        return result
    }

    fun isGameOver(): Boolean {
        for (r in 0 until size) {
            for (c in 0 until size) {
                val v = grid[r][c]
                if (v == 0) return false
                if (r + 1 < size && grid[r + 1][c] == v) return false
                if (c + 1 < size && grid[r][c + 1] == v) return false
            }
        }
        return true
    }

    fun hasReached2048(): Boolean {
        for (r in 0 until size) {
            for (c in 0 until size) {
                if (grid[r][c] >= 2048) return true
            }
        }
        return false
    }

    private fun spawnTile() {
        val empties = mutableListOf<Pair<Int, Int>>()
        for (r in 0 until size) {
            for (c in 0 until size) {
                if (grid[r][c] == 0) empties.add(r to c)
            }
        }
        if (empties.isEmpty()) return
        val (r, c) = empties[random.nextInt(empties.size)]
        grid[r][c] = if (random.nextInt(10) == 0) 4 else 2
    }
}
