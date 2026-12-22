package com.emill21.nesos

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

// The app's Material 3 Expressive pieces: shaped icons, wavy progress, connected buttons,
// segmented lists and the floating bottom bar.

/** One of the island's own icon shapes (cookie, clover, sunny…) as a Compose shape. */
class GlyphShape(private val name: String) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val p = android.graphics.Path()
        Shapes.path(name, android.graphics.RectF(0f, 0f, size.width, size.height), p)
        return Outline.Generic(p.asComposePath())
    }
}

private val badgeShapes = listOf("clover", "sunny", "flower", "circle", "cookie")

/** An icon on a tonal, shaped badge. [index] picks the shape and color, so lists vary. */
@Composable
fun ShapedIcon(icon: ImageVector, index: Int, size: Dp = 46.dp) {
    val scheme = MaterialTheme.colorScheme
    val warm = index % 2 == 1
    Box(
        Modifier.size(size).background(
            if (warm) scheme.tertiaryContainer else scheme.primaryContainer,
            GlyphShape(badgeShapes[index % badgeShapes.size]),
        ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon, contentDescription = null,
            tint = if (warm) scheme.onTertiaryContainer else scheme.onPrimaryContainer,
            modifier = Modifier.size(size * 0.48f),
        )
    }
}

/** One row of a segmented list: big outer corners, small ones between rows. */
@Composable
fun SegRow(
    index: Int,
    count: Int,
    icon: ImageVector,
    title: String,
    subtitle: String,
    badge: Int = index,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val top = if (index == 0) 26.dp else 6.dp
    val bottom = if (index == count - 1) 26.dp else 6.dp
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom),
        color = scheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.heightIn(min = 70.dp).padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ShapedIcon(icon, badge)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (subtitle.isNotEmpty()) {
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
            }
            trailing()
        }
    }
}

/**
 * A wavy progress line. The played part ripples along while [moving]; tap anywhere to jump
 * there when [onSeek] is given.
 */
@Composable
fun WavyProgress(
    fraction: Float,
    moving: Boolean,
    color: Color,
    track: Color,
    modifier: Modifier = Modifier,
    onSeek: ((Float) -> Unit)? = null,
) {
    val seek by rememberUpdatedState(onSeek)
    // Only runs an animation while music plays, so a paused card costs nothing.
    val phase = if (moving) {
        val t = rememberInfiniteTransition(label = "wave")
        val v by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "phase")
        v
    } else 0f
    Canvas(
        modifier.fillMaxWidth().height(24.dp).then(
            if (onSeek == null) Modifier else Modifier.pointerInput(Unit) {
                detectTapGestures { o -> seek?.invoke((o.x / size.width).coerceIn(0f, 1f)) }
            },
        ),
    ) {
        val stroke = 4.dp.toPx()
        val cy = size.height / 2
        val amp = 3.4.dp.toPx()
        val wl = 27.dp.toPx()
        val gap = 7.dp.toPx()
        val x0 = stroke / 2
        val end = x0 + (size.width - stroke) * fraction.coerceIn(0f, 1f)
        val waveEnd = end - gap
        if (waveEnd > x0) {
            val path = Path()
            var x = x0
            var first = true
            while (x <= waveEnd) {
                val y = cy + amp * sin(2 * PI.toFloat() * (x / wl - phase))
                if (first) path.moveTo(x, y) else path.lineTo(x, y)
                first = false
                x += 2f
            }
            drawPath(path, color, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        if (end + gap < size.width - stroke / 2) {
            drawLine(track, Offset(end + gap, cy), Offset(size.width - stroke / 2, cy), stroke, StrokeCap.Round)
        }
        val h = 16.dp.toPx()
        drawRoundRect(color, Offset(end - stroke / 2, cy - h / 2), Size(stroke, h), CornerRadius(stroke / 2))
    }
}

/** Buttons joined into one strip; the picked one turns into a full pill. */
@Composable
fun ConnectedButtons(options: List<Pair<String, ImageVector?>>, selected: Int, modifier: Modifier = Modifier, height: Dp = 48.dp, onPick: (Int) -> Unit) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        options.forEachIndexed { i, (name, icon) ->
            ConnectedButton(name, icon, i == selected, i == 0, i == options.size - 1, height) { onPick(i) }
        }
    }
}

@Composable
private fun RowScope.ConnectedButton(name: String, icon: ImageVector?, on: Boolean, first: Boolean, last: Boolean, height: Dp, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val start by animateDpAsState(if (on || first) height / 2 else 8.dp, spring(stiffness = 500f), label = "start")
    val end by animateDpAsState(if (on || last) height / 2 else 8.dp, spring(stiffness = 500f), label = "end")
    val bg by animateColorAsState(if (on) scheme.primary else scheme.surfaceContainerHighest, label = "bg")
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end),
        color = bg,
        contentColor = if (on) scheme.onPrimary else scheme.onSurface,
        modifier = Modifier.weight(1f).heightIn(min = height).semantics { this.selected = on },
    ) {
        Row(
            Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(19.dp))
            Text(name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** How much room tab content leaves at the bottom so the floating bar never covers the last item. */
val FloatingBarSpace = 104.dp

/** The floating bottom bar: icons on a tonal pill, with the open tab's name on a filled one. */
@Composable
fun FloatingBar(tabs: List<Tab>, selected: Tab, modifier: Modifier = Modifier, onPick: (Tab) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(34.dp),
        color = scheme.primaryContainer,
        contentColor = scheme.onPrimaryContainer,
        shadowElevation = 8.dp,
        modifier = modifier.navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 14.dp).widthIn(max = 420.dp).height(68.dp),
    ) {
        Row(Modifier.fillMaxWidth().fillMaxHeight().padding(horizontal = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            tabs.forEach { t ->
                val on = t == selected
                val bg by animateColorAsState(if (on) scheme.primary else Color.Transparent, tween(220), label = "tab")
                Surface(
                    onClick = { onPick(t) },
                    shape = RoundedCornerShape(27.dp),
                    color = bg,
                    contentColor = if (on) scheme.onPrimary else scheme.onPrimaryContainer,
                    modifier = Modifier.height(54.dp).semantics {
                        this.selected = on
                        if (!on) contentDescription = t.label
                    },
                ) {
                    Row(Modifier.padding(horizontal = 17.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(t.icon, contentDescription = null, modifier = Modifier.size(24.dp))
                        AnimatedVisibility(
                            visible = on,
                            enter = expandHorizontally(spring(dampingRatio = 0.8f, stiffness = 400f)) + fadeIn(),
                            exit = shrinkHorizontally(tween(180)) + fadeOut(tween(90)),
                        ) {
                            Text(
                                t.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                                maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 9.dp, end = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A mountain scene in the colors of the phone's wallpaper, behind the customizer's preview. */
@Composable
fun WallpaperScene(night: Boolean, modifier: Modifier = Modifier) {
    val primary = MaterialTheme.colorScheme.primary
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(primary.toArgb(), hsv)
    // A gray wallpaper stays gray; otherwise keep the hue and set the depth ourselves.
    val k = if (hsv[1] < 0.08f) 0.15f else 1f
    fun c(s: Float, v: Float) = Color(android.graphics.Color.HSVToColor(floatArrayOf(hsv[0], s * k, v)))
    val sky = if (night) c(0.75f, 0.44f) else c(0.22f, 0.96f)
    val far = if (night) c(0.55f, 0.68f) else c(0.40f, 0.84f)
    val near = if (night) c(0.76f, 0.32f) else c(0.55f, 0.62f)
    val snow = if (night) c(0.10f, 1f) else Color.White
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        fun ridge(col: Color, vararg pts: Float) {
            val p = Path()
            p.moveTo(0f, h)
            for (i in pts.indices step 2) p.lineTo(w * pts[i], h * pts[i + 1])
            p.lineTo(w, h)
            p.close()
            drawPath(p, col)
        }
        drawRect(sky)
        if (night) {
            val stars = floatArrayOf(.08f, .30f, .17f, .16f, .42f, .10f, .62f, .24f, .80f, .14f, .93f, .32f)
            for (i in stars.indices step 2) drawCircle(snow, 1.2.dp.toPx(), Offset(w * stars[i], h * stars[i + 1]))
        }
        ridge(far, 0f, .74f, .20f, .50f, .34f, .62f, .57f, .38f, .78f, .58f, 1f, .46f)
        val cap = Path()
        cap.moveTo(w * .57f, h * .38f)
        cap.lineTo(w * .64f, h * .447f)
        cap.lineTo(w * .595f, h * .485f)
        cap.lineTo(w * .56f, h * .45f)
        cap.lineTo(w * .52f, h * .495f)
        cap.lineTo(w * .487f, h * .467f)
        cap.close()
        drawPath(cap, snow)
        ridge(near, 0f, .86f, .26f, .70f, .52f, .82f, .80f, .68f, 1f, .78f)
    }
}
