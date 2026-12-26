package org.eang.realm.ui.fenfan

import android.view.View
import android.webkit.WebView
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import org.eang.realm.R
import org.eang.realm.data.model.QuickSite
import org.eang.realm.data.repository.FenfanRepository
import org.eang.realm.ui.browser.BrowserActivity

class FenfanActivity : BrowserActivity() {

    private val repository = FenfanRepository()
    private var ageMainUrl = FenfanRepository.DEFAULT_AGE_URL

    override fun onBrowserReady() {
        binding.toolbar.title = getString(R.string.fenfan_title)
        binding.btnHome.visibility = View.VISIBLE

        lifecycleScope.launch {
            val notice = repository.fetchNotice()
            ageMainUrl = notice.ageMainUrl
            if (notice.announcement.isNotBlank()) {
                showAnnouncement(notice.announcement)
            }
            if (notice.enabled) {
                loadPage(ageMainUrl)
            } else {
                Toast.makeText(this@FenfanActivity, "纷繁入口暂不可用", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun getQuickSites(): List<QuickSite> = repository.getQuickSites(ageMainUrl)

    override fun onHomeRequested() {
        loadPage(ageMainUrl)
    }

    override fun onPageLoaded(webView: WebView, url: String?) {
        if (url != null && (url.contains("agedm") || url.contains("agemys"))) {
            val cleanupJs = """
                (function(){
                  var hide = function(){
                    document.querySelectorAll('.box-common.go-marketing, .app-download, .fixed-ad').forEach(function(el){
                      el.style.display = 'none';
                    });
                    var confirmBtn = document.querySelector('.van-dialog__confirm');
                    if (confirmBtn) confirmBtn.click();
                  };
                  hide();
                  setTimeout(hide, 350);
                })();
            """.trimIndent()
            webView.evaluateJavascript(cleanupJs, null)
        }
    }
}
