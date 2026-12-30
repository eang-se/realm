package org.eang.realm.ui.main

import android.content.*
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.text.TextUtils
import android.view.*
import android.view.inputmethod.InputMethodManager
import android.widget.*
import androidx.activity.addCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.dispose
import coil.load
import com.google.android.material.chip.Chip
import kotlinx.coroutines.launch
import org.eang.realm.BuildConfig
import org.eang.realm.R
import org.eang.realm.core.download.RealmDownloadManager
import org.eang.realm.core.storage.PreferencesManager
import org.eang.realm.data.legal.LegalRepository
import org.eang.realm.data.model.AppUpdateInfo
import org.eang.realm.data.model.QuoteItem
import org.eang.realm.data.repository.UpdateRepository
import org.eang.realm.core.ui.*
import org.eang.realm.databinding.ActivityMainBinding
import org.eang.realm.databinding.ItemDirectoryBinding
import org.eang.realm.ui.about.LegalActivity
import org.eang.realm.ui.tools.DownloadManagerActivity
import org.eang.realm.ui.yitu.ImageViewerActivity
import org.eang.realm.ui.yitu.ZoomImageView
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private val updateRepo = UpdateRepository()
    private val prefs by lazy { getSharedPreferences("home", MODE_PRIVATE) }
    private val adapter = Rows()
    private var catalog = emptyList<Entry>()
    private var library = emptyList<Entry>()
    private var recent = emptyList<Entry>()
    private var page = R.id.navHome
    private var filter = "全部"
    private var active = false
    private var justActivated = false
    private var current = Anthology.verses.first()

    private val builtInCovers = listOf(
        Triple("0", "晴空云境", R.drawable.ar2),
        Triple("1", "蔚蓝回响", R.drawable.azure_echo),
        Triple("2", "夜焰微光", R.drawable.drawer_wallpaper),
        Triple("3", "浅蓝窥视", R.drawable.ar1),
        Triple("4", "绯红之月", R.drawable.ar3)
    )

    private val selectCover = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            changeCover(uri.toString())
        }.onFailure { toast("无法读取图片，请换一张") }
    }

    companion object {
        private var sessionUnlocked = false
        private var sessionUpdateChecked = false
        private var update = false
    }

    private fun dp(d: Int) = (resources.displayMetrics.density * d).toInt()
    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    private fun hideKeyboard() {
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(binding.root.windowToken, 0)
        binding.search.clearFocus()
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        SystemBarsHelper.setupEdgeToEdge(this)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.visibility = View.INVISIBLE

        SystemBarsHelper.applyTopBarInsets(binding.topHeader)
        SystemBarsHelper.applyTopBarInsets(binding.directory)
        SystemBarsHelper.applyBottomInsetsMargin(binding.navDock)
        SystemBarsHelper.applyBottomInsetsMargin(binding.recent)
        binding.navDock.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> reserveDockSpace() }
        binding.recent.background = glass(26, true)
        binding.quoteGlass.artwork = binding.cover
        binding.navDock.clipToOutline = true
        binding.home.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> sizeCover() }
        binding.quoteGlass.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (bottom - top != oldBottom - oldTop) sizeCover()
        }
        binding.home.setOnScrollChangeListener(androidx.core.widget.NestedScrollView.OnScrollChangeListener { _, _, y, _, _ ->
            binding.cover.translationY = y.coerceAtMost(binding.heroContainer.height) * .24f
            binding.quoteGlass.invalidate()
        })
        // Prevent BottomNavigationView from double-applying navigation bar padding inside the lifted dock
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(binding.nav) { v, insets ->
            v.setPadding(0, 0, 0, 0)
            insets
        }

        // Clip rounded bottom corners on the editorial hero cover
        binding.heroContainer.clipToOutline = true
        binding.heroContainer.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                val r = dp(26).toFloat()
                outline.setRoundRect(0, -r.toInt(), view.width, view.height, r)
            }
        }

        page = state?.getInt("page") ?: R.id.navHome
        filter = state?.getString("filter") ?: "全部"
        binding.search.setText(state?.getString("query").orEmpty())
        binding.results.layoutManager = LinearLayoutManager(this)
        binding.results.adapter = adapter
        binding.nav.selectedItemId = page
        binding.nav.setOnItemSelectedListener {
            hideKeyboard()
            if (page != it.itemId) {
                page = it.itemId
                filter = "全部"
                binding.search.text.clear()
                showPage()
            }
            if (page == R.id.navHome) binding.home.smoothScrollTo(0, 0) else binding.results.scrollToPosition(0)
            true
        }
        binding.search.doAfterTextChanged {
            if (active && page != R.id.navHome) list(true)
        }
        binding.search.setOnEditorActionListener { _, _, _ -> hideKeyboard(); true }
        binding.clear.setOnClickListener { binding.search.text.clear() }
        binding.changeCover.setOnClickListener { previewCover() }
        binding.editLink.setOnClickListener { customize() }
        binding.verse.setOnClickListener { nextQuote() }
        binding.verse.setOnLongClickListener { quoteDialog(current); true }
        binding.likeQuote.setOnClickListener {
            PreferencesManager.toggleFavoriteQuote(this, current)
            it.animate().scaleX(1.25f).scaleY(1.25f).setDuration(100).withEndAction {
                it.animate().scaleX(1f).scaleY(1f).setDuration(160).start()
            }.start()
            library = Library.collection(this, catalog)
            updateQuote()
        }
        onBackPressedDispatcher.addCallback(this) {
            when {
                binding.search.text.isNotEmpty() -> binding.search.text.clear()
                page != R.id.navHome -> binding.nav.selectedItemId = R.id.navHome
                else -> finish()
            }
        }

        val legal = LegalRepository.getLocalOrCached(this)
        if (!PreferencesManager.isLegalAccepted(this, legal.version)) promptLegalConsent(legal.version, legal.summaryForDialog)
        else if (!sessionUnlocked && PreferencesManager.hasAppLock(this)) promptAppUnlock()
        else activate()
    }

    private fun updateStatusBarAppearance() {
        val isNight = PreferencesManager.isNightMode(this)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = !isNight && page != R.id.navHome
        controller.isAppearanceLightNavigationBars = !isNight
    }

    private fun activate() {
        active = true
        justActivated = !lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
        binding.root.visibility = View.VISIBLE
        loadCover()
        refresh()
        showPage()
        current = Anthology.verses.firstOrNull { it.id == prefs.getString("verse", null) } ?: Anthology.verses.random()
        updateQuote()
        lifecycleScope.launch { LegalRepository.fetchLive(this@MainActivity) }
        runAutoUpdateCheckIfEnabled()
    }

    override fun onResume() {
        super.onResume()
        if (active && !justActivated) refresh()
        justActivated = false
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("page", page)
        outState.putString("filter", filter)
        outState.putString("query", binding.search.text.toString())
        super.onSaveInstanceState(outState)
    }

    private fun previewCover() {
        val dialog = android.app.Dialog(this, R.style.Theme_Realm_Fullscreen)
        val frame = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        val zoom = ZoomImageView(this).apply {
            contentDescription = "封面大图"
            onSingleTap = { dialog.dismiss() }
            load(Glass.cover(this@MainActivity)) {
                size(2048, 2048)
                scale(coil.size.Scale.FIT)
                memoryCacheKey("cover-zoom-${Glass.cover(this@MainActivity)}")
                crossfade(false)
                error(R.drawable.azure_echo)
            }
        }
        frame.addView(zoom, FrameLayout.LayoutParams(-1, -1))
        val close = ImageButton(this).apply {
            setImageResource(R.drawable.ic_vec_close)
            setColorFilter(Color.WHITE)
            setBackgroundResource(R.drawable.bg_round_button)
            contentDescription = "关闭预览"
            setOnClickListener { dialog.dismiss() }
        }
        val bar = FrameLayout(this).apply {
            addView(close, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.END).apply {
                topMargin = dp(12)
                marginEnd = dp(16)
            })
        }
        frame.addView(bar, FrameLayout.LayoutParams(-1, -2))
        SystemBarsHelper.applyTopBarInsets(bar)
        dialog.setContentView(frame)
        dialog.window?.setWindowAnimations(R.style.RealmDialogMotion)
        dialog.show()
    }

    private fun changeCover(value: String) {
        val old = prefs.getString("cover", null)
        if (old != value && old?.startsWith("content:") == true) runCatching {
            contentResolver.releasePersistableUriPermission(android.net.Uri.parse(old), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        prefs.edit().putString("cover", value).apply()
        Glass.backdrop(this)
        loadCover()
        if (page == R.id.navMe) adapter.notifyItemChanged(0)
    }

    private fun sizeCover() {
        val height = binding.home.height
        if (height == 0) return
        val gap = binding.dateLabel.layoutParams as LinearLayout.LayoutParams
        val compact = height < dp(551)
        binding.dateLabel.isVisible = !compact
        binding.greeting.isVisible = !compact
        val verse = binding.quoteGlass.layoutParams as LinearLayout.LayoutParams
        // Keep the shortcut row clear of the recent bar when a verse wraps.
        val extra = (binding.quoteGlass.height - dp(72)).coerceAtLeast(0)
        val space = if (compact) (height - dp(452) - extra).coerceAtLeast(dp(24)) else dp(12)
        if (verse.topMargin != space) {
            verse.topMargin = space
            binding.quoteGlass.layoutParams = verse
        }
        val target = (height - dp(540) - extra).coerceIn(dp(28), dp(220))
        if (target != gap.topMargin) {
            gap.topMargin = target
            binding.dateLabel.layoutParams = gap
        }
    }

    private fun loadCover() {
        binding.cover.load(Glass.cover(this)) {
            size(resources.displayMetrics.widthPixels.coerceAtMost(2048))
            memoryCacheKey("cover-home-${Glass.cover(this@MainActivity)}-${resources.displayMetrics.widthPixels}")
            crossfade(320)
            listener(onSuccess = { _, result ->
                binding.quoteGlass.sampled = result.drawable as? android.graphics.drawable.BitmapDrawable
                binding.quoteGlass.postDelayed({ binding.quoteGlass.invalidate() }, 360)
            })
            error(R.drawable.azure_echo)
        }
    }

    private fun nextQuote() {
        current = Anthology.verses.filterNot { it.id == current.id }.random()
        prefs.edit().putString("verse", current.id).apply()
        updateQuote()
        binding.verse.revealSoftly()
    }

    private fun updateQuote() {
        val words = current.text
        binding.quote.text = if (words.length >= 16 && words.contains("，")) words.replaceFirst("，", "，\n") else words
        binding.credit.text = "${current.author}  ·  ${current.source}"
        binding.verse.contentDescription = "${current.text} ${binding.credit.text}，点击换一句，长按分享"
        val liked = PreferencesManager.isQuoteFavorited(this, current)
        binding.likeQuote.setImageResource(if (liked) R.drawable.ic_vec_favorite else R.drawable.nav_save)
        binding.likeQuote.setColorFilter(if (liked) Color.parseColor("#FF7A85") else Color.parseColor("#E6FFFFFF"))
        binding.likeQuote.contentDescription = if (liked) "取消收藏语录" else "收藏语录"
    }

    private fun quoteDialog(q: QuoteItem) {
        val value = q.text + "\n—— " + q.credit()
        GlassDialog(this).setMessage(value).setPositiveButton("复制") { _, _ ->
            getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("语录", value))
            toast("已复制")
        }.setNeutralButton("分享") { _, _ ->
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, value), "分享语录"))
        }.setNegativeButton("关闭", null).show()
    }

    private fun refresh() {
        catalog = Library.catalog(this)
        library = Library.collection(this, catalog)
        recent = if (Library.historyEnabled(this)) Library.recent(this).mapNotNull(catalog.associateBy { it.id }::get) else emptyList()
        binding.dateLabel.text = SimpleDateFormat("M 月 d 日  ·  EEEE", Locale.CHINA).format(Date())
        binding.greeting.text = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..10 -> "早上好"
            in 11..13 -> "中午好"
            in 14..17 -> "下午好"
            in 18..22 -> "晚上好"
            else -> "夜深了"
        }
        updateQuote()
        if (binding.channels.childCount == 0) buildChannels()

        binding.shortcuts.removeAllViews()
        Library.shortcuts(this, catalog).forEachIndexed { i, entry ->
            val style = Library.iconStyle(entry)
            val col = LinearLayout(this).apply {
                gravity = Gravity.CENTER
                orientation = LinearLayout.VERTICAL
                setPadding(dp(2), dp(10), dp(2), dp(10))
                addView(homeIcon(style, compact = true), dp(38), dp(38))
                addView(label(entry.title, 12f).apply {
                    setPadding(dp(2), dp(7), dp(2), 0)
                    gravity = Gravity.CENTER
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                })
                isFocusable = true
                setOnClickListener { openEntry(entry) }
                setOnLongClickListener { pick(i); true }
            }
            binding.shortcuts.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
        }

        recentBar()
        list(false)
    }

    private fun reserveDockSpace() {
        val dock = binding.navDock
        val height = dock.height + (dock.layoutParams as FrameLayout.LayoutParams).bottomMargin + dp(8)
        val room = height + if (binding.recent.isVisible) dp(64) else 0
        val params = binding.home.layoutParams as FrameLayout.LayoutParams
        if (params.bottomMargin != room) {
            params.bottomMargin = room
            binding.home.layoutParams = params
            binding.home.post { sizeCover() }
        }
        val directory = binding.directory.layoutParams as FrameLayout.LayoutParams
        if (directory.bottomMargin != height) {
            directory.bottomMargin = height
            binding.directory.layoutParams = directory
        }
        binding.results.setPadding(0, dp(4), 0, dp(10))
    }

    private fun recentBar() {
        val host = binding.recent
        host.removeAllViews()
        val available = recent.isNotEmpty() && resources.configuration.screenHeightDp >= 480
        host.isVisible = page == R.id.navHome && available
        binding.home.setPadding(0, 0, 0, 0)
        binding.navDock.post { reserveDockSpace() }
        if (!available) return
        host.addView(label("最近  ›", 13f, true).apply {
            setTextColor(getColor(R.color.brandPrimary))
            gravity = Gravity.CENTER
            contentDescription = "查看全部最近使用"
            setOnClickListener { recentSheet() }
        }, dp(68), -1)
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        recent.take(10).forEach { entry ->
            val style = Library.iconStyle(entry)
            row.addView(LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), 0, dp(12), 0)
                addView(ImageView(context).apply {
                    setImageResource(style.iconRes)
                    style.tintRes?.let { setColorFilter(getColor(it)) }
                }, dp(20), dp(20))
                addView(label(entry.title, 13f).apply {
                    maxLines = 1
                    maxWidth = dp(112)
                    ellipsize = TextUtils.TruncateAt.END
                    setPadding(dp(7), 0, 0, 0)
                })
                isFocusable = true
                setOnClickListener { openEntry(entry) }
            }, -2, dp(50))
        }
        host.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(row)
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(12) })
    }

    private fun recentSheet() {
        val sheet = GlassSheet(this)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(18))
        }
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(label("最近使用", 19f, true), LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(label("管理记录", 14f).apply {
            gravity = Gravity.CENTER
            setOnClickListener {
                sheet.dismiss()
                openEntry(Entry("history", "", "", 0))
            }
        }, dp(86), dp(52))
        container.addView(header)
        recent.forEach { entry ->
            val b = ItemDirectoryBinding.inflate(layoutInflater, container, true)
            bindRow(b, entry, canSave = false, showTag = true)
            val click = View.OnClickListener { sheet.dismiss(); openEntry(entry) }
            b.root.glassTap()
        b.root.setOnClickListener(click)
            b.action.setOnClickListener(click)
        }
        sheet.setContentView(androidx.core.widget.NestedScrollView(this).apply { addView(container) })
        sheet.show()
    }

    private fun label(value: String, size: Float, bold: Boolean = false) = TextView(this).apply {
        layoutParams = LinearLayout.LayoutParams(-2, -2)
        text = value
        textSize = size
        paint.isFakeBoldText = bold
        setTextColor(getColor(R.color.textColorPrimary))
    }

    private fun iconSurface(style: EntryIconStyle, compact: Boolean): GradientDrawable {
        val base = getColor(style.bgRes)
        val dark = ColorUtils.calculateLuminance(base) < 0.5
        val top = ColorUtils.blendARGB(base, Color.WHITE, if (dark) .12f else .45f)
        val edge = ColorUtils.blendARGB(base, getColor(R.color.textColorPrimary), if (dark) .15f else .08f)
        return GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(top, base)).apply {
            cornerRadius = dp(if (compact) 13 else 15).toFloat()
            setStroke(dp(1), edge)
        }
    }

    private fun homeIcon(style: EntryIconStyle, compact: Boolean) = ImageView(this).apply {
        background = iconSurface(style, compact)
        showIcon(style)
    }

    private fun ImageView.showIcon(style: EntryIconStyle) {
        setImageResource(style.iconRes)
        if (style.tintRes != null) setColorFilter(getColor(style.tintRes)) else clearColorFilter()
        val pad = dp(style.paddingDp)
        setPadding(pad, pad, pad, pad)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private fun buildChannels() {
        catalog.take(4).chunked(2).forEachIndexed { index, pair ->
            val row = LinearLayout(this)
            binding.channels.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(index * 10) })
            pair.forEachIndexed { i, item ->
                val style = Library.iconStyle(item)
                val tile = LinearLayout(this).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(12), dp(12), dp(8), dp(12))
                    glassTap(22)
                    addView(homeIcon(style, compact = false), dp(42), dp(42))
                    val copy = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dp(10), 0, 0, 0)
                        addView(label(item.title, 16f, true))
                        addView(label(item.detail, 12f).apply {
                            setTextColor(getColor(R.color.textColorSecondary))
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                        })
                    }
                    addView(copy, LinearLayout.LayoutParams(0, -2, 1f))
                    setOnClickListener { openEntry(item) }
                }
                row.addView(tile, LinearLayout.LayoutParams(0, -1, 1f).apply { marginStart = dp(10 * i) })
            }
        }
    }

    private fun bindProfileHeader(host: LinearLayout) {
        host.removeAllViews()

        val heroCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = getDrawable(R.drawable.bg_list_item)
            setPadding(dp(16), dp(16), dp(16), dp(14))
        }
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val avatar = ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher)
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, outline: Outline) {
                    outline.setRoundRect(0, 0, v.width, v.height, dp(14).toFloat())
                }
            }
        }
        top.addView(avatar, dp(48), dp(48))
        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(13), 0, 0, 0)
            addView(label("之境", 18f, true))
            addView(label("Towards the Realm  ·  v${BuildConfig.VERSION_NAME}", 12f).apply {
                setTextColor(getColor(R.color.textColorSecondary))
                setPadding(0, dp(2), 0, 0)
            })
        }
        top.addView(titleCol, LinearLayout.LayoutParams(0, -2, 1f))
        if (update) {
            top.addView(TextView(this).apply {
                text = "有更新"
                textSize = 11f
                paint.isFakeBoldText = true
                setTextColor(getColor(R.color.dangerColor))
                background = GradientDrawable().apply {
                    cornerRadius = dp(999).toFloat()
                    setColor(getColor(R.color.dangerContainer))
                }
                setPadding(dp(10), dp(4), dp(10), dp(4))
            })
        }
        heroCard.addView(top)

        host.addView(heroCard, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })

        val appearanceCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = getDrawable(R.drawable.bg_list_item)
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }
        appearanceCard.addView(label("外观与封面", 14f, true).apply { setPadding(dp(2), 0, 0, dp(10)) })

        val currentTheme = PreferencesManager.getThemeMode(this)
        val segmentTrack = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = getDrawable(R.drawable.bg_segmented_track)
            setPadding(dp(3), dp(3), dp(3), dp(3))
        }
        listOf(
            "浅色" to PreferencesManager.THEME_LIGHT,
            "深色" to PreferencesManager.THEME_DARK,
            "跟随系统" to PreferencesManager.THEME_SYSTEM
        ).forEach { (name, mode) ->
            val selected = currentTheme == mode
            val btn = TextView(this).apply {
                text = name
                textSize = 13f
                gravity = Gravity.CENTER
                paint.isFakeBoldText = selected
                setTextColor(getColor(if (selected) R.color.brandPrimary else R.color.textColorSecondary))
                if (selected) background = getDrawable(R.drawable.bg_segmented_active)
                setPadding(0, dp(8), 0, dp(8))
                setOnClickListener {
                    if (currentTheme != mode) PreferencesManager.setThemeMode(this@MainActivity, mode)
                }
            }
            segmentTrack.addView(btn, LinearLayout.LayoutParams(0, -2, 1f))
        }
        appearanceCard.addView(segmentTrack)

        val currentCover = prefs.getString("cover", "1") ?: "1"
        val coverScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val coverRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(12), 0, 0)
        }
        builtInCovers.forEach { (key, title, resId) ->
            val selected = currentCover == key
            val frame = FrameLayout(this).apply {
                clipToOutline = true
                background = GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat()
                    setStroke(dp(if (selected) 2 else 1), getColor(if (selected) R.color.brandPrimary else R.color.surfaceStroke))
                }
                setPadding(dp(2), dp(2), dp(2), dp(2))
                val img = ImageView(context).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    clipToOutline = true
                    outlineProvider = object : ViewOutlineProvider() {
                        override fun getOutline(v: View, outline: Outline) {
                            outline.setRoundRect(0, 0, v.width, v.height, dp(10).toFloat())
                        }
                    }
                    load(resId) { size(200); memoryCacheKey("cover-tile-$resId") }
                }
                addView(img, FrameLayout.LayoutParams(-1, -1))
                addView(TextView(context).apply {
                    text = title
                    textSize = 10f
                    paint.isFakeBoldText = true
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                    background = GradientDrawable(
                        GradientDrawable.Orientation.BOTTOM_TOP,
                        intArrayOf(0xE0081320.toInt(), 0x00081320)
                    )
                    setPadding(dp(4), dp(10), dp(4), dp(4))
                }, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
                setOnClickListener { changeCover(key) }
            }
            coverRow.addView(frame, LinearLayout.LayoutParams(dp(74), dp(48)).apply { marginEnd = dp(8) })
        }
        val galleryTile = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            orientation = LinearLayout.VERTICAL
            val isCustom = currentCover.startsWith("content:")
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(getColor(R.color.surfaceCardVariant))
                setStroke(dp(if (isCustom) 2 else 1), getColor(if (isCustom) R.color.brandPrimary else R.color.surfaceStroke))
            }
            addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_vec_add)
                setColorFilter(getColor(R.color.brandPrimary))
            }, dp(18), dp(18))
            addView(TextView(context).apply {
                text = "相册"
                textSize = 10.5f
                setTextColor(getColor(R.color.textColorSecondary))
            })
            setOnClickListener { selectCover.launch(arrayOf("image/*")) }
        }
        coverRow.addView(galleryTile, LinearLayout.LayoutParams(dp(64), dp(48)))
        coverScroll.addView(coverRow)
        val selectedIndex = builtInCovers.indexOfFirst { it.first == currentCover }
        coverScroll.post {
            val selected = coverRow.getChildAt(if (selectedIndex < 0) coverRow.childCount - 1 else selectedIndex)
            coverScroll.scrollTo(selected.left - (coverScroll.width - selected.width) / 2, 0)
        }
        appearanceCard.addView(coverScroll)

        host.addView(appearanceCard, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
    }

    private fun customize() {
        val labels = Library.shortcuts(this, catalog).mapIndexed { i, e -> "${i + 1}    ${e.title}" }
        GlassDialog(this).setTitle("选择要替换的入口")
            .setItems(labels.toTypedArray()) { _, i -> pick(i) }
            .setNeutralButton("恢复默认") { _, _ -> Library.reset(this); refresh() }.show()
    }

    private fun pick(i: Int) {
        val pinned = Library.shortcuts(this, catalog)
        val choices = Library.pinnable(catalog)
        val sheet = GlassSheet(this)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(12))
        }
        layout.addView(label("替换「${pinned[i].title}」", 19f, true).apply {
            setPadding(dp(4), 0, dp(4), dp(12))
        })
        val query = EditText(this).apply {
            hint = "搜索功能、游戏或网站"
            isSingleLine = true
            textSize = 15f
            background = glass(16)
            setPadding(dp(14), 0, dp(14), 0)
        }
        layout.addView(query, -1, dp(48))
        val list = ListView(this).apply { divider = null }
        val empty = label("没有匹配的入口", 15f).apply { gravity = Gravity.CENTER }
        layout.addView(empty, -1, dp(66))
        list.emptyView = empty
        layout.addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        fun render(text: String) {
            val items = choices.filter { it.matches(text) }
            list.adapter = object : ArrayAdapter<Entry>(this, 0, items) {
                override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                    val row = convertView?.let { ItemDirectoryBinding.bind(it) }
                        ?: ItemDirectoryBinding.inflate(layoutInflater, parent, false).apply {
                            root.isClickable = false
                            root.isFocusable = false
                            root.background = null
                            root.foreground = null
                            action.visibility = View.GONE
                        }
                    val entry = items[position]
                    val style = Library.iconStyle(entry)
                    row.artFrame.background = iconSurface(style, compact = true)
                    row.art.showIcon(style)
                    row.title.text = entry.title
                    row.detail.text = entry.detail
                    val slot = pinned.indexOfFirst { it.id == entry.id }
                    row.tag.isVisible = slot >= 0
                    row.tag.text = if (slot == i) "当前" else "与第 ${slot + 1} 项交换"
                    return row.root
                }
            }
            list.setOnItemClickListener { _, _, index, _ ->
                Library.pin(this, pinned, i, items[index])
                sheet.dismiss()
                refresh()
                binding.shortcuts.revealSoftly()
            }
        }
        query.doAfterTextChanged { render(it.toString()) }
        render("")
        sheet.setContentView(layout, ViewGroup.LayoutParams(-1, (resources.displayMetrics.heightPixels * .78).toInt()))
        sheet.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        sheet.show()
    }

    private fun showPage() {
        val me = page == R.id.navMe
        val saved = page == R.id.navSave
        binding.home.isVisible = page == R.id.navHome
        binding.directory.isVisible = !binding.home.isVisible
        binding.recent.isVisible = binding.home.isVisible && recent.isNotEmpty() && resources.configuration.screenHeightDp >= 480
        reserveDockSpace()
        if (binding.home.isVisible) binding.home.revealSoftly() else binding.directory.revealSoftly()
        binding.searchBox.isVisible = !me
        binding.filterBar.isVisible = !me
        binding.sectionName.text = if (me) "我的" else if (saved) "收藏" else "发现"
        binding.search.hint = if (saved) "搜索收藏内容" else "搜索功能、游戏、网站"
        binding.search.contentDescription = binding.search.hint
        binding.filters.removeAllViews()
        val groups = if (saved) listOf("全部", "游戏", "图片", "语录", "书签", "频道", "离线工具", "函启")
        else listOf("全部", "频道", "离线工具", "游戏", "函启")
        groups.forEach { name ->
            binding.filters.addView(Chip(this).apply {
                text = name
                isCheckable = true
                isCheckedIconVisible = false
                isChecked = name == filter
                setOnClickListener { filter = name; list(true); binding.results.revealSoftly() }
            })
        }
        binding.filterBar.scrollTo(0, 0)
        updateStatusBarAppearance()
        list(false)
    }

    private fun list(reset: Boolean) {
        if (page == R.id.navHome || !active) return
        val me = page == R.id.navMe
        val q = binding.search.text.toString()
        val items = if (me) {
            val history = if (Library.historyEnabled(this)) "已开启" else "已关闭"
            listOf(
                Entry("history", "使用记录", "$history · ${recent.size} 条本地记录", R.drawable.emoji_calendar)
            ) +
                catalog.filter { it.id == "about" } +
                Entry("license", "素材许可", "Microsoft Fluent Emoji · MIT", R.drawable.emoji_open_book)
        } else {
            val all = if (page == R.id.navSave) library else catalog.filterNot { it.id in listOf("about", "cache") }
            if (page == R.id.navFind && q.isBlank() && filter == "全部") {
                val visible = (catalog.take(4) + Library.shortcuts(this, catalog)).map { it.id }.toSet()
                val options = all.filterNot { it.id in visible }.groupBy { it.group }
                val seed = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
                options.values.flatMap { group ->
                    group.shuffled(kotlin.random.Random(seed + group.size)).take(2)
                }
            } else all.filter { (filter == "全部" || it.group == filter) && it.matches(q) }
        }
        if (page == R.id.navFind) {
            (binding.filters.getChildAt(0) as? Chip)?.text = if (q.isBlank()) "精选" else "全部"
        }
        binding.infoLink.text = when {
            me -> ""
            page == R.id.navFind && q.isBlank() && filter == "全部" -> "今日精选"
            else -> "${items.size} 项"
        }
        binding.clear.isVisible = q.isNotEmpty()
        binding.empty.isVisible = items.isEmpty()
        binding.empty.text = if (q.isNotEmpty()) "没有找到匹配内容\n试试更短的关键词或切换分类"
        else "这里还没有收藏\n在发现页点爱心，或收藏图片、语录和书签"
        adapter.showProfileHeader = me
        adapter.items = items
        adapter.notifyDataSetChanged()
        if (reset) binding.results.scrollToPosition(0)
    }

    private fun openEntry(item: Entry) {
        hideKeyboard()
        when (item.id) {
            "saved" -> binding.nav.selectedItemId = R.id.navSave
            "history" -> {
                val enabled = Library.historyEnabled(this)
                GlassDialog(this).setTitle("使用记录")
                    .setMessage("记录最近使用的 30 个功能、游戏与工具，仅保存在本机。关闭后暂停记录并隐藏历史。")
                    .setPositiveButton(if (enabled) "关闭记录" else "开启记录") { _, _ ->
                        Library.enableHistory(this, !enabled)
                        refresh()
                    }.setNeutralButton("清空记录") { _, _ ->
                        GlassDialog(this).setMessage("清空全部使用记录？不会影响存档与收藏。")
                            .setPositiveButton("清空") { _, _ -> Library.clear(this); refresh() }
                            .setNegativeButton("取消", null).show()
                    }.setNegativeButton("取消", null).show()
            }
            "license" -> GlassDialog(this).setTitle("Microsoft Fluent Emoji")
                .setMessage(resources.openRawResource(R.raw.fluent_license).bufferedReader().use { it.readText() })
                .setPositiveButton("关闭", null).show()
            else -> when {
                item.quote != null -> quoteDialog(item.quote)
                item.image != null -> {
                    val images = adapter.items.mapNotNull { it.image }
                    ImageViewerActivity.openGallery(this, images, images.indexOf(item.image))
                }
                else -> Library.open(this, item)
            }
        }
    }

    private fun bindRow(b: ItemDirectoryBinding, item: Entry, canSave: Boolean, showTag: Boolean = false) {
        b.title.text = item.title
        b.detail.text = item.detail
        b.tag.isVisible = showTag && item.group.isNotBlank()
        b.tag.text = item.group

        val style = Library.iconStyle(item)
        b.artFrame.background = iconSurface(style, compact = true)
        b.artFrame.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, dp(13).toFloat())
            }
        }

        b.art.dispose()
        if (item.image != null) {
            b.art.setPadding(0, 0, 0, 0)
            b.art.clearColorFilter()
            b.art.scaleType = ImageView.ScaleType.CENTER_CROP
            b.art.load(item.image.previewUrl.ifBlank { item.image.imageUrl }) {
                crossfade(160)
                error(style.iconRes)
            }
        } else {
            b.art.scaleType = ImageView.ScaleType.FIT_CENTER
            b.art.showIcon(style)
        }

        b.root.glassTap()
        b.root.setOnClickListener { openEntry(item) }
        b.action.setImageResource(when {
            !canSave -> R.drawable.ic_vec_chevron_right
            item.saved -> R.drawable.ic_vec_favorite
            else -> R.drawable.nav_save
        })
        b.action.setColorFilter(getColor(if (canSave && item.saved) R.color.dangerColor else R.color.textColorSecondary))
        b.action.contentDescription = when {
            !canSave -> "打开"
            item.saved -> "取消收藏"
            else -> "收藏"
        }
        b.action.setOnClickListener {
            if (!canSave) openEntry(item)
            else if (item.saved && page == R.id.navSave) {
                GlassDialog(this).setTitle("移出收藏？").setMessage(item.title)
                    .setPositiveButton("移除") { _, _ -> Library.toggle(this, item); refresh() }
                    .setNegativeButton("取消", null).show()
            } else {
                Library.toggle(this, item)
                refresh()
            }
        }
    }

    private class RowHolder(val row: ItemDirectoryBinding) : RecyclerView.ViewHolder(row.root)
    private class HeaderHolder(val container: LinearLayout) : RecyclerView.ViewHolder(container)

    private inner class Rows : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        var items = emptyList<Entry>()
        var showProfileHeader = false

        override fun getItemCount() = items.size + if (showProfileHeader) 1 else 0

        override fun getItemViewType(position: Int) = if (showProfileHeader && position == 0) 0 else 1

        override fun onCreateViewHolder(parent: ViewGroup, type: Int): RecyclerView.ViewHolder =
            if (type == 0) HeaderHolder(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = RecyclerView.LayoutParams(-1, -2)
            })
            else RowHolder(ItemDirectoryBinding.inflate(layoutInflater, parent, false))

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, index: Int) {
            if (holder is HeaderHolder) {
                bindProfileHeader(holder.container)
            } else if (holder is RowHolder) {
                val entry = items[index - if (showProfileHeader) 1 else 0]
                bindRow(holder.row, entry, canSave = page != R.id.navMe, showTag = page != R.id.navMe && filter == "全部")
            }
        }
    }

    private fun runAutoUpdateCheckIfEnabled() {
        if (BuildConfig.BUILD_TYPE == "parallel" || sessionUpdateChecked || !PreferencesManager.isAutoUpdateEnabled(this)) return
        sessionUpdateChecked = true
        lifecycleScope.launch {
            runCatching { updateRepo.fetchLatest() }
                .onSuccess { info ->
                    if (info.versionCode > BuildConfig.VERSION_CODE && info.apkUrl.isNotBlank()) {
                        update = true
                        list(false)
                        if (PreferencesManager.getSkippedUpdateVersion(this@MainActivity) != info.versionCode) {
                            showAutoUpdateDialog(info)
                        }
                    }
                }
        }
    }

    private fun showAutoUpdateDialog(info: AppUpdateInfo) {
        if (isFinishing || isDestroyed) return
        GlassDialog(this)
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

    private fun promptLegalConsent(version: Int, summaryText: String) {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(22), dp(24), dp(16))
        }
        val scroll = androidx.core.widget.NestedScrollView(this).apply { addView(content) }
        val dialog = GlassDialog(this).setView(scroll).setCancelable(false).create()
        content.addView(label("欢迎使用之境", 23f, true))
        content.addView(label("用户协议与隐私政策", 14f, true).apply {
            setTextColor(getColor(R.color.brandPrimary))
            setPadding(0, dp(6), 0, dp(16))
        })
        content.addView(label(summaryText, 15f).apply { setLineSpacing(dp(4).toFloat(), 1.06f) })
        fun action(text: String, primary: Boolean = false, click: () -> Unit) {
            val button = label(text, 15f, true).apply {
                gravity = Gravity.CENTER
                isFocusable = true
                setTextColor(getColor(if (primary) R.color.brandOnPrimary else R.color.brandPrimary))
                if (primary) background = glass(18).apply { setColor(getColor(R.color.brandPrimary)) }
                setOnClickListener { click() }
            }
            content.addView(button, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(4) })
        }
        action("查看完整协议") { startActivity(Intent(this, LegalActivity::class.java)) }
        action("同意并继续", true) {
            PreferencesManager.setLegalAccepted(this, version)
            dialog.dismiss()
            if (!sessionUnlocked && PreferencesManager.hasAppLock(this)) promptAppUnlock() else activate()
        }
        action("不同意并退出") { dialog.dismiss(); finish() }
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

        val dialog = GlassDialog(this)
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
                    activate()
                } else {
                    etPin.text.clear()
                    Toast.makeText(this, "密码错误", Toast.LENGTH_SHORT).show()
                }
            }
        }
        dialog.show()
    }
}
