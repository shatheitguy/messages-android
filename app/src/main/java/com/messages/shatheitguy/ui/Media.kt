package com.messages.shatheitguy.ui

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.messages.shatheitguy.data.Attachment
import com.messages.shatheitguy.data.MmsPdu
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Loads pictures and video frames for bubbles and thumbnails, with a memory cache. */
object Media {
    private val cache = object : LruCache<String, Bitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    fun load(ctx: Context, a: Attachment, maxPx: Int): Bitmap? {
        val key = "${a.uri}@$maxPx"
        cache.get(key)?.let { return it }
        val b = runCatching {
            if (a.isVideo) {
                MediaMetadataRetriever().use { r ->
                    r.setDataSource(ctx, a.uri)
                    r.getScaledFrameAtTime(1_000_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, maxPx, maxPx)
                }
            } else {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, a.uri)) { d, info, _ ->
                    val long = maxOf(info.size.width, info.size.height)
                    if (long > maxPx) {
                        val k = maxPx.toFloat() / long
                        d.setTargetSize((info.size.width * k).toInt().coerceAtLeast(1), (info.size.height * k).toInt().coerceAtLeast(1))
                    }
                    d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            }
        }.getOrNull() ?: return null
        cache.put(key, b)
        return b
    }

    /** Opens a video, file or contact card in another app. */
    fun open(ctx: Context, a: Attachment) {
        val i = Intent(Intent.ACTION_VIEW).setDataAndType(a.uri, a.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.startActivity(i) }.onFailure {
            android.widget.Toast.makeText(ctx, "No app can open this.", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    fun share(ctx: Context, a: Attachment) {
        val i = Intent(Intent.ACTION_SEND).setType(a.mime).putExtra(Intent.EXTRA_STREAM, a.uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        runCatching { ctx.startActivity(Intent.createChooser(i, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** Copies a photo or video into the phone's gallery (Pictures/Messages or Movies/Messages). */
    fun save(ctx: Context, a: Attachment): Boolean = runCatching {
        val video = a.isVideo
        val collection = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else if (a.isImage) MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        else MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val dir = if (video) Environment.DIRECTORY_MOVIES else if (a.isImage) Environment.DIRECTORY_PICTURES else Environment.DIRECTORY_DOWNLOADS
        val name = a.name?.takeIf { it.contains('.') } ?: "Messages_${System.currentTimeMillis()}.${MmsPdu.extensionFor(a.mime)}"
        val v = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, a.mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$dir/Messages")
        }
        val out = ctx.contentResolver.insert(collection, v) ?: return false
        ctx.contentResolver.openInputStream(a.uri)?.use { i -> ctx.contentResolver.openOutputStream(out)?.use { o -> i.copyTo(o) } } ?: return false
        true
    }.getOrDefault(false)
}

@Composable
fun rememberImage(a: Attachment, maxPx: Int): ImageBitmap? {
    val ctx = LocalContext.current
    val img by produceState<ImageBitmap?>(null, a.uri, maxPx) {
        value = withContext(Dispatchers.IO) { Media.load(ctx, a, maxPx)?.asImageBitmap() }
    }
    return img
}

/** Full-screen photo with pinch to zoom. */
@Composable
fun PhotoViewer(a: Attachment, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val nav = LocalNav.current
    val img = rememberImage(a, 2400)
    var scale by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val t = rememberTransformableState { z, p, _ ->
        scale = (scale * z).coerceIn(1f, 6f)
        pan = if (scale == 1f) androidx.compose.ui.geometry.Offset.Zero else pan + p
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (img == null) CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
            else Image(
                img, null,
                Modifier.fillMaxSize().transformable(t).graphicsLayer { scaleX = scale; scaleY = scale; translationX = pan.x; translationY = pan.y },
                contentScale = ContentScale.Fit,
            )
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassCircle(IosIcons.Close) { onClose() }
                Spacer(Modifier.weight(1f))
                GlassCircle(IosIcons.Download) { nav.toast(if (Media.save(ctx, a)) "Saved to Photos" else "Couldn't save.") }
                Spacer(Modifier.width(10.dp))
                GlassCircle(IosIcons.Share) { Media.share(ctx, a) }
            }
        }
    }
}
