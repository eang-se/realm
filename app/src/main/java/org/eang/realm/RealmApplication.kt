package org.eang.realm

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import org.eang.realm.core.download.RealmDownloadManager
import org.eang.realm.core.network.NetworkClient
import org.eang.realm.core.storage.CacheManager
import org.eang.realm.core.storage.PreferencesManager

class RealmApplication : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        PreferencesManager.applySavedTheme(this)
        RealmDownloadManager.init(this)
    }

    override fun newImageLoader(): ImageLoader {
        val maxDiskMb = CacheManager.getMaxImageCacheMb(this).toLong()
        return ImageLoader.Builder(this)
            .okHttpClient(NetworkClient.httpClient)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(maxDiskMb * 1024L * 1024L)
                    .build()
            }
            .crossfade(true)
            .respectCacheHeaders(false)
            .build()
    }
}
