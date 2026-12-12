@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)

package dev.vis.ark.ui

import android.content.ClipData
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.vis.ark.browser.Ai
import dev.vis.ark.browser.Browser
import dev.vis.ark.browser.SummaryChat
import dev.vis.ark.browser.Tab
import dev.vis.ark.data.Prefs
import kotlinx.coroutines.launch

/**
 * Full-screen Summarise + conversational AI follow-up interface.
 * Preserves initial page extraction, on-device fallback, AI summary, and adds streaming multi-turn Q&A
 * with inline message editing, Stop/Retry/Regenerate, Markdown rendering, and smart auto-scroll.
 */
@Composable
fun SummaryScreen(
    tab: Tab,
    onBack: () -> Unit,
    onOpenAiSettings: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val session = remember(tab.id, tab.url, tab.private) { SummaryChat.sessionFor(tab) }
    val aiAllowed = dev.vis.ark.security.AiSettingsPolicy.canRunAi(Prefs.aiSummary, tab.private)

    var draft by rememberSaveable(tab.id, tab.url) { mutableStateOf("") }
    var editingTurnId by rememberSaveable(tab.id, tab.url) { mutableStateOf<Long?>(null) }
    var editingText by rememberSaveable(tab.id, tab.url) { mutableStateOf("") }
    var pendingEditConfirm by remember { mutableStateOf<Pair<Long, String>?>(null) }
    var confirmReset by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val nearBottom by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount <= 1 || last >= info.totalItemsCount - 2
        }
    }

    LaunchedEffect(tab.id, tab.url) {
        SummaryChat.ensureExtracted(tab, session)
    }
    LaunchedEffect(session.extracted, aiAllowed) {
        if (aiAllowed && session.extracted != null) {
            SummaryChat.ensureAiSummary(session)
        } else if (!aiAllowed) {
            editingTurnId = null
            pendingEditConfirm = null
        }
    }
    // Smart auto-scroll: follow streaming output only while the user hasn't scrolled up to read earlier content.
    LaunchedEffect(session.turns.size, session.streamingVersion) {
        if (session.turns.isNotEmpty() && nearBottom) {
            val lastIdx = listState.layoutInfo.totalItemsCount - 1
            if (lastIdx >= 0) runCatching { listState.animateScrollToItem(lastIdx) }
        }
    }

    fun copyText(label: String, text: String) {
        scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(label, text))) }
        Browser.host?.snack("$label copied")
    }

    fun shareSummaryText(): String {
        val a = session.aiSummary
        val body = if (a != null) {
            (if (a.tldr.isNotBlank()) a.tldr + "\n\n" else "") + a.points.joinToString("\n") { "• $it" }
        } else {
            session.localSummary?.bullets.orEmpty().joinToString("\n") { "• $it" }
        }
        return tab.displayTitle + "\n\n" + body
    }

    fun submitQuestion() {
        val q = draft.trim()
        if (q.isEmpty() || session.isGenerating) return
        draft = ""
        SummaryChat.sendQuestion(session, q)
        scope.launch {
            val last = listState.layoutInfo.totalItemsCount - 1
            if (last >= 0) runCatching { listState.animateScrollToItem(last) }
        }
    }

    BackHandler(onBack = onBack)

    Column(
        Modifier
            .fillMaxSize()
            .background(cs.surface)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        // ---- Top navigation bar
        Row(
            Modifier.fillMaxWidth().padding(start = 6.dp, end = 10.dp, top = 6.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("summary_back_button")) {
                MIcon(Sym.ArrowBack, "Back")
            }
            Text(
                "Summarise",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f).padding(start = 4.dp).semantics { heading() },
            )
            if (session.turns.isNotEmpty()) {
                TextButton(
                    onClick = { confirmReset = true },
                    modifier = Modifier.testTag("summary_new_conversation"),
                ) {
                    Text("New chat")
                }
            }
            if (!tab.private) {
                IconButton(onClick = onOpenAiSettings, modifier = Modifier.testTag("summary_ai_settings")) {
                    MIcon(Sym.Settings, "AI settings", tint = cs.onSurfaceVariant)
                }
            }
        }

        // ---- Scrollable summary + chronological AI conversation
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            // Webpage header
            item(key = "header") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Favicon(tab.favicon, tab.host, 44.dp, shape = MaterialShapes.Cookie9Sided.toShape(), container = cs.primaryContainer)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(tab.displayTitle, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(tab.host.ifBlank { tab.url }, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            val s = session.localSummary
            when {
                session.extractFailed -> item(key = "failed") {
                    Surface(shape = RoundedCornerShape(rd(24.dp)), color = cs.surfaceContainerHighest, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "This page doesn't have enough readable text to summarize.",
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.padding(20.dp),
                        )
                    }
                }

                s == null -> item(key = "loading") {
                    Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        LoadingIndicator(Modifier.size(64.dp))
                        Text("Reading the page…", color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp))
                    }
                }

                else -> {
                    item(key = "stats") {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            SummaryInfoPill("${s.readingMinutes} min", "read", Modifier.weight(1f))
                            SummaryInfoPill("%,d".format(s.words), "words", Modifier.weight(1f))
                            SummaryInfoPill("${s.links}", "links", Modifier.weight(1f))
                        }
                    }

                    // One-time AI consent card
                    if (!tab.private && Prefs.aiSummary == 0) {
                        item(key = "consent") {
                            Surface(shape = RoundedCornerShape(rd(28.dp)), color = cs.tertiaryContainer, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(18.dp)) {
                                    Text("Get a smarter summary?", style = MaterialTheme.typography.titleMedium, color = cs.onTertiaryContainer)
                                    Text(
                                        "Ark can send this page's text to " + (if (Ai.isFree) "Pollinations, a free, open-source AI service," else Ai.provider.name) +
                                            " to write a summary and answer follow-up questions. Never used in private tabs. Change this any time in Settings.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = cs.onTertiaryContainer,
                                        modifier = Modifier.padding(top = 6.dp),
                                    )
                                    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { Prefs.aiSummary = 1 }) { Text("Use AI") }
                                        TextButton(onClick = { Prefs.aiSummary = 2 }) { Text("Keep on-device", color = cs.onTertiaryContainer) }
                                    }
                                }
                            }
                        }
                    }

                    // Initial summary card (AI or on-device fallback)
                    item(key = "initial_summary") {
                        val a = session.aiSummary
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (aiAllowed && (session.aiLoading || a != null)) {
                                Surface(shape = RoundedCornerShape(rd(28.dp)), color = cs.surfaceContainerHighest, modifier = Modifier.fillMaxWidth()) {
                                    SelectionContainer {
                                        Column(Modifier.padding(18.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                MIcon(Sym.Bolt, null, Modifier.size(18.dp), tint = cs.primary)
                                                Spacer(Modifier.width(6.dp))
                                                Text("AI summary", style = MaterialTheme.typography.titleMedium, color = cs.primary)
                                            }
                                            if (a == null) {
                                                Text("Writing the summary…", color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp, bottom = 8.dp))
                                                LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                                            } else {
                                                if (a.tldr.isNotBlank()) {
                                                    Text(a.tldr, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 10.dp))
                                                }
                                                a.points.forEach { b -> SummaryBullet(b) }
                                            }
                                        }
                                    }
                                }
                                if (a != null && a.topics.isNotEmpty()) SummaryTopics(a.topics)
                            } else {
                                val err = session.aiError
                                if (aiAllowed && err != null) {
                                    Surface(shape = RoundedCornerShape(20.dp), color = cs.errorContainer, modifier = Modifier.fillMaxWidth()) {
                                        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text(err, style = MaterialTheme.typography.bodySmall, color = cs.onErrorContainer, modifier = Modifier.weight(1f))
                                            TextButton(onClick = { SummaryChat.ensureAiSummary(session, force = true) }) { Text("Retry") }
                                        }
                                    }
                                }
                                Surface(shape = RoundedCornerShape(rd(28.dp)), color = cs.surfaceContainerHighest, modifier = Modifier.fillMaxWidth()) {
                                    SelectionContainer {
                                        Column(Modifier.padding(18.dp)) {
                                            Text("Key sentences", style = MaterialTheme.typography.titleMedium, color = cs.primary)
                                            s.bullets.forEach { b -> SummaryBullet(b) }
                                        }
                                    }
                                }
                                if (s.keywords.isNotEmpty()) SummaryTopics(s.keywords)
                            }

                            if (s.headings.isNotEmpty()) {
                                Column(Modifier.padding(top = 4.dp)) {
                                    Text("Outline", style = MaterialTheme.typography.titleSmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp))
                                    s.headings.take(8).forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 2.dp)) }
                                }
                            }

                            // Copy & Share summary actions
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                                FilledTonalButton(
                                    onClick = { copyText("Summary", shareSummaryText() + "\n\n" + tab.url) },
                                    modifier = Modifier.testTag("summary_copy_button"),
                                ) {
                                    MIcon(Sym.ContentCopy, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Copy")
                                }
                                FilledTonalButton(
                                    onClick = { Browser.host?.share(shareSummaryText(), tab.url) },
                                    modifier = Modifier.testTag("summary_share_button"),
                                ) {
                                    MIcon(Sym.Share, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Share")
                                }
                            }

                            Text(
                                when {
                                    a != null -> "Written by AI (${a.model}). AI can make mistakes — verify important details on the page."
                                    tab.private -> "Private tab: summarized on your device, nothing is sent anywhere."
                                    else -> "Key sentences picked on your device. Nothing is sent anywhere."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant,
                            )
                        }
                    }

                    // Suggested follow-up prompts before first question
                    if (aiAllowed && session.turns.isEmpty() && !session.aiLoading) {
                        item(key = "suggestions") {
                            Column(Modifier.padding(top = 4.dp)) {
                                Text("Ask about this page", style = MaterialTheme.typography.labelLarge, color = cs.primary, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(
                                        "Explain this simply",
                                        "What are the key takeaways?",
                                        "Any caveats or limitations?",
                                    ).forEach { prompt ->
                                        Surface(
                                            onClick = {
                                                draft = ""
                                                SummaryChat.sendQuestion(session, prompt)
                                            },
                                            shape = CircleShape,
                                            color = cs.surfaceContainerHigh,
                                        ) {
                                            Text(prompt, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Conversation divider when turns exist
                    if (session.turns.isNotEmpty()) {
                        item(key = "chat_divider") {
                            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                HorizontalDivider(Modifier.weight(1f), color = cs.outlineVariant)
                                Text("Follow-up", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant, modifier = Modifier.padding(horizontal = 12.dp))
                                HorizontalDivider(Modifier.weight(1f), color = cs.outlineVariant)
                            }
                        }
                    }

                    // Chronological conversation thread
                    itemsIndexed(session.turns, key = { _, t -> "turn_${t.id}" }) { idx, turn ->
                        if (turn.role == SummaryChat.Role.User) {
                            val isEditingThis = editingTurnId == turn.id
                            val hasSubsequent = idx < session.turns.lastIndex
                            UserMessageBubble(
                                turn = turn,
                                canEdit = aiAllowed && !session.isGenerating,
                                isEditing = isEditingThis,
                                editingText = editingText,
                                onEditingTextChange = { editingText = it },
                                onStartEdit = {
                                    if (aiAllowed && !session.isGenerating) {
                                        editingTurnId = turn.id
                                        editingText = turn.text
                                    }
                                },
                                onCancelEdit = { editingTurnId = null },
                                onSaveEdit = {
                                    val cleaned = editingText.trim()
                                    if (cleaned.isEmpty() || !aiAllowed) return@UserMessageBubble
                                    if (hasSubsequent) {
                                        pendingEditConfirm = turn.id to cleaned
                                    } else {
                                        editingTurnId = null
                                        SummaryChat.editUserMessage(session, turn.id, cleaned)
                                    }
                                },
                                onCopy = { copyText("Message", turn.text) },
                            )
                        } else {
                            AssistantMessageCard(
                                turn = turn,
                                canModify = aiAllowed && !session.isGenerating,
                                onStop = { SummaryChat.stop(session) },
                                onCopy = { copyText("Answer", turn.text) },
                                onShare = { Browser.host?.share(turn.text, tab.url) },
                                onRegenerate = { SummaryChat.regenerateAssistant(session, turn.id) },
                            )
                        }
                    }
                }
            }
        }

        // ---- Anchored conversational input bar
        if (session.localSummary != null && !session.extractFailed) {
            Surface(
                color = cs.surfaceContainerLow,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                when {
                    tab.private -> {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MIcon(Sym.VisibilityOff, null, Modifier.size(18.dp), tint = cs.onSurfaceVariant)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "Private tab: follow-up AI chat is off so page content never leaves your device.",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                            )
                        }
                    }

                    !aiAllowed -> {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Turn on AI summaries to ask follow-up questions about this page.",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            FilledTonalButton(onClick = { Prefs.aiSummary = 1 }) { Text("Enable AI") }
                        }
                    }

                    else -> {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(26.dp),
                                color = cs.surfaceContainerHighest,
                                modifier = Modifier.weight(1f),
                            ) {
                                Box(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                                    if (draft.isEmpty()) {
                                        Text(
                                            "Ask a follow-up question…",
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = cs.onSurfaceVariant,
                                        )
                                    }
                                    BasicTextField(
                                        value = draft,
                                        onValueChange = { draft = it },
                                        maxLines = 4,
                                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = cs.onSurface),
                                        cursorBrush = SolidColor(cs.primary),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                        keyboardActions = KeyboardActions(onSend = { submitQuestion() }),
                                        modifier = Modifier.fillMaxWidth().testTag("summary_followup_input"),
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            if (session.isGenerating) {
                                FilledIconButton(
                                    onClick = { SummaryChat.stop(session) },
                                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = cs.errorContainer, contentColor = cs.onErrorContainer),
                                    modifier = Modifier.size(48.dp).testTag("summary_stop_button"),
                                ) {
                                    MIcon(Sym.Close, "Stop generation")
                                }
                            } else {
                                FilledIconButton(
                                    enabled = draft.isNotBlank(),
                                    onClick = ::submitQuestion,
                                    modifier = Modifier.size(48.dp).testTag("summary_send_button"),
                                ) {
                                    MIcon(Sym.ArrowForward, "Send question")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Confirm discarding downstream messages when editing an earlier user message
    pendingEditConfirm?.let { (turnId, newText) ->
        AlertDialog(
            onDismissRequest = { pendingEditConfirm = null },
            properties = arkDialogProperties(),
            icon = { MIcon(Sym.Edit, null) },
            title = { Text("Edit message and regenerate?") },
            text = { Text("Saving this edit will remove the responses after this message and generate a new answer from your updated question.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingEditConfirm = null
                        editingTurnId = null
                        SummaryChat.editUserMessage(session, turnId, newText)
                    },
                    modifier = Modifier.testTag("confirm_edit_message_button"),
                ) { Text("Save & regenerate") }
            },
            dismissButton = { TextButton(onClick = { pendingEditConfirm = null }) { Text("Cancel") } },
        )
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            properties = arkDialogProperties(),
            title = { Text("Start a new conversation?") },
            text = { Text("This clears the follow-up messages for this page while keeping the page summary.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    editingTurnId = null
                    SummaryChat.resetConversation(session)
                }) { Text("New chat") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun UserMessageBubble(
    turn: SummaryChat.Turn,
    canEdit: Boolean,
    isEditing: Boolean,
    editingText: String,
    onEditingTextChange: (String) -> Unit,
    onStartEdit: () -> Unit,
    onCancelEdit: () -> Unit,
    onSaveEdit: () -> Unit,
    onCopy: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    var menuExpanded by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        if (isEditing) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = cs.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text("Edit message", style = MaterialTheme.typography.labelMedium, color = cs.primary)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = editingText,
                        onValueChange = onEditingTextChange,
                        shape = RoundedCornerShape(16.dp),
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth().testTag("inline_edit_input"),
                    )
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = onCancelEdit, modifier = Modifier.testTag("inline_edit_cancel")) { Text("Cancel") }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            enabled = editingText.isNotBlank(),
                            onClick = onSaveEdit,
                            modifier = Modifier.testTag("inline_edit_save"),
                        ) { Text("Save") }
                    }
                }
            }
        } else {
            Box {
                Surface(
                    shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 22.dp, bottomEnd = 6.dp),
                    color = cs.primaryContainer,
                    contentColor = cs.onPrimaryContainer,
                    modifier = Modifier
                        .widthIn(max = 310.dp)
                        .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 22.dp, bottomEnd = 6.dp))
                        .combinedClickable(
                            onClick = {},
                            onLongClick = { menuExpanded = true },
                            onLongClickLabel = "Message options",
                        )
                        .testTag("user_message_${turn.id}"),
                ) {
                    Text(
                        turn.text,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    properties = arkPopupProperties(),
                ) {
                    if (canEdit) {
                        DropdownMenuItem(
                            text = { Text("Edit") },
                            leadingIcon = { MIcon(Sym.Edit, null, Modifier.size(18.dp)) },
                            onClick = { menuExpanded = false; onStartEdit() },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Copy") },
                        leadingIcon = { MIcon(Sym.ContentCopy, null, Modifier.size(18.dp)) },
                        onClick = { menuExpanded = false; onCopy() },
                    )
                }
            }
        }
    }
}

@Composable
private fun AssistantMessageCard(
    turn: SummaryChat.Turn,
    canModify: Boolean,
    onStop: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onRegenerate: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(topStart = 6.dp, topEnd = 24.dp, bottomStart = 24.dp, bottomEnd = 24.dp),
        color = cs.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth().testTag("assistant_message_${turn.id}"),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MIcon(Sym.Bolt, null, Modifier.size(16.dp), tint = cs.primary)
                Spacer(Modifier.width(6.dp))
                Text(
                    if (turn.streaming) "Answering…" else "Ark AI",
                    style = MaterialTheme.typography.labelLarge,
                    color = cs.primary,
                    modifier = Modifier.weight(1f),
                )
                if (turn.streaming) {
                    TextButton(onClick = onStop) { Text("Stop") }
                }
            }
            Spacer(Modifier.height(6.dp))
            when {
                turn.error != null -> {
                    Surface(shape = RoundedCornerShape(14.dp), color = cs.errorContainer, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(turn.error!!, style = MaterialTheme.typography.bodySmall, color = cs.onErrorContainer, modifier = Modifier.weight(1f))
                            TextButton(enabled = canModify, onClick = onRegenerate) { Text("Retry") }
                        }
                    }
                }

                turn.streaming && turn.text.isBlank() -> {
                    LinearWavyProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 10.dp))
                }

                else -> {
                    MarkdownText(turn.text, modifier = Modifier.fillMaxWidth())
                    if (turn.streaming) {
                        Spacer(Modifier.height(8.dp))
                        LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
            }

            if (!turn.streaming && turn.error == null && turn.text.isNotBlank()) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (turn.model.isNotBlank()) {
                        Text(
                            turn.model,
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    } else Spacer(Modifier.weight(1f))
                    IconButton(onClick = onCopy, modifier = Modifier.size(40.dp)) {
                        MIcon(Sym.ContentCopy, "Copy answer", Modifier.size(18.dp), tint = cs.onSurfaceVariant)
                    }
                    IconButton(onClick = onShare, modifier = Modifier.size(40.dp)) {
                        MIcon(Sym.Share, "Share answer", Modifier.size(18.dp), tint = cs.onSurfaceVariant)
                    }
                    IconButton(enabled = canModify, onClick = onRegenerate, modifier = Modifier.size(40.dp)) {
                        MIcon(Sym.Refresh, "Regenerate answer", Modifier.size(18.dp), tint = cs.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryBullet(text: String) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.padding(top = 10.dp)) {
        Box(Modifier.padding(top = 7.dp).size(8.dp).clip(MaterialShapes.Cookie4Sided.toShape()).background(cs.primary))
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun SummaryTopics(topics: List<String>) {
    val cs = MaterialTheme.colorScheme
    Column {
        Text("Topics", style = MaterialTheme.typography.titleSmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp, bottom = 8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            topics.forEach { k ->
                Surface(shape = CircleShape, color = cs.secondaryContainer, onClick = { Browser.open(k, inNewTab = true) }) {
                    Text(k, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun SummaryInfoPill(value: String, label: String, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).background(cs.surfaceContainerHighest).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
    }
}
