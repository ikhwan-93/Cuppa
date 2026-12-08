package com.cuppa.coffee.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import com.cuppa.coffee.ui.theme.CuppaTarget
import com.cuppa.coffee.ui.theme.CuppaTheme

private const val ICON_BOX = 24f
private const val ICON_STROKE = 1.5f

/**
 * Builds one Lucide-geometry icon. The path data is the same string the web
 * app ships in `Icon.tsx`, parsed by Compose's own path-node parser, so the
 * two platforms cannot drift in stroke geometry. Colour is left black because
 * `CuppaIcon` tints the whole vector, exactly as `currentColor` does on web.
 */
private fun lucide(name: String, vararg paths: String, filled: Boolean = false): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = CuppaTarget.iconBox,
        defaultHeight = CuppaTarget.iconBox,
        viewportWidth = ICON_BOX,
        viewportHeight = ICON_BOX,
    ).apply {
        paths.forEach { data ->
            addPath(
                pathData = addPathNodes(data),
                fill = if (filled) SolidColor(Color.Black) else null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = ICON_STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()

/**
 * The checked-in icon subset. Doc 01: Lucide stroke geometry, 18-unit line icon
 * at 1.5 stroke in a 24-unit box, no emoji and no raster assets.
 */
object CuppaIcons {
    private const val HEART =
        "M19 14c1.49-1.46 3-3.21 3-5.5A5.5 5.5 0 0 0 16.5 3c-1.76 0-3 .5-4.5 2-1.5-1.5-2.74-2-4.5-2A5.5 5.5 0 0 0 2 8.5c0 2.3 1.5 4.05 3 5.5l7 7Z"

    val Alert by lazy {
        lucide("alert", "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18Z", "M12 8v4", "M12 16h.01")
    }
    val ArrowDown by lazy { lucide("arrow-down", "M12 5v14", "m19 12-7 7-7-7") }
    val ArrowLeft by lazy { lucide("arrow-left", "m12 19-7-7 7-7", "M19 12H5") }
    val ArrowUp by lazy { lucide("arrow-up", "m5 12 7-7 7 7", "M12 19V5") }
    val Check by lazy { lucide("check", "M20 6 9 17l-5-5") }
    val ChevronDown by lazy { lucide("chevron-down", "m6 9 6 6 6-6") }
    val ChevronRight by lazy { lucide("chevron-right", "m9 18 6-6-6-6") }
    val Clock by lazy { lucide("clock", "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18Z", "M12 7v5l3 2") }
    val Compass by lazy {
        lucide(
            "compass",
            "M12 22a10 10 0 1 0 0-20 10 10 0 0 0 0 20Z",
            "m16.24 7.76-2.12 6.36-6.36 2.12 2.12-6.36 6.36-2.12Z",
        )
    }
    val BookOpen by lazy {
        lucide(
            "book-open",
            "M12 7v14",
            "M3 18a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1h5a4 4 0 0 1 4 4 4 4 0 0 1 4-4h5a1 1 0 0 1 1 1v13a1 1 0 0 1-1 1h-6a3 3 0 0 0-3 3 3 3 0 0 0-3-3z",
        )
    }
    val Copy by lazy {
        lucide(
            "copy",
            "M8 8h12a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2V10a2 2 0 0 1 2-2Z",
            "M4 16a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2",
        )
    }
    val Download by lazy {
        lucide(
            "download",
            "M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4",
            "m7 10 5 5 5-5",
            "M12 15V3",
        )
    }
    val ExternalLink by lazy {
        lucide(
            "external-link",
            "M15 3h6v6",
            "M10 14 21 3",
            "M18 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h6",
        )
    }
    val Heart by lazy { lucide("heart", HEART) }
    val HeartFilled by lazy { lucide("heart-filled", HEART, filled = true) }
    val Minus by lazy { lucide("minus", "M5 12h14") }
    val Pause by lazy { lucide("pause", "M8 4v16", "M16 4v16") }
    val Pencil by lazy {
        lucide(
            "pencil",
            "M21.17 6.83a1 1 0 0 0-3.98-3.99L3.84 16.17a2 2 0 0 0-.5.83l-1.32 4.35a.5.5 0 0 0 .62.62l4.35-1.32a2 2 0 0 0 .83-.5Z",
            "m15 5 4 4",
        )
    }
    val Play by lazy { lucide("play", "M6 4v16l14-8Z") }
    val Sliders by lazy { lucide("sliders", "M3 6h4m4 0h10M3 12h10m4 0h4M3 18h6m4 0h8", "M7 3v6m6 0v6m-4 0v6") }
    val Plus by lazy { lucide("plus", "M5 12h14", "M12 5v14") }
    val RotateCcw by lazy {
        lucide(
            "rotate-ccw",
            "M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8",
            "M3 3v5h5",
        )
    }
    val Square by lazy { lucide("square", "M6 6h12v12H6Z") }
    val Trash by lazy {
        lucide(
            "trash",
            "M3 6h18",
            "M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6",
            "M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2",
            "M10 11v6",
            "M14 11v6",
        )
    }
    val Upload by lazy {
        lucide(
            "upload",
            "M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4",
            "m17 8-5-5-5 5",
            "M12 3v12",
        )
    }
    val X by lazy { lucide("x", "M18 6 6 18", "m6 6 12 12") }
}

/**
 * An 18-unit line icon in a 24-unit box, always decorative. When an icon is
 * the only content of a control, the control itself carries the label.
 */
@Composable
fun CuppaIcon(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    tint: Color = CuppaTheme.colors.ink,
) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = tint,
        modifier = modifier.size(CuppaTarget.icon),
    )
}
