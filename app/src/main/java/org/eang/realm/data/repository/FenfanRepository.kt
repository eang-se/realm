package org.eang.realm.data.repository

import okhttp3.OkHttpClient
import org.eang.realm.core.network.NetworkClient
import org.eang.realm.data.model.FenfanNotice
import org.eang.realm.data.model.QuickSite
import org.json.JSONObject

class FenfanRepository(
    private val client: OkHttpClient = NetworkClient.httpClient,
    private val noticeEndpoint: String = NOTICE_URL
) {
    companion object {
        const val NOTICE_URL = "https://project.eang.fun/realm/notice.json"
        const val DEFAULT_AGE_URL = "https://www.agedm.io/"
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
        val url = json.optString("ageMainUrl", DEFAULT_AGE_URL).ifBlank { DEFAULT_AGE_URL }
        val announcement = json.optString("announcement", "").trim()
        return FenfanNotice(enabled = enabled, ageMainUrl = url, announcement = announcement)
    }

    fun getQuickSites(ageMainUrl: String): List<QuickSite> {
        val base = ageMainUrl.trimEnd('/')
        return listOf(
            QuickSite("AGE 动漫", "番剧在线观看主页", "$base/"),
            QuickSite("番剧收藏", "AGE 账号收藏夹", "$base/fav"),
            QuickSite("Bangumi 番组计划", "评分、资料与追番目录", "https://bgm.tv/"),
            QuickSite("萌娘百科", "二次元作品与角色百科", "https://mzh.moegirl.org.cn/Mainpage"),
            QuickSite("百度搜索", "网页快速检索", "https://m.baidu.com/")
        )
    }
}
