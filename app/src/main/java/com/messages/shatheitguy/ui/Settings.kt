package com.messages.shatheitguy.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.messages.shatheitguy.AppLock
import com.messages.shatheitguy.data.Blocked
import com.messages.shatheitguy.data.Contacts
import com.messages.shatheitguy.data.Prefs
import com.messages.shatheitguy.data.Sims
import com.messages.shatheitguy.sms.Notifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun MessagesSettingsScreen(isDefault: Boolean) {
    val ctx = LocalContext.current
    val nav = LocalNav.current
    val c = LocalIos.current
    val prefs = Prefs.get(ctx)
    val app = AppPrefs.get(ctx)
    val askDefault = rememberDefaultRequest { }
    val sims = remember { Sims.active(ctx) }
    var preferred by remember { mutableIntStateOf(prefs.preferredSub) }

    SettingsPage("Settings", { nav.pop() }) {
        item {
            SettingsGroup(
                header = "Default App",
                footer = if (isDefault) "Messages is your default texting app, so new texts and picture messages arrive here."
                else "Make Messages your default app to receive new texts and picture messages.",
            ) {
                if (isDefault) SettingsRow("Default Texting App", value = "Messages", chevron = false, last = true)
                else SettingsRow("Set as Default", titleColor = systemAccent(), chevron = false, last = true) { askDefault() }
            }
        }
        item { SettingsGroup(header = "Appearance") { AppearanceRow(app) } }
        item {
            SettingsGroup(
                header = "SMS / MMS",
                footer = "Group texts as MMS keeps everyone in one conversation; turning it off sends a separate text to each person. " +
                    "Picture messages use mobile data.",
            ) {
                SettingsToggle("Delivery Reports", prefs.deliveryReports) { prefs.deliveryReports = it }
                SettingsToggle("Group Messaging (MMS)", prefs.groupMms) { prefs.groupMms = it }
                SettingsToggle("Download Picture Messages", prefs.autoDownload) { prefs.autoDownload = it }
                SettingsToggle("Character Count", prefs.charCount) { prefs.charCount = it }
                SettingsToggle("Send with Enter Key", prefs.sendOnEnter, last = true) { prefs.sendOnEnter = it }
            }
        }
        if (sims.size > 1) item {
            SettingsGroup(header = "Send New Texts From", footer = "You can also switch SIMs with the SIM button in the message box.") {
                SettingsRow("Phone Default", chevron = false, trailing = { if (preferred < 0) Text("✓", fontSize = 17.sp, color = systemAccent()) }) {
                    preferred = -1; prefs.preferredSub = -1
                }
                sims.forEachIndexed { i, s ->
                    SettingsRow(
                        "SIM ${s.slot + 1} · ${s.name}", chevron = false, last = i == sims.lastIndex,
                        trailing = { if (preferred == s.subId) Text("✓", fontSize = 17.sp, color = systemAccent()) },
                    ) { preferred = s.subId; prefs.preferredSub = s.subId }
                }
            }
        }
        item {
            SettingsGroup(
                header = "Message Filtering",
                footer = "Sorts texts from people who aren't in your contacts (and you haven't replied to) into Unknown Senders. Pick Primary or Secondary from the filter menu.",
            ) {
                SettingsToggle("Filter Unknown Senders", prefs.filterUnknown) { prefs.filterUnknown = it }
                SettingsRow("Blocked Contacts", last = true) { nav.push(Route.BlockedList) }
            }
        }
        item {
            SettingsGroup(header = "Notifications") {
                SettingsToggle("Show Previews", prefs.showPreviews) { prefs.showPreviews = it }
                SettingsRow("Sounds and Alerts", last = true) {
                    runCatching {
                        ctx.startActivity(
                            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                                .putExtra(Settings.EXTRA_CHANNEL_ID, Notifier.CHANNEL_MESSAGES),
                        )
                    }
                }
            }
        }
        item { AppLockSettings("Messages", prefs) }
        item {
            SettingsGroup(
                header = "About Chat Features",
                footer = "Android only lets Google Messages and Samsung Messages use RCS chat features — typing indicators, read receipts " +
                    "and high-quality media over Wi-Fi. Other apps, including this one, can't, so Messages sends regular SMS and MMS. " +
                    "Your carrier's normal texting rates apply.",
            ) {
                SettingsRow("Chat Type", value = "SMS / MMS", chevron = false, last = true)
            }
        }
        commonSettings("Messages", app)
        item {
            SettingsGroup {
                SettingsRow("Website", chevron = true) { Updater.openUrl(ctx, Updater.website(Updater.MESSAGES_PKG)) }
                SettingsRow("Source Code", chevron = true, last = true) { Updater.openUrl(ctx, Updater.source(Updater.MESSAGES_PKG)) }
            }
            Text(
                "Made by Sharqan Ahamed", fontSize = 13.sp, color = c.secondary,
                modifier = Modifier.fillMaxWidth().padding(top = 18.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/** Lock the app with the phone's fingerprint, face, PIN, pattern or password. */
@Composable
fun AppLockSettings(app: String, prefs: Prefs) {
    val ctx = LocalContext.current
    val act = remember { ctx.findActivity() }
    var on by remember { mutableStateOf(AppLock.enabled(ctx)) }
    var after by remember { mutableStateOf(AppLock.after(ctx)) }
    val available = remember { AppLock.available(ctx) }
    SettingsGroup(
        header = "App Lock",
        footer = if (!available) "Set up a fingerprint, face unlock, PIN, pattern or password in your phone's settings to use App Lock."
        else "$app asks for your fingerprint, face, PIN, pattern or password when you open it. " +
            "With Hide in Notifications on, notifications say only \"New Message\".",
    ) {
        SettingsToggle("Lock $app", on, last = false) { want ->
            if (!available) {
                android.widget.Toast.makeText(ctx, "Set up a screen lock in your phone's settings first.", android.widget.Toast.LENGTH_SHORT).show()
                return@SettingsToggle
            }
            val a = act ?: return@SettingsToggle
            AppLock.setEnabled(a, want) { ok -> if (ok) on = want }
        }
        if (on) {
            AppLock.After.entries.forEach { opt ->
                SettingsRow(opt.label, chevron = false, trailing = { if (after == opt) Text("✓", fontSize = 17.sp, color = systemAccent()) }) {
                    after = opt
                    AppLock.setAfter(ctx, opt)
                }
            }
        }
        SettingsToggle("Hide in Notifications", prefs.hideWhenLocked, last = true) { prefs.hideWhenLocked = it }
    }
}

/** The phone's blocked numbers (shared with the Phone app). */
@Composable
fun BlockedScreen() {
    val ctx = LocalContext.current
    val nav = LocalNav.current
    val c = LocalIos.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    val list by produceState(emptyList<Pair<Long, String>>(), tick) { value = withContext(Dispatchers.IO) { Blocked.list(ctx) } }
    var adding by remember { mutableStateOf("") }
    SettingsPage("Blocked", { nav.pop() }) {
        item {
            SettingsGroup(
                header = "Blocked Numbers",
                footer = if (Blocked.canBlock(ctx)) "You won't get calls or texts from these numbers. This list is shared with your Phone app."
                else "Only the default texting or phone app can change the block list.",
            ) {
                if (list.isEmpty()) SettingsRow("No Blocked Numbers", titleColor = c.secondary, chevron = false)
                list.forEach { (_, number) ->
                    SettingsRow(
                        Contacts.name(ctx, number), value = if (Contacts.isKnown(ctx, number)) Contacts.format(number) else null, chevron = false,
                        trailing = {
                            Text("Unblock", color = systemAccent(), fontSize = 15.sp, modifier = Modifier.padding(start = 10.dp).tap {
                                scope.launch { withContext(Dispatchers.IO) { Blocked.unblock(ctx, number) }; tick++ }
                            })
                        },
                    )
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        if (adding.isEmpty()) Text("Add a number…", color = c.secondary, fontSize = 17.sp)
                        BasicTextField(
                            adding, { adding = it }, singleLine = true,
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 17.sp, color = c.label),
                            cursorBrush = SolidColor(systemAccent()),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = {}),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Text(
                        "Block", color = if (adding.isBlank()) c.tertiary else c.red, fontSize = 15.sp,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Color.Transparent).tap(enabled = adding.isNotBlank()) {
                            val n = adding.trim()
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) { Blocked.block(ctx, n) }
                                if (!ok) nav.toast("Couldn't block this number.")
                                adding = ""; tick++
                            }
                        }.padding(8.dp),
                    )
                }
            }
        }
    }
}

/** "Manage Filtering" from the inbox's filter menu, like iOS: just the filtering settings. */
@Composable
fun FilteringScreen() {
    val ctx = LocalContext.current
    val nav = LocalNav.current
    val prefs = Prefs.get(ctx)
    SettingsPage("Message Filtering", onBack = { nav.pop() }) {
        item {
            SettingsGroup(
                footer = "Texts from people who aren't in your contacts, and you haven't replied to, go to Secondary and get an S. Primary has everyone else.",
            ) {
                SettingsToggle("Filter Unknown Senders", prefs.filterUnknown, last = true) { prefs.filterUnknown = it }
            }
        }
        item {
            SettingsGroup {
                SettingsRow("Blocked Contacts", last = true) { nav.push(Route.BlockedList) }
            }
        }
        item {
            SettingsGroup {
                SettingsRow("All Settings", last = true) { nav.push(Route.Settings) }
            }
        }
    }
}
