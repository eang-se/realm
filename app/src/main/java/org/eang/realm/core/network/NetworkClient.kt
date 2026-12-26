package org.eang.realm.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

object NetworkClient {

    const val MOBILE_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    const val DESKTOP_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor { chain ->
                val original = chain.request()
                val req = if (original.header("User-Agent") == null) {
                    original.newBuilder()
                        .header("User-Agent", MOBILE_USER_AGENT)
                        .build()
                } else {
                    original
                }
                chain.proceed(req)
            }
            .build()
    }

    val noRedirectClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    suspend fun getString(url: String, client: OkHttpClient = httpClient): String =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json, text/plain, */*")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("HTTP ${resp.code}")
                }
                resp.body?.string() ?: throw IOException("Empty response")
            }
        }

    suspend fun resolveRedirectUrl(url: String, client: OkHttpClient = noRedirectClient): String =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url(url)
                .head()
                .build()
            runCatching {
                client.newCall(req).execute().use { resp ->
                    val loc = resp.header("Location")
                    if (resp.isRedirect && !loc.isNullOrBlank()) {
                        resp.request.url.resolve(loc)?.toString() ?: url
                    } else {
                        url
                    }
                }
            }.getOrDefault(url)
        }
}
