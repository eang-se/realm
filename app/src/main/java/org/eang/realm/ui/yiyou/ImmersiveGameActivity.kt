package org.eang.realm.ui.yiyou

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.eang.realm.core.network.NetworkClient
import org.eang.realm.ui.browser.BrowserUrlUtils
import kotlin.math.abs

class ImmersiveGameActivity : AppCompatActivity() {

    private lateinit var rootFrame: FrameLayout
    private lateinit var webView: WebView
    private lateinit var progressBar: ProgressBar
    private lateinit var controlOrb: TextView
    private var isLandscape = false
    private var hideCubkHeader = true
    private var isCubkSite = false

    companion object {
        private const val EXTRA_URL = "url"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_LANDSCAPE = "landscape"

        fun open(context: Context, url: String, title: String, preferLandscape: Boolean = false) {
            val intent = Intent(context, ImmersiveGameActivity::class.java).apply {
                putExtra(EXTRA_URL, url)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_LANDSCAPE, preferLandscape)
            }
            context.startActivity(intent)
        }
    }

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }

        val url = intent.getStringExtra(EXTRA_URL).orEmpty()
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        isLandscape = intent.getBooleanExtra(EXTRA_LANDSCAPE, false)
        isCubkSite = url.contains("cubk.cn", ignoreCase = true)

        if (isLandscape) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        enterImmersiveMode()

        val dp = resources.displayMetrics.density
        rootFrame = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
        }

        webView = WebView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.BLACK)
        }

        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                (3 * dp).toInt(),
                Gravity.TOP
            )
            max = 100
            visibility = View.GONE
        }

        // Translucent draggable floating control pill
        controlOrb = TextView(this).apply {
            text = "✦"
            textSize = 16f
            setTextColor(0xEEFFFFFF.toInt())
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0x88141C2A.toInt())
                setStroke((1 * dp).toInt(), 0x55FFFFFF)
            }
            layoutParams = FrameLayout.LayoutParams((42 * dp).toInt(), (42 * dp).toInt()).apply {
                gravity = Gravity.TOP or Gravity.END
                topMargin = (28 * dp).toInt()
                marginEnd = (12 * dp).toInt()
            }
        }

        var dX = 0f
        var dY = 0f
        var downX = 0f
        var downY = 0f
        var moved = false
        controlOrb.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dX = v.x - event.rawX
                    dY = v.y - event.rawY
                    downX = event.rawX
                    downY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (abs(event.rawX - downX) > 10 || abs(event.rawY - downY) > 10) {
                        moved = true
                        v.x = (event.rawX + dX).coerceIn(0f, (rootFrame.width - v.width).toFloat())
                        v.y = (event.rawY + dY).coerceIn(0f, (rootFrame.height - v.height).toFloat())
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) showGameControlMenu(title)
                    true
                }
                else -> false
            }
        }

        rootFrame.addView(webView)
        rootFrame.addView(progressBar)
        rootFrame.addView(controlOrb)
        setContentView(rootFrame)

        configureWebView()
        if (url.isNotBlank()) webView.loadUrl(url)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                showGameControlMenu(title)
            }
        })
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureWebView() {
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            allowContentAccess = true
            mediaPlaybackRequiresUserGesture = false
            builtInZoomControls = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            userAgentString = NetworkClient.MOBILE_USER_AGENT
        }
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val u = request?.url?.toString() ?: return false
                return !BrowserUrlUtils.isWebScheme(u)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                if (url != null && url.contains("cubk.cn", ignoreCase = true)) {
                    isCubkSite = true
                    applyCubkImmersiveCss()
                }
            }
        }
        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progressBar.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
                progressBar.progress = newProgress
            }
        }
    }

    private fun applyCubkImmersiveCss() {
        val displayVal = if (hideCubkHeader) "none" else ""
        val js = """
            (function(){
              var style = document.getElementById('realm-cubk-immersive');
              if (!style) {
                style = document.createElement('style');
                style.id = 'realm-cubk-immersive';
                document.head.appendChild(style);
              }
              style.textContent = ${if (hideCubkHeader) "'header.MuiAppBar-root{display:none !important;} body{overscroll-behavior:none;}'" else "'body{overscroll-behavior:none;}'"};
              document.querySelectorAll('header.MuiAppBar-root').forEach(function(h){
                h.style.display = '$displayVal';
              });
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    private fun showGameControlMenu(title: String) {
        val items = mutableListOf<Pair<String, () -> Unit>>()
        items += (if (isLandscape) "切换为竖屏" else "切换为横屏") to {
            isLandscape = !isLandscape
            requestedOrientation = if (isLandscape) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
            enterImmersiveMode()
        }
        if (isCubkSite) {
            items += (if (hideCubkHeader) "显示 B Games 顶栏" else "隐藏 B Games 顶栏（纯净全屏）") to {
                hideCubkHeader = !hideCubkHeader
                applyCubkImmersiveCss()
            }
            items += "B Games 游戏库（41款）" to {
                webView.loadUrl("https://cubk.cn/games/library")
            }
            items += "B Games 本地存档" to {
                webView.loadUrl("https://cubk.cn/games/saves")
            }
        }
        items += "刷新游戏" to { webView.reload() }
        if (webView.canGoBack()) {
            items += "返回上一页" to { webView.goBack() }
        }
        items += "外部浏览器打开" to {
            val cur = webView.url.orEmpty()
            if (cur.isNotBlank()) {
                runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(cur))) }
                    .onFailure { Toast.makeText(this, "未找到外部浏览器", Toast.LENGTH_SHORT).show() }
            }
        }
        items += "退出游戏" to { finish() }

        MaterialAlertDialogBuilder(this)
            .setTitle(title.ifBlank { "沉浸游戏控制" })
            .setItems(items.map { it.first }.toTypedArray()) { _, which ->
                items[which].second.invoke()
            }
            .setOnDismissListener { enterImmersiveMode() }
            .show()
    }

    private fun enterImmersiveMode() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enterImmersiveMode()
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
        enterImmersiveMode()
    }

    override fun onPause() {
        super.onPause()
        webView.onPause()
    }

    override fun onDestroy() {
        rootFrame.removeView(webView)
        webView.apply {
            stopLoading()
            clearHistory()
            removeAllViews()
            destroy()
        }
        super.onDestroy()
    }
}
