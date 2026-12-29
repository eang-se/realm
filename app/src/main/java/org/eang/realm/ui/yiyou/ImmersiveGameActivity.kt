package org.eang.realm.ui.yiyou

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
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
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.eang.realm.data.repository.YiyouRepository
import org.eang.realm.ui.browser.BrowserActivity
import org.eang.realm.ui.browser.BrowserUrlUtils
import kotlin.math.abs

class ImmersiveGameActivity : AppCompatActivity() {

    private lateinit var rootFrame: FrameLayout
    private lateinit var webView: WebView
    private lateinit var progressBar: ProgressBar
    private lateinit var splashOverlay: LinearLayout
    private lateinit var tvSplashStatus: TextView
    private lateinit var gamepadOverlay: GamePad
    private lateinit var actions: LinearLayout
    private lateinit var controlOrb: TextView

    private var isLandscape = false
    private var isCubkSite = false
    private var primaryUrl = ""
    private var fallbackUrl = ""
    private var gameTitle = ""

    private val dimOrbRunnable = Runnable {
        controlOrb.animate().alpha(0.42f).setDuration(320L).start()
    }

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
            showGamepad: Boolean = false,
            id: String = ""
        ) {
            val intent = Intent(context, ImmersiveGameActivity::class.java).apply {
                putExtra("game_id", id)
                putExtra(EXTRA_URL, url)
                putExtra(EXTRA_FALLBACK_URL, fallbackUrl)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_LANDSCAPE, preferLandscape)
                putExtra(EXTRA_GAMEPAD, showGamepad)
            }
            context.startActivity(intent)
        }
    }

    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()

    private fun scheduleOrbDim() {
        controlOrb.animate().cancel()
        controlOrb.alpha = 0.94f
        controlOrb.removeCallbacks(dimOrbRunnable)
        controlOrb.postDelayed(dimOrbRunnable, 2800L)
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
        isLandscape = options.getBoolean("landscape", intent.getBooleanExtra(EXTRA_LANDSCAPE, false))
        val initial = game?.profile()?.controls ?: if (intent.getBooleanExtra(EXTRA_GAMEPAD, false)) Controls.RPG else Controls.TOUCH
        scheme = Controls.entries.firstOrNull { it.name == options.getString("scheme", null) } ?: initial
        fit = options.getBoolean("fit", true)
        isCubkSite = Uri.parse(primaryUrl).host == "cubk.cn"
        requestedOrientation = if (isLandscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            else ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        enterImmersiveMode()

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
                dp(3),
                Gravity.TOP
            )
            progressTintList = ColorStateList.valueOf(0xFF6DC1DE.toInt())
            progressBackgroundTintList = ColorStateList.valueOf(0x33FFFFFF)
            max = 100
            visibility = View.VISIBLE
        }

        // Refined dark atmospheric launch preloader overlay
        splashOverlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xFF142433.toInt(), 0xFF0C111A.toInt())
            )
            setPadding(dp(28), dp(24), dp(28), dp(24))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            isClickable = true
        }

        game?.let { item ->
            val iconFrame = FrameLayout(this).apply {
                background = GradientDrawable().apply {
                    cornerRadius = dp(20).toFloat()
                    setColor(0xFF1B2B3C.toInt())
                    setStroke(dp(1), 0x4480D7F2)
                }
                addView(ImageView(context).apply {
                    setImageResource(gameArt(item))
                    val p = dp(14)
                    setPadding(p, p, p, p)
                }, FrameLayout.LayoutParams(-1, -1))
            }
            splashOverlay.addView(iconFrame, LinearLayout.LayoutParams(dp(72), dp(72)).apply { bottomMargin = dp(16) })
        }

        val tvSplashTitle = TextView(this).apply {
            gravity = Gravity.CENTER
            text = gameTitle.ifBlank { "游戏引擎启动中" }
            textSize = 21f
            paint.isFakeBoldText = true
            setTextColor(0xFFF2F6FC.toInt())
        }
        splashOverlay.addView(tvSplashTitle)

        game?.badge?.takeIf { it.isNotBlank() }?.let { badgeText ->
            splashOverlay.addView(TextView(this).apply {
                text = badgeText
                textSize = 11.5f
                paint.isFakeBoldText = true
                setTextColor(0xFF8BD4EC.toInt())
                background = GradientDrawable().apply {
                    cornerRadius = dp(999).toFloat()
                    setColor(0xFF183040.toInt())
                    setStroke(dp(1), 0x446DC1DE)
                }
                setPadding(dp(12), dp(4), dp(12), dp(4))
            }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(8) })
        }

        tvSplashStatus = TextView(this).apply {
            text = if (isCubkSite) "正在直连 B Games 运行时引擎…" else "正在加载游戏资源…"
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(0xFFA8B7CC.toInt())
            setPadding(0, dp(12), 0, 0)
        }
        splashOverlay.addView(tvSplashStatus)

        game?.profile()?.hint?.takeIf { it.isNotBlank() }?.let { hintText ->
            splashOverlay.addView(TextView(this).apply {
                text = hintText
                textSize = 12f
                gravity = Gravity.CENTER
                setTextColor(0xFFC2D0E3.toInt())
                background = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setColor(0x40192638)
                    setStroke(dp(1), 0x26FFFFFF)
                }
                setPadding(dp(14), dp(9), dp(14), dp(9))
            }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(16) })
        }

        actions = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(20), 0, 0)
            visibility = View.GONE
        }
        fun actionPill(label: String, primary: Boolean = false, click: () -> Unit) {
            val pill = TextView(this).apply {
                text = label
                textSize = 13f
                paint.isFakeBoldText = true
                gravity = Gravity.CENTER
                setTextColor(if (primary) 0xFF0A1D28.toInt() else 0xFFE6EEF8.toInt())
                setPadding(dp(16), dp(10), dp(16), dp(10))
                background = RippleDrawable(
                    ColorStateList.valueOf(0x33FFFFFF),
                    GradientDrawable().apply {
                        cornerRadius = dp(999).toFloat()
                        setColor(if (primary) 0xFF6DC1DE.toInt() else 0xFF1F2B3D.toInt())
                        if (!primary) setStroke(dp(1), 0x40FFFFFF)
                    },
                    null
                )
                setOnClickListener { click() }
            }
            actions.addView(pill, LinearLayout.LayoutParams(-2, -2).apply {
                marginStart = dp(5)
                marginEnd = dp(5)
            })
        }
        actionPill("重试", primary = true) { launch(retryUrl) }
        if (fallbackUrl.isNotBlank() && primaryUrl != fallbackUrl) {
            actionPill("官方入口") { launch(fallbackUrl) }
        }
        actionPill("浏览器") {
            runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(retryUrl.ifBlank { primaryUrl }))) }
                .onFailure { Toast.makeText(this, "未找到浏览器", Toast.LENGTH_SHORT).show() }
        }
        actionPill("返回") { finish() }
        splashOverlay.addView(actions)

        gamepadOverlay = GamePad(webView).apply { visibility = View.GONE }

        // Sleek frosted auto-dimming & edge-snapping control orb
        controlOrb = TextView(this).apply {
            text = "⋯"
            contentDescription = "游戏控制台"
            setOnClickListener {
                scheduleOrbDim()
                showGameControlMenu()
            }
            textSize = 18f
            paint.isFakeBoldText = true
            setTextColor(0xF0FFFFFF.toInt())
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0x99111926.toInt())
                setStroke(dp(1), 0x59FFFFFF)
            }
            layoutParams = FrameLayout.LayoutParams(dp(40), dp(40)).apply {
                gravity = Gravity.TOP or Gravity.END
                topMargin = dp(18)
                marginEnd = dp(12)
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
        launch(primaryUrl)
        scheduleOrbDim()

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
                    v.animate().cancel()
                    v.alpha = 0.96f
                    v.removeCallbacks(dimOrbRunnable)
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
                    if (!moved) {
                        v.performClick()
                    } else {
                        val margin = dp(12).toFloat()
                        val targetX = if (v.x + v.width / 2f < rootFrame.width / 2f) margin
                            else (rootFrame.width - v.width - margin).coerceAtLeast(0f)
                        v.animate().x(targetX).setDuration(180L).start()
                    }
                    scheduleOrbDim()
                    true
                }
                else -> false
            }
        }
    }

    private val game by lazy { YiyouRepository.games.firstOrNull { it.id == intent.getStringExtra("game_id") } }
    private val options by lazy { getSharedPreferences("controls_" + (game?.id ?: gameTitle), MODE_PRIVATE) }
    private var scheme = Controls.TOUCH
    private var fit = true
    private var loading = true
    private var failed = false
    private var retryUrl = ""
    private var custom: View? = null
    private var fullscreenCallback: WebChromeClient.CustomViewCallback? = null
    private var generation = 0
    private val timeout = Runnable {
        if (loading && !failed) showError("连接时间过长，请检查网络或尝试浏览器打开")
    }

    private fun applyPad() {
        val maxSize = ((resources.configuration.screenWidthDp - 24) / 6).coerceIn(36, 62)
        gamepadOverlay.configure(scheme, options.getInt("size", 50).coerceAtMost(maxSize), options.getInt("opacity", 75))
        gamepadOverlay.isVisible = !loading && !failed && scheme.actions.isNotEmpty() && custom == null
    }

    private fun launch(url: String) {
        if (url.isBlank()) return
        closeCustom()
        gamepadOverlay.releaseKeys()
        retryUrl = url
        generation++
        failed = false
        loading = true
        splashOverlay.isVisible = true
        gamepadOverlay.isVisible = false
        actions.isVisible = false
        tvSplashStatus.text = if (isCubkSite) "正在连接 B Games 运行时…" else "正在建立连接…"
        progressBar.isVisible = true
        progressBar.progress = 0
        rootFrame.removeCallbacks(timeout)
        rootFrame.postDelayed(timeout, 30000L)
        webView.loadUrl(url)
    }

    private fun showError(message: String) {
        failed = true
        loading = false
        rootFrame.removeCallbacks(timeout)
        webView.stopLoading()
        progressBar.isVisible = false
        gamepadOverlay.releaseKeys()
        gamepadOverlay.isVisible = false
        splashOverlay.isVisible = true
        tvSplashStatus.text = message
        actions.isVisible = true
    }

    private fun closeCustom() {
        val view = custom ?: return
        rootFrame.removeView(view)
        custom = null
        fullscreenCallback?.onCustomViewHidden()
        fullscreenCallback = null
        webView.isVisible = true
        applyPad()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureWebView() {
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)
        webView.overScrollMode = View.OVER_SCROLL_NEVER
        webView.isHorizontalScrollBarEnabled = false
        webView.isVerticalScrollBarEnabled = false
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            allowFileAccess = false
            allowContentAccess = false
            mediaPlaybackRequiresUserGesture = false
            builtInZoomControls = false
            cacheMode = WebSettings.LOAD_DEFAULT
        }
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                !BrowserUrlUtils.isWebScheme(request.url.toString())

            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                generation++
                gamepadOverlay.releaseKeys()
                gamepadOverlay.isVisible = false
                if (BrowserUrlUtils.isWebScheme(url)) retryUrl = url
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: android.webkit.WebResourceError) {
                if (request.isForMainFrame && !failed) showError("未能连接游戏站点 · ${error.description}")
            }

            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, error: android.webkit.WebResourceResponse) {
                if (request.isForMainFrame) showError("游戏入口暂不可用 · HTTP ${error.statusCode}")
            }

            override fun onPageFinished(view: WebView, url: String) {
                if (failed || isFinishing || url != view.url) return
                rootFrame.removeCallbacks(timeout)
                loading = false
                splashOverlay.isVisible = false
                progressBar.isVisible = false
                view.requestFocus()
                if (isEngine()) {
                    styleEngine()
                    observeOverlay(generation)
                } else applyPad()
            }
        }
        webView.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(message: android.webkit.ConsoleMessage): Boolean {
                if (!failed && isEngine() && (message.message().contains("Failed to create WebGL context", true) ||
                        message.message().contains("Failed to create OpenGL interface", true))) {
                    val token = generation
                    rootFrame.post {
                        if (token == generation && !isDestroyed && !failed) {
                            showError("当前 WebView 未能启用 WebGL 图形加速。\n请更新系统 WebView，或点击下方「浏览器」直接游玩。")
                        }
                    }
                }
                return super.onConsoleMessage(message)
            }

            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                if (custom != null) { callback.onCustomViewHidden(); return }
                custom = view
                fullscreenCallback = callback
                gamepadOverlay.releaseKeys()
                gamepadOverlay.isVisible = false
                webView.isVisible = false
                rootFrame.addView(view, 1, FrameLayout.LayoutParams(-1, -1))
                enterImmersiveMode()
            }

            override fun onHideCustomView() = closeCustom()

            override fun onProgressChanged(view: WebView, newProgress: Int) {
                if (failed) return
                progressBar.isVisible = newProgress in 1..99
                progressBar.progress = newProgress
                if (loading) tvSplashStatus.text = "正在打开游戏入口  $newProgress%"
            }
        }
    }

    private fun isEngine(): Boolean {
        val uri = Uri.parse(webView.url.orEmpty())
        return uri.scheme == "https" && uri.host == "cubk.cn" && uri.path.orEmpty().startsWith("/games/games/")
    }

    // Harmonize B Games preloader visuals with 之境 dark obsidian-teal identity while keeping prompts intact.
    private fun styleEngine() {
        if (!isEngine()) return
        val padCss = if (scheme == Controls.WEB) "" else "#vpad,#vpadbar,#vpadtoggle{display:none!important}"
        val fitCss = if (!fit) "" else
            "#stage{max-width:100vw;max-height:100vh} canvas:is(#canvas,#unity-canvas,#sts-canvas,#rw-canvas,#mw-canvas,.screen){max-width:100vw!important;max-height:100vh!important;object-fit:contain!important;touch-action:none}"
        webView.evaluateJavascript("""
            (function(){
              var p = document.getElementById('panel');
              if(p && !document.getElementById('realm-title')){
                var title=document.createElement('div');
                title.id='realm-title';
                title.textContent=${org.json.JSONObject.quote(gameTitle)};
                title.style.cssText='font:600 17px sans-serif;color:#eff5fb;text-align:center;margin:4px auto 12px;letter-spacing:0.04em';
                p.insertBefore(title,p.firstChild);
              }
              var s = document.getElementById('realm-style') || document.createElement('style');
              s.id='realm-style';
              s.textContent = 'html,body{overscroll-behavior:none;background:#0b1018}#overlay{background:radial-gradient(ellipse at top,#172b3b,#0b1018)!important}#panel{color:#e8f0f8;font-family:sans-serif;max-height:92vh;overflow:auto}#bar{background:linear-gradient(90deg,#6dc1de,#4ea4c4)!important}$padCss$fitCss';
              document.head.appendChild(s);
              window.dispatchEvent(new Event('resize'));
            })()
        """.trimIndent(), null)
    }

    private fun observeOverlay(token: Int) {
        if (token != generation || failed || isFinishing || isDestroyed) return
        webView.evaluateJavascript("""
            (function(){
              var o=document.getElementById('overlay');
              if(o && o.getClientRects().length && getComputedStyle(o).visibility !== 'hidden' && getComputedStyle(o).opacity !== '0') return true;
              var c=Array.from(document.querySelectorAll('canvas')).find(e=>e.getClientRects().length);
              if(c && !document.activeElement.matches('input,textarea')) c.focus();
              return false;
            })()
        """.trimIndent()) { visible ->
            if (token != generation || failed || isFinishing || isDestroyed) return@evaluateJavascript
            if (visible == "true") {
                rootFrame.postDelayed({ observeOverlay(token) }, 650L)
            } else applyPad()
        }
    }

    private fun menu(title: String, subtitle: String?, items: List<Pair<String, () -> Unit>>) {
        val gap = dp(5)
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF121924.toInt())
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        wrapper.addView(TextView(this).apply {
            text = title
            textSize = 18f
            paint.isFakeBoldText = true
            setTextColor(0xFFF2F6FC.toInt())
        })
        if (!subtitle.isNullOrBlank()) {
            wrapper.addView(TextView(this).apply {
                text = subtitle
                textSize = 12f
                setTextColor(0xFF8CA0B8.toInt())
                setPadding(0, dp(3), 0, dp(10))
            })
        }
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val sheet = ScrollView(this).apply { addView(grid) }
        wrapper.addView(sheet)

        val dialog = MaterialAlertDialogBuilder(this)
            .setView(wrapper)
            .setOnDismissListener { enterImmersiveMode() }
            .create()

        val columns = if (resources.configuration.screenWidthDp >= 580) 3 else 2
        items.chunked(columns).forEach { group ->
            val row = LinearLayout(this)
            grid.addView(row)
            group.forEach { (label, action) ->
                val isExit = label == "退出游戏"
                val parts = label.split("    ", limit = 2)
                val tile = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding(dp(8), dp(11), dp(8), dp(11))
                    minimumHeight = dp(56)
                    background = RippleDrawable(
                        ColorStateList.valueOf(0x336DC1DE),
                        GradientDrawable().apply {
                            setColor(if (isExit) 0xFF3A1E28.toInt() else 0xFF1B2433.toInt())
                            setStroke(dp(1), if (isExit) 0x55FF767A else 0x33A4C2E0)
                            cornerRadius = dp(15).toFloat()
                        },
                        null
                    )
                    addView(TextView(context).apply {
                        text = parts[0]
                        textSize = 13.5f
                        paint.isFakeBoldText = true
                        gravity = Gravity.CENTER
                        setTextColor(if (isExit) 0xFFFF9EA6.toInt() else 0xFFEDF3FA.toInt())
                    })
                    if (parts.size > 1) {
                        addView(TextView(context).apply {
                            text = parts[1]
                            textSize = 11f
                            gravity = Gravity.CENTER
                            setTextColor(0xFF7BC8E2.toInt())
                            setPadding(0, dp(2), 0, 0)
                        })
                    }
                    setOnClickListener { dialog.dismiss(); action() }
                }
                row.addView(tile, LinearLayout.LayoutParams(0, -1, 1f).apply { setMargins(gap, gap, gap, gap) })
            }
        }
        dialog.show()
        dialog.window?.setBackgroundDrawable(GradientDrawable().apply {
            setColor(0xFF121924.toInt())
            cornerRadius = dp(22).toFloat()
            setStroke(dp(1), 0x3386A8C8)
        })
        if (columns == 3) dialog.window?.setLayout((resources.displayMetrics.widthPixels * 0.78f).toInt(), -2)
    }

    private fun confirm(title: String, action: () -> Unit) {
        MaterialAlertDialogBuilder(this).setTitle(title).setMessage("未保存的进度可能丢失。")
            .setPositiveButton("确定") { _, _ -> action() }.setNegativeButton("取消", null).show()
    }

    private fun showGameControlMenu() {
        gamepadOverlay.releaseKeys()
        val items = mutableListOf<Pair<String, () -> Unit>>()
        items += "手柄方案    ${scheme.title}" to {
            val schemes = Controls.entries.filter { it != Controls.WEB || isEngine() }
            MaterialAlertDialogBuilder(this).setTitle("手柄方案")
                .setSingleChoiceItems(schemes.map { it.title }.toTypedArray(), schemes.indexOf(scheme)) { dialog, i ->
                    scheme = schemes[i]
                    options.edit().putString("scheme", scheme.name).apply()
                    styleEngine()
                    applyPad()
                    dialog.dismiss()
                }.show()
        }
        if (scheme.actions.isNotEmpty()) {
            val curSize = options.getInt("size", 50)
            val curOpacity = options.getInt("opacity", 75)
            items += "按键布局    ${curSize}dp · ${curOpacity}%" to {
                menu(
                    "手柄尺寸与透明度",
                    "当前：${curSize}dp · 透明度 ${curOpacity}%",
                    listOf(
                        "紧凑尺寸    42dp" to 42,
                        "标准尺寸    50dp" to 50,
                        "大号尺寸    60dp" to 60,
                        "轻透外观    45%" to 45,
                        "半透外观    75%" to 75,
                        "清晰外观    100%" to 100
                    ).mapIndexed { index, (label, value) ->
                        label to {
                            options.edit().putInt(if (index < 3) "size" else "opacity", value).apply()
                            applyPad()
                        }
                    }
                )
            }
        }
        items += (if (isLandscape) "屏幕方向    切换竖屏" else "屏幕方向    切换横屏") to {
            isLandscape = !isLandscape
            options.edit().putBoolean("landscape", isLandscape).apply()
            requestedOrientation = if (isLandscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                else ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        }
        if (isEngine()) items += (if (fit) "画面适配    等比适应" else "画面适配    游戏默认") to {
            fit = !fit
            options.edit().putBoolean("fit", fit).apply()
            styleEngine()
        }
        game?.let { item ->
            items += "操作说明" to {
                MaterialAlertDialogBuilder(this).setTitle(item.title).setMessage(
                    item.profile().hint +
                        "\n\n• 左侧方向盘支持滑动 8 向连控，右侧支持多指同按。\n• 按返回键或轻点悬浮球打开控制台，拖动悬浮球可吸附至边缘。"
                ).setPositiveButton("知道了", null).show()
            }
        }
        if (custom != null) items += "退出网页全屏" to { closeCustom() }
        items += "重新启动" to { confirm("重新启动游戏？") { launch(primaryUrl) } }
        if (isCubkSite && fallbackUrl.isNotBlank() && fallbackUrl != primaryUrl) {
            items += "官方启动页" to { confirm("切换到官方启动页？") { launch(fallbackUrl) } }
        }
        if (isCubkSite) items += "管理存档" to {
            BrowserActivity.open(this, "https://cubk.cn/games/saves", "B Games 存档")
        }
        if (!failed && webView.canGoBack()) items += "返回上一页" to { webView.goBack() }
        items += "浏览器打开" to {
            runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(retryUrl))) }
                .onFailure { Toast.makeText(this, "未找到浏览器", Toast.LENGTH_SHORT).show() }
            Unit
        }
        items += "退出游戏" to { if (failed || loading) finish() else confirm("退出游戏？") { finish() } }

        val summary = buildString {
            append(if (isLandscape) "横屏" else "竖屏")
            append("  ·  ")
            append(scheme.title)
            if (isEngine()) append(if (fit) "  ·  等比适配" else "  ·  原尺寸")
        }
        menu(gameTitle.ifBlank { "游戏控制台" }, summary, items)
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        controlOrb.translationX = 0f
        controlOrb.translationY = 0f
        applyPad()
        enterImmersiveMode()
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
        gamepadOverlay.releaseKeys()
        super.onPause()
        webView.onPause()
    }

    override fun onDestroy() {
        generation++
        rootFrame.removeCallbacks(timeout)
        controlOrb.removeCallbacks(dimOrbRunnable)
        closeCustom()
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
