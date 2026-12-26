package org.eang.realm.ui.browser

import java.net.URLEncoder

object BrowserUrlUtils {

    private val DOMAIN_REGEX = Regex("^[a-zA-Z0-9-]+(\\.[a-zA-Z0-9-]+)+(:\\d+)?(/.*)?$")

    fun normalizeInput(rawInput: String): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return trimmed
        }
        if (DOMAIN_REGEX.matches(trimmed) && !trimmed.contains(' ')) {
            return "https://$trimmed"
        }
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        return "https://m.baidu.com/s?word=$encoded"
    }

    fun isWebScheme(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        return url.startsWith("http://", ignoreCase = true) ||
            url.startsWith("https://", ignoreCase = true) ||
            url.startsWith("about:", ignoreCase = true)
    }
}
