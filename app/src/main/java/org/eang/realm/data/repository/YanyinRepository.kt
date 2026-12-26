package org.eang.realm.data.repository

import okhttp3.OkHttpClient
import org.eang.realm.core.network.NetworkClient
import org.eang.realm.data.model.EssayItem
import org.eang.realm.data.model.QuoteItem
import org.json.JSONObject
import java.io.IOException
import java.util.UUID

class YanyinRepository(
    private val client: OkHttpClient = NetworkClient.httpClient
) {

    data class QuoteCategory(val code: String, val label: String)

    val quoteCategories: List<QuoteCategory> = listOf(
        QuoteCategory("", "全部"),
        QuoteCategory("a", "动画"),
        QuoteCategory("d", "文学"),
        QuoteCategory("i", "诗词"),
        QuoteCategory("k", "哲学"),
        QuoteCategory("h", "影视"),
        QuoteCategory("b", "漫画")
    )

    private val offlineEssays = listOf(
        EssayItem(
            title = "春夜宴从弟桃花园序",
            author = "李白",
            origin = "唐代散文",
            content = "夫天地者，万物之逆旅也；光阴者，百代之过客也。而浮生若梦，为欢几何？古人秉烛夜游，良有以也。\n\n况阳春召我以烟景，大块假我以文章。会桃花之芳园，序天伦之乐事。群季俊秀，皆为惠连；吾人咏歌，独惭康乐。幽赏未已，高谈转清。开琼筵以坐花，飞羽觞而醉月。不有佳咏，何伸雅怀？如诗不成，罚依金谷酒数。"
        ),
        EssayItem(
            title = "记承天寺夜游",
            author = "苏轼",
            origin = "宋代小品",
            content = "元丰六年十月十二日夜，解衣欲睡，月色入户，欣然起行。念无与为乐者，遂至承天寺寻张怀民。怀民亦未寝，相与步于中庭。\n\n庭下如积水空明，水中藻、荇交横，盖竹柏影也。何夜无月？何处无竹柏？但少闲人如吾两人者耳。"
        ),
        EssayItem(
            title = "湖心亭看雪",
            author = "张岱",
            origin = "明代散文",
            content = "崇祯五年十二月，余住西湖。大雪三日，湖中人鸟声俱绝。是日更定矣，余拏一小舟，拥毳衣炉火，独往湖心亭看雪。\n\n雾凇沆砀，天与云与山与水，上下一白，湖上影子，惟长堤一痕、湖心亭一点、与余舟一芥、舟中人两三粒而已。到亭上，有两人铺毡对坐，一童子烧酒炉正沸。见余大喜曰：“湖中焉得更有此人！”拉余同饮。余强饮三大白而别。"
        )
    )

    private var offlineCursor = 0

    suspend fun fetchHitokoto(categoryCode: String): QuoteItem {
        val url = if (categoryCode.isBlank()) {
            "https://v1.hitokoto.cn/?encode=json"
        } else {
            "https://v1.hitokoto.cn/?c=$categoryCode&encode=json"
        }
        val body = NetworkClient.getString(url, client)
        return parseHitokotoJson(body)
    }

    suspend fun fetchEssay(): EssayItem {
        return runCatching {
            val body = NetworkClient.getString("https://api.xygeng.cn/one", client)
            parseXygengJson(body)
        }.getOrElse {
            val item = offlineEssays[offlineCursor % offlineEssays.size]
            offlineCursor++
            item
        }
    }

    suspend fun fetchPoem(): EssayItem {
        val body = NetworkClient.getString("https://v2.jinrishici.com/one.json", client)
        return parseJinrishiciJson(body)
    }

    internal fun parseHitokotoJson(body: String): QuoteItem {
        val obj = JSONObject(body)
        val text = obj.optString("hitokoto").trim()
        if (text.isBlank()) throw IOException("一言返回为空")
        val id = obj.optString("uuid").ifBlank { UUID.randomUUID().toString().take(8) }
        val from = obj.optString("from").trim()
        val who = obj.optString("from_who").takeIf { it != "null" }?.trim().orEmpty()
        val type = obj.optString("type").trim()
        val catLabel = quoteCategories.firstOrNull { it.code == type }?.label ?: "一言"
        return QuoteItem(
            id = id,
            text = text,
            source = from,
            author = who,
            category = catLabel
        )
    }

    internal fun parseXygengJson(body: String): EssayItem {
        val root = JSONObject(body)
        val data = root.optJSONObject("data") ?: throw IOException("文章接口异常")
        val content = data.optString("content").trim()
        if (content.isBlank()) throw IOException("文章内容为空")
        val title = data.optString("tag").ifBlank { "每日随笔" }
        val author = data.optString("name").ifBlank { "佚名" }
        val origin = data.optString("origin").ifBlank { "摘录" }
        val formatted = content
            .replace("\r\n", "\n")
            .replace("。", "。\n\n")
            .replace("\n\n\n", "\n\n")
            .trim()
        return EssayItem(
            title = title,
            author = author,
            origin = origin,
            content = formatted,
            isPoem = false
        )
    }

    internal fun parseJinrishiciJson(body: String): EssayItem {
        val data = JSONObject(body).optJSONObject("data") ?: throw IOException("诗词接口异常")
        val origin = data.optJSONObject("origin") ?: throw IOException("诗词数据缺失")
        val title = origin.optString("title").ifBlank { "今日诗词" }
        val dynasty = origin.optString("dynasty")
        val author = origin.optString("author")
        val linesArr = origin.optJSONArray("content")
        val paragraphs = buildList {
            if (linesArr != null) {
                for (i in 0 until linesArr.length()) {
                    val line = linesArr.optString(i).trim()
                    if (line.isNotBlank()) add(line)
                }
            }
        }
        val featured = data.optString("content").trim()
        val fullText = if (paragraphs.isNotEmpty()) {
            paragraphs.joinToString("\n")
        } else {
            featured
        }
        return EssayItem(
            title = title,
            author = listOf(dynasty, author).filter { it.isNotBlank() }.joinToString(" · "),
            origin = if (featured.isNotBlank()) "名句：$featured" else "古典诗词",
            content = fullText,
            isPoem = true
        )
    }
}
