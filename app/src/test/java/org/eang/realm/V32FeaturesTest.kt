package org.eang.realm

import org.eang.realm.core.download.RealmDownloadManager
import org.eang.realm.data.legal.RealmLegalDocs
import org.eang.realm.data.repository.YituRepository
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
        val b64 = TextCodecEngine.base64Encode("之境3.2")
        assertEquals("之境3.2", TextCodecEngine.base64Decode(b64).getOrThrow())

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
    fun yituSources_proxyFlagsAndLegalConstraints() {
        val repo = YituRepository()
        assertTrue(repo.findSource("yandere_safe").needsProxy)
        assertTrue(repo.findSource("konachan_safe").needsProxy)
        assertFalse(repo.findSource("lolicon_sfw").needsProxy)
        assertFalse(repo.findSource("alcy_moe").needsProxy)

        val safebooru = repo.parseSafebooruBatch(
            """[{"id":123,"directory":"4000","image":"abc.jpg","width":800,"height":1200}]""",
            repo.findSource("safebooru")
        )
        assertEquals("https://safebooru.org/images/4000/abc.jpg", safebooru.first().imageUrl)

        // Verify legal rules requested by user
        assertFalse(RealmLegalDocs.summaryForDialog.contains("R18"))
        assertTrue(RealmLegalDocs.summaryForDialog.contains("BkI.OL"))
        assertTrue(RealmLegalDocs.sections.none { it.body.contains("海纳云") })
        assertEquals("safe_file.apk", RealmDownloadManager.sanitizeFileName("safe/file.apk"))
    }
}
