package org.eang.realm.data.model

enum class SourceCategory(val displayName: String) {
    ANIME("二次元"),
    SCENERY("风景"),
    TOPIC("专题"),
    R18("R18")
}

data class ImageSource(
    val id: String,
    val name: String,
    val subtitle: String,
    val category: SourceCategory,
    val isR18: Boolean = false,
    val needsProxy: Boolean = false,
    val supportsSubTags: Boolean = false
)

data class YituImage(
    val id: String,
    val sourceId: String,
    val sourceName: String,
    val imageUrl: String,
    val title: String = "",
    val author: String = "",
    val resolution: String = "",
    val width: Int = 0,
    val height: Int = 0,
    val tags: List<String> = emptyList(),
    val isR18: Boolean = false,
    val timestamp: Long = System.currentTimeMillis(),
    val cacheKey: String = "yitu_$id"
)

enum class HanqiCategory(val displayName: String) {
    ALL("全部"),
    FAVORITE("收藏"),
    IMAGE("图片"),
    MATH("数学"),
    STUDY("学习"),
    CREATIVE("创作")
}

data class HanqiTool(
    val id: String,
    val title: String,
    val description: String,
    val url: String,
    val category: HanqiCategory,
    val nativeRoute: String? = null,
    val isCustom: Boolean = false
)

data class QuoteItem(
    val id: String,
    val text: String,
    val source: String,
    val author: String,
    val category: String = ""
)

data class EssayItem(
    val title: String,
    val author: String,
    val origin: String,
    val content: String,
    val isPoem: Boolean = false
)

enum class GameCategory(val displayName: String) {
    ALL("全部"),
    NATIVE("本地原生"),
    CUBK("B Games 沉浸"),
    CASUAL("休闲益智"),
    ARCADE("街机创意")
}

data class GameItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: GameCategory,
    val url: String = "",
    val nativeRoute: String? = null,
    val badge: String = "",
    val preferLandscape: Boolean = false
)

data class FenfanNotice(
    val enabled: Boolean,
    val ageMainUrl: String,
    val announcement: String
)

data class QuickSite(
    val title: String,
    val subtitle: String,
    val url: String
)

data class BookmarkItem(
    val title: String,
    val url: String,
    val savedAt: Long = System.currentTimeMillis()
)

data class AppUpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val updateTime: String,
    val apkUrl: String,
    val updateLog: String
)

data class LocalImageItem(
    val uriString: String,
    val displayName: String,
    val dateAddedSec: Long,
    val sizeBytes: Long
)
