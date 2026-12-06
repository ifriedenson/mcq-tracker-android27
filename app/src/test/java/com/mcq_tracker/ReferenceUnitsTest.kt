package com.mcq_tracker

import com.mcq_tracker.domain.ReferenceCalculator
import com.mcq_tracker.domain.ReferenceUnits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReferenceUnitsTest {
    @Test
    fun `the unit catalog keeps every plugin category and unit`() {
        assertEquals(10, ReferenceUnits.CATEGORIES.size)
        assertEquals(60, ReferenceUnits.CATEGORIES.sumOf { it.units.size })
        assertEquals("length", ReferenceUnits.CATEGORIES.first().id)
        assertEquals("data", ReferenceUnits.CATEGORIES.last().id)
        assertEquals("Temperature", ReferenceUnits.category("temperature")?.label)
        assertEquals("millimetres (mm)", ReferenceUnits.unit("length", "mm")?.label)
        assertNull(ReferenceUnits.category("nope"))
        assertNull(ReferenceUnits.unit("length", "nope"))
    }

    @Test
    fun `conversion uses the plugin factors`() {
        assertEquals(100.0, ReferenceUnits.convert(1.0, "length", "m", "cm")!!, 1e-12)
        assertEquals(1609.344, ReferenceUnits.convert(1.0, "length", "mi", "m")!!, 1e-12)
        assertEquals(0.45359237, ReferenceUnits.convert(1.0, "mass", "lb", "kg")!!, 1e-12)
        assertEquals(3.785411784, ReferenceUnits.convert(1.0, "volume", "gal", "l")!!, 1e-12)
        assertEquals(101325.0, ReferenceUnits.convert(1.0, "pressure", "atm", "pa")!!, 1e-12)
        assertEquals(1073741824.0, ReferenceUnits.convert(1.0, "data", "gib", "b")!!, 1e-12)
        assertEquals(Math.PI, ReferenceUnits.convert(180.0, "angle", "deg", "rad")!!, 1e-12)
    }

    @Test
    fun `temperature is converted with offsets rather than a factor`() {
        assertEquals(32.0, ReferenceUnits.convert(0.0, "temperature", "c", "f")!!, 1e-12)
        assertEquals(212.0, ReferenceUnits.convert(100.0, "temperature", "c", "f")!!, 1e-12)
        assertEquals(0.0, ReferenceUnits.convert(32.0, "temperature", "f", "c")!!, 1e-12)
        assertEquals(273.15, ReferenceUnits.convert(0.0, "temperature", "c", "k")!!, 1e-12)
        assertEquals(-273.15, ReferenceUnits.convert(0.0, "temperature", "k", "c")!!, 1e-12)
        assertNull(ReferenceUnits.convert(1.0, "temperature", "c", "nope"))
    }

    @Test
    fun `number parsing matches the plugin coercion`() {
        assertEquals(0.0, ReferenceUnits.parseNumber("")!!, 0.0)
        assertEquals(12.5, ReferenceUnits.parseNumber(" 12.5 ")!!, 0.0)
        assertNull(ReferenceUnits.parseNumber("abc"))
        assertNull(ReferenceUnits.convert(null, "length", "m", "cm"))
        assertNull(ReferenceUnits.convert(Double.NaN, "length", "m", "cm"))
    }

    @Test
    fun `result suffixes use the parenthesised symbol`() {
        assertEquals("mm", ReferenceUnits.suffix(ReferenceUnits.unit("length", "mm")!!))
        assertEquals("C", ReferenceUnits.suffix(ReferenceUnits.unit("temperature", "c")!!))
        assertEquals("bar", ReferenceUnits.suffix(ReferenceUnits.unit("pressure", "bar")!!))
        assertEquals("days", ReferenceUnits.suffix(ReferenceUnits.unit("time", "day")!!))
    }

    @Test
    fun `reference number formatting keeps six significant digits`() {
        assertEquals("0", ReferenceUnits.formatNumber(0.0))
        assertEquals("1", ReferenceUnits.formatNumber(1.0))
        assertEquals("0.333333", ReferenceUnits.formatNumber(1.0 / 3))
        assertEquals("0.3", ReferenceUnits.formatNumber(0.30000000000000004))
        assertEquals("0.0001", ReferenceUnits.formatNumber(0.0001))
        assertEquals("1.000000e-5", ReferenceUnits.formatNumber(0.00001))
        assertEquals("1.000000e9", ReferenceUnits.formatNumber(1_000_000_000.0))
        assertEquals("1.234568e9", ReferenceUnits.formatNumber(1_234_567_890.0))
        assertEquals("123457000", ReferenceUnits.formatNumber(123_456_789.0))
        assertEquals("0", ReferenceUnits.formatNumber(-0.0))
        assertEquals("", ReferenceUnits.formatNumber(Double.NaN))
    }
}

class ReferenceCalculatorTest {
    private fun calculate(expression: String) = ReferenceCalculator.evaluate(expression)

    @Test
    fun `precedence and associativity match the plugin parser`() {
        assertEquals("14", calculate("2 + 3 * 4").text)
        assertEquals("20", calculate("(2 + 3) * 4").text)
        assertEquals("512", calculate("2^3^2").text)
        assertEquals("-4", calculate("-2^2").text)
        assertEquals("0.125", calculate("2^-3").text)
        assertEquals("1.5", calculate("1/2*3").text)
        assertEquals("1", calculate("10%3").text)
    }

    @Test
    fun `implicit multiplication and constants match the plugin`() {
        assertEquals("14", calculate("2(3 + 4)").text)
        assertEquals("6.28318530718", calculate("2pi").text)
        assertEquals(Math.E, calculate("e").value!!, 0.0)
        assertEquals(Math.PI, calculate("pi").value!!, 0.0)
    }

    @Test
    fun `trigonometry is in radians because the plugin has no degree mode`() {
        assertEquals("1", calculate("sin(pi/2)").text)
        assertEquals(0.8939966636, calculate("sin(90)").value!!, 1e-9)
        assertEquals(90.0, calculate("asin(1) * 180 / pi").value!!, 1e-10)
    }

    @Test
    fun `function table and arity match the plugin`() {
        assertEquals("8", calculate("sqrt(9) + ln(e) + log(100) + abs(-2)").text)
        assertEquals("2.35", calculate("round(2.345, 2)").text)
        assertEquals("3", calculate("round(2.5)").text)
        assertEquals("1", calculate("min(3, 1, 2)").text)
        assertEquals("3", calculate("max(3, 1, 2)").text)
        assertEquals("1024", calculate("pow(2, 10)").text)
        assertEquals("1", calculate("mod(10, 3)").text)
        assertEquals("2", calculate("trunc(2.9)").text)
        assertEquals("-1", calculate("sign(-0.5)").text)
    }

    @Test
    fun `readable errors match the plugin`() {
        assertEquals("Enter a calculation.", calculate("   ").error)
        assertEquals("The answer formula is incomplete.", calculate("2+").error)
        assertEquals("Expected a closing parenthesis.", calculate("2*(3").error)
        assertEquals("Unknown variable \"x\". Add it under variables.", calculate("x").error)
        assertEquals("The function sqrt takes 1 value(s).", calculate("sqrt(1, 2)").error)
        assertEquals("Unsupported character \"@\" in the formula.", calculate("1@2").error)
        assertEquals("Unexpected extra text after the formula.", calculate("2)3").error)
        assertEquals("The formula did not produce a real number.", calculate("1/0").error)
        assertFalse(calculate("3+4").ok.not())
    }

    @Test
    fun `calculator formatting is the plugin's twelve significant digits`() {
        assertEquals("0.333333333333", calculate("1/3").text)
        assertEquals("0.3", calculate("0.1 + 0.2").text)
        assertEquals("1e-7", ReferenceCalculator.formatValue(1e-7))
        assertEquals("0.000001", ReferenceCalculator.formatValue(1e-6))
        assertEquals("100000000000000000000", ReferenceCalculator.formatValue(1e20))
        assertEquals("1e+21", ReferenceCalculator.formatValue(1e21))
        assertEquals("1234567890120", ReferenceCalculator.formatValue(1_234_567_890_123.0))
        assertEquals("0", ReferenceCalculator.formatValue(-0.0))
    }

    @Test
    fun `keypad tokens append and remove exactly like the plugin`() {
        assertEquals("", ReferenceCalculator.appendToken("", "*"))
        assertEquals("", ReferenceCalculator.appendToken("", "%"))
        assertEquals("2*", ReferenceCalculator.appendToken("2", "*"))
        assertEquals("1", ReferenceCalculator.appendToken("12", "⌫"))
        assertEquals("-2", ReferenceCalculator.appendToken("2", "+/-"))
        assertEquals("2", ReferenceCalculator.appendToken("-2", "+/-"))
        assertEquals("", ReferenceCalculator.appendToken("2+3", "C"))
        assertEquals("sqrt(", ReferenceCalculator.appendToken("", "sqrt("))
    }

    @Test
    fun `complex mode keeps the plugin constants functions and formatting`() {
        assertEquals("-1", ReferenceCalculator.evaluateComplex("i^2").text)
        assertEquals("2", ReferenceCalculator.evaluateComplex("(1 + i) * (1 - i)").text)
        assertEquals("i", ReferenceCalculator.evaluateComplex("sqrt(-1)").text)
        assertEquals("0.5 - 0.5i", ReferenceCalculator.evaluateComplex("1/(1+i)").text)
        assertEquals("-1", ReferenceCalculator.evaluateComplex("e^(i*pi)").text)
        assertEquals("2i", ReferenceCalculator.evaluateComplex("(1+i)^2").text)
        assertEquals("1", ReferenceCalculator.evaluateComplex("abs(e^(i*pi))").text)
        assertEquals("14", ReferenceCalculator.evaluateComplex("2(3+4)").text)
        assertEquals("Unknown name \"z\".", ReferenceCalculator.evaluateComplex("z").error)
        assertEquals("Unknown function \"foo\".", ReferenceCalculator.evaluateComplex("foo(1)").error)
        assertEquals("Unsupported character \"@\".", ReferenceCalculator.evaluateComplex("i@2").error)
        assertEquals("Enter a calculation.", ReferenceCalculator.evaluateComplex("").error)
    }
}
