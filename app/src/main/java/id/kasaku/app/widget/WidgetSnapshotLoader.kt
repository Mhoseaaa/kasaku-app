package id.kasaku.app.widget

import android.content.Context
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import id.kasaku.app.data.preferences.AppLanguage
import id.kasaku.app.data.preferences.AppPreferenceStore
import id.kasaku.app.data.repository.KasakuRepository
import id.kasaku.app.domain.ledger.DefaultLedgerCalculator
import id.kasaku.app.domain.ledger.LedgerCalculator
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.TxStatus
import id.kasaku.app.domain.model.TxType
import id.kasaku.app.ui.components.IndonesianFormatters
import kotlinx.coroutines.flow.first
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.roundToInt

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun repository(): KasakuRepository
    fun ledgerCalculator(): LedgerCalculator
    fun appPreferenceStore(): AppPreferenceStore
}

object WidgetSnapshotLoader {

    private const val COLOR_YELLOW = 0xFFFFD23F.toInt()
    private const val COLOR_TEAL = 0xFF3CD4C5.toInt()
    private const val COLOR_CORAL = 0xFFFF7AA8.toInt()
    private const val COLOR_PERIWINKLE = 0xFF91A1EC.toInt()

    suspend fun load(context: Context): WidgetSnapshot {
        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            WidgetEntryPoint::class.java,
        )
        val repo = entryPoint.repository()
        val calc = entryPoint.ledgerCalculator()
        val prefs = entryPoint.appPreferenceStore()

        val language = runCatching { prefs.language.first() }.getOrDefault(AppLanguage.ID)
        val zone = DefaultLedgerCalculator.JAKARTA_ZONE
        val today = LocalDate.now(Clock.system(zone))
        val currentMonth = YearMonth.from(today)

        val books = repo.observeBooks().first().filter { it.deletedAt == null }
        val targetBook = books.firstOrNull { it.kind == BookKind.PERSONAL } ?: books.firstOrNull()
        val categories = repo.observeCategories().first().filter { it.deletedAt == null }
        val txs = repo.observeTransactions().first().filter { it.deletedAt == null }

        val summary = targetBook?.let { book ->
            calc.monthlySummary(
                bookId = book.id,
                month = currentMonth,
                transactions = txs,
                categories = categories,
            )
        }

        val confirmedExpensesByDay = txs
            .asSequence()
            .filter { tx ->
                tx.status == TxStatus.CONFIRMED &&
                    tx.type == TxType.EXPENSE &&
                    (targetBook == null || tx.bookId == targetBook.id)
            }
            .groupBy { tx ->
                Instant.ofEpochMilli(tx.occurredAtMillis).atZone(zone).toLocalDate()
            }
            .mapValues { (_, list) -> list.sumOf { it.amount } }

        val dailyBars = (6 downTo 0).map { offset ->
            val date = today.minusDays(offset.toLong())
            WidgetDailyBar(
                dayLabel = IndonesianFormatters.shortDayName(date.dayOfWeek, language),
                amount = confirmedExpensesByDay[date] ?: 0L,
                isToday = offset == 0,
            )
        }

        val rawCategories = summary?.expenseByCategory.orEmpty().filter { it.total > 0L }
        val pieSlices = buildWidgetPieSlices(rawCategories.map {
            Triple(it.categoryName, it.total, colorForKey(it.colorKey))
        }, otherLabel = if (language == AppLanguage.EN) "Other" else "Lainnya")

        val monthName = IndonesianFormatters.formatMonthYear(currentMonth, language)
        return WidgetSnapshot(
            language = language,
            monthTitle = monthName,
            monthlyExpense = summary?.totalExpense ?: 0L,
            dailyBars = dailyBars,
            pieSlices = pieSlices,
        )
    }

    private fun buildWidgetPieSlices(
        items: List<Triple<String, Long, Int>>,
        otherLabel: String,
    ): List<WidgetPieSlice> {
        if (items.isEmpty()) return emptyList()
        val sorted = items.sortedByDescending { it.second }
        val grouped = if (sorted.size <= 4) {
            sorted
        } else {
            val top = sorted.take(3)
            val restSum = sorted.drop(3).sumOf { it.second }
            top + Triple(otherLabel, restSum, COLOR_PERIWINKLE)
        }
        val total = grouped.sumOf { it.second }.coerceAtLeast(1L)
        val pcts = grouped.map { (it.second * 100.0 / total).roundToInt().coerceAtLeast(1) }.toMutableList()
        val diff = 100 - pcts.sum()
        if (diff != 0 && pcts.isNotEmpty()) {
            pcts[0] = (pcts[0] + diff).coerceAtLeast(1)
        }
        return grouped.mapIndexed { idx, (label, amount, color) ->
            WidgetPieSlice(
                label = label,
                amount = amount,
                percent = pcts[idx],
                colorInt = color,
            )
        }
    }

    private fun colorForKey(key: String): Int = when (key.trim().lowercase()) {
        "yellow" -> COLOR_YELLOW
        "teal" -> COLOR_TEAL
        "coral" -> COLOR_CORAL
        "periwinkle" -> COLOR_PERIWINKLE
        else -> COLOR_TEAL
    }
}
