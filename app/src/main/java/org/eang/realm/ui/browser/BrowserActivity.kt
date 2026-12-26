package org.eang.realm.ui.browser

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.textfield.TextInputEditText
import org.eang.realm.R
import org.eang.realm.core.download.RealmDownloadManager
import org.eang.realm.core.network.NetworkClient
import org.eang.realm.core.storage.PreferencesManager
import org.eang.realm.core.ui.SystemBarsHelper
import org.eang.realm.data.model.QuickSite
import org.eang.realm.databinding.ActivityBrowserV3Binding
import org.eang.realm.ui.tools.DownloadManagerActivity

open class BrowserActivity : AppCompatActivity() {

    protected lateinit var binding: ActivityBrowserV3Binding
    private var desktopMode = false
    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var customVideoView: View? = null
    private var customVideoCallback: WebChromeClient.CustomViewCallback? = null

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val cb = filePathCallback
        filePathCallback = null
        if (cb == null) return@registerForActivityResult
        val uris = if (result.resultCode == Activity.RESULT_OK) {
            WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data)
        } else {
            null
        }
        cb.onReceiveValue(uris)
    }

    companion object {
        private const val EXTRA_URL = "extra_url"
        private const val EXTRA_TITLE = "extra_title"

        fun open(context: Context, url: String, title: String? = null) {
            val intent = Intent(context, BrowserActivity::class.java).apply {
                putExtra(EXTRA_URL, url)
                if (!title.isNullOrBlank()) putExtra(EXTRA_TITLE, title)
            }
            context.startActivity(intent)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBarsHelper.setupEdgeToEdge(this)
        binding = ActivityBrowserV3Binding.inflate(layoutInflater)
        setContentView(binding.root)

        SystemBarsHelper.applyTopBarInsets(binding.appBarLayout)
        SystemBarsHelper.applyBottomInsetsPadding(binding.bottomBar)

        setSupportActionBar(binding.toolbar)
        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.toolbar.title = intent.getStringExtra(EXTRA_TITLE) ?: getString(R.string.browser_title)

        setupWebView()
        setupBottomBar()
        setupBackNavigation()

        onBrowserReady()
    }

    protected open fun onBrowserReady() {
        val url = intent.getStringExtra(EXTRA_URL).orEmpty()
        if (url.isNotBlank()) {
            loadPage(url)
        }
    }

    protected open fun getQuickSites(): List<QuickSite> = emptyList()

    protected open fun onHomeRequested() = Unit

    protected open fun onPageLoaded(webView: WebView, url: String?) = Unit

    protected fun loadPage(url: String) {
        if (url.isBlank()) return
        binding.webView.loadUrl(url)
    }

    protected fun showAnnouncement(text: String) {
        if (text.isBlank()) {
            binding.announcementBar.visibility = View.GONE
            return
        }
        binding.tvAnnouncement.text = text
        binding.announcementBar.visibility = View.VISIBLE
        binding.btnDismissNotice.setOnClickListener {
            binding.announcementBar.visibility = View.GONE
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(binding.webView, true)

        binding.webView.apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            settings.mediaPlaybackRequiresUserGesture = false
            settings.allowFileAccess = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            settings.userAgentString = NetworkClient.MOBILE_USER_AGENT

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val target = request?.url?.toString() ?: return false
                    if (BrowserUrlUtils.isWebScheme(target)) {
                        return false
                    }
                    if (target.startsWith("mailto:") || target.startsWith("tel:")) {
                        runCatching {
                            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)))
                        }
                    }
                    return true
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    updateNavState()
                    val host = runCatching { Uri.parse(url).host.orEmpty() }.getOrDefault("")
                    if (host.isNotBlank()) binding.toolbar.subtitle = host
                    if (view != null) onPageLoaded(view, url)
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onReceivedTitle(view: WebView?, title: String?) {
                    super.onReceivedTitle(view, title)
                    if (!title.isNullOrBlank() && title != "about:blank") {
                        binding.toolbar.title = title
                    }
                }

                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    binding.progressBar.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
                    binding.progressBar.progress = newProgress
                    updateNavState()
                }

                override fun onShowFileChooser(
                    webView: WebView?,
                    callback: ValueCallback<Array<Uri>>?,
                    params: FileChooserParams?
                ): Boolean {
                    filePathCallback?.onReceiveValue(null)
                    filePathCallback = callback
                    val chooserIntent = runCatching {
                        params?.createIntent()
                    }.getOrNull() ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "*/*"
                    }
                    return try {
                        fileChooserLauncher.launch(chooserIntent)
                        true
                    } catch (_: Exception) {
                        filePathCallback = null
                        false
                    }
                }

                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                    if (view == null) return
                    if (customVideoView != null) {
                        callback?.onCustomViewHidden()
                        return
                    }
                    customVideoView = view
                    customVideoCallback = callback
                    binding.fullscreenContainer.removeAllViews()
                    binding.fullscreenContainer.addView(view)
                    binding.fullscreenContainer.visibility = View.VISIBLE
                    binding.browserRoot.visibility = View.GONE
                    requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        systemBarsBehavior =
                            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        hide(WindowInsetsCompat.Type.systemBars())
                    }
                }

                override fun onHideCustomView() {
                    exitFullscreenVideo()
                }
            }

            setDownloadListener { url, _, contentDisposition, mimetype, _ ->
                if (!BrowserUrlUtils.isWebScheme(url)) return@setDownloadListener
                val fileName = URLUtil.guessFileName(url, contentDisposition, mimetype)
                val mime = mimetype.orEmpty().ifBlank { "application/octet-stream" }
                RealmDownloadManager.enqueue(
                    context = this@BrowserActivity,
                    url = url,
                    suggestedFileName = fileName,
                    mimeType = mime
                )
                Toast.makeText(this@BrowserActivity, "已加入下载：$fileName", Toast.LENGTH_SHORT).show()
                startActivity(Intent(this@BrowserActivity, DownloadManagerActivity::class.java))
            }
        }
    }

    private fun exitFullscreenVideo() {
        if (customVideoView == null) return
        binding.fullscreenContainer.removeAllViews()
        binding.fullscreenContainer.visibility = View.GONE
        binding.browserRoot.visibility = View.VISIBLE
        customVideoView = null
        customVideoCallback?.onCustomViewHidden()
        customVideoCallback = null
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        WindowCompat.getInsetsController(window, window.decorView)
            .show(WindowInsetsCompat.Type.systemBars())
    }

    private fun setupBottomBar() {
        binding.btnBack.setOnClickListener {
            if (binding.webView.canGoBack()) binding.webView.goBack()
        }
        binding.btnForward.setOnClickListener {
            if (binding.webView.canGoForward()) binding.webView.goForward()
        }
        binding.btnRefresh.setOnClickListener { binding.webView.reload() }
        binding.btnHome.setOnClickListener { onHomeRequested() }
        binding.btnBookmark.setOnClickListener {
            val url = binding.webView.url.orEmpty()
            if (url.isBlank() || url == "about:blank") return@setOnClickListener
            val title = binding.webView.title.orEmpty().ifBlank { url }
            val added = PreferencesManager.toggleBookmark(this, title, url)
            Toast.makeText(this, if (added) "已加入书签" else "已移除书签", Toast.LENGTH_SHORT).show()
            updateNavState()
        }
        binding.btnCompass.setOnClickListener { showCompassSheet() }
        updateNavState()
    }

    private fun updateNavState() {
        val canBack = binding.webView.canGoBack()
        val canForward = binding.webView.canGoForward()
        binding.btnBack.alpha = if (canBack) 1f else 0.35f
        binding.btnBack.isEnabled = canBack
        binding.btnForward.alpha = if (canForward) 1f else 0.35f
        binding.btnForward.isEnabled = canForward

        val curUrl = binding.webView.url.orEmpty()
        val bookmarked = curUrl.isNotBlank() && PreferencesManager.isBookmarked(this, curUrl)
        binding.btnBookmark.setImageResource(
            if (bookmarked) R.drawable.ic_vec_bookmark else R.drawable.ic_vec_bookmark_border
        )
        binding.btnBookmark.setColorFilter(
            ContextCompat.getColor(
                this,
                if (bookmarked) R.color.brandPrimary else R.color.textColorPrimary
            )
        )
    }

    private fun showCompassSheet() {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.sheet_browser_compass, null)

        val currentTitle = binding.webView.title.orEmpty().ifBlank { binding.toolbar.title?.toString().orEmpty() }
        val currentUrl = binding.webView.url.orEmpty()

        view.findViewById<TextView>(R.id.tvPageTitle).text = currentTitle.ifBlank { "浏览" }
        view.findViewById<TextView>(R.id.tvPageUrl).text = currentUrl

        val etAddress = view.findViewById<TextInputEditText>(R.id.etAddress)
        etAddress.setText(currentUrl)

        val goAction = {
            val normalized = BrowserUrlUtils.normalizeInput(etAddress.text?.toString().orEmpty())
            if (normalized.isNotBlank()) {
                loadPage(normalized)
                dialog.dismiss()
            }
        }
        view.findViewById<MaterialButton>(R.id.btnGo).setOnClickListener { goAction() }
        etAddress.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE) {
                goAction()
                true
            } else {
                false
            }
        }

        val quickSites = getQuickSites()
        val quickSection = view.findViewById<LinearLayout>(R.id.quickSitesSection)
        val quickChips = view.findViewById<ChipGroup>(R.id.quickSitesChips)
        if (quickSites.isNotEmpty()) {
            quickSection.visibility = View.VISIBLE
            quickChips.removeAllViews()
            quickSites.forEach { site ->
                val chip = Chip(this).apply {
                    text = site.title
                    setOnClickListener {
                        loadPage(site.url)
                        dialog.dismiss()
                    }
                }
                quickChips.addView(chip)
            }
        }

        view.findViewById<MaterialButton>(R.id.btnCopyUrl).setOnClickListener {
            if (currentUrl.isNotBlank()) {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("url", currentUrl))
                Toast.makeText(this, "链接已复制", Toast.LENGTH_SHORT).show()
            }
            dialog.dismiss()
        }

        view.findViewById<MaterialButton>(R.id.btnShareUrl).setOnClickListener {
            if (currentUrl.isNotBlank()) {
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, currentTitle)
                    putExtra(Intent.EXTRA_TEXT, "$currentTitle\n$currentUrl")
                }
                startActivity(Intent.createChooser(sendIntent, "分享网页"))
            }
            dialog.dismiss()
        }

        view.findViewById<MaterialButton>(R.id.btnOpenExternal).setOnClickListener {
            if (currentUrl.isNotBlank()) {
                runCatching {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl)))
                }.onFailure {
                    Toast.makeText(this, "未找到可用浏览器", Toast.LENGTH_SHORT).show()
                }
            }
            dialog.dismiss()
        }

        val switchDesktop = view.findViewById<MaterialSwitch>(R.id.switchDesktopMode)
        switchDesktop.isChecked = desktopMode
        switchDesktop.setOnCheckedChangeListener { _, isChecked ->
            desktopMode = isChecked
            binding.webView.settings.userAgentString = if (desktopMode) {
                NetworkClient.DESKTOP_USER_AGENT
            } else {
                NetworkClient.MOBILE_USER_AGENT
            }
            binding.webView.reload()
            dialog.dismiss()
        }

        val bookmarks = PreferencesManager.getBookmarks(this)
        view.findViewById<TextView>(R.id.tvBookmarkCount).text = "${bookmarks.size} 项"
        val container = view.findViewById<LinearLayout>(R.id.bookmarkListContainer)
        container.removeAllViews()
        if (bookmarks.isEmpty()) {
            val emptyTv = TextView(this).apply {
                text = "暂无书签"
                setTextColor(ContextCompat.getColor(this@BrowserActivity, R.color.textColorSecondary))
                textSize = 13f
                setPadding(0, 12, 0, 12)
            }
            container.addView(emptyTv)
        } else {
            val dp = resources.displayMetrics.density
            bookmarks.take(12).forEach { bm ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, (8 * dp).toInt(), 0, (8 * dp).toInt())
                }
                val titleTv = TextView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    text = bm.title
                    maxLines = 1
                    setTextColor(ContextCompat.getColor(this@BrowserActivity, R.color.textColorPrimary))
                    textSize = 14f
                    setOnClickListener {
                        loadPage(bm.url)
                        dialog.dismiss()
                    }
                }
                val delTv = TextView(this).apply {
                    text = "移除"
                    setTextColor(ContextCompat.getColor(this@BrowserActivity, R.color.dangerColor))
                    textSize = 12f
                    setPadding((12 * dp).toInt(), 0, 0, 0)
                    setOnClickListener {
                        PreferencesManager.removeBookmark(this@BrowserActivity, bm.url)
                        dialog.dismiss()
                        updateNavState()
                    }
                }
                row.addView(titleTv)
                row.addView(delTv)
                container.addView(row)
            }
        }

        dialog.setContentView(view)
        dialog.show()
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    customVideoView != null -> exitFullscreenVideo()
                    binding.webView.canGoBack() -> binding.webView.goBack()
                    else -> finish()
                }
            }
        })
    }

    override fun onResume() {
        super.onResume()
        binding.webView.onResume()
    }

    override fun onPause() {
        binding.webView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        exitFullscreenVideo()
        filePathCallback?.onReceiveValue(null)
        filePathCallback = null
        binding.webContainer.removeAllViews()
        binding.webView.apply {
            stopLoading()
            clearHistory()
            removeAllViews()
            destroy()
        }
        super.onDestroy()
    }
}
