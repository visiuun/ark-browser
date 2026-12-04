package dev.vis.ark.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import dev.vis.ark.R
import dev.vis.ark.data.Prefs
import dev.vis.ark.net.Net

/** 4x2 grid of up to eight pinned sites. Tapping a cell opens that site in Ark. */
class PinsWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = RemoteViews(context.packageName, R.layout.widget_pins)
        val selected = Prefs.widgetPinList()
        val pins = Prefs.pins.filter { it.space == 0L && (selected.isEmpty() || it.url in selected) }.take(8)
        val hideTitles = Prefs.appLock
        views.setViewVisibility(
            R.id.widget_pins_empty,
            if (pins.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE,
        )
        views.setViewVisibility(
            R.id.widget_pins_grid,
            if (pins.isEmpty()) android.view.View.GONE else android.view.View.VISIBLE,
        )
        for (i in 0 until 8) {
            val cell = cellId(i)
            val pin = pins.getOrNull(i)
            if (pin == null) {
                views.setViewVisibility(cell, android.view.View.GONE)
                continue
            }
            val host = runCatching { Uri.parse(pin.url).host }.getOrNull()?.removePrefix("www.") ?: ""
            val title = if (hideTitles) host else pin.title.ifBlank { host }
            val monogram = title.firstOrNull()?.uppercase() ?: "•"
            val icon = Net.cachedIconBitmap(Net.faviconFor(host))
            views.setViewVisibility(cell, android.view.View.VISIBLE)
            views.setTextViewText(titleId(i), title)
            if (icon != null) {
                views.setViewVisibility(iconId(i), android.view.View.VISIBLE)
                views.setImageViewBitmap(iconId(i), icon)
                views.setViewVisibility(monogramId(i), android.view.View.GONE)
            } else {
                views.setViewVisibility(iconId(i), android.view.View.GONE)
                views.setViewVisibility(monogramId(i), android.view.View.VISIBLE)
                views.setTextViewText(monogramId(i), monogram)
            }
            views.setOnClickPendingIntent(cell, openIntent(context, pin.url, i))
        }
        ids.forEach { manager.updateAppWidget(it, views) }
    }

    companion object {
        /** Called by Prefs whenever pins change, and by the system after a reboot. */
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, PinsWidgetProvider::class.java))
            if (ids.isEmpty()) return
            PinsWidgetProvider().onUpdate(context, manager, ids)
        }

        private fun cellId(i: Int) = when (i) {
            0 -> R.id.pin_cell_0; 1 -> R.id.pin_cell_1; 2 -> R.id.pin_cell_2; 3 -> R.id.pin_cell_3
            4 -> R.id.pin_cell_4; 5 -> R.id.pin_cell_5; 6 -> R.id.pin_cell_6; else -> R.id.pin_cell_7
        }

        private fun monogramId(i: Int) = when (i) {
            0 -> R.id.pin_monogram_0; 1 -> R.id.pin_monogram_1; 2 -> R.id.pin_monogram_2; 3 -> R.id.pin_monogram_3
            4 -> R.id.pin_monogram_4; 5 -> R.id.pin_monogram_5; 6 -> R.id.pin_monogram_6; else -> R.id.pin_monogram_7
        }

        private fun iconId(i: Int) = when (i) {
            0 -> R.id.pin_icon_0; 1 -> R.id.pin_icon_1; 2 -> R.id.pin_icon_2; 3 -> R.id.pin_icon_3
            4 -> R.id.pin_icon_4; 5 -> R.id.pin_icon_5; 6 -> R.id.pin_icon_6; else -> R.id.pin_icon_7
        }

        private fun titleId(i: Int) = when (i) {
            0 -> R.id.pin_title_0; 1 -> R.id.pin_title_1; 2 -> R.id.pin_title_2; 3 -> R.id.pin_title_3
            4 -> R.id.pin_title_4; 5 -> R.id.pin_title_5; 6 -> R.id.pin_title_6; else -> R.id.pin_title_7
        }

        private fun openIntent(context: Context, url: String, index: Int): PendingIntent {
            val i = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .setPackage(context.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return PendingIntent.getActivity(
                context, 7000 + index, i,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        }
    }
}