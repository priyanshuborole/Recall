package com.zerotwodev.recall

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/** Board 9: both widgets open Recall on Home, where the mic is ready. */
abstract class RecallWidget(private val layout: Int) : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, widgetIds: IntArray) {
        val open = PendingIntent.getActivity(
            context,
            layout,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        widgetIds.forEach { id ->
            val views = RemoteViews(context.packageName, layout).apply { setOnClickPendingIntent(R.id.widget_root, open) }
            manager.updateAppWidget(id, views)
        }
    }
}

/** 1×1: just the mic. */
class MicWidget : RecallWidget(R.layout.widget_mic)

/** 2×1: the mic and tonight's question. */
class QuestionWidget : RecallWidget(R.layout.widget_question)
