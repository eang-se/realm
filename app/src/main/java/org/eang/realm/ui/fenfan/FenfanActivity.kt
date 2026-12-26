package org.eang.realm.ui.fenfan

import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import coil.load
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import org.eang.realm.R
import org.eang.realm.core.ui.SystemBarsHelper
import org.eang.realm.data.model.AnimeCard
import org.eang.realm.data.repository.AgeHomeData
import org.eang.realm.data.repository.FenfanRepository
import org.eang.realm.ui.browser.BrowserActivity
import java.util.Calendar

/**
 * Native AGE Anime client (replaces simple WebView shell):
 * - Native search bar
 * - Native Mon..Sun weekly broadcast schedule
 * - Native 3-column anime poster grid -> AnimeDetailActivity -> AnimePlayerActivity
 */
class FenfanActivity : AppCompatActivity() {

    private val repo = FenfanRepository()
    private var ageBaseUrl = FenfanRepository.DEFAULT_AGE_URL
    private var homeData: AgeHomeData? = null
    private var selectedDay = currentWeekday1To7()
    private var isSearchMode = false

    private lateinit var etSearch: EditText
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var weekStrip: HorizontalScrollView
    private lateinit var weekChipGroup: ChipGroup
    private lateinit var weekListContainer: LinearLayout
    private lateinit var tvSectionHeader: TextView
    private lateinit var rvAnime: RecyclerView
    private lateinit var progress: ProgressBar
    private lateinit var tvEmpty: TextView
    private lateinit var adapter: AnimePosterAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBarsHelper.setupEdgeToEdge(this)

        val dp = resources.displayMetrics.density
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ContextCompat.getColor(this@FenfanActivity, R.color.surfacePage))
        }

        val appBar = AppBarLayout(this).apply {
            setBackgroundColor(ContextCompat.getColor(this@FenfanActivity, R.color.surfaceCard))
            elevation = 0f
        }
        val toolbar = MaterialToolbar(this).apply {
            title = "纷繁 · AGE 番剧"
            setTitleTextColor(ContextCompat.getColor(this@FenfanActivity, R.color.textColorPrimary))
            setNavigationIcon(R.drawable.ic_vec_arrow_back)
            setNavigationIconTint(ContextCompat.getColor(this@FenfanActivity, R.color.textColorPrimary))
            setNavigationOnClickListener { finish() }
        }
        setSupportActionBar(toolbar)
        appBar.addView(toolbar)

        // Native Search Row
        val searchWrap = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((14 * dp).toInt(), (4 * dp).toInt(), (14 * dp).toInt(), (10 * dp).toInt())
        }
        etSearch = EditText(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, (42 * dp).toInt(), 1f)
            hint = "搜索番剧名称（如 进击的巨人、孤独摇滚）…"
            textSize = 13.5f
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setTextColor(ContextCompat.getColor(this@FenfanActivity, R.color.textColorPrimary))
            setHintTextColor(ContextCompat.getColor(this@FenfanActivity, R.color.textColorSecondary))
            setPadding((14 * dp).toInt(), 0, (14 * dp).toInt(), 0)
            background = GradientDrawable().apply {
                cornerRadius = 14 * dp
                setColor(ContextCompat.getColor(this@FenfanActivity, R.color.surfaceCardVariant))
            }
            setOnEditorActionListener { _, actionId, event ->
                if (actionId == EditorInfo.IME_ACTION_SEARCH || event?.keyCode == KeyEvent.KEYCODE_ENTER) {
                    runSearch(text.toString())
                    true
                } else false
            }
        }
        val btnSearch = TextView(this).apply {
            text = "搜索"
            textSize = 13.5f
            paint.isFakeBoldText = true
            setTextColor(ContextCompat.getColor(this@FenfanActivity, R.color.brandPrimary))
            setPadding((12 * dp).toInt(), (8 * dp).toInt(), (4 * dp).toInt(), (8 * dp).toInt())
            setOnClickListener { runSearch(etSearch.text.toString()) }
        }
        searchWrap.addView(etSearch)
        searchWrap.addView(btnSearch)
        appBar.addView(searchWrap)
        root.addView(appBar)

        swipeRefresh = SwipeRefreshLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            setColorSchemeResources(R.color.accentFenfan)
            setOnRefreshListener {
                if (isSearchMode) runSearch(etSearch.text.toString()) else loadHome()
            }
        }

        val scrollContent = androidx.core.widget.NestedScrollView(this).apply {
            isFillViewport = true
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((14 * dp).toInt(), (10 * dp).toInt(), (14 * dp).toInt(), (24 * dp).toInt())
        }

        // Weekly Broadcast Tabs
        weekStrip = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        weekChipGroup = ChipGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
            isSingleLine = true
        }
        val dayLabels = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
        dayLabels.forEachIndexed { i, label ->
            val day = i + 1
            val chip = Chip(this).apply {
                id = View.generateViewId()
                text = label
                isCheckable = true
                isCheckedIconVisible = false
                isChecked = day == selectedDay
                setOnClickListener {
                    selectedDay = day
                    renderWeeklyDay()
                }
            }
            weekChipGroup.addView(chip)
        }
        weekStrip.addView(weekChipGroup)
        body.addView(weekStrip)

        val weekCard = MaterialCardView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (6 * dp).toInt()
                bottomMargin = (14 * dp).toInt()
            }
            radius = 18 * dp
            cardElevation = 0f
            setCardBackgroundColor(ContextCompat.getColor(this@FenfanActivity, R.color.surfaceCard))
            strokeColor = ContextCompat.getColor(this@FenfanActivity, R.color.surfaceStroke)
            strokeWidth = (1 * dp).toInt()
        }
        weekListContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = (12 * dp).toInt()
            setPadding(p, (6 * dp).toInt(), p, (6 * dp).toInt())
        }
        weekCard.addView(weekListContainer)
        body.addView(weekCard)

        // Section Header (Recent / Search Results)
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((2 * dp).toInt(), (2 * dp).toInt(), (2 * dp).toInt(), (8 * dp).toInt())
        }
        tvSectionHeader = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            text = "最新更新"
            textSize = 15f
            paint.isFakeBoldText = true
            setTextColor(ContextCompat.getColor(this@FenfanActivity, R.color.textColorPrimary))
        }
        val tvReset = TextView(this).apply {
            text = "回到首页"
            textSize = 12.5f
            setTextColor(ContextCompat.getColor(this@FenfanActivity, R.color.brandPrimary))
            setOnClickListener {
                etSearch.text.clear()
                isSearchMode = false
                weekStrip.visibility = View.VISIBLE
                weekCard.visibility = View.VISIBLE
                tvSectionHeader.text = "最新更新"
                homeData?.let { adapter.submit(it.recentAnime) } ?: loadHome()
            }
        }
        headerRow.addView(tvSectionHeader)
        headerRow.addView(tvReset)
        body.addView(headerRow)

        progress = ProgressBar(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = (24 * dp).toInt()
            }
        }
        body.addView(progress)

        tvEmpty = TextView(this).apply {
            gravity = Gravity.CENTER
            textSize = 13.5f
            setTextColor(ContextCompat.getColor(this@FenfanActivity, R.color.textColorSecondary))
            setPadding(0, (24 * dp).toInt(), 0, (24 * dp).toInt())
            visibility = View.GONE
        }
        body.addView(tvEmpty)

        rvAnime = RecyclerView(this).apply {
            isNestedScrollingEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        adapter = AnimePosterAdapter { card ->
            AnimeDetailActivity.open(this, card.id, card.title, card.coverUrl, ageBaseUrl)
        }
        rvAnime.layoutManager = GridLayoutManager(this, 3)
        rvAnime.adapter = adapter
        body.addView(rvAnime)

        scrollContent.addView(body)
        swipeRefresh.addView(scrollContent)
        root.addView(swipeRefresh)
        setContentView(root)

        SystemBarsHelper.applyTopBarInsets(appBar)
        SystemBarsHelper.applyBottomInsetsPadding(body)

        loadHome()
    }

    private fun loadHome() {
        progress.visibility = View.VISIBLE
        tvEmpty.visibility = View.GONE
        lifecycleScope.launch {
            val notice = repo.fetchNotice()
            ageBaseUrl = notice.ageMainUrl
            if (notice.announcement.isNotBlank()) {
                Toast.makeText(this@FenfanActivity, notice.announcement, Toast.LENGTH_SHORT).show()
            }
            runCatching { repo.fetchHome(ageBaseUrl) }
                .onSuccess { data ->
                    homeData = data
                    progress.visibility = View.GONE
                    swipeRefresh.isRefreshing = false
                    renderWeeklyDay()
                    adapter.submit(data.recentAnime)
                    tvEmpty.visibility = if (data.recentAnime.isEmpty()) View.VISIBLE else View.GONE
                    tvEmpty.text = "暂未解析到番剧列表，可点击右上角切换网页模式"
                }
                .onFailure { err ->
                    progress.visibility = View.GONE
                    swipeRefresh.isRefreshing = false
                    tvEmpty.visibility = View.VISIBLE
                    tvEmpty.text = "AGE 动漫连接失败：${err.message}\n可下拉重试或从右上角打开网页版"
                }
        }
    }

    private fun runSearch(rawQuery: String) {
        val q = rawQuery.trim()
        if (q.isEmpty()) {
            isSearchMode = false
            tvSectionHeader.text = "最新更新"
            homeData?.let { adapter.submit(it.recentAnime) }
            return
        }
        isSearchMode = true
        tvSectionHeader.text = "搜索结果：$q"
        progress.visibility = View.VISIBLE
        tvEmpty.visibility = View.GONE
        lifecycleScope.launch {
            runCatching { repo.searchAnime(q, ageBaseUrl) }
                .onSuccess { list ->
                    progress.visibility = View.GONE
                    swipeRefresh.isRefreshing = false
                    adapter.submit(list)
                    tvEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
                    tvEmpty.text = "未找到「$q」相关番剧"
                }
                .onFailure { err ->
                    progress.visibility = View.GONE
                    swipeRefresh.isRefreshing = false
                    tvEmpty.visibility = View.VISIBLE
                    tvEmpty.text = "搜索失败：${err.message}"
                }
        }
    }

    private fun renderWeeklyDay() {
        weekListContainer.removeAllViews()
        val list = homeData?.weeklySchedule?.get(selectedDay).orEmpty()
        val dp = resources.displayMetrics.density
        if (list.isEmpty()) {
            weekListContainer.addView(TextView(this).apply {
                text = "当日暂无新番放送"
                textSize = 12.5f
                setTextColor(ContextCompat.getColor(this@FenfanActivity, R.color.textColorSecondary))
                setPadding(0, (8 * dp).toInt(), 0, (8 * dp).toInt())
            })
            return
        }
        list.take(8).forEachIndexed { idx, item ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding((4 * dp).toInt(), (8 * dp).toInt(), (4 * dp).toInt(), (8 * dp).toInt())
                setOnClickListener {
                    AnimeDetailActivity.open(this@FenfanActivity, item.id, item.title, item.coverUrl, ageBaseUrl)
                }
            }
            val tvName = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                text = item.title
                textSize = 13.5f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTextColor(ContextCompat.getColor(this@FenfanActivity, R.color.textColorPrimary))
            }
            val tvEp = TextView(this).apply {
                text = item.badge
                textSize = 11.5f
                setTextColor(ContextCompat.getColor(this@FenfanActivity, R.color.accentFenfan))
                setPadding((8 * dp).toInt(), 0, 0, 0)
            }
            row.addView(tvName)
            row.addView(tvEp)
            weekListContainer.addView(row)
            if (idx < minOf(7, list.lastIndex)) {
                weekListContainer.addView(View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (1 * dp).toInt())
                    setBackgroundColor(ContextCompat.getColor(this@FenfanActivity, R.color.dividerColor))
                })
            }
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menu.add(0, 801, 0, "网页模式与站点").setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == 801) {
            val sites = repo.getQuickSites(ageBaseUrl)
            MaterialAlertDialogBuilder(this)
                .setTitle("延伸动漫站点")
                .setItems(sites.map { "${it.title} · ${it.subtitle}" }.toTypedArray()) { _, which ->
                    val s = sites[which]
                    BrowserActivity.open(this, s.url, s.title)
                }
                .show()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private fun currentWeekday1To7(): Int {
        return when (Calendar.getInstance().get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            Calendar.SATURDAY -> 6
            else -> 7
        }
    }

    private class AnimePosterAdapter(
        private val onClick: (AnimeCard) -> Unit
    ) : RecyclerView.Adapter<AnimePosterAdapter.Holder>() {

        private var items: List<AnimeCard> = emptyList()

        fun submit(list: List<AnimeCard>) {
            items = list
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val ctx = parent.context
            val dp = ctx.resources.displayMetrics.density
            val card = MaterialCardView(ctx).apply {
                layoutParams = ViewGroup.MarginLayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    val m = (4 * dp).toInt()
                    setMargins(m, m, m, (8 * dp).toInt())
                }
                radius = 14 * dp
                cardElevation = 0f
                setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.surfaceCard))
                strokeColor = ContextCompat.getColor(ctx, R.color.surfaceStroke)
                strokeWidth = (1 * dp).toInt()
            }
            val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
            val coverWrap = FrameLayout(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    (144 * dp).toInt()
                )
            }
            val iv = ImageView(ctx).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
                scaleType = ImageView.ScaleType.CENTER_CROP
                setBackgroundColor(ContextCompat.getColor(ctx, R.color.imagePlaceholder))
            }
            val tvBadge = TextView(ctx).apply {
                textSize = 10f
                setTextColor(0xFFFFFFFF.toInt())
                setPadding((6 * dp).toInt(), (2 * dp).toInt(), (6 * dp).toInt(), (2 * dp).toInt())
                background = GradientDrawable().apply {
                    cornerRadius = 8 * dp
                    setColor(0xB3000000.toInt())
                }
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM or Gravity.END
                ).apply {
                    marginEnd = (6 * dp).toInt()
                    bottomMargin = (6 * dp).toInt()
                }
            }
            coverWrap.addView(iv)
            coverWrap.addView(tvBadge)

            val tvTitle = TextView(ctx).apply {
                textSize = 12.5f
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTextColor(ContextCompat.getColor(ctx, R.color.textColorPrimary))
                val p = (8 * dp).toInt()
                setPadding(p, (6 * dp).toInt(), p, (8 * dp).toInt())
            }
            col.addView(coverWrap)
            col.addView(tvTitle)
            card.addView(col)
            return Holder(card, iv, tvBadge, tvTitle)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val item = items[position]
            holder.tvTitle.text = item.title
            if (item.badge.isNotBlank()) {
                holder.tvBadge.visibility = View.VISIBLE
                holder.tvBadge.text = item.badge
            } else {
                holder.tvBadge.visibility = View.GONE
            }
            if (item.coverUrl.isNotBlank()) {
                holder.iv.load(item.coverUrl) { crossfade(180) }
            } else {
                holder.iv.setImageDrawable(null)
            }
            holder.itemView.setOnClickListener { onClick(item) }
        }

        override fun getItemCount(): Int = items.size

        class Holder(
            v: View,
            val iv: ImageView,
            val tvBadge: TextView,
            val tvTitle: TextView
        ) : RecyclerView.ViewHolder(v)
    }
}
