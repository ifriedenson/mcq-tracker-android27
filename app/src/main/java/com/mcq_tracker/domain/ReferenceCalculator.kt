package com.mcq_tracker.domain

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.cosh
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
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
import kotlin.math.truncate

/**
 * Port of `src/calculator.js`, `src/parameterized.js`'s expression evaluator
 * and `src/complex.js`. The real evaluator is the plugin's restricted
 * recursive-descent parser: no eval, no variables, radians for trig.
 */
object ReferenceCalculator {
    val BASIC_KEYS: List<List<String>> = listOf(
        listOf("7", "8", "9", "/"),
        listOf("4", "5", "6", "*"),
        listOf("1", "2", "3", "-"),
        listOf("0", ".", "=", "+"),
        listOf("C", "⌫"),
    )

    val SCIENTIFIC_KEYS: List<List<String>> = listOf(
        listOf("(", ")", "^", "sqrt("),
        listOf("sin(", "cos(", "tan(", "ln("),
        listOf("log(", "pi", "e", "i", "%"),
    )

    data class Result(
        val ok: Boolean,
        val value: Double?,
        val text: String,
        val error: String,
    )

    data class ComplexResult(
        val ok: Boolean,
        val value: Complex?,
        val text: String,
        val error: String,
    )

    data class Complex(val re: Double, val im: Double)

    private const val EPSILON = 2.220446049250313E-16

    private data class Token(val type: String, val value: Double = 0.0, val text: String = "")

    private class CalcException(message: String) : Exception(message)

    private data class FunctionSpec(val min: Int, val max: Int, val fn: (List<Double>) -> Double)

    private val FUNCTIONS: Map<String, FunctionSpec> = mapOf(
        "abs" to FunctionSpec(1, 1, { kotlin.math.abs(it[0]) }),
        "sqrt" to FunctionSpec(1, 1, { sqrt(it[0]) }),
        "sin" to FunctionSpec(1, 1, { sin(it[0]) }),
        "cos" to FunctionSpec(1, 1, { cos(it[0]) }),
        "tan" to FunctionSpec(1, 1, { tan(it[0]) }),
        "asin" to FunctionSpec(1, 1, { kotlin.math.asin(it[0]) }),
        "acos" to FunctionSpec(1, 1, { kotlin.math.acos(it[0]) }),
        "atan" to FunctionSpec(1, 1, { kotlin.math.atan(it[0]) }),
        "ln" to FunctionSpec(1, 1, { ln(it[0]) }),
        "log" to FunctionSpec(1, 1, { log10(it[0]) }),
        "exp" to FunctionSpec(1, 1, { exp(it[0]) }),
        "floor" to FunctionSpec(1, 1, { floor(it[0]) }),
        "ceil" to FunctionSpec(1, 1, { ceil(it[0]) }),
        "trunc" to FunctionSpec(1, 1, { truncate(it[0]) }),
        "sign" to FunctionSpec(1, 1, { sign(it[0]) }),
        "round" to FunctionSpec(1, 2, { args -> roundTo(args[0], args.getOrNull(1) ?: 0.0) }),
        "min" to FunctionSpec(1, Int.MAX_VALUE, { it.minOrNull() ?: Double.NaN }),
        "max" to FunctionSpec(1, Int.MAX_VALUE, { it.maxOrNull() ?: Double.NaN }),
        "pow" to FunctionSpec(2, 2, { Math.pow(it[0], it[1]) }),
        "mod" to FunctionSpec(2, 2, { it[0] % it[1] }),
    )

    private val CONSTANTS = mapOf("pi" to Math.PI, "e" to Math.E)
    private val IDENT_START = Regex("[A-Za-z_]")
    private val IDENT_PART = Regex("[A-Za-z0-9_]")
    private val NUMBER = Regex("""^(?:\d+(?:\.\d*)?|\.\d+)(?:[eE][+-]?\d+)?""")

    /** Applies one keypad token. `=` is handled by the view. */
    fun appendToken(expression: String, token: String): String {
        val current = expression
        return when (token) {
            "C" -> ""
            "⌫" -> if (current.isEmpty()) "" else current.dropLast(1)
            "+/-" -> if (current.startsWith("-")) current.drop(1) else "-$current"
            "" -> current
            else -> if (current.isEmpty() && token.first() in "*/^%)") current else current + token
        }
    }

    fun evaluate(expression: String): Result {
        val text = expression.trim()
        if (text.isEmpty()) return Result(false, null, "", "Enter a calculation.")
        return try {
            val value = evaluateExpression(text)
            if (!value.isFinite()) {
                Result(false, null, "", "That result is not a finite number.")
            } else {
                Result(true, value, formatValue(value), "")
            }
        } catch (e: Exception) {
            Result(false, null, "", e.message?.takeIf { it.isNotBlank() } ?: "That expression is not valid.")
        }
    }

    /** The plugin's optional complex mode. */
    fun evaluateComplex(expression: String): ComplexResult {
        val text = expression.trim()
        if (text.isEmpty()) return ComplexResult(false, null, "", "Enter a calculation.")
        return try {
            val value = ComplexParser(tokenizeComplex(text)).parse()
            if (!finiteComplex(value)) {
                ComplexResult(false, null, "", "That result is not a finite complex number.")
            } else {
                ComplexResult(true, value, formatComplex(value), "")
            }
        } catch (e: Exception) {
            ComplexResult(false, null, "", e.message?.takeIf { it.isNotBlank() } ?: "That expression is not valid.")
        }
    }

    /** Port of formatCalculatorValue: 12 significant digits, JavaScript number text. */
    fun formatValue(value: Double): String {
        if (!value.isFinite()) return ""
        return formatSignificant(value, 12)
    }

    private fun formatSignificant(value: Double, digits: Int): String {
        if (!value.isFinite()) return ""
        if (value == 0.0) return "0"
        val rounded = BigDecimal(value).round(MathContext(digits, RoundingMode.HALF_UP)).stripTrailingZeros()
        if (rounded.signum() == 0) return "0"
        val abs = kotlin.math.abs(value)
        return if (abs >= 1e21 || abs < 1e-6) {
            rounded.toString().replace("E", "e")
        } else {
            rounded.toPlainString()
        }
    }

    private fun roundTo(value: Double, digits: Double): Double {
        val places = if (digits.isFinite()) Math.round(digits).toInt().coerceIn(0, 12) else 0
        val factor = 10.0.pow(places)
        return floor((value + EPSILON) * factor + 0.5) / factor
    }

    private fun normalize(text: String): String = text
        .replace('−', '-')
        .replace('–', '-')
        .replace('—', '-')
        .replace('×', '*')
        .replace('✕', '*')
        .replace('✖', '*')
        .replace('·', '*')
        .replace('⋅', '*')
        .replace('÷', '/')

    private fun evaluateExpression(text: String): Double {
        val parser = RealParser(tokenizeReal(text))
        val value = parser.expression()
        if (parser.at != parser.tokens.size) throw CalcException("Unexpected extra text after the formula.")
        if (!value.isFinite()) throw CalcException("The formula did not produce a real number.")
        return value
    }

    private fun tokenizeReal(text: String): List<Token> {
        val src = normalize(text)
        val out = mutableListOf<Token>()
        var i = 0
        while (i < src.length) {
            val ch = src[i]
            if (ch.isWhitespace()) {
                i++
                continue
            }
            if (ch.isDigit() || ch == '.') {
                val match = NUMBER.find(src.substring(i))
                    ?: throw CalcException("Bad number near \"${src.substring(i, min(src.length, i + 12))}\".")
                out += Token("number", match.value.toDouble())
                i += match.value.length
                continue
            }
            if (IDENT_START.matches(ch.toString())) {
                var j = i + 1
                while (j < src.length && IDENT_PART.matches(src[j].toString())) j++
                out += Token("ident", text = src.substring(i, j))
                i = j
                continue
            }
            if (ch in "+-*/^%(),") {
                out += Token(ch.toString())
                i++
                continue
            }
            throw CalcException("Unsupported character \"$ch\" in the formula.")
        }
        return insertImplicitMultiplication(out)
    }

    private fun insertImplicitMultiplication(tokens: List<Token>): List<Token> {
        val out = mutableListOf<Token>()
        fun endsValue(t: Token?): Boolean = t != null && (t.type == "number" || t.type == "ident" || t.type == ")")
        fun startsValue(t: Token?): Boolean = t != null && (t.type == "number" || t.type == "ident" || t.type == "(")
        for (token in tokens) {
            val prev = out.lastOrNull()
            if (endsValue(prev) && startsValue(token)) {
                if (!(prev?.type == "ident" && token.type == "(" && FUNCTIONS.containsKey(prev.text))) {
                    out += Token("*")
                }
            }
            out += token
        }
        return out
    }

    private class RealParser(val tokens: List<Token>) {
        var at = 0

        fun peek(): Token? = tokens.getOrNull(at)

        fun take(type: String): Token {
            val token = tokens.getOrNull(at)
            if (token == null || token.type != type) {
                throw CalcException("Expected ${if (type == ")") "a closing parenthesis" else type}.")
            }
            at++
            return token
        }

        fun expression(): Double {
            var left = term()
            while (peek()?.type == "+" || peek()?.type == "-") {
                val op = tokens[at++].type
                val right = term()
                left = if (op == "+") left + right else left - right
            }
            return left
        }

        private fun term(): Double {
            var left = unary()
            while (peek()?.type == "*" || peek()?.type == "/" || peek()?.type == "%") {
                val op = tokens[at++].type
                val right = unary()
                left = when (op) {
                    "*" -> left * right
                    "/" -> left / right
                    else -> left % right
                }
            }
            return left
        }

        private fun unary(): Double {
            if (peek()?.type == "+" || peek()?.type == "-") {
                val op = tokens[at++].type
                val inner = unary()
                return if (op == "-") -inner else inner
            }
            return power()
        }

        private fun power(): Double {
            val left = primary()
            if (peek()?.type == "^") {
                at++
                return Math.pow(left, unary())
            }
            return left
        }

        private fun primary(): Double {
            val token = peek() ?: throw CalcException("The answer formula is incomplete.")
            if (token.type == "number") {
                at++
                return token.value
            }
            if (token.type == "ident") {
                at++
                val name = token.text
                if (FUNCTIONS.containsKey(name) && peek()?.type == "(") {
                    take("(")
                    val args = mutableListOf<Double>()
                    if (peek()?.type != ")") {
                        args += expression()
                        while (peek()?.type == ",") {
                            at++
                            args += expression()
                        }
                    }
                    take(")")
                    val spec = FUNCTIONS.getValue(name)
                    if (args.size < spec.min || args.size > spec.max) {
                        val expected = if (spec.min == spec.max) spec.min.toString() else
                            "${spec.min} to ${if (spec.max == Int.MAX_VALUE) "Infinity" else spec.max}"
                        throw CalcException("The function $name takes $expected value(s).")
                    }
                    return spec.fn(args)
                }
                CONSTANTS[name]?.let { return it }
                throw CalcException("Unknown variable \"$name\". Add it under variables.")
            }
            if (token.type == "(") {
                at++
                val inner = expression()
                take(")")
                return inner
            }
            throw CalcException("Unexpected \"${token.type}\" in the formula.")
        }
    }

    // ---- Complex mode, ported from src/complex.js ----

    private fun make(re: Double, im: Double): Complex =
        Complex(if (re.isFinite()) re else Double.NaN, if (im.isFinite()) im else Double.NaN)

    private fun finiteComplex(value: Complex): Boolean = value.re.isFinite() && value.im.isFinite()

    private fun add(a: Complex, b: Complex): Complex = make(a.re + b.re, a.im + b.im)
    private fun sub(a: Complex, b: Complex): Complex = make(a.re - b.re, a.im - b.im)
    private fun neg(a: Complex): Complex = make(-a.re, -a.im)
    private fun mul(a: Complex, b: Complex): Complex = make(
        a.re * b.re - a.im * b.im,
        a.re * b.im + a.im * b.re,
    )

    private fun div(a: Complex, b: Complex): Complex {
        val denominator = b.re * b.re + b.im * b.im
        if (!(denominator > 0) || !denominator.isFinite()) return make(Double.NaN, Double.NaN)
        return make(
            (a.re * b.re + a.im * b.im) / denominator,
            (a.im * b.re - a.re * b.im) / denominator,
        )
    }

    private fun absComplex(a: Complex): Double = hypot(a.re, a.im)
    private fun argComplex(a: Complex): Double = atan2(a.im, a.re)
    private fun conjComplex(a: Complex): Complex = make(a.re, -a.im)

    private fun expComplex(a: Complex): Complex {
        val scale = exp(a.re)
        return make(scale * cos(a.im), scale * sin(a.im))
    }

    private fun logComplex(a: Complex): Complex {
        if (a.re == 0.0 && a.im == 0.0) return make(Double.NEGATIVE_INFINITY, 0.0)
        return make(ln(absComplex(a)), argComplex(a))
    }

    private fun sqrtComplex(a: Complex): Complex {
        val radius = absComplex(a)
        if (!radius.isFinite()) return make(Double.NaN, Double.NaN)
        if (radius == 0.0) return make(0.0, 0.0)
        val real = sqrt(max(0.0, (radius + a.re) / 2))
        val imaginary = sign(if (a.im == 0.0) 1.0 else a.im) * sqrt(max(0.0, (radius - a.re) / 2))
        return make(real, imaginary)
    }

    private fun powComplex(a: Complex, b: Complex): Complex {
        if (a.re == 0.0 && a.im == 0.0) {
            if (b.im == 0.0 && b.re > 0) return make(0.0, 0.0)
            return make(Double.NaN, Double.NaN)
        }
        if (b.im == 0.0 && b.re == floor(b.re) && kotlin.math.abs(b.re) <= 64) {
            var result = make(1.0, 0.0)
            val count = kotlin.math.abs(b.re).toInt()
            repeat(count) { result = mul(result, a) }
            return if (b.re < 0) div(make(1.0, 0.0), result) else result
        }
        return expComplex(mul(b, logComplex(a)))
    }

    private fun sinComplex(a: Complex): Complex =
        make(sin(a.re) * cosh(a.im), cos(a.re) * sinh(a.im))

    private fun cosComplex(a: Complex): Complex =
        make(cos(a.re) * cosh(a.im), -sin(a.re) * sinh(a.im))

    private fun tanComplex(a: Complex): Complex = div(sinComplex(a), cosComplex(a))
    private fun sinhComplex(a: Complex): Complex =
        make(sinh(a.re) * cos(a.im), cosh(a.re) * sin(a.im))
    private fun coshComplex(a: Complex): Complex =
        make(cosh(a.re) * cos(a.im), sinh(a.re) * sin(a.im))
    private fun tanhComplex(a: Complex): Complex = div(sinhComplex(a), coshComplex(a))

    private val COMPLEX_CONSTANTS = mapOf(
        "i" to Complex(0.0, 1.0),
        "pi" to Complex(Math.PI, 0.0),
        "e" to Complex(Math.E, 0.0),
        "tau" to Complex(Math.PI * 2, 0.0),
    )

    private val COMPLEX_FUNCTIONS: Map<String, (Complex) -> Complex> = mapOf(
        "abs" to { z -> make(absComplex(z), 0.0) },
        "arg" to { z -> make(argComplex(z), 0.0) },
        "conj" to { z -> conjComplex(z) },
        "re" to { z -> make(z.re, 0.0) },
        "im" to { z -> make(z.im, 0.0) },
        "sqrt" to { z -> sqrtComplex(z) },
        "exp" to { z -> expComplex(z) },
        "ln" to { z -> logComplex(z) },
        "log" to { z -> logComplex(z) },
        "sin" to { z -> sinComplex(z) },
        "cos" to { z -> cosComplex(z) },
        "tan" to { z -> tanComplex(z) },
        "sinh" to { z -> sinhComplex(z) },
        "cosh" to { z -> coshComplex(z) },
        "tanh" to { z -> tanhComplex(z) },
    )

    private fun tokenizeComplex(source: String): List<Token> {
        val tokens = mutableListOf<Token>()
        var index = 0
        while (index < source.length) {
            val rest = source.substring(index)
            val whitespace = Regex("^\\s+").find(rest)
            if (whitespace != null) {
                index += whitespace.value.length
                continue
            }
            val number = NUMBER.find(rest)
            if (number != null) {
                tokens += Token("number", number.value.toDouble())
                index += number.value.length
                continue
            }
            val ident = Regex("^[A-Za-z_][A-Za-z0-9_]*").find(rest)
            if (ident != null) {
                tokens += Token("ident", text = ident.value)
                index += ident.value.length
                continue
            }
            val ch = source[index]
            if (ch in "+-*/^(),") {
                tokens += Token(ch.toString())
                index++
                continue
            }
            throw CalcException("Unsupported character \"$ch\".")
        }
        tokens += Token("end")
        return tokens
    }

    private class ComplexParser(private val tokens: List<Token>) {
        private var index = 0

        private fun peek(): Token = tokens[index]

        private fun take(type: String): Token {
            val token = tokens[index]
            if (token.type != type) {
                throw CalcException("Expected ${if (type == ")") "a closing parenthesis" else type}.")
            }
            index++
            return token
        }

        private fun startsPrimary(token: Token): Boolean =
            token.type == "number" || token.type == "ident" || token.type == "("

        fun parse(): Complex {
            val value = expression()
            if (peek().type != "end") throw CalcException("That expression has extra characters.")
            return value
        }

        private fun primary(): Complex {
            val token = peek()
            if (token.type == "number") {
                index++
                return make(token.value, 0.0)
            }
            if (token.type == "(") {
                index++
                val inner = expression()
                take(")")
                return inner
            }
            if (token.type == "ident") {
                index++
                val name = token.text
                if (peek().type == "(") {
                    val fn = COMPLEX_FUNCTIONS[name] ?: throw CalcException("Unknown function \"$name\".")
                    index++
                    val argument = expression()
                    take(")")
                    return fn(argument)
                }
                COMPLEX_CONSTANTS[name]?.let { return it }
                throw CalcException("Unknown name \"$name\".")
            }
            throw CalcException("Expected a number, name or opening parenthesis.")
        }

        private fun power(): Complex {
            val base = primary()
            if (peek().type == "^") {
                index++
                return powComplex(base, unary())
            }
            return base
        }

        private fun unary(): Complex {
            if (peek().type == "+") {
                index++
                return unary()
            }
            if (peek().type == "-") {
                index++
                return neg(unary())
            }
            return power()
        }

        private fun term(): Complex {
            var left = unary()
            while (true) {
                val token = peek()
                if (token.type == "*" || token.type == "/") {
                    index++
                    val right = unary()
                    left = if (token.type == "*") mul(left, right) else div(left, right)
                    continue
                }
                if (startsPrimary(token)) {
                    left = mul(left, unary())
                    continue
                }
                break
            }
            return left
        }

        private fun expression(): Complex {
            var left = term()
            while (true) {
                val token = peek()
                if (token.type != "+" && token.type != "-") break
                index++
                val right = term()
                left = if (token.type == "+") add(left, right) else sub(left, right)
            }
            return left
        }
    }

    private fun roundPart(value: Double, digits: Int): Double {
        if (!value.isFinite()) return Double.NaN
        val rounded = BigDecimal(value).round(MathContext(digits, RoundingMode.HALF_UP)).toDouble()
        return if (kotlin.math.abs(rounded) < 1e-12) 0.0 else rounded
    }

    fun formatComplex(value: Complex): String {
        if (!finiteComplex(value)) return "—"
        val re = roundPart(value.re, 10)
        val im = roundPart(value.im, 10)
        if (im == 0.0) return formatSignificant(re, 10)
        val imaginary = if (kotlin.math.abs(im) == 1.0) "i" else "${formatSignificant(kotlin.math.abs(im), 10)}i"
        if (re == 0.0) return if (im < 0) "-$imaginary" else imaginary
        return "${formatSignificant(re, 10)} ${if (im < 0) "-" else "+"} $imaginary"
    }
}
