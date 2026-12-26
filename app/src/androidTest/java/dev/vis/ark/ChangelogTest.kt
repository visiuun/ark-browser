package dev.vis.ark

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.vis.ark.update.Changelog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ChangelogTest {
    @Test
    fun parsesHeadingsParagraphsAndNestedBullets() {
        val (new, old) = Changelog.parse("# Changelog\n\nIntro\n\n## 2.0.0 (2026-01-02)\n\nHello\n\n### New\n- One\n  - Two\n\n## 1.0.0\n\n- First\n")
        assertEquals("2.0.0", new.version)
        assertEquals("2026-01-02", new.date.toString())
        assertEquals(listOf(null, "New"), new.sections.map { it.title })
        assertEquals(listOf(1, 2), new.sections[1].lines.map { it.level })
        assertEquals(null, old.date)
        assertEquals("First", old.sections.single().lines.single().text)
    }

    @Test
    fun bundledChangelogStartsWithThisVersion() {
        val entries = Changelog.load(InstrumentationRegistry.getInstrumentation().targetContext)
        assertEquals(BuildConfig.VERSION_NAME, entries.first().version)
        assertEquals("1.0.0", entries.last().version)
        assertEquals(entries.size, entries.map { it.version }.toSet().size)
        assertTrue(entries.all { it.date != null && it.sections.isNotEmpty() })
    }
}
