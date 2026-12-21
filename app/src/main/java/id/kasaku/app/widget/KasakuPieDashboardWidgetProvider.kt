package id.kasaku.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.view.View
import android.widget.RemoteViews
import id.kasaku.app.R
import id.kasaku.app.data.preferences.AppLanguage
import id.kasaku.app.ui.components.IndonesianFormatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class KasakuPieDashboardWidgetProvider : AppWidgetProvider() {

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
                val pieBitmap = WidgetChartBitmapRenderer.renderPieDonutBitmap(
                    slices = snapshot.pieSlices,
                    centerTotalText = compactTotal,
                )
                val sparkBitmap = WidgetChartBitmapRenderer.renderMiniSparklineBitmap(snapshot.dailyBars)

                val rowIds = listOf(
                    R.id.widget_pie_row_1 to (R.id.widget_pie_dot_1 to (R.id.widget_pie_lbl_1 to R.id.widget_pie_pct_1)),
                    R.id.widget_pie_row_2 to (R.id.widget_pie_dot_2 to (R.id.widget_pie_lbl_2 to R.id.widget_pie_pct_2)),
                    R.id.widget_pie_row_3 to (R.id.widget_pie_dot_3 to (R.id.widget_pie_lbl_3 to R.id.widget_pie_pct_3)),
                    R.id.widget_pie_row_4 to (R.id.widget_pie_dot_4 to (R.id.widget_pie_lbl_4 to R.id.widget_pie_pct_4)),
                )

                appWidgetIds.forEach { widgetId ->
                    val views = RemoteViews(context.packageName, R.layout.widget_kasaku_pie_dashboard).apply {
                        setTextViewText(
                            R.id.widget_pie_title,
                            if (isEn) "Spending · ${snapshot.monthTitle}" else "Pengeluaran · ${snapshot.monthTitle}",
                        )
                        setTextViewText(
                            R.id.widget_pie_trend_lbl,
                            if (isEn) "Trend" else "Tren",
                        )
                        setTextViewText(
                            R.id.widget_pie_scan_btn,
                            if (isEn) "Scan" else "Scan Struk",
                        )
                        setTextViewText(
                            R.id.widget_pie_add_btn,
                            if (isEn) "Write" else "Tulis",
                        )
                        setImageViewBitmap(R.id.widget_pie_chart_img, pieBitmap)
                        setImageViewBitmap(R.id.widget_pie_spark_img, sparkBitmap)

                        if (snapshot.pieSlices.isEmpty()) {
                            setViewVisibility(R.id.widget_pie_empty, View.VISIBLE)
                            rowIds.forEach { (rowId, _) -> setViewVisibility(rowId, View.GONE) }
                        } else {
                            setViewVisibility(R.id.widget_pie_empty, View.GONE)
                            setTextViewText(
                                R.id.widget_pie_empty,
                                if (isEn) "No expenses yet" else "Belum ada pengeluaran",
                            )
                            rowIds.forEachIndexed { idx, (rowId, detailIds) ->
                                val slice = snapshot.pieSlices.getOrNull(idx)
                                if (slice == null) {
                                    setViewVisibility(rowId, View.GONE)
                                } else {
                                    setViewVisibility(rowId, View.VISIBLE)
                                    val (dotId, textPair) = detailIds
                                    val (lblId, pctId) = textPair
                                    setInt(dotId, "setBackgroundColor", slice.colorInt)
                                    setTextViewText(lblId, slice.label)
                                    setTextViewText(pctId, "${slice.percent}%")
                                }
                            }
                        }

                        setOnClickPendingIntent(
                            R.id.widget_pie_root,
                            KasakuWidgetUpdater.createLaunchPendingIntent(context, null, 3001),
                        )
                        setOnClickPendingIntent(
                            R.id.widget_pie_scan_btn,
                            KasakuWidgetUpdater.createLaunchPendingIntent(
                                context,
                                KasakuWidgetUpdater.EXTRA_OPEN_SCAN,
                                3002,
                            ),
                        )
                        setOnClickPendingIntent(
                            R.id.widget_pie_add_btn,
                            KasakuWidgetUpdater.createLaunchPendingIntent(
                                context,
                                KasakuWidgetUpdater.EXTRA_OPEN_ADD_TX,
                                3003,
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
