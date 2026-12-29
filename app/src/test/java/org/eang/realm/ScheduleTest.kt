package org.eang.realm

import java.io.IOException
import java.util.Calendar
import kotlinx.coroutines.test.runTest
import org.eang.realm.data.repository.FenfanRepository
import org.eang.realm.data.repository.Season
import org.eang.realm.ui.main.Anthology
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ScheduleTest {
    @get:Rule val temp = TemporaryFolder()

    private val html = """
        <table><tr><td class="date2">周三 (水)</td></tr></table>
        <div><div class="div_date"><p class="imgtext4">23:15~</p><p class="imgep">(全12话)</p>
        <img data-src="https://i0.hdslb.com/x.jpg"></div>
        <table><tr><td class="date_title__">白云<br>之旅</td></tr></table></div>
        <table><tr><td class="date2">网络放送 &amp; 其他</td></tr></table>
        <div><div class="div_date_"><img src="http://invalid.local/a.jpg"></div>
        <table><tr><td class="date_title_">花与风</td><td><p class="pmfs2">12/30放送</p></td></tr></table></div>
        <div><img data-src="https://i0.hdslb.com/x.jpg"></div>
        <div><table><tr><td class="title_main_r"><p class="title_cn_r1">白云之旅</p>
        <p class="title_jp_r1">雲の旅</p></td><td class="type_tag_r">旅行/日常</td>
        <td class="cast_r">小云<br>小风</td></tr></table></div>
    """.trimIndent()

    @Test fun seasonTransitions() {
        val winter = Season(2027, 0)
        assertEquals("202610", winter.shift(-1).key)
        assertEquals("202704", winter.shift(1).key)
        for (month in 0..11) {
            assertEquals(month / 3, Season.current(Calendar.getInstance().apply { set(2026, month, 5) }).quarter)
        }
    }

    @Test fun mergesCreditsWithoutCollectingPlayerLinks() {
        val rows = FenfanRepository.parse(html)
        assertEquals(2, rows.size)
        val entry = rows.first()
        assertEquals("周三", entry.weekday)
        assertEquals("白云之旅", entry.signature)
        assertEquals("23:15", entry.time)
        assertEquals("全12话", entry.episode)
        assertTrue(entry.matches("小云 日常 白云之旅"))
        assertTrue(entry.matches("雲の旅"))
        assertFalse(entry.matches("旅行 天空"))
        assertEquals("网络放送", rows.last().weekday)
        assertEquals("12/30放送", rows.last().time)
        assertTrue(rows.last().image.isEmpty())
        assertTrue(FenfanRepository.parse("<html>maintenance</html>").isEmpty())
    }

    @Test fun fallsBackToGoodCacheWhenRemoteChanges() = runTest {
        var calls = 0
        val repo = FenfanRepository(temp.root) { url ->
            calls++
            if (!url.endsWith("/202610/")) throw IOException()
            if (calls == 1) html else "<html>not a schedule</html>"
        }
        val quarter = Season(2026, 3)
        val first = repo.load(quarter)
        assertFalse(first.cached)
        assertTrue(repo.load(quarter).cached)
        assertEquals(1, calls)
        val last = repo.load(quarter, force = true)
        assertTrue(last.stale)
        assertEquals(first.entries, last.entries)
        assertTrue(runCatching { repo.load(quarter.shift(1)) }.exceptionOrNull() is IOException)
    }

    @Test fun verseIdsAreStableAndAttributionIsPresent() {
        val verses = Anthology.verses
        assertEquals(verses.size, verses.distinctBy { it.id }.size)
        assertEquals(verses.size, verses.distinctBy { it.text }.size)
        assertTrue(verses.all { it.source.isNotBlank() && it.author.isNotBlank() })
    }
}
