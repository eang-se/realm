package org.eang.realm.core.ui

import android.app.Activity
import android.content.Context
import android.content.DialogInterface
import android.content.res.Configuration
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.view.*
import android.view.animation.DecelerateInterpolator
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toBitmap
import androidx.core.view.doOnAttach
import androidx.core.view.descendants
import androidx.core.view.doOnPreDraw
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import coil.imageLoader
import coil.request.ImageRequest
import kotlinx.coroutines.*
import org.eang.realm.R
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetBehavior

fun Context.px(n: Int) = (n * resources.displayMetrics.density + 0.5f).toInt()
private fun Context.dark() = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

fun Context.glass(radius: Int = 22, strong: Boolean = false): GradientDrawable {
    val palette = when {
        dark() && strong -> intArrayOf(0xF7274055.toInt(), 0xF811202F.toInt())
        dark() -> intArrayOf(0xCE284359.toInt(), 0xAB112337.toInt())
        strong -> intArrayOf(0xFCFFFFFF.toInt(), 0xF4E3F3FC.toInt())
        else -> intArrayOf(0xDAFFFFFF.toInt(), 0x9EEFF9FF.toInt())
    }
    return GradientDrawable(GradientDrawable.Orientation.TL_BR, palette).apply {
        cornerRadius = px(radius).toFloat()
        setStroke(px(1), if (dark()) 0x388DE4FF else 0xEFFFFFFF.toInt())
    }
}

fun View.glassTap(radius: Int = 20) {
    background = RippleDrawable(android.content.res.ColorStateList.valueOf(0x29278CB7), context.glass(radius), null)
    isFocusable = true
    fun scale(value: Float, duration: Long) = android.animation.AnimatorSet().apply {
        playTogether(android.animation.ObjectAnimator.ofFloat(this@glassTap, View.SCALE_X, value),
            android.animation.ObjectAnimator.ofFloat(this@glassTap, View.SCALE_Y, value))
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
            if (source == cover(activity)) activity.window.setBackgroundDrawable(BitmapDrawable(activity.resources, filtered).apply {
                isFilterBitmap = true
            })
        }
    }

    fun soften(window: Window) {
        window.setDimAmount(.38f)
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
            dialog.findViewById<TextView>(android.R.id.message)?.apply {
                setTextColor(c.getColor(R.color.textColorPrimary))
                textSize = 15f
                setLineSpacing(c.px(3).toFloat(), 1.08f)
            }
            (decor as ViewGroup).descendants.filterIsInstance<EditText>().forEach { field ->
                field.textSize = 15f
                field.minimumHeight = c.px(50)
                field.backgroundTintList = null
                field.setHintTextColor(c.getColor(R.color.textColorSecondary))
                field.setPadding(c.px(14), c.px(8), c.px(14), c.px(8))
                (field.layoutParams as? ViewGroup.MarginLayoutParams)?.bottomMargin = c.px(8)
                field.background = c.glass(14)
                field.setOnFocusChangeListener { v, hasFocus ->
                    v.background = c.glass(14).apply {
                        if (hasFocus) setStroke(c.px(1), c.getColor(R.color.brandPrimary))
                    }
                }
            }
            dialog.listView?.apply {
                divider = null
                setPadding(c.px(10), c.px(4), c.px(10), c.px(12))
                clipToPadding = false
                setOnHierarchyChangeListener(object : ViewGroup.OnHierarchyChangeListener {
                    override fun onChildViewAdded(parent: View, child: View) {
                        child.minimumHeight = c.px(52)
                        child.background = c.glass(16)
                    }
                    override fun onChildViewRemoved(parent: View, child: View) = Unit
                })
                dividerHeight = c.px(4)
            }
            for (type in listOf(DialogInterface.BUTTON_POSITIVE, DialogInterface.BUTTON_NEGATIVE, DialogInterface.BUTTON_NEUTRAL)) {
                val button = dialog.getButton(type) ?: continue
                val primary = type == DialogInterface.BUTTON_POSITIVE
                val destructive = listOf("删除", "清空", "清除", "移出", "退出游戏").any { button.text.startsWith(it) }
                val accent = c.getColor(if (destructive) R.color.dangerColor else R.color.brandPrimary)
                button.isAllCaps = false
                button.minimumHeight = c.px(46)
                button.setPadding(c.px(12), c.px(8), c.px(12), c.px(8))
                button.setTextColor(if (primary) c.getColor(if (destructive) android.R.color.white else R.color.brandOnPrimary) else accent)
                button.backgroundTintList = null
                button.background = RippleDrawable(android.content.res.ColorStateList.valueOf(0x3374C9F9),
                    GradientDrawable().apply {
                        cornerRadius = c.px(16).toFloat()
                        setColor(if (primary) accent else ColorUtils.setAlphaComponent(accent, 17))
                    }, null)
                (button.layoutParams as? ViewGroup.MarginLayoutParams)?.apply {
                    marginStart = c.px(4); topMargin = c.px(4)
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
