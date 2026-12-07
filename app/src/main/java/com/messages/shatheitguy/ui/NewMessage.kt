package com.messages.shatheitguy.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.messages.shatheitguy.data.Attachment
import com.messages.shatheitguy.data.ContactPick
import com.messages.shatheitguy.data.Contacts
import com.messages.shatheitguy.data.PhoneNumbers
import com.messages.shatheitguy.sms.Sender
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class Recipient(val number: String, val label: String)

/** New Message: pick one or more people (or type numbers), then write. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewMessageScreen(route: Route.New) {
    val c = LocalIos.current
    val ctx = LocalContext.current
    val nav = LocalNav.current
    val store = LocalStore.current
    val scope = rememberCoroutineScope()
    val accent = systemAccent()
    var recipients by remember { mutableStateOf(route.recipients.map { Recipient(it, Contacts.format(it)) }) }
    var query by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(250); runCatching { focus.requestFocus() } }
    val matches by produceState(emptyList<ContactPick>(), query) {
        delay(80)
        value = withContext(Dispatchers.IO) { Contacts.search(ctx, query.trim()) }
    }

    fun addTyped(): Boolean {
        val q = query.trim().trimEnd(',', ';')
        if (q.isEmpty()) return false
        val parts = PhoneNumbers.splitRecipients(q).filter { PhoneNumbers.canReply(it) }
        if (parts.isEmpty()) { nav.toast("Enter a phone number."); return false }
        recipients = recipients + parts.filter { p -> recipients.none { PhoneNumbers.same(it.number, p) } }.map { Recipient(it, Contacts.name(ctx, it)) }
        query = ""
        return true
    }

    fun send(text: String, atts: List<Attachment>, sub: Int) {
        if (query.isNotBlank()) addTyped()
        val to = recipients.map { it.number }
        if (to.isEmpty()) { nav.toast("Add someone to send to."); return }
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    Sender.send(ctx, to, text, atts, sub)
                    store.threadIdFor(to)
                }
            }
            result.onSuccess { id -> store.refresh(); nav.replace(Route.Chat(id)) }
                .onFailure { nav.toast(it.message ?: "Couldn't send.") }
        }
    }

    Column(Modifier.fillMaxSize().background(c.bg)) {
        Box(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 6.dp).height(52.dp)) {
            Box(Modifier.align(Alignment.CenterStart)) { GlassPill("Cancel", color = accent) { nav.pop() } }
            Text("New Message", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = c.label, modifier = Modifier.align(Alignment.Center))
        }
        // To: field with a chip for each person.
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("To:", color = c.secondary, fontSize = 17.sp, modifier = Modifier.padding(top = 5.dp, end = 4.dp))
            recipients.forEach { r ->
                Text(
                    r.label, color = accent, fontSize = 16.sp, maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(accent.copy(alpha = 0.12f))
                        .tap { recipients = recipients - r }.padding(horizontal = 8.dp, vertical = 5.dp),
                )
            }
            BasicTextField(
                query, { v ->
                    if (v.endsWith(",") || v.endsWith(";")) { query = v; addTyped() } else query = v
                },
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 17.sp, color = c.label),
                cursorBrush = SolidColor(accent),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { addTyped() }),
                modifier = Modifier.widthIn(min = 120.dp).padding(top = 5.dp).focusRequester(focus)
                    .onPreviewKeyEvent { e -> if (e.key == Key.Backspace && query.isEmpty() && recipients.isNotEmpty()) { recipients = recipients.dropLast(1); true } else false },
            )
        }
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(c.separator))
        Box(Modifier.weight(1f)) {
            val showList = query.isNotBlank() || recipients.isEmpty()
            if (showList) {
                LazyColumn(Modifier.fillMaxSize()) {
                    val typed = query.trim()
                    if (typed.isNotEmpty() && PhoneNumbers.canReply(typed)) item {
                        PickRow(name = Contacts.format(typed), detail = "Send to this number", numbers = listOf(typed)) { addTyped() }
                    }
                    items(matches, key = { it.name + it.number }) { p ->
                        PickRow(p.name, "${p.label}  ${Contacts.format(p.number)}", listOf(p.number)) {
                            if (recipients.none { PhoneNumbers.same(it.number, p.number) }) recipients = recipients + Recipient(p.number, p.name)
                            query = ""
                        }
                    }
                    if (matches.isEmpty() && typed.isEmpty() && !Contacts.allowed(ctx)) item {
                        Text("Allow Contacts access to pick people by name.", color = c.secondary, fontSize = 15.sp, modifier = Modifier.padding(20.dp))
                    }
                }
            }
        }
        Composer(
            draftKey = "new",
            initialText = route.text,
            initialAttachments = route.attachments,
            group = recipients.size > 1,
            enabled = true,
            onSend = ::send,
        )
    }
}

@Composable
private fun PickRow(name: String, detail: String, numbers: List<String>, onClick: () -> Unit) {
    val c = LocalIos.current
    Row(Modifier.fillMaxWidth().tap(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(numbers, 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, fontSize = 17.sp, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, fontSize = 13.sp, color = c.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    Box(Modifier.padding(start = 68.dp).fillMaxWidth().height(0.5.dp).background(c.separator))
}
