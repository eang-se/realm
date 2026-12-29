package org.eang.realm.data.legal

import android.content.Context
import okhttp3.OkHttpClient
import org.eang.realm.core.network.NetworkClient
import org.eang.realm.core.storage.PreferencesManager
import org.json.JSONArray
import org.json.JSONObject

data class LegalDocumentBundle(
    val version: Int,
    val effectiveDate: String,
    val summaryForDialog: String,
    val githubUrl: String,
    val onlineUrl: String,
    val sections: List<RealmLegalDocs.Section>,
    val isRemoteSynced: Boolean
)

object LegalRepository {

    const val REMOTE_LEGAL_JSON_URL = "https://project.eang.fun/realm/legal.json"

    fun getLocalOrCached(context: Context): LegalDocumentBundle {
        val cached = PreferencesManager.getCachedLegalJson(context)
        if (!cached.isNullOrBlank()) {
            runCatching { parseJson(cached, isRemoteSynced = false) }
                .getOrNull()
                ?.takeIf { it.version > RealmLegalDocs.LEGAL_VERSION }
                ?.let { return it }
        }
        return bundledFallback()
    }

    suspend fun fetchLive(
        context: Context,
        client: OkHttpClient = NetworkClient.httpClient,
        endpoint: String = REMOTE_LEGAL_JSON_URL
    ): LegalDocumentBundle {
        return runCatching {
            val raw = NetworkClient.getString("$endpoint?t=${System.currentTimeMillis()}", client)
            val parsed = parseJson(raw, isRemoteSynced = true)
            val local = getLocalOrCached(context)
            if (parsed.version <= local.version)
                return@runCatching local
            PreferencesManager.saveCachedLegalJson(context, raw)
            parsed
        }.getOrElse {
            getLocalOrCached(context)
        }
    }

    internal fun parseJson(raw: String, isRemoteSynced: Boolean): LegalDocumentBundle {
        val root = JSONObject(raw)
        val version = root.optInt("version", RealmLegalDocs.LEGAL_VERSION)
        val date = root.optString("effectiveDate", RealmLegalDocs.EFFECTIVE_DATE)
        val summary = root.optString("summaryForDialog", RealmLegalDocs.summaryForDialog)
            .ifBlank { RealmLegalDocs.summaryForDialog }
        val github = root.optString("githubUrl", RealmLegalDocs.GITHUB_URL)
            .ifBlank { RealmLegalDocs.GITHUB_URL }
        val online = root.optString("onlineUrl", RealmLegalDocs.ONLINE_LEGAL_URL)
            .ifBlank { RealmLegalDocs.ONLINE_LEGAL_URL }
        val arr = root.optJSONArray("sections") ?: JSONArray()
        val sections = buildList {
            for (i in 0 until arr.length()) {
                val s = arr.optJSONObject(i) ?: continue
                val title = (s.opt("title") as? String)?.trim().orEmpty()
                val body = (s.opt("body") as? String)?.trim().orEmpty()
                if (title.isNotBlank() && body.isNotBlank()) {
                    add(
                        RealmLegalDocs.Section(
                            id = s.optString("id", "s_$i"),
                            shortTitle = s.optString("shortTitle", title.take(6)),
                            title = title,
                            body = body
                        )
                    )
                }
            }
        }
        require(sections.isNotEmpty() && sections.size == arr.length())

        return LegalDocumentBundle(
            version = version,
            effectiveDate = date,
            summaryForDialog = summary,
            githubUrl = github,
            onlineUrl = online,
            sections = sections,
            isRemoteSynced = isRemoteSynced
        )
    }

    fun bundledFallback(): LegalDocumentBundle = LegalDocumentBundle(
        version = RealmLegalDocs.LEGAL_VERSION,
        effectiveDate = RealmLegalDocs.EFFECTIVE_DATE,
        summaryForDialog = RealmLegalDocs.summaryForDialog,
        githubUrl = RealmLegalDocs.GITHUB_URL,
        onlineUrl = RealmLegalDocs.ONLINE_LEGAL_URL,
        sections = RealmLegalDocs.sections,
        isRemoteSynced = false
    )
}
