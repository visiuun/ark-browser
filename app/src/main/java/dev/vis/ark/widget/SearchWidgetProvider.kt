package dev.vis.ark.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import dev.vis.ark.MainActivity
import dev.vis.ark.R

/** 4x1 search bar: Ark mark, search field, voice search and private search. */
class SearchWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = RemoteViews(context.packageName, R.layout.widget_search)
        val search = searchIntent(context, MainActivity.ACTION_WIDGET_SEARCH)
        views.setOnClickPendingIntent(R.id.widget_search_root, search)
        views.setOnClickPendingIntent(R.id.widget_search_bar, search)
        views.setOnClickPendingIntent(
            R.id.widget_search_voice,
            searchIntent(context, MainActivity.ACTION_WIDGET_VOICE),
        )
        views.setOnClickPendingIntent(
            R.id.widget_search_private,
            searchIntent(context, MainActivity.ACTION_WIDGET_PRIVATE),
        )
        ids.forEach { manager.updateAppWidget(it, views) }
    }

    companion object {
        fun searchIntent(context: Context, action: String): PendingIntent {
            val i = Intent(context, MainActivity::class.java)
                .setAction(action)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            return PendingIntent.getActivity(
                context, action.hashCode(), i,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        }
    }
}