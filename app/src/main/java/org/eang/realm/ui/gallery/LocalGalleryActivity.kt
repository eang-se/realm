package org.eang.realm.ui.gallery

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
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
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import org.eang.realm.R
import org.eang.realm.core.download.RealmDownloadManager
import org.eang.realm.core.storage.ImageSaver
import org.eang.realm.core.ui.SystemBarsHelper
import org.eang.realm.data.model.LocalImageItem
import org.eang.realm.ui.yitu.ImageViewerActivity
import org.eang.realm.ui.yitu.YituActivity

class LocalGalleryActivity : AppCompatActivity() {

    private lateinit var tvStats: TextView
    private lateinit var tvSort: TextView
    private lateinit var rvGallery: RecyclerView
    private lateinit var emptyBox: LinearLayout
    private lateinit var adapter: GalleryAdapter

    private var newestFirst = true
    private var currentItems: List<LocalImageItem> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBarsHelper.setupEdgeToEdge(this)

        val dp = resources.displayMetrics.density
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ContextCompat.getColor(this@LocalGalleryActivity, R.color.surfacePage))
        }

        val appBar = AppBarLayout(this).apply {
            setBackgroundColor(ContextCompat.getColor(this@LocalGalleryActivity, R.color.surfaceCard))
            elevation = 0f
        }
        val toolbar = MaterialToolbar(this).apply {
            title = "本地图库"
            subtitle = "Pictures/之境/一图"
            setTitleTextColor(ContextCompat.getColor(this@LocalGalleryActivity, R.color.textColorPrimary))
            setSubtitleTextColor(ContextCompat.getColor(this@LocalGalleryActivity, R.color.textColorSecondary))
            setNavigationIcon(R.drawable.ic_vec_arrow_back)
            setNavigationIconTint(ContextCompat.getColor(this@LocalGalleryActivity, R.color.textColorPrimary))
            setNavigationOnClickListener { finish() }
        }
        appBar.addView(toolbar)
        root.addView(appBar)

        // Summary header bar
        val headerCard = MaterialCardView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins((16 * dp).toInt(), (12 * dp).toInt(), (16 * dp).toInt(), (8 * dp).toInt())
            }
            radius = 18 * dp
            cardElevation = 0f
            setCardBackgroundColor(ContextCompat.getColor(this@LocalGalleryActivity, R.color.surfaceCard))
            strokeColor = ContextCompat.getColor(this@LocalGalleryActivity, R.color.surfaceStroke)
            strokeWidth = (1 * dp).toInt()
        }
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val p = (14 * dp).toInt()
            setPadding(p, (11 * dp).toInt(), p, (11 * dp).toInt())
        }
        tvStats = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            text = "正在扫描本地图库…"
            textSize = 13.5f
            paint.isFakeBoldText = true
            setTextColor(ContextCompat.getColor(this@LocalGalleryActivity, R.color.textColorPrimary))
        }
        tvSort = TextView(this).apply {
            text = "最新优先 ⇅"
            textSize = 12.5f
            setTextColor(ContextCompat.getColor(this@LocalGalleryActivity, R.color.brandPrimary))
            paint.isFakeBoldText = true
            setPadding((10 * dp).toInt(), (4 * dp).toInt(), (4 * dp).toInt(), (4 * dp).toInt())
            setOnClickListener {
                newestFirst = !newestFirst
                text = if (newestFirst) "最新优先 ⇅" else "最早优先 ⇅"
                renderSorted()
            }
        }
        headerRow.addView(tvStats)
        headerRow.addView(tvSort)
        headerCard.addView(headerRow)
        root.addView(headerCard)

        val contentFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }

        rvGallery = RecyclerView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            clipToPadding = false
            val p = (12 * dp).toInt()
            setPadding(p, (4 * dp).toInt(), p, (24 * dp).toInt())
        }
        adapter = GalleryAdapter(
            onClick = { item ->
                ImageViewerActivity.open(this, item.uriString, item.displayName, isLocal = true)
            },
            onLongClick = { item ->
                MaterialAlertDialogBuilder(this)
                    .setTitle("删除本地图片")
                    .setMessage("确定删除「${item.displayName}」（${RealmDownloadManager.formatBytes(item.sizeBytes)}）？")
                    .setPositiveButton("删除") { _, _ ->
                        lifecycleScope.launch {
                            ImageSaver.deleteLocalImage(this@LocalGalleryActivity, item.uriString)
                            Toast.makeText(this@LocalGalleryActivity, "已删除", Toast.LENGTH_SHORT).show()
                            loadImages()
                        }
                    }
                    .setNegativeButton("取消", null)
                    .show()
            }
        )
        rvGallery.layoutManager = GridLayoutManager(this, 3)
        rvGallery.adapter = adapter
        contentFrame.addView(rvGallery)

        emptyBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            val p = (32 * dp).toInt()
            setPadding(p, p, p, p)
        }
        val tvEmpty = TextView(this).apply {
            text = "图库暂时为空\n在一图中保存的精选美图都会汇集于此"
            gravity = Gravity.CENTER
            textSize = 14f
            setTextColor(ContextCompat.getColor(this@LocalGalleryActivity, R.color.textColorSecondary))
        }
        val btnGoYitu = MaterialButton(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                (44 * dp).toInt()
            ).apply { topMargin = (16 * dp).toInt() }
            text = "前往一图发现美图"
            cornerRadius = (14 * dp).toInt()
            setOnClickListener {
                startActivity(Intent(this@LocalGalleryActivity, YituActivity::class.java))
            }
        }
        emptyBox.addView(tvEmpty)
        emptyBox.addView(btnGoYitu)
        contentFrame.addView(emptyBox)

        root.addView(contentFrame)
        setContentView(root)
        SystemBarsHelper.applyTopBarInsets(appBar)
        SystemBarsHelper.applyBottomInsetsPadding(rvGallery)
    }

    override fun onResume() {
        super.onResume()
        loadImages()
    }

    private fun loadImages() {
        lifecycleScope.launch {
            currentItems = ImageSaver.listSavedImages(this@LocalGalleryActivity)
            val totalBytes = currentItems.sumOf { it.sizeBytes }
            tvStats.text = "共 ${currentItems.size} 张 · ${RealmDownloadManager.formatBytes(totalBytes)}"
            emptyBox.visibility = if (currentItems.isEmpty()) View.VISIBLE else View.GONE
            rvGallery.visibility = if (currentItems.isEmpty()) View.GONE else View.VISIBLE
            renderSorted()
        }
    }

    private fun renderSorted() {
        val sorted = if (newestFirst) {
            currentItems.sortedByDescending { it.dateAddedSec }
        } else {
            currentItems.sortedBy { it.dateAddedSec }
        }
        adapter.submit(sorted)
    }

    private class GalleryAdapter(
        private val onClick: (LocalImageItem) -> Unit,
        private val onLongClick: (LocalImageItem) -> Unit
    ) : RecyclerView.Adapter<GalleryAdapter.Holder>() {

        private var items: List<LocalImageItem> = emptyList()

        fun submit(list: List<LocalImageItem>) {
            items = list
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val dp = parent.resources.displayMetrics.density
            val size = ((parent.measuredWidth - (24 * dp).toInt()) / 3).takeIf { it > 0 } ?: (110 * dp).toInt()
            val card = MaterialCardView(parent.context).apply {
                layoutParams = ViewGroup.MarginLayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    size
                ).apply {
                    val m = (4 * dp).toInt()
                    setMargins(m, m, m, m)
                }
                radius = 14 * dp
                cardElevation = 0f
                strokeColor = ContextCompat.getColor(parent.context, R.color.surfaceStroke)
                strokeWidth = (1 * dp).toInt()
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
            holder.iv.load(item.uriString) {
                crossfade(160)
                size(360)
            }
            holder.itemView.setOnClickListener { onClick(item) }
            holder.itemView.setOnLongClickListener {
                onLongClick(item)
                true
            }
        }

        override fun getItemCount(): Int = items.size

        class Holder(v: View, val iv: ImageView) : RecyclerView.ViewHolder(v)
    }
}
