package com.messages.shatheitguy.sms

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.OpenableColumns
import android.provider.Telephony
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.messages.shatheitguy.data.Attachment
import com.messages.shatheitguy.data.Message
import com.messages.shatheitguy.data.MmsPdu
import com.messages.shatheitguy.data.Prefs
import com.messages.shatheitguy.data.Sims
import com.messages.shatheitguy.data.Store
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/** Sends texts (SMS, split into parts as needed) and MMS (photos, videos, files and group messages). */
object Sender {
    const val ACTION_SMS_SENT = "com.messages.shatheitguy.SMS_SENT"
    const val ACTION_SMS_DELIVERED = "com.messages.shatheitguy.SMS_DELIVERED"
    const val ACTION_MMS_SENT = "com.messages.shatheitguy.MMS_SENT"
    const val ACTION_MMS_DOWNLOADED = "com.messages.shatheitguy.MMS_DOWNLOADED"
    const val EXTRA_PARTS = "parts"
    const val EXTRA_FILE = "file"
    const val EXTRA_TX = "tx"
    const val AUTHORITY = "com.messages.shatheitguy.provider"

    private val requestCodes = AtomicInteger((System.currentTimeMillis() % 100_000).toInt())
    private fun rc() = requestCodes.incrementAndGet()

    class SendException(msg: String) : Exception(msg)

    /**
     * Sends [text] and [attachments] to [recipients]. One person and no attachments → SMS. Attachments, a subject,
     * or several people (with group messaging on) → one MMS. Must be called off the main thread.
     */
    fun send(ctx: Context, recipients: List<String>, text: String, attachments: List<Attachment> = emptyList(), subId: Int = Sims.sendSub(ctx)) {
        val prefs = Prefs.get(ctx)
        if (recipients.isEmpty()) throw SendException("Add someone to send to.")
        val group = recipients.size > 1
        when {
            attachments.isNotEmpty() || (group && prefs.groupMms) -> sendMms(ctx, recipients, text, attachments, subId)
            group -> recipients.forEach { sendSms(ctx, it, text, subId) }
            else -> sendSms(ctx, recipients.first(), text, subId)
        }
    }

    fun sendSms(ctx: Context, address: String, text: String, subId: Int, threadId: Long = -1) {
        if (text.isBlank()) return
        val store = Store.get(ctx)
        val report = Prefs.get(ctx).deliveryReports
        val uri = store.insertOutgoingSms(address, text, subId, threadId, report)
        val sms = Sims.smsManager(ctx, subId)
        val parts = sms.divideMessage(text)
        val sent = ArrayList(parts.map { pending(ctx, Intent(ACTION_SMS_SENT).setData(uri).putExtra(EXTRA_PARTS, parts.size)) })
        // Only the last part asks for a delivery report: the message counts as delivered once all of it arrived.
        val last = if (report) pending(ctx, Intent(ACTION_SMS_DELIVERED).setData(uri)) else null
        try {
            if (parts.size == 1) sms.sendTextMessage(address, null, text, sent[0], last)
            else {
                @Suppress("UNCHECKED_CAST")
                val delivered = if (last == null) null else ArrayList(parts.indices.map { if (it == parts.lastIndex) last else null }) as ArrayList<PendingIntent>
                sms.sendMultipartTextMessage(address, null, parts, sent, delivered)
            }
        } catch (e: Exception) {
            uri?.let { store.setSmsType(it, Telephony.Sms.MESSAGE_TYPE_FAILED) }
            throw SendException(e.message ?: "Couldn't send the message.")
        }
    }

    private fun pending(ctx: Context, i: Intent): PendingIntent {
        i.setClass(ctx, StatusReceiver::class.java)
        // Mutable: the system adds the delivery report and error details to it.
        return PendingIntent.getBroadcast(ctx, rc(), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
    }

    fun sendMms(ctx: Context, recipients: List<String>, text: String, attachments: List<Attachment>, subId: Int, subject: String? = null) {
        val store = Store.get(ctx)
        val max = Sims.mmsMaxSize(ctx, subId)
        val parts = ArrayList<MmsPdu.Part>()
        if (text.isNotBlank()) parts += MmsPdu.Part("text/plain", text.toByteArray(), charset = MmsPdu.CHARSET_UTF8)
        val budget = (max * 0.92).toInt() - text.length - 2_000
        val perItem = budget / attachments.size.coerceAtLeast(1)
        attachments.forEachIndexed { i, a -> parts += prepare(ctx, a, perItem, i) }
        val total = parts.sumOf { it.data.size }
        if (total > max) throw SendException("This is too large to send as a picture message (${total / 1024} KB; your carrier allows ${max / 1024} KB).")

        val tx = "T" + java.lang.Long.toHexString(System.currentTimeMillis()) + rc()
        val pduBytes = MmsPdu.encodeSendReq(recipients, parts, tx, subject, Prefs.get(ctx).deliveryReports, System.currentTimeMillis() / 1000)
        val forStore = MmsPdu.Pdu(MmsPdu.SEND_REQ, transactionId = tx, subject = subject, contentType = MmsPdu.MULTIPART_RELATED, parts = MmsPdu.withSmil(parts))
        val threadId = store.threadIdFor(recipients)
        val row = store.insertMms(Telephony.Mms.MESSAGE_BOX_OUTBOX, threadId, forStore, subId, null, recipients, read = true, messageType = 128)
        transmit(ctx, pduBytes, subId, row, tx)
    }

    /** Hands an encoded PDU to the phone's MMS service. */
    fun transmit(ctx: Context, pdu: ByteArray, subId: Int, row: Uri?, tx: String) {
        val dir = File(ctx.cacheDir, "mms").apply { mkdirs() }
        val file = File(dir, "send_$tx.pdu")
        file.writeBytes(pdu)
        val uri = FileProvider.getUriForFile(ctx, AUTHORITY, file)
        grantToPhone(ctx, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val i = Intent(ACTION_MMS_SENT).setClass(ctx, StatusReceiver::class.java).putExtra(EXTRA_FILE, file.absolutePath).putExtra(EXTRA_TX, tx)
        row?.let { i.data = it }
        val pi = PendingIntent.getBroadcast(ctx, rc(), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
        try {
            Sims.smsManager(ctx, subId).sendMultimediaMessage(ctx, uri, null, null, pi)
        } catch (e: Exception) {
            row?.let { Store.get(ctx).setMmsBox(it, Telephony.Mms.MESSAGE_BOX_FAILED) }
            file.delete()
            throw SendException(e.message ?: "Couldn't send the picture message.")
        }
    }

    /** Asks the phone's MMS service to download a message we were told about. */
    fun download(ctx: Context, row: Uri, location: String, subId: Int) {
        val dir = File(ctx.cacheDir, "mms").apply { mkdirs() }
        val file = File(dir, "dl_${row.lastPathSegment}_${System.currentTimeMillis()}.pdu")
        file.createNewFile()
        val uri = FileProvider.getUriForFile(ctx, AUTHORITY, file)
        grantToPhone(ctx, uri, Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val i = Intent(ACTION_MMS_DOWNLOADED).setClass(ctx, StatusReceiver::class.java).setData(row).putExtra(EXTRA_FILE, file.absolutePath)
        val pi = PendingIntent.getBroadcast(ctx, rc(), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
        Store.get(ctx).setMmsDownloadState(row, Store.ST_DOWNLOADING)
        try {
            Sims.smsManager(ctx, subId).downloadMultimediaMessage(ctx, location, uri, null, pi)
        } catch (e: Exception) {
            Store.get(ctx).setMmsDownloadState(row, Store.ST_FAILED)
            file.delete()
        }
    }

    private fun grantToPhone(ctx: Context, uri: Uri, flags: Int) {
        listOf("com.android.phone", "com.android.mms.service").forEach { runCatching { ctx.grantUriPermission(it, uri, flags) } }
    }

    /** Sends a failed message again (the failed copy is removed). */
    fun retry(ctx: Context, m: Message) {
        val store = Store.get(ctx)
        val recipients = store.recipientsOf(m.threadId).ifEmpty { listOf(m.address) }
        if (!m.mms) {
            store.deleteMessages(listOf(m))
            sendSms(ctx, m.address.ifBlank { recipients.first() }, m.body, m.subId, m.threadId)
            return
        }
        // Copy the parts out of the store first, since deleting the message deletes them.
        val dir = File(ctx.cacheDir, "retry").apply { mkdirs() }
        val copies = m.attachments.mapIndexed { i, a ->
            val f = File(dir, "${System.currentTimeMillis()}_$i.${MmsPdu.extensionFor(a.mime)}")
            store.read(a.uri)?.let { f.writeBytes(it) }
            Attachment(Uri.fromFile(f), a.mime, a.name)
        }
        store.deleteMessages(listOf(m))
        sendMms(ctx, recipients, m.body, copies, if (m.subId >= 0) m.subId else Sims.sendSub(ctx), m.subject)
    }

    // ------------------------------------------------------------------ Attachments

    fun nameOf(ctx: Context, uri: Uri): String? =
        if (uri.scheme == "file") uri.lastPathSegment
        else runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()

    fun sizeOf(ctx: Context, uri: Uri): Long =
        if (uri.scheme == "file") File(uri.path!!).length()
        else runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { if (it.moveToFirst()) it.getLong(0) else 0L }
        }.getOrNull() ?: 0L

    fun mimeOf(ctx: Context, uri: Uri): String {
        ctx.contentResolver.getType(uri)?.let { return it }
        val ext = (nameOf(ctx, uri) ?: uri.toString()).substringAfterLast('.', "").lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    }

    private fun bytes(ctx: Context, uri: Uri): ByteArray =
        ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw SendException("Couldn't read the attachment.")

    /** Photos are shrunk to fit the carrier's size limit; everything else goes as it is. */
    private fun prepare(ctx: Context, a: Attachment, budget: Int, index: Int): MmsPdu.Part {
        val name = (a.name ?: nameOf(ctx, a.uri) ?: "attachment_$index.${MmsPdu.extensionFor(a.mime)}").replace(Regex("[^A-Za-z0-9._-]"), "_")
        val raw = bytes(ctx, a.uri)
        val still = a.isImage && !a.mime.contains("gif")
        if (still && (raw.size > budget || a.mime.contains("heic") || a.mime.contains("heif") || a.mime.contains("webp"))) {
            val jpeg = shrink(ctx, a.uri, budget) ?: throw SendException("Couldn't prepare the photo.")
            return MmsPdu.Part("image/jpeg", jpeg, name = name.substringBeforeLast('.') + ".jpg")
        }
        return MmsPdu.Part(a.mime, raw, name = name)
    }

    private fun shrink(ctx: Context, uri: Uri, budget: Int): ByteArray? {
        val bmp = runCatching {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
                val long = maxOf(info.size.width, info.size.height)
                if (long > 1600) {
                    val k = 1600f / long
                    d.setTargetSize((info.size.width * k).toInt().coerceAtLeast(1), (info.size.height * k).toInt().coerceAtLeast(1))
                }
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }.getOrNull() ?: runCatching { ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } }.getOrNull() ?: return null
        var b: Bitmap = bmp
        var q = 88
        while (true) {
            val out = ByteArrayOutputStream()
            b.compress(Bitmap.CompressFormat.JPEG, q, out)
            if (out.size() <= budget) return out.toByteArray()
            if (q > 50) q -= 12
            else {
                if (b.width < 320) return out.toByteArray()
                b = Bitmap.createScaledBitmap(b, (b.width * 0.75f).toInt(), (b.height * 0.75f).toInt(), true)
                q = 80
            }
        }
    }
}
