package org.eang.realm.ui.yitu

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.StaggeredGridLayoutManager
import coil.load
import org.eang.realm.core.ui.GlassSheet
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import org.eang.realm.core.ui.GlassDialog
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch
import org.eang.realm.R
import org.eang.realm.core.storage.ImageSaver
import org.eang.realm.core.storage.PreferencesManager
import org.eang.realm.core.ui.SystemBarsHelper
import org.eang.realm.data.model.ImageSource
import org.eang.realm.data.model.YituImage
import org.eang.realm.databinding.ActivityYituBinding
import org.eang.realm.ui.gallery.LocalGalleryActivity

class YituActivity : AppCompatActivity() {

    private lateinit var binding: ActivityYituBinding
    private val viewModel: YituViewModel by viewModels()

    private var renderedSourceIds: List<String> = emptyList()
    private var spanCount = 2
    private var pendingSaveImage: YituImage? = null

    private lateinit var feedAdapter: WaterfallAdapter

    private val storagePermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val img = pendingSaveImage
        pendingSaveImage = null
        if (granted && img != null) {
            saveImage(img)
        } else {
            Toast.makeText(this, "需要存储权限以保存图片", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        spanCount = getSharedPreferences("gallery_display", MODE_PRIVATE).getInt("columns", 2).coerceIn(1, 2)
        SystemBarsHelper.setupEdgeToEdge(this)
        binding = ActivityYituBinding.inflate(layoutInflater)
        setContentView(binding.root)

        SystemBarsHelper.applyTopBarInsets(binding.appBarLayout)
        SystemBarsHelper.applyBottomInsetsPadding(binding.rvGallery)
        SystemBarsHelper.applyBottomInsetsMargin(binding.fabRefresh)

        setSupportActionBar(binding.toolbar)
        binding.toolbar.setNavigationOnClickListener { finish() }

        binding.btnCategoryKey.setOnClickListener { showCategorySheet() }
        setupGallery()
        observeUiState()
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshFavoriteSet()
    }

    private fun setupGallery() {
        feedAdapter = WaterfallAdapter(
            columns = { spanCount },
            onOpen = { index ->
                val list = viewModel.uiState.value.items
                if (index in list.indices) {
                    ImageViewerActivity.openGallery(this, list, index)
                }
            },
            onFavorite = { img ->
                val added = viewModel.toggleFavorite(img)
                Snackbar.make(
                    binding.root,
                    if (added) "已加入一图收藏" else "已取消收藏",
                    Snackbar.LENGTH_SHORT
                ).show()
            },
            onSave = { img -> requestSave(img) }
        )

        val lm = StaggeredGridLayoutManager(spanCount, StaggeredGridLayoutManager.VERTICAL).apply {
            gapStrategy = StaggeredGridLayoutManager.GAP_HANDLING_MOVE_ITEMS_BETWEEN_SPANS
        }
        binding.rvGallery.layoutManager = lm
        binding.rvGallery.adapter = feedAdapter

        binding.rvGallery.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (!recyclerView.canScrollVertically(-1) || dy < -6) binding.fabRefresh.extend()
                else if (dy > 6) binding.fabRefresh.shrink()
                if (dy <= 0) return
                val layoutMgr = recyclerView.layoutManager as? StaggeredGridLayoutManager ?: return
                val lastPositions = layoutMgr.findLastVisibleItemPositions(null)
                val maxVisible = lastPositions.maxOrNull() ?: 0
                val total = feedAdapter.itemCount
                if (total > 0 && maxVisible >= total - 3) {
                    viewModel.loadMore()
                }
            }
        })

        binding.swipeRefresh.setColorSchemeResources(R.color.brandPrimary)
        binding.swipeRefresh.setOnRefreshListener { viewModel.refresh() }
        binding.fabRefresh.setOnClickListener {
            binding.rvGallery.scrollToPosition(0)
            viewModel.refresh()
        }
        binding.btnRetry.setOnClickListener { viewModel.refresh() }
    }

    private fun observeUiState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    val src = state.selectedSource
                    val ch = state.selectedChannel
                    binding.fabRefresh.visibility = if (state.items.isEmpty()) View.GONE else View.VISIBLE
                    binding.fabRefresh.isEnabled = !state.isRefreshing
                    binding.tvCategoryKey.text = "${ch.label} ▾"

                    syncSourceChips(state.sources, src.id)
                    binding.proxyHintBar.visibility = if (src.needsProxy) View.VISIBLE else View.GONE

                    binding.swipeRefresh.isRefreshing = state.isRefreshing
                    feedAdapter.submit(state.items, state.favoriteUrls)

                    if (state.errorMessage != null && state.items.isEmpty() && !state.isRefreshing) {
                        binding.errorOverlay.visibility = View.VISIBLE
                        binding.tvError.text = state.errorMessage
                    } else {
                        binding.errorOverlay.visibility = View.GONE
                    }
                }
            }
        }
    }

    private fun syncSourceChips(sources: List<ImageSource>, selectedId: String) {
        val ids = sources.map { it.id }
        if (ids != renderedSourceIds) {
            renderedSourceIds = ids
            val group = binding.sourceChipGroup
            group.removeAllViews()
            sources.forEach { src ->
                val chip = Chip(this).apply {
                    id = View.generateViewId()
                    tag = src.id
                    text = if (src.needsProxy) "${src.name} · 代理" else src.name
                    isCheckable = true
                    isCheckedIconVisible = false
                    setOnClickListener { viewModel.selectSource(src) }
                }
                group.addView(chip)
            }
        }
        for (i in 0 until binding.sourceChipGroup.childCount) {
            val chip = binding.sourceChipGroup.getChildAt(i) as? Chip ?: continue
            val match = chip.tag == selectedId
            if (chip.isChecked != match) chip.isChecked = match
        }
    }

    /** Dedicated Category / Channel Picker BottomSheet (分类键单设) */
    private fun showCategorySheet() {
        val state = viewModel.uiState.value
        val src = state.selectedSource
        val dp = resources.displayMetrics.density
        val dialog = GlassSheet(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = (20 * dp).toInt()
            setPadding(p, p, p, (28 * dp).toInt())
            setBackgroundColor(ContextCompat.getColor(this@YituActivity, R.color.surfaceCard))
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        val tvTitle = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            text = "${src.name} · 频道分类"
            textSize = 17f
            paint.isFakeBoldText = true
            setTextColor(ContextCompat.getColor(this@YituActivity, R.color.textColorPrimary))
        }
        headerRow.addView(tvTitle)

        if (src.hasR18Channels) {
            val tvR18 = TextView(this).apply {
                text = "限制级"
                textSize = 12f
                setTextColor(ContextCompat.getColor(this@YituActivity, R.color.dangerColor))
                setPadding(0, 0, (6 * dp).toInt(), 0)
            }
            val sw = MaterialSwitch(this).apply {
                isChecked = state.r18Unlocked
                setOnCheckedChangeListener { btn, checked ->
                    if (!btn.isPressed) return@setOnCheckedChangeListener
                    if (checked) {
                        isChecked = false
                        GlassDialog(this@YituActivity)
                            .setTitle("限制级频道确认")
                            .setMessage("开启后将在支持限制级频道的图源中显示对应分类，请确认您已年满 18 周岁并遵守当地法律法规。")
                            .setPositiveButton("确认开启") { _, _ ->
                                viewModel.setR18Unlocked(true)
                                dialog.dismiss()
                                showCategorySheet()
                            }
                            .setNegativeButton("取消", null)
                            .show()
                    } else {
                        viewModel.setR18Unlocked(false)
                        dialog.dismiss()
                        showCategorySheet()
                    }
                }
            }
            headerRow.addView(tvR18)
            headerRow.addView(sw)
        }
        root.addView(headerRow)

        val tvSub = TextView(this).apply {
            text = src.subtitle
            textSize = 12.5f
            setTextColor(ContextCompat.getColor(this@YituActivity, R.color.textColorSecondary))
            setPadding(0, (4 * dp).toInt(), 0, (14 * dp).toInt())
        }
        root.addView(tvSub)

        val chipGroup = ChipGroup(this).apply {
            chipSpacingHorizontal = (8 * dp).toInt()
            chipSpacingVertical = (6 * dp).toInt()
        }
        state.visibleChannels.forEach { ch ->
            val chip = Chip(this).apply {
                text = ch.label
                isCheckable = true
                isCheckedIconVisible = false
                isChecked = ch.key == state.selectedChannel.key
                if (ch.isR18) {
                    setTextColor(ContextCompat.getColor(this@YituActivity, R.color.dangerColor))
                }
                setOnClickListener {
                    viewModel.selectChannel(ch)
                    dialog.dismiss()
                }
            }
            chipGroup.addView(chip)
        }
        root.addView(chipGroup)

        dialog.setContentView(root)
        dialog.show()
    }

    private fun requestSave(img: YituImage) {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
            != PackageManager.PERMISSION_GRANTED
        ) {
            pendingSaveImage = img
            storagePermLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }
        saveImage(img)
    }

    private fun saveImage(img: YituImage) {
        Toast.makeText(this, "正在保存原图…", Toast.LENGTH_SHORT).show()
        lifecycleScope.launch {
            runCatching {
                ImageSaver.saveImageToGallery(
                    context = this@YituActivity,
                    imageUrl = img.imageUrl,
                    cacheKey = img.cacheKey,
                    filePrefix = img.sourceId
                )
            }.onSuccess {
                Snackbar.make(binding.root, "已保存至本地图库", Snackbar.LENGTH_SHORT)
                    .setAction("查看图库") {
                        startActivity(Intent(this@YituActivity, LocalGalleryActivity::class.java))
                    }
                    .show()
            }.onFailure { err ->
                Snackbar.make(binding.root, "保存失败：${err.message}", Snackbar.LENGTH_SHORT).show()
            }
        }
    }

    private fun showSourceSheet() {
        val dialog = GlassSheet(this)
        val view = layoutInflater.inflate(R.layout.sheet_yitu_sources, null)
        val switchR18 = view.findViewById<MaterialSwitch>(R.id.switchR18)
        val rv = view.findViewById<RecyclerView>(R.id.rvSources)

        val state = viewModel.uiState.value
        switchR18.isChecked = state.r18Unlocked

        val adapter = SourceRowAdapter(
            items = viewModel.repository.getSources(),
            selectedId = state.selectedSource.id
        ) { src ->
            viewModel.selectSource(src)
            dialog.dismiss()
        }
        rv.layoutManager = LinearLayoutManager(this)
        rv.adapter = adapter

        switchR18.setOnCheckedChangeListener { btn, checked ->
            if (!btn.isPressed) return@setOnCheckedChangeListener
            if (checked) {
                switchR18.isChecked = false
                GlassDialog(this)
                    .setTitle("限制级频道确认")
                    .setMessage("开启后将在 Wallhaven、Pixiv 精选、Yande.re 的分类菜单中解锁限制级频道。请确认您已年满 18 周岁并遵守所在地区的法律法规。")
                    .setPositiveButton("确认开启") { _, _ ->
                        viewModel.setR18Unlocked(true)
                        switchR18.isChecked = true
                    }
                    .setNegativeButton("取消", null)
                    .show()
            } else {
                viewModel.setR18Unlocked(false)
            }
        }

        dialog.setContentView(view)
        dialog.show()
    }

    private fun showFavoritesSheet() {
        val dialog = GlassSheet(this)
        val view = layoutInflater.inflate(R.layout.sheet_yitu_favorites, null)
        val rv = view.findViewById<RecyclerView>(R.id.rvFavorites)
        val tvEmpty = view.findViewById<TextView>(R.id.tvFavEmpty)

        var favs = PreferencesManager.getYituFavorites(this).filter { !it.isR18 || PreferencesManager.isR18Unlocked(this) }
        tvEmpty.visibility = if (favs.isEmpty()) View.VISIBLE else View.GONE
        rv.visibility = if (favs.isEmpty()) View.GONE else View.VISIBLE

        lateinit var adapter: FavoritesGridAdapter
        adapter = FavoritesGridAdapter(
            items = favs,
            onClick = { index ->
                ImageViewerActivity.openGallery(this, favs, index)
                dialog.dismiss()
            },
            onLongClick = { img ->
                GlassDialog(this)
                    .setTitle("移除收藏")
                    .setMessage("确定从收藏中移除该图片？")
                    .setPositiveButton("移除") { _, _ ->
                        PreferencesManager.removeYituFavorite(this, img.id)
                        favs = PreferencesManager.getYituFavorites(this).filter { !it.isR18 || PreferencesManager.isR18Unlocked(this) }
                        adapter.update(favs)
                        tvEmpty.visibility = if (favs.isEmpty()) View.VISIBLE else View.GONE
                        rv.visibility = if (favs.isEmpty()) View.GONE else View.VISIBLE
                        viewModel.refreshFavoriteSet()
                    }
                    .setNegativeButton("取消", null)
                    .show()
            }
        )
        rv.layoutManager = GridLayoutManager(this, 3)
        rv.adapter = adapter
        dialog.setContentView(view)
        dialog.show()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_yitu_v3, menu)
        updateColumnAction(menu.findItem(R.id.action_columns))
        return true
    }

    private fun updateColumnAction(item: MenuItem) {
        item.title = if (spanCount == 2) "切换为单列" else "切换为双列"
        item.setIcon(if (spanCount == 2) R.drawable.ic_gallery_single else R.drawable.ic_gallery_double)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_sources -> {
                showSourceSheet()
                true
            }
            R.id.action_favorites -> {
                showFavoritesSheet()
                true
            }
            R.id.action_columns -> {
                val grid = binding.rvGallery.layoutManager as StaggeredGridLayoutManager
                val anchor = grid.findFirstVisibleItemPositions(null).filter { it >= 0 }.minOrNull()
                spanCount = 3 - spanCount
                grid.spanCount = spanCount
                feedAdapter.notifyItemRangeChanged(0, feedAdapter.itemCount)
                anchor?.let { grid.scrollToPositionWithOffset(it, 0) }
                updateColumnAction(item)
                getSharedPreferences("gallery_display", MODE_PRIVATE).edit().putInt("columns", spanCount).apply()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private class WaterfallAdapter(
        private val columns: () -> Int,
        private val onOpen: (Int) -> Unit,
        private val onFavorite: (YituImage) -> Unit,
        private val onSave: (YituImage) -> Unit
    ) : RecyclerView.Adapter<WaterfallAdapter.Holder>() {

        private var items: List<YituImage> = emptyList()
        private var favUrls: Set<String> = emptySet()

        fun submit(newItems: List<YituImage>, favs: Set<String>) {
            val previous = items
            val oldFavorites = favUrls
            items = newItems
            favUrls = favs
            if (previous != newItems) {
                if (newItems.size > previous.size && newItems.subList(0, previous.size) == previous) {
                    notifyItemRangeInserted(previous.size, newItems.size - previous.size)
                } else {
                    notifyDataSetChanged()
                    return
                }
            }
            if (oldFavorites != favs) {
                previous.forEachIndexed { index, item ->
                    if ((item.imageUrl in oldFavorites) != (item.imageUrl in favs)) {
                        notifyItemChanged(index, "favorite")
                    }
                }
            }
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_yitu_card, parent, false)
            return Holder(view)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val item = items[position]
            val ctx = holder.itemView.context
            val dp = ctx.resources.displayMetrics.density

            val single = columns() == 1
            val widthDp = (ctx.resources.configuration.screenWidthDp - 24f) / columns()
            val targetHeightDp = when {
                item.width > 0 && item.height > 0 -> {
                    val ratio = item.height.toFloat() / item.width.toFloat()
                    if (single) (widthDp * ratio).coerceIn(166f, 460f)
                    else (widthDp * ratio).coerceIn(132f, 290f)
                }
                single -> widthDp.coerceIn(200f, 360f)
                position % 3 == 0 -> 235f
                position % 3 == 1 -> 180f
                else -> 210f
            }
            holder.ivCover.layoutParams = holder.ivCover.layoutParams.apply {
                height = (targetHeightDp * dp).toInt()
            }

            // Load fast previewUrl for smooth waterfall scrolling; full imageUrl loads on viewer/save
            val thumbUrl = item.previewUrl.ifBlank { item.imageUrl }
            holder.ivCover.load(thumbUrl) {
                memoryCacheKey("${item.cacheKey}_thumb")
                diskCacheKey("${item.cacheKey}_thumb")
                crossfade(180)
            }

            holder.tvTitle.text = item.title.ifBlank { item.sourceName }
            if (item.resolution.isNotBlank()) {
                holder.tvResPill.visibility = View.VISIBLE
                holder.tvResPill.text = item.resolution
            } else {
                holder.tvResPill.visibility = View.GONE
            }

            bindFavorite(holder, item)

            holder.itemView.setOnClickListener {
                val pos = holder.bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION) onOpen(pos)
            }
            holder.btnFav.setOnClickListener { onFavorite(item) }
            holder.btnSave.setOnClickListener { onSave(item) }
        }

        override fun onBindViewHolder(holder: Holder, position: Int, payloads: MutableList<Any>) {
            if (payloads.isNotEmpty() && payloads.all { it == "favorite" }) {
                bindFavorite(holder, items[position])
            } else {
                onBindViewHolder(holder, position)
            }
        }

        private fun bindFavorite(holder: Holder, item: YituImage) {
            val ctx = holder.itemView.context
            holder.btnFav.contentDescription = if (item.imageUrl in favUrls) "取消收藏" else "收藏"
            val isFav = item.imageUrl in favUrls
            holder.btnFav.setImageResource(
                if (isFav) R.drawable.ic_vec_favorite else R.drawable.ic_vec_favorite_border
            )
            holder.btnFav.setColorFilter(
                ContextCompat.getColor(
                    ctx,
                    if (isFav) R.color.dangerColor else R.color.textColorSecondary
                )
            )
        }

        override fun getItemCount(): Int = items.size

        class Holder(v: View) : RecyclerView.ViewHolder(v) {
            val ivCover: ImageView = v.findViewById(R.id.ivCover)
            val tvResPill: TextView = v.findViewById(R.id.tvResPill)
            val tvTitle: TextView = v.findViewById(R.id.tvTitle)
            val btnFav: ImageButton = v.findViewById(R.id.btnCardFav)
            val btnSave: ImageButton = v.findViewById(R.id.btnCardSave)
        }
    }

    private class SourceRowAdapter(
        private val items: List<ImageSource>,
        private val selectedId: String,
        private val onClick: (ImageSource) -> Unit
    ) : RecyclerView.Adapter<SourceRowAdapter.Holder>() {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_yitu_source_row, parent, false)
            return Holder(view)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val item = items[position]
            val ctx = holder.itemView.context
            holder.tvName.text = item.name
            holder.tvSubtitle.text = item.subtitle
            holder.tvProxyBadge.visibility = if (item.needsProxy) View.VISIBLE else View.GONE
            holder.tvBadge.text = if (item.id == selectedId) "当前" else item.category.displayName
            holder.tvName.setTextColor(
                ContextCompat.getColor(
                    ctx,
                    if (item.id == selectedId) R.color.brandPrimary else R.color.textColorPrimary
                )
            )
            holder.itemView.setOnClickListener { onClick(item) }
        }

        override fun getItemCount(): Int = items.size

        class Holder(v: View) : RecyclerView.ViewHolder(v) {
            val tvName: TextView = v.findViewById(R.id.tvName)
            val tvSubtitle: TextView = v.findViewById(R.id.tvSubtitle)
            val tvProxyBadge: TextView = v.findViewById(R.id.tvProxyBadge)
            val tvBadge: TextView = v.findViewById(R.id.tvBadge)
        }
    }

    private class FavoritesGridAdapter(
        private var items: List<YituImage>,
        private val onClick: (Int) -> Unit,
        private val onLongClick: (YituImage) -> Unit
    ) : RecyclerView.Adapter<FavoritesGridAdapter.Holder>() {

        fun update(newItems: List<YituImage>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val dp = parent.resources.displayMetrics.density
            val size = (parent.measuredWidth / 3).takeIf { it > 0 } ?: (110 * dp).toInt()
            val card = MaterialCardView(parent.context).apply {
                layoutParams = ViewGroup.MarginLayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    size
                ).apply {
                    val m = (4 * dp).toInt()
                    setMargins(m, m, m, m)
                }
                radius = 12 * dp
                cardElevation = 0f
            }
            val iv = ImageView(parent.context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                scaleType = ImageView.ScaleType.CENTER_CROP
            }
            card.addView(iv)
            return Holder(card, iv)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val item = items[position]
            holder.iv.load(item.previewUrl.ifBlank { item.imageUrl }) {
                memoryCacheKey("${item.cacheKey}_thumb")
                diskCacheKey("${item.cacheKey}_thumb")
                size(360)
            }
            holder.itemView.setOnClickListener {
                val pos = holder.bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION) onClick(pos)
            }
            holder.itemView.setOnLongClickListener {
                onLongClick(item)
                true
            }
        }

        override fun getItemCount(): Int = items.size

        class Holder(v: View, val iv: ImageView) : RecyclerView.ViewHolder(v)
    }
}
