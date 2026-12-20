package id.kasaku.app.ingest.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import id.kasaku.app.MainActivity
import id.kasaku.app.R
import id.kasaku.app.core.money.Rupiah
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.Transaction
import id.kasaku.app.domain.model.TxType

object DraftNotificationHelper {
    const val CHANNEL_ID = "kasaku_drafts"
    const val EXTRA_OPEN_DRAFTS = "extra_open_drafts"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Draft Transaksi Kasaku",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Konfirmasi cepat draft dari notifikasi bank dan e-wallet"
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun hasPostPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun postDraftPrompt(context: Context, tx: Transaction) {
        if (!hasPostPermission(context)) return
        ensureChannel(context)

        val notifId = tx.id.hashCode()
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_DRAFTS, true)
        }
        val openPending = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val personalPending = NotificationActionReceiver.createPendingIntent(
            context = context,
            txId = tx.id,
            bookKind = BookKind.PERSONAL,
            notifId = notifId,
            requestCode = notifId + 1,
        )
        val businessPending = NotificationActionReceiver.createPendingIntent(
            context = context,
            txId = tx.id,
            bookKind = BookKind.BUSINESS,
            notifId = notifId,
            requestCode = notifId + 2,
        )

        val sign = if (tx.type == TxType.INCOME) "+" else "-"
        val title = "Draft: $sign${Rupiah.format(tx.amount)}"
        val body = tx.merchant.ifBlank { "Ketuk untuk konfirmasi atau pilih buku" }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(openPending)
            .setAutoCancel(true)
            .addAction(0, "Pribadi", personalPending)
            .addAction(0, "Jualan", businessPending)
            .addAction(0, "Buka", openPending)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        }
    }
}
