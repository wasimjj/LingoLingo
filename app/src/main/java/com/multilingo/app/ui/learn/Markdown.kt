package com.multilingo.app.ui.learn

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import com.multilingo.app.ui.components.Space

private val TABLE_RULE = Regex("^\\|[-| :]+\\|$")

/** Minimal Markdown for grammar notes: paragraphs, bullet lists, **bold**, *italic* and simple tables. */
@Composable
fun MarkdownText(md: String) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        val lines = md.trim().lines().map { it.trimEnd() }
        lines.forEachIndexed { i, line ->
            when {
                line.isBlank() -> {}
                TABLE_RULE.matches(line) -> {} // table separator
                line.startsWith("|") -> {
                    val cells = line.trim('|').split("|").map { it.trim() }
                    val header = lines.getOrNull(i + 1)?.let(TABLE_RULE::matches) == true
                    // Columns of equal width that wrap inside themselves; an empty header row is left out.
                    if (cells.any { it.isNotEmpty() }) Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                        cells.forEach { c -> Text(inline(if (header) "**$c**" else c), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium) }
                    }
                }
                line.startsWith("- ") -> Text(inline("• " + line.removePrefix("- ")))
                else -> Text(inline(line))
            }
        }
    }
}

private fun inline(s: String): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < s.length) {
        when {
            s.startsWith("**", i) -> { val end = s.indexOf("**", i + 2); if (end < 0) { append(s.substring(i)); i = s.length } else { withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(s.substring(i + 2, end)) }; i = end + 2 } }
            s[i] == '*' -> { val end = s.indexOf('*', i + 1); if (end < 0) { append(s[i]); i++ } else { withStyle(SpanStyle(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)) { append(s.substring(i + 1, end)) }; i = end + 1 } }
            else -> { append(s[i]); i++ }
        }
    }
}
