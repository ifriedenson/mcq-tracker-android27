package com.mcq_tracker.ui.screens

import androidx.compose.ui.res.stringResource
import com.mcq_tracker.R

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mcq_tracker.domain.ReferenceCatalog
import com.mcq_tracker.domain.ReferenceCatalog.Codon
import com.mcq_tracker.domain.ReferenceCatalog.Constant
import com.mcq_tracker.domain.ReferenceCatalog.Element
import com.mcq_tracker.domain.ReferenceCatalog.Formula
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.tokens.McqSpacing

private val SECTIONS = listOf(
    "formulas" to "Formulas",
    "structures" to "Structures",
    "units" to "Unit converter",
    "calculator" to "Calculator",
    "graph" to "Graph",
    "geometry" to "Geometry",
    "threeD" to "3D",
    "fields" to "Vector field",
    "matrix" to "Matrix",
    "constants" to "Constants",
    "elements" to "Periodic table",
    "sheets" to "Sheets",
    "ap" to "AP score",
    "apResources" to "AP resources"
)

/** The local Reference view: browse, search and entry detail for its static sections. */
@Composable
fun ReferenceScreen(onBack: () -> Unit) {
    var section by rememberSaveable { mutableStateOf("formulas") }
    val selected = SECTIONS.indexOfFirst { it.first == section }.coerceAtLeast(0)
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = McqSpacing.s16, end = McqSpacing.s8, top = McqSpacing.s16),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.reference_title), style = MaterialTheme.typography.displayLarge)
                Text(
                    "Bundled formulas, constants, units, structures, graphs, matrices, sheets, AP score estimates and official AP links. Everything is local and works offline.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            TextButton(onClick = onBack) { Text("Back") }
        }
        ScrollableTabRow(selectedTabIndex = selected, edgePadding = McqSpacing.s12) {
            SECTIONS.forEach { (id, label) ->
                Tab(
                    selected = section == id,
                    onClick = { section = id },
                    modifier = Modifier.heightIn(min = McqSpacing.touchMin),
                    text = { Text(label) }
                )
            }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
            verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
        ) {
            when (section) {
                "structures" -> StructuresSection()
                "units" -> UnitsSection()
                "calculator" -> CalculatorSection()
                "graph" -> GraphSection()
                "geometry" -> GeometrySection()
                "threeD" -> ThreeDSection()
                "fields" -> VectorFieldSection()
                "matrix" -> MatrixSection()
                "constants" -> ConstantsSection()
                "elements" -> ElementsSection()
                "sheets" -> SheetsSection()
                "ap" -> ApScoreSection()
                "apResources" -> ApResourcesSection()
                else -> FormulasSection()
            }
            Spacer(Modifier.padding(bottom = McqSpacing.s8))
        }
    }
}

@Composable
private fun FormulasSection() {
    var query by rememberSaveable { mutableStateOf("") }
    var subject by rememberSaveable { mutableStateOf("all") }
    TextField(
        value = query,
        onValueChange = { query = it },
        label = { Text("Search formulas") },
        placeholder = { Text("e.g. quadratic") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)
    ) {
        ReferenceCatalog.SUBJECTS.forEach { item ->
            FilterChip(
                selected = subject == item.id,
                onClick = { subject = item.id },
                label = { Text(item.label) }
            )
        }
    }
    if (subject == "chemistry") {
        Text(
            "Chemistry equations and constants follow the AP Chemistry Equations and Constants (2025).",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
    }
    val formulas = ReferenceCatalog.searchFormulas(query, subject)
    Text(
        if (formulas.isEmpty()) "No formulas match that search." else
            "${formulas.size} formula${if (formulas.size == 1) "" else "s"} match",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.outline
    )
    formulas.forEach { FormulaCard(it) }
}

@Composable
private fun FormulaCard(formula: Formula) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(McqSpacing.s16), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(formula.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(
                    formula.subject,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                formula.formula,
                style = MaterialTheme.typography.titleMedium,
                fontFamily = FontFamily.Monospace
            )
            if (formula.note.isNotBlank()) {
                Text(formula.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
            }
        }
    }
}

@Composable
private fun ConstantsSection() {
    var query by rememberSaveable { mutableStateOf("") }
    TextField(
        value = query,
        onValueChange = { query = it },
        label = { Text("Search constants") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    val constants = ReferenceCatalog.searchConstants(query)
    Text(
        if (constants.isEmpty()) "No constants match that search." else
            "${constants.size} constant${if (constants.size == 1) "" else "s"} match",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.outline
    )
    constants.forEach { ConstantRow(it) }
}

@Composable
private fun ConstantRow(constant: Constant) {
    Card(Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(McqSpacing.s16),
            horizontalArrangement = Arrangement.spacedBy(McqSpacing.s12),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                constant.symbol,
                style = MaterialTheme.typography.headlineSmall,
                fontFamily = FontFamily.Monospace
            )
            Column {
                Text(constant.name, style = MaterialTheme.typography.bodyMedium)
                Text(
                    "${constant.value} ${constant.unit}",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
    }
}

@Composable
private fun ElementsSection() {
    var query by rememberSaveable { mutableStateOf("") }
    var selectedZ by rememberSaveable { mutableStateOf<Int?>(null) }
    TextField(
        value = query,
        onValueChange = { query = it },
        label = { Text("Search by name, symbol or atomic number") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    val matches = ReferenceCatalog.searchElements(query)
    Text(
        if (matches.isEmpty()) "No elements match that search." else
            "${matches.size} element${if (matches.size == 1) "" else "s"} match",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.outline
    )
    Text(
        "Atomic masses and blanks follow the AP Chemistry Periodic Table of the Elements (2020).",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.outline
    )
    PeriodicGrid(matches, selectedZ) { selectedZ = it.z }
    val selected = selectedZ?.let { z -> ReferenceCatalog.ELEMENTS.firstOrNull { it.z == z } }
    ElementDetail(selected)
}

@Composable
private fun PeriodicGrid(matches: List<Element>, selectedZ: Int?, onSelect: (Element) -> Unit) {
    val cells = remember(matches) {
        val map = mutableMapOf<Pair<Int, Int>, Element>()
        for (element in matches) {
            val (column, row) = if (element.block == "f") {
                val index = if (element.z <= 71) element.z - 57 else element.z - 89
                (2 + index) to (if (element.z <= 71) 8 else 9)
            } else {
                (element.group - 1) to (element.period - 1)
            }
            map[column to row] = element
        }
        map
    }
    Column(Modifier.horizontalScroll(rememberScrollState())) {
        for (row in 0 until 10) {
            Row {
                for (column in 0 until 18) {
                    val element = cells[column to row]
                    Box(Modifier.size(46.dp).padding(1.dp)) {
                        if (element != null) {
                            Button(
                                onClick = { onSelect(element) },
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(0.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (element.z == selectedZ) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    },
                                    contentColor = if (element.z == selectedZ) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                ),
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(element.z.toString(), style = MaterialTheme.typography.labelSmall)
                                    Text(element.symbol, style = MaterialTheme.typography.titleSmall)
                                }
                            }
                        } else {
                            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(4.dp)))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ElementDetail(element: Element?) {
    if (element == null) {
        Text(
            "Select an element to see its name, atomic mass and category.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )
        return
    }
    SectionCard("${element.symbol} - ${element.name}") {
        val mass = if (element.mass.isNotBlank()) "mass ${element.mass}" else "mass not listed on the AP table"
        Text(
            "Atomic number ${element.z} - $mass - ${ReferenceCatalog.categoryLabel(element.category)}",
            style = MaterialTheme.typography.bodyMedium
        )
        val placement = if (element.block == "f") {
            "Period ${element.period}, ${ReferenceCatalog.categoryLabel(element.category)}, f-block."
        } else {
            "Period ${element.period}, group ${element.group}, ${element.block}-block."
        }
        Text(placement, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun SheetsSection() {
    var sheet by rememberSaveable { mutableStateOf("unit-circle") }
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)
    ) {
        listOf(
            "unit-circle" to "Unit circle",
            "identities" to "Trig identities",
            "codons" to "Codon table",
            "punnett" to "Punnett square"
        ).forEach { (id, label) ->
            FilterChip(selected = sheet == id, onClick = { sheet = id }, label = { Text(label) })
        }
    }
    when (sheet) {
        "identities" -> TrigIdentities()
        "codons" -> CodonTable()
        "punnett" -> PunnettSheet()
        else -> UnitCircle()
    }
}

@Composable
private fun UnitCircle() {
    Text(
        "sin is the y-coordinate, cos is the x-coordinate and tan is sin / cos. At 90 and 270 degrees the tangent is undefined.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.outline
    )
    ReferenceTable(
        headers = listOf("Degrees", "Radians", "sin θ", "cos θ", "tan θ"),
        widths = listOf(64, 64, 72, 72, 72),
        rows = ReferenceCatalog.UNIT_CIRCLE.map {
            listOf(it.degrees.toString(), it.radians, it.sin, it.cos, it.tan)
        }
    )
}

@Composable
private fun TrigIdentities() {
    ReferenceCatalog.TRIG_IDENTITIES.forEach { group ->
        Text(group.group, style = MaterialTheme.typography.titleMedium)
        group.items.forEach { item ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                Text(item.name, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                Text(
                    item.formula,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1.4f)
                )
            }
        }
    }
}

@Composable
private fun CodonTable() {
    var query by rememberSaveable { mutableStateOf("") }
    Text(
        "The standard RNA genetic code. DNA codons use T; the lookup accepts either spelling.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.outline
    )
    TextField(
        value = query,
        onValueChange = { query = it },
        label = { Text("Search a codon or amino acid") },
        placeholder = { Text("e.g. AUG, methionine") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    val rows = ReferenceCatalog.searchCodons(query)
    if (rows.isEmpty()) {
        Text("No codons match that search.", style = MaterialTheme.typography.bodyMedium)
        return
    }
    ReferenceTable(
        headers = listOf("Codon", "Code", "Amino acid"),
        widths = listOf(72, 72, 180),
        rows = rows.map { it.row() }
    )
}

@Composable
private fun PunnettSheet() {
    var parentA by rememberSaveable { mutableStateOf("Aa") }
    var parentB by rememberSaveable { mutableStateOf("Aa") }
    Text(
        "A one-gene cross. Each parent contributes one allele; the grid shows every equally likely offspring genotype.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.outline
    )
    Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s16)) {
        Column {
            Text("Parent 1", style = MaterialTheme.typography.labelMedium)
            ReferenceCatalog.PUNNETT_GENOTYPES.forEach { genotype ->
                FilterChip(
                    selected = parentA == genotype,
                    onClick = { parentA = genotype },
                    label = { Text(genotype) }
                )
            }
        }
        Column {
            Text("Parent 2", style = MaterialTheme.typography.labelMedium)
            ReferenceCatalog.PUNNETT_GENOTYPES.forEach { genotype ->
                FilterChip(
                    selected = parentB == genotype,
                    onClick = { parentB = genotype },
                    label = { Text(genotype) }
                )
            }
        }
    }
    val result = ReferenceCatalog.punnettSquare(parentA, parentB)
    Row {
        Box(Modifier.width(72.dp).heightIn(min = 40.dp)) {
            Text("${result.parentA} x ${result.parentB}", style = MaterialTheme.typography.labelMedium)
        }
        Text(result.parentB[0].toString(), Modifier.width(72.dp), style = MaterialTheme.typography.titleMedium)
        Text(result.parentB[1].toString(), Modifier.width(72.dp), style = MaterialTheme.typography.titleMedium)
    }
    for (i in 0 until 2) {
        Row {
            Text(
                result.parentA[i].toString(),
                Modifier.width(72.dp).heightIn(min = 40.dp),
                style = MaterialTheme.typography.titleMedium
            )
            for (j in 0 until 2) {
                Box(
                    Modifier.width(72.dp).heightIn(min = 40.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(result.cells[i * 2 + j], style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
    Text(
        "Genotypes ${result.counts["AA"]} AA : ${result.counts["Aa"]} Aa : ${result.counts["aa"]} aa (ratio ${result.ratio}).",
        style = MaterialTheme.typography.bodyMedium
    )
    Text(
        "${result.dominant} of ${result.total} offspring show the dominant trait and ${result.recessive} show the recessive trait.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.outline
    )
}

@Composable
private fun ReferenceTable(headers: List<String>, widths: List<Int>, rows: List<List<String>>) {
    Column(Modifier.horizontalScroll(rememberScrollState())) {
        Row(Modifier.background(MaterialTheme.colorScheme.surfaceVariant)) {
            headers.forEachIndexed { index, header ->
                Text(
                    header,
                    Modifier.width(widths[index].dp).padding(McqSpacing.s8),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
        rows.forEach { row ->
            Row {
                row.forEachIndexed { index, value ->
                    Text(
                        value,
                        Modifier.width(widths[index].dp).padding(McqSpacing.s8),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

private fun Codon.row(): List<String> =
    listOf(codon, if (stop) "Stop" else code, aminoAcid)
