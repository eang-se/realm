package org.eang.realm.ui.yanyin

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.tabs.TabLayout
import kotlinx.coroutines.launch
import org.eang.realm.R
import org.eang.realm.core.storage.PreferencesManager
import org.eang.realm.core.ui.SystemBarsHelper
import org.eang.realm.data.model.EssayItem
import org.eang.realm.data.model.QuoteItem
import org.eang.realm.data.repository.YanyinRepository
import org.eang.realm.databinding.ActivityYanyinBinding
import org.eang.realm.ui.browser.BrowserActivity

class YanyinActivity : AppCompatActivity() {

    private lateinit var binding: ActivityYanyinBinding
    private val repository = YanyinRepository()
    private val soundEngine = AmbientSoundEngine()

    private var selectedCatCode = ""
    private var currentQuote: QuoteItem? = null
    private var currentEssay: EssayItem? = null
    private var essayIsPoem = true
    private var essayFontSizeSp = 16f
    private var essayLoadedOnce = false

    private val soundCardViews = mutableMapOf<AmbientSoundEngine.Preset, Pair<MaterialCardView, ImageView>>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBarsHelper.setupEdgeToEdge(this)
        binding = ActivityYanyinBinding.inflate(layoutInflater)
        setContentView(binding.root)

        SystemBarsHelper.applyTopBarInsets(binding.appBarLayout)
        SystemBarsHelper.applyBottomInsetsPadding(binding.contentContainer)

        setSupportActionBar(binding.toolbar)
        binding.toolbar.setNavigationOnClickListener { finish() }

        setupTabs()
        setupQuoteTab()
        setupEssayTab()
        setupAudioTab()
        val start = savedInstanceState?.getInt("section") ?: intent.getIntExtra("section", 0)
        binding.tabLayout.getTabAt(start)?.select()
        if (start == 0) loadQuote()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("section", binding.tabLayout.selectedTabPosition)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        soundEngine.stop()
        super.onDestroy()
    }

    private fun setupTabs() {
        listOf("碎语", "文章", "怡音").forEach { title ->
            binding.tabLayout.addTab(binding.tabLayout.newTab().setText(title))
        }
        binding.tabLayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                binding.panelQuote.visibility = if (tab.position == 0) View.VISIBLE else View.GONE
                binding.panelEssay.visibility = if (tab.position == 1) View.VISIBLE else View.GONE
                binding.panelAudio.visibility = if (tab.position == 2) View.VISIBLE else View.GONE
                if (tab.position == 0 && currentQuote == null) loadQuote()
                if (tab.position == 1 && !essayLoadedOnce) {
                    essayLoadedOnce = true
                    loadEssay()
                }
            }
            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })
    }

    private fun setupQuoteTab() {
        val group = binding.quoteCatGroup
        group.removeAllViews()
        repository.quoteCategories.forEach { cat ->
            val chip = Chip(this).apply {
                id = View.generateViewId()
                text = cat.label
                isCheckable = true
                isCheckedIconVisible = false
                isChecked = cat.code == selectedCatCode
                setOnClickListener {
                    selectedCatCode = cat.code
                    loadQuote()
                }
            }
            group.addView(chip)
        }

        binding.btnNextQuote.setOnClickListener { loadQuote() }
        binding.btnCopyQuote.setOnClickListener {
            val q = currentQuote ?: return@setOnClickListener
            copyText(formatQuoteForShare(q))
        }
        binding.btnFavQuote.setOnClickListener {
            val q = currentQuote ?: return@setOnClickListener
            val added = PreferencesManager.toggleFavoriteQuote(this, q)
            renderQuoteFavoriteState(added)
            Toast.makeText(this, if (added) "已收藏该语录" else "已取消收藏", Toast.LENGTH_SHORT).show()
        }
        binding.btnShareQuote.setOnClickListener {
            val q = currentQuote ?: return@setOnClickListener
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, formatQuoteForShare(q))
            }
            startActivity(Intent.createChooser(intent, "分享语录"))
        }
    }

    private fun loadQuote() {
        binding.progressQuote.visibility = View.VISIBLE
        binding.btnNextQuote.isEnabled = false
        lifecycleScope.launch {
            runCatching { repository.fetchHitokoto(selectedCatCode) }
                .onSuccess { q ->
                    currentQuote = q
                    binding.tvQuoteBadge.text = q.category
                    binding.tvQuoteBody.text = q.text
                    binding.tvQuoteMeta.text = buildQuoteMeta(q)
                    renderQuoteFavoriteState(PreferencesManager.isQuoteFavorited(this@YanyinActivity, q))
                }
                .onFailure {
                    Toast.makeText(this@YanyinActivity, "语录获取失败", Toast.LENGTH_SHORT).show()
                }
            binding.progressQuote.visibility = View.GONE
            binding.btnNextQuote.isEnabled = true
        }
    }

    private fun buildQuoteMeta(q: QuoteItem): String {
        val parts = mutableListOf<String>()
        if (q.source.isNotBlank()) parts += "《${q.source}》"
        if (q.author.isNotBlank()) parts += q.author
        return if (parts.isEmpty()) "—— 一言" else "—— ${parts.joinToString(" · ")}"
    }

    private fun formatQuoteForShare(q: QuoteItem): String =
        "「${q.text}」\n${buildQuoteMeta(q)}"

    private fun renderQuoteFavoriteState(fav: Boolean) {
        binding.btnFavQuote.setImageResource(
            if (fav) R.drawable.ic_vec_favorite else R.drawable.ic_vec_favorite_border
        )
        binding.btnFavQuote.setColorFilter(
            ContextCompat.getColor(this, if (fav) R.color.dangerColor else R.color.textColorPrimary)
        )
    }

    private fun setupEssayTab() {
        binding.chipModePoem.setOnClickListener {
            essayIsPoem = true
            loadEssay()
        }
        binding.chipModeEssay.setOnClickListener {
            essayIsPoem = false
            loadEssay()
        }
        binding.btnFontSmall.setOnClickListener {
            essayFontSizeSp = (essayFontSizeSp - 1.5f).coerceAtLeast(13f)
            binding.tvEssayContent.textSize = essayFontSizeSp
        }
        binding.btnFontLarge.setOnClickListener {
            essayFontSizeSp = (essayFontSizeSp + 1.5f).coerceAtMost(24f)
            binding.tvEssayContent.textSize = essayFontSizeSp
        }
        binding.btnNextEssay.setOnClickListener { loadEssay() }
        binding.btnCopyEssay.setOnClickListener {
            val e = currentEssay ?: return@setOnClickListener
            copyText("${e.title}\n${e.author}\n\n${e.content}")
        }
    }

    private fun loadEssay() {
        binding.btnNextEssay.isEnabled = false
        lifecycleScope.launch {
            runCatching {
                if (essayIsPoem) repository.fetchPoem() else repository.fetchEssay()
            }.onSuccess { essay ->
                currentEssay = essay
                binding.tvEssayTitle.text = essay.title
                binding.tvEssayAuthor.text = essay.author
                binding.tvEssayOrigin.text = essay.origin
                binding.tvEssayContent.text = essay.content
                binding.tvEssayContent.gravity = if (essay.isPoem) Gravity.CENTER_HORIZONTAL else Gravity.START
            }.onFailure {
                Toast.makeText(this@YanyinActivity, "文章加载失败", Toast.LENGTH_SHORT).show()
            }
            binding.btnNextEssay.isEnabled = true
        }
    }

    private fun setupAudioTab() {
        val container = binding.soundCardsContainer
        container.removeAllViews()
        soundCardViews.clear()
        val dp = resources.displayMetrics.density

        AmbientSoundEngine.Preset.entries.forEach { preset ->
            val card = MaterialCardView(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (10 * dp).toInt() }
                radius = 18 * dp
                cardElevation = 0f
                setCardBackgroundColor(ContextCompat.getColor(this@YanyinActivity, R.color.surfaceCard))
                strokeColor = ContextCompat.getColor(this@YanyinActivity, R.color.surfaceStroke)
                strokeWidth = (1 * dp).toInt()
                isClickable = true
                isFocusable = true
            }
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                val p = (16 * dp).toInt()
                setPadding(p, p, p, p)
            }
            val textCol = LinearLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                orientation = LinearLayout.VERTICAL
            }
            val tvTitle = TextView(this).apply {
                text = preset.title
                textSize = 15f
                setTextColor(ContextCompat.getColor(this@YanyinActivity, R.color.textColorPrimary))
                paint.isFakeBoldText = true
            }
            val tvSub = TextView(this).apply {
                text = preset.subtitle
                textSize = 12f
                setTextColor(ContextCompat.getColor(this@YanyinActivity, R.color.textColorSecondary))
                setPadding(0, (2 * dp).toInt(), 0, 0)
            }
            textCol.addView(tvTitle)
            textCol.addView(tvSub)

            val ivPlay = ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams((36 * dp).toInt(), (36 * dp).toInt())
                val pad = (6 * dp).toInt()
                setPadding(pad, pad, pad, pad)
                setImageResource(R.drawable.ic_vec_play)
                setColorFilter(ContextCompat.getColor(this@YanyinActivity, R.color.accentYanyin))
            }

            row.addView(textCol)
            row.addView(ivPlay)
            card.addView(row)
            card.setOnClickListener {
                soundEngine.toggle(preset)
                refreshSoundCardStates()
            }
            container.addView(card)
            soundCardViews[preset] = card to ivPlay
        }

        binding.seekVolume.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                soundEngine.setVolume(progress / 100f)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        binding.cardMusicNetease.setOnClickListener {
            BrowserActivity.open(this, "https://patatap.com/", "Patatap 声光乐器")
        }
        binding.cardMusicMikutap.setOnClickListener {
            BrowserActivity.open(this, "https://aidn.jp/mikutap/", "Mikutap")
        }
    }

    private fun refreshSoundCardStates() {
        val active = soundEngine.activePreset()
        soundCardViews.forEach { (preset, pair) ->
            val (card, icon) = pair
            val isOn = preset == active
            card.setCardBackgroundColor(
                ContextCompat.getColor(
                    this,
                    if (isOn) R.color.accentYanyinBg else R.color.surfaceCard
                )
            )
            card.strokeColor = ContextCompat.getColor(
                this,
                if (isOn) R.color.accentYanyin else R.color.surfaceStroke
            )
            icon.setImageResource(if (isOn) R.drawable.ic_vec_pause else R.drawable.ic_vec_play)
        }
    }

    private fun showFavoriteQuotesDialog() {
        val favs = PreferencesManager.getFavoriteQuotes(this)
        if (favs.isEmpty()) {
            Toast.makeText(this, "暂无收藏语录", Toast.LENGTH_SHORT).show()
            return
        }
        val labels = favs.map { q ->
            val preview = if (q.text.length > 26) q.text.take(26) + "…" else q.text
            if (q.source.isNotBlank()) "$preview  — ${q.source}" else preview
        }.toTypedArray()

        MaterialAlertDialogBuilder(this)
            .setTitle("已收藏语录 (${favs.size})")
            .setItems(labels) { _, which ->
                val picked = favs[which]
                currentQuote = picked
                binding.tvQuoteBadge.text = picked.category.ifBlank { "收藏" }
                binding.tvQuoteBody.text = picked.text
                binding.tvQuoteMeta.text = buildQuoteMeta(picked)
                renderQuoteFavoriteState(true)
                binding.tabLayout.getTabAt(0)?.select()
            }
            .setNegativeButton("关闭", null)
            .show()
    }

    private fun copyText(text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("yanyin", text))
        Toast.makeText(this, "已复制到剪贴板", Toast.LENGTH_SHORT).show()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_yanyin, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_quote_favs) {
            showFavoriteQuotesDialog()
            return true
        }
        return super.onOptionsItemSelected(item)
    }
}
