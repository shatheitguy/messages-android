package com.messages.shatheitguy.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Messages' own settings: pinned and muted conversations, and the switches in Settings. */
class Prefs private constructor(ctx: Context) {
    private val p = ctx.getSharedPreferences("messages", Context.MODE_PRIVATE)

    private fun ids(key: String) = (p.getStringSet(key, emptySet()) ?: emptySet()).mapNotNull { it.toLongOrNull() }.toSet()

    /** Pinned conversations, in the order they were pinned. */
    var pinned by mutableStateOf((p.getString("pinned", "") ?: "").split(',').mapNotNull { it.toLongOrNull() }.distinct())
        private set
    var muted by mutableStateOf(ids("muted"))
        private set

    fun togglePin(id: Long) {
        pinned = if (id in pinned) pinned - id else pinned + id
        p.edit().putString("pinned", pinned.joinToString(",")).apply()
    }

    /** Recently Deleted: conversation → when it was deleted (ms). Kept 30 days, then removed for good. */
    var deleted by mutableStateOf(
        (p.getString("deleted", "") ?: "").split(',').mapNotNull { e ->
            val (id, t) = e.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
            (id.toLongOrNull() ?: return@mapNotNull null) to (t.toLongOrNull() ?: return@mapNotNull null)
        }.toMap()
    )
        private set

    private fun saveDeleted() = p.edit().putString("deleted", deleted.entries.joinToString(",") { "${it.key}:${it.value}" }).apply()

    fun trash(ids: Collection<Long>, now: Long = System.currentTimeMillis()) {
        deleted = deleted + ids.associateWith { now }
        pinned.filter { it in ids }.forEach { togglePin(it) }
        saveDeleted()
    }

    fun restore(ids: Collection<Long>) { deleted = deleted - ids.toSet(); saveDeleted() }

    fun toggleMute(id: Long) {
        muted = if (id in muted) muted - id else muted + id
        p.edit().putStringSet("muted", muted.map { "$it" }.toSet()).apply()
    }

    private fun flag(key: String, def: Boolean) = mutableStateOf(p.getBoolean(key, def))
    private fun save(key: String, v: Boolean) = p.edit().putBoolean(key, v).apply()

    private val _delivery = flag("deliveryReports", true)
    var deliveryReports: Boolean get() = _delivery.value; set(v) { _delivery.value = v; save("deliveryReports", v) }

    private val _groupMms = flag("groupMms", true)
    /** Group texts go as one MMS conversation; off sends a separate SMS to each person. */
    var groupMms: Boolean get() = _groupMms.value; set(v) { _groupMms.value = v; save("groupMms", v) }

    private val _autoDownload = flag("autoDownload", true)
    var autoDownload: Boolean get() = _autoDownload.value; set(v) { _autoDownload.value = v; save("autoDownload", v) }

    private val _filterUnknown = flag("filterUnknown", true)
    /** Primary / Secondary filters and the S mark on unknown senders, like iOS's "Filter Unknown Senders". */
    var filterUnknown: Boolean get() = _filterUnknown.value; set(v) { _filterUnknown.value = v; save("filterUnknown", v) }

    private val _counter = flag("charCount", true)
    var charCount: Boolean get() = _counter.value; set(v) { _counter.value = v; save("charCount", v) }

    private val _preview = flag("showPreviews", true)
    /** Message text in notifications. */
    var showPreviews: Boolean get() = _preview.value; set(v) { _preview.value = v; save("showPreviews", v) }

    private val _hideLocked = flag("hideWhenLocked", true)
    /** With App Lock on, notifications say only "New Message". */
    var hideWhenLocked: Boolean get() = _hideLocked.value; set(v) { _hideLocked.value = v; save("hideWhenLocked", v) }

    private val _sendEnter = flag("sendOnEnter", false)
    var sendOnEnter: Boolean get() = _sendEnter.value; set(v) { _sendEnter.value = v; save("sendOnEnter", v) }

    /** Which SIM sends new texts (-1 = the phone's default for texts). */
    var preferredSub: Int
        get() = p.getInt("preferredSub", -1)
        set(v) { p.edit().putInt("preferredSub", v).apply() }

    var introDone: Boolean
        get() = p.getBoolean("introDone", false)
        set(v) { p.edit().putBoolean("introDone", v).apply() }

    companion object {
        @Volatile private var inst: Prefs? = null
        fun get(ctx: Context): Prefs = inst ?: synchronized(this) { inst ?: Prefs(ctx.applicationContext).also { inst = it } }
    }
}
