package id.kasaku.app.ingest.notification

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import id.kasaku.app.data.preferences.AppPreferenceStore
import id.kasaku.app.data.repository.KasakuRepository
import id.kasaku.app.domain.ledger.LedgerCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

@EntryPoint
@InstallIn(SingletonComponent::class)
interface NotificationIngestEntryPoint {
    fun draftProcessor(): NotificationDraftProcessor
    fun repository(): KasakuRepository
    fun ledgerCalculator(): LedgerCalculator
    fun preferenceStore(): AppPreferenceStore
}

class KasakuNotificationListenerService : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return

        val notification = sbn.notification ?: return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val text = bigText ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        if (title.isNullOrBlank() && text.isNullOrBlank()) return

        val entryPoint = EntryPointAccessors.fromApplication(
            applicationContext,
            NotificationIngestEntryPoint::class.java,
        )

        scope.launch {
            val created = entryPoint.draftProcessor().process(
                packageName = pkg,
                postedAtMillis = sbn.postTime,
                title = title,
                text = text,
            )
            if (created != null) {
                DraftNotificationHelper.postDraftPrompt(applicationContext, created)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}
