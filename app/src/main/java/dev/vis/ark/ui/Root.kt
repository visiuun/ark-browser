@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package dev.vis.ark.ui

import android.graphics.Bitmap
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.layout.layout
import kotlin.math.roundToInt
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import dev.vis.ark.MainActivity
import dev.vis.ark.browser.Browser
import dev.vis.ark.browser.Downloads
import dev.vis.ark.browser.Req
import dev.vis.ark.data.Prefs
import org.mozilla.geckoview.GeckoView

sealed interface Sheet {
    data class Search(val prefill: String = "", val private: Boolean = false, val newTab: Boolean = true) : Sheet
    data object Menu : Sheet
    data object Translate : Sheet
    data object Site : Sheet
    data class Browse(val query: String) : Sheet
}

@Composable
fun ArkRoot(activity: MainActivity) {
    val cs = MaterialTheme.colorScheme
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var lastSheet by remember { mutableStateOf<Sheet?>(null) }
    val backStackSaver = remember {
        listSaver<List<Screen>, String>(
            save = { list -> list.map(Screen::name) },
            restore = { names -> names.mapNotNull { runCatching { Screen.valueOf(it) }.getOrNull() } },
        )
    }
    var backStack by rememberSaveable(stateSaver = backStackSaver) { mutableStateOf(emptyList()) }
    val stateHolder = rememberSaveableStateHolder()
    val topScreen = backStack.lastOrNull() ?: Screen.None
    var switcher by remember { mutableStateOf(false) }
    var finding by remember { mutableStateOf(false) }
    var gecko by remember { mutableStateOf<GeckoView?>(null) }
    val tab = Browser.current
    val dark = isAppDark()
    val ime = WindowInsets.isImeVisible
    val snackHost = remember { SnackbarHostState() }
    if (sheet != null) lastSheet = sheet

    fun pushScreen(s: Screen) {
        if (s == Screen.None) return
        if (s !in backStack) stateHolder.removeState(s)
        if (backStack.lastOrNull() != s) backStack = backStack + s
    }

    fun popScreen() {
        if (backStack.isNotEmpty()) backStack = backStack.dropLast(1)
    }

    fun clearScreens() {
        val old = backStack
        backStack = emptyList()
        old.distinct().forEach { stateHolder.removeState(it) }
    }

    // Intents asking for the search sheet (launcher shortcut, assist, …)
    LaunchedEffect(MainActivity.pendingSearch) {
        MainActivity.pendingSearch?.let {
            sheet = if (it == "\u0000private") Sheet.Search(private = true) else Sheet.Search(it)
            MainActivity.pendingSearch = null
        }
    }
    // "Update available" notification → Settings, where the update card lives.
    LaunchedEffect(MainActivity.pendingUpdate) {
        if (MainActivity.pendingUpdate) { sheet = null; switcher = false; pushScreen(Screen.Settings); MainActivity.pendingUpdate = false }
    }
    // Fix a mistyped address: the search sheet with the failed address in it, loading in the same tab.
    fun editFailed(t: dev.vis.ark.browser.Tab) {
        t.editOffered = true
        switcher = false; clearScreens(); finding = false
        sheet = Sheet.Search(t.failedUri ?: t.url, t.private, newTab = false)
    }
    // "Edit address" on an error page.
    LaunchedEffect(Browser.editRequest) {
        val id = Browser.editRequest ?: return@LaunchedEffect
        Browser.editRequest = null
        Browser.tabs.firstOrNull { it.id == id }?.takeIf { it.id == Browser.currentId }?.let { editFailed(it) }
    }
    // New tab: Arc's search sheet, or the homepage when one is set (Settings › Home › Homepage).
    fun openNew(private: Boolean) {
        val home = homepageUrl()
        if (home != null) { sheet = null; Browser.newTab(home, private) } else sheet = Sheet.Search(private = private)
    }
    // Fresh launch / no tabs: open straight into search like Arc when Auto-open keyboard is enabled.
    // Never interferes with external links/intents, custom homepages, or returning from background.
    LaunchedEffect(Unit) {
        if (MainActivity.freshLaunch && Prefs.autoOpenKeyboard && Browser.tabs.isEmpty() && sheet == null && homepageUrl() == null && !MainActivity.launchedWithLink) {
            sheet = Sheet.Search()
        }
        MainActivity.freshLaunch = false
        MainActivity.launchedWithLink = false
    }
    // A link from another app opened a tab: show it, not whatever sheet or screen was on top.
    LaunchedEffect(MainActivity.openedFromIntent) {
        if (MainActivity.openedFromIntent > 0) { sheet = null; switcher = false; clearScreens(); finding = false }
    }
    // With a homepage set there's no empty home screen: show the page whenever no tab is open.
    LaunchedEffect(Browser.current == null, switcher, Prefs.homeMode, Prefs.homeUrl) {
        val home = homepageUrl()
        if (Browser.current == null && !switcher && home != null) Browser.newTab(home)
    }

    LaunchedEffect(MainActivity.snack) {
        val s = MainActivity.snack ?: return@LaunchedEffect
        snackHost.currentSnackbarData?.dismiss()
        // Material's short duration (4 s) for every note, with or without a button: the long one (10 s) lingers
        // too much for "Closed tab". Going through SnackbarDuration also applies the system's accessibility
        // timeout, for people who need longer to reach the button.
        val res = snackHost.showSnackbar(s.message, s.action, withDismissAction = false, duration = SnackbarDuration.Short)
        if (res == SnackbarResult.ActionPerformed) s.onAction?.invoke()
        if (MainActivity.snack?.id == s.id) MainActivity.snack = null
    }
    LaunchedEffect(Downloads.active.size) { if (Downloads.active.isNotEmpty()) activity.askNotificationsOnce() }

    val statusColor = if (tab != null && topScreen == Screen.None && !switcher && !tab.reader) tab.themeColor ?: cs.surfaceContainer else cs.surface
    SideEffect {
        val c = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        c.isAppearanceLightStatusBars = if (switcher || topScreen != Screen.None || tab == null) !dark else statusColor.luminance() > 0.5f
        c.isAppearanceLightNavigationBars = !dark
    }

    val swipeTarget = remember { arrayOfNulls<Long>(1) }
    fun captureThen(next: () -> Unit) {
        val gv = gecko; val t = Browser.current
        if (gv == null || t == null || gv.session == null) { next(); return }
        // The tap that asked for the picture always goes through: once, and after 160 ms at the latest. A page
        // that can't be captured (still blank, crashed, its compositor paused) never answers, and waiting on
        // it is what made the tabs button and the tab swipe do nothing at all.
        var done = false
        fun go() { if (!done) { done = true; next() } }
        gv.postDelayed({ go() }, 160)
        runCatching {
            gv.capturePixels().accept({ bmp: Bitmap? ->
                // Shrunk and written out off the main thread; only a few previews stay in memory.
                if (bmp != null) dev.vis.ark.data.SessionStore.storeThumb(t.id, bmp, persist = !t.private && !Prefs.forget) { t.thumbVersion++ }
                go()
            }, { go() })
        }.onFailure { go() }
    }

    fun openSwitcher() { dev.vis.ark.Perf.mark("switcherTap"); captureThen { switcher = true; dev.vis.ark.Perf.mark("switcherOpen") } }

    fun menuAction(a: MenuAction) {
        val t = Browser.current
        when (a) {
            MenuAction.EditUrl -> sheet = Sheet.Search(t?.let { dev.vis.ark.browser.Search.queryOf(it.url) ?: it.url } ?: "", t?.private == true, newTab = t == null)
            MenuAction.Summarize -> { sheet = null; if (t != null) pushScreen(Screen.Summary) }
            MenuAction.Find -> { sheet = null; finding = t != null }
            MenuAction.Translate -> sheet = if (t != null) Sheet.Translate else null
            MenuAction.SiteSettings -> sheet = if (t != null) Sheet.Site else null
            MenuAction.History -> { sheet = null; pushScreen(Screen.History) }
            MenuAction.Downloads -> { sheet = null; pushScreen(Screen.Downloads) }
            MenuAction.Extensions -> { sheet = null; pushScreen(Screen.Extensions) }
            MenuAction.Settings -> { sheet = null; pushScreen(Screen.Settings) }
            MenuAction.PrivateTab -> sheet = Sheet.Search(private = true)
            MenuAction.HomeScreen -> {
                sheet = null
                t?.let { tt ->
                    // A site with a web app manifest installs as an app of its own; any other page gets a shortcut.
                    if (dev.vis.ark.browser.WebApps.installable(tt)) kotlin.concurrent.thread {
                        runCatching { dev.vis.ark.browser.WebApps.install(activity, tt) }.onFailure { Browser.host?.snack("Couldn't install: ${it.message}") }
                    } else activity.addToHomeScreen(tt.url, tt.displayTitle)
                }
            }
            MenuAction.Pdf -> {
                sheet = null
                t?.session?.saveAsPdf()?.accept({ stream ->
                    if (stream != null) Downloads.saveStream(activity, stream, (t.displayTitle.take(60).replace(Regex("[\\\\/:*?\"<>|]"), "_")) + ".pdf", "application/pdf", -1, t.url, t.private)
                }, { e -> Browser.host?.snack("Couldn't save PDF: ${e?.message}") })
            }
            MenuAction.Print -> { sheet = null; runCatching { t?.session?.printPageContent() }.onFailure { Browser.host?.snack("Printing isn't available") } }
            MenuAction.Reader -> { sheet = null; t?.let { Browser.toggleReader(it, cs.surface.toArgb(), cs.onSurface.toArgb(), cs.primary.toArgb()) } }
            MenuAction.Hide -> { sheet = null; t?.let { Browser.pickElement(it, cs.inverseSurface.toArgb(), cs.inverseOnSurface.toArgb(), cs.primary.toArgb(), cs.onPrimary.toArgb()) } }
            MenuAction.Duplicate -> { sheet = null; t?.let { Browser.duplicate(it) } }
            MenuAction.Reopen -> { sheet = null; Browser.reopenLast() }
        }
    }

    BackHandler {
        val t = Browser.current
        when {
            sheet != null -> sheet = null
            topScreen != Screen.None -> popScreen()
            switcher -> switcher = false
            finding -> finding = false
            Browser.fullscreen -> t?.session?.exitFullScreen()
            t != null && t.picking -> Browser.pickElement(t)
            t != null && t.reader -> Browser.toggleReader(t, cs.surface.toArgb(), cs.onSurface.toArgb(), cs.primary.toArgb())
            // A page that failed to load with nowhere to go back to: Back returns to the address bar to fix it.
            t != null && t.failedUri != null && !t.canBack && !t.editOffered -> editFailed(t)
            t != null && t.canBack -> t.session?.goBack()
            t != null && t.parentId != null && Browser.tabs.any { it.id == t.parentId } -> Browser.close(t, undoable = false)
            else -> activity.moveTaskToBack(true)
        }
    }

    // Settings › Appearance › "Hide bar while scrolling": the page runs underneath the bottom bar (GeckoView's
    // dynamic toolbar), and the bar slides away as you scroll down and comes back when you scroll up.
    val barShown = !Browser.fullscreen && !MainActivity.inPip && !(ime && sheet == null && !finding && tab != null)
    val collapsible = Prefs.autoHideBar && barShown
    val barPx = remember { mutableIntStateOf(0) }
    val hide = animateFloatAsState(
        if (collapsible && tab != null && Browser.barHidden && sheet == null && !finding && !switcher && topScreen == Screen.None) 1f else 0f,
        MaterialTheme.motionScheme.defaultEffectsSpec(), label = "barHide",
    )
    LaunchedEffect(gecko, collapsible, barPx.intValue) {
        val gv = gecko ?: return@LaunchedEffect
        gv.setDynamicToolbarMaxHeight(if (collapsible) barPx.intValue else 0)
        if (!collapsible) { gv.setVerticalClipping(0); return@LaunchedEffect }
        snapshotFlow { (barPx.intValue * hide.value.coerceIn(0f, 1f)).roundToInt() }.collect { gv.setVerticalClipping(-it) }
    }

    androidx.compose.material3.Surface(color = cs.surface, contentColor = cs.onSurface, modifier = Modifier.fillMaxSize()) {
    Box(Modifier.fillMaxSize()) {
        val homeGradientFullBleed = tab == null && topScreen == Screen.None && !switcher
        Column(Modifier.fillMaxSize().imePadding()) {
            if (!Browser.fullscreen && !MainActivity.inPip && !homeGradientFullBleed) Box(Modifier.fillMaxWidth().background(statusColor).windowInsetsTopHeight(WindowInsets.statusBars))
            Box(Modifier.weight(1f).fillMaxWidth()) {
                val epoch = Browser.viewEpoch
                val coverUp = switcher || topScreen != Screen.None
                val coverColor = cs.surface.toArgb()
                val density = androidx.compose.ui.platform.LocalDensity.current
                val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
                val pullTrigger = with(density) { 72.dp.toPx() }
                var pull by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
                var refreshing by remember { mutableStateOf(false) }
                var pinchProgress by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
                val pinchReady = pinchProgress >= 1f
                LaunchedEffect(tab?.id, tab?.url) {
                    pinchProgress = 0f
                    (gecko as? PullGeckoView)?.resetZoomEstimate()
                }
                LaunchedEffect(pinchReady) {
                    if (pinchReady) haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                }
                AndroidView(
                    factory = { ctx ->
                        PullGeckoView(ctx).also {
                            it.coverUntilFirstPaint(coverColor)
                            it.onPull = { d -> pull = d }
                            it.onRelease = { d ->
                                pull = 0f
                                val t = Browser.current
                                if (d >= pullTrigger && t?.session != null) { refreshing = true; t.session?.reload() }
                            }
                            it.onPinchProgress = { p -> pinchProgress = p }
                            // Android autofill: password managers (Google, Bitwarden, 1Password…) can fill pages.
                            it.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_YES
                            gecko = it
                        }
                    },
                    update = { v ->
                        @Suppress("UNUSED_EXPRESSION") epoch
                        @Suppress("UNUSED_EXPRESSION") Prefs.blockScreenshots
                        @Suppress("UNUSED_EXPRESSION") Prefs.hideRecentsPreview
                        @Suppress("UNUSED_EXPRESSION") dev.vis.ark.security.AppLockController.locked
                        dev.vis.ark.security.WindowSecurityPolicy.applySecureToSurfaceViews(
                            v,
                            dev.vis.ark.security.WindowSecurityPolicy.shouldSecureSurfaces(),
                        )
                        if (v.autofillEnabled != Prefs.systemAutofill) v.autofillEnabled = Prefs.systemAutofill
                        val curTab = Browser.current
                        v.pinchToSummarizeEnabled = dev.vis.ark.security.AiSettingsPolicy.canUsePinchToSummarize(Prefs.aiSummary, Prefs.pinchToSummarize) &&
                            curTab != null &&
                            !Browser.fullscreen &&
                            !curTab.picking &&
                            !coverUp &&
                            sheet == null &&
                            !finding &&
                            curTab.url.isNotBlank() &&
                            curTab.url != "about:blank"
                        v.onPinchSummarize = {
                            pinchProgress = 0f
                            if (Browser.current != null && topScreen == Screen.None && !switcher && sheet == null) {
                                pushScreen(Screen.Summary)
                            }
                        }
                        val s = curTab?.session
                        if (s != null && s.isOpen && !coverUp) {
                            if (v.session !== s) { if (v.session != null) v.releaseSession(); v.setSession(s) }
                            v.visibility = View.VISIBLE
                        } else {
                            if (v.session != null && (s == null || !s.isOpen || v.session !== s)) v.releaseSession()
                            v.visibility = View.INVISIBLE
                        }
                    },
                    // While the bar can hide, GeckoView keeps one constant size reaching under the bar (no reflow
                    // per animation frame); the part the bar covers is reported through vertical clipping.
                    modifier = Modifier.fillMaxSize().layout { m, c ->
                        val extra = if (collapsible) (barPx.intValue * (1f - hide.value.coerceIn(0f, 1f))).roundToInt() else 0
                        val h = c.maxHeight + extra
                        val p = m.measure(c.copy(minHeight = h, maxHeight = h))
                        layout(c.maxWidth, c.maxHeight) { p.place(0, 0) }
                    },
                )
                // Pull-to-refresh indicator: follows the finger, spins while the page reloads.
                val loading = tab?.loading == true
                LaunchedEffect(refreshing, loading) {
                    if (refreshing) { kotlinx.coroutines.delay(450); if (!loading) refreshing = false }
                }
                LaunchedEffect(loading) { if (!loading) { kotlinx.coroutines.delay(250); refreshing = false } }
                val shownPull = animateFloatAsState(if (refreshing) pullTrigger else pull, if (pull > 0f) androidx.compose.animation.core.snap() else MaterialTheme.motionScheme.fastEffectsSpec(), label = "pull")
                if (tab != null && (shownPull.value > 1f || refreshing)) {
                    val progress = (shownPull.value / pullTrigger).coerceIn(0f, 1f)
                    Box(
                        Modifier.align(Alignment.TopCenter).graphicsLayer {
                            translationY = (kotlin.math.min(shownPull.value, pullTrigger * 1.6f) * 0.8f) - 24.dp.toPx()
                            alpha = if (refreshing) 1f else progress
                            scaleX = 0.6f + 0.4f * progress; scaleY = scaleX
                        }.size(44.dp).clip(CircleShape).background(cs.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (refreshing) androidx.compose.material3.CircularProgressIndicator(Modifier.size(24.dp), color = cs.onPrimaryContainer, strokeWidth = 3.dp)
                        else MIcon(Sym.Refresh, "Refresh", Modifier.graphicsLayer { rotationZ = progress * 270f }, tint = if (progress >= 1f) cs.primary else cs.onPrimaryContainer)
                    }
                }
                // Pinch-in to summarize indicator: rises smoothly with two-finger pinch progress.
                val shownPinch = animateFloatAsState(
                    pinchProgress,
                    if (pinchProgress > 0f) androidx.compose.animation.core.snap() else MaterialTheme.motionScheme.fastEffectsSpec(),
                    label = "pinchSummarize",
                )
                if (tab != null && shownPinch.value > 0.02f && !coverUp && sheet == null) {
                    val p = shownPinch.value.coerceIn(0f, 1f)
                    val ready = p >= 1f
                    androidx.compose.material3.Surface(
                        shape = CircleShape,
                        color = if (ready) cs.primaryContainer else cs.surfaceContainerHighest,
                        contentColor = if (ready) cs.onPrimaryContainer else cs.onSurface,
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 20.dp)
                            .graphicsLayer {
                                alpha = (p * 1.6f).coerceIn(0f, 1f)
                                val s = 0.86f + 0.14f * p
                                scaleX = s; scaleY = s
                            },
                    ) {
                        androidx.compose.foundation.layout.Row(
                            Modifier.padding(start = 10.dp, end = 18.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                                androidx.compose.material3.CircularProgressIndicator(
                                    progress = { p },
                                    modifier = Modifier.size(32.dp),
                                    strokeWidth = 3.dp,
                                    color = if (ready) cs.primary else cs.primary.copy(alpha = 0.85f),
                                    trackColor = cs.surfaceVariant,
                                )
                                MIcon(
                                    Sym.Bolt,
                                    null,
                                    Modifier.size(16.dp),
                                    tint = if (ready) cs.primary else cs.onSurfaceVariant,
                                )
                            }
                            androidx.compose.foundation.layout.Spacer(Modifier.size(10.dp))
                            androidx.compose.material3.Text(
                                if (ready) "Release to summarize" else "Pinch to summarize",
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }
                    }
                }
                if (tab == null) {
                    if (Prefs.homeMode == 1) BlankHome(onSearch = { sheet = Sheet.Search() })
                    else HomeScreen(activity, onSearch = { sheet = Sheet.Search() })
                }
                if (finding && tab != null) FindBar(tab, onClose = { finding = false }, modifier = Modifier.align(Alignment.BottomCenter))
                // Reading mode: read the article aloud.
                if (tab != null && tab.reader && !finding && sheet == null) ListenPill(activity, tab, Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp))
                // Saved logins for the focused sign-in field (Ark's password manager), above the keyboard.
                val offer = Browser.loginOffer
                if (offer != null && offer.tabId == tab?.id && !finding && !switcher && topScreen == Screen.None && sheet == null) {
                    LoginBar(offer, Modifier.align(Alignment.BottomCenter))
                }
            }
            if (barShown) {
                BottomBar(
                    hidden = { hide.value },
                    onBarHeight = { barPx.intValue = it },
                    tab = tab,
                    tabCount = Browser.visibleTabs(tab?.private == true).size,
                    onTabs = { openSwitcher() },
                    onTabsLong = { tab?.let { Browser.close(it) } },
                    onNew = { openNew(tab?.private == true) },
                    onNewLong = { sheet = Sheet.Search(private = true) },
                    onMenu = { sheet = Sheet.Menu },
                    onSwipe = { dir ->
                        // Several steps can fire before the (async) thumbnail capture finishes, so step from
                        // the tab we're already heading to rather than the one still on screen.
                        val cur = Browser.current
                        val list = Browser.visibleTabs(cur?.private == true)
                        val i = list.indexOfFirst { it.id == (swipeTarget[0] ?: Browser.currentId) }
                        list.getOrNull(i + dir)?.let { target ->
                            swipeTarget[0] = target.id
                            captureThen { Browser.select(target); if (swipeTarget[0] == target.id) swipeTarget[0] = null }
                        }
                    },
                )
            }
        }

        // ---- Tab switcher
        AnimatedVisibility(
            switcher,
            enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) + scaleIn(MaterialTheme.motionScheme.defaultSpatialSpec(), initialScale = 1.08f),
            exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) + scaleOut(MaterialTheme.motionScheme.fastSpatialSpec(), targetScale = 1.08f),
        ) {
            TabSwitcher(
                onClose = { switcher = false },
                onNewTab = { priv -> switcher = false; openNew(priv) },
                onSettings = { switcher = false; pushScreen(Screen.Settings) },
            )
        }

        // ---- Sheets (Arc-style)
        ArcSheet(sheet != null, onDismiss = { sheet = null }) {
            val t = Browser.current
            when (val s = sheet ?: lastSheet) {
                is Sheet.Search -> SearchSheetContent(activity, s.prefill, s.private, s.newTab, onDone = { sheet = null }, onBrowse = { q -> sheet = Sheet.Browse(q) })
                is Sheet.Browse -> BrowseContent(s.query, onDone = { sheet = null })
                Sheet.Menu -> MenuSheetContent(t, ::menuAction, onDismiss = { sheet = null })
                Sheet.Translate -> if (t != null) TranslateContent(t, onDone = { sheet = null })
                Sheet.Site -> if (t != null) SiteSettingsContent(t, onDone = { sheet = null })
                null -> Unit
            }
        }

        // ---- Long-press context menu
        val ctxReq = Browser.prompts.firstOrNull() as? Req.Context
        var lastCtx by remember { mutableStateOf<Req.Context?>(null) }
        if (ctxReq != null) lastCtx = ctxReq
        ArcSheet(ctxReq != null, onDismiss = { ctxReq?.let { Browser.pop(it) } }) {
            lastCtx?.let { r -> ContextMenuContent(r.tab, r.el, onDone = { Browser.pop(r) }) }
        }

        // ---- Full-screen pages (real back stack + scroll/state preservation across nested navigation)
        val motion = MaterialTheme.motionScheme
        AnimatedContent(
            topScreen,
            transitionSpec = { fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) },
            label = "screen",
        ) { sc ->
            stateHolder.SaveableStateProvider(sc) {
                when (sc) {
                    Screen.None -> Box(Modifier)
                    Screen.Settings -> SettingsScreen(
                        activity = activity,
                        onBack = ::popScreen,
                        onOpen = ::pushScreen,
                        onCloseAll = ::clearScreens,
                    )
                    Screen.History -> HistoryScreen(
                        onBack = ::popScreen,
                        onOpenClearData = { pushScreen(Screen.ClearData) },
                        onOpenTab = ::clearScreens,
                    )
                    Screen.ClearData -> ClearDataScreen(onBack = ::popScreen)
                    Screen.Downloads -> DownloadsScreen(activity, onBack = ::popScreen)
                    Screen.Extensions -> ExtensionsScreen(onBack = ::popScreen, onOpenTab = ::clearScreens)
                    Screen.Passwords -> PasswordsScreen(activity, onBack = ::popScreen, onOpenTab = ::clearScreens)
                    Screen.Ai -> AiProviderScreen(onBack = ::popScreen)
                    Screen.SearchEngine -> SearchEngineScreen(onBack = ::popScreen)
                    Screen.SecureDns -> SecureDnsScreen(onBack = ::popScreen)
                    Screen.Backup -> BackupScreen(activity, onBack = ::popScreen)
                    Screen.Summary -> {
                        val t = Browser.current
                        if (t != null) {
                            SummaryScreen(
                                tab = t,
                                onBack = ::popScreen,
                                onOpenAiSettings = { pushScreen(Screen.Ai) },
                            )
                        } else {
                            LaunchedEffect(Unit) { popScreen() }
                        }
                    }
                }
            }
        }

        PromptHost()

        // Swipe a snackbar sideways (or tap its text) to get rid of it straight away.
        SnackbarHost(snackHost, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 96.dp)) { data ->
            val swipe = androidx.compose.material3.rememberSwipeToDismissBoxState()
            androidx.compose.material3.SwipeToDismissBox(
                swipe, backgroundContent = {},
                onDismiss = { data.dismiss() },
            ) {
                androidx.compose.material3.Snackbar(data, Modifier.pointerInputTap { data.dismiss() })
            }
        }
    }
}
}

@Composable
private fun ListenPill(activity: MainActivity, t: dev.vis.ark.browser.Tab, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val L = dev.vis.ark.browser.Listen
    val mine = L.tab === t
    androidx.compose.material3.Surface(shape = CircleShape, color = cs.primaryContainer, shadowElevation = 6.dp, modifier = modifier) {
        androidx.compose.foundation.layout.Row(Modifier.padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!mine) {
                androidx.compose.material3.TextButton(onClick = { L.start(activity, t) }) {
                    MIcon(Sym.Headphones, null, tint = cs.onPrimaryContainer)
                    androidx.compose.foundation.layout.Spacer(Modifier.size(8.dp))
                    androidx.compose.material3.Text("Listen", color = cs.onPrimaryContainer)
                }
            } else {
                androidx.compose.material3.IconButton(onClick = { L.previous() }) { MIcon(Sym.SkipPrevious, "Previous sentence", tint = cs.onPrimaryContainer) }
                androidx.compose.material3.IconButton(onClick = { L.toggle() }) { MIcon(if (L.playing) Sym.Pause else Sym.PlayArrow, if (L.playing) "Pause" else "Play", tint = cs.onPrimaryContainer) }
                androidx.compose.material3.IconButton(onClick = { L.next() }) { MIcon(Sym.SkipNext, "Next sentence", tint = cs.onPrimaryContainer) }
                androidx.compose.material3.Text("${L.index + 1}/${L.count}", style = MaterialTheme.typography.labelMedium, color = cs.onPrimaryContainer)
                androidx.compose.material3.IconButton(onClick = { L.stop() }) { MIcon(Sym.Close, "Stop", tint = cs.onPrimaryContainer) }
            }
        }
    }
}
