package com.mcq_tracker.domain

/**
 * Port of `src/polynomial.js`.
 *
 * This is deliberately not a computer-algebra system. It accepts one variable
 * (`x`), numbers, parentheses, `+ - * /` and non-negative whole powers, expands
 * the expression into coefficients and compares those coefficients. Division
 * is allowed only by a constant, so `x/x`, `1/x` and other domain-changing
 * expressions are refused instead of being simplified. No expression is
 * evaluated and no sampling is used.
 */
object ExpressionEquivalence {
    const val MAX_DEGREE = 12
    const val MAX_TERMS = 200
    const val EPSILON = 1e-9

    private val SUPERSCRIPT = mapOf(
        '⁰' to "0", '¹' to "1", '²' to "2", '³' to "3", '⁴' to "4",
        '⁵' to "5", '⁶' to "6", '⁷' to "7", '⁸' to "8", '⁹' to "9",
        '⁻' to "-", '⁺' to "+"
    )
    private val NUMBER = Regex("^(?:\\d+(?:\\.\\d*)?|\\.\\d+)(?:[eE][+-]?\\d+)?")
    private val SUPERSCRIPT_RUN = Regex("[⁰¹²³⁴⁵⁶⁷⁸⁹⁻⁺]+")

    private sealed class Token {
        data class Num(val value: Double) : Token()
        object Var : Token()
        data class Op(val type: Char) : Token()
    }

    private class ExpressionError(message: String) : Exception(message)

    /** The plugin's exact normalisation, including superscripts and LaTeX wrappers. */
    fun normalize(text: String): String = text
        .replace(SUPERSCRIPT_RUN) { match ->
            "^" + match.value.toCharArray().joinToString("") { SUPERSCRIPT[it]?.toString() ?: it.toString() }
        }
        .replace(Regex("[−–—]"), "-")
        .replace(Regex("[×✕✖·⋅]"), "*")
        .replace("÷", "/")
        .replace("**", "^")
        .replace(Regex("\\$|\\\\left|\\\\right"), "")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun tokenize(text: String): List<Token> {
        val src = normalize(text)
        if (src.isEmpty()) throw ExpressionError("The expression is empty.")
        val out = ArrayList<Token>()
        var i = 0
        while (i < src.length) {
            val ch = src[i]
            if (ch == ' ') {
                i++
                continue
            }
            if (ch.isDigit() || ch == '.') {
                val match = NUMBER.find(src.substring(i))
                    ?: throw ExpressionError("Bad number near \"${src.substring(i, minOf(i + 12, src.length))}\".")
                val value = match.value.toDoubleOrNull()
                if (value == null || !value.isFinite()) {
                    throw ExpressionError("The expression contains a number that is too large.")
                }
                out.add(Token.Num(value))
                i += match.value.length
                continue
            }
            if (ch == 'x' || ch == 'X') {
                out.add(Token.Var)
                i++
                continue
            }
            if ("+-*/^()".contains(ch)) {
                out.add(Token.Op(ch))
                i++
                continue
            }
            throw ExpressionError("Unsupported character \"$ch\" in the expression.")
        }
        return insertImplicitMultiplication(out)
    }

    private fun endsValue(token: Token?): Boolean =
        token is Token.Num || token === Token.Var || (token is Token.Op && token.type == ')')

    private fun startsValue(token: Token?): Boolean =
        token is Token.Num || token === Token.Var || (token is Token.Op && token.type == '(')

    private fun insertImplicitMultiplication(tokens: List<Token>): List<Token> {
        val out = ArrayList<Token>()
        for (token in tokens) {
            if (endsValue(out.lastOrNull()) && startsValue(token)) out.add(Token.Op('*'))
            out.add(token)
        }
        return out
    }

    /**
     * Coefficients keyed by exponent: `3x² - 2` becomes `{2: 3, 0: -2}`. Terms
     * whose coefficient rounds to zero are removed, as in the plugin.
     */
    private fun polynomial(terms: Iterable<Pair<Int, Double>> = emptyList()): MutableMap<Int, Double> {
        val map = LinkedHashMap<Int, Double>()
        for ((rawExponent, rawCoefficient) in terms) {
            val exponent = rawExponent
            val coefficient = rawCoefficient
            if (exponent < 0 || exponent > MAX_DEGREE) {
                throw ExpressionError("The expression uses a power outside the supported 0-12 range.")
            }
            if (!coefficient.isFinite()) {
                throw ExpressionError("The expression contains a coefficient that is not finite.")
            }
            val next = (map[exponent] ?: 0.0) + coefficient
            if (kotlin.math.abs(next) > EPSILON) map[exponent] = next else map.remove(exponent)
        }
        if (map.size > MAX_TERMS) throw ExpressionError("The expression has too many terms.")
        return map
    }

    private fun constant(value: Double): MutableMap<Int, Double> = polynomial(listOf(0 to value))

    private fun variable(): MutableMap<Int, Double> = polynomial(listOf(1 to 1.0))

    private fun add(
        a: Map<Int, Double>,
        b: Map<Int, Double>,
        sign: Double
    ): MutableMap<Int, Double> {
        val out = LinkedHashMap(a)
        for ((exponent, coefficient) in b) {
            val next = (out[exponent] ?: 0.0) + sign * coefficient
            if (kotlin.math.abs(next) > EPSILON) out[exponent] = next else out.remove(exponent)
        }
        return polynomial(out.entries.map { it.key to it.value })
    }

    private fun multiply(a: Map<Int, Double>, b: Map<Int, Double>): MutableMap<Int, Double> {
        val out = LinkedHashMap<Int, Double>()
        for ((ea, ca) in a) {
            for ((eb, cb) in b) {
                val exponent = ea + eb
                if (exponent > MAX_DEGREE) {
                    throw ExpressionError("The expanded expression is above degree $MAX_DEGREE.")
                }
                val next = (out[exponent] ?: 0.0) + ca * cb
                if (kotlin.math.abs(next) > EPSILON) out[exponent] = next else out.remove(exponent)
            }
            if (out.size > MAX_TERMS) {
                throw ExpressionError("The expanded expression has too many terms.")
            }
        }
        return polynomial(out.entries.map { it.key to it.value })
    }

    private fun divideByConstant(
        a: Map<Int, Double>,
        b: Map<Int, Double>
    ): MutableMap<Int, Double> {
        if (b.size != 1 || !b.containsKey(0)) {
            throw ExpressionError("Division by an expression containing x is not supported.")
        }
        val divisor = b[0] ?: 0.0
        if (divisor == 0.0) throw ExpressionError("Division by zero is not supported.")
        return polynomial(a.entries.map { it.key to it.value / divisor })
    }

    private fun power(base: Map<Int, Double>, exponent: Map<Int, Double>): MutableMap<Int, Double> {
        if (exponent.size != 1 || !exponent.containsKey(0)) {
            throw ExpressionError("The exponent must be a constant whole number.")
        }
        val n = exponent[0] ?: 0.0
        if (n % 1.0 != 0.0 || n < 0) {
            throw ExpressionError("The exponent must be a non-negative whole number.")
        }
        if (n > MAX_DEGREE) {
            throw ExpressionError("The exponent must be between 0 and $MAX_DEGREE.")
        }
        var result = constant(1.0)
        var i = 0
        while (i < n.toInt()) {
            result = multiply(result, base)
            i++
        }
        return result
    }

    private class Parser(private val tokens: List<Token>) {
        private var at = 0

        private fun peek(): Token? = tokens.getOrNull(at)

        fun parse(): Map<Int, Double> {
            val result = expression()
            if (at != tokens.size) {
                throw ExpressionError("Unexpected extra text after the expression.")
            }
            return result
        }

        private fun expression(): MutableMap<Int, Double> {
            var left = term()
            while (true) {
                val token = peek()
                if (token !is Token.Op || (token.type != '+' && token.type != '-')) break
                val op = (tokens[at++] as Token.Op).type
                left = add(left, term(), if (op == '+') 1.0 else -1.0)
            }
            return left
        }

        private fun term(): MutableMap<Int, Double> {
            var left = unary()
            while (true) {
                val token = peek()
                if (token !is Token.Op || (token.type != '*' && token.type != '/')) break
                val op = (tokens[at++] as Token.Op).type
                val right = unary()
                left = if (op == '*') multiply(left, right) else divideByConstant(left, right)
            }
            return left
        }

        private fun unary(): MutableMap<Int, Double> {
            val token = peek()
            if (token is Token.Op && (token.type == '+' || token.type == '-')) {
                val op = (tokens[at++] as Token.Op).type
                val inner = unary()
                return if (op == '-') add(polynomial(), inner, -1.0) else inner
            }
            return powerExpr()
        }

        private fun powerExpr(): MutableMap<Int, Double> {
            val left = primary()
            val token = peek()
            if (token is Token.Op && token.type == '^') {
                at++
                return power(left, unary())
            }
            return left
        }

        private fun primary(): MutableMap<Int, Double> {
            val token = peek() ?: throw ExpressionError("The expression is incomplete.")
            if (token is Token.Num) {
                at++
                return constant(token.value)
            }
            if (token === Token.Var) {
                at++
                return variable()
            }
            if (token is Token.Op && token.type == '(') {
                at++
                val inner = expression()
                val close = peek()
                if (close !is Token.Op || close.type != ')') {
                    throw ExpressionError("A closing parenthesis is missing.")
                }
                at++
                return inner
            }
            val label = when (token) {
                is Token.Op -> token.type.toString()
                else -> "expression"
            }
            throw ExpressionError("Unexpected \"$label\" in the expression.")
        }
    }

    private fun parse(text: String): Map<Int, Double> = Parser(tokenize(text)).parse()

    /**
     * The plugin's comparison: both sides must name `x`, both must parse under
     * its conservative rules, the expanded degree must be at least one, and
     * every coefficient must agree within the relative epsilon. Anything the
     * parser cannot decide is refused, never guessed.
     */
    fun equivalent(a: String, b: String): Boolean {
        val left = normalize(a)
        val right = normalize(b)
        if (left.isEmpty() || right.isEmpty()) return false
        if (!left.contains('x') && !left.contains('X')) return false
        if (!right.contains('x') && !right.contains('X')) return false
        val first: Map<Int, Double>
        val second: Map<Int, Double>
        try {
            first = parse(left)
            second = parse(right)
        } catch (_: ExpressionError) {
            return false
        } catch (_: RuntimeException) {
            return false
        }
        var degree = 0
        for (exponent in first.keys + second.keys) degree = maxOf(degree, exponent)
        if (degree < 1) return false
        for (exponent in 0..degree) {
            val x = first[exponent] ?: 0.0
            val y = second[exponent] ?: 0.0
            val scale = maxOf(1.0, kotlin.math.abs(x), kotlin.math.abs(y))
            if (kotlin.math.abs(x - y) > EPSILON * scale) return false
        }
        return true
    }
}
