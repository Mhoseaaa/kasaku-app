package id.kasaku.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.widget.RemoteViews
import id.kasaku.app.R
import id.kasaku.app.data.preferences.AppLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class KasakuDailyChartWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val snapshot = WidgetSnapshotLoader.load(context)
                val isEn = snapshot.language == AppLanguage.EN
                val chartBitmap = WidgetChartBitmapRenderer.renderDailyBarChartBitmap(snapshot.dailyBars)
                appWidgetIds.forEach { widgetId ->
                    val views = RemoteViews(context.packageName, R.layout.widget_kasaku_daily_chart).apply {
                        setTextViewText(
                            R.id.widget_daily_title,
                            if (isEn) "Daily Chart · 7 Days" else "Grafik Harian · 7 Hari",
                        )
                        setTextViewText(
                            R.id.widget_daily_scan_btn,
                            "Scan",
                        )
                        setTextViewText(
                            R.id.widget_daily_add_btn,
                            if (isEn) "+ Add" else "+ Catat",
                        )
                        setImageViewBitmap(R.id.widget_daily_chart_img, chartBitmap)
                        setOnClickPendingIntent(
                            R.id.widget_daily_root,
                            KasakuWidgetUpdater.createLaunchPendingIntent(context, null, 2001),
                        )
                        setOnClickPendingIntent(
                            R.id.widget_daily_scan_btn,
                            KasakuWidgetUpdater.createLaunchPendingIntent(
                                context,
                                KasakuWidgetUpdater.EXTRA_OPEN_SCAN,
                                2002,
                            ),
                        )
                        setOnClickPendingIntent(
                            R.id.widget_daily_add_btn,
                            KasakuWidgetUpdater.createLaunchPendingIntent(
                                context,
                                KasakuWidgetUpdater.EXTRA_OPEN_ADD_TX,
                                2003,
                            ),
                        )
                    }
                    appWidgetManager.updateAppWidget(widgetId, views)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
