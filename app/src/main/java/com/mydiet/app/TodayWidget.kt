package com.mydiet.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.mydiet.app.core.Macros
import java.time.LocalDate

/** Widżet: suma z dziś i mikrofon. */
class TodayWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        manager.updateAppWidget(ids, views(context))

    companion object {
        fun refresh(context: Context) = AppWidgetManager.getInstance(context)
            .updateAppWidget(ComponentName(context, TodayWidget::class.java), views(context))

        private fun views(context: Context): RemoteViews {
            val sum = Store.get(context).entries(LocalDate.now().toString()).fold(Macros.ZERO) { a, e -> a + e.total }
            return RemoteViews(context.packageName, R.layout.today_widget).apply {
                setTextViewText(R.id.widget_kcal, "${sum.kcal.whole()} kcal")
                setTextViewText(R.id.widget_macros, "B ${sum.protein.whole()}  T ${sum.fat.whole()}  W ${sum.carbs.whole()} g")
                setOnClickPendingIntent(R.id.widget_root, open(context, 0, MainActivity::class.java.name))
                setOnClickPendingIntent(R.id.widget_mic, open(context, 1, MainActivity.DICTATE_ALIAS))
            }
        }

        private fun open(context: Context, code: Int, activity: String) = PendingIntent.getActivity(
            context, code,
            Intent(Intent.ACTION_MAIN).setComponent(ComponentName(context.packageName, activity))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
