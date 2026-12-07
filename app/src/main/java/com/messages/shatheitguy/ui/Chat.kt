package com.messages.shatheitguy.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.messages.shatheitguy.data.Attachment
import com.messages.shatheitguy.data.Contacts
import com.messages.shatheitguy.data.Grouping
import com.messages.shatheitguy.data.Message
import com.messages.shatheitguy.data.PhoneNumbers
import com.messages.shatheitguy.data.Status
import com.messages.shatheitguy.sms.Notifier
import com.messages.shatheitguy.sms.Sender
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun ChatScreen(route: Route.Chat) {
    val c = LocalIos.current
    val ctx = LocalContext.current
    val nav = LocalNav.current
    val store = LocalStore.current
    val scope = rememberCoroutineScope()
    val threadId = route.threadId
    val recipients by produceState(store.conversation(threadId)?.recipients ?: emptyList(), threadId, store.conversations) {
        value = withContext(Dispatchers.IO) { store.recipientsOf(threadId) }
    }
    val group = recipients.size > 1
    val name = rememberNames(recipients)
    // Starts from what was shown last time for this conversation, so reopening it doesn't flash empty.
    val messages by produceState<List<Message>?>(chatCache.get(threadId), threadId, store.version) {
        value = withContext(Dispatchers.IO) { runCatching { store.loadMessages(threadId) }.getOrDefault(emptyList()) }
            .also { chatCache.put(threadId, it) }
    }
    val list = messages ?: emptyList()
    val layout = remember(list) { Grouping.layout(list.map { Grouping.Key(it.date, it.outgoing, it.address) }) }
    val lastOutgoing = list.lastOrNull { it.outgoing }?.key

    // While this conversation is on screen: no notifications for it, and everything counts as read.
    DisposableEffect(threadId) {
        store.visibleThread = threadId
        onDispose { if (store.visibleThread == threadId) store.visibleThread = -1 }
    }
    LaunchedEffect(threadId, list.count { !it.read }) {
        if (list.any { !it.read } || messages == null) withContext(Dispatchers.IO) { store.markRead(threadId) }
        Notifier.cancel(ctx, threadId)
    }

    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var viewer by remember { mutableStateOf<Attachment?>(null) }
    var confirmDelete by remember { mutableStateOf<List<Message>?>(null) }
    var detailsFor by remember { mutableStateOf<Message?>(null) }

    // Drag left to reveal times, like iOS.
    val d = LocalDensity.current
    val reveal = remember { Animatable(0f) }
    val maxReveal = with(d) { 64.dp.toPx() }

    val listState = rememberLazyListState()
    val targets = rememberDragSelectTargets()
    // Back leaves Select, like Done, instead of closing the conversation.
    androidx.activity.compose.BackHandler(enabled = selecting) { selecting = false; selected = emptySet() }
    val reversed = list.asReversed()
    LaunchedEffect(list.size) { if (listState.firstVisibleItemIndex <= 2) listState.animateScrollToItem(0) }
    LaunchedEffect(route.highlight, list.size) {
        if (route.highlight >= 0) {
            val i = reversed.indexOfFirst { it.id == route.highlight }
            if (i >= 0) listState.scrollToItem(i)
        }
    }

    fun send(text: String, atts: List<Attachment>, sub: Int) {
        val to = recipients
        if (to.isEmpty()) return
        scope.launch {
            val err = withContext(Dispatchers.IO) { runCatching { Sender.send(ctx, to, text, atts, sub) }.exceptionOrNull() }
            err?.let { nav.toast(it.message ?: "Couldn't send.") }
            store.refresh()
        }
    }

    fun retry(m: Message) {
        scope.launch {
            val err = withContext(Dispatchers.IO) { runCatching { Sender.retry(ctx, m) }.exceptionOrNull() }
            err?.let { nav.toast(it.message ?: "Couldn't send.") }
            store.refresh()
        }
    }

    fun download(m: Message) {
        scope.launch {
            withContext(Dispatchers.IO) {
                store.pendingMms(m.uri)?.let { (loc, _, sub) -> Sender.download(ctx, m.uri, loc, sub) }
            }
            store.refresh()
        }
    }

    fun forward(msgs: List<Message>) {
        val text = msgs.filter { it.body.isNotBlank() }.joinToString("\n") { it.body }
        nav.push(Route.New(text, msgs.flatMap { it.attachments }))
    }

    fun copy(msgs: List<Message>) {
        val text = msgs.joinToString("\n") { it.body }
        ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Message", text))
    }

    val canReply = recipients.isNotEmpty() && recipients.all { PhoneNumbers.canReply(it) }
    Box(Modifier.fillMaxSize().background(c.bg)) {
        Column(Modifier.fillMaxSize()) {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth()
                    .dragToSelect(selecting, listState, targets, reversed.map { it.key }, selected, { selected = it }, reverse = true, circleZone = 56.dp)
                    .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = { scope.launch { reveal.animateTo(0f, spring(stiffness = 500f)) } },
                        onDragCancel = { scope.launch { reveal.animateTo(0f, spring(stiffness = 500f)) } },
                    ) { change, amount ->
                        change.consume()
                        scope.launch { reveal.snapTo((reveal.value - amount).coerceIn(0f, maxReveal)) }
                    }
                },
                state = listState,
                reverseLayout = true,
                contentPadding = PaddingValues(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 96.dp, bottom = 8.dp),
            ) {
                itemsIndexed(reversed, key = { _, m -> m.key }) { ri, m ->
                    val i = list.lastIndex - ri
                    val l = layout.getOrNull(i) ?: Grouping.Layout(header = false, first = true, tail = true)
                    val shift = reveal.value
                    Column(Modifier.fillMaxWidth().selectTarget(targets, m.key)) {
                        if (l.header) {
                            Text(
                                Fmt.header(m.date), fontSize = 12.sp, color = c.secondary, fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp),
                            )
                        } else if (l.first) Spacer(Modifier.height(8.dp))
                        if (group && !m.outgoing && l.first) {
                            Text(
                                rememberNames(listOf(m.address)), fontSize = 12.sp, color = c.secondary,
                                modifier = Modifier.padding(start = 58.dp, bottom = 2.dp),
                            )
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 1.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            if (selecting) {
                                Box(Modifier.padding(start = 12.dp, bottom = 6.dp).tap {
                                    selected = if (m.key in selected) selected - m.key else selected + m.key
                                }) { SelectCircle(m.key in selected) }
                            }
                            Box(
                                Modifier.weight(1f).offset { IntOffset(if (m.outgoing) -shift.roundToInt() else 0, 0) }
                                    .padding(start = if (group && !m.outgoing) 8.dp else 10.dp, end = 10.dp),
                                contentAlignment = if (m.outgoing) Alignment.BottomEnd else Alignment.BottomStart,
                            ) {
                                Row(verticalAlignment = Alignment.Bottom) {
                                    if (group && !m.outgoing) {
                                        Box(Modifier.width(36.dp).padding(end = 6.dp)) { if (l.tail) SingleAvatar(m.address, 30.dp) }
                                    }
                                    MessageBubble(
                                        m = m,
                                        tail = l.tail,
                                        selectMode = selecting,
                                        highlighted = m.id == route.highlight,
                                        onLongPress = { if (!selecting) menuFor = m.key },
                                        onTap = { if (selecting) selected = if (m.key in selected) selected - m.key else selected + m.key },
                                        onOpen = { a -> if (a.isImage) viewer = a else Media.open(ctx, a) },
                                        onDownload = { download(m) },
                                        menu = {
                                            Box {
                                                IosPopupMenu(
                                                    menuFor == m.key, { menuFor = null }, spotlight = true,
                                                    items = buildList {
                                                        if (m.status == Status.Failed) add(PopupItem("Try Again", IosIcons.ArrowUp) { retry(m) })
                                                        if (m.body.isNotBlank()) add(PopupItem("Copy", IosIcons.Copy) { copy(listOf(m)) })
                                                        add(PopupItem("Forward", IosIcons.Forward) { forward(listOf(m)) })
                                                        m.attachments.firstOrNull()?.let { a ->
                                                            add(PopupItem("Save", IosIcons.Download) { nav.toast(if (Media.save(ctx, a)) "Saved" else "Couldn't save.") })
                                                            add(PopupItem("Share", IosIcons.Share) { Media.share(ctx, a) })
                                                        }
                                                        add(PopupItem("Details", IosIcons.Info) { detailsFor = m })
                                                        add(PopupItem("More…", IosIcons.More) { selecting = true; selected = setOf(m.key) })
                                                        add(PopupItem("Delete", IosIcons.Trash, destructive = true, group = true) { confirmDelete = listOf(m) })
                                                    },
                                                )
                                            }
                                        },
                                    )
                                }
                            }
                            // The time slides in from the right edge.
                            if (shift > 1f) {
                                Text(
                                    Fmt.time(m.date), fontSize = 11.sp, color = c.secondary, maxLines = 1,
                                    modifier = Modifier.width(with(d) { shift.toDp() }).padding(bottom = 8.dp, end = 6.dp).graphicsLayer { alpha = shift / maxReveal },
                                )
                            }
                        }
                        if (m.outgoing && (m.key == lastOutgoing || m.status == Status.Failed || m.status == Status.NotDelivered)) {
                            Box(Modifier.fillMaxWidth().padding(end = 10.dp), contentAlignment = Alignment.CenterEnd) {
                                StatusLine(m) { retry(m) }
                            }
                        }
                    }
                }
                if (messages != null && list.isEmpty()) item {
                    Text(
                        if (group) "Group MMS conversation" else "Text Message · SMS", fontSize = 12.sp, color = c.secondary,
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(24.dp),
                    )
                }
            }
            AnimatedVisibility(selecting, enter = fadeIn(), exit = fadeOut()) {
                Row(
                    Modifier.fillMaxWidth().background(c.bar).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val chosen = list.filter { it.key in selected }
                    Icon(
                        IosIcons.Trash, null, tint = if (chosen.isEmpty()) c.tertiary else c.red,
                        modifier = Modifier.size(26.dp).tap(enabled = chosen.isNotEmpty()) { confirmDelete = chosen },
                    )
                    Spacer(Modifier.weight(1f))
                    Text("${chosen.size} Selected", color = c.secondary, fontSize = 15.sp)
                    Spacer(Modifier.weight(1f))
                    Icon(
                        IosIcons.Forward, null, tint = if (chosen.isEmpty()) c.tertiary else systemAccent(),
                        modifier = Modifier.size(26.dp).tap(enabled = chosen.isNotEmpty()) { selecting = false; forward(chosen) },
                    )
                }
            }
            if (!selecting) {
                Composer(
                    draftKey = "t$threadId",
                    initialText = route.draft,
                    initialAttachments = route.attachments,
                    group = group,
                    enabled = canReply,
                    disabledReason = if (recipients.isNotEmpty() && !canReply) "You can't reply to this sender." else null,
                    onSend = ::send,
                )
            }
        }

        // Header: back, the person's picture and name (tap for details), call.
        val bg = c.bg
        Box(
            Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(bg, bg.copy(alpha = 0.92f), bg.copy(alpha = 0f))))
                .statusBarsPadding().padding(horizontal = 16.dp).padding(top = 4.dp, bottom = 16.dp),
        ) {
            Box(Modifier.align(Alignment.TopStart).padding(top = 8.dp)) {
                if (selecting) GlassPill("Done", color = systemAccent()) { selecting = false; selected = emptySet() }
                else GlassCircle(IosIcons.ChevronLeft) { nav.pop() }
            }
            Column(
                Modifier.align(Alignment.TopCenter).widthIn(max = 220.dp).tap { if (recipients.isNotEmpty()) nav.push(Route.Details(threadId)) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Avatar(recipients, 52.dp)
                Spacer(Modifier.height(4.dp))
                Row(
                    Modifier.background(glass().first, androidx.compose.foundation.shape.CircleShape).padding(horizontal = 10.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(name, fontSize = 13.sp, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Icon(IosIcons.ChevronRight, null, tint = c.secondary, modifier = Modifier.size(10.dp).padding(start = 2.dp))
                }
            }
            if (!group && recipients.isNotEmpty() && PhoneNumbers.canReply(recipients[0]) && !PhoneNumbers.isEmail(recipients[0]) && !selecting) {
                Box(Modifier.align(Alignment.TopEnd).padding(top = 8.dp)) {
                    GlassCircle(IosIcons.Phone, tint = systemAccent()) {
                        runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + recipients[0]))) }
                    }
                }
            }
        }
    }

    viewer?.let { PhotoViewer(it) { viewer = null } }
    confirmDelete?.let { msgs ->
        ConfirmDialog(
            title = if (msgs.size == 1) "Delete Message?" else "Delete ${msgs.size} Messages?",
            message = "This deletes them from this phone. It can't be undone.",
            confirm = "Delete",
            onDismiss = { confirmDelete = null },
            onConfirm = {
                confirmDelete = null; selecting = false; selected = emptySet()
                scope.launch { withContext(Dispatchers.IO) { store.deleteMessages(msgs) }; store.refresh() }
            },
        )
    }
    detailsFor?.let { m ->
        val sims = remember { com.messages.shatheitguy.data.Sims.active(ctx) }
        val sim = sims.firstOrNull { it.subId == m.subId }
        ConfirmDialog(
            title = "Message Details",
            message = buildString {
                append(if (m.mms) "MMS" else "SMS")
                append(if (m.outgoing) " to " else " from ")
                append(if (m.outgoing) recipients.joinToString(", ") { Contacts.format(it) } else Contacts.format(m.address.ifBlank { recipients.firstOrNull() ?: "" }))
                append("\n").append(Fmt.full(m.date))
                if (m.outgoing) append("\nStatus: ").append(m.status.name.replace(Regex("([a-z])([A-Z])"), "$1 $2"))
                if (sim != null && sims.size > 1) append("\nSIM ${sim.slot + 1} · ${sim.name}")
                if (!m.mms && m.body.isNotEmpty()) {
                    val n = com.messages.shatheitguy.data.SmsParts.count(m.body)
                    append("\n${n.parts} part${if (n.parts == 1) "" else "s"} · ${if (n.encoding == com.messages.shatheitguy.data.SmsParts.Encoding.Gsm7) "GSM-7" else "Unicode"}")
                }
            },
            confirm = "OK", destructive = false,
            onDismiss = { detailsFor = null }, onConfirm = { detailsFor = null },
        )
    }
}

/** The last messages shown for recent conversations. */
internal val chatCache = android.util.LruCache<Long, List<Message>>(24)
