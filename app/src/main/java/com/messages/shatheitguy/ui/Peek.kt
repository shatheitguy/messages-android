package com.messages.shatheitguy.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.messages.shatheitguy.data.Conversation
import com.messages.shatheitguy.data.Message
import com.messages.shatheitguy.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Long-press on a conversation, like iOS Messages: the screen dims, a preview of the latest messages pops up
 * as a large card (tap it to open the conversation), and the actions sit in a glass menu underneath.
 */
@Composable
fun ConversationPeek(cv: Conversation, menu: List<PopupItem>, onOpen: () -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val c = LocalIos.current
    val haptics = LocalHapticFeedback.current
    val screenH = LocalConfiguration.current.screenHeightDp.dp
    val msgs by produceState<List<Message>?>(null, cv.threadId) {
        value = withContext(Dispatchers.IO) { runCatching { Store.get(ctx).loadMessages(cv.threadId, 40) }.getOrDefault(emptyList()) }
    }
    val pop = remember { Animatable(0.92f) }
    LaunchedEffect(Unit) {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        pop.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 500f))
    }
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)).tap(onClick = onDismiss)) {
            Column(
                Modifier.fillMaxWidth().statusBarsPadding().navigationBarsPadding().padding(start = 14.dp, end = 14.dp, top = 74.dp),
            ) {
                // The preview card: tap to open the conversation.
                Box(
                    Modifier.fillMaxWidth().height(screenH * 0.56f).scale(pop.value)
                        .shadow(24.dp, RoundedCornerShape(30.dp), clip = false).clip(RoundedCornerShape(30.dp))
                        .background(if (c.dark) Color(0xFF1C1C1E) else Color.White)
                        .tap { onDismiss(); onOpen() },
                ) { PeekMessages(cv, msgs) }
                Spacer(Modifier.height(12.dp))
                PeekMenu(menu, onDismiss)
            }
        }
    }
}

@Composable
private fun PeekMessages(cv: Conversation, msgs: List<Message>?) {
    val c = LocalIos.current
    val list = msgs ?: return
    val scroll = rememberScrollState()
    // Show the newest messages: scroll to the end once they're laid out.
    LaunchedEffect(list.size, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 12.dp, vertical = 12.dp)) {
        val group = cv.recipients.size > 1
        Text(
            (if (group || list.any { it.mms }) "Text Message · MMS" else "Text Message · SMS") +
                (list.lastOrNull()?.let { "\n" + Fmt.header(it.date) } ?: ""),
            fontSize = 12.sp, color = c.secondary, textAlign = TextAlign.Center, lineHeight = 15.sp,
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
        )
        if (list.isEmpty()) {
            Text("No Messages", fontSize = 15.sp, color = c.secondary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 30.dp))
        }
        list.forEachIndexed { i, m ->
            val tail = list.getOrNull(i + 1)?.outgoing != m.outgoing
            PeekBubble(m, tail)
            Spacer(Modifier.height(if (tail) 8.dp else 2.dp))
        }
    }
}

@Composable
private fun PeekBubble(m: Message, tail: Boolean) {
    val c = LocalIos.current
    val accent = systemAccent()
    val text = m.body.ifBlank {
        when {
            m.attachments.any { it.isImage } -> "Photo"
            m.attachments.any { it.isVideo } -> "Video"
            m.attachments.isNotEmpty() -> "Attachment"
            else -> ""
        }
    }
    if (text.isBlank()) return
    val shape = RoundedCornerShape(
        topStart = 18.dp, topEnd = 18.dp,
        bottomStart = if (!m.outgoing && tail) 4.dp else 18.dp,
        bottomEnd = if (m.outgoing && tail) 4.dp else 18.dp,
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.outgoing) Arrangement.End else Arrangement.Start) {
        Text(
            text, fontSize = 16.sp, lineHeight = 21.sp,
            color = if (m.outgoing) Color.White else c.label,
            modifier = Modifier.fillMaxWidth(0.78f).wrapContentWidth(if (m.outgoing) Alignment.End else Alignment.Start)
                .clip(shape).background(if (m.outgoing) accent else if (c.dark) Color(0xFF333336) else Color(0xFFE9E9EB))
                .padding(horizontal = 14.dp, vertical = 9.dp),
        )
    }
}

@Composable
private fun PeekMenu(items: List<PopupItem>, onDismiss: () -> Unit) {
    val c = LocalIos.current
    val (bg, border, fg) = glass()
    Column(
        Modifier.width(250.dp).shadow(18.dp, RoundedCornerShape(26.dp), clip = false).clip(RoundedCornerShape(26.dp))
            .background(bg).border(0.5.dp, border, RoundedCornerShape(26.dp)).padding(vertical = 8.dp),
    ) {
        items.forEach { item ->
            val col = if (item.destructive) c.red else fg
            Row(
                Modifier.fillMaxWidth().tap { onDismiss(); item.run() }.padding(horizontal = 20.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                item.icon?.let { Icon(it, null, tint = col, modifier = Modifier.size(22.dp)) }
                Spacer(Modifier.width(16.dp))
                Text(item.label, fontSize = 17.sp, color = col, fontWeight = FontWeight.Normal)
            }
        }
    }
}
