package org.eang.realm.ui.tools

import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import org.eang.realm.R
import org.eang.realm.core.download.DownloadStatus
import org.eang.realm.core.download.DownloadTask
import org.eang.realm.core.download.RealmDownloadManager
import org.eang.realm.core.ui.SystemBarsHelper
import org.eang.realm.databinding.ActivityDownloadsBinding
import org.eang.realm.ui.yitu.ImageViewerActivity

class DownloadManagerActivity : AppCompatActivity() {

    private lateinit var binding: ActivityDownloadsBinding
    private lateinit var adapter: DownloadAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBarsHelper.setupEdgeToEdge(this)
        binding = ActivityDownloadsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        SystemBarsHelper.applyTopBarInsets(binding.appBarLayout)
        SystemBarsHelper.applyBottomInsetsPadding(binding.rvDownloads)

        setSupportActionBar(binding.toolbar)
        binding.toolbar.setNavigationOnClickListener { finish() }

        RealmDownloadManager.init(this)
        adapter = DownloadAdapter(
            onPrimaryAction = { handlePrimaryAction(it) },
            onDelete = { promptDelete(it) }
        )
        binding.rvDownloads.layoutManager = LinearLayoutManager(this)
        binding.rvDownloads.adapter = adapter

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                RealmDownloadManager.tasks.collect { list ->
                    adapter.submit(list)
                    binding.tvEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
                }
            }
        }
    }

    private fun handlePrimaryAction(task: DownloadTask) {
        when (task.status) {
            DownloadStatus.RUNNING, DownloadStatus.QUEUED -> {
                RealmDownloadManager.cancel(this, task.id)
            }
            DownloadStatus.FAILED, DownloadStatus.CANCELLED -> {
                RealmDownloadManager.retry(this, task.id)
            }
            DownloadStatus.COMPLETED -> {
                if (task.mimeType.startsWith("image/") && task.localUri.isNotBlank()) {
                    ImageViewerActivity.open(this, task.localUri, task.fileName, isLocal = true)
                } else {
                    val ok = RealmDownloadManager.openDownloadedFile(this, task)
                    if (!ok) Toast.makeText(this, "无法打开该文件或文件已移动", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun promptDelete(task: DownloadTask) {
        MaterialAlertDialogBuilder(this)
            .setTitle("移除下载记录")
            .setMessage("选择移除「${task.fileName}」的方式：")
            .setPositiveButton("仅删记录") { _, _ ->
                RealmDownloadManager.remove(this, task.id, deleteFile = false)
            }
            .setNeutralButton("同时删文件") { _, _ ->
                RealmDownloadManager.remove(this, task.id, deleteFile = true)
            }
            .setNegativeButton("取消", null)
            .show()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menu.add(0, 1, 0, "清空已完成").setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == 1) {
            RealmDownloadManager.clearCompleted(this)
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private class DownloadAdapter(
        private val onPrimaryAction: (DownloadTask) -> Unit,
        private val onDelete: (DownloadTask) -> Unit
    ) : RecyclerView.Adapter<DownloadAdapter.Holder>() {

        private var items: List<DownloadTask> = emptyList()

        fun submit(list: List<DownloadTask>) {
            items = list
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_download_task, parent, false)
            return Holder(view)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val task = items[position]
            val ctx = holder.itemView.context
            holder.tvFileName.text = task.fileName

            when (task.status) {
                DownloadStatus.QUEUED -> {
                    holder.tvBadge.text = "排队中"
                    holder.tvBadge.setTextColor(ContextCompat.getColor(ctx, R.color.textColorSecondary))
                    holder.progress.visibility = View.VISIBLE
                    holder.progress.isIndeterminate = true
                    holder.tvMeta.text = "等待连接…"
                    holder.btnAction.text = "取消"
                }
                DownloadStatus.RUNNING -> {
                    val pct = task.progressPercent
                    holder.tvBadge.text = if (pct >= 0) "$pct%" else "下载中"
                    holder.tvBadge.setTextColor(ContextCompat.getColor(ctx, R.color.brandPrimary))
                    holder.progress.visibility = View.VISIBLE
                    holder.progress.isIndeterminate = pct < 0
                    if (pct >= 0) holder.progress.progress = pct
                    val speed = if (task.speedBytesPerSec > 0) " · ${RealmDownloadManager.formatBytes(task.speedBytesPerSec)}/s" else ""
                    val total = if (task.totalBytes > 0) " / ${RealmDownloadManager.formatBytes(task.totalBytes)}" else ""
                    holder.tvMeta.text = "${RealmDownloadManager.formatBytes(task.downloadedBytes)}$total$speed"
                    holder.btnAction.text = "取消"
                }
                DownloadStatus.COMPLETED -> {
                    holder.tvBadge.text = "已完成"
                    holder.tvBadge.setTextColor(ContextCompat.getColor(ctx, R.color.successColor))
                    holder.progress.visibility = View.GONE
                    holder.tvMeta.text = RealmDownloadManager.formatBytes(task.downloadedBytes)
                    holder.btnAction.text = if (task.fileName.endsWith(".apk", true)) "安装" else "打开"
                }
                DownloadStatus.FAILED -> {
                    holder.tvBadge.text = "失败"
                    holder.tvBadge.setTextColor(ContextCompat.getColor(ctx, R.color.dangerColor))
                    holder.progress.visibility = View.GONE
                    holder.tvMeta.text = task.errorMessage.ifBlank { "网络异常" }
                    holder.btnAction.text = "重试"
                }
                DownloadStatus.CANCELLED -> {
                    holder.tvBadge.text = "已取消"
                    holder.tvBadge.setTextColor(ContextCompat.getColor(ctx, R.color.textColorSecondary))
                    holder.progress.visibility = View.GONE
                    holder.tvMeta.text = "任务已停止"
                    holder.btnAction.text = "重试"
                }
            }

            holder.btnAction.setOnClickListener { onPrimaryAction(task) }
            holder.btnDelete.setOnClickListener { onDelete(task) }
        }

        override fun getItemCount(): Int = items.size

        class Holder(v: View) : RecyclerView.ViewHolder(v) {
            val tvFileName: TextView = v.findViewById(R.id.tvFileName)
            val tvBadge: TextView = v.findViewById(R.id.tvStatusBadge)
            val progress: ProgressBar = v.findViewById(R.id.progressBar)
            val tvMeta: TextView = v.findViewById(R.id.tvMeta)
            val btnAction: MaterialButton = v.findViewById(R.id.btnAction)
            val btnDelete: MaterialButton = v.findViewById(R.id.btnDelete)
        }
    }
}
