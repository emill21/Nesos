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

// The app's Material 3 Expressive pieces: shaped icons, wavy progress,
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

/** How much room tab content leaves at the bottom so the floating bar never covers the last item. */
val FloatingBarSpace = 104.dp

/** The floating bottom bar: icons on a tonal pill, with the open tab's name on a filled one. */
@Composable
fun FloatingBar(tabs: List<Tab>, selected: Tab, modifier: Modifier = Modifier, onPick: (Tab) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(34.dp),
        color = scheme.surfaceContainerHighest,
        contentColor = scheme.onSurface,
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
                    contentColor = if (on) scheme.onPrimary else scheme.onSurface,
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

