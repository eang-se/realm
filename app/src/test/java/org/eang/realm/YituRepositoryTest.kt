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
    fun sources_areUniquePerProviderAndHaveChannels() {
        val sources = repo.getSources()
        assertEquals(sources.size, sources.map { it.id }.toSet().size)
        assertTrue(sources.size >= 10)
        assertTrue(sources.all { it.channels.isNotEmpty() })

        // Verify R18 channels are gated cleanly inside their single provider
        val lolicon = repo.findSource("lolicon")
        val safeCh = repo.getVisibleChannels(lolicon, includeR18 = false)
        val allCh = repo.getVisibleChannels(lolicon, includeR18 = true)
        assertTrue(safeCh.none { it.isR18 })
        assertTrue(allCh.any { it.isR18 })
        assertTrue(lolicon.needsProxy)
        assertFalse(repo.findSource("birdpaper").needsProxy)
        assertFalse(repo.findSource("alcy").needsProxy)
    }

    @Test
    fun parseBingAndBirdPaper_extractUrlsAndTitles() {
        val bingJson = """
            {
              "images": [{
                "startdate": "20261226",
                "urlbase": "/th?id=OHR.Snow",
                "title": "冬日雪景",
                "copyright": "Snow Scene (© Photographer)"
              }]
            }
        """.trimIndent()
        val bingList = repo.parseBingBatch(bingJson, repo.findSource("bing"))
        assertEquals("https://cn.bing.com/th?id=OHR.Snow_UHD.jpg", bingList.first().imageUrl)
        assertEquals("https://cn.bing.com/th?id=OHR.Snow_800x480.jpg", bingList.first().previewUrl)
        assertEquals("冬日雪景", bingList.first().title)

        val bpJson = """{"errno":0,"data":{"list":[{"id":"101","url":"http://cdn.birdpaper.cn/a.jpg","tag":"雪山风光"}]}}"""
        val bpSrc = repo.findSource("birdpaper")
        val bpList = repo.parseBirdPaperBatch(bpJson, bpSrc, bpSrc.channels.first())
        assertEquals("https://cdn.birdpaper.cn/a.jpg", bpList.first().imageUrl)
        assertEquals("雪山风光", bpList.first().title)
    }

    @Test
    fun parseWallhavenArticAndNasa_coverNonAnimeDiverseSources() {
        val whSrc = repo.findSource("wallhaven")
        val whList = repo.parseWallhavenBatch(
            """{"data":[{"id":"k8rgd6","path":"https://w.wallhaven.cc/full/k8/wallhaven-k8rgd6.jpg","thumbs":{"large":"https://th.wallhaven.cc/lg/k8/k8rgd6.jpg"},"dimension_x":3840,"dimension_y":2160,"resolution":"3840x2160"}]}""",
            whSrc,
            whSrc.channels.first()
        )
        assertEquals("https://w.wallhaven.cc/full/k8/wallhaven-k8rgd6.jpg", whList.first().imageUrl)
        assertEquals("https://th.wallhaven.cc/lg/k8/k8rgd6.jpg", whList.first().previewUrl)
        assertEquals(3840, whList.first().width)

        val artSrc = repo.findSource("artic")
        val artList = repo.parseArticBatch(
            """{"data":[{"id":42,"title":"Starry Night","artist_title":"Van Gogh","image_id":"abc-123"}]}""",
            artSrc,
            artSrc.channels.first()
        )
        assertEquals("https://www.artic.edu/iiif/2/abc-123/full/1686,/0/default.jpg", artList.first().imageUrl)
        assertEquals("Starry Night", artList.first().title)

        val nasaSrc = repo.findSource("nasa")
        val nasaList = repo.parseNasaBatch(
            """{"collection":{"items":[{"data":[{"nasa_id":"N1","title":"Carina Nebula"}],"links":[{"render":"image","href":"https://images-assets.nasa.gov/image/N1/N1~thumb.jpg"}]}]}}""",
            nasaSrc,
            nasaSrc.channels.first()
        )
        assertEquals("https://images-assets.nasa.gov/image/N1/N1~medium.jpg", nasaList.first().imageUrl)
        assertEquals("Carina Nebula", nasaList.first().title)
    }

    @Test
    fun parseLoliconAndYandere_extractPreviewAndFullMetadata() {
        val lSrc = repo.findSource("lolicon")
        val lList = repo.parseLoliconBatch(
            """{"error":"","data":[{"pid":123456,"title":"星空","author":"画师A","width":1600,"height":2000,"r18":false,"urls":{"regular":"https://i.pixiv.nl/reg.jpg","original":"https://i.pixiv.nl/orig.jpg"}}]}""",
            lSrc,
            lSrc.channels.first()
        )
        assertEquals("https://i.pixiv.nl/orig.jpg", lList.first().imageUrl)
        assertEquals("https://i.pixiv.nl/reg.jpg", lList.first().previewUrl)
        assertEquals("1600×2000", lList.first().resolution)

        val ySrc = repo.findSource("yandere")
        val yList = repo.parseYandereBatch(
            """[{"id":999,"tags":"anime sky","width":2560,"height":1440,"author":"u1","preview_url":"https://files.yande.re/prev.jpg","sample_url":"https://files.yande.re/samp.jpg"}]""",
            ySrc,
            ySrc.channels.last()
        )
        assertEquals("https://files.yande.re/samp.jpg", yList.first().imageUrl)
        assertEquals("https://files.yande.re/prev.jpg", yList.first().previewUrl)
        assertTrue(yList.first().isR18)
    }

    @Test(expected = IOException::class)
    fun parseLolicon_emptyDataThrows() {
        val lSrc = repo.findSource("lolicon")
        repo.parseLoliconBatch("""{"error":"","data":[]}""", lSrc, lSrc.channels.first())
    }
}
