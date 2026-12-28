@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package dev.vis.ark.ui

import android.content.ClipData
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.vis.ark.browser.Browser
import dev.vis.ark.browser.DevTools
import dev.vis.ark.browser.Grip
import dev.vis.ark.t
import kotlinx.coroutines.launch

private val mono: TextStyle @Composable get() = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, lineHeight = 17.sp, letterSpacing = 0.sp)

/** Site settings › DevTools: developer tools for the page, which stays visible and usable above them. */
@Composable
fun DevToolsPanel(tools: DevTools?) {
    val motion = MaterialTheme.motionScheme
    var last by remember { mutableStateOf<DevTools?>(null) }
    if (tools != null) last = tools
    AnimatedVisibility(
        tools != null, Modifier.fillMaxSize(),
        enter = slideInVertically(motion.defaultSpatialSpec()) { it }, exit = slideOutVertically(motion.fastSpatialSpec()) { it },
    ) {
        var tall by remember { mutableStateOf(false) }
        BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().imePadding(), contentAlignment = Alignment.BottomCenter) {
            val share by animateFloatAsState(if (tall) 1f else 0.55f, motion.defaultSpatialSpec(), label = "devtools")
            Surface(
                shape = RoundedCornerShape(topStart = rd(36.dp), topEnd = rd(36.dp)), color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 12.dp,
                modifier = Modifier.widthIn(max = 900.dp).fillMaxWidth().height((maxHeight * share).coerceAtLeast(320.dp).coerceAtMost(maxHeight)),
            ) { last?.let { Tools(it, tall) { tall = !tall } } }
        }
    }
}

@Composable
private fun Tools(d: DevTools, tall: Boolean, onSize: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    var tab by remember(d) { mutableIntStateOf(0) }
    BackHandler { if (d.request != null && tab == 2) d.request = null else DevTools.shut() }
    LaunchedEffect(tab, d.state) {
        if (d.state == DevTools.State.Ready) when (tab) { 1 -> d.openElements(); 3 -> d.openStorage(); 4 -> d.openSources() }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 10.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("DevTools".t, style = MaterialTheme.typography.titleLarge, maxLines = 1)
                Text(d.tab.host, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (d.state == DevTools.State.Ready) IconButton(onClick = { d.reload() }) { MIcon(Sym.Refresh, "Reload".t) }
            IconButton(onClick = onSize) { MIcon(if (tall) Sym.KeyboardArrowDown else Sym.KeyboardArrowUp, if (tall) "Smaller".t else "Larger".t) }
            IconButton(onClick = { DevTools.shut() }) { MIcon(Sym.Close, "Close".t) }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Console".t, "Elements".t, "Network".t, "Storage".t, "Sources".t).forEachIndexed { i, name ->
                FilterChip(i == tab, { tab = i }, { Text(name) }, shape = RoundedCornerShape(rd(12.dp)))
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth().navigationBarsPadding()) {
            when (d.state) {
                DevTools.State.Connecting -> Waiting()
                DevTools.State.Failed -> Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("The tools couldn't connect to this page.".t, color = cs.onSurfaceVariant)
                    TextButton(onClick = { DevTools.open(d.tab) }) { Text("Try again".t) }
                }
                DevTools.State.Ready -> when (tab) { 0 -> Console(d); 1 -> Elements(d); 2 -> Network(d); 3 -> Storage(d); else -> Sources(d) }
            }
        }
    }
}

@Composable
private fun Waiting() = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }

@Composable
private fun Note(text: String) = Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant) }

@Composable
private fun copier(): (String) -> Unit {
    val clipboard = LocalClipboard.current; val scope = rememberCoroutineScope()
    return { s -> scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("DevTools", s.take(200_000)))) }; Browser.host?.snack("Copied".t) }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, action: ImeAction = ImeAction.Search, lines: Int = 1, trailing: (@Composable () -> Unit)? = null, onAction: () -> Unit = {}) = OutlinedTextField(
    value, onChange, modifier.fillMaxWidth(), textStyle = mono, singleLine = lines == 1, maxLines = lines, placeholder = { Text(hint, style = MaterialTheme.typography.bodySmall, maxLines = 1) },
    trailingIcon = trailing, shape = RoundedCornerShape(rd(16.dp)),
    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = action),
    keyboardActions = KeyboardActions(onAny = { onAction() }),
)

// ======================================================================= Console

@Composable
private fun Console(d: DevTools) {
    val cs = MaterialTheme.colorScheme
    val list = rememberLazyListState()
    var code by remember(d) { mutableStateOf("") }
    // New lines are followed, unless someone has scrolled up to read.
    var follow by remember(d) { mutableStateOf(true) }
    LaunchedEffect(list.isScrollInProgress) { if (list.isScrollInProgress) follow = false else if (!list.canScrollForward) follow = true }
    LaunchedEffect(d.log.size) { if (follow && d.log.isNotEmpty()) { list.scrollToItem(d.log.size - 1); follow = true } }
    fun run() { if (code.isNotBlank()) { follow = true; d.run(code); code = "" } }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), list, contentPadding = PaddingValues(vertical = 6.dp)) {
            items(d.log) { l ->
                val (back, ink) = when (l.level) {
                    DevTools.Level.Error -> cs.errorContainer to cs.onErrorContainer
                    DevTools.Level.Warn -> cs.tertiaryContainer to cs.onTertiaryContainer
                    else -> Color.Transparent to cs.onSurface
                }
                val input = l.level == DevTools.Level.Input
                Row(Modifier.fillMaxWidth().background(back).then(if (input) Modifier.clickable { code = l.parts[0].text } else Modifier).padding(horizontal = 16.dp, vertical = 5.dp)) {
                    Text(when (l.level) { DevTools.Level.Input -> "›"; DevTools.Level.Result -> "‹"; else -> " " }, style = mono, color = cs.primary, modifier = Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        l.parts.forEach { Value(d, null, it, 0, if (input) cs.primary else ink, quoted = l.level == DevTools.Level.Result) }
                        if (l.where != null) Text(l.where, style = mono, color = ink.copy(alpha = 0.65f), maxLines = 1, overflow = TextOverflow.StartEllipsis)
                    }
                    if (l.times > 1) Text("×${l.times}", style = mono, color = ink)
                }
                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.4f))
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, bottom = 6.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Field(code, { code = it }, "Run JavaScript on this page".t, Modifier.weight(1f).onPreviewKeyEvent { e -> (e.key == Key.Enter && !e.isShiftPressed).also { if (it && e.type == KeyEventType.KeyDown) run() } }, ImeAction.Send, lines = 5, onAction = ::run)
            IconButton(onClick = ::run, enabled = code.isNotBlank()) { MIcon(Sym.PlayArrow, "Run".t) }
            IconButton(onClick = { d.log.clear() }) { MIcon(Sym.Delete, "Clear".t) }
        }
    }
}

/** A value from the page. One that has something in it opens. */
@Composable
private fun Value(d: DevTools, name: String?, g: Grip, depth: Int, ink: Color, quoted: Boolean) {
    val cs = MaterialTheme.colorScheme
    var open by remember(g) { mutableStateOf(false) }
    val text = buildAnnotatedString {
        if (g.actor != null) withStyle(SpanStyle(color = cs.primary)) { append(if (open) "▾ " else "▸ ") } else if (name != null) append("  ")
        if (name != null) withStyle(SpanStyle(color = cs.primary)) { append(name); append(": ") }
        append(if (g.string && quoted) "\"" + g.text.take(20_000) + "\"" else g.text.take(20_000))
    }
    Column(Modifier.padding(start = if (depth > 0) 10.dp else 0.dp)) {
        if (g.actor != null) Text(text, style = mono, color = ink, modifier = Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 1.dp), maxLines = if (open) 2 else 6, overflow = TextOverflow.Ellipsis)
        else SelectionContainer { Text(text, style = mono, color = ink, modifier = Modifier.padding(vertical = 1.dp)) }
        if (open) {
            val inside by produceState<List<Pair<String, Grip>>?>(null, g) { value = d.inside(g) }
            inside?.forEach { (k, v) -> Value(d, k, v, depth + 1, ink, quoted = true) }
        }
    }
}

// ======================================================================= Elements

@Composable
private fun Elements(d: DevTools) {
    val cs = MaterialTheme.colorScheme
    val root = d.root ?: return Waiting()
    val rows = ArrayList<DevTools.Node>()
    fun walk(n: DevTools.Node) { n.children?.forEach { c -> if (c.type != 3 || c.value.isNotBlank()) { rows += c; if (c.open) walk(c) } } }
    walk(root)
    val list = rememberLazyListState()
    LaunchedEffect(d.shown) { if (d.shown > 0) rows.indexOf(d.selected).takeIf { it >= 0 }?.let { list.animateScrollToItem((it - 2).coerceAtLeast(0)) } }
    var editing by remember(d) { mutableStateOf<Pair<DevTools.Node, String>?>(null) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { d.pick() }) { MIcon(Sym.AdsClick, "Pick something on the page".t, tint = if (d.picking) cs.primary else cs.onSurfaceVariant) }
            val n = d.selected
            if (n == null) Text(if (d.picking) "Tap something on the page".t else "Pick something on the page".t, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            else {
                val scope = rememberCoroutineScope(); val copy = copier()
                Text(n.name, style = mono, color = cs.primary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                IconButton(onClick = { scope.launch { d.html(n)?.let(copy) } }) { MIcon(Sym.ContentCopy, "Copy".t) }
                IconButton(onClick = { scope.launch { d.html(n)?.let { editing = n to it } } }) { MIcon(Sym.Edit, "Edit".t) }
                IconButton(onClick = { d.delete(n) }) { MIcon(Sym.Delete, "Delete".t) }
                IconButton(onClick = { d.select(null) }) { MIcon(Sym.KeyboardArrowDown, "Close".t) }
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), list, contentPadding = PaddingValues(bottom = 12.dp)) { items(rows, key = { it.actor }) { ElementRow(d, it) } }
        d.selected?.takeIf { it.type == 1 }?.let { HorizontalDivider(); Box(Modifier.weight(1.2f)) { StylesOf(d, it) } }
    }
    editing?.let { (n, html) ->
        var text by remember(n) { mutableStateOf(html) }
        PageDialog({ editing = null }, { Text("Edit HTML".t) }, {
            OutlinedTextField(text, { text = it }, Modifier.fillMaxSize(), textStyle = mono, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false))
        }, { TextButton(onClick = { d.setHtml(n, text); editing = null }) { Text("Save".t) } }, { TextButton(onClick = { editing = null }) { Text("Cancel".t) } })
    }
}

@Composable
private fun ElementRow(d: DevTools, n: DevTools.Node) {
    val cs = MaterialTheme.colorScheme
    val quiet = SpanStyle(color = cs.onSurfaceVariant)
    val text = buildAnnotatedString {
        when (n.type) {
            1 -> {
                withStyle(quiet) { append("<") }; withStyle(SpanStyle(color = cs.primary)) { append(n.name) }
                n.attrs.forEach { (k, v) -> withStyle(SpanStyle(color = cs.tertiary)) { append(" $k") }; if (v.isNotEmpty()) { withStyle(quiet) { append("=\"") }; append(v.take(300)); withStyle(quiet) { append("\"") } } }
                withStyle(quiet) { append(">") }
                n.inline?.let { append(it.trim().take(300)); withStyle(quiet) { append("</${n.name}>") } }
                if (n.more && !n.open) withStyle(quiet) { append("…") }
            }
            3 -> append("\"${n.value.trim().take(500)}\"")
            8 -> withStyle(quiet) { append("<!--${n.value.take(300)}-->") }
            10 -> withStyle(quiet) { append("<!DOCTYPE ${n.name}>") }
            else -> withStyle(quiet) { append(n.name) }
        }
    }
    // Deep pages would run off the side of a phone: past a point, rows no longer move over.
    val indent = (n.depth.coerceAtMost(16) * 10).dp
    Row(Modifier.fillMaxWidth().background(if (d.selected === n) cs.secondaryContainer else Color.Transparent).clickable { if (d.selected === n && n.more) d.toggle(n) else d.select(n) }.padding(start = 6.dp + indent, end = 12.dp), verticalAlignment = Alignment.Top) {
        if (n.more) Box(Modifier.size(28.dp).clickable { d.toggle(n) }, contentAlignment = Alignment.Center) { Text(if (n.open) "▾" else "▸", style = mono, color = cs.primary) }
        else Spacer(Modifier.width(28.dp))
        Text(text, style = mono, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(vertical = 5.dp))
    }
}

@Composable
private fun StylesOf(d: DevTools, n: DevTools.Node) {
    val cs = MaterialTheme.colorScheme
    var computed by remember { mutableStateOf(false) }
    val s by produceState<DevTools.Styles?>(null, n, n.json) { value = d.stylesOf(n) }
    val styles = s ?: return Waiting()
    SelectionContainer {
        LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
            item {
                androidx.compose.foundation.text.selection.DisableSelection {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(!computed, { computed = false }, { Text("Styles".t) }, shape = RoundedCornerShape(rd(12.dp)))
                        FilterChip(computed, { computed = true }, { Text("Computed".t) }, shape = RoundedCornerShape(rd(12.dp)))
                    }
                }
            }
            if (computed) {
                styles.box?.let { b ->
                    fun sides(p: String, end: String = "") = listOf("top", "right", "bottom", "left").joinToString(" ") { b.optString("$p-$it$end") }
                    item { Text("${b.optString("width")} × ${b.optString("height")}\nmargin: ${sides("margin")}\nborder: ${sides("border", "-width")}\npadding: ${sides("padding")}", style = mono, color = cs.tertiary, modifier = Modifier.padding(vertical = 6.dp)) }
                }
                items(styles.computed) { (k, v) -> Pairs(k, v) }
            } else {
                if (styles.rules.isEmpty()) item { Text("Nothing here".t, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant) }
                items(styles.rules) { r ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        if (r.where != null) Text(r.where, style = mono, color = cs.onSurfaceVariant)
                        Text(r.selector + " {", style = mono, color = if (r.inherited) cs.onSurfaceVariant else cs.primary)
                        r.lines.forEach { l -> val at = l.indexOf(':'); Pairs(l.substring(0, at.coerceAtLeast(0)), l.substring(at + 1).trim().take(2000), 14) }
                        Text("}", style = mono, color = cs.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun Pairs(k: String, v: String, start: Int = 0) = Text(
    buildAnnotatedString { withStyle(SpanStyle(color = MaterialTheme.colorScheme.tertiary)) { append(k) }; append(": "); append(v) },
    style = mono, modifier = Modifier.padding(start = start.dp, top = 1.dp, bottom = 1.dp),
)

// ======================================================================= Network

private fun bytes(n: Long) = when { n < 0 -> ""; n < 1000 -> "$n B"; n < 1_000_000 -> "%.1f kB".format(n / 1e3); else -> "%.1f MB".format(n / 1e6) }

@Composable
private fun Network(d: DevTools) {
    val cs = MaterialTheme.colorScheme
    d.request?.let { return RequestDetails(d, it) }
    var find by remember(d) { mutableStateOf("") }
    val shown = d.requests.filter { find.isBlank() || it.url.contains(find, true) || it.kind.contains(find, true) || it.mime.contains(find, true) }
    if (d.requests.isEmpty()) return Note("Reload the page to see everything it loads.".t)
    Column(Modifier.fillMaxSize()) {
        Field(find, { find = it }, "Search".t, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(shown, key = { it.id }) { r ->
                val bad = r.blocked || (r.status.toIntOrNull() ?: 0) >= 400
                Column(Modifier.fillMaxWidth().clickable { d.request = r }.padding(horizontal = 16.dp, vertical = 7.dp)) {
                    Text(r.url.substringBefore('?').trimEnd('/').substringAfterLast('/').ifEmpty { r.url }, style = mono, color = if (bad) cs.error else cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(r.method, if (r.blocked) "Blocked".t else r.status.ifEmpty { "…" }, r.mime.ifEmpty { r.kind }, bytes(r.size).ifEmpty { null }, r.time.takeIf { it >= 0 }?.let { "$it ms" }, if (r.cached) "Cache" else null, android.net.Uri.parse(r.url).host).joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.4f))
            }
        }
        Text("%s requests".t(shown.size) + " · " + bytes(shown.sumOf { it.size.coerceAtLeast(0) }), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
    }
}

@Composable
private fun RequestDetails(d: DevTools, r: DevTools.Request) {
    val cs = MaterialTheme.colorScheme; val copy = copier()
    var body by remember(r) { mutableStateOf(false) }
    val got by produceState<Pair<Boolean, DevTools.Details?>>(false to null, r) { value = true to d.details(r) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { d.request = null }) { MIcon(Sym.ArrowBack, "Back".t) }
            FilterChip(!body, { body = false }, { Text("Headers".t) }, shape = RoundedCornerShape(rd(12.dp)))
            Spacer(Modifier.width(8.dp))
            FilterChip(body, { body = true }, { Text("Response".t) }, shape = RoundedCornerShape(rd(12.dp)))
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { copy(if (body) got.second?.body.orEmpty() else r.url) }) { MIcon(Sym.ContentCopy, "Copy".t) }
        }
        if (!got.first) return@Column Waiting()
        val x = got.second ?: return@Column Note("Nothing here".t)
        if (body) {
            val image = remember(x) { x.image?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull() } }
            if (image != null) Image(image.asImageBitmap(), null, Modifier.fillMaxSize().padding(16.dp))
            else if (x.body != null) Code(x.body) else Note("Nothing here".t)
        } else SelectionContainer {
            LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                item { Text("${r.method} ${r.url}", style = mono) }
                fun part(title: String, l: List<Pair<String, String>>) { if (l.isNotEmpty()) { item { SectionLabel(title) }; items(l) { (k, v) -> Pairs(k, v) } } }
                part("Response".t, x.got); part("Request".t, x.sent)
                if (x.posted != null) { item { SectionLabel("Sent".t) }; item { Text(x.posted.take(50_000), style = mono, color = cs.onSurface) } }
            }
        }
    }
}

// ======================================================================= Storage

@Composable
private fun Storage(d: DevTools) {
    val cs = MaterialTheme.colorScheme
    var kind by remember(d) { mutableStateOf("cookies") }
    val names = mapOf("cookies" to "Cookies".t, "local-storage" to "Local storage".t, "session-storage" to "Session storage".t, "indexed-db" to "IndexedDB", "Cache" to "Cache")
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DevTools.STORES.forEach { k -> FilterChip(k == kind, { kind = k }, { Text(names[k] ?: k) }, shape = RoundedCornerShape(rd(12.dp))) }
        }
        val s = d.stores[kind] ?: return@Column Waiting()
        val all by produceState<List<Pair<Pair<String, String?>, List<DevTools.Item>>>?>(null, s, s.version) { value = s.places.map { it to d.items(s, it).orEmpty() } }
        val found = all ?: return@Column Waiting()
        if (found.all { it.second.isEmpty() }) return@Column Note("Nothing here".t)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 12.dp)) {
            found.forEach { (place, list) ->
                item { SectionLabel(listOfNotNull(place.first, place.second?.let { runCatching { org.json.JSONArray(it).let { a -> (0 until a.length()).joinToString(" › ") { i -> a.optString(i) } } }.getOrDefault(it) }).joinToString(" › "), Modifier.padding(horizontal = 8.dp)) }
                items(list) { i -> StoredItem(i) { d.remove(s, place, i) } }
            }
        }
    }
}

@Composable
private fun StoredItem(i: DevTools.Item, onDelete: () -> Unit) {
    val cs = MaterialTheme.colorScheme; val copy = copier()
    var open by remember(i) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 16.dp, vertical = 6.dp)) {
        Text(i.name, style = mono, color = cs.primary, maxLines = if (open) 10 else 1, overflow = TextOverflow.Ellipsis)
        if (i.value.isNotEmpty()) Text(i.value.take(20_000), style = mono, maxLines = if (open) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
        if (open) {
            i.more.forEach { (k, v) -> Pairs(k, v) }
            Row {
                TextButton(onClick = { copy(i.value.ifEmpty { i.name }) }) { Text("Copy".t) }
                TextButton(onClick = onDelete) { Text("Delete".t, color = cs.error) }
            }
        }
    }
    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.4f))
}

// ======================================================================= Sources

@Composable
private fun Sources(d: DevTools) {
    val cs = MaterialTheme.colorScheme
    var shown by remember(d) { mutableStateOf<DevTools.Source?>(null) }
    var find by remember(d) { mutableStateOf("") }
    val s = shown
    if (s != null) {
        BackHandler { shown = null }
        val copy = copier()
        val got by produceState<Pair<Boolean, String?>>(false to null, s) { value = true to d.textOf(s) }
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { shown = null }) { MIcon(Sym.ArrowBack, "Back".t) }
                Text(s.url, style = mono, maxLines = 1, overflow = TextOverflow.StartEllipsis, modifier = Modifier.weight(1f))
                IconButton(onClick = { got.second?.let(copy) }) { MIcon(Sym.ContentCopy, "Copy".t) }
            }
            if (!got.first) Waiting() else got.second?.let { Code(it) } ?: Note("Nothing here".t)
        }
        return
    }
    if (d.sources.isEmpty()) return Waiting()
    Column(Modifier.fillMaxSize()) {
        Field(find, { find = it }, "Search".t, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        val list = d.sources.filter { find.isBlank() || it.url.contains(find, true) }.sortedBy { it.url }.groupBy { android.net.Uri.parse(it.url).host ?: "" }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 12.dp)) {
            list.forEach { (host, files) ->
                item { SectionLabel(host, Modifier.padding(horizontal = 8.dp)) }
                items(files) { f ->
                    Row(Modifier.fillMaxWidth().clickable { shown = f }.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text(if (f.css) "CSS" else "JS", style = mono, color = if (f.css) cs.tertiary else cs.primary, modifier = Modifier.width(34.dp))
                        Text(f.url.substringAfter("://").substringAfter('/', "").ifEmpty { "/" }, style = mono, maxLines = 2, overflow = TextOverflow.StartEllipsis)
                    }
                }
            }
        }
    }
}

/** A file, with its line numbers and a search that jumps from one find to the next. */
@Composable
private fun Code(text: String) {
    val cs = MaterialTheme.colorScheme
    // Squeezed files are one enormous line, which nothing could lay out: it is shown in pieces, under one number.
    val lines = remember(text) { text.split('\n').flatMapIndexed { n, l -> if (l.length <= 1500) listOf(n + 1 to l) else l.chunked(1500).mapIndexed { i, c -> (if (i == 0) n + 1 else 0) to c } } }
    var find by remember(text) { mutableStateOf("") }
    var at by remember(text, find) { mutableIntStateOf(-1) }
    val list = rememberLazyListState(); val scope = rememberCoroutineScope()
    val hits = remember(lines, find) { if (find.length < 2) emptyList() else lines.indices.filter { lines[it].second.contains(find, true) } }
    fun go(by: Int) { if (hits.isNotEmpty()) { at = (at + by + hits.size) % hits.size; scope.launch { list.scrollToItem((hits[at] - 1).coerceAtLeast(0)) } } }
    Column(Modifier.fillMaxSize()) {
        Field(find, { find = it }, "Search".t, Modifier.padding(horizontal = 16.dp, vertical = 4.dp), trailing = if (find.length < 2) null else ({
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${at + 1}/${hits.size}", style = mono)
                IconButton(onClick = { go(1) }) { MIcon(Sym.KeyboardArrowDown, "Next".t) }
            }
        })) { go(1) }
        SelectionContainer(Modifier.weight(1f)) {
            LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = 12.dp)) {
                itemsIndexed(lines) { i, (n, l) ->
                    Row(Modifier.fillMaxWidth().background(if (at >= 0 && hits.getOrNull(at) == i) cs.secondaryContainer else Color.Transparent).padding(end = 12.dp)) {
                        androidx.compose.foundation.text.selection.DisableSelection { Text(if (n > 0) "$n" else "", style = mono, color = cs.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.width(44.dp).padding(end = 8.dp)) }
                        Text(l, style = mono, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
