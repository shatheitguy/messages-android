package com.messages.shatheitguy.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.messages.shatheitguy.data.Attachment
import com.messages.shatheitguy.data.Prefs
import com.messages.shatheitguy.data.Sims
import com.messages.shatheitguy.data.SmsParts
import com.messages.shatheitguy.sms.Sender
import java.io.File

private val QuickEmoji = listOf("😂", "❤️", "👍", "😊", "😍", "🙏", "😭", "🔥", "🎉", "😮", "😅", "👏", "🥰", "😢", "😁", "🤔", "👀", "✨", "💯", "🙌")

/** Remembers unsent text per conversation for as long as the app is open (and across restarts). */
object Drafts {
    private fun p(ctx: android.content.Context) = ctx.getSharedPreferences("drafts", android.content.Context.MODE_PRIVATE)
    fun get(ctx: android.content.Context, key: String) = p(ctx).getString(key, "") ?: ""
    fun put(ctx: android.content.Context, key: String, text: String) {
        if (text.isBlank()) p(ctx).edit().remove(key).apply() else p(ctx).edit().putString(key, text).apply()
    }
}

/**
 * The message box: attach button, text field with emoji and SIM switch, attachment previews,
 * the SMS part counter and the send button.
 */
@Composable
fun Composer(
    draftKey: String,
    initialText: String,
    initialAttachments: List<Attachment>,
    group: Boolean,
    enabled: Boolean,
    disabledReason: String? = null,
    onSend: (text: String, attachments: List<Attachment>, subId: Int) -> Unit,
) {
    val c = LocalIos.current
    val ctx = LocalContext.current
    val prefs = Prefs.get(ctx)
    val accent = systemAccent()
    var value by remember(draftKey) {
        val t = initialText.ifEmpty { Drafts.get(ctx, draftKey) }
        mutableStateOf(TextFieldValue(t, TextRange(t.length)))
    }
    var attachments by remember(draftKey) { mutableStateOf(initialAttachments) }
    var emoji by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val sims = remember { Sims.active(ctx) }
    var sub by remember { mutableIntStateOf(Sims.sendSub(ctx)) }
    LaunchedEffect(value.text) { Drafts.put(ctx, draftKey, value.text) }

    fun add(uris: List<Uri>) {
        attachments = attachments + uris.map { u -> Attachment(u, Sender.mimeOf(ctx, u), Sender.nameOf(ctx, u), Sender.sizeOf(ctx, u)) }
    }
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { add(it) }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { add(it) }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) cameraUri?.let { add(listOf(it)) } }

    val canSend = enabled && (value.text.isNotBlank() || attachments.isNotEmpty())
    fun send() {
        if (!canSend) return
        onSend(value.text.trim(), attachments, sub)
        value = TextFieldValue("")
        attachments = emptyList()
        Drafts.put(ctx, draftKey, "")
    }

    Column(Modifier.fillMaxWidth().background(c.bg.copy(alpha = 0.96f)).navigationBarsPadding().imePadding()) {
        AnimatedVisibility(emoji) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 6.dp)) {
                QuickEmoji.forEach { e ->
                    Text(
                        e, fontSize = 28.sp,
                        modifier = Modifier.clip(CircleShape).tap {
                            val t = value.text
                            val s = value.selection.start.coerceIn(0, t.length)
                            val n = t.substring(0, s) + e + t.substring(value.selection.end.coerceIn(s, t.length))
                            value = TextFieldValue(n, TextRange(s + e.length))
                        }.padding(6.dp),
                    )
                }
            }
        }
        if (!enabled && disabledReason != null) {
            Text(disabledReason, color = c.secondary, fontSize = 13.sp, modifier = Modifier.fillMaxWidth().padding(16.dp))
            return@Column
        }
        Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
            Box {
                Box(
                    Modifier.size(38.dp).clip(CircleShape).background(if (c.dark) Color(0xFF2C2C2E) else Color(0xFFE9E9EC)).tap { menu = true },
                    contentAlignment = Alignment.Center,
                ) { Icon(IosIcons.Plus, null, tint = c.secondary, modifier = Modifier.size(22.dp)) }
                IosPopupMenu(
                    menu, { menu = false },
                    listOf(
                        PopupItem("Camera", IosIcons.Camera) {
                            val dir = File(ctx.cacheDir, "camera").apply { mkdirs() }
                            val f = File(dir, "IMG_${System.currentTimeMillis()}.jpg")
                            val u = FileProvider.getUriForFile(ctx, Sender.AUTHORITY, f)
                            cameraUri = u
                            runCatching { camera.launch(u) }
                        },
                        PopupItem("Photos", IosIcons.Photo) {
                            photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                        },
                        PopupItem("Files", IosIcons.Paperclip) { files.launch(arrayOf("*/*")) },
                    ),
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).border(1.dp, if (c.dark) Color(0xFF3A3A3C) else Color(0xFFD1D1D6), RoundedCornerShape(20.dp)),
            ) {
                if (attachments.isNotEmpty()) {
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = 8.dp, end = 8.dp, top = 8.dp)) {
                        attachments.forEach { a ->
                            Box(Modifier.padding(end = 6.dp)) {
                                if (a.isImage || a.isVideo) {
                                    val img = rememberImage(a, 300)
                                    Box(Modifier.size(width = 84.dp, height = 104.dp).clip(RoundedCornerShape(12.dp)).background(c.placeholder)) {
                                        img?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                                        if (a.isVideo) Icon(IosIcons.Play, null, tint = Color.White, modifier = Modifier.align(Alignment.Center).size(24.dp))
                                    }
                                } else {
                                    Column(
                                        Modifier.size(width = 104.dp, height = 104.dp).clip(RoundedCornerShape(12.dp)).background(c.placeholder).padding(8.dp),
                                        verticalArrangement = Arrangement.Center,
                                    ) {
                                        Icon(IosIcons.Doc, null, tint = accent, modifier = Modifier.size(26.dp))
                                        Spacer(Modifier.height(4.dp))
                                        Text(a.name ?: "File", fontSize = 12.sp, color = c.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        if (a.size > 0) Text(Fmt.size(a.size), fontSize = 11.sp, color = c.secondary)
                                    }
                                }
                                Box(
                                    Modifier.align(Alignment.TopEnd).padding(4.dp).size(22.dp).clip(CircleShape).background(Color(0xCC000000))
                                        .tap { attachments = attachments - a },
                                    contentAlignment = Alignment.Center,
                                ) { Icon(IosIcons.Close, null, tint = Color.White, modifier = Modifier.size(12.dp)) }
                            }
                        }
                    }
                }
                Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.heightIn(min = 38.dp)) {
                    if (sims.size > 1) {
                        val i = sims.indexOfFirst { it.subId == sub }.coerceAtLeast(0)
                        Box(
                            Modifier.padding(start = 6.dp, bottom = 7.dp).height(24.dp).clip(RoundedCornerShape(6.dp))
                                .background(Color(sims[i].color).copy(alpha = 0.18f))
                                .tap { sub = sims[(i + 1) % sims.size].subId; prefs.preferredSub = sub }
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text("SIM ${sims[i].slot + 1}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = c.label) }
                    }
                    Box(Modifier.weight(1f).padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)) {
                        if (value.text.isEmpty()) {
                            Text(
                                if (attachments.isNotEmpty() || group) "Text Message · MMS" else "Text Message · SMS",
                                color = c.secondary, fontSize = 17.sp, maxLines = 1,
                            )
                        }
                        BasicTextField(
                            value, { value = it },
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 17.sp, color = c.label, lineHeight = 22.sp),
                            cursorBrush = SolidColor(accent),
                            maxLines = 6,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Sentences,
                                imeAction = if (prefs.sendOnEnter) ImeAction.Send else ImeAction.Default,
                            ),
                            keyboardActions = KeyboardActions(onSend = { send() }),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Box(Modifier.padding(bottom = 7.dp, end = 4.dp).size(26.dp).tap { emoji = !emoji }, contentAlignment = Alignment.Center) {
                        Icon(IosIcons.Smile, null, tint = if (emoji) accent else c.secondary, modifier = Modifier.size(22.dp))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(end = 4.dp, bottom = 4.dp)) {
                        val label = if (prefs.charCount && attachments.isEmpty() && !group) SmsParts.label(value.text) else null
                        if (label != null) Text(label, fontSize = 11.sp, color = c.secondary, modifier = Modifier.padding(bottom = 2.dp))
                        Box(
                            Modifier.size(30.dp).clip(CircleShape).background(if (canSend) accent else c.tertiary).tap(enabled = canSend) { send() },
                            contentAlignment = Alignment.Center,
                        ) { Icon(IosIcons.ArrowUp, null, tint = Color.White, modifier = Modifier.size(18.dp)) }
                    }
                }
            }
        }
    }
}
