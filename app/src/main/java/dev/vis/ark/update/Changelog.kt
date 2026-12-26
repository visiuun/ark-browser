package dev.vis.ark.update

import android.content.Context
import java.time.LocalDate

/** One version in the changelog, with its changes under the headings it was written with. */
data class ChangelogEntry(val version: String, val date: LocalDate?, val sections: List<Section>) {
    data class Section(val title: String?, val lines: List<Line>)

    /** [level] is 0 for a paragraph, 1 for a bullet and 2 for a bullet below another one. */
    data class Line(val text: String, val level: Int)
}

/** Reads CHANGELOG.md from the repository root, which the build copies into Ark's assets. */
object Changelog {
    private val VERSION = Regex("""^## (\S+)(?: \((\d{4}-\d{2}-\d{2})\))?\s*$""")

    fun load(ctx: Context): List<ChangelogEntry> =
        parse(ctx.assets.open("CHANGELOG.md").bufferedReader().use { it.readText() })

    fun parse(markdown: String): List<ChangelogEntry> {
        val entries = mutableListOf<ChangelogEntry>()
        var title: String? = null
        var lines = mutableListOf<ChangelogEntry.Line>()

        fun endSection() {
            if (lines.isNotEmpty()) {
                val last = entries.removeAt(entries.lastIndex)
                entries += last.copy(sections = last.sections + ChangelogEntry.Section(title, lines))
            }
            title = null
            lines = mutableListOf()
        }

        for (raw in markdown.lines()) {
            val line = raw.trim()
            val version = VERSION.find(line)
            when {
                version != null -> {
                    endSection()
                    entries += ChangelogEntry(version.groupValues[1], runCatching { LocalDate.parse(version.groupValues[2]) }.getOrNull(), emptyList())
                }
                // Everything above the first version is the file's own introduction.
                entries.isEmpty() || line.isEmpty() -> {}
                line.startsWith("### ") -> { endSection(); title = line.removePrefix("### ") }
                line.startsWith("- ") -> lines += ChangelogEntry.Line(line.removePrefix("- "), if (raw.startsWith("  ")) 2 else 1)
                else -> lines += ChangelogEntry.Line(line, 0)
            }
        }
        endSection()
        return entries
    }
}
