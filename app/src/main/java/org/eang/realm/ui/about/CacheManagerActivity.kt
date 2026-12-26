package org.eang.realm.ui.about

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import org.eang.realm.core.download.RealmDownloadManager
import org.eang.realm.core.storage.CacheManager
import org.eang.realm.core.ui.SystemBarsHelper
import org.eang.realm.databinding.ActivityCacheManagerBinding

class CacheManagerActivity : AppCompatActivity() {

    private lateinit var binding: ActivityCacheManagerBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBarsHelper.setupEdgeToEdge(this)
        binding = ActivityCacheManagerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        SystemBarsHelper.applyTopBarInsets(binding.appBarLayout)
        SystemBarsHelper.applyBottomInsetsPadding(binding.scrollView)

        setSupportActionBar(binding.toolbar)
        binding.toolbar.setNavigationOnClickListener { finish() }

        refreshStats()
        refreshMaxLimit()

        binding.btnClearAll.setOnClickListener {
            lifecycleScope.launch {
                CacheManager.clearAll(this@CacheManagerActivity)
                refreshStats()
                Toast.makeText(this@CacheManagerActivity, "全部缓存已清理", Toast.LENGTH_SHORT).show()
            }
        }

        binding.rowImageCache.setOnClickListener {
            lifecycleScope.launch {
                CacheManager.clearImageCache(this@CacheManagerActivity)
                refreshStats()
                Toast.makeText(this@CacheManagerActivity, "图片缓存已清理", Toast.LENGTH_SHORT).show()
            }
        }

        binding.rowWebCache.setOnClickListener {
            lifecycleScope.launch {
                CacheManager.clearWebViewCache(this@CacheManagerActivity)
                refreshStats()
                Toast.makeText(this@CacheManagerActivity, "网页缓存已清理", Toast.LENGTH_SHORT).show()
            }
        }

        binding.rowTempFiles.setOnClickListener {
            lifecycleScope.launch {
                CacheManager.clearTempAndApkFiles(this@CacheManagerActivity)
                refreshStats()
                Toast.makeText(this@CacheManagerActivity, "临时文件已清理", Toast.LENGTH_SHORT).show()
            }
        }

        binding.rowCookies.setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setTitle("清除站点数据")
                .setMessage("清除后网页登录态与部分 H5 游戏本地存档将被重置，是否继续？")
                .setPositiveButton("确认清除") { _, _ ->
                    lifecycleScope.launch {
                        CacheManager.clearCookiesAndSiteData()
                        refreshStats()
                        Toast.makeText(this@CacheManagerActivity, "站点数据已清除", Toast.LENGTH_SHORT).show()
                    }
                }
                .setNegativeButton("取消", null)
                .show()
        }

        binding.rowMaxCache.setOnClickListener {
            val options = arrayOf("80 MB", "150 MB", "300 MB", "500 MB")
            val values = intArrayOf(80, 150, 300, 500)
            val current = CacheManager.getMaxImageCacheMb(this)
            val checked = values.indexOf(current).takeIf { it >= 0 } ?: 1
            MaterialAlertDialogBuilder(this)
                .setTitle("图片磁盘缓存上限")
                .setSingleChoiceItems(options, checked) { dialog, which ->
                    CacheManager.setMaxImageCacheMb(this, values[which])
                    refreshMaxLimit()
                    dialog.dismiss()
                }
                .show()
        }
    }

    private fun refreshMaxLimit() {
        binding.tvMaxCacheValue.text = "${CacheManager.getMaxImageCacheMb(this)} MB"
    }

    private fun refreshStats() {
        lifecycleScope.launch {
            val b = CacheManager.inspect(this@CacheManagerActivity)
            binding.tvTotalCache.text = RealmDownloadManager.formatBytes(b.totalBytes)
            binding.tvImageCacheSize.text = RealmDownloadManager.formatBytes(b.imageDiskBytes)
            binding.tvWebCacheSize.text = RealmDownloadManager.formatBytes(b.webViewCacheBytes)
            binding.tvTempSize.text = RealmDownloadManager.formatBytes(b.shareTempBytes + b.apkTempBytes)
        }
    }
}
