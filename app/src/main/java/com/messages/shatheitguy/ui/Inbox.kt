package com.messages.shatheitguy.ui

import androidx.compose.foundation.text.appendInlineContent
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

private enum class Filter(val label: String) { All("Messages"), Known("Primary"), Unknown("Secondary"), Unread("Unread"), Deleted("Recently Deleted") }

private const val KeepDeleted = 30L * 24 * 60 * 60 * 1000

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
    var editMenu by remember { mutableStateOf(false) }
    var editingPins by remember { mutableStateOf(false) }
    var confirmErase by remember { mutableStateOf<Set<Long>?>(null) }
    val askDefault = rememberDefaultRequest { }

    // Who's a contact (or someone we've replied to): iOS's "Known Senders".
    val knownOrNull by produceState<Set<Long>?>(null, store.conversations, store.repliedThreads) {
        value = withContext(Dispatchers.IO) {
            store.conversations.filter { cv -> cv.threadId in store.repliedThreads || cv.recipients.any { Contacts.isKnown(ctx, it) } }
                .map { it.threadId }.toSet()
        }
    }
    val known = knownOrNull.orEmpty()
    // A conversation in Recently Deleted comes back if a new message arrives in it.
    val trashed = prefs.deleted
    fun isTrashed(cv: Conversation) = trashed[cv.threadId]?.let { cv.date <= it } == true
    val all = store.conversations.filter { !isTrashed(it) }
    val bin = store.conversations.filter { isTrashed(it) }
    LaunchedEffect(store.conversations, trashed) {
        if (!store.loaded) return@LaunchedEffect
        val ids = store.conversations.map { it.threadId }.toSet()
        val back = trashed.keys.filter { id -> id !in ids || store.conversation(id)?.let { !isTrashed(it) } == true }
        if (back.isNotEmpty()) prefs.restore(back)
        // Gone for good after 30 days, like iOS.
        val old = trashed.filter { System.currentTimeMillis() - it.value > KeepDeleted }.keys
        if (old.isNotEmpty()) {
            withContext(Dispatchers.IO) { store.deleteThreads(old) }
            prefs.restore(old); store.refresh()
        }
    }
    val inBin = filter == Filter.Deleted
    val filtered = when (if (prefs.filterUnknown || filter == Filter.Unread || inBin) filter else Filter.All) {
        Filter.All -> all
        Filter.Known -> all.filter { it.threadId in known }
        Filter.Unknown -> all.filter { it.threadId !in known }
        Filter.Unread -> all.filter { it.unread }
        Filter.Deleted -> bin.sortedByDescending { trashed[it.threadId] ?: 0L }
    }
    val pinned = prefs.pinned.mapNotNull { id -> all.firstOrNull { it.threadId == id } }
    val rows = filtered.filter { inBin || it.threadId !in prefs.pinned || query.isNotBlank() }
    val selecting = editing || inBin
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

    // Delete moves conversations to Recently Deleted; erase removes them for good.
    fun delete(ids: Set<Long>) {
        prefs.trash(ids)
        ids.forEach { Notifier.cancel(ctx, it) }
        selected = emptySet(); editing = false
    }

    fun erase(ids: Set<Long>) {
        scope.launch {
            withContext(Dispatchers.IO) { store.deleteThreads(ids) }
            prefs.restore(ids); store.refresh()
        }
        selected = emptySet()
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
    androidx.activity.compose.BackHandler(enabled = editingPins) { editingPins = false }
    androidx.activity.compose.BackHandler(enabled = inBin && !editing) { filter = Filter.All; selected = emptySet() }
    androidx.activity.compose.BackHandler(enabled = !editing && query.isNotEmpty()) { query = "" }
    Box(Modifier.fillMaxSize().background(c.bg)) {
        LazyColumn(
            Modifier.fillMaxSize().dragToSelect(selecting, listState, targets, rows.map { it.threadId }, selected, { selected = it }),
            state = listState,
            contentPadding = PaddingValues(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 84.dp),
        ) {
            item {
                Spacer(Modifier.statusBarsPadding().height(58.dp))
                Text(
                    filter.label,
                    fontSize = 34.sp, fontWeight = FontWeight.Bold, color = c.label, letterSpacing = (-0.5).sp,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
                )
                Spacer(Modifier.height(4.dp))
            }
            if (inBin) item {
                Text(
                    "Conversations are removed for good 30 days after you delete them.",
                    fontSize = 15.sp, color = c.secondary, modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
                )
            }
            if (!isDefault && !searching && !inBin) item {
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
            if (pinned.isNotEmpty() && !editing && !inBin && filter == Filter.All) item { PinnedGrid(pinned, editingPins) }
            if (store.loaded && rows.isEmpty() && pinned.isEmpty()) item {
                Column(Modifier.fillMaxWidth().padding(top = 90.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(if (inBin) IosIcons.Trash else IosIcons.BubbleOutline, null, tint = c.tertiary, modifier = Modifier.size(56.dp))
                    Spacer(Modifier.height(10.dp))
                    Text(
                        when (filter) { Filter.All -> "No Messages"; Filter.Deleted -> "No Recently Deleted Messages"; else -> "No ${filter.label} Messages" },
                        fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = c.label, textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(4.dp))
                    if (!inBin) Text("Tap the compose button to start a conversation.", fontSize = 15.sp, color = c.secondary)
                }
            }
            items(rows, key = { it.threadId }) { cv ->
                val id = cv.threadId
                Box(Modifier.selectTarget(targets, id)) { SwipeRow(
                    key = id, open = openRow == id, onOpen = { openRow = if (it) id else if (openRow == id) null else openRow },
                    enabled = !selecting && !editingPins,
                    leading = listOf(SwipeAction(if (cv.unread) "Read" else "Unread", if (cv.unread) IosIcons.EnvelopeOpen else IosIcons.Envelope, accent) { setRead(id, cv.unread) }),
                    trailing = listOf(
                        SwipeAction(if (id in prefs.muted) "Show Alerts" else "Hide Alerts", if (id in prefs.muted) IosIcons.Bell else IosIcons.BellSlash, Color(0xFF5856D6)) { prefs.toggleMute(id) },
                        SwipeAction("Delete", IosIcons.Trash, c.red) { confirmDelete = setOf(id) },
                    ),
                ) {
                    ConversationRow(
                        cv, editing = selecting, selected = id in selected, muted = id in prefs.muted,
                        secondary = prefs.filterUnknown && filter == Filter.All && knownOrNull != null && id !in known,
                        daysLeft = if (inBin) trashed[id]?.let { ((KeepDeleted - (System.currentTimeMillis() - it)) / 86_400_000L + 1).coerceAtLeast(1) } else null,
                        pinButton = if (editingPins) ({ prefs.togglePin(id) }) else null,
                        onClick = {
                            if (selecting) selected = if (id in selected) selected - id else selected + id
                            else if (editingPins) prefs.togglePin(id)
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
                when {
                    editing -> GlassPill("Done", color = accent) { editing = false; selected = emptySet() }
                    editingPins -> GlassPill("Done", color = accent) { editingPins = false }
                    inBin -> GlassCircle(IosIcons.ChevronLeft) { filter = Filter.All; selected = emptySet() }
                    else -> {
                        GlassPill("Edit") { editMenu = true }
                        IosPopupMenu(
                            editMenu, { editMenu = false },
                            listOf(
                                PopupItem("Select Messages", IosIcons.CheckCircle) { editing = true; openRow = null },
                                PopupItem("Edit Pins", IosIcons.Pin) { editingPins = true; openRow = null },
                                PopupItem("Set Up Name & Photo", IosIcons.PersonCircle) { openMyCard(ctx) },
                            ),
                        )
                    }
                }
            }
            Box(Modifier.align(Alignment.CenterEnd)) {
                if (!editing && !editingPins && !inBin) {
                    GlassCircle(IosIcons.Filter, tint = if (filter != Filter.All) accent else null) { menuOpen = true }
                    IosPopupMenu(
                        menuOpen, { menuOpen = false },
                        buildList {
                            add(PopupItem("Messages", IosIcons.Bubbles, checked = filter == Filter.All) { filter = Filter.All })
                            add(PopupItem("Recently Deleted", IosIcons.Trash) { filter = Filter.Deleted; selected = emptySet() })
                            if (prefs.filterUnknown) {
                                add(PopupItem("Primary", null, checked = filter == Filter.Known) { filter = Filter.Known }.header("Filter By").badge("P"))
                                add(PopupItem("Secondary", null, checked = filter == Filter.Unknown) { filter = Filter.Unknown }.badge("S"))
                                add(PopupItem("Unread", IosIcons.Envelope, checked = filter == Filter.Unread) { filter = Filter.Unread })
                            } else {
                                add(PopupItem("Unread", IosIcons.Envelope, checked = filter == Filter.Unread) { filter = Filter.Unread }.header("Filter By"))
                            }
                            add(PopupItem("Manage Filtering", IosIcons.Filter, group = true) { nav.push(Route.Filtering) })
                            add(PopupItem("Settings", IosIcons.Sliders) { nav.push(Route.Settings) })
                        },
                    )
                }
            }
        }

        // Search floats at the bottom in a glass bar, like iOS Messages, and rides up with the keyboard.
        if (!selecting && !editingPins) {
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
        // Select bar, like iOS: a glass Read/Unread pill on the left, the bin on the right.
        AnimatedVisibility(editing && !inBin, Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
            val anyUnread = all.any { it.threadId in selected && it.unread }
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassPill(
                    when { selected.isEmpty() -> "Read All"; anyUnread -> "Read"; else -> "Unread" },
                    enabled = selected.isNotEmpty() || all.any { it.unread },
                ) {
                    val read = selected.isEmpty() || anyUnread
                    val ids = if (selected.isEmpty()) all.filter { it.unread }.map { it.threadId } else selected.toList()
                    scope.launch {
                        withContext(Dispatchers.IO) { ids.forEach { if (read) { store.markRead(it); Notifier.cancel(ctx, it) } else store.markUnread(it) } }
                        store.refresh()
                    }
                    editing = false; selected = emptySet()
                }
                Spacer(Modifier.weight(1f))
                GlassCircle(IosIcons.Trash, tint = if (selected.isEmpty()) c.tertiary else c.red, enabled = selected.isNotEmpty()) { confirmDelete = selected }
            }
        }
        // Recently Deleted: Recover or Delete for good.
        AnimatedVisibility(inBin && rows.isNotEmpty(), Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassPill(if (selected.isEmpty()) "Recover All" else "Recover", color = accent) {
                    prefs.restore(if (selected.isEmpty()) rows.map { it.threadId } else selected.toList())
                    selected = emptySet()
                }
                Spacer(Modifier.weight(1f))
                GlassPill(if (selected.isEmpty()) "Delete All" else "Delete", color = c.red) {
                    confirmErase = if (selected.isEmpty()) rows.map { it.threadId }.toSet() else selected
                }
            }
        }
    }

    confirmDelete?.let { ids ->
        ConfirmDialog(
            title = if (ids.size == 1) "Delete Conversation?" else "Delete ${ids.size} Conversations?",
            message = "You can recover it from Recently Deleted for 30 days.".let { if (ids.size == 1) it else it.replace(" it ", " them ") },
            confirm = "Delete",
            onDismiss = { confirmDelete = null; openRow = null },
            onConfirm = { confirmDelete = null; openRow = null; delete(ids) },
        )
    }
    confirmErase?.let { ids ->
        ConfirmDialog(
            title = if (ids.size == 1) "Delete Conversation?" else "Delete ${ids.size} Conversations?",
            message = "This permanently deletes the messages from this phone. It can't be undone.",
            confirm = "Delete",
            onDismiss = { confirmErase = null },
            onConfirm = { confirmErase = null; erase(ids) },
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
private fun PinnedGrid(pinned: List<Conversation>, editing: Boolean = false) {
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
                        Modifier.weight(1f).padding(vertical = 8.dp).combinedTap(
                            { if (editing) prefs.togglePin(cv.threadId) else nav.push(Route.Chat(cv.threadId)) },
                            if (editing) null else ({ menu = true }),
                        ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box {
                            Avatar(cv.recipients, 82.dp)
                            if (cv.unread && !editing) Box(Modifier.align(Alignment.TopStart).size(16.dp).clip(CircleShape).background(c.bg).padding(2.dp).clip(CircleShape).background(accent))
                            if (editing) Box(
                                Modifier.align(Alignment.TopStart).size(26.dp).clip(CircleShape).background(if (c.dark) Color(0xFF3A3A3C) else Color(0xFFE5E5EA)),
                                contentAlignment = Alignment.Center,
                            ) { Box(Modifier.width(11.dp).height(2.dp).clip(CircleShape).background(c.label)) }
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
    /** An unknown sender, marked with iOS's S. */
    secondary: Boolean = false,
    /** In Recently Deleted: days until it's removed for good. */
    daysLeft: Long? = null,
    /** Edit Pins: a yellow pin button on the right. */
    pinButton: (() -> Unit)? = null,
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
                    Text(daysLeft?.let { if (it == 1L) "1 day" else "$it days" } ?: Fmt.list(cv.date), fontSize = 15.sp, color = c.secondary, maxLines = 1)
                    if (!editing && pinButton == null) {
                        Spacer(Modifier.width(4.dp))
                        Icon(IosIcons.ChevronRight, null, tint = c.tertiary, modifier = Modifier.size(13.dp))
                    }
                }
                Spacer(Modifier.height(2.dp))
                val preview = cv.snippet.ifBlank { if (cv.hasAttachment) "Attachment" else " " }.replace('\n', ' ')
                Text(
                    if (!secondary) androidx.compose.ui.text.AnnotatedString(preview) else androidx.compose.ui.text.buildAnnotatedString {
                        appendInlineContent("s", "S"); append(" "); append(preview)
                    },
                    inlineContent = mapOf("s" to androidx.compose.foundation.text.InlineTextContent(
                        androidx.compose.ui.text.Placeholder(16.sp, 16.sp, androidx.compose.ui.text.PlaceholderVerticalAlign.Center),
                    ) {
                        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(4.dp)).background(c.secondary), contentAlignment = Alignment.Center) {
                            Text("S", fontSize = 10.sp, lineHeight = 10.sp, fontWeight = FontWeight.Bold, color = c.bg)
                        }
                    }),
                    fontSize = 15.sp, color = c.secondary, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 19.sp,
                    modifier = Modifier.heightIn(min = 38.dp),
                )
            }
            if (pinButton != null) {
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(Color(0xFFFFCC00)).tap(onClick = pinButton),
                    contentAlignment = Alignment.Center,
                ) { Icon(IosIcons.Pin, "Pin", tint = Color.White, modifier = Modifier.size(18.dp)) }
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

/** "Set Up Name & Photo": opens your own card (the phone's profile contact). */
private fun openMyCard(ctx: android.content.Context) {
    val profile = android.provider.ContactsContract.Profile.CONTENT_URI
    val tries = listOf(
        android.content.Intent(android.content.Intent.ACTION_EDIT, profile),
        android.content.Intent(android.content.Intent.ACTION_VIEW, profile),
        android.content.Intent(android.content.Intent.ACTION_INSERT, android.provider.ContactsContract.Contacts.CONTENT_URI)
            .putExtra("android.provider.extra.IS_USER_PROFILE", true),
    )
    for (i in tries) {
        if (runCatching { ctx.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
    }
    android.widget.Toast.makeText(ctx, "Set up your card in the Contacts app.", android.widget.Toast.LENGTH_SHORT).show()
}
