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
    data class GraphPoint(val x: Double, val y: Double?)
    data class GraphRow(
        val index: Int,
        val text: String,
        val kind: String,
        val label: String,
        val error: String,
        val points: List<GraphPoint> = emptyList(),
    )

    data class Built(
        val rows: List<GraphRow>,
        val xMin: Double,
        val xMax: Double,
        val yMin: Double,
        val yMax: Double,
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

    /** Reads one row, accepting explicit Cartesian rows plus definitions/parameters. */
    fun parseRow(text: String): ParsedRow {
        val raw = text.trim()
        if (raw.isEmpty()) return ParsedRow("empty", raw)
        var body = raw.replace("θ", "theta")
        val restrictions = mutableListOf<String>()
        while (true) {
            val split = splitRestriction(body)
            if (split.condition.isEmpty()) break
            restrictions += split.condition
            body = split.body
        }
        val condition = restrictions.joinToString(" and ")
        if (body.startsWith("[") || body.startsWith("(")) {
            return ParsedRow("unsupported", raw, body, condition = condition)
        }
        if (splitComparison(body) != null || splitTopLevel(body, "~").size > 1) {
            return ParsedRow("unsupported", raw, body, condition = condition)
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
        if (lhs == "r") return ParsedRow("unsupported", raw, rhs, condition = condition)
        if (IDENT_NAME.matches(lhs) && lhs != "x" && lhs != "y") {
            if (isBuiltInName(lhs)) throw GraphException("\"$lhs\" is a built-in name. Pick another one, like a or k.")
            numericLiteral(rhs) ?: throw GraphException("A parameter value must be a number, like $lhs = 2.")
            return ParsedRow("parameter", raw, rhs, raw, condition, lhs)
        }
        if (lhs == "y" && !mentions(rhs, "y")) return ParsedRow("explicit", raw, rhs, raw, condition)
        if (rhs == "y" && !mentions(lhs, "y")) return ParsedRow("explicit", raw, lhs, raw, condition)
        return ParsedRow("unsupported", raw, body, condition = condition)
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
        for (row in built.rows) {
            for (point in row.points) {
                val y = point.y ?: continue
                if (!point.x.isFinite() || !y.isFinite()) continue
                minX = min(minX, point.x)
                maxX = max(maxX, point.x)
                minY = min(minY, y)
                maxY = max(maxY, y)
            }
        }
        if (!(maxX > minX) && !(maxY > minY)) return DEFAULT_VIEW
        if (!(maxX > minX)) { minX -= 1; maxX += 1 }
        if (!(maxY > minY)) { minY -= 1; maxY += 1 }
        val padX = (maxX - minX) * 0.08
        val padY = (maxY - minY) * 0.08
        return clampView(GraphView(minX - padX, maxX + padX, minY - padY, maxY + padY))
    }

    fun buildGraph(rows: List<String>, view: GraphView, samples: Int): Built {
        if (!(view.xMax > view.xMin)) throw GraphException("The maximum x must be larger than the minimum x.")
        if (!(view.yMax > view.yMin)) throw GraphException("The maximum y must be larger than the minimum y.")
        val env = mutableMapOf<String, EnvValue>()
        val out = mutableListOf<GraphRow>()
        for ((index, text) in rows.withIndex()) {
            val raw = text.trim()
            var parsed: ParsedRow? = null
            try {
                parsed = parseRow(raw)
                val label = parsed.label.ifEmpty { raw }
                when (parsed.kind) {
                    "empty" -> out += GraphRow(index, raw, "empty", label, "")
                    "definition" -> {
                        val params = parsed.params
                        val body = compileScoped(parsed.body, params, env)
                        env[parsed.name] = EnvValue.Function(params) { args ->
                            body(params.mapIndexed { i, name -> name to (args.getOrNull(i) ?: Double.NaN) }.toMap())
                        }
                        out += GraphRow(index, raw, "definition", label, "")
                    }
                    "parameter" -> {
                        val value = numericLiteral(parsed.body) ?: throw GraphException("A parameter value must be a number.")
                        env[parsed.name] = EnvValue.Number(value)
                        out += GraphRow(index, raw, "parameter", label, "")
                    }
                    "explicit" -> {
                        val compiled = compileScoped(parsed.body, listOf("x"), env)
                        val condition = if (parsed.condition.isNotEmpty()) compileCondition(parsed.condition, listOf("x", "y"), env) else null
                        val fn: (Double) -> Double = { x ->
                            val y = compiled(mapOf("x" to x))
                            if (condition != null && !condition(mapOf("x" to x, "y" to y))) Double.NaN else y
                        }
                        val points = sampleExplicit(fn, view, samples)
                        val error = if (points.none { it.y != null }) "That expression has no real values in this window." else ""
                        out += GraphRow(index, raw, "explicit", label, error, points)
                    }
                    "unsupported" -> {
                        out += GraphRow(
                            index, raw, "unsupported", label,
                            "This row kind is deferred to graph batch 4b; batch 4a draws explicit Cartesian functions.",
                        )
                    }
                    else -> out += GraphRow(index, raw, parsed.kind, label, "")
                }
            } catch (e: Exception) {
                out += GraphRow(index, raw, parsed?.kind ?: "invalid", parsed?.label ?: raw, e.message ?: "That row is not valid.")
            }
        }
        return Built(out, view.xMin, view.xMax, view.yMin, view.yMax)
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
