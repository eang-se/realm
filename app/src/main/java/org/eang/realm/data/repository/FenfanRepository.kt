package org.eang.realm.data.repository

import java.io.File
import java.io.IOException
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.eang.realm.core.network.NetworkClient
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

data class Season(val year: Int, val quarter: Int) {
    init { require(quarter in 0..3) }
    val key get() = year.toString() + (1 + quarter * 3).toString().padStart(2, '0')
    val label get() = "${year} 年 ${1 + quarter * 3} 月"
    fun shift(count: Int): Season {
        val number = year * 4 + quarter + count
        return Season(number / 4, number % 4)
    }
    companion object {
        fun current(now: Calendar = Calendar.getInstance()) =
            Season(now.get(Calendar.YEAR), now.get(Calendar.MONTH) / 3)
    }
}

data class Premiere(
    val title: String, val day: Int, val time: String, val episode: String, val image: String,
    val original: String, val genre: String, val debut: String, val staff: String, val cast: String
) {
    val weekday get() = if (day in 1..7) "周" + "一二三四五六日"[day - 1] else "网络放送"
    val signature get() = title.filterNot(Char::isWhitespace)
    fun matches(query: String): Boolean {
        val text = listOf(title, original, genre, staff, cast).joinToString("").filterNot(Char::isWhitespace)
        return query.trim().split(Regex("\\s+")).all { text.contains(it, true) }
    }
}

data class Schedule(val entries: List<Premiere>, val cached: Boolean, val stale: Boolean = false)

class FenfanRepository(
    private val directory: File,
    private val fetch: suspend (String) -> String = { NetworkClient.getString(it) }
) {
    companion object {
        private val lock = Mutex()
        private const val TTL = 6 * 60 * 60 * 1000L
        private fun Element.field(selector: String) = selectFirst(selector)?.text().orEmpty().trim()
        private fun lines(element: Element?, separator: String): String {
            val cell = element?.clone() ?: return ""
            cell.select("br").forEach { it.after("∎") }
            return cell.text().split("∎").map { it.trim() }.filter { it.isNotBlank() }.joinToString(separator)
        }
        private fun poster(node: Element?): String {
            val raw = node?.attr("data-src")?.ifBlank { node.attr("src") }.orEmpty()
            val url = (if (raw.startsWith("//")) "https:$raw" else raw).toHttpUrlOrNull() ?: return ""
            return if (url.isHttps && (url.host.endsWith(".hdslb.com") || url.host == "yuc.wiki")) url.toString() else ""
        }

        // The weekly grid and the production credits use different ordering.
        fun parse(html: String): List<Premiere> {
            val document = Jsoup.parse(html)
            val credits = document.select("td[class^=title_main]").mapNotNull { cell ->
                val table = cell.closest("table") ?: return@mapNotNull null
                val image = poster(table.parent()?.previousElementSibling()?.selectFirst("img"))
                val title = cell.field("[class^=title_cn]").filterNot(Char::isWhitespace)
                Triple(image, title, table)
            }
            val byCover = credits.filter { it.first.isNotBlank() }.groupBy { it.first }
            val byTitle = credits.associate { it.second to it.third }
            var day = -1
            val entries = mutableListOf<Premiere>()
            for (node in document.select(".date2, .div_date, .div_date_")) {
                if (node.hasClass("date2")) {
                    val label = node.text()
                    day = when {
                        label.startsWith("周") -> "一二三四五六日".indexOf(label.getOrNull(1) ?: ' ') + 1
                        "网络" in label || "其他" in label -> 0
                        else -> -1
                    }
                    continue
                }
                if (day < 0) continue
                val box = node.parent() ?: continue
                val title = box.field("[class^=date_title]")
                if (title.isBlank()) continue
                val image = poster(node.selectFirst("img"))
                val detail = byTitle[title.filterNot(Char::isWhitespace)] ?: byCover[image]?.singleOrNull()?.third
                fun value(selector: String) = detail?.field(selector).orEmpty()
                val slot = box.field("[class^=imgtext], [class^=pmfs]").trimEnd('~', '～')
                val info = box.field("[class^=imgep], .pmex").trim('(', ')', '（', '）').replace("~", " 起")
                entries += Premiere(title, day, slot, info, image,
                    value("[class^=title_jp]"), value("[class^=type_tag]"), value("[class^=broadcast]"),
                    lines(detail?.selectFirst("[class^=staff]"), "\n"),
                    lines(detail?.selectFirst("[class^=cast]"), " · "))
            }
            return entries.distinctBy { it.day to it.signature }
        }
    }

    suspend fun load(season: Season, force: Boolean = false): Schedule = withContext(Dispatchers.IO) {
        lock.withLock {
            val file = File(directory, "season-${season.key}.html")
            val old = if (file.isFile) runCatching { parse(file.readText()) }.getOrNull().orEmpty() else emptyList()
            if (!force && old.isNotEmpty() && System.currentTimeMillis() - file.lastModified() in 0 until TTL)
                return@withLock Schedule(old, cached = true)
            try {
                val html = fetch("https://yuc.wiki/${season.key}/")
                val data = parse(html)
                if (data.isEmpty()) throw IOException("No schedule")
                // A failed refresh must never evict the last readable schedule.
                runCatching {
                    directory.mkdirs()
                    val tmp = File(directory, "${file.name}.tmp")
                    tmp.writeText(html)
                    if (!tmp.renameTo(file)) tmp.delete()
                }
                Schedule(data, cached = false)
            } catch (e: IOException) {
                if (old.isEmpty()) throw e
                Schedule(old, cached = true, stale = true)
            }
        }
    }
}
