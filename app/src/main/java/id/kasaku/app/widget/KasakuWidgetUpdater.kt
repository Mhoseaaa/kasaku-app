package id.kasaku.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import id.kasaku.app.MainActivity

object KasakuWidgetUpdater {
    const val EXTRA_OPEN_ADD_TX = "extra_open_add_tx"
    const val EXTRA_OPEN_SCAN = "extra_open_scan"

    fun requestUpdateAll(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        val providers = listOf(
            KasakuQuickActionWidgetProvider::class.java,
            KasakuDailyChartWidgetProvider::class.java,
            KasakuPieDashboardWidgetProvider::class.java,
        )
        providers.forEach { providerClass ->
            val component = ComponentName(appContext, providerClass)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isNotEmpty()) {
                val intent = Intent(appContext, providerClass).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                }
                appContext.sendBroadcast(intent)
            }
        }
    }

    fun createLaunchPendingIntent(
        context: Context,
        extraKey: String?,
        requestCode: Int,
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (extraKey != null) {
                putExtra(extraKey, true)
            }
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
