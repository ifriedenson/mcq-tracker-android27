package com.mcq_tracker.domain

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.util.Locale

/**
 * Port of the unit tables and conversion maths in `src/reference-data.js`.
 * Factors are relative to each category's base unit; temperature is converted
 * with offsets, not a scale factor.
 */
object ReferenceUnits {
    data class Unit(val id: String, val label: String, val factor: Double? = null)
    data class Category(val id: String, val label: String, val units: List<Unit>)

    val CATEGORIES: List<Category> = listOf(
        Category("length", "Length", listOf(
            Unit("mm", "millimetres (mm)", 0.001),
            Unit("cm", "centimetres (cm)", 0.01),
            Unit("m", "metres (m)", 1.0),
            Unit("km", "kilometres (km)", 1000.0),
            Unit("in", "inches (in)", 0.0254),
            Unit("ft", "feet (ft)", 0.3048),
            Unit("yd", "yards (yd)", 0.9144),
            Unit("mi", "miles (mi)", 1609.344),
        )),
        Category("mass", "Mass", listOf(
            Unit("mg", "milligrams (mg)", 1e-06),
            Unit("g", "grams (g)", 0.001),
            Unit("kg", "kilograms (kg)", 1.0),
            Unit("oz", "ounces (oz)", 0.028349523125),
            Unit("lb", "pounds (lb)", 0.45359237),
            Unit("t", "metric tonnes (t)", 1000.0),
        )),
        Category("volume", "Volume", listOf(
            Unit("ml", "millilitres (mL)", 0.001),
            Unit("l", "litres (L)", 1.0),
            Unit("m3", "cubic metres (m^3)", 1000.0),
            Unit("tsp", "teaspoons (US)", 0.00492892159375),
            Unit("tbsp", "tablespoons (US)", 0.01478676478125),
            Unit("floz", "fluid ounces (US)", 0.0295735295625),
            Unit("cup", "cups (US)", 0.2365882365),
            Unit("pt", "pints (US)", 0.473176473),
            Unit("qt", "quarts (US)", 0.946352946),
            Unit("gal", "gallons (US)", 3.785411784),
        )),
        Category("temperature", "Temperature", listOf(
            Unit("c", "Celsius (C)"),
            Unit("f", "Fahrenheit (F)"),
            Unit("k", "kelvin (K)"),
        )),
        Category("time", "Time", listOf(
            Unit("ms", "milliseconds (ms)", 0.001),
            Unit("s", "seconds (s)", 1.0),
            Unit("min", "minutes (min)", 60.0),
            Unit("h", "hours (h)", 3600.0),
            Unit("day", "days", 86400.0),
        )),
        Category("speed", "Speed", listOf(
            Unit("mps", "metres/second (m/s)", 1.0),
            Unit("kmh", "kilometres/hour (km/h)", 0.2777777777777778),
            Unit("mph", "miles/hour (mph)", 0.44704),
            Unit("knot", "knots", 0.5144444444444445),
        )),
        Category("energy", "Energy", listOf(
            Unit("j", "joules (J)", 1.0),
            Unit("kj", "kilojoules (kJ)", 1000.0),
            Unit("cal", "calories (cal)", 4.184),
            Unit("kcal", "kilocalories (kcal)", 4184.0),
            Unit("wh", "watt-hours (Wh)", 3600.0),
            Unit("kwh", "kilowatt-hours (kWh)", 3600000.0),
        )),
        Category("pressure", "Pressure", listOf(
            Unit("pa", "pascals (Pa)", 1.0),
            Unit("kpa", "kilopascals (kPa)", 1000.0),
            Unit("bar", "bar", 100000.0),
            Unit("atm", "atmospheres (atm)", 101325.0),
            Unit("psi", "pounds/square inch (psi)", 6894.757293168),
            Unit("mmhg", "millimetres of mercury (mm Hg)", 133.322368421),
            Unit("torr", "torr", 133.322368421),
        )),
        Category("angle", "Angle", listOf(
            Unit("deg", "degrees", 1.0),
            Unit("rad", "radians", 57.29577951308232),
            Unit("grad", "gradians", 0.9),
            Unit("turn", "turns", 360.0),
        )),
        Category("data", "Digital data", listOf(
            Unit("b", "bytes (B)", 1.0),
            Unit("kb", "kilobytes (KB, 1000 B)", 1000.0),
            Unit("kib", "kibibytes (KiB, 1024 B)", 1024.0),
            Unit("mb", "megabytes (MB, 10^6 B)", 1000000.0),
            Unit("mib", "mebibytes (MiB, 2^20 B)", 1048576.0),
            Unit("gb", "gigabytes (GB, 10^9 B)", 1000000000.0),
            Unit("gib", "gibibytes (GiB, 2^30 B)", 1073741824.0),
        )),
    )

    fun category(id: String): Category? = CATEGORIES.firstOrNull { it.id == id }

    fun unit(categoryId: String, unitId: String): Unit? =
        category(categoryId)?.units?.firstOrNull { it.id == unitId }

    fun defaultUnits(category: Category): Pair<Unit, Unit> {
        val first = category.units.first()
        return first to (category.units.getOrNull(1) ?: first)
    }

    /** Number coercion matches Number(value) in the plugin: blank is zero, junk is null. */
    fun parseNumber(raw: String?): Double? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return 0.0
        return text.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    fun convert(value: Double?, categoryId: String, fromId: String, toId: String): Double? {
        val amount = value?.takeIf { it.isFinite() } ?: return null
        val cat = category(categoryId) ?: return null
        val from = cat.units.firstOrNull { it.id == fromId } ?: return null
        val to = cat.units.firstOrNull { it.id == toId } ?: return null
        if (cat.id == "temperature") {
            val kelvin = temperatureToKelvin(amount, from.id) ?: return null
            return kelvinFrom(kelvin, to.id)
        }
        if (from.factor == null || to.factor == null) return null
        return amount * from.factor / to.factor
    }

    fun temperatureToKelvin(value: Double, unitId: String): Double? = when (unitId) {
        "c" -> value + 273.15
        "f" -> (value - 32) * 5 / 9 + 273.15
        "k" -> value
        else -> null
    }

    fun kelvinFrom(value: Double, unitId: String): Double? = when (unitId) {
        "c" -> value - 273.15
        "f" -> (value - 273.15) * 9 / 5 + 32
        "k" -> value
        else -> null
    }

    /** Unit shown after the result: the parenthesised symbol, or the whole label. */
    fun suffix(unit: Unit): String {
        val match = Regex("""\(([^)]+)\)$""").find(unit.label)
        return match?.groupValues?.get(1) ?: unit.label
    }

    /** Port of formatReferenceNumber: six significant digits, fixed outside 1e9/1e-4. */
    fun formatNumber(value: Double, digits: Int = 6): String {
        if (!value.isFinite()) return ""
        if (value == 0.0) return "0"
        val places = digits.coerceIn(1, 12)
        val abs = kotlin.math.abs(value)
        if (abs >= 1_000_000_000 || abs < 0.0001) {
            val text = String.format(Locale.US, "%.${minOf(places, 8)}e", value)
            val (mantissa, exponent) = text.split("e")
            val number = exponent.toInt()
            return "${mantissa}e$number"
        }
        val rounded = BigDecimal(value).round(MathContext(places, RoundingMode.HALF_UP))
        return rounded.stripTrailingZeros().toPlainString()
    }
}
