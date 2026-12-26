package org.eang.realm.ui.yitu

import android.Manifest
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
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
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
        SystemBarsHelper.setupEdgeToEdge(this)
        binding = ActivityYituBinding.inflate(layoutInflater)
        setContentView(binding.root)

        SystemBarsHelper.applyTopBarInsets(binding.appBarLayout)
        SystemBarsHelper.applyBottomInsetsPadding(binding.rvGallery)
        SystemBarsHelper.applyBottomInsetsMargin(binding.fabRefresh)

        setSupportActionBar(binding.toolbar)
        binding.toolbar.setNavigationOnClickListener { finish() }

        setupR10Tags()
        setupGallery()
        observeUiState()
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshFavoriteSet()
    }

    private fun setupR10Tags() {
        val group = binding.r10TagGroup
        group.removeAllViews()
        viewModel.repository.r10086Tags.forEach { tag ->
            val chip = Chip(this).apply {
                text = tag
                isCheckable = true
                isCheckedIconVisible = false
                setOnClickListener { viewModel.selectR10Tag(tag) }
            }
            group.addView(chip)
        }
    }

    private fun setupGallery() {
        feedAdapter = WaterfallAdapter(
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
                    binding.toolbar.subtitle = buildString {
                        append(src.name)
                        if (src.id == "r10086") append(" · ${state.selectedR10Tag}")
                        if (src.needsProxy) append(" · 需代理")
                    }

                    syncSourceChips(state.sources, src.id)
                    binding.r10TagBar.visibility = if (src.supportsSubTags) View.VISIBLE else View.GONE
                    syncR10TagSelection(state.selectedR10Tag)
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
                    if (src.isR18) {
                        setTextColor(ContextCompat.getColor(this@YituActivity, R.color.dangerColor))
                    }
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

    private fun syncR10TagSelection(selectedTag: String) {
        for (i in 0 until binding.r10TagGroup.childCount) {
            val chip = binding.r10TagGroup.getChildAt(i) as? Chip ?: continue
            val match = chip.text?.toString() == selectedTag
            if (chip.isChecked != match) chip.isChecked = match
        }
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
                Snackbar.make(binding.root, "已保存至相册 Pictures/之境/一图", Snackbar.LENGTH_SHORT).show()
            }.onFailure { err ->
                Snackbar.make(binding.root, "保存失败：${err.message}", Snackbar.LENGTH_SHORT).show()
            }
        }
    }

    private fun showSourceSheet() {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.sheet_yitu_sources, null)
        val switchR18 = view.findViewById<MaterialSwitch>(R.id.switchR18)
        val rv = view.findViewById<RecyclerView>(R.id.rvSources)

        val state = viewModel.uiState.value
        switchR18.isChecked = state.r18Unlocked

        val adapter = SourceRowAdapter(
            items = viewModel.repository.getSources(state.r18Unlocked),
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
                MaterialAlertDialogBuilder(this)
                    .setTitle("限制级分区确认")
                    .setMessage("该分区包含第三方网络限制级图源，请确认您已年满 18 周岁并遵守所在地区的法律法规。")
                    .setPositiveButton("确认开启") { _, _ ->
                        viewModel.setR18Unlocked(true)
                        switchR18.isChecked = true
                        adapter.updateItems(
                            viewModel.repository.getSources(true),
                            viewModel.uiState.value.selectedSource.id
                        )
                    }
                    .setNegativeButton("取消", null)
                    .show()
            } else {
                viewModel.setR18Unlocked(false)
                adapter.updateItems(
                    viewModel.repository.getSources(false),
                    viewModel.uiState.value.selectedSource.id
                )
            }
        }

        dialog.setContentView(view)
        dialog.show()
    }

    private fun showFavoritesSheet() {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.sheet_yitu_favorites, null)
        val rv = view.findViewById<RecyclerView>(R.id.rvFavorites)
        val tvEmpty = view.findViewById<TextView>(R.id.tvFavEmpty)

        var favs = PreferencesManager.getYituFavorites(this)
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
                MaterialAlertDialogBuilder(this)
                    .setTitle("移除收藏")
                    .setMessage("确定从收藏中移除该图片？")
                    .setPositiveButton("移除") { _, _ ->
                        PreferencesManager.removeYituFavorite(this, img.id)
                        favs = PreferencesManager.getYituFavorites(this)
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
        menu.add(0, 901, 0, "切换列数").setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
        return true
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
            901 -> {
                spanCount = if (spanCount == 2) 1 else 2
                (binding.rvGallery.layoutManager as? StaggeredGridLayoutManager)?.spanCount = spanCount
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private class WaterfallAdapter(
        private val onOpen: (Int) -> Unit,
        private val onFavorite: (YituImage) -> Unit,
        private val onSave: (YituImage) -> Unit
    ) : RecyclerView.Adapter<WaterfallAdapter.Holder>() {

        private var items: List<YituImage> = emptyList()
        private var favUrls: Set<String> = emptySet()

        fun submit(newItems: List<YituImage>, favs: Set<String>) {
            items = newItems
            favUrls = favs
            notifyDataSetChanged()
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

            val targetHeightDp = when {
                item.width > 0 && item.height > 0 -> {
                    val ratio = item.height.toFloat() / item.width.toFloat()
                    (185f * ratio).coerceIn(135f, 300f)
                }
                position % 3 == 0 -> 240f
                position % 3 == 1 -> 185f
                else -> 215f
            }
            holder.ivCover.layoutParams = holder.ivCover.layoutParams.apply {
                height = (targetHeightDp * dp).toInt()
            }

            holder.ivCover.load(item.imageUrl) {
                memoryCacheKey(item.cacheKey)
                diskCacheKey(item.cacheKey)
                crossfade(200)
            }

            holder.tvTitle.text = item.title.ifBlank { item.sourceName }
            if (item.resolution.isNotBlank()) {
                holder.tvResPill.visibility = View.VISIBLE
                holder.tvResPill.text = item.resolution
            } else {
                holder.tvResPill.visibility = View.GONE
            }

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

            holder.itemView.setOnClickListener {
                val pos = holder.bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION) onOpen(pos)
            }
            holder.btnFav.setOnClickListener { onFavorite(item) }
            holder.btnSave.setOnClickListener { onSave(item) }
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
        private var items: List<ImageSource>,
        private var selectedId: String,
        private val onClick: (ImageSource) -> Unit
    ) : RecyclerView.Adapter<SourceRowAdapter.Holder>() {

        fun updateItems(newItems: List<ImageSource>, currentId: String) {
            items = newItems
            selectedId = currentId
            notifyDataSetChanged()
        }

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
                    when {
                        item.id == selectedId -> R.color.brandPrimary
                        item.isR18 -> R.color.dangerColor
                        else -> R.color.textColorPrimary
                    }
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
            holder.iv.load(item.imageUrl) {
                memoryCacheKey(item.cacheKey)
                diskCacheKey(item.cacheKey)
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
