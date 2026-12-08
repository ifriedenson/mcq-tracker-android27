package com.mcq_tracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.mcq_tracker.domain.CardMarkdown
import com.mcq_tracker.ui.tokens.McqSpacing

/**
 * Renders [CardMarkdown] blocks for a flashcard field. The plugin hands card
 * text to Obsidian's Markdown renderer, so the same text is meant to look like
 * formatted Markdown rather than literal asterisks; unsupported syntax stays
 * visible as plain text instead of disappearing.
 */
@Composable
fun CardMarkdownText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    color: Color = Color.Unspecified
) {
    val blocks = remember(text) { CardMarkdown.parse(text) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(McqSpacing.s4)) {
        for (block in blocks) BlockText(block, style, color)
    }
}

@Composable
private fun BlockText(block: CardMarkdown.Block, style: TextStyle, color: Color) {
    when (block) {
        is CardMarkdown.Block.Paragraph -> Text(
            annotated(block.spans, color),
            style = style,
            color = color
        )

        is CardMarkdown.Block.Heading -> Text(
            annotated(block.spans, color),
            style = when (block.level) {
                1, 2 -> MaterialTheme.typography.headlineSmall
                3 -> MaterialTheme.typography.titleLarge
                4 -> MaterialTheme.typography.titleMedium
                else -> MaterialTheme.typography.titleSmall
            },
            color = color,
            fontWeight = FontWeight.SemiBold
        )

        is CardMarkdown.Block.Bullet -> Column(verticalArrangement = Arrangement.spacedBy(McqSpacing.s4)) {
            for (item in block.items) {
                Row {
                    Text("• ", style = style, color = color)
                    Text(annotated(item, color), style = style, color = color)
                }
            }
        }

        is CardMarkdown.Block.Numbered -> Column(verticalArrangement = Arrangement.spacedBy(McqSpacing.s4)) {
            block.items.forEachIndexed { index, item ->
                Row {
                    Text("${block.start + index}. ", style = style, color = color)
                    Text(annotated(item, color), style = style, color = color)
                }
            }
        }

        is CardMarkdown.Block.Quote -> Column(
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(6.dp))
                .padding(McqSpacing.s8),
            verticalArrangement = Arrangement.spacedBy(McqSpacing.s4)
        ) {
            for (line in block.lines) Text(annotated(line, color), style = style, color = color)
        }

        is CardMarkdown.Block.Code -> Text(
            block.text,
            style = style.copy(fontFamily = FontFamily.Monospace),
            color = color,
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(6.dp))
                .padding(McqSpacing.s8)
        )

        is CardMarkdown.Block.Image -> Text(
            if (block.alt.isBlank()) "[image] ${block.src}" else "[image: ${block.alt}] ${block.src}",
            style = style.copy(fontStyle = FontStyle.Italic),
            color = color
        )

        CardMarkdown.Block.Divider -> Text("——————", style = style, color = color)
    }
}

private fun annotated(spans: List<CardMarkdown.Inline>, color: Color): AnnotatedString = buildAnnotatedString {
    appendInline(spans, color)
}

private fun AnnotatedString.Builder.appendInline(spans: List<CardMarkdown.Inline>, color: Color) {
    for (span in spans) {
        when (span) {
            is CardMarkdown.Inline.Text -> append(span.text)
            is CardMarkdown.Inline.Bold -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                appendInline(span.spans, color)
            }

            is CardMarkdown.Inline.Italic -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                appendInline(span.spans, color)
            }

            is CardMarkdown.Inline.Strike -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                appendInline(span.spans, color)
            }

            is CardMarkdown.Inline.Code -> withStyle(
                SpanStyle(fontFamily = FontFamily.Monospace, background = Color(0x1A000000))
            ) { append(span.text) }

            is CardMarkdown.Inline.Link -> withStyle(
                SpanStyle(color = Color(0xFF1A73E8), textDecoration = TextDecoration.Underline)
            ) { append(span.label.ifBlank { span.url }) }

            is CardMarkdown.Inline.Image -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                append(if (span.alt.isBlank()) "[image]" else "[image: ${span.alt}]")
            }
        }
    }
}
