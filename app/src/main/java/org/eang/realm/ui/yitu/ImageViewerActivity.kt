package org.eang.realm.ui.yitu

import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import coil.load
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import org.eang.realm.core.storage.ImageSaver
import org.eang.realm.core.ui.SystemBarsHelper
import org.eang.realm.data.model.YituImage
import org.eang.realm.databinding.ActivityImageViewerBinding

class ImageViewerActivity : AppCompatActivity() {

    private lateinit var binding: ActivityImageViewerBinding
    private var overlaysVisible = true
    private var isLocal = false
    private var entries: List<ViewerEntry> = emptyList()

    data class ViewerEntry(
        val url: String,
        val title: String,
        val subtitle: String,
        val cacheKey: String?
    )

    companion object {
        private const val EXTRA_URLS = "urls"
        private const val EXTRA_TITLES = "titles"
        private const val EXTRA_SUBTITLES = "subtitles"
        private const val EXTRA_CACHE_KEYS = "cache_keys"
        private const val EXTRA_INDEX = "index"
        private const val EXTRA_IS_LOCAL = "is_local"

        fun open(
            context: Context,
            url: String,
            title: String = "",
            cacheKey: String? = null,
            isLocal: Boolean = false
        ) {
            val intent = Intent(context, ImageViewerActivity::class.java).apply {
                putStringArrayListExtra(EXTRA_URLS, arrayListOf(url))
                putStringArrayListExtra(EXTRA_TITLES, arrayListOf(title))
                putStringArrayListExtra(EXTRA_SUBTITLES, arrayListOf(""))
                putStringArrayListExtra(EXTRA_CACHE_KEYS, arrayListOf(cacheKey.orEmpty()))
                putExtra(EXTRA_INDEX, 0)
                putExtra(EXTRA_IS_LOCAL, isLocal)
            }
            context.startActivity(intent)
        }

        fun openGallery(context: Context, images: List<YituImage>, startIndex: Int) {
            val intent = Intent(context, ImageViewerActivity::class.java).apply {
                putStringArrayListExtra(EXTRA_URLS, ArrayList(images.map { it.imageUrl }))
                putStringArrayListExtra(EXTRA_TITLES, ArrayList(images.map { it.title.ifBlank { it.sourceName } }))
                putStringArrayListExtra(
                    EXTRA_SUBTITLES,
                    ArrayList(images.map { listOf(it.author, it.resolution).filter { s -> s.isNotBlank() }.joinToString(" · ") })
                )
                putStringArrayListExtra(EXTRA_CACHE_KEYS, ArrayList(images.map { it.cacheKey }))
                putExtra(EXTRA_INDEX, startIndex.coerceIn(0, (images.size - 1).coerceAtLeast(0)))
                putExtra(EXTRA_IS_LOCAL, false)
            }
            context.startActivity(intent)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBarsHelper.setupEdgeToEdge(this, forceDarkBars = true)
        binding = ActivityImageViewerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        SystemBarsHelper.applyTopBarInsets(binding.topOverlay)
        SystemBarsHelper.applyBottomInsetsPadding(binding.bottomOverlay)

        val urls = intent.getStringArrayListExtra(EXTRA_URLS).orEmpty()
        val titles = intent.getStringArrayListExtra(EXTRA_TITLES).orEmpty()
        val subs = intent.getStringArrayListExtra(EXTRA_SUBTITLES).orEmpty()
        val keys = intent.getStringArrayListExtra(EXTRA_CACHE_KEYS).orEmpty()
        val startIndex = intent.getIntExtra(EXTRA_INDEX, 0)
        isLocal = intent.getBooleanExtra(EXTRA_IS_LOCAL, false)

        if (urls.isEmpty()) {
            finish()
            return
        }

        entries = urls.indices.map { i ->
            ViewerEntry(
                url = urls[i],
                title = titles.getOrNull(i).orEmpty(),
                subtitle = subs.getOrNull(i).orEmpty(),
                cacheKey = keys.getOrNull(i)?.ifBlank { null }
            )
        }

        binding.btnSave.visibility = if (isLocal) View.GONE else View.VISIBLE
        binding.btnClose.setOnClickListener { finish() }

        binding.viewerPager.adapter = PagerAdapter(entries) { toggleOverlays() }
        binding.viewerPager.setCurrentItem(startIndex.coerceIn(0, entries.lastIndex), false)
        updateHeader(startIndex.coerceIn(0, entries.lastIndex))

        binding.viewerPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                updateHeader(position)
            }
        })

        binding.btnSave.setOnClickListener {
            val cur = currentEntry() ?: return@setOnClickListener
            binding.btnSave.isEnabled = false
            lifecycleScope.launch {
                runCatching {
                    ImageSaver.saveImageToGallery(
                        this@ImageViewerActivity,
                        cur.url,
                        cur.cacheKey,
                        cur.title.ifBlank { "Realm" }
                    )
                }.onSuccess {
                    Toast.makeText(this@ImageViewerActivity, "已保存至相册", Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                    Toast.makeText(this@ImageViewerActivity, "保存失败：${err.message}", Toast.LENGTH_SHORT).show()
                }
                binding.btnSave.isEnabled = true
            }
        }

        binding.btnShare.setOnClickListener {
            val cur = currentEntry() ?: return@setOnClickListener
            lifecycleScope.launch {
                runCatching {
                    val (uri, mime) = if (isLocal) {
                        android.net.Uri.parse(cur.url) to "image/*"
                    } else {
                        ImageSaver.prepareShareUri(
                            this@ImageViewerActivity,
                            cur.url,
                            cur.cacheKey,
                            cur.title.ifBlank { "Realm" }
                        )
                    }
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = mime
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivity(Intent.createChooser(shareIntent, "分享图片"))
                }.onFailure { err ->
                    Toast.makeText(this@ImageViewerActivity, "分享失败：${err.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }

        binding.btnWallpaper.setOnClickListener {
            val cur = currentEntry() ?: return@setOnClickListener
            if (isLocal) {
                Toast.makeText(this, "请从相册设置本地壁纸", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                val options = arrayOf("桌面壁纸", "锁屏壁纸", "桌面与锁屏")
                MaterialAlertDialogBuilder(this)
                    .setTitle("设为壁纸")
                    .setItems(options) { _, which ->
                        val flag = when (which) {
                            0 -> WallpaperManager.FLAG_SYSTEM
                            1 -> WallpaperManager.FLAG_LOCK
                            else -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
                        }
                        applyWallpaper(cur, flag)
                    }
                    .show()
            } else {
                applyWallpaper(cur, 0)
            }
        }
    }

    private fun currentEntry(): ViewerEntry? = entries.getOrNull(binding.viewerPager.currentItem)

    private fun updateHeader(pos: Int) {
        val e = entries.getOrNull(pos) ?: return
        binding.tvTitle.text = e.title.ifBlank { "图片预览" }
        binding.tvSubtitle.text = e.subtitle
        binding.tvSubtitle.visibility = if (e.subtitle.isBlank()) View.GONE else View.VISIBLE
        binding.tvCounter.text = if (entries.size > 1) "${pos + 1}/${entries.size}" else ""
    }

    private fun toggleOverlays() {
        overlaysVisible = !overlaysVisible
        val vis = if (overlaysVisible) View.VISIBLE else View.GONE
        binding.topOverlay.visibility = vis
        binding.bottomOverlay.visibility = vis
    }

    private fun applyWallpaper(entry: ViewerEntry, flag: Int) {
        binding.btnWallpaper.isEnabled = false
        lifecycleScope.launch {
            runCatching {
                ImageSaver.setAsWallpaper(this@ImageViewerActivity, entry.url, entry.cacheKey, flag)
            }.onSuccess {
                Toast.makeText(this@ImageViewerActivity, "壁纸已设置", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(this@ImageViewerActivity, "设置失败：${err.message}", Toast.LENGTH_SHORT).show()
            }
            binding.btnWallpaper.isEnabled = true
        }
    }

    private class PagerAdapter(
        private val items: List<ViewerEntry>,
        private val onTap: () -> Unit
    ) : RecyclerView.Adapter<PagerAdapter.Holder>() {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val frame = FrameLayout(parent.context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
            val zoomView = ZoomImageView(parent.context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }
            val progress = ProgressBar(parent.context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER
                )
            }
            frame.addView(zoomView)
            frame.addView(progress)
            return Holder(frame, zoomView, progress)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val item = items[position]
            holder.zoomView.onSingleTap = onTap
            holder.progress.visibility = View.VISIBLE
            holder.zoomView.load(item.url) {
                if (!item.cacheKey.isNullOrBlank()) {
                    memoryCacheKey(item.cacheKey)
                    diskCacheKey(item.cacheKey)
                }
                listener(
                    onSuccess = { _, _ ->
                        holder.progress.visibility = View.GONE
                        holder.zoomView.post { holder.zoomView.fitImageToView() }
                    },
                    onError = { _, _ ->
                        holder.progress.visibility = View.GONE
                    }
                )
            }
        }

        override fun getItemCount(): Int = items.size

        class Holder(
            v: View,
            val zoomView: ZoomImageView,
            val progress: ProgressBar
        ) : RecyclerView.ViewHolder(v)
    }
}
