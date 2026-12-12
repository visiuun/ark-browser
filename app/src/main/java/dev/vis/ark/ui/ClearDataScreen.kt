@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package dev.vis.ark.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.vis.ark.browser.Browser
import dev.vis.ark.browser.Downloads
import dev.vis.ark.browser.Engine
import dev.vis.ark.data.HistoryStore
import dev.vis.ark.data.Prefs
import dev.vis.ark.net.Net
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.mozilla.geckoview.StorageController
import kotlin.coroutines.resume

enum class ClearTimeRange(val label: String, val durationMs: Long) {
    Last15Minutes("Last 15 minutes", 15L * 60_000L),
    LastHour("Last hour", 60L * 60_000L),
    Last24Hours("Last 24 hours", 24L * 60L * 60_000L),
    Last7Days("Last 7 days", 7L * 24L * 60L * 60_000L),
    Last4Weeks("Last 4 weeks", 28L * 24L * 60L * 60_000L),
    AllTime("All time", -1L),
    ;

    fun cutoffMs(now: Long = System.currentTimeMillis()): Long =
        if (durationMs < 0L) 0L else (now - durationMs).coerceAtLeast(1L)
}

/**
 * Full-screen Clear Browsing Data page under History.
 * Supports Chrome-style time range selection, accurate time-ranged deletion where supported,
 * and transparent communication of GeckoView's engine-wide clearing limitation for cookies/cache/permissions.
 */
@Composable
fun ClearDataScreen(onBack: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()

    var rangeIdx by rememberSaveable { mutableIntStateOf(Prefs.clearTimeRange.coerceIn(0, ClearTimeRange.entries.lastIndex)) }
    val range = ClearTimeRange.entries[rangeIdx]
    val partialRange = range != ClearTimeRange.AllTime

    var clearHistory by rememberSaveable { mutableStateOf(true) }
    var clearCookies by rememberSaveable { mutableStateOf(true) }
    var clearCache by rememberSaveable { mutableStateOf(true) }
    var clearDownloads by rememberSaveable { mutableStateOf(false) }
    var clearPermissions by rememberSaveable { mutableStateOf(false) }
    var clearTabs by rememberSaveable { mutableStateOf(false) }

    var showRangeDialog by remember { mutableStateOf(false) }
    var showConfirmDialog by remember { mutableStateOf(false) }
    var clearing by remember { mutableStateOf(false) }

    var historyCount by remember { mutableStateOf<Int?>(null) }
    val cutoffPreview = remember(rangeIdx, HistoryStore.version.intValue) { range.cutoffMs() }
    val closedCount = remember(cutoffPreview, Browser.closed.size) {
        if (cutoffPreview <= 0L) Browser.closed.size else Browser.closed.count { it.at >= cutoffPreview }
    }
    val downloadCount = remember(cutoffPreview, Downloads.items.size) { Downloads.countSince(cutoffPreview) }
    val tabCount = remember(cutoffPreview, Browser.tabs.size) {
        if (cutoffPreview <= 0L) Browser.tabs.size else Browser.tabs.count { it.lastUsed >= cutoffPreview }
    }

    LaunchedEffect(cutoffPreview, HistoryStore.version.intValue) {
        historyCount = withContext(Dispatchers.IO) { runCatching { HistoryStore.countSince(cutoffPreview) }.getOrDefault(0) }
    }

    val anySelected = clearHistory || clearCookies || clearCache || clearDownloads || clearPermissions || clearTabs
    val engineWideSelected = partialRange && (clearCookies || clearCache || clearPermissions)

    BackHandler(enabled = clearing) {}

    fun runClear() {
        if (clearing || !anySelected) return
        clearing = true
        val cutoff = range.cutoffMs()
        scope.launch {
            try {
                if (clearHistory) {
                    suspendCancellableCoroutine { cont ->
                        HistoryStore.deleteSince(cutoff) { if (cont.isActive) cont.resume(Unit) }
                    }
                    Browser.forgetClosedSince(cutoff)
                }
                if (clearCache) {
                    Net.clearDiskSince(cutoff)
                }
                if (clearDownloads) {
                    Downloads.clearSince(cutoff)
                }
                if (clearTabs) {
                    Browser.closeSince(cutoff)
                }
                var flags = 0L
                if (clearCookies) {
                    flags = flags or StorageController.ClearFlags.COOKIES or
                        StorageController.ClearFlags.DOM_STORAGES or
                        StorageController.ClearFlags.AUTH_SESSIONS
                }
                if (clearCache) {
                    flags = flags or StorageController.ClearFlags.ALL_CACHES
                }
                if (clearPermissions) {
                    flags = flags or StorageController.ClearFlags.PERMISSIONS
                }
                if (flags != 0L) {
                    suspendCancellableCoroutine { cont ->
                        Engine.runtime.storageController.clearData(flags).accept(
                            { if (cont.isActive) cont.resume(Unit) },
                            { if (cont.isActive) cont.resume(Unit) },
                        )
                    }
                }
                Browser.host?.snack("Browsing data cleared (${range.label.lowercase()})")
                clearing = false
                onBack()
            } catch (e: Exception) {
                clearing = false
                Browser.host?.snack("Couldn't clear some data: ${e.message ?: "unknown error"}")
            }
        }
    }

    FullScreen("Clear browsing data", onBack = { if (!clearing) onBack() }) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .navigationBarsPadding()
                .padding(bottom = 36.dp),
        ) {
            SectionLabel("Time range")
            Surface(
                onClick = { if (!clearing) showRangeDialog = true },
                shape = RoundedCornerShape(rd(28.dp)),
                color = cs.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth().testTag("clear_data_time_range"),
            ) {
                Row(
                    Modifier.heightIn(min = 60.dp).padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MIcon(Sym.Schedule, null, tint = cs.primary)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Time range", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                        Text(range.label, style = MaterialTheme.typography.titleMedium)
                    }
                    MIcon(Sym.KeyboardArrowDown, "Select time range", tint = cs.onSurfaceVariant)
                }
            }

            SectionLabel("Data to clear")
            val historySubtitle = buildString {
                val pages = historyCount
                if (pages != null) append(if (pages == 1) "1 visited page" else "$pages visited pages")
                else append("Visited pages")
                if (closedCount > 0) append(" · $closedCount recently closed")
            }
            ClearCategoryRow(
                title = "Browsing history",
                subtitle = historySubtitle,
                checked = clearHistory,
                enabled = !clearing,
                index = 0,
                count = 6,
                testTag = "clear_cat_history",
                onToggle = { clearHistory = it },
            )
            ClearCategoryRow(
                title = "Cookies and site data",
                subtitle = if (partialRange) {
                    "Signs you out of most sites · Browser engine clears all cookies & site data (time range not supported by GeckoView)"
                } else {
                    "Signs you out of most sites and clears local site storage"
                },
                checked = clearCookies,
                enabled = !clearing,
                index = 1,
                count = 6,
                testTag = "clear_cat_cookies",
                onToggle = { clearCookies = it },
            )
            ClearCategoryRow(
                title = "Cached images and files",
                subtitle = if (partialRange) {
                    "Frees storage space · App cache uses time range; browser engine cache clears all items"
                } else {
                    "Frees storage space; sites may take slightly longer to load once"
                },
                checked = clearCache,
                enabled = !clearing,
                index = 2,
                count = 6,
                testTag = "clear_cat_cache",
                onToggle = { clearCache = it },
            )
            ClearCategoryRow(
                title = "Download history",
                subtitle = "${if (downloadCount == 1) "1 entry" else "$downloadCount entries"} · Removes list entries only; downloaded files on your device are kept",
                checked = clearDownloads,
                enabled = !clearing,
                index = 3,
                count = 6,
                testTag = "clear_cat_downloads",
                onToggle = { clearDownloads = it },
            )
            ClearCategoryRow(
                title = "Site permissions and settings",
                subtitle = if (partialRange) {
                    "Location, camera, notifications · Browser engine clears all saved permissions"
                } else {
                    "Resets site permissions like location, camera, microphone, and notifications"
                },
                checked = clearPermissions,
                enabled = !clearing,
                index = 4,
                count = 6,
                testTag = "clear_cat_permissions",
                onToggle = { clearPermissions = it },
            )
            ClearCategoryRow(
                title = "Open tabs",
                subtitle = if (tabCount == 1) "1 matching open tab" else "$tabCount matching open tabs",
                checked = clearTabs,
                enabled = !clearing,
                index = 5,
                count = 6,
                testTag = "clear_cat_tabs",
                onToggle = { clearTabs = it },
            )

            Spacer(Modifier.height(14.dp))
            Surface(
                shape = RoundedCornerShape(rd(24.dp)),
                color = cs.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
                    MIcon(Sym.Shield, null, Modifier.size(20.dp), tint = cs.primary)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "Saved passwords, passkeys, pinned sites, and downloaded files stored on your device are never deleted.",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
            }

            if (clearing) {
                Spacer(Modifier.height(14.dp))
                LinearWavyProgressIndicator(Modifier.fillMaxWidth())
            }

            Spacer(Modifier.height(22.dp))
            Button(
                enabled = anySelected && !clearing,
                onClick = { showConfirmDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = cs.onError),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("clear_data_submit_button"),
            ) {
                MIcon(Sym.DeleteSweep, null)
                Spacer(Modifier.width(8.dp))
                Text(if (clearing) "Clearing…" else "Clear data")
            }
        }
    }

    if (showRangeDialog) {
        AlertDialog(
            onDismissRequest = { showRangeDialog = false },
            properties = arkDialogProperties(),
            icon = { MIcon(Sym.Schedule, null) },
            title = { Text("Time range") },
            text = {
                Column {
                    ClearTimeRange.entries.forEachIndexed { idx, opt ->
                        val selected = idx == rangeIdx
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(CircleShape)
                                .selectable(selected = selected, role = Role.RadioButton) {
                                    rangeIdx = idx
                                    Prefs.clearTimeRange = idx
                                    showRangeDialog = false
                                }
                                .heightIn(min = 48.dp)
                                .padding(horizontal = 4.dp)
                                .testTag("time_range_option_$idx"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = selected, onClick = null)
                            Spacer(Modifier.width(10.dp))
                            Text(opt.label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showRangeDialog = false }) { Text("Cancel") } },
        )
    }

    if (showConfirmDialog) {
        val chosen = buildList {
            if (clearHistory) add("Browsing history")
            if (clearCookies) add("Cookies & site data")
            if (clearCache) add("Cached images & files")
            if (clearDownloads) add("Download history")
            if (clearPermissions) add("Site permissions")
            if (clearTabs) add("Open tabs")
        }
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            properties = arkDialogProperties(),
            icon = { MIcon(Sym.DeleteSweep, null, tint = cs.error) },
            title = { Text("Clear browsing data?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Time range: ${range.label}")
                    Text("Selected: ${chosen.joinToString(", ")}. This can't be undone.")
                    if (engineWideSelected) {
                        Text(
                            "Note: GeckoView clears all cookies, engine cache, and site permissions regardless of the selected time range.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmDialog = false
                        runClear()
                    },
                    modifier = Modifier.testTag("clear_data_confirm_button"),
                ) { Text("Clear", color = cs.error) }
            },
            dismissButton = { TextButton(onClick = { showConfirmDialog = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ClearCategoryRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    index: Int,
    count: Int,
    testTag: String,
    onToggle: (Boolean) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = segmentShape(index, count),
        color = cs.surfaceContainerHighest,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 2.dp)
            .clip(segmentShape(index, count))
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onToggle)
            .testTag(testTag),
    ) {
        Row(
            Modifier.heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
        }
    }
}
