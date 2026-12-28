package dev.vis.ark

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.vis.ark.browser.Ai
import dev.vis.ark.browser.DevTools
import dev.vis.ark.browser.Engine
import dev.vis.ark.browser.Search
import dev.vis.ark.browser.Summarizer
import dev.vis.ark.data.Prefs
import dev.vis.ark.data.Saved
import dev.vis.ark.data.Vault
import dev.vis.ark.ui.MenuLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Address bar, Secure DNS, summaries and password import/export: the logic that decides what a page or setting does. */
@RunWith(AndroidJUnit4::class)
class LogicTest {
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before fun setUp() {
        Prefs.init(ctx)
        Vault.init(ctx)
    }

    @Test fun freeAiReplacesPollinations() {
        val before = Prefs.aiProvider to Prefs.aiModel
        try {
            // Someone updating from the Pollinations days, with a model name left over.
            Prefs.aiProvider = "pollinations"; Prefs.aiModel = "openai"
            assertTrue(Ai.isFree && Ai.ready())
            assertEquals("kilo-auto/free", Ai.model)
            val reply = kotlinx.coroutines.runBlocking { Ai.chat("Answer with the number only.", "What is 7312 plus 4471?") }
            assertTrue(reply.text, reply.text.replace(Regex("\\D"), "").contains("11783"))
            assertTrue(Ai.label(reply.model), Ai.label(reply.model).contains("Kilo"))
        } finally { Prefs.aiProvider = before.first; Prefs.aiModel = before.second }
    }

    @Test fun aiErrorsAreReadInBothShapes() {
        assertEquals("No such model", Ai.errorDetail("""{"error":{"message":"No such model","code":400}}"""))
        assertEquals("None free", Ai.errorDetail("""{"error":"None free","error_type":"x","message":"None free"}"""))
        assertEquals("Oops", Ai.errorDetail("""{"error":"Oops"}"""))
        assertNull(Ai.errorDetail("<html>502</html>"))
    }

    @Test fun typedAddressesBecomeUrls() {
        assertEquals("https://example.com", Search.resolve("example.com"))
        assertEquals("https://example.com/a?b=c", Search.resolve("  example.com/a?b=c "))
        assertEquals("http://localhost:8080", Search.resolve("localhost:8080"))
        assertEquals("http://192.168.1.1", Search.resolve("192.168.1.1"))
        assertEquals("https://kagi.com/x", Search.resolve("https://kagi.com/x"))
        assertEquals("about:config", Search.resolve("about:config"))
        assertTrue(Search.isUrlLike("sub.domain.co.uk"))
        assertFalse(Search.isUrlLike("hello world"))
        assertFalse(Search.isUrlLike("word"))
    }

    @Test fun searchesGoToTheSearchEngineAndBack() {
        val url = Search.resolve("how fast is ark?")
        assertTrue(url, url.startsWith(Search.engine.template.substringBefore("%s")))
        assertEquals("how fast is ark?", Search.queryOf(url))
        assertNull(Search.queryOf("https://example.com/?q=nope"))
    }

    @Test fun secureDnsAddressesAreValidated() {
        assertTrue(Engine.validDoh("https://dns.quad9.net/dns-query"))
        assertTrue(Engine.validDoh("  https://1.1.1.1/dns-query "))
        assertFalse(Engine.validDoh("http://dns.quad9.net/dns-query"))
        assertFalse(Engine.validDoh("dns.quad9.net"))
        assertFalse(Engine.validDoh(""))
        assertFalse(Engine.validDoh("https://"))
    }

    @Test fun onDeviceSummaryPicksSentences() {
        val text = (1..12).joinToString(" ") { "Sentence number $it talks about the Ark browser engine and how quickly pages render on phones." } +
            "\nAn unrelated closing remark about weather."
        val s = Summarizer.summarize(text, listOf("Speed"), links = 3)
        assertTrue(s.bullets.isNotEmpty())
        assertTrue(s.bullets.size <= 6)
        assertTrue(s.words > 100)
        assertTrue(s.keywords.isNotEmpty())
        assertTrue(Summarizer.summarize("").bullets.isEmpty())
    }

    @Test fun passwordCsvRoundTrip() {
        val site = "ark-test-${System.nanoTime()}.invalid"
        try {
            val csv = "url,username,password\r\nhttps://$site/login,alice,\"p,w\"\"1\"\r\n$site,,skipped-no-user-ok\r\nhttps://$site,bob,\r\n"
            assertEquals(2, Vault.importCsv(csv))
            val mine = Vault.logins.filter { it.host == site }
            assertEquals(setOf("alice", ""), mine.map { it.username }.toSet())
            assertEquals("p,w\"1", mine.first { it.username == "alice" }.password)
            assertEquals("https://$site", mine.first { it.username == "alice" }.origin)
            val out = Vault.exportCsv()
            assertTrue(out.contains("\"https://$site\",\"alice\",\"p,w\"\"1\""))
            // Importing the export again updates in place instead of duplicating.
            Vault.importCsv(out)
            assertEquals(2, Vault.logins.count { it.host == site })
        } finally {
            Vault.logins.filter { it.host == site }.map { it.guid }.forEach { Vault.deleteLogin(it) }
        }
    }

    @Test fun bookmarkFilesAreReadAndWritten() {
        val html = """<!DOCTYPE NETSCAPE-Bookmark-file-1><H1>Bookmarks</H1>
            <DL><p>
              <DT><H3 ADD_DATE="1">Work &amp; play</H3>
              <DL><p>
                <DT><A HREF="https://a.example/?x=1&amp;y=2" ADD_DATE="1">A &lt;one&gt;</A>
                <DT><H3>Deep</H3>
                <DL><p><DT><A ICON="data:x" HREF="http://b.example/">B&#39;s</A></DL><p>
              </DL><p>
              <DT><A HREF="https://c.example/">Loose</A>
              <DT><A HREF="javascript:alert(1)">Script</A>
            </DL>"""
        val got = Saved.parse(html)
        assertEquals(listOf("https://a.example/?x=1&y=2", "http://b.example/", "https://c.example/"), got.map { it.url })
        assertEquals(listOf("Work & play", "Work & play / Deep", ""), got.map { it.folder })
        assertEquals(listOf("A <one>", "B's", "Loose"), got.map { it.title })
        // What Ark writes, Ark (and every other browser) reads back.
        assertEquals(got.map { Triple(it.url, it.title, it.folder) }.toSet(), Saved.parse(Saved.html(got)).map { Triple(it.url, it.title, it.folder) }.toSet())
    }

    @Test fun devToolsShowTheSitesOwnColours() {
        assertEquals("color: red; margin: 0", DevTools.bare("color: var(--rf_t_ff0000,red); margin: 0"))
        assertEquals("a{color:rgb(1, 2, 3)}", DevTools.unarked("a{color:var(--rf_t_010203,rgb(1, 2, 3))}"))
        assertEquals("color: red;", DevTools.unarked("--rf_x: 1; color: red"))
        assertEquals("color: var(--mine, blue)", DevTools.unarked("color: var(--mine, blue)"))
        assertEquals(listOf("background: url(\"a;b\");", "color: red;"), DevTools.declarations("background: url(\"a;b\"); color: red"))
    }

    @Test fun lightPagesKeepTheStatusBarReadable() {
        val own = androidx.compose.ui.graphics.Color(0xFF1D1E22)
        val white = 0xFFFFFFFF.toInt(); val navy = 0xFF102040.toInt()
        assertEquals(own, dev.vis.ark.ui.barColor(androidx.compose.ui.graphics.Color(white), true, own))
        assertEquals(androidx.compose.ui.graphics.Color(navy), dev.vis.ark.ui.barColor(androidx.compose.ui.graphics.Color(navy), true, own))
        assertEquals(androidx.compose.ui.graphics.Color(white), dev.vis.ark.ui.barColor(androidx.compose.ui.graphics.Color(white), false, own))
        assertTrue(dev.vis.ark.ui.darkIconsOn(androidx.compose.ui.graphics.Color(white)))
        assertFalse(dev.vis.ark.ui.darkIconsOn(own))
    }

    @Test fun menuTilesFillTheirRows() {
        assertEquals(listOf(4, 4, 4, 4), MenuLayout.even((1..16).toList()).map { it.size })
        assertEquals(listOf(4, 3, 3, 3), MenuLayout.even((1..13).toList()).map { it.size })
        assertEquals((1..13).toList(), MenuLayout.even((1..13).toList()).flatten())
        assertTrue(MenuLayout.even(emptyList<Int>()).isEmpty())
    }

    @Test fun menuLayoutIsKeptAndReset() {
        val rows = Prefs.menuRows
        try {
            MenuLayout.rows = emptyList()
            assertTrue(MenuLayout.rows.isEmpty())
            MenuLayout.rows = listOf("find", "translate")
            assertEquals(listOf("find", "translate"), MenuLayout.rows)
            MenuLayout.rows = MenuLayout.ROWS
            assertEquals("", Prefs.menuRows)
        } finally { Prefs.menuRows = rows }
    }
}
