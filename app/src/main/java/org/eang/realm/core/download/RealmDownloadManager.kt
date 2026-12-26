package org.eang.realm.core.download

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.Request
import org.eang.realm.R
import org.eang.realm.core.network.NetworkClient
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

enum class DownloadStatus {
    QUEUED, RUNNING, COMPLETED, FAILED, CANCELLED
}

data class DownloadTask(
    val id: String,
    val url: String,
    val fileName: String,
    val mimeType: String,
    val totalBytes: Long = -1L,
    val downloadedBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val localUri: String = "",
    val errorMessage: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    val progressPercent: Int
        get() = if (totalBytes > 0L) ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100) else -1
}

object RealmDownloadManager {

    private const val PREFS_NAME = "realm_downloads_prefs"
    private const val KEY_RECORDS = "records_v1"
    private const val CHANNEL_ID = "realm_native_downloads"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            createNotificationChannel(context.applicationContext)
            val saved = loadSavedTasks(context.applicationContext).map { task ->
                if (task.status == DownloadStatus.RUNNING || task.status == DownloadStatus.QUEUED) {
                    task.copy(status = DownloadStatus.CANCELLED)
                } else {
                    task
                }
            }
            _tasks.value = saved
            initialized = true
        }
    }

    fun enqueue(
        context: Context,
        url: String,
        suggestedFileName: String,
        mimeType: String = "application/octet-stream",
        saveToInternalForInstall: Boolean = false,
        onCompleted: ((DownloadTask) -> Unit)? = null
    ): DownloadTask {
        val appCtx = context.applicationContext
        init(appCtx)

        val safeName = sanitizeFileName(suggestedFileName.ifBlank { "download_${System.currentTimeMillis()}" })
        val task = DownloadTask(
            id = UUID.randomUUID().toString().take(12),
            url = url,
            fileName = safeName,
            mimeType = mimeType,
            status = DownloadStatus.QUEUED
        )

        _tasks.update { listOf(task) + it.take(79) }
        persistTasks(appCtx)
        startDownloadJob(appCtx, task, saveToInternalForInstall, onCompleted)
        return task
    }

    fun recordCompletedImage(
        context: Context,
        url: String,
        fileName: String,
        mimeType: String,
        localUri: String,
        sizeBytes: Long
    ) {
        val appCtx = context.applicationContext
        init(appCtx)
        val task = DownloadTask(
            id = UUID.randomUUID().toString().take(12),
            url = url,
            fileName = fileName,
            mimeType = mimeType,
            totalBytes = sizeBytes,
            downloadedBytes = sizeBytes,
            status = DownloadStatus.COMPLETED,
            localUri = localUri
        )
        _tasks.update { listOf(task) + it.take(79) }
        persistTasks(appCtx)
    }

    fun cancel(context: Context, taskId: String) {
        activeJobs.remove(taskId)?.cancel()
        updateTask(context.applicationContext, taskId) {
            it.copy(status = DownloadStatus.CANCELLED, speedBytesPerSec = 0L)
        }
        cancelNotification(context.applicationContext, taskId)
    }

    fun retry(context: Context, taskId: String) {
        val appCtx = context.applicationContext
        val existing = _tasks.value.firstOrNull { it.id == taskId } ?: return
        val reset = existing.copy(
            status = DownloadStatus.QUEUED,
            downloadedBytes = 0L,
            speedBytesPerSec = 0L,
            errorMessage = ""
        )
        updateTask(appCtx, taskId) { reset }
        val isApk = reset.fileName.endsWith(".apk", ignoreCase = true)
        startDownloadJob(appCtx, reset, saveToInternalForInstall = isApk, onCompleted = null)
    }

    fun remove(context: Context, taskId: String, deleteFile: Boolean = false) {
        val appCtx = context.applicationContext
        activeJobs.remove(taskId)?.cancel()
        val target = _tasks.value.firstOrNull { it.id == taskId }
        if (deleteFile && target != null && target.localUri.isNotBlank()) {
            runCatching {
                val uri = Uri.parse(target.localUri)
                if (uri.scheme == "content") {
                    appCtx.contentResolver.delete(uri, null, null)
                } else {
                    uri.path?.let { File(it).delete() }
                }
            }
        }
        _tasks.update { it.filterNot { item -> item.id == taskId } }
        persistTasks(appCtx)
        cancelNotification(appCtx, taskId)
    }

    fun clearCompleted(context: Context) {
        _tasks.update { it.filter { t -> t.status == DownloadStatus.RUNNING || t.status == DownloadStatus.QUEUED } }
        persistTasks(context.applicationContext)
    }

    fun openDownloadedFile(context: Context, task: DownloadTask): Boolean {
        if (task.localUri.isBlank()) return false
        return runCatching {
            val rawUri = Uri.parse(task.localUri)
            val shareUri = if (rawUri.scheme == "file" && rawUri.path != null) {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(rawUri.path!!))
            } else {
                rawUri
            }
            val mime = if (task.fileName.endsWith(".apk", ignoreCase = true)) {
                "application/vnd.android.package-archive"
            } else {
                task.mimeType.ifBlank { "*/*" }
            }
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(shareUri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun startDownloadJob(
        appCtx: Context,
        task: DownloadTask,
        saveToInternalForInstall: Boolean,
        onCompleted: ((DownloadTask) -> Unit)?
    ) {
        val job = scope.launch {
            try {
                updateTask(appCtx, task.id) { it.copy(status = DownloadStatus.RUNNING, errorMessage = "") }
                notifyProgress(appCtx, task, 0, -1, false)

                val req = Request.Builder().url(task.url).build()
                NetworkClient.httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
                    val body = resp.body ?: throw IOException("空响应体")
                    val total = body.contentLength()
                    val resolvedMime = resp.header("Content-Type")
                        ?.substringBefore(';')
                        ?.trim()
                        ?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
                        ?: task.mimeType

                    val dest = createOutputTarget(appCtx, task.fileName, resolvedMime, saveToInternalForInstall)
                    var downloaded = 0L
                    var lastTime = System.currentTimeMillis()
                    var lastBytes = 0L

                    try {
                        dest.openOut().use { out ->
                            body.byteStream().use { input ->
                                val buf = ByteArray(16 * 1024)
                                while (true) {
                                    val read = input.read(buf)
                                    if (read == -1) break
                                    out.write(buf, 0, read)
                                    downloaded += read

                                    val now = System.currentTimeMillis()
                                    val dt = now - lastTime
                                    if (dt >= 350L) {
                                        val speed = ((downloaded - lastBytes) * 1000L) / dt.coerceAtLeast(1L)
                                        lastTime = now
                                        lastBytes = downloaded
                                        updateTask(appCtx, task.id) {
                                            it.copy(
                                                totalBytes = total,
                                                downloadedBytes = downloaded,
                                                speedBytesPerSec = speed,
                                                mimeType = resolvedMime
                                            )
                                        }
                                        val pct = if (total > 0) ((downloaded * 100L) / total).toInt() else -1
                                        notifyProgress(appCtx, task, pct, speed, false)
                                    }
                                }
                                out.flush()
                            }
                        }
                        val finalUri = dest.commit()
                        val finalTask = task.copy(
                            totalBytes = if (total > 0) total else downloaded,
                            downloadedBytes = downloaded,
                            speedBytesPerSec = 0L,
                            mimeType = resolvedMime,
                            status = DownloadStatus.COMPLETED,
                            localUri = finalUri.toString()
                        )
                        updateTask(appCtx, task.id) { finalTask }
                        notifyProgress(appCtx, finalTask, 100, 0L, true)
                        onCompleted?.invoke(finalTask)
                    } catch (e: Exception) {
                        dest.abort()
                        throw e
                    }
                }
            } catch (_: CancellationException) {
                updateTask(appCtx, task.id) {
                    it.copy(status = DownloadStatus.CANCELLED, speedBytesPerSec = 0L)
                }
                cancelNotification(appCtx, task.id)
            } catch (e: Exception) {
                updateTask(appCtx, task.id) {
                    it.copy(
                        status = DownloadStatus.FAILED,
                        speedBytesPerSec = 0L,
                        errorMessage = e.message ?: "下载失败"
                    )
                }
                cancelNotification(appCtx, task.id)
            } finally {
                activeJobs.remove(task.id)
            }
        }
        activeJobs[task.id] = job
    }

    private interface OutputTarget {
        fun openOut(): java.io.OutputStream
        fun commit(): Uri
        fun abort()
    }

    private fun createOutputTarget(
        context: Context,
        fileName: String,
        mimeType: String,
        saveToInternalForInstall: Boolean
    ): OutputTarget {
        if (saveToInternalForInstall || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val dir = if (saveToInternalForInstall) {
                File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.cacheDir, "apk")
            } else {
                @Suppress("DEPRECATION")
                File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "之境")
            }
            dir.mkdirs()
            val file = File(dir, fileName)
            return object : OutputTarget {
                override fun openOut() = FileOutputStream(file)
                override fun commit(): Uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    file
                )
                override fun abort() {
                    runCatching { file.delete() }
                }
            }
        }

        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, mimeType)
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/之境")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("无法创建下载文件")
        return object : OutputTarget {
            override fun openOut() = resolver.openOutputStream(uri) ?: throw IOException("无法写入文件")
            override fun commit(): Uri {
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                return uri
            }
            override fun abort() {
                runCatching { resolver.delete(uri, null, null) }
            }
        }
    }

    private fun updateTask(context: Context, id: String, transform: (DownloadTask) -> DownloadTask) {
        _tasks.update { list ->
            list.map { if (it.id == id) transform(it) else it }
        }
        persistTasks(context)
    }

    private fun persistTasks(context: Context) {
        val arr = JSONArray()
        _tasks.value.take(80).forEach { t ->
            arr.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("url", t.url)
                    put("fileName", t.fileName)
                    put("mimeType", t.mimeType)
                    put("totalBytes", t.totalBytes)
                    put("downloadedBytes", t.downloadedBytes)
                    put("status", t.status.name)
                    put("localUri", t.localUri)
                    put("errorMessage", t.errorMessage)
                    put("createdAt", t.createdAt)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_RECORDS, arr.toString())
            .apply()
    }

    private fun loadSavedTasks(context: Context): List<DownloadTask> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_RECORDS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val status = runCatching { DownloadStatus.valueOf(o.optString("status")) }
                        .getOrDefault(DownloadStatus.COMPLETED)
                    add(
                        DownloadTask(
                            id = o.optString("id"),
                            url = o.optString("url"),
                            fileName = o.optString("fileName"),
                            mimeType = o.optString("mimeType"),
                            totalBytes = o.optLong("totalBytes", -1L),
                            downloadedBytes = o.optLong("downloadedBytes", 0L),
                            status = status,
                            localUri = o.optString("localUri"),
                            errorMessage = o.optString("errorMessage"),
                            createdAt = o.optLong("createdAt", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(CHANNEL_ID, "之境下载", NotificationManager.IMPORTANCE_LOW)
            nm.createNotificationChannel(ch)
        }
    }

    private fun canNotify(context: Context): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun notifyProgress(context: Context, task: DownloadTask, pct: Int, speed: Long, done: Boolean) {
        if (!canNotify(context)) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_vec_download)
            .setContentTitle(task.fileName)
            .setOnlyAlertOnce(true)
        if (done) {
            builder.setContentText("下载完成 · ${formatBytes(task.downloadedBytes)}")
                .setProgress(0, 0, false)
                .setAutoCancel(true)
        } else {
            val speedText = if (speed > 0) " · ${formatBytes(speed)}/s" else ""
            builder.setContentText(if (pct >= 0) "$pct%$speedText" else "下载中$speedText")
                .setProgress(100, pct.coerceAtLeast(0), pct < 0)
                .setOngoing(true)
        }
        nm.notify(task.id.hashCode(), builder.build())
    }

    private fun cancelNotification(context: Context, taskId: String) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(taskId.hashCode())
    }

    internal fun sanitizeFileName(raw: String): String =
        raw.replace(Regex("[\\\\/:*?\"<>|\\r\\n]+"), "_").trim().take(80).ifBlank { "file" }

    fun formatBytes(bytes: Long): String {
        if (bytes < 0) return "—"
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(java.util.Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format(java.util.Locale.US, "%.2f MB", mb)
        return String.format(java.util.Locale.US, "%.2f GB", mb / 1024.0)
    }
}
