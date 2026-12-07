package com.messages.shatheitguy.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.messages.shatheitguy.data.Contacts
import com.messages.shatheitguy.data.Conversation
import com.messages.shatheitguy.data.Message
import com.messages.shatheitguy.data.Prefs
import com.messages.shatheitguy.sms.Notifier
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.border
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private enum class Filter(val label: String) { All("All Messages"), Known("Known Senders"), Unknown("Unknown Senders"), Unread("Unread Messages") }

@Composable
fun InboxScreen(isDefault: Boolean) {
    val c = LocalIos.current
    val ctx = LocalContext.current
    val nav = LocalNav.current
    val store = LocalStore.current
    val prefs = Prefs.get(ctx)
    val scope = rememberCoroutineScope()
    val accent = systemAccent()
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<Long>()) }
    var filter by remember { mutableStateOf(Filter.All) }
    var openRow by remember { mutableStateOf<Long?>(null) }
    var confirmDelete by remember { mutableStateOf<Set<Long>?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    val askDefault = rememberDefaultRequest { }

    // Who's a contact (or someone we've replied to): iOS's "Known Senders".
    val known by produceState(emptySet<Long>(), store.conversations, store.repliedThreads) {
        value = withContext(Dispatchers.IO) {
            store.conversations.filter { cv -> cv.threadId in store.repliedThreads || cv.recipients.any { Contacts.isKnown(ctx, it) } }
                .map { it.threadId }.toSet()
        }
    }
    val all = store.conversations
    val filtered = when (if (prefs.filterUnknown) filter else if (filter == Filter.Unread) Filter.Unread else Filter.All) {
        Filter.All -> all
        Filter.Known -> all.filter { it.threadId in known }
        Filter.Unknown -> all.filter { it.threadId !in known }
        Filter.Unread -> all.filter { it.unread }
    }
    val pinned = prefs.pinned.mapNotNull { id -> all.firstOrNull { it.threadId == id } }
    val rows = filtered.filter { it.threadId !in prefs.pinned || query.isNotBlank() }
    val searching = query.isNotBlank()
    val hits by produceState(emptyList<Message>(), query, store.version) {
        value = if (query.isBlank()) emptyList() else withContext(Dispatchers.IO) { runCatching { store.search(query.trim()) }.getOrDefault(emptyList()) }
    }
    val nameHits by produceState(emptyList<Conversation>(), query, all) {
        value = if (query.isBlank()) emptyList() else withContext(Dispatchers.IO) {
            val q = query.trim().lowercase()
            all.filter { cv -> Contacts.names(ctx, cv.recipients).lowercase().contains(q) || cv.recipients.any { it.filter(Char::isDigit).contains(q.filter(Char::isDigit).ifEmpty { "\u0000" }) } }
        }
    }

    fun delete(ids: Set<Long>) {
        scope.launch {
            withContext(Dispatchers.IO) { store.deleteThreads(ids); ids.forEach { Notifier.cancel(ctx, it) } }
            store.refresh()
        }
        selected = emptySet(); editing = false
    }

    fun setRead(id: Long, read: Boolean) {
        scope.launch {
            withContext(Dispatchers.IO) { if (read) store.markRead(id) else store.markUnread(id); if (read) Notifier.cancel(ctx, id) }
            store.refresh()
        }
    }

    val listState = rememberLazyListState()
    val targets = rememberDragSelectTargets()
    // Back leaves Select (like Done) or clears the search, instead of closing Messages.
    androidx.activity.compose.BackHandler(enabled = editing) { editing = false; selected = emptySet() }
    androidx.activity.compose.BackHandler(enabled = !editing && query.isNotEmpty()) { query = "" }
    Box(Modifier.fillMaxSize().background(c.bg)) {
        LazyColumn(
            Modifier.fillMaxSize().dragToSelect(editing, listState, targets, rows.map { it.threadId }, selected, { selected = it }),
            state = listState,
            contentPadding = PaddingValues(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + if (editing) 80.dp else 84.dp),
        ) {
            item {
                Spacer(Modifier.statusBarsPadding().height(58.dp))
                Text(
                    if (prefs.filterUnknown && filter != Filter.All) filter.label else "Messages",
                    fontSize = 34.sp, fontWeight = FontWeight.Bold, color = c.label, letterSpacing = (-0.5).sp,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
                )
                Spacer(Modifier.height(4.dp))
            }
            if (!isDefault && !searching) item {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(if (c.dark) Color(0xFF1C1C1E) else Color(0xFFF2F2F7)).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Not your default texting app", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.label)
                        Text("New texts go to your other app until you switch.", fontSize = 13.sp, color = c.secondary)
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Set", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(CircleShape).background(accent).tap { askDefault() }.padding(horizontal = 16.dp, vertical = 7.dp),
                    )
                }
            }
            if (searching) {
                if (nameHits.isNotEmpty()) {
                    item { SearchHeader("Conversations") }
                    items(nameHits, key = { "n${it.threadId}" }) { cv ->
                        ConversationRow(cv, editing = false, selected = false, onClick = { nav.push(Route.Chat(cv.threadId)) })
                    }
                }
                if (hits.isNotEmpty()) {
                    item { SearchHeader("Messages") }
                    items(hits, key = { "h${it.key}" }) { m -> SearchHit(m, query) { nav.push(Route.Chat(m.threadId, highlight = m.id)) } }
                }
                if (nameHits.isEmpty() && hits.isEmpty()) item {
                    Text("No Results", color = c.secondary, fontSize = 17.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 60.dp))
                }
                return@LazyColumn
            }
            if (pinned.isNotEmpty() && !editing) item { PinnedGrid(pinned) }
            if (store.loaded && rows.isEmpty() && pinned.isEmpty()) item {
                Column(Modifier.fillMaxWidth().padding(top = 90.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(IosIcons.BubbleOutline, null, tint = c.tertiary, modifier = Modifier.size(56.dp))
                    Spacer(Modifier.height(10.dp))
                    Text(if (filter == Filter.All) "No Messages" else "No ${filter.label}", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = c.label)
                    Spacer(Modifier.height(4.dp))
                    Text("Tap the compose button to start a conversation.", fontSize = 15.sp, color = c.secondary)
                }
            }
            items(rows, key = { it.threadId }) { cv ->
                val id = cv.threadId
                Box(Modifier.selectTarget(targets, id)) { SwipeRow(
                    key = id, open = openRow == id, onOpen = { openRow = if (it) id else if (openRow == id) null else openRow },
                    enabled = !editing,
                    leading = listOf(SwipeAction(if (cv.unread) "Read" else "Unread", if (cv.unread) IosIcons.EnvelopeOpen else IosIcons.Envelope, accent) { setRead(id, cv.unread) }),
                    trailing = listOf(
                        SwipeAction(if (id in prefs.muted) "Show Alerts" else "Hide Alerts", if (id in prefs.muted) IosIcons.Bell else IosIcons.BellSlash, Color(0xFF5856D6)) { prefs.toggleMute(id) },
                        SwipeAction("Delete", IosIcons.Trash, c.red) { confirmDelete = setOf(id) },
                    ),
                ) {
                    ConversationRow(
                        cv, editing = editing, selected = id in selected, muted = id in prefs.muted,
                        onClick = {
                            if (editing) selected = if (id in selected) selected - id else selected + id
                            else nav.push(Route.Chat(id))
                        },
                        menu = listOf(
                            PopupItem(if (id in prefs.pinned) "Unpin" else "Pin", if (id in prefs.pinned) IosIcons.PinSlash else IosIcons.Pin) { prefs.togglePin(id) },
                            PopupItem(if (cv.unread) "Mark as Read" else "Mark as Unread", if (cv.unread) IosIcons.EnvelopeOpen else IosIcons.Envelope) { setRead(id, cv.unread) },
                            PopupItem(if (id in prefs.muted) "Show Alerts" else "Hide Alerts", if (id in prefs.muted) IosIcons.Bell else IosIcons.BellSlash) { prefs.toggleMute(id) },
                            PopupItem("Delete", IosIcons.Trash, destructive = true, group = true) { confirmDelete = setOf(id) },
                        ),
                    )
                } }
            }
        }

        // Top bar, like iOS Messages: Edit on the left, the filter menu on the right.
        val bg = c.bg
        Box(
            Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(bg, bg.copy(alpha = 0.85f), bg.copy(alpha = 0f))))
                .statusBarsPadding().padding(horizontal = 16.dp, vertical = 6.dp).height(52.dp),
        ) {
            Box(Modifier.align(Alignment.CenterStart)) {
                if (editing) GlassPill("Done", color = accent) { editing = false; selected = emptySet() }
                else GlassPill("Edit") { editing = true; openRow = null }
            }
            Box(Modifier.align(Alignment.CenterEnd)) {
                if (!editing) {
                    GlassCircle(IosIcons.Filter, tint = if (filter != Filter.All) accent else null) { menuOpen = true }
                    IosPopupMenu(
                        menuOpen, { menuOpen = false },
                        buildList {
                            if (prefs.filterUnknown) {
                                Filter.entries.forEach { f -> add(PopupItem(f.label, null, checked = filter == f) { filter = f }) }
                            } else {
                                add(PopupItem("All Messages", null, checked = filter != Filter.Unread) { filter = Filter.All })
                                add(PopupItem("Unread Messages", null, checked = filter == Filter.Unread) { filter = Filter.Unread })
                            }
                            add(PopupItem("Settings", IosIcons.Sliders, group = true) { nav.push(Route.Settings) })
                        },
                    )
                }
            }
        }

        // Search floats at the bottom in a glass bar, like iOS Messages, and rides up with the keyboard.
        if (!editing) {
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(bg.copy(alpha = 0f), bg.copy(alpha = 0.85f))))
                    .navigationBarsPadding().imePadding().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { GlassSearchBar(query, { query = it }) }
                    Spacer(Modifier.width(10.dp))
                    GlassCircle(IosIcons.Compose, size = 50.dp) { nav.push(Route.New()) }
                }
            }
        }

        // Edit mode bar.
        AnimatedVisibility(editing, Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
            Row(
                Modifier.fillMaxWidth().background(c.bar).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (selected.isEmpty()) "Read All" else "Read", color = accent, fontSize = 17.sp,
                    modifier = Modifier.tap {
                        val ids = if (selected.isEmpty()) all.filter { it.unread }.map { it.threadId } else selected.toList()
                        scope.launch { withContext(Dispatchers.IO) { ids.forEach { store.markRead(it); Notifier.cancel(ctx, it) } }; store.refresh() }
                        editing = false; selected = emptySet()
                    },
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "Delete", color = if (selected.isEmpty()) c.tertiary else c.red, fontSize = 17.sp,
                    modifier = Modifier.tap(enabled = selected.isNotEmpty()) { confirmDelete = selected },
                )
            }
        }
    }

    confirmDelete?.let { ids ->
        ConfirmDialog(
            title = if (ids.size == 1) "Delete Conversation?" else "Delete ${ids.size} Conversations?",
            message = "This permanently deletes the messages from this phone. It can't be undone.",
            confirm = "Delete",
            onDismiss = { confirmDelete = null; openRow = null },
            onConfirm = { confirmDelete = null; openRow = null; delete(ids) },
        )
    }
}

@Composable
private fun SearchHeader(text: String) {
    val c = LocalIos.current
    Text(text, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.label, modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 6.dp))
}

@Composable
private fun SearchHit(m: Message, query: String, onClick: () -> Unit) {
    val c = LocalIos.current
    val store = LocalStore.current
    val people = store.conversation(m.threadId)?.recipients ?: listOf(m.address)
    val name = rememberNames(people)
    val accent = systemAccent()
    Row(Modifier.fillMaxWidth().tap(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(people, 44.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(Fmt.list(m.date), fontSize = 14.sp, color = c.secondary)
            }
            // Show the matching words in bold.
            val body = m.body.replace('\n', ' ')
            val at = body.indexOf(query.trim(), ignoreCase = true)
            val start = (at - 30).coerceAtLeast(0)
            val snippet = (if (start > 0) "…" else "") + body.substring(start)
            val hl = snippet.indexOf(query.trim(), ignoreCase = true)
            Text(
                buildAnnotatedString {
                    if (hl < 0) append(snippet) else {
                        append(snippet.substring(0, hl))
                        withStyle(SpanStyle(color = accent, fontWeight = FontWeight.SemiBold)) { append(snippet.substring(hl, hl + query.trim().length)) }
                        append(snippet.substring(hl + query.trim().length))
                    }
                },
                fontSize = 15.sp, color = c.secondary, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
    Box(Modifier.padding(start = 72.dp).fillMaxWidth().height(0.5.dp).background(c.separator))
}

@Composable
private fun PinnedGrid(pinned: List<Conversation>) {
    val c = LocalIos.current
    val nav = LocalNav.current
    val prefs = Prefs.get(LocalContext.current)
    val accent = systemAccent()
    val perRow = 3
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        pinned.chunked(perRow).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { cv ->
                    var menu by remember { mutableStateOf(false) }
                    val name = rememberNames(cv.recipients)
                    Column(
                        Modifier.weight(1f).padding(vertical = 8.dp).combinedTap({ nav.push(Route.Chat(cv.threadId)) }, { menu = true }),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box {
                            Avatar(cv.recipients, 82.dp)
                            if (cv.unread) Box(Modifier.align(Alignment.TopStart).size(16.dp).clip(CircleShape).background(c.bg).padding(2.dp).clip(CircleShape).background(accent))
                            IosPopupMenu(
                                menu, { menu = false }, spotlight = true,
                                items = listOf(PopupItem("Unpin", IosIcons.PinSlash) { prefs.togglePin(cv.threadId) }),
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (cv.isGroup) name else name.substringBefore(' ').takeIf { n -> n.none(Char::isDigit) } ?: name,
                            fontSize = 13.sp, color = if (cv.unread) c.label else c.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            fontWeight = if (cv.unread) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun ConversationRow(
    cv: Conversation,
    editing: Boolean,
    selected: Boolean,
    muted: Boolean = false,
    onClick: () -> Unit,
    menu: List<PopupItem> = emptyList(),
) {
    val c = LocalIos.current
    val accent = systemAccent()
    val name = rememberNames(cv.recipients)
    var showMenu by remember { mutableStateOf(false) }
    // Long press: the iOS preview card with the actions under it.
    if (showMenu) ConversationPeek(cv, menu, onOpen = onClick) { showMenu = false }
    Box(Modifier.background(c.bg)) {
        Row(
            Modifier.fillMaxWidth().combinedTap(onClick, if (menu.isEmpty() || editing) null else ({ showMenu = true })).padding(end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(26.dp), contentAlignment = Alignment.Center) {
                if (editing) SelectCircle(selected, Modifier.padding(start = 6.dp))
                else if (cv.unread) Box(Modifier.size(10.dp).clip(CircleShape).background(if (muted) c.tertiary else accent))
            }
            if (editing) Spacer(Modifier.width(10.dp))
            Box {
                Avatar(cv.recipients, 50.dp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (muted) {
                        Spacer(Modifier.width(4.dp))
                        Icon(IosIcons.BellSlash, null, tint = c.secondary, modifier = Modifier.size(14.dp))
                    }
                    Spacer(Modifier.weight(1f))
                    if (cv.error) {
                        Icon(IosIcons.Exclaim, null, tint = c.red, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(Fmt.list(cv.date), fontSize = 15.sp, color = c.secondary, maxLines = 1)
                    Spacer(Modifier.width(4.dp))
                    Icon(IosIcons.ChevronRight, null, tint = c.tertiary, modifier = Modifier.size(13.dp))
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    cv.snippet.ifBlank { if (cv.hasAttachment) "Attachment" else " " }.replace('\n', ' '),
                    fontSize = 15.sp, color = c.secondary, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 19.sp,
                    modifier = Modifier.heightIn(min = 38.dp),
                )
            }
        }
        Box(Modifier.align(Alignment.BottomStart).padding(start = 88.dp).fillMaxWidth().height(0.5.dp).background(c.separator))
    }
}

class SwipeAction(val label: String, val icon: ImageVector, val color: Color, val run: () -> Unit)

/** A row that slides sideways to reveal actions, like iOS mail and messages lists. */
@Composable
fun SwipeRow(
    key: Any,
    open: Boolean,
    onOpen: (Boolean) -> Unit,
    enabled: Boolean,
    leading: List<SwipeAction>,
    trailing: List<SwipeAction>,
    content: @Composable () -> Unit,
) {
    val d = LocalDensity.current
    val btn = with(d) { 76.dp.toPx() }
    val maxRight = btn * leading.size
    val maxLeft = -btn * trailing.size
    val offset = remember(key) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(open) { if (!open && offset.value != 0f) offset.animateTo(0f, spring(stiffness = 600f)) }
    LaunchedEffect(enabled) { if (!enabled) offset.snapTo(0f) }
    val state = rememberDraggableState { delta ->
        scope.launch { offset.snapTo((offset.value + delta).coerceIn(maxLeft * 1.15f, maxRight * 1.15f)) }
    }
    Box(Modifier.fillMaxWidth()) {
        val x = offset.value
        if (x > 0 && leading.isNotEmpty()) {
            Row(Modifier.matchParentSize()) {
                leading.forEach { a -> ActionButton(a, Modifier.width(with(d) { (x / leading.size).toDp() }).fillMaxHeight()) { onOpen(false); a.run() } }
                Spacer(Modifier.weight(1f))
            }
        }
        if (x < 0 && trailing.isNotEmpty()) {
            Row(Modifier.matchParentSize()) {
                Spacer(Modifier.weight(1f))
                trailing.forEach { a -> ActionButton(a, Modifier.width(with(d) { (-x / trailing.size).toDp() }).fillMaxHeight()) { onOpen(false); a.run() } }
            }
        }
        Box(
            Modifier.offset { IntOffset(x.roundToInt(), 0) }
                .draggable(
                    state, Orientation.Horizontal, enabled = enabled,
                    onDragStarted = { onOpen(true) },
                    onDragStopped = { v ->
                        val cur = offset.value
                        val target = when {
                            cur > maxRight * 0.5f || v > 1500f && cur > 0 -> maxRight
                            cur < maxLeft * 0.5f || v < -1500f && cur < 0 -> maxLeft
                            else -> 0f
                        }
                        offset.animateTo(target, spring(stiffness = 500f, dampingRatio = 0.85f))
                        if (target == 0f) onOpen(false)
                    },
                ),
        ) { content() }
    }
}

@Composable
private fun ActionButton(a: SwipeAction, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.background(a.color).tap(onClick = onClick).padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(a.icon, null, tint = Color.White, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(3.dp))
        Text(a.label, color = Color.White, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Clip)
    }
}

/** The floating glass search bar at the bottom of the conversation list. */
@Composable
private fun GlassSearchBar(value: String, onChange: (String) -> Unit) {
    val c = LocalIos.current
    val (bg, border, _) = glass()
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val ctx = LocalContext.current
    // The mic: Android's speech recogniser fills in the search.
    val voice = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
    ) { r ->
        r.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(onChange)
    }
    Row(
        Modifier.fillMaxWidth().height(50.dp).shadow(14.dp, CircleShape, clip = false).clip(CircleShape)
            .background(bg).border(0.5.dp, border, CircleShape).padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(IosIcons.Search, null, tint = c.secondary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text("Search", color = c.secondary, fontSize = 17.sp)
            androidx.compose.foundation.text.BasicTextField(
                value, onChange, singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 17.sp, color = c.label),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(systemAccent()),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { focus.clearFocus() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isEmpty()) {
            Box(
                Modifier.size(38.dp).clip(CircleShape).tap {
                    val i = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Search Messages")
                    runCatching { voice.launch(i) }.onFailure {
                        android.widget.Toast.makeText(ctx, "Voice search isn't available on this phone.", android.widget.Toast.LENGTH_SHORT).show()
                    }
                },
                contentAlignment = Alignment.Center,
            ) { Icon(IosIcons.Mic, "Voice search", tint = c.secondary, modifier = Modifier.size(20.dp)) }
        } else {
            Box(
                Modifier.size(34.dp).clip(CircleShape).tap { onChange(""); focus.clearFocus() },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(20.dp).clip(CircleShape).background(c.secondary.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
                    Icon(IosIcons.Close, null, tint = if (c.dark) Color.Black else Color.White, modifier = Modifier.size(12.dp))
                }
            }
        }
    }
}
