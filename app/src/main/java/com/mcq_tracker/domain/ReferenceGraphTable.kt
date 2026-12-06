package com.mcq_tracker.domain

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.cos
import kotlin.math.tan
import kotlin.math.sqrt

/**
 * Port of `src/graph-table.js`: named data columns, computed columns and the
 * regression pair reader. Pure Kotlin; no Android or Compose imports.
 */
object ReferenceGraphTable {
    const val MIN_COLUMNS = 2
    const val MAX_COLUMNS = 8
    const val MAX_COLUMN_NAME = 24
    const val MAX_EXPRESSION = 200
    const val MAX_ROWS = 1000

    val DEFAULT_NAMES = listOf("x", "y", "z", "w", "u", "v", "s", "t")

    data class Column(val name: String, val expression: String = "")
    data class Row(val cells: Map<String, String>)
    data class Table(val columns: List<Column>, val rows: List<Row>)
    data class RegressionSelection(val x: String? = null, val y: String? = null)
    data class TablePoint(val x: Double, val y: Double)
    data class TableError(val column: String, val message: String)
    data class ResolvedColumn(
        val name: String,
        val expression: String,
        val computed: Boolean,
        val values: List<Double?>,
    )
    data class Resolved(
        val columns: List<Column>,
        val rows: List<Row>,
        val names: List<String>,
        val byName: Map<String, ResolvedColumn>,
        val errors: List<TableError>,
    )
    data class RegressionPair(
        val ok: Boolean,
        val points: List<TablePoint> = emptyList(),
        val xName: String = "",
        val yName: String = "",
        val skipped: Int = 0,
        val message: String = "",
    )
    data class TableExport(val headers: List<String>, val rows: List<Map<String, String>>)
    class CompiledExpression internal constructor(
        val ok: Boolean,
        val reason: String,
        val message: String,
        val references: List<String>,
        private val evaluator: ((Map<String, Double?>) -> Double)?,
    ) {
        fun evaluate(scope: Map<String, Double?>): Double =
            try {
                evaluator?.invoke(scope) ?: Double.NaN
            } catch (e: Exception) {
                Double.NaN
            }

        companion object {
            fun failure(reason: String, message: String): CompiledExpression =
                CompiledExpression(false, reason, message, emptyList(), null)
        }
    }

    private data class FunctionSpec(val arity: Int, val fn: (Double, Double) -> Double)

    private val TABLE_FUNCTIONS: Map<String, FunctionSpec> = mapOf(
        "sqrt" to FunctionSpec(1, { a, _ -> sqrt(a) }),
        "abs" to FunctionSpec(1, { a, _ -> abs(a) }),
        "sin" to FunctionSpec(1, { a, _ -> sin(a) }),
        "cos" to FunctionSpec(1, { a, _ -> cos(a) }),
        "tan" to FunctionSpec(1, { a, _ -> tan(a) }),
        "ln" to FunctionSpec(1, { a, _ -> ln(a) }),
        "log" to FunctionSpec(1, { a, _ -> log10(a) }),
        "exp" to FunctionSpec(1, { a, _ -> kotlin.math.exp(a) }),
        "floor" to FunctionSpec(1, { a, _ -> floor(a) }),
        "ceil" to FunctionSpec(1, { a, _ -> ceil(a) }),
        "sign" to FunctionSpec(1, { a, _ -> sign(a) }),
        "round" to FunctionSpec(1, { a, _ -> if (a.isFinite()) sign(a) * Math.round(abs(a)).toDouble() else Double.NaN }),
        "min" to FunctionSpec(2, { a, b -> if (a.isNaN() || b.isNaN()) Double.NaN else min(a, b) }),
        "max" to FunctionSpec(2, { a, b -> if (a.isNaN() || b.isNaN()) Double.NaN else max(a, b) }),
        "pow" to FunctionSpec(2, { a, b -> a.pow(b) }),
    )

    private val TABLE_CONSTANTS = mapOf("pi" to Math.PI, "e" to Math.E, "tau" to Math.PI * 2)
    private val IDENT_NAME = Regex("^[A-Za-z_][A-Za-z0-9_]*$")
    private val NUMBER_TOKEN = Regex("^\\d*\\.?\\d+(?:[eE][+-]?\\d+)?")
    private val IDENT_TOKEN = Regex("^[A-Za-z_][A-Za-z0-9_]*")
    private val NUMBER_LITERAL = Regex("^[+-]?(?:\\d+(?:\\.\\d*)?|\\.\\d+)(?:e[+-]?\\d+)?$", RegexOption.IGNORE_CASE)
    private const val EPSILON = 1e-12

    private fun textValue(value: Any?): String = value?.toString() ?: ""

    /** Trim, collapse whitespace and bound an expression. */
    fun normalizeExpression(value: String?): String =
        textValue(value).replace(Regex("\\s+"), " ").trim().take(MAX_EXPRESSION)

    /** Make a name safe to reference from an expression: letters, digits and underscores. */
    fun sanitizeColumnName(value: String?, fallback: String): String {
        var name = textValue(value)
            .trim()
            .replace(Regex("\\s+"), "_")
            .replace(Regex("[^A-Za-z0-9_]"), "_")
            .replace(Regex("_+"), "_")
        if (name.isNotEmpty() && !Regex("^[A-Za-z_]").containsMatchIn(name)) name = "c_$name"
        name = name.take(MAX_COLUMN_NAME)
        return name.ifEmpty { fallback }
    }

    private fun uniqueColumnName(name: String, used: MutableSet<String>): String {
        var candidate = name
        var suffix = 2
        while (used.contains(candidate)) {
            val tail = "_$suffix"
            candidate = name.take((MAX_COLUMN_NAME - tail.length).coerceAtLeast(0)) + tail
            suffix++
        }
        used += candidate
        return candidate
    }

    /** Normalise a column list: 2–8 columns, safe unique names, optional expressions. */
    fun normalizeColumns(value: List<Column>): List<Column> {
        val count = min(MAX_COLUMNS, max(MIN_COLUMNS, value.size))
        val used = mutableSetOf<String>()
        val columns = mutableListOf<Column>()
        for (i in 0 until count) {
            val entry = value.getOrNull(i)
            val fallback = DEFAULT_NAMES.getOrNull(i) ?: "column${i + 1}"
            val name = uniqueColumnName(sanitizeColumnName(entry?.name, fallback), used)
            columns += Column(name, normalizeExpression(entry?.expression))
        }
        return columns
    }

    /** Keep the stored cells for every column, adding blanks for new columns. */
    fun normalizeRows(rows: List<Row>, columns: List<Column>): List<Row> {
        val names = normalizeColumns(columns).map { it.name }
        return rows.take(MAX_ROWS).map { row ->
            Row(names.associateWith { name -> row.cells[name] ?: "" })
        }
    }

    fun normalizeTable(table: Table): Table {
        val columns = normalizeColumns(table.columns)
        return Table(columns, normalizeRows(table.rows, columns))
    }

    fun normalizeRegressionPair(
        pair: RegressionSelection?,
        columns: List<Column>,
    ): RegressionSelection {
        val names = normalizeColumns(columns).map { it.name }
        val source = pair ?: RegressionSelection()
        val x = source.x?.takeIf { names.contains(it) } ?: names[0]
        val y = source.y?.takeIf { names.contains(it) } ?: names.getOrNull(1) ?: names[0]
        return RegressionSelection(x, y)
    }

    private class TableExpressionException(message: String) : Exception(message)

    private class TableExpressionParser(
        private val source: String,
        names: List<String>,
        private val references: MutableSet<String>,
    ) {
        private val allowed = names.toSet()
        private var pos = 0

        private fun skip() {
            while (pos < source.length && source[pos].isWhitespace()) pos++
        }

        private fun syntax(message: String): Nothing {
            throw TableExpressionException("$message (at character ${pos + 1}).")
        }

        private fun parseArguments(): List<(Map<String, Double?>) -> Double> {
            val args = mutableListOf<(Map<String, Double?>) -> Double>()
            skip()
            if (source.getOrNull(pos) == ')') {
                pos++
                return args
            }
            while (pos < source.length) {
                args += parseExpression()
                skip()
                if (source.getOrNull(pos) == ',') {
                    pos++
                    continue
                }
                if (source.getOrNull(pos) == ')') {
                    pos++
                    break
                }
                syntax("Expected a comma or closing parenthesis")
            }
            return args
        }

        private fun parsePrimary(): (Map<String, Double?>) -> Double {
            skip()
            val ch = source.getOrNull(pos)
            if (ch == '(') {
                pos++
                val inner = parseExpression()
                skip()
                if (source.getOrNull(pos) != ')') syntax("Expected a closing parenthesis")
                pos++
                return inner
            }
            if (ch != null && (ch.isDigit() || ch == '.')) {
                val match = NUMBER_TOKEN.find(source.substring(pos))
                if (match == null) syntax("Bad number")
                pos += match.value.length
                val number = match.value.toDoubleOrNull()
                if (number == null || !number.isFinite()) syntax("Bad number")
                return { number }
            }
            if (ch != null && (ch.isLetter() || ch == '_')) {
                val match = IDENT_TOKEN.find(source.substring(pos)) ?: syntax("Expected a number, a column name or a parenthesis")
                val name = match.value
                pos += name.length
                skip()
                if (source.getOrNull(pos) == '(') {
                    pos++
                    val spec = TABLE_FUNCTIONS[name] ?: syntax("Unknown function \"$name\"")
                    val args = parseArguments().toMutableList()
                    while (args.size < spec.arity) args.add { _: Map<String, Double?> -> Double.NaN }
                    return { scope -> spec.fn(args[0](scope), if (spec.arity > 1) args[1](scope) else Double.NaN) }
                }
                TABLE_CONSTANTS[name]?.let { constant -> return { constant } }
                if (!allowed.contains(name)) syntax("Unknown column \"$name\"")
                references += name
                return { scope ->
                    val value = scope[name]
                    value ?: Double.NaN
                }
            }
            syntax("Expected a number, a column name or a parenthesis")
        }

        private fun parseUnary(): (Map<String, Double?>) -> Double {
            skip()
            if (source.getOrNull(pos) == '+') {
                pos++
                return parseUnary()
            }
            if (source.getOrNull(pos) == '-') {
                pos++
                val inner = parseUnary()
                return { scope -> -inner(scope) }
            }
            return parsePower()
        }

        private fun parsePower(): (Map<String, Double?>) -> Double {
            val base = parsePrimary()
            skip()
            if (source.getOrNull(pos) == '^') {
                pos++
                val exponent = parseUnary()
                return { scope -> base(scope).pow(exponent(scope)) }
            }
            return base
        }

        private fun parseTerm(): (Map<String, Double?>) -> Double {
            var left = parseUnary()
            skip()
            while (source.getOrNull(pos) == '*' || source.getOrNull(pos) == '/') {
                val op = source[pos]
                pos++
                val right = parseUnary()
                val previous = left
                left = if (op == '*') { scope -> previous(scope) * right(scope) }
                else { scope -> previous(scope) / right(scope) }
                skip()
            }
            return left
        }

        fun parseExpression(): (Map<String, Double?>) -> Double {
            var left = parseTerm()
            skip()
            while (source.getOrNull(pos) == '+' || source.getOrNull(pos) == '-') {
                val op = source[pos]
                pos++
                val right = parseTerm()
                val previous = left
                left = if (op == '+') { scope -> previous(scope) + right(scope) }
                else { scope -> previous(scope) - right(scope) }
                skip()
            }
            return left
        }

        fun parse(): CompiledExpression {
            val compiled = try {
                val expression = parseExpression()
                skip()
                if (pos < source.length) syntax("Unexpected input")
                expression
            } catch (e: TableExpressionException) {
                return CompiledExpression.failure("syntax", e.message ?: "That expression could not be read.")
            }
            return CompiledExpression(
                ok = true,
                reason = "",
                message = "",
                references = references.toList(),
                evaluator = compiled,
            )
        }

        companion object {
            fun compile(source: String, names: List<String>): CompiledExpression {
                if (source.isEmpty()) return CompiledExpression.failure("empty", "Enter a column expression.")
                val references = linkedSetOf<String>()
                return TableExpressionParser(source, names, references).parse()
            }
        }
    }

    /**
     * Compile one column expression against the table's column names.
     * Returns `{ok:true, evaluate(scope)}` or `{ok:false, reason, message}`.
     */
    fun compileTableExpression(value: String?, names: List<String>): CompiledExpression {
        val source = normalizeExpression(value)
        if (source.isEmpty()) return CompiledExpression.failure("empty", "Enter a column expression.")
        return TableExpressionParser.compile(source, names)
    }

    fun formatTableValue(value: Double?): String {
        if (value == null || !value.isFinite()) return ""
        val rounded = BigDecimal(value).round(MathContext(12, RoundingMode.HALF_UP)).toDouble()
        return ReferenceGraph.jsNumberToString(rounded)
    }

    private fun formatComputedDisplay(value: Double?): String {
        if (value == null || !value.isFinite()) return "—"
        val rounded = BigDecimal(value).round(MathContext(8, RoundingMode.HALF_UP)).toDouble()
        return ReferenceGraph.jsNumberToString(rounded)
    }

    /**
     * Evaluate every column for every row. Typed columns read their cell; computed
     * columns are resolved by name, so a column may use any other column regardless
     * of its position. Cycles and bad expressions become column errors, never throws.
     */
    fun resolveTable(columnsInput: List<Column>, rowsInput: List<Row>): Resolved {
        val columns = normalizeColumns(columnsInput)
        val rows = normalizeRows(rowsInput, columns)
        val names = columns.map { it.name }
        val values = mutableMapOf<String, List<Double?>>()
        val errors = mutableListOf<TableError>()
        val visiting = mutableSetOf<String>()
        val nulls = List(rows.size) { null }

        for (column in columns) {
            if (column.expression.isNotEmpty()) continue
            values[column.name] = rows.mapIndexed { index, row ->
                val raw = row.cells[column.name] ?: ""
                if (raw.trim().isEmpty()) return@mapIndexed null
                val number = raw.trim().toDoubleOrNull()
                if (number == null || !number.isFinite()) {
                    if (errors.none { it.column == column.name }) {
                        errors += TableError(column.name, "Column \"${column.name}\" has a value that is not a number (row ${index + 1}).")
                    }
                    null
                } else {
                    number
                }
            }
        }

        fun computedValues(name: String): List<Double?> {
            values[name]?.let { return it }
            val column = columns.firstOrNull { it.name == name } ?: return nulls
            if (visiting.contains(name)) throw TableExpressionException("Column \"$name\" depends on itself.")
            if (column.expression.isEmpty()) return nulls
            visiting += name
            val compiled = compileTableExpression(column.expression, names)
            if (!compiled.ok) {
                errors += TableError(name, "Column \"$name\": ${compiled.message}")
                values[name] = nulls
                visiting -= name
                return nulls
            }
            val out = rows.mapIndexed { index, _ ->
                val scope = mutableMapOf<String, Double?>()
                for (other in columns) {
                    if (other.name == name) continue
                    val source = if (other.expression.isNotEmpty()) computedValues(other.name) else values[other.name]
                    scope[other.name] = source?.getOrNull(index)
                }
                if (compiled.references.any { scope[it] == null }) return@mapIndexed null
                val result = compiled.evaluate(scope)
                if (!result.isFinite()) {
                    if (errors.none { it.column == name }) {
                        errors += TableError(name, "Column \"$name\" is not a number at row ${index + 1}.")
                    }
                    null
                } else {
                    result
                }
            }
            visiting -= name
            values[name] = out
            return out
        }

        for (column in columns) {
            if (column.expression.isEmpty()) continue
            try {
                computedValues(column.name)
            } catch (e: Exception) {
                visiting.clear()
                values[column.name] = nulls
                if (errors.none { it.column == column.name }) {
                    errors += TableError(
                        column.name,
                        e.message ?: "Column \"${column.name}\" could not be computed.",
                    )
                }
            }
        }

        val byName = columns.associate { column ->
            column.name to ResolvedColumn(
                name = column.name,
                expression = column.expression,
                computed = column.expression.isNotEmpty(),
                values = values[column.name] ?: nulls,
            )
        }
        return Resolved(columns, rows, names, byName, errors)
    }

    /**
     * The numeric x/y pair a regression row fits, chosen by column name. Blank or
     * non-numeric cells are skipped, and a missing column pair is refused honestly.
     */
    fun regressionPair(
        columns: List<Column>,
        rows: List<Row>,
        xName: String? = null,
        yName: String? = null,
    ): RegressionPair {
        val resolved = resolveTable(columns, rows)
        for (requested in listOf(xName, yName)) {
            if (requested.isNullOrEmpty()) continue
            if (!resolved.names.contains(requested)) {
                return RegressionPair(false, message = "There is no table column named \"$requested\".")
            }
        }
        val pair = normalizeRegressionPair(RegressionSelection(xName, yName), resolved.columns)
        val xColumn = resolved.byName[pair.x]
        val yColumn = resolved.byName[pair.y]
        if (xColumn == null || yColumn == null) {
            return RegressionPair(false, message = "Choose two table columns for the regression.")
        }
        val points = mutableListOf<TablePoint>()
        for (i in resolved.rows.indices) {
            val x = xColumn.values.getOrNull(i)
            val y = yColumn.values.getOrNull(i)
            if (x == null || y == null || !x.isFinite() || !y.isFinite()) continue
            points += TablePoint(x, y)
        }
        return RegressionPair(
            ok = true,
            points = points,
            xName = pair.x ?: "",
            yName = pair.y ?: "",
            skipped = resolved.rows.size - points.size,
        )
    }

    /** One sentence for the screen-reader summary, including computed columns and the pair. */
    fun tableSummary(columns: List<Column>, rows: List<Row>, pair: RegressionSelection?): String {
        val resolved = resolveTable(columns, rows)
        val labels = resolved.columns.map { column ->
            if (column.expression.isNotEmpty()) "${column.name} (computed)" else column.name
        }
        val chosen = normalizeRegressionPair(pair, resolved.columns)
        val count = resolved.rows.size
        val head = "Data table with ${resolved.columns.size} columns: ${labels.joinToString(", ")} and " +
            "$count row${if (count == 1) "" else "s"}."
        return "$head Regression uses ${chosen.x} and ${chosen.y}."
    }

    /** Rows and headers for CSV: resolved values, named headers, fully blank rows skipped. */
    fun tableExport(columns: List<Column>, rows: List<Row>): TableExport {
        val resolved = resolveTable(columns, rows)
        val headers = resolved.columns.map { it.name }
        val out = mutableListOf<Map<String, String>>()
        for (i in resolved.rows.indices) {
            val row = mutableMapOf<String, String>()
            var filled = false
            for (column in resolved.columns) {
                val value = if (column.expression.isNotEmpty()) {
                    formatTableValue(resolved.byName[column.name]?.values?.getOrNull(i))
                } else {
                    resolved.rows[i].cells[column.name] ?: ""
                }
                row[column.name] = value
                if (value.isNotEmpty()) filled = true
            }
            if (filled) out += row
        }
        return TableExport(headers, out)
    }

    /** The value the plugin shows in a computed cell (eight significant digits). */
    fun computedDisplay(value: Double?): String = formatComputedDisplay(value)

    fun isColumnName(value: String): Boolean = IDENT_NAME.matches(value)
    fun isNumericText(value: String): Boolean = NUMBER_LITERAL.matches(value.trim())
}
