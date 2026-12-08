package com.mcq_tracker.domain

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.cosh
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.ln1p
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Port of `src/graph-complex.js` and the complex parser it uses from
 * `src/complex.js`. Pure Kotlin: no Android, Compose, DOM or network.
 */
object ReferenceGraphComplex {
    const val MAX_PIXELS = 160000

    data class Complex(val re: Double, val im: Double)

    data class Image(
        val width: Int,
        val height: Int,
        /** Row-major RGBA bytes, exactly like the plugin's Uint8ClampedArray. */
        val pixels: ByteArray,
        val expression: String,
        val finite: Int,
        val summary: String,
    )

    private class ComplexException(message: String) : Exception(message)

    private data class Token(val type: String, val value: Double = 0.0, val text: String = "")

    private const val EPSILON = 1e-12
    private val NUMBER = Regex("^(?:\\d+(?:\\.\\d*)?|\\.\\d+)(?:[eE][+-]?\\d+)?")
    private val IDENT = Regex("^[A-Za-z_][A-Za-z0-9_]*")

    private val CONSTANTS: Map<String, Complex> = mapOf(
        "i" to Complex(0.0, 1.0),
        "pi" to Complex(PI, 0.0),
        "e" to Complex(Math.E, 0.0),
        "tau" to Complex(PI * 2, 0.0),
    )

    private fun make(re: Double, im: Double): Complex =
        Complex(if (re.isFinite()) re else Double.NaN, if (im.isFinite()) im else Double.NaN)

    private fun from(value: Complex): Complex = make(value.re, value.im)

    private fun finite(value: Complex): Boolean = value.re.isFinite() && value.im.isFinite()

    private fun add(a: Complex, b: Complex): Complex = make(a.re + b.re, a.im + b.im)

    private fun sub(a: Complex, b: Complex): Complex = make(a.re - b.re, a.im - b.im)

    private fun neg(a: Complex): Complex = make(-a.re, -a.im)

    private fun mul(a: Complex, b: Complex): Complex =
        make(a.re * b.re - a.im * b.im, a.re * b.im + a.im * b.re)

    private fun div(a: Complex, b: Complex): Complex {
        val denominator = b.re * b.re + b.im * b.im
        if (!(denominator > 0) || !denominator.isFinite()) return make(Double.NaN, Double.NaN)
        return make(
            (a.re * b.re + a.im * b.im) / denominator,
            (a.im * b.re - a.re * b.im) / denominator,
        )
    }

    private fun abs(value: Complex): Double = hypot(value.re, value.im)

    private fun arg(value: Complex): Double = atan2(value.im, value.re)

    private fun conj(value: Complex): Complex = make(value.re, -value.im)

    private fun exp(value: Complex): Complex {
        val scale = exp(value.re)
        return make(scale * cos(value.im), scale * sin(value.im))
    }

    private fun log(value: Complex): Complex {
        if (value.re == 0.0 && value.im == 0.0) return make(Double.NEGATIVE_INFINITY, 0.0)
        return make(ln(abs(value)), arg(value))
    }

    /** Principal square root. */
    private fun sqrt(value: Complex): Complex {
        val radius = abs(value)
        if (!radius.isFinite()) return make(Double.NaN, Double.NaN)
        if (radius == 0.0) return make(0.0, 0.0)
        val real = sqrt(max(0.0, (radius + value.re) / 2))
        val imaginary = sign(if (value.im == 0.0) 1.0 else value.im) *
            sqrt(max(0.0, (radius - value.re) / 2))
        return make(real, imaginary)
    }

    private fun pow(base: Complex, exponent: Complex): Complex {
        if (base.re == 0.0 && base.im == 0.0) {
            if (exponent.im == 0.0 && exponent.re > 0) return make(0.0, 0.0)
            return make(Double.NaN, Double.NaN)
        }
        if (exponent.im == 0.0 && exponent.re == Math.floor(exponent.re) && abs(exponent.re) <= 64) {
            var result = Complex(1.0, 0.0)
            val count = abs(exponent.re).toInt()
            repeat(count) { result = mul(result, base) }
            return if (exponent.re < 0) div(Complex(1.0, 0.0), result) else result
        }
        return exp(mul(exponent, log(base)))
    }

    private fun sin(value: Complex): Complex =
        make(sin(value.re) * cosh(value.im), cos(value.re) * sinh(value.im))

    private fun cos(value: Complex): Complex =
        make(cos(value.re) * cosh(value.im), -sin(value.re) * sinh(value.im))

    private fun tan(value: Complex): Complex = div(sin(value), cos(value))

    private fun sinh(value: Complex): Complex =
        make(sinh(value.re) * cos(value.im), cosh(value.re) * sin(value.im))

    private fun cosh(value: Complex): Complex =
        make(cosh(value.re) * cos(value.im), sinh(value.re) * sin(value.im))

    private fun tanh(value: Complex): Complex = div(sinh(value), cosh(value))

    private val FUNCTIONS: Map<String, (Complex) -> Complex> = mapOf(
        "abs" to { value -> make(abs(value), 0.0) },
        "arg" to { value -> make(arg(value), 0.0) },
        "conj" to { value -> conj(value) },
        "re" to { value -> make(value.re, 0.0) },
        "im" to { value -> make(value.im, 0.0) },
        "sqrt" to { value -> sqrt(value) },
        "exp" to { value -> exp(value) },
        "ln" to { value -> log(value) },
        "log" to { value -> log(value) },
        "sin" to { value -> sin(value) },
        "cos" to { value -> cos(value) },
        "tan" to { value -> tan(value) },
        "sinh" to { value -> sinh(value) },
        "cosh" to { value -> cosh(value) },
        "tanh" to { value -> tanh(value) },
    )

    private fun tokenize(source: String): List<Token> {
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
            val ident = IDENT.find(rest)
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
            throw ComplexException("Unsupported character \"$ch\".")
        }
        tokens += Token("end")
        return tokens
    }

    private class Parser(private val tokens: List<Token>, private val variables: Set<String>) {
        private var index = 0

        private fun peek(): Token = tokens[index]

        private fun take(type: String): Token {
            val token = tokens[index]
            if (token.type != type) {
                throw ComplexException("Expected ${if (type == ")") "a closing parenthesis" else type}.")
            }
            index++
            return token
        }

        private fun startsPrimary(token: Token): Boolean =
            token.type == "number" || token.type == "ident" || token.type == "("

        fun parse(): (Map<String, Complex>) -> Complex {
            val expression = expression()
            if (peek().type != "end") throw ComplexException("That expression has extra characters.")
            return expression
        }

        private fun primary(): (Map<String, Complex>) -> Complex {
            val token = peek()
            if (token.type == "number") {
                index++
                val number = token.value
                return { _ -> make(number, 0.0) }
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
                    val fn = FUNCTIONS[name] ?: throw ComplexException("Unknown function \"$name\".")
                    index++
                    val argument = expression()
                    take(")")
                    return { scope -> fn(argument(scope)) }
                }
                CONSTANTS[name]?.let { constant -> return { _ -> constant } }
                if (name in variables) {
                    return { scope -> from(scope[name] ?: Complex(0.0, 0.0)) }
                }
                throw ComplexException("Unknown name \"$name\".")
            }
            throw ComplexException("Expected a number, name or opening parenthesis.")
        }

        private fun power(): (Map<String, Complex>) -> Complex {
            var base = primary()
            if (peek().type == "^") {
                index++
                val exponent = unary()
                val previous = base
                base = { scope -> pow(previous(scope), exponent(scope)) }
            }
            return base
        }

        private fun unary(): (Map<String, Complex>) -> Complex {
            val token = peek()
            if (token.type == "+") {
                index++
                return unary()
            }
            if (token.type == "-") {
                index++
                val value = unary()
                return { scope -> neg(value(scope)) }
            }
            return power()
        }

        private fun term(): (Map<String, Complex>) -> Complex {
            var left = unary()
            while (true) {
                val token = peek()
                if (token.type == "*" || token.type == "/") {
                    index++
                    val right = unary()
                    val previous = left
                    left = if (token.type == "*") { scope -> mul(previous(scope), right(scope)) }
                    else { scope -> div(previous(scope), right(scope)) }
                    continue
                }
                if (startsPrimary(token)) {
                    val right = unary()
                    val previous = left
                    left = { scope -> mul(previous(scope), right(scope)) }
                    continue
                }
                break
            }
            return left
        }

        private fun expression(): (Map<String, Complex>) -> Complex {
            var left = term()
            while (true) {
                val token = peek()
                if (token.type != "+" && token.type != "-") break
                index++
                val right = term()
                val previous = left
                left = if (token.type == "+") { scope -> add(previous(scope), right(scope)) }
                else { scope -> sub(previous(scope), right(scope)) }
            }
            return left
        }
    }

    /** Compile a complex expression in the plugin's restricted grammar. */
    fun compile(expression: String, variables: Set<String> = setOf("z", "x", "y")): (Map<String, Complex>) -> Complex {
        val parser = Parser(tokenize(expression), variables)
        return parser.parse()
    }

    private fun hslToRgb(hue: Double, saturation: Double, lightness: Double): IntArray {
        val h = ((hue % 1.0) + 1.0) % 1.0
        val s = min(1.0, max(0.0, saturation))
        val l = min(1.0, max(0.0, lightness))
        val chroma = (1 - abs(2 * l - 1)) * s
        val sector = h * 6
        val x = chroma * (1 - abs((sector % 2) - 1))
        var r = 0.0
        var g = 0.0
        var b = 0.0
        when {
            sector < 1 -> { r = chroma; g = x; b = 0.0 }
            sector < 2 -> { r = x; g = chroma; b = 0.0 }
            sector < 3 -> { r = 0.0; g = chroma; b = x }
            sector < 4 -> { r = 0.0; g = x; b = chroma }
            sector < 5 -> { r = x; g = 0.0; b = chroma }
            else -> { r = chroma; g = 0.0; b = x }
        }
        val m = l - chroma / 2
        return intArrayOf(
            Math.round((r + m) * 255).toInt(),
            Math.round((g + m) * 255).toInt(),
            Math.round((b + m) * 255).toInt(),
            255,
        )
    }

    fun hslToRgbExposed(hue: Double, saturation: Double, lightness: Double): IntArray =
        hslToRgb(hue, saturation, lightness)

    /** One complex value as RGBA; non-finite values are fully transparent. */
    fun colorForValue(value: Complex): IntArray {
        val z = from(value)
        if (!finite(z) || !abs(z).isFinite()) return intArrayOf(0, 0, 0, 0)
        val hue = arg(z) / (PI * 2)
        val magnitude = abs(z)
        val lightness = 0.48 + 0.30 * tanh(ln1p(magnitude) / 3)
        return hslToRgb(hue, 0.72, lightness)
    }

    /**
     * Render `f(z)` over the window. Width and height are clamped exactly like
     * the plugin, then their product is checked against MAX_PIXELS.
     */
    fun renderDomain(
        expression: String,
        xMin: Double,
        xMax: Double,
        yMin: Double,
        yMax: Double,
        width: Int = 320,
        height: Int = 160,
    ): Image {
        val text = expression.trim()
        if (text.isEmpty()) throw ComplexException("Enter a complex expression in z.")
        if (!listOf(xMin, xMax, yMin, yMax).all { it.isFinite() } || !(xMax > xMin) || !(yMax > yMin)) {
            throw ComplexException("The complex graph window must have finite, increasing bounds.")
        }
        val w = max(16, min(640, if (width == 0) 320 else width))
        val h = max(16, min(400, if (height == 0) 160 else height))
        if (w * h > MAX_PIXELS) {
            throw ComplexException("That complex image is too large; the limit is $MAX_PIXELS pixels.")
        }
        val fn = compile(text, setOf("z", "x", "y"))
        val pixels = ByteArray(w * h * 4)
        val xSpan = xMax - xMin
        val ySpan = yMax - yMin
        var finiteCount = 0
        for (row in 0 until h) {
            val imaginary = yMax - ((row + 0.5) / h) * ySpan
            for (column in 0 until w) {
                val real = xMin + ((column + 0.5) / w) * xSpan
                val value = try {
                    fn(
                        mapOf(
                            "z" to make(real, imaginary),
                            "x" to make(real, 0.0),
                            "y" to make(imaginary, 0.0),
                        )
                    )
                } catch (e: Exception) {
                    make(Double.NaN, Double.NaN)
                }
                val color = colorForValue(value)
                if (color[3] != 0) finiteCount++
                val offset = (row * w + column) * 4
                pixels[offset] = color[0].toByte()
                pixels[offset + 1] = color[1].toByte()
                pixels[offset + 2] = color[2].toByte()
                pixels[offset + 3] = color[3].toByte()
            }
        }
        return Image(
            width = w,
            height = h,
            pixels = pixels,
            expression = text,
            finite = finiteCount,
            summary = "Complex domain coloring of $text over x from $xMin to $xMax, y from $yMin to $yMax " +
                "with $w by $h samples; hue is argument and lightness is magnitude.",
        )
    }

    private fun roundPart(value: Double, digits: Int): String {
        if (!value.isFinite()) return "—"
        val rounded = if (digits > 0) {
            java.math.BigDecimal(value).round(java.math.MathContext(digits, java.math.RoundingMode.HALF_UP)).toDouble()
        } else value
        return if (abs(rounded) < EPSILON) "0" else rounded.toString()
    }

    /** Formatting helper kept for tests and the future graph UI. */
    fun format(value: Complex, digits: Int = 10): String {
        val z = from(value)
        if (!finite(z)) return "—"
        val re = roundPart(z.re, digits)
        val im = roundPart(z.im, digits)
        if (im == "0") return re
        val imaginary = if (abs(z.im) == 1.0) "i" else "${roundPart(abs(z.im), digits)}i"
        if (re == "0") return if (z.im < 0) "-$imaginary" else imaginary
        return "$re ${if (z.im < 0) "-" else "+"} $imaginary"
    }
}
