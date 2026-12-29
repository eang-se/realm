package org.eang.realm.ui.hanqi

import android.os.Bundle
import android.content.Context
import android.content.Intent
import org.eang.realm.ui.main.Library
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import android.text.InputType
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import org.eang.realm.R
import org.eang.realm.core.storage.ImageSaver
import org.eang.realm.core.storage.PreferencesManager
import org.eang.realm.core.ui.SystemBarsHelper
import org.eang.realm.data.model.HanqiCategory
import org.eang.realm.data.model.HanqiTool
import org.eang.realm.data.repository.HanqiRepository
import org.eang.realm.databinding.ActivityHanqiBinding
import org.eang.realm.ui.browser.BrowserActivity
import org.eang.realm.ui.tools.ToolsActivity
import org.eang.realm.ui.yitu.ImageViewerActivity
import java.util.UUID

class HanqiActivity : AppCompatActivity() {

    private lateinit var binding: ActivityHanqiBinding
    private var selectedCategory: HanqiCategory = HanqiCategory.ALL
    private var searchQuery: String = ""
    private var favoriteIds: Set<String> = emptySet()

    private lateinit var adapter: ToolsAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBarsHelper.setupEdgeToEdge(this)
        binding = ActivityHanqiBinding.inflate(layoutInflater)
        setContentView(binding.root)

        SystemBarsHelper.applyTopBarInsets(binding.appBarLayout)
        SystemBarsHelper.applyBottomInsetsPadding(binding.rvTools)

        setSupportActionBar(binding.toolbar)
        binding.toolbar.setNavigationOnClickListener { finish() }

        setupCategories()
        setupSearch()
        setupRecycler()
        refreshList()
        if (savedInstanceState == null && intent.getBooleanExtra("showPid", false)) showPixivPidDialog()
    }

    companion object {
        fun launchTool(context: Context, tool: HanqiTool) {
            when (tool.nativeRoute) {
                HanqiRepository.ROUTE_NATIVE_UNIT -> ToolsActivity.open(context, ToolsActivity.TAB_UNIT)
                HanqiRepository.ROUTE_NATIVE_RANDOM -> ToolsActivity.open(context, ToolsActivity.TAB_RANDOM)
                HanqiRepository.ROUTE_NATIVE_PIXIV -> context.startActivity(
                    Intent(context, HanqiActivity::class.java).putExtra("showPid", true))
                else -> BrowserActivity.open(context, tool.url, tool.title)
            }
        }
    }

    private fun setupCategories() {
        val group = binding.categoryChipGroup
        group.removeAllViews()
        HanqiCategory.entries.forEach { cat ->
            val chip = Chip(this).apply {
                id = View.generateViewId()
                text = cat.displayName
                isCheckable = true
                isCheckedIconVisible = false
                isChecked = cat == selectedCategory
                setOnClickListener {
                    selectedCategory = cat
                    refreshList()
                }
            }
            group.addView(chip)
        }
    }

    private fun setupSearch() {
        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                searchQuery = s?.toString()?.trim().orEmpty()
                refreshList()
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
    }

    private fun setupRecycler() {
        adapter = ToolsAdapter(
            onOpen = { openTool(it) },
            onToggleFavorite = { tool ->
                PreferencesManager.toggleHanqiFavorite(this, tool.id)
                refreshList()
            },
            onLongPress = { tool ->
                if (tool.isCustom) {
                    MaterialAlertDialogBuilder(this)
                        .setTitle("删除快捷方式")
                        .setMessage("确定删除「${tool.title}」？")
                        .setPositiveButton("删除") { _, _ ->
                            PreferencesManager.removeCustomHanqiTool(this, tool.id)
                            refreshList()
                        }
                        .setNegativeButton("取消", null)
                        .show()
                }
            }
        )
        binding.rvTools.layoutManager = GridLayoutManager(this, (resources.configuration.screenWidthDp / 175).coerceIn(2, 5))
        binding.rvTools.adapter = adapter
    }

    private fun refreshList() {
        favoriteIds = PreferencesManager.getHanqiFavoriteIds(this)
        val allTools = PreferencesManager.getCustomHanqiTools(this) + HanqiRepository.builtInTools
        val filtered = allTools.filter { tool ->
            val matchCat = when (selectedCategory) {
                HanqiCategory.ALL -> true
                HanqiCategory.FAVORITE -> favoriteIds.contains(tool.id)
                else -> tool.category == selectedCategory
            }
            val matchQuery = searchQuery.isBlank() ||
                tool.title.contains(searchQuery, ignoreCase = true) ||
                tool.description.contains(searchQuery, ignoreCase = true)
            matchCat && matchQuery
        }
        adapter.submit(filtered, favoriteIds)
        binding.tvEmpty.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun openTool(tool: HanqiTool) {
        Library.record(this, "link_" + tool.id)
        if (tool.nativeRoute == HanqiRepository.ROUTE_NATIVE_PIXIV) showPixivPidDialog()
        else launchTool(this, tool)
    }

    private fun showPixivPidDialog() {
        val pad = (20 * resources.displayMetrics.density).toInt()
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
        }
        val etPid = EditText(this).apply {
            hint = "作品 PID（纯数字）"
            inputType = InputType.TYPE_CLASS_NUMBER
            isSingleLine = true
        }
        val etPage = EditText(this).apply {
            hint = "页码（单图留空，多图填 1、2…）"
            inputType = InputType.TYPE_CLASS_NUMBER
            isSingleLine = true
        }
        container.addView(etPid)
        container.addView(etPage)

        fun buildPixivUrl(): Pair<String, String>? {
            val pid = etPid.text.toString().trim()
            if (pid.isBlank()) {
                Toast.makeText(this, "请输入 Pixiv 作品 PID", Toast.LENGTH_SHORT).show()
                return null
            }
            val page = etPage.text.toString().trim()
            val suffix = if (page.isNotBlank() && page != "0") "-$page" else ""
            return "https://pixiv.re/$pid$suffix.jpg" to "Pixiv_$pid$suffix"
        }

        MaterialAlertDialogBuilder(this)
            .setTitle("Pixiv 作品直达")
            .setView(container)
            .setPositiveButton("预览原图") { _, _ ->
                val (url, label) = buildPixivUrl() ?: return@setPositiveButton
                ImageViewerActivity.open(this, url, label)
            }
            .setNeutralButton("直接保存") { _, _ ->
                val (url, label) = buildPixivUrl() ?: return@setNeutralButton
                Toast.makeText(this, "正在保存原图…", Toast.LENGTH_SHORT).show()
                lifecycleScope.launch {
                    runCatching {
                        ImageSaver.saveImageToGallery(this@HanqiActivity, url, null, label)
                    }.onSuccess {
                        Toast.makeText(this@HanqiActivity, "已保存至相册 Pictures/之境/一图", Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                        Toast.makeText(this@HanqiActivity, "保存失败：${err.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun showAddCustomToolDialog() {
        val pad = (20 * resources.displayMetrics.density).toInt()
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
        }
        val etName = EditText(this).apply {
            hint = "名称"
            isSingleLine = true
        }
        val etUrl = EditText(this).apply {
            hint = "网址（例如 https://example.com）"
            isSingleLine = true
        }
        val etDesc = EditText(this).apply {
            hint = "简介（可选）"
            isSingleLine = true
        }
        container.addView(etName)
        container.addView(etUrl)
        container.addView(etDesc)

        MaterialAlertDialogBuilder(this)
            .setTitle("添加网址快捷方式")
            .setView(container)
            .setPositiveButton("添加") { _, _ ->
                val name = etName.text.toString().trim()
                val rawUrl = etUrl.text.toString().trim()
                if (name.isBlank() || rawUrl.isBlank()) {
                    Toast.makeText(this, "请填写名称与网址", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val url = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
                    rawUrl
                } else {
                    "https://$rawUrl"
                }
                val tool = HanqiTool(
                    id = "custom_${UUID.randomUUID().toString().take(8)}",
                    title = name,
                    description = etDesc.text.toString().trim().ifBlank { url },
                    url = url,
                    category = HanqiCategory.CREATIVE,
                    isCustom = true
                )
                PreferencesManager.addCustomHanqiTool(this, tool)
                refreshList()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_hanqi, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_add_tool) {
            showAddCustomToolDialog()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private class ToolsAdapter(
        private val onOpen: (HanqiTool) -> Unit,
        private val onToggleFavorite: (HanqiTool) -> Unit,
        private val onLongPress: (HanqiTool) -> Unit
    ) : RecyclerView.Adapter<ToolsAdapter.Holder>() {

        private var items: List<HanqiTool> = emptyList()
        private var favorites: Set<String> = emptySet()

        fun submit(newItems: List<HanqiTool>, favIds: Set<String>) {
            items = newItems
            favorites = favIds
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_hanqi_tool, parent, false)
            return Holder(view)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val tool = items[position]
            val ctx = holder.itemView.context
            holder.tvCategory.text = if (tool.nativeRoute != null) {
                "本地"
            } else if (tool.isCustom) {
                "自定义"
            } else {
                tool.category.displayName
            }
            holder.tvTitle.text = tool.title
            holder.tvDesc.text = tool.description

            val isFav = favorites.contains(tool.id)
            holder.btnFav.setImageResource(
                if (isFav) R.drawable.ic_vec_favorite else R.drawable.ic_vec_favorite_border
            )
            holder.btnFav.setColorFilter(
                ContextCompat.getColor(
                    ctx,
                    if (isFav) R.color.dangerColor else R.color.textColorSecondary
                )
            )
            holder.btnFav.setOnClickListener { onToggleFavorite(tool) }
            holder.itemView.setOnClickListener { onOpen(tool) }
            holder.itemView.setOnLongClickListener {
                onLongPress(tool)
                tool.isCustom
            }
        }

        override fun getItemCount(): Int = items.size

        class Holder(v: View) : RecyclerView.ViewHolder(v) {
            val tvCategory: TextView = v.findViewById(R.id.tvCategory)
            val tvTitle: TextView = v.findViewById(R.id.tvTitle)
            val tvDesc: TextView = v.findViewById(R.id.tvDesc)
            val btnFav: ImageButton = v.findViewById(R.id.btnFav)
        }
    }
}
