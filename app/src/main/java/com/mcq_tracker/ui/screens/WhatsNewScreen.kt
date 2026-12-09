package com.mcq_tracker.ui.screens

import androidx.compose.ui.res.stringResource
import com.mcq_tracker.R

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.mcq_tracker.domain.WhatsNew
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.tokens.McqSpacing

/** `src/whats-new.js`: one short release, read once per update. */
@Composable
fun WhatsNewScreen(
    release: WhatsNew.Release?,
    onSeen: () -> Unit,
    onBack: () -> Unit
) {
    LaunchedEffect(Unit) { onSeen() }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.whats_new_title), style = MaterialTheme.typography.displayLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = onBack) { Text(stringResource(R.string.whats_new_back)) }
        }
        if (release == null) {
            Text(
                stringResource(R.string.whats_new_empty),
                style = MaterialTheme.typography.bodyMedium
            )
        } else {
            SectionCard(release.version) {
                Text(release.title, style = MaterialTheme.typography.headlineSmall)
                Text(release.date, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                release.bullets.forEach { bullet ->
                    Text("•  $bullet", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Button(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text(stringResource(R.string.whats_new_got_it)) }
    }
}
