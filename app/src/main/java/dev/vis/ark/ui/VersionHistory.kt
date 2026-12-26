package dev.vis.ark.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import dev.vis.ark.Lang
import dev.vis.ark.t
import dev.vis.ark.update.Changelog
import dev.vis.ark.update.ChangelogEntry
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Settings › Updates › Version history: what changed in every version, newest first. */
@Composable
fun VersionHistoryScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val entries = remember { Changelog.load(ctx) }
    // Dates in Ark's language, which can differ from the phone's.
    val dates = remember(Lang.code) {
        val locale = Locale.getDefault().takeIf { it.language == Lang.code } ?: Locale.forLanguageTag(Lang.code)
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    }
    FullScreen("Version history".t, onBack) {
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.navigationBarsPadding(),
        ) {
            items(entries, key = { it.version }) { VersionCard(it, dates) }
        }
    }
}

@Composable
private fun VersionCard(entry: ChangelogEntry, dates: DateTimeFormatter) {
    val cs = MaterialTheme.colorScheme
    Surface(shape = segmentShape(0, 1), color = cs.surfaceContainerHighest, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row {
                Text(entry.version, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).alignByBaseline().semantics { heading() })
                if (entry.date != null) Text(
                    dates.format(entry.date), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, modifier = Modifier.alignByBaseline(),
                )
            }
            entry.sections.forEach { section ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (section.title != null) Text(section.title, style = MaterialTheme.typography.labelLarge, color = cs.primary)
                    section.lines.forEach { line ->
                        Row(Modifier.padding(start = if (line.level == 2) 18.dp else 0.dp)) {
                            if (line.level > 0) {
                                Text("•", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, modifier = Modifier.clearAndSetSemantics {})
                                Spacer(Modifier.width(10.dp))
                            }
                            Text(inlineMarkdown(line.text), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

private val LINK = Regex("""\[([^\]]+)]\([^)]*\)""")
private val INLINE = Regex("""\*\*(.+?)\*\*|\*(.+?)\*|`(.+?)`""")

/** The inline Markdown the changelog uses: **bold**, *italic*, and `code` and links as plain text. */
private fun inlineMarkdown(markdown: String): AnnotatedString = buildAnnotatedString {
    val text = markdown.replace(LINK, "$1")
    var from = 0
    INLINE.findAll(text).forEach { m ->
        append(text.substring(from, m.range.first))
        val (bold, italic, code) = m.destructured
        when {
            bold.isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(bold.replace("`", "")) }
            italic.isNotEmpty() -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(italic) }
            else -> append(code)
        }
        from = m.range.last + 1
    }
    append(text.substring(from))
}
