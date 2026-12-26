package org.eang.realm.ui.fenfan

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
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
import coil.load
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import kotlinx.coroutines.launch
import org.eang.realm.R
import org.eang.realm.core.ui.SystemBarsHelper
import org.eang.realm.data.model.AnimeDetail
import org.eang.realm.data.model.AnimeEpisode
import org.eang.realm.data.repository.FenfanRepository
import org.eang.realm.ui.browser.BrowserActivity

class AnimeDetailActivity : AppCompatActivity() {

    private val repo = FenfanRepository()
    private var animeId = ""
    private var baseUrl = FenfanRepository.DEFAULT_AGE_URL
    private var detail: AnimeDetail? = null
    private var selectedLineIndex = 0

    private lateinit var ivCover: ImageView
    private lateinit var tvTitle: TextView
    private lateinit var tvMeta: TextView
    private lateinit var tvDesc: TextView
    private lateinit var lineChipGroup: ChipGroup
    private lateinit var rvEpisodes: RecyclerView
    private lateinit var progress: ProgressBar
    private lateinit var episodeAdapter: EpisodeAdapter

    companion object {
        private const val EXTRA_ID = "anime_id"
        private const val EXTRA_TITLE = "anime_title"
        private const val EXTRA_COVER = "anime_cover"
        private const val EXTRA_BASE = "age_base"

        fun open(context: Context, id: String, title: String, cover: String, baseUrl: String) {
            val intent = Intent(context, AnimeDetailActivity::class.java).apply {
                putExtra(EXTRA_ID, id)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_COVER, cover)
                putExtra(EXTRA_BASE, baseUrl)
            }
            context.startActivity(intent)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBarsHelper.setupEdgeToEdge(this)

        animeId = intent.getStringExtra(EXTRA_ID).orEmpty()
        val initTitle = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val initCover = intent.getStringExtra(EXTRA_COVER).orEmpty()
        baseUrl = intent.getStringExtra(EXTRA_BASE).orEmpty().ifBlank { FenfanRepository.DEFAULT_AGE_URL }

        val dp = resources.displayMetrics.density
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ContextCompat.getColor(this@AnimeDetailActivity, R.color.surfacePage))
        }

        val appBar = AppBarLayout(this).apply {
            setBackgroundColor(ContextCompat.getColor(this@AnimeDetailActivity, R.color.surfaceCard))
            elevation = 0f
        }
        val toolbar = MaterialToolbar(this).apply {
            title = initTitle.ifBlank { "番剧详情" }
            setTitleTextColor(ContextCompat.getColor(this@AnimeDetailActivity, R.color.textColorPrimary))
            setNavigationIcon(R.drawable.ic_vec_arrow_back)
            setNavigationIconTint(ContextCompat.getColor(this@AnimeDetailActivity, R.color.textColorPrimary))
            setNavigationOnClickListener { finish() }
        }
        appBar.addView(toolbar)
        root.addView(appBar)

        val scroll = androidx.core.widget.NestedScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = (16 * dp).toInt()
            setPadding(p, p, p, (28 * dp).toInt())
        }

        // Top info card
        val infoCard = MaterialCardView(this).apply {
            radius = 20 * dp
            cardElevation = 0f
            setCardBackgroundColor(ContextCompat.getColor(this@AnimeDetailActivity, R.color.surfaceCard))
            strokeColor = ContextCompat.getColor(this@AnimeDetailActivity, R.color.surfaceStroke)
            strokeWidth = (1 * dp).toInt()
        }
        val infoRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            val p = (14 * dp).toInt()
            setPadding(p, p, p, p)
        }
        val coverCard = MaterialCardView(this).apply {
            layoutParams = LinearLayout.LayoutParams((104 * dp).toInt(), (144 * dp).toInt())
            radius = 12 * dp
            cardElevation = 0f
        }
        ivCover = ImageView(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            scaleType = ImageView.ScaleType.CENTER_CROP
            setBackgroundColor(ContextCompat.getColor(this@AnimeDetailActivity, R.color.imagePlaceholder))
            if (initCover.isNotBlank()) load(initCover) { crossfade(160) }
        }
        coverCard.addView(ivCover)

        val rightCol = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = (14 * dp).toInt()
            }
            orientation = LinearLayout.VERTICAL
        }
        tvTitle = TextView(this).apply {
            text = initTitle.ifBlank { "加载中…" }
            textSize = 17f
            paint.isFakeBoldText = true
            setTextColor(ContextCompat.getColor(this@AnimeDetailActivity, R.color.textColorPrimary))
        }
        tvMeta = TextView(this).apply {
            text = "正在获取番剧信息…"
            textSize = 12f
            setLineSpacing(0f, 1.35f)
            setTextColor(ContextCompat.getColor(this@AnimeDetailActivity, R.color.textColorSecondary))
            setPadding(0, (8 * dp).toInt(), 0, 0)
        }
        rightCol.addView(tvTitle)
        rightCol.addView(tvMeta)
        infoRow.addView(coverCard)
        infoRow.addView(rightCol)
        infoCard.addView(infoRow)
        body.addView(infoCard)

        // Synopsis card
        val descCard = MaterialCardView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * dp).toInt() }
            radius = 18 * dp
            cardElevation = 0f
            setCardBackgroundColor(ContextCompat.getColor(this@AnimeDetailActivity, R.color.surfaceCard))
            strokeColor = ContextCompat.getColor(this@AnimeDetailActivity, R.color.surfaceStroke)
            strokeWidth = (1 * dp).toInt()
        }
        val descCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = (14 * dp).toInt()
            setPadding(p, p, p, p)
        }
        descCol.addView(TextView(this).apply {
            text = "剧情简介"
            textSize = 14f
            paint.isFakeBoldText = true
            setTextColor(ContextCompat.getColor(this@AnimeDetailActivity, R.color.textColorPrimary))
        })
        tvDesc = TextView(this).apply {
            text = "加载中…"
            textSize = 13f
            setLineSpacing(0f, 1.45f)
            setTextColor(ContextCompat.getColor(this@AnimeDetailActivity, R.color.textColorSecondary))
            setPadding(0, (6 * dp).toInt(), 0, 0)
        }
        descCol.addView(tvDesc)
        descCard.addView(descCol)
        body.addView(descCard)

        // Play lines + Episode Grid
        val lineHeader = TextView(this).apply {
            text = "选择播放线路与剧集"
            textSize = 14.5f
            paint.isFakeBoldText = true
            setTextColor(ContextCompat.getColor(this@AnimeDetailActivity, R.color.textColorPrimary))
            setPadding((2 * dp).toInt(), (16 * dp).toInt(), 0, (6 * dp).toInt())
        }
        body.addView(lineHeader)

        val lineScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        lineChipGroup = ChipGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
            isSingleLine = true
        }
        lineScroll.addView(lineChipGroup)
        body.addView(lineScroll)

        progress = ProgressBar(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = (20 * dp).toInt()
            }
        }
        body.addView(progress)

        rvEpisodes = RecyclerView(this).apply {
            isNestedScrollingEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * dp).toInt() }
        }
        episodeAdapter = EpisodeAdapter { epIndex -> launchEpisode(epIndex) }
        rvEpisodes.layoutManager = GridLayoutManager(this, 4)
        rvEpisodes.adapter = episodeAdapter
        body.addView(rvEpisodes)

        val btnWebFallback = MaterialButton(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (46 * dp).toInt()
            ).apply { topMargin = (18 * dp).toInt() }
            text = "在网页浏览器中查看原详情页"
            backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(this@AnimeDetailActivity, R.color.brandPrimaryContainer)
            )
            setTextColor(ContextCompat.getColor(this@AnimeDetailActivity, R.color.brandOnPrimaryContainer))
            elevation = 0f
            stateListAnimator = null
            cornerRadius = (14 * dp).toInt()
            setOnClickListener {
                BrowserActivity.open(this@AnimeDetailActivity, "$baseUrl/detail/$animeId", tvTitle.text.toString())
            }
        }
        body.addView(btnWebFallback)

        scroll.addView(body)
        root.addView(scroll)
        setContentView(root)
        SystemBarsHelper.applyTopBarInsets(appBar)
        SystemBarsHelper.applyBottomInsetsPadding(body)

        loadDetail()
    }

    private fun loadDetail() {
        lifecycleScope.launch {
            runCatching { repo.fetchAnimeDetail(animeId, baseUrl) }
                .onSuccess { d ->
                    detail = d
                    progress.visibility = View.GONE
                    tvTitle.text = d.title
                    if (d.coverUrl.isNotBlank()) ivCover.load(d.coverUrl) { crossfade(180) }
                    tvMeta.text = d.metaLines.take(5).joinToString("\n").ifBlank { "AGE 动漫番剧" }
                    tvDesc.text = d.description
                    renderLines(d)
                }
                .onFailure { err ->
                    progress.visibility = View.GONE
                    tvMeta.text = "加载失败：${err.message}"
                    Toast.makeText(this@AnimeDetailActivity, "详情加载失败，可使用下方网页模式", Toast.LENGTH_SHORT).show()
                }
        }
    }

    private fun renderLines(d: AnimeDetail) {
        lineChipGroup.removeAllViews()
        if (d.playLines.isEmpty()) {
            episodeAdapter.submit(emptyList())
            return
        }
        d.playLines.forEachIndexed { idx, line ->
            val chip = Chip(this).apply {
                id = View.generateViewId()
                text = "${line.name} (${line.episodes.size})"
                isCheckable = true
                isCheckedIconVisible = false
                isChecked = idx == selectedLineIndex
                setOnClickListener {
                    selectedLineIndex = idx
                    episodeAdapter.submit(line.episodes)
                }
            }
            lineChipGroup.addView(chip)
        }
        selectedLineIndex = 0
        episodeAdapter.submit(d.playLines[0].episodes)
    }

    private fun launchEpisode(index: Int) {
        val d = detail ?: return
        val line = d.playLines.getOrNull(selectedLineIndex) ?: return
        if (index !in line.episodes.indices) return
        AnimePlayerActivity.open(
            context = this,
            animeTitle = d.title,
            lineName = line.name,
            episodeTitles = ArrayList(line.episodes.map { it.title }),
            episodePaths = ArrayList(line.episodes.map { it.playPath }),
            currentIndex = index,
            baseUrl = baseUrl
        )
    }

    private class EpisodeAdapter(
        private val onClick: (Int) -> Unit
    ) : RecyclerView.Adapter<EpisodeAdapter.Holder>() {

        private var items: List<AnimeEpisode> = emptyList()

        fun submit(list: List<AnimeEpisode>) {
            items = list
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val ctx = parent.context
            val dp = ctx.resources.displayMetrics.density
            val card = MaterialCardView(ctx).apply {
                layoutParams = ViewGroup.MarginLayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    (42 * dp).toInt()
                ).apply {
                    val m = (4 * dp).toInt()
                    setMargins(m, m, m, m)
                }
                radius = 12 * dp
                cardElevation = 0f
                setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.surfaceCard))
                strokeColor = ContextCompat.getColor(ctx, R.color.surfaceStroke)
                strokeWidth = (1 * dp).toInt()
            }
            val tv = TextView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                gravity = Gravity.CENTER
                textSize = 12.5f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTextColor(ContextCompat.getColor(ctx, R.color.textColorPrimary))
                setPadding((4 * dp).toInt(), 0, (4 * dp).toInt(), 0)
            }
            card.addView(tv)
            return Holder(card, tv)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            holder.tv.text = items[position].title
            holder.itemView.setOnClickListener { onClick(position) }
        }

        override fun getItemCount(): Int = items.size

        class Holder(v: View, val tv: TextView) : RecyclerView.ViewHolder(v)
    }
}
