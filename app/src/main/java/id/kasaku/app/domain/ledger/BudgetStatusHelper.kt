package id.kasaku.app.domain.ledger

import id.kasaku.app.domain.model.Budget
import id.kasaku.app.domain.model.Category
import id.kasaku.app.domain.model.Transaction
import id.kasaku.app.domain.model.TxStatus
import id.kasaku.app.domain.model.TxType
import java.time.Instant
import java.time.YearMonth

data class BudgetStatusItem(
    val budget: Budget,
    val label: String,
    val spent: Long,
    val limit: Long,
) {
    val fraction: Float get() = if (limit <= 0L) 0f else (spent.toFloat() / limit.toFloat()).coerceIn(0f, 1f)
    val percent: Int get() = if (limit <= 0L) 0 else ((spent * 100L) / limit).toInt()
    val isWarning: Boolean get() = limit > 0L && spent * 100L >= limit * 80L && spent <= limit
    val isOver: Boolean get() = limit > 0L && spent > limit
}

object BudgetCalculator {
    fun computeForMonth(
        bookId: String,
        month: YearMonth,
        budgets: List<Budget>,
        transactions: List<Transaction>,
        categories: List<Category>,
        totalLabel: String = "Total Bulanan",
    ): List<BudgetStatusItem> {
        val catsById = categories.filter { it.deletedAt == null }.associateBy { it.id }
        val monthExpenses = transactions.filter { tx ->
            tx.deletedAt == null &&
                tx.status == TxStatus.CONFIRMED &&
                tx.type == TxType.EXPENSE &&
                tx.bookId == bookId &&
                YearMonth.from(Instant.ofEpochMilli(tx.occurredAtMillis).atZone(DefaultLedgerCalculator.JAKARTA_ZONE)) == month
        }
        return budgets
            .filter { it.deletedAt == null && it.bookId == bookId && it.monthlyLimit > 0L }
            .map { b ->
                val spent = if (b.categoryId == null) {
                    monthExpenses.sumOf { it.amount }
                } else {
                    monthExpenses.filter { it.categoryId == b.categoryId }.sumOf { it.amount }
                }
                val label = b.categoryId?.let { catsById[it]?.name ?: "Kategori" } ?: totalLabel
                BudgetStatusItem(budget = b, label = label, spent = spent, limit = b.monthlyLimit)
            }
            .sortedByDescending { it.percent }
    }
}
