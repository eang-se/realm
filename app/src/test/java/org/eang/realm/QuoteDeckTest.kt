package org.eang.realm

import org.eang.realm.ui.main.Anthology
import org.eang.realm.ui.yanyin.QuoteDeck
import org.junit.Assert.*
import org.junit.Test

class QuoteDeckTest {
    private val verses = Anthology.verses

    @Test fun returningToAlreadyReadPagesDoesNotConsumePrefetch() {
        val deck = QuoteDeck()
        assertNull(deck.previous())
        deck.append(verses[0])
        deck.append(verses[1])
        deck.pending = verses[2]
        assertEquals(verses[0], deck.previous())
        assertEquals(verses[1], deck.next { error("no replacement needed") })
        assertEquals(verses[2], deck.next { error("already prefetched") })
        assertEquals(3, deck.number)
        deck.pending = verses[2]
        assertEquals(verses[3], deck.next { verses[3] })
    }

    @Test fun boundedHistoryKeepsPageNumbersAndIsolatesCategories() {
        val deck = QuoteDeck()
        repeat(100) { deck.append(verses[it % verses.size]) }
        assertEquals(100, deck.number)
        repeat(79) { assertNotNull(deck.previous()) }
        assertFalse(deck.canGoBack)
        assertEquals(21, deck.number)
        deck.pending = verses.first()
        deck.select("i")
        assertEquals(0, deck.number)
        assertNull(deck.pending)
        assertNull(deck.current)
    }
}
