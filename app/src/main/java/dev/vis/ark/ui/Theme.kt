package dev.vis.ark.ui

import android.content.Context
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.vis.ark.data.Prefs

private val ArkLight = lightColorScheme(
    primary = Color(0xFF8E3F63), onPrimary = Color.White, primaryContainer = Color(0xFFFFD8E6), onPrimaryContainer = Color(0xFF3A0020),
    secondary = Color(0xFF735760), onSecondary = Color.White, secondaryContainer = Color(0xFFFFD9E2), onSecondaryContainer = Color(0xFF2A151D),
    tertiary = Color(0xFF7C5635), onTertiary = Color.White, tertiaryContainer = Color(0xFFFFDCC2), onTertiaryContainer = Color(0xFF2E1500),
    background = Color(0xFFFFF8F8), onBackground = Color(0xFF22191C), surface = Color(0xFFFFF8F8), onSurface = Color(0xFF22191C),
    surfaceVariant = Color(0xFFF2DDE2), onSurfaceVariant = Color(0xFF514347), outline = Color(0xFF837377), outlineVariant = Color(0xFFD5C2C6),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFFF0F3), surfaceContainer = Color(0xFFFAEAED),
    surfaceContainerHigh = Color(0xFFF4E4E7), surfaceContainerHighest = Color(0xFFEEDEE2),
)

private val ArkDark = darkColorScheme(
    primary = Color(0xFFFFB0CD), onPrimary = Color(0xFF561D3A), primaryContainer = Color(0xFF722751), onPrimaryContainer = Color(0xFFFFD8E6),
    secondary = Color(0xFFE2BDC7), onSecondary = Color(0xFF422931), secondaryContainer = Color(0xFF5A3F48), onSecondaryContainer = Color(0xFFFFD9E2),
    tertiary = Color(0xFFEFBD94), onTertiary = Color(0xFF48290B), tertiaryContainer = Color(0xFF623F20), onTertiaryContainer = Color(0xFFFFDCC2),
    background = Color(0xFF191114), onBackground = Color(0xFFEFDFE2), surface = Color(0xFF191114), onSurface = Color(0xFFEFDFE2),
    surfaceVariant = Color(0xFF514347), onSurfaceVariant = Color(0xFFD5C2C6), outline = Color(0xFF9E8C91), outlineVariant = Color(0xFF514347),
    surfaceContainerLowest = Color(0xFF130C0E), surfaceContainerLow = Color(0xFF22191C), surfaceContainer = Color(0xFF261D20),
    surfaceContainerHigh = Color(0xFF31282A), surfaceContainerHighest = Color(0xFF3C3235),
)

/** True-black variant for OLED screens. Keeps accents, flattens every surface to black/near-black. */
private fun ColorScheme.oled() = copy(
    background = Color.Black, surface = Color.Black, surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF070707), surfaceContainer = Color(0xFF0E0E0E),
    surfaceContainerHigh = Color(0xFF161616), surfaceContainerHighest = Color(0xFF1F1F1F), surfaceBright = Color(0xFF262626),
    surfaceVariant = Color(0xFF1A1A1A),
)

@Composable
fun isAppDark(): Boolean = when {
    Prefs.themeMode == 1 -> false
    Prefs.themeMode == 2 -> true
    else -> isSystemInDarkTheme()
}

private val base = Typography()
private val ArkType = Typography(
    displayLarge = base.displayLarge.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.5).sp),
    displayMedium = base.displayMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-1).sp),
    displaySmall = base.displaySmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp),
    headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    titleSmall = base.titleSmall.copy(fontWeight = FontWeight.SemiBold),
    bodyLarge = base.bodyLarge, bodyMedium = base.bodyMedium, bodySmall = base.bodySmall,
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    labelMedium = base.labelMedium.copy(fontWeight = FontWeight.SemiBold),
    labelSmall = base.labelSmall,
)

/** Range of both interface sliders in Settings › Appearance. */
const val UI_SCALE_MIN = 0.75f
const val UI_SCALE_MAX = 1.25f

/** Apply Android's font scaling curve first, then compensate for Ark's layout density. */
internal class InterfaceDensity(private val system: Density, layout: Float, text: Float) : Density {
    private val scale = layout.coerceIn(UI_SCALE_MIN, UI_SCALE_MAX)
    private val ratio = text.coerceIn(UI_SCALE_MIN, UI_SCALE_MAX) / scale
    override val density = system.density * scale
    override val fontScale = system.fontScale * ratio
    override fun TextUnit.toDp(): Dp = with(system) { this@toDp.toDp() } * ratio
    override fun Dp.toSp(): TextUnit = with(system) { (this@toSp / ratio).toSp() }
}

/** The colour source in use (0 Ark's own, 1 the wallpaper's, 2 a custom colour): Android has wallpaper colours from 12 on. */
fun colorSource(): Int = Prefs.colorSource.let { if (it == 1 && Build.VERSION.SDK_INT < 31) 0 else it.coerceIn(0, 2) }

/** The pink Ark's own colours are built around. */
const val ARK_SEED = 0xFF8E3F63.toInt()

/**
 * The colours Settings › Appearance asks for. Ark's own are hand-tuned in the balanced palette style and
 * generated from [ARK_SEED] in the other two; the colour dialog passes [source], [seed] to preview a colour.
 */
fun arkScheme(
    ctx: Context, dark: Boolean, source: Int = colorSource(), seed: Int = Prefs.customSeed,
    style: Int = Prefs.paletteStyle, oled: Boolean = Prefs.oled,
): ColorScheme {
    val scheme = when {
        source == 2 -> SchemeGen.scheme(seed, dark, style).let { if (dark) it.unbrown() else it }
        source == 1 && Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        style == 0 -> if (dark) ArkDark else ArkLight
        else -> SchemeGen.scheme(ARK_SEED, dark, style)
    }
    return if (dark && oled) scheme.oled() else scheme
}

/** Does nothing: what haptic feedback is while it's switched off in Settings › Appearance. */
private object NoHaptics : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {}
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ArkTheme(content: @Composable () -> Unit) {
    val dark = isAppDark()
    val ctx = LocalContext.current
    // New wallpaper colours arrive as a configuration change.
    val config = LocalConfiguration.current
    val source = colorSource()
    val seed = Prefs.customSeed
    val style = Prefs.paletteStyle
    val oled = Prefs.oled
    val scheme = animateColorScheme(remember(dark, source, seed, style, oled, config) { arkScheme(ctx, dark, source, seed, style, oled) })
    val fontStyle = Prefs.fontStyle
    val fontRounded = Prefs.fontRounded
    val readingFont = Prefs.readingFont
    val lang = dev.vis.ark.Lang.code
    val typography = remember(fontStyle, fontRounded, readingFont, lang) { ArkFonts.worded(ArkFonts.typography(ArkType, fontStyle, fontRounded, readingFont), lang) }
    val r = Prefs.roundness
    MaterialExpressiveTheme(
        colorScheme = scheme,
        shapes = androidx.compose.material3.Shapes(
            extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(4.dp * r),
            small = androidx.compose.foundation.shape.RoundedCornerShape(8.dp * r),
            medium = androidx.compose.foundation.shape.RoundedCornerShape(12.dp * r),
            large = androidx.compose.foundation.shape.RoundedCornerShape(16.dp * r),
            extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(28.dp * r),
        ),
        motionScheme = if (Prefs.bouncy) MotionScheme.expressive() else MotionScheme.standard(),
        typography = typography,
    ) {
        val base = LocalDensity.current
        val layout = Prefs.uiScale
        val text = Prefs.uiTextScale
        val density = remember(base, layout, text) { InterfaceDensity(base, layout, text) }
        val haptics = if (Prefs.haptics) LocalHapticFeedback.current else NoHaptics
        // Always the same wrapper (even at 100%), so changing the size keeps open screens and their state.
        CompositionLocalProvider(LocalDensity provides density, LocalHapticFeedback provides haptics, content = content)
    }
}

private val SchemeSpec: AnimationSpec<Color> = tween(400, easing = FastOutSlowInEasing)

@Composable
private fun Color.animated(): Color = animateColorAsState(this, SchemeSpec, label = "role").value

/** Animates every colour role towards [target], so picking another colour sweeps through the whole interface. */
@Composable
private fun animateColorScheme(target: ColorScheme): ColorScheme = ColorScheme(
    primary = target.primary.animated(), onPrimary = target.onPrimary.animated(),
    primaryContainer = target.primaryContainer.animated(), onPrimaryContainer = target.onPrimaryContainer.animated(),
    inversePrimary = target.inversePrimary.animated(),
    secondary = target.secondary.animated(), onSecondary = target.onSecondary.animated(),
    secondaryContainer = target.secondaryContainer.animated(), onSecondaryContainer = target.onSecondaryContainer.animated(),
    tertiary = target.tertiary.animated(), onTertiary = target.onTertiary.animated(),
    tertiaryContainer = target.tertiaryContainer.animated(), onTertiaryContainer = target.onTertiaryContainer.animated(),
    background = target.background.animated(), onBackground = target.onBackground.animated(),
    surface = target.surface.animated(), onSurface = target.onSurface.animated(),
    surfaceVariant = target.surfaceVariant.animated(), onSurfaceVariant = target.onSurfaceVariant.animated(),
    surfaceTint = target.surfaceTint.animated(),
    inverseSurface = target.inverseSurface.animated(), inverseOnSurface = target.inverseOnSurface.animated(),
    error = target.error.animated(), onError = target.onError.animated(),
    errorContainer = target.errorContainer.animated(), onErrorContainer = target.onErrorContainer.animated(),
    outline = target.outline.animated(), outlineVariant = target.outlineVariant.animated(),
    scrim = target.scrim.animated(),
    surfaceBright = target.surfaceBright.animated(), surfaceDim = target.surfaceDim.animated(),
    surfaceContainer = target.surfaceContainer.animated(), surfaceContainerHigh = target.surfaceContainerHigh.animated(),
    surfaceContainerHighest = target.surfaceContainerHighest.animated(), surfaceContainerLow = target.surfaceContainerLow.animated(),
    surfaceContainerLowest = target.surfaceContainerLowest.animated(),
    primaryFixed = target.primaryFixed.animated(), primaryFixedDim = target.primaryFixedDim.animated(),
    onPrimaryFixed = target.onPrimaryFixed.animated(), onPrimaryFixedVariant = target.onPrimaryFixedVariant.animated(),
    secondaryFixed = target.secondaryFixed.animated(), secondaryFixedDim = target.secondaryFixedDim.animated(),
    onSecondaryFixed = target.onSecondaryFixed.animated(), onSecondaryFixedVariant = target.onSecondaryFixedVariant.animated(),
    tertiaryFixed = target.tertiaryFixed.animated(), tertiaryFixedDim = target.tertiaryFixedDim.animated(),
    onTertiaryFixed = target.onTertiaryFixed.animated(), onTertiaryFixedVariant = target.onTertiaryFixedVariant.animated(),
)

/** A corner radius scaled by Settings › Appearance › Corners. */
fun rd(v: Dp): Dp = v * Prefs.roundness

/**
 * What goes behind the status bar over a page that asks for [page]. With Ark in dark, a light one is left out: some
 * phones' own themes keep the clock and icons pale whatever an app asks for, and pale on light can't be read.
 */
fun barColor(page: Color?, dark: Boolean, own: Color): Color = page?.takeIf { !dark || !darkIconsOn(it) } ?: own

/** Whether dark icons are the ones that can be read on [bar]. */
fun darkIconsOn(bar: Color): Boolean = bar.luminance() > 0.35f

/** Colour of the home page's cards, by Settings › Appearance › Card style (0 filled, 1 outlined, 2 none). */
@Composable
fun homeCardColor(): Color = if (Prefs.cardStyle == 0) MaterialTheme.colorScheme.surfaceContainerLow else Color.Transparent

/** The outline of the home page's cards, for the outlined card style. */
@Composable
fun homeCardBorder(): BorderStroke? = if (Prefs.cardStyle == 1) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null

/**
 * Ark's logo (the two cards of the app icon) for the blank home page, in the theme's colours: the app icon itself
 * with Ark's own balanced pink, otherwise redrawn from the colour scheme in use, so a wallpaper, a custom colour
 * or a livelier palette colours the logo too.
 */
@Composable
fun arkLogoPainter(): androidx.compose.ui.graphics.painter.Painter {
    val cs = MaterialTheme.colorScheme
    return if (colorSource() == 0 && Prefs.paletteStyle == 0) androidx.compose.ui.res.painterResource(dev.vis.ark.R.drawable.ic_launcher_fg)
    else {
        // The icon is a light card with a dark mark in both themes: take the lighter and darker of the container pair.
        val a = cs.primaryContainer
        val b = cs.onPrimaryContainer
        val aLighter = (0.2126f * a.red + 0.7152f * a.green + 0.0722f * a.blue) >= (0.2126f * b.red + 0.7152f * b.green + 0.0722f * b.blue)
        val card = if (aLighter) a else b
        val mark = if (aLighter) b else a
        val back = cs.tertiary
        val image = remember(card, mark, back) {
            // The same paths as res/drawable/ic_launcher_fg.xml.
            androidx.compose.ui.graphics.vector.ImageVector.Builder(defaultWidth = 108.dp, defaultHeight = 108.dp, viewportWidth = 108f, viewportHeight = 108f).apply {
                addGroup(rotate = -14f, pivotX = 54f, pivotY = 54f)
                addPath(
                    androidx.compose.ui.graphics.vector.addPathNodes("M38,34h30a8,8 0 0 1 8,8v24a8,8 0 0 1 -8,8h-30a8,8 0 0 1 -8,-8v-24a8,8 0 0 1 8,-8z"),
                    fill = androidx.compose.ui.graphics.SolidColor(back), fillAlpha = 0.6f,
                )
                clearGroup()
                addGroup(rotate = 9f, pivotX = 54f, pivotY = 54f)
                addPath(
                    androidx.compose.ui.graphics.vector.addPathNodes("M42,38h28a8,8 0 0 1 8,8v22a8,8 0 0 1 -8,8h-28a8,8 0 0 1 -8,-8v-22a8,8 0 0 1 8,-8z"),
                    fill = androidx.compose.ui.graphics.SolidColor(card),
                )
                addPath(
                    androidx.compose.ui.graphics.vector.addPathNodes("M43,67 L54,47 L58,47 L69,67 L64.5,67 L56,51 L47.5,67 Z"),
                    fill = androidx.compose.ui.graphics.SolidColor(mark),
                )
                clearGroup()
            }.build()
        }
        androidx.compose.ui.graphics.vector.rememberVectorPainter(image)
    }
}
