package org.eang.realm.ui.main

import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import org.eang.realm.BuildConfig
import org.eang.realm.R
import org.eang.realm.core.download.RealmDownloadManager
import org.eang.realm.core.storage.ImageSaver
import org.eang.realm.core.storage.PreferencesManager
import org.eang.realm.core.ui.SystemBarsHelper
import org.eang.realm.data.legal.LegalRepository
import org.eang.realm.data.legal.RealmLegalDocs
import org.eang.realm.data.model.AppUpdateInfo
import org.eang.realm.data.repository.UpdateRepository
import org.eang.realm.data.repository.YanyinRepository
import org.eang.realm.databinding.ActivityMainBinding
import org.eang.realm.ui.about.AboutActivity
import org.eang.realm.ui.about.CacheManagerActivity
import org.eang.realm.ui.about.LegalActivity
import org.eang.realm.ui.browser.BrowserActivity
import org.eang.realm.ui.fenfan.FenfanActivity
import org.eang.realm.ui.gallery.LocalGalleryActivity
import org.eang.realm.ui.hanqi.HanqiActivity
import org.eang.realm.ui.tools.DownloadManagerActivity
import org.eang.realm.ui.tools.ToolsActivity
import org.eang.realm.ui.yanyin.YanyinActivity
import org.eang.realm.ui.yitu.YituActivity
import org.eang.realm.ui.yiyou.YiyouActivity

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val yanyinRepo = YanyinRepository()
    private val updateRepo = UpdateRepository()
    private val bannerHandler = Handler(Looper.getMainLooper())
    private val bannerImages = listOf(R.drawable.ar1, R.drawable.ar2, R.drawable.ar3)
    private val bannerCaptions = listOf(
        "渐入佳境。" to "多元美图 · 原生游乐 · 言音拾句 · 离线工具",
        "一图一世界" to "12 组高速图源 · 二次元 · 摄影 · 4K · 博物馆名画",
        "指尖游艺" to "原生离线棋牌 · B Games 引擎直启与虚拟手柄"
    )

    companion object {
        private var sessionUnlocked = false
        private var sessionUpdateChecked = false
    }

    private val autoScrollRunnable = object : Runnable {
        override fun run() {
            if (bannerImages.isNotEmpty()) {
                val next = (binding.bannerPager.currentItem + 1) % bannerImages.size
                binding.bannerPager.setCurrentItem(next, true)
                bannerHandler.postDelayed(this, 5000L)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBarsHelper.setupEdgeToEdge(this)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        SystemBarsHelper.applyTopBarInsets(binding.topHeader)
        SystemBarsHelper.applyBottomInsetsPadding(binding.scrollView)

        setupBanner()
        setupCards()
        updateThemeIcon()
        loadDailyQuote()

        binding.tvFooter.text = "之境 ${BuildConfig.VERSION_NAME} · 未镜共鸣 · 游帜希言团队"
        binding.tvFooter.setOnClickListener {
            BrowserActivity.open(this, RealmLegalDocs.GITHUB_URL, "GitHub")
        }

        // Sync live legal doc cache in background
        lifecycleScope.launch { LegalRepository.fetchLive(this@MainActivity) }

        val localLegal = LegalRepository.getLocalOrCached(this)
        if (!PreferencesManager.isLegalAccepted(this, localLegal.version)) {
            promptLegalConsent(localLegal.version, localLegal.summaryForDialog)
        } else if (!sessionUnlocked && PreferencesManager.hasAppLock(this)) {
            promptAppUnlock()
        } else {
            runAutoUpdateCheckIfEnabled()
        }
    }

    override fun onResume() {
        super.onResume()
        updateThemeIcon()
        refreshGalleryCount()
        bannerHandler.removeCallbacks(autoScrollRunnable)
        bannerHandler.postDelayed(autoScrollRunnable, 5000L)
    }

    override fun onPause() {
        super.onPause()
        bannerHandler.removeCallbacks(autoScrollRunnable)
    }

    private fun updateThemeIcon() {
        val isNight = PreferencesManager.isNightMode(this)
        binding.ivThemeIcon.setImageResource(
            if (isNight) R.drawable.ic_vec_sun else R.drawable.ic_vec_moon
        )
    }

    private fun refreshGalleryCount() {
        lifecycleScope.launch {
            runCatching { ImageSaver.listSavedImages(this@MainActivity).size }
                .onSuccess { count ->
                    binding.tvGalleryCount.text = if (count > 0) "共 $count 张图片" else "已保存图片"
                }
        }
    }

    private fun loadDailyQuote() {
        binding.btnRefreshHomeQuote.isEnabled = false
        lifecycleScope.launch {
            runCatching { yanyinRepo.fetchHitokoto("") }
                .onSuccess { q ->
                    binding.tvHomeQuote.text = "「${q.text}」"
                    val meta = buildString {
                        if (q.source.isNotBlank()) append("《${q.source}》")
                        if (q.author.isNotBlank()) {
                            if (isNotEmpty()) append(" · ")
                            append(q.author)
                        }
                    }.ifBlank { "一言" }
                    binding.tvHomeQuoteSource.text = meta
                }
            binding.btnRefreshHomeQuote.isEnabled = true
        }
    }

    private fun runAutoUpdateCheckIfEnabled() {
        if (sessionUpdateChecked || !PreferencesManager.isAutoUpdateEnabled(this)) return
        sessionUpdateChecked = true
        lifecycleScope.launch {
            runCatching { updateRepo.fetchLatest() }
                .onSuccess { info ->
                    if (info.versionCode > BuildConfig.VERSION_CODE && info.apkUrl.isNotBlank()) {
                        binding.viewUpdateDot.visibility = View.VISIBLE
                        if (PreferencesManager.getSkippedUpdateVersion(this@MainActivity) != info.versionCode) {
                            showAutoUpdateDialog(info)
                        }
                    }
                }
        }
    }

    private fun showAutoUpdateDialog(info: AppUpdateInfo) {
        if (isFinishing || isDestroyed) return
        MaterialAlertDialogBuilder(this)
            .setTitle("发现新版本 v${info.versionName}")
            .setMessage(
                "当前版本：v${BuildConfig.VERSION_NAME}\n" +
                    "发布日期：${info.updateTime}\n\n" +
                    info.updateLog
            )
            .setPositiveButton("立即下载更新") { _, _ ->
                RealmDownloadManager.enqueue(
                    context = this,
                    url = info.apkUrl,
                    suggestedFileName = "之境_${info.versionName}.apk",
                    mimeType = "application/vnd.android.package-archive",
                    saveToInternalForInstall = true
                ) { doneTask ->
                    runOnUiThread {
                        Toast.makeText(this, "更新包已就绪，正在拉起安装…", Toast.LENGTH_SHORT).show()
                        RealmDownloadManager.openDownloadedFile(this, doneTask)
                    }
                }
                Toast.makeText(this, "已开始下载 v${info.versionName}", Toast.LENGTH_SHORT).show()
                startActivity(Intent(this, DownloadManagerActivity::class.java))
            }
            .setNeutralButton("忽略此版本") { _, _ ->
                PreferencesManager.setSkippedUpdateVersion(this, info.versionCode)
            }
            .setNegativeButton("稍后再说", null)
            .show()
    }

    private fun setupBanner() {
        binding.bannerPager.adapter = object : RecyclerView.Adapter<BannerHolder>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): BannerHolder {
                val iv = LayoutInflater.from(parent.context)
                    .inflate(R.layout.item_banner, parent, false) as ImageView
                return BannerHolder(iv)
            }

            override fun onBindViewHolder(holder: BannerHolder, position: Int) {
                holder.imageView.setImageResource(bannerImages[position])
            }

            override fun getItemCount(): Int = bannerImages.size
        }
        renderBannerDots(0)
        binding.bannerPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                renderBannerDots(position)
                val (title, sub) = bannerCaptions[position % bannerCaptions.size]
                binding.tvBannerCaption.text = title
                binding.tvBannerSub.text = sub
            }
        })
    }

    private fun renderBannerDots(selected: Int) {
        val container = binding.bannerDots
        val dp = resources.displayMetrics.density
        container.removeAllViews()
        repeat(bannerImages.size) { i ->
            val isSel = i == selected
            val w = ((if (isSel) 18 else 6) * dp).toInt()
            val h = (6 * dp).toInt()
            val dot = View(this).apply {
                layoutParams = LinearLayout.LayoutParams(w, h).apply {
                    val m = (3 * dp).toInt()
                    setMargins(m, 0, m, 0)
                }
                background = GradientDrawable().apply {
                    cornerRadius = 99f
                    setColor(if (isSel) 0xFFFFFFFF.toInt() else 0x80FFFFFF.toInt())
                }
            }
            container.addView(dot)
        }
    }

    private fun setupCards() {
        binding.btnThemeToggle.setOnClickListener {
            PreferencesManager.toggleLightDark(this)
        }
        binding.btnHeaderAbout.setOnClickListener {
            startActivity(Intent(this, AboutActivity::class.java))
        }
        binding.cardDailyQuote.setOnClickListener {
            startActivity(Intent(this, YanyinActivity::class.java))
        }
        binding.btnRefreshHomeQuote.setOnClickListener {
            loadDailyQuote()
        }
        binding.cardYitu.setOnClickListener {
            startActivity(Intent(this, YituActivity::class.java))
        }
        binding.cardYiyou.setOnClickListener {
            startActivity(Intent(this, YiyouActivity::class.java))
        }
        binding.cardGallery.setOnClickListener {
            startActivity(Intent(this, LocalGalleryActivity::class.java))
        }
        binding.cardYanyin.setOnClickListener {
            startActivity(Intent(this, YanyinActivity::class.java))
        }
        binding.cardTools.setOnClickListener {
            startActivity(Intent(this, ToolsActivity::class.java))
        }
        binding.cardFenfan.setOnClickListener {
            startActivity(Intent(this, FenfanActivity::class.java))
        }
        binding.cardHanqi.setOnClickListener {
            startActivity(Intent(this, HanqiActivity::class.java))
        }
        binding.cardDownloads.setOnClickListener {
            startActivity(Intent(this, DownloadManagerActivity::class.java))
        }
        binding.cardCache.setOnClickListener {
            startActivity(Intent(this, CacheManagerActivity::class.java))
        }
        binding.cardAbout.setOnClickListener {
            startActivity(Intent(this, AboutActivity::class.java))
        }
    }

    private fun promptLegalConsent(version: Int, summaryText: String) {
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("用户协议与隐私政策")
            .setMessage(summaryText)
            .setCancelable(false)
            .setPositiveButton("同意并继续") { _, _ ->
                PreferencesManager.setLegalAccepted(this, version)
                if (!sessionUnlocked && PreferencesManager.hasAppLock(this)) {
                    promptAppUnlock()
                } else {
                    runAutoUpdateCheckIfEnabled()
                }
            }
            .setNeutralButton("查看完整协议", null)
            .setNegativeButton("不同意并退出") { _, _ -> finish() }
            .create()

        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                startActivity(Intent(this, LegalActivity::class.java))
            }
        }
        dialog.show()
    }

    private fun promptAppUnlock() {
        val expected = PreferencesManager.getAppLockPin(this)
        if (expected.isEmpty()) return
        val pad = (22 * resources.displayMetrics.density).toInt()
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
        }
        val etPin = EditText(this).apply {
            hint = "请输入启动密码"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            isSingleLine = true
        }
        container.addView(etPin)

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("之境已锁定")
            .setView(container)
            .setCancelable(false)
            .setPositiveButton("解锁", null)
            .setNegativeButton("退出") { _, _ -> finish() }
            .create()

        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (etPin.text.toString() == expected) {
                    sessionUnlocked = true
                    dialog.dismiss()
                    runAutoUpdateCheckIfEnabled()
                } else {
                    etPin.text.clear()
                    Toast.makeText(this, "密码错误", Toast.LENGTH_SHORT).show()
                }
            }
        }
        dialog.show()
    }

    private class BannerHolder(val imageView: ImageView) : RecyclerView.ViewHolder(imageView)
}
