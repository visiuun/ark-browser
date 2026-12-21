@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package dev.vis.ark.ui

import android.os.Build
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.RoundedPolygon
import dev.vis.ark.browser.Engine
import dev.vis.ark.data.Prefs
import dev.vis.ark.t

/** Preset colours for a custom theme, each drawn in its own shape. */
private val Presets = listOf(
    0xFFFF3300, 0xFFFF7A1A, 0xFFFFB000, 0xFFE0C200,
    0xFF7CB342, 0xFF2EA05A, 0xFF00968A, 0xFF00ACC1,
    0xFF3D8BEA, 0xFF2F55D4, 0xFFE84A7F, 0xFF5F6B78,
).map { it.toInt() }

private val PresetShapes: List<RoundedPolygon> = listOf(
    MaterialShapes.Cookie9Sided, MaterialShapes.Flower, MaterialShapes.Sunny, MaterialShapes.Gem,
    MaterialShapes.Clover4Leaf, MaterialShapes.Cookie7Sided, MaterialShapes.Cookie6Sided, MaterialShapes.SoftBurst,
    MaterialShapes.Pentagon, MaterialShapes.Cookie12Sided, MaterialShapes.Clover8Leaf, MaterialShapes.Diamond,
)

/** Settings › Appearance: theme, colours, app icon, font, layout, effects and how websites look. */
@Composable
fun AppearanceScreen(onBack: () -> Unit, onSites: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val view = LocalView.current
    fun tick() = haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
    fun flip(on: Boolean) = haptics.performHapticFeedback(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
    fun apply() = Engine.applySettings()
    var customOpen by remember { mutableStateOf(false) }
    var webColourOpen by remember { mutableStateOf(false) }
    val wallpaper = Build.VERSION.SDK_INT >= 31
    val source = colorSource()
    val webRows = if (Prefs.webLook == 2) 6 else 5
    val effectRows = if (Build.VERSION.SDK_INT < 31) 2 else if (Prefs.glass) 5 else 3

    FullScreen("Appearance".t, onBack) {
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 48.dp), modifier = Modifier.navigationBarsPadding()) {
            item { SectionLabel("Theme".t) }
            item {
                LookChoice("Theme".t, Sym.Contrast, MaterialShapes.Cookie4Sided, 0, 2, listOf("System".t, "Light".t, "Dark".t), Prefs.themeMode) {
                    tick(); Prefs.themeMode = it; apply()
                }
            }
            item {
                LookSwitch("OLED black".t, "Pure black in dark mode — saves battery on OLED screens".t, Sym.DarkMode, MaterialShapes.Cookie9Sided, 1, 2, Prefs.oled) {
                    flip(it); Prefs.oled = it; apply()
                }
            }

            item { SectionLabel("Colour".t) }
            item {
                val sources = if (wallpaper) listOf(0, 1, 2) else listOf(0, 2)
                LookChoice(
                    "Colour source".t, Sym.Palette, MaterialShapes.Flower, 0, 4,
                    sources.map { when (it) { 0 -> "Ark"; 1 -> "Wallpaper".t; else -> "Custom".t } }, sources.indexOf(source),
                    subtitle = when (source) {
                        0 -> "Ark pink".t
                        1 -> "Material You: colours from your wallpaper".t
                        else -> "Your own colour, below".t
                    },
                ) { tick(); Prefs.colorSource = sources[it] }
            }
            item { PresetRow(if (source == 2) Prefs.customSeed else null, 1, 4) { tick(); Prefs.customSeed = it; Prefs.colorSource = 2 } }
            item {
                LookAction(
                    "Custom colour…".t, "#%06X".format(Prefs.customSeed and 0xFFFFFF), Sym.Colorize, MaterialShapes.Gem, 2, 4,
                    trailing = { Box(Modifier.size(28.dp).clip(CircleShape).background(Color(Prefs.customSeed))) },
                ) { customOpen = true }
            }
            item {
                LookChoice(
                    "Palette style".t, Sym.Gradient, MaterialShapes.SoftBurst, 3, 4,
                    listOf("Balanced".t, "Vibrant".t, "Expressive".t), Prefs.paletteStyle,
                    subtitle = "How colourful Ark's own and custom themes are".t,
                    enabled = source != 1,
                ) { tick(); Prefs.paletteStyle = it }
            }

            item { SectionLabel("App icon".t) }
            item { IconPicker { haptics.performHapticFeedback(HapticFeedbackType.Confirm); Prefs.appIcon = it } }

            item { SectionLabel("Text".t) }
            item {
                LookChoice(
                    "Font style".t, Sym.TextFields, MaterialShapes.Square, 0, 4,
                    listOf("System".t, "Flex", "Chunky".t, "Tall".t), Prefs.fontStyle,
                    subtitle = when {
                        Prefs.readingFont != 0 -> "Replaced by the reading font".t
                        Prefs.fontStyle == 0 -> "Your phone's own font".t
                        else -> "Google Sans Flex"
                    },
                ) { tick(); Prefs.fontStyle = it }
            }
            item {
                val flex = Prefs.fontStyle != 0 && Prefs.readingFont == 0
                LookChoice(
                    "Edges".t, Sym.RoundedCorner, MaterialShapes.Cookie6Sided, 1, 4,
                    listOf("Sharp".t, "Rounded".t), if (Prefs.fontRounded) 1 else 0,
                    subtitle = if (flex) null else "Google Sans Flex", enabled = flex,
                ) { tick(); Prefs.fontRounded = it == 1 }
            }
            item { FontSample(2, 4) }
            item {
                LookChoice(
                    "Reading font".t, Sym.Accessibility, MaterialShapes.Circle, 3, 4,
                    listOf("None".t, "Lexend", "Dyslexic".t), Prefs.readingFont,
                    subtitle = "Lexend and OpenDyslexic are designed for easier reading".t,
                ) { tick(); Prefs.readingFont = it }
            }

            item { SectionLabel("Layout".t) }
            item {
                LookChoice(
                    "Card style".t, Sym.Dashboard, MaterialShapes.Square, 0, 4,
                    listOf("Filled".t, "Outlined".t, "Plain".t), Prefs.cardStyle,
                    subtitle = "The cards on Ark's home page".t,
                ) { tick(); Prefs.cardStyle = it }
            }
            item {
                LookSlider(
                    "Corners".t, Sym.Shapes, MaterialShapes.Cookie12Sided, 1, 4, Prefs.roundness, 0.4f..1.6f, step = 0.1f,
                ) { Prefs.roundness = it }
            }
            item {
                LookSlider(
                    "Interface size".t, Sym.AspectRatio, MaterialShapes.Pill, 2, 4, Prefs.uiScale, UI_SCALE_MIN..UI_SCALE_MAX, step = 0.05f, ticks = true,
                    caption = "Ark's bars, menus, settings and tabs, without changing your other apps. Websites keep their own zoom.".t,
                    onRelease = true,
                ) { Prefs.uiScale = it }
            }
            item {
                LookSlider(
                    "Interface text size".t, Sym.FormatSize, MaterialShapes.Clover4Leaf, 3, 4, Prefs.uiTextScale, UI_SCALE_MIN..UI_SCALE_MAX, step = 0.05f, ticks = true,
                    onRelease = true,
                ) { Prefs.uiTextScale = it }
            }

            item { SectionLabel("Effects".t) }
            item {
                LookSwitch(
                    "Bouncy animations".t, "Springy, playful motion. Off: calmer, standard motion".t,
                    Sym.Animation, MaterialShapes.Sunny, 0, effectRows, Prefs.bouncy,
                ) { flip(it); Prefs.bouncy = it }
            }
            item {
                LookSwitch(
                    "Haptic feedback".t, "A light vibration on long-presses, swipes and choices".t,
                    Sym.Vibration, MaterialShapes.Clover8Leaf, 1, effectRows, Prefs.haptics,
                ) {
                    // Switching it on is felt straight away: this screen's own haptics are still off at that moment.
                    if (it) view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                    Prefs.haptics = it
                }
            }

            // Blurring needs Android 12; older phones don't get the switch.
            if (Build.VERSION.SDK_INT >= 31) item {
                LookSwitch(
                    "Frosted glass".t, "Experimental. Bars and menus blur what's behind them. Pages can scroll less smoothly, and protected or HDR video may not play.".t,
                    Sym.WaterDrop, MaterialShapes.Gem, 2, effectRows, Prefs.glass,
                ) { flip(it); Prefs.glass = it }
            }
            if (glassOn()) item {
                LookSwitch(
                    "Gradient glass".t, "The bar's glass thins out upwards until the page shows through clearly".t,
                    Sym.Gradient, MaterialShapes.SoftBurst, 3, effectRows, Prefs.glassFade,
                ) { flip(it); Prefs.glassFade = it }
            }
            if (glassOn()) item {
                LookSlider(
                    "Glass strength".t, Sym.Tonality, MaterialShapes.Pentagon, 4, effectRows, Prefs.glassStrength, GLASS_MIN..GLASS_MAX, step = 0.1f,
                    caption = "Lower: less blur and more of the page showing through. Higher: more blur and more colour.".t,
                ) { Prefs.glassStrength = it }
            }

            item { SectionLabel("Websites".t) }
            item {
                LookChoice(
                    "Theme".t, Sym.Public, MaterialShapes.Cookie7Sided, 0, webRows, listOf("Auto".t, "Light".t, "Dark".t), Prefs.webTheme,
                ) { tick(); Prefs.webTheme = it; apply() }
            }
            item {
                LookChoice(
                    "Colours of every website".t, Sym.Palette, MaterialShapes.SoftBurst, 1, webRows, listOf("Their own".t, "Match Ark".t, "Tint".t), Prefs.webLook,
                    subtitle = "A site you customize from the menu keeps its own look".t,
                ) { tick(); Prefs.webLook = it; dev.vis.ark.browser.Restyler.changed() }
            }
            if (Prefs.webLook == 2) item {
                LookAction(
                    "Website colour".t, "#%06X".format(Prefs.webLookColour and 0xFFFFFF), Sym.Colorize, MaterialShapes.Gem, 2, webRows,
                    trailing = { Box(Modifier.size(28.dp).clip(CircleShape).background(Color(Prefs.webLookColour))) },
                ) { webColourOpen = true }
            }
            item {
                LookSwitch(
                    "Darken every site".t, "Sites without a dark mode turn dark too while websites are dark. Uses Dark Reader, built in.".t,
                    Sym.Tonality, MaterialShapes.Pentagon, webRows - 3, webRows, Prefs.darkenSites,
                ) { flip(it); Prefs.darkenSites = it; Engine.applyDarkReader() }
            }
            item {
                LookSlider(
                    "Website text size".t, Sym.TextIncrease, MaterialShapes.Gem, webRows - 2, webRows, Prefs.fontScale, 0.7f..1.8f, step = 0.05f,
                    onRelease = true,
                ) { Prefs.fontScale = it; apply() }
            }
            item {
                val n = dev.vis.ark.data.Looks.all.size
                LookAction(
                    "Customized sites".t, if (n == 0) "None yet".t else if (n == 1) "1 site".t else "%s sites".t(n), Sym.Colorize, MaterialShapes.Flower, webRows - 1, webRows, trailing = {},
                    onClick = onSites,
                )
            }
        }
    }

    if (webColourOpen) CustomColorDialog(Prefs.webLookColour, onDismiss = { webColourOpen = false }, theme = false) { c ->
        webColourOpen = false; Prefs.webLookColour = c; dev.vis.ark.browser.Restyler.changed()
    }
    if (customOpen) CustomColorDialog(Prefs.customSeed, onDismiss = { customOpen = false }) { c ->
        customOpen = false
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        Prefs.customSeed = c; Prefs.colorSource = 2
    }
}

// ------------------------------------------------------------------ rows

/** An icon in one of the Material Expressive shapes, leading a row. */
@Composable
internal fun Badge(icon: String, shape: RoundedPolygon, enabled: Boolean = true) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier.size(40.dp).clip(shape.toShape()).background(cs.secondaryContainer.copy(alpha = if (enabled) 1f else 0.5f)),
        contentAlignment = Alignment.Center,
    ) { MIcon(icon, null, Modifier.size(20.dp), tint = cs.onSecondaryContainer.copy(alpha = if (enabled) 1f else 0.5f)) }
    Spacer(Modifier.width(14.dp))
}

@Composable
internal fun RowText(title: String, subtitle: String?, enabled: Boolean = true, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Column(modifier) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = cs.onSurface.copy(alpha = if (enabled) 1f else 0.38f))
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.6f))
    }
}

@Composable
internal fun LookSurface(index: Int, count: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        shape = segmentShape(index, count), color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp).then(modifier),
    ) { content() }
}

/** A setting with a few choices, as a connected button group. */
@Composable
internal fun LookChoice(
    title: String, icon: String, shape: RoundedPolygon, index: Int, count: Int, options: List<String>, selected: Int,
    subtitle: String? = null, enabled: Boolean = true, onSelect: (Int) -> Unit,
) {
    LookSurface(index, count) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Badge(icon, shape, enabled)
                RowText(title, subtitle, enabled)
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                options.forEachIndexed { i, o ->
                    ToggleButton(
                        checked = i == selected, onCheckedChange = { if (i != selected) onSelect(i) }, enabled = enabled,
                        shapes = when (i) {
                            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                            options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier.weight(segmentWeight(o)).semantics { role = Role.RadioButton },
                    ) {
                        // Wide fonts (Chunky) and long words shrink to fit instead of being cut off.
                        FitText(o, style = MaterialTheme.typography.labelLarge, min = 7.sp)
                    }
                }
            }
        }
    }
}

@Composable
internal fun LookSwitch(
    title: String, subtitle: String?, icon: String, shape: RoundedPolygon, index: Int, count: Int, checked: Boolean, onChange: (Boolean) -> Unit,
) {
    LookSurface(index, count, Modifier.clip(segmentShape(index, count)).toggleable(checked, role = Role.Switch, onValueChange = onChange)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Badge(icon, shape)
            RowText(title, subtitle, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            Switch(checked = checked, onCheckedChange = null)
        }
    }
}

/** A row that opens something, with what it's set to at its end. */
@Composable
internal fun LookAction(
    title: String, subtitle: String?, icon: String, shape: RoundedPolygon, index: Int, count: Int,
    trailing: @Composable () -> Unit, onClick: () -> Unit,
) {
    Surface(
        onClick = onClick, shape = segmentShape(index, count), color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Badge(icon, shape)
            RowText(title, subtitle, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}

/**
 * A slider that moves in [step]s (with a mark for each when [ticks]), its value in percent beside the title, and
 * Reset once it's off [reset]. With [onRelease] the setting is written when the finger lifts, so a slider that
 * resizes the interface stays under the finger.
 */
@Composable
internal fun LookSlider(
    title: String, icon: String, shape: RoundedPolygon, index: Int, count: Int, value: Float, range: ClosedFloatingPointRange<Float>,
    step: Float, ticks: Boolean = false, caption: String? = null, onRelease: Boolean = false, reset: Float = 1f, onChange: (Float) -> Unit,
) {
    var shown by remember(value) { mutableFloatStateOf(value) }
    val label = "${Math.round(shown * 100)}%"
    LookSurface(index, count) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Badge(icon, shape)
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Slider(
                    value = shown,
                    onValueChange = { shown = Math.round(it / step) * step; if (!onRelease) onChange(shown) },
                    onValueChangeFinished = { if (onRelease) onChange(shown) },
                    valueRange = range, steps = if (ticks) Math.round((range.endInclusive - range.start) / step) - 1 else 0,
                    modifier = Modifier.weight(1f).semantics { contentDescription = "$title, $label" },
                )
                if (Math.round(value * 100) != Math.round(reset * 100)) TextButton(onClick = { onChange(reset) }) { Text("Reset".t) }
            }
            if (caption != null) Text(caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ------------------------------------------------------------------ colour

/** The same colour, give or take the rounding of keeping it as hue, saturation and brightness. */
private fun near(a: Int, b: Int) = listOf(16, 8, 0).all { kotlin.math.abs((a shr it and 255) - (b shr it and 255)) <= 2 }

/** Twelve preset colours, each in its own Material Expressive shape. */
@Composable
internal fun PresetRow(picked: Int?, index: Int, count: Int, onPick: (Int) -> Unit) {
    LookSurface(index, count) {
        Column(Modifier.padding(16.dp)) {
            Text("Preset colours".t, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            Presets.chunked(6).forEachIndexed { row, colours ->
                if (row > 0) Spacer(Modifier.height(10.dp))
                // Six to a row whatever the interface size: each shape takes a sixth of the width, so they never touch.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    colours.forEachIndexed { i, argb ->
                        val c = Color(argb)
                        val selected = picked != null && near(picked, argb)
                        val s by animateFloatAsState(if (selected) 1.12f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "preset")
                        val name = "Colour".t + " #%06X".format(argb and 0xFFFFFF)
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Box(
                                Modifier.sizeIn(maxWidth = 52.dp, maxHeight = 52.dp).fillMaxWidth().aspectRatio(1f)
                                    .scale(s).clip(PresetShapes[row * 6 + i].toShape()).background(c)
                                    .selectable(selected, role = Role.RadioButton) { onPick(argb) }
                                    .semantics { contentDescription = name },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) MIcon(Sym.Check, null, tint = if (c.luminance() > 0.5f) Color.Black else Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Dot(c: Color) {
    Box(Modifier.size(14.dp).clip(CircleShape).background(c).border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape))
}

@Composable
private fun Pill(text: String, bg: Color, fg: Color, modifier: Modifier = Modifier) {
    Surface(shape = CircleShape, color = bg, contentColor = fg, modifier = modifier) {
        Text(
            text, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

/** How the font in use looks, large and small. */
@Composable
private fun FontSample(index: Int, count: Int) {
    LookSurface(index, count) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp).animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Aa", style = MaterialTheme.typography.displayMedium.copy(letterSpacing = 0.sp), color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(16.dp))
            Column {
                Text("Ark 123", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Ark's menus, tabs and settings use this font. Websites keep their own.".t,
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Hue, saturation and brightness sliders with a hex field, and a live preview of the theme the colour makes. */
@Composable
internal fun CustomColorDialog(initial: Int, onDismiss: () -> Unit, theme: Boolean = true, onPick: (Int) -> Unit) {
    val ctx = LocalContext.current
    val dark = isAppDark()
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(initial, it) } }
    var hue by remember { mutableFloatStateOf(hsv[0]) }
    var sat by remember { mutableFloatStateOf(hsv[1]) }
    var value by remember { mutableFloatStateOf(hsv[2]) }
    val argb = android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value))
    var hex by remember { mutableStateOf("%06X".format(initial and 0xFFFFFF)) }
    fun syncHex() { hex = "%06X".format(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value)) and 0xFFFFFF) }

    val style = Prefs.paletteStyle
    val oled = Prefs.oled
    val preview = remember(argb, style, dark, oled) { arkScheme(ctx, dark, source = 2, seed = argb, style = style, oled = oled) }
    val c = Color(argb)
    val sliderColors = SliderDefaults.colors(thumbColor = c, activeTrackColor = c)

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onPick(argb) }) { Text("Apply".t) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel".t) } },
        title = { Text("Custom colour".t) },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                // The theme this colour makes, in small.
                if (theme) Surface(shape = RoundedCornerShape(rd(24.dp)), color = preview.background, border = BorderStroke(1.dp, preview.outlineVariant)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(36.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(c))
                            Spacer(Modifier.width(10.dp))
                            Text("Ark", style = MaterialTheme.typography.headlineLarge, color = preview.primary)
                            Spacer(Modifier.weight(1f))
                            Dot(preview.primary)
                            Spacer(Modifier.width(4.dp))
                            Dot(preview.secondary)
                            Spacer(Modifier.width(4.dp))
                            Dot(preview.tertiary)
                        }
                        Spacer(Modifier.height(10.dp))
                        Surface(shape = RoundedCornerShape(rd(16.dp)), color = preview.surfaceContainer) {
                            FlowRow(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                // Each as wide as its word; with a wide font or a long language they go onto a second line.
                                Pill("Menu".t, preview.primaryContainer, preview.onPrimaryContainer)
                                Pill("Private".t, preview.tertiaryContainer, preview.onTertiaryContainer)
                                Pill("Settings".t, preview.secondaryContainer, preview.onSecondaryContainer)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text("Hue".t, style = MaterialTheme.typography.labelLarge)
                Box(
                    Modifier.fillMaxWidth().padding(top = 6.dp).height(10.dp).clip(CircleShape)
                        .background(Brush.horizontalGradient(List(7) { i -> Color.hsv(i * 60f % 360f, 1f, 1f) }))
                )
                val hueName = "Hue".t
                Slider(
                    value = hue, onValueChange = { hue = it; syncHex() }, valueRange = 0f..360f, colors = sliderColors,
                    modifier = Modifier.semantics { contentDescription = hueName },
                )
                val satName = "Saturation".t
                Text(satName, style = MaterialTheme.typography.labelLarge)
                Slider(value = sat, onValueChange = { sat = it; syncHex() }, colors = sliderColors, modifier = Modifier.semantics { contentDescription = satName })
                val valName = "Brightness".t
                Text(valName, style = MaterialTheme.typography.labelLarge)
                Slider(value = value, onValueChange = { value = it; syncHex() }, colors = sliderColors, modifier = Modifier.semantics { contentDescription = valName })
                OutlinedTextField(
                    value = hex,
                    onValueChange = { s ->
                        val clean = s.removePrefix("#").filter { it.isLetterOrDigit() }.take(6).uppercase()
                        hex = clean
                        if (clean.length == 6 && clean.all { it in '0'..'9' || it in 'A'..'F' }) {
                            val out = FloatArray(3)
                            android.graphics.Color.colorToHSV((0xFF000000L or clean.toLong(16)).toInt(), out)
                            hue = out[0]; sat = out[1]; value = out[2]
                        }
                    },
                    prefix = { Text("#") },
                    label = { Text("Hex".t) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    shape = RoundedCornerShape(rd(16.dp)),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    )
}
