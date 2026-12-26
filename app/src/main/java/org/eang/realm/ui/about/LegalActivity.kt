package org.eang.realm.ui.about

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import kotlinx.coroutines.launch
import org.eang.realm.R
import org.eang.realm.core.ui.SystemBarsHelper
import org.eang.realm.data.legal.LegalDocumentBundle
import org.eang.realm.data.legal.LegalRepository
import org.eang.realm.databinding.ActivityLegalBinding
import org.eang.realm.ui.browser.BrowserActivity

class LegalActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLegalBinding
    private val sectionViews = mutableMapOf<String, View>()
    private var currentBundle: LegalDocumentBundle? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBarsHelper.setupEdgeToEdge(this)
        binding = ActivityLegalBinding.inflate(layoutInflater)
        setContentView(binding.root)

        SystemBarsHelper.applyTopBarInsets(binding.appBarLayout)
        SystemBarsHelper.applyBottomInsetsPadding(binding.scrollView)

        setSupportActionBar(binding.toolbar)
        binding.toolbar.setNavigationOnClickListener { finish() }

        // Render cached/bundled immediately, then sync live from project.eang.fun/realm/legal.json
        renderBundle(LegalRepository.getLocalOrCached(this))
        syncFromServer(showToast = false)
    }

    private fun syncFromServer(showToast: Boolean) {
        binding.toolbar.subtitle = "正在实时同步云端协议…"
        lifecycleScope.launch {
            val live = LegalRepository.fetchLive(this@LegalActivity)
            renderBundle(live)
            if (showToast) {
                Toast.makeText(
                    this@LegalActivity,
                    if (live.isRemoteSynced) "已同步云端最新协议" else "网络不可用，显示本地缓存版本",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun renderBundle(bundle: LegalDocumentBundle) {
        currentBundle = bundle
        binding.toolbar.subtitle = if (bundle.isRemoteSynced) {
            "云端实时同步 · ${bundle.effectiveDate}"
        } else {
            "离线缓存版本 · ${bundle.effectiveDate}"
        }

        val chipGroup = binding.sectionChipGroup
        val container = binding.sectionsContainer
        chipGroup.removeAllViews()
        container.removeAllViews()
        sectionViews.clear()

        val dp = resources.displayMetrics.density

        bundle.sections.forEachIndexed { idx, section ->
            val card = MaterialCardView(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (14 * dp).toInt() }
                radius = 20 * dp
                cardElevation = 0f
                setCardBackgroundColor(ContextCompat.getColor(this@LegalActivity, R.color.surfaceCard))
                strokeColor = ContextCompat.getColor(this@LegalActivity, R.color.surfaceStroke)
                strokeWidth = (1 * dp).toInt()
            }

            val inner = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                val p = (18 * dp).toInt()
                setPadding(p, p, p, p)
            }

            val tvTitle = TextView(this).apply {
                text = section.title
                textSize = 17f
                paint.isFakeBoldText = true
                setTextColor(ContextCompat.getColor(this@LegalActivity, R.color.textColorPrimary))
            }

            val tvBody = TextView(this).apply {
                text = section.body
                textSize = 14f
                setLineSpacing(0f, 1.55f)
                setTextIsSelectable(true)
                setTextColor(ContextCompat.getColor(this@LegalActivity, R.color.textColorSecondary))
                setPadding(0, (12 * dp).toInt(), 0, 0)
            }

            inner.addView(tvTitle)
            inner.addView(tvBody)
            card.addView(inner)
            container.addView(card)
            sectionViews[section.id] = card

            val chip = Chip(this).apply {
                id = View.generateViewId()
                text = section.shortTitle
                isCheckable = true
                isCheckedIconVisible = false
                isChecked = idx == 0
                setOnClickListener {
                    val target = sectionViews[section.id] ?: return@setOnClickListener
                    binding.scrollView.smoothScrollTo(0, target.top)
                }
            }
            chipGroup.addView(chip)
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_legal, menu)
        menu.add(0, 701, 0, "刷新云端协议").setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_open_online -> {
                val url = currentBundle?.onlineUrl ?: LegalRepository.bundledFallback().onlineUrl
                BrowserActivity.open(this, url, "在线用户协议")
                true
            }
            701 -> {
                syncFromServer(showToast = true)
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }
}
