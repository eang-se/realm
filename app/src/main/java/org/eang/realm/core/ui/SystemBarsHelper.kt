package org.eang.realm.core.ui

import android.app.Activity
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.view.View
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import androidx.core.view.doOnPreDraw
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding

object SystemBarsHelper {

    fun setupEdgeToEdge(activity: Activity, forceDarkBars: Boolean = false) {
        val window = activity.window
        if (!forceDarkBars) {
            Glass.backdrop(activity)
            window.decorView.doOnPreDraw {
                val content = activity.findViewById<ViewGroup>(android.R.id.content)
                content?.getChildAt(0)?.takeIf { it.visibility == View.VISIBLE }?.revealSoftly()
            }
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION")
        run {
            window.statusBarColor = Color.TRANSPARENT
            window.navigationBarColor = Color.TRANSPARENT
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            @Suppress("DEPRECATION")
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
        val isNight = forceDarkBars ||
            (activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = !isNight
        controller.isAppearanceLightNavigationBars = !isNight
    }

    fun applyTopBarInsets(appBar: View) {
        val initialTop = appBar.paddingTop
        val initialLeft = appBar.paddingLeft
        val initialRight = appBar.paddingRight
        ViewCompat.setOnApplyWindowInsetsListener(appBar) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.displayCutout()
            )
            v.updatePadding(
                left = initialLeft + bars.left,
                top = initialTop + bars.top,
                right = initialRight + bars.right
            )
            insets
        }
        ViewCompat.requestApplyInsets(appBar)
    }

    fun applyBottomInsetsPadding(view: View) {
        val initialBottom = view.paddingBottom
        val initialLeft = view.paddingLeft
        val initialRight = view.paddingRight
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.navigationBars() or WindowInsetsCompat.Type.ime()
            )
            v.updatePadding(
                left = initialLeft + bars.left,
                right = initialRight + bars.right,
                bottom = initialBottom + bars.bottom
            )
            insets
        }
        ViewCompat.requestApplyInsets(view)
    }

    fun applyBottomInsetsMargin(view: View) {
        val lp = view.layoutParams as? ViewGroup.MarginLayoutParams ?: return
        val initialBottom = lp.bottomMargin
        val initialRight = lp.rightMargin
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.navigationBars() or WindowInsetsCompat.Type.ime()
            )
            v.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = initialBottom + bars.bottom
                rightMargin = initialRight + bars.right
            }
            insets
        }
        ViewCompat.requestApplyInsets(view)
    }
}
