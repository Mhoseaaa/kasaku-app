package id.kasaku.app.ingest.notification

import id.kasaku.app.data.local.NotificationLogEntity
import id.kasaku.app.data.preferences.AppPreferenceStore
import id.kasaku.app.data.repository.KasakuRepository
import id.kasaku.app.domain.ledger.DefaultLedgerCalculator
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.CapitalEffect
import id.kasaku.app.domain.model.Transaction
import id.kasaku.app.domain.model.TxSource
import id.kasaku.app.domain.model.TxStatus
import id.kasaku.app.domain.model.TxType
import kotlinx.coroutines.flow.first
import java.time.Clock
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationDraftProcessor(
    private val repository: KasakuRepository,
    private val appPreferenceStore: AppPreferenceStore,
    private val clock: Clock,
    private val idGenerator: () -> String,
) {

    @Inject
    constructor(
        repository: KasakuRepository,
        appPreferenceStore: AppPreferenceStore,
    ) : this(
        repository = repository,
        appPreferenceStore = appPreferenceStore,
        clock = Clock.system(DefaultLedgerCalculator.JAKARTA_ZONE),
        idGenerator = { UUID.randomUUID().toString() },
    )

    suspend fun process(
        packageName: String,
        postedAtMillis: Long,
        title: String?,
        text: String?,
        bypassAllowlist: Boolean = false,
    ): Transaction? {
        val enabled = appPreferenceStore.notifCaptureEnabled.first()
        if (!enabled && !bypassAllowlist) {
            return null
        }

        val allowlist = appPreferenceStore.notifAllowlistPackages.first()
        if (!bypassAllowlist && packageName !in allowlist) {
            return null
        }

        val pruneBefore = clock.millis() - LOG_RETENTION_MILLIS
        val parsed = NotificationParserRegistry.parse(
            packageName = packageName,
            title = title,
            text = text,
            postedAt = Instant.ofEpochMilli(postedAtMillis),
        )

        if (parsed == null) {
            repository.recordNotificationLogAndPrune(
                log = NotificationLogEntity(
                    id = idGenerator(),
                    packageName = packageName,
                    postedAtMillis = postedAtMillis,
                    title = title.orEmpty().take(120),
                    text = text.orEmpty().take(400),
                    parsedTxId = null,
                    ignoredReason = "NOT_A_TRANSACTION",
                ),
                pruneBeforeMillis = pruneBefore,
            )
            return null
        }

        if (repository.existsTransactionBySourceRef(parsed.sourceRef)) {
            repository.recordNotificationLogAndPrune(
                log = NotificationLogEntity(
                    id = idGenerator(),
                    packageName = packageName,
                    postedAtMillis = postedAtMillis,
                    title = title.orEmpty().take(120),
                    text = text.orEmpty().take(400),
                    parsedTxId = null,
                    ignoredReason = "DUPLICATE_SOURCE_REF",
                ),
                pruneBeforeMillis = pruneBefore,
            )
            return null
        }

        val books = repository.observeBooks().first().filter { it.deletedAt == null }
        val wallets = repository.observeWallets().first().filter { it.deletedAt == null && !it.isArchived }
        val matchedWallet = parsed.accountMask?.let { mask ->
            wallets.firstOrNull { it.accountMask?.equals(mask, ignoreCase = true) == true }
        } ?: wallets.firstOrNull()
        val targetBook = matchedWallet?.let { w -> books.firstOrNull { it.id == w.bookId } }
            ?: books.firstOrNull()

        if (matchedWallet == null || targetBook == null) {
            repository.recordNotificationLogAndPrune(
                log = NotificationLogEntity(
                    id = idGenerator(),
                    packageName = packageName,
                    postedAtMillis = postedAtMillis,
                    title = title.orEmpty().take(120),
                    text = text.orEmpty().take(400),
                    parsedTxId = null,
                    ignoredReason = "NO_ACTIVE_WALLET",
                ),
                pruneBeforeMillis = pruneBefore,
            )
            return null
        }

        val now = clock.millis()
        val txId = idGenerator()
        val tx = Transaction(
            id = txId,
            type = parsed.type,
            status = TxStatus.DRAFT,
            source = TxSource.NOTIFICATION,
            sourceRef = parsed.sourceRef,
            walletId = matchedWallet.id,
            bookId = targetBook.id,
            amount = parsed.amount,
            occurredAtMillis = postedAtMillis,
            merchant = parsed.merchant.orEmpty(),
            note = if (targetBook.kind == BookKind.BUSINESS && parsed.type == TxType.INCOME) {
                "Notif pemasukan"
            } else {
                ""
            },
            categoryId = null,
            capitalEffect = CapitalEffect.NONE,
            rawText = parsed.rawText,
            createdAt = now,
            updatedAt = now,
        )

        repository.upsertTransaction(tx)
        repository.recordNotificationLogAndPrune(
            log = NotificationLogEntity(
                id = idGenerator(),
                packageName = packageName,
                postedAtMillis = postedAtMillis,
                title = title.orEmpty().take(120),
                text = text.orEmpty().take(400),
                parsedTxId = txId,
                ignoredReason = null,
            ),
            pruneBeforeMillis = pruneBefore,
        )
        return tx
    }

    suspend fun simulateSampleNotifications(): List<Transaction> {
        val now = clock.millis()
        val created = mutableListOf<Transaction>()
        process(
            packageName = "com.bca.mybca.omni.android",
            postedAtMillis = now,
            title = "Transaksi QRIS Berhasil",
            text = "Pembayaran QRIS Rp 61.000 di BAKSO KOTA dari Rek **5661 berhasil.",
            bypassAllowlist = true,
        )?.let { created += it }

        process(
            packageName = "com.bca.mybca.omni.android",
            postedAtMillis = now + 65_000L,
            title = "Dana Masuk",
            text = "Transfer masuk Rp 250.000 dari IBU GURU ke Rek **5661.",
            bypassAllowlist = true,
        )?.let { created += it }

        return created
    }

    companion object {
        private const val LOG_RETENTION_MILLIS = 30L * 24L * 60L * 60L * 1000L
    }
}
