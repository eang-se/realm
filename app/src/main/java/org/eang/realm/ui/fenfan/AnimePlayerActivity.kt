package org.eang.realm.ui.fenfan

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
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
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import org.eang.realm.core.network.NetworkClient
import org.eang.realm.data.repository.FenfanRepository
import org.eang.realm.ui.browser.BrowserActivity

/**
 * Clean native-framed AGE Anime player: extracts the direct video iframe stream URL
 * (bypassing AGE webpage ads/chrome) and provides native episode switching + fullscreen controls.
 */
class AnimePlayerActivity : AppCompatActivity() {

    private val repo = FenfanRepository()
    private lateinit var webView: WebView
    private lateinit var tvStatus: TextView
    private lateinit var progress: ProgressBar
    private lateinit var rootFrame: FrameLayout

    private var animeTitle = ""
    private var lineName = ""
    private var epTitles: List<String> = emptyList()
    private var epPaths: List<String> = emptyList()
    private var currentIndex = 0
    private var baseUrl = FenfanRepository.DEFAULT_AGE_URL
    private var isLandscape = true

    companion object {
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_LINE = "line"
        private const val EXTRA_EP_TITLES = "ep_titles"
        private const val EXTRA_EP_PATHS = "ep_paths"
        private const val EXTRA_INDEX = "index"
        private const val EXTRA_BASE = "base"

        fun open(
            context: Context,
            animeTitle: String,
            lineName: String,
            episodeTitles: ArrayList<String>,
            episodePaths: ArrayList<String>,
            currentIndex: Int,
            baseUrl: String
        ) {
            val intent = Intent(context, AnimePlayerActivity::class.java).apply {
                putExtra(EXTRA_TITLE, animeTitle)
                putExtra(EXTRA_LINE, lineName)
                putStringArrayListExtra(EXTRA_EP_TITLES, episodeTitles)
                putStringArrayListExtra(EXTRA_EP_PATHS, episodePaths)
                putExtra(EXTRA_INDEX, currentIndex)
                putExtra(EXTRA_BASE, baseUrl)
            }
            context.startActivity(intent)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        enterImmersive()

        animeTitle = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        lineName = intent.getStringExtra(EXTRA_LINE).orEmpty()
        epTitles = intent.getStringArrayListExtra(EXTRA_EP_TITLES).orEmpty()
        epPaths = intent.getStringArrayListExtra(EXTRA_EP_PATHS).orEmpty()
        currentIndex = intent.getIntExtra(EXTRA_INDEX, 0).coerceIn(0, (epPaths.size - 1).coerceAtLeast(0))
        baseUrl = intent.getStringExtra(EXTRA_BASE).orEmpty().ifBlank { FenfanRepository.DEFAULT_AGE_URL }

        val dp = resources.displayMetrics.density
        rootFrame = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }

        webView = WebView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.BLACK)
        }
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            userAgentString = NetworkClient.MOBILE_USER_AGENT
        }
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url?.toString().orEmpty()
                return !(url.startsWith("http://") || url.startsWith("https://"))
            }
        }
        webView.webChromeClient = WebChromeClient()

        progress = ProgressBar(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        }

        // Sleek floating top bar (Back · Title/Ep · Episodes · Next · Rotate)
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((10 * dp).toInt(), (8 * dp).toInt(), (10 * dp).toInt(), (8 * dp).toInt())
            background = GradientDrawable().apply {
                cornerRadius = 22 * dp
                setColor(0x99121820.toInt())
            }
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.END
            ).apply {
                topMargin = (14 * dp).toInt()
                marginEnd = (14 * dp).toInt()
            }
        }

        fun pillBtn(textLabel: String, onClick: () -> Unit) = TextView(this).apply {
            text = textLabel
            textSize = 12f
            setTextColor(0xEEFFFFFF.toInt())
            setPadding((9 * dp).toInt(), (4 * dp).toInt(), (9 * dp).toInt(), (4 * dp).toInt())
            setOnClickListener { onClick() }
        }

        tvStatus = TextView(this).apply {
            textSize = 12f
            paint.isFakeBoldText = true
            setTextColor(0xFFFFFFFF.toInt())
            setPadding((6 * dp).toInt(), 0, (8 * dp).toInt(), 0)
        }

        topBar.addView(tvStatus)
        topBar.addView(pillBtn("选集") { showEpisodePicker() })
        topBar.addView(pillBtn("下一集") {
            if (currentIndex + 1 < epPaths.size) {
                currentIndex++
                loadCurrentEpisode()
            } else {
                Toast.makeText(this, "已是最后一集", Toast.LENGTH_SHORT).show()
            }
        })
        topBar.addView(pillBtn("旋转") {
            isLandscape = !isLandscape
            requestedOrientation = if (isLandscape) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
            enterImmersive()
        })
        topBar.addView(pillBtn("退出") { finish() })

        rootFrame.addView(webView)
        rootFrame.addView(progress)
        rootFrame.addView(topBar)
        setContentView(rootFrame)

        loadCurrentEpisode()
    }

    private fun loadCurrentEpisode() {
        val epTitle = epTitles.getOrNull(currentIndex).orEmpty()
        val epPath = epPaths.getOrNull(currentIndex).orEmpty()
        tvStatus.text = "$animeTitle · $epTitle"
        progress.visibility = View.VISIBLE

        lifecycleScope.launch {
            runCatching { repo.resolvePlayerUrl(epPath, baseUrl) }
                .onSuccess { iframeUrl ->
                    progress.visibility = View.GONE
                    val headers = mapOf("Referer" to "$baseUrl/")
                    webView.loadUrl(iframeUrl, headers)
                }
                .onFailure {
                    progress.visibility = View.GONE
                    Toast.makeText(this@AnimePlayerActivity, "流解析失败，已切换网页播放", Toast.LENGTH_SHORT).show()
                    BrowserActivity.open(this@AnimePlayerActivity, "$baseUrl$epPath", "$animeTitle $epTitle")
                    finish()
                }
        }
    }

    private fun showEpisodePicker() {
        if (epTitles.isEmpty()) return
        MaterialAlertDialogBuilder(this)
            .setTitle("$animeTitle · $lineName")
            .setSingleChoiceItems(epTitles.toTypedArray(), currentIndex) { dlg, which ->
                currentIndex = which
                loadCurrentEpisode()
                dlg.dismiss()
            }
            .setOnDismissListener { enterImmersive() }
            .show()
    }

    private fun enterImmersive() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enterImmersive()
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
