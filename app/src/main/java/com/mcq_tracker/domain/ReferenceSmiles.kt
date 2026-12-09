package com.mcq_tracker.domain

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * Port of `src/smiles.js`: the plugin's teaching SMILES subset, deterministic
 * layout and atom labels. The plugin emits SVG; Android has no SVG surface, so
 * the same bond/label geometry is drawn on a Compose Canvas by the UI.
 */
object ReferenceSmiles {
    data class Atom(
        val id: Int,
        val element: String,
        val aromatic: Boolean,
        val hydrogens: Int,
        val charge: Int,
        val bracket: Boolean,
    )

    data class Bond(val a: Int, val b: Int, val order: Double)
    data class Graph(val smiles: String, val atoms: List<Atom>, val bonds: List<Bond>)
    data class ParseResult(
        val ok: Boolean,
        val graph: Graph? = null,
        val error: String = "",
        val errorCode: String = ""
    )
    data class Point(val x: Double, val y: Double)
    data class BondLine(val x1: Double, val y1: Double, val x2: Double, val y2: Double)
    data class Label(val text: String, val x: Double, val y: Double, val width: Double, val height: Double)
    data class Render(
        val ok: Boolean,
        val error: String = "",
        val width: Double = 0.0,
        val height: Double = 0.0,
        val lines: List<BondLine> = emptyList(),
        val labels: List<Label> = emptyList(),
        val atomCount: Int = 0,
        val bondCount: Int = 0,
        val smiles: String = "",
        val errorCode: String = ""
    )

    private val ORGANIC = setOf("B", "C", "N", "O", "P", "S", "F", "Cl", "Br", "I")
    private val AROMATIC = setOf("b", "c", "n", "o", "p", "s")
    private val TWO_LETTER = setOf("Cl", "Br", "Si", "Se", "Na", "Li", "Mg", "Ca", "Fe", "Zn", "Cu", "Al")
    private val BOND_CHARS = mapOf(
        "-" to 1.0,
        "=" to 2.0,
        "#" to 3.0,
        ":" to 1.5,
        "/" to 1.0,
        "\\" to 1.0,
    )
    private const val MAX_ATOMS = 120
    private const val MAX_RINGS = 40

    private data class MutableAtom(
        val id: Int,
        val element: String,
        val aromatic: Boolean,
        val hydrogens: Int,
        val charge: Int,
        val bracket: Boolean,
    )

    private class MutableGraph(val smiles: String) {
        val atoms = mutableListOf<MutableAtom>()
        val bonds = mutableListOf<MutableBond>()
        val rings = mutableMapOf<String, Ring>()
    }

    private data class MutableBond(val a: Int, val b: Int, var order: Double)
    private data class Ring(val atom: Int, val order: Double)
    private data class ParsedAtom(val atom: MutableAtom, val next: Int)
    private data class AtomResult(val atom: MutableAtom? = null, val next: Int = 0, val error: String = "")

    private fun cleanElement(value: String): String {
        if (value in ORGANIC || value in AROMATIC) return value
        val match = Regex("^([A-Z][a-z]?)").find(value)?.groupValues?.get(1) ?: return ""
        return if (match in TWO_LETTER) match else ""
    }

    private fun parseBracket(body: String): MutableAtom? {
        val inner = body.trim()
        val m = Regex("""^(\d*)([A-Z][a-z]?|[a-z]{1,2})(@{0,2})?(H\d*)?([+-]\d*|\d*[+-])?$""").find(inner)
            ?: return null
        val element = cleanElement(m.groupValues[2])
        if (element.isEmpty()) return null
        val hydrogens = if (m.groupValues[4].isNotEmpty()) {
            val count = m.groupValues[4].substring(1)
            if (count.isEmpty()) 1 else count.toIntOrNull() ?: 0
        } else 0
        var charge = 0
        val chargeText = m.groupValues[5]
        if (chargeText.isNotEmpty()) {
            when {
                Regex("^[+-]\\d+$").matches(chargeText) -> {
                    val sign = if (chargeText[0] == '-') -1 else 1
                    charge = sign * (chargeText.substring(1).toIntOrNull() ?: 0)
                }
                Regex("^\\d+[+-]$").matches(chargeText) -> {
                    val sign = if (chargeText.last() == '-') -1 else 1
                    charge = sign * (chargeText.dropLast(1).toIntOrNull() ?: 0)
                }
                chargeText == "+" -> charge = 1
                chargeText == "-" -> charge = -1
            }
        }
        return MutableAtom(0, element, m.groupValues[2].firstOrNull()?.isLowerCase() == true, hydrogens, charge, true)
    }

    private fun atomAt(smiles: String, i: Int): AtomResult {
        val char = smiles[i]
        if (char == '[') {
            val end = smiles.indexOf(']', i + 1)
            if (end < 0) return AtomResult(error = "An atom bracket is not closed.")
            val atom = parseBracket(smiles.substring(i + 1, end))
                ?: return AtomResult(error = "Unsupported bracket atom: [${smiles.substring(i + 1, end)}].")
            return AtomResult(atom, end + 1)
        }
        val two = smiles.substring(i, minOf(smiles.length, i + 2))
        if (two in ORGANIC || two in TWO_LETTER) {
            return AtomResult(MutableAtom(0, two, false, 0, 0, false), i + 2)
        }
        if (char.toString() in ORGANIC) {
            return AtomResult(MutableAtom(0, char.toString(), false, 0, 0, false), i + 1)
        }
        if (char.toString() in AROMATIC) {
            return AtomResult(MutableAtom(0, char.toString(), true, 0, 0, false), i + 1)
        }
        return AtomResult(error = "Unexpected character \"$char\".")
    }

    private fun addAtom(graph: MutableGraph, atom: MutableAtom): MutableAtom {
        if (graph.atoms.size >= MAX_ATOMS) throw IllegalArgumentException("A structure is limited to $MAX_ATOMS atoms.")
        val added = atom.copy(id = graph.atoms.size)
        graph.atoms += added
        return added
    }

    private fun addBond(graph: MutableGraph, a: Int?, b: Int?, order: Double?): MutableBond {
        if (a == null || b == null) throw IllegalArgumentException("A bond is missing an atom.")
        if (a == b) throw IllegalArgumentException("A bond cannot connect an atom to itself.")
        val existing = graph.bonds.firstOrNull { (it.a == a && it.b == b) || (it.a == b && it.b == a) }
        if (existing != null) {
            existing.order = max(existing.order, order ?: 1.0)
            return existing
        }
        val bond = MutableBond(a, b, order ?: 1.0)
        graph.bonds += bond
        return bond
    }

    private fun finalGraph(source: MutableGraph): Graph = Graph(
        source.smiles,
        source.atoms.map { Atom(it.id, it.element, it.aromatic, it.hydrogens, it.charge, it.bracket) },
        source.bonds.map { Bond(it.a, it.b, it.order) },
    )

    /** Parses the supported SMILES subset, returning the plugin's exact errors. */
    fun parse(input: String?): ParseResult {
        val smiles = input.orEmpty().trim()
        if (smiles.isEmpty()) {
            return ParseResult(false, error = "Enter a SMILES string.", errorCode = "empty")
        }
        val graph = MutableGraph(smiles)
        var current: Int? = null
        var pendingOrder: Double? = null
        val branchStack = mutableListOf<Int>()
        var i = 0
        try {
            while (i < smiles.length) {
                val char = smiles[i]
                if (char.isWhitespace()) {
                    return ParseResult(false, error = "SMILES cannot contain whitespace.", errorCode = "whitespace")
                }
                if (BOND_CHARS.containsKey(char.toString())) {
                    pendingOrder = BOND_CHARS[char.toString()]
                    i++
                    continue
                }
                if (char == '(') {
                    if (current == null) throw IllegalArgumentException("A branch cannot start before an atom.")
                    if (branchStack.size >= 32) throw IllegalArgumentException("Branches are nested too deeply.")
                    branchStack += current
                    i++
                    continue
                }
                if (char == ')') {
                    if (branchStack.isEmpty()) throw IllegalArgumentException("A branch closes without opening.")
                    current = branchStack.removeAt(branchStack.size - 1)
                    pendingOrder = null
                    i++
                    continue
                }
                if (char == '.') {
                    current = null
                    pendingOrder = null
                    i++
                    continue
                }
                if (char.isDigit() || char == '%') {
                    if (current == null) throw IllegalArgumentException("A ring label needs an atom.")
                    var label = char.toString()
                    if (char == '%') {
                        if (i + 3 > smiles.length || !Regex("^\\d{2}$").matches(smiles.substring(i + 1, i + 3))) {
                            throw IllegalArgumentException("A % ring label needs two digits.")
                        }
                        label = smiles.substring(i + 1, i + 3)
                        i += 2
                    }
                    i++
                    val prior = graph.rings[label]
                    if (prior != null) {
                        addBond(graph, prior.atom, current, pendingOrder ?: prior.order)
                        graph.rings.remove(label)
                    } else {
                        if (graph.rings.size >= MAX_RINGS) throw IllegalArgumentException("Too many open ring labels.")
                        graph.rings[label] = Ring(current, pendingOrder ?: 1.0)
                    }
                    pendingOrder = null
                    continue
                }
                val parsed = atomAt(smiles, i)
                if (parsed.error.isNotEmpty()) throw IllegalArgumentException(parsed.error)
                val atom = addAtom(graph, parsed.atom!!)
                if (current != null) addBond(graph, current, atom.id, pendingOrder ?: 1.0)
                current = atom.id
                pendingOrder = null
                i = parsed.next
            }
            if (branchStack.isNotEmpty()) throw IllegalArgumentException("A branch is not closed.")
            if (graph.rings.isNotEmpty()) {
                throw IllegalArgumentException("Unclosed ring label${if (graph.rings.size == 1) "" else "s"}.")
            }
            if (graph.atoms.isEmpty()) throw IllegalArgumentException("No atoms were found.")
            return ParseResult(true, finalGraph(graph))
        } catch (e: Exception) {
            val message = e.message ?: e.toString()
            return ParseResult(false, error = message, errorCode = codeFor(message))
        }
    }

    private fun components(graph: Graph): List<List<Int>> {
        val seen = mutableSetOf<Int>()
        val out = mutableListOf<List<Int>>()
        for (atom in graph.atoms) {
            if (atom.id in seen) continue
            val stack = mutableListOf(atom.id)
            val ids = mutableListOf<Int>()
            seen += atom.id
            while (stack.isNotEmpty()) {
                val id = stack.removeAt(stack.size - 1)
                ids += id
                for (bond in graph.bonds) {
                    val other = when (id) {
                        bond.a -> bond.b
                        bond.b -> bond.a
                        else -> -1
                    }
                    if (other >= 0 && other !in seen) {
                        seen += other
                        stack += other
                    }
                }
            }
            out += ids
        }
        return out
    }

    private fun neighbors(graph: Graph, id: Int): List<Pair<Int, Double>> = graph.bonds
        .filter { it.a == id || it.b == id }
        .map { Bond(it.a, it.b, it.order) }
        .map { if (it.a == id) it.b to it.order else it.a to it.order }

    private fun findCycle(graph: Graph, ids: List<Int>): List<Int>? {
        val allowed = ids.toSet()
        val state = mutableMapOf<Int, Int>()
        val parent = mutableMapOf<Int, Int>()
        var cycle: List<Int>? = null

        fun visit(id: Int, from: Int) {
            if (cycle != null) return
            state[id] = 1
            for (next in neighbors(graph, id).map { it.first }) {
                if (next !in allowed || next == from) continue
                if (state[next] == 1) {
                    val path = mutableListOf(id)
                    var at = id
                    while (at != next && parent.containsKey(at)) {
                        at = parent.getValue(at)
                        path += at
                    }
                    if (at == next) cycle = path.reversed()
                    return
                }
                if (!state.containsKey(next)) {
                    parent[next] = id
                    visit(next, id)
                }
            }
            state[id] = 2
        }

        for (id in ids) if (!state.containsKey(id)) visit(id, -1)
        return cycle
    }

    private fun placeBranches(
        graph: Graph,
        cycle: List<Int>,
        positions: MutableMap<Int, Point>,
        layoutParent: MutableMap<Int, Int>,
    ) {
        val queue = cycle.toMutableList()
        val seen = cycle.toMutableSet()
        while (queue.isNotEmpty()) {
            val id = queue.removeAt(0)
            val base = positions.getValue(id)
            val parent = if (id in cycle) null else layoutParent[id]
            val candidates = neighbors(graph, id).map { it.first }.filter { it !in seen }
            candidates.forEachIndexed { index, next ->
                seen += next
                layoutParent[next] = id
                val angle = (index * 2 * PI) / max(2, candidates.size) + if (parent == null) -PI / 2 else 0.0
                positions[next] = Point(base.x + cos(angle) * 1.25, base.y + sin(angle) * 1.25)
                queue += next
            }
        }
    }

    /** The plugin's deterministic layout, including its ring polygons and branch fan. */
    fun layout(graph: Graph): Map<Int, Point> {
        val positions = mutableMapOf<Int, Point>()
        val layoutParent = mutableMapOf<Int, Int>()
        for (ids in components(graph)) {
            val cycle = findCycle(graph, ids)
            if (cycle != null && cycle.size >= 3) {
                val radius = max(0.9, (cycle.size * 0.5) / PI)
                cycle.forEachIndexed { index, id ->
                    val angle = (index.toDouble() / cycle.size) * PI * 2 - PI / 2
                    positions[id] = Point(cos(angle) * radius, sin(angle) * radius)
                }
                cycle.forEachIndexed { index, id ->
                    layoutParent[id] = cycle[(index + cycle.size - 1) % cycle.size]
                }
                placeBranches(graph, cycle, positions, layoutParent)
                continue
            }
            val root = ids.first()
            positions[root] = Point(0.0, 0.0)
            val queue = mutableListOf(root)
            val seen = mutableSetOf(root)
            while (queue.isNotEmpty()) {
                val id = queue.removeAt(0)
                val parent = positions.keys.firstOrNull { key ->
                    key != id && graph.bonds.any { (it.a == key && it.b == id) || (it.a == id && it.b == key) }
                }
                val base = positions.getValue(id)
                val list = neighbors(graph, id).map { it.first }.filter { it !in seen }
                list.forEachIndexed { index, next ->
                    seen += next
                    val parentPoint = parent?.let { positions[it] }
                    val angle = (if (parentPoint == null) -PI / 2 else atan2(base.y - parentPoint.y, base.x - parentPoint.x)) +
                        (if (index % 2 == 1) -1 else 1) * (PI / 3)
                    positions[next] = Point(base.x + cos(angle) * 1.25, base.y + sin(angle) * 1.25)
                    queue += next
                }
            }
        }
        return positions
    }

    fun atomLabel(atom: Atom): String {
        val element = if (atom.aromatic) atom.element.uppercase() else atom.element
        if (!atom.aromatic && element == "C" && atom.charge == 0 && atom.hydrogens == 0) return ""
        val h = if (atom.hydrogens > 0) "H${if (atom.hydrogens > 1) atom.hydrogens else ""}" else ""
        val charge = if (atom.charge != 0) {
            "${if (kotlin.math.abs(atom.charge) > 1) kotlin.math.abs(atom.charge) else ""}${if (atom.charge > 0) "+" else "-"}"
        } else ""
        return "$element$h$charge"
    }

    /** Maps the plugin's exact parser message to a stable code for the UI. */
    private fun codeFor(message: String): String = when {
        message.startsWith("An atom bracket is not closed.") -> "bracket_open"
        message.startsWith("Unsupported bracket atom") -> "bracket_unsupported"
        message.startsWith("Unexpected character") -> "char"
        else -> "syntax"
    }

    /** Builds viewBox-space geometry for Canvas drawing. */
    fun render(input: String?, scale: Double = 34.0): Render {
        val parsed = parse(input)
        if (!parsed.ok || parsed.graph == null) {
            return Render(false, parsed.error, errorCode = parsed.errorCode)
        }
        val graph = parsed.graph
        val positions = layout(graph)
        if (positions.isEmpty()) {
            return Render(false, "That structure cannot be drawn.", errorCode = "layout")
        }
        val xs = positions.values.map { it.x }
        val ys = positions.values.map { it.y }
        val minX = xs.min()
        val minY = ys.min()
        val maxX = xs.max()
        val maxY = ys.max()
        val pad = 26.0
        val usedScale = if (scale > 0) scale else 34.0
        val width = max(64.0, (maxX - minX) * usedScale + pad * 2)
        val height = max(56.0, (maxY - minY) * usedScale + pad * 2)
        fun point(id: Int): Point {
            val p = positions.getValue(id)
            return Point(pad + (p.x - minX) * usedScale, pad + (p.y - minY) * usedScale)
        }

        val lines = mutableListOf<BondLine>()
        for (bond in graph.bonds) {
            val a = point(bond.a)
            val b = point(bond.b)
            val dx = b.x - a.x
            val dy = b.y - a.y
            val length = hypot(dx, dy).takeIf { it != 0.0 } ?: 1.0
            val nx = -dy / length
            val ny = dx / length
            val orders = when {
                bond.order >= 3 -> listOf(-3.0, 0.0, 3.0)
                bond.order >= 2 -> listOf(-2.5, 2.5)
                else -> listOf(0.0)
            }
            for (offset in orders) {
                lines += BondLine(a.x + nx * offset, a.y + ny * offset, b.x + nx * offset, b.y + ny * offset)
            }
        }
        val labels = mutableListOf<Label>()
        for (atom in graph.atoms) {
            val text = atomLabel(atom)
            if (text.isEmpty()) continue
            val p = point(atom.id)
            val w = max(18.0, text.length * 8.2)
            labels += Label(text, p.x, p.y, w, 22.0)
        }
        return Render(
            ok = true,
            width = width,
            height = height,
            lines = lines,
            labels = labels,
            atomCount = graph.atoms.size,
            bondCount = graph.bonds.size,
            smiles = graph.smiles,
        )
    }
}
