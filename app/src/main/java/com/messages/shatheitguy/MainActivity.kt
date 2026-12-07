package com.messages.shatheitguy

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Telephony
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableIntStateOf
import androidx.core.content.IntentCompat
import androidx.lifecycle.lifecycleScope
import com.messages.shatheitguy.data.Attachment
import com.messages.shatheitguy.data.PhoneNumbers
import com.messages.shatheitguy.data.Store
import com.messages.shatheitguy.sms.Notifier
import com.messages.shatheitguy.sms.RespondViaMessageService
import com.messages.shatheitguy.sms.Sender
import com.messages.shatheitguy.ui.MessagesRoot
import com.messages.shatheitguy.ui.MessagesTheme
import com.messages.shatheitguy.ui.Nav
import com.messages.shatheitguy.ui.Route
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val resumeTick = mutableIntStateOf(0)
    private lateinit var nav: Nav

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        com.messages.shatheitguy.ui.applyRotation(this)
        window.isNavigationBarContrastEnforced = false
        useHighRefreshRate()
        nav = Nav(this)
        if (savedInstanceState == null) handle(intent)
        setContent {
            MessagesTheme { MessagesRoot(nav, resumeTick.intValue) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    override fun onResume() {
        super.onResume()
        com.messages.shatheitguy.ui.applyRotation(this)
        useHighRefreshRate()
        resumeTick.intValue++
        Store.get(this).start()
    }

    /** Opens what another app or a notification asked for. */
    private fun handle(i: Intent?) {
        i ?: return
        val thread = i.getLongExtra(Notifier.EXTRA_THREAD, -1)
        if (thread >= 0) { nav.openChat(Route.Chat(thread)); return }
        when (i.action) {
            Intent.ACTION_SENDTO, Intent.ACTION_VIEW -> {
                val data = i.data ?: return
                if (data.scheme !in setOf("sms", "smsto", "mms", "mmsto")) return
                val to = RespondViaMessageService.recipientsOf(data)
                val body = i.getStringExtra("sms_body") ?: i.getStringExtra(Intent.EXTRA_TEXT)
                    ?: data.getQueryParameterSafe("body") ?: ""
                openWith(to, body, emptyList())
            }
            Intent.ACTION_SEND -> {
                val text = listOfNotNull(i.getStringExtra(Intent.EXTRA_SUBJECT), i.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString())
                    .filter { it.isNotBlank() }.distinct().joinToString("\n")
                val stream = IntentCompat.getParcelableExtra(i, Intent.EXTRA_STREAM, Uri::class.java)
                val atts = listOfNotNull(stream).map { attachment(it, i.type) }
                val to = i.getStringArrayExtra(Intent.EXTRA_PHONE_NUMBER)?.toList()
                    ?: i.getStringExtra("address")?.let { PhoneNumbers.splitRecipients(it) } ?: emptyList()
                openWith(to, text, atts)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val uris = IntentCompat.getParcelableArrayListExtra(i, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
                openWith(emptyList(), i.getStringExtra(Intent.EXTRA_TEXT) ?: "", uris.map { attachment(it, i.type) })
            }
        }
    }

    private fun attachment(uri: Uri, type: String?): Attachment {
        val mime = Sender.mimeOf(this, uri).takeIf { it != "application/octet-stream" } ?: type ?: "application/octet-stream"
        return Attachment(uri, mime, Sender.nameOf(this, uri))
    }

    private fun openWith(to: List<String>, text: String, atts: List<Attachment>) {
        nav.instant = true
        if (to.isEmpty()) { nav.home(); nav.push(Route.New(text, atts)); return }
        // Found right away (a quick lookup), so the conversation is the first thing drawn: no inbox
        // flashing first and no second page sliding in on top of it.
        val thread = runCatching { Store.get(this).threadIdFor(to) }.getOrNull()
        if (thread == null) { nav.home(); nav.push(Route.New(text, atts, to)) }
        else nav.openChat(Route.Chat(thread, text, atts))
    }

    private fun Uri.getQueryParameterSafe(key: String): String? = runCatching {
        // sms:123?body=Hi is opaque, so parse the query by hand.
        val q = schemeSpecificPart.substringAfter('?', "")
        q.split('&').firstOrNull { it.startsWith("$key=") }?.substringAfter('=')?.let(Uri::decode)
    }.getOrNull()

    companion object {
        /**
         * Whether Messages is the default texting app. Android 10+ keeps this as the SMS role; on some phones
         * getDefaultSmsPackage still answers for the previous app after the role changes, so the role comes first.
         */
        fun isDefault(ctx: android.content.Context): Boolean {
            val role = runCatching {
                ctx.getSystemService(android.app.role.RoleManager::class.java)?.isRoleHeld(android.app.role.RoleManager.ROLE_SMS)
            }.getOrNull()
            return role == true || runCatching { Telephony.Sms.getDefaultSmsPackage(ctx) == ctx.packageName }.getOrDefault(false)
        }
    }
}
