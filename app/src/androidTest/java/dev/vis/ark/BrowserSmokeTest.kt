package dev.vis.ark

import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.vis.ark.browser.Browser
import dev.vis.ark.browser.DevTools
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * The real app end to end: another app hands Ark a link, the page loads in a new tab, and the tab list on disk
 * (written off the main thread) holds it, ready to be restored on the next start.
 */
@RunWith(AndroidJUnit4::class)
class BrowserSmokeTest {
    private val inst get() = InstrumentationRegistry.getInstrumentation()

    private fun <T> onMain(block: () -> T): T {
        var r: Result<T>? = null
        inst.runOnMainSync { r = runCatching(block) }
        return r!!.getOrThrow()
    }

    private fun waitFor(what: String, timeoutMs: Long = 45_000, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (onMain(cond)) return
            Thread.sleep(100)
        }
        throw AssertionError("Timed out waiting for $what")
    }

    private fun page(title: String) =
        "data:text/html;charset=utf-8," + Uri.encode("<!doctype html><title>$title</title><h1>$title</h1><a href='#x'>link</a>")

    @Test fun linkFromAnotherAppLoadsAndIsSaved() {
        val title = "ArkSmoke${System.nanoTime()}"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(page(title)))
            .setClassName(inst.targetContext, BrowserActivity::class.java.name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ActivityScenario.launch<BrowserActivity>(intent).use {
            waitFor("the page to load") { Browser.tabs.any { t -> t.title == title && !t.loading && t.progress == 100 } }
            val tab = onMain { Browser.tabs.first { t -> t.title == title } }
            assertEquals(tab.id, onMain { Browser.currentId })

            // A second tab, then back: switching keeps both alive and the right one current.
            val second = "ArkSmoke2-${System.nanoTime()}"
            onMain { Browser.newTab(page(second)) }
            waitFor("the second tab") { Browser.tabs.any { t -> t.title == second && !t.loading } }
            onMain { Browser.select(tab) }
            assertEquals(tab.id, onMain { Browser.currentId })

            onMain { Browser.saveNow(sync = true) }
            val saved = File(inst.targetContext.filesDir, "session/tabs.json")
            assertTrue("session/tabs.json written", saved.exists())
            val o = JSONObject(saved.readText())
            val arr = o.getJSONArray("tabs")
            val titles = (0 until arr.length()).map { arr.getJSONObject(it).getString("title") }
            assertTrue(titles.toString(), title in titles && second in titles)
            assertEquals(tab.id, o.getLong("current"))

            // Closing both leaves no trace of them in the saved list.
            onMain { Browser.tabs.filter { t -> t.title == title || t.title == second }.forEach { t -> Browser.close(t, undoable = false) } }
            onMain { Browser.saveNow(sync = true) }
            assertTrue(!saved.readText().contains(title))
        }
    }

    @Test fun backgroundTabsUnloadAndComeBack() {
        ActivityScenario.launch(BrowserActivity::class.java).use {
            val made = onMain { (1..9).map { i -> Browser.newTab(page("Unload$i"), select = true) } }
            waitFor("pages and their saved state") { made.all { t -> !t.loading && t.progress == 100 && t.state != null } }
            onMain { Browser.select(made.last()); Browser.sleepCheck(2) } // as when Android reports low memory
            val live = onMain { made.count { t -> t.session != null } }
            assertTrue("live sessions: $live", live == 1) // only the tab in front stays awake
            val unloaded = onMain { made.first { t -> t.session == null } }
            onMain { Browser.select(unloaded) }
            waitFor("the unloaded tab to come back") { unloaded.session != null && !unloaded.loading && unloaded.title == "Unload1" }
            onMain { made.forEach { t -> Browser.close(t, undoable = false) } }
        }
    }

    @Test fun manyTabsOpenAndCloseWithoutCrashing() {
        ActivityScenario.launch(BrowserActivity::class.java).use {
            val made = onMain { (1..12).map { i -> Browser.newTab(page("Stress$i"), select = i % 3 == 0) } }
            waitFor("all pages") { made.all { t -> !t.loading && t.progress == 100 } }
            onMain { made.shuffled().forEach { t -> Browser.close(t, undoable = false) } }
            assertTrue(onMain { made.none { t -> t in Browser.tabs } })
        }
    }

    /** Two tabs on one address: the tools have to belong to the one on screen, and leave nothing running behind. */
    @Test fun devToolsBelongToTheTabOnScreen() {
        ActivityScenario.launch(BrowserActivity::class.java).use {
            val page = page("Tools${System.nanoTime()}")
            val tabs = (1..2).map { val t = onMain { Browser.newTab(page, select = true) }; waitFor("a page") { !t.loading && t.progress == 100 }; t }
            for (tab in tabs) {
                onMain { Browser.select(tab) }
                Thread.sleep(2_500) // the tab that was left goes to sleep a moment later
                val tools = onMain { DevTools.open(tab); DevTools.current!! }
                waitFor("the tools to connect") { tools.state != DevTools.State.Connecting }
                assertEquals(DevTools.State.Ready, onMain { tools.state })
                onMain { tools.run("document.visibilityState + 1") }
                waitFor("an answer") { tools.log.any { l -> l.level == DevTools.Level.Result } }
                assertTrue(onMain { tools.log.last { l -> l.level == DevTools.Level.Result }.parts.first().text.contains("visible1") })
                onMain { tools.openElements() }
                waitFor("the page's elements") { tools.root?.children?.firstOrNull { n -> n.type == 1 }?.children?.firstOrNull { n -> n.name == "body" }?.children?.any { n -> n.name == "h1" } == true }
                onMain { DevTools.shut() }
                assertEquals(null, onMain { DevTools.current })
            }
            onMain { tabs.forEach { t -> Browser.close(t, undoable = false) } }
        }
    }

    /** Needs a connection: badssl.com serves certificates that are wrong on purpose. */
    @Test fun badCertificateCanBeVisitedAnyway() {
        ActivityScenario.launch(BrowserActivity::class.java).use {
            val url = "https://self-signed.badssl.com/"
            val tab = onMain { Browser.newTab(url, select = true) }
            waitFor("the certificate error") { tab.failedUri == url && !tab.loading }
            onMain { tab.session!!.loadUri("javascript:void(document.getElementById('visit').click())") }
            waitFor("the site itself") { tab.failedUri == null && !tab.loading && tab.title.contains("badssl.com") }
            assertEquals(url, onMain { tab.url })
            assertTrue("not shown as secure", !onMain { tab.isSecure })
            onMain { Browser.close(tab, undoable = false) }
        }
    }
}
