package org.eang.realm.data.repository

import okhttp3.OkHttpClient
import org.eang.realm.core.network.NetworkClient
import org.eang.realm.data.model.AnimeCard
import org.eang.realm.data.model.AnimeDetail
import org.eang.realm.data.model.AnimeEpisode
import org.eang.realm.data.model.AnimePlayLine
import org.eang.realm.data.model.FenfanNotice
import org.eang.realm.data.model.QuickSite
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder

data class AgeHomeData(
    val baseUrl: String,
    val recentAnime: List<AnimeCard>,
    val weeklySchedule: Map<Int, List<AnimeCard>> // 1..7 (Mon..Sun)
)

class FenfanRepository(
    private val client: OkHttpClient = NetworkClient.httpClient,
    private val noticeEndpoint: String = NOTICE_URL
) {
    companion object {
        const val NOTICE_URL = "https://project.eang.fun/realm/notice.json"
        const val DEFAULT_AGE_URL = "https://www.age.tv"
        private const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }

    suspend fun fetchNotice(): FenfanNotice {
        return runCatching {
            val body = NetworkClient.getString("$noticeEndpoint?t=${System.currentTimeMillis()}", client)
            parseNotice(body)
        }.getOrElse {
            FenfanNotice(enabled = true, ageMainUrl = DEFAULT_AGE_URL, announcement = "")
        }
    }

    internal fun parseNotice(body: String): FenfanNotice {
        val json = JSONObject(body)
        val enabled = json.optBoolean("enabled", true)
        val rawUrl = json.optString("ageMainUrl", DEFAULT_AGE_URL).trim()
        val url = if (rawUrl.isBlank() || rawUrl.contains("agedm.io")) DEFAULT_AGE_URL else rawUrl
        val announcement = json.optString("announcement", "").trim()
        return FenfanNotice(enabled = enabled, ageMainUrl = url.trimEnd('/'), announcement = announcement)
    }

    suspend fun fetchHome(baseUrl: String = DEFAULT_AGE_URL): AgeHomeData {
        val host = baseUrl.trimEnd('/')
        val html = fetchWithFallback(listOf("$host/", "$DEFAULT_AGE_URL/"))
        return parseHomeHtml(html, host)
    }

    suspend fun searchAnime(query: String, baseUrl: String = DEFAULT_AGE_URL): List<AnimeCard> {
        val enc = URLEncoder.encode(query.trim(), "UTF-8")
        val host = baseUrl.trimEnd('/')
        val html = fetchWithFallback(listOf("$host/search?query=$enc", "$DEFAULT_AGE_URL/search?query=$enc"))
        return parseSearchHtml(html)
    }

    suspend fun fetchAnimeDetail(animeId: String, baseUrl: String = DEFAULT_AGE_URL): AnimeDetail {
        val host = baseUrl.trimEnd('/')
        val html = fetchWithFallback(listOf("$host/detail/$animeId", "$DEFAULT_AGE_URL/detail/$animeId"))
        return parseDetailHtml(animeId, html)
    }

    suspend fun resolvePlayerUrl(playPath: String, baseUrl: String = DEFAULT_AGE_URL): String {
        val host = baseUrl.trimEnd('/')
        val path = if (playPath.startsWith("http")) playPath else "$host$playPath"
        val html = fetchDesktopHtml(path)
        return parsePlayerIframeUrl(html) ?: path
    }

    private suspend fun fetchDesktopHtml(url: String): String {
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val req = okhttp3.Request.Builder()
                .url(url)
                .header("User-Agent", DESKTOP_UA)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "zh-CN,zh;q=0.9")
                .header("Referer", "$DEFAULT_AGE_URL/")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
                resp.body?.string().orEmpty()
            }
        }
    }

    private suspend fun fetchWithFallback(urls: List<String>): String {
        var lastErr: Throwable? = null
        for (u in urls.distinct()) {
            try {
                val res = fetchDesktopHtml(u)
                if (res.contains("/detail/") || res.contains("video_detail_title") || res.contains("cata_video_item")) {
                    return res
                }
            } catch (t: Throwable) {
                lastErr = t
            }
        }
        throw IOException(lastErr?.message ?: "无法连接 AGE 动漫源")
    }

    internal fun parseHomeHtml(html: String, baseUrl: String): AgeHomeData {
        // Parse video_item cards
        val cards = mutableListOf<AnimeCard>()
        val seenIds = mutableSetOf<String>()
        val cardRegex = Regex(
            """<div\s+class="video_item"[^>]*>(.*?)</div>\s*</div>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        val coverRegex = Regex("""data-original="([^"]+)"""")
        val badgeRegex = Regex("""video_item--info[^>]*>(.*?)</span>""", RegexOption.DOT_MATCHES_ALL)
        val linkRegex = Regex("""href="[^"]*/detail/(\d+)"[^>]*>(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)

        for (m in cardRegex.findAll(html)) {
            val block = m.groupValues[1]
            val lm = linkRegex.find(block) ?: continue
            val id = lm.groupValues[1]
            if (!seenIds.add(id)) continue
            val title = cleanHtmlText(lm.groupValues[2])
            if (title.isBlank()) continue
            val cover = cleanUrl(coverRegex.find(block)?.groupValues?.get(1).orEmpty())
            val badge = cleanHtmlText(badgeRegex.find(block)?.groupValues?.get(1).orEmpty())
            cards += AnimeCard(id = id, title = title, coverUrl = cover, badge = badge)
        }

        // Parse weekly schedule panes (week-1-pane .. week-7-pane)
        val weekly = mutableMapOf<Int, List<AnimeCard>>()
        val liRegex = Regex("""<li[^>]*>(.*?)</li>""", RegexOption.DOT_MATCHES_ALL)
        val subRegex = Regex("""title_sub[^>]*>(.*?)</div>""", RegexOption.DOT_MATCHES_ALL)
        for (day in 1..7) {
            val paneRegex = Regex(
                """id="week-$day-pane"[^>]*>(.*?)</ul>""",
                setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
            )
            val paneHtml = paneRegex.find(html)?.groupValues?.get(1) ?: continue
            val dayItems = mutableListOf<AnimeCard>()
            for (li in liRegex.findAll(paneHtml)) {
                val lb = li.groupValues[1]
                val lm = linkRegex.find(lb) ?: continue
                val id = lm.groupValues[1]
                val title = cleanHtmlText(lm.groupValues[2])
                val sub = cleanHtmlText(subRegex.find(lb)?.groupValues?.get(1).orEmpty())
                if (title.isNotBlank()) {
                    dayItems += AnimeCard(id = id, title = title, coverUrl = "", badge = sub)
                }
            }
            if (dayItems.isNotEmpty()) weekly[day] = dayItems
        }

        return AgeHomeData(baseUrl = baseUrl, recentAnime = cards, weeklySchedule = weekly)
    }

    internal fun parseSearchHtml(html: String): List<AnimeCard> {
        val list = mutableListOf<AnimeCard>()
        val seen = mutableSetOf<String>()
        val blockRegex = Regex(
            """<div\s+class="card\s+cata_video_item[^"]*"[^>]*>(.*?)<div\s+class="video_btns""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        val coverRegex = Regex("""data-original="([^"]+)"""")
        val statusRegex = Regex("""video_play_status[^>]*>(.*?)</span>""", RegexOption.DOT_MATCHES_ALL)
        val titleRegex = Regex("""card-title[^>]*>\s*<a[^>]*href="[^"]*/detail/(\d+)"[^>]*>(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)
        val infoRegex = Regex("""video_detail_info[^>]*>(.*?)</div>""", RegexOption.DOT_MATCHES_ALL)

        for (m in blockRegex.findAll(html)) {
            val b = m.groupValues[1]
            val tm = titleRegex.find(b) ?: continue
            val id = tm.groupValues[1]
            if (!seen.add(id)) continue
            val title = cleanHtmlText(tm.groupValues[2])
            val cover = cleanUrl(coverRegex.find(b)?.groupValues?.get(1).orEmpty())
            val badge = cleanHtmlText(statusRegex.find(b)?.groupValues?.get(1).orEmpty())
            val infos = infoRegex.findAll(b).map { cleanHtmlText(it.groupValues[1]) }.take(2).joinToString(" · ")
            list += AnimeCard(id = id, title = title, coverUrl = cover, badge = badge, subtitle = infos)
        }

        // Fallback simpler match if page structure varies
        if (list.isEmpty()) {
            val simpleLink = Regex("""href="[^"]*/detail/(\d+)"[^>]*>([^<]{2,60})</a>""")
            for (m in simpleLink.findAll(html)) {
                val id = m.groupValues[1]
                val title = cleanHtmlText(m.groupValues[2])
                if (title.isNotBlank() && seen.add(id)) {
                    list += AnimeCard(id = id, title = title, coverUrl = "")
                }
            }
        }
        return list
    }

    internal fun parseDetailHtml(animeId: String, html: String): AnimeDetail {
        val title = cleanHtmlText(
            Regex("""<h2[^>]*class="video_detail_title"[^>]*>(.*?)</h2>""", RegexOption.DOT_MATCHES_ALL)
                .find(html)?.groupValues?.get(1).orEmpty()
        ).ifBlank { "番剧 #$animeId" }

        val cover = cleanUrl(
            Regex("""video_detail_cover.*?data-original="([^"]+)"""", RegexOption.DOT_MATCHES_ALL)
                .find(html)?.groupValues?.get(1)
                ?: Regex("""data-original="([^"]*covers[^"]+)"""").find(html)?.groupValues?.get(1)
                ?: ""
        )

        val desc = cleanHtmlText(
            Regex("""video_detail_desc[^>]*>(.*?)</div>""", RegexOption.DOT_MATCHES_ALL)
                .find(html)?.groupValues?.get(1).orEmpty()
        ).ifBlank { "暂无简介" }

        val metas = Regex("""detail_imform_list[^>]*>(.*?)</ul>""", RegexOption.DOT_MATCHES_ALL)
            .find(html)?.groupValues?.get(1)
            ?.let { ul ->
                Regex("""<li[^>]*>(.*?)</li>""", RegexOption.DOT_MATCHES_ALL)
                    .findAll(ul)
                    .map { cleanHtmlText(it.groupValues[1]) }
                    .filter { it.isNotBlank() }
                    .take(8)
                    .toList()
            }.orEmpty()

        // Extract play lines & episode lists
        val lineTabRegex = Regex(
            """data-bs-target="#(playlist-source-[^"]+)"[^>]*>(.*?)</button>""",
            RegexOption.DOT_MATCHES_ALL
        )
        val epRegex = Regex(
            """<a\s+href="(/play/\d+/\d+/\d+)"[^>]*class="video_detail_spisode_link"[^>]*>(.*?)</a>""",
            RegexOption.DOT_MATCHES_ALL
        )

        val lines = mutableListOf<AnimePlayLine>()
        for (tab in lineTabRegex.findAll(html)) {
            val paneId = tab.groupValues[1]
            val lineName = cleanHtmlText(tab.groupValues[2]).ifBlank { "线路 ${lines.size + 1}" }
            val paneStart = html.indexOf("id=\"$paneId\"")
            if (paneStart < 0) continue
            val ulEnd = html.indexOf("</ul>", paneStart).takeIf { it > paneStart } ?: continue
            val paneSlice = html.substring(paneStart, ulEnd)
            val eps = epRegex.findAll(paneSlice).map { em ->
                AnimeEpisode(
                    title = cleanHtmlText(em.groupValues[2]),
                    playPath = em.groupValues[1]
                )
            }.toList()
            if (eps.isNotEmpty()) lines += AnimePlayLine(lineName, eps)
        }

        // Fallback if tab matching missed
        if (lines.isEmpty()) {
            val allEps = epRegex.findAll(html).map { em ->
                AnimeEpisode(title = cleanHtmlText(em.groupValues[2]), playPath = em.groupValues[1])
            }.distinctBy { it.playPath }.toList()
            if (allEps.isNotEmpty()) lines += AnimePlayLine("默认线路", allEps)
        }

        return AnimeDetail(
            id = animeId,
            title = title,
            coverUrl = cover,
            description = desc,
            metaLines = metas,
            playLines = lines
        )
    }

    internal fun parsePlayerIframeUrl(html: String): String? {
        val m = Regex("""<iframe[^>]+src="(https?://[^"]+)"""", RegexOption.IGNORE_CASE).find(html)
        return m?.groupValues?.get(1)?.let { cleanUrl(it) }
    }

    private fun cleanUrl(raw: String): String =
        raw.replace("&amp;", "&").trim()

    private fun cleanHtmlText(raw: String): String =
        raw.replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""<[^>]+>"""), "")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace(Regex("""[ \t]+"""), " ")
            .trim()

    fun getQuickSites(ageMainUrl: String): List<QuickSite> {
        val base = ageMainUrl.trimEnd('/')
        return listOf(
            QuickSite("AGE 动漫网页版", "原站网页浏览模式", "$base/"),
            QuickSite("Bangumi 番组计划", "评分、资料与追番目录", "https://bgm.tv/"),
            QuickSite("萌娘百科", "二次元作品与角色百科", "https://mzh.moegirl.org.cn/Mainpage")
        )
    }
}
