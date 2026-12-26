package org.eang.realm.data.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.eang.realm.core.network.NetworkClient
import org.eang.realm.data.model.ImageSource
import org.eang.realm.data.model.SourceCategory
import org.eang.realm.data.model.SourceChannel
import org.eang.realm.data.model.YituImage
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.UUID
import kotlin.random.Random

class YituRepository(
    private val client: OkHttpClient = NetworkClient.httpClient
) {

    /**
     * Each distinct upstream provider occupies exactly ONE source entry.
     * Sub-categories / channels are selected via the dedicated Category key.
     */
    val allSources: List<ImageSource> = listOf(
        ImageSource(
            id = "birdpaper",
            name = "小鸟超清壁纸",
            subtitle = "国内高速 CDN · 4K 风景/动漫/人像/萌宠/游戏全品类",
            category = SourceCategory.MIXED,
            channels = listOf(
                SourceChannel("36", "4K 专区"),
                SourceChannel("9", "风景大片"),
                SourceChannel("26", "动漫卡通"),
                SourceChannel("6", "人像写真"),
                SourceChannel("14", "萌宠动物"),
                SourceChannel("5", "游戏壁纸"),
                SourceChannel("12", "汽车天下"),
                SourceChannel("7", "影视剧照"),
                SourceChannel("15", "小清新")
            )
        ),
        ImageSource(
            id = "alcy",
            name = "Alcy 插画",
            subtitle = "国内极速 WebP · 精选二次元、原神、风景与横竖屏",
            category = SourceCategory.ANIME,
            channels = listOf(
                SourceChannel("ycy", "二次元综合"),
                SourceChannel("pc", "横屏桌面"),
                SourceChannel("mp", "竖屏手机"),
                SourceChannel("moez", "萌系角色"),
                SourceChannel("ys", "原神专题"),
                SourceChannel("fj", "自然风景"),
                SourceChannel("ai", "AI 幻想")
            )
        ),
        ImageSource(
            id = "bing",
            name = "必应每日超清",
            subtitle = "Bing 官方全球实景地理、人文与自然摄影 UHD",
            category = SourceCategory.PHOTO,
            channels = listOf(
                SourceChannel("0", "近期精选"),
                SourceChannel("7", "往期归档")
            )
        ),
        ImageSource(
            id = "wallhaven",
            name = "Wallhaven 4K",
            subtitle = "全球高质量 4K 壁纸库 · 综合/二次元/摄影人像",
            category = SourceCategory.MIXED,
            hasR18Channels = true,
            channels = listOf(
                SourceChannel("top_all", "精选榜单"),
                SourceChannel("general", "实景与科幻"),
                SourceChannel("anime", "二次元壁纸"),
                SourceChannel("people", "摄影人像"),
                SourceChannel("random", "随机漫游"),
                SourceChannel("sketchy", "制限向 · Sketchy", isR18 = true)
            )
        ),
        ImageSource(
            id = "artic",
            name = "芝加哥艺术馆",
            subtitle = "世界名画与博物馆超清典藏 · 油画/浮世绘/雕塑建筑",
            category = SourceCategory.ART,
            channels = listOf(
                SourceChannel("painting", "名画典藏"),
                SourceChannel("ukiyo-e", "浮世绘"),
                SourceChannel("landscape", "古典风景"),
                SourceChannel("sculpture", "雕塑建筑"),
                SourceChannel("random", "随机馆藏")
            )
        ),
        ImageSource(
            id = "nasa",
            name = "NASA 宇宙影像",
            subtitle = "哈勃与韦伯望远镜深空星云、行星与空间站摄影",
            category = SourceCategory.ART,
            channels = listOf(
                SourceChannel("nebula", "星云深空"),
                SourceChannel("galaxy", "星系观测"),
                SourceChannel("earth from space", "轨道看地球"),
                SourceChannel("mars surface", "火星与月球"),
                SourceChannel("aurora space", "极光与宇宙")
            )
        ),
        ImageSource(
            id = "picsum",
            name = "Unsplash 摄影",
            subtitle = "精选真实人文、建筑与胶片质感摄影作品",
            category = SourceCategory.PHOTO,
            channels = listOf(
                SourceChannel("mix", "综合精选"),
                SourceChannel("portrait", "竖屏构图"),
                SourceChannel("landscape", "宽幅横屏")
            )
        ),
        ImageSource(
            id = "loliapi",
            name = "LoliAPI",
            subtitle = "轻量高速 WebP · 二次元壁纸与背景原画",
            category = SourceCategory.ANIME,
            channels = listOf(
                SourceChannel("pc", "横屏桌面"),
                SourceChannel("pe", "竖屏手机"),
                SourceChannel("bg", "场景原画")
            )
        ),
        ImageSource(
            id = "btstu",
            name = "搏天 4K 壁纸",
            subtitle = "国内直连 3840×2160 风景、动漫与竖屏写真",
            category = SourceCategory.MIXED,
            channels = listOf(
                SourceChannel("fengjing", "4K 风景"),
                SourceChannel("dongman", "动漫壁纸"),
                SourceChannel("meizi", "人像写真"),
                SourceChannel("suiji", "随机探索")
            )
        ),
        ImageSource(
            id = "nekosia",
            name = "Nekosia 插画",
            subtitle = "海外高质量二次元精选 · 支持画师信息与多主题",
            category = SourceCategory.ANIME,
            channels = listOf(
                SourceChannel("catgirl", "猫娘插画"),
                SourceChannel("cute", "萌系日常"),
                SourceChannel("uniform", "校园制服"),
                SourceChannel("vtuber", "虚拟主播"),
                SourceChannel("random", "随机主题")
            )
        ),
        ImageSource(
            id = "lolicon",
            name = "Pixiv 精选",
            subtitle = "Pixiv 高分插画精选 · 支持全年龄与 R18 频道",
            category = SourceCategory.ANIME,
            needsProxy = true,
            hasR18Channels = true,
            channels = listOf(
                SourceChannel("sfw", "全年龄精选"),
                SourceChannel("sfw_scenery", "幻想风景"),
                SourceChannel("sfw_white", "白发角色"),
                SourceChannel("r18", "限制级 · R18", isR18 = true),
                SourceChannel("r18_mix", "限制级 · 混合", isR18 = true)
            )
        ),
        ImageSource(
            id = "yandere",
            name = "Yande.re 画集",
            subtitle = "海外高精插画与画集原图 · 含限制级频道",
            category = SourceCategory.ANIME,
            needsProxy = true,
            hasR18Channels = true,
            channels = listOf(
                SourceChannel("safe", "全年龄画集"),
                SourceChannel("highres", "高分原画"),
                SourceChannel("questionable", "限制级 · 轻度", isR18 = true),
                SourceChannel("explicit", "限制级 · R18", isR18 = true)
            )
        )
    )

    fun getSources(): List<ImageSource> = allSources

    fun getVisibleChannels(source: ImageSource, includeR18: Boolean): List<SourceChannel> {
        return source.channels.filter { includeR18 || !it.isR18 }
    }

    fun findSource(id: String): ImageSource =
        allSources.firstOrNull { it.id == id } ?: allSources.first()

    suspend fun fetchBatch(
        sourceId: String,
        channelKey: String,
        count: Int = 8
    ): List<YituImage> {
        val source = findSource(sourceId)
        val ch = source.channels.firstOrNull { it.key == channelKey } ?: source.channels.first()

        return when (source.id) {
            "birdpaper" -> fetchBirdPaperBatch(source, ch, count)
            "alcy" -> fetchAlcyBatch(source, ch, count)
            "bing" -> fetchBingBatch(source, ch)
            "wallhaven" -> fetchWallhavenBatch(source, ch, count)
            "artic" -> fetchArticBatch(source, ch, count)
            "nasa" -> fetchNasaBatch(source, ch, count)
            "picsum" -> fetchPicsumBatch(source, ch, count)
            "loliapi" -> fetchLoliApiBatch(source, ch, count)
            "btstu" -> fetchBtstuBatch(source, ch, count)
            "nekosia" -> fetchNekosiaBatch(source, ch, count)
            "lolicon" -> fetchLoliconBatch(source, ch, count)
            "yandere" -> fetchYandereBatch(source, ch, count)
            else -> fetchBirdPaperBatch(source, ch, count)
        }
    }

    private suspend fun fetchBirdPaperBatch(
        source: ImageSource,
        ch: SourceChannel,
        count: Int
    ): List<YituImage> {
        val page = Random.nextInt(1, 26)
        val url = "http://wp.birdpaper.com.cn/intf/GetListByCategory?cids=${ch.key}&pageno=$page&count=$count"
        val body = NetworkClient.getString(url, client)
        return parseBirdPaperBatch(body, source, ch)
    }

    internal fun parseBirdPaperBatch(
        body: String,
        source: ImageSource,
        ch: SourceChannel
    ): List<YituImage> {
        val root = JSONObject(body)
        val data = root.optJSONObject("data") ?: throw IOException("壁纸数据为空")
        val arr = data.optJSONArray("list") ?: throw IOException("壁纸列表为空")
        val out = mutableListOf<YituImage>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val rawUrl = item.optString("url").trim().replace("http://", "https://")
            if (rawUrl.isBlank()) continue
            val id = item.optString("id").ifBlank { UUID.randomUUID().toString().take(8) }
            val tag = item.optString("tag").trim().replace("_category_", "").take(24)
            out += YituImage(
                id = "bp_$id",
                sourceId = source.id,
                sourceName = "${source.name} · ${ch.label}",
                imageUrl = rawUrl,
                previewUrl = rawUrl,
                title = tag.ifBlank { ch.label },
                width = 1920,
                height = 1080,
                resolution = "HD"
            )
        }
        if (out.isEmpty()) throw IOException("该分类暂无壁纸")
        return out.shuffled()
    }

    private suspend fun fetchAlcyBatch(
        source: ImageSource,
        ch: SourceChannel,
        count: Int
    ): List<YituImage> = coroutineScope {
        val jobs = (0 until count.coerceAtMost(8)).map {
            async(Dispatchers.IO) {
                runCatching {
                    val raw = NetworkClient.getString(
                        "https://t.alcy.cc/${ch.key}?json&t=${System.nanoTime()}",
                        client
                    ).trim()
                    val imgUrl = extractUrlFromTextOrJson(raw)
                    if (imgUrl.startsWith("http")) {
                        val id = UUID.randomUUID().toString().take(8)
                        YituImage(
                            id = "alcy_$id",
                            sourceId = source.id,
                            sourceName = "${source.name} · ${ch.label}",
                            imageUrl = imgUrl,
                            previewUrl = imgUrl,
                            title = ch.label,
                            width = if (ch.key == "mp") 900 else 1600,
                            height = if (ch.key == "mp") 1500 else 1000
                        )
                    } else null
                }.getOrNull()
            }
        }
        val list = jobs.awaitAll().filterNotNull().distinctBy { it.imageUrl }
        if (list.isEmpty()) throw IOException("Alcy 暂未返回图片")
        list
    }

    private suspend fun fetchBingBatch(source: ImageSource, ch: SourceChannel): List<YituImage> {
        val idx = ch.key.toIntOrNull() ?: 0
        val url = "https://cn.bing.com/HPImageArchive.aspx?format=js&idx=$idx&n=8&mkt=zh-CN"
        val body = NetworkClient.getString(url, client)
        return parseBingBatch(body, source)
    }

    internal fun parseBingBatch(body: String, source: ImageSource): List<YituImage> {
        val arr = JSONObject(body).optJSONArray("images") ?: throw IOException("必应数据为空")
        val list = mutableListOf<YituImage>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val urlBase = item.optString("urlbase")
            val rel = item.optString("url")
            val fullUrl = when {
                urlBase.isNotBlank() -> "https://cn.bing.com${urlBase}_UHD.jpg"
                rel.isNotBlank() -> "https://cn.bing.com$rel"
                else -> ""
            }
            val thumbUrl = if (urlBase.isNotBlank()) "https://cn.bing.com${urlBase}_800x480.jpg" else fullUrl
            if (fullUrl.isBlank()) continue
            val title = item.optString("title").ifBlank { item.optString("copyright").substringBefore("(").trim() }
            val copy = item.optString("copyright")
            val date = item.optString("startdate")
            list += YituImage(
                id = "bing_${date}_$i",
                sourceId = source.id,
                sourceName = source.name,
                imageUrl = fullUrl,
                previewUrl = thumbUrl,
                title = title.ifBlank { "必应每日壁纸" },
                author = copy,
                width = 1920,
                height = 1080,
                resolution = "4K UHD"
            )
        }
        if (list.isEmpty()) throw IOException("必应返回空列表")
        return list
    }

    private suspend fun fetchWallhavenBatch(
        source: ImageSource,
        ch: SourceChannel,
        count: Int
    ): List<YituImage> {
        val page = Random.nextInt(1, 12)
        val url = when (ch.key) {
            "general" -> "https://wallhaven.cc/api/v1/search?categories=100&purity=100&sorting=toplist&page=$page"
            "anime" -> "https://wallhaven.cc/api/v1/search?categories=010&purity=100&sorting=toplist&page=$page"
            "people" -> "https://wallhaven.cc/api/v1/search?categories=001&purity=100&sorting=toplist&page=$page"
            "random" -> "https://wallhaven.cc/api/v1/search?categories=111&purity=100&sorting=random&seed=${Random.nextInt(100000, 999999)}"
            "sketchy" -> "https://wallhaven.cc/api/v1/search?categories=111&purity=010&sorting=random&seed=${Random.nextInt(100000, 999999)}"
            else -> "https://wallhaven.cc/api/v1/search?categories=111&purity=100&sorting=toplist&page=$page"
        }
        val body = NetworkClient.getString(url, client)
        return parseWallhavenBatch(body, source, ch, count)
    }

    internal fun parseWallhavenBatch(
        body: String,
        source: ImageSource,
        ch: SourceChannel,
        limit: Int = 10
    ): List<YituImage> {
        val arr = JSONObject(body).optJSONArray("data") ?: throw IOException("Wallhaven 数据为空")
        val list = mutableListOf<YituImage>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val path = item.optString("path").trim()
            val thumb = item.optJSONObject("thumbs")?.optString("large").orEmpty().ifBlank { path }
            if (path.isBlank()) continue
            val w = item.optInt("dimension_x", 0)
            val h = item.optInt("dimension_y", 0)
            val res = item.optString("resolution").ifBlank { if (w > 0 && h > 0) "${w}×${h}" else "" }
            val id = item.optString("id").ifBlank { UUID.randomUUID().toString().take(8) }
            list += YituImage(
                id = "wh_$id",
                sourceId = source.id,
                sourceName = "${source.name} · ${ch.label}",
                imageUrl = path,
                previewUrl = thumb,
                title = "Wallhaven #$id",
                resolution = res,
                width = w,
                height = h,
                isR18 = ch.isR18
            )
        }
        if (list.isEmpty()) throw IOException("Wallhaven 返回为空")
        return list.shuffled().take(limit)
    }

    private suspend fun fetchArticBatch(
        source: ImageSource,
        ch: SourceChannel,
        count: Int
    ): List<YituImage> {
        val page = Random.nextInt(1, 30)
        val url = if (ch.key == "random") {
            "https://api.artic.edu/api/v1/artworks?page=$page&limit=${count + 4}&fields=id,title,artist_title,image_id,date_display"
        } else {
            val q = URLEncoder.encode(ch.key, "UTF-8")
            "https://api.artic.edu/api/v1/artworks/search?q=$q&page=${Random.nextInt(1, 10)}&limit=${count + 4}&fields=id,title,artist_title,image_id,date_display"
        }
        val body = NetworkClient.getString(url, client)
        return parseArticBatch(body, source, ch, count)
    }

    internal fun parseArticBatch(
        body: String,
        source: ImageSource,
        ch: SourceChannel,
        limit: Int = 8
    ): List<YituImage> {
        val arr = JSONObject(body).optJSONArray("data") ?: throw IOException("艺术馆数据为空")
        val list = mutableListOf<YituImage>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val imageId = item.optString("image_id").trim()
            if (imageId.isBlank() || imageId == "null") continue
            val id = item.optInt("id", i).toString()
            val title = item.optString("title").ifBlank { "馆藏名作" }
            val artist = item.optString("artist_title").takeIf { it != "null" }.orEmpty()
            val preview = "https://www.artic.edu/iiif/2/$imageId/full/600,/0/default.jpg"
            val full = "https://www.artic.edu/iiif/2/$imageId/full/1686,/0/default.jpg"
            list += YituImage(
                id = "artic_$id",
                sourceId = source.id,
                sourceName = "${source.name} · ${ch.label}",
                imageUrl = full,
                previewUrl = preview,
                title = title,
                author = artist,
                width = 800,
                height = 1000,
                resolution = "博物馆典藏"
            )
        }
        if (list.isEmpty()) throw IOException("暂无可加载艺术作品")
        return list.shuffled().take(limit)
    }

    private suspend fun fetchNasaBatch(
        source: ImageSource,
        ch: SourceChannel,
        count: Int
    ): List<YituImage> {
        val q = URLEncoder.encode(ch.key, "UTF-8")
        val page = Random.nextInt(1, 8)
        val url = "https://images-api.nasa.gov/search?q=$q&media_type=image&page=$page&page_size=${count + 4}"
        val body = NetworkClient.getString(url, client)
        return parseNasaBatch(body, source, ch, count)
    }

    internal fun parseNasaBatch(
        body: String,
        source: ImageSource,
        ch: SourceChannel,
        limit: Int = 8
    ): List<YituImage> {
        val items = JSONObject(body).optJSONObject("collection")?.optJSONArray("items")
            ?: throw IOException("NASA 数据为空")
        val list = mutableListOf<YituImage>()
        for (i in 0 until items.length()) {
            val obj = items.optJSONObject(i) ?: continue
            val links = obj.optJSONArray("links") ?: continue
            var thumb = ""
            for (j in 0 until links.length()) {
                val l = links.optJSONObject(j)
                if (l?.optString("render") == "image") {
                    thumb = l.optString("href").trim()
                    break
                }
            }
            if (thumb.isBlank()) continue
            val meta = obj.optJSONArray("data")?.optJSONObject(0)
            val nasaId = meta?.optString("nasa_id").orEmpty().ifBlank { UUID.randomUUID().toString().take(8) }
            val title = meta?.optString("title").orEmpty().ifBlank { ch.label }
            val full = thumb.replace("~thumb.jpg", "~medium.jpg")
            list += YituImage(
                id = "nasa_$nasaId",
                sourceId = source.id,
                sourceName = "${source.name} · ${ch.label}",
                imageUrl = full,
                previewUrl = thumb,
                title = title,
                author = "NASA",
                width = 1600,
                height = 1100,
                resolution = "深空实拍"
            )
        }
        if (list.isEmpty()) throw IOException("NASA 暂未返回影像")
        return list.shuffled().take(limit)
    }

    private suspend fun fetchPicsumBatch(
        source: ImageSource,
        ch: SourceChannel,
        count: Int
    ): List<YituImage> {
        val page = Random.nextInt(1, 35)
        val body = NetworkClient.getString("https://picsum.photos/v2/list?page=$page&limit=${count + 4}", client)
        val arr = JSONArray(body)
        val list = mutableListOf<YituImage>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id").trim()
            if (id.isBlank()) continue
            val author = obj.optString("author").ifBlank { "Unsplash" }
            val rawW = obj.optInt("width", 1600)
            val rawH = obj.optInt("height", 1200)
            val (pw, ph) = when (ch.key) {
                "portrait" -> 720 to 1080
                "landscape" -> 1080 to 720
                else -> if (rawH > rawW) 720 to 1000 else 960 to 680
            }
            val preview = "https://picsum.photos/id/$id/$pw/$ph"
            val full = obj.optString("download_url").ifBlank { "https://picsum.photos/id/$id/1920/1280" }
            list += YituImage(
                id = "picsum_$id",
                sourceId = source.id,
                sourceName = "${source.name} · ${ch.label}",
                imageUrl = full,
                previewUrl = preview,
                title = "摄影 · $author",
                author = author,
                width = pw,
                height = ph,
                resolution = "${rawW}×${rawH}"
            )
        }
        if (list.isEmpty()) throw IOException("摄影列表为空")
        return list.shuffled().take(count)
    }

    private suspend fun fetchLoliApiBatch(
        source: ImageSource,
        ch: SourceChannel,
        count: Int
    ): List<YituImage> = coroutineScope {
        val path = when (ch.key) {
            "pe" -> "https://www.loliapi.com/acg/pe/?type=url"
            "bg" -> "https://www.loliapi.com/bg/?type=url"
            else -> "https://www.loliapi.com/acg/pc/?type=url"
        }
        val jobs = (0 until count.coerceAtMost(6)).map {
            async(Dispatchers.IO) {
                runCatching {
                    val imgUrl = NetworkClient.getString("$path&t=${System.nanoTime()}", client).trim()
                    if (imgUrl.startsWith("http")) {
                        YituImage(
                            id = "loli_${UUID.randomUUID().toString().take(8)}",
                            sourceId = source.id,
                            sourceName = "${source.name} · ${ch.label}",
                            imageUrl = imgUrl,
                            previewUrl = imgUrl,
                            title = ch.label,
                            width = if (ch.key == "pe") 900 else 1600,
                            height = if (ch.key == "pe") 1500 else 1000
                        )
                    } else null
                }.getOrNull()
            }
        }
        val list = jobs.awaitAll().filterNotNull().distinctBy { it.imageUrl }
        if (list.isEmpty()) throw IOException("LoliAPI 未返回图片")
        list
    }

    private suspend fun fetchBtstuBatch(
        source: ImageSource,
        ch: SourceChannel,
        count: Int
    ): List<YituImage> = coroutineScope {
        val jobs = (0 until count.coerceAtMost(6)).map {
            async(Dispatchers.IO) {
                runCatching {
                    val raw = NetworkClient.getString(
                        "https://api.btstu.cn/sjbz/api.php?lx=${ch.key}&format=json&t=${System.nanoTime()}",
                        client
                    )
                    val obj = JSONObject(raw)
                    val imgUrl = obj.optString("imgurl").trim().replace("\\/", "/")
                    val w = obj.optString("width").toIntOrNull() ?: 1920
                    val h = obj.optString("height").toIntOrNull() ?: 1080
                    if (imgUrl.startsWith("http")) {
                        YituImage(
                            id = "bt_${UUID.randomUUID().toString().take(8)}",
                            sourceId = source.id,
                            sourceName = "${source.name} · ${ch.label}",
                            imageUrl = imgUrl,
                            previewUrl = imgUrl,
                            title = ch.label,
                            width = w,
                            height = h,
                            resolution = if (w > 0 && h > 0) "${w}×${h}" else ""
                        )
                    } else null
                }.getOrNull()
            }
        }
        val list = jobs.awaitAll().filterNotNull().distinctBy { it.imageUrl }
        if (list.isEmpty()) throw IOException("搏天壁纸未返回图片")
        list
    }

    private suspend fun fetchNekosiaBatch(
        source: ImageSource,
        ch: SourceChannel,
        count: Int
    ): List<YituImage> {
        val body = NetworkClient.getString(
            "https://api.nekosia.cat/api/v1/images/${ch.key}?count=${count.coerceIn(4, 10)}",
            client
        )
        return parseNekosiaBatch(body, source, ch)
    }

    internal fun parseNekosiaBatch(
        body: String,
        source: ImageSource,
        ch: SourceChannel
    ): List<YituImage> {
        val root = JSONObject(body)
        val arr = root.optJSONArray("images") ?: JSONArray().apply { put(root) }
        val list = mutableListOf<YituImage>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val imgObj = item.optJSONObject("image") ?: continue
            val orig = imgObj.optJSONObject("original")?.optString("url").orEmpty()
            val comp = imgObj.optJSONObject("compressed")?.optString("url").orEmpty().ifBlank { orig }
            if (orig.isBlank()) continue
            val id = item.optString("id").ifBlank { UUID.randomUUID().toString().take(8) }
            val artist = item.optJSONObject("attribution")?.optJSONObject("artist")?.optString("username").orEmpty()
            list += YituImage(
                id = "neko_$id",
                sourceId = source.id,
                sourceName = "${source.name} · ${ch.label}",
                imageUrl = orig,
                previewUrl = comp,
                title = if (artist.isNotBlank()) "画师：$artist" else ch.label,
                author = artist,
                width = 900,
                height = 1200
            )
        }
        if (list.isEmpty()) throw IOException("Nekosia 返回为空")
        return list
    }

    private suspend fun fetchLoliconBatch(
        source: ImageSource,
        ch: SourceChannel,
        count: Int
    ): List<YituImage> {
        val r18Param = when (ch.key) {
            "r18" -> 1
            "r18_mix" -> 2
            else -> 0
        }
        val tagQuery = when (ch.key) {
            "sfw_scenery" -> "&tag=${URLEncoder.encode("风景", "UTF-8")}"
            "sfw_white" -> "&tag=${URLEncoder.encode("白发", "UTF-8")}"
            else -> ""
        }
        val url = "https://api.lolicon.app/setu/v2?r18=$r18Param&num=${count.coerceIn(4, 12)}&size=regular&size=original$tagQuery"
        val body = NetworkClient.getString(url, client)
        return parseLoliconBatch(body, source, ch)
    }

    internal fun parseLoliconBatch(
        body: String,
        source: ImageSource,
        ch: SourceChannel
    ): List<YituImage> {
        val root = JSONObject(body)
        val err = root.optString("error")
        if (err.isNotBlank()) throw IOException("接口错误：$err")
        val data = root.optJSONArray("data") ?: throw IOException("返回数据为空")
        val result = mutableListOf<YituImage>()
        for (i in 0 until data.length()) {
            val item = data.optJSONObject(i) ?: continue
            val urls = item.optJSONObject("urls") ?: continue
            val orig = urls.optString("original").ifBlank { urls.optString("regular") }
            val reg = urls.optString("regular").ifBlank { orig }
            if (orig.isBlank()) continue
            val pid = item.optLong("pid", 0L)
            val w = item.optInt("width", 0)
            val h = item.optInt("height", 0)
            result += YituImage(
                id = if (pid > 0) "pixiv_$pid" else UUID.randomUUID().toString().take(8),
                sourceId = source.id,
                sourceName = "${source.name} · ${ch.label}",
                imageUrl = orig,
                previewUrl = reg,
                title = item.optString("title").ifBlank { "Pixiv 作品" },
                author = item.optString("author"),
                resolution = if (w > 0 && h > 0) "${w}×${h}" else "",
                width = w,
                height = h,
                isR18 = item.optBoolean("r18", ch.isR18)
            )
        }
        if (result.isEmpty()) throw IOException("Pixiv 暂未返回作品")
        return result
    }

    private suspend fun fetchYandereBatch(
        source: ImageSource,
        ch: SourceChannel,
        count: Int
    ): List<YituImage> {
        val ratingTag = when (ch.key) {
            "questionable" -> "rating:questionable"
            "explicit" -> "rating:explicit"
            "highres" -> "rating:safe+order:score"
            else -> "rating:safe"
        }
        val page = Random.nextInt(1, 25)
        val url = "https://yande.re/post.json?limit=${count + 4}&page=$page&tags=$ratingTag"
        val body = NetworkClient.getString(url, client)
        return parseYandereBatch(body, source, ch, count)
    }

    internal fun parseYandereBatch(
        body: String,
        source: ImageSource,
        ch: SourceChannel,
        limit: Int = 8
    ): List<YituImage> {
        val arr = JSONArray(body)
        val result = mutableListOf<YituImage>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val sample = obj.optString("sample_url").ifBlank { obj.optString("file_url") }
            val preview = obj.optString("preview_url").ifBlank { sample }
            if (sample.isBlank()) continue
            val id = obj.optLong("id", 0L)
            val w = obj.optInt("width", 0)
            val h = obj.optInt("height", 0)
            val tags = obj.optString("tags").split(" ").filter { it.isNotBlank() }.take(4)
            result += YituImage(
                id = "yandere_$id",
                sourceId = source.id,
                sourceName = "${source.name} · ${ch.label}",
                imageUrl = sample,
                previewUrl = preview,
                title = tags.firstOrNull()?.replace('_', ' ') ?: ch.label,
                author = obj.optString("author"),
                resolution = if (w > 0 && h > 0) "${w}×${h}" else "",
                width = w,
                height = h,
                tags = tags,
                isR18 = ch.isR18
            )
        }
        if (result.isEmpty()) throw IOException("Yande.re 返回为空")
        return result.shuffled().take(limit)
    }

    private fun extractUrlFromTextOrJson(raw: String): String {
        if (raw.startsWith("http://") || raw.startsWith("https://")) return raw
        if (raw.startsWith("{")) {
            val obj = JSONObject(raw)
            return obj.optString("pic")
                .ifBlank { obj.optString("imgurl") }
                .ifBlank { obj.optString("url") }
                .trim()
        }
        return ""
    }
}
