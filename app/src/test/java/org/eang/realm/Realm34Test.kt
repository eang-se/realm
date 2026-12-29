package org.eang.realm

import org.eang.realm.data.repository.YiyouRepository
import org.eang.realm.ui.main.Entry
import org.eang.realm.ui.tools.RandomizerEngine
import org.eang.realm.ui.tools.TextCodecEngine
import org.eang.realm.ui.yiyou.Controls
import org.eang.realm.ui.yiyou.gameArt
import org.eang.realm.ui.yiyou.profile
import org.junit.Assert.*
import org.junit.Test

class Realm34Test {
    private val games = YiyouRepository.games
    private fun scheme(id: String) = games.single { it.id == "cubk_$id" }.profile().controls

    @Test fun profilesArePerGame() {
        assertEquals(Controls.RPG, scheme("undertale"))
        assertEquals(Controls.RPG, scheme("deltarune"))
        assertEquals(Controls.TOUCH, scheme("pvz"))
        assertEquals(Controls.TOUCH, scheme("slaythespire"))
        assertEquals(Controls.WASD, scheme("katanazero"))
        assertEquals(Controls.STRATEGY, scheme("ra2"))
        assertTrue("Shift" in scheme("th06").actions)
        assertTrue(Controls.entries.all { it.actions.isEmpty() || it.actions.size == 6 })
    }

    @Test fun routeIdsAndArtAreDistinct() {
        assertEquals(games.size, games.distinctBy { it.id }.size)
        assertEquals(games.size, games.distinctBy { gameArt(it) }.size)
        assertTrue(games.none { ',' in it.id })
    }

    @Test fun findByTitleBadgeAndAlias() {
        val game = games.single { it.id == "cubk_pvz" }
        val entry = Entry(game.id, game.title, game.subtitle, 0, "游戏", game = game)
        assertTrue(entry.matches(" PVZ  植物 "))
        assertTrue(entry.matches("wasm 游戏"))
        assertFalse(entry.matches("植物 2048"))
    }

    @Test fun datesRejectImpossibleDays() {
        assertTrue(TextCodecEngine.daysBetween("2026-02-29", "2026-03-01").isFailure)
        assertEquals(1L, TextCodecEngine.daysBetween("2024-02-29", "2024-03-01").getOrThrow())
        assertEquals(-1L, TextCodecEngine.daysBetween("2025-03-10", "2025-03-09").getOrThrow())
    }

    @Test fun maxIntIsSelectable() {
        assertEquals(listOf(Int.MAX_VALUE), RandomizerEngine.drawIntegers(Int.MAX_VALUE, Int.MAX_VALUE, 1, false).getOrThrow())
        assertEquals(50, RandomizerEngine.drawIntegers(Int.MIN_VALUE, Int.MAX_VALUE, 50, true).getOrThrow().distinct().size)
    }

    @Test fun textRoundTrip() {
        val text = "之境☀"
        assertEquals(text, TextCodecEngine.base64Decode(TextCodecEngine.base64Encode(text)).getOrThrow())
        assertTrue(TextCodecEngine.base64Decode("***").isFailure)
    }
}
