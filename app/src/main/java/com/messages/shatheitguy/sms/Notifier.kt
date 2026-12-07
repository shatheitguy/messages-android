package com.messages.shatheitguy.sms

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.LocusIdCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.messages.shatheitguy.AppLock
import com.messages.shatheitguy.MainActivity
import com.messages.shatheitguy.R
import com.messages.shatheitguy.data.Contacts
import com.messages.shatheitguy.data.PhoneNumbers
import com.messages.shatheitguy.data.Prefs
import com.messages.shatheitguy.data.Store

/** Notifications: one per conversation, with the messages, a reply box and Mark as Read. */
object Notifier {
    const val CHANNEL_MESSAGES = "messages"
    const val CHANNEL_FAILED = "failed"
    const val EXTRA_THREAD = "thread"
    const val KEY_REPLY = "reply"
    const val ACTION_REPLY = "com.messages.shatheitguy.REPLY"
    const val ACTION_READ = "com.messages.shatheitguy.READ"

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_MESSAGES, "Messages", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "New texts and picture messages"
                enableVibration(true)
                setShowBadge(true)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_FAILED, "Not Delivered", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "When a message couldn't be sent"
            },
        )
    }

    private fun allowed(ctx: Context) =
        android.os.Build.VERSION.SDK_INT < 33 || ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun id(thread: Long) = (thread % Int.MAX_VALUE).toInt()

    fun cancel(ctx: Context, thread: Long) = NotificationManagerCompat.from(ctx).cancel(id(thread))

    fun openIntent(ctx: Context, thread: Long): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra(EXTRA_THREAD, thread)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(ctx, id(thread), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun action(ctx: Context, thread: Long, action: String, mutable: Boolean): PendingIntent {
        val i = Intent(ctx, NotificationActions::class.java).setAction(action).putExtra(EXTRA_THREAD, thread)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (mutable) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(ctx, id(thread) * 4 + action.length, i, flags)
    }

    /** Shows (or updates) the notification for a conversation with its unread messages. */
    fun incoming(ctx: Context, thread: Long) {
        if (thread < 0 || !allowed(ctx)) return
        val store = Store.get(ctx)
        val prefs = Prefs.get(ctx)
        if (thread in prefs.muted) return
        if (store.visibleThread == thread) { store.markRead(thread); return }
        val unread = store.unread(thread)
        if (unread.isEmpty()) { cancel(ctx, thread); return }
        val people = store.recipientsOf(thread)
        val group = people.size > 1
        val title = Contacts.names(ctx, people)
        val hide = !prefs.showPreviews || (prefs.hideWhenLocked && AppLock.enabled(ctx))

        val me = Person.Builder().setName("You").setKey("me").build()
        val style = NotificationCompat.MessagingStyle(me)
        if (group) { style.conversationTitle = title; style.isGroupConversation = true }
        unread.forEach { m ->
            val from = m.address.ifBlank { people.firstOrNull() ?: "" }
            val text = when {
                hide -> "New Message"
                m.body.isNotBlank() -> m.body
                m.attachments.isNotEmpty() -> store.describe(m.attachments.first().mime)
                m.pendingSize > 0 || m.status == com.messages.shatheitguy.data.Status.NotDownloaded -> "Picture message — tap to download"
                else -> "Message"
            }
            style.addMessage(NotificationCompat.MessagingStyle.Message(text, m.date, person(ctx, from)))
        }

        val shortcut = shortcut(ctx, thread, title, people)
        val reply = RemoteInput.Builder(KEY_REPLY).setLabel("Reply").build()
        val canReply = people.isNotEmpty() && people.all { PhoneNumbers.canReply(it) }
        val b = NotificationCompat.Builder(ctx, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_stat_message)
            .setStyle(style)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openIntent(ctx, thread))
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setNumber(unread.size)
            .setWhen(unread.last().date)
            .setShortcutId(shortcut)
            .setLocusId(LocusIdCompat(shortcut))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(
                NotificationCompat.Builder(ctx, CHANNEL_MESSAGES).setSmallIcon(R.drawable.ic_stat_message)
                    .setContentTitle("Messages").setContentText(if (unread.size == 1) "1 new message" else "${unread.size} new messages").build(),
            )
            .addAction(
                NotificationCompat.Action.Builder(0, "Mark as Read", action(ctx, thread, ACTION_READ, false))
                    .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ).setShowsUserInterface(false).build(),
            )
        if (canReply) b.addAction(
            NotificationCompat.Action.Builder(0, "Reply", action(ctx, thread, ACTION_REPLY, true))
                .addRemoteInput(reply).setAllowGeneratedReplies(true)
                .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY).setShowsUserInterface(false).build(),
        )
        people.forEach { p -> Contacts.lookup(ctx, p).lookupUri?.let { b.addPerson(person(ctx, p)) } }
        runCatching { NotificationManagerCompat.from(ctx).notify(id(thread), b.build()) }
    }

    fun failed(ctx: Context, thread: Long) {
        if (thread < 0 || !allowed(ctx)) return
        if (Store.get(ctx).visibleThread == thread) return
        val name = Contacts.names(ctx, Store.get(ctx).recipientsOf(thread))
        val n = NotificationCompat.Builder(ctx, CHANNEL_FAILED)
            .setSmallIcon(R.drawable.ic_stat_message)
            .setContentTitle("Not Delivered")
            .setContentText("Your message to $name couldn't be sent. Tap to try again.")
            .setContentIntent(openIntent(ctx, thread))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_ERROR)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(id(thread) xor 0x40000000, n) }
    }

    private fun person(ctx: Context, number: String): Person {
        val info = Contacts.lookup(ctx, number)
        val name = info.name ?: Contacts.format(number)
        val bmp = Contacts.photo(ctx, info.photo) ?: letterAvatar(name)
        return Person.Builder().setName(name).setKey(PhoneNumbers.normalize(number))
            .setIcon(IconCompat.createWithAdaptiveBitmap(bmp))
            .apply { info.lookupUri?.let { setUri(it.toString()) } }
            .setImportant(info.name != null)
            .build()
    }

    /** Conversation shortcut so the notification shows in Android's "Conversations" section. */
    private fun shortcut(ctx: Context, thread: Long, title: String, people: List<String>): String {
        val id = "thread_$thread"
        runCatching {
            val persons = people.take(8).map { person(ctx, it) }.toTypedArray()
            val icon = if (people.size == 1) persons.first().icon else IconCompat.createWithAdaptiveBitmap(letterAvatar(title))
            val s = ShortcutInfoCompat.Builder(ctx, id)
                .setShortLabel(title.take(24))
                .setLongLabel(title)
                .setLongLived(true)
                .setPersons(persons)
                .setLocusId(LocusIdCompat(id))
                .setIcon(icon)
                .setCategories(setOf("android.shortcut.conversation"))
                .setIntent(Intent(ctx, MainActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra(EXTRA_THREAD, thread))
                .build()
            ShortcutManagerCompat.pushDynamicShortcut(ctx, s)
        }
        return id
    }

    /** The iOS grey gradient circle with the person's initials. */
    fun letterAvatar(name: String, size: Int = 192): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = android.graphics.LinearGradient(0f, 0f, 0f, size.toFloat(), 0xFFA5ABB8.toInt(), 0xFF858994.toInt(), android.graphics.Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), p)
        p.shader = null
        p.color = 0xFFFFFFFF.toInt()
        val initials = PhoneNumbers.initials(name)
        if (initials != null) {
            p.textSize = size * 0.42f
            p.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            p.textAlign = Paint.Align.CENTER
            val y = size / 2f - (p.descent() + p.ascent()) / 2
            c.drawText(initials, size / 2f, y, p)
        } else {
            // A simple person silhouette.
            c.drawCircle(size / 2f, size * 0.38f, size * 0.17f, p)
            c.drawOval(size * 0.2f, size * 0.62f, size * 0.8f, size * 1.05f, p)
        }
        return out
    }
}
