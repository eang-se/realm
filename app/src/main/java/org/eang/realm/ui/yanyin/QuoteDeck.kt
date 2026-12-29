package org.eang.realm.ui.yanyin

import androidx.lifecycle.ViewModel
import org.eang.realm.data.model.QuoteItem

/** Session history survives rotation and never writes reading activity to disk. */
class QuoteDeck : ViewModel() {
    private val pages = ArrayList<QuoteItem>()
    private var index = -1
    private var discarded = 0

    var category = ""
        private set
    var pending: QuoteItem? = null
    val current get() = pages.getOrNull(index)
    val number get() = discarded + index + 1
    val canGoBack get() = index > 0

    fun select(code: String) {
        category = code
        pages.clear()
        pending = null
        index = -1
        discarded = 0
    }

    fun previous(): QuoteItem? {
        if (!canGoBack) return null
        return pages[--index]
    }

    fun next(fallback: () -> QuoteItem): QuoteItem {
        if (index < pages.lastIndex) return pages[++index]
        val incoming = pending?.takeUnless { it.text == current?.text }
        pending = null
        return append(incoming ?: fallback())
    }

    fun append(page: QuoteItem): QuoteItem {
        if (pages.size == 80) {
            pages.removeAt(0)
            discarded++
        }
        pages.add(page)
        index = pages.lastIndex
        return page
    }
}
