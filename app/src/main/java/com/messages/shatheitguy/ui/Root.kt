package com.messages.shatheitguy.ui

import android.Manifest
import android.app.role.RoleManager
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.messages.shatheitguy.MainActivity
import com.messages.shatheitguy.data.Prefs
import com.messages.shatheitguy.data.Store

val RuntimePermissions: Array<String> = buildList {
    add(Manifest.permission.SEND_SMS)
    add(Manifest.permission.RECEIVE_SMS)
    add(Manifest.permission.READ_SMS)
    add(Manifest.permission.RECEIVE_MMS)
    add(Manifest.permission.RECEIVE_WAP_PUSH)
    add(Manifest.permission.READ_CONTACTS)
    add(Manifest.permission.READ_PHONE_STATE)
    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
}.toTypedArray()

@Composable
fun MessagesRoot(nav: Nav, resumeTick: Int) {
    val ctx = LocalContext.current
    val store = remember { Store.get(ctx) }
    val updates = rememberUpdateCenter()
    val prefs = Prefs.get(ctx)
    var isDefault by remember { mutableStateOf(MainActivity.isDefault(ctx)) }
    var readable by remember { mutableStateOf(store.canRead()) }
    var skipped by remember { mutableStateOf(prefs.introDone) }
    LaunchedEffect(resumeTick) {
        isDefault = MainActivity.isDefault(ctx)
        readable = store.canRead()
        store.start()
        updates.tick++
    }
    CompositionLocalProvider(LocalNav provides nav, LocalStore provides store, LocalUpdates provides updates) {
        if (!isDefault && !(skipped && readable)) {
            IntroScreen(
                onDone = { def ->
                    isDefault = def || MainActivity.isDefault(ctx)
                    readable = store.canRead()
                    skipped = true
                    prefs.introDone = true
                    store.start()
                },
            )
            return@CompositionLocalProvider
        }
        BackHandler(enabled = nav.stack.size > 1) { nav.pop() }
        val depth = nav.stack.size
        var lastDepth by remember { mutableIntStateOf(depth) }
        val forward = depth >= lastDepth
        SideEffect { lastDepth = depth; nav.instant = false }
        AnimatedContent(
            targetState = nav.top,
            transitionSpec = {
                if (nav.instant) androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
                else if (forward) (slideInHorizontally(tween(320)) { it } + fadeIn(tween(200))) togetherWith (slideOutHorizontally(tween(320)) { -it / 4 } + fadeOut(tween(260)))
                else (slideInHorizontally(tween(320)) { -it / 4 } + fadeIn(tween(200))) togetherWith (slideOutHorizontally(tween(320)) { it } + fadeOut(tween(260)))
            },
            contentKey = { r -> if (r is Route.Chat) "chat${r.threadId}" else r.toString() },
            label = "nav",
        ) { r ->
            Box(Modifier.fillMaxSize().background(LocalIos.current.bg)) {
                when (r) {
                    Route.Inbox -> InboxScreen(isDefault)
                    is Route.Chat -> ChatScreen(r)
                    is Route.New -> NewMessageScreen(r)
                    is Route.Details -> DetailsScreen(r.threadId)
                    Route.Settings -> MessagesSettingsScreen(isDefault)
                    Route.BlockedList -> BlockedScreen()
                    Route.Filtering -> FilteringScreen()
                }
            }
        }
        AutoUpdatePrompt("Messages")
    }
}

/** Asks to become the default SMS app, then for the permissions it needs. */
@Composable
fun rememberDefaultRequest(onResult: (Boolean) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        onResult(MainActivity.isDefault(ctx))
    }
    val role = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val missing = RuntimePermissions.filter { p -> ctx.checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) onResult(MainActivity.isDefault(ctx)) else perms.launch(missing.toTypedArray())
    }
    return remember {
        {
            val rm = ctx.getSystemService(RoleManager::class.java)
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_SMS) && !rm.isRoleHeld(RoleManager.ROLE_SMS)) {
                role.launch(rm.createRequestRoleIntent(RoleManager.ROLE_SMS))
            } else {
                val missing = RuntimePermissions.filter { p -> ctx.checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED }
                if (missing.isEmpty()) onResult(MainActivity.isDefault(ctx)) else perms.launch(missing.toTypedArray())
            }
        }
    }
}

@Composable
fun IntroScreen(onDone: (Boolean) -> Unit) {
    val c = LocalIos.current
    val ctx = LocalContext.current
    val accent = systemAccent()
    val ask = rememberDefaultRequest { def -> if (def) onDone(true) }
    val readOnly = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onDone(false) }
    Column(
        Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(56.dp))
        Box(
            Modifier.size(96.dp).clip(RoundedCornerShape(22.dp))
                .background(Brush.linearGradient(listOf(Color(0xFFFFB443), Color(0xFFFF5E7E), Color(0xFF8A5CFF)))),
            contentAlignment = Alignment.Center,
        ) { Icon(IosIcons.Bubble, null, tint = Color.White, modifier = Modifier.size(58.dp)) }
        Spacer(Modifier.height(22.dp))
        Text("Welcome to Messages", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = c.label, textAlign = TextAlign.Center)
        Spacer(Modifier.height(30.dp))
        Feature(IosIcons.BubbleOutline, accent, "Texts and picture messages", "Send and receive SMS and MMS — photos, videos, files and group chats — on either SIM.")
        Feature(IosIcons.Bell, accent, "Reply from notifications", "Each conversation gets its own notification with a reply box and Mark as Read.")
        Feature(IosIcons.Block, accent, "Filter and block", "Keep unknown senders in their own list, and block numbers with the phone's own block list.")
        Feature(IosIcons.Lock, accent, "Private", "Lock the app with your fingerprint or face. Your messages stay on your phone.")
        Spacer(Modifier.height(10.dp))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (c.dark) Color(0xFF1C1C1E) else Color(0xFFF2F2F7)).padding(14.dp),
        ) {
            Text("About chat features", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.label)
            Spacer(Modifier.height(4.dp))
            Text(
                "Android only lets Google Messages and Samsung Messages use RCS chat (typing indicators, read receipts, " +
                    "high-quality media over Wi-Fi). Other apps can't, so Messages sends regular SMS and MMS. " +
                    "Your carrier's normal texting rates apply.",
                fontSize = 13.sp, color = c.secondary,
            )
        }
        Spacer(Modifier.weight(1f).heightIn(min = 24.dp))
        Box(
            Modifier.fillMaxWidth().height(52.dp).clip(CircleShape).background(accent).tap { ask() },
            contentAlignment = Alignment.Center,
        ) { Text("Set as Default Messages App", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
        Text(
            "Not Now", color = accent, fontSize = 17.sp,
            modifier = Modifier.padding(vertical = 14.dp).tap {
                // Reading only: Android lets other apps read texts, but only the default app gets new ones.
                readOnly.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.READ_CONTACTS, Manifest.permission.READ_PHONE_STATE))
            },
        )
        Text(
            "You can change the default app any time in Settings › Apps › Default apps.",
            fontSize = 12.sp, color = c.secondary, textAlign = TextAlign.Center,
            modifier = Modifier.padding(bottom = 18.dp),
        )
        LaunchedEffect(Unit) { if (MainActivity.isDefault(ctx) && RuntimePermissions.all { ctx.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) onDone(true) }
    }
}

@Composable
private fun Feature(icon: ImageVector, tint: Color, title: String, body: String) {
    val c = LocalIos.current
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.Top) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(34.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.label)
            Text(body, fontSize = 14.sp, color = c.secondary)
        }
    }
}
