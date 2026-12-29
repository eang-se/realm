package org.eang.realm.core.ui

import android.content.Context
import android.graphics.Typeface
import android.text.TextUtils
import android.util.AttributeSet
import android.view.Gravity
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import org.eang.realm.R

/** Thumb-reachable shortcuts. Keep the content list and the IME outside its bounds. */
class RecentRail(context: Context, attrs: AttributeSet) : LinearLayout(context, attrs) {
    private val scroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
    private val row = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
    private val header = TextView(context).apply {
        gravity = Gravity.CENTER
        textSize = 13f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(context.getColor(R.color.brandPrimary))
    }
    init {
        gravity = Gravity.CENTER_VERTICAL
        background = context.glass(26, true)
        addView(header, context.px(78), -1)
        scroll.addView(row)
        addView(scroll, LayoutParams(0, -2, 1f).apply { marginEnd = context.px(8) })
    }

    fun <T> submit(name: String, items: List<T>, title: (T) -> String, open: (T) -> Unit) {
        isVisible = items.isNotEmpty()
        header.text = "$name  ›"
        header.setOnClickListener {
            GlassDialog(context).setTitle(name)
                .setItems(items.map(title).toTypedArray()) { _, index -> open(items[index]) }
                .show()
        }
        row.removeAllViews()
        items.forEach { item ->
            val chip = TextView(context).apply {
                text = title(item)
                textSize = 14f
                gravity = Gravity.CENTER
                setTextColor(context.getColor(R.color.textColorPrimary))
                maxWidth = context.px(160)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(context.px(14), 0, context.px(14), 0)
                glassTap(16)
                setOnClickListener { open(item) }
            }
            row.addView(chip, LayoutParams(-2, context.px(46)).apply { marginEnd = context.px(6) })
        }
        scroll.scrollTo(0, 0)
    }
}
