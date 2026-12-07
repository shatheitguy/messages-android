package com.messages.shatheitguy.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.Telephony
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Reads and writes the phone's shared message store (Telephony provider), so texts show up in backups and
 * other apps too. Compose screens watch [conversations] and [version].
 */
class Store private constructor(private val app: Context) {
    private val cr get() = app.contentResolver
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    var conversations by mutableStateOf<List<Conversation>>(emptyList())
        private set
    var loaded by mutableStateOf(false)
        private set
    /** Bumped whenever any message changes, so open conversations reload. */
    var version by mutableIntStateOf(0)
        private set
    /** Threads with at least one message we sent (iOS counts those as "known" senders). */
    var repliedThreads by mutableStateOf<Set<Long>>(emptySet())
        private set
    /** The conversation on screen right now (no notification for it while it's open). */
    @Volatile var visibleThread: Long = -1L

    private val handler = Handler(Looper.getMainLooper())
    private val reload = Runnable { refresh() }
    private var observing = false

    private val observer = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) {
            handler.removeCallbacks(reload)
            handler.postDelayed(reload, 250)
        }
    }
    private val contactsObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) { Contacts.clear(); version++ }
    }

    fun canRead() = app.checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

    fun start() {
        if (!canRead()) return
        if (!observing) {
            observing = true
            runCatching { cr.registerContentObserver(Uri.parse("content://mms-sms/"), true, observer) }
            runCatching { cr.registerContentObserver(Telephony.Sms.CONTENT_URI, true, observer) }
            runCatching { cr.registerContentObserver(Telephony.Mms.CONTENT_URI, true, observer) }
            runCatching { cr.registerContentObserver(ContactsContract.Contacts.CONTENT_URI, true, contactsObserver) }
        }
        refresh()
    }

    fun refresh() {
        if (!canRead()) return
        scope.launch {
            val list = withContext(Dispatchers.IO) { runCatching { loadConversations() }.getOrDefault(conversations) }
            val replied = withContext(Dispatchers.IO) { runCatching { loadReplied() }.getOrDefault(repliedThreads) }
            conversations = list
            repliedThreads = replied
            loaded = true
            version++
        }
    }

    // ------------------------------------------------------------------ Reading

    private fun canonicalAddresses(): Map<Long, String> {
        val m = HashMap<Long, String>()
        cr.query(Uri.parse("content://mms-sms/canonical-addresses"), arrayOf("_id", "address"), null, null, null)?.use { c ->
            while (c.moveToNext()) m[c.getLong(0)] = c.getString(1) ?: ""
        }
        return m
    }

    fun loadConversations(): List<Conversation> {
        val addr = canonicalAddresses()
        val out = ArrayList<Conversation>()
        val uri = Uri.parse("content://mms-sms/conversations?simple=true")
        val proj = arrayOf("_id", "date", "message_count", "recipient_ids", "snippet", "read", "error", "has_attachment")
        cr.query(uri, proj, null, null, "date DESC")?.use { c ->
            while (c.moveToNext()) {
                val count = c.getInt(2)
                if (count == 0) continue
                val id = c.getLong(0)
                val recips = (c.getString(3) ?: "").split(' ').mapNotNull { it.toLongOrNull()?.let(addr::get) }.filter { it.isNotBlank() }
                var snippet = c.getString(4) ?: ""
                val attach = c.getInt(7) != 0
                if (snippet.isBlank()) snippet = latestMmsSnippet(id) ?: ""
                out += Conversation(id, recips, snippet, c.getLong(1), c.getInt(5) == 0, attach, c.getInt(6) != 0, count)
            }
        }
        return out
    }

    private fun loadReplied(): Set<Long> {
        val s = HashSet<Long>()
        cr.query(Telephony.Sms.Sent.CONTENT_URI, arrayOf("thread_id"), null, null, null)?.use { c ->
            while (c.moveToNext()) s += c.getLong(0)
        }
        cr.query(Telephony.Mms.Sent.CONTENT_URI, arrayOf("thread_id"), null, null, null)?.use { c ->
            while (c.moveToNext()) s += c.getLong(0)
        }
        return s
    }

    /** Thread snippets for MMS are empty; use the newest MMS's text, or say what was attached. */
    private fun latestMmsSnippet(threadId: Long): String? {
        val id = cr.query(Telephony.Mms.CONTENT_URI, arrayOf("_id"), "thread_id=?", arrayOf("$threadId"), "date DESC LIMIT 1")
            ?.use { if (it.moveToFirst()) it.getLong(0) else null } ?: return null
        val parts = mmsParts(listOf(id))[id].orEmpty()
        val text = parts.firstOrNull { it.mime == "text/plain" }?.text
        if (!text.isNullOrBlank()) return text
        val media = parts.firstOrNull { it.mime != "application/smil" && it.mime != "text/plain" } ?: return null
        return describe(media.mime)
    }

    fun describe(mime: String) = when {
        mime.startsWith("image/gif") -> "GIF"
        mime.startsWith("image/") -> "Photo"
        mime.startsWith("video/") -> "Video"
        mime.startsWith("audio/") -> "Audio Message"
        mime.contains("vcard", true) -> "Contact"
        else -> "Attachment"
    }

    fun conversation(threadId: Long): Conversation? = conversations.firstOrNull { it.threadId == threadId }

    fun recipientsOf(threadId: Long): List<String> {
        conversation(threadId)?.let { return it.recipients }
        val addr = canonicalAddresses()
        return cr.query(Uri.parse("content://mms-sms/conversations?simple=true"), arrayOf("_id", "recipient_ids"), "_id=?", arrayOf("$threadId"), null)
            ?.use { c -> if (c.moveToFirst()) (c.getString(1) ?: "").split(' ').mapNotNull { it.toLongOrNull()?.let(addr::get) } else null }
            ?: emptyList()
    }

    fun threadIdFor(recipients: Collection<String>): Long =
        Telephony.Threads.getOrCreateThreadId(app, recipients.map { PhoneNumbers.normalize(it) }.toSet())

    private class PartRow(val id: Long, val mid: Long, val mime: String, val name: String?, val text: String?)

    private fun mmsParts(ids: List<Long>): Map<Long, List<PartRow>> {
        if (ids.isEmpty()) return emptyMap()
        val out = HashMap<Long, MutableList<PartRow>>()
        ids.chunked(400).forEach { chunk ->
            cr.query(
                Uri.parse("content://mms/part"), arrayOf("_id", "mid", "ct", "name", "cl", "text"),
                "mid IN (${chunk.joinToString(",")})", null, "seq ASC, _id ASC",
            )?.use { c ->
                while (c.moveToNext()) {
                    val r = PartRow(c.getLong(0), c.getLong(1), (c.getString(2) ?: "").lowercase(), c.getString(3) ?: c.getString(4), c.getString(5))
                    out.getOrPut(r.mid) { ArrayList() } += r
                }
            }
        }
        return out
    }

    private fun mmsSender(id: Long): String? =
        cr.query(Uri.parse("content://mms/$id/addr"), arrayOf("address"), "type=137", null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
            ?.takeIf { it != "insert-address-token" }

    /** The newest [limit] messages of a conversation, oldest first. */
    fun loadMessages(threadId: Long, limit: Int = 600): List<Message> {
        val out = ArrayList<Message>()
        val group = recipientsOf(threadId).size > 1
        val only = recipientsOf(threadId).firstOrNull() ?: ""
        cr.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf("_id", "address", "body", "date", "type", "status", "read", "sub_id"),
            "thread_id=? AND type<>3", arrayOf("$threadId"), "date DESC LIMIT $limit",
        )?.use { c ->
            while (c.moveToNext()) {
                val type = c.getInt(4)
                val st = c.getInt(5)
                val status = when (type) {
                    Telephony.Sms.MESSAGE_TYPE_INBOX -> Status.Received
                    Telephony.Sms.MESSAGE_TYPE_OUTBOX, Telephony.Sms.MESSAGE_TYPE_QUEUED -> Status.Sending
                    Telephony.Sms.MESSAGE_TYPE_FAILED -> Status.Failed
                    else -> when {
                        st == Telephony.Sms.STATUS_COMPLETE -> Status.Delivered
                        st >= Telephony.Sms.STATUS_FAILED -> Status.NotDelivered
                        else -> Status.Sent
                    }
                }
                out += Message(
                    id = c.getLong(0), mms = false, threadId = threadId, address = c.getString(1) ?: "", body = c.getString(2) ?: "",
                    date = c.getLong(3), outgoing = type != Telephony.Sms.MESSAGE_TYPE_INBOX, status = status,
                    subId = c.getInt(7), read = c.getInt(6) != 0,
                )
            }
        }
        class MmsRow(val id: Long, val date: Long, val box: Int, val read: Boolean, val sub: String?, val type: Int, val st: Int, val size: Long, val subId: Int)
        val rows = ArrayList<MmsRow>()
        cr.query(
            Telephony.Mms.CONTENT_URI,
            arrayOf("_id", "date", "msg_box", "read", "sub", "m_type", "st", "m_size", "sub_id"),
            "thread_id=? AND msg_box<>3", arrayOf("$threadId"), "date DESC LIMIT $limit",
        )?.use { c ->
            while (c.moveToNext()) rows += MmsRow(
                c.getLong(0), c.getLong(1) * 1000, c.getInt(2), c.getInt(3) != 0, c.getString(4),
                c.getInt(5), if (c.isNull(6)) 0 else c.getInt(6), c.getLong(7), c.getInt(8),
            )
        }
        val parts = mmsParts(rows.map { it.id })
        rows.forEach { r ->
            val p = parts[r.id].orEmpty()
            val text = p.filter { it.mime == "text/plain" }.mapNotNull { it.text }.joinToString("\n").trim()
            val media = p.filter { it.mime != "text/plain" && it.mime != "application/smil" }
                .map { Attachment(Uri.parse("content://mms/part/${it.id}"), it.mime, it.name) }
            val outgoing = r.box != Telephony.Mms.MESSAGE_BOX_INBOX
            val notDownloaded = r.type == 130
            val status = when {
                notDownloaded -> if (r.st == ST_DOWNLOADING) Status.Downloading else Status.NotDownloaded
                !outgoing -> Status.Received
                r.box == Telephony.Mms.MESSAGE_BOX_OUTBOX -> Status.Sending
                r.box == Telephony.Mms.MESSAGE_BOX_FAILED -> Status.Failed
                else -> Status.Sent
            }
            val sender = if (outgoing) "" else if (group) (mmsSender(r.id) ?: "") else only
            out += Message(
                id = r.id, mms = true, threadId = threadId, address = sender, body = text, date = r.date, outgoing = outgoing,
                status = status, attachments = media, subId = r.subId, subject = r.sub?.takeIf { it.isNotBlank() },
                read = r.read, pendingSize = if (notDownloaded) r.size else 0,
            )
        }
        out.sortWith(compareBy<Message> { it.date }.thenBy { it.id })
        return if (out.size > limit) out.takeLast(limit) else out
    }

    /** Unread incoming messages of a thread, oldest first (for notifications). */
    fun unread(threadId: Long, max: Int = 8): List<Message> =
        loadMessages(threadId, 60).filter { !it.outgoing && !it.read }.takeLast(max)

    /** Every message containing [query], newest first. */
    fun search(query: String, limit: Int = 200): List<Message> {
        if (query.isBlank()) return emptyList()
        val out = ArrayList<Message>()
        val like = "%" + query.replace("%", "\\%").replace("_", "\\_") + "%"
        cr.query(
            Telephony.Sms.CONTENT_URI, arrayOf("_id", "thread_id", "address", "body", "date", "type"),
            "body LIKE ? ESCAPE '\\' AND type<>3", arrayOf(like), "date DESC LIMIT $limit",
        )?.use { c ->
            while (c.moveToNext()) out += Message(
                c.getLong(0), false, c.getLong(1), c.getString(2) ?: "", c.getString(3) ?: "", c.getLong(4),
                c.getInt(5) != 1, Status.Received,
            )
        }
        cr.query(
            Uri.parse("content://mms/part"), arrayOf("mid", "text"), "ct='text/plain' AND text LIKE ? ESCAPE '\\'", arrayOf(like), "_id DESC LIMIT $limit",
        )?.use { c ->
            val hits = ArrayList<Pair<Long, String>>()
            while (c.moveToNext()) hits += c.getLong(0) to (c.getString(1) ?: "")
            hits.forEach { (mid, text) ->
                cr.query(Uri.parse("content://mms/$mid"), arrayOf("thread_id", "date", "msg_box"), null, null, null)?.use { m ->
                    if (m.moveToFirst()) out += Message(mid, true, m.getLong(0), "", text, m.getLong(1) * 1000, m.getInt(2) != 1, Status.Received)
                }
            }
        }
        return out.sortedByDescending { it.date }.take(limit)
    }

    // ------------------------------------------------------------------ Writing

    fun markRead(threadId: Long) {
        val v = ContentValues().apply { put("read", 1); put("seen", 1) }
        runCatching { cr.update(Telephony.Sms.CONTENT_URI, v, "thread_id=? AND (read=0 OR seen=0)", arrayOf("$threadId")) }
        runCatching { cr.update(Telephony.Mms.CONTENT_URI, v, "thread_id=? AND (read=0 OR seen=0)", arrayOf("$threadId")) }
    }

    fun markUnread(threadId: Long) {
        val id = cr.query(Telephony.Sms.CONTENT_URI, arrayOf("_id"), "thread_id=? AND type=1", arrayOf("$threadId"), "date DESC LIMIT 1")
            ?.use { if (it.moveToFirst()) it.getLong(0) else null }
        if (id != null) runCatching { cr.update(Uri.parse("content://sms/$id"), ContentValues().apply { put("read", 0) }, null, null) }
        else {
            val mid = cr.query(Telephony.Mms.CONTENT_URI, arrayOf("_id"), "thread_id=? AND msg_box=1", arrayOf("$threadId"), "date DESC LIMIT 1")
                ?.use { if (it.moveToFirst()) it.getLong(0) else null } ?: return
            runCatching { cr.update(Uri.parse("content://mms/$mid"), ContentValues().apply { put("read", 0) }, null, null) }
        }
    }

    fun deleteThreads(ids: Collection<Long>) {
        ids.forEach { id -> runCatching { cr.delete(Uri.parse("content://mms-sms/conversations/$id"), null, null) } }
    }

    fun deleteMessages(msgs: Collection<Message>) {
        msgs.forEach { m -> runCatching { cr.delete(m.uri, null, null) } }
    }

    fun insertIncomingSms(address: String, body: String, sentAt: Long, subId: Int, serviceCenter: String?): Uri? {
        val v = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address)
            put(Telephony.Sms.BODY, body)
            put(Telephony.Sms.DATE, System.currentTimeMillis())
            put(Telephony.Sms.DATE_SENT, sentAt)
            put(Telephony.Sms.READ, 0)
            put(Telephony.Sms.SEEN, 0)
            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX)
            put(Telephony.Sms.SUBSCRIPTION_ID, subId)
            serviceCenter?.let { put(Telephony.Sms.SERVICE_CENTER, it) }
        }
        return runCatching { cr.insert(Telephony.Sms.Inbox.CONTENT_URI, v) }.getOrNull()
    }

    fun insertOutgoingSms(address: String, body: String, subId: Int, threadId: Long, deliveryReport: Boolean): Uri? {
        val v = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address)
            put(Telephony.Sms.BODY, body)
            put(Telephony.Sms.DATE, System.currentTimeMillis())
            put(Telephony.Sms.READ, 1)
            put(Telephony.Sms.SEEN, 1)
            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_OUTBOX)
            put(Telephony.Sms.SUBSCRIPTION_ID, subId)
            put(Telephony.Sms.STATUS, if (deliveryReport) Telephony.Sms.STATUS_PENDING else Telephony.Sms.STATUS_NONE)
            if (threadId > 0) put(Telephony.Sms.THREAD_ID, threadId)
        }
        return runCatching { cr.insert(Telephony.Sms.Outbox.CONTENT_URI, v) }.getOrNull()
    }

    fun setSmsType(uri: Uri, type: Int, errorCode: Int = 0) {
        val v = ContentValues().apply {
            put(Telephony.Sms.TYPE, type)
            if (type == Telephony.Sms.MESSAGE_TYPE_FAILED) put(Telephony.Sms.ERROR_CODE, errorCode)
        }
        runCatching { cr.update(uri, v, null, null) }
    }

    fun setSmsStatus(uri: Uri, status: Int) {
        runCatching { cr.update(uri, ContentValues().apply { put(Telephony.Sms.STATUS, status) }, null, null) }
    }

    fun smsRow(uri: Uri): Triple<String, String, Int>? =
        cr.query(uri, arrayOf("address", "body", "sub_id"), null, null, null)?.use { c ->
            if (c.moveToFirst()) Triple(c.getString(0) ?: "", c.getString(1) ?: "", c.getInt(2)) else null
        }

    /**
     * Saves an MMS (sent, received or waiting to download) in the shared store, with its parts and addresses,
     * the same way Android's own messaging app lays it out.
     */
    fun insertMms(
        box: Int,
        threadId: Long,
        pdu: MmsPdu.Pdu,
        subId: Int,
        from: String?,
        to: List<String>,
        read: Boolean,
        messageType: Int,
        downloadState: Int? = null,
    ): Uri? {
        val now = System.currentTimeMillis() / 1000
        val v = ContentValues().apply {
            put("thread_id", threadId)
            put("date", now)
            put("date_sent", if (pdu.date > 0) pdu.date else now)
            put("msg_box", box)
            put("read", if (read) 1 else 0)
            put("seen", if (read) 1 else 0)
            put("m_type", messageType)
            put("v", pdu.version)
            pdu.subject?.let { put("sub", it); put("sub_cs", MmsPdu.CHARSET_UTF8) }
            pdu.transactionId?.let { put("tr_id", it) }
            pdu.messageId?.let { put("m_id", it) }
            pdu.contentLocation?.let { put("ct_l", it) }
            pdu.contentType?.let { put("ct_t", it) }
            if (pdu.messageSize > 0) put("m_size", pdu.messageSize)
            if (pdu.expiry > 0) put("exp", if (pdu.expiryRelative) now + pdu.expiry else pdu.expiry)
            put("m_cls", "personal")
            put("pri", 129)
            put("d_rpt", 129)
            put("rr", 129)
            put("sub_id", subId)
            put("text_only", if (pdu.media.isEmpty()) 1 else 0)
            downloadState?.let { put("st", it) }
        }
        val base = when (box) {
            Telephony.Mms.MESSAGE_BOX_INBOX -> Telephony.Mms.Inbox.CONTENT_URI
            Telephony.Mms.MESSAGE_BOX_OUTBOX -> Telephony.Mms.Outbox.CONTENT_URI
            Telephony.Mms.MESSAGE_BOX_SENT -> Telephony.Mms.Sent.CONTENT_URI
            else -> Telephony.Mms.CONTENT_URI
        }
        val uri = runCatching { cr.insert(base, v) }.getOrNull() ?: return null
        val id = uri.lastPathSegment ?: return uri
        pdu.parts.forEachIndexed { i, p ->
            val pv = ContentValues().apply {
                put("mid", id.toLong())
                put("seq", if (p.isSmil) -1 else i)
                put("ct", p.contentType)
                p.name?.let { put("name", it); put("fn", it) }
                p.contentLocation?.let { put("cl", it) }
                p.contentId?.let { put("cid", it) }
                p.charset?.let { put("chset", it) }
                if (p.isText || p.isSmil) put("text", p.text())
            }
            val partUri = runCatching { cr.insert(Uri.parse("content://mms/$id/part"), pv) }.getOrNull()
            if (partUri != null && !p.isText && !p.isSmil) {
                runCatching { cr.openOutputStream(partUri)?.use { it.write(p.data) } }
            }
        }
        fun addr(a: String, type: Int) = runCatching {
            cr.insert(Uri.parse("content://mms/$id/addr"), ContentValues().apply {
                put("address", a); put("type", type); put("charset", MmsPdu.CHARSET_UTF8)
            })
        }
        addr(from ?: "insert-address-token", 137)
        to.forEach { addr(it, 151) }
        return uri
    }

    fun setMmsBox(uri: Uri, box: Int, messageId: String? = null) {
        val v = ContentValues().apply { put("msg_box", box); messageId?.let { put("m_id", it) } }
        runCatching { cr.update(uri, v, null, null) }
    }

    fun setMmsDownloadState(uri: Uri, st: Int) {
        runCatching { cr.update(uri, ContentValues().apply { put("st", st) }, null, null) }
    }

    /** A not-yet-downloaded MMS: where to fetch it from and which thread it belongs to. */
    fun pendingMms(uri: Uri): Triple<String, Long, Int>? =
        cr.query(uri, arrayOf("ct_l", "thread_id", "sub_id"), null, null, null)?.use { c ->
            if (c.moveToFirst() && c.getString(0) != null) Triple(c.getString(0), c.getLong(1), c.getInt(2)) else null
        }

    /** The bytes of an MMS part or any other content uri. */
    fun read(uri: Uri): ByteArray? = runCatching { cr.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()

    fun threadOf(uri: Uri): Long =
        cr.query(uri, arrayOf("thread_id"), null, null, null)?.use { if (it.moveToFirst()) it.getLong(0) else -1L } ?: -1L

    companion object {
        const val ST_DOWNLOADING = 0x81
        const val ST_FAILED = 0x82

        @SuppressLint("StaticFieldLeak")
        @Volatile private var inst: Store? = null
        fun get(ctx: Context): Store = inst ?: synchronized(this) { inst ?: Store(ctx.applicationContext).also { inst = it } }
    }
}

private fun Cursor.str(i: Int): String = getString(i) ?: ""
