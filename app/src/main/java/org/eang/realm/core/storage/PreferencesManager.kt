package org.eang.realm.core.storage

import android.content.Context
import android.content.res.Configuration
import android.content.SharedPreferences
import androidx.appcompat.app.AppCompatDelegate
import org.eang.realm.data.model.BookmarkItem
import org.eang.realm.data.model.HanqiCategory
import org.eang.realm.data.model.HanqiTool
import org.eang.realm.data.model.QuoteItem
import org.eang.realm.data.model.YituImage
import org.json.JSONArray
import org.json.JSONObject

object PreferencesManager {

    private const val PREFS_NAME = "realm_v3_prefs"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_R18_UNLOCKED = "r18_unlocked"
    private const val KEY_LAST_YITU_SOURCE = "last_yitu_source"
    private const val KEY_LAST_R10_TAG = "last_r10_tag"
    private const val KEY_YITU_FAVORITES = "yitu_favorites"
    private const val KEY_HANQI_FAVORITES = "hanqi_favorites"
    private const val KEY_HANQI_CUSTOM_TOOLS = "hanqi_custom_tools"
    private const val KEY_BOOKMARKS = "browser_bookmarks"
    private const val KEY_FAVORITE_QUOTES = "favorite_quotes"
    private const val KEY_BEST_2048 = "best_2048_score"
    private const val KEY_APP_LOCK_PIN = "app_lock_pin"
    private const val KEY_LEGAL_ACCEPTED_VERSION = "legal_accepted_version"
    private const val KEY_AUTO_CHECK_UPDATE = "auto_check_update"
    private const val KEY_SKIPPED_UPDATE_VERSION = "skipped_update_version"
    private const val KEY_CACHED_LEGAL_JSON = "cached_legal_json"
    private const val KEY_LAST_YITU_CATEGORY = "last_yitu_category"

    const val THEME_LIGHT = 0
    const val THEME_DARK = 1
    const val THEME_SYSTEM = 2

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getThemeMode(context: Context): Int = prefs(context).getInt(KEY_THEME_MODE, THEME_LIGHT)

    fun isNightMode(context: Context): Boolean =
        context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    fun setThemeMode(context: Context, mode: Int) {
        prefs(context).edit().putInt(KEY_THEME_MODE, mode).apply()
        applyThemeMode(mode)
    }

    fun toggleLightDark(context: Context): Boolean {
        val nextDark = !isNightMode(context)
        setThemeMode(context, if (nextDark) THEME_DARK else THEME_LIGHT)
        return nextDark
    }

    fun applySavedTheme(context: Context) {
        applyThemeMode(getThemeMode(context))
    }

    private fun applyThemeMode(mode: Int) {
        val delegateMode = when (mode) {
            THEME_DARK -> AppCompatDelegate.MODE_NIGHT_YES
            THEME_SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            else -> AppCompatDelegate.MODE_NIGHT_NO
        }
        AppCompatDelegate.setDefaultNightMode(delegateMode)
    }

    fun isR18Unlocked(context: Context): Boolean = prefs(context).getBoolean(KEY_R18_UNLOCKED, false)

    fun setR18Unlocked(context: Context, unlocked: Boolean) {
        prefs(context).edit().putBoolean(KEY_R18_UNLOCKED, unlocked).apply()
    }

    fun getLastYituSource(context: Context): String =
        prefs(context).getString(KEY_LAST_YITU_SOURCE, "birdpaper") ?: "birdpaper"

    fun setLastYituSource(context: Context, sourceId: String) {
        prefs(context).edit().putString(KEY_LAST_YITU_SOURCE, sourceId).apply()
    }

    fun getLastYituCategory(context: Context): String =
        prefs(context).getString(KEY_LAST_YITU_CATEGORY, "all") ?: "all"

    fun setLastYituCategory(context: Context, categoryKey: String) {
        prefs(context).edit().putString(KEY_LAST_YITU_CATEGORY, categoryKey).apply()
    }

    fun getLastR10Tag(context: Context): String =
        prefs(context).getString(KEY_LAST_R10_TAG, "所有分类") ?: "所有分类"

    fun setLastR10Tag(context: Context, tag: String) {
        prefs(context).edit().putString(KEY_LAST_R10_TAG, tag).apply()
    }

    // --- Yitu Favorites ---

    fun getYituFavorites(context: Context): List<YituImage> {
        val raw = prefs(context).getString(KEY_YITU_FAVORITES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val tagsArr = obj.optJSONArray("tags")
                    val tags = buildList {
                        if (tagsArr != null) {
                            for (j in 0 until tagsArr.length()) add(tagsArr.optString(j))
                        }
                    }
                    add(
                        YituImage(
                            id = obj.optString("id"),
                            sourceId = obj.optString("sourceId"),
                            sourceName = obj.optString("sourceName"),
                            imageUrl = obj.optString("imageUrl"),
                            previewUrl = obj.optString("previewUrl", obj.optString("imageUrl")),
                            title = obj.optString("title"),
                            author = obj.optString("author"),
                            resolution = obj.optString("resolution"),
                            tags = tags,
                            isR18 = obj.optBoolean("isR18", false),
                            timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                            cacheKey = obj.optString("cacheKey", "yitu_${obj.optString("id")}")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun isYituFavorited(context: Context, image: YituImage): Boolean {
        return getYituFavorites(context).any { it.id == image.id || it.imageUrl == image.imageUrl }
    }

    fun toggleYituFavorite(context: Context, image: YituImage): Boolean {
        val list = getYituFavorites(context).toMutableList()
        val idx = list.indexOfFirst { it.id == image.id || it.imageUrl == image.imageUrl }
        val added = if (idx >= 0) {
            list.removeAt(idx)
            false
        } else {
            list.add(0, image)
            true
        }
        saveYituFavorites(context, list.take(100))
        return added
    }

    fun removeYituFavorite(context: Context, imageId: String) {
        val list = getYituFavorites(context).filterNot { it.id == imageId }
        saveYituFavorites(context, list)
    }

    private fun saveYituFavorites(context: Context, list: List<YituImage>) {
        val arr = JSONArray()
        list.forEach { img ->
            arr.put(
                JSONObject().apply {
                    put("id", img.id)
                    put("sourceId", img.sourceId)
                    put("sourceName", img.sourceName)
                    put("imageUrl", img.imageUrl)
                    put("previewUrl", img.previewUrl)
                    put("title", img.title)
                    put("author", img.author)
                    put("resolution", img.resolution)
                    put("tags", JSONArray(img.tags))
                    put("isR18", img.isR18)
                    put("timestamp", img.timestamp)
                    put("cacheKey", img.cacheKey)
                }
            )
        }
        prefs(context).edit().putString(KEY_YITU_FAVORITES, arr.toString()).apply()
    }

    // --- Hanqi Favorites & Custom Tools ---

    fun getHanqiFavoriteIds(context: Context): Set<String> {
        return prefs(context).getStringSet(KEY_HANQI_FAVORITES, emptySet())?.toSet() ?: emptySet()
    }

    fun toggleHanqiFavorite(context: Context, toolId: String): Boolean {
        val set = getHanqiFavoriteIds(context).toMutableSet()
        val added = if (set.contains(toolId)) {
            set.remove(toolId)
            false
        } else {
            set.add(toolId)
            true
        }
        prefs(context).edit().putStringSet(KEY_HANQI_FAVORITES, set).apply()
        return added
    }

    fun getCustomHanqiTools(context: Context): List<HanqiTool> {
        val raw = prefs(context).getString(KEY_HANQI_CUSTOM_TOOLS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val catName = obj.optString("category", HanqiCategory.CREATIVE.name)
                    val cat = runCatching { HanqiCategory.valueOf(catName) }
                        .getOrDefault(HanqiCategory.CREATIVE)
                    add(
                        HanqiTool(
                            id = obj.optString("id"),
                            title = obj.optString("title"),
                            description = obj.optString("description"),
                            url = obj.optString("url"),
                            category = cat,
                            isCustom = true
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun addCustomHanqiTool(context: Context, tool: HanqiTool) {
        val list = getCustomHanqiTools(context).toMutableList()
        list.add(0, tool)
        saveCustomHanqiTools(context, list)
    }

    fun removeCustomHanqiTool(context: Context, toolId: String) {
        val list = getCustomHanqiTools(context).filterNot { it.id == toolId }
        saveCustomHanqiTools(context, list)
        if (toolId in getHanqiFavoriteIds(context)) toggleHanqiFavorite(context, toolId)
    }

    private fun saveCustomHanqiTools(context: Context, list: List<HanqiTool>) {
        val arr = JSONArray()
        list.forEach { t ->
            arr.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("title", t.title)
                    put("description", t.description)
                    put("url", t.url)
                    put("category", t.category.name)
                }
            )
        }
        prefs(context).edit().putString(KEY_HANQI_CUSTOM_TOOLS, arr.toString()).apply()
    }

    // --- Browser Bookmarks ---

    fun getBookmarks(context: Context): List<BookmarkItem> {
        val raw = prefs(context).getString(KEY_BOOKMARKS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        BookmarkItem(
                            title = obj.optString("title"),
                            url = obj.optString("url"),
                            savedAt = obj.optLong("savedAt", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun isBookmarked(context: Context, url: String): Boolean =
        getBookmarks(context).any { it.url == url }

    fun toggleBookmark(context: Context, title: String, url: String): Boolean {
        val list = getBookmarks(context).toMutableList()
        val idx = list.indexOfFirst { it.url == url }
        val added = if (idx >= 0) {
            list.removeAt(idx)
            false
        } else {
            list.add(0, BookmarkItem(title.ifBlank { url }, url))
            true
        }
        saveBookmarks(context, list.take(80))
        return added
    }

    fun removeBookmark(context: Context, url: String) {
        val list = getBookmarks(context).filterNot { it.url == url }
        saveBookmarks(context, list)
    }

    private fun saveBookmarks(context: Context, list: List<BookmarkItem>) {
        val arr = JSONArray()
        list.forEach { b ->
            arr.put(
                JSONObject().apply {
                    put("title", b.title)
                    put("url", b.url)
                    put("savedAt", b.savedAt)
                }
            )
        }
        prefs(context).edit().putString(KEY_BOOKMARKS, arr.toString()).apply()
    }

    // --- Favorite Quotes (言音) ---

    fun getFavoriteQuotes(context: Context): List<QuoteItem> {
        val raw = prefs(context).getString(KEY_FAVORITE_QUOTES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        QuoteItem(
                            id = obj.optString("id"),
                            text = obj.optString("text"),
                            source = obj.optString("source"),
                            author = obj.optString("author"),
                            category = obj.optString("category")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun isQuoteFavorited(context: Context, quote: QuoteItem): Boolean =
        getFavoriteQuotes(context).any { it.text == quote.text }

    fun toggleFavoriteQuote(context: Context, quote: QuoteItem): Boolean {
        val list = getFavoriteQuotes(context).toMutableList()
        val idx = list.indexOfFirst { it.text == quote.text }
        val added = if (idx >= 0) {
            list.removeAt(idx)
            false
        } else {
            list.add(0, quote)
            true
        }
        val arr = JSONArray()
        list.take(100).forEach { q ->
            arr.put(
                JSONObject().apply {
                    put("id", q.id)
                    put("text", q.text)
                    put("source", q.source)
                    put("author", q.author)
                    put("category", q.category)
                }
            )
        }
        prefs(context).edit().putString(KEY_FAVORITE_QUOTES, arr.toString()).apply()
        return added
    }

    // --- 2048 High Score ---

    fun getBest2048Score(context: Context): Int = prefs(context).getInt(KEY_BEST_2048, 0)

    fun saveBest2048Score(context: Context, score: Int) {
        if (score > getBest2048Score(context)) {
            prefs(context).edit().putInt(KEY_BEST_2048, score).apply()
        }
    }

    // --- App Startup PIN Lock ---

    fun getAppLockPin(context: Context): String =
        prefs(context).getString(KEY_APP_LOCK_PIN, "").orEmpty()

    fun setAppLockPin(context: Context, pin: String) {
        prefs(context).edit().putString(KEY_APP_LOCK_PIN, pin.trim()).apply()
    }

    fun hasAppLock(context: Context): Boolean = getAppLockPin(context).isNotEmpty()

    // --- Legal Agreement Consent ---

    fun isLegalAccepted(context: Context, requiredVersion: Int): Boolean =
        prefs(context).getInt(KEY_LEGAL_ACCEPTED_VERSION, 0) >= requiredVersion

    fun setLegalAccepted(context: Context, version: Int) {
        prefs(context).edit().putInt(KEY_LEGAL_ACCEPTED_VERSION, version).apply()
    }

    fun getCachedLegalJson(context: Context): String? =
        prefs(context).getString(KEY_CACHED_LEGAL_JSON, null)

    fun saveCachedLegalJson(context: Context, json: String) {
        prefs(context).edit().putString(KEY_CACHED_LEGAL_JSON, json).apply()
    }

    // --- Auto Update ---

    fun isAutoUpdateEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_CHECK_UPDATE, true)

    fun setAutoUpdateEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_CHECK_UPDATE, enabled).apply()
    }

    fun getSkippedUpdateVersion(context: Context): Int =
        prefs(context).getInt(KEY_SKIPPED_UPDATE_VERSION, 0)

    fun setSkippedUpdateVersion(context: Context, versionCode: Int) {
        prefs(context).edit().putInt(KEY_SKIPPED_UPDATE_VERSION, versionCode).apply()
    }
}
