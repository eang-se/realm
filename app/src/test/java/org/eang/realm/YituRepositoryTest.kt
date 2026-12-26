package org.eang.realm

import org.eang.realm.data.repository.YituRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class YituRepositoryTest {

    private val repo = YituRepository()

    @Test
    fun getSources_filtersR18ByDefault() {
        val safe = repo.getSources(includeR18 = false)
        val all = repo.getSources(includeR18 = true)
        assertTrue(safe.none { it.isR18 })
        assertTrue(all.any { it.isR18 })
        assertTrue(all.size > safe.size)
    }

    @Test
    fun parseBingJson_extractsTitleCopyrightAndAbsoluteUrl() {
        val json = """
            {
              "images": [{
                "enddate": "20261226",
                "url": "/th?id=OHR.Snow_1920x1080.jpg",
                "title": "冬日雪景",
                "copyright": "Snow Scene (© Photographer)"
              }]
            }
        """.trimIndent()
        val img = repo.parseBingJson(json, repo.findSource("bing"), "u1")
        assertEquals("https://cn.bing.com/th?id=OHR.Snow_1920x1080.jpg", img.imageUrl)
        assertEquals("冬日雪景", img.title)
        assertEquals("Bing 2026-12-26", img.sourceName)
        assertEquals("1920×1080", img.resolution)
    }

    @Test
    fun parseDmoeAndBtstuAndXjh_parseValidUrls() {
        val dmoe = repo.parseDmoeJson(
            """{"code":200,"imgurl":"https://example.com/a.jpg","width":"1920","height":"1080"}""",
            repo.findSource("dmoe"),
            "u2"
        )
        assertEquals("https://example.com/a.jpg", dmoe.imageUrl)
        assertEquals("1920×1080", dmoe.resolution)

        val btstu = repo.parseBtstuJson(
            """{"code":"200","imgurl":"https:\/\/img.btstu.cn\/test.jpg","width":"1920","height":"1080"}""",
            repo.findSource("btstu"),
            "u3"
        )
        assertEquals("https://img.btstu.cn/test.jpg", btstu.imageUrl)

        val xjh = repo.parseXjhJson(
            """{"error":0,"img":"//img.xjh.me/img/test.jpg","result":200}""",
            repo.findSource("xjh"),
            "u4"
        )
        assertEquals("https://img.xjh.me/img/test.jpg", xjh.imageUrl)
    }

    @Test
    fun parseR10086Json_extractsTokenUrl() {
        val img = repo.parseR10086Json(
            """{"url":"https:\/\/api.r10086.com\/test.php?token=abc"}""",
            repo.findSource("r10086"),
            "u5",
            "原神"
        )
        assertEquals("https://api.r10086.com/test.php?token=abc", img.imageUrl)
        assertEquals("樱道 · 原神", img.sourceName)
        assertEquals(listOf("原神"), img.tags)
    }

    @Test
    fun parseLoliconAndBooru_extractMetadata() {
        val lolicon = repo.parseLoliconJson(
            """
            {
              "error": "",
              "data": [{
                "pid": 123456,
                "title": "星空",
                "author": "画师A",
                "width": 1600,
                "height": 2000,
                "tags": ["Original", "Sky"],
                "urls": {"regular": "https://i.pixiv.nl/img.jpg"}
              }]
            }
            """.trimIndent(),
            repo.findSource("lolicon_sfw"),
            "u6",
            isR18 = false
        )
        assertEquals("https://i.pixiv.nl/img.jpg", lolicon.imageUrl)
        assertEquals("星空", lolicon.title)
        assertTrue(lolicon.author.contains("123456"))
        assertEquals("1600×2000", lolicon.resolution)
        assertFalse(lolicon.isR18)

        val booru = repo.parseBooruJson(
            """[{"id":999,"tags":"anime sky cloud","width":2560,"height":1440,"author":"user1","jpeg_url":"https://files.yande.re/img.jpg"}]""",
            repo.findSource("yandere_r18"),
            "u7",
            isR18 = true,
            randomIndex = 0
        )
        assertEquals("https://files.yande.re/img.jpg", booru.imageUrl)
        assertEquals("#999", booru.title)
        assertEquals("2560×1440", booru.resolution)
        assertTrue(booru.isR18)
    }

    @Test(expected = IOException::class)
    fun parseLolicon_emptyDataThrows() {
        repo.parseLoliconJson("""{"error":"","data":[]}""", repo.findSource("lolicon_sfw"), "u8", false)
    }
}
