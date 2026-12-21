package dev.vis.ark.ui

import android.app.Activity
import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.os.Build
import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.core.graphics.drawable.toBitmap
import dev.vis.ark.BrowserActivity
import dev.vis.ark.R
import dev.vis.ark.browser.WebApps
import dev.vis.ark.data.Prefs
import dev.vis.ark.t

/**
 * Ark's app icon, chosen in Settings › Appearance. Android draws an app's icon from the app's files, not from
 * its settings, so every icon is a launcher entry of its own in the manifest and exactly one is switched on
 * (tools/restyle/make.py icons writes them). "Theme" is one entry for each of 24 hues, one for grey and one
 * in the wallpaper's colours; the closest to Ark's colours is the one in use.
 */
object AppIcon {
    /** How many there are to choose from: Prefs.appIcon is 0 Theme, 1 Original, 2 Light, 3 Dark, 4 Pride, 5 Blossom, 6 Sunset, 7 Aurora, 8 Gold. */
    const val COUNT = 9

    /** The entry Ark has always had: the icon in the wallpaper's colours from Android 12 on, Ark's pink before. */
    private const val MAIN = "dev.vis.ark.MainActivity"
    private const val ICON = "dev.vis.ark.icon."
    private val NAMED = listOf(
        "Light" to R.mipmap.ic_icon_light, "Dark" to R.mipmap.ic_icon_dark, "Pride" to R.mipmap.ic_icon_pride, "Blossom" to R.mipmap.ic_icon_blossom,
        "Sunset" to R.mipmap.ic_icon_sunset, "Aurora" to R.mipmap.ic_icon_aurora, "Gold" to R.mipmap.ic_icon_gold,
    )
    private val ALL = listOf(MAIN, ICON + "Ark", ICON + "Grey") + List(24) { ICON + "H$it" } + NAMED.map { ICON + it.first }

    fun name(style: Int): String = when (style) {
        0 -> "Theme".t; 1 -> "Original".t; 2 -> "Light".t; 3 -> "Dark".t; 4 -> "Pride".t
        5 -> "Blossom".t; 6 -> "Sunset".t; 7 -> "Aurora".t; else -> "Gold".t
    }

    /** The launcher entry and the picture of a style, as Ark's colours are now. */
    private fun pick(ctx: Context, style: Int): Pair<String, Int> {
        val pink = if (Build.VERSION.SDK_INT >= 31) ICON + "Ark" to R.mipmap.ic_icon_ark else MAIN to R.mipmap.ic_launcher
        return when (style) {
            1 -> pink
            in 2 until COUNT -> NAMED[style - 2].let { ICON + it.first to it.second }
            else -> when (val c = LaunchLook.colour(ctx)) {
                LaunchLook.WALLPAPER -> MAIN to R.mipmap.ic_launcher
                LaunchLook.ARK -> pink
                LaunchLook.GREY -> ICON + "Grey" to R.mipmap.ic_icon_grey
                else -> {
                    val hues = ctx.resources.obtainTypedArray(R.array.icon_hues)
                    (ICON + "H$c" to hues.getResourceId(c, R.mipmap.ic_icon_ark)).also { hues.recycle() }
                }
            }
        }
    }

    /** The picture of [style]: the icon itself, as the home screen draws it. */
    fun art(ctx: Context, style: Int = Prefs.appIcon): Int = pick(ctx, style).second

    private fun state(ctx: Context) = ctx.getSharedPreferences("ark.icon", Context.MODE_PRIVATE)
    private var switchedAt = 0L

    /** The icon was switched a moment ago: Android is closing Ark's window for that, not the person. */
    val switching get() = switchedAt != 0L && SystemClock.elapsedRealtime() - switchedAt < 20_000

    /**
     * Puts the chosen icon on the home screen. Called as Ark leaves the screen and never while it shows:
     * switching the entry Ark was opened from makes Android close Ark's window.
     */
    fun sync(activity: Activity) {
        val state = state(activity)
        val want = pick(activity, Prefs.appIcon).first
        val pm = activity.packageManager
        if (want == state.getString("entry", MAIN)) { repaint(activity, want); return }
        // Something of another app is open on top of Ark (a share sheet, a file being picked): next time.
        val top = runCatching {
            activity.getSystemService(ActivityManager::class.java).appTasks.firstOrNull { it.taskInfo?.taskId == activity.taskId }?.taskInfo?.topActivity
        }.getOrNull()
        if (top != null && top.packageName != activity.packageName) return
        fun on(name: String) = when (pm.getComponentEnabledSetting(ComponentName(activity, name))) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> name == MAIN
            else -> false
        }
        runCatching {
            val off = ALL.filter { it != want && on(it) }
            if (Build.VERSION.SDK_INT >= 33) pm.setComponentEnabledSettings(
                (listOf(want to PackageManager.COMPONENT_ENABLED_STATE_ENABLED) + off.map { it to PackageManager.COMPONENT_ENABLED_STATE_DISABLED })
                    .map { PackageManager.ComponentEnabledSetting(ComponentName(activity, it.first), it.second, PackageManager.DONT_KILL_APP) },
            ) else {
                // The new one first: there is never a moment without an icon.
                pm.setComponentEnabledSetting(ComponentName(activity, want), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
                off.forEach { pm.setComponentEnabledSetting(ComponentName(activity, it), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP) }
            }
            switchedAt = SystemClock.elapsedRealtime()
            state.edit { putString("entry", want); putBoolean("moved", true); putInt("wall", wallpaper(activity)) }
            // Before the home screen hears of the switch (Android tells it a second later).
            repoint(activity, want)
        }
    }

    /**
     * Sites and web apps on the home screen each belong to a launcher entry, and the home screen removes them
     * with it: they are handed to the entry now in use, and a site's shortcut gets the new icon. Site shortcuts
     * from before there were icons to choose also open the old entry, which is now only one of the icons; they
     * are pointed at the browser itself.
     */
    private fun repoint(ctx: Context, entry: String) {
        val sm = ctx.getSystemService(ShortcutManager::class.java) ?: return
        val moved = sm.pinnedShortcuts.map { s ->
            ShortcutInfo.Builder(ctx, s.id).setActivity(ComponentName(ctx, entry)).apply {
                if (s.intent?.component?.className == MAIN) setIntent(Intent(s.intent).setClass(ctx, BrowserActivity::class.java))
                // A site's shortcut wears Ark's icon: the one in use.
                if (s.id.startsWith("site-")) setIcon(android.graphics.drawable.Icon.createWithResource(ctx, pick(ctx, Prefs.appIcon).second))
            }.build()
        }
        if (moved.isNotEmpty()) sm.updateShortcuts(moved)
    }

    private fun wallpaper(ctx: Context): Int = if (Build.VERSION.SDK_INT < 31) 0 else
        intArrayOf(android.R.color.system_neutral1_900, android.R.color.system_accent1_100, android.R.color.system_accent1_800, android.R.color.system_accent3_400)
            .fold(17) { h, id -> h * 31 + ctx.getColor(id) }

    /**
     * The icon in the wallpaper's colours is drawn once by the home screen and kept. After a new wallpaper,
     * switching a spare entry (it shows nowhere) makes the home screen draw Ark's icon again.
     */
    private fun repaint(ctx: Context, entry: String) {
        if (entry != MAIN || Build.VERSION.SDK_INT < 31) return
        val state = state(ctx)
        val now = wallpaper(ctx)
        if (!state.contains("wall")) { state.edit { putInt("wall", now) }; return }
        if (state.getInt("wall", 0) == now) return
        runCatching {
            val spare = ComponentName(ctx, ICON + "Repaint")
            val on = ctx.packageManager.getComponentEnabledSetting(spare) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            ctx.packageManager.setComponentEnabledSetting(
                spare, if (on) PackageManager.COMPONENT_ENABLED_STATE_DISABLED else PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP,
            )
            state.edit { putInt("wall", now) }
        }
    }

    /**
     * Run when Ark comes to the screen: once after the update that brought the icons, for the site shortcuts
     * already on the home screen ([repoint]), and after every switch, to list the web apps in Android's share
     * sheet again, which Android drops with the entry they were listed under.
     */
    fun settle(ctx: Context) {
        val app = ctx.applicationContext
        val state = state(app)
        if (state.getBoolean("shortcuts", false) && !state.getBoolean("moved", false)) return
        Thread({
            runCatching {
                if (!state.getBoolean("shortcuts", false)) {
                    repoint(app, state.getString("entry", MAIN) ?: MAIN)
                    state.edit { putBoolean("shortcuts", true) }
                }
                if (state.getBoolean("moved", false)) {
                    android.os.Handler(android.os.Looper.getMainLooper()).post { WebApps.publishShare(app) }
                    state.edit { putBoolean("moved", false) }
                }
            }
        }, "icon-settle").start()
    }
}

/** An app icon drawn as the home screen draws it, in the shape this phone gives icons. */
@Composable
fun IconArt(res: Int, size: Dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    // New wallpaper colours arrive as a configuration change.
    val config = LocalConfiguration.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    val image = remember(res, config, px) { runCatching { ctx.getDrawable(res)?.toBitmap(px, px)?.asImageBitmap() }.getOrNull() }
    if (image != null) Image(image, null, modifier.size(size))
}

/** The nine app icons, three to a row. */
@Composable
internal fun IconPicker(onPick: (Int) -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val picked = Prefs.appIcon.coerceIn(0, AppIcon.COUNT - 1)
    LookSurface(0, 1) {
        Column(Modifier.padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 14.dp)) {
            (0 until AppIcon.COUNT).chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { i ->
                        val selected = i == picked
                        val bg by animateColorAsState(if (selected) cs.primaryContainer else Color.Transparent, label = "icon")
                        Column(
                            Modifier.weight(1f).padding(2.dp).clip(RoundedCornerShape(rd(22.dp))).background(bg)
                                .selectable(selected, role = Role.RadioButton) { if (!selected) onPick(i) }.padding(vertical = 12.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            IconArt(AppIcon.art(ctx, i), 60.dp)
                            Spacer(Modifier.height(8.dp))
                            FitText(
                                AppIcon.name(i), min = 8.sp,
                                style = MaterialTheme.typography.labelLarge.copy(color = if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant),
                            )
                        }
                    }
                }
            }
            Text(
                "Theme takes Ark's colours. Your home screen shows a new icon after you leave Ark, and some home screens move it to the app list.".t,
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 8.dp),
            )
        }
    }
}
