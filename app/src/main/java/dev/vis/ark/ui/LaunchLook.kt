package dev.vis.ark.ui

import android.app.Activity
import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.os.Build
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.toArgb
import dev.vis.ark.R
import dev.vis.ark.data.Prefs
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * The launch animation in Ark's theme. Android plays it before any of Ark's code runs, from a theme chosen in
 * advance, so there is one for each of 24 hues (values-v31/splash.xml) and the closest is picked for next time.
 */
object LaunchLook {
    private const val MODES = 5 // auto, auto with OLED black, light, dark, OLED black
    const val GREY = 24
    const val ARK = 25
    const val WALLPAPER = 26

    /** Which of the ready-made colours is closest to Ark's: a hue (0–23, 15° apart), [GREY], [ARK]'s own pink or the [WALLPAPER]'s. */
    fun colour(ctx: Context): Int = when {
        colorSource() == 1 -> WALLPAPER
        colorSource() == 0 && Prefs.paletteStyle == 0 -> ARK
        else -> {
            val c = arkScheme(ctx, false).primary.convert(ColorSpaces.Oklab)
            val a = c.component2(); val b = c.component3()
            if (hypot(a, b) < 0.035f) GREY else Math.floorMod(Math.round(Math.toDegrees(atan2(b, a).toDouble()) / 15).toInt(), 24)
        }
    }

    fun apply(activity: Activity) {
        val dark = when (Prefs.themeMode) { 1 -> false; 2 -> true; else -> (activity.resources.configuration.uiMode and 48) == 32 }
        // What shows between the launch animation and Ark's first frame.
        activity.window.setBackgroundDrawable(ColorDrawable(arkScheme(activity, dark).surface.toArgb()))
        if (Build.VERSION.SDK_INT < 31) return
        val colour = colour(activity)
        val mode = when (Prefs.themeMode) { 1 -> 2; 2 -> if (Prefs.oled) 4 else 3; else -> if (Prefs.oled) 1 else 0 }
        val themes = activity.resources.obtainTypedArray(R.array.splash_themes)
        runCatching { activity.splashScreen.setSplashScreenTheme(themes.getResourceId(colour * MODES + mode, 0)) }
        themes.recycle()
    }
}
