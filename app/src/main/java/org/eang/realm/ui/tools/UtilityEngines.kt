package org.eang.realm.ui.tools

import java.math.BigDecimal
import java.math.RoundingMode
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

object ExpressionEvaluator {

    fun evaluate(rawExpr: String): Result<Double> = runCatching {
        val expr = rawExpr
            .replace("×", "*")
            .replace("÷", "/")
            .replace("π", Math.PI.toString())
            .replace(" ", "")
        if (expr.isEmpty()) error("表达式为空")
        val parser = Parser(expr)
        val result = parser.parseExpression()
        if (parser.pos < expr.length) error("无法解析字符 '${expr[parser.pos]}'")
        if (result.isNaN() || result.isInfinite()) error("运算结果无效")
        result
    }

    fun format(v: Double): String {
        if (v == 0.0) return "0"
        return BigDecimal.valueOf(v)
            .setScale(8, RoundingMode.HALF_UP)
            .stripTrailingZeros()
            .toPlainString()
    }

    private class Parser(private val s: String) {
        var pos = 0

        fun parseExpression(): Double {
            var x = parseTerm()
            while (pos < s.length) {
                x = when (s[pos]) {
                    '+' -> { pos++; x + parseTerm() }
                    '-' -> { pos++; x - parseTerm() }
                    else -> break
                }
            }
            return x
        }

        private fun parseTerm(): Double {
            var x = parsePower()
            while (pos < s.length) {
                x = when (s[pos]) {
                    '*' -> { pos++; x * parsePower() }
                    '/' -> {
                        pos++
                        val d = parsePower()
                        if (d == 0.0) error("除数不能为 0")
                        x / d
                    }
                    '%' -> { pos++; x % parsePower() }
                    else -> break
                }
            }
            return x
        }

        private fun parsePower(): Double {
            var x = parseUnary()
            if (pos < s.length && s[pos] == '^') {
                pos++
                x = x.pow(parsePower())
            }
            return x
        }

        private fun parseUnary(): Double {
            if (pos < s.length && s[pos] == '+') { pos++; return parseUnary() }
            if (pos < s.length && s[pos] == '-') { pos++; return -parseUnary() }
            return parsePrimary()
        }

        private fun parsePrimary(): Double {
            if (pos >= s.length) error("表达式不完整")
            if (s[pos] == '(') {
                pos++
                val v = parseExpression()
                if (pos >= s.length || s[pos] != ')') error("缺少右括号")
                pos++
                return v
            }
            val start = pos
            if (s[pos].isDigit() || s[pos] == '.') {
                while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) pos++
                return s.substring(start, pos).toDouble()
            }
            if (s[pos].isLetter()) {
                while (pos < s.length && s[pos].isLetter()) pos++
                val name = s.substring(start, pos).lowercase(Locale.US)
                if (name == "pi") return Math.PI
                if (name == "e") return Math.E
                val arg = parsePrimary()
                return when (name) {
                    "sqrt" -> {
                        if (arg < 0) error("负数不能开平方")
                        sqrt(arg)
                    }
                    "sin" -> sin(Math.toRadians(arg))
                    "cos" -> cos(Math.toRadians(arg))
                    "tan" -> tan(Math.toRadians(arg))
                    "ln" -> ln(arg)
                    "log" -> log10(arg)
                    else -> error("未知函数：$name")
                }
            }
            error("非法字符 '${s[pos]}'")
        }
    }
}

object TextCodecEngine {

    fun base64Encode(input: String): String {
        val bytes = input.toByteArray(Charsets.UTF_8)
        return okio.ByteString.Companion.run { bytes.toByteString().base64() }
    }

    fun base64Decode(input: String): Result<String> = runCatching {
        val bytes = okio.ByteString.Companion.run { requireNotNull(input.trim().decodeBase64()).toByteArray() }
        String(bytes, Charsets.UTF_8)
    }

    fun urlEncode(input: String): String = URLEncoder.encode(input, "UTF-8")

    fun urlDecode(input: String): Result<String> = runCatching {
        URLDecoder.decode(input, "UTF-8")
    }

    fun hash(input: String, algorithm: String): String {
        val digest = MessageDigest.getInstance(algorithm).digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun convertRadix(raw: String, fromBase: Int): Result<Map<Int, String>> = runCatching {
        val cleaned = raw.trim().removePrefix("0x").removePrefix("0X")
        val value = cleaned.toLong(fromBase)
        mapOf(
            2 to value.toString(2),
            8 to value.toString(8),
            10 to value.toString(10),
            16 to value.toString(16).uppercase(Locale.US)
        )
    }

    fun daysBetween(date1: String, date2: String): Result<Long> = runCatching {
        val c1 = parseYmd(date1)
        val c2 = parseYmd(date2)
        val diffMs = c2.timeInMillis - c1.timeInMillis
        TimeUnit.MILLISECONDS.toDays(diffMs)
    }

    fun addDays(baseDate: String, deltaDays: Int): Result<String> = runCatching {
        val c = parseYmd(baseDate)
        c.add(Calendar.DAY_OF_YEAR, deltaDays)
        String.format(
            Locale.US,
            "%04d-%02d-%02d",
            c.get(Calendar.YEAR),
            c.get(Calendar.MONTH) + 1,
            c.get(Calendar.DAY_OF_MONTH)
        )
    }

    private fun parseYmd(str: String): Calendar {
        val parts = str.trim().split('-', '/', '.')
        require(parts.size == 3) { "日期格式应为 YYYY-MM-DD" }
        val y = parts[0].toInt()
        val m = parts[1].toInt()
        val d = parts[2].toInt()
        require(m in 1..12 && d in 1..31) { "日期数值无效" }
        require(y in 1..9999) { "年份无效" }
        return Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            isLenient = false
            clear()
            set(y, m - 1, d, 12, 0, 0)
            require(runCatching { timeInMillis }.isSuccess) { "日期不存在" }
        }
    }
}
