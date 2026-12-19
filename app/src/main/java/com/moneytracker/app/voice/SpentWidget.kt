package com.moneytracker.app.voice

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.moneytracker.app.MainActivity
import com.moneytracker.app.R
import com.moneytracker.app.data.AppDatabase
import com.moneytracker.app.ui.egp
import com.moneytracker.app.ui.startOfToday
import java.util.concurrent.Executors

/** Home-screen widget: "Spent today" and a mic button. */
class SpentWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context)

    companion object {
        const val ACTION_VOICE = "com.moneytracker.app.VOICE"
        private val worker = Executors.newSingleThreadExecutor()

        /** Redraw all widgets with today's spending. Safe to call from anywhere. */
        fun refresh(context: Context) {
            val app = context.applicationContext
            worker.execute {
                runCatching {
                    val manager = AppWidgetManager.getInstance(app)
                    val ids = manager.getAppWidgetIds(ComponentName(app, SpentWidget::class.java))
                    if (ids.isEmpty()) return@runCatching
                    val spent = AppDatabase.get(app).dao().spentSinceBlocking(startOfToday())
                    val views = RemoteViews(app.packageName, R.layout.widget)
                    views.setTextViewText(R.id.widget_label, "Spent today · " + com.moneytracker.app.data.Settings.currency(app))
                    views.setTextViewText(R.id.widget_amount, com.moneytracker.app.ui.money(spent))
                    val open = PendingIntent.getActivity(
                        app, 1, Intent(app, MainActivity::class.java),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    )
                    val voice = PendingIntent.getActivity(
                        app, 2, Intent(app, MainActivity::class.java).setAction(ACTION_VOICE),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    )
                    views.setOnClickPendingIntent(R.id.widget_root, open)
                    views.setOnClickPendingIntent(R.id.widget_mic, voice)
                    manager.updateAppWidget(ids, views)
                }
            }
        }
    }
}
