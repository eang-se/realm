package org.eang.realm

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.eang.realm.core.storage.ImageSaver
import org.eang.realm.data.repository.FenfanRepository
import org.eang.realm.data.repository.UpdateRepository
import org.eang.realm.ui.browser.BrowserUrlUtils
import org.eang.realm.ui.tools.RandomizerEngine
import org.eang.realm.ui.tools.UnitConverterEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ToolsAndBrowserTest {

    @Test
    fun unitConverter_handlesLengthTemperatureAndStorage() {
        val lenUnits = UnitConverterEngine.getUnits(UnitConverterEngine.Category.LENGTH)
        val m = lenUnits.first { it.id == "m" }
        val km = lenUnits.first { it.id == "km" }
        assertEquals("1.5", UnitConverterEngine.formatValue(
            UnitConverterEngine.convert(UnitConverterEngine.Category.LENGTH, 1500.0, m, km)
        ))

        val tempUnits = UnitConverterEngine.getUnits(UnitConverterEngine.Category.TEMPERATURE)
        val c = tempUnits.first { it.id == "c" }
        val f = tempUnits.first { it.id == "f" }
        val k = tempUnits.first { it.id == "k" }
        assertEquals("212", UnitConverterEngine.formatValue(
            UnitConverterEngine.convert(UnitConverterEngine.Category.TEMPERATURE, 100.0, c, f)
        ))
        assertEquals("273.15", UnitConverterEngine.formatValue(
            UnitConverterEngine.convert(UnitConverterEngine.Category.TEMPERATURE, 0.0, c, k)
        ))

        val storageUnits = UnitConverterEngine.getUnits(UnitConverterEngine.Category.STORAGE)
        val gb = storageUnits.first { it.id == "gb" }
        val mb = storageUnits.first { it.id == "mb" }
        assertEquals("1024", UnitConverterEngine.formatValue(
            UnitConverterEngine.convert(UnitConverterEngine.Category.STORAGE, 1.0, gb, mb)
        ))
    }

    @Test
    fun randomizer_drawsUniqueAndValidatesBounds() {
        val ok = RandomizerEngine.drawIntegers(1, 10, 5, unique = true, random = Random(42))
        assertTrue(ok.isSuccess)
        val list = ok.getOrThrow()
        assertEquals(5, list.size)
        assertEquals(5, list.toSet().size)
        assertTrue(list.all { it in 1..10 })

        val badRange = RandomizerEngine.drawIntegers(10, 5, 1, unique = true)
        assertTrue(badRange.isFailure)

        val tooManyUnique = RandomizerEngine.drawIntegers(1, 3, 4, unique = true)
        assertTrue(tooManyUnique.isFailure)

        val picked = RandomizerEngine.pickOption("拉面，寿司\n烤肉", random = Random(7))
        assertTrue(picked.isSuccess)
        assertTrue(picked.getOrThrow() in setOf("拉面", "寿司", "烤肉"))
    }

    @Test
    fun browserUrlUtils_normalizesDomainsAndSearchQueries() {
        assertEquals("https://trace.moe", BrowserUrlUtils.normalizeInput("trace.moe"))
        assertEquals("http://example.com/a", BrowserUrlUtils.normalizeInput("http://example.com/a"))
        assertTrue(BrowserUrlUtils.normalizeInput("动漫推荐").startsWith("https://m.baidu.com/s?word="))
        assertTrue(BrowserUrlUtils.isWebScheme("https://www.agedm.io/"))
        assertFalse(BrowserUrlUtils.isWebScheme("baiduboxapp://open"))
    }

    @Test
    fun imageSaver_detectsMagicBytesCorrectly() {
        val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0, 0, 0, 0, 0, 0, 0, 0)
        assertEquals("image/png" to "png", ImageSaver.detectMimeAndExt(pngHeader, "https://x/img"))

        val webpHeader = "RIFF0000WEBP".toByteArray()
        assertEquals("image/webp" to "webp", ImageSaver.detectMimeAndExt(webpHeader, "https://x/img"))

        val jpgHeader = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0, 0, 0, 0, 0, 0, 0, 0, 0)
        assertEquals("image/jpeg" to "jpg", ImageSaver.detectMimeAndExt(jpgHeader, "https://x/img"))
    }

    @Test
    fun updateAndFenfanRepositories_parseRemoteJson() = runTest {
        val server = MockWebServer()
        server.enqueue(
            MockResponse().setBody(
                """{"versionCode":300001,"versionName":"3.0.1","updateTime":"2026-12-26","apkUrl":"https://project.eang.fun/a.apk","updateLog":"修复问题"}"""
            )
        )
        server.enqueue(
            MockResponse().setBody(
                """{"enabled":true,"ageMainUrl":"https://www.agedm.io/","announcement":"节点正常"}"""
            )
        )
        server.start()
        try {
            val updateRepo = UpdateRepository(updateEndpoint = server.url("/update.json").toString())
            val info = updateRepo.fetchLatest()
            assertEquals(300001, info.versionCode)
            assertEquals("3.0.1", info.versionName)
            assertEquals("修复问题", info.updateLog)

            val fenfanRepo = FenfanRepository(noticeEndpoint = server.url("/notice.json").toString())
            val notice = fenfanRepo.fetchNotice()
            assertTrue(notice.enabled)
            assertEquals("https://www.agedm.io/", notice.ageMainUrl)
            assertEquals("节点正常", notice.announcement)
        } finally {
            server.shutdown()
        }
    }
}
