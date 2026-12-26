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
import android.webkit.JavascriptInterface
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

/**
 * Native-adapted fullscreen game runtime for B Games (cubk.cn direct WASM/GM/x86/Flash portals)
 * and H5 games. Features:
 * - Direct portal launch bypassing web storefront chrome
 * - Native translucent Virtual Gamepad overlay (D-Pad + Z/X/C/Enter/Esc/Space -> synthetic KeyboardEvent)
 * - JS bridge for clean exit hook + WebAudio unlock + mobile viewport fit
 * - Draggable floating control orb with orientation, gamepad, official fallback & saves shortcuts
 */
class ImmersiveGameActivity : AppCompatActivity() {

    private lateinit var rootFrame: FrameLayout
    private lateinit var webView: WebView
    private lateinit var progressBar: ProgressBar
    private lateinit var splashOverlay: LinearLayout
    private lateinit var tvSplashStatus: TextView
    private lateinit var gamepadOverlay: FrameLayout
    private lateinit var controlOrb: TextView

    private var isLandscape = false
    private var hideCubkHeader = true
    private var isCubkSite = false
    private var gamepadVisible = false
    private var primaryUrl = ""
    private var fallbackUrl = ""
    private var gameTitle = ""

    companion object {
        private const val EXTRA_URL = "url"
        private const val EXTRA_FALLBACK_URL = "fallback_url"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_LANDSCAPE = "landscape"
        private const val EXTRA_GAMEPAD = "gamepad"

        fun open(
            context: Context,
            url: String,
            title: String,
            preferLandscape: Boolean = false,
            fallbackUrl: String = "",
            showGamepad: Boolean = false
        ) {
            val intent = Intent(context, ImmersiveGameActivity::class.java).apply {
                putExtra(EXTRA_URL, url)
                putExtra(EXTRA_FALLBACK_URL, fallbackUrl)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_LANDSCAPE, preferLandscape)
                putExtra(EXTRA_GAMEPAD, showGamepad)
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

        primaryUrl = intent.getStringExtra(EXTRA_URL).orEmpty()
        fallbackUrl = intent.getStringExtra(EXTRA_FALLBACK_URL).orEmpty()
        gameTitle = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        isLandscape = intent.getBooleanExtra(EXTRA_LANDSCAPE, false)
        gamepadVisible = intent.getBooleanExtra(EXTRA_GAMEPAD, false)
        isCubkSite = primaryUrl.contains("cubk.cn", ignoreCase = true)

        if (isLandscape) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        enterImmersiveMode()

        val dp = resources.displayMetrics.density
        rootFrame = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }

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
            visibility = View.VISIBLE
        }

        // Native launch preloader overlay (auto-dismissed when game renders)
        splashOverlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(0xF00C1015.toInt())
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        val tvSplashTitle = TextView(this).apply {
            text = gameTitle.ifBlank { "游戏引擎启动中" }
            textSize = 20f
            paint.isFakeBoldText = true
            setTextColor(0xFFF0EEE9.toInt())
        }
        tvSplashStatus = TextView(this).apply {
            text = if (isCubkSite) "正在直连 B Games 运行时引擎…" else "正在加载游戏资源…"
            textSize = 13f
            setTextColor(0xFF929CA8.toInt())
            setPadding(0, (8 * dp).toInt(), 0, 0)
        }
        splashOverlay.addView(tvSplashTitle)
        splashOverlay.addView(tvSplashStatus)

        // Native translucent Virtual Gamepad Overlay (D-Pad + Action Keys)
        gamepadOverlay = buildVirtualGamepad(dp).apply {
            visibility = if (gamepadVisible) View.VISIBLE else View.GONE
        }

        // Draggable floating control pill
        controlOrb = TextView(this).apply {
            text = "✦"
            textSize = 15f
            setTextColor(0xEEFFFFFF.toInt())
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0x99141C2A.toInt())
                setStroke((1 * dp).toInt(), 0x66FFFFFF)
            }
            layoutParams = FrameLayout.LayoutParams((42 * dp).toInt(), (42 * dp).toInt()).apply {
                gravity = Gravity.TOP or Gravity.END
                topMargin = (20 * dp).toInt()
                marginEnd = (12 * dp).toInt()
            }
        }
        setupOrbDrag()

        rootFrame.addView(webView)
        rootFrame.addView(gamepadOverlay)
        rootFrame.addView(splashOverlay)
        rootFrame.addView(progressBar)
        rootFrame.addView(controlOrb)
        setContentView(rootFrame)

        configureWebView()
        if (primaryUrl.isNotBlank()) webView.loadUrl(primaryUrl)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                showGameControlMenu()
            }
        })
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupOrbDrag() {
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
                    if (!moved) showGameControlMenu()
                    true
                }
                else -> false
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildVirtualGamepad(dp: Float): FrameLayout {
        val overlay = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            isClickable = false
            isFocusable = false
        }

        fun padKey(label: String, jsKey: String, jsCode: String, keyCode: Int, sizeDp: Int = 46): TextView {
            return TextView(this).apply {
                text = label
                textSize = 13f
                paint.isFakeBoldText = true
                setTextColor(0xDDFFFFFF.toInt())
                gravity = Gravity.CENTER
                val normalBg = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(0x55121822.toInt())
                    setStroke((1 * dp).toInt(), 0x66FFFFFF)
                }
                val pressedBg = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(0xAA64BBD9.toInt())
                    setStroke((1 * dp).toInt(), 0xCCFFFFFF.toInt())
                }
                background = normalBg
                layoutParams = LinearLayout.LayoutParams((sizeDp * dp).toInt(), (sizeDp * dp).toInt()).apply {
                    val m = (4 * dp).toInt()
                    setMargins(m, m, m, m)
                }
                setOnTouchListener { _, ev ->
                    when (ev.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            background = pressedBg
                            dispatchJsKey("keydown", jsKey, jsCode, keyCode)
                            true
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            background = normalBg
                            dispatchJsKey("keyup", jsKey, jsCode, keyCode)
                            true
                        }
                        else -> false
                    }
                }
            }
        }

        // Left D-Pad (Arrow keys)
        val dpad = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.START
            ).apply {
                marginStart = (16 * dp).toInt()
                bottomMargin = (18 * dp).toInt()
            }
        }
        dpad.addView(padKey("▲", "ArrowUp", "ArrowUp", 38, 44))
        val dpadMid = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        dpadMid.addView(padKey("◀", "ArrowLeft", "ArrowLeft", 37, 44))
        dpadMid.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams((36 * dp).toInt(), (44 * dp).toInt())
        })
        dpadMid.addView(padKey("▶", "ArrowRight", "ArrowRight", 39, 44))
        dpad.addView(dpadMid)
        dpad.addView(padKey("▼", "ArrowDown", "ArrowDown", 40, 44))
        overlay.addView(dpad)

        // Right Action Cluster (Z / X / C / Space / Enter / Esc)
        val rightCluster = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.END
            ).apply {
                marginEnd = (16 * dp).toInt()
                bottomMargin = (18 * dp).toInt()
            }
        }
        val topBtns = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        topBtns.addView(padKey("ESC", "Escape", "Escape", 27, 40))
        topBtns.addView(padKey("ENT", "Enter", "Enter", 13, 40))
        topBtns.addView(padKey("SPC", " ", "Space", 32, 40))
        val mainBtns = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        mainBtns.addView(padKey("C", "c", "KeyC", 67, 48))
        mainBtns.addView(padKey("X", "x", "KeyX", 88, 48))
        mainBtns.addView(padKey("Z", "z", "KeyZ", 90, 52))
        rightCluster.addView(topBtns)
        rightCluster.addView(mainBtns)
        overlay.addView(rightCluster)

        return overlay
    }

    private fun dispatchJsKey(type: String, key: String, code: String, keyCode: Int) {
        val safeKey = key.replace("'", "\\'")
        val js = """
            (function(){
              var init = {key:'$safeKey',code:'$code',keyCode:$keyCode,which:$keyCode,bubbles:true,cancelable:true};
              var ev = new KeyboardEvent('$type', init);
              Object.defineProperty(ev, 'keyCode', {get:function(){return $keyCode;}});
              Object.defineProperty(ev, 'which', {get:function(){return $keyCode;}});
              var canvas = document.querySelector('canvas');
              if (canvas && document.activeElement !== canvas) { try { canvas.focus(); } catch(e){} }
              (canvas || document).dispatchEvent(ev);
              window.dispatchEvent(ev);
              document.querySelectorAll('iframe').forEach(function(f){
                try {
                  var fw = f.contentWindow;
                  if (fw) {
                    var fe = new fw.KeyboardEvent('$type', init);
                    fw.document.dispatchEvent(fe);
                    fw.dispatchEvent(fe);
                  }
                } catch(e){}
              });
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureWebView() {
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)
        webView.addJavascriptInterface(NativeGameBridge(), "RealmGameBridge")
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            allowContentAccess = true
            mediaPlaybackRequiresUserGesture = false
            builtInZoomControls = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            cacheMode = WebSettings.LOAD_DEFAULT
            userAgentString = NetworkClient.MOBILE_USER_AGENT
        }
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val u = request?.url?.toString() ?: return false
                return !BrowserUrlUtils.isWebScheme(u)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                splashOverlay.animate().alpha(0f).setDuration(240L).withEndAction {
                    splashOverlay.visibility = View.GONE
                }.start()
                if (url != null && url.contains("cubk.cn", ignoreCase = true)) {
                    isCubkSite = true
                    injectRuntimeEnhancements()
                }
            }
        }
        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progressBar.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
                progressBar.progress = newProgress
                if (newProgress in 10..95 && splashOverlay.visibility == View.VISIBLE) {
                    tvSplashStatus.text = "加载引擎资源 $newProgress%…"
                }
            }
        }
    }

    private fun injectRuntimeEnhancements() {
        val hideCss = if (hideCubkHeader) {
            "header.MuiAppBar-root{display:none !important;} footer{display:none !important;}"
        } else {
            ""
        }
        val js = """
            (function(){
              var style = document.getElementById('realm-game-runtime');
              if (!style) {
                style = document.createElement('style');
                style.id = 'realm-game-runtime';
                document.head.appendChild(style);
              }
              style.textContent = '$hideCss body,html{overscroll-behavior:none !important;touch-action:manipulation;user-select:none;-webkit-user-select:none;}';
              if (window.RealmGameBridge) {
                window.gmPortalExit = function(){ window.RealmGameBridge.exitGame(); return true; };
              }
              var c = document.querySelector('canvas');
              if (c) { try { c.focus(); } catch(e){} }
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    private fun showGameControlMenu() {
        val items = mutableListOf<Pair<String, () -> Unit>>()
        items += (if (gamepadVisible) "隐藏虚拟手柄" else "开启虚拟手柄（方向键 + Z/X/C）") to {
            gamepadVisible = !gamepadVisible
            gamepadOverlay.visibility = if (gamepadVisible) View.VISIBLE else View.GONE
        }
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
            if (fallbackUrl.isNotBlank() && webView.url != fallbackUrl) {
                items += "切换为 B Games 官方启动页" to {
                    hideCubkHeader = false
                    webView.loadUrl(fallbackUrl)
                }
            }
            items += (if (hideCubkHeader) "显示 B Games 顶栏" else "隐藏 B Games 顶栏") to {
                hideCubkHeader = !hideCubkHeader
                injectRuntimeEnhancements()
            }
            items += "B Games 本地存档管理" to {
                webView.loadUrl("https://cubk.cn/games/saves")
            }
        }
        items += "重新加载游戏" to { webView.reload() }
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
            .setTitle(gameTitle.ifBlank { "游戏运行时控制" })
            .setItems(items.map { it.first }.toTypedArray()) { _, which ->
                items[which].second.invoke()
            }
            .setOnDismissListener { enterImmersiveMode() }
            .show()
    }

    private inner class NativeGameBridge {
        @JavascriptInterface
        fun exitGame() {
            runOnUiThread { finish() }
        }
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
