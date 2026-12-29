package org.eang.realm.ui.yiyou

import android.content.Context
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import org.eang.realm.R
import org.eang.realm.core.ui.SystemBarsHelper
import org.eang.realm.data.model.GameCategory
import org.eang.realm.data.model.GameItem
import org.eang.realm.data.repository.YiyouRepository
import org.eang.realm.databinding.ActivityYiyouBinding
import org.eang.realm.databinding.ItemYiyouGameBinding
import org.eang.realm.ui.browser.BrowserActivity
import org.eang.realm.ui.main.Library

class YiyouActivity : AppCompatActivity() {
    private lateinit var binding: ActivityYiyouBinding
    private val adapter = Games()
    private var filter = "全部"
    private var stars = emptySet<String>()
    private var recent = emptyList<String>()

    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()

    companion object {
        fun play(context: Context, game: GameItem) {
            Library.record(context, game.id)
            val native = when (game.nativeRoute) {
                YiyouRepository.ROUTE_GOMOKU -> GomokuActivity::class.java
                YiyouRepository.ROUTE_2048 -> Game2048Activity::class.java
                YiyouRepository.ROUTE_MINESWEEPER -> MinesweeperActivity::class.java
                YiyouRepository.ROUTE_SNAKE -> SnakeActivity::class.java
                else -> null
            }
            when {
                native != null -> context.startActivity(Intent(context, native))
                game.id == "cubk_library" -> BrowserActivity.open(context, game.url, game.title)
                else -> ImmersiveGameActivity.open(
                    context, game.url, game.title, game.preferLandscape,
                    game.fallbackUrl, game.needsGamepad, game.id
                )
            }
        }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        SystemBarsHelper.setupEdgeToEdge(this)
        binding = ActivityYiyouBinding.inflate(layoutInflater)
        setContentView(binding.root)
        SystemBarsHelper.applyTopBarInsets(binding.appBarLayout)
        SystemBarsHelper.applyBottomInsetsPadding(binding.rvGames)
        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.saves.setOnClickListener { BrowserActivity.open(this, "https://cubk.cn/games/saves", "B Games 存档") }
        binding.rvGames.layoutManager = LinearLayoutManager(this)
        binding.rvGames.adapter = adapter
        filter = state?.getString("filter") ?: "全部"
        listOf("全部", "B Games", "最近", "收藏", "离线", "休闲益智", "创意街机").forEach { label ->
            binding.gameCatGroup.addView(Chip(this).apply {
                text = label
                isCheckable = true
                isCheckedIconVisible = false
                isChecked = filter == label
                setOnClickListener { filter = label; refresh(true) }
            })
        }
        binding.clear.setOnClickListener { binding.search.text.clear() }
        binding.search.doAfterTextChanged { refresh(true) }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("filter", filter)
    }

    override fun onResume() {
        super.onResume()
        refresh(false)
    }

    private fun categoryColors(category: GameCategory): Pair<Int, Int> = when (category) {
        GameCategory.NATIVE -> R.color.accentGalleryBg to R.color.accentGallery
        GameCategory.CUBK -> R.color.accentYiyouBg to R.color.accentYiyou
        GameCategory.CASUAL -> R.color.accentYituBg to R.color.accentYitu
        GameCategory.ARCADE -> R.color.accentYanyinBg to R.color.accentYanyin
        GameCategory.ALL -> R.color.brandPrimaryContainer to R.color.brandPrimary
    }

    private fun refresh(reset: Boolean) {
        val q = binding.search.text.toString().trim()
        binding.clear.isVisible = q.isNotEmpty()
        stars = Library.favorites(this)
        recent = Library.recent(this)
        val all = YiyouRepository.games
        val byId = all.associateBy { it.id }
        val recentGames = if (Library.historyEnabled(this)) recent.mapNotNull(byId::get).take(8) else emptyList()

        val items = when (filter) {
            "全部" -> all
            "最近" -> recentGames
            "收藏" -> all.filter { it.id in stars }
            "B Games" -> all.filter { it.category == GameCategory.CUBK }
            "离线" -> all.filter { it.category == GameCategory.NATIVE }
            else -> all.filter { it.category.displayName == filter }
        }.filter { game ->
            listOf(
                game.title, game.id, game.subtitle, game.badge,
                game.category.displayName, game.profile().controls.title,
                if (game.profile().controls == Controls.TOUCH) "触屏" else "手柄"
            ).any { it.contains(q, ignoreCase = true) }
        }
        adapter.recentStrip = if (filter == "全部" && q.isEmpty()) recentGames else emptyList()
        adapter.items = items
        adapter.notifyDataSetChanged()
        if (reset) binding.rvGames.scrollToPosition(0)
        binding.empty.isVisible = items.isEmpty()
        binding.empty.text = when {
            q.isNotEmpty() -> "没有匹配的游戏，试试其他关键词或分类"
            filter == "收藏" -> "点游戏旁的爱心，收藏喜欢的游戏"
            !Library.historyEnabled(this) -> "可在「我的」开启使用记录"
            else -> "玩过的游戏会出现在这里"
        }
    }

    private fun showGameSheet(game: GameItem) {
        val profile = game.profile()
        val settings = getSharedPreferences("controls_" + game.id, MODE_PRIVATE)
        var isLandscape = settings.getBoolean("landscape", game.preferLandscape)
        val savedScheme = settings.getString("scheme", profile.controls.name)
        var scheme = Controls.entries.firstOrNull { it.name == savedScheme } ?: profile.controls
        var fav = game.id in stars
        val (bgRes, accentRes) = categoryColors(game.category)

        val dialog = BottomSheetDialog(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(getColor(R.color.surfaceCard))
                val r = dp(24).toFloat()
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
            }
            setPadding(dp(20), dp(14), dp(20), dp(26))
        }

        // Subtle drag handle
        root.addView(android.view.View(this).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(999).toFloat()
                setColor(getColor(R.color.surfaceStroke))
            }
        }, LinearLayout.LayoutParams(dp(36), dp(4)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = dp(16)
        })

        // Header row: badge + title + favorite
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val iconFrame = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(getColor(bgRes))
                setStroke(dp(1), getColor(R.color.surfaceStroke))
            }
            addView(ImageView(context).apply {
                setImageResource(gameArt(game))
                val p = dp(9)
                setPadding(p, p, p, p)
            }, FrameLayout.LayoutParams(-1, -1))
        }
        header.addView(iconFrame, dp(56), dp(56))

        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), 0, dp(8), 0)
            addView(TextView(context).apply {
                text = game.title
                textSize = 18f
                paint.isFakeBoldText = true
                setTextColor(getColor(R.color.textColorPrimary))
            })
            addView(TextView(context).apply {
                text = game.badge.ifBlank { game.category.displayName }
                textSize = 11.5f
                paint.isFakeBoldText = true
                setTextColor(getColor(accentRes))
                background = GradientDrawable().apply {
                    cornerRadius = dp(999).toFloat()
                    setColor(getColor(bgRes))
                }
                setPadding(dp(8), dp(2), dp(8), dp(2))
            }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(5) })
        }
        header.addView(titleCol, LinearLayout.LayoutParams(0, -2, 1f))

        val btnFav = ImageButton(this).apply {
            background = null
            setImageResource(if (fav) R.drawable.ic_vec_favorite else R.drawable.nav_save)
            setColorFilter(getColor(if (fav) R.color.dangerColor else R.color.textColorSecondary))
            setOnClickListener {
                Library.toggle(this@YiyouActivity, game.id)
                fav = !fav
                setImageResource(if (fav) R.drawable.ic_vec_favorite else R.drawable.nav_save)
                setColorFilter(getColor(if (fav) R.color.dangerColor else R.color.textColorSecondary))
                refresh(false)
            }
        }
        header.addView(btnFav, dp(40), dp(40))
        root.addView(header)

        // Description & Controls Hint box
        val hintBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = getDrawable(R.drawable.bg_result_box)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            addView(TextView(context).apply {
                text = game.subtitle
                textSize = 13.5f
                setTextColor(getColor(R.color.textColorPrimary))
            })
            addView(TextView(context).apply {
                text = profile.hint
                textSize = 12.5f
                setTextColor(getColor(R.color.textColorSecondary))
                setPadding(0, dp(6), 0, 0)
            })
        }
        root.addView(hintBox, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })

        // Interactive Orientation Switcher
        root.addView(TextView(this).apply {
            text = "屏幕方向"
            textSize = 12.5f
            paint.isFakeBoldText = true
            setTextColor(getColor(R.color.textColorSecondary))
        }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(16); bottomMargin = dp(8) })

        val orientTrack = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = getDrawable(R.drawable.bg_segmented_track)
            setPadding(dp(3), dp(3), dp(3), dp(3))
        }
        lateinit var btnLand: TextView
        lateinit var btnPort: TextView
        fun renderOrient() {
            btnLand.apply {
                paint.isFakeBoldText = isLandscape
                setTextColor(getColor(if (isLandscape) R.color.brandPrimary else R.color.textColorSecondary))
                background = if (isLandscape) getDrawable(R.drawable.bg_segmented_active) else null
            }
            btnPort.apply {
                paint.isFakeBoldText = !isLandscape
                setTextColor(getColor(if (!isLandscape) R.color.brandPrimary else R.color.textColorSecondary))
                background = if (!isLandscape) getDrawable(R.drawable.bg_segmented_active) else null
            }
        }
        btnLand = TextView(this).apply {
            text = "横屏体验"
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(8))
            setOnClickListener {
                isLandscape = true
                settings.edit().putBoolean("landscape", true).apply()
                renderOrient()
                refresh(false)
            }
        }
        btnPort = TextView(this).apply {
            text = "竖屏体验"
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(8))
            setOnClickListener {
                isLandscape = false
                settings.edit().putBoolean("landscape", false).apply()
                renderOrient()
                refresh(false)
            }
        }
        orientTrack.addView(btnLand, LinearLayout.LayoutParams(0, -2, 1f))
        orientTrack.addView(btnPort, LinearLayout.LayoutParams(0, -2, 1f))
        renderOrient()
        root.addView(orientTrack)

        // Interactive Gamepad Scheme Picker
        root.addView(TextView(this).apply {
            text = "控制方案（游戏内随时可调）"
            textSize = 12.5f
            paint.isFakeBoldText = true
            setTextColor(getColor(R.color.textColorSecondary))
        }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(16); bottomMargin = dp(8) })

        val isBGame = game.category == GameCategory.CUBK
        val availableSchemes = Controls.entries.filter { it != Controls.WEB || isBGame }
        val chipGroup = ChipGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
            chipSpacingHorizontal = dp(6)
            chipSpacingVertical = dp(4)
        }
        availableSchemes.forEach { c ->
            chipGroup.addView(Chip(this).apply {
                text = c.title
                isCheckable = true
                isCheckedIconVisible = false
                isChecked = c == scheme
                setOnClickListener {
                    scheme = c
                    settings.edit().putString("scheme", c.name).apply()
                    refresh(false)
                }
            })
        }
        root.addView(chipGroup)

        // Launch CTA
        val btnLaunch = MaterialButton(this).apply {
            text = "启动游戏"
            textSize = 15f
            cornerRadius = dp(16)
            setIconResource(R.drawable.ic_vec_play)
            iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
            setOnClickListener {
                dialog.dismiss()
                play(this@YiyouActivity, game)
            }
        }
        root.addView(btnLaunch, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(18) })

        dialog.setContentView(root)
        dialog.show()
    }

    private class ResumeHolder(val container: LinearLayout) : RecyclerView.ViewHolder(container)
    private class GameHolder(val b: ItemYiyouGameBinding) : RecyclerView.ViewHolder(b.root)

    private inner class Games : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        var recentStrip = listOf<GameItem>()
        var items = listOf<GameItem>()

        private val hasStrip get() = recentStrip.isNotEmpty()
        override fun getItemCount() = items.size + if (hasStrip) 1 else 0
        override fun getItemViewType(position: Int) = if (hasStrip && position == 0) 0 else 1

        override fun onCreateViewHolder(parent: ViewGroup, type: Int): RecyclerView.ViewHolder =
            if (type == 0) ResumeHolder(LinearLayout(this@YiyouActivity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = RecyclerView.LayoutParams(-1, -2)
            })
            else GameHolder(ItemYiyouGameBinding.inflate(layoutInflater, parent, false))

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            if (holder is ResumeHolder) {
                bindResumeStrip(holder.container)
                return
            }
            val game = items[position - if (hasStrip) 1 else 0]
            bindGameCard((holder as GameHolder).b, game)
        }

        private fun bindResumeStrip(container: LinearLayout) {
            container.removeAllViews()
            container.setPadding(0, dp(2), 0, dp(12))
            container.addView(TextView(this@YiyouActivity).apply {
                text = "继续游玩"
                textSize = 14f
                paint.isFakeBoldText = true
                setTextColor(getColor(R.color.textColorSecondary))
                setPadding(dp(2), 0, 0, dp(8))
            })
            val scroll = HorizontalScrollView(this@YiyouActivity).apply { isHorizontalScrollBarEnabled = false }
            val row = LinearLayout(this@YiyouActivity).apply { orientation = LinearLayout.HORIZONTAL }
            recentStrip.forEach { game ->
                val (bgRes, _) = categoryColors(game.category)
                val chipCard = LinearLayout(this@YiyouActivity).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    background = getDrawable(R.drawable.bg_list_item)
                    setPadding(dp(10), dp(8), dp(14), dp(8))
                    val iconWrap = FrameLayout(context).apply {
                        background = GradientDrawable().apply {
                            cornerRadius = dp(10).toFloat()
                            setColor(getColor(bgRes))
                        }
                        addView(ImageView(context).apply {
                            setImageResource(gameArt(game))
                            val p = dp(6)
                            setPadding(p, p, p, p)
                        }, FrameLayout.LayoutParams(-1, -1))
                    }
                    addView(iconWrap, dp(34), dp(34))
                    addView(TextView(context).apply {
                        text = game.title
                        textSize = 13f
                        paint.isFakeBoldText = true
                        setTextColor(getColor(R.color.textColorPrimary))
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        setPadding(dp(9), 0, 0, 0)
                    })
                    setOnClickListener { play(this@YiyouActivity, game) }
                }
                row.addView(chipCard, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) })
            }
            scroll.addView(row)
            container.addView(scroll)
        }

        private fun bindGameCard(b: ItemYiyouGameBinding, game: GameItem) = with(b) {
            val profile = game.profile()
            val fav = game.id in stars
            val settings = getSharedPreferences("controls_" + game.id, MODE_PRIVATE)
            val layout = settings.getBoolean("landscape", game.preferLandscape)
            val controls = settings.getString("scheme", profile.controls.name)
            val (bgRes, accentRes) = categoryColors(game.category)

            artFrame.background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(getColor(bgRes))
                setStroke(dp(1), getColor(R.color.surfaceStroke))
            }
            art.setImageResource(gameArt(game))
            title.text = game.title
            detail.text = game.subtitle

            badge.text = when {
                game.nativeRoute != null -> "原生离线"
                game.id == "cubk_library" -> "B Games 目录"
                else -> game.badge.ifBlank { game.category.displayName }
            }
            badge.setTextColor(getColor(accentRes))
            badge.background = GradientDrawable().apply {
                cornerRadius = dp(999).toFloat()
                setColor(getColor(bgRes))
            }

            if (game.nativeRoute == null && game.id != "cubk_library") {
                metaPill.isVisible = true
                metaPill.text = (if (layout) "横屏" else "竖屏") + " · " +
                    (if (controls == Controls.TOUCH.name) "触屏" else "手柄")
            } else {
                metaPill.isVisible = false
            }

            star.contentDescription = if (fav) "取消收藏" else "收藏"
            star.setImageResource(if (fav) R.drawable.ic_vec_favorite else R.drawable.nav_save)
            star.setColorFilter(getColor(if (fav) R.color.dangerColor else R.color.textColorSecondary))
            star.setOnClickListener { Library.toggle(this@YiyouActivity, game.id); refresh(false) }

            val isRecent = game.id in recent
            play.text = when {
                game.id == "cubk_library" -> "浏览"
                isRecent -> "继续"
                else -> "启动"
            }
            play.background = GradientDrawable().apply {
                cornerRadius = dp(999).toFloat()
                setColor(getColor(if (isRecent) R.color.brandPrimaryContainer else R.color.brandPrimary))
            }
            play.setTextColor(getColor(if (isRecent) R.color.brandOnPrimaryContainer else R.color.brandOnPrimary))
            play.setOnClickListener { play(this@YiyouActivity, game) }

            root.setOnClickListener {
                if (game.nativeRoute != null || game.id == "cubk_library") play(this@YiyouActivity, game)
                else showGameSheet(game)
            }
        }
    }
}
