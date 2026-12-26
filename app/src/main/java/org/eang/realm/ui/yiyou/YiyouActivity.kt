package org.eang.realm.ui.yiyou

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.chip.Chip
import org.eang.realm.R
import org.eang.realm.core.ui.SystemBarsHelper
import org.eang.realm.data.model.GameCategory
import org.eang.realm.data.model.GameItem
import org.eang.realm.data.repository.YiyouRepository
import org.eang.realm.databinding.ActivityYiyouBinding

class YiyouActivity : AppCompatActivity() {

    private lateinit var binding: ActivityYiyouBinding
    private var selectedCategory = GameCategory.ALL
    private lateinit var adapter: GameAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBarsHelper.setupEdgeToEdge(this)
        binding = ActivityYiyouBinding.inflate(layoutInflater)
        setContentView(binding.root)

        SystemBarsHelper.applyTopBarInsets(binding.appBarLayout)
        SystemBarsHelper.applyBottomInsetsPadding(binding.rvGames)

        setSupportActionBar(binding.toolbar)
        binding.toolbar.setNavigationOnClickListener { finish() }

        setupCategories()
        setupGrid()
        refreshList()
    }

    private fun setupCategories() {
        val group = binding.gameCatGroup
        group.removeAllViews()
        GameCategory.entries.forEach { cat ->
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

    private fun setupGrid() {
        adapter = GameAdapter { item -> openGame(item) }
        binding.rvGames.layoutManager = GridLayoutManager(this, 2)
        binding.rvGames.adapter = adapter
    }

    private fun refreshList() {
        val list = if (selectedCategory == GameCategory.ALL) {
            YiyouRepository.games
        } else {
            YiyouRepository.games.filter { it.category == selectedCategory }
        }
        adapter.submit(list)
    }

    private fun openGame(item: GameItem) {
        when (item.nativeRoute) {
            YiyouRepository.ROUTE_GOMOKU ->
                startActivity(Intent(this, GomokuActivity::class.java))
            YiyouRepository.ROUTE_2048 ->
                startActivity(Intent(this, Game2048Activity::class.java))
            YiyouRepository.ROUTE_MINESWEEPER ->
                startActivity(Intent(this, MinesweeperActivity::class.java))
            YiyouRepository.ROUTE_SNAKE ->
                startActivity(Intent(this, SnakeActivity::class.java))
            else -> ImmersiveGameActivity.open(
                context = this,
                url = item.url,
                title = item.title,
                preferLandscape = item.preferLandscape,
                fallbackUrl = item.fallbackUrl,
                showGamepad = item.needsGamepad
            )
        }
    }

    private class GameAdapter(
        private val onClick: (GameItem) -> Unit
    ) : RecyclerView.Adapter<GameAdapter.Holder>() {

        private var items: List<GameItem> = emptyList()

        fun submit(list: List<GameItem>) {
            items = list
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_yiyou_game, parent, false)
            return Holder(view)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val item = items[position]
            val ctx = holder.itemView.context
            holder.tvTitle.text = item.title
            holder.tvSubtitle.text = item.subtitle
            holder.tvBadge.text = item.badge.ifBlank { item.category.displayName }

            val (bgRes, fgRes) = when (item.category) {
                GameCategory.NATIVE -> R.color.accentYiyouBg to R.color.accentYiyou
                GameCategory.CUBK -> R.color.accentYituBg to R.color.accentYitu
                GameCategory.CASUAL -> R.color.accentGalleryBg to R.color.accentGallery
                else -> R.color.accentYanyinBg to R.color.accentYanyin
            }
            holder.tvBadge.backgroundTintList = ContextCompat.getColorStateList(ctx, bgRes)
            holder.tvBadge.setTextColor(ContextCompat.getColor(ctx, fgRes))
            holder.itemView.setOnClickListener { onClick(item) }
        }

        override fun getItemCount(): Int = items.size

        class Holder(v: View) : RecyclerView.ViewHolder(v) {
            val tvBadge: TextView = v.findViewById(R.id.tvBadge)
            val tvTitle: TextView = v.findViewById(R.id.tvTitle)
            val tvSubtitle: TextView = v.findViewById(R.id.tvSubtitle)
        }
    }
}
