package org.eang.realm.core.storage

import android.app.WallpaperManager
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.eang.realm.core.network.NetworkClient
import org.eang.realm.data.model.LocalImageItem
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

object ImageSaver {

    private const val RELATIVE_PICTURES_DIR = "Pictures/之境/一图"

    data class SavedResult(val uri: Uri, val displayName: String)

    suspend fun saveImageToGallery(
        context: Context,
        imageUrl: String,
        cacheKey: String?,
        filePrefix: String
    ): SavedResult = withContext(Dispatchers.IO) {
        val bytes = loadImageBytes(context, imageUrl, cacheKey)
        val (mime, ext) = detectMimeAndExt(bytes, imageUrl)
        val safePrefix = filePrefix.replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_").take(32)
        val fileName = "${safePrefix}_${System.currentTimeMillis()}.$ext"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, mime)
                put(MediaStore.Images.Media.RELATIVE_PATH, RELATIVE_PICTURES_DIR)
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("无法创建相册条目")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    out.write(bytes)
                    out.flush()
                } ?: throw IOException("无法写入图片数据")
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                org.eang.realm.core.download.RealmDownloadManager.recordCompletedImage(
                    context, imageUrl, fileName, mime, uri.toString(), bytes.size.toLong()
                )
                SavedResult(uri, fileName)
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "之境/一图"
            )
            if (!dir.exists() && !dir.mkdirs()) {
                throw IOException("无法创建保存目录")
            }
            val outFile = File(dir, fileName)
            FileOutputStream(outFile).use { it.write(bytes) }
            MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), arrayOf(mime), null)
            val fileUri = Uri.fromFile(outFile)
            org.eang.realm.core.download.RealmDownloadManager.recordCompletedImage(
                context, imageUrl, fileName, mime, fileUri.toString(), bytes.size.toLong()
            )
            SavedResult(fileUri, fileName)
        }
    }

    suspend fun prepareShareUri(
        context: Context,
        imageUrl: String,
        cacheKey: String?,
        filePrefix: String
    ): Pair<Uri, String> = withContext(Dispatchers.IO) {
        val bytes = loadImageBytes(context, imageUrl, cacheKey)
        val (mime, ext) = detectMimeAndExt(bytes, imageUrl)
        val shareDir = File(context.cacheDir, "shared_images").apply { mkdirs() }
        shareDir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(10)?.forEach { it.delete() }
        val safePrefix = filePrefix.replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_").take(24)
        val file = File(shareDir, "${safePrefix}_${System.currentTimeMillis()}.$ext")
        FileOutputStream(file).use { it.write(bytes) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        uri to mime
    }

    suspend fun setAsWallpaper(
        context: Context,
        imageUrl: String,
        cacheKey: String?,
        flag: Int
    ) = withContext(Dispatchers.IO) {
        val bytes = loadImageBytes(context, imageUrl, cacheKey)
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: throw IOException("图片解码失败")
        try {
            val wm = WallpaperManager.getInstance(context)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                wm.setBitmap(bitmap, null, true, flag)
            } else {
                wm.setBitmap(bitmap)
            }
        } finally {
            bitmap.recycle()
        }
    }

    suspend fun listSavedImages(context: Context): List<LocalImageItem> = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val list = mutableListOf<LocalImageItem>()
            val projection = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.DATE_ADDED,
                MediaStore.Images.Media.SIZE,
                MediaStore.Images.Media.RELATIVE_PATH
            )
            val selection = "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?"
            val selectionArgs = arrayOf("%之境%")
            val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"
            runCatching {
                context.contentResolver.query(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    selection,
                    selectionArgs,
                    sortOrder
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                    val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                    val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                    val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idCol)
                        val contentUri = ContentUris.withAppendedId(
                            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                            id
                        )
                        list.add(
                            LocalImageItem(
                                uriString = contentUri.toString(),
                                displayName = cursor.getString(nameCol) ?: "image",
                                dateAddedSec = cursor.getLong(dateCol),
                                sizeBytes = cursor.getLong(sizeCol)
                            )
                        )
                    }
                }
            }
            list
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "之境/一图"
            )
            dir.listFiles()
                ?.filter { it.isFile }
                ?.sortedByDescending { it.lastModified() }
                ?.map {
                    LocalImageItem(
                        uriString = Uri.fromFile(it).toString(),
                        displayName = it.name,
                        dateAddedSec = it.lastModified() / 1000L,
                        sizeBytes = it.length()
                    )
                } ?: emptyList()
        }
    }

    suspend fun deleteLocalImage(context: Context, uriString: String): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val uri = Uri.parse(uriString)
                if (uri.scheme == "content") {
                    context.contentResolver.delete(uri, null, null) > 0
                } else {
                    uri.path?.let { File(it).delete() } ?: false
                }
            }.getOrDefault(false)
        }

    suspend fun calculateCacheSizeBytes(context: Context): Long = withContext(Dispatchers.IO) {
        dirSize(context.cacheDir) + dirSize(context.externalCacheDir)
    }

    @OptIn(ExperimentalCoilApi::class)
    suspend fun clearAllCache(context: Context) = withContext(Dispatchers.IO) {
        runCatching { context.imageLoader.memoryCache?.clear() }
        runCatching { context.imageLoader.diskCache?.clear() }
        deleteDirContents(context.cacheDir)
        deleteDirContents(context.externalCacheDir)
    }

    private fun dirSize(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private fun deleteDirContents(dir: File?) {
        if (dir == null || !dir.exists()) return
        dir.listFiles()?.forEach { child ->
            runCatching { child.deleteRecursively() }
        }
    }

    @OptIn(ExperimentalCoilApi::class)
    private fun loadImageBytes(context: Context, imageUrl: String, cacheKey: String?): ByteArray {
        if (!cacheKey.isNullOrBlank()) {
            val snapshot = runCatching {
                context.imageLoader.diskCache?.openSnapshot(cacheKey)
            }.getOrNull()
            if (snapshot != null) {
                snapshot.use { snap ->
                    val file = snap.data.toFile()
                    if (file.exists() && file.length() > 0L) {
                        return file.readBytes()
                    }
                }
            }
        }
        val req = Request.Builder().url(imageUrl).build()
        NetworkClient.httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            return resp.body?.bytes() ?: throw IOException("空响应")
        }
    }

    internal fun detectMimeAndExt(bytes: ByteArray, url: String): Pair<String, String> {
        if (bytes.size >= 12) {
            if (bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
            ) {
                return "image/png" to "png"
            }
            if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()) {
                return "image/jpeg" to "jpg"
            }
            if (bytes[0] == 0x47.toByte() && bytes[1] == 0x49.toByte() && bytes[2] == 0x46.toByte()) {
                return "image/gif" to "gif"
            }
            if (bytes[0] == 0x52.toByte() && bytes[1] == 0x49.toByte() &&
                bytes[2] == 0x46.toByte() && bytes[3] == 0x46.toByte() &&
                bytes[8] == 0x57.toByte() && bytes[9] == 0x45.toByte() &&
                bytes[10] == 0x42.toByte() && bytes[11] == 0x50.toByte()
            ) {
                return "image/webp" to "webp"
            }
        }
        val ext = url.substringBefore('?').substringAfterLast('.', "jpg").lowercase()
        return when (ext) {
            "png" -> "image/png" to "png"
            "webp" -> "image/webp" to "webp"
            "gif" -> "image/gif" to "gif"
            else -> "image/jpeg" to "jpg"
        }
    }
}
