package com.messages.shatheitguy.ui

import android.content.Intent
import android.net.Uri
import android.util.Patterns
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.messages.shatheitguy.data.Attachment
import com.messages.shatheitguy.data.Message
import com.messages.shatheitguy.data.Status

/**
 * The iOS bubble: a rounded rectangle with a little curled tail at the bottom corner on the last bubble of a run.
 * [tailRoom] is the space reserved on the tail side.
 */
class BubbleShape(private val outgoing: Boolean, private val tail: Boolean, private val radius: Float, private val tailRoom: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width
        val h = size.height
        val r = minOf(radius, h / 2f)
        // The body stays the same width whether or not there's a tail, so bubbles line up.
        val left = if (outgoing) 0f else tailRoom
        val right = if (outgoing) w - tailRoom else w
        val body = Path().apply { addRoundRect(RoundRect(left, 0f, right, h, CornerRadius(r, r))) }
        if (!tail) return Outline.Generic(body)
        val t = Path().apply {
            if (outgoing) {
                val x = right
                moveTo(x - r, h - r * 1.1f)
                lineTo(x, h - r * 1.1f)
                cubicTo(x, h - r * 0.45f, x + tailRoom * 0.35f, h - 1.5f, x + tailRoom, h)
                cubicTo(x + tailRoom * 0.2f, h + 0.5f, x - tailRoom * 0.5f, h - 1.2f, x - r * 0.9f, h - 3.5f)
                close()
            } else {
                val x = left
                moveTo(x + r, h - r * 1.1f)
                lineTo(x, h - r * 1.1f)
                cubicTo(x, h - r * 0.45f, x - tailRoom * 0.35f, h - 1.5f, x - tailRoom, h)
                cubicTo(x - tailRoom * 0.2f, h + 0.5f, x + tailRoom * 0.5f, h - 1.2f, x + r * 0.9f, h - 3.5f)
                close()
            }
        }
        return Outline.Generic(Path.combine(PathOperation.Union, body, t))
    }
}

/** Links, phone numbers and emails become tappable; the rest stays plain text. */
fun linkify(text: String, color: Color): AnnotatedString {
    data class Hit(val start: Int, val end: Int, val target: String)
    val hits = ArrayList<Hit>()
    fun scan(p: java.util.regex.Pattern, toTarget: (String) -> String?) {
        val m = p.matcher(text)
        while (m.find()) {
            val s = m.start(); val e = m.end()
            if (hits.any { s < it.end && e > it.start }) continue
            val raw = text.substring(s, e)
            toTarget(raw)?.let { hits += Hit(s, e, it) }
        }
    }
    scan(Patterns.EMAIL_ADDRESS) { "mailto:$it" }
    scan(Patterns.WEB_URL) { u ->
        if (!u.contains('.') || u.endsWith('.')) null
        else if (u.startsWith("http://", true) || u.startsWith("https://", true)) u else "https://$u"
    }
    scan(Patterns.PHONE) { p -> if (p.count { it.isDigit() } >= 6) "tel:" + p.filter { it.isDigit() || it == '+' } else null }
    if (hits.isEmpty()) return AnnotatedString(text)
    hits.sortBy { it.start }
    val style = TextLinkStyles(SpanStyle(color = color, textDecoration = TextDecoration.Underline))
    return buildAnnotatedString {
        var i = 0
        hits.forEach { h ->
            append(text.substring(i, h.start))
            pushLink(LinkAnnotation.Url(h.target, style))
            append(text.substring(h.start, h.end))
            pop()
            i = h.end
        }
        append(text.substring(i))
    }
}

private val Emoji = Regex("^(\\p{So}|\\p{Sk}|\\p{Cs}|\\u200D|\\uFE0F|\\u20E3|[\\u2600-\\u27BF]|\\s)+$")

/** Short messages made only of emoji are shown big, without a bubble, like iOS. */
fun bigEmoji(text: String): Boolean {
    val t = text.trim()
    if (t.isEmpty() || t.length > 12 || !Emoji.matches(t)) return false
    return t.codePoints().filter { !Character.isWhitespace(it) && it != 0xFE0F && it != 0x200D }.count() in 1..3
}

@Composable
fun MessageBubble(
    m: Message,
    tail: Boolean,
    selectMode: Boolean,
    highlighted: Boolean,
    onLongPress: () -> Unit,
    onTap: () -> Unit,
    onOpen: (Attachment) -> Unit,
    onDownload: () -> Unit,
    menu: @Composable () -> Unit,
) {
    val c = LocalIos.current
    val accent = systemAccent()
    val out = m.outgoing
    val bg = if (out) accent else if (c.dark) Color(0xFF262628) else Color(0xFFE9E9EB)
    val fg = if (out) Color.White else c.label
    val tailRoom = 6.dp
    val density = androidx.compose.ui.platform.LocalDensity.current
    val shape = remember(out, tail, density) { with(density) { BubbleShape(out, tail, 18.dp.toPx(), tailRoom.toPx()) } }
    val maxW = (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp * 0.74f).dp

    Column(horizontalAlignment = if (out) Alignment.End else Alignment.Start) {
        // Media first, then the text bubble, like iOS.
        m.attachments.forEach { a ->
            Box(Modifier.padding(bottom = 3.dp, start = if (out) 0.dp else tailRoom, end = if (out) tailRoom else 0.dp)) {
                AttachmentView(a, out, maxW, onLongPress = onLongPress, onTap = { if (selectMode) onTap() else onOpen(a) })
            }
        }
        if (m.status == Status.NotDownloaded || m.status == Status.Downloading) {
            Box(Modifier.padding(start = tailRoom)) {
                Row(
                    Modifier.clip(shape).background(bg).combinedTap({ if (m.status == Status.NotDownloaded) onDownload() else onTap() }, onLongPress)
                        .padding(start = 14.dp + tailRoom, end = 14.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (m.status == Status.Downloading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = c.secondary)
                    else Icon(IosIcons.Download, null, tint = accent, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("Picture Message", color = fg, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        Text(
                            (if (m.pendingSize > 0) Fmt.size(m.pendingSize) + " · " else "") + if (m.status == Status.Downloading) "Downloading…" else "Tap to Download",
                            color = c.secondary, fontSize = 13.sp,
                        )
                    }
                }
            }
        }
        val text = listOfNotNull(m.subject?.let { "$it" }, m.body.takeIf { it.isNotBlank() }).joinToString("\n")
        if (text.isNotEmpty()) {
            if (m.attachments.isEmpty() && m.subject == null && bigEmoji(text)) {
                Text(
                    text.trim(), fontSize = 46.sp, lineHeight = 54.sp,
                    modifier = Modifier.padding(horizontal = tailRoom + 2.dp).combinedTap(onTap, onLongPress),
                )
            } else {
                Box(
                    Modifier.widthIn(max = maxW)
                        .clip(shape).background(if (highlighted) bg.copy(alpha = 0.7f) else bg)
                        .then(if (highlighted) Modifier.border(2.dp, Color(0xFFFFCC00), shape) else Modifier)
                        .combinedTap(onTap, onLongPress)
                        .padding(
                            start = if (out) 12.dp else 12.dp + tailRoom, end = if (out) 12.dp + tailRoom else 12.dp,
                            top = 7.dp, bottom = 7.dp,
                        ),
                ) {
                    val linkColor = if (out) Color.White else accent
                    val annotated = remember(text, linkColor) { linkify(text, linkColor) }
                    Text(
                        buildAnnotatedString {
                            m.subject?.let { s -> pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold)); append(s); pop(); if (m.body.isNotBlank()) append("\n") }
                            if (m.subject == null) append(annotated) else append(linkify(m.body, linkColor))
                        },
                        color = fg, fontSize = 17.sp, lineHeight = 22.sp,
                    )
                }
            }
        }
        menu()
    }
}

@Composable
private fun AttachmentView(a: Attachment, out: Boolean, maxW: androidx.compose.ui.unit.Dp, onLongPress: () -> Unit, onTap: () -> Unit) {
    val c = LocalIos.current
    if (a.isImage || a.isVideo) {
        val img = rememberImage(a, 900)
        val shape = RoundedCornerShape(18.dp)
        val w = minOf(maxW, 250.dp)
        val ratio = img?.let { (it.width.toFloat() / it.height).coerceIn(0.5f, 2.2f) } ?: 1.3f
        Box(
            Modifier.width(w).aspectRatio(ratio).clip(shape).background(c.placeholder).combinedTap(onTap, onLongPress),
            contentAlignment = Alignment.Center,
        ) {
            if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            if (a.isVideo) {
                Box(Modifier.size(46.dp).clip(CircleShape).background(Color(0x88000000)), contentAlignment = Alignment.Center) {
                    Icon(IosIcons.Play, null, tint = Color.White, modifier = Modifier.size(22.dp))
                }
            }
        }
        return
    }
    // Files, audio and contact cards.
    Row(
        Modifier.widthIn(min = 180.dp, max = minOf(maxW, 280.dp)).clip(RoundedCornerShape(16.dp))
            .background(if (c.dark) Color(0xFF262628) else Color(0xFFE9E9EB)).combinedTap(onTap, onLongPress).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(9.dp)).background(systemAccent()), contentAlignment = Alignment.Center) {
            Icon(
                when { a.isAudio -> IosIcons.Mic; a.isContact -> IosIcons.Contact; else -> IosIcons.Doc },
                null, tint = Color.White, modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                a.name ?: when { a.isAudio -> "Audio Message"; a.isContact -> "Contact"; else -> "Attachment" },
                color = c.label, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Text(a.mime.substringAfter('/').uppercase().take(12), color = c.secondary, fontSize = 12.sp)
        }
    }
}

/** "Delivered", "Sent", "Sending…" or a red "Not Delivered" under a sent message. */
@Composable
fun StatusLine(m: Message, onRetry: () -> Unit) {
    val c = LocalIos.current
    val (text, color) = when (m.status) {
        Status.Sending -> "Sending…" to c.secondary
        Status.Sent -> "Sent" to c.secondary
        Status.Delivered -> "Delivered" to c.secondary
        Status.NotDelivered -> "Not Delivered" to c.red
        Status.Failed -> "Not Delivered · Tap to Try Again" to c.red
        else -> return
    }
    Text(
        text, fontSize = 12.sp, color = color, fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(end = 8.dp, top = 2.dp).tap(enabled = m.status == Status.Failed || m.status == Status.NotDelivered) { onRetry() },
    )
}

/** Opens tel:, mailto: and web links from bubbles. */
fun openLink(ctx: android.content.Context, url: String) {
    val i = if (url.startsWith("tel:")) Intent(Intent.ACTION_DIAL, Uri.parse(url)) else Intent(Intent.ACTION_VIEW, Uri.parse(url))
    runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
