package dev.vis.ark.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import kotlin.math.ceil
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import dev.vis.ark.data.Prefs

/**
 * Settings › Appearance › Frosted glass (experimental): the bottom bar, the sheets and the find bar show a
 * blurred copy of what is behind them. Android 12 and newer only: that is where a layer can be blurred on
 * the GPU (RenderEffect). The web page has to be drawn through a TextureView for this, see ArkRoot.
 */
fun glassOn(): Boolean = Build.VERSION.SDK_INT >= 31 && Prefs.glass

/** What can show through glass: every [glassSource] on screen, back to front. Null while glass is off. */
class GlassState { internal val sources = mutableStateListOf<GlassSource>() }

internal class GlassSource(val layer: GraphicsLayer) { var coords: LayoutCoordinates? = null }

val LocalGlass = compositionLocalOf<GlassState?> { null }

/** How much of its own colour a glass panel keeps over the blur. */
private const val TINT = 0.55f

/** Range of Settings › Appearance › Glass strength. */
const val GLASS_MIN = 0.2f
const val GLASS_MAX = 1.4f

/** The growing blur of a fading panel: each band's share of the full blur, and where it comes in (from, to). */
private val BANDS = arrayOf(floatArrayOf(0.1f, 0f, 0.22f), floatArrayOf(0.28f, 0.18f, 0.45f), floatArrayOf(0.6f, 0.4f, 0.7f), floatArrayOf(1f, 0.62f, 0.95f))

/**
 * How much smaller than the screen glass is worked out: a blurred picture has no detail to lose, and at a quarter
 * of the size it is a sixteenth of the work. The start of a fade is hardly blurred at all, so it keeps more.
 */
private const val SMALL = 0.25f
private const val SHARP = 0.5f

/** Marks content that glass panels in front of it may blur. Costs one extra layer, and nothing while glass is off. */
@Composable
fun Modifier.glassSource(): Modifier {
    val state = LocalGlass.current ?: return this
    val layer = rememberGraphicsLayer()
    val src = remember(layer) { GlassSource(layer) }
    DisposableEffect(state, src) {
        state.sources += src
        onDispose { state.sources -= src }
    }
    return this
        .onGloballyPositioned { src.coords = it }
        .drawWithContent {
            // Recorded once and drawn from there: the glass panels draw this same layer again, blurred, so
            // a page that scrolls or plays a video shows through live without anything being re-recorded.
            layer.record { this@drawWithContent.drawContent() }
            drawLayer(layer)
        }
}

/**
 * A panel's background: [color], or with frosted glass on, a blur of what is behind it tinted with [color].
 * [frame] is read while drawing: a panel moved by an animation that doesn't lay it out again (a sheet sliding
 * in) passes the animation's value, so the blur follows it. With [fade], the glass reaches that far above the
 * panel and thins out over its whole height, full at the bottom and nothing at the top, so the panel has no
 * top edge ([shape] is then not applied).
 */
@Composable
fun Modifier.glass(color: Color, shape: Shape, fade: (() -> Dp)? = null, frame: () -> Float = { 0f }): Modifier {
    val state = LocalGlass.current ?: return this.background(color, shape)
    val layer = rememberGraphicsLayer()
    val base = androidx.compose.material3.MaterialTheme.colorScheme.surface
    val more = listOf(rememberGraphicsLayer(), rememberGraphicsLayer(), rememberGraphicsLayer())
    val steps = listOf(more[0], more[1], more[2], layer)
    // What is behind the panel, drawn once per frame however many blurs are made of it.
    val behind = rememberGraphicsLayer()
    val mix = rememberGraphicsLayer()
    // Settings › Appearance › Glass strength: weaker glass blurs less and keeps less of its own colour.
    val strength = Prefs.glassStrength.coerceIn(GLASS_MIN, GLASS_MAX)
    val blur = with(LocalDensity.current) { 22.dp.toPx() } * strength
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var at by remember { mutableStateOf(Offset.Zero) }
    return this
        .onGloballyPositioned { coords = it; at = it.positionInRoot() }
        .then(if (fade != null) Modifier else Modifier.clip(shape))
        .drawBehind {
            frame(); at
            // Read here, not while composing: a bar that slides away takes its fade with it frame by frame.
            val fadePx = fade?.invoke()?.toPx() ?: 0f
            if (size.height + fadePx < 1f) return@drawBehind
            val me = coords?.takeIf { it.isAttached }?.positionInRoot() ?: at
            val full = androidx.compose.ui.geometry.Size(size.width, size.height + fadePx)
            val tint = color.copy(alpha = color.alpha * (TINT * strength).coerceAtMost(0.8f))
            val tall = size.height
            fun small(by: Float) = IntSize(ceil(full.width * by).toInt(), ceil(full.height * by).toInt())
            fun GraphicsLayer.shoot(by: Float) = record(small(by)) {
                drawRect(base)
                for (s in state.sources) {
                    val c = s.coords?.takeIf { it.isAttached } ?: continue
                    val p = c.positionInRoot() - me
                    scale(by, by, Offset.Zero) { translate(p.x, p.y + fadePx) { drawLayer(s.layer) } }
                }
            }
            fun DrawScope.show(l: GraphicsLayer, by: Float) = scale(1 / by, 1 / by, Offset.Zero) { drawLayer(l) }
            if (fadePx <= 0f) {
                layer.renderEffect = BlurEffect(blur * SMALL, blur * SMALL, TileMode.Clamp)
                layer.compositingStrategy = CompositingStrategy.Offscreen
                layer.shoot(SMALL)
                // A blur spills over its own edges: without this it covers the page's last line, right above the bar.
                clipRect { show(layer, SMALL) }
                drawRect(tint)
                return@drawBehind
            }
            // A blur that grows: four copies, each blurred more than the one before and each starting further
            // down, so the page goes from sharp at the top to fully frosted at the bottom with no edge anywhere.
            behind.compositingStrategy = CompositingStrategy.Offscreen
            behind.shoot(SHARP)
            steps.forEachIndexed { i, l ->
                val by = if (i == 0) SHARP else SMALL
                val (share, from, to) = BANDS[i]
                l.renderEffect = BlurEffect(blur * share * by, blur * share * by, TileMode.Clamp)
                l.compositingStrategy = CompositingStrategy.Offscreen
                l.record(small(by)) {
                    if (by == SHARP) drawLayer(behind) else scale(by / SHARP, by / SHARP, Offset.Zero) { drawLayer(behind) }
                    // Nothing of this band above `from`, all of it below `to` (fractions of the height).
                    drawRect(Brush.verticalGradient(from to Color.Transparent, to to Color.Black), blendMode = BlendMode.DstIn)
                }
            }
            // All but the first band go on top of each other small, so the screen itself is painted over just once.
            mix.compositingStrategy = CompositingStrategy.Offscreen
            mix.record(small(SMALL)) {
                for (i in 1..steps.lastIndex) drawLayer(steps[i])
                // The colour is all there as far down as the panel is high.
                drawRect(Brush.verticalGradient(0.1f to Color.Transparent, 1f to tint, endY = tall * SMALL))
            }
            translate(0f, -fadePx) {
                // The second band covers the rest of the first.
                clipRect(bottom = full.height * BANDS[1][2] + blur * BANDS[1][0], right = full.width) { show(steps[0], SHARP) }
                clipRect(bottom = full.height, right = full.width) { show(mix, SMALL) }
            }
        }
}

/** True inside a glass panel (a sheet): what sits in it goes see-through with [glassy]. */
val LocalInGlass = compositionLocalOf { false }

/**
 * This colour for a button or field that sits inside a panel: as it is, or inside a glass panel mostly
 * see-through, so the panel's blur carries on through it and nothing in the panel is a solid block.
 */
val Color.glassy: Color
    @Composable @androidx.compose.runtime.ReadOnlyComposable
    get() = if (LocalInGlass.current) copy(alpha = alpha * 0.4f) else this
