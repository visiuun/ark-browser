@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package dev.vis.ark.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.vis.ark.browser.Browser
import dev.vis.ark.browser.Search
import dev.vis.ark.data.Prefs
import dev.vis.ark.net.Net

/**
 * Full-screen Search Engine Selector with built-in engine logos, custom search engine management
 * (add/edit/delete), favicon detection, strict URL validation, and restore defaults.
 */
@Composable
fun SearchEngineScreen(onBack: () -> Unit) {
    LaunchedEffect(Unit) { Search.loadCustom() }
    val cs = MaterialTheme.colorScheme
    var editorOpen by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var draftName by rememberSaveable { mutableStateOf("") }
    var draftTemplate by rememberSaveable { mutableStateOf("") }
    var draftSuggestion by rememberSaveable { mutableStateOf("") }
    var deleting by remember { mutableStateOf<Search.EngineDef?>(null) }
    var confirmRestore by remember { mutableStateOf(false) }

    fun openAdd() {
        editingId = null
        draftName = ""
        draftTemplate = "https://"
        draftSuggestion = ""
        editorOpen = true
    }

    fun openEdit(e: Search.EngineDef) {
        editingId = e.id
        draftName = e.name
        draftTemplate = e.template
        draftSuggestion = e.suggestionUrl
        editorOpen = true
    }

    if (editorOpen) {
        CustomEngineEditorScreen(
            isEditing = editingId != null,
            editingId = editingId,
            name = draftName,
            onNameChange = { draftName = it },
            template = draftTemplate,
            onTemplateChange = { draftTemplate = it },
            suggestionUrl = draftSuggestion,
            onSuggestionChange = { draftSuggestion = it },
            onBack = { editorOpen = false },
            onSaved = { def ->
                Prefs.searchEngine = def.id
                editorOpen = false
                Browser.host?.snack(if (editingId == null) "Added ${def.name}" else "Updated ${def.name}")
            },
        )
        return
    }

    val builtIn = Search.builtInEngines
    val custom = Search.customEngines.toList()
    val canRestore = custom.isNotEmpty() || Prefs.searchEngine != builtIn[0].id

    FullScreen(
        title = "Search engine",
        onBack = onBack,
        actions = {
            if (canRestore) {
                TextButton(onClick = { confirmRestore = true }, modifier = Modifier.testTag("restore_search_defaults")) {
                    Text("Restore")
                }
            }
            IconButton(onClick = ::openAdd, modifier = Modifier.testTag("add_custom_engine_icon")) {
                MIcon(Sym.Add, "Add custom search engine")
            }
        },
    ) {
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 48.dp),
            modifier = Modifier.fillMaxSize().navigationBarsPadding(),
        ) {
            item {
                Text(
                    "Choose the default search engine for the address bar and search sheet, or add your own custom engine.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }

            item { SectionLabel("Built-in engines") }
            itemsIndexed(builtIn, key = { _, e -> e.id }) { i, e ->
                val selected = Prefs.searchEngine == e.id
                EngineRow(
                    engine = e,
                    selected = selected,
                    index = i,
                    count = builtIn.size,
                    onSelect = { Prefs.searchEngine = e.id },
                )
            }

            item { SectionLabel("Custom engines") }
            if (custom.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(rd(28.dp)),
                        color = cs.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    ) {
                        Column(Modifier.padding(20.dp)) {
                            Text("No custom search engines yet", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Add any site that supports search URLs with a %s query placeholder, such as SearXNG, Marginalia, GitHub, or MDN.",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(custom, key = { _, e -> e.id }) { i, e ->
                    val selected = Prefs.searchEngine == e.id
                    EngineRow(
                        engine = e,
                        selected = selected,
                        index = i,
                        count = custom.size,
                        onSelect = { Prefs.searchEngine = e.id },
                        onEdit = { openEdit(e) },
                        onDelete = { deleting = e },
                    )
                }
            }

            item {
                Spacer(Modifier.height(14.dp))
                FilledTonalButton(
                    onClick = ::openAdd,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("add_custom_engine_button"),
                ) {
                    MIcon(Sym.Add, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Add custom search engine")
                }
            }
        }
    }

    deleting?.let { target ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            properties = arkDialogProperties(),
            icon = { MIcon(Sym.Delete, null, tint = cs.error) },
            title = { Text("Delete ${target.name}?") },
            text = {
                val activeNote = if (Prefs.searchEngine == target.id) " Ark will switch back to ${builtIn[0].name}." else ""
                Text("This custom search engine will be removed.$activeNote")
            },
            confirmButton = {
                TextButton(onClick = {
                    Search.deleteCustom(target.id)
                    deleting = null
                    Browser.host?.snack("Deleted ${target.name}")
                }) { Text("Delete", color = cs.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }

    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            properties = arkDialogProperties(),
            title = { Text("Restore default search engines?") },
            text = { Text("This resets the default engine to DuckDuckGo and removes all custom search engines.") },
            confirmButton = {
                TextButton(onClick = {
                    Search.restoreDefaults()
                    confirmRestore = false
                    Browser.host?.snack("Search engines reset to defaults")
                }) { Text("Restore", color = cs.error) }
            },
            dismissButton = { TextButton(onClick = { confirmRestore = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun EngineRow(
    engine: Search.EngineDef,
    selected: Boolean,
    index: Int,
    count: Int,
    onSelect: () -> Unit,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = segmentShape(index, count),
        color = if (selected) cs.secondaryContainer.copy(alpha = 0.65f) else cs.surfaceContainerHighest,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 2.dp)
            .clip(segmentShape(index, count))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .testTag("search_engine_${engine.id}"),
    ) {
        Row(
            Modifier.heightIn(min = 64.dp).padding(start = 14.dp, end = if (engine.isCustom) 4.dp else 14.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SearchEngineLogo(engine, size = 40.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        engine.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (selected) {
                        Surface(shape = CircleShape, color = cs.primary) {
                            Text(
                                "Default",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Text(
                    engine.host.ifBlank { engine.template },
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (onEdit != null) {
                IconButton(onClick = onEdit, modifier = Modifier.testTag("edit_engine_${engine.id}")) {
                    MIcon(Sym.Edit, "Edit ${engine.name}", tint = cs.onSurfaceVariant)
                }
            }
            if (onDelete != null) {
                IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_engine_${engine.id}")) {
                    MIcon(Sym.Delete, "Delete ${engine.name}", tint = cs.onSurfaceVariant)
                }
            }
            RadioButton(selected = selected, onClick = null)
        }
    }
}

@Composable
private fun CustomEngineEditorScreen(
    isEditing: Boolean,
    editingId: String?,
    name: String,
    onNameChange: (String) -> Unit,
    template: String,
    onTemplateChange: (String) -> Unit,
    suggestionUrl: String,
    onSuggestionChange: (String) -> Unit,
    onBack: () -> Unit,
    onSaved: (Search.EngineDef) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    var attempted by rememberSaveable { mutableStateOf(false) }
    val error = Search.validateCustom(name, template, suggestionUrl, editingId = editingId)
    val previewHost = remember(template) {
        runCatching {
            val sample = template.trim().replace("%s", "ark")
            android.net.Uri.parse(sample).host?.removePrefix("www.")
        }.getOrNull().orEmpty()
    }

    fun submit() {
        attempted = true
        if (error != null) return
        val res = if (isEditing && editingId != null) {
            Search.updateCustom(editingId, name, template, suggestionUrl)
        } else {
            Search.addCustom(name, template, suggestionUrl)
        }
        res.onSuccess(onSaved)
    }

    BackHandler(onBack = onBack)
    FullScreen(
        title = if (isEditing) "Edit search engine" else "Add search engine",
        onBack = onBack,
        actions = {
            TextButton(enabled = error == null, onClick = ::submit, modifier = Modifier.testTag("save_custom_engine_top")) {
                Text("Save")
            }
        },
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .imePadding()
                .navigationBarsPadding()
                .padding(bottom = 36.dp),
        ) {
            // Live icon preview
            Surface(
                shape = RoundedCornerShape(rd(28.dp)),
                color = cs.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (previewHost.isNotBlank()) {
                        Favicon(Net.faviconFor(previewHost), previewHost, 44.dp, container = cs.primaryContainer)
                    } else {
                        Box(
                            Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(cs.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) { MIcon(Sym.Search, null, tint = cs.onPrimaryContainer) }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(name.trim().ifBlank { "Custom search engine" }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            previewHost.ifBlank { "Icon is automatically fetched directly from the site" },
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { onNameChange(it.take(40)) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                label = { Text("Name") },
                placeholder = { Text("e.g. Marginalia, SearXNG, MDN") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth().testTag("custom_engine_name_input"),
            )

            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = template,
                onValueChange = { onTemplateChange(it.trim()) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                label = { Text("Search URL template") },
                placeholder = { Text("https://example.com/search?q=%s") },
                supportingText = { Text("Use %s where your search query will be inserted.") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth().testTag("custom_engine_url_input"),
            )

            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = suggestionUrl,
                onValueChange = { onSuggestionChange(it.trim()) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                label = { Text("Search suggestions URL (optional)") },
                placeholder = { Text("https://example.com/suggest?q=%s") },
                supportingText = { Text("OpenSearch JSON endpoint with %s. Leave blank to use default suggestions.") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth().testTag("custom_engine_suggest_input"),
            )

            if ((attempted || template.length > 8) && error != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cs.errorContainer,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                ) {
                    Text(
                        error,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }

            SectionLabel("Examples")
            val examples = listOf(
                Triple("GitHub", "https://github.com/search?q=%s", ""),
                Triple("MDN Web Docs", "https://developer.mozilla.org/en-US/search?q=%s", ""),
                Triple("Marginalia", "https://search.marginalia.nu/search?query=%s", ""),
                Triple("YouTube", "https://www.youtube.com/results?search_query=%s", ""),
            )
            examples.forEachIndexed { i, (exName, exUrl, exSug) ->
                Surface(
                    onClick = {
                        onNameChange(exName)
                        onTemplateChange(exUrl)
                        onSuggestionChange(exSug)
                    },
                    shape = segmentShape(i, examples.size),
                    color = cs.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
                ) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text(exName, style = MaterialTheme.typography.titleSmall)
                        Text(exUrl, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            Button(
                enabled = error == null,
                onClick = ::submit,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("save_custom_engine_button"),
            ) {
                Text(if (isEditing) "Save changes" else "Add search engine")
            }
        }
    }
}

/**
 * Renders authentic, crisp, theme-safe brand logos for all built-in search engines,
 * and auto-detected direct site favicons (with consistent fallback) for custom search engines.
 */
@Composable
fun SearchEngineLogo(engine: Search.EngineDef, size: Dp = 40.dp, modifier: Modifier = Modifier) {
    if (engine.isCustom) {
        val cs = MaterialTheme.colorScheme
        val host = engine.host
        if (host.isNotBlank()) {
            Favicon(Net.faviconFor(host), host, size, modifier = modifier, shape = RoundedCornerShape(size / 3f), container = cs.primaryContainer)
        } else {
            Box(
                modifier.size(size).clip(RoundedCornerShape(size / 3f)).background(cs.primaryContainer),
                contentAlignment = Alignment.Center,
            ) { MIcon(Sym.Search, null, Modifier.size(size * 0.55f), tint = cs.onPrimaryContainer) }
        }
        return
    }

    val shape = RoundedCornerShape(size / 3f)
    when (engine.id) {
        "duckduckgo" -> Box(
            modifier.size(size).clip(shape).background(Color(0xFFDE5833)),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(size * 0.68f)) {
                val w = this.size.width; val h = this.size.height
                // Duck silhouette head + orange bill + green bow-tie accent
                drawCircle(Color.White, radius = w * 0.34f, center = Offset(w * 0.48f, h * 0.42f))
                drawOval(Color(0xFFF5B72F), topLeft = Offset(w * 0.55f, h * 0.40f), size = Size(w * 0.38f, h * 0.19f))
                drawCircle(Color(0xFF23303D), radius = w * 0.055f, center = Offset(w * 0.54f, h * 0.36f))
                val tie = Path().apply {
                    moveTo(w * 0.28f, h * 0.72f)
                    lineTo(w * 0.50f, h * 0.80f)
                    lineTo(w * 0.72f, h * 0.72f)
                    lineTo(w * 0.72f, h * 0.90f)
                    lineTo(w * 0.50f, h * 0.82f)
                    lineTo(w * 0.28f, h * 0.90f)
                    close()
                }
                drawPath(tie, Color(0xFF53A548))
            }
        }

        "google" -> Box(
            modifier.size(size).clip(shape).background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(size * 0.64f)) {
                val stroke = Stroke(width = this.size.minDimension * 0.19f, cap = StrokeCap.Butt)
                val pad = this.size.minDimension * 0.12f
                val arcSize = Size(this.size.width - pad * 2, this.size.height - pad * 2)
                val tl = Offset(pad, pad)
                drawArc(Color(0xFFEA4335), startAngle = 215f, sweepAngle = 100f, useCenter = false, topLeft = tl, size = arcSize, style = stroke)
                drawArc(Color(0xFFFBBC05), startAngle = 145f, sweepAngle = 70f, useCenter = false, topLeft = tl, size = arcSize, style = stroke)
                drawArc(Color(0xFF34A853), startAngle = 35f, sweepAngle = 110f, useCenter = false, topLeft = tl, size = arcSize, style = stroke)
                drawArc(Color(0xFF4285F4), startAngle = -10f, sweepAngle = 50f, useCenter = false, topLeft = tl, size = arcSize, style = stroke)
                drawLine(
                    Color(0xFF4285F4),
                    start = Offset(this.size.width * 0.52f, this.size.height * 0.50f),
                    end = Offset(this.size.width * 0.89f, this.size.height * 0.50f),
                    strokeWidth = this.size.minDimension * 0.19f,
                )
            }
        }

        "brave" -> Box(
            modifier.size(size).clip(shape).background(Color(0xFFFB542B)),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(size * 0.66f)) {
                val w = this.size.width; val h = this.size.height
                val lion = Path().apply {
                    moveTo(w * 0.5f, h * 0.08f)
                    lineTo(w * 0.86f, h * 0.28f)
                    lineTo(w * 0.78f, h * 0.72f)
                    lineTo(w * 0.5f, h * 0.94f)
                    lineTo(w * 0.22f, h * 0.72f)
                    lineTo(w * 0.14f, h * 0.28f)
                    close()
                }
                drawPath(lion, Color.White)
                val inner = Path().apply {
                    moveTo(w * 0.5f, h * 0.30f)
                    lineTo(w * 0.68f, h * 0.44f)
                    lineTo(w * 0.58f, h * 0.72f)
                    lineTo(w * 0.5f, h * 0.80f)
                    lineTo(w * 0.42f, h * 0.72f)
                    lineTo(w * 0.32f, h * 0.44f)
                    close()
                }
                drawPath(inner, Color(0xFFFB542B))
            }
        }

        "startpage" -> Box(
            modifier.size(size).clip(shape).background(Color(0xFF6573FF)),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(size * 0.64f)) {
                val w = this.size.width; val h = this.size.height
                drawCircle(
                    Color.White,
                    radius = w * 0.26f,
                    center = Offset(w * 0.42f, h * 0.42f),
                    style = Stroke(width = w * 0.14f),
                )
                drawLine(
                    Color.White,
                    start = Offset(w * 0.61f, h * 0.61f),
                    end = Offset(w * 0.86f, h * 0.86f),
                    strokeWidth = w * 0.16f,
                    cap = StrokeCap.Round,
                )
                drawCircle(Color(0xFFFFD166), radius = w * 0.10f, center = Offset(w * 0.42f, h * 0.42f))
            }
        }

        "bing" -> Box(
            modifier.size(size).clip(shape).background(Color(0xFF008373)),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(size * 0.62f)) {
                val w = this.size.width; val h = this.size.height
                val p = Path().apply {
                    moveTo(w * 0.24f, h * 0.10f)
                    lineTo(w * 0.44f, h * 0.18f)
                    lineTo(w * 0.44f, h * 0.68f)
                    lineTo(w * 0.72f, h * 0.52f)
                    lineTo(w * 0.56f, h * 0.44f)
                    lineTo(w * 0.52f, h * 0.30f)
                    lineTo(w * 0.84f, h * 0.44f)
                    lineTo(w * 0.84f, h * 0.66f)
                    lineTo(w * 0.44f, h * 0.90f)
                    lineTo(w * 0.24f, h * 0.78f)
                    close()
                }
                drawPath(p, Color.White)
            }
        }

        "ecosia" -> Box(
            modifier.size(size).clip(shape).background(Color(0xFF008009)),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(size * 0.66f)) {
                val w = this.size.width; val h = this.size.height
                val leaf = Path().apply {
                    moveTo(w * 0.20f, h * 0.78f)
                    cubicTo(w * 0.16f, h * 0.30f, w * 0.52f, h * 0.12f, w * 0.84f, h * 0.18f)
                    cubicTo(w * 0.84f, h * 0.56f, w * 0.62f, h * 0.84f, w * 0.20f, h * 0.78f)
                    close()
                }
                drawPath(leaf, Color(0xFFC8F78A))
                drawLine(
                    Color(0xFF008009),
                    start = Offset(w * 0.22f, h * 0.78f),
                    end = Offset(w * 0.68f, h * 0.34f),
                    strokeWidth = w * 0.09f,
                    cap = StrokeCap.Round,
                )
            }
        }

        "kagi" -> Box(
            modifier.size(size).clip(shape).background(Color(0xFFFFB319)),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(size * 0.64f)) {
                val w = this.size.width; val h = this.size.height
                val dark = Color(0xFF1F1D2B)
                drawCircle(dark, radius = w * 0.18f, center = Offset(w * 0.38f, h * 0.38f), style = Stroke(width = w * 0.13f))
                drawLine(dark, Offset(w * 0.52f, h * 0.52f), Offset(w * 0.82f, h * 0.82f), strokeWidth = w * 0.14f, cap = StrokeCap.Round)
                drawLine(dark, Offset(w * 0.66f, h * 0.66f), Offset(w * 0.78f, h * 0.54f), strokeWidth = w * 0.11f, cap = StrokeCap.Round)
            }
        }

        "qwant" -> Box(
            modifier.size(size).clip(shape).background(Color(0xFF5C97FF)),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(size * 0.64f)) {
                val w = this.size.width; val h = this.size.height
                val sw = w * 0.17f
                val tl = Offset(w * 0.14f, h * 0.12f)
                val sz = Size(w * 0.68f, h * 0.68f)
                drawArc(Color(0xFFFF3B6A), 180f, 120f, false, tl, sz, style = Stroke(sw))
                drawArc(Color(0xFFFFC928), 300f, 120f, false, tl, sz, style = Stroke(sw))
                drawArc(Color(0xFF2FE6A6), 60f, 120f, false, tl, sz, style = Stroke(sw))
                drawLine(Color.White, Offset(w * 0.56f, h * 0.62f), Offset(w * 0.86f, h * 0.88f), strokeWidth = sw, cap = StrokeCap.Round)
            }
        }

        "wikipedia" -> Box(
            modifier.size(size).clip(shape).background(Color(0xFFF3F4F6)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "W",
                color = Color(0xFF18181B),
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.54f).sp,
            )
        }

        else -> Favicon(Net.faviconFor(engine.host), engine.host, size, modifier = modifier)
    }
}
