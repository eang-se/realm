package org.eang.realm.ui.about

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import org.eang.realm.BuildConfig
import org.eang.realm.core.download.RealmDownloadManager
import org.eang.realm.core.storage.CacheManager
import org.eang.realm.core.storage.PreferencesManager
import org.eang.realm.core.ui.SystemBarsHelper
import org.eang.realm.data.repository.UpdateRepository
import org.eang.realm.databinding.ActivityAboutBinding
import org.eang.realm.ui.browser.BrowserActivity
import org.eang.realm.ui.tools.DownloadManagerActivity

class AboutActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAboutBinding
    private val updateRepository = UpdateRepository()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBarsHelper.setupEdgeToEdge(this)
        binding = ActivityAboutBinding.inflate(layoutInflater)
        setContentView(binding.root)

        SystemBarsHelper.applyTopBarInsets(binding.appBarLayout)
        SystemBarsHelper.applyBottomInsetsPadding(binding.scrollView)

        setSupportActionBar(binding.toolbar)
        binding.toolbar.setNavigationOnClickListener { finish() }

        binding.tvHeroVersion.text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
        binding.tvVersionCode.text = BuildConfig.VERSION_NAME

        refreshThemeValue()
        refreshAppLockStatus()
        refreshCacheSize()
        setupRows()
    }

    private fun setupRows() {
        binding.rowCheckUpdate.setOnClickListener { checkUpdate() }
        binding.rowCheckUpdate.setOnLongClickListener {
            val enabled = !PreferencesManager.isAutoUpdateEnabled(this)
            PreferencesManager.setAutoUpdateEnabled(this, enabled)
            Toast.makeText(
                this,
                if (enabled) "已开启启动自动检查更新" else "已关闭启动自动检查更新",
                Toast.LENGTH_SHORT
            ).show()
            refreshAutoUpdateHint()
            true
        }
        refreshAutoUpdateHint()

        binding.rowThemeMode.setOnClickListener {
            val modes = arrayOf("浅色模式", "深色模式", "跟随系统")
            val current = PreferencesManager.getThemeMode(this)
            MaterialAlertDialogBuilder(this)
                .setTitle("主题外观")
                .setSingleChoiceItems(modes, current) { dialog, which ->
                    PreferencesManager.setThemeMode(this, which)
                    refreshThemeValue()
                    dialog.dismiss()
                }
                .show()
        }

        binding.rowAppLock.setOnClickListener { manageAppLock() }

        binding.rowClearCache.setOnClickListener {
            startActivity(Intent(this, CacheManagerActivity::class.java))
        }

        binding.rowTeam.setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setTitle("制作团队")
                .setMessage(
                    "原出品方与监督方：\nBkI.OL（BkI工作室一光计划）\n\n" +
                        "运营主体：\n未镜共鸣（Nev:Mir.Net）企划\n\n" +
                        "开发方：\n游帜希言团队\n\n" +
                        "主要贡献者：\nEang_\nYU_Skou"
                )
                .setPositiveButton("确定", null)
                .show()
        }

        binding.rowDocs.setOnClickListener {
            startActivity(Intent(this, LegalActivity::class.java))
        }

        binding.rowAgeRating.setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setTitle("适龄标示")
                .setMessage("本软件适用年龄 16+，限制级图源默认关闭且仅限成年人开启。\n\n请确保您的使用行为符合所在国家或地区的法律法规。")
                .setPositiveButton("确定", null)
                .show()
        }

        binding.rowParams.setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setTitle("版本参数")
                .setMessage(
                    "主程序：${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）\n" +
                        "一图多元瀑布流：3.3\n" +
                        "弋游与 B Games 直启引擎：3.3\n" +
                        "纷繁 AGE 原生追番：3.3\n" +
                        "本地图库 · 言音 · 函启：3.3\n" +
                        "原生下载与缓存管理：3.3\n" +
                        "实时云端协议同步：3.3\n" +
                        "当前系统：Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n" +
                        "最低支持：Android 6.0 (API 23)"
                )
                .setPositiveButton("确定", null)
                .show()
        }

        binding.rowGitee.setOnClickListener {
            BrowserActivity.open(this, org.eang.realm.data.legal.RealmLegalDocs.GITHUB_URL, "GitHub")
        }
    }

    private fun refreshAppLockStatus() {
        binding.tvAppLockStatus.text = if (PreferencesManager.hasAppLock(this)) "已开启" else "未开启"
    }

    private fun manageAppLock() {
        val currentPin = PreferencesManager.getAppLockPin(this)
        if (currentPin.isEmpty()) {
            promptSetNewPin()
        } else {
            val options = arrayOf("修改密码", "关闭密码锁")
            MaterialAlertDialogBuilder(this)
                .setTitle("启动密码锁")
                .setItems(options) { _, which ->
                    verifyCurrentPin(currentPin) {
                        if (which == 0) {
                            promptSetNewPin()
                        } else {
                            PreferencesManager.setAppLockPin(this, "")
                            refreshAppLockStatus()
                            Toast.makeText(this, "启动密码锁已关闭", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                .show()
        }
    }

    private fun verifyCurrentPin(expected: String, onVerified: () -> Unit) {
        val pad = (20 * resources.displayMetrics.density).toInt()
        val box = LinearLayout(this).apply { setPadding(pad, pad / 2, pad, 0) }
        val et = EditText(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            hint = "请输入当前密码"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            isSingleLine = true
        }
        box.addView(et)
        MaterialAlertDialogBuilder(this)
            .setTitle("验证身份")
            .setView(box)
            .setPositiveButton("确定") { _, _ ->
                if (et.text.toString() == expected) {
                    onVerified()
                } else {
                    Toast.makeText(this, "密码错误", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun promptSetNewPin() {
        val pad = (20 * resources.displayMetrics.density).toInt()
        val box = LinearLayout(this).apply { setPadding(pad, pad / 2, pad, 0) }
        val et = EditText(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            hint = "请输入新启动密码"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            isSingleLine = true
        }
        box.addView(et)
        MaterialAlertDialogBuilder(this)
            .setTitle("设置启动密码")
            .setView(box)
            .setPositiveButton("保存") { _, _ ->
                val pin = et.text.toString().trim()
                if (pin.isEmpty()) {
                    Toast.makeText(this, "密码不能为空", Toast.LENGTH_SHORT).show()
                } else {
                    PreferencesManager.setAppLockPin(this, pin)
                    refreshAppLockStatus()
                    Toast.makeText(this, "启动密码已设置", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun refreshAutoUpdateHint() {
        val auto = PreferencesManager.isAutoUpdateEnabled(this)
        binding.tvUpdateStatus.text = if (auto) "自动检查 · 开启" else "仅手动检查"
    }

    private fun refreshThemeValue() {
        binding.tvThemeValue.text = when (PreferencesManager.getThemeMode(this)) {
            PreferencesManager.THEME_DARK -> "深色模式"
            PreferencesManager.THEME_SYSTEM -> "跟随系统"
            else -> "浅色模式"
        }
    }

    override fun onResume() {
        super.onResume()
        refreshCacheSize()
    }

    private fun refreshCacheSize() {
        lifecycleScope.launch {
            val breakdown = CacheManager.inspect(this@AboutActivity)
            binding.tvCacheSize.text = RealmDownloadManager.formatBytes(breakdown.totalBytes)
        }
    }

    private fun checkUpdate() {
        binding.tvUpdateStatus.text = "检查中…"
        binding.rowCheckUpdate.isEnabled = false
        lifecycleScope.launch {
            runCatching {
                updateRepository.fetchLatest()
            }.onSuccess { info ->
                binding.tvUpdateStatus.text = "v${info.versionName}"
                if (info.versionCode > BuildConfig.VERSION_CODE && info.apkUrl.isNotBlank()) {
                    MaterialAlertDialogBuilder(this@AboutActivity)
                        .setTitle("发现新版本 v${info.versionName}")
                        .setMessage(
                            "当前版本：v${BuildConfig.VERSION_NAME}\n" +
                                "发布日期：${info.updateTime}\n\n" +
                                info.updateLog
                        )
                        .setPositiveButton("下载更新") { _, _ -> downloadApk(info.apkUrl, info.versionName) }
                        .setNeutralButton("复制链接") { _, _ ->
                            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("apk_url", info.apkUrl))
                            Toast.makeText(this@AboutActivity, "链接已复制", Toast.LENGTH_SHORT).show()
                        }
                        .setNegativeButton("取消", null)
                        .show()
                } else {
                    MaterialAlertDialogBuilder(this@AboutActivity)
                        .setTitle("已是最新版本")
                        .setMessage("当前版本：v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n远程版本：v${info.versionName} (${info.versionCode})")
                        .setPositiveButton("确定", null)
                        .show()
                }
            }.onFailure { err ->
                binding.tvUpdateStatus.text = "检查失败"
                MaterialAlertDialogBuilder(this@AboutActivity)
                    .setTitle("检查更新失败")
                    .setMessage(err.message ?: "网络连接异常")
                    .setPositiveButton("确定", null)
                    .show()
            }
            binding.rowCheckUpdate.isEnabled = true
        }
    }

    private fun downloadApk(url: String, versionName: String) {
        RealmDownloadManager.enqueue(
            context = this,
            url = url,
            suggestedFileName = "之境_$versionName.apk",
            mimeType = "application/vnd.android.package-archive",
            saveToInternalForInstall = true
        ) { doneTask ->
            runOnUiThread {
                Toast.makeText(this, "更新包下载完成，正在拉起安装…", Toast.LENGTH_SHORT).show()
                RealmDownloadManager.openDownloadedFile(this, doneTask)
            }
        }
        Toast.makeText(this, "已加入内置下载队列", Toast.LENGTH_SHORT).show()
        startActivity(Intent(this, DownloadManagerActivity::class.java))
    }
}
