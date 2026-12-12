@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package dev.vis.ark.ui

import android.content.ClipData
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.vis.ark.browser.Browser
import kotlinx.coroutines.launch

private sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class Bullet(val text: String) : MdBlock
    data class Numbered(val number: String, val text: String) : MdBlock
    data class Quote(val text: String) : MdBlock
    data class Code(val lang: String, val code: String) : MdBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MdBlock
    data object Rule : MdBlock
}

/**
 * Lightweight, dependency-free Markdown renderer for AI responses in Ark Browser.
 * Supports headings, paragraphs, bold/italic/strikethrough/inline code, lists, blockquotes,
 * fenced code blocks (with Copy), and tables, wrapped in [SelectionContainer].
 */
@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    val cs = MaterialTheme.colorScheme
    val blocks = remember(markdown) { parseMarkdown(markdown) }
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()

    SelectionContainer(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            blocks.forEach { block ->
                when (block) {
                    is MdBlock.Heading -> {
                        val style = when (block.level) {
                            1 -> MaterialTheme.typography.titleLarge
                            2 -> MaterialTheme.typography.titleMedium
                            else -> MaterialTheme.typography.titleSmall
                        }
                        Text(
                            inlineMarkdown(block.text, cs.primary, cs.surfaceContainerHighest),
                            style = style,
                            fontWeight = FontWeight.Bold,
                            color = textColor,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }

                    is MdBlock.Paragraph -> {
                        Text(
                            inlineMarkdown(block.text, cs.primary, cs.surfaceContainerHighest),
                            style = MaterialTheme.typography.bodyLarge,
                            color = textColor,
                        )
                    }

                    is MdBlock.Bullet -> {
                        Row(Modifier.fillMaxWidth().padding(start = 4.dp)) {
                            Text("•", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = cs.primary, modifier = Modifier.width(16.dp))
                            Text(
                                inlineMarkdown(block.text, cs.primary, cs.surfaceContainerHighest),
                                style = MaterialTheme.typography.bodyLarge,
                                color = textColor,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    is MdBlock.Numbered -> {
                        Row(Modifier.fillMaxWidth().padding(start = 4.dp)) {
                            Text("${block.number}.", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = cs.primary, modifier = Modifier.widthIn(min = 24.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                inlineMarkdown(block.text, cs.primary, cs.surfaceContainerHighest),
                                style = MaterialTheme.typography.bodyLarge,
                                color = textColor,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    is MdBlock.Quote -> {
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                            Box(Modifier.width(3.dp).height(20.dp).clip(RoundedCornerShape(2.dp)).background(cs.primary))
                            Spacer(Modifier.width(10.dp))
                            Text(
                                inlineMarkdown(block.text, cs.primary, cs.surfaceContainerHighest),
                                style = MaterialTheme.typography.bodyMedium,
                                fontStyle = FontStyle.Italic,
                                color = cs.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    is MdBlock.Code -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = cs.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column {
                                Row(
                                    Modifier.fillMaxWidth().background(cs.surfaceContainerHigh).padding(start = 14.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        block.lang.ifBlank { "code" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(
                                        onClick = {
                                            scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Code", block.code))) }
                                            Browser.host?.snack("Code copied")
                                        },
                                        modifier = Modifier.size(36.dp),
                                    ) { MIcon(Sym.ContentCopy, "Copy code", Modifier.size(16.dp), tint = cs.onSurfaceVariant) }
                                }
                                Text(
                                    block.code,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, lineHeight = 19.sp),
                                    color = cs.onSurface,
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(14.dp),
                                )
                            }
                        }
                    }

                    is MdBlock.Table -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = cs.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.horizontalScroll(rememberScrollState()).padding(10.dp)) {
                                Row(Modifier.padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    block.headers.forEach { h ->
                                        Text(
                                            inlineMarkdown(h, cs.primary, cs.surfaceContainerHighest),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = cs.onSurface,
                                            modifier = Modifier.widthIn(min = 84.dp, max = 220.dp),
                                        )
                                    }
                                }
                                HorizontalDivider(color = cs.outlineVariant)
                                block.rows.forEach { row ->
                                    Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        row.forEach { cell ->
                                            Text(
                                                inlineMarkdown(cell, cs.primary, cs.surfaceContainerHighest),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = cs.onSurface,
                                                modifier = Modifier.widthIn(min = 84.dp, max = 220.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    MdBlock.Rule -> HorizontalDivider(color = cs.outlineVariant, modifier = Modifier.padding(vertical = 4.dp))
                }
            }
        }
    }
}

private fun parseMarkdown(raw: String): List<MdBlock> {
    val lines = raw.replace("\r\n", "\n").lines()
    val out = ArrayList<MdBlock>()
    var i = 0
    val para = StringBuilder()

    fun flushPara() {
        val text = para.toString().trim()
        if (text.isNotEmpty()) out += MdBlock.Paragraph(text)
        para.clear()
    }

    while (i < lines.size) {
        val line = lines[i]
        val trim = line.trim()

        // Fenced code block
        if (trim.startsWith("```")) {
            flushPara()
            val lang = trim.removePrefix("```").trim()
            val code = StringBuilder()
            i++
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                if (code.isNotEmpty()) code.append('\n')
                code.append(lines[i])
                i++
            }
            if (i < lines.size) i++
            out += MdBlock.Code(lang, code.toString())
            continue
        }

        // Blank line
        if (trim.isEmpty()) {
            flushPara()
            i++
            continue
        }

        // Horizontal rule
        if (Regex("^([-*_])\\1{2,}$").matches(trim)) {
            flushPara()
            out += MdBlock.Rule
            i++
            continue
        }

        // Table: header line with pipes followed by separator line like |---|---|
        if (trim.contains('|') && i + 1 < lines.size && isTableDivider(lines[i + 1].trim())) {
            flushPara()
            val headers = splitTableRow(trim)
            i += 2
            val rows = ArrayList<List<String>>()
            while (i < lines.size && lines[i].trim().contains('|') && lines[i].trim().isNotEmpty()) {
                rows += splitTableRow(lines[i].trim())
                i++
            }
            out += MdBlock.Table(headers, rows)
            continue
        }

        // Headings
        val heading = Regex("^(#{1,4})\\s+(.+)$").matchEntire(trim)
        if (heading != null) {
            flushPara()
            out += MdBlock.Heading(heading.groupValues[1].length, heading.groupValues[2].trim())
            i++
            continue
        }

        // Blockquote
        if (trim.startsWith("> ")) {
            flushPara()
            out += MdBlock.Quote(trim.removePrefix("> ").trim())
            i++
            continue
        }

        // Unordered list
        val bullet = Regex("^[-*•]\\s+(.+)$").matchEntire(trim)
        if (bullet != null) {
            flushPara()
            out += MdBlock.Bullet(bullet.groupValues[1].trim())
            i++
            continue
        }

        // Ordered list
        val num = Regex("^(\\d+)[.)]\\s+(.+)$").matchEntire(trim)
        if (num != null) {
            flushPara()
            out += MdBlock.Numbered(num.groupValues[1], num.groupValues[2].trim())
            i++
            continue
        }

        if (para.isNotEmpty()) para.append('\n')
        para.append(line)
        i++
    }
    flushPara()
    return out
}

private fun isTableDivider(line: String): Boolean =
    line.contains('-') && Regex("^\\|?\\s*:?-{2,}:?\\s*(\\|\\s*:?-{2,}:?\\s*)+\\|?$").matches(line)

private fun splitTableRow(line: String): List<String> =
    line.trim().removePrefix("|").removeSuffix("|").split('|').map { it.trim() }

private fun inlineMarkdown(text: String, accent: Color, codeBg: Color): AnnotatedString = buildAnnotatedString {
    var i = 0
    val n = text.length
    while (i < n) {
        when {
            // Inline code `...`
            text[i] == '`' -> {
                val end = text.indexOf('`', i + 1)
                if (end > i + 1) {
                    pushStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg, fontSize = 13.5.sp))
                    append(" ${text.substring(i + 1, end)} ")
                    pop()
                    i = end + 1
                } else { append('`'); i++ }
            }
            // Bold **...**
            text.startsWith("**", i) -> {
                val end = text.indexOf("**", i + 2)
                if (end > i + 2) {
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                    append(text.substring(i + 2, end))
                    pop()
                    i = end + 2
                } else { append("**"); i += 2 }
            }
            // Strikethrough ~~...~~
            text.startsWith("~~", i) -> {
                val end = text.indexOf("~~", i + 2)
                if (end > i + 2) {
                    pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                    append(text.substring(i + 2, end))
                    pop()
                    i = end + 2
                } else { append("~~"); i += 2 }
            }
            // Italic *...* or _..._
            (text[i] == '*' || text[i] == '_') && (i == 0 || text[i - 1].isWhitespace() || text[i - 1] in "([\"'") -> {
                val marker = text[i]
                val end = text.indexOf(marker, i + 1)
                if (end > i + 1 && !text[i + 1].isWhitespace()) {
                    pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                    append(text.substring(i + 1, end))
                    pop()
                    i = end + 1
                } else { append(marker); i++ }
            }
            // Link [label](url)
            text[i] == '[' -> {
                val mid = text.indexOf("](", i + 1)
                val end = if (mid > i) text.indexOf(')', mid + 2) else -1
                if (mid > i + 1 && end > mid + 2) {
                    pushStyle(SpanStyle(color = accent, textDecoration = TextDecoration.Underline))
                    append(text.substring(i + 1, mid))
                    pop()
                    i = end + 1
                } else { append('['); i++ }
            }
            else -> {
                append(text[i])
                i++
            }
        }
    }
}
