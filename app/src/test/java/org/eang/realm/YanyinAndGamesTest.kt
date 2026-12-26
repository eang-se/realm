package org.eang.realm

import org.eang.realm.data.repository.YanyinRepository
import org.eang.realm.ui.yiyou.Game2048Engine
import org.eang.realm.ui.yiyou.GomokuEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class YanyinAndGamesTest {

    @Test
    fun yanyinParsers_extractHitokotoPoemAndEssay() {
        val repo = YanyinRepository()

        val quote = repo.parseHitokotoJson(
            """{"uuid":"abc","hitokoto":"山河远阔","type":"d","from":"三体","from_who":"刘慈欣"}"""
        )
        assertEquals("山河远阔", quote.text)
        assertEquals("三体", quote.source)
        assertEquals("刘慈欣", quote.author)
        assertEquals("文学", quote.category)

        val poem = repo.parseJinrishiciJson(
            """{"data":{"content":"床前明月光","origin":{"title":"静夜思","dynasty":"唐代","author":"李白","content":["床前明月光，","疑是地上霜。"]}}}"""
        )
        assertEquals("静夜思", poem.title)
        assertEquals("唐代 · 李白", poem.author)
        assertTrue(poem.isPoem)
        assertTrue(poem.content.contains("疑是地上霜"))

        val essay = repo.parseXygengJson(
            """{"code":200,"data":{"tag":"微光","name":"作者A","origin":"随笔","content":"第一句。第二句。"}}"""
        )
        assertEquals("微光", essay.title)
        assertEquals("作者A", essay.author)
        assertFalse(essay.isPoem)
    }

    @Test
    fun gomokuEngine_detectsFiveInRowAndAiBlocks() {
        val game = GomokuEngine(15)
        // Black creates 4 in a row on row 7 (cols 3,4,5,6); White plays elsewhere
        assertTrue(game.place(7, 3))
        assertTrue(game.place(0, 0))
        assertTrue(game.place(7, 4))
        assertTrue(game.place(0, 1))
        assertTrue(game.place(7, 5))
        assertTrue(game.place(0, 2))
        assertTrue(game.place(7, 6))
        // Now it's White's turn: AI MUST block at (7,2) or (7,7)!
        val aiBlock = game.chooseAiMove()
        assertNotNull(aiBlock)
        assertTrue("AI should block open-4, got $aiBlock", aiBlock == (7 to 2) || aiBlock == (7 to 7))

        // Reset and verify diagonal 5-in-a-row win
        game.reset()
        for (i in 0 until 4) {
            assertTrue(game.place(i, i))
            assertTrue(game.place(14, i))
        }
        assertTrue(game.place(4, 4))
        assertEquals(GomokuEngine.BLACK, game.winner)
        assertEquals(5, game.winningLine.size)
        assertTrue(game.isGameOver())

        // Undo clears win state
        assertTrue(game.undo(1))
        assertEquals(GomokuEngine.EMPTY, game.winner)
        assertFalse(game.isGameOver())
    }

    @Test
    fun game2048Engine_mergesScoresAndUndoes() {
        val game = Game2048Engine(4, Random(1))
        game.loadBoard(
            arrayOf(
                intArrayOf(2, 2, 4, 0),
                intArrayOf(0, 0, 0, 0),
                intArrayOf(0, 0, 0, 0),
                intArrayOf(0, 0, 0, 0)
            )
        )
        assertTrue(game.move(Game2048Engine.Direction.LEFT))
        assertEquals(4, game.valueAt(0, 0))
        assertEquals(4, game.valueAt(0, 1))
        assertEquals(4, game.score)
        assertTrue(game.canUndo())

        assertTrue(game.undo())
        assertEquals(2, game.valueAt(0, 0))
        assertEquals(2, game.valueAt(0, 1))
        assertEquals(0, game.score)
    }
}
