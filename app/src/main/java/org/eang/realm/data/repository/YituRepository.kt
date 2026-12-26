package org.eang.realm.data.repository

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import okhttp3.OkHttpClient
import org.eang.realm.core.network.NetworkClient
import org.eang.realm.data.model.ImageSource
import org.eang.realm.data.model.SourceCategory
import org.eang.realm.data.model.YituImage
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.UUID
import kotlin.random.Random

class YituRepository(
    private val client: OkHttpClient = NetworkClient.httpClient,
    private val noRedirectClient: OkHttpClient = NetworkClient.noRedirectClient
) {

    val sources: List<ImageSource> = listOf(
        // 高质量推荐与二次元（国内直连）
        ImageSource("lolicon_sfw", "Pixiv 精选", "Pixiv 高清全年龄（国内镜像）", SourceCategory.ANIME),
        ImageSource("alcy_moe", "Alcy 综合", "二次元综合高质图", SourceCategory.ANIME),
        ImageSource("alcy_pc", "Alcy 横屏壁纸", "高清横屏动漫壁纸", SourceCategory.ANIME),
        ImageSource("alcy_mp", "Alcy 竖屏手机", "高清竖屏手机壁纸", SourceCategory.ANIME),
        ImageSource("alcy_ys", "Alcy 原神", "原神高质量插画专题", SourceCategory.TOPIC),
        ImageSource("alcy_bd", "Alcy 萌图", "二次元萌系角色插画", SourceCategory.ANIME),
        ImageSource("loli_acg", "LoliAPI 横屏", "二次元横屏精选", SourceCategory.ANIME),
        ImageSource("loli_pe", "LoliAPI 竖屏", "二次元竖屏精选", SourceCategory.ANIME),
        ImageSource("mwm_ycy", "次元 API 综合", "二次元随机壁纸", SourceCategory.ANIME),
        ImageSource("mwm_pc", "次元横屏", "高清桌面动漫壁纸", SourceCategory.ANIME),
        ImageSource("mwm_mp", "次元竖屏", "高清手机动漫壁纸", SourceCategory.ANIME),
        ImageSource("mwm_moez", "次元萌图", "萌系二次元插画", SourceCategory.ANIME),
        ImageSource("paugram", "保罗壁纸", "高清精选动漫壁纸", SourceCategory.ANIME),
        ImageSource("dmoe", "樱花动漫", "经典二次元图库", SourceCategory.ANIME),
        ImageSource("btstu", "搏天动漫", "高清动漫横屏", SourceCategory.ANIME),
        ImageSource("xjh", "岁月小筑", "ACG 随机插画", SourceCategory.ANIME),
        // 风景与摄影
        ImageSource("bing", "Bing 每日", "必应官方近 8 天高清壁纸", SourceCategory.SCENERY),
        ImageSource("alcy_fj", "Alcy 风景", "二次元唯美风景", SourceCategory.SCENERY),
        ImageSource("loli_bg", "LoliAPI 场景", "二次元场景背景图", SourceCategory.SCENERY),
        ImageSource("mwm_fj", "次元风景", "动漫场景风景壁纸", SourceCategory.SCENERY),
        ImageSource("picsum", "Picsum 摄影", "海外高清实景摄影", SourceCategory.SCENERY, needsProxy = true),
        // 专题与海外高质量图站
        ImageSource("paulzzh", "東方 Project", "东方系列精选专题", SourceCategory.TOPIC),
        ImageSource("r10086", "樱道分类", "多作品标签图库", SourceCategory.TOPIC, supportsSubTags = true),
        ImageSource("yandere_safe", "Yande.re 精选", "高清原图画站（全年龄）", SourceCategory.ANIME, needsProxy = true),
        ImageSource("konachan_safe", "Konachan 高清", "高清桌面壁纸画站", SourceCategory.ANIME, needsProxy = true),
        ImageSource("safebooru", "Safebooru 插画", "海外全年龄二次元图站", SourceCategory.ANIME, needsProxy = true),
        // 限制级分区（默认隐藏）
        ImageSource("lolicon_r18", "Pixiv R18", "Pixiv 限制级（国内镜像）", SourceCategory.R18, isR18 = true),
        ImageSource("lolicon_mix", "Pixiv 混合", "Pixiv 全年龄与限制级混排", SourceCategory.R18, isR18 = true),
        ImageSource("yandere_q", "Yande.re 轻限制", "Questionable 分级高清图", SourceCategory.R18, isR18 = true, needsProxy = true),
        ImageSource("yandere_r18", "Yande.re R18", "Explicit 分级高清原图", SourceCategory.R18, isR18 = true, needsProxy = true)
    )

    val r10086Tags: List<String> = listOf(
        "所有分类",
        "动漫综合1",
        "原神",
        "明日方舟1",
        "鬼灭之刃",
        "从零开始的异世界生活",
        "某科学的超电磁炮",
        "Fate",
        "缘之空",
        "P站系列4",
        "CG系列1"
    )

    fun getSources(includeR18: Boolean): List<ImageSource> {
        return if (includeR18) sources else sources.filterNot { it.isR18 }
    }

    fun findSource(sourceId: String): ImageSource {
        return sources.firstOrNull { it.id == sourceId } ?: sources.first()
    }

    suspend fun fetchBatch(
        sourceId: String,
        subTag: String = "所有分类",
        count: Int = 8
    ): List<YituImage> {
        val source = findSource(sourceId)
        return when (source.id) {
            "lolicon_sfw" -> {
                val body = NetworkClient.getString(
                    "https://api.lolicon.app/setu/v2?r18=0&num=$count&size=regular&proxy=i.pixiv.nl",
                    client
                )
                parseLoliconBatch(body, source, isR18 = false)
            }

            "lolicon_r18" -> {
                val body = NetworkClient.getString(
                    "https://api.lolicon.app/setu/v2?r18=1&num=$count&size=regular&proxy=i.pixiv.nl",
                    client
                )
                parseLoliconBatch(body, source, isR18 = true)
            }

            "lolicon_mix" -> {
                val body = NetworkClient.getString(
                    "https://api.lolicon.app/setu/v2?r18=2&num=$count&size=regular&proxy=i.pixiv.nl",
                    client
                )
                parseLoliconBatch(body, source, isR18 = true)
            }

            "bing" -> {
                val body = NetworkClient.getString(
                    "https://cn.bing.com/HPImageArchive.aspx?format=js&idx=0&n=8&mkt=zh-CN",
                    client
                )
                parseBingBatch(body, source)
            }

            "yandere_safe" -> {
                val page = Random.nextInt(1, 80)
                val body = NetworkClient.getString(
                    "https://yande.re/post.json?limit=$count&tags=rating:safe&page=$page",
                    client
                )
                parseBooruBatch(body, source, isR18 = false)
            }

            "yandere_q" -> {
                val page = Random.nextInt(1, 60)
                val body = NetworkClient.getString(
                    "https://yande.re/post.json?limit=$count&tags=rating:questionable&page=$page",
                    client
                )
                parseBooruBatch(body, source, isR18 = true)
            }

            "yandere_r18" -> {
                val page = Random.nextInt(1, 60)
                val body = NetworkClient.getString(
                    "https://yande.re/post.json?limit=$count&tags=rating:explicit&page=$page",
                    client
                )
                parseBooruBatch(body, source, isR18 = true)
            }

            "konachan_safe" -> {
                val page = Random.nextInt(1, 80)
                val body = NetworkClient.getString(
                    "https://konachan.net/post.json?limit=$count&tags=rating:safe&page=$page",
                    client
                )
                parseBooruBatch(body, source, isR18 = false)
            }

            "safebooru" -> {
                val pid = Random.nextInt(1, 100)
                val body = NetworkClient.getString(
                    "https://safebooru.org/index.php?page=dapi&s=post&q=index&json=1&limit=$count&pid=$pid",
                    client
                )
                parseSafebooruBatch(body, source)
            }

            else -> coroutineScope {
                val batchSize = count.coerceIn(4, 6)
                val results = (0 until batchSize).map { idx ->
                    async {
                        runCatching { fetchSingle(source, subTag, idx) }.getOrNull()
                    }
                }.awaitAll().filterNotNull().distinctBy { it.imageUrl }
                if (results.isEmpty()) throw IOException("未能加载图片，请检查网络或切换图源")
                results
            }
        }
    }

    suspend fun fetchNext(sourceId: String, subTag: String = "所有分类"): YituImage {
        return fetchBatch(sourceId, subTag, count = 1).first()
    }

    private suspend fun fetchSingle(source: ImageSource, subTag: String, salt: Int): YituImage {
        val uid = UUID.randomUUID().toString().take(12)
        val nonce = "${System.currentTimeMillis()}_${salt}_${Random.nextInt(10000)}"
        return when (source.id) {
            "alcy_moe" -> directImage(source, uid, "https://t.alcy.cc/moe?t=$nonce")
            "alcy_pc" -> directImage(source, uid, "https://t.alcy.cc/pc?t=$nonce")
            "alcy_mp" -> directImage(source, uid, "https://t.alcy.cc/mp?t=$nonce")
            "alcy_ys" -> directImage(source, uid, "https://t.alcy.cc/ys?t=$nonce")
            "alcy_bd" -> directImage(source, uid, "https://t.alcy.cc/bd?t=$nonce")
            "alcy_fj" -> directImage(source, uid, "https://t.alcy.cc/fj?t=$nonce")
            "loli_acg" -> directImage(source, uid, "https://www.loliapi.com/acg/?t=$nonce")
            "loli_pe" -> directImage(source, uid, "https://www.loliapi.com/acg/pe/?t=$nonce")
            "loli_bg" -> directImage(source, uid, "https://www.loliapi.com/bg/?t=$nonce")
            "mwm_ycy" -> directImage(source, uid, "https://t.mwm.moe/ycy/?t=$nonce")
            "mwm_pc" -> directImage(source, uid, "https://t.mwm.moe/pc/?t=$nonce")
            "mwm_mp" -> directImage(source, uid, "https://t.mwm.moe/mp/?t=$nonce")
            "mwm_moez" -> directImage(source, uid, "https://t.mwm.moe/moez/?t=$nonce")
            "mwm_fj" -> directImage(source, uid, "https://t.mwm.moe/fj/?t=$nonce")
            "paugram" -> directImage(source, uid, "https://api.paugram.com/wallpaper/?t=$nonce")
            "paulzzh" -> directImage(source, uid, "https://img.paulzzh.com/touhou/random?t=$nonce")
            "picsum" -> directImage(source, uid, "https://picsum.photos/1200/900?random=$nonce")

            "dmoe" -> {
                val body = NetworkClient.getString("https://www.dmoe.cc/random.php/?return=json&t=$nonce", client)
                parseDmoeJson(body, source, uid)
            }

            "btstu" -> {
                val body = NetworkClient.getString("https://api.btstu.cn/sjbz/api.php?lx=dongman&format=json&t=$nonce", client)
                parseBtstuJson(body, source, uid)
            }

            "xjh" -> {
                val body = NetworkClient.getString("http://img.xjh.me/random_img.php?return=json&t=$nonce", client)
                parseXjhJson(body, source, uid)
            }

            "r10086" -> {
                val tag = subTag.ifBlank { "所有分类" }
                val enc = URLEncoder.encode(tag, "UTF-8")
                val apiUrl =
                    "https://api.r10086.com/%E6%A8%B1%E9%81%93%E9%9A%8F%E6%9C%BA%E5%9B%BE%E7%89%87api%E6%8E%A5%E5%8F%A3.php?%E5%9B%BE%E7%89%87%E7%B3%BB%E5%88%97=$enc&%E5%8F%82%E6%95%B0=json"
                val body = NetworkClient.getString(apiUrl, client)
                parseR10086Json(body, source, uid, tag)
            }

            else -> directImage(source, uid, "https://t.alcy.cc/moe?t=$nonce")
        }
    }

    private suspend fun directImage(source: ImageSource, uid: String, url: String): YituImage {
        val resolved = NetworkClient.resolveRedirectUrl(url, noRedirectClient)
        return YituImage(
            id = uid,
            sourceId = source.id,
            sourceName = source.name,
            imageUrl = resolved,
            title = source.name,
            isR18 = source.isR18
        )
    }

    internal fun parseDmoeJson(body: String, source: ImageSource, uid: String): YituImage {
        val obj = JSONObject(body)
        val url = obj.optString("imgurl").trim()
        if (url.isBlank()) throw IOException("未获取到图片链接")
        val w = obj.optString("width").toIntOrNull() ?: 0
        val h = obj.optString("height").toIntOrNull() ?: 0
        val res = if (w > 0 && h > 0) "${w}×${h}" else ""
        return YituImage(
            id = uid, sourceId = source.id, sourceName = source.name,
            imageUrl = url, title = source.name, resolution = res, width = w, height = h
        )
    }

    internal fun parseBtstuJson(body: String, source: ImageSource, uid: String): YituImage {
        val obj = JSONObject(body)
        val url = obj.optString("imgurl").trim()
        if (url.isBlank()) throw IOException("未获取到图片链接")
        val w = obj.optString("width").toIntOrNull() ?: 0
        val h = obj.optString("height").toIntOrNull() ?: 0
        val res = if (w > 0 && h > 0) "${w}×${h}" else ""
        return YituImage(
            id = uid, sourceId = source.id, sourceName = source.name,
            imageUrl = url, title = source.name, resolution = res, width = w, height = h
        )
    }

    internal fun parseXjhJson(body: String, source: ImageSource, uid: String): YituImage {
        val obj = JSONObject(body)
        val raw = obj.optString("img").trim()
        if (raw.isBlank()) throw IOException("未获取到图片链接")
        val url = if (raw.startsWith("//")) "https:$raw" else raw
        return YituImage(
            id = uid, sourceId = source.id, sourceName = source.name,
            imageUrl = url, title = source.name
        )
    }

    internal fun parseBingJson(body: String, source: ImageSource, uid: String): YituImage {
        return parseBingBatch(body, source).first().copy(id = uid, cacheKey = "yitu_$uid")
    }

    internal fun parseBingBatch(body: String, source: ImageSource): List<YituImage> {
        val images = JSONObject(body).optJSONArray("images")
            ?: throw IOException("Bing 接口返回异常")
        if (images.length() == 0) throw IOException("Bing 暂无壁纸")
        return buildList {
            for (i in 0 until images.length()) {
                val item = images.getJSONObject(i)
                val path = item.optString("url")
                if (path.isBlank()) continue
                val fullUrl = if (path.startsWith("http")) path else "https://cn.bing.com$path"
                val title = item.optString("title").ifBlank { "Bing 每日壁纸" }
                val copyright = item.optString("copyright")
                val date = item.optString("enddate")
                val uid = UUID.randomUUID().toString().take(12)
                add(
                    YituImage(
                        id = uid,
                        sourceId = source.id,
                        sourceName = if (date.length == 8) "Bing ${date.substring(0, 4)}-${date.substring(4, 6)}-${date.substring(6, 8)}" else source.name,
                        imageUrl = fullUrl,
                        title = title,
                        author = copyright,
                        resolution = "1920×1080",
                        width = 1920,
                        height = 1080
                    )
                )
            }
        }
    }

    internal fun parseR10086Json(body: String, source: ImageSource, uid: String, tag: String): YituImage {
        val obj = JSONObject(body)
        val url = obj.optString("url").trim()
        if (url.isBlank()) throw IOException("樱道图库未返回图片")
        return YituImage(
            id = uid, sourceId = source.id, sourceName = "樱道 · $tag",
            imageUrl = url, title = tag, tags = listOf(tag)
        )
    }

    internal fun parseLoliconJson(body: String, source: ImageSource, uid: String, isR18: Boolean): YituImage {
        return parseLoliconBatch(body, source, isR18).first().copy(id = uid, cacheKey = "yitu_$uid")
    }

    internal fun parseLoliconBatch(body: String, source: ImageSource, isR18: Boolean): List<YituImage> {
        val arr = JSONObject(body).optJSONArray("data")
        if (arr == null || arr.length() == 0) throw IOException("Pixiv 图源返回为空")
        return buildList {
            for (k in 0 until arr.length()) {
                val item = arr.getJSONObject(k)
                val urls = item.optJSONObject("urls")
                val url = urls?.optString("regular")?.ifBlank { urls.optString("original") } ?: ""
                if (url.isBlank()) continue
                val w = item.optInt("width", 0)
                val h = item.optInt("height", 0)
                val pid = item.optLong("pid", 0L)
                val tagsArr = item.optJSONArray("tags")
                val tags = buildList {
                    if (tagsArr != null) {
                        for (i in 0 until minOf(tagsArr.length(), 6)) {
                            val t = tagsArr.optString(i)
                            if (t.isNotBlank()) add(t)
                        }
                    }
                }
                val author = item.optString("author").let { a ->
                    if (pid > 0) "$a · PID $pid" else a
                }
                val uid = UUID.randomUUID().toString().take(12)
                add(
                    YituImage(
                        id = uid,
                        sourceId = source.id,
                        sourceName = source.name,
                        imageUrl = url,
                        title = item.optString("title").ifBlank { source.name },
                        author = author,
                        resolution = if (w > 0 && h > 0) "${w}×${h}" else "",
                        width = w,
                        height = h,
                        tags = tags,
                        isR18 = isR18 || item.optBoolean("r18", false)
                    )
                )
            }
        }
    }

    internal fun parseBooruJson(
        body: String,
        source: ImageSource,
        uid: String,
        isR18: Boolean,
        randomIndex: Int? = null
    ): YituImage {
        val list = parseBooruBatch(body, source, isR18)
        val idx = (randomIndex ?: 0).coerceIn(0, list.lastIndex)
        return list[idx].copy(id = uid, cacheKey = "yitu_$uid")
    }

    internal fun parseBooruBatch(body: String, source: ImageSource, isR18: Boolean): List<YituImage> {
        val arr = JSONArray(body)
        if (arr.length() == 0) throw IOException("图库返回为空")
        return buildList {
            for (i in 0 until arr.length()) {
                val post = arr.getJSONObject(i)
                val url = post.optString("jpeg_url")
                    .ifBlank { post.optString("sample_url") }
                    .ifBlank { post.optString("file_url") }
                if (url.isBlank()) continue
                val w = post.optInt("width", 0)
                val h = post.optInt("height", 0)
                val id = post.optLong("id", 0L)
                val tags = post.optString("tags").split(' ').filter { it.isNotBlank() }.take(5)
                val uid = UUID.randomUUID().toString().take(12)
                add(
                    YituImage(
                        id = uid,
                        sourceId = source.id,
                        sourceName = source.name,
                        imageUrl = url,
                        title = if (id > 0) "#$id" else source.name,
                        author = post.optString("author"),
                        resolution = if (w > 0 && h > 0) "${w}×${h}" else "",
                        width = w,
                        height = h,
                        tags = tags,
                        isR18 = isR18
                    )
                )
            }
        }
    }

    internal fun parseSafebooruBatch(body: String, source: ImageSource): List<YituImage> {
        val arr = JSONArray(body)
        if (arr.length() == 0) throw IOException("Safebooru 返回为空")
        return buildList {
            for (i in 0 until arr.length()) {
                val post = arr.getJSONObject(i)
                val dir = post.optString("directory")
                val image = post.optString("image")
                if (dir.isBlank() || image.isBlank()) continue
                val url = "https://safebooru.org/images/$dir/$image"
                val w = post.optInt("width", 0)
                val h = post.optInt("height", 0)
                val id = post.optLong("id", 0L)
                val uid = UUID.randomUUID().toString().take(12)
                add(
                    YituImage(
                        id = uid,
                        sourceId = source.id,
                        sourceName = source.name,
                        imageUrl = url,
                        title = if (id > 0) "Safebooru #$id" else source.name,
                        resolution = if (w > 0 && h > 0) "${w}×${h}" else "",
                        width = w,
                        height = h
                    )
                )
            }
        }
    }
}
