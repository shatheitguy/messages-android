package com.messages.shatheitguy.sms

import android.app.Activity
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.IBinder
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SmsMessage
import android.telephony.SubscriptionManager
import androidx.core.app.RemoteInput
import com.messages.shatheitguy.data.Blocked
import com.messages.shatheitguy.data.MmsPdu
import com.messages.shatheitguy.data.PhoneNumbers
import com.messages.shatheitguy.data.Prefs
import com.messages.shatheitguy.data.Sims
import com.messages.shatheitguy.data.Store
import java.io.File
import kotlin.concurrent.thread

/** Runs [work] off the main thread while keeping the broadcast alive. */
private fun BroadcastReceiver.async(work: () -> Unit) {
    val pending = goAsync()
    thread(name = "messages-receiver") {
        try { runCatching(work) } finally { pending.finish() }
    }
}

private fun Intent.subId(): Int =
    getIntExtra(SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX, getIntExtra("subscription", SubscriptionManager.getDefaultSmsSubscriptionId()))

/** A text arrived. Only the default SMS app gets this, and it must save the message itself. */
class SmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return
        val msgs = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (msgs.isEmpty()) return
        val sub = intent.subId()
        async {
            // A long text arrives as several parts from the same sender.
            msgs.groupBy { it.displayOriginatingAddress ?: it.originatingAddress ?: "" }.forEach { (from, parts) ->
                if (Blocked.isBlocked(ctx, from)) return@forEach
                val body = parts.joinToString("") { it.displayMessageBody ?: it.messageBody ?: "" }
                val first = parts.first()
                val uri = Store.get(ctx).insertIncomingSms(from, body, first.timestampMillis, sub, first.serviceCenterAddress) ?: return@forEach
                val thread = Store.get(ctx).threadOf(uri)
                Notifier.incoming(ctx, thread)
            }
            Store.get(ctx).refresh()
        }
    }
}

/** An MMS is waiting on the carrier's server: note it and download it. */
class MmsPushReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION) return
        val data = intent.getByteArrayExtra("data") ?: return
        val sub = intent.subId()
        async {
            val pdu = runCatching { MmsPdu.parse(data) }.getOrNull() ?: return@async
            if (pdu.type != MmsPdu.NOTIFICATION_IND || pdu.contentLocation.isNullOrBlank()) return@async
            val from = pdu.from ?: ""
            if (Blocked.isBlocked(ctx, from)) return@async
            val store = Store.get(ctx)
            // The same notification can arrive twice; skip it if we already have it.
            val dup = pdu.transactionId?.let { tid ->
                ctx.contentResolver.query(Telephony.Mms.CONTENT_URI, arrayOf("_id"), "tr_id=?", arrayOf(tid), null)?.use { it.count > 0 }
            } ?: false
            if (dup) return@async
            val thread = store.threadIdFor(listOf(from).filter { it.isNotBlank() }.ifEmpty { listOf("Unknown") })
            val row = store.insertMms(
                Telephony.Mms.MESSAGE_BOX_INBOX, thread, pdu, sub, from, emptyList(), read = false, messageType = 130,
                downloadState = if (Prefs.get(ctx).autoDownload) Store.ST_DOWNLOADING else 0x80,
            ) ?: return@async
            if (Prefs.get(ctx).autoDownload) Sender.download(ctx, row, pdu.contentLocation, sub)
            else Notifier.incoming(ctx, thread)
            store.refresh()
        }
    }
}

/** Results from the phone: SMS sent / delivered, MMS sent / downloaded. */
class StatusReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val code = resultCode
        async {
            when (intent.action) {
                Sender.ACTION_SMS_SENT -> smsSent(ctx, intent, code)
                Sender.ACTION_SMS_DELIVERED -> smsDelivered(ctx, intent)
                Sender.ACTION_MMS_SENT -> mmsSent(ctx, intent, code)
                Sender.ACTION_MMS_DOWNLOADED -> mmsDownloaded(ctx, intent, code)
            }
            Store.get(ctx).refresh()
        }
    }

    private fun smsSent(ctx: Context, intent: Intent, code: Int) {
        val uri = intent.data ?: return
        val parts = intent.getIntExtra(Sender.EXTRA_PARTS, 1)
        val p = ctx.getSharedPreferences("sending", Context.MODE_PRIVATE)
        val key = uri.toString()
        synchronized(StatusReceiver::class.java) {
            val failed = p.getBoolean("$key#failed", false) || code != Activity.RESULT_OK
            val done = p.getInt(key, 0) + 1
            if (done >= parts) {
                p.edit().remove(key).remove("$key#failed").apply()
                val store = Store.get(ctx)
                if (failed) {
                    store.setSmsType(uri, Telephony.Sms.MESSAGE_TYPE_FAILED, code)
                    Notifier.failed(ctx, store.threadOf(uri))
                } else store.setSmsType(uri, Telephony.Sms.MESSAGE_TYPE_SENT)
            } else p.edit().putInt(key, done).putBoolean("$key#failed", failed).apply()
        }
    }

    private fun smsDelivered(ctx: Context, intent: Intent) {
        val uri = intent.data ?: return
        val pdu = intent.getByteArrayExtra("pdu") ?: return
        val format = intent.getStringExtra("format") ?: "3gpp"
        val sms = SmsMessage.createFromPdu(pdu, format) ?: return
        val s = sms.status
        // 3GPP status: 0x00-0x1F done, 0x20-0x3F still trying, 0x40+ failed. 3GPP2 reports error classes.
        val status = if (format == "3gpp2") {
            when (s shr 24) { 0 -> Telephony.Sms.STATUS_COMPLETE; 2 -> Telephony.Sms.STATUS_PENDING; else -> Telephony.Sms.STATUS_FAILED }
        } else when {
            s < 0x20 -> Telephony.Sms.STATUS_COMPLETE
            s < 0x40 -> Telephony.Sms.STATUS_PENDING
            else -> Telephony.Sms.STATUS_FAILED
        }
        Store.get(ctx).setSmsStatus(uri, status)
    }

    private fun mmsSent(ctx: Context, intent: Intent, code: Int) {
        intent.getStringExtra(Sender.EXTRA_FILE)?.let { File(it).delete() }
        val row = intent.data ?: return
        val store = Store.get(ctx)
        val conf = intent.getByteArrayExtra(SmsManager.EXTRA_MMS_DATA)?.let { runCatching { MmsPdu.parse(it) }.getOrNull() }
        val ok = code == Activity.RESULT_OK && (conf == null || conf.responseStatus == 0 || conf.responseStatus == MmsPdu.RESPONSE_OK)
        if (ok) store.setMmsBox(row, Telephony.Mms.MESSAGE_BOX_SENT, conf?.messageId)
        else {
            store.setMmsBox(row, Telephony.Mms.MESSAGE_BOX_FAILED)
            Notifier.failed(ctx, store.threadOf(row))
        }
    }

    private fun mmsDownloaded(ctx: Context, intent: Intent, code: Int) {
        val row = intent.data ?: return
        val file = intent.getStringExtra(Sender.EXTRA_FILE)?.let(::File)
        val store = Store.get(ctx)
        try {
            val bytes = file?.takeIf { it.exists() && it.length() > 0 }?.readBytes()
            val pdu = if (code == Activity.RESULT_OK && bytes != null) runCatching { MmsPdu.parse(bytes) }.getOrNull() else null
            if (pdu == null || pdu.type != MmsPdu.RETRIEVE_CONF) {
                store.setMmsDownloadState(row, Store.ST_FAILED)
                Notifier.incoming(ctx, store.threadOf(row))
                return
            }
            val sub = store.pendingMms(row)?.third ?: intent.subId()
            val from = pdu.from ?: ""
            // Everyone in the conversation except this phone's own numbers.
            val mine = Sims.ownNumbers(ctx)
            val others = (pdu.to + pdu.cc).filter { a -> a.isNotBlank() && mine.none { PhoneNumbers.same(it, a) } }
            val people = (listOf(from) + if (pdu.to.size + pdu.cc.size > 1) others else emptyList())
                .filter { it.isNotBlank() }.distinctBy { PhoneNumbers.key(listOf(it)) }
            val thread = store.threadIdFor(people.ifEmpty { listOf("Unknown") })
            val saved = store.insertMms(Telephony.Mms.MESSAGE_BOX_INBOX, thread, pdu, sub, from, pdu.to + pdu.cc, read = false, messageType = 132)
            if (saved != null) {
                runCatching { ctx.contentResolver.delete(row, null, null) }
                Notifier.incoming(ctx, thread)
                // Tell the carrier we have it, so it doesn't send the notification again.
                pdu.transactionId?.let { tid ->
                    runCatching { Sender.transmit(ctx, MmsPdu.encodeNotifyResp(tid), sub, null, "ack_$tid".filter { it.isLetterOrDigit() || it == '_' }) }
                }
            } else store.setMmsDownloadState(row, Store.ST_FAILED)
        } finally {
            file?.delete()
        }
    }
}

/** Reply and Mark as Read, straight from a notification. */
class NotificationActions : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val thread = intent.getLongExtra(Notifier.EXTRA_THREAD, -1)
        if (thread < 0) return
        val reply = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(Notifier.KEY_REPLY)?.toString()
        async {
            val store = Store.get(ctx)
            when (intent.action) {
                Notifier.ACTION_REPLY -> if (!reply.isNullOrBlank()) {
                    val people = store.recipientsOf(thread)
                    runCatching { Sender.send(ctx, people, reply, subId = Sims.sendSub(ctx)) }
                    store.markRead(thread)
                }
                Notifier.ACTION_READ -> store.markRead(thread)
            }
            Notifier.cancel(ctx, thread)
            store.refresh()
        }
    }
}

/** "Respond via message" when declining a phone call: sends the quick reply without opening the app. */
class RespondViaMessageService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val text = intent?.getStringExtra(Intent.EXTRA_TEXT)
        val to = intent?.data?.let(::recipientsOf).orEmpty()
        if (text.isNullOrBlank() || to.isEmpty()) { stopSelf(startId); return START_NOT_STICKY }
        thread {
            runCatching { to.forEach { Sender.sendSms(this, it, text, Sims.sendSub(this)) } }
            Store.get(this).refresh()
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    companion object {
        fun recipientsOf(uri: Uri): List<String> =
            PhoneNumbers.splitRecipients(Uri.decode(uri.schemeSpecificPart.substringBefore('?')))
    }
}
