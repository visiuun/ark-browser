@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package dev.vis.ark.ui

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.vis.ark.MainActivity
import dev.vis.ark.browser.Browser
import dev.vis.ark.browser.Downloads
import dev.vis.ark.browser.Engine
import dev.vis.ark.browser.Search
import dev.vis.ark.data.HistoryEntry
import dev.vis.ark.data.HistoryStore
import dev.vis.ark.data.Prefs
import dev.vis.ark.net.Net
import dev.vis.ark.sync.FirefoxSync
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.mozilla.geckoview.StorageController
import java.text.DateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date

enum class Screen { None, Settings, History, Downloads, Extensions, Passwords, Sync, SyncedTabs }

@Composable
fun FullScreen(title: String, onBack: () -> Unit, actions: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 10.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { MIcon(Sym.ArrowBack, "Back") }
            Spacer(Modifier.weight(1f))
            actions()
        }
        Text(title, style = MaterialTheme.typography.displaySmall, modifier = Modifier.padding(start = 24.dp, top = 8.dp, bottom = 12.dp).semantics { heading() })
        Box(Modifier.weight(1f).fillMaxWidth()) { content() }
    }
}

// ======================================================================= Settings

@Composable
fun SettingsScreen(
    activity: MainActivity,
    state: androidx.compose.foundation.lazy.LazyListState = androidx.compose.foundation.lazy.rememberLazyListState(),
    onBack: () -> Unit,
    onOpen: (Screen) -> Unit,
) {
    var engineDialog by remember { mutableStateOf(false) }
    var dohDialog by remember { mutableStateOf(false) }
    var clearDialog by remember { mutableStateOf(false) }
    var fireOnDialog by remember { mutableStateOf(false) }
    var fireproofDialog by remember { mutableStateOf(false) }
    var burnDialog by remember { mutableStateOf(false) }
    var pinsDialog by remember { mutableStateOf(false) }
    var studio by remember { mutableStateOf(false) }
    val widgetSel = remember { mutableStateListOf<String>() }
    fun openPinsDialog() {
        widgetSel.clear()
        widgetSel.addAll(Prefs.widgetPinList())
        pinsDialog = true
    }
    val cs = MaterialTheme.colorScheme
    fun apply() = Engine.applySettings()
    LaunchedEffect(Unit) { Engine.refreshExtensions() }

    FullScreen("Settings", onBack) {
        LazyColumn(state = state, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 48.dp), modifier = Modifier.navigationBarsPadding()) {
            if (updatePending()) {
                item { UpdateCard(onOpenPage = { Browser.open(it, inNewTab = true); onBack() }) }
                item { Spacer(Modifier.height(12.dp)) }
            }
            if (activity.isDefaultBrowser) item {
                Surface(onClick = { activity.openDefaultBrowserSettings() }, shape = RoundedCornerShape(arkCorner(32.dp)), color = cs.surfaceContainerHighest, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        MIcon(Sym.Check, null, tint = cs.primary)
                        Spacer(Modifier.width(14.dp))
                        Text("Ark is your default browser", style = MaterialTheme.typography.titleMedium)
                    }
                }
            } else item {
                Surface(onClick = { activity.openDefaultBrowserSettings() }, shape = RoundedCornerShape(arkCorner(32.dp)), color = cs.primaryContainer, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                        // The real app icon: its background colour plus the adaptive foreground (72dp visible of 108dp).
                        Box(
                            Modifier.size(52.dp).clip(RoundedCornerShape(arkCorner(16.dp))).background(androidx.compose.ui.res.colorResource(dev.vis.ark.R.color.ic_bg)),
                            contentAlignment = Alignment.Center,
                        ) {
                            androidx.compose.foundation.Image(
                                androidx.compose.ui.res.painterResource(dev.vis.ark.R.drawable.ic_launcher_fg), null,
                                Modifier.requiredSize(78.dp),
                            )
                        }
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text("Make Ark your default browser", style = MaterialTheme.typography.titleMedium, color = cs.onPrimaryContainer)
                            Text("Open links from every app in Ark", style = MaterialTheme.typography.bodySmall, color = cs.onPrimaryContainer)
                        }
                    }
                }
            }

            item { SectionLabel("Appearance") }
            item {
                ChoiceGroup("Theme", listOf("System", "Light", "Dark"), Prefs.themeMode, index = 0, count = 6) {
                    Prefs.themeMode = it; apply()
                }
            }
            item { ToggleRow("OLED black", Prefs.oled, 1, 6, "Pure black in dark mode — saves battery on OLED screens") { Prefs.oled = it; apply() } }
            item {
                ToggleRow("Dynamic color", Prefs.dynamicColor, 2, 6, "Match your wallpaper (Material You)", enabled = Build.VERSION.SDK_INT >= 31) { Prefs.dynamicColor = it }
            }
            item { ChoiceGroup("Websites", listOf("Auto", "Light", "Dark"), Prefs.webTheme, index = 3, count = 6) { Prefs.webTheme = it; apply() } }
            item { ToggleRow("Hide bar while scrolling", Prefs.autoHideBar, 4, 6, "Slides away as you scroll down a page, back when you scroll up") { Prefs.autoHideBar = it } }
            item { ClickRow("Theme studio", "Accent, corners, bar and wallpaper blend", 5, 6) { studio = true } }
            item {
                SettingBlock("Text size · ${Math.round(Prefs.uiTextScale * 100)}%", 0, 2) {
                    Slider(
                        value = Prefs.uiTextScale,
                        onValueChange = { Prefs.uiTextScale = (Math.round(it * 20) / 20f).coerceIn(0.8f, 1.5f) },
                        valueRange = 0.8f..1.5f,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "Affects Ark's menus, settings and tabs, not website text. Use the menu's Zoom for pages.",
                            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { Prefs.uiTextScale = 1f }) { Text("Reset") }
                    }
                    Spacer(Modifier.height(4.dp))
                    // Live preview: everything here is normal Compose text, so it grows and shrinks with the slider.
                    Surface(shape = RoundedCornerShape(arkCorner(18.dp)), color = cs.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(38.dp).clip(CircleShape).background(cs.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) { Text("Aa", style = MaterialTheme.typography.titleMedium, color = cs.onPrimaryContainer) }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("The quick brown fox", style = MaterialTheme.typography.titleMedium)
                                Text("Jumps over the lazy dog", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            item {
                SettingBlock("Display size · ${Math.round(Prefs.uiScale * 100)}%", 1, 2) {
                    Slider(
                        value = Prefs.uiScale,
                        onValueChange = { Prefs.uiScale = (Math.round(it * 20) / 20f).coerceIn(0.85f, 1.15f) },
                        valueRange = 0.85f..1.15f,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "Scales the spacing, bars, cards and icons around Ark's text.",
                            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { Prefs.uiScale = 1f }) { Text("Reset") }
                    }
                }
            }

            item { SectionLabel("Search") }
            item { ClickRow("Search engine", Search.engine.name, 0, 2) { engineDialog = true } }
            item { ToggleRow("Search suggestions", Prefs.suggestions, 1, 2, "From DuckDuckGo autocomplete; never in private tabs") { Prefs.suggestions = it } }

            item { SectionLabel("Home") }
            item {
                ChoiceGroup("Homepage", listOf("Ark home", "Blank", "A page"), Prefs.homeMode, index = 0, count = if (Prefs.homeMode == 2) 2 else 1) { Prefs.homeMode = it }
            }
            if (Prefs.homeMode == 2) item {
                TextRow("Homepage address", Prefs.homeUrl, "e.g. duckduckgo.com", 1, 2) { Prefs.homeUrl = it }
            }
            item {
                Text(
                    when (Prefs.homeMode) {
                        1 -> "New tabs show just the Ark logo, like Arc. Tap it to search."
                        2 -> "New tabs open this page. Long-press + for a private search."
                        else -> "Clock, weather, pinned sites, Wikipedia and Hacker News. Customise it below."
                    },
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 14.dp),
                )
            }
            item { ChoiceGroup("Clock", listOf("System", "12-hour", "24-hour"), Prefs.clock, index = 0, count = 7) { Prefs.clock = it } }
            item { ToggleRow("Weather", Prefs.homeWeather, 1, 7, "Open-Meteo, no account needed") { Prefs.homeWeather = it } }
            item { TextRow("Weather city", Prefs.weatherCity, "Leave empty to use your location", 2, 7) { Prefs.weatherCity = it } }
            item { ToggleRow("Fahrenheit", Prefs.fahrenheit, 3, 7) { Prefs.fahrenheit = it } }
            item { ToggleRow("Wikipedia", Prefs.homeWiki, 4, 7, "Featured article, news, on this day") { Prefs.homeWiki = it } }
            item { ToggleRow("Hacker News", Prefs.homeHN, 5, 7) { Prefs.homeHN = it } }
            item { ToggleRow("Recently visited", Prefs.homeRecent, 6, 7) { Prefs.homeRecent = it } }

            item { SectionLabel("Ad blocker") }
            item {
                val ubo = Engine.adBlocker
                ToggleRow(
                    "Block ads", Prefs.adBlock && ubo?.metaData?.enabled != false, 0, 2,
                    when {
                        Engine.adBlockInstalling.value -> "Setting up uBlock Origin…"
                        ubo != null -> "uBlock Origin ${ubo.metaData.version} · ads, trackers, malware & annoyances"
                        else -> "uBlock Origin — open-source, built in"
                    },
                ) { Engine.setAdBlock(activity, it) }
            }
            item {
                ClickRow("Filters & allowed sites", "Choose filter lists, allow ads on sites you support", 1, 2) {
                    val url = Engine.adBlocker?.metaData?.optionsPageUrl
                    if (url != null) { Browser.newTab(url); onBack() } else Browser.host?.snack("Turn on the ad blocker first")
                }
            }

            item { SectionLabel("Summarize") }
            item {
                ToggleRow(
                    "AI summaries", Prefs.aiSummary == 1, 0, 1,
                    "Sends the page's text to Pollinations, a free, open-source AI service, for a real summary. Off: key sentences are picked on your device. Never used in private tabs.",
                ) { Prefs.aiSummary = if (it) 1 else 2 }
            }

            item { SectionLabel("Privacy & security") }
            item { ChoiceGroup("Tracking protection", listOf("Off", "Standard", "Strict"), Prefs.etp, index = 0, count = 6) { Prefs.etp = it; apply() } }
            item { ToggleRow("HTTPS-only mode", Prefs.httpsOnly, 1, 6, "Upgrade every connection to HTTPS") { Prefs.httpsOnly = it; apply() } }
            item { ToggleRow("Global Privacy Control", Prefs.gpc, 2, 6, "Tell sites not to sell or share your data") { Prefs.gpc = it; apply() } }
            item { ToggleRow("Safe Browsing", Prefs.safeBrowsing, 3, 6, "Warn about phishing and malware") { Prefs.safeBrowsing = it; apply() } }
            item { ClickRow("Secure DNS (DNS over HTTPS)", Engine.dohName(), 4, 6) { dohDialog = true } }
            item { ClickRow("Clear browsing data", "History, cookies, cache, permissions", 5, 6) { clearDialog = true } }

            item { SectionLabel("Forget & lock") }
            val fireRows = if (Prefs.forget) 5 else 2
            item {
                ToggleRow(
                    "Forget everything when closed", Prefs.forget, 0, fireRows,
                    "Every start is a blank slate, like DuckDuckGo: tabs, history, cookies and sign-ins are erased. Fireproofed sites stay signed in.",
                ) { on -> if (on) fireOnDialog = true else Prefs.forget = false }
            }
            if (Prefs.forget) {
                item { ToggleRow("Ask to fireproof after signing in", Prefs.fireAsk, 1, fireRows, "Offers to keep a site signed in right after you sign in to it") { Prefs.fireAsk = it } }
                item {
                    val n = Prefs.fireproof.size
                    ClickRow("Fireproofed sites", if (n == 0) "None yet: every site is forgotten" else "$n ${if (n == 1) "site stays" else "sites stay"} signed in", 2, fireRows) { fireproofDialog = true }
                }
                item { ClickRow("Forget now", "Erase this session and start fresh", 3, fireRows) { burnDialog = true } }
            }
            item {
                ToggleRow(
                    "App lock", Prefs.appLock, fireRows - 1, fireRows,
                    "Fingerprint, face or your screen lock to open Ark. Hides Ark's preview in Recents on Android 13+.",
                ) { on ->
                    if (!on) {
                        Prefs.appLock = false; activity.applyRecentsPrivacy()
                    } else if (!activity.canAuthenticate()) {
                        Browser.host?.snack("Set up a screen lock or fingerprint in Android settings first", "Settings") {
                            runCatching { activity.startActivity(android.content.Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS)) }
                        }
                    } else activity.authenticate("Turn on app lock", "Confirm it's you") { ok ->
                        if (ok) { Prefs.appLock = true; activity.applyRecentsPrivacy() }
                    }
                }
            }

            item { SectionLabel("Tabs & speed") }
            item {
                ChoiceGroup("Put idle tabs to sleep", listOf("5 min", "30 min", "2 hours", "Never", "Custom"), Prefs.sleepAfter, index = 0, count = 5) { Prefs.sleepAfter = it; Browser.sleepCheck() }
            }
            if (Prefs.sleepAfter == 4) item {
                SettingBlock("Custom idle time · ${Prefs.sleepCustomMinutes} min", 0, 1) {
                    Slider(
                        value = Prefs.sleepCustomMinutes.toFloat(),
                        onValueChange = { Prefs.sleepCustomMinutes = Math.round(it).coerceIn(1, 240) },
                        valueRange = 1f..240f,
                    )
                    Text(
                        "A tab goes to sleep after this many minutes without use. Tabs playing media, on a call, private tabs and sites kept awake never sleep.",
                        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                    )
                }
            }
            item {
                SettingBlock("How sleeping works", 1, 4) {
                    Text(
                        "A sleeping tab keeps its place, history and scroll position but uses no memory or battery, and reloads when you open it. " +
                            "Tabs playing audio or video, on a call, private tabs and sites you keep awake never sleep. Ark also sleeps tabs when the phone runs short of memory.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item {
                ChoiceGroup("Close tabs you haven't used for", listOf("Never", "A day", "A week", "A month"), Prefs.closeAfter, index = 2, count = 4) { Prefs.closeAfter = it; Browser.sleepCheck() }
            }
            item {
                ToggleRow(
                    "Connect ahead while typing", Prefs.preconnect, 3, 4,
                    "Opens the connection to your search engine, and to a site whose address Ark recognises, before you press Go. Never in private tabs.",
                ) { Prefs.preconnect = it }
            }

            item { SectionLabel("Sites") }
            item { ToggleRow("JavaScript", Prefs.javascript, 0, 6) { Prefs.javascript = it; apply() } }
            item { ToggleRow("Always allow zoom", Prefs.forceZoom, 1, 6, "Pinch-zoom even when a site blocks it") { Prefs.forceZoom = it; apply() } }
            item { ChoiceGroup("Autoplay", listOf("Allow", "No sound", "Block"), Prefs.autoplay, index = 2, count = 6) { Prefs.autoplay = it } }
            item { ToggleRow("Desktop site by default", Prefs.desktopDefault, 3, 6) { Prefs.desktopDefault = it } }
            item {
                ToggleRow(
                    "Restore tabs on launch", Prefs.restoreTabs && !Prefs.forget, 4, 6,
                    if (Prefs.forget) "Off while Forget everything when closed is on" else null, enabled = !Prefs.forget,
                ) { Prefs.restoreTabs = it }
            }
            item {
                ChoiceGroup("When Ark starts", listOf("Last tab", "New tab", "Homepage"), Prefs.startupMode, index = 5, count = 6) { Prefs.startupMode = it }
            }
            item {
                Text(
                    if (Prefs.forget || !Prefs.restoreTabs) "Tabs are not restored, so Last tab opens search instead."
                    else "Last tab returns to the page you were on. New tab opens search. Homepage opens your configured homepage.",
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 14.dp),
                )
            }

            item { SectionLabel("Your stuff") }
            item {
                val n = dev.vis.ark.data.Vault.logins.size
                ClickRow("Passwords, passkeys & autofill", if (n == 0) "Save passwords, cards and addresses · passkeys" else "$n saved ${if (n == 1) "password" else "passwords"} · passkeys · cards · addresses", 0, 5) { onOpen(Screen.Passwords) }
            }
            item {
                // Counted off the main thread: a long history made opening Settings stutter.
                var pages by remember { mutableStateOf<Int?>(null) }
                val hv = HistoryStore.version.intValue
                LaunchedEffect(hv) { pages = withContext(Dispatchers.IO) { runCatching { HistoryStore.count() }.getOrDefault(0) } }
                ClickRow("History", pages?.let { "$it pages" } ?: "Pages you've visited", 1, 5) { onOpen(Screen.History) }
            }
            item { ClickRow("Downloads", "${Downloads.all().size} files", 2, 5) { onOpen(Screen.Downloads) } }
            item { ClickRow("Add-ons", "${Engine.extensions.size} installed · uBlock Origin, Dark Reader…", 3, 5) { onOpen(Screen.Extensions) } }
            item {
                val chosen = Prefs.widgetPinList().size
                ClickRow("Pins widget", if (chosen == 0) "All pins" else "$chosen selected", 4, 5) { openPinsDialog() }
            }

            item { SectionLabel("Sync") }
            item {
                val signed = FirefoxSync.signedIn
                ClickRow(
                    "Firefox Sync",
                    when {
                        !FirefoxSync.available -> "Not configured in this build"
                        signed -> "${FirefoxSync.email.ifBlank { Prefs.syncEmail }} · ${syncAgo(FirefoxSync.lastSync)}"
                        else -> "Sync tabs, pins and passwords with Firefox or Zen"
                    },
                    0, 1,
                ) { onOpen(Screen.Sync) }
            }

            item { SectionLabel("Advanced") }
            item {
                ToggleRow(
                    "Experimental web features", Prefs.experimentalWeb, 0, 4,
                    "WebGPU, CSS masonry, cross-page view transitions and Web MIDI before Firefox ships them on Android. Restart Ark after changing.",
                ) { Prefs.experimentalWeb = it; apply() }
            }
            item {
                ToggleRow("Show Ark in user agent", Prefs.uaArk, 1, 4, "Websites see “Ark/${dev.vis.ark.BuildConfig.VERSION_NAME}” after Firefox. Turn off if a site misbehaves.") {
                    Prefs.uaArk = it; Browser.applyUserAgent()
                }
            }
            item { ToggleRow("Remote debugging", Prefs.remoteDebugging, 2, 4, "Debug pages from desktop Firefox via USB") { Prefs.remoteDebugging = it; apply() } }
            item { ClickRow("about:config", "Every Gecko preference, for experts", 3, 4) { Browser.newTab("about:config"); onBack() } }

            item { SectionLabel("Updates") }
            item { UpdateSection(onOpenPage = { Browser.open(it, inNewTab = true); onBack() }) }

            item { SectionLabel("About") }
            item {
                SettingBlock("Ark ${dev.vis.ark.BuildConfig.VERSION_NAME}", 0, 1) {
                    Text(
                        "By visiuun · github.com/visiuun/ark-browser\n" +
                            "Free for noncommercial use: PolyForm Noncommercial 1.0.0 + Ark terms, credit required\n\n" +
                            "Engine: Mozilla GeckoView ${org.mozilla.geckoview.BuildConfig.MOZ_APP_VERSION} (Firefox)\n" +
                            "UI: Material 3 Expressive\n" +
                            "Data: Open-Meteo, OpenStreetMap Nominatim, Wikipedia, Hacker News, DuckDuckGo suggestions — all free, no accounts.",
                        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (engineDialog) AlertDialog(
        onDismissRequest = { engineDialog = false },
        title = { Text("Search engine") },
        text = {
            Column {
                Search.engines.forEach { e ->
                    Row(Modifier.fillMaxWidth().clip(CircleShape).selectable(selected = Prefs.searchEngine == e.id, role = androidx.compose.ui.semantics.Role.RadioButton) { Prefs.searchEngine = e.id; engineDialog = false }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(Prefs.searchEngine == e.id, null); Spacer(Modifier.width(10.dp)); Text(e.name)
                    }
                }
            }
        },
        confirmButton = { TextButton({ engineDialog = false }) { Text("Done") } },
    )

    if (dohDialog) AlertDialog(
        onDismissRequest = { dohDialog = false },
        title = { Text("Secure DNS") },
        text = {
            var custom by remember { mutableStateOf(Prefs.dohCustom.ifBlank { "https://" }) }
            var editing by remember { mutableStateOf(Prefs.doh == Engine.DOH_CUSTOM) }
            val ok = Engine.validDoh(custom)
            val showError = !ok && custom.length > 8
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                Engine.DOH.forEachIndexed { i, d ->
                    Row(Modifier.fillMaxWidth().clip(CircleShape).selectable(selected = Prefs.doh == i && !editing, role = androidx.compose.ui.semantics.Role.RadioButton) { Prefs.doh = i; Engine.applySettings(); dohDialog = false }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(Prefs.doh == i && !editing, null); Spacer(Modifier.width(10.dp)); Text(d.name)
                    }
                }
                Row(Modifier.fillMaxWidth().clip(CircleShape).selectable(selected = editing, role = androidx.compose.ui.semantics.Role.RadioButton) { editing = true }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(editing, null); Spacer(Modifier.width(10.dp)); Text("Custom")
                }
                if (editing) {
                    OutlinedTextField(
                        custom, { custom = it.trim() }, singleLine = true, shape = RoundedCornerShape(arkCorner(16.dp)),
                        label = { Text("Resolver URL") }, isError = showError,
                        supportingText = { Text(if (showError) "Needs a full https:// address" else "e.g. https://dns.example.com/dns-query") },
                        keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri, imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    )
                    TextButton(
                        onClick = { Prefs.dohCustom = custom; Prefs.doh = Engine.DOH_CUSTOM; Engine.applySettings(); dohDialog = false },
                        enabled = ok, modifier = Modifier.align(Alignment.End),
                    ) { Text("Use this resolver") }
                }
            }
        },
        confirmButton = { TextButton({ dohDialog = false }) { Text("Done") } },
    )

    if (clearDialog) ClearDataDialog { clearDialog = false }
    if (fireOnDialog) FireOnDialog { fireOnDialog = false }
    if (fireproofDialog) FireproofDialog { fireproofDialog = false }
    if (burnDialog) AlertDialog(
        onDismissRequest = { burnDialog = false },
        icon = { MIcon("*" + Sym.Fire, null, tint = cs.error) },
        title = { Text("Forget everything now?") },
        text = {
            val n = Prefs.fireproof.size
            Text(
                "This closes all your tabs and erases history, cookies, site data and sign-ins right now. It can't be undone." +
                    if (n > 0) " Your $n fireproofed ${if (n == 1) "site stays" else "sites stay"} signed in." else "",
            )
        },
        confirmButton = {
            TextButton({ burnDialog = false; onBack(); dev.vis.ark.browser.Fire.burn { Browser.host?.snack("Everything was erased") } }) { Text("Forget everything", color = cs.error) }
        },
        dismissButton = { TextButton({ burnDialog = false }) { Text("Cancel") } },
    )
    if (pinsDialog) AlertDialog(
        onDismissRequest = { pinsDialog = false },
        title = { Text("Pins widget") },
        text = {
            if (Prefs.pins.isEmpty()) {
                Text("Pin a site from Ark’s menu first, then choose which pins appear in the widget.")
            } else {
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(Prefs.pins) { pin ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = pin.url in widgetSel,
                                onCheckedChange = { on -> if (on) widgetSel.add(pin.url) else widgetSel.remove(pin.url) },
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(pin.title.ifBlank { pin.url }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(pin.url, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                Text(
                    "Leave every box unchecked to show all pins.",
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        },
        confirmButton = {
            TextButton({ Prefs.setWidgetPins(widgetSel.toList()); pinsDialog = false }) { Text("Save") }
        },
        dismissButton = { TextButton({ pinsDialog = false }) { Text("Cancel") } },
    )
    if (studio) ThemeStudioDialog { studio = false }
}

@Composable
private fun ThemeStudioDialog(onDismiss: () -> Unit) {
    val customNow = arkCustomAccent() ?: Color(0xFF8E3F63)
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(customNow.toArgb(), it) } }
    var custom by remember { mutableStateOf(Prefs.accentColor == -1) }
    var hue by remember { mutableStateOf(hsv[0]) }
    var sat by remember { mutableStateOf(hsv[1]) }
    var value by remember { mutableStateOf(hsv[2].coerceAtLeast(0.35f)) }

    fun applyCustom() {
        val c = Color.hsv(hue, sat, value)
        Prefs.accentCustom = c.toArgb().toLong() and 0xFFFFFFFFL
        Prefs.accentColor = -1
        custom = true
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Theme studio") },
        text = {
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                Text("Accent", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (i in 0..4) AccSwatch(i)
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (i in 5..8) AccSwatch(i)
                    CustomSwatch(custom, customNow) { custom = true; Prefs.accentColor = -1 }
                }
                if (custom) {
                    Spacer(Modifier.height(14.dp))
                    Text("Hue · ${Math.round(hue)}°", style = MaterialTheme.typography.bodySmall)
                    Slider(value = hue, onValueChange = { hue = it; applyCustom() }, valueRange = 0f..360f)
                    Text("Saturation · ${Math.round(sat * 100)}%", style = MaterialTheme.typography.bodySmall)
                    Slider(value = sat, onValueChange = { sat = it; applyCustom() }, valueRange = 0f..1f)
                    Text("Brightness · ${Math.round(value * 100)}%", style = MaterialTheme.typography.bodySmall)
                    Slider(value = value, onValueChange = { value = it; applyCustom() }, valueRange = 0.2f..1f)
                }
                Spacer(Modifier.height(16.dp))
                Text("Corner roundness · ${Math.round(Prefs.cornerScale * 100)}%", style = MaterialTheme.typography.titleSmall)
                Slider(
                    value = Prefs.cornerScale,
                    onValueChange = { Prefs.cornerScale = (Math.round(it * 20) / 20f).coerceIn(0.4f, 1.6f) },
                    valueRange = 0.4f..1.6f,
                )
                Text("Bar opacity · ${Math.round(Prefs.barOpacity * 100)}%", style = MaterialTheme.typography.titleSmall)
                Slider(
                    value = Prefs.barOpacity,
                    onValueChange = { Prefs.barOpacity = (Math.round(it * 20) / 20f).coerceIn(0.45f, 1f) },
                    valueRange = 0.45f..1f,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        dismissButton = {
            TextButton(onClick = {
                Prefs.accentColor = 0; Prefs.accentCustom = 0L; Prefs.cornerScale = 1f; Prefs.barOpacity = 1f
                custom = false
            }) { Text("Reset") }
        },
    )
}

@Composable
private fun CustomSwatch(selected: Boolean, color: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(color).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) MIcon(Sym.Check, "Custom accent selected", Modifier.size(20.dp), tint = Color.White)
        else Text("＋", style = MaterialTheme.typography.titleMedium, color = Color.White)
    }
}

@Composable
private fun AccSwatch(index: Int) {
    val selected = Prefs.accentColor == index
    val color = if (index == 0) MaterialTheme.colorScheme.primary else arkAccent(index) ?: MaterialTheme.colorScheme.primary
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(color).clickable { Prefs.accentColor = index },
        contentAlignment = Alignment.Center,
    ) {
        if (index == 0) Text("A", style = MaterialTheme.typography.titleMedium, color = Color.White)
        else if (selected) MIcon(Sym.Check, "Selected accent", Modifier.size(20.dp), tint = Color.White)
    }
}

/** Turning fire mode on: say plainly what will be lost, and let the user keep the sites they're signed in to. */
@Composable
private fun FireOnDialog(onDone: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val open = remember {
        Browser.tabs.filter { !it.private }.map { dev.vis.ark.browser.Fire.siteOf(it.url) }
            .filter { it.isNotBlank() && it !in Prefs.fireproof }.distinct()
    }
    val keep = remember { mutableStateListOf<String>() }
    AlertDialog(
        onDismissRequest = onDone,
        icon = { MIcon("*" + Sym.Fire, null, tint = cs.error) },
        title = { Text("Forget everything when closed?") },
        text = {
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                Text(
                    "Every time Ark closes and starts again, it erases your tabs, history, cookies, site data and " +
                        "permissions. You'll be signed out of every site that isn't fireproofed.",
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "That includes everything you have open and saved right now, the next time Ark closes. It can't be undone.",
                    color = cs.error, style = MaterialTheme.typography.bodyMedium,
                )
                if (open.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    Text("Keep signed in to:", style = MaterialTheme.typography.titleSmall)
                    open.forEach { site ->
                        Row(
                            Modifier.fillMaxWidth().clip(CircleShape).toggleable(site in keep, role = androidx.compose.ui.semantics.Role.Checkbox) { if (it) keep.add(site) else keep.remove(site) }.heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) { Checkbox(site in keep, null); Spacer(Modifier.width(8.dp)); Text(site) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton({
                keep.forEach { Prefs.setFireproof(it, true) }
                Prefs.forget = true
                Browser.saveNow()
                Browser.host?.snack("Ark will forget everything when it closes")
                onDone()
            }) { Text("Turn on", color = cs.error) }
        },
        dismissButton = { TextButton(onDone) { Text("Cancel") } },
    )
}

/** The fireproofed sites, each removable (with a warning that it'll be signed out). */
@Composable
private fun FireproofDialog(onDone: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    var removing by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDone,
        icon = { MIcon("*" + Sym.Fire, null, tint = cs.primary) },
        title = { Text("Fireproofed sites") },
        text = {
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                Text(
                    "These keep their cookies and sign-ins when Ark forgets everything else. Fireproof a site from its site info (the icon left of the address), or when Ark asks after you sign in.",
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                if (Prefs.fireproof.isEmpty()) Text("No sites yet.")
                Prefs.fireproof.toList().forEach { site ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(site, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        IconButton({ removing = site }) { MIcon(Sym.Close, "Remove $site") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onDone) { Text("Done") } },
    )
    removing?.let { site ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Stop fireproofing $site?") },
            text = { Text("You'll be signed out of $site, and its data erased, the next time Ark closes.") },
            confirmButton = { TextButton({ Prefs.setFireproof(site, false); removing = null }) { Text("Remove", color = cs.error) } },
            dismissButton = { TextButton({ removing = null }) { Text("Keep") } },
        )
    }
}

@Composable
private fun ClearDataDialog(onDone: () -> Unit) {
    val labels = listOf("Browsing history", "Cookies & site data", "Cached images and files", "Site permissions", "Download list", "Open tabs")
    val checked = remember { mutableStateListOf(true, true, true, false, false, false) }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Clear browsing data") },
        text = {
            Column {
                labels.forEachIndexed { i, l ->
                    Row(Modifier.fillMaxWidth().clip(CircleShape).toggleable(checked[i], role = androidx.compose.ui.semantics.Role.Checkbox) { checked[i] = it }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked[i], null); Spacer(Modifier.width(8.dp)); Text(l)
                    }
                }
            }
        },
        confirmButton = {
            TextButton({
                if (checked[0]) { HistoryStore.clear(); Browser.forgetClosed() }
                if (checked[2]) dev.vis.ark.net.Net.clearDisk()
                var flags = 0L
                if (checked[1]) flags = flags or StorageController.ClearFlags.COOKIES or StorageController.ClearFlags.DOM_STORAGES or StorageController.ClearFlags.AUTH_SESSIONS
                if (checked[2]) flags = flags or StorageController.ClearFlags.ALL_CACHES
                if (checked[3]) flags = flags or StorageController.ClearFlags.PERMISSIONS
                if (flags != 0L) Engine.runtime.storageController.clearData(flags)
                if (checked[4]) Downloads.clear()
                if (checked[5]) { Browser.closeAll(false, undoable = false); Browser.closeAll(true, undoable = false); Browser.forgetClosed() }
                Browser.host?.snack("Browsing data cleared")
                onDone()
            }) { Text("Clear") }
        },
        dismissButton = { TextButton(onDone) { Text("Cancel") } },
    )
}

@Composable
internal fun SettingBlock(title: String, index: Int, count: Int, content: @Composable () -> Unit) {
    Surface(shape = segmentShape(index, count), color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp)) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            content()
        }
    }
}

@Composable
internal fun ChoiceGroup(title: String, options: List<String>, selected: Int, enabled: Boolean = true, index: Int, count: Int, onSelect: (Int) -> Unit) {
    SettingBlock(title, index, count) {
        Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
            options.forEachIndexed { i, o ->
                ToggleButton(
                    checked = i == selected, onCheckedChange = { onSelect(i) }, enabled = enabled,
                    shapes = when (i) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                    modifier = Modifier.weight(1f),
                ) { Text(o, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}

@Composable
internal fun ClickRow(title: String, subtitle: String?, index: Int, count: Int, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = segmentShape(index, count), color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp)) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun TextRow(title: String, value: String, hint: String, index: Int, count: Int, onChange: (String) -> Unit) {
    var v by remember { mutableStateOf(value) }
    SettingBlock(title, index, count) {
        OutlinedTextField(
            v, { v = it }, placeholder = { Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, shape = RoundedCornerShape(arkCorner(16.dp)),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onChange(v.trim()) }),
            trailingIcon = { if (v.trim() != value) TextButton({ onChange(v.trim()) }) { Text("Save") } },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// ======================================================================= History

@Composable
fun HistoryScreen(onBack: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    var query by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<HistoryEntry>>(emptyList()) }
    val v = HistoryStore.version.intValue
    LaunchedEffect(query, v) {
        items = withContext(Dispatchers.IO) { if (query.isBlank()) HistoryStore.recent(500) else HistoryStore.search(query, 300) }
    }
    var confirm by remember { mutableStateOf(false) }
    FullScreen("History", onBack, actions = { IconButton(onClick = { confirm = true }) { MIcon(Sym.DeleteSweep, "Clear history") } }) {
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp), modifier = Modifier.navigationBarsPadding()) {
            item {
                OutlinedTextField(
                    query, { query = it }, placeholder = { Text("Search history") }, singleLine = true, shape = CircleShape,
                    leadingIcon = { MIcon(Sym.Search, null) }, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                )
            }
            // Tabs you closed, newest first: tap one and it comes back with its back/forward history.
            if (query.isBlank() && Browser.closed.isNotEmpty()) {
                val shut = Browser.closed.take(8)
                item(key = "closed") { SectionLabel("Recently closed tabs") }
                itemsIndexed(shut, key = { _, c -> "c${c.id}" }) { i, c ->
                    val host = android.net.Uri.parse(c.url).host?.removePrefix("www.") ?: ""
                    Surface(onClick = { Browser.reopen(c); onBack() }, shape = segmentShape(i, shut.size), color = cs.surfaceContainerHigh, modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp)) {
                        Row(Modifier.heightIn(min = 72.dp).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Favicon(Net.faviconFor(host), host, 40.dp)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(c.title.ifBlank { host }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(c.url, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            MIcon(Sym.History, "Reopen", tint = cs.onSurfaceVariant)
                        }
                    }
                }
            }
            val groups = items.groupBy { Instant.ofEpochMilli(it.lastVisit).atZone(ZoneId.systemDefault()).toLocalDate() }
            groups.forEach { (day, list) ->
                item(key = "d$day") {
                    SectionLabel(
                        when (day) {
                            LocalDate.now() -> "Today"; LocalDate.now().minusDays(1) -> "Yesterday"
                            else -> DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date.from(day.atStartOfDay(ZoneId.systemDefault()).toInstant()))
                        }
                    )
                }
                itemsIndexed(list, key = { _, h -> h.url }) { i, h ->
                    val host = android.net.Uri.parse(h.url).host?.removePrefix("www.") ?: ""
                    Surface(onClick = { Browser.newTab(h.url); onBack() }, shape = segmentShape(i, list.size), color = cs.surfaceContainerLow, modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp)) {
                        Row(Modifier.heightIn(min = 72.dp).padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Favicon(Net.faviconFor(host), host, 40.dp)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(h.title.ifBlank { host }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(h.url, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = { HistoryStore.delete(h.url) }) { MIcon(Sym.Delete, "Delete", tint = cs.onSurfaceVariant) }
                        }
                    }
                }
            }
            if (items.isEmpty()) item { Text("Nothing here yet.", color = cs.onSurfaceVariant, modifier = Modifier.padding(16.dp)) }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Clear all history?") },
        confirmButton = { TextButton({ HistoryStore.clear(); confirm = false }) { Text("Clear") } },
        dismissButton = { TextButton({ confirm = false }) { Text("Cancel") } },
    )
}

// ======================================================================= Downloads

@Composable
fun DownloadsScreen(activity: MainActivity, onBack: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val list = Downloads.all()
    val active = Downloads.active.values.sortedBy { it.startedAt }
    val failed = Downloads.failed.toList()
    FullScreen("Downloads", onBack, actions = { IconButton(onClick = { activity.openDownloadsFolder() }) { MIcon(Sym.FolderOpen, "Open folder") } }) {
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp), modifier = Modifier.navigationBarsPadding()) {
            if (active.isNotEmpty()) {
                item { SectionLabel("In progress") }
                items(active, key = { "a" + it.id }) { task -> DownloadTaskCard(activity, task, Modifier.animateItem()) }
            }
            if (failed.isNotEmpty()) {
                item { SectionLabel("Failed") }
                items(failed, key = { "f" + it.id }) { task -> FailedDownloadCard(activity, task, Modifier.animateItem()) }
            }
            if (list.isNotEmpty()) item { SectionLabel("Files") }
            itemsIndexed(list, key = { _, d -> d.id }) { i, d ->
                Surface(
                    onClick = { Downloads.open(activity, d) }, shape = segmentShape(i, list.size), color = cs.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp).animateItem(),
                ) {
                    Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(44.dp).clip(MaterialShapes.Cookie6Sided.toShape()).background(cs.secondaryContainer), contentAlignment = Alignment.Center) {
                            MIcon(Sym.Description, null, tint = cs.onSecondaryContainer)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(d.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${Downloads.formatBytes(activity, d.size)} · ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(d.time))}",
                                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { Downloads.remove(activity, d, deleteFile = true) }) { MIcon(Sym.Delete, "Delete", tint = cs.onSurfaceVariant) }
                    }
                }
            }
            if (list.isEmpty() && active.isEmpty() && failed.isEmpty()) item {
                Text("Downloads you start in Ark show up here. Files are saved to your phone's Downloads folder.", color = cs.onSurfaceVariant, modifier = Modifier.padding(16.dp))
            }
        }
    }
}

@Composable
private fun DownloadTaskCard(activity: MainActivity, task: Downloads.Task, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val host = remember(task.source) { runCatching { android.net.Uri.parse(task.source).host }.getOrNull()?.removePrefix("www.") ?: "" }
    Surface(shape = RoundedCornerShape(arkCorner(28.dp)), color = cs.surfaceContainerHigh, modifier = modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        Column(Modifier.padding(18.dp)) {
            val isPaused = task.state == Downloads.State.PAUSED
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(MaterialShapes.Cookie6Sided.toShape()).background(cs.secondaryContainer), contentAlignment = Alignment.Center) {
                    MIcon(if (isPaused) Sym.Refresh else Sym.Download, null, tint = cs.onSecondaryContainer)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(task.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (host.isNotBlank()) Text(host, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(10.dp))
            val pct = task.percent
            if (pct == null) {
                LinearWavyProgressIndicator(Modifier.fillMaxWidth())
            } else {
                LinearWavyProgressIndicator(
                    progress = { pct / 100f },
                    modifier = Modifier.fillMaxWidth().semantics { progressBarRangeInfo = androidx.compose.ui.semantics.ProgressBarRangeInfo(pct / 100f, 0f..1f) },
                )
            }
            Spacer(Modifier.height(8.dp))
            Text((if (isPaused) "Paused · " else "") + Downloads.progressText(activity, task), style = MaterialTheme.typography.bodySmall)
            val speed = if (isPaused) "" else Downloads.speedText(activity, task)
            if (speed.isNotBlank()) Text(speed, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            if (isPaused && task.error != null) {
                Text(task.error, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { if (isPaused) Downloads.resume(activity, task.id) else Downloads.pause(activity, task.id) }) {
                    Text(if (isPaused) "Resume" else "Pause")
                }
                TextButton(onClick = { Downloads.cancel(activity, task.id) }) { Text("Cancel") }
            }
        }
    }
}

@Composable
private fun FailedDownloadCard(activity: MainActivity, task: Downloads.Task, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(arkCorner(28.dp)), color = cs.surfaceContainerHigh, modifier = modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        Column(Modifier.padding(start = 18.dp, end = 10.dp, top = 18.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(MaterialShapes.Cookie6Sided.toShape()).background(cs.errorContainer), contentAlignment = Alignment.Center) {
                    MIcon(Sym.Close, null, tint = cs.onErrorContainer)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(task.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(task.error ?: "Download failed", style = MaterialTheme.typography.bodySmall, color = cs.error)
                    if (task.outUri != null || task.filePath != null) {
                        Text("Partial file kept · Retry continues it", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (task.canRetry) TextButton(onClick = { Downloads.retry(activity, task.id, task.source) }) { Text("Retry") }
                TextButton(onClick = { Downloads.dismissFailed(activity, task.id) }) { Text("Remove") }
            }
        }
    }
}

// ======================================================================= Add-ons

private data class Featured(val name: String, val desc: String, val xpi: String)

private val featured = listOf(
    Featured("uBlock Origin", "Efficient, open-source ad & tracker blocker", "https://addons.mozilla.org/firefox/downloads/latest/ublock-origin/latest.xpi"),
    Featured("Dark Reader", "Dark mode for every website", "https://addons.mozilla.org/firefox/downloads/latest/darkreader/latest.xpi"),
    Featured("SponsorBlock", "Skip sponsor segments on YouTube", "https://addons.mozilla.org/firefox/downloads/latest/sponsorblock/latest.xpi"),
    Featured("Bitwarden", "Open-source password manager", "https://addons.mozilla.org/firefox/downloads/latest/bitwarden-password-manager/latest.xpi"),
    Featured("Privacy Badger", "Learns to block invisible trackers", "https://addons.mozilla.org/firefox/downloads/latest/privacy-badger17/latest.xpi"),
)

@Composable
fun ExtensionsScreen(onBack: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    var busy by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { Engine.refreshExtensions() }
    FullScreen("Add-ons", onBack) {
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp), modifier = Modifier.navigationBarsPadding()) {
            item {
                Text(
                    "Ark runs real Firefox add-ons. Install from the list below, or browse addons.mozilla.org and tap \"Add to Firefox\".",
                    color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
            if (Engine.extensions.isNotEmpty()) {
                item { SectionLabel("Installed") }
                itemsIndexed(Engine.extensions, key = { _, e -> e.id }) { i, e ->
                    val md = e.metaData
                    Surface(shape = segmentShape(i, Engine.extensions.size), color = cs.surfaceContainerHighest, modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp)) {
                        Row(Modifier.padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            MIcon(Sym.Extension, null, tint = cs.primary)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(md.name ?: e.id, style = MaterialTheme.typography.titleMedium)
                                Text("v${md.version}", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                            }
                            if (md.optionsPageUrl != null) IconButton(onClick = { Browser.newTab(md.optionsPageUrl); onBack() }) { MIcon(Sym.Settings, "Options") }
                            Switch(checked = md.enabled, onCheckedChange = { on ->
                                val ctrl = Engine.runtime.webExtensionController
                                (if (on) ctrl.enable(e, org.mozilla.geckoview.WebExtensionController.EnableSource.USER) else ctrl.disable(e, org.mozilla.geckoview.WebExtensionController.EnableSource.USER))
                                    .accept { Engine.refreshExtensions() }
                            })
                            IconButton(onClick = { Engine.runtime.webExtensionController.uninstall(e).accept { Engine.refreshExtensions() } }) { MIcon(Sym.Delete, "Remove") }
                        }
                    }
                }
            }
            item { SectionLabel("Recommended") }
            itemsIndexed(featured) { i, f ->
                val installed = Engine.extensions.any { it.metaData.name.equals(f.name, true) }
                Surface(shape = segmentShape(i, featured.size), color = cs.surfaceContainerLow, modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp)) {
                    Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(f.name, style = MaterialTheme.typography.titleMedium)
                            Text(f.desc, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                        }
                        Spacer(Modifier.width(10.dp))
                        FilledTonalButton(enabled = !installed && busy == null, onClick = {
                            busy = f.name
                            Engine.install(f.xpi) { err ->
                                busy = null
                                Browser.host?.snack(if (err == null) "${f.name} installed" else "Couldn't install ${f.name}: ${err.message}")
                            }
                        }) { Text(if (installed) "Added" else if (busy == f.name) "…" else "Add") }
                    }
                }
            }
            item {
                FilledTonalButton(onClick = { Browser.newTab("https://addons.mozilla.org/android/"); onBack() }, modifier = Modifier.padding(top = 16.dp)) {
                    Text("Browse all add-ons")
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------- Firefox Sync

private fun syncAgo(ms: Long): String {
    if (ms <= 0L) return "never synced"
    val d = System.currentTimeMillis() - ms
    return when {
        d < 60_000 -> "synced just now"
        d < 3_600_000 -> "synced ${d / 60_000} min ago"
        d < 86_400_000 -> "synced ${d / 3_600_000} h ago"
        else -> "synced ${DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(ms))}"
    }
}

@Composable
fun SyncScreen(activity: MainActivity, onBack: () -> Unit, onClose: () -> Unit, onOpenTabs: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) { FirefoxSync.init(ctx) }
    val cs = MaterialTheme.colorScheme
    var signOut by remember { mutableStateOf(false) }

    FullScreen("Firefox Sync", onBack) {
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 48.dp),
            modifier = Modifier.navigationBarsPadding(),
        ) {
            item {
                Surface(shape = RoundedCornerShape(arkCorner(28.dp)), color = cs.surfaceContainerHighest, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp)) {
                        Text(
                            if (FirefoxSync.signedIn) "Connected to Mozilla" else "Sync with Firefox or Zen",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            when {
                                !FirefoxSync.available -> "This build has no Mozilla OAuth client, so Sync is hidden."
                                FirefoxSync.signedIn -> "${FirefoxSync.email.ifBlank { Prefs.syncEmail }} · ${syncAgo(FirefoxSync.lastSync)}"
                                else -> "One account, end-to-end encrypted. Sign in with the same Mozilla account your desktop Firefox or Zen uses."
                            },
                            style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
                        )
                        if (FirefoxSync.syncing) {
                            Spacer(Modifier.height(10.dp))
                            LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        FirefoxSync.lastError?.let {
                            Spacer(Modifier.height(10.dp))
                            Text(it, style = MaterialTheme.typography.bodySmall, color = cs.error)
                        }
                    }
                }
            }

            if (!FirefoxSync.available) return@LazyColumn

            if (!FirefoxSync.signedIn) {
                item { Spacer(Modifier.height(12.dp)) }
                item {
                    Text(
                        "Ark talks to the same Firefox Sync servers as Firefox and Zen, using Mozilla's own protocol. " +
                            "Records are encrypted on this device; Mozilla stores only ciphertext. Sign-in opens accounts.firefox.com in a tab.",
                        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                item { Spacer(Modifier.height(8.dp)) }
                item {
                    FilledTonalButton(
                        onClick = { FirefoxSync.signIn(); onClose() },
                        enabled = !FirefoxSync.syncing,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Sign in with Mozilla") }
                }
            } else {
                item { Spacer(Modifier.height(12.dp)) }
                item {
                    FilledTonalButton(
                        onClick = { FirefoxSync.syncNow() },
                        enabled = !FirefoxSync.syncing,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(if (FirefoxSync.syncing) "Syncing…" else "Sync now") }
                }
                item { Spacer(Modifier.height(6.dp)) }
                item {
                    TextButton(onClick = { onOpenTabs() }, modifier = Modifier.fillMaxWidth()) {
                        Text("Tabs from your other devices")
                    }
                }

                item { SectionLabel("What syncs") }
                val enabled = Prefs.syncEngines.split(',').filter { it.isNotBlank() }.toSet()
                fun setEngine(engine: String, on: Boolean) {
                    val next = enabled.toMutableSet()
                    if (on) next += engine else next -= engine
                    Prefs.syncEngines = listOf("tabs", "bookmarks", "passwords")
                        .filter { it in next }.joinToString(",")
                }
                item { ToggleRow("Open tabs", "tabs" in enabled, 0, 3, "Sleeping tabs are shared as inactive") { setEngine("tabs", it) } }
                item { ToggleRow("Pins", "bookmarks" in enabled, 1, 3, "Stored as the “Ark Pins” bookmark folder in Firefox and Zen") { setEngine("bookmarks", it) } }
                item { ToggleRow("Passwords", "passwords" in enabled, 2, 3, "The same encrypted password store Firefox uses") { setEngine("passwords", it) } }

                item { Spacer(Modifier.height(16.dp)) }
                item { TextButton(onClick = { signOut = true }, modifier = Modifier.fillMaxWidth()) { Text("Sign out", color = cs.error) } }
            }

            item { Spacer(Modifier.height(20.dp)) }
            item {
                Text(
                    "Ark does not run a sync server and never sees your data in plain text. " +
                        "Private tabs and Fire-mode data are never uploaded.",
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }
    }

    if (signOut) AlertDialog(
        onDismissRequest = { signOut = false },
        title = { Text("Sign out of Firefox Sync?") },
        text = { Text("Ark disconnects from your Mozilla account. Local tabs, pins and passwords stay on this phone.") },
        confirmButton = {
            TextButton(onClick = { signOut = false; FirefoxSync.signOut() }) { Text("Sign out") }
        },
        dismissButton = { TextButton(onClick = { signOut = false }) { Text("Cancel") } },
    )
}

@Composable
fun SyncedTabsScreen(onBack: () -> Unit, onOpen: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    LaunchedEffect(Unit) { FirefoxSync.loadDevices() }
    FullScreen("Other devices", onBack) {
        val devices = FirefoxSync.devices
        if (devices.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(40.dp))
                Text("No tabs from other devices yet", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Open Firefox or Zen on desktop with the same Mozilla account, then tap Sync now here.",
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 48.dp),
                modifier = Modifier.navigationBarsPadding(),
            ) {
                devices.forEach { d ->
                    item(key = "h-${d.id}") {
                        SectionLabel("${d.name} · ${d.tabs.size} ${if (d.tabs.size == 1) "tab" else "tabs"}")
                    }
                    items(d.tabs) { t ->
                        Surface(
                            onClick = { onOpen(t.url) },
                            shape = RoundedCornerShape(arkCorner(20.dp)),
                            color = cs.surfaceContainerHighest,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
                        ) {
                            Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                                Text(t.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    t.url.substringAfter("://").substringBefore('/') + if (t.inactive) " · sleeping" else "",
                                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
