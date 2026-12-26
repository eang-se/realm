package org.eang.realm.data.repository

import okhttp3.OkHttpClient
import org.eang.realm.core.network.NetworkClient
import org.eang.realm.data.model.AppUpdateInfo
import org.json.JSONObject

class UpdateRepository(
    private val client: OkHttpClient = NetworkClient.httpClient,
    private val updateEndpoint: String = UPDATE_URL
) {
    companion object {
        const val UPDATE_URL = "https://project.eang.fun/realm/update.json"
    }

    suspend fun fetchLatest(): AppUpdateInfo {
        val body = NetworkClient.getString("$updateEndpoint?t=${System.currentTimeMillis()}", client)
        return parseUpdateJson(body)
    }

    internal fun parseUpdateJson(body: String): AppUpdateInfo {
        val json = JSONObject(body)
        return AppUpdateInfo(
            versionCode = json.optInt("versionCode", 0),
            versionName = json.optString("versionName", "未知"),
            updateTime = json.optString("updateTime", ""),
            apkUrl = json.optString("apkUrl", ""),
            updateLog = json.optString("updateLog", "").ifBlank { "无更新说明" }
        )
    }
}
