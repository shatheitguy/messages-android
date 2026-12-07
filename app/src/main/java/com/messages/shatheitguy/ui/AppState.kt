package com.messages.shatheitguy.ui

import android.widget.Toast
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.staticCompositionLocalOf
import com.messages.shatheitguy.data.Attachment
import com.messages.shatheitguy.data.Store

sealed class Route {
    data object Inbox : Route()
    data class Chat(val threadId: Long, val draft: String = "", val attachments: List<Attachment> = emptyList(), val highlight: Long = -1) : Route()
    data class New(val text: String = "", val attachments: List<Attachment> = emptyList(), val recipients: List<String> = emptyList()) : Route()
    data class Details(val threadId: Long) : Route()
    data object Settings : Route()
    data object BlockedList : Route()
    data object Filtering : Route()
}

class Nav(private val ctx: android.content.Context) {
    val stack = mutableStateListOf<Route>(Route.Inbox)
    val top: Route get() = stack.last()

    fun push(r: Route) { stack += r }
    fun pop(): Boolean { if (stack.size <= 1) return false; stack.removeAt(stack.lastIndex); return true }
    fun replace(r: Route) { if (stack.size > 1) stack[stack.lastIndex] = r else stack += r }
    fun home() { while (stack.size > 1) stack.removeAt(stack.lastIndex) }
    /** Opens a conversation on top of the inbox (used by notifications and links). */
    fun openChat(r: Route.Chat) { home(); stack += r }
    /** The next page change happens without the slide (a conversation another app asked for). */
    var instant = false
    fun toast(msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
}

val LocalNav = staticCompositionLocalOf<Nav> { error("No nav") }
val LocalStore = staticCompositionLocalOf<Store> { error("No store") }
