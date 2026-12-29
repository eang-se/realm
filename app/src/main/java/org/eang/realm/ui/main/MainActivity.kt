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
import androidx.core.view.WindowCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.dispose
import coil.load
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import org.eang.realm.BuildConfig
import org.eang.realm.R
import org.eang.realm.core.download.RealmDownloadManager
import org.eang.realm.core.storage.PreferencesManager
import org.eang.realm.core.ui.SystemBarsHelper
import org.eang.realm.data.legal.LegalRepository
import org.eang.realm.data.model.AppUpdateInfo
import org.eang.realm.data.model.QuoteItem
import org.eang.realm.data.repository.UpdateRepository
import org.eang.realm.data.repository.YanyinRepository
import org.eang.realm.databinding.ActivityMainBinding
import org.eang.realm.databinding.ItemDirectoryBinding
import org.eang.realm.ui.about.LegalActivity
import org.eang.realm.ui.gallery.LocalGalleryActivity
import org.eang.realm.ui.tools.DownloadManagerActivity
import org.eang.realm.ui.yitu.ImageViewerActivity
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private val updateRepo = UpdateRepository()
    private val quotes = YanyinRepository()
    private val prefs by lazy { getSharedPreferences("home", MODE_PRIVATE) }
    private val adapter = Rows()
    private var catalog = emptyList<Entry>()
    private var library = emptyList<Entry>()
    private var recent = emptyList<Entry>()
    private var page = R.id.navHome
    private var filter = "全部"
    private var active = false
    private var justActivated = false
    private var current = QuoteItem("home", "每一次出发，都有新的风景。", "之境", "")
    private var offlineIndex = 0
    private val offline = listOf("今天的风，刚好适合出走。", "把喜欢的事，再做一遍。", "晚一点也没关系，星星还在。")

    private val builtInCovers = listOf(
        Triple("0", "晴空云境", R.drawable.ar2),
        Triple("1", "蔚蓝回响", R.drawable.drawer_avatar),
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
        binding.search.doAfterTextChanged { if (active) list(true) }
        binding.search.setOnEditorActionListener { _, _, _ -> hideKeyboard(); true }
        binding.clear.setOnClickListener { binding.search.text.clear() }
        binding.searchButton.setOnClickListener {
            binding.nav.selectedItemId = R.id.navFind
            binding.search.requestFocus()
            binding.search.post { getSystemService(InputMethodManager::class.java).showSoftInput(binding.search, 0) }
        }
        binding.themeButton.setImageResource(if (PreferencesManager.isNightMode(this)) R.drawable.ic_vec_sun else R.drawable.ic_vec_moon)
        binding.themeButton.setOnClickListener { PreferencesManager.toggleLightDark(this) }
        binding.changeCover.setOnClickListener { chooseCover() }
        binding.allLink.setOnClickListener { binding.nav.selectedItemId = R.id.navFind }
        binding.editLink.setOnClickListener { customize() }
        binding.quote.setOnClickListener { quoteDialog(current) }
        binding.likeQuote.setOnClickListener { PreferencesManager.toggleFavoriteQuote(this, current); refresh() }
        binding.nextQuote.setOnClickListener { nextQuote() }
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
        nextQuote()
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

    private fun chooseCover() {
        val titles = (builtInCovers.map { it.second } + "从相册选择").toTypedArray()
        MaterialAlertDialogBuilder(this).setTitle("首页封面")
            .setItems(titles) { _, i ->
                if (i == builtInCovers.size) selectCover.launch(arrayOf("image/*"))
                else changeCover(builtInCovers[i].first)
            }.show()
    }

    private fun changeCover(value: String) {
        val old = prefs.getString("cover", null)
        if (old != value && old?.startsWith("content:") == true) runCatching {
            contentResolver.releasePersistableUriPermission(android.net.Uri.parse(old), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        prefs.edit().putString("cover", value).apply()
        loadCover()
        if (page == R.id.navMe) adapter.notifyItemChanged(0)
    }

    private fun loadCover() {
        val key = prefs.getString("cover", "0") ?: "0"
        val source: Any = builtInCovers.firstOrNull { it.first == key }?.third ?: key
        binding.cover.load(source) {
            crossfade(220)
            error(R.drawable.ar2)
        }
    }

    private fun nextQuote() {
        binding.nextQuote.isEnabled = false
        lifecycleScope.launch {
            current = runCatching { quotes.fetchHitokoto("") }.getOrElse {
                QuoteItem("local$offlineIndex", offline[offlineIndex++ % offline.size], "之境", "")
            }
            binding.nextQuote.isEnabled = true
            updateQuote()
        }
    }

    private fun updateQuote() {
        binding.quote.text = current.text
        val liked = PreferencesManager.isQuoteFavorited(this, current)
        binding.likeQuote.setImageResource(if (liked) R.drawable.ic_vec_favorite else R.drawable.nav_save)
        binding.likeQuote.setColorFilter(if (liked) Color.parseColor("#FF7A85") else Color.parseColor("#E6FFFFFF"))
        binding.likeQuote.contentDescription = if (liked) "取消收藏语录" else "收藏语录"
    }

    private fun quoteDialog(q: QuoteItem) {
        val value = q.text + "\n—— " + q.credit()
        MaterialAlertDialogBuilder(this).setMessage(value).setPositiveButton("复制") { _, _ ->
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
                setPadding(dp(4), dp(14), dp(4), dp(14))
                val badge = FrameLayout(context).apply {
                    background = GradientDrawable().apply {
                        cornerRadius = dp(13).toFloat()
                        setColor(getColor(style.bgRes))
                    }
                    val pad = dp(style.paddingDp)
                    addView(ImageView(context).apply {
                        setImageResource(style.iconRes)
                        style.tintRes?.let { setColorFilter(getColor(it)) }
                        setPadding(pad, pad, pad, pad)
                    }, FrameLayout.LayoutParams(-1, -1))
                }
                addView(badge, dp(42), dp(42))
                addView(label(entry.title, 12f).apply {
                    setPadding(dp(2), dp(7), dp(2), 0)
                    gravity = Gravity.CENTER
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                })
                setOnClickListener { openEntry(entry) }
                setOnLongClickListener { pick(i); true }
            }
            binding.shortcuts.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
        }

        binding.recent.removeAllViews()
        if (recent.isNotEmpty()) {
            val header = LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(16), 0, dp(4))
                addView(label("最近使用", 17f, true).apply {
                    layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
                })
                addView(TextView(context).apply {
                    text = "清空"
                    textSize = 12.5f
                    setTextColor(getColor(R.color.textColorSecondary))
                    setPadding(dp(10), dp(8), dp(2), dp(8))
                    setOnClickListener {
                        MaterialAlertDialogBuilder(this@MainActivity)
                            .setMessage("清空全部最近使用记录？")
                            .setPositiveButton("清空") { _, _ -> Library.clear(this@MainActivity); refresh() }
                            .setNegativeButton("取消", null).show()
                    }
                })
            }
            binding.recent.addView(header)
            recent.take(4).forEach {
                bindRow(ItemDirectoryBinding.inflate(layoutInflater, binding.recent, true), it, canSave = false, showTag = true)
            }
        }
        list(false)
    }

    private fun label(value: String, size: Float, bold: Boolean = false) = TextView(this).apply {
        layoutParams = LinearLayout.LayoutParams(-2, -2)
        text = value
        textSize = size
        paint.isFakeBoldText = bold
        setTextColor(getColor(R.color.textColorPrimary))
    }

    private fun buildChannels() {
        val washes = listOf(R.color.tilePhoto, R.color.tileGame, R.color.tileSound, R.color.tileFilm)
        val iconBgs = listOf(R.color.accentYituBg, R.color.accentYiyouBg, R.color.accentYanyinBg, R.color.accentFenfanBg)
        val accents = listOf(R.color.accentYitu, R.color.accentYiyou, R.color.accentYanyin, R.color.accentFenfan)
        val vectors = listOf(R.drawable.ic_pillar_yitu, R.drawable.ic_pillar_yiyou, R.drawable.ic_pillar_yanyin, R.drawable.ic_pillar_fenfan)
        val cardBase = getColor(R.color.surfaceCard)
        val strokeColor = getColor(R.color.surfaceStroke)

        catalog.take(4).chunked(2).forEachIndexed { rowIndex, pair ->
            val row = LinearLayout(this)
            binding.channels.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(rowIndex * 10) })
            pair.forEachIndexed { i, item ->
                val n = rowIndex * 2 + i
                val tile = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), dp(14), dp(14), dp(14))
                    background = GradientDrawable(
                        GradientDrawable.Orientation.TL_BR,
                        intArrayOf(getColor(washes[n]), cardBase)
                    ).apply {
                        cornerRadius = dp(20).toFloat()
                        setStroke(dp(1), strokeColor)
                    }
                    isClickable = true
                    isFocusable = true

                    val topRow = LinearLayout(context).apply {
                        gravity = Gravity.CENTER_VERTICAL
                        val iconBadge = FrameLayout(context).apply {
                            background = GradientDrawable().apply {
                                cornerRadius = dp(12).toFloat()
                                setColor(getColor(iconBgs[n]))
                            }
                            val pad = dp(9)
                            addView(ImageView(context).apply {
                                setImageResource(vectors[n])
                                setColorFilter(getColor(accents[n]))
                                setPadding(pad, pad, pad, pad)
                            }, FrameLayout.LayoutParams(-1, -1))
                        }
                        addView(iconBadge, dp(38), dp(38))
                        addView(Space(context), LinearLayout.LayoutParams(0, 1, 1f))
                        addView(ImageView(context).apply {
                            setImageResource(R.drawable.ic_vec_arrow_forward)
                            setColorFilter(getColor(accents[n]))
                            alpha = 0.65f
                        }, dp(16), dp(16))
                    }
                    addView(topRow)
                    addView(label(item.title, 16.5f, true).apply {
                        setPadding(0, dp(14), 0, 0)
                    })
                    addView(label(item.detail, 12f).apply {
                        setTextColor(getColor(R.color.textColorSecondary))
                        setPadding(0, dp(3), 0, 0)
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    })
                    setOnClickListener { openEntry(item) }
                }
                row.addView(tile, LinearLayout.LayoutParams(0, -1, 1f).apply { marginStart = dp(10 * i) })
            }
        }
    }

    private fun bindProfileHeader(host: LinearLayout) {
        host.removeAllViews()

        // 1. Brand & Quick Stats Card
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

        val statsRow = LinearLayout(this).apply {
            setPadding(0, dp(14), 0, 0)
            orientation = LinearLayout.HORIZONTAL
        }
        fun statPill(value: String, caption: String, onClick: () -> Unit) {
            val pill = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    cornerRadius = dp(13).toFloat()
                    setColor(getColor(R.color.surfaceCardVariant))
                }
                setPadding(dp(8), dp(9), dp(8), dp(9))
                addView(label(value, 16f, true).apply { setTextColor(getColor(R.color.brandPrimary)) })
                addView(label(caption, 11f).apply {
                    setTextColor(getColor(R.color.textColorSecondary))
                    setPadding(0, dp(2), 0, 0)
                })
                setOnClickListener { onClick() }
            }
            statsRow.addView(pill, LinearLayout.LayoutParams(0, -2, 1f).apply {
                if (statsRow.childCount > 0) marginStart = dp(8)
            })
        }
        statPill("${library.size}", "全部收藏") { binding.nav.selectedItemId = R.id.navSave }
        statPill("${recent.size}", "最近使用") { binding.nav.selectedItemId = R.id.navHome }
        statPill("图库", "本地保存") { startActivity(Intent(this, LocalGalleryActivity::class.java)) }
        heroCard.addView(statsRow)
        host.addView(heroCard, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })

        // 2. Appearance & Cover Strip Card (Kizuna-inspired clean segmented theme & quick covers)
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

        val currentCover = prefs.getString("cover", "0") ?: "0"
        val coverScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val coverRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(12), 0, 0)
        }
        builtInCovers.forEach { (key, title, resId) ->
            val selected = currentCover == key
            val frame = FrameLayout(this).apply {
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
                    load(resId) { size(200) }
                }
                addView(img, FrameLayout.LayoutParams(-1, -1))
                addView(TextView(context).apply {
                    text = title
                    textSize = 10f
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                    background = GradientDrawable(
                        GradientDrawable.Orientation.BOTTOM_TOP,
                        intArrayOf(0xCC0A121D.toInt(), 0x000A121D)
                    )
                    setPadding(dp(4), dp(8), dp(4), dp(4))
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
        appearanceCard.addView(coverScroll)

        host.addView(appearanceCard, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
    }

    private fun customize() {
        val labels = Library.shortcuts(this, catalog).mapIndexed { i, e -> "${i + 1}    ${e.title}" }
        MaterialAlertDialogBuilder(this).setTitle("选择要替换的入口")
            .setItems(labels.toTypedArray()) { _, i -> pick(i) }
            .setNeutralButton("恢复默认") { _, _ -> Library.reset(this); refresh() }.show()
    }

    private fun pick(i: Int) {
        MaterialAlertDialogBuilder(this).setTitle("设置常用入口 ${i + 1}")
            .setItems(catalog.map { it.title }.toTypedArray()) { _, index ->
                Library.pin(this, Library.shortcuts(this, catalog), i, catalog[index])
                refresh()
            }.show()
    }

    private fun showPage() {
        val me = page == R.id.navMe
        val saved = page == R.id.navSave
        binding.home.isVisible = page == R.id.navHome
        binding.directory.isVisible = !binding.home.isVisible
        binding.searchBox.isVisible = !me
        binding.filterBar.isVisible = !me
        binding.sectionName.text = if (me) "我的" else if (saved) "收藏" else "发现"
        binding.search.hint = if (saved) "搜索收藏内容" else "搜索功能、游戏、网站"
        binding.filters.removeAllViews()
        val groups = if (saved) listOf("全部", "游戏", "图片", "语录", "书签", "频道", "离线工具", "函启")
        else listOf("全部", "频道", "离线工具", "游戏", "函启")
        groups.forEach { name ->
            binding.filters.addView(Chip(this).apply {
                text = name
                isCheckable = true
                isCheckedIconVisible = false
                isChecked = name == filter
                setOnClickListener { filter = name; list(true) }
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
                Entry("pins", "常用入口", "自定义首页的四个快捷方式", R.drawable.emoji_sparkles),
                Entry("history", "使用记录", "$history · ${recent.size} 条本地记录", R.drawable.emoji_calendar)
            ) +
                catalog.filter { it.id in listOf("gallery", "downloads", "cache", "about") } +
                Entry("license", "素材许可", "Microsoft Fluent Emoji · MIT", R.drawable.emoji_open_book)
        } else (if (page == R.id.navSave) library else catalog)
            .filter { (filter == "全部" || it.group == filter) && it.matches(q) }
        binding.infoLink.text = if (me) "v${BuildConfig.VERSION_NAME}" else "${items.size} 项"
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
            "pins" -> customize()
            "cover" -> chooseCover()
            "history" -> {
                val enabled = Library.historyEnabled(this)
                MaterialAlertDialogBuilder(this).setTitle("使用记录")
                    .setMessage("记录最近使用的 30 个功能、游戏与工具，仅保存在本机。关闭后暂停记录并隐藏历史。")
                    .setPositiveButton(if (enabled) "关闭记录" else "开启记录") { _, _ ->
                        Library.enableHistory(this, !enabled)
                        refresh()
                    }.setNeutralButton("清空记录") { _, _ ->
                        MaterialAlertDialogBuilder(this).setMessage("清空全部使用记录？不会影响存档与收藏。")
                            .setPositiveButton("清空") { _, _ -> Library.clear(this); refresh() }
                            .setNegativeButton("取消", null).show()
                    }.setNegativeButton("取消", null).show()
            }
            "license" -> MaterialAlertDialogBuilder(this).setTitle("Microsoft Fluent Emoji")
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
        b.artFrame.background = GradientDrawable().apply {
            cornerRadius = dp(13).toFloat()
            setColor(getColor(style.bgRes))
        }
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
            val pad = dp(style.paddingDp)
            b.art.setPadding(pad, pad, pad, pad)
            b.art.scaleType = ImageView.ScaleType.FIT_CENTER
            b.art.setImageResource(style.iconRes)
            if (style.tintRes != null) b.art.setColorFilter(getColor(style.tintRes)) else b.art.clearColorFilter()
        }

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
                MaterialAlertDialogBuilder(this).setTitle("移出收藏？").setMessage(item.title)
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
        if (sessionUpdateChecked || !PreferencesManager.isAutoUpdateEnabled(this)) return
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
                    activate()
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
