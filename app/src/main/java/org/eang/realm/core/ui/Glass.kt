package org.eang.realm.core.ui

import android.app.Activity
import android.content.Context
import android.content.DialogInterface
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.util.TypedValue
import android.view.*
import android.view.animation.DecelerateInterpolator
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toBitmap
import androidx.core.view.descendants
import androidx.core.view.doOnAttach
import androidx.core.view.doOnPreDraw
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import coil.imageLoader
import coil.request.ImageRequest
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.*
import org.eang.realm.R

fun Context.px(n: Int) = (n * resources.displayMetrics.density + 0.5f).toInt()

private fun Context.dark(): Boolean {
    if ((resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES) {
        return true
    }
    // Also detect activities using an explicit dark theme (e.g. Theme.Realm.Fullscreen in Light mode).
    val tv = TypedValue()
    if (theme.resolveAttribute(android.R.attr.windowBackground, tv, true) && tv.type in TypedValue.TYPE_FIRST_COLOR_INT..TypedValue.TYPE_LAST_COLOR_INT) {
        if (ColorUtils.calculateLuminance(tv.data) < 0.25) return true
    }
    return false
}

fun Context.glass(radius: Int = 22, strong: Boolean = false): GradientDrawable {
    val isDark = dark()
    val palette = when {
        isDark && strong -> intArrayOf(0xF71B2E40.toInt(), 0xFA0E1A26.toInt())
        isDark -> intArrayOf(0xCE243C51.toInt(), 0xB3102030.toInt())
        strong -> intArrayOf(0xFCFFFFFF.toInt(), 0xF7EAF5FC.toInt())
        else -> intArrayOf(0xDAFFFFFF.toInt(), 0xA8EDF8FF.toInt())
    }
    return GradientDrawable(GradientDrawable.Orientation.TL_BR, palette).apply {
        cornerRadius = px(radius).toFloat()
        setStroke(px(1), if (isDark) 0x458DE4FF else 0xE8D2E3EE.toInt())
    }
}

fun View.glassTap(radius: Int = 20) {
    background = RippleDrawable(ColorStateList.valueOf(0x29278CB7), context.glass(radius), null)
    isFocusable = true
    fun scale(value: Float, duration: Long) = android.animation.AnimatorSet().apply {
        playTogether(
            android.animation.ObjectAnimator.ofFloat(this@glassTap, View.SCALE_X, value),
            android.animation.ObjectAnimator.ofFloat(this@glassTap, View.SCALE_Y, value)
        )
        this.duration = duration
    }
    stateListAnimator = android.animation.StateListAnimator().apply {
        addState(intArrayOf(android.R.attr.state_pressed), scale(.966f, 95))
        addState(intArrayOf(), scale(1f, 185))
    }
}

fun View.revealSoftly() {
    animate().cancel()
    translationY = context.px(10).toFloat()
    alpha = 0f
    animate().alpha(1f).translationY(0f).setDuration(260).setInterpolator(DecelerateInterpolator()).start()
}

object Glass {
    fun cover(context: Context): Any =
        when (val key = context.getSharedPreferences("home", 0).getString("cover", "1")) {
            "0" -> R.drawable.ar2
            "2" -> R.drawable.drawer_wallpaper
            "3" -> R.drawable.ar1
            "4" -> R.drawable.ar3
            else -> key?.takeIf { it.startsWith("content:") } ?: R.drawable.azure_echo
        }

    // A tiny, prefiltered cover keeps scrolling independent of the blur cost, including on API 23.
    fun backdrop(activity: Activity) {
        val owner = activity as? LifecycleOwner ?: return
        val source = cover(activity)
        val tint = if (activity.dark()) 0xDB071420.toInt() else 0xCCF2FAFF.toInt()
        owner.lifecycleScope.launch {
            val request = ImageRequest.Builder(activity).data(source).size(112)
                .memoryCacheKey("frost-background-$source")
                .allowHardware(false).error(R.drawable.azure_echo).build()
            val image = activity.imageLoader.execute(request).drawable ?: return@launch
            val filtered = withContext(Dispatchers.Default) {
                val sample = image.toBitmap(72, 96)
                val pixels = IntArray(72 * 96)
                sample.getPixels(pixels, 0, 72, 0, 0, 72, 96)
                repeat(3) {
                    for (axis in 0..1) {
                        val input = pixels.clone()
                        for (index in input.indices) {
                            var r = 0; var g = 0; var b = 0
                            for (offset in -6..6) {
                                val next = if (axis == 0) index / 72 * 72 + (index % 72 + offset).coerceIn(0, 71)
                                else (index / 72 + offset).coerceIn(0, 95) * 72 + index % 72
                                val color = input[next]
                                r += Color.red(color); g += Color.green(color); b += Color.blue(color)
                            }
                            pixels[index] = Color.rgb(r / 13, g / 13, b / 13)
                        }
                    }
                }
                for (i in pixels.indices) pixels[i] = ColorUtils.compositeColors(tint, pixels[i])
                Bitmap.createBitmap(pixels, 72, 96, Bitmap.Config.ARGB_8888)
            }
            if (source == cover(activity)) activity.window.setBackgroundDrawable(
                BitmapDrawable(activity.resources, filtered).apply { isFilterBitmap = true }
            )
        }
    }

    fun soften(window: Window) {
        window.setDimAmount(.42f)
        if (Build.VERSION.SDK_INT >= 31) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.apply { blurBehindRadius = window.context.px(16) }
        }
    }
}

class GlassDialog(context: Context) : MaterialAlertDialogBuilder(context) {
    init { setBackground(context.glass(28, strong = true)) }

    override fun create(): AlertDialog = super.create().also { dialog ->
        val window = dialog.window ?: return@also
        Glass.soften(window)
        window.setWindowAnimations(R.style.RealmDialogMotion)
        window.decorView.doOnAttach { decor ->
            val c = decor.context
            val isDark = c.dark()
            val titleInk = if (isDark) 0xFFF2F8FF.toInt() else 0xFF0E2233.toInt()
            val bodyInk = if (isDark) 0xFFDCEBF7.toInt() else 0xFF1E364A.toInt()
            val hintInk = if (isDark) 0xFF93ADC2.toInt() else 0xFF5B7286.toInt()
            val accent = if (isDark) 0xFF7DD8FA.toInt() else 0xFF0E6485.toInt()
            val onAccent = if (isDark) 0xFF081C27.toInt() else 0xFFFFFFFF.toInt()
            val danger = if (isDark) 0xFFFF7A80.toInt() else 0xFFC93B40.toInt()
            val fieldFill = if (isDark) 0xFF1C2D3E.toInt() else 0xFFF1F7FB.toInt()
            val fieldStroke = if (isDark) 0x558DE4FF else 0xFFCBDCE8.toInt()
            val itemFill = if (isDark) 0x2E74B9DF else 0x140E6485
            val itemStroke = if (isDark) 0x2E8DE4FF else 0x280E6485

            dialog.findViewById<TextView>(androidx.appcompat.R.id.alertTitle)?.apply {
                setTextColor(titleInk)
                paint.isFakeBoldText = true
            }
            dialog.findViewById<TextView>(android.R.id.message)?.apply {
                setTextColor(bodyInk)
                textSize = 15f
                setLineSpacing(c.px(3).toFloat(), 1.12f)
            }

            (decor as ViewGroup).descendants.filterIsInstance<EditText>().forEach { field ->
                field.textSize = 15f
                field.minimumHeight = c.px(50)
                field.backgroundTintList = null
                field.setTextColor(titleInk)
                field.setHintTextColor(hintInk)
                field.setPadding(c.px(14), c.px(8), c.px(14), c.px(8))
                (field.layoutParams as? ViewGroup.MarginLayoutParams)?.bottomMargin = c.px(8)
                fun fieldBg(focused: Boolean) = GradientDrawable().apply {
                    cornerRadius = c.px(14).toFloat()
                    setColor(fieldFill)
                    setStroke(c.px(if (focused) 2 else 1), if (focused) accent else fieldStroke)
                }
                field.background = fieldBg(field.hasFocus())
                field.setOnFocusChangeListener { v, hasFocus -> v.background = fieldBg(hasFocus) }
            }

            fun styleListChild(child: View) {
                child.minimumHeight = c.px(50)
                child.background = RippleDrawable(
                    ColorStateList.valueOf(0x286DC1DE),
                    GradientDrawable().apply {
                        cornerRadius = c.px(14).toFloat()
                        setColor(itemFill)
                        setStroke(c.px(1), itemStroke)
                    },
                    null
                )
                if (child is TextView) {
                    child.setTextColor(titleInk)
                    if (child is CheckedTextView) {
                        child.checkMarkTintList = ColorStateList.valueOf(accent)
                    }
                    if (child is CompoundButton) {
                        child.buttonTintList = ColorStateList.valueOf(accent)
                    }
                } else if (child is ViewGroup) {
                    child.descendants.filterIsInstance<TextView>().forEach { tv ->
                        tv.setTextColor(titleInk)
                        if (tv is CheckedTextView) tv.checkMarkTintList = ColorStateList.valueOf(accent)
                        if (tv is CompoundButton) tv.buttonTintList = ColorStateList.valueOf(accent)
                    }
                }
            }

            dialog.listView?.apply {
                divider = null
                setPadding(c.px(12), c.px(4), c.px(12), c.px(12))
                clipToPadding = false
                dividerHeight = c.px(6)
                for (i in 0 until childCount) styleListChild(getChildAt(i))
                setOnHierarchyChangeListener(object : ViewGroup.OnHierarchyChangeListener {
                    override fun onChildViewAdded(parent: View, child: View) = styleListChild(child)
                    override fun onChildViewRemoved(parent: View, child: View) = Unit
                })
            }

            for (type in listOf(DialogInterface.BUTTON_POSITIVE, DialogInterface.BUTTON_NEGATIVE, DialogInterface.BUTTON_NEUTRAL)) {
                val button = dialog.getButton(type) ?: continue
                val primary = type == DialogInterface.BUTTON_POSITIVE
                val destructive = listOf("删除", "清空", "清除", "移出", "退出游戏", "不同意").any { button.text.startsWith(it) }
                val btnAccent = if (destructive) danger else accent
                button.isAllCaps = false
                button.paint.isFakeBoldText = true
                button.minimumHeight = c.px(46)
                button.setPadding(c.px(14), c.px(8), c.px(14), c.px(8))
                button.setTextColor(
                    if (primary) (if (destructive) Color.WHITE else onAccent)
                    else btnAccent
                )
                button.backgroundTintList = null
                button.background = RippleDrawable(
                    ColorStateList.valueOf(0x3374C9F9),
                    GradientDrawable().apply {
                        cornerRadius = c.px(16).toFloat()
                        setColor(if (primary) btnAccent else ColorUtils.setAlphaComponent(btnAccent, if (isDark) 42 else 28))
                    },
                    null
                )
                (button.layoutParams as? ViewGroup.MarginLayoutParams)?.apply {
                    marginStart = c.px(4)
                    topMargin = c.px(4)
                }
            }
        }
    }
}

class GlassSheet(context: Context) : BottomSheetDialog(context) {
    override fun onStart() {
        super.onStart()
        window?.let(Glass::soften)
        val sheet = findViewById<FrameLayout>(com.google.android.material.R.id.design_bottom_sheet) ?: return
        behavior.maxHeight = (context.resources.displayMetrics.heightPixels * .88f).toInt()
        behavior.skipCollapsed = true
        sheet.background = context.glass(28, true)
        sheet.clipToOutline = true
        sheet.doOnPreDraw { behavior.state = BottomSheetBehavior.STATE_EXPANDED }
    }
}

/** Keep user input in place until validation succeeds. */
fun AlertDialog.validated(type: Int = DialogInterface.BUTTON_POSITIVE, submit: () -> Boolean) {
    getButton(type).setOnClickListener { if (submit()) dismiss() }
}
