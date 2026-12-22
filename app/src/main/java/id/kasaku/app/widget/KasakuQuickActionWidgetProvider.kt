package id.kasaku.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.widget.RemoteViews
import id.kasaku.app.R
import id.kasaku.app.data.preferences.AppLanguage
import id.kasaku.app.ui.components.IndonesianFormatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class KasakuQuickActionWidgetProvider : AppWidgetProvider() {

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
                val compactTotal = IndonesianFormatters.formatCompactRupiah(
                    snapshot.monthlyExpense,
                    snapshot.language,
                )
                appWidgetIds.forEach { widgetId ->
                    val views = RemoteViews(context.packageName, R.layout.widget_kasaku_quick_action).apply {
                        setTextViewText(R.id.widget_qa_amount, compactTotal)
                        setTextViewText(
                            R.id.widget_qa_subtitle,
                            if (isEn) "This month" else "Bulan ini",
                        )
                        setTextViewText(
                            R.id.widget_qa_scan_btn,
                            if (isEn) "Scan" else "Scan Struk",
                        )
                        setTextViewText(
                            R.id.widget_qa_add_btn,
                            if (isEn) "+ Write" else "+ Tulis",
                        )
                        setOnClickPendingIntent(
                            R.id.widget_qa_root,
                            KasakuWidgetUpdater.createLaunchPendingIntent(context, null, 1001),
                        )
                        setOnClickPendingIntent(
                            R.id.widget_qa_scan_btn,
                            KasakuWidgetUpdater.createLaunchPendingIntent(
                                context,
                                KasakuWidgetUpdater.EXTRA_OPEN_SCAN,
                                1002,
                            ),
                        )
                        setOnClickPendingIntent(
                            R.id.widget_qa_add_btn,
                            KasakuWidgetUpdater.createLaunchPendingIntent(
                                context,
                                KasakuWidgetUpdater.EXTRA_OPEN_ADD_TX,
                                1003,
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
