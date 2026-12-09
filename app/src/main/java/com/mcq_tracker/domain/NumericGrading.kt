package com.mcq_tracker.domain

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/**
 * Port of the plugin's `src/numeric-grading.js`.
 *
 * The plugin deliberately does not evaluate expressions. It reads the number a
 * student wrote (fraction, decimal, scientific notation or percentage), checks
 * an optional unit, and compares it with the note's answer using an optional
 * absolute, relative or percentage tolerance.
 *
 * A text answer may also be written as a different polynomial expression; that
 * conservative comparison lives in [ExpressionEquivalence], a direct port of
 * `src/polynomial.js`.
 */
object NumericGrading {
    /** A reason as a string key plus its values. */
    private fun line(key: String, vararg args: String): Pair<String, List<String>> =
        key to args.toList()

    /** The English sentence for a key. The export file keeps this wording. */
    private fun englishReason(line: Pair<String, List<String>>): String {
        val a = line.second
        return when (line.first) {
            "grading_range_units" -> "The stored range uses incompatible units."
            "grading_unit_dimension" -> "Unit ${a[0]} is not compatible with ${a[1]}."
            "grading_unit_unknown" -> "Unit ${a[0]} is not recognized."
            "grading_cannot_compare" -> "${a[0]} cannot be compared with ${a[1]}."
            "grading_inside_range" -> "Inside the accepted range ${a[0]}."
            "grading_outside_range" -> "${a[0]} is outside ${a[1]}."
            "grading_stored_unit_bad" -> "The stored answer uses an unknown or incompatible unit (${a[0]})."
            "grading_exact_match" -> "Exact match for ${a[0]}."
            "grading_within_tolerance" -> "Within the ${a[0]} tolerance of ${a[1]}."
            "grading_not_equal" -> "${a[0]} is not ${a[1]}."
            "grading_sigfigs_exact" ->
                "Use exactly ${a[0]} significant figure${if (a[0] == "1") "" else "s"}; “${a[1]}” has ${a[2]}."
            "grading_sigfigs_min" ->
                "Use at least ${a[0]} significant figure${if (a[0] == "1") "" else "s"}; “${a[1]}” has ${a[2]}."
            else -> ""
        }
    }

    private val SUPERSCRIPT = mapOf(
        '⁰' to "0", '¹' to "1", '²' to "2", '³' to "3", '⁴' to "4",
        '⁵' to "5", '⁶' to "6", '⁷' to "7", '⁸' to "8", '⁹' to "9",
        '⁻' to "-", '⁺' to "+"
    )
    private val SUPERSCRIPT_OUT = mapOf(
        '0' to "⁰", '1' to "¹", '2' to "²", '3' to "³", '4' to "⁴",
        '5' to "⁵", '6' to "⁶", '7' to "⁷", '8' to "⁸", '9' to "⁹",
        '-' to "⁻", '+' to "⁺"
    )
    private val VULGAR_FRACTIONS = mapOf(
        '½' to "1/2", '⅓' to "1/3", '⅔' to "2/3", '¼' to "1/4", '¾' to "3/4",
        '⅕' to "1/5", '⅖' to "2/5", '⅗' to "3/5", '⅘' to "4/5", '⅙' to "1/6",
        '⅚' to "5/6", '⅛' to "1/8", '⅜' to "3/8", '⅝' to "5/8", '⅞' to "7/8"
    )

    private data class UnitDef(
        val id: String,
        val dimension: String,
        val factor: Double,
        val toBase: ((Double) -> Double)? = null,
        val fromBase: ((Double) -> Double)? = null
    )

    private val UNIT_DEFINITIONS: List<Pair<UnitDef, List<String>>> = listOf(
        // length
        UnitDef("m", "length", 1.0) to listOf("meter", "meters", "metre", "metres"),
        UnitDef("km", "length", 1000.0) to emptyList(),
        UnitDef("cm", "length", 0.01) to emptyList(),
        UnitDef("mm", "length", 0.001) to emptyList(),
        UnitDef("um", "length", 1e-6) to listOf("µm", "micrometer", "micrometers", "micron", "microns"),
        UnitDef("nm", "length", 1e-9) to listOf("nanometer", "nanometers"),
        UnitDef("in", "length", 0.0254) to listOf("inch", "inches"),
        UnitDef("ft", "length", 0.3048) to listOf("foot", "feet"),
        UnitDef("yd", "length", 0.9144) to listOf("yard", "yards"),
        UnitDef("mi", "length", 1609.344) to listOf("mile", "miles"),
        UnitDef("au", "length", 1.495978707e11) to listOf("astronomicalunit"),
        // mass
        UnitDef("kg", "mass", 1.0) to listOf("kilogram", "kilograms"),
        UnitDef("g", "mass", 0.001) to listOf("gram", "grams"),
        UnitDef("mg", "mass", 1e-6) to listOf("milligram", "milligrams"),
        UnitDef("ug", "mass", 1e-9) to listOf("µg", "microgram", "micrograms"),
        UnitDef("lb", "mass", 0.45359237) to listOf("lbs", "pound", "pounds"),
        UnitDef("oz", "mass", 0.028349523125) to listOf("ounce", "ounces"),
        UnitDef("tonne", "mass", 1000.0) to listOf("tonnes", "metricton", "metrictons"),
        // time
        UnitDef("s", "time", 1.0) to listOf("sec", "secs", "second", "seconds"),
        UnitDef("ms", "time", 0.001) to listOf("millisecond", "milliseconds"),
        UnitDef("min", "time", 60.0) to listOf("mins", "minute", "minutes"),
        UnitDef("h", "time", 3600.0) to listOf("hr", "hrs", "hour", "hours"),
        UnitDef("day", "time", 86400.0) to listOf("days"),
        // volume
        UnitDef("l", "volume", 1.0) to listOf("liter", "liters", "litre", "litres"),
        UnitDef("ml", "volume", 0.001) to listOf("milliliter", "milliliters", "millilitre", "millilitres"),
        UnitDef("cm3", "volume", 0.001) to listOf("cc", "cubiccentimeter", "cubiccentimeters"),
        UnitDef("m3", "volume", 1000.0) to listOf("cubicmeter", "cubicmeters"),
        UnitDef("gal", "volume", 3.785411784) to listOf("gallon", "gallons"),
        UnitDef("qt", "volume", 0.946352946) to listOf("quart", "quarts"),
        UnitDef("cup", "volume", 0.2365882365) to listOf("cups"),
        UnitDef("floz", "volume", 0.0295735295625) to listOf("fluidounce", "fluidounces"),
        // energy and work
        UnitDef("j", "energy", 1.0) to listOf("joule", "joules"),
        UnitDef("kj", "energy", 1000.0) to listOf("kilojoule", "kilojoules"),
        UnitDef("cal", "energy", 4.184) to listOf("calorie", "calories"),
        UnitDef("kcal", "energy", 4184.0) to listOf("kilocalorie", "kilocalories"),
        UnitDef("ev", "energy", 1.602176634e-19) to listOf("electronvolt", "electronvolts"),
        // force
        UnitDef("n", "force", 1.0) to listOf("newton", "newtons"),
        UnitDef("kn", "force", 1000.0) to listOf("kilonewton", "kilonewtons"),
        UnitDef("lbf", "force", 4.4482216152605) to listOf("poundforce"),
        // pressure
        UnitDef("pa", "pressure", 1.0) to listOf("pascal", "pascals"),
        UnitDef("kpa", "pressure", 1000.0) to listOf("kilopascal", "kilopascals"),
        UnitDef("mpa", "pressure", 1e6) to listOf("megapascal", "megapascals"),
        UnitDef("atm", "pressure", 101325.0) to listOf("atmosphere", "atmospheres"),
        UnitDef("mmhg", "pressure", 133.322387415) to emptyList(),
        UnitDef("torr", "pressure", 133.322368421) to emptyList(),
        // power
        UnitDef("w", "power", 1.0) to listOf("watt", "watts"),
        UnitDef("kw", "power", 1000.0) to listOf("kilowatt", "kilowatts"),
        UnitDef("mw", "power", 0.001) to listOf("milliwatt", "milliwatts"),
        // electricity and magnetism
        UnitDef("v", "voltage", 1.0) to listOf("volt", "volts"),
        UnitDef("mv", "voltage", 0.001) to listOf("millivolt", "millivolts"),
        UnitDef("a", "current", 1.0) to listOf("amp", "amps", "ampere", "amperes"),
        UnitDef("ma", "current", 0.001) to listOf("milliamp", "milliamps", "milliampere", "milliamperes"),
        UnitDef("c", "charge", 1.0) to listOf("coulomb", "coulombs"),
        UnitDef("ohm", "resistance", 1.0) to listOf("ohms", "ω"),
        UnitDef("kohm", "resistance", 1000.0) to listOf("kiloohm", "kiloohms"),
        UnitDef("f", "capacitance", 1.0) to listOf("farad", "farads"),
        UnitDef("t", "magneticfield", 1.0) to listOf("tesla", "teslas"),
        UnitDef("wb", "magneticflux", 1.0) to listOf("weber", "webers"),
        // frequency and amount
        UnitDef("hz", "frequency", 1.0) to listOf("hertz"),
        UnitDef("khz", "frequency", 1000.0) to listOf("kilohertz"),
        UnitDef("mhz", "frequency", 1e6) to listOf("megahertz"),
        UnitDef("ghz", "frequency", 1e9) to listOf("gigahertz"),
        UnitDef("mol", "amount", 1.0) to listOf("mole", "moles"),
        UnitDef("mmol", "amount", 0.001) to listOf("millimole", "millimoles"),
        UnitDef("umol", "amount", 1e-6) to listOf("µmol", "micromole", "micromoles"),
        UnitDef("molar", "concentration", 1.0) to listOf("mol/l", "molperliter", "m"),
        // speed and acceleration, the common compound units
        UnitDef("m/s", "speed", 1.0) to listOf("meterspersecond", "metrespersecond", "ms-1"),
        UnitDef("km/h", "speed", 1000.0 / 3600.0) to listOf("kph", "kilometersperhour", "kilometresperhour"),
        UnitDef("mi/h", "speed", 1609.344 / 3600.0) to listOf("mph", "milesperhour"),
        UnitDef("ft/s", "speed", 0.3048) to listOf("feetpersecond"),
        UnitDef("m/s2", "acceleration", 1.0) to listOf("meterspersecondsquared", "metrespersecondsquared"),
        // angles
        UnitDef("rad", "angle", 1.0) to listOf("radian", "radians"),
        UnitDef("deg", "angle", Math.PI / 180.0) to listOf("degree", "degrees")
    )

    private val UNIT_MAP = HashMap<String, UnitDef>()

    init {
        for ((def, aliases) in UNIT_DEFINITIONS) {
            for (name in listOf(def.id) + aliases) {
                val key = normalizeUnit(name)
                if (key.isNotEmpty() && !UNIT_MAP.containsKey(key)) UNIT_MAP[key] = def
            }
        }
        // Temperature is not a simple factor: it needs a conversion to kelvin.
        val kelvin = UnitDef("k", "temperature", 1.0, { v -> v }, { v -> v })
        val celsius = UnitDef("degc", "temperature", 1.0, { v -> v + 273.15 }, { v -> v - 273.15 })
        val fahrenheit = UnitDef(
            "degf", "temperature", 1.0,
            { v -> ((v - 32.0) * 5.0) / 9.0 + 273.15 },
            { v -> ((v - 273.15) * 9.0) / 5.0 + 32.0 }
        )
        for ((def, aliases) in listOf(
            kelvin to listOf("kelvin"),
            celsius to listOf("celsius", "centigrade"),
            fahrenheit to listOf("fahrenheit")
        )) {
            for (name in listOf(def.id) + aliases) {
                val key = normalizeUnit(name)
                if (key.isNotEmpty() && !UNIT_MAP.containsKey(key)) UNIT_MAP[key] = def
            }
        }
    }

    /* ----------------------------------------------------------- units */

    private fun superscriptToCaret(text: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch in SUPERSCRIPT) {
                out.append('^')
                while (i < text.length && text[i] in SUPERSCRIPT) {
                    out.append(SUPERSCRIPT[text[i]])
                    i++
                }
            } else {
                out.append(ch)
                i++
            }
        }
        return out.toString()
    }

    private fun normalizeUnit(raw: String): String {
        var unit = raw.trim()
        if (unit.isEmpty()) return ""
        // A bare capital M means molarity, not metres.
        if (unit == "M") return "molar"
        unit = superscriptToCaret(unit)
            .replace(Regex("[−–—]"), "-")
            .replace(Regex("[·⋅✕✖×]"), "*")
            .replace(Regex("[µμ]"), "u")
            .replace("°", "deg")
            .replace(Regex("\\bdegrees?\\b", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+"), "")
            .replace("*", "")
            .replace("^", "")
            .lowercase()
        unit = unit.replace(Regex("^deg(?:rees?)?"), "deg")
        return unit
    }

    private fun unitInfo(raw: String): UnitDef? {
        val key = normalizeUnit(raw)
        return if (key.isEmpty()) null else UNIT_MAP[key]
    }

    /** The canonical short id for a unit, or the normalised text when it is unknown. */
    fun canonicalUnit(raw: String): String {
        val key = normalizeUnit(raw)
        if (key.isEmpty()) return ""
        return UNIT_MAP[key]?.id ?: key
    }

    /**
     * Converts a value between two units. Returns the value or an error reason
     * ("unknown" or "dimension"); unknown units are never treated as compatible.
     */
    fun convertValue(value: Double, fromUnit: String, toUnit: String): Pair<Double?, String> {
        val from = unitInfo(fromUnit) ?: return null to "unknown"
        val to = unitInfo(toUnit) ?: return null to "unknown"
        if (from.dimension != to.dimension) return null to "dimension"
        val base = from.toBase?.invoke(value) ?: (value * from.factor)
        val out = to.fromBase?.invoke(base) ?: (base / to.factor)
        if (!out.isFinite()) return null to "number"
        return out to ""
    }

    /* ------------------------------------------------------- number text */

    fun normalizeText(text: String): String {
        var t = text.trim()
        if (t.isEmpty()) return ""
        // Accept a value copied out of a LaTeX/markdown answer box.
        t = t.replace(Regex("^\\$+|\\$+$"), "")
        if (t.startsWith("\\") && t.length >= 4) {
            // A value copied out of LaTeX: \( ... \) or \[ ... \].
            val opener = t.take(2)
            val closer = t.takeLast(2)
            if ((opener == "\\(" && closer == "\\)") || (opener == "\\[" && closer == "\\]")) {
                t = t.substring(2, t.length - 2)
            }
        }
        t = superscriptToCaret(t)
            .replace(Regex("[−–—]"), "-")
            .replace(Regex("[×✕✖⋅·]"), "*")
            .replace("\\times", "*")
            .replace("\\cdot", "*")
            .replace(Regex("[µμ]"), "u")
            .replace(Regex("[\\u00a0\\u202f\\u2009]"), " ")
            .replace(Regex("[½⅓⅔¼¾⅕⅖⅗⅘⅙⅚⅛⅜⅝⅞]")) { m -> VULGAR_FRACTIONS[m.value[0]] ?: m.value }
            .replace(Regex("\\s+"), " ")
            .trim()
        // Thousands separators, but only in groups of three.
        t = t.replace(Regex("(\\d),(?=\\d{3}(?:\\D|$))"), "$1")
        // 3.2 × 10^-3, 3.2 * 10^{-3} and 3.2 x 10^-3 are all scientific notation.
        t = t.replace(
            Regex(
                "([+-]?(?:\\d+(?:\\.\\d*)?|\\.\\d+))\\s*(?:\\*|x)\\s*10\\s*\\^?\\s*\\{?\\s*([+-]?\\d+)\\s*\\}?",
                RegexOption.IGNORE_CASE
            ),
            "$1e$2"
        )
        return t
    }

    /** Counts significant figures in a written number. Fractions return null (exact). */
    fun countSigFigs(literal: String): Int? {
        var s = literal.trim().replace(Regex("^[+-]"), "")
        if (s.isEmpty() || !s.any { it.isDigit() }) return null
        if (s.contains('e') || s.contains('E')) s = s.split(Regex("[eE]"))[0]
        s = s.replace(Regex("\\.$"), "")
        if (s.contains('.')) {
            val digits = s.replace(".", "").replace(Regex("^0+"), "")
            return if (digits.isEmpty()) 1 else digits.length
        }
        val trimmed = s.replace(Regex("^0+"), "").replace(Regex("0+$"), "")
        return if (trimmed.isEmpty()) 1 else trimmed.length
    }

    data class Quantity(
        val value: Double,
        val unit: String,
        val percent: Boolean,
        val fraction: Boolean,
        val sigFigs: Int?,
        val written: String,
        val inputValue: Double
    )

    /** Reads one number from text, or null when the text is not a number. */
    fun parseQuantity(raw: String): Quantity? {
        var text = normalizeText(raw)
        if (text.isEmpty()) return null
        var percent = false
        if (Regex("%\\s*$").containsMatchIn(text) || Regex("\\bpercent\\s*$", RegexOption.IGNORE_CASE).containsMatchIn(text)) {
            percent = true
            text = text.replace(Regex("%\\s*$"), "")
                .replace(Regex("\\bpercent\\s*$", RegexOption.IGNORE_CASE), "")
                .trim()
        }

        var value: Double? = null
        var fraction = false
        var sigFigs: Int? = null
        var rest = ""
        var written = text
        val number = "(?:\\d+(?:\\.\\d*)?|\\.\\d+)(?:[eE][+-]?\\d+)?"

        Regex("^([+-]?\\d+)\\s+(\\d+)\\s*/\\s*(\\d+)\\s*(.*)$").find(text)?.let { m ->
            // Mixed number: 1 1/2
            val whole = m.groupValues[1].toDoubleOrNull()
            val top = m.groupValues[2].toDoubleOrNull()
            val bottom = m.groupValues[3].toDoubleOrNull()
            if (whole == null || top == null || bottom == null || bottom == 0.0) return null
            val sign = if (whole < 0 || m.groupValues[1].startsWith("-")) -1.0 else 1.0
            value = whole + (sign * top) / bottom
            fraction = true
            written = "${m.groupValues[1]} ${m.groupValues[2]}/${m.groupValues[3]}"
            rest = m.groupValues[4].trim()
        }
        if (value == null) {
            // Simple fraction: 3/4, -3/4, 3.5/7
            Regex("^([+-]?$number)\\s*/\\s*([+-]?$number)\\s*(.*)$").find(text)?.let { m ->
                val top = m.groupValues[1].toDoubleOrNull()
                val bottom = m.groupValues[2].toDoubleOrNull()
                if (top == null || bottom == null || bottom == 0.0) return null
                value = top / bottom
                fraction = true
                written = "${m.groupValues[1]}/${m.groupValues[2]}"
                rest = m.groupValues[3].trim()
            }
        }
        if (value == null) {
            // Decimal or scientific notation, with an optional trailing unit.
            val m = Regex("^([+-]?$number)\\s*(.*)$").find(text) ?: return null
            value = m.groupValues[1].toDoubleOrNull() ?: return null
            written = m.groupValues[1]
            rest = m.groupValues[2].trim()
            sigFigs = countSigFigs(m.groupValues[1])
        }

        val numeric = value ?: return null
        if (!numeric.isFinite()) return null
        if (rest.isNotEmpty() && (rest[0].isDigit() || rest[0] == '.')) return null // "12 34" is not a unit
        if (rest.isNotEmpty() && unitInfo(rest) == null && rest.any { it.isDigit() || it == '^' || it == '+' || it == '*' || it == '/' }) {
            return null // "2^3" is an expression, not a unit
        }
        val finalValue = if (percent) numeric / 100.0 else numeric
        return Quantity(
            value = finalValue,
            unit = if (rest.isNotEmpty()) canonicalUnit(rest) else "",
            percent = percent,
            fraction = fraction,
            sigFigs = sigFigs,
            written = written,
            inputValue = if (percent) finalValue * 100.0 else finalValue
        )
    }

    /* --------------------------------------------------------- tolerance */

    private data class Tolerance(val delta: Double, val type: String, val amount: Double)

    private fun normalizeToleranceType(raw: String): String {
        val t = raw.trim().lowercase()
        return when {
            t.contains("percent") || t.contains("%") -> "percent"
            t.contains("rel") -> "relative"
            else -> "absolute"
        }
    }

    private fun toleranceFor(expected: Double, spec: NumericSpec): Tolerance {
        val raw = spec.tolerance ?: 0.0
        val amount = if (raw.isFinite() && raw > 0) raw else 0.0
        val type = normalizeToleranceType(spec.toleranceType)
        if (amount == 0.0) return Tolerance(0.0, "exact", 0.0)
        return when (type) {
            "relative" -> Tolerance(abs(expected) * amount, type, amount)
            "percent" -> Tolerance(abs(expected) * amount / 100.0, type, amount)
            else -> Tolerance(amount, "absolute", amount)
        }
    }

    private fun toleranceLabel(tol: Tolerance): String = when (tol.type) {
        "exact" -> "exact"
        "percent" -> "${formatNumber(tol.amount)}%"
        "relative" -> "${formatNumber(tol.amount * 100)}% relative"
        else -> "±${formatNumber(tol.amount)}"
    }

    /* ------------------------------------------------------------ ranges */

    private fun applyDefaultUnit(quantity: Quantity, defaultUnit: String): Pair<Quantity, String> {
        val target = if (defaultUnit.isNotEmpty()) canonicalUnit(defaultUnit) else ""
        if (target.isEmpty()) return quantity to ""
        if (quantity.unit.isEmpty()) return quantity.copy(unit = target) to ""
        if (quantity.unit == target) return quantity to ""
        val (converted, reason) = convertValue(quantity.value, quantity.unit, target)
        if (converted == null) return quantity to reason
        return quantity.copy(value = converted, unit = target) to ""
    }

    /** A range answer such as `[1.2, 1.4]`, `1.2..1.4` or `1.2 to 1.4`. */
    fun parseRange(raw: String): Alternative.Range? {
        val text = normalizeText(raw)
        if (text.isEmpty()) return null
        var loText = ""
        var hiText = ""
        var outerUnit = ""
        var inclusiveLo = true
        var inclusiveHi = true
        Regex("^\\s*([\\[(])\\s*(.*?)\\s*,\\s*(.*?)\\s*([\\])])\\s*(.*)$").find(text)?.let { m ->
            inclusiveLo = m.groupValues[1] == "["
            inclusiveHi = m.groupValues[4] == "]"
            loText = m.groupValues[2]
            hiText = m.groupValues[3]
            outerUnit = m.groupValues[5].trim()
        }
        if (loText.isEmpty() && hiText.isEmpty()) {
            val m = Regex("^\\s*(.*?)\\s*\\.\\.\\s*(.*?)\\s*$").find(text)
                ?: Regex("^\\s*(.*?)\\s+\\bto\\b\\s+(.*?)\\s*$", RegexOption.IGNORE_CASE).find(text)
                ?: return null
            loText = m.groupValues[1]
            hiText = m.groupValues[2]
        }
        var lo = parseQuantity(loText)
        var hi = parseQuantity(hiText)
        if (lo == null || hi == null) return null
        // A unit after the range applies to both ends; otherwise a unit on either
        // end applies to both.
        if (outerUnit.isNotEmpty()) {
            val target = canonicalUnit(outerUnit)
            if (lo.unit.isEmpty()) lo = lo.copy(unit = target)
            if (hi.unit.isEmpty()) hi = hi.copy(unit = target)
        }
        if (lo.unit.isEmpty() && hi.unit.isNotEmpty()) lo = lo.copy(unit = hi.unit)
        if (lo.unit.isNotEmpty() && hi.unit.isEmpty()) hi = hi.copy(unit = lo.unit)
        if (lo.unit.isNotEmpty() && hi.unit.isNotEmpty() && normalizeUnit(lo.unit) != normalizeUnit(hi.unit)) {
            val (converted, reason) = convertValue(hi.value, hi.unit, lo.unit)
            if (converted == null) {
                return Alternative.Range(0.0, 0.0, "", true, true, invalid = reason)
            }
            hi = hi.copy(value = converted, unit = lo.unit)
        }
        return Alternative.Range(
            lo = minOf(lo.value, hi.value),
            hi = maxOf(lo.value, hi.value),
            unit = lo.unit.ifEmpty { hi.unit },
            inclusiveLo = inclusiveLo,
            inclusiveHi = inclusiveHi
        )
    }

    /* ------------------------------------------------------ answer specs */

    private fun splitAlternatives(value: String): List<String> {
        if (value.isEmpty()) return emptyList()
        return value.split("|")
            .flatMap { it.split(Regex("\n+")) }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }

    private fun parseAnswerSpec(spec: NumericSpec): List<Alternative> {
        val defaultUnit = spec.defaultUnit.trim()
        val raw = splitAlternatives(spec.answer) +
            splitAlternatives(spec.acceptedAnswers) +
            splitAlternatives(spec.acceptedVariants)
        val alternatives = ArrayList<Alternative>()
        for (item in raw) {
            val range = parseRange(item)
            if (range != null) {
                if (range.invalid.isNotEmpty()) {
                    alternatives.add(range)
                } else {
                    alternatives.add(
                        if (range.unit.isEmpty() && defaultUnit.isNotEmpty()) {
                            range.copy(unit = canonicalUnit(defaultUnit))
                        } else {
                            range
                        }
                    )
                }
                continue
            }
            val quantity = parseQuantity(item)
            if (quantity != null) {
                val (withUnit, unitError) = applyDefaultUnit(quantity, defaultUnit)
                alternatives.add(
                    Alternative.Number(
                        value = withUnit.value,
                        unit = withUnit.unit,
                        unitError = unitError
                    )
                )
            } else {
                alternatives.add(Alternative.Text(item))
            }
        }
        return alternatives
    }

    /* ----------------------------------------------------------- display */

    private fun trimNumber(value: Double): String {
        if (!value.isFinite()) return value.toString()
        if (value == 0.0) return "0"
        val rounded = String.format("%.12f", value).trimEnd('0').trimEnd('.')
        return if (rounded == "-0") "0" else rounded
    }

    private fun formatNumber(value: Double): String {
        if (!value.isFinite()) return value.toString()
        if (value == 0.0) return "0"
        val absValue = abs(value)
        if (absValue >= 1e6 || absValue < 1e-4) {
            val exponent = floor(log10(absValue)).toInt()
            val mantissa = value / 10.0.pow(exponent)
            return "${trimNumber(mantissa)} × 10${toSuperscript(exponent.toString())}"
        }
        return trimNumber(value)
    }

    private fun toSuperscript(text: String): String =
        text.toCharArray().joinToString("") { SUPERSCRIPT_OUT[it] ?: it.toString() }

    private fun displayUnit(unit: String): String = when (unit) {
        "degc" -> "°C"
        "degf" -> "°F"
        "k" -> "K"
        "m/s2" -> "m/s²"
        "cm3" -> "cm³"
        "m3" -> "m³"
        "molar" -> "M"
        else -> unit
    }

    private fun unitSuffix(unit: String): String = if (unit.isEmpty()) "" else " ${displayUnit(unit)}"

    private fun describeQuantity(quantity: Quantity): String {
        if (quantity.percent) {
            return "${formatNumber(quantity.inputValue)}% (${formatNumber(quantity.value)})${unitSuffix(quantity.unit)}"
        }
        if (quantity.fraction) {
            return "${quantity.written} = ${formatNumber(quantity.value)}${unitSuffix(quantity.unit)}"
        }
        return "${formatNumber(quantity.value)}${unitSuffix(quantity.unit)}"
    }

    private fun describeAlternative(alt: Alternative): String = when (alt) {
        is Alternative.Text -> "“${alt.text}”"
        is Alternative.Range -> {
            val left = if (alt.inclusiveLo) "[" else "("
            val right = if (alt.inclusiveHi) "]" else ")"
            "$left${formatNumber(alt.lo)}, ${formatNumber(alt.hi)}$right${unitSuffix(alt.unit)}"
        }
        is Alternative.Number -> {
            val unit = if (alt.unitError.isNotEmpty()) " ${alt.unit}" else unitSuffix(alt.unit)
            "${formatNumber(alt.value)}$unit"
        }
    }

    /* ------------------------------------------------------ sig figs */

    private fun checkSigFigs(quantity: Quantity, spec: NumericSpec): Pair<String, List<String>>? {
        val required = spec.sigFigs ?: return null
        if (required <= 0) return null
        val sigFigs = quantity.sigFigs ?: return null
        val exact = Regex("exact|require|equal").containsMatchIn(spec.sigFigsMode.trim().lowercase())
        val args = listOf(required.toString(), quantity.written, sigFigs.toString())
        if (exact && sigFigs != required) return line("grading_sigfigs_exact", *args.toTypedArray())
        if (!exact && sigFigs < required) return line("grading_sigfigs_min", *args.toTypedArray())
        return null
    }

    /* --------------------------------------------------------- grading */

    private fun closeEnough(value: Double, expected: Double, tolerance: Tolerance): Boolean {
        val slack = maxOf(1.0, abs(value), abs(expected)) * 1e-12
        return abs(value - expected) <= tolerance.delta + slack
    }

    private fun rangeContains(value: Double, range: Alternative.Range, tolerance: Tolerance): Boolean {
        val slack = maxOf(1.0, abs(value), abs(range.lo), abs(range.hi)) * 1e-12
        val low = if (range.inclusiveLo) range.lo - tolerance.delta - slack else range.lo + slack
        val high = if (range.inclusiveHi) range.hi + tolerance.delta + slack else range.hi - slack
        return value in low..high
    }

    /**
     * Grades a student-produced numeric answer. Returns null when the note has
     * no answer key, otherwise a result that explains the decision.
     */
    fun gradeNumeric(spec: NumericSpec, chosen: String): GradedAnswer? {
        val alternatives = parseAnswerSpec(spec)
        if (alternatives.isEmpty()) return null
        val raw = chosen.trim()
        val expectedLabel = alternatives.joinToString(" or ") { describeAlternative(it) }

        alternatives.firstOrNull {
            it is Alternative.Text && Matching.normalizeTextAnswer(it.text) == Matching.normalizeTextAnswer(raw)
        }?.let {
            return GradedAnswer(
                true, "spr", "“$raw”", "Exact text match.", expectedLabel,
                reasonKey = "grading_exact_text"
            )
        }

        alternatives.firstOrNull {
            it is Alternative.Text && ExpressionEquivalence.equivalent(it.text, raw)
        }?.let {
            val text = (it as Alternative.Text).text
            return GradedAnswer(
                true, "spr",
                "Equivalent to $text: $raw",
                "The expression expands to the same polynomial.",
                expectedLabel,
                reasonKey = "grading_equivalent"
            )
        }

        if (raw.isEmpty()) {
            return GradedAnswer(
                false, "spr", "No answer entered.", "Enter a number to be graded.", expectedLabel,
                reasonKey = "grading_no_answer"
            )
        }

        val quantity = parseQuantity(raw)
        val numeric = alternatives.filterIsInstance<Alternative.Number>() +
            alternatives.filterIsInstance<Alternative.Range>()
        if (numeric.isEmpty()) {
            return GradedAnswer(
                false, "spr",
                quantity?.let { describeQuantity(it) } ?: "“$raw”",
                "The stored answer is text, not a number.",
                expectedLabel,
                reasonKey = "grading_text_answer"
            )
        }
        if (quantity == null) {
            return GradedAnswer(
                false, "spr",
                "Could not read “$raw” as a number.",
                "Use a decimal, fraction, scientific notation or percentage, such as 0.75, 3/4 or 7.5 × 10⁻¹.",
                expectedLabel,
                reasonKey = "grading_unreadable"
            )
        }

        val sig = checkSigFigs(quantity, spec)
        if (sig != null) {
            return GradedAnswer(
                false, "spr", describeQuantity(quantity), englishReason(sig), expectedLabel,
                reasonKey = sig.first,
                reasonArgs = sig.second
            )
        }

        var firstUnitProblem: Pair<String, List<String>>? = null
        var closest: Pair<String, List<String>>? = null
        for (alt in numeric) {
            when (alt) {
                is Alternative.Range -> {
                    if (alt.invalid.isNotEmpty()) {
                        if (firstUnitProblem == null) firstUnitProblem = line("grading_range_units")
                        continue
                    }
                    var converted = quantity.value
                    var convertedUnit = quantity.unit
                    if (quantity.unit.isNotEmpty()) {
                        val (value, reason) = convertValue(quantity.value, quantity.unit, alt.unit.ifEmpty { quantity.unit })
                        if (value == null) {
                            if (firstUnitProblem == null) {
                                firstUnitProblem = if (reason == "dimension") {
                                    line("grading_unit_dimension", quantity.unit, alt.unit)
                                } else {
                                    line("grading_unit_unknown", quantity.unit.ifEmpty { "?" })
                                }
                            }
                            if (closest == null) {
                                closest = line(
                                    "grading_cannot_compare",
                                    describeQuantity(quantity),
                                    describeAlternative(alt)
                                )
                            }
                            continue
                        }
                        converted = value
                        convertedUnit = alt.unit.ifEmpty { quantity.unit }
                    }
                    val tolerance = toleranceFor(alt.lo, spec)
                    if (rangeContains(converted, alt, tolerance)) {
                        return GradedAnswer(
                            true, "spr",
                            describeQuantity(quantity.copy(value = converted, unit = convertedUnit)),
                            "Inside the accepted range ${describeAlternative(alt)}.",
                            expectedLabel,
                            reasonKey = "grading_inside_range",
                            reasonArgs = listOf(describeAlternative(alt))
                        )
                    }
                    if (closest == null) {
                        closest = line(
                            "grading_outside_range",
                            formatNumber(converted) + unitSuffix(convertedUnit),
                            describeAlternative(alt)
                        )
                    }
                }
                is Alternative.Number -> {
                    if (alt.unitError.isNotEmpty()) {
                        if (firstUnitProblem == null) {
                            firstUnitProblem = line("grading_stored_unit_bad", alt.unit)
                        }
                        continue
                    }
                    var converted = quantity.value
                    var convertedUnit = quantity.unit
                    if (alt.unit.isNotEmpty()) {
                        if (quantity.unit.isNotEmpty()) {
                            val (value, reason) = convertValue(quantity.value, quantity.unit, alt.unit)
                            if (value == null) {
                                if (firstUnitProblem == null) {
                                    firstUnitProblem = if (reason == "dimension") {
                                        line("grading_unit_dimension", quantity.unit, alt.unit)
                                    } else {
                                        line("grading_unit_unknown", quantity.unit.ifEmpty { "?" })
                                    }
                                }
                                if (closest == null) {
                                    closest = line(
                                        "grading_cannot_compare",
                                        describeQuantity(quantity),
                                        describeAlternative(alt)
                                    )
                                }
                                continue
                            }
                            converted = value
                            convertedUnit = alt.unit
                        } else {
                            convertedUnit = alt.unit
                        }
                    }
                    val tolerance = toleranceFor(alt.value, spec)
                    if (closeEnough(converted, alt.value, tolerance)) {
                        val convertedText =
                            if (quantity.unit.isNotEmpty() && alt.unit.isNotEmpty() && normalizeUnit(quantity.unit) != normalizeUnit(alt.unit)) {
                                " (${formatNumber(converted)}${unitSuffix(alt.unit)})"
                            } else ""
                        val reasonKey = if (tolerance.type == "exact") "grading_exact_match"
                        else "grading_within_tolerance"
                        val reasonArgs = if (tolerance.type == "exact") {
                            listOf(describeAlternative(alt))
                        } else {
                            listOf(toleranceLabel(tolerance), describeAlternative(alt))
                        }
                        return GradedAnswer(
                            true, "spr",
                            "Read as ${describeQuantity(quantity)}$convertedText",
                            englishReason(reasonKey to reasonArgs),
                            expectedLabel,
                            reasonKey = reasonKey,
                            reasonArgs = reasonArgs
                        )
                    }
                    if (closest == null) {
                        closest = line(
                            "grading_not_equal",
                            formatNumber(converted) + unitSuffix(convertedUnit),
                            describeAlternative(alt)
                        )
                    }
                }
                is Alternative.Text -> Unit
            }
        }

        val problem = firstUnitProblem ?: closest
        return GradedAnswer(
            false, "spr",
            describeQuantity(quantity),
            problem?.let { englishReason(it) } ?: "The answer does not match the stored answer.",
            expectedLabel,
            reasonKey = problem?.first ?: "grading_no_match",
            reasonArgs = problem?.second ?: emptyList()
        )
    }

    /**
     * The single entry point the app uses. Multiple choice stays a letter
     * comparison; SPR first tries the numeric rules and falls back to exact text
     * for word answers such as "mitochondria".
     */
    fun grade(type: String, spec: NumericSpec, chosen: String): GradedAnswer? {
        val key = spec.answer.trim()
        if (key.isEmpty()) return null
        // The app stores the inferred shorthand mode, so map it back to the
        // declared wording the plugin's dispatch reads.
        val declared = when (type.lowercase()) {
            "multi" -> "select all"
            "tf" -> "true_false"
            "spr" -> "spr"
            "match" -> "match"
            else -> type.lowercase()
        }
        if (Regex("spr|student.?produced|grid.?in|numeric|short.?answer|fill").containsMatchIn(declared)) {
            return gradeNumeric(spec, chosen)
        }
        if (Regex("select.?all|sata|multi(?:ple)?[ _-]?select|multi.?answer|checkbox").containsMatchIn(declared)) {
            val detail = AnswerTypes.gradeChoiceSelection(key, chosen)
            val reason = when {
                detail.missing.isNotEmpty() -> "Missing ${detail.missing.joinToString(", ")}"
                detail.extra.isNotEmpty() -> "Extra ${detail.extra.joinToString(", ")}"
                else -> ""
            }
            val reasonKey = when {
                detail.missing.isNotEmpty() -> "grading_missing"
                detail.extra.isNotEmpty() -> "grading_extra"
                else -> ""
            }
            val reasonArgs = when {
                detail.missing.isNotEmpty() -> listOf(detail.missing.joinToString(", "))
                detail.extra.isNotEmpty() -> listOf(detail.extra.joinToString(", "))
                else -> emptyList()
            }
            return GradedAnswer(
                correct = detail.correct,
                mode = "multi",
                interpreted = detail.interpreted,
                reason = reason,
                expected = AnswerTypes.formatChoiceSet(detail.keySet),
                reasonKey = reasonKey,
                reasonArgs = reasonArgs
            )
        }
        if (Regex("true.?false|boolean|(^|\\W)tf(\\W|$)").containsMatchIn(declared)) {
            val expected = AnswerTypes.normalizeTrueFalse(key)
            val picked = AnswerTypes.normalizeTrueFalse(chosen)
            return GradedAnswer(
                correct = expected.isNotEmpty() && picked == expected,
                mode = "tf",
                interpreted = picked.ifEmpty { chosen },
                reason = if (picked.isEmpty()) "Choose True or False" else "",
                expected = expected,
                reasonKey = if (picked.isEmpty()) "grading_choose_tf" else ""
            )
        }
        return GradedAnswer(
            correct = chosen.trim().uppercase() == key.uppercase(),
            mode = "mcq",
            interpreted = chosen.trim(),
            expected = key
        )
    }
}

/** The numeric/text fields a note contributes to SPR grading. */
data class NumericSpec(
    val answer: String,
    val acceptedAnswers: String = "",
    val acceptedVariants: String = "",
    val defaultUnit: String = "",
    val tolerance: Double? = null,
    val toleranceType: String = "",
    val sigFigs: Int? = null,
    val sigFigsMode: String = ""
)

/** One accepted answer form: literal text, a number, or a range. */
sealed class Alternative {
    data class Text(val text: String) : Alternative()
    data class Number(val value: Double, val unit: String, val unitError: String = "") : Alternative()
    data class Range(
        val lo: Double,
        val hi: Double,
        val unit: String,
        val inclusiveLo: Boolean,
        val inclusiveHi: Boolean,
        val invalid: String = ""
    ) : Alternative()
}
