package org.eang.realm.core.storage

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class CacheBreakdown(
    val imageDiskBytes: Long,
    val webViewCacheBytes: Long,
    val shareTempBytes: Long,
    val apkTempBytes: Long,
    val otherCacheBytes: Long
) {
    val totalBytes: Long
        get() = imageDiskBytes + webViewCacheBytes + shareTempBytes + apkTempBytes + otherCacheBytes
}

object CacheManager {

    private const val PREFS_NAME = "realm_cache_prefs"
    private const val KEY_MAX_IMAGE_CACHE_MB = "max_image_cache_mb"

    fun getMaxImageCacheMb(context: Context): Int =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_MAX_IMAGE_CACHE_MB, 150)

    fun setMaxImageCacheMb(context: Context, mb: Int) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_MAX_IMAGE_CACHE_MB, mb.coerceIn(50, 500))
            .apply()
    }

    suspend fun inspect(context: Context): CacheBreakdown = withContext(Dispatchers.IO) {
        val imageDir = File(context.cacheDir, "image_cache")
        val shareDir = File(context.cacheDir, "shared_images")
        val webDir1 = File(context.cacheDir, "WebView")
        val webDir2 = File(context.applicationInfo.dataDir, "app_webview")
        val apkDir = File(context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS), "apk")

        val imageBytes = dirSize(imageDir)
        val shareBytes = dirSize(shareDir)
        val webBytes = dirSize(webDir1) + dirSize(File(webDir2, "Default/Cache")) + dirSize(File(webDir2, "Cache"))
        val apkBytes = dirSize(apkDir)
        val totalCacheDir = dirSize(context.cacheDir) + dirSize(context.externalCacheDir)
        val known = imageBytes + shareBytes + dirSize(webDir1)
        val other = (totalCacheDir - known).coerceAtLeast(0L)

        CacheBreakdown(
            imageDiskBytes = imageBytes,
            webViewCacheBytes = webBytes,
            shareTempBytes = shareBytes,
            apkTempBytes = apkBytes,
            otherCacheBytes = other
        )
    }

    @OptIn(ExperimentalCoilApi::class)
    suspend fun clearImageCache(context: Context) = withContext(Dispatchers.IO) {
        runCatching { context.imageLoader.memoryCache?.clear() }
        runCatching { context.imageLoader.diskCache?.clear() }
        deleteDirContents(File(context.cacheDir, "image_cache"))
    }

    suspend fun clearWebViewCache(context: Context) = withContext(Dispatchers.IO) {
        deleteDirContents(File(context.cacheDir, "WebView"))
        deleteDirContents(File(context.applicationInfo.dataDir, "app_webview/Default/Cache"))
        deleteDirContents(File(context.applicationInfo.dataDir, "app_webview/Cache"))
    }

    suspend fun clearCookiesAndSiteData() = withContext(Dispatchers.Main) {
        runCatching {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
        runCatching { WebStorage.getInstance().deleteAllData() }
    }

    suspend fun clearTempAndApkFiles(context: Context) = withContext(Dispatchers.IO) {
        deleteDirContents(File(context.cacheDir, "shared_images"))
        deleteDirContents(File(context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS), "apk"))
    }

    suspend fun clearAll(context: Context) {
        clearImageCache(context)
        clearWebViewCache(context)
        clearTempAndApkFiles(context)
        withContext(Dispatchers.IO) {
            deleteDirContents(context.cacheDir)
            deleteDirContents(context.externalCacheDir)
        }
    }

    private fun dirSize(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        return runCatching {
            dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }.getOrDefault(0L)
    }

    private fun deleteDirContents(dir: File?) {
        if (dir == null || !dir.exists()) return
        dir.listFiles()?.forEach { child ->
            runCatching { child.deleteRecursively() }
        }
    }
}
