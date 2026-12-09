package com.mcq_tracker.domain

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.max

/** Port of `src/matrix.js`: pure local matrix arithmetic with the plugin's errors. */
object ReferenceMatrix {
    const val MAX_SIZE = 8
    const val UI_MAX_SIZE = 6
    const val TOLERANCE = 1e-10

    data class Dimensions(val rows: Int, val columns: Int)
    data class Rref(val matrix: List<List<Double>>, val pivots: List<Int>, val rank: Int)

    private fun refuse(message: String): Nothing = throw IllegalArgumentException(message)

    /** Maps one of the plugin's error sentences to a stable code for the UI. */
    fun codeFor(message: String): String = when {
        message.contains("at least one row") -> "rows"
        message.contains("at most") && message.contains("rows") -> "row_max"
        message.contains("at most") && message.contains("columns") -> "column_max"
        message.contains("finite number") -> "finite"
        message.contains("same number of columns") -> "width"
        else -> ""
    }

    fun grid(value: List<List<Double>>, label: String = "Matrix"): List<List<Double>> {
        if (value.isEmpty()) refuse("$label must have at least one row.")
        if (value.size > MAX_SIZE) refuse("$label can have at most $MAX_SIZE rows.")
        val rows = value.mapIndexed { index, row ->
            if (row.isEmpty()) refuse("$label row ${index + 1} must have at least one value.")
            if (row.size > MAX_SIZE) refuse("$label can have at most $MAX_SIZE columns.")
            row.mapIndexed { column, cell ->
                if (!cell.isFinite()) refuse("$label row ${index + 1}, column ${column + 1} must be a finite number.")
                if (cell == 0.0) 0.0 else cell
            }
        }
        val width = rows.first().size
        if (rows.any { it.size != width }) refuse("$label rows must all have the same number of columns.")
        return rows
    }

    /** Parses editable cells with the plugin's blank/non-numeric messages. */
    fun gridFromStrings(value: List<List<String>>, label: String = "Matrix"): List<List<Double>> {
        if (value.isEmpty()) refuse("$label must have at least one row.")
        if (value.size > MAX_SIZE) refuse("$label can have at most $MAX_SIZE rows.")
        val rows = value.mapIndexed { index, row ->
            if (row.isEmpty()) refuse("$label row ${index + 1} must have at least one value.")
            if (row.size > MAX_SIZE) refuse("$label can have at most $MAX_SIZE columns.")
            row.mapIndexed { column, cell ->
                val number = cell.trim().toDoubleOrNull()
                if (cell.isBlank() || number == null || !number.isFinite()) {
                    refuse("$label row ${index + 1}, column ${column + 1} must be a finite number.")
                }
                if (number == 0.0) 0.0 else number
            }
        }
        val width = rows.first().size
        if (rows.any { it.size != width }) refuse("$label rows must all have the same number of columns.")
        return rows
    }

    fun dimensions(matrix: List<List<Double>>, label: String = "Matrix"): Dimensions {
        val rows = grid(matrix, label)
        return Dimensions(rows.size, rows.first().size)
    }

    private fun sameSize(a: List<List<Double>>, b: List<List<Double>>): Boolean =
        a.size == b.size && a.first().size == b.first().size

    fun clone(matrix: List<List<Double>>): List<List<Double>> = matrix.map { it.toList() }

    fun zero(rows: Int, columns: Int): List<List<Double>> =
        List(rows) { List(columns) { 0.0 } }

    fun identity(size: Int): List<List<Double>> {
        if (size < 1 || size > MAX_SIZE) refuse("Identity size must be a whole number from 1 to $MAX_SIZE.")
        return List(size) { row -> List(size) { column -> if (row == column) 1.0 else 0.0 } }
    }

    fun add(a: List<List<Double>>, b: List<List<Double>>): List<List<Double>> {
        val left = grid(a, "Matrix A")
        val right = grid(b, "Matrix B")
        if (!sameSize(left, right)) refuse("Matrix addition needs the same number of rows and columns.")
        return left.mapIndexed { r, row -> row.mapIndexed { c, value -> value + right[r][c] } }
    }

    fun subtract(a: List<List<Double>>, b: List<List<Double>>): List<List<Double>> {
        val left = grid(a, "Matrix A")
        val right = grid(b, "Matrix B")
        if (!sameSize(left, right)) refuse("Matrix subtraction needs the same number of rows and columns.")
        return left.mapIndexed { r, row -> row.mapIndexed { c, value -> value - right[r][c] } }
    }

    fun scalarMultiply(matrix: List<List<Double>>, scalar: Double): List<List<Double>> {
        val source = grid(matrix, "Matrix")
        if (!scalar.isFinite()) refuse("The scalar must be a finite number.")
        return source.map { row -> row.map { it * scalar } }
    }

    fun multiply(a: List<List<Double>>, b: List<List<Double>>): List<List<Double>> {
        val left = grid(a, "Matrix A")
        val right = grid(b, "Matrix B")
        if (left.first().size != right.size) {
            refuse("Matrix multiplication needs the columns in A to equal the rows in B.")
        }
        val result = zero(left.size, right.first().size).toMutableList()
        for (r in left.indices) {
            for (c in right.first().indices) {
                var sum = 0.0
                for (k in right.indices) sum += left[r][k] * right[k][c]
                result[r] = result[r].toMutableList().also { it[c] = sum }
            }
        }
        return result
    }

    fun transpose(matrix: List<List<Double>>): List<List<Double>> {
        val source = grid(matrix, "Matrix")
        return source.first().indices.map { column -> source.map { it[column] } }
    }

    private fun pivotScale(matrix: List<List<Double>>): Double {
        var largest = 0.0
        for (row in matrix) for (value in row) largest = max(largest, abs(value))
        return if (largest > 0) largest else 1.0
    }

    fun determinant(matrix: List<List<Double>>, tolerance: Double = TOLERANCE): Double {
        val source = clone(grid(matrix, "Matrix")).toMutableList()
        if (source.size != source.first().size) refuse("A determinant needs a square matrix.")
        val scale = pivotScale(source)
        var result = 1.0
        for (column in source.indices) {
            var pivot = column
            for (row in column + 1 until source.size) {
                if (abs(source[row][column]) > abs(source[pivot][column])) pivot = row
            }
            if (abs(source[pivot][column]) <= tolerance * scale) return 0.0
            if (pivot != column) {
                val swap = source[pivot]
                source[pivot] = source[column]
                source[column] = swap
                result = -result
            }
            val divisor = source[column][column]
            result *= divisor
            for (row in column + 1 until source.size) {
                val factor = source[row][column] / divisor
                for (c in column + 1 until source.size) {
                    source[row] = source[row].toMutableList().also { it[c] -= factor * source[column][c] }
                }
            }
        }
        return if (result == 0.0) 0.0 else result
    }

    fun rref(matrix: List<List<Double>>, tolerance: Double = TOLERANCE): Rref {
        val source = clone(grid(matrix, "Matrix")).map { it.toMutableList() }.toMutableList()
        val scale = pivotScale(source)
        val pivots = mutableListOf<Int>()
        var row = 0
        var column = 0
        while (column < source.first().size && row < source.size) {
            var pivot = row
            for (candidate in row + 1 until source.size) {
                if (abs(source[candidate][column]) > abs(source[pivot][column])) pivot = candidate
            }
            if (abs(source[pivot][column]) <= tolerance * scale) {
                column++
                continue
            }
            if (pivot != row) {
                val swap = source[pivot]
                source[pivot] = source[row]
                source[row] = swap
            }
            val divisor = source[row][column]
            for (c in source.first().indices) source[row][c] /= divisor
            for (other in source.indices) {
                if (other == row) continue
                val factor = source[other][column]
                if (abs(factor) <= tolerance * scale) continue
                for (c in source.first().indices) source[other][c] -= factor * source[row][c]
            }
            pivots += column
            row++
            column++
        }
        for (current in source) {
            for (c in current.indices) {
                if (abs(current[c]) <= tolerance * scale) current[c] = 0.0
            }
        }
        return Rref(source.map { it.toList() }, pivots.toList(), pivots.size)
    }

    fun inverse(matrix: List<List<Double>>, tolerance: Double = TOLERANCE): List<List<Double>> {
        val source = grid(matrix, "Matrix")
        if (source.size != source.first().size) refuse("An inverse needs a square matrix.")
        val size = source.size
        if (rref(source, tolerance).rank < size) refuse("Matrix is singular; it has no inverse.")
        val augmented = source.mapIndexed { index, row -> row + identity(size)[index] }
        val reduced = rref(augmented, tolerance)
        return reduced.matrix.map { it.subList(size, it.size).toList() }
    }

    fun solve(a: List<List<Double>>, b: List<List<Double>>, tolerance: Double = TOLERANCE): List<Double> {
        val left = grid(a, "Matrix A")
        val right = grid(b, "Vector b")
        if (left.size != left.first().size) refuse("Solving A x = b needs a square matrix A.")
        if (right.size != left.size || right.first().size != 1) {
            refuse("Vector b must have one value for each row of A.")
        }
        val augmented = left.mapIndexed { index, row -> row + right[index][0] }
        val reduced = rref(augmented, tolerance)
        val size = left.size
        for (row in reduced.matrix) {
            if (row.subList(0, size).all { it == 0.0 } && row[size] != 0.0) {
                refuse("This system has no solution.")
            }
        }
        if (reduced.pivots.size < size) refuse("This system has infinitely many solutions.")
        val solution = MutableList(size) { 0.0 }
        reduced.pivots.forEachIndexed { row, column -> solution[column] = reduced.matrix[row][size] }
        return solution
    }

    fun rank(matrix: List<List<Double>>, tolerance: Double = TOLERANCE): Int = rref(matrix, tolerance).rank

    fun formatNumber(value: Double): String {
        if (!value.isFinite()) return "—"
        val cleaned = if (abs(value) < 1e-10) 0.0 else {
            BigDecimal(value).round(MathContext(10, RoundingMode.HALF_UP)).toDouble()
        }
        if (cleaned == 0.0) return "0"
        val rounded = BigDecimal(cleaned).round(MathContext(10, RoundingMode.HALF_UP)).stripTrailingZeros()
        return if (abs(cleaned) >= 1e21 || abs(cleaned) < 1e-6) {
            rounded.toString().replace("E", "e")
        } else {
            rounded.toPlainString()
        }
    }

    fun formatMatrix(matrix: List<List<Double>>): String =
        grid(matrix, "Matrix").joinToString("\n") { row -> "[ ${row.joinToString("  ") { formatNumber(it) }} ]" }

    fun normalizeGrid(value: List<List<String>>?, rows: Int, columns: Int): List<List<String>> {
        val rowCount = rows.coerceIn(1, UI_MAX_SIZE)
        val columnCount = columns.coerceIn(1, UI_MAX_SIZE)
        val source = value ?: emptyList()
        return List(rowCount) { r ->
            List(columnCount) { c -> source.getOrNull(r)?.getOrNull(c).orEmpty() }
        }
    }

    data class State(val a: List<List<String>>, val b: List<List<String>>)

    fun normalizeState(a: List<List<String>>?, b: List<List<String>>?): State {
        val aRows = if (!a.isNullOrEmpty()) a.size else 2
        val aColumns = a?.firstOrNull()?.size?.takeIf { it > 0 } ?: 2
        val bRows = if (!b.isNullOrEmpty()) b.size else 2
        val bColumns = b?.firstOrNull()?.size?.takeIf { it > 0 } ?: 2
        return State(normalizeGrid(a, aRows, aColumns), normalizeGrid(b, bRows, bColumns))
    }
}
