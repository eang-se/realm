package org.eang.realm.ui.tools

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.CountDownTimer
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.tabs.TabLayout
import org.eang.realm.R
import org.eang.realm.core.ui.SystemBarsHelper
import org.eang.realm.databinding.ActivityToolsBinding
import org.eang.realm.ui.about.CacheManagerActivity
import java.util.Calendar
import java.util.Locale

class ToolsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityToolsBinding
    private var currentCategory = UnitConverterEngine.Category.LENGTH
    private var currentUnits: List<UnitConverterEngine.UnitDef> = emptyList()

    private var pomodoroTimer: CountDownTimer? = null
    private var pomodoroRunning = false
    private var pomodoroRemainingMs = 25 * 60 * 1000L

    companion object {
        const val TAB_UNIT = 0
        const val TAB_RANDOM = 1
        const val TAB_CALC = 2
        const val TAB_TEXT = 3
        const val TAB_COLOR_BASE = 4
        const val TAB_DATE = 5
        const val TAB_POMODORO = 6
        private const val EXTRA_TAB = "extra_tab"

        fun open(context: Context, initialTab: Int = TAB_UNIT) {
            val intent = Intent(context, ToolsActivity::class.java).apply {
                putExtra(EXTRA_TAB, initialTab)
            }
            context.startActivity(intent)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBarsHelper.setupEdgeToEdge(this)
        binding = ActivityToolsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        SystemBarsHelper.applyTopBarInsets(binding.appBarLayout)
        SystemBarsHelper.applyBottomInsetsPadding(binding.contentContainer)

        setSupportActionBar(binding.toolbar)
        binding.toolbar.setNavigationOnClickListener { finish() }

        setupUnitConverter()
        setupRandomizer()
        setupTabs(savedInstanceState?.getInt("activeTab") ?: intent.getIntExtra(EXTRA_TAB, TAB_UNIT))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("activeTab", binding.tabLayout.selectedTabPosition)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        pomodoroTimer?.cancel()
        super.onDestroy()
    }

    private fun setupTabs(initialTab: Int) {
        val tabs = org.eang.realm.ui.main.Library.tabs
        tabs.forEach { title ->
            binding.tabLayout.addTab(binding.tabLayout.newTab().setText(title))
        }
        binding.tabLayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                org.eang.realm.ui.main.Library.record(this@ToolsActivity, "tab" + tab.position)
                showTab(tab.position)
            }
            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })
        val clamped = initialTab.coerceIn(0, tabs.lastIndex)
        if (clamped == TAB_UNIT) showTab(clamped) else binding.tabLayout.getTabAt(clamped)?.select()
    }

    private val toolViews = mutableMapOf<Int, List<View>>()
    private var lastTab = TAB_UNIT
    private fun showTab(index: Int) {
        val host = binding.extraToolHost
        if (lastTab >= TAB_CALC) {
            toolViews[lastTab] = List(host.childCount) { host.getChildAt(it) }
            host.removeAllViews()
        }
        lastTab = index
        binding.panelExtra.scrollTo(0, 0)
        binding.panelUnit.visibility = if (index == TAB_UNIT) View.VISIBLE else View.GONE
        binding.panelRandom.visibility = if (index == TAB_RANDOM) View.VISIBLE else View.GONE
        binding.panelExtra.visibility = if (index in TAB_CALC..TAB_POMODORO) View.VISIBLE else View.GONE

        toolViews[index]?.let { children ->
            children.forEach { host.addView(it) }
            return
        }
        when (index) {
            TAB_CALC -> renderCalculatorTool()
            TAB_TEXT -> renderTextCodecTool()
            TAB_COLOR_BASE -> renderColorAndBaseTool()
            TAB_DATE -> renderDateCalcTool()
            TAB_POMODORO -> renderPomodoroTool()
        }
    }

    private fun cardShell(title: String): Pair<MaterialCardView, LinearLayout> {
        val dp = resources.displayMetrics.density
        val card = MaterialCardView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (12 * dp).toInt() }
            radius = 20 * dp
            cardElevation = 0f
            setCardBackgroundColor(ContextCompat.getColor(this@ToolsActivity, R.color.surfaceCard))
            strokeColor = ContextCompat.getColor(this@ToolsActivity, R.color.surfaceStroke)
            strokeWidth = (1 * dp).toInt()
        }
        val inner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = (16 * dp).toInt()
            setPadding(p, p, p, p)
        }
        val tv = TextView(this).apply {
            text = title
            textSize = 16f
            paint.isFakeBoldText = true
            setTextColor(ContextCompat.getColor(this@ToolsActivity, R.color.textColorPrimary))
            setPadding(0, 0, 0, (10 * dp).toInt())
        }
        inner.addView(tv)
        card.addView(inner)
        return card to inner
    }

    private fun styledEditText(hintText: String, initial: String = "", minLines: Int = 1): EditText {
        val dp = resources.displayMetrics.density
        return EditText(this).apply {
            hint = hintText
            setText(initial)
            this.minLines = minLines
            setTextColor(ContextCompat.getColor(this@ToolsActivity, R.color.textColorPrimary))
            setHintTextColor(ContextCompat.getColor(this@ToolsActivity, R.color.textColorSecondary))
            val p = (12 * dp).toInt()
            setPadding(p, p, p, p)
            background = GradientDrawable().apply {
                cornerRadius = 12 * dp
                setColor(ContextCompat.getColor(this@ToolsActivity, R.color.surfaceCardVariant))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (10 * dp).toInt() }
        }
    }

    private fun resultBox(initial: String = "—"): TextView {
        val dp = resources.displayMetrics.density
        return TextView(this).apply {
            text = initial
            textSize = 16f
            setTextIsSelectable(true)
            setTextColor(ContextCompat.getColor(this@ToolsActivity, R.color.brandPrimary))
            paint.isFakeBoldText = true
            val p = (14 * dp).toInt()
            setPadding(p, p, p, p)
            background = GradientDrawable().apply {
                cornerRadius = 12 * dp
                setColor(ContextCompat.getColor(this@ToolsActivity, R.color.surfaceCardVariant))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (10 * dp).toInt() }
        }
    }

    private fun tonalButton(): MaterialButton {
        return MaterialButton(this).apply {
            setPadding(4, 0, 4, 0)
            backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(this@ToolsActivity, R.color.brandPrimaryContainer)
            )
            setTextColor(ContextCompat.getColor(this@ToolsActivity, R.color.brandOnPrimaryContainer))
            elevation = 0f
            stateListAnimator = null
        }
    }

    private fun renderCalculatorTool() {
        val host = binding.extraToolHost
        host.removeAllViews()
        val dp = resources.displayMetrics.density

        val (card, inner) = cardShell("离线科学表达式计算器")
        val etExpr = styledEditText("输入算式，例如 (12+8)*sqrt(16) + sin(30)")
        val tvOut = resultBox("0")

        val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val btnEval = MaterialButton(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f).apply {
                marginEnd = (8 * dp).toInt()
            }
            text = "计算结果"
            cornerRadius = (12 * dp).toInt()
            setOnClickListener {
                ExpressionEvaluator.evaluate(etExpr.text.toString())
                    .onSuccess { tvOut.text = "= ${ExpressionEvaluator.format(it)}" }
                    .onFailure { tvOut.text = "错误：${it.message}" }
            }
        }
        val btnClear = tonalButton().apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f)
            text = "清空"
            cornerRadius = (12 * dp).toInt()
            setOnClickListener {
                etExpr.text.clear()
                tvOut.text = "0"
            }
        }
        btnRow.addView(btnEval)
        btnRow.addView(btnClear)

        val quickTokens = listOf("(", ")", "^", "sqrt(", "sin(", "cos(", "ln(", "pi")
        val tokenRow1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (8 * dp).toInt() }
        }
        val tokenRow2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (10 * dp).toInt() }
        }
        quickTokens.forEachIndexed { idx, tok ->
            val b = tonalButton().apply {
                layoutParams = LinearLayout.LayoutParams(0, (38 * dp).toInt(), 1f).apply {
                    marginEnd = if (idx % 4 != 3) (4 * dp).toInt() else 0
                }
                setPadding(0, 0, 0, 0)
                minWidth = 0
                text = tok
                textSize = 12f
                cornerRadius = (10 * dp).toInt()
                setOnClickListener { etExpr.append(tok) }
            }
            if (idx < 4) tokenRow1.addView(b) else tokenRow2.addView(b)
        }

        inner.addView(etExpr)
        inner.addView(tokenRow1)
        inner.addView(tokenRow2)
        inner.addView(btnRow)
        inner.addView(tvOut)
        host.addView(card)
    }

    private fun renderTextCodecTool() {
        val host = binding.extraToolHost
        host.removeAllViews()
        val dp = resources.displayMetrics.density

        val (card, inner) = cardShell("编码、哈希与文本统计")
        val etInput = styledEditText("输入待处理文本…", minLines = 3)
        val tvStats = TextView(this).apply {
            text = "字符：0 · 行数：0 · UTF-8 字节：0"
            textSize = 12f
            setTextColor(ContextCompat.getColor(this@ToolsActivity, R.color.textColorSecondary))
            setPadding(0, 0, 0, (10 * dp).toInt())
        }
        etInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val str = s?.toString().orEmpty()
                val lines = if (str.isEmpty()) 0 else str.count { it == '\n' } + 1
                val bytes = str.toByteArray(Charsets.UTF_8).size
                tvStats.text = "字符：${str.length} · 行数：$lines · UTF-8 字节：$bytes"
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })

        val tvOut = resultBox("处理结果将显示在此")

        fun makeActionRow(pairs: List<Pair<String, () -> Unit>>): LinearLayout {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (6 * dp).toInt() }
            }
            pairs.forEachIndexed { idx, (label, action) ->
                val btn = tonalButton().apply {
                    layoutParams = LinearLayout.LayoutParams(0, (42 * dp).toInt(), 1f).apply {
                        if (idx < pairs.lastIndex) marginEnd = (6 * dp).toInt()
                    }
                    text = label
                    textSize = 12f
                    cornerRadius = (12 * dp).toInt()
                    setOnClickListener { action() }
                }
                row.addView(btn)
            }
            return row
        }

        val row1 = makeActionRow(
            listOf(
                "Base64 编码" to { tvOut.text = TextCodecEngine.base64Encode(etInput.text.toString()) },
                "Base64 解码" to {
                    TextCodecEngine.base64Decode(etInput.text.toString())
                        .onSuccess { tvOut.text = it }
                        .onFailure { tvOut.text = "解码失败：非有效 Base64" }
                }
            )
        )
        val row2 = makeActionRow(
            listOf(
                "URL 编码" to { tvOut.text = TextCodecEngine.urlEncode(etInput.text.toString()) },
                "URL 解码" to {
                    TextCodecEngine.urlDecode(etInput.text.toString())
                        .onSuccess { tvOut.text = it }
                        .onFailure { tvOut.text = "URL 解码失败" }
                }
            )
        )
        val row3 = makeActionRow(
            listOf(
                "MD5" to { tvOut.text = TextCodecEngine.hash(etInput.text.toString(), "MD5") },
                "SHA-256" to { tvOut.text = TextCodecEngine.hash(etInput.text.toString(), "SHA-256") },
                "复制结果" to { copyText(tvOut.text.toString()) }
            )
        )

        inner.addView(etInput)
        inner.addView(tvStats)
        inner.addView(row1)
        inner.addView(row2)
        inner.addView(row3)
        inner.addView(tvOut)
        host.addView(card)
    }

    private fun renderColorAndBaseTool() {
        val host = binding.extraToolHost
        host.removeAllViews()
        val dp = resources.displayMetrics.density

        // 1. Radix converter
        val (baseCard, baseInner) = cardShell("进制转换（2 / 8 / 10 / 16）")
        val etNum = styledEditText("输入整数（十进制，如 255；或 0xFF 选十六进制）", "255")
        val tvBaseOut = resultBox("BIN: 11111111\nOCT: 377\nDEC: 255\nHEX: FF")

        val baseRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("按 10 进制" to 10, "按 16 进制" to 16, "按 2 进制" to 2).forEachIndexed { idx, (label, radix) ->
            val btn = tonalButton().apply {
                layoutParams = LinearLayout.LayoutParams(0, (40 * dp).toInt(), 1f).apply {
                    if (idx < 2) marginEnd = (6 * dp).toInt()
                }
                text = label
                textSize = 12f
                cornerRadius = (12 * dp).toInt()
                setOnClickListener {
                    TextCodecEngine.convertRadix(etNum.text.toString(), radix)
                        .onSuccess { map ->
                            tvBaseOut.text = "BIN: ${map[2]}\nOCT: ${map[8]}\nDEC: ${map[10]}\nHEX: ${map[16]}"
                        }
                        .onFailure { tvBaseOut.text = "输入数值与进制不匹配" }
                }
            }
            baseRow.addView(btn)
        }
        baseInner.addView(etNum)
        baseInner.addView(baseRow)
        baseInner.addView(tvBaseOut)
        host.addView(baseCard)

        // 2. RGB / HEX Color Picker
        val (colorCard, colorInner) = cardShell("RGB / HEX 调色板")
        var rVal = 47
        var gVal = 107
        var bVal = 255

        val preview = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (76 * dp).toInt()
            ).apply { bottomMargin = (10 * dp).toInt() }
        }
        val tvColorCode = TextView(this).apply {
            textSize = 15f
            paint.isFakeBoldText = true
            setTextColor(ContextCompat.getColor(this@ToolsActivity, R.color.textColorPrimary))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, (10 * dp).toInt())
        }

        fun updateColor() {
            val c = Color.rgb(rVal, gVal, bVal)
            val hex = String.format(Locale.US, "#%02X%02X%02X", rVal, gVal, bVal)
            preview.background = GradientDrawable().apply {
                cornerRadius = 14 * dp
                setColor(c)
            }
            tvColorCode.text = "$hex   ·   RGB($rVal, $gVal, $bVal)"
        }

        fun sliderRow(label: String, initial: Int, onChange: (Int) -> Unit): LinearLayout {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, (4 * dp).toInt(), 0, (4 * dp).toInt())
            }
            val tv = TextView(this).apply {
                text = label
                width = (28 * dp).toInt()
                setTextColor(ContextCompat.getColor(this@ToolsActivity, R.color.textColorSecondary))
            }
            val seek = SeekBar(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                max = 255
                progress = initial
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar?, p: Int, f: Boolean) {
                        onChange(p)
                        updateColor()
                    }
                    override fun onStartTrackingTouch(s: SeekBar?) = Unit
                    override fun onStopTrackingTouch(s: SeekBar?) = Unit
                })
            }
            row.addView(tv)
            row.addView(seek)
            return row
        }

        val btnCopyHex = tonalButton().apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * dp).toInt() }
            text = "复制 HEX 色值"
            cornerRadius = (12 * dp).toInt()
            setOnClickListener {
                copyText(String.format(Locale.US, "#%02X%02X%02X", rVal, gVal, bVal))
            }
        }

        colorInner.addView(preview)
        colorInner.addView(tvColorCode)
        colorInner.addView(sliderRow("R", rVal) { rVal = it })
        colorInner.addView(sliderRow("G", gVal) { gVal = it })
        colorInner.addView(sliderRow("B", bVal) { bVal = it })
        colorInner.addView(btnCopyHex)
        updateColor()
        host.addView(colorCard)
    }

    private fun renderDateCalcTool() {
        val host = binding.extraToolHost
        host.removeAllViews()
        val dp = resources.displayMetrics.density

        val cal = Calendar.getInstance()
        val today = String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )

        val (card1, inner1) = cardShell("日期间隔计算")
        val etStart = styledEditText("起始日期 (YYYY-MM-DD)", today)
        val etEnd = styledEditText("目标日期 (YYYY-MM-DD)", "${cal.get(Calendar.YEAR) + 1}-01-01")
        val tvDiff = resultBox("—")
        val btnDiff = MaterialButton(this).apply {
            text = "计算间隔天数"
            cornerRadius = (12 * dp).toInt()
            setOnClickListener {
                TextCodecEngine.daysBetween(etStart.text.toString(), etEnd.text.toString())
                    .onSuccess { days ->
                        val absD = kotlin.math.abs(days)
                        val weeks = absD / 7
                        val rem = absD % 7
                        tvDiff.text = "相隔 $days 天（约 $weeks 周 $rem 天）"
                    }
                    .onFailure { tvDiff.text = it.message ?: "日期格式错误" }
            }
        }
        inner1.addView(etStart)
        inner1.addView(etEnd)
        inner1.addView(btnDiff)
        inner1.addView(tvDiff)
        host.addView(card1)

        val (card2, inner2) = cardShell("日期推算")
        val etBase = styledEditText("基准日期 (YYYY-MM-DD)", today)
        val etDelta = styledEditText("增减天数（负数为往前推算）", "100").apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_SIGNED
        }
        val tvProj = resultBox("—")
        val btnProj = tonalButton().apply {
            text = "推算目标日期"
            cornerRadius = (12 * dp).toInt()
            setOnClickListener {
                val delta = etDelta.text.toString().trim().toIntOrNull()
                if (delta == null) {
                    tvProj.text = "请输入有效天数"
                } else {
                    TextCodecEngine.addDays(etBase.text.toString(), delta)
                        .onSuccess { tvProj.text = "目标日期：$it" }
                        .onFailure { tvProj.text = it.message ?: "格式错误" }
                }
            }
        }
        inner2.addView(etBase)
        inner2.addView(etDelta)
        inner2.addView(btnProj)
        inner2.addView(tvProj)
        host.addView(card2)
    }

    private fun renderPomodoroTool() {
        val host = binding.extraToolHost
        host.removeAllViews()
        val dp = resources.displayMetrics.density

        val (card, inner) = cardShell("专注番茄钟")
        val clock = getSharedPreferences("pomodoro", MODE_PRIVATE)
        var duration = clock.getLong("duration", 25 * 60000L)
        var deadline = clock.getLong("end", 0)
        pomodoroRemainingMs = if (deadline > 0) (deadline - System.currentTimeMillis()).coerceIn(0L, duration)
            else clock.getLong("left", duration)
        val resumeTimer = deadline > 0 && pomodoroRemainingMs > 0
        fun persist() {
            clock.edit().putLong("duration", duration).putLong("end", deadline)
                .putLong("left", pomodoroRemainingMs).apply()
        }
        val tvClock = TextView(this).apply {
            gravity = Gravity.CENTER
            textSize = 46f
            paint.isFakeBoldText = true
            setTextColor(ContextCompat.getColor(this@ToolsActivity, R.color.brandPrimary))
            setPadding(0, (18 * dp).toInt(), 0, (18 * dp).toInt())
        }

        fun formatClock(ms: Long): String {
            val totalSec = ((ms + 999) / 1000L).coerceAtLeast(0L)
            return String.format(Locale.US, "%02d:%02d", totalSec / 60, totalSec % 60)
        }
        tvClock.text = formatClock(pomodoroRemainingMs)

        lateinit var btnStart: MaterialButton
        val presetRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (14 * dp).toInt() }
        }
        listOf("专注 25m" to 25, "短专注 15m" to 15, "休息 5m" to 5).forEachIndexed { idx, (label, mins) ->
            val b = tonalButton().apply {
                layoutParams = LinearLayout.LayoutParams(0, (40 * dp).toInt(), 1f).apply {
                    if (idx < 2) marginEnd = (6 * dp).toInt()
                }
                text = label
                textSize = 12f
                cornerRadius = (12 * dp).toInt()
                setOnClickListener {
                    pomodoroTimer?.cancel()
                    pomodoroRunning = false
                    duration = mins * 60000L
                    deadline = 0
                    pomodoroRemainingMs = duration
                    persist()
                    tvClock.text = formatClock(pomodoroRemainingMs)
                    btnStart.text = "开始计时"
                }
            }
            presetRow.addView(b)
        }

        val ctrlRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btnStart = MaterialButton(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, (48 * dp).toInt(), 1.3f).apply {
                marginEnd = (8 * dp).toInt()
            }
            text = if (pomodoroRemainingMs in 1 until duration) "继续" else "开始计时"
            cornerRadius = (14 * dp).toInt()
            setOnClickListener {
                if (pomodoroRunning) {
                    pomodoroTimer?.cancel()
                    pomodoroRunning = false
                    pomodoroRemainingMs = (deadline - System.currentTimeMillis()).coerceIn(0L, duration)
                    deadline = 0
                    persist()
                    text = "继续"
                } else {
                    if (pomodoroRemainingMs <= 0) pomodoroRemainingMs = duration
                    deadline = System.currentTimeMillis() + pomodoroRemainingMs
                    persist()
                    pomodoroRunning = true
                    text = "暂停"
                    pomodoroTimer = object : CountDownTimer(pomodoroRemainingMs, 1000L) {
                        override fun onTick(millisUntilFinished: Long) {
                            pomodoroRemainingMs = millisUntilFinished
                            tvClock.text = formatClock(millisUntilFinished)
                        }

                        override fun onFinish() {
                            pomodoroRunning = false
                            pomodoroRemainingMs = 0L
                            deadline = 0
                            persist()
                            tvClock.text = "00:00"
                            btnStart.text = "开始计时"
                            Toast.makeText(this@ToolsActivity, "计时完成！", Toast.LENGTH_LONG).show()
                        }
                    }.start()
                }
            }
        }
        val btnReset = tonalButton().apply {
            layoutParams = LinearLayout.LayoutParams(0, (48 * dp).toInt(), 0.8f)
            text = "重置"
            cornerRadius = (14 * dp).toInt()
            setOnClickListener {
                pomodoroTimer?.cancel()
                pomodoroRunning = false
                deadline = 0
                pomodoroRemainingMs = duration
                persist()
                tvClock.text = formatClock(pomodoroRemainingMs)
                btnStart.text = "开始计时"
            }
        }
        if (resumeTimer) btnStart.performClick()
        ctrlRow.addView(btnStart)
        ctrlRow.addView(btnReset)

        inner.addView(tvClock)
        inner.addView(presetRow)
        inner.addView(ctrlRow)
        host.addView(card)
    }

    private fun copyText(text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("realm_tool", text))
        Toast.makeText(this, "已复制到剪贴板", Toast.LENGTH_SHORT).show()
    }

    private fun setupUnitConverter() {
        val group = binding.unitCategoryGroup
        group.removeAllViews()
        UnitConverterEngine.Category.entries.forEach { cat ->
            val chip = Chip(this).apply {
                id = View.generateViewId()
                text = cat.displayName
                isCheckable = true
                isCheckedIconVisible = false
                isChecked = cat == currentCategory
                setOnClickListener {
                    currentCategory = cat
                    bindUnitSpinners()
                }
            }
            group.addView(chip)
        }

        val itemSelected = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) = recalcUnits()
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
        binding.spinnerFrom.onItemSelectedListener = itemSelected
        binding.spinnerTo.onItemSelectedListener = itemSelected

        binding.etUnitValue.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = recalcUnits()
            override fun afterTextChanged(s: Editable?) = Unit
        })

        binding.btnSwapUnits.setOnClickListener {
            val fromPos = binding.spinnerFrom.selectedItemPosition
            val toPos = binding.spinnerTo.selectedItemPosition
            binding.spinnerFrom.setSelection(toPos)
            binding.spinnerTo.setSelection(fromPos)
        }

        bindUnitSpinners()
    }

    private fun bindUnitSpinners() {
        currentUnits = UnitConverterEngine.getUnits(currentCategory)
        val labels = currentUnits.map { it.label }
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
        binding.spinnerFrom.adapter = adapter
        binding.spinnerTo.adapter = adapter
        binding.spinnerFrom.setSelection(if (currentUnits.size > 2) 2 else 0)
        binding.spinnerTo.setSelection(if (currentUnits.size > 3) 3 else minOf(1, currentUnits.lastIndex))
        recalcUnits()
    }

    private fun recalcUnits() {
        if (currentUnits.isEmpty()) return
        val raw = binding.etUnitValue.text?.toString()?.trim().orEmpty()
        val value = raw.toDoubleOrNull()
        if (value == null) {
            binding.tvUnitResult.text = "—"
            binding.unitReferenceList.removeAllViews()
            return
        }
        val fromIdx = binding.spinnerFrom.selectedItemPosition.coerceIn(0, currentUnits.lastIndex)
        val toIdx = binding.spinnerTo.selectedItemPosition.coerceIn(0, currentUnits.lastIndex)
        val from = currentUnits[fromIdx]
        val to = currentUnits[toIdx]
        val out = UnitConverterEngine.convert(currentCategory, value, from, to)
        binding.tvUnitResult.text = "${UnitConverterEngine.formatValue(out)}  ${to.label}"

        val container = binding.unitReferenceList
        container.removeAllViews()
        val dp = resources.displayMetrics.density
        currentUnits.forEach { target ->
            val converted = UnitConverterEngine.convert(currentCategory, value, from, target)
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, (6 * dp).toInt(), 0, (6 * dp).toInt())
            }
            val labelTv = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                text = target.label
                setTextColor(ContextCompat.getColor(this@ToolsActivity, R.color.textColorSecondary))
                textSize = 13f
            }
            val valTv = TextView(this).apply {
                text = UnitConverterEngine.formatValue(converted)
                setTextColor(ContextCompat.getColor(this@ToolsActivity, R.color.textColorPrimary))
                textSize = 14f
            }
            row.addView(labelTv)
            row.addView(valTv)
            container.addView(row)
        }
    }

    private fun setupRandomizer() {
        binding.btnDrawNumbers.setOnClickListener {
            val min = binding.etRandMin.text?.toString()?.trim()?.toIntOrNull()
            val max = binding.etRandMax.text?.toString()?.trim()?.toIntOrNull()
            val count = binding.etRandCount.text?.toString()?.trim()?.toIntOrNull()
            if (min == null || max == null || count == null) {
                Toast.makeText(this, "请输入有效整数", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            RandomizerEngine.drawIntegers(min, max, count, binding.switchUnique.isChecked)
                .onSuccess { list -> binding.tvRandResult.text = list.joinToString("  ") }
                .onFailure { err -> Toast.makeText(this, err.message, Toast.LENGTH_SHORT).show() }
        }
        binding.btnFlipCoin.setOnClickListener {
            binding.tvRandResult.text = RandomizerEngine.flipCoin()
        }
        binding.btnPickCandidate.setOnClickListener {
            RandomizerEngine.pickOption(binding.etCandidates.text?.toString().orEmpty())
                .onSuccess { binding.tvPickResult.text = it }
                .onFailure { Toast.makeText(this, it.message, Toast.LENGTH_SHORT).show() }
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_tools, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_downloads -> {
                startActivity(Intent(this, DownloadManagerActivity::class.java))
                true
            }
            R.id.action_cache -> {
                startActivity(Intent(this, CacheManagerActivity::class.java))
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

}
