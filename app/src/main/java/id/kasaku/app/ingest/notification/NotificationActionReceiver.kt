package id.kasaku.app.ingest.notification

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import dagger.hilt.android.EntryPointAccessors
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.TxStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_CONFIRM_DRAFT) return
        val txId = intent.getStringExtra(EXTRA_TX_ID) ?: return
        val bookKindName = intent.getStringExtra(EXTRA_BOOK_KIND) ?: return
        val bookKind = runCatching { BookKind.valueOf(bookKindName) }.getOrNull() ?: return
        val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, txId.hashCode())

        val pendingResult = goAsync()
        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            NotificationIngestEntryPoint::class.java,
        )

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val repo = entryPoint.repository()
                val tx = repo.getTransactionById(txId)
                if (tx != null && tx.status == TxStatus.DRAFT) {
                    val books = repo.observeBooks().first().filter { it.deletedAt == null }
                    val wallets = repo.observeWallets().first().filter { it.deletedAt == null && !it.isArchived }
                    val targetBook = books.firstOrNull { it.kind == bookKind }
                    val wallet = targetBook?.let { b ->
                        wallets.firstOrNull { it.id == tx.walletId && it.bookId == b.id }
                            ?: wallets.firstOrNull { it.bookId == b.id }
                    }
                    if (targetBook != null && wallet != null) {
                        val walletBook = books.firstOrNull { it.id == wallet.bookId } ?: targetBook
                        val effect = entryPoint.ledgerCalculator().deriveCapitalEffect(
                            type = tx.type,
                            sourceWalletBookKind = walletBook.kind,
                            targetBookKind = targetBook.kind,
                        )
                        repo.upsertTransaction(
                            tx.copy(
                                status = TxStatus.CONFIRMED,
                                bookId = targetBook.id,
                                walletId = wallet.id,
                                capitalEffect = effect,
                                updatedAt = System.currentTimeMillis(),
                            ),
                        )
                    }
                }
                runCatching {
                    NotificationManagerCompat.from(context).cancel(notifId)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_CONFIRM_DRAFT = "id.kasaku.app.ACTION_CONFIRM_DRAFT"
        private const val EXTRA_TX_ID = "extra_tx_id"
        private const val EXTRA_BOOK_KIND = "extra_book_kind"
        private const val EXTRA_NOTIF_ID = "extra_notif_id"

        fun createPendingIntent(
            context: Context,
            txId: String,
            bookKind: BookKind,
            notifId: Int,
            requestCode: Int,
        ): PendingIntent {
            val intent = Intent(context, NotificationActionReceiver::class.java).apply {
                action = ACTION_CONFIRM_DRAFT
                putExtra(EXTRA_TX_ID, txId)
                putExtra(EXTRA_BOOK_KIND, bookKind.name)
                putExtra(EXTRA_NOTIF_ID, notifId)
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}
