package org.eang.realm.ui.fenfan

import android.graphics.Typeface
import android.os.Bundle
import android.text.TextUtils
import android.view.*
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.addCallback
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import coil.load
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.eang.realm.R
import org.eang.realm.core.ui.*
import org.eang.realm.data.repository.*
import java.util.Calendar

class FenfanActivity : AppCompatActivity() {
    private val repo by lazy { FenfanRepository(cacheDir.resolve("premieres")) }
    private val prefs by lazy { getSharedPreferences("premieres", MODE_PRIVATE) }
    private val current = Season.current()
    private val today = (Calendar.getInstance().get(Calendar.DAY_OF_WEEK) + 5) % 7 + 1
    private val adapter = Shows()
    private var season = current
    private var day = today
    private var job: Job? = null
    private var schedule: Schedule? = null
    private var failed = false
    private lateinit var seasonButton: TextView
    private lateinit var search: EditText
    private lateinit var days: LinearLayout
    private lateinit var modes: LinearLayout
    private lateinit var subtitle: TextView
    private lateinit var list: RecyclerView
    private lateinit var status: TextView
    private lateinit var refresh: SwipeRefreshLayout
    private val following get() = prefs.getStringSet(season.key, emptySet()).orEmpty()
    private val labels = linkedMapOf(-1 to "整季", -2 to "在追", 1 to "周一", 2 to "周二", 3 to "周三",
        4 to "周四", 5 to "周五", 6 to "周六", 7 to "周日", 0 to "网络")

    private fun line() = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
    private fun label(value: String, size: Float, bold: Boolean = false) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(getColor(if (bold) R.color.textColorPrimary else R.color.textColorSecondary))
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }
    private fun icon(res: Int, desc: String, click: () -> Unit) = ImageButton(this).apply {
        contentDescription = desc
        setImageResource(res)
        setColorFilter(getColor(R.color.brandPrimary))
        setBackgroundResource(android.R.drawable.list_selector_background)
        setOnClickListener { click() }
        layoutParams = LinearLayout.LayoutParams(px(48), px(48))
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        SystemBarsHelper.setupEdgeToEdge(this)
        if (state != null) {
            season = Season(state.getInt("year"), state.getInt("quarter"))
            day = state.getInt("day")
        }
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        setContentView(root)
        SystemBarsHelper.applyTopBarInsets(root)
        val bar = line()
        bar.addView(icon(R.drawable.ic_vec_arrow_back, "返回") { finish() })
        bar.addView(label("新番表", 22f, true), LinearLayout.LayoutParams(0, -2, 1f))
        seasonButton = label("", 14f, true).apply {
            gravity = Gravity.CENTER
            setPadding(px(14), 0, px(14), 0)
            glassTap()
            setOnClickListener { pickSeason() }
        }
        bar.addView(seasonButton, -2, px(44))
        bar.addView(icon(R.drawable.ic_vec_refresh, "更新番表") { load(true) })
        root.addView(bar, -1, px(64))
        val entry = line().apply { background = glass(18) }
        val searchIcon = ImageView(this).apply {
            setImageResource(R.drawable.ic_vec_search)
            setColorFilter(getColor(R.color.textColorSecondary))
            setPadding(px(14), 0, 0, 0)
        }
        val clear = icon(R.drawable.ic_vec_close, "清空搜索") { search.text.clear() }
        search = EditText(this).apply {
            background = null
            textSize = 15f
            hint = "搜本季片名、题材、声优"
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setPadding(px(10), 0, 0, 0)
            setText(state?.getString("query").orEmpty())
            clear.isVisible = text.isNotEmpty()
            doAfterTextChanged {
                clear.isVisible = !it.isNullOrEmpty()
                render()
            }
            setOnEditorActionListener { _, _, _ ->
                getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(windowToken, 0)
                clearFocus()
                true
            }
        }
        entry.addView(searchIcon, px(34), px(20))
        entry.addView(search, LinearLayout.LayoutParams(0, px(48), 1f))
        entry.addView(clear)
        root.addView(entry, LinearLayout.LayoutParams(-1, -2).apply { setMargins(px(16), px(4), px(16), px(10)) })
        days = line().apply { setPadding(px(12), 0, px(12), 0) }
        modes = line().apply { background = glass(24, true); setPadding(px(4), px(4), px(4), px(4)) }
        root.addView(days, -1, px(46))
        fun choice(parent: LinearLayout, key: Int, name: String) {
            val tab = label(name, if (parent === modes) 14f else 13f, true).apply {
                gravity = Gravity.CENTER
                tag = key
                isFocusable = true
                maxLines = 1
                setOnClickListener {
                    day = if (key == -3) today else key
                    getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(windowToken, 0)
                    search.clearFocus()
                    if (search.text.isNotEmpty()) search.text.clear() else render()
                    list.revealSoftly()
                }
            }
            parent.addView(tab, LinearLayout.LayoutParams(0, -1, 1f).apply {
                marginStart = px(2)
                marginEnd = px(2)
            })
        }
        for (index in 1..7) choice(days, index, if (index == today && season == current) "今天" else labels.getValue(index))
        choice(modes, -3, "本周")
        choice(modes, -1, "整季")
        choice(modes, -2, "在追")
        choice(modes, 0, "网络")
        subtitle = label("", 12.5f).apply { setPadding(px(20), px(12), px(18), px(10)) }
        root.addView(subtitle)
        list = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@FenfanActivity)
            adapter = this@FenfanActivity.adapter
            setPadding(px(16), 0, px(16), px(12))
            clipToPadding = false
        }
        refresh = SwipeRefreshLayout(this).apply {
            addView(list)
            setColorSchemeColors(getColor(R.color.brandPrimary))
            setOnRefreshListener { load(true) }
        }
        status = label("", 15f).apply {
            gravity = Gravity.CENTER
            setLineSpacing(px(6).toFloat(), 1f)
            setOnClickListener {
                if (failed) load(true) else {
                    day = -1
                    search.text.clear()
                    render()
                }
            }
        }
        val frame = FrameLayout(this).apply { addView(refresh); addView(status) }
        root.addView(frame, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(modes, LinearLayout.LayoutParams(-1, px(54)).apply {
            setMargins(px(16), px(5), px(16), px(8))
        })
        SystemBarsHelper.applyBottomInsetsMargin(modes)
        onBackPressedDispatcher.addCallback(this) {
            if (search.text.isNotEmpty()) {
                search.text.clear()
                search.clearFocus()
            } else finish()
        }
        load(false, state?.getInt("position") ?: 0)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("year", season.year)
        outState.putInt("quarter", season.quarter)
        outState.putInt("day", day)
        outState.putString("query", search.text.toString())
        outState.putInt("position", (list.layoutManager as LinearLayoutManager).findFirstVisibleItemPosition().coerceAtLeast(0))
    }

    private fun pickSeason() {
        val dialog = GlassSheet(this)
        val options = (1 downTo -11).map { current.shift(it) }.groupBy { it.year }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(18), px(20), px(18), px(26))
        }
        column.addView(label("选择季度", 20f, true))
        options.forEach { (year, quarters) ->
            column.addView(label("$year 年", 14f, true).apply { setPadding(px(4), px(16), 0, px(6)) })
            val row = line()
            column.addView(row, -1, px(56))
            for (q in 0..3) {
                val option = quarters.firstOrNull { it.quarter == q }
                val choice = label("${1 + q * 3} 月", 14f, true).apply {
                    gravity = Gravity.CENTER
                    if (option == null) visibility = View.INVISIBLE
                    else {
                        if (option == current) append("\n当季")
                        if (option == current.shift(1)) append("\n下季")
                        glassTap(16)
                        isSelected = season == option
                        if (isSelected) {
                            background = glass(16).apply { setColor(getColor(R.color.brandPrimary)) }
                            setTextColor(getColor(R.color.brandOnPrimary))
                        }
                        setOnClickListener {
                            dialog.dismiss()
                            if (season != option) {
                                season = option
                                schedule = null
                                day = if (season == current) today else -1
                                search.text.clear()
                                load(false)
                            }
                        }
                    }
                }
                row.addView(choice, LinearLayout.LayoutParams(0, -1, 1f).apply {
                    marginStart = px(3); marginEnd = px(3)
                })
            }
        }
        dialog.setContentView(androidx.core.widget.NestedScrollView(this).apply { addView(column) })
        dialog.show()
    }

    private fun load(force: Boolean, position: Int = 0) {
        job?.cancel()
        failed = false
        seasonButton.text = "${season.label}  ▾"
        refresh.isRefreshing = true
        render(false)
        job = lifecycleScope.launch {
            try {
                schedule = repo.load(season, force)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                failed = true
            }
            refresh.isRefreshing = false
            render(!force)
            if (position > 0) list.scrollToPosition(position)
            list.revealSoftly()
        }
    }

    private fun render(reset: Boolean = true) {
        val query = search.text.toString().trim()
        val selected = if (query.isBlank()) day else -1
        val weekly = selected in 1..7
        days.isVisible = weekly
        for (parent in listOf(days, modes)) {
            for (i in 0 until parent.childCount) {
                val chip = parent.getChildAt(i) as TextView
                val key = chip.tag as Int
                if (parent === days) {
                    chip.text = if (key == today && season == current) "今天" else labels[key]
                } else if (key == -3) {
                    chip.text = if (season == current) "本周" else "按周"
                }
                chip.isSelected = key == selected || (key == -3 && weekly)
                val chipRadius = if (parent === modes) 20 else 18
                chip.background = if (chip.isSelected) glass(chipRadius).apply { setColor(getColor(R.color.brandPrimary)) }
                    else if (parent === days) glass(18) else null
                chip.setTextColor(getColor(if (chip.isSelected) R.color.brandOnPrimary else R.color.textColorPrimary))
            }
        }
        val stars = following
        adapter.items = schedule?.entries.orEmpty().filter {
            when (selected) {
                -1 -> it.matches(query)
                -2 -> it.signature in stars
                else -> it.day == selected
            }
        }
        adapter.notifyDataSetChanged()
        if (reset) list.scrollToPosition(0)
        val source = when {
            schedule?.stale == true || failed -> "离线"
            schedule?.cached == true -> "已缓存"
            else -> ""
        }
        subtitle.text = listOf("长门番堂", source, if (schedule == null) "" else "${adapter.itemCount} 部", if (selected == today && season == current) "今天 · ${labels[today]}" else "")
            .filter(String::isNotBlank).joinToString("  ·  ")
        status.isVisible = adapter.itemCount == 0
        status.text = when {
            failed && season == current.shift(1) -> "下季番表暂不可用\n点击重试，或切换季度"
            failed -> "未能获取这一季的番表\n点击重试"
            schedule == null -> "正在整理本季番表…"
            query.isNotBlank() -> "没有找到相关作品\n查看整季"
            day == -2 -> "本季还没有标记在追的作品\n浏览整季"
            else -> "这一天暂无排期\n查看整季"
        }
    }

    private fun detail(item: Premiere) {
        val dialog = GlassSheet(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(22), px(14), px(22), px(28))
        }
        content.addView(View(this).apply {
            background = glass(2).apply { setColor(getColor(R.color.textColorSecondary)) }
            alpha = .35f
        }, LinearLayout.LayoutParams(px(34), px(4)).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = px(18) })
        val hero = line()
        hero.addView(ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = glass(18)
            clipToOutline = true
            load(item.image) { error(R.drawable.poster_waiting) }
        }, px(92), px(132))
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(16), 0, 0, 0)
            addView(label(item.title, 19f, true).apply { setTextIsSelectable(true) })
            if (item.original.isNotBlank()) addView(label(item.original, 13f).apply { setPadding(0, px(4), 0, px(6)) })
            addView(label(item.genre.replace("/", " · "), 13f))
        }
        hero.addView(column, LinearLayout.LayoutParams(0, -2, 1f))
        content.addView(hero)
        val scheduleLine = listOf(item.weekday, item.time, item.episode).filter(String::isNotBlank).joinToString("  ·  ")
        content.addView(label(scheduleLine, 16f, true).apply {
            setTextColor(getColor(R.color.brandPrimary))
            setPadding(0, px(16), 0, px(5))
        })
        if (item.debut.isNotBlank()) content.addView(label("首播  ·  ${item.debut}", 14f))
        fun section(name: String, text: String) {
            if (text.isBlank()) return
            content.addView(label(name, 15f, true).apply { setPadding(0, px(18), 0, px(5)) })
            content.addView(label(text, 14f).apply {
                setTextIsSelectable(true)
                setLineSpacing(px(4).toFloat(), 1.12f)
            })
        }
        section("制作", item.staff)
        section("声优", item.cast)
        content.addView(label("长门番堂  ·  时间按原表标注", 12f).apply { setPadding(0, px(14), 0, px(14)) })
        content.addView(label(if (item.signature in following) "取消追番" else "加入在追", 15f, true).apply {
            gravity = Gravity.CENTER
            background = glass(18).apply { setColor(getColor(R.color.brandPrimary)) }
            setTextColor(getColor(R.color.brandOnPrimary))
            setOnClickListener { toggle(item); dialog.dismiss() }
        }, -1, px(50))
        dialog.setContentView(androidx.core.widget.NestedScrollView(this).apply { addView(content) })
        dialog.show()
    }

    private fun toggle(item: Premiere) {
        val set = following.toMutableSet()
        if (!set.add(item.signature)) set.remove(item.signature)
        prefs.edit().putStringSet(season.key, set).apply()
        render(false)
    }

    private inner class Row(val host: LinearLayout) : RecyclerView.ViewHolder(host) {
        val image = ImageView(this@FenfanActivity).apply {
            background = glass(14)
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
        }
        val title = label("", 16f, true).apply {
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
        }
        val slot = label("", 13f, true).apply { setTextColor(getColor(R.color.brandPrimary)) }
        val tagLine = label("", 12f)
        val mark = icon(R.drawable.ic_vec_bookmark_border, "加入在追") {
            itemsAt(bindingAdapterPosition)?.let { toggle(it) }
        }
        private fun itemsAt(position: Int) = this@FenfanActivity.adapter.items.getOrNull(position)
        init {
            host.setPadding(px(10), px(10), px(4), px(10))
            host.glassTap()
            host.addView(image, px(78), px(106))
            val copy = LinearLayout(this@FenfanActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(px(12), 0, 0, 0)
                addView(slot)
                title.setPadding(0, px(6), 0, px(6))
                addView(title)
                addView(tagLine)
            }
            host.addView(copy, LinearLayout.LayoutParams(0, -2, 1f))
            host.addView(mark)
            host.setOnClickListener { itemsAt(bindingAdapterPosition)?.let { detail(it) } }
        }
        fun bind(item: Premiere) {
            title.text = item.title
            slot.text = listOf(item.weekday, item.time, item.episode).filter(String::isNotBlank).joinToString("  ·  ")
            tagLine.text = item.genre.ifBlank { item.debut }.replace("/", "  /  ")
            tagLine.isVisible = tagLine.text.isNotBlank()
            image.load(item.image) { placeholder(R.drawable.poster_waiting); error(R.drawable.poster_waiting) }
            val saved = item.signature in following
            mark.setImageResource(if (saved) R.drawable.ic_vec_bookmark else R.drawable.ic_vec_bookmark_border)
            mark.contentDescription = (if (saved) "取消追番 " else "加入在追 ") + item.title
        }
    }

    private inner class Shows : RecyclerView.Adapter<Row>() {
        var items = emptyList<Premiere>()
        override fun getItemCount() = items.size
        override fun onCreateViewHolder(parent: ViewGroup, type: Int) = Row(line().apply {
            layoutParams = RecyclerView.LayoutParams(-1, -2).apply { bottomMargin = px(10) }
        })
        override fun onBindViewHolder(holder: Row, position: Int) = holder.bind(items[position])
    }
}
