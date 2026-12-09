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
    "formulas" to R.string.reference_section_formulas,
    "structures" to R.string.reference_section_structures,
    "units" to R.string.reference_section_units,
    "calculator" to R.string.reference_section_calculator,
    "graph" to R.string.reference_section_graph,
    "geometry" to R.string.reference_section_geometry,
    "threeD" to R.string.reference_section_three_d,
    "fields" to R.string.reference_section_fields,
    "matrix" to R.string.reference_section_matrix,
    "constants" to R.string.reference_section_constants,
    "elements" to R.string.reference_section_elements,
    "sheets" to R.string.reference_section_sheets,
    "ap" to R.string.reference_section_ap,
    "apResources" to R.string.reference_section_ap_resources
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
                    stringResource(R.string.reference_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            TextButton(onClick = onBack) { Text(stringResource(R.string.reference_back)) }
        }
        ScrollableTabRow(selectedTabIndex = selected, edgePadding = McqSpacing.s12) {
            SECTIONS.forEach { (id, label) ->
                Tab(
                    selected = section == id,
                    onClick = { section = id },
                    modifier = Modifier.heightIn(min = McqSpacing.touchMin),
                    text = { Text(stringResource(label)) }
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
        label = { Text(stringResource(R.string.reference_search_formulas)) },
        placeholder = { Text(stringResource(R.string.reference_search_formulas_hint)) },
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
            stringResource(R.string.reference_chemistry_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
    }
    val formulas = ReferenceCatalog.searchFormulas(query, subject)
    Text(
        if (formulas.isEmpty()) stringResource(R.string.reference_no_formula_match)
        else stringResource(R.string.reference_formula_count, formulas.size),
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
        label = { Text(stringResource(R.string.reference_search_constants)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    val constants = ReferenceCatalog.searchConstants(query)
    Text(
        if (constants.isEmpty()) stringResource(R.string.reference_no_constant_match)
        else stringResource(R.string.reference_constant_count, constants.size),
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
        label = { Text(stringResource(R.string.reference_search_elements)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    val matches = ReferenceCatalog.searchElements(query)
    Text(
        if (matches.isEmpty()) stringResource(R.string.reference_no_element_match)
        else stringResource(R.string.reference_element_count, matches.size),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.outline
    )
    Text(
        stringResource(R.string.reference_ap_table_note),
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
            stringResource(R.string.reference_select_element),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )
        return
    }
    SectionCard(stringResource(R.string.reference_element_card, element.symbol, element.name)) {
        val mass = if (element.mass.isNotBlank()) stringResource(R.string.reference_mass, element.mass)
        else stringResource(R.string.reference_mass_missing)
        Text(
            stringResource(
                R.string.reference_atomic_line,
                element.z,
                mass,
                ReferenceCatalog.categoryLabel(element.category)
            ),
            style = MaterialTheme.typography.bodyMedium
        )
        val placement = if (element.block == "f") {
            stringResource(
                R.string.reference_placement_f,
                element.period,
                ReferenceCatalog.categoryLabel(element.category)
            )
        } else {
            stringResource(R.string.reference_placement, element.period, element.group, element.block)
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
            "unit-circle" to stringResource(R.string.reference_sheet_unit_circle),
            "identities" to stringResource(R.string.reference_sheet_identities),
            "codons" to stringResource(R.string.reference_sheet_codons),
            "punnett" to stringResource(R.string.reference_sheet_punnett)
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
        stringResource(R.string.reference_unit_circle_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.outline
    )
    ReferenceTable(
        headers = listOf(
            stringResource(R.string.reference_col_degrees),
            stringResource(R.string.reference_col_radians),
            "sin θ",
            "cos θ",
            "tan θ"
        ),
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
        stringResource(R.string.reference_codon_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.outline
    )
    TextField(
        value = query,
        onValueChange = { query = it },
        label = { Text(stringResource(R.string.reference_search_codon)) },
        placeholder = { Text(stringResource(R.string.reference_search_codon_hint)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    val rows = ReferenceCatalog.searchCodons(query)
    if (rows.isEmpty()) {
        Text(stringResource(R.string.reference_no_codon_match), style = MaterialTheme.typography.bodyMedium)
        return
    }
    ReferenceTable(
        headers = listOf(
            stringResource(R.string.reference_col_codon),
            stringResource(R.string.reference_col_code),
            stringResource(R.string.reference_col_amino)
        ),
        widths = listOf(72, 72, 180),
        rows = rows.map {
            listOf(
                it.codon,
                if (it.stop) stringResource(R.string.reference_stop) else it.code,
                it.aminoAcid
            )
        }
    )
}

@Composable
private fun PunnettSheet() {
    var parentA by rememberSaveable { mutableStateOf("Aa") }
    var parentB by rememberSaveable { mutableStateOf("Aa") }
    Text(
        stringResource(R.string.reference_punnett_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.outline
    )
    Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s16)) {
        Column {
            Text(stringResource(R.string.reference_parent_1), style = MaterialTheme.typography.labelMedium)
            ReferenceCatalog.PUNNETT_GENOTYPES.forEach { genotype ->
                FilterChip(
                    selected = parentA == genotype,
                    onClick = { parentA = genotype },
                    label = { Text(genotype) }
                )
            }
        }
        Column {
            Text(stringResource(R.string.reference_parent_2), style = MaterialTheme.typography.labelMedium)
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
        stringResource(
            R.string.reference_punnett_counts,
            result.counts["AA"] ?: 0,
            result.counts["Aa"] ?: 0,
            result.counts["aa"] ?: 0,
            result.ratio
        ),
        style = MaterialTheme.typography.bodyMedium
    )
    Text(
        stringResource(
            R.string.reference_punnett_traits,
            result.dominant,
            result.total,
            result.recessive
        ),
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
