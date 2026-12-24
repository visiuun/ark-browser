package dev.vis.ark

import androidx.compose.animation.core.VectorConverter
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.vis.ark.browser.PickedFiles
import dev.vis.ark.browser.Tab
import dev.vis.ark.ui.InterfaceDensity
import dev.vis.ark.ui.spinDelta
import dev.vis.ark.ui.stackSpin
import dev.vis.ark.ui.uprightAhead
import dev.vis.ark.ui.thumbOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class IssueRegressionTest {
    @Test fun compactInterfaceKeepsFullSizeMenuText() {
        val system = Density(3f, 1f)
        val compact = InterfaceDensity(system, layout = 0.75f, text = 1f)
        val larger = InterfaceDensity(system, layout = 0.75f, text = 1.25f)
        assertEquals(54f, with(compact) { 24.dp.toPx() }, 0.01f)
        assertEquals(54f, with(larger) { 24.dp.toPx() }, 0.01f)
        assertEquals(48f, with(compact) { 16.sp.toPx() }, 0.01f)
        assertEquals(60f, with(larger) { 16.sp.toPx() }, 0.01f)
    }

    @Test fun interfaceTextRespectsSystemScalingAcrossLayoutSizes() {
        val system = Density(2.625f, 1.5f)
        for (layout in listOf(0.75f, 1f, 1.25f)) {
            for (text in listOf(0.75f, 1f, 1.25f)) {
                val ui = InterfaceDensity(system, layout, text)
                for (size in listOf(12.sp, 22.sp, 36.sp)) {
                    assertEquals(with(system) { size.toPx() } * text, with(ui) { size.toPx() }, 0.01f)
                    assertEquals(size.value, with(ui) { size.toDp().toSp().value }, 0.01f)
                }
            }
        }
    }

    @Test fun pickerKeepsBothFilesWithTheSameName() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = File(ctx.cacheDir, UUID.randomUUID().toString())
        try {
            val uris = Array(2) { i ->
                val source = File(dir, "$i/backup.txt")
                source.parentFile!!.mkdirs()
                source.writeText("backup $i")
                FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", source)
            }
            val copies = PickedFiles.copySelection(ctx, uris, File(dir, "out"))
            assertEquals(2, copies.size)
            copies.forEachIndexed { i, uri ->
                assertEquals("file", uri.scheme)
                val file = File(uri.path!!)
                assertEquals("backup.txt", file.name)
                assertEquals("backup $i", file.readText())
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun spinnerTracksTheRimAndIgnoresSwipesThroughTheHub() {
        val right = Offset(80f, 0f)
        val bottom = Offset(0f, 80f)
        assertEquals(90f, spinDelta(right, bottom, 10f), 0.01f)
        assertEquals(-90f, spinDelta(bottom, right, 10f), 0.01f)
        assertEquals(0f, spinDelta(right, -right, 10f), 0f)
        assertEquals(0f, spinDelta(Offset.Zero, right, 10f), 0f)
        assertTrue(spinDelta(Offset(-80f, 1f), Offset(-80f, -1f), 10f) in 1f..2f)
    }

    @Test fun aFlickFarFromTheSpinnerTurnsItAsFastAsOneAtItsRim() {
        val near = spinDelta(Offset(90f, -5f), Offset(90f, 5f), 10f, 90f)
        assertEquals(near, spinDelta(Offset(600f, -5f), Offset(600f, 5f), 10f, 90f), 0.2f)
    }

    @Test fun flicksTheSameWayAddUpAndOneBackBrakes() {
        assertTrue(stackSpin(1000f, 0.1f, 1000f) > 1800f)
        assertTrue(stackSpin(1000f, 0.1f, -500f) in 300f..500f)
        assertTrue(stackSpin(1000f, 0.1f, -2000f) < 0f)
        assertTrue(stackSpin(5000f, 0f, 3600f) <= 5400f)
    }

    /** Followed frame by frame: a slowing logo never turns back, and stops upright. */
    @Test fun slowingSpinnerRollsOnToUpright() {
        for (sign in listOf(1f, -1f)) for (from in 0 until 360 step 7) {
            val v = 150f * sign
            val (to, spec) = uprightAhead(from.toFloat(), v)
            assertEquals(0f, to % 360f, 0f)
            val anim = androidx.compose.animation.core.TargetBasedAnimation(
                spec, Float.VectorConverter, from.toFloat(), to, v,
            )
            var last = from.toFloat()
            for (ms in 0L..anim.durationNanos / 1_000_000 step 16) {
                val a = anim.getValueFromNanos(ms * 1_000_000)
                assertTrue("from $from at $ms ms: $last to $a", (a - last) * sign >= -0.5f)
                last = a
            }
        }
    }

    @Test fun pinsCanBePutInAnotherOrder() {
        val prefs = dev.vis.ark.data.Prefs
        prefs.init(androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext)
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val before = prefs.visiblePins()
            val mine = listOf("a", "b", "c", "d").map { "https://$it.order.test/" }
            mine.forEach { prefs.addPin(it, it) }
            fun order() = prefs.visiblePins().map { it.url }.filter { it in mine }
            fun pin(i: Int) = prefs.visiblePins().first { it.url == mine[i] }
            prefs.movePin(pin(0), pin(2))
            assertEquals(listOf(1, 2, 0, 3).map { mine[it] }, order())
            prefs.movePin(pin(3), pin(1))
            assertEquals(listOf(3, 1, 2, 0).map { mine[it] }, order())
            mine.indices.forEach { prefs.removePin(pin(it)) }
            assertEquals(before, prefs.visiblePins())
        }
    }

    /** Laid out from the bottom up, so the first is the one nearest the thumb. */
    @Test fun listFromTheBottomStartsWithTheTabUsedLast() {
        fun tab(id: Long, used: Long, pin: Boolean = false) = Tab(id, false, "https://example.com/$id").apply { lastUsed = used; pinned = pin }
        val tabs = listOf(tab(1, used = 50, pin = true), tab(2, used = 10), tab(3, used = 40), tab(4, used = 20))
        assertEquals(listOf(3L, 4L, 2L, 1L), thumbOrder(tabs).map { it.id })
    }
}
