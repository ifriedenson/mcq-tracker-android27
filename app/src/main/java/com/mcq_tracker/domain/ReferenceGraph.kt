package com.mcq_tracker.domain

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.acosh
import kotlin.math.asin
import kotlin.math.asinh
import kotlin.math.atan
import kotlin.math.atanh
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.cosh
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.math.tanh
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * Port of the Cartesian core of `src/reference-graph.js`: the restricted
 * expression parser, viewport transforms, tick selection and bounded sampling.
 * Polar, complex, parametric, implicit/inequality, regression, data, images,
 * folders, history and export are intentionally outside this batch.
 */
object ReferenceGraph {
    data class GraphView(val xMin: Double, val xMax: Double, val yMin: Double, val yMax: Double)
    data class GraphPoint(val x: Double, val y: Double?, val theta: Double? = null, val t: Double? = null)
    data class Marker(val x: Double, val y: Double, val label: String)
    data class Segment(val x1: Double, val y1: Double, val x2: Double, val y2: Double)
    data class Region(
        val x0: Double,
        val y0: Double,
        val dx: Double,
        val dy: Double,
        val cols: Int,
        val rows: Int,
        val cells: List<Int>,
    )
    data class FitParameter(val name: String, val value: Double)
    data class GraphRow(
        val index: Int,
        val text: String,
        val kind: String,
        val label: String,
        val error: String,
        val points: List<GraphPoint> = emptyList(),
        val markers: List<Marker> = emptyList(),
        val segments: List<Segment> = emptyList(),
        val polygon: List<GraphPoint> = emptyList(),
        val region: Region? = null,
        val parameters: List<FitParameter> = emptyList(),
        val r2: Double? = null,
        val residual: Double? = null,
        val bounds: Pair<Double, Double>? = null,
        val fill: Boolean = false,
        val strict: Boolean = false,
        val value: Double? = null,
        val name: String? = null,
        val style: String = "closed",
    )

    data class Built(
        val rows: List<GraphRow>,
        val xMin: Double,
        val xMax: Double,
        val yMin: Double,
        val yMax: Double,
        val data: List<ReferenceGraphTable.TablePoint> = emptyList(),
        val dataError: String = "",
        val definitions: List<String> = emptyList(),
    )

    sealed interface EnvValue {
        data class Number(val value: Double) : EnvValue
        data class Function(val params: List<String>, val fn: (List<Double>) -> Double) : EnvValue
        data class Compiled(val fn: (Map<String, Double>) -> Double) : EnvValue
    }

    data class TickAxis(val step: Double, val minorStep: Double, val ticks: List<Double>, val minors: List<Double>)
    data class ParsedRow(
        val kind: String,
        val text: String,
        val body: String = "",
        val label: String = "",
        val condition: String = "",
        val name: String = "",
        val params: List<String> = emptyList(),
        val xBody: String = "",
        val yBody: String = "",
        val pairs: List<Pair<String, String>> = emptyList(),
        val lhs: String = "",
        val rhs: String = "",
        val op: String = "",
        val strict: Boolean = false,
        val fill: Boolean = false,
        val style: String = "closed",
        val value: Double? = null,
    )

    val DEFAULT_VIEW = GraphView(-10.0, 10.0, -10.0, 10.0)
    const val MIN_SPAN = 0.02
    const val MAX_SPAN = 20000.0
    const val POI_LIMIT = 24

    private val FUNCTIONS: Map<String, (Double) -> Double> = mapOf(
        "sin" to { sin(it) },
        "cos" to { cos(it) },
        "tan" to { tan(it) },
        "sec" to { reciprocal(cos(it)) },
        "csc" to { reciprocal(sin(it)) },
        "cot" to { reciprocal(tan(it)) },
        "asin" to { asin(it) },
        "acos" to { acos(it) },
        "atan" to { atan(it) },
        "sinh" to { sinh(it) },
        "cosh" to { cosh(it) },
        "tanh" to { tanh(it) },
        "csch" to { if (it == 0.0) Double.NaN else reciprocal(sinh(it)) },
        "sech" to { reciprocal(cosh(it)) },
        "coth" to { if (it == 0.0) Double.NaN else reciprocal(tanh(it)) },
        "asinh" to { asinh(it) },
        "acosh" to { acosh(it) },
        "atanh" to { if (abs(it) < 1) atanh(it) else Double.NaN },
        "acsch" to { if (it == 0.0) Double.NaN else asinh(reciprocal(it)) },
        "asech" to { if (it <= 0 || it > 1) Double.NaN else acosh(reciprocal(it)) },
        "acoth" to { if (abs(it) <= 1) Double.NaN else atanh(reciprocal(it)) },
        "sqrt" to { sqrt(it) },
        "abs" to { abs(it) },
        "ln" to { ln(it) },
        "log" to { log10(it) },
        "exp" to { exp(it) },
        "floor" to { floor(it) },
        "ceil" to { ceil(it) },
        "sign" to { sign(it) },
        "round" to { if (it.isFinite()) sign(it) * java.lang.Math.round(abs(it)).toDouble() else Double.NaN },
    )

    private val MULTI_FUNCTIONS: Map<String, MultiFunction> = mapOf(
        "mod" to MultiFunction(2, { a, b -> if (b == 0.0) Double.NaN else ((a % b) + b) % b }),
        "nthroot" to MultiFunction(
            2,
            { x, n ->
                if (n != floor(n) || n < 2) Double.NaN
                else if (x < 0) if (n.toInt() % 2 == 1) -((-x).pow(1 / n)) else Double.NaN
                else x.pow(1 / n)
            },
            validate = { args ->
                if (args[1] == floor(args[1]) && args[1] >= 2) "" else
                    "nthroot needs a whole root of 2 or more, like nthroot(8, 3)."
            },
        ),
        "gcd" to MultiFunction(
            2,
            { a, b -> if (wholeNumbers(a, b)) integerGcd(a.toInt(), b.toInt()).toDouble() else Double.NaN },
            validate = { args -> if (wholeNumbers(args[0], args[1])) "" else "gcd needs whole numbers, like gcd(12, 18)." },
        ),
        "lcm" to MultiFunction(
            2,
            { a, b ->
                if (!wholeNumbers(a, b)) Double.NaN
                else if (a == 0.0 || b == 0.0) 0.0
                else abs((a / integerGcd(a.toInt(), b.toInt())) * b)
            },
            validate = { args -> if (wholeNumbers(args[0], args[1])) "" else "lcm needs whole numbers, like lcm(4, 6)." },
        ),
        "nCr" to MultiFunction(
            2,
            { n, r -> if (validChoice(n, r)) combinationCount(n.toInt(), r.toInt()).toDouble() else Double.NaN },
            validate = { args ->
                if (validChoice(args[0], args[1])) "" else "nCr needs whole numbers with 0 ≤ r ≤ n, like nCr(5, 2)."
            },
        ),
        "nPr" to MultiFunction(
            2,
            { n, r -> if (validChoice(n, r)) permutationCount(n.toInt(), r.toInt()).toDouble() else Double.NaN },
            validate = { args ->
                if (validChoice(args[0], args[1])) "" else "nPr needs whole numbers with 0 ≤ r ≤ n, like nPr(5, 2)."
            },
        ),
    )

    private data class MultiFunction(
        val arity: Int,
        val fn: (Double, Double) -> Double,
        val validate: ((List<Double>) -> String)? = null,
    )

    private val CONSTANTS = mapOf("pi" to PI, "e" to Math.E, "tau" to PI * 2)
    private val IDENT_START = Regex("[A-Za-z_]")
    private val IDENT_PART = Regex("[A-Za-z0-9_]")
    private val IDENT_NAME = Regex("^[A-Za-z_][A-Za-z0-9_]*$")
    private val NUMBER_LITERAL = Regex("^[+-]?(?:\\d+(?:\\.\\d*)?|\\.\\d+)(?:e[+-]?\\d+)?$", RegexOption.IGNORE_CASE)
    private val COMPARISON_CHARS = "<>≤≥"

    private fun reciprocal(value: Double): Double =
        if (value.isFinite() && abs(value) > 1e-9) 1 / value else Double.NaN

    private fun wholeNumbers(a: Double, b: Double): Boolean = a == floor(a) && b == floor(b)

    private fun integerGcd(a: Int, b: Int): Int {
        var x = abs(a)
        var y = abs(b)
        while (y != 0) {
            val next = x % y
            x = y
            y = next
        }
        return x
    }

    private fun combinationCount(n: Int, r: Int): Int {
        var result = 1.0
        for (i in 1..r) result = (result * (n - r + i)) / i
        return Math.round(result).toInt()
    }

    private fun permutationCount(n: Int, r: Int): Int {
        var result = 1.0
        for (i in 1..r) result *= n - r + i
        return Math.round(result).toInt()
    }

    private fun validChoice(n: Double, r: Double): Boolean =
        n == floor(n) && r == floor(r) && n >= 0 && r >= 0 && r <= n

    private fun isBuiltInName(name: String): Boolean =
        FUNCTIONS.containsKey(name) || MULTI_FUNCTIONS.containsKey(name) || CONSTANTS.containsKey(name)

    private fun isKnownFunction(name: String, extraNames: Set<String>): Boolean =
        FUNCTIONS.containsKey(name) || MULTI_FUNCTIONS.containsKey(name) || name in extraNames

    data class Token(val type: String, val value: Double = 0.0, val text: String = "")

    /** Tokenizes the plugin's grammar, including comparison and brace characters. */
    fun tokenize(text: String, functionNames: Set<String> = emptySet()): List<Token> {
        val out = mutableListOf<Token>()
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch.isWhitespace()) {
                i++
                continue
            }
            if (ch.isDigit() || ch == '.') {
                var j = i
                while (j < text.length && (text[j].isDigit() || text[j] == '.')) j++
                val raw = text.substring(i, j)
                if (raw == "." || raw.count { it == '.' } > 1) throw GraphException("Bad number \"$raw\".")
                out += Token("number", raw.toDoubleOrNull() ?: Double.NaN)
                i = j
                continue
            }
            if (IDENT_START.matches(ch.toString())) {
                var j = i + 1
                while (j < text.length && IDENT_PART.matches(text[j].toString())) j++
                out += Token("ident", text = text.substring(i, j))
                i = j
                continue
            }
            if (ch == '<' || ch == '>') {
                if (i + 1 < text.length && text[i + 1] == '=') {
                    out += Token("$ch=")
                    i += 2
                } else {
                    out += Token(ch.toString())
                    i++
                }
                continue
            }
            if (ch in "+-*/^(),~{}:=≤≥") {
                out += Token(ch.toString())
                i++
                continue
            }
            throw GraphException("Unsupported character \"$ch\".")
        }
        return insertImplicitMultiplication(out, functionNames)
    }

    private fun insertImplicitMultiplication(tokens: List<Token>, functionNames: Set<String>): List<Token> {
        val out = mutableListOf<Token>()
        fun endsValue(t: Token?): Boolean = t != null && (t.type == "number" || t.type == "ident" || t.type == ")")
        fun startsValue(t: Token?): Boolean = t != null && (t.type == "number" || t.type == "ident" || t.type == "(")
        for (token in tokens) {
            val prev = out.lastOrNull()
            if (endsValue(prev) && startsValue(token)) {
                if (!(prev?.type == "ident" && token.type == "(" && isKnownFunction(prev.text, functionNames))) {
                    out += Token("*")
                }
            }
            out += token
        }
        return out
    }

    fun compileExpression(text: String, bindings: Map<String, EnvValue> = emptyMap()): (Double) -> Double {
        val fn = compileScoped(text, listOf("x"), bindings)
        return { x -> fn(mapOf("x" to x)) }
    }

    /** A piecewise body may begin with a literal `{`; the closing brace is its terminator. */
    fun compileScoped(
        text: String,
        scopeNames: List<String>,
        environment: Map<String, EnvValue> = emptyMap(),
        mode: String = "expression",
    ): (Map<String, Double>) -> Double {
        val env = environment.toMutableMap()
        var notationCount = 0
        val expanded = rewriteNotations(text) { parts ->
            validateNotation(parts, scopeNames + FUNCTIONS.keys + MULTI_FUNCTIONS.keys + CONSTANTS.keys + env.keys)
            val term = compileScoped(parts.expression, scopeNames + parts.variable, env)
            val startFn = compileScoped(parts.start, scopeNames, env)
            val endFn = compileScoped(parts.end, scopeNames, env)
            val name = "__notation${notationCount++}"
            env[name] = EnvValue.Compiled { vals ->
                val range = iterationRange(startFn(vals), endFn(vals))
                var value = if (parts.kind == "prod") 1.0 else 0.0
                var i = range.first
                while (i <= range.second) {
                    val termValue = term(vals + (parts.variable to i.toDouble()))
                    if (!termValue.isFinite()) {
                        throw GraphException("The ${if (parts.kind == "prod") "product" else "sum"} is not a finite number at $i.")
                    }
                    value = if (parts.kind == "prod") value * termValue else value + termValue
                    i++
                }
                value
            }
            name
        }
        val functionNames = env.filterValues { it is EnvValue.Function || it is EnvValue.Compiled }.keys
        val tokens = tokenize(expanded, functionNames)
        var at = 0

        fun peek(): Token? = tokens.getOrNull(at)
        fun take(type: String): Token {
            val token = tokens.getOrNull(at)
            if (token == null || token.type != type) {
                throw GraphException("Expected ${if (type == ")") "a closing parenthesis" else type}.")
            }
            at++
            return token
        }

        lateinit var term: () -> Expr
        lateinit var unary: () -> Expr
        lateinit var power: () -> Expr
        lateinit var primary: () -> Expr

        fun expression(): Expr {
            var left = term()
            while (peek()?.type == "+" || peek()?.type == "-") {
                val op = tokens[at++].type
                val right = term()
                val a = left
                left = if (op == "+") { vals -> a(vals) + right(vals) } else { vals -> a(vals) - right(vals) }
            }
            return left
        }

        fun argumentList(): List<Expr> {
            take("(")
            val args = mutableListOf<Expr>()
            if (peek()?.type != ")") {
                args += expression()
                while (peek()?.type == ",") {
                    at++
                    args += expression()
                }
            }
            take(")")
            return args
        }

        fun compareTest(op: String): (Double, Double) -> Boolean = when (op) {
            "<" -> { a, b -> a < b }
            ">" -> { a, b -> a > b }
            "<=", "≤" -> { a, b -> a <= b }
            ">=", "≥" -> { a, b -> a >= b }
            else -> { a, b -> abs(a - b) <= 1e-9 }
        }

        fun comparison(): Condition {
            var left = expression()
            var test: Condition? = null
            while (peek() != null && peek()!!.type in listOf("<", ">", "<=", ">=", "≤", "≥", "=")) {
                val op = tokens[at++].type
                val previous = left
                val right = expression()
                val check = compareTest(op)
                val prior = test
                test = if (prior == null) { vals -> check(previous(vals), right(vals)) }
                else { vals -> prior(vals) && check(previous(vals), right(vals)) }
                left = right
            }
            if (test == null) throw GraphException("Expected a comparison such as x > 0.")
            return test
        }

        fun condition(): Condition {
            var test = comparison()
            while (peek()?.type == "ident" && peek()!!.text.matches(Regex("^(and|or)$", RegexOption.IGNORE_CASE))) {
                val op = tokens[at++].text.lowercase()
                val left = test
                val right = comparison()
                test = if (op == "and") { vals -> left(vals) && right(vals) } else { vals -> left(vals) || right(vals) }
            }
            return test
        }

        fun looksLikeCondition(): Boolean {
            var paren = 0
            var brace = 0
            for (i in at until tokens.size) {
                val type = tokens[i].type
                when (type) {
                    "(" -> paren++
                    ")" -> paren--
                    "{" -> brace++
                    "}" -> {
                        if (paren == 0 && brace == 0) return false
                        brace--
                    }
                    else -> if (paren == 0 && brace == 0) {
                        if (type == ":" || type == ",") return false
                        if (type in listOf("<", ">", "<=", ">=", "≤", "≥", "=")) return true
                    }
                }
            }
            return false
        }

        fun piecewise(): Expr {
            take("{")
            val cases = mutableListOf<Pair<Condition, Expr>>()
            var fallback: Expr? = null
            while (peek() != null && peek()!!.type != "}") {
                if (looksLikeCondition()) {
                    val test = condition()
                    take(":")
                    cases += test to expression()
                } else {
                    fallback = expression()
                }
                if (peek()?.type == ",") {
                    at++
                    continue
                }
                break
            }
            take("}")
            return { vals ->
                val hit = cases.firstOrNull { it.first(vals) }
                hit?.second?.invoke(vals) ?: fallback?.invoke(vals) ?: Double.NaN
            }
        }

        fun primaryExpr(): Expr {
            val token = peek() ?: throw GraphException("The expression is incomplete.")
            if (token.type == "number") {
                at++
                val n = token.value
                return { n }
            }
            if (token.type == "ident") {
                at++
                val name = token.text
                if (name in scopeNames) return { vals -> vals[name] ?: Double.NaN }
                CONSTANTS[name]?.let { n -> return { n } }
                val entry = env[name]
                if (entry != null) {
                    return when (entry) {
                        is EnvValue.Compiled -> entry.fn
                        is EnvValue.Number -> {
                            val n = entry.value
                            { n }
                        }
                        is EnvValue.Function -> {
                            val args = argumentList()
                            if (args.size != entry.params.size) {
                                throw GraphException("$name takes ${entry.params.size} value${if (entry.params.size == 1) "" else "s"}.")
                            }
                            { vals -> entry.fn(args.map { it(vals) }) }
                        }
                    }
                }
                if (FUNCTIONS.containsKey(name)) {
                    val args = argumentList()
                    val fn = FUNCTIONS.getValue(name)
                    if (args.size != 1) throw GraphException("$name takes one value.")
                    return { vals -> fn(args[0](vals)) }
                }
                if (MULTI_FUNCTIONS.containsKey(name)) {
                    val spec = MULTI_FUNCTIONS.getValue(name)
                    val args = argumentList()
                    if (args.size != spec.arity) throw GraphException("$name takes ${spec.arity} values.")
                    if (spec.validate != null) {
                        val values = runCatching { args.map { it(emptyMap()) } }.getOrNull()
                        if (values != null && values.all { it.isFinite() }) {
                            val message = spec.validate.invoke(values)
                            if (message.isNotEmpty()) throw GraphException(message)
                        }
                    }
                    return { vals -> spec.fn(args[0](vals), args[1](vals)) }
                }
                val known = scopeNames + listOf("pi", "e")
                throw GraphException("Unknown name \"$name\". Use ${known.joinToString(", ")} and the listed functions.")
            }
            if (token.type == "{") return piecewise()
            if (token.type == "(") {
                at++
                val inner = expression()
                take(")")
                return inner
            }
            throw GraphException("Unexpected \"${token.type}\".")
        }

        primary = { primaryExpr() }
        power = {
            val left = primary()
            if (peek()?.type == "^") {
                at++
                val right = unary()
                val result: Expr = { vals -> Math.pow(left(vals), right(vals)) }
                result
            } else {
                left
            }
        }
        unary = {
            if (peek()?.type == "+" || peek()?.type == "-") {
                val op = tokens[at++].type
                val inner = unary()
                if (op == "-") {
                    val result: Expr = { vals -> -inner(vals) }
                    result
                } else inner
            } else {
                power()
            }
        }
        term = {
            var left = unary()
            while (peek()?.type == "*" || peek()?.type == "/") {
                val op = tokens[at++].type
                val right = unary()
                val a = left
                left = if (op == "*") ({ vals: Map<String, Double> -> a(vals) * right(vals) })
                else ({ vals: Map<String, Double> -> a(vals) / right(vals) })
            }
            left
        }

        val fn: Expr = if (mode == "condition") {
            val conditionFn = condition()
            val result: Expr = { vals -> if (conditionFn(vals)) 1.0 else 0.0 }
            result
        } else expression()
        if (at != tokens.size) throw GraphException("Unexpected extra text after the expression.")
        return fn
    }

    fun compileCondition(text: String, scopeNames: List<String>, environment: Map<String, EnvValue> = emptyMap()): Condition {
        val raw = compileScoped(text, scopeNames, environment, "condition")
        return { vals -> raw(vals) != 0.0 }
    }

    /** Reads every row kind the plugin's graph accepts. */
    fun parseRow(text: String): ParsedRow {
        val raw = text.trim()
        if (raw.isEmpty()) return ParsedRow("empty", raw)
        var body = raw.replace("θ", "theta")
        val restrictions = mutableListOf<String>()
        var fill = false
        var markerStyle = "closed"
        var label = ""
        while (true) {
            if (body.startsWith("(") || body.startsWith("[")) {
                val style = Regex("(^|\\s)(open|closed)$", RegexOption.IGNORE_CASE).find(body)
                if (style != null) {
                    markerStyle = style.groupValues[2].lowercase()
                    body = body.removeRange(style.range).trim()
                    if (body.isEmpty()) throw GraphException("An \"open\" or \"closed\" row still needs a point, like (1, 2) open.")
                    continue
                }
                val labelMatch = Regex("(^|\\s)\"([^\"]*)\"$").find(body)
                if (labelMatch != null) {
                    label = labelMatch.groupValues[2]
                    body = body.removeRange(labelMatch.range).trim()
                    if (body.isEmpty()) throw GraphException("A label still needs a point, like (1, 2) \"A\".")
                    continue
                }
                if (!fill && Regex("(^|\\s)fill$", RegexOption.IGNORE_CASE).containsMatchIn(body)) {
                    fill = true
                    body = body.replace(Regex("(^|\\s)fill$", RegexOption.IGNORE_CASE), "").trim()
                    if (body.isEmpty()) throw GraphException("A \"fill\" row still needs a curve, like (cos(t), sin(t)) fill.")
                    continue
                }
            }
            val split = splitRestriction(body)
            if (split.condition.isEmpty()) break
            restrictions += split.condition
            body = split.body
        }
        val condition = restrictions.joinToString(" and ")
        val pointList = splitPointList(body)
        if (pointList != null) {
            if (fill) throw GraphException("Fill needs a single closed curve, not a point list.")
            return ParsedRow("points", raw, body, label, condition, pairs = pointList, style = markerStyle)
        }
        val parametric = splitParametric(body)
        if (parametric != null) {
            val freeParameter = listOf("t", "theta").any { name -> mentions(parametric.first, name) || mentions(parametric.second, name) }
            if (!freeParameter) {
                if (fill) throw GraphException("Fill needs a curve, like (cos(t), sin(t)) fill.")
                return ParsedRow("point", raw, body, label, condition, xBody = parametric.first, yBody = parametric.second, style = markerStyle)
            }
            return ParsedRow("parametric", raw, body, raw, condition, xBody = parametric.first, yBody = parametric.second, fill = fill)
        }
        val comparison = splitComparison(body)
        if (comparison != null) {
            if (comparison.first.isEmpty() || comparison.third.isEmpty()) {
                throw GraphException("Both sides of the comparison need an expression.")
            }
            val op = comparison.second
            return ParsedRow(
                "inequality", raw, body, raw, condition,
                lhs = comparison.first, rhs = comparison.third, op = op,
                strict = op == "<" || op == ">",
            )
        }
        val tildeParts = splitTopLevel(body, "~")
        if (tildeParts.size > 2) throw GraphException("Use a single \"~\" in each row.")
        if (tildeParts.size == 2) {
            val lhs = tildeParts[0].trim()
            val rhs = tildeParts[1].trim()
            if (lhs.isEmpty() || rhs.isEmpty()) throw GraphException("Both sides of \"~\" need an expression.")
            if (splitTopLevel(rhs, "=").size > 1) throw GraphException("Use either \"=\" or \"~\" in one row, not both.")
            if (lhs != "y" && lhs != "y_1") throw GraphException("A regression row starts with y ~ ..., like y ~ m x + b.")
            return ParsedRow("regression", raw, body, raw, condition, lhs = lhs, rhs = normalizeRegressionText(rhs))
        }
        val parts = splitTopLevel(body, "=")
        if (parts.size > 2) throw GraphException("Use a single \"=\" in each row.")
        if (parts.size == 1) {
            val expression = parts[0].trim()
            if (expression.isEmpty()) throw GraphException("Both sides of \"=\" need an expression.")
            return ParsedRow("explicit", raw, expression, "y = $expression", condition)
        }
        val lhs = parts[0].trim()
        val rhs = parts[1].trim()
        if (lhs.isEmpty() || rhs.isEmpty()) throw GraphException("Both sides of \"=\" need an expression.")
        val definition = functionDefinition(lhs)
        if (definition != null) {
            return ParsedRow("definition", raw, rhs, "$lhs = $rhs", condition, definition.first, definition.second)
        }
        if (lhs == "r") return ParsedRow("polar", raw, rhs, raw, condition)
        if (IDENT_NAME.matches(lhs) && lhs != "x" && lhs != "y") {
            if (isBuiltInName(lhs)) throw GraphException("\"$lhs\" is a built-in name. Pick another one, like a or k.")
            val value = numericLiteral(rhs) ?: throw GraphException("A parameter value must be a number, like $lhs = 2.")
            return ParsedRow("parameter", raw, rhs, raw, condition, lhs, value = value)
        }
        if (lhs == "y" && !mentions(rhs, "y")) return ParsedRow("explicit", raw, rhs, raw, condition)
        if (rhs == "y" && !mentions(lhs, "y")) return ParsedRow("explicit", raw, lhs, raw, condition)
        return ParsedRow("implicit", raw, body, raw, condition, lhs = lhs, rhs = rhs)
    }

    private fun normalizeRegressionText(text: String): String =
        text.replace(Regex("\\bx_1\\b"), "x")

    /** Split `(cos(t), sin(t))`; a single parenthesised expression is null. */
    fun splitParametric(text: String): Pair<String, String>? {
        val trimmed = text.trim()
        if (!trimmed.startsWith("(")) return null
        var depth = 0
        var closeAt = -1
        for (i in trimmed.indices) {
            when (trimmed[i]) {
                '(' -> depth++
                ')' -> {
                    depth--
                    if (depth == 0) {
                        closeAt = i
                        break
                    }
                }
            }
        }
        if (closeAt != trimmed.length - 1) return null
        val parts = splitTopLevel(trimmed.substring(1, trimmed.length - 1), ",")
        if (parts.size == 1) return null
        if (parts.size != 2) throw GraphException("A parametric row needs exactly two expressions, like (cos(t), sin(t)).")
        val xBody = parts[0].trim()
        val yBody = parts[1].trim()
        if (xBody.isEmpty() || yBody.isEmpty()) {
            throw GraphException("Both x and y in a parametric row need an expression, like (cos(t), sin(t)).")
        }
        return xBody to yBody
    }

    /** Split `[(1, 2), (3, 4)]` into pairs. */
    fun splitPointList(text: String): List<Pair<String, String>>? {
        val trimmed = text.trim()
        if (!trimmed.startsWith("[") || !trimmed.endsWith("]")) return null
        val inner = trimmed.substring(1, trimmed.length - 1).trim()
        if (inner.isEmpty()) throw GraphException("A point list needs at least one point, like [(1, 2), (3, 4)].")
        return splitTopLevel(inner, ",").map { part ->
            splitParametric(part.trim()) ?: throw GraphException("Each point in a list needs a pair, like (1, 2).")
        }
    }

    private fun functionDefinition(lhs: String): Pair<String, List<String>>? {
        val match = Regex("^([A-Za-z_][A-Za-z0-9_]*)\\s*\\(([^()]*)\\)$").find(lhs) ?: return null
        val name = match.groupValues[1]
        val inner = match.groupValues[2].trim()
        val params = if (inner.isEmpty()) emptyList() else inner.split(",").map { it.trim() }
        if (params.any { !IDENT_NAME.matches(it) }) return null
        if (isBuiltInName(name)) {
            throw GraphException("\"$name\" is already a built-in name. Pick another one, like f or g.")
        }
        if (params.size != params.toSet().size) throw GraphException("A function cannot use the same parameter name twice.")
        return name to params
    }

    private fun numericLiteral(text: String): Double? {
        val raw = text.trim()
        if (!NUMBER_LITERAL.matches(raw)) return null
        val value = raw.toDoubleOrNull() ?: return null
        return if (value.isFinite()) value else null
    }

    private fun mentions(text: String, name: String): Boolean =
        runCatching { tokenize(text).any { it.type == "ident" && it.text == name } }.getOrDefault(false)

    private fun splitTopLevel(text: String, separator: String): List<String> {
        val parts = mutableListOf<String>()
        var depth = 0
        var start = 0
        for (i in text.indices) {
            val ch = text[i]
            if (ch == '(' || ch == '{') depth++
            else if (ch == ')' || ch == '}') depth = max(0, depth - 1)
            else if (ch.toString() == separator && depth == 0) {
                parts += text.substring(start, i)
                start = i + 1
            }
        }
        parts += text.substring(start)
        return parts
    }

    private fun splitComparison(text: String): Triple<String, String, String>? {
        var depth = 0
        for (i in text.indices) {
            val ch = text[i]
            if (ch == '(' || ch == '{') depth++
            else if (ch == ')' || ch == '}') depth = max(0, depth - 1)
            else if (depth == 0 && COMPARISON_CHARS.indexOf(ch) >= 0) {
                var op = ch.toString()
                if ((ch == '<' || ch == '>') && i + 1 < text.length && text[i + 1] == '=') op += "="
                return Triple(text.substring(0, i).trim(), op, text.substring(i + op.length).trim())
            }
        }
        return null
    }

    private data class Restriction(val body: String, val condition: String)

    private fun splitRestriction(text: String): Restriction {
        val trimmed = text.trim()
        if (!trimmed.endsWith("}")) return Restriction(trimmed, "")
        var depth = 0
        for (i in trimmed.indices.reversed()) {
            val ch = trimmed[i]
            if (ch == '}') depth++
            else if (ch == '{') {
                depth--
                if (depth == 0) {
                    val before = trimmed.substring(0, i).trim()
                    val inside = trimmed.substring(i + 1, trimmed.length - 1).trim()
                    if (before.isEmpty() || inside.isEmpty()) return Restriction(trimmed, "")
                    if (splitTopLevel(inside, ":").size > 1) return Restriction(trimmed, "")
                    if (inside.none { it in "<>≤≥=" }) return Restriction(trimmed, "")
                    return Restriction(before, inside)
                }
            }
        }
        return Restriction(trimmed, "")
    }

    private data class NotationParts(
        val kind: String,
        val expression: String,
        val variable: String,
        val start: String,
        val end: String,
        val endIndex: Int,
    )

    private val NOTATION_START = Regex("^(sum|prod)\\s*\\(")
    private val NOTATION_IDENT = Regex("^[A-Za-z][A-Za-z0-9_]*$")
    private val NOTATION_BOUND = Regex("^[+-]?\\d+(?:\\.\\d+)?$")
    private val NOTATION_RESERVED = listOf("x", "y", "t", "theta", "r", "pi", "e", "tau", "sum", "prod")
    private const val ITERATION_LIMIT = 10000

    private fun rewriteNotations(text: String, factory: (NotationParts) -> String): String {
        val out = StringBuilder()
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (!IDENT_START.matches(ch.toString())) {
                out.append(ch)
                i++
                continue
            }
            var end = i + 1
            while (end < text.length && IDENT_PART.matches(text[end].toString())) end++
            val name = text.substring(i, end)
            val before = if (i == 0) "" else text[i - 1].toString()
            val after = text.substring(end).trimStart()
            if ((name == "sum" || name == "prod") && !IDENT_PART.matches(before) && after.startsWith("(")) {
                val parsed = notationAt(text, i) ?: throw GraphException("Use $name(expression, variable, start, end).")
                validateNotation(parsed, NOTATION_RESERVED)
                out.append(factory(parsed))
                i = parsed.endIndex
                continue
            }
            out.append(name)
            i = end
        }
        return out.toString()
    }

    private fun notationAt(text: String, index: Int): NotationParts? {
        val match = NOTATION_START.find(text.substring(index)) ?: return null
        val kind = match.groupValues[1]
        val open = index + match.value.length - 1
        val close = closeNotationParenthesis(text, open)
        if (close < 0) throw GraphException("Close the $kind(...) with a closing parenthesis.")
        val parts = splitNotationArguments(text.substring(open + 1, close)).map { it.trim() }
        if (parts.size != 4) {
            throw GraphException("${if (kind == "prod") "Product" else "Summation"} needs four arguments: " +
                "$kind(expression, variable, start, end).")
        }
        return NotationParts(kind, parts[0], parts[1], parts[2], parts[3], close + 1)
    }

    private fun closeNotationParenthesis(text: String, openIndex: Int): Int {
        var depth = 0
        for (i in openIndex until text.length) {
            when (text[i]) {
                '(' -> depth++
                ')' -> {
                    depth--
                    if (depth == 0) return i
                }
            }
        }
        return -1
    }

    private fun splitNotationArguments(text: String): List<String> {
        val parts = mutableListOf<String>()
        var depth = 0
        var start = 0
        var quote = false
        for (i in text.indices) {
            val ch = text[i]
            if (ch == '"') {
                quote = !quote
                continue
            }
            if (quote) continue
            if (ch == '(' || ch == '{' || ch == '[') depth++
            else if (ch == ')' || ch == '}' || ch == ']') depth = max(0, depth - 1)
            else if (ch == ',' && depth == 0) {
                parts += text.substring(start, i)
                start = i + 1
            }
        }
        parts += text.substring(start)
        return parts
    }

    private fun validateNotation(parts: NotationParts, reservedNames: Collection<String>) {
        val label = if (parts.kind == "prod") "Product" else "Summation"
        val example = "${parts.kind}(n^2, n, 1, 10)"
        if (parts.variable.isEmpty()) throw GraphException("$label needs a loop variable, like $example.")
        if (!NOTATION_IDENT.matches(parts.variable)) throw GraphException("Use a single name for the loop variable, like n or k.")
        if (parts.variable in reservedNames) throw GraphException("Use a loop variable such as n or k, not ${parts.variable}.")
        if (parts.expression.isEmpty()) throw GraphException("$label needs an expression, like $example.")
        if (parts.start.isEmpty() || parts.end.isEmpty()) throw GraphException("$label needs whole-number start and end bounds.")
        if (!mentionsName(parts.expression, parts.variable)) {
            throw GraphException("The expression does not use the loop variable ${parts.variable}.")
        }
        if (mentionsName(parts.start, parts.variable) || mentionsName(parts.end, parts.variable)) {
            throw GraphException("The bounds cannot use the loop variable ${parts.variable}.")
        }
        for (bound in listOf(parts.start, parts.end)) {
            if (NOTATION_BOUND.matches(bound) && bound.toDoubleOrNull()?.let { it == floor(it) } == false) {
                throw GraphException("$label bounds must be whole numbers.")
            }
        }
        if (NOTATION_BOUND.matches(parts.start) && NOTATION_BOUND.matches(parts.end)) {
            val first = parts.start.toDouble()
            val last = parts.end.toDouble()
            if (first > last) throw GraphException("The start bound must be at most the end bound.")
            if (last - first + 1 > ITERATION_LIMIT) {
                throw GraphException("That expression needs ${(last - first + 1).toInt()} steps; the limit is $ITERATION_LIMIT.")
            }
        }
    }

    private fun mentionsName(text: String, name: String): Boolean {
        val escaped = Regex.escape(name)
        return Regex("(^|[^A-Za-z0-9_])$escaped([^A-Za-z0-9_]|$)").containsMatchIn(text)
    }

    private fun iterationRange(startValue: Double, endValue: Double): Pair<Int, Int> {
        if (!startValue.isFinite() || !endValue.isFinite()) throw GraphException("The bounds must be finite numbers.")
        if (startValue != floor(startValue)) throw GraphException("The start bound must be a whole number.")
        if (endValue != floor(endValue)) throw GraphException("The end bound must be a whole number.")
        if (startValue > endValue) throw GraphException("The start bound must be at most the end bound.")
        val count = endValue - startValue + 1
        if (count > ITERATION_LIMIT) throw GraphException("That expression needs ${count.toInt()} steps; the limit is $ITERATION_LIMIT.")
        return startValue.toInt() to endValue.toInt()
    }

    /** Sample `r = f(theta)` over 0..2pi, preserving gaps. */
    fun samplePolar(fn: (Map<String, Double>) -> Double, condition: Condition?, samples: Int = 900): List<GraphPoint> {
        val count = max(240, min(4000, Math.round(samples.toDouble()).toInt()))
        val points = mutableListOf<GraphPoint>()
        for (i in 0 until count) {
            val theta = (PI * 2 * i) / (count - 1)
            val radius = try { fn(mapOf("theta" to theta)) } catch (e: Exception) { Double.NaN }
            val allowed = radius.isFinite() && (condition == null || condition(mapOf("theta" to theta, "r" to radius)))
            points += if (allowed) GraphPoint(radius * cos(theta), radius * sin(theta), theta = theta)
            else GraphPoint(Double.NaN, null, theta = theta)
        }
        return points
    }

    /** Sample a parametric pair over a parameter interval, preserving gaps. */
    fun sampleParametric(
        xFn: (Map<String, Double>) -> Double,
        yFn: (Map<String, Double>) -> Double,
        condition: Condition?,
        bounds: Pair<Double, Double>,
        samples: Int = 600,
    ): List<GraphPoint> {
        val count = max(240, min(4000, Math.round(samples.toDouble()).toInt()))
        val start = bounds.first
        val end = bounds.second
        val points = mutableListOf<GraphPoint>()
        for (i in 0 until count) {
            val t = start + ((end - start) * i) / (count - 1)
            var x = Double.NaN
            var y = Double.NaN
            try {
                val scope = mapOf("t" to t, "theta" to t)
                x = xFn(scope)
                y = yFn(scope)
            } catch (e: Exception) {
                x = Double.NaN
                y = Double.NaN
            }
            val allowed = x.isFinite() && y.isFinite() &&
                (condition == null || condition(mapOf("t" to t, "theta" to t, "x" to x, "y" to y)))
            points += if (allowed) GraphPoint(x, y, t = t) else GraphPoint(Double.NaN, null, t = t)
        }
        return points
    }

    private fun parametricBound(text: String, definitions: Map<String, EnvValue>): Double {
        val value = try {
            compileScoped(text, emptyList(), definitions)(emptyMap())
        } catch (e: Exception) {
            throw GraphException("A parametric bound must be a number, like {0 < t < 2pi}: ${e.message}")
        }
        if (!value.isFinite()) throw GraphException("A parametric bound must be a finite number, like {0 < t < 2pi}.")
        return value
    }

    /** Exactly `low < t < high` sets the sweep; any other condition filters 0..2pi. */
    fun parametricRange(condition: String, definitions: Map<String, EnvValue>): Pair<Double, Double>? {
        if (condition.isEmpty()) return null
        val match = Regex("^\\s*(.+?)\\s*(?:<=|<)\\s*(?:t|theta)\\s*(?:<=|<)\\s*(.+?)\\s*$")
            .find(condition) ?: return null
        val start = parametricBound(match.groupValues[1], definitions)
        val end = parametricBound(match.groupValues[2], definitions)
        if (!(end > start)) throw GraphException("The end of a parametric range must be larger than its start.")
        return start to end
    }

    fun parametricFillPolygon(points: List<GraphPoint>): Pair<List<GraphPoint>?, String?> {
        val drawn = points.filter { it.y != null }
        if (drawn.size < 3) return null to "Fill needs a closed curve with at least three points."
        if (drawn.size != points.size) {
            return null to "Fill needs a continuous curve; this one has gaps where a coordinate is not a number."
        }
        val first = drawn.first()
        val last = drawn.last()
        val xs = drawn.map { it.x }
        val ys = drawn.map { it.y ?: Double.NaN }
        val span = max(max(xs.maxOrNull()!! - xs.minOrNull()!!, ys.maxOrNull()!! - ys.minOrNull()!!), 1e-9)
        if (kotlin.math.hypot(first.x - last.x, (first.y ?: 0.0) - (last.y ?: 0.0)) > span * 0.05) {
            return null to "Fill needs a closed curve: make the parameter range end where it starts."
        }
        return drawn to null
    }

    /** Marching squares over a two-variable residual. */
    fun traceImplicit(
        fn: (Double, Double) -> Double,
        view: GraphView,
        resolutionX: Int = 220,
        resolutionY: Int = 170,
    ): List<Segment> {
        val nx = max(8, min(400, if (resolutionX == 0) 220 else resolutionX))
        val ny = max(8, min(400, if (resolutionY == 0) 170 else resolutionY))
        val dx = (view.xMax - view.xMin) / nx
        val dy = (view.yMax - view.yMin) / ny
        val grid = Array(ny + 1) { DoubleArray(nx + 1) }
        for (j in 0..ny) {
            val y = view.yMin + dy * j
            for (i in 0..nx) {
                val x = view.xMin + dx * i
                grid[j][i] = try { fn(x, y) } catch (e: Exception) { Double.NaN }
            }
        }
        val segments = mutableListOf<Segment>()
        fun edgePoint(ax: Double, ay: Double, va: Double, bx: Double, by: Double, vb: Double): Pair<Double, Double> {
            val denom = va - vb
            val t = if (denom == 0.0) 0.5 else va / denom
            return (ax + (bx - ax) * t) to (ay + (by - ay) * t)
        }
        for (j in 0 until ny) {
            if (segments.size >= 20000) break
            for (i in 0 until nx) {
                if (segments.size >= 20000) break
                val x0 = view.xMin + dx * i
                val x1 = x0 + dx
                val y0 = view.yMin + dy * j
                val y1 = y0 + dy
                val v0 = grid[j][i]
                val v1 = grid[j][i + 1]
                val v2 = grid[j + 1][i + 1]
                val v3 = grid[j + 1][i]
                if (!v0.isFinite() || !v1.isFinite() || !v2.isFinite() || !v3.isFinite()) continue
                val index = (if (v0 > 0) 1 else 0) or (if (v1 > 0) 2 else 0) or
                    (if (v2 > 0) 4 else 0) or (if (v3 > 0) 8 else 0)
                if (index == 0 || index == 15) continue
                val b = edgePoint(x0, y0, v0, x1, y0, v1)
                val r = edgePoint(x1, y0, v1, x1, y1, v2)
                val t = edgePoint(x0, y1, v3, x1, y1, v2)
                val l = edgePoint(x0, y0, v0, x0, y1, v3)
                fun push(a: Pair<Double, Double>, c: Pair<Double, Double>) {
                    segments += Segment(a.first, a.second, c.first, c.second)
                }
                when (index) {
                    1 -> push(b, l)
                    2 -> push(b, r)
                    3 -> push(l, r)
                    4 -> push(r, t)
                    5 -> if ((v0 + v1 + v2 + v3) / 4 > 0) { push(b, r); push(l, t) } else { push(b, l); push(r, t) }
                    6 -> push(b, t)
                    7 -> push(l, t)
                    8 -> push(l, t)
                    9 -> push(b, t)
                    10 -> if ((v0 + v1 + v2 + v3) / 4 > 0) { push(b, l); push(r, t) } else { push(b, r); push(l, t) }
                    11 -> push(r, t)
                    12 -> push(l, r)
                    13 -> push(b, r)
                    14 -> push(b, l)
                }
            }
        }
        return segments
    }

    /** Coarse inequality cell grid. */
    fun sampleRegion(
        inside: (Double, Double) -> Boolean,
        view: GraphView,
        colsInput: Int = 110,
        rowsInput: Int = 70,
    ): Region {
        val cols = max(8, min(240, colsInput))
        val rows = max(8, min(180, rowsInput))
        val dx = (view.xMax - view.xMin) / cols
        val dy = (view.yMax - view.yMin) / rows
        val cells = mutableListOf<Int>()
        for (j in 0 until rows) {
            val y = view.yMin + dy * (j + 0.5)
            for (i in 0 until cols) {
                val x = view.xMin + dx * (i + 0.5)
                val hit = try { inside(x, y) } catch (e: Exception) { false }
                cells += if (hit) 1 else 0
            }
        }
        return Region(view.xMin, view.yMin, dx, dy, cols, rows, cells)
    }

    /** Names on the right of `~` that are fitted parameters. */
    fun regressionParameters(text: String, definitions: Map<String, EnvValue>): List<String> {
        val tokens = tokenize(text, definitions.filterValues { it is EnvValue.Function || it is EnvValue.Compiled }.keys)
        val names = mutableListOf<String>()
        for (token in tokens) {
            if (token.type != "ident") continue
            val name = token.text
            if (name == "x") continue
            if (name == "y" || name == "y_1") throw GraphException("Use x on the right of \"~\" and y on the left, like y ~ m x + b.")
            if (CONSTANTS.containsKey(name)) continue
            if (isBuiltInName(name)) continue
            if (definitions.containsKey(name)) continue
            if (!names.contains(name)) names += name
        }
        val callPattern = Regex("([A-Za-z_][A-Za-z0-9_]*)\\s*\\(")
        for (match in callPattern.findAll(text)) {
            val name = match.groupValues[1]
            if (isBuiltInName(name) || definitions.containsKey(name)) continue
            throw GraphException("Unknown function \"$name\". Define it in an earlier row or use the listed functions.")
        }
        return names
    }

    private fun solveLinearSystem(matrix: List<DoubleArray>, vector: DoubleArray): DoubleArray? {
        val n = vector.size
        val rows = Array(n) { i -> DoubleArray(n + 1).also { row -> matrix[i].copyInto(row); row[n] = vector[i] } }
        for (col in 0 until n) {
            var pivot = col
            for (row in col + 1 until n) if (abs(rows[row][col]) > abs(rows[pivot][col])) pivot = row
            if (!rows[pivot][col].isFinite() || abs(rows[pivot][col]) < 1e-14) return null
            val swap = rows[col]; rows[col] = rows[pivot]; rows[pivot] = swap
            val lead = rows[col][col]
            for (row in 0 until n) {
                if (row == col) continue
                val factor = rows[row][col] / lead
                if (factor == 0.0) continue
                for (k in col..n) rows[row][k] -= factor * rows[col][k]
            }
        }
        return DoubleArray(n) { i -> rows[i][n] / rows[i][i] }.takeIf { out -> out.all { it.isFinite() } }
    }

    /** Levenberg-Marquardt least squares, deterministic from the supplied start. */
    fun fitParameters(
        model: (Double, List<Double>) -> Double,
        xs: List<Double>,
        ys: List<Double>,
        start: List<Double>,
        maxIterations: Int = 60,
    ): Pair<List<Double>, Double> {
        val params = start.toMutableList()
        val count = params.size
        val maxIter = max(1, min(120, maxIterations))
        fun evaluate(values: List<Double>): DoubleArray? {
            val residuals = DoubleArray(xs.size)
            for (i in xs.indices) {
                val predicted = try { model(xs[i], values) } catch (e: Exception) { return null }
                if (!predicted.isFinite()) return null
                residuals[i] = predicted - ys[i]
            }
            return residuals
        }
        fun cost(values: DoubleArray): Double = values.sumOf { it * it }
        var residuals = evaluate(params) ?: throw GraphException("That model does not give a number at every data point.")
        var current = cost(residuals)
        var lambda = 1e-3
        var iteration = 0
        while (iteration < maxIter && current > 1e-24) {
            val jacobian = Array(xs.size) { DoubleArray(count) }
            for (j in 0 until count) {
                val h = 1e-6 * max(1.0, abs(params[j]))
                val plus = params.toMutableList().also { it[j] += h }
                val minus = params.toMutableList().also { it[j] -= h }
                val up = evaluate(plus) ?: throw GraphException("That model does not give a number at every data point.")
                val down = evaluate(minus) ?: throw GraphException("That model does not give a number at every data point.")
                for (i in xs.indices) jacobian[i][j] = (up[i] - down[i]) / (2 * h)
            }
            val normal = Array(count) { DoubleArray(count) }
            val gradient = DoubleArray(count)
            for (j in 0 until count) {
                for (i in xs.indices) gradient[j] += jacobian[i][j] * residuals[i]
                for (k in j until count) {
                    var sum = 0.0
                    for (i in xs.indices) sum += jacobian[i][j] * jacobian[i][k]
                    normal[j][k] = sum
                    normal[k][j] = sum
                }
            }
            val damped = Array(count) { j ->
                DoubleArray(count) { k ->
                    if (j == k) normal[j][k] + lambda * (if (abs(normal[j][k]) > 1e-12) abs(normal[j][k]) else 1.0)
                    else normal[j][k]
                }
            }
            val step = solveLinearSystem(damped.toList(), DoubleArray(count) { -gradient[it] })
                ?: throw GraphException("That model cannot be fitted to these points. Try a simpler form.")
            val candidate = params.mapIndexed { j, value -> value + step[j] }
            val candidateResiduals = evaluate(candidate)
            if (candidateResiduals != null && cost(candidateResiduals) < current) {
                params.clear(); params.addAll(candidate)
                residuals = candidateResiduals
                current = cost(candidateResiduals)
                lambda = max(1e-9, lambda / 3)
                val biggest = step.maxOfOrNull { abs(it) } ?: 0.0
                if (biggest < 1e-10 * (1 + (params.maxOfOrNull { abs(it) } ?: 0.0))) break
            } else {
                lambda *= 4
                if (lambda > 1e12) break
            }
            iteration++
        }
        return params.toList() to current
    }

    /** How JavaScript's String(number) writes a double, as the plugin relies on. */
    fun jsNumberToString(value: Double): String {
        if (!value.isFinite()) return "—"
        if (value == 0.0) return "0"
        val magnitude = abs(value)
        val javaText = java.lang.Double.toString(value)
        val negative = javaText.startsWith("-")
        val unsigned = if (negative) javaText.substring(1) else javaText
        if (magnitude >= 1e-6 && magnitude < 1e21) {
            var text = unsigned
            if (text.contains('E')) {
                val exponent = text.substringAfter('E').toInt()
                val digits = text.substringBefore('E').replace(".", "")
                val point = 1 + exponent
                text = when {
                    point <= 0 -> "0." + "0".repeat(-point) + digits
                    point >= digits.length -> digits + "0".repeat(point - digits.length)
                    else -> digits.substring(0, point) + "." + digits.substring(point)
                }
            }
            if (text.contains('.')) text = text.trimEnd('0').trimEnd('.')
            return (if (negative) "-" else "") + text
        }
        val exponent = unsigned.substringAfter('E', "0").toInt()
        var digits = unsigned.substringBefore('E')
        if (digits.endsWith(".0")) digits = digits.removeSuffix(".0")
        return (if (negative) "-" else "") + digits + "e" + (if (exponent >= 0) "+" else "-") + abs(exponent)
    }

    /** Fitted coefficients and R² in the plugin's short form. */
    fun formatGraphFit(value: Double): String {
        if (!value.isFinite()) return "—"
        val magnitude = abs(value)
        if (magnitude != 0.0 && (magnitude < 1e-4 || magnitude >= 1e6)) {
            val rounded = String.format(java.util.Locale.US, "%.3e", value).toDoubleOrNull() ?: value
            return jsNumberToString(rounded)
        }
        val rounded = BigDecimal(value).round(MathContext(5, RoundingMode.HALF_UP)).toDouble()
        return jsNumberToString(rounded)
    }

    fun sampleExplicit(fn: (Double) -> Double, view: GraphView, samples: Int): List<GraphPoint> {
        val count = samples.coerceIn(3, 2000)
        val out = mutableListOf<GraphPoint>()
        for (i in 0 until count) {
            val x = view.xMin + ((view.xMax - view.xMin) * i) / (count - 1)
            val y = runCatching { fn(x) }.getOrNull()
            out += GraphPoint(x, if (y != null && y.isFinite()) y else null)
        }
        return out
    }

    fun clampView(view: GraphView, minSpan: Double = MIN_SPAN, maxSpan: Double = MAX_SPAN): GraphView {
        if (!view.xMin.isFinite() || !view.xMax.isFinite() || !view.yMin.isFinite() || !view.yMax.isFinite() ||
            !(view.xMax > view.xMin) || !(view.yMax > view.yMin)
        ) return DEFAULT_VIEW
        fun axis(min: Double, max: Double): Pair<Double, Double> {
            val span = min(maxSpan, max(minSpan, max - min))
            val center = (min + max) / 2
            val bounded = center.coerceIn(-1e7, 1e7)
            return (bounded - span / 2) to (bounded + span / 2)
        }
        val x = axis(view.xMin, view.xMax)
        val y = axis(view.yMin, view.yMax)
        return GraphView(x.first, x.second, y.first, y.second)
    }

    fun zoomView(view: GraphView, factor: Double, focus: Pair<Double, Double>? = null): GraphView {
        val base = clampView(view)
        if (!factor.isFinite() || factor <= 0) return base
        val fx = focus?.first?.takeIf { it.isFinite() } ?: (base.xMin + base.xMax) / 2
        val fy = focus?.second?.takeIf { it.isFinite() } ?: (base.yMin + base.yMax) / 2
        fun axis(min: Double, max: Double, at: Double): Pair<Double, Double> {
            val next = min(MAX_SPAN, max(MIN_SPAN, (max - min) * factor))
            val ratio = next / (max - min)
            return (at - (at - min) * ratio) to (at + (max - at) * ratio)
        }
        val x = axis(base.xMin, base.xMax, fx)
        val y = axis(base.yMin, base.yMax, fy)
        return GraphView(x.first, x.second, y.first, y.second)
    }

    fun panView(view: GraphView, dx: Double, dy: Double): GraphView {
        val base = clampView(view)
        val shiftX = if (dx.isFinite()) dx * (base.xMax - base.xMin) else 0.0
        val shiftY = if (dy.isFinite()) dy * (base.yMax - base.yMin) else 0.0
        return GraphView(base.xMin + shiftX, base.xMax + shiftX, base.yMin + shiftY, base.yMax + shiftY)
    }

    fun fitView(built: Built): GraphView {
        var minX = Double.POSITIVE_INFINITY
        var maxX = Double.NEGATIVE_INFINITY
        var minY = Double.POSITIVE_INFINITY
        var maxY = Double.NEGATIVE_INFINITY
        fun add(x: Double, y: Double) {
            if (!x.isFinite() || !y.isFinite()) return
            minX = min(minX, x)
            maxX = max(maxX, x)
            minY = min(minY, y)
            maxY = max(maxY, y)
        }
        for (row in built.rows) {
            for (point in row.points) {
                val y = point.y ?: continue
                add(point.x, y)
            }
            for (segment in row.segments) {
                add(segment.x1, segment.y1)
                add(segment.x2, segment.y2)
            }
            for (marker in row.markers) add(marker.x, marker.y)
            for (point in row.polygon) {
                val y = point.y ?: continue
                add(point.x, y)
            }
            row.region?.let { region ->
                add(region.x0, region.y0)
                add(region.x0 + region.dx * region.cols, region.y0 + region.dy * region.rows)
            }
        }
        for (point in built.data) add(point.x, point.y)
        if (!(maxX > minX) && !(maxY > minY)) return DEFAULT_VIEW
        if (!(maxX > minX)) { minX -= 1; maxX += 1 }
        if (!(maxY > minY)) { minY -= 1; maxY += 1 }
        val padX = (maxX - minX) * 0.08
        val padY = (maxY - minY) * 0.08
        return clampView(GraphView(minX - padX, maxX + padX, minY - padY, maxY + padY))
    }

    fun buildGraph(
        rows: List<String>,
        view: GraphView,
        samples: Int,
        data: List<ReferenceGraphTable.TablePoint> = emptyList(),
        parameters: Map<String, Double> = emptyMap(),
        guesses: Map<Int, Map<String, Double>> = emptyMap(),
        resolutionX: Int = 220,
        resolutionY: Int = 170,
        regionX: Int = 110,
        regionY: Int = 70,
    ): Built {
        if (!(view.xMax > view.xMin)) throw GraphException("The maximum x must be larger than the minimum x.")
        if (!(view.yMax > view.yMin)) throw GraphException("The maximum y must be larger than the minimum y.")
        val env = mutableMapOf<String, EnvValue>()
        val out = mutableListOf<GraphRow>()
        for ((index, text) in rows.withIndex()) {
            val raw = text.trim()
            var row = GraphRow(index, raw, "empty", raw, "")
            var parsed: ParsedRow? = null
            try {
                parsed = parseRow(raw)
                row = row.copy(kind = parsed.kind, label = parsed.label.ifEmpty { raw })
                if (parsed.condition.isNotEmpty() &&
                    parsed.kind in listOf("definition", "parameter", "regression")
                ) {
                    throw GraphException("A restriction goes on an expression or equation, not on a definition, slider or regression.")
                }
                val condition = if (parsed.condition.isNotEmpty() && parsed.kind != "polar" && parsed.kind != "parametric") {
                    compileCondition(parsed.condition, listOf("x", "y"), env)
                } else null
                when (parsed.kind) {
                    "empty" -> Unit
                    "definition" -> {
                        val params = parsed.params
                        val body = compileScoped(parsed.body, params, env)
                        env[parsed.name] = EnvValue.Function(params) { args ->
                            body(params.mapIndexed { i, name -> name to (args.getOrNull(i) ?: Double.NaN) }.toMap())
                        }
                        row = row.copy(name = parsed.name)
                    }
                    "parameter" -> {
                        val override = parameters[parsed.name]
                        val value = override ?: parsed.value ?: throw GraphException("A parameter value must be a number.")
                        env[parsed.name] = EnvValue.Number(value)
                        row = row.copy(name = parsed.name, value = value)
                    }
                    "polar" -> {
                        val compiled = compileScoped(parsed.body, listOf("theta"), env)
                        val polarCondition = if (parsed.condition.isNotEmpty()) {
                            compileCondition(parsed.condition, listOf("theta", "r"), env)
                        } else null
                        val points = samplePolar(compiled, polarCondition, samples * 2)
                        row = row.copy(points = points)
                        if (points.none { it.y != null }) row = row.copy(error = "That polar curve has no values in this window.")
                    }
                    "point", "points" -> {
                        val pairs = if (parsed.kind == "points") parsed.pairs else listOf(parsed.xBody to parsed.yBody)
                        val markers = mutableListOf<Marker>()
                        for (pair in pairs) {
                            val x = compileScoped(pair.first, emptyList(), env)(emptyMap())
                            val y = compileScoped(pair.second, emptyList(), env)(emptyMap())
                            if (!x.isFinite() || !y.isFinite()) {
                                throw GraphException("A point needs numeric coordinates, like (1, 2) or (a, b) with a slider.")
                            }
                            if (condition != null && !condition(mapOf("x" to x, "y" to y))) continue
                            val pointLabel = if (parsed.kind == "point" && parsed.label.isNotEmpty()) parsed.label
                            else formatPointLabel(x, y)
                            markers += Marker(x, y, pointLabel)
                        }
                        row = row.copy(markers = markers, label = parsed.label, style = parsed.style)
                        if (markers.isEmpty()) {
                            row = row.copy(error = if (parsed.condition.isNotEmpty()) "No point matches that restriction." else "That point list is empty.")
                        }
                    }
                    "parametric" -> {
                        val xCompiled = compileScoped(parsed.xBody, listOf("t", "theta"), env)
                        val yCompiled = compileScoped(parsed.yBody, listOf("t", "theta"), env)
                        val range = parametricRange(parsed.condition, env)
                        val filter = if (range != null || parsed.condition.isEmpty()) null
                        else compileCondition(parsed.condition, listOf("t", "theta", "x", "y"), env)
                        val bounds = range ?: (0.0 to PI * 2)
                        val points = sampleParametric(xCompiled, yCompiled, filter, bounds, samples * 2)
                        row = row.copy(points = points, bounds = bounds, fill = parsed.fill)
                        if (points.none { it.y != null }) {
                            row = row.copy(error = "That parametric curve has no values in this window.")
                        } else if (parsed.fill) {
                            val filled = parametricFillPolygon(points)
                            if (filled.second != null) row = row.copy(error = filled.second!!)
                            else row = row.copy(polygon = filled.first ?: emptyList())
                        }
                    }
                    "explicit" -> {
                        val compiled = compileScoped(parsed.body, listOf("x"), env)
                        val base: (Double) -> Double = { x -> compiled(mapOf("x" to x)) }
                        val fn: (Double) -> Double = if (condition != null) {
                            { x ->
                                val y = base(x)
                                if (y.isFinite() && condition(mapOf("x" to x, "y" to y))) y else Double.NaN
                            }
                        } else base
                        val points = sampleExplicit(fn, view, samples)
                        row = row.copy(points = points)
                        if (points.none { it.y != null }) row = row.copy(error = "That expression has no real values in this window.")
                    }
                    "regression" -> {
                        val paramNames = regressionParameters(parsed.rhs, env)
                        if (paramNames.isEmpty()) throw GraphException("Add a name to fit, like y ~ m x + b.")
                        if (paramNames.size > 8) throw GraphException("A regression can fit at most 8 parameters.")
                        if (data.isEmpty()) throw GraphException("Add data points (x, y) to fit this model.")
                        if (data.size < paramNames.size) {
                            throw GraphException("Add at least ${paramNames.size} data points to fit ${paramNames.size} parameters.")
                        }
                        val xs = data.map { it.x }
                        val ys = data.map { it.y }
                        val compiled = compileScoped(parsed.rhs, listOf("x") + paramNames, env)
                        val model: (Double, List<Double>) -> Double = { x, values ->
                            val scope = mutableMapOf("x" to x)
                            paramNames.forEachIndexed { i, name -> scope[name] = values[i] }
                            compiled(scope)
                        }
                        val starts = paramNames.map { name -> guesses[index]?.get(name)?.takeIf { it.isFinite() } ?: 1.0 }
                        val fitted = fitParameters(model, xs, ys, starts)
                        val values = fitted.first
                        val mean = ys.sum() / ys.size
                        val total = ys.sumOf { (it - mean) * (it - mean) }
                        val r2 = if (total > 0) 1 - fitted.second / total else if (fitted.second < 1e-12) 1.0 else null
                        val sample: (Double) -> Double = { x -> model(x, values) }
                        val points = sampleExplicit(sample, view, samples)
                        row = row.copy(
                            points = points,
                            parameters = paramNames.mapIndexed { i, name -> FitParameter(name, values[i]) },
                            r2 = r2,
                            residual = fitted.second,
                        )
                        if (points.none { it.y != null }) row = row.copy(error = "That fit has no real values in this window.")
                    }
                    "implicit" -> {
                        val left = compileScoped(parsed.lhs, listOf("x", "y"), env)
                        val right = compileScoped(parsed.rhs, listOf("x", "y"), env)
                        val relation: (Double, Double) -> Double = { x, y -> left(mapOf("x" to x, "y" to y)) - right(mapOf("x" to x, "y" to y)) }
                        val fn: (Double, Double) -> Double = if (condition != null) {
                            { x, y -> if (condition(mapOf("x" to x, "y" to y))) relation(x, y) else Double.NaN }
                        } else relation
                        val segments = traceImplicit(fn, view, resolutionX, resolutionY)
                        row = row.copy(segments = segments)
                        if (segments.isEmpty()) row = row.copy(error = "That equation has no points in this window.")
                    }
                    "inequality" -> {
                        val left = compileScoped(parsed.lhs, listOf("x", "y"), env)
                        val right = compileScoped(parsed.rhs, listOf("x", "y"), env)
                        val difference: (Double, Double) -> Double = { x, y ->
                            left(mapOf("x" to x, "y" to y)) - right(mapOf("x" to x, "y" to y))
                        }
                        val residual: (Double, Double) -> Double = if (condition != null) {
                            { x, y -> if (condition(mapOf("x" to x, "y" to y))) difference(x, y) else Double.NaN }
                        } else difference
                        val below = parsed.op.startsWith("<") || parsed.op == "≤"
                        val inside: (Double, Double) -> Boolean = { x, y ->
                            val value = residual(x, y)
                            value.isFinite() && if (below) value < 0 else value > 0
                        }
                        val region = sampleRegion(inside, view, regionX, regionY)
                        val segments = traceImplicit(residual, view, resolutionX, resolutionY)
                        row = row.copy(region = region, segments = segments, strict = parsed.strict)
                        if (segments.isEmpty() && region.cells.none { it != 0 }) {
                            row = row.copy(error = "That inequality has no region in this window.")
                        }
                    }
                }
            } catch (e: Exception) {
                row = row.copy(
                    kind = if (row.kind == "empty") "invalid" else row.kind,
                    error = e.message ?: "That row is not valid.",
                )
            }
            out += row
        }
        return Built(out, view.xMin, view.xMax, view.yMin, view.yMax, data, "", env.keys.toList())
    }

    fun formatPointLabel(x: Double, y: Double): String {
        fun fmt(value: Double): String {
            val rounded = Math.round(value * 1e6) / 1e6
            return jsNumberToString(rounded)
        }
        return "(${fmt(x)}, ${fmt(y)})"
    }

    fun tickStep(span: Double, divisions: Int): Double {
        val rough = abs(span) / max(1, divisions)
        if (!(rough > 0) || !rough.isFinite()) return 1.0
        val power = 10.0.pow(floor(log10(rough)))
        val normalized = rough / power
        val step = if (normalized <= 1) 1 else if (normalized <= 2) 2 else if (normalized <= 5) 5 else 10
        return step * power
    }

    private val PI_TICK_STEPS = listOf(
        PI / 12, PI / 6, PI / 4, PI / 3, PI / 2, PI, 2 * PI, 3 * PI, 4 * PI, 6 * PI, 8 * PI,
        16 * PI, 32 * PI, 64 * PI, 128 * PI, 256 * PI,
    )
    private val DEGREE_TICK_STEPS = listOf(15.0, 30.0, 45.0, 90.0, 180.0, 360.0, 720.0, 1440.0, 2880.0, 5760.0, 11520.0, 23040.0, 46080.0)

    fun axisTicks(
        min: Double,
        max: Double,
        divisions: Int,
        axis: String = "",
        piTicks: Boolean = false,
        angleMode: String = "radians",
    ): TickAxis {
        val span = max(max - min, 1e-12)
        val count = max(1, Math.round(divisions.toDouble()).toInt())
        val raw = span / count
        var step = 0.0
        if (axis == "x" && piTicks) {
            for (candidate in PI_TICK_STEPS) {
                if (candidate >= raw) {
                    if (candidate <= span / 2) step = candidate
                    break
                }
            }
            if (step == 0.0) step = tickStep(span, count)
        } else if (axis == "x" && angleMode == "degrees") {
            val degreeRaw = (span * 180) / PI / count
            var degrees = 0.0
            for (candidate in DEGREE_TICK_STEPS) {
                if (candidate >= degreeRaw) {
                    degrees = candidate
                    break
                }
            }
            step = if (degrees > 0) degrees * PI / 180 else tickStep(span, count)
        } else {
            step = tickStep(span, count)
        }
        val ticks = mutableListOf<Double>()
        var i = ceil(min / step - 1e-9)
        while (i * step <= max + 1e-9 && ticks.size < 80) {
            ticks += i * step
            i++
        }
        val minorStep = step / 5
        val minors = mutableListOf<Double>()
        var j = ceil(min / minorStep - 1e-9)
        while (j * minorStep <= max + 1e-9 && minors.size < 400) {
            minors += j * minorStep
            j++
        }
        return TickAxis(step, minorStep, ticks, minors)
    }

    fun formatTickValue(value: Double): String {
        if (!value.isFinite()) return "—"
        val rounded = BigDecimal(value).round(MathContext(6, RoundingMode.HALF_UP)).stripTrailingZeros()
        if (rounded.compareTo(BigDecimal.ZERO) == 0) return "0"
        val magnitude = abs(value)
        if (magnitude < 1e-6 || magnitude >= 1e21) {
            val text = rounded.toString().lowercase()
            return text.replace("e+", "e").replace(Regex("e(-?)0+(\\d)"), "e$1$2")
        }
        return rounded.toPlainString()
    }

    fun formatPiLabel(value: Double): String {
        val halves = Math.round((value / PI) * 2)
        if (abs((value / PI) * 2 - halves) > 1e-6) return formatTickValue(value)
        if (halves == 0L) return "0"
        val sign = if (halves < 0) "-" else ""
        val size = abs(halves)
        return if (size % 2 == 0L) {
            val whole = size / 2
            "$sign${if (whole == 1L) "" else whole}π"
        } else {
            "$sign${if (size == 1L) "" else size}π/2"
        }
    }

    fun formatDegreeLabel(value: Double): String {
        val degrees = Math.round((value * 180 / PI) * 1e8) / 1e8
        val rounded = Math.round(degrees)
        if (abs(degrees - rounded) < 1e-6) return if (rounded == 0L) "0" else rounded.toString()
        return formatTickValue(degrees)
    }

    fun formatAxisTick(value: Double, axis: String = "", angleMode: String = "radians", piTicks: Boolean = false): String =
        if (axis == "x" && angleMode == "degrees") "${formatDegreeLabel(value)}°"
        else if (axis == "x" && piTicks) formatPiLabel(value)
        else formatTickValue(value)

    class GraphException(message: String) : Exception(message)
}

private typealias Expr = (Map<String, Double>) -> Double
private typealias Condition = (Map<String, Double>) -> Boolean
