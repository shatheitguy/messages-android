package com.messages.shatheitguy.ui

import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.messages.shatheitguy.data.Attachment
import com.messages.shatheitguy.data.Blocked
import com.messages.shatheitguy.data.Contacts
import com.messages.shatheitguy.data.PhoneNumbers
import com.messages.shatheitguy.data.Prefs
import com.messages.shatheitguy.sms.Notifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The page behind the name at the top of a conversation: people, alerts, block, photos, delete. */
@Composable
fun DetailsScreen(threadId: Long) {
    val c = LocalIos.current
    val ctx = LocalContext.current
    val nav = LocalNav.current
    val store = LocalStore.current
    val prefs = Prefs.get(ctx)
    val scope = rememberCoroutineScope()
    val accent = systemAccent()
    val people = remember(threadId, store.conversations) { store.recipientsOf(threadId) }
    val name = rememberNames(people)
    var blockedTick by remember { mutableIntStateOf(0) }
    val blocked by produceState(emptySet<String>(), people, blockedTick) {
        value = withContext(Dispatchers.IO) { people.filter { Blocked.isBlocked(ctx, it) }.toSet() }
    }
    val media by produceState(emptyList<Attachment>(), threadId, store.version) {
        value = withContext(Dispatchers.IO) { store.loadMessages(threadId).flatMap { it.attachments }.filter { it.isImage || it.isVideo }.reversed() }
    }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmBlock by remember { mutableStateOf<String?>(null) }
    var viewer by remember { mutableStateOf<Attachment?>(null) }
    val single = people.singleOrNull()
    val contact = single?.let { remember(it, store.version) { Contacts.lookup(ctx, it) } }

    SettingsPage(if (people.size > 1) "Group" else "Details", { nav.pop() }) {
        item {
            Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Avatar(people, 96.dp)
                Spacer(Modifier.height(10.dp))
                Text(name, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = c.label, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
                if (single != null && contact?.name != null) Text(Contacts.format(single), fontSize = 15.sp, color = c.secondary)
                if (single != null && PhoneNumbers.canReply(single) && !PhoneNumbers.isEmail(single)) {
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ActionTile(IosIcons.Phone, "call", accent) {
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$single"))) }
                        }
                        ActionTile(IosIcons.Person, if (contact?.lookupUri != null) "info" else "add", accent) {
                            val i = contact?.lookupUri?.let { Intent(Intent.ACTION_VIEW, it) }
                                ?: Intent(ContactsContract.Intents.Insert.ACTION).setType(ContactsContract.RawContacts.CONTENT_TYPE)
                                    .putExtra(ContactsContract.Intents.Insert.PHONE, single)
                            runCatching { ctx.startActivity(i) }
                        }
                    }
                }
            }
        }
        if (people.size > 1) item {
            SettingsGroup(header = "${people.size} People") {
                people.forEachIndexed { i, p ->
                    val n = rememberNames(listOf(p))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        SingleAvatar(p, 36.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(n, fontSize = 17.sp, color = c.label)
                            if (n != Contacts.format(p)) Text(Contacts.format(p), fontSize = 13.sp, color = c.secondary)
                        }
                        Icon(IosIcons.Phone, null, tint = accent, modifier = Modifier.size(22.dp).tap {
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$p"))) }
                        })
                    }
                    if (i < people.lastIndex) Box(Modifier.padding(start = 64.dp).fillMaxWidth().height(0.5.dp).background(c.separator))
                }
            }
        }
        item {
            SettingsGroup(footer = "Hide Alerts stops notifications for this conversation. Messages still arrive.") {
                SettingsToggle("Pin", threadId in prefs.pinned) { prefs.togglePin(threadId) }
                SettingsToggle("Hide Alerts", threadId in prefs.muted, last = true) { prefs.toggleMute(threadId) }
            }
        }
        if (media.isNotEmpty()) item {
            SettingsGroup(header = "Photos") {
                val cols = 4
                Column(Modifier.padding(4.dp)) {
                    media.take(24).chunked(cols).forEach { row ->
                        Row {
                            row.forEach { a ->
                                val img = rememberImage(a, 300)
                                Box(
                                    Modifier.weight(1f).aspectRatio(1f).padding(2.dp).clip(RoundedCornerShape(6.dp)).background(c.placeholder)
                                        .tap { if (a.isImage) viewer = a else Media.open(ctx, a) },
                                ) {
                                    img?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                                    if (a.isVideo) Icon(IosIcons.Play, null, tint = Color.White, modifier = Modifier.align(Alignment.Center).size(20.dp))
                                }
                            }
                            repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
        item {
            SettingsGroup {
                if (Blocked.canBlock(ctx)) {
                    people.forEach { p ->
                        val isBlocked = p in blocked
                        SettingsRow(
                            title = (if (isBlocked) "Unblock " else "Block ") + if (people.size > 1) Contacts.name(ctx, p) else "this Caller",
                            titleColor = if (isBlocked) accent else c.red, chevron = false,
                        ) {
                            if (isBlocked) {
                                scope.launch { withContext(Dispatchers.IO) { Blocked.unblock(ctx, p) }; blockedTick++ }
                            } else confirmBlock = p
                        }
                    }
                }
                SettingsRow("Delete Conversation", titleColor = c.red, chevron = false, last = true) { confirmDelete = true }
            }
        }
    }

    viewer?.let { PhotoViewer(it) { viewer = null } }
    confirmBlock?.let { p ->
        ConfirmDialog(
            title = "Block ${Contacts.name(ctx, p)}?",
            message = "You won't get calls or texts from this number. This uses your phone's block list, shared with the Phone app.",
            confirm = "Block",
            onDismiss = { confirmBlock = null },
            onConfirm = {
                confirmBlock = null
                scope.launch { val ok = withContext(Dispatchers.IO) { Blocked.block(ctx, p) }; if (!ok) nav.toast("Couldn't block this number."); blockedTick++ }
            },
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = "Delete Conversation?",
            message = "This permanently deletes the messages from this phone. It can't be undone.",
            confirm = "Delete",
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                scope.launch {
                    withContext(Dispatchers.IO) { store.deleteThreads(listOf(threadId)); Notifier.cancel(ctx, threadId) }
                    store.refresh()
                    nav.home()
                }
            },
        )
    }
}

@Composable
private fun ActionTile(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    val c = LocalIos.current
    Column(
        Modifier.width(76.dp).clip(RoundedCornerShape(12.dp)).background(if (c.dark) Color(0xFF1C1C1E) else Color.White)
            .tap(onClick = onClick).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, fontSize = 12.sp, color = tint)
    }
}
