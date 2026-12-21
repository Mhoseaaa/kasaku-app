package id.kasaku.app.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import id.kasaku.app.MainActivity
import id.kasaku.app.R
import id.kasaku.app.ingest.notification.DraftNotificationHelper

object UpdateNotificationHelper {
    const val CHANNEL_ID = "kasaku_updates"
    const val EXTRA_OPEN_SETTINGS = "extra_open_settings"
    private const val NOTIFICATION_ID = 90513

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Update Aplikasi Kasaku",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Pemberitahuan ketika versi baru Kasaku tersedia"
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun postUpdateAvailable(context: Context, manifest: UpdateManifest) {
        if (!DraftNotificationHelper.hasPostPermission(context)) return
        ensureChannel(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_SETTINGS, true)
        }
        val openPending = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val versionLabel = manifest.versionName.trim().removePrefix("v").removePrefix("V")
        val contentText = manifest.changelog
            .lineSequence()
            .firstOrNull { it.isNotBlank() && !it.startsWith("versionCode", ignoreCase = true) && !it.startsWith("sha256", ignoreCase = true) }
            ?.take(120)
            ?.ifBlank { null }
            ?: "Ketuk untuk membuka Setelan dan install update"

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle("Update Kasaku v$versionLabel tersedia")
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setContentIntent(openPending)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        }
    }
}
