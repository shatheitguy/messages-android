package com.messages.shatheitguy.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

private fun stroked(name: String, width: Float = 1.8f, block: PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        path(
            stroke = SolidColor(Color.Black), strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round, pathBuilder = block,
        )
    }.build()

private fun filled(name: String, block: PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black), pathBuilder = block)
    }.build()

private fun mixed(name: String, stroke: PathBuilder.() -> Unit, fill: PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        path(
            stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round, pathBuilder = stroke,
        )
        path(fill = SolidColor(Color.Black), pathBuilder = fill)
    }.build()

private fun PathBuilder.rrect(l: Float, t: Float, r: Float, b: Float, rad: Float) {
    moveTo(l + rad, t)
    lineTo(r - rad, t)
    arcTo(rad, rad, 0f, false, true, r, t + rad)
    lineTo(r, b - rad)
    arcTo(rad, rad, 0f, false, true, r - rad, b)
    lineTo(l + rad, b)
    arcTo(rad, rad, 0f, false, true, l, b - rad)
    lineTo(l, t + rad)
    arcTo(rad, rad, 0f, false, true, l + rad, t)
    close()
}

private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
    moveTo(cx - r, cy)
    arcTo(r, r, 0f, true, true, cx + r, cy)
    arcTo(r, r, 0f, true, true, cx - r, cy)
    close()
}

object IosIcons {
    val Library by lazy {
        stroked("library") {
            rrect(3f, 7f, 17.5f, 21f, 2.5f)
            moveTo(3.5f, 18f); lineTo(8f, 13.5f); lineTo(11f, 16.5f); lineTo(13f, 14.5f); lineTo(17f, 18.5f)
            circle(13f, 10.8f, 1.2f)
            moveTo(7f, 4f); lineTo(18.5f, 4f)
            arcTo(2.5f, 2.5f, 0f, false, true, 21f, 6.5f)
            lineTo(21f, 17f)
        }
    }
    val ForYou by lazy {
        mixed("foryou", stroke = { rrect(3f, 3f, 21f, 21f, 4.5f) }) {
            moveTo(12f, 17f)
            curveTo(6f, 13.2f, 7f, 7.5f, 9.6f, 7.5f)
            curveTo(10.8f, 7.5f, 11.6f, 8.2f, 12f, 9f)
            curveTo(12.4f, 8.2f, 13.2f, 7.5f, 14.4f, 7.5f)
            curveTo(17f, 7.5f, 18f, 13.2f, 12f, 17f)
            close()
        }
    }
    val Albums by lazy {
        stroked("albums") {
            rrect(3f, 8.5f, 21f, 21f, 2.5f)
            moveTo(5.5f, 5.5f); lineTo(18.5f, 5.5f)
            moveTo(8f, 2.8f); lineTo(16f, 2.8f)
        }
    }
    val Share by lazy {
        stroked("share") {
            moveTo(12f, 3f); lineTo(12f, 14.5f)
            moveTo(8.2f, 6.6f); lineTo(12f, 2.8f); lineTo(15.8f, 6.6f)
            moveTo(8.5f, 9.5f); lineTo(5.5f, 9.5f); lineTo(5.5f, 21f); lineTo(18.5f, 21f); lineTo(18.5f, 9.5f); lineTo(15.5f, 9.5f)
        }
    }
    val Trash by lazy {
        stroked("trash") {
            moveTo(4f, 6f); lineTo(20f, 6f)
            moveTo(9f, 6f); lineTo(9f, 3.8f); lineTo(15f, 3.8f); lineTo(15f, 6f)
            moveTo(6f, 6f); lineTo(7f, 20.5f); lineTo(17f, 20.5f); lineTo(18f, 6f)
            moveTo(10f, 10f); lineTo(10f, 17f)
            moveTo(14f, 10f); lineTo(14f, 17f)
        }
    }
    val Info by lazy {
        mixed("info", stroke = {
            circle(12f, 12f, 9f)
            moveTo(12f, 11f); lineTo(12f, 16.5f)
        }) { circle(12f, 7.7f, 1.1f) }
    }
    val Sliders by lazy {
        stroked("sliders") {
            moveTo(4f, 7f); lineTo(6.8f, 7f); moveTo(11.2f, 7f); lineTo(20f, 7f)
            circle(9f, 7f, 2.2f)
            moveTo(4f, 17f); lineTo(12.8f, 17f); moveTo(17.2f, 17f); lineTo(20f, 17f)
            circle(15f, 17f, 2.2f)
        }
    }
    val ChevronLeft by lazy { stroked("chevl", 2.3f) { moveTo(15f, 4.5f); lineTo(7.5f, 12f); lineTo(15f, 19.5f) } }
    val ChevronRight by lazy { stroked("chevr", 2.2f) { moveTo(9f, 4.5f); lineTo(16.5f, 12f); lineTo(9f, 19.5f) } }
    val Eye by lazy {
        stroked("eye") {
            moveTo(2.5f, 12f); quadTo(12f, 3f, 21.5f, 12f); quadTo(12f, 21f, 2.5f, 12f); close()
            circle(12f, 12f, 3f)
        }
    }
    val EyeSlash by lazy {
        stroked("eyeslash") {
            moveTo(2.5f, 12f); quadTo(12f, 3f, 21.5f, 12f); quadTo(12f, 21f, 2.5f, 12f); close()
            circle(12f, 12f, 3f)
            moveTo(4f, 4f); lineTo(20f, 20f)
        }
    }
    val Lock by lazy {
        mixed("lock", stroke = {
            moveTo(8.5f, 11f); lineTo(8.5f, 8f)
            arcTo(3.5f, 3.5f, 0f, false, true, 15.5f, 8f)
            lineTo(15.5f, 11f)
        }) { rrect(6f, 11f, 18f, 20.5f, 2f) }
    }
    val Video by lazy {
        stroked("video") {
            rrect(2.5f, 6.5f, 15.5f, 17.5f, 2.5f)
            moveTo(15.5f, 10.5f); lineTo(21f, 7.5f); lineTo(21f, 16.5f); lineTo(15.5f, 13.5f)
        }
    }
    val Selfie by lazy {
        stroked("selfie") {
            circle(12f, 9.5f, 3.5f)
            moveTo(5.5f, 20f); quadTo(12f, 12.5f, 18.5f, 20f)
            moveTo(3f, 7f); lineTo(3f, 3f); lineTo(7f, 3f)
            moveTo(17f, 3f); lineTo(21f, 3f); lineTo(21f, 7f)
        }
    }
    val Screenshot by lazy {
        stroked("screenshot") {
            rrect(6.5f, 2.5f, 17.5f, 21.5f, 2.5f)
            moveTo(9.2f, 9f); lineTo(9.2f, 6.5f); lineTo(11.5f, 6.5f)
            moveTo(14.8f, 15f); lineTo(14.8f, 17.5f); lineTo(12.5f, 17.5f)
        }
    }
    val Recording by lazy {
        mixed("recording", stroke = { circle(12f, 12f, 8.8f) }) { circle(12f, 12f, 4.2f) }
    }
    val Panorama by lazy {
        stroked("pano") {
            moveTo(2.5f, 6.5f); quadTo(12f, 4f, 21.5f, 6.5f); lineTo(21.5f, 17.5f)
            quadTo(12f, 15f, 2.5f, 17.5f); close()
        }
    }
    val Animated by lazy {
        stroked("animated") {
            rrect(3f, 9f, 15f, 21f, 2f)
            moveTo(6.5f, 6f); lineTo(16f, 6f); arcTo(2f, 2f, 0f, false, true, 18f, 8f); lineTo(18f, 17.5f)
            moveTo(10f, 3f); lineTo(19f, 3f); arcTo(2f, 2f, 0f, false, true, 21f, 5f); lineTo(21f, 14f)
        }
    }
    val Duplicate by lazy {
        stroked("dup") {
            rrect(3f, 7f, 16f, 21f, 2f)
            moveTo(7.5f, 3.5f); lineTo(18.5f, 3.5f); arcTo(2f, 2f, 0f, false, true, 20.5f, 5.5f); lineTo(20.5f, 16.5f)
        }
    }
    val Search by lazy {
        stroked("search", 2f) {
            circle(10.5f, 10.5f, 6.5f)
            moveTo(15.3f, 15.3f); lineTo(20.5f, 20.5f)
        }
    }
    val Filter by lazy {
        stroked("filter", 2f) {
            moveTo(4f, 7f); lineTo(20f, 7f)
            moveTo(7f, 12f); lineTo(17f, 12f)
            moveTo(10f, 17f); lineTo(14f, 17f)
        }
    }
    val Play by lazy { filled("play") { moveTo(7.5f, 4.5f); lineTo(19.5f, 12f); lineTo(7.5f, 19.5f); close() } }
    val Filters by lazy {
        stroked("filters", 1.6f) {
            circle(9f, 9.5f, 5f); circle(15f, 9.5f, 5f); circle(12f, 14.5f, 5f)
        }
    }
    val Crop by lazy {
        stroked("crop") {
            moveTo(6.5f, 2.5f); lineTo(6.5f, 17.5f); lineTo(21.5f, 17.5f)
            moveTo(2.5f, 6.5f); lineTo(17.5f, 6.5f); lineTo(17.5f, 21.5f)
        }
    }
    val Rotate by lazy {
        stroked("rotate") {
            rrect(4f, 10f, 15f, 21f, 2f)
            moveTo(10f, 3.5f); quadTo(19f, 3.5f, 19f, 11f)
            moveTo(16.5f, 8.8f); lineTo(19f, 11.3f); lineTo(21.5f, 8.8f)
        }
    }
    val Sun by lazy {
        stroked("sun") {
            circle(12f, 12f, 4f)
            moveTo(12f, 2.5f); lineTo(12f, 4.5f); moveTo(12f, 19.5f); lineTo(12f, 21.5f)
            moveTo(2.5f, 12f); lineTo(4.5f, 12f); moveTo(19.5f, 12f); lineTo(21.5f, 12f)
            moveTo(5.3f, 5.3f); lineTo(6.7f, 6.7f); moveTo(17.3f, 17.3f); lineTo(18.7f, 18.7f)
            moveTo(5.3f, 18.7f); lineTo(6.7f, 17.3f); moveTo(17.3f, 6.7f); lineTo(18.7f, 5.3f)
        }
    }
    val Contrast by lazy {
        mixed("contrast", stroke = { circle(12f, 12f, 8.5f) }) {
            moveTo(12f, 3.5f); arcTo(8.5f, 8.5f, 0f, false, true, 12f, 20.5f); close()
        }
    }
    val Drop by lazy {
        stroked("drop") {
            moveTo(12f, 3f)
            curveTo(12f, 3f, 5.5f, 10f, 5.5f, 14.5f)
            arcTo(6.5f, 6.5f, 0f, false, false, 18.5f, 14.5f)
            curveTo(18.5f, 10f, 12f, 3f, 12f, 3f)
            close()
        }
    }
    val Thermo by lazy {
        stroked("thermo") {
            moveTo(10f, 14.5f); lineTo(10f, 5f); arcTo(2f, 2f, 0f, false, true, 14f, 5f); lineTo(14f, 14.5f)
            arcTo(3.6f, 3.6f, 0f, true, true, 10f, 14.5f)
        }
    }
    val Logo by lazy {
        filled("logo") {
            circle(16f, 7.5f, 2.3f)
            moveTo(2.5f, 19.5f); lineTo(8.8f, 10.5f); lineTo(12.6f, 15.6f); lineTo(15.4f, 12.3f); lineTo(21.5f, 19.5f); close()
        }
    }

    val Home by lazy {
        stroked("home") {
            moveTo(3.5f, 11f); lineTo(12f, 3.8f); lineTo(20.5f, 11f)
            moveTo(5.8f, 9.2f); lineTo(5.8f, 20f); lineTo(18.2f, 20f); lineTo(18.2f, 9.2f)
            moveTo(10f, 20f); lineTo(10f, 14.5f); lineTo(14f, 14.5f); lineTo(14f, 20f)
        }
    }
    /** Two four-pointed sparkles: the Yeet (clean up) tab. */
    val Sparkle by lazy {
        stroked("sparkle") {
            moveTo(10f, 5.5f); quadTo(10.7f, 12.3f, 17.5f, 13f); quadTo(10.7f, 13.7f, 10f, 20.5f)
            quadTo(9.3f, 13.7f, 2.5f, 13f); quadTo(9.3f, 12.3f, 10f, 5.5f); close()
            moveTo(18f, 2.8f); quadTo(18.3f, 5.2f, 20.7f, 5.5f); quadTo(18.3f, 5.8f, 18f, 8.2f)
            quadTo(17.7f, 5.8f, 15.3f, 5.5f); quadTo(17.7f, 5.2f, 18f, 2.8f); close()
        }
    }
    val Photo by lazy {
        stroked("photo") {
            rrect(3f, 5f, 21f, 19f, 2.5f)
            moveTo(3.5f, 17f); lineTo(9f, 11.5f); lineTo(13f, 15.5f); lineTo(15.5f, 13f); lineTo(20.5f, 18f)
            circle(16f, 9f, 1.6f)
        }
    }
    val VideoCam by lazy {
        stroked("videocam") {
            rrect(2.5f, 6f, 15.5f, 18f, 2.5f)
            moveTo(15.5f, 10.5f); lineTo(21f, 7.5f); lineTo(21f, 16.5f); lineTo(15.5f, 13.5f)
        }
    }
    val Music by lazy {
        stroked("music") {
            moveTo(9f, 17.5f); lineTo(9f, 5.5f); lineTo(19f, 3.8f); lineTo(19f, 15.8f)
            circle(6.6f, 17.5f, 2.4f); circle(16.6f, 15.8f, 2.4f)
            moveTo(9f, 9f); lineTo(19f, 7.3f)
        }
    }
    val Package by lazy {
        stroked("package") {
            moveTo(12f, 3f); lineTo(20f, 7.5f); lineTo(20f, 16.5f); lineTo(12f, 21f); lineTo(4f, 16.5f); lineTo(4f, 7.5f); close()
            moveTo(4f, 7.5f); lineTo(12f, 12f); lineTo(20f, 7.5f)
            moveTo(12f, 12f); lineTo(12f, 21f)
        }
    }
    val Clock by lazy {
        stroked("clock") { circle(12f, 12f, 8.8f); moveTo(12f, 7f); lineTo(12f, 12f); lineTo(15.5f, 14f) }
    }
    val Folder by lazy {
        stroked("folder") {
            moveTo(3f, 7f); lineTo(3f, 18f)
            arcTo(1.8f, 1.8f, 0f, false, false, 4.8f, 19.8f); lineTo(19.2f, 19.8f)
            arcTo(1.8f, 1.8f, 0f, false, false, 21f, 18f); lineTo(21f, 9.2f)
            arcTo(1.8f, 1.8f, 0f, false, false, 19.2f, 7.4f); lineTo(11.5f, 7.4f); lineTo(9.6f, 5f); lineTo(4.8f, 5f)
            arcTo(1.8f, 1.8f, 0f, false, false, 3f, 6.8f)
        }
    }
    val FolderPlus by lazy {
        stroked("folderplus") {
            moveTo(3f, 7f); lineTo(3f, 18f)
            arcTo(1.8f, 1.8f, 0f, false, false, 4.8f, 19.8f); lineTo(19.2f, 19.8f)
            arcTo(1.8f, 1.8f, 0f, false, false, 21f, 18f); lineTo(21f, 9.2f)
            arcTo(1.8f, 1.8f, 0f, false, false, 19.2f, 7.4f); lineTo(11.5f, 7.4f); lineTo(9.6f, 5f); lineTo(4.8f, 5f)
            arcTo(1.8f, 1.8f, 0f, false, false, 3f, 6.8f)
            moveTo(12f, 10.5f); lineTo(12f, 16.5f); moveTo(9f, 13.5f); lineTo(15f, 13.5f)
        }
    }
    val More by lazy {
        filled("more") { circle(5.5f, 12f, 1.7f); circle(12f, 12f, 1.7f); circle(18.5f, 12f, 1.7f) }
    }
    val Phone by lazy {
        stroked("phone") { rrect(6.5f, 2.8f, 17.5f, 21.2f, 2.6f); moveTo(10.5f, 18.4f); lineTo(13.5f, 18.4f) }
    }
    val SdCard by lazy {
        stroked("sd") {
            moveTo(9f, 3f); lineTo(17f, 3f)
            arcTo(2f, 2f, 0f, false, true, 19f, 5f); lineTo(19f, 19f)
            arcTo(2f, 2f, 0f, false, true, 17f, 21f); lineTo(7f, 21f)
            arcTo(2f, 2f, 0f, false, true, 5f, 19f); lineTo(5f, 7f); close()
            moveTo(10f, 6f); lineTo(10f, 9f); moveTo(13f, 6f); lineTo(13f, 9f); moveTo(16f, 6f); lineTo(16f, 9f)
        }
    }
    val Download by lazy {
        stroked("download") { circle(12f, 12f, 8.8f); moveTo(12f, 7.5f); lineTo(12f, 16f); moveTo(8.5f, 12.8f); lineTo(12f, 16.3f); lineTo(15.5f, 12.8f) }
    }
    val Doc by lazy {
        stroked("doc") {
            moveTo(6f, 3f); lineTo(14f, 3f); lineTo(19f, 8f); lineTo(19f, 21f); lineTo(6f, 21f); close()
            moveTo(14f, 3f); lineTo(14f, 8f); lineTo(19f, 8f)
        }
    }
    val Move by lazy {
        stroked("move") {
            moveTo(3f, 7f); lineTo(3f, 18f)
            arcTo(1.8f, 1.8f, 0f, false, false, 4.8f, 19.8f); lineTo(19.2f, 19.8f)
            arcTo(1.8f, 1.8f, 0f, false, false, 21f, 18f); lineTo(21f, 9.2f)
            arcTo(1.8f, 1.8f, 0f, false, false, 19.2f, 7.4f); lineTo(11.5f, 7.4f); lineTo(9.6f, 5f); lineTo(4.8f, 5f)
            arcTo(1.8f, 1.8f, 0f, false, false, 3f, 6.8f)
            moveTo(8.5f, 13.5f); lineTo(15.5f, 13.5f); moveTo(12.8f, 10.8f); lineTo(15.5f, 13.5f); lineTo(12.8f, 16.2f)
        }
    }
    val Zip by lazy {
        stroked("zip") {
            rrect(5f, 3f, 19f, 21f, 2.5f)
            moveTo(12f, 3f); lineTo(12f, 5f); moveTo(12f, 7f); lineTo(12f, 9f); moveTo(12f, 11f); lineTo(12f, 13f)
            rrect(10.3f, 14f, 13.7f, 18f, 1f)
        }
    }
    val Tag by lazy {
        mixed("tag", {
            moveTo(3.5f, 4.8f); lineTo(3.5f, 11f); lineTo(12.8f, 20.3f)
            arcTo(1.5f, 1.5f, 0f, false, false, 14.9f, 20.3f); lineTo(20.3f, 14.9f)
            arcTo(1.5f, 1.5f, 0f, false, false, 20.3f, 12.8f); lineTo(11f, 3.5f); lineTo(4.8f, 3.5f)
            arcTo(1.3f, 1.3f, 0f, false, false, 3.5f, 4.8f)
        }) { circle(7.8f, 7.8f, 1.4f) }
    }
    val Pencil by lazy {
        stroked("pencil") { moveTo(4f, 20f); lineTo(5f, 15.5f); lineTo(16f, 4.5f); lineTo(19.5f, 8f); lineTo(8.5f, 19f); close(); moveTo(13.8f, 6.7f); lineTo(17.3f, 10.2f) }
    }
    val Copy by lazy {
        stroked("copy") { rrect(8.5f, 8.5f, 20f, 20f, 2.2f); moveTo(15.5f, 8.5f); lineTo(15.5f, 6f); arcTo(2f, 2f, 0f, false, false, 13.5f, 4f); lineTo(6f, 4f); arcTo(2f, 2f, 0f, false, false, 4f, 6f); lineTo(4f, 13.5f); arcTo(2f, 2f, 0f, false, false, 6f, 15.5f); lineTo(8.5f, 15.5f) }
    }
    val Sort by lazy {
        stroked("sort") { moveTo(7f, 4f); lineTo(7f, 20f); moveTo(3.5f, 16.5f); lineTo(7f, 20f); lineTo(10.5f, 16.5f); moveTo(17f, 20f); lineTo(17f, 4f); moveTo(13.5f, 7.5f); lineTo(17f, 4f); lineTo(20.5f, 7.5f) }
    }
    val Grid by lazy {
        stroked("grid") { rrect(4f, 4f, 10.5f, 10.5f, 1.5f); rrect(13.5f, 4f, 20f, 10.5f, 1.5f); rrect(4f, 13.5f, 10.5f, 20f, 1.5f); rrect(13.5f, 13.5f, 20f, 20f, 1.5f) }
    }
    val ListIcon by lazy {
        stroked("list") { moveTo(8.5f, 6f); lineTo(20f, 6f); moveTo(8.5f, 12f); lineTo(20f, 12f); moveTo(8.5f, 18f); lineTo(20f, 18f); circle(4.5f, 6f, 0.6f); circle(4.5f, 12f, 0.6f); circle(4.5f, 18f, 0.6f) }
    }
    val Check by lazy { stroked("check", 2.2f) { moveTo(5f, 12.5f); lineTo(10f, 17.5f); lineTo(19f, 6.5f) } }
    val Star by lazy {
        stroked("star") { moveTo(12f, 3.5f); lineTo(14.6f, 8.9f); lineTo(20.5f, 9.6f); lineTo(16.1f, 13.6f); lineTo(17.3f, 19.5f); lineTo(12f, 16.6f); lineTo(6.7f, 19.5f); lineTo(7.9f, 13.6f); lineTo(3.5f, 9.6f); lineTo(9.4f, 8.9f); close() }
    }
    val Usb by lazy {
        stroked("usb") {
            rrect(7f, 9f, 17f, 21f, 2f)
            moveTo(9f, 9f); lineTo(9f, 3f); lineTo(15f, 3f); lineTo(15f, 9f)
            moveTo(11f, 5.5f); lineTo(11f, 6.5f); moveTo(13f, 5.5f); lineTo(13f, 6.5f)
        }
    }
    val Server by lazy {
        stroked("server") {
            rrect(3.5f, 4f, 20.5f, 10.5f, 2f)
            rrect(3.5f, 13.5f, 20.5f, 20f, 2f)
            circle(7f, 7.25f, 0.6f); circle(7f, 16.75f, 0.6f)
            moveTo(11f, 7.25f); lineTo(17f, 7.25f); moveTo(11f, 16.75f); lineTo(17f, 16.75f)
        }
    }

    // ---------- Messages ----------
    val Bubble by lazy {
        filled("bubble") {
            moveTo(12f, 3f); curveTo(17.2f, 3f, 21.4f, 6.5f, 21.4f, 10.8f); curveTo(21.4f, 15.1f, 17.2f, 18.6f, 12f, 18.6f)
            curveTo(10.8f, 18.6f, 9.6f, 18.4f, 8.6f, 18.1f); curveTo(7.3f, 19.2f, 5.6f, 19.9f, 3.8f, 20f)
            curveTo(4.9f, 18.9f, 5.4f, 17.8f, 5.5f, 16.6f); curveTo(3.7f, 15.2f, 2.6f, 13.1f, 2.6f, 10.8f)
            curveTo(2.6f, 6.5f, 6.8f, 3f, 12f, 3f); close()
        }
    }
    val BubbleOutline by lazy {
        stroked("bubbleo") {
            moveTo(12f, 3.5f); curveTo(17f, 3.5f, 21f, 6.8f, 21f, 10.8f); curveTo(21f, 14.8f, 17f, 18.1f, 12f, 18.1f)
            curveTo(10.8f, 18.1f, 9.7f, 17.9f, 8.7f, 17.6f); curveTo(7.4f, 18.7f, 6f, 19.3f, 4.4f, 19.5f)
            curveTo(5.3f, 18.5f, 5.8f, 17.5f, 5.9f, 16.4f); curveTo(4.1f, 15f, 3f, 13f, 3f, 10.8f)
            curveTo(3f, 6.8f, 7f, 3.5f, 12f, 3.5f); close()
        }
    }
    val Compose by lazy {
        stroked("compose") {
            moveTo(11f, 4.5f); lineTo(6f, 4.5f)
            arcTo(2.5f, 2.5f, 0f, false, false, 3.5f, 7f); lineTo(3.5f, 18f)
            arcTo(2.5f, 2.5f, 0f, false, false, 6f, 20.5f); lineTo(17f, 20.5f)
            arcTo(2.5f, 2.5f, 0f, false, false, 19.5f, 18f); lineTo(19.5f, 13f)
            moveTo(18.2f, 3.3f); lineTo(20.7f, 5.8f); lineTo(12.5f, 14f); lineTo(9.3f, 14.7f); lineTo(10f, 11.5f); close()
        }
    }
    val Plus by lazy { stroked("plus", 2.2f) { moveTo(12f, 5f); lineTo(12f, 19f); moveTo(5f, 12f); lineTo(19f, 12f) } }
    val ArrowUp by lazy { stroked("arrowup", 2.6f) { moveTo(12f, 19f); lineTo(12f, 5.5f); moveTo(6.5f, 11f); lineTo(12f, 5.5f); lineTo(17.5f, 11f) } }
    val Close by lazy { stroked("close", 2.2f) { moveTo(6.5f, 6.5f); lineTo(17.5f, 17.5f); moveTo(17.5f, 6.5f); lineTo(6.5f, 17.5f) } }
    val Camera by lazy {
        stroked("camera") {
            moveTo(3f, 8.5f); arcTo(2f, 2f, 0f, false, true, 5f, 6.5f); lineTo(7.5f, 6.5f); lineTo(9f, 4f); lineTo(15f, 4f); lineTo(16.5f, 6.5f)
            lineTo(19f, 6.5f); arcTo(2f, 2f, 0f, false, true, 21f, 8.5f); lineTo(21f, 18f); arcTo(2f, 2f, 0f, false, true, 19f, 20f)
            lineTo(5f, 20f); arcTo(2f, 2f, 0f, false, true, 3f, 18f); close()
            circle(12f, 12.8f, 3.8f)
        }
    }
    val Smile by lazy {
        mixed("smile", stroke = {
            circle(12f, 12f, 9f)
            moveTo(8f, 14.2f); quadTo(12f, 18.2f, 16f, 14.2f)
        }) { circle(9f, 9.8f, 1.2f); circle(15f, 9.8f, 1.2f) }
    }
    val Pin by lazy {
        stroked("pin") {
            moveTo(9f, 3.5f); lineTo(15f, 3.5f); moveTo(10f, 3.5f); lineTo(10f, 9f); lineTo(6.5f, 13f); lineTo(17.5f, 13f); lineTo(14f, 9f); lineTo(14f, 3.5f)
            moveTo(12f, 13f); lineTo(12f, 20.5f)
        }
    }
    val PinSlash by lazy {
        stroked("pinslash") {
            moveTo(9f, 3.5f); lineTo(15f, 3.5f); moveTo(10f, 3.5f); lineTo(10f, 9f); lineTo(6.5f, 13f); lineTo(17.5f, 13f); lineTo(14f, 9f); lineTo(14f, 3.5f)
            moveTo(12f, 13f); lineTo(12f, 20.5f); moveTo(4f, 4f); lineTo(20f, 20f)
        }
    }
    val BellSlash by lazy {
        stroked("bellslash") {
            moveTo(6f, 17f); lineTo(6f, 11f); arcTo(6f, 6f, 0f, false, true, 18f, 11f); lineTo(18f, 17f); lineTo(19.5f, 18.5f); lineTo(4.5f, 18.5f); close()
            moveTo(10f, 21f); lineTo(14f, 21f); moveTo(3.5f, 3.5f); lineTo(20.5f, 20.5f)
        }
    }
    val Bell by lazy {
        stroked("bell") {
            moveTo(6f, 17f); lineTo(6f, 11f); arcTo(6f, 6f, 0f, false, true, 18f, 11f); lineTo(18f, 17f); lineTo(19.5f, 18.5f); lineTo(4.5f, 18.5f); close()
            moveTo(10f, 21f); lineTo(14f, 21f)
        }
    }
    val CheckCircle by lazy { stroked("checkcircle") { circle(12f, 12f, 9f); moveTo(8f, 12.4f); lineTo(10.8f, 15.1f); lineTo(16.1f, 9.3f) } }
    val PersonCircle by lazy {
        stroked("personcircle") {
            circle(12f, 12f, 9f); circle(12f, 10f, 3.1f)
            moveTo(6.4f, 18.4f); curveTo(7.6f, 16.1f, 9.6f, 15f, 12f, 15f); curveTo(14.4f, 15f, 16.4f, 16.1f, 17.6f, 18.4f)
        }
    }
    val Bubbles by lazy {
        stroked("bubbles") {
            moveTo(9.5f, 4.5f); curveTo(5.4f, 4.5f, 2.5f, 7f, 2.5f, 10f); curveTo(2.5f, 11.7f, 3.4f, 13.1f, 4.8f, 14.1f); lineTo(4.2f, 16.6f); lineTo(7.2f, 15.2f)
            moveTo(16.5f, 4.8f); curveTo(13.5f, 3.6f, 9.6f, 4.3f, 7.8f, 7f)
            moveTo(14.5f, 8.5f); curveTo(18.6f, 8.5f, 21.5f, 11f, 21.5f, 14f); curveTo(21.5f, 15.7f, 20.6f, 17.1f, 19.2f, 18.1f); lineTo(19.8f, 20.6f); lineTo(16.8f, 19.2f)
            curveTo(16.1f, 19.4f, 15.3f, 19.5f, 14.5f, 19.5f); curveTo(10.4f, 19.5f, 7.5f, 17f, 7.5f, 14f); curveTo(7.5f, 11f, 10.4f, 8.5f, 14.5f, 8.5f); close()
        }
    }
    val Person by lazy {
        filled("person") {
            circle(12f, 8f, 4.2f)
            moveTo(3.8f, 20.5f); curveTo(4.4f, 15.8f, 7.8f, 13.6f, 12f, 13.6f); curveTo(16.2f, 13.6f, 19.6f, 15.8f, 20.2f, 20.5f); close()
        }
    }
    val Block by lazy { stroked("block") { circle(12f, 12f, 8.8f); moveTo(5.8f, 5.8f); lineTo(18.2f, 18.2f) } }
    val Forward by lazy { stroked("forward") { moveTo(14f, 5f); lineTo(20f, 11f); lineTo(14f, 17f); moveTo(20f, 11f); lineTo(10f, 11f); arcTo(6f, 6f, 0f, false, false, 4f, 17f); lineTo(4f, 19f) } }
    val Reply by lazy { stroked("reply") { moveTo(10f, 5f); lineTo(4f, 11f); lineTo(10f, 17f); moveTo(4f, 11f); lineTo(14f, 11f); arcTo(6f, 6f, 0f, false, true, 20f, 17f); lineTo(20f, 19f) } }
    val Paperclip by lazy {
        stroked("clip") {
            moveTo(20f, 11.5f); lineTo(12.2f, 19.3f); arcTo(4.6f, 4.6f, 0f, false, true, 5.7f, 12.8f); lineTo(13.5f, 5f)
            arcTo(3f, 3f, 0f, false, true, 17.7f, 9.2f); lineTo(10f, 16.9f); arcTo(1.4f, 1.4f, 0f, false, true, 8f, 14.9f); lineTo(15f, 7.9f)
        }
    }
    val Sim by lazy {
        stroked("sim") {
            moveTo(9f, 3f); lineTo(17f, 3f); arcTo(2f, 2f, 0f, false, true, 19f, 5f); lineTo(19f, 19f); arcTo(2f, 2f, 0f, false, true, 17f, 21f)
            lineTo(7f, 21f); arcTo(2f, 2f, 0f, false, true, 5f, 19f); lineTo(5f, 7f); close()
            rrect(8.5f, 11f, 15.5f, 17.5f, 1.2f)
        }
    }
    val Exclaim by lazy {
        mixed("exclaim", stroke = { circle(12f, 12f, 9f); moveTo(12f, 7f); lineTo(12f, 13f) }) { circle(12f, 16.6f, 1.2f) }
    }
    val Envelope by lazy {
        stroked("envelope") { rrect(3f, 5.5f, 21f, 18.5f, 2.2f); moveTo(3.8f, 6.8f); lineTo(12f, 13f); lineTo(20.2f, 6.8f) }
    }
    val EnvelopeOpen by lazy {
        stroked("envopen") { moveTo(3f, 10f); lineTo(12f, 3.8f); lineTo(21f, 10f); lineTo(21f, 19f); lineTo(3f, 19f); close(); moveTo(3.5f, 10.5f); lineTo(12f, 15.5f); lineTo(20.5f, 10.5f) }
    }
    val Mic by lazy {
        stroked("mic") { rrect(9f, 3f, 15f, 14f, 3f); moveTo(5.5f, 11f); arcTo(6.5f, 6.5f, 0f, false, false, 18.5f, 11f); moveTo(12f, 17.5f); lineTo(12f, 21f) }
    }
    val Contact by lazy {
        stroked("contact") { circle(12f, 12f, 9f); circle(12f, 10f, 3f); moveTo(6.3f, 18.5f); quadTo(12f, 12.5f, 17.7f, 18.5f) }
    }
    val Link by lazy {
        stroked("link") {
            moveTo(10f, 14f); lineTo(14f, 10f)
            moveTo(9f, 7.5f); lineTo(11f, 5.5f); arcTo(3.9f, 3.9f, 0f, false, true, 18.5f, 13f); lineTo(16.5f, 15f)
            moveTo(15f, 16.5f); lineTo(13f, 18.5f); arcTo(3.9f, 3.9f, 0f, false, true, 5.5f, 11f); lineTo(7.5f, 9f)
        }
    }
}
