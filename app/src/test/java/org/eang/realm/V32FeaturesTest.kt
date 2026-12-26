package org.eang.realm

import org.eang.realm.core.download.RealmDownloadManager
import org.eang.realm.data.legal.LegalRepository
import org.eang.realm.data.legal.RealmLegalDocs
import org.eang.realm.data.repository.FenfanRepository
import org.eang.realm.data.repository.HanqiRepository
import org.eang.realm.data.repository.YiyouRepository
import org.eang.realm.ui.tools.ExpressionEvaluator
import org.eang.realm.ui.tools.TextCodecEngine
import org.eang.realm.ui.yiyou.MinesweeperEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class V32FeaturesTest {

    @Test
    fun expressionEvaluator_handlesArithmeticFunctionsAndErrors() {
        assertEquals("80.5", ExpressionEvaluator.format(
            ExpressionEvaluator.evaluate("(12+8)*sqrt(16) + sin(30)").getOrThrow()
        ))
        assertEquals("8", ExpressionEvaluator.format(
            ExpressionEvaluator.evaluate("2^3").getOrThrow()
        ))
        assertTrue(ExpressionEvaluator.evaluate("10/0").isFailure)
    }

    @Test
    fun textCodecAndDateAndRadix_workAccurately() {
        val b64 = TextCodecEngine.base64Encode("之境3.3")
        assertEquals("之境3.3", TextCodecEngine.base64Decode(b64).getOrThrow())

        val radix = TextCodecEngine.convertRadix("255", 10).getOrThrow()
        assertEquals("11111111", radix[2])
        assertEquals("FF", radix[16])

        assertEquals(365L, TextCodecEngine.daysBetween("2025-01-01", "2026-01-01").getOrThrow())
        assertEquals("2026-01-11", TextCodecEngine.addDays("2026-01-01", 10).getOrThrow())
        assertEquals(32, TextCodecEngine.hash("realm", "MD5").length)
        assertEquals(64, TextCodecEngine.hash("realm", "SHA-256").length)
    }

    @Test
    fun minesweeper_safeFirstClickAndFlagToggle() {
        val ms = MinesweeperEngine(10, 9, 14, Random(123))
        assertTrue(ms.reveal(5, 4))
        assertFalse(ms.isMine(5, 4))
        assertTrue(ms.isRevealed(5, 4))
        assertTrue(ms.toggleFlag(0, 0))
        assertEquals(13, ms.flagsRemaining())
    }

    @Test
    fun ageAnimeParser_extractsHomeDetailAndPlayerIframe() {
        val repo = FenfanRepository()
        val homeHtml = """
            <div class="video_item">
              <div class="video_item--image"><img data-original="https://img.example.com/c1.jpg" /><span class="video_item--info">第12集</span></div>
              <div class="video_item-title"><a href="http://www.agedm.io/detail/20260159">轻松熊</a></div>
            </div>
            <div class="tab-pane" id="week-1-pane"><ul><li><a href="/detail/20260307">来自远方</a><div class="title_sub">00:00 第12集</div></li></ul></div>
        """.trimIndent()
        val home = repo.parseHomeHtml(homeHtml, "https://www.age.tv")
        assertEquals(1, home.recentAnime.size)
        assertEquals("20260159", home.recentAnime.first().id)
        assertEquals("轻松熊", home.recentAnime.first().title)
        assertEquals(1, home.weeklySchedule[1]?.size)

        val detailHtml = """
            <h2 class="video_detail_title">轻松熊</h2>
            <div class="video_detail_desc">治愈番剧<br/>第二行</div>
            <button data-bs-target="#playlist-source-xigua">VIP 西瓜</button>
            <div id="playlist-source-xigua"><ul><li><a href="/play/20260159/1/1" class="video_detail_spisode_link">第01集</a></li></ul></div>
        """.trimIndent()
        val detail = repo.parseDetailHtml("20260159", detailHtml)
        assertEquals("轻松熊", detail.title)
        assertEquals(1, detail.playLines.size)
        assertEquals("/play/20260159/1/1", detail.playLines.first().episodes.first().playPath)

        val iframe = repo.parsePlayerIframeUrl("""<iframe src="https://player.example.com/?url=abc&amp;v=1"></iframe>""")
        assertEquals("https://player.example.com/?url=abc&v=1", iframe)
    }

    @Test
    fun legalSyncAndCleanCatalogConstraints_holdStrictly() {
        // Real-time legal JSON parsing
        val parsed = LegalRepository.parseJson(
            """{"version":202612263,"effectiveDate":"2026年12月26日","summaryForDialog":"摘要","githubUrl":"https://github.com/eang-se","sections":[{"id":"g","shortTitle":"总则","title":"总则","body":"正文"}]}""",
            isRemoteSynced = true
        )
        assertEquals(202612263, parsed.version)
        assertTrue(parsed.isRemoteSynced)
        assertEquals(1, parsed.sections.size)

        // Legal rules
        assertFalse(RealmLegalDocs.summaryForDialog.contains("R18"))
        assertTrue(RealmLegalDocs.summaryForDialog.contains("BkI.OL"))
        assertTrue(RealmLegalDocs.sections.none { it.body.contains("海纳云") })
        assertEquals("safe_file.apk", RealmDownloadManager.sanitizeFileName("safe/file.apk"))

        // B Games direct engine launch & zero login-gated games/tools
        val pvz = YiyouRepository.games.first { it.id == "cubk_pvz" }
        assertTrue(pvz.url.contains("/games/games/pvz/"))
        assertTrue(pvz.url.contains("game=../../r2/pvz/"))
        assertTrue(YiyouRepository.games.none { it.url.contains("cg.163.com") || it.url.contains("4399.com") })
        assertTrue(HanqiRepository.builtInTools.none { it.url.contains("kuaiduizuoye") || it.url.contains("wanxiang") })
    }
}
