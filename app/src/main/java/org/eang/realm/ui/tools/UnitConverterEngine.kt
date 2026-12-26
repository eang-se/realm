package org.eang.realm.ui.tools

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

object UnitConverterEngine {

    enum class Category(val displayName: String) {
        LENGTH("长度"),
        WEIGHT("质量"),
        TEMPERATURE("温度"),
        AREA("面积"),
        STORAGE("存储"),
        SPEED("速度")
    }

    data class UnitDef(
        val id: String,
        val label: String,
        val toBaseFactor: Double = 1.0
    )

    private val unitsByCategory: Map<Category, List<UnitDef>> = mapOf(
        Category.LENGTH to listOf(
            UnitDef("mm", "毫米 (mm)", 0.001),
            UnitDef("cm", "厘米 (cm)", 0.01),
            UnitDef("m", "米 (m)", 1.0),
            UnitDef("km", "千米 (km)", 1000.0),
            UnitDef("in", "英寸 (in)", 0.0254),
            UnitDef("ft", "英尺 (ft)", 0.3048),
            UnitDef("mi", "英里 (mi)", 1609.344)
        ),
        Category.WEIGHT to listOf(
            UnitDef("mg", "毫克 (mg)", 0.000001),
            UnitDef("g", "克 (g)", 0.001),
            UnitDef("kg", "千克 (kg)", 1.0),
            UnitDef("t", "吨 (t)", 1000.0),
            UnitDef("oz", "盎司 (oz)", 0.028349523125),
            UnitDef("lb", "磅 (lb)", 0.45359237)
        ),
        Category.TEMPERATURE to listOf(
            UnitDef("c", "摄氏度 (°C)"),
            UnitDef("f", "华氏度 (°F)"),
            UnitDef("k", "开尔文 (K)")
        ),
        Category.AREA to listOf(
            UnitDef("cm2", "平方厘米 (cm²)", 0.0001),
            UnitDef("m2", "平方米 (m²)", 1.0),
            UnitDef("ha", "公顷 (ha)", 10000.0),
            UnitDef("km2", "平方千米 (km²)", 1_000_000.0),
            UnitDef("ft2", "平方英尺 (ft²)", 0.09290304)
        ),
        Category.STORAGE to listOf(
            UnitDef("b", "字节 (B)", 1.0),
            UnitDef("kb", "KB (1024 B)", 1024.0),
            UnitDef("mb", "MB", 1024.0 * 1024.0),
            UnitDef("gb", "GB", 1024.0 * 1024.0 * 1024.0),
            UnitDef("tb", "TB", 1024.0 * 1024.0 * 1024.0 * 1024.0)
        ),
        Category.SPEED to listOf(
            UnitDef("ms", "米/秒 (m/s)", 1.0),
            UnitDef("kmh", "千米/时 (km/h)", 1.0 / 3.6),
            UnitDef("mph", "英里/时 (mph)", 0.44704),
            UnitDef("kn", "节 (kn)", 1852.0 / 3600.0)
        )
    )

    fun getUnits(category: Category): List<UnitDef> = unitsByCategory[category].orEmpty()

    fun convert(category: Category, value: Double, from: UnitDef, to: UnitDef): Double {
        if (from.id == to.id) return value
        if (category == Category.TEMPERATURE) {
            val celsius = when (from.id) {
                "f" -> (value - 32.0) * 5.0 / 9.0
                "k" -> value - 273.15
                else -> value
            }
            return when (to.id) {
                "f" -> celsius * 9.0 / 5.0 + 32.0
                "k" -> celsius + 273.15
                else -> celsius
            }
        }
        val base = value * from.toBaseFactor
        return base / to.toBaseFactor
    }

    fun formatValue(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return "—"
        if (value == 0.0) return "0"
        val absVal = abs(value)
        if (absVal >= 1e12 || (absVal > 0 && absVal < 1e-6)) {
            return String.format("%.6e", value)
        }
        return BigDecimal.valueOf(value)
            .setScale(6, RoundingMode.HALF_UP)
            .stripTrailingZeros()
            .toPlainString()
    }
}
