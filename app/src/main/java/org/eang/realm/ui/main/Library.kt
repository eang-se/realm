package org.eang.realm.ui.main

import android.content.Context
import android.content.Intent
import org.eang.realm.R
import org.eang.realm.core.storage.PreferencesManager as Prefs
import org.eang.realm.data.model.*
import org.eang.realm.data.repository.HanqiRepository
import org.eang.realm.data.repository.YiyouRepository
import org.eang.realm.ui.about.*
import org.eang.realm.ui.browser.BrowserActivity
import org.eang.realm.ui.fenfan.FenfanActivity
import org.eang.realm.ui.gallery.LocalGalleryActivity
import org.eang.realm.ui.hanqi.HanqiActivity
import org.eang.realm.ui.tools.DownloadManagerActivity
import org.eang.realm.ui.tools.ToolsActivity
import org.eang.realm.ui.yanyin.YanyinActivity
import org.eang.realm.ui.yitu.YituActivity
import org.eang.realm.ui.yiyou.YiyouActivity
import org.eang.realm.ui.yiyou.gameArt

data class EntryIconStyle(
    val iconRes: Int,
    val tintRes: Int?,
    val bgRes: Int,
    val paddingDp: Int = 10
)

data class Entry(
    val id: String, val title: String, val detail: String, val art: Int, val group: String = "频道",
    val saved: Boolean = false, val image: YituImage? = null, val quote: QuoteItem? = null,
    val bookmark: BookmarkItem? = null, val tool: HanqiTool? = null, val game: GameItem? = null
) {
    fun matches(query: String): Boolean {
        val haystack = listOf(title, detail, group, game?.badge, game?.id, image?.tags, tool?.url, quote?.author)
            .filterNotNull().joinToString(" ").lowercase()
        return query.trim().lowercase().split(Regex("\\s+")).all { it in haystack }
    }
}

object Library {
    private fun store(c: Context) = c.getSharedPreferences("realm_library", Context.MODE_PRIVATE)
    val defaults = listOf("tools", "fenfan", "gallery", "downloads")
    val tabs = listOf("单位换算", "随机决策", "科学计算", "编码文本", "进制色值", "日期倒数", "番茄专注")
    private val tips = listOf("长度、温度、质量与存储", "抽号、抛硬币、随机选择", "计算器 · 三角函数与表达式",
        "Base64、URL、哈希与字数统计", "RGB、HEX 调色板与进制转换", "日期间隔与天数推算", "番茄钟 · 倒计时与休息")
    private val toolIcons = listOf(
        R.drawable.home_convert to R.color.accentYituBg, R.drawable.home_dice to R.color.accentYiyouBg,
        R.drawable.home_calc to R.color.accentYanyinBg, R.drawable.home_code to R.color.accentHanqiBg,
        R.drawable.home_palette to R.color.accentToolsBg, R.drawable.home_days to R.color.accentGalleryBg,
        R.drawable.home_focus to R.color.accentFenfanBg
    )
    private val base = listOf(
        Entry("yitu", "一图", "壁纸与插画", R.drawable.emoji_camera_with_flash),
        Entry("yiyou", "弋游", "游戏大厅", R.drawable.emoji_video_game),
        Entry("yanyin", "言音", "阅读与声音", R.drawable.emoji_headphone),
        Entry("hanqi", "函启", "在线工具", R.drawable.emoji_globe_with_meridians),
        Entry("tools", "工具箱", "离线实用工具", R.drawable.emoji_wrench),
        Entry("fenfan", "新番表", "季度排期与在追", R.drawable.emoji_calendar),
        Entry("gallery", "本地图库", "查看已保存的图片", R.drawable.emoji_artist_palette),
        Entry("downloads", "下载管理", "查看进度、重试与打开文件", R.drawable.emoji_rocket),
        Entry("essay", "诗文阅读", "今日诗词与短文", R.drawable.emoji_open_book),
        Entry("sound", "环境音", "怡音 · 离线白噪声", R.drawable.emoji_headphone),
        Entry("cache", "缓存管理", "清理缓存与调整空间上限", R.drawable.emoji_wrench),
        Entry("about", "设置与关于", "启动密码、缓存、更新与协议", R.drawable.emoji_compass)
    ) + tabs.mapIndexed { i, title -> Entry("tab$i", title, tips[i], toolIcons[i].first, "离线工具") }

    fun iconStyle(entry: Entry): EntryIconStyle = when {
        entry.game != null -> {
            val bg = when (entry.game.category) {
                GameCategory.NATIVE -> R.color.accentGalleryBg
                GameCategory.CUBK -> R.color.accentYiyouBg
                GameCategory.CASUAL -> R.color.accentYituBg
                GameCategory.ARCADE -> R.color.accentYanyinBg
                GameCategory.ALL -> R.color.brandPrimaryContainer
            }
            EntryIconStyle(entry.art, null, bg, paddingDp = 7)
        }
        entry.image != null -> EntryIconStyle(R.drawable.home_landscape, null, R.color.accentYituBg, paddingDp = 6)
        entry.quote != null -> EntryIconStyle(R.drawable.home_book, null, R.color.accentYanyinBg, paddingDp = 6)
        entry.bookmark != null -> EntryIconStyle(R.drawable.ic_vec_bookmark, R.color.brandPrimary, R.color.brandPrimaryContainer)
        entry.tool != null -> EntryIconStyle(R.drawable.home_plane, null, R.color.accentHanqiBg, paddingDp = 6)
        entry.id.startsWith("tab") -> EntryIconStyle(entry.art, null,
            toolIcons.firstOrNull { it.first == entry.art }?.second ?: R.color.accentToolsBg, paddingDp = 6)
        else -> when (entry.id) {
            "yitu" -> EntryIconStyle(R.drawable.home_landscape, null, R.color.accentYituBg, paddingDp = 6)
            "yiyou" -> EntryIconStyle(R.drawable.home_game, null, R.color.accentYiyouBg, paddingDp = 6)
            "sound" -> EntryIconStyle(R.drawable.home_sound, null, R.color.accentYanyinBg, paddingDp = 6)
            "yanyin", "essay" -> EntryIconStyle(R.drawable.home_book, null, R.color.accentYanyinBg, paddingDp = 6)
            "fenfan" -> EntryIconStyle(R.drawable.home_schedule, null, R.color.accentFenfanBg, paddingDp = 6)
            "tools", "cache" -> EntryIconStyle(R.drawable.home_kit, null, R.color.accentToolsBg, paddingDp = 6)
            "hanqi" -> EntryIconStyle(R.drawable.home_plane, null, R.color.accentHanqiBg, paddingDp = 6)
            "gallery", "cover" -> EntryIconStyle(R.drawable.home_album, null, R.color.accentGalleryBg, paddingDp = 6)
            "downloads" -> EntryIconStyle(R.drawable.home_download, null, R.color.brandPrimaryContainer, paddingDp = 6)
            "saved" -> EntryIconStyle(R.drawable.ic_vec_favorite, R.color.dangerColor, R.color.dangerContainer)
            "pins" -> EntryIconStyle(R.drawable.ic_vec_tune, R.color.accentTools, R.color.accentToolsBg)
            "history" -> EntryIconStyle(R.drawable.ic_vec_explore, R.color.accentYitu, R.color.accentYituBg)
            "about" -> EntryIconStyle(R.drawable.ic_vec_info, R.color.brandPrimary, R.color.brandPrimaryContainer)
            "license" -> EntryIconStyle(R.drawable.home_book, null, R.color.accentToolsBg, paddingDp = 6)
            else -> EntryIconStyle(R.drawable.ic_vec_info, R.color.textColorSecondary, R.color.surfaceCardVariant)
        }
    }

    fun favorites(c: Context): Set<String> = store(c).getStringSet("stars", emptySet()).orEmpty().toSet()
    fun toggle(c: Context, id: String) {
        val old = favorites(c)
        store(c).edit().putStringSet("stars", if (id in old) old - id else old + id).apply()
    }
    fun historyEnabled(c: Context) = store(c).getBoolean("historyOn", true)
    fun enableHistory(c: Context, enable: Boolean) {
        store(c).edit().putBoolean("historyOn", enable).apply()
    }
    fun recent(c: Context) = store(c).getString("recent", "").orEmpty().split(',').filter { it.isNotEmpty() }
    fun record(c: Context, id: String) {
        if (!historyEnabled(c) || id in listOf("about","cache")) return
        val parent = when {
            id.startsWith("tab") -> "tools"
            id.startsWith("link_") -> "hanqi"
            YiyouRepository.games.any { it.id == id } -> "yiyou"
            id in listOf("essay", "sound") -> "yanyin"
            else -> ""
        }
        val ids = (listOf(id) + recent(c)).filterNot { it == parent }.distinct().take(30)
        store(c).edit().putString("recent", ids.joinToString(",")).apply()
    }
    fun clear(c: Context) = store(c).edit().remove("recent").apply()
    fun pinnable(entries: List<Entry>) = entries.filterNot { it.id in setOf("yitu", "yiyou", "yanyin", "hanqi", "about", "cache") }
    fun shortcuts(c: Context, entries: List<Entry>): List<Entry> {
        val index = pinnable(entries).associateBy { it.id }
        return (store(c).getString("pins", "").orEmpty().split(',') + defaults)
            .distinct().mapNotNull(index::get).take(4)
    }
    fun pin(c: Context, old: List<Entry>, slot: Int, item: Entry) {
        val ids = old.map { it.id }.toMutableList()
        val index = ids.indexOf(item.id)
        if (index >= 0) ids[index] = ids[slot]
        ids[slot] = item.id
        store(c).edit().putString("pins", ids.joinToString(",")).apply()
    }
    fun reset(c: Context) = store(c).edit().remove("pins").apply()

    private fun mergeLegacyTools(c: Context) {
        val data = store(c)
        if (data.getBoolean("mergedTools", false)) return
        val aliases = mapOf("link_native_unit" to "tab0", "link_native_random" to "tab1")
        val edits = data.edit()
        for (key in listOf("recent", "pins")) {
            val ids = data.getString(key, null) ?: continue
            edits.putString(key, ids.split(',').map { aliases[it] ?: it }.distinct().joinToString(","))
        }
        val old = Prefs.getHanqiFavoriteIds(c)
        val stars = favorites(c) + aliases.filterKeys { it.removePrefix("link_") in old }.values
        edits.putStringSet("stars", stars).putBoolean("mergedTools", true).apply()
    }

    fun catalog(c: Context): List<Entry> {
        mergeLegacyTools(c)
        val stars = favorites(c)
        val sites = Prefs.getHanqiFavoriteIds(c)
        return base.map { it.copy(saved = it.id in stars) } +
            YiyouRepository.games.map {
                Entry(it.id, it.title, it.category.displayName + " · " + it.subtitle, gameArt(it), "游戏", it.id in stars, game = it)
            } + (Prefs.getCustomHanqiTools(c) + HanqiRepository.builtInTools).map {
                Entry("link_" + it.id, it.title, it.description, R.drawable.emoji_globe_with_meridians, "函启", it.id in sites, tool = it)
            }
    }

    fun collection(c: Context, entries: List<Entry>) = buildList {
        addAll(entries.filter { it.saved })
        Prefs.getYituFavorites(c).filter { !it.isR18 || Prefs.isR18Unlocked(c) }.forEach {
            add(Entry("image_" + it.id, it.title.ifBlank { it.sourceName },
                listOf(it.sourceName, it.author, it.resolution).filter(String::isNotBlank).joinToString(" · "),
                R.drawable.emoji_camera_with_flash, "图片", true, image = it))
        }
        Prefs.getFavoriteQuotes(c).forEach {
            add(Entry("quote_" + it.id, it.text, it.credit(), R.drawable.emoji_open_book, "语录", true, quote = it))
        }
        Prefs.getBookmarks(c).forEach {
            add(Entry("bookmark_" + it.url, it.title, it.url, R.drawable.emoji_compass, "书签", true, bookmark = it))
        }
    }

    fun toggle(c: Context, entry: Entry) {
        when {
            entry.tool != null -> Prefs.toggleHanqiFavorite(c, entry.tool.id)
            entry.image != null -> Prefs.removeYituFavorite(c, entry.image.id)
            entry.quote != null -> Prefs.toggleFavoriteQuote(c, entry.quote)
            entry.bookmark != null -> Prefs.removeBookmark(c, entry.bookmark.url)
            else -> toggle(c, entry.id)
        }
    }

    fun open(c: Context, entry: Entry) {
        if (entry.bookmark != null) {
            BrowserActivity.open(c, entry.bookmark.url, entry.title)
            return
        }
        record(c, entry.id)
        when {
            entry.game != null -> YiyouActivity.play(c, entry.game)
            entry.tool != null -> HanqiActivity.launchTool(c, entry.tool)
            entry.id.startsWith("tab") -> ToolsActivity.open(c, entry.id.drop(3).toInt())
            else -> {
                val activity = when (entry.id) {
                    "yitu" -> YituActivity::class.java
                    "yiyou" -> YiyouActivity::class.java
                    "yanyin", "essay", "sound" -> YanyinActivity::class.java
                    "fenfan" -> FenfanActivity::class.java
                    "gallery" -> LocalGalleryActivity::class.java
                    "hanqi" -> HanqiActivity::class.java
                    "tools" -> ToolsActivity::class.java
                    "downloads" -> DownloadManagerActivity::class.java
                    "cache" -> CacheManagerActivity::class.java
                    else -> AboutActivity::class.java
                }
                c.startActivity(Intent(c, activity).putExtra("section", when (entry.id) {
                    "essay" -> 1
                    "sound" -> 2
                    else -> 0
                }))
            }
        }
    }
}

fun QuoteItem.credit() = listOf(author, source).filter(String::isNotBlank).joinToString(" · ").ifBlank { "言音" }
