package org.eang.realm.ui.about

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import org.eang.realm.R
import org.eang.realm.core.ui.SystemBarsHelper
import org.eang.realm.data.legal.RealmLegalDocs
import org.eang.realm.databinding.ActivityLegalBinding
import org.eang.realm.ui.browser.BrowserActivity

class LegalActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLegalBinding
    private val sectionViews = mutableMapOf<String, View>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBarsHelper.setupEdgeToEdge(this)
        binding = ActivityLegalBinding.inflate(layoutInflater)
        setContentView(binding.root)

        SystemBarsHelper.applyTopBarInsets(binding.appBarLayout)
        SystemBarsHelper.applyBottomInsetsPadding(binding.scrollView)

        setSupportActionBar(binding.toolbar)
        binding.toolbar.setNavigationOnClickListener { finish() }

        renderSections()
    }

    private fun renderSections() {
        val chipGroup = binding.sectionChipGroup
        val container = binding.sectionsContainer
        chipGroup.removeAllViews()
        container.removeAllViews()
        sectionViews.clear()

        val dp = resources.displayMetrics.density

        RealmLegalDocs.sections.forEachIndexed { idx, section ->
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
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_open_online) {
            BrowserActivity.open(this, RealmLegalDocs.ONLINE_LEGAL_URL, "在线用户协议")
            return true
        }
        return super.onOptionsItemSelected(item)
    }
}
