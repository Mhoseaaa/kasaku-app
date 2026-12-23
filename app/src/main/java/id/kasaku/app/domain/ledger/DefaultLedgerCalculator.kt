package id.kasaku.app.domain.ledger

import id.kasaku.app.domain.model.Book
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.BusinessSummary
import id.kasaku.app.domain.model.CapitalEffect
import id.kasaku.app.domain.model.Category
import id.kasaku.app.domain.model.CategoryBreakdown
import id.kasaku.app.domain.model.EquipmentCapitalSummary
import id.kasaku.app.domain.model.FundingPocket
import id.kasaku.app.domain.model.Material
import id.kasaku.app.domain.model.MaterialKind
import id.kasaku.app.domain.model.MonthlySummary
import id.kasaku.app.domain.model.Order
import id.kasaku.app.domain.model.Partner
import id.kasaku.app.domain.model.PurchaseItem
import id.kasaku.app.domain.model.Transaction
import id.kasaku.app.domain.model.TxStatus
import id.kasaku.app.domain.model.TxType
import id.kasaku.app.domain.model.Wallet
import java.math.BigInteger
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * Default pure-Kotlin implementation of [LedgerCalculator] anchored to `Asia/Jakarta`.
 */
class DefaultLedgerCalculator : LedgerCalculator {

    override fun deriveCapitalEffect(
        type: TxType,
        sourceWalletBookKind: BookKind,
        targetBookKind: BookKind,
        destinationWalletBookKind: BookKind?,
        requestedTransferEffect: CapitalEffect?,
    ): CapitalEffect = when (type) {
        TxType.EXPENSE -> when {
            sourceWalletBookKind == BookKind.PERSONAL && targetBookKind == BookKind.BUSINESS ->
                CapitalEffect.CAPITAL_IN
            sourceWalletBookKind == BookKind.BUSINESS && targetBookKind == BookKind.PERSONAL ->
                CapitalEffect.CAPITAL_OUT
            else -> CapitalEffect.NONE
        }
        TxType.INCOME -> CapitalEffect.NONE
        TxType.TRANSFER -> {
            val destKind = destinationWalletBookKind ?: targetBookKind
            when {
                sourceWalletBookKind == BookKind.PERSONAL && destKind == BookKind.BUSINESS ->
                    CapitalEffect.CAPITAL_IN
                sourceWalletBookKind == BookKind.BUSINESS &&
                    destinationWalletBookKind == null &&
                    requestedTransferEffect == CapitalEffect.PROFIT_SHARE ->
                    CapitalEffect.PROFIT_SHARE
                sourceWalletBookKind == BookKind.BUSINESS && destKind == BookKind.PERSONAL ->
                    if (requestedTransferEffect == CapitalEffect.PROFIT_SHARE) {
                        CapitalEffect.PROFIT_SHARE
                    } else {
                        CapitalEffect.CAPITAL_OUT
                    }
                else -> CapitalEffect.NONE
            }
        }
    }

    override fun walletBalance(
        wallet: Wallet,
        transactions: List<Transaction>,
    ): Long {
        var delta = 0L
        for (tx in transactions) {
            if (!isLedgerEffective(tx)) continue
            if (toJakartaDate(tx.occurredAtMillis).isBefore(wallet.openingDate)) continue

            when (tx.type) {
                TxType.INCOME -> if (tx.walletId == wallet.id) delta += tx.amount
                TxType.EXPENSE -> if (tx.walletId == wallet.id) delta -= tx.amount
                TxType.TRANSFER -> {
                    if (tx.walletId == wallet.id) delta -= tx.amount
                    if (tx.toWalletId == wallet.id) delta += tx.amount
                }
            }
        }
        return wallet.openingBalance + delta
    }

    override fun partnerCapital(
        partner: Partner,
        transactions: List<Transaction>,
        wallets: List<Wallet>,
    ): Long = computeCapitalByPartner(
        bookId = partner.bookId,
        partners = listOf(partner),
        transactions = transactions,
        wallets = wallets,
    ).getValue(partner.id)

    override fun profitShares(
        surplus: Long,
        partners: List<Partner>,
    ): Map<String, Long> {
        val activePartners = partners.filter { it.deletedAt == null }
        if (activePartners.isEmpty()) return emptyMap()

        val totalBps = activePartners.sumOf { it.shareBps.toLong().coerceAtLeast(0L) }
        if (surplus <= 0L || totalBps <= 0L) return activePartners.associate { it.id to 0L }

        val surplusBig = BigInteger.valueOf(surplus)
        val effectiveDenom = if (totalBps > BPS_DENOMINATOR) totalBps else BPS_DENOMINATOR
        val denomBig = BigInteger.valueOf(effectiveDenom)
        val distributable = if (totalBps >= BPS_DENOMINATOR) {
            surplus
        } else {
            surplusBig
                .multiply(BigInteger.valueOf(totalBps))
                .divide(denomBig)
                .longValueExact()
        }

        val shares = LinkedHashMap<String, Long>(activePartners.size)
        var floorSum = 0L

        for (partner in activePartners) {
            val safeBps = partner.shareBps.toLong().coerceAtLeast(0L)
            val floor = surplusBig
                .multiply(BigInteger.valueOf(safeBps))
                .divide(denomBig)
                .longValueExact()
            shares[partner.id] = floor
            floorSum += floor
        }

        val remainder = distributable - floorSum
        if (remainder > 0L) {
            // Give rounding remainder to the `isSelf` partner (or first partner when none is marked self).
            val remainderRecipient = activePartners.firstOrNull { it.isSelf } ?: activePartners.first()
            shares[remainderRecipient.id] = shares.getValue(remainderRecipient.id) + remainder
        }
        return shares
    }

    override fun monthlySummary(
        bookId: String,
        month: YearMonth,
        transactions: List<Transaction>,
        categories: List<Category>,
    ): MonthlySummary {
        val nextMonthStartMillis = month.plusMonths(1)
            .atDay(1)
            .atStartOfDay(JAKARTA_ZONE)
            .toInstant()
            .toEpochMilli()

        val monthAllConfirmedTxs = transactions.filter { tx ->
            tx.status == TxStatus.CONFIRMED &&
                tx.bookId == bookId &&
                toJakartaYearMonth(tx.occurredAtMillis) == month
        }

        val wasEditedAfterMonthEnd = monthAllConfirmedTxs.any { tx ->
            tx.updatedAt >= nextMonthStartMillis ||
                (tx.deletedAt != null && tx.deletedAt >= nextMonthStartMillis)
        }
        val nonTransferTxs = monthAllConfirmedTxs.filter {
            it.deletedAt == null && it.type != TxType.TRANSFER
        }
        val expenses = nonTransferTxs.filter { it.type == TxType.EXPENSE }
        val totalExpense = expenses.sumOf { it.amount }
        val totalIncome = nonTransferTxs.filter { it.type == TxType.INCOME }.sumOf { it.amount }

        return MonthlySummary(
            bookId = bookId,
            month = month,
            totalExpense = totalExpense,
            totalIncome = totalIncome,
            netCashflow = totalIncome - totalExpense,
            expenseByCategory = buildCategoryBreakdown(expenses, categories),
            transactionCount = nonTransferTxs.size,
            wasEditedAfterMonthEnd = wasEditedAfterMonthEnd,
        )
    }

    override fun businessSummary(
        bookId: String,
        month: YearMonth,
        wallets: List<Wallet>,
        partners: List<Partner>,
        transactions: List<Transaction>,
        orders: List<Order>,
        categories: List<Category>,
        purchaseItems: List<PurchaseItem>,
        materials: List<Material>,
    ): BusinessSummary {
        val activeBusinessWallets = wallets.filter {
            it.deletedAt == null && it.bookId == bookId && !it.isArchived
        }
        val cashTotal = activeBusinessWallets.sumOf { walletBalance(it, transactions) }

        val activePartners = partners.filter { it.deletedAt == null && it.bookId == bookId }
        val capitalByPartner = computeCapitalByPartner(
            bookId = bookId,
            partners = activePartners,
            transactions = transactions,
            wallets = wallets,
        )

        val totalCapitalRight = capitalByPartner.values.sum()
        val surplus = cashTotal - totalCapitalRight
        val profitWithdrawnByPartner = computeProfitWithdrawnByPartner(
            bookId = bookId,
            partners = activePartners,
            transactions = transactions,
            wallets = wallets,
        )
        val totalProfitWithdrawn = profitWithdrawnByPartner.values.sum()
        val totalCumulativeProfit = surplus + totalProfitWithdrawn
        val profitEarnedByPartner = profitShares(totalCumulativeProfit, activePartners)
        val shares = activePartners.associate { partner ->
            val earned = profitEarnedByPartner[partner.id] ?: 0L
            val withdrawn = profitWithdrawnByPartner[partner.id] ?: 0L
            partner.id to (earned - withdrawn)
        }

        val activeOrders = orders.filter { it.deletedAt == null && it.bookId == bookId }
        val paidOrderTxIds = activeOrders.mapNotNullTo(HashSet()) { it.paidTransactionId }
        val paidOrdersOmzet = activeOrders
            .filter { it.isPaid && toJakartaYearMonth(it.occurredAtMillis) == month }
            .sumOf { it.totalAmount }

        val directIncomeOmzet = transactions
            .filter { tx ->
                tx.deletedAt == null &&
                    tx.status == TxStatus.CONFIRMED &&
                    tx.bookId == bookId &&
                    tx.type == TxType.INCOME &&
                    tx.orderId == null &&
                    tx.id !in paidOrderTxIds &&
                    toJakartaYearMonth(tx.occurredAtMillis) == month
            }
            .sumOf { it.amount }

        val unpaidReceivables = activeOrders
            .filter { !it.isPaid }
            .sumOf { it.totalAmount }

        val monthlyBusinessExpenses = transactions.filter { tx ->
            tx.deletedAt == null &&
                tx.status == TxStatus.CONFIRMED &&
                tx.bookId == bookId &&
                tx.type == TxType.EXPENSE &&
                toJakartaYearMonth(tx.occurredAtMillis) == month
        }

        val costByCategory = buildCategoryBreakdown(monthlyBusinessExpenses, categories)

        val monthlyExpenseIds = monthlyBusinessExpenses.mapTo(HashSet()) { it.id }
        val materialsById = materials.filter { it.deletedAt == null }.associateBy { it.id }
        val costByMaterialKind = LinkedHashMap<MaterialKind, Long>()
        for (item in purchaseItems) {
            if (item.deletedAt != null || item.transactionId !in monthlyExpenseIds) continue
            val kind = item.materialId?.let { materialsById[it]?.kind } ?: MaterialKind.OTHER
            costByMaterialKind[kind] = (costByMaterialKind[kind] ?: 0L) + item.price
        }

        return BusinessSummary(
            bookId = bookId,
            month = month,
            cashTotal = cashTotal,
            capitalByPartner = capitalByPartner,
            totalCapitalRight = totalCapitalRight,
            surplus = surplus,
            profitShares = shares,
            profitWithdrawnByPartner = profitWithdrawnByPartner,
            profitEarnedByPartner = profitEarnedByPartner,
            monthlyOmzet = paidOrdersOmzet + directIncomeOmzet,
            unpaidReceivables = unpaidReceivables,
            costByCategory = costByCategory,
            costByMaterialKind = costByMaterialKind,
        )
    }

    private fun computeCapitalByPartner(
        bookId: String,
        partners: List<Partner>,
        transactions: List<Transaction>,
        wallets: List<Wallet>,
    ): Map<String, Long> {
        val capitalById = LinkedHashMap<String, Long>(partners.size)
        for (partner in partners) {
            capitalById[partner.id] = partner.openingCapital
        }
        if (partners.isEmpty()) return capitalById

        val partnerIds = partners.mapTo(HashSet()) { it.id }
        val selfPartnerId = partners.firstOrNull { it.isSelf }?.id
        val activeWallets = wallets.filter { it.deletedAt == null }
        val walletsById = activeWallets.associateBy { it.id }
        val bookWalletIds = activeWallets
            .filter { it.bookId == bookId }
            .mapTo(HashSet()) { it.id }

        for (tx in transactions) {
            if (!isLedgerEffective(tx)) continue
            if (tx.capitalEffect != CapitalEffect.CAPITAL_IN && tx.capitalEffect != CapitalEffect.CAPITAL_OUT) {
                continue
            }
            val touchesThisBook = tx.bookId == bookId ||
                tx.walletId in bookWalletIds ||
                (tx.toWalletId != null && tx.toWalletId in bookWalletIds)
            if (!touchesThisBook) continue
            if (isBeforeBookWalletOpening(tx, bookId, walletsById)) continue

            val targetPartnerId = tx.partnerId ?: selfPartnerId ?: continue
            if (targetPartnerId !in partnerIds) continue

            val current = capitalById.getValue(targetPartnerId)
            capitalById[targetPartnerId] = when (tx.capitalEffect) {
                CapitalEffect.CAPITAL_IN -> current + tx.amount
                CapitalEffect.CAPITAL_OUT -> current - tx.amount
                else -> current
            }
        }
        return capitalById
    }

    private fun computeProfitWithdrawnByPartner(
        bookId: String,
        partners: List<Partner>,
        transactions: List<Transaction>,
        wallets: List<Wallet>,
    ): Map<String, Long> {
        val withdrawnById = LinkedHashMap<String, Long>(partners.size)
        for (partner in partners) {
            withdrawnById[partner.id] = 0L
        }
        if (partners.isEmpty()) return withdrawnById

        val partnerIds = partners.mapTo(HashSet()) { it.id }
        val selfPartnerId = partners.firstOrNull { it.isSelf }?.id
        val activeWallets = wallets.filter { it.deletedAt == null }
        val walletsById = activeWallets.associateBy { it.id }
        val bookWalletIds = activeWallets
            .filter { it.bookId == bookId }
            .mapTo(HashSet()) { it.id }

        for (tx in transactions) {
            if (!isLedgerEffective(tx)) continue
            if (tx.capitalEffect != CapitalEffect.PROFIT_SHARE) continue
            val touchesThisBook = tx.bookId == bookId ||
                tx.walletId in bookWalletIds ||
                (tx.toWalletId != null && tx.toWalletId in bookWalletIds)
            if (!touchesThisBook) continue
            if (isBeforeBookWalletOpening(tx, bookId, walletsById)) continue

            val targetPartnerId = tx.partnerId ?: selfPartnerId ?: continue
            if (targetPartnerId !in partnerIds) continue

            withdrawnById[targetPartnerId] = withdrawnById.getValue(targetPartnerId) + tx.amount
        }
        return withdrawnById
    }

    private fun isLedgerEffective(tx: Transaction): Boolean =
        tx.deletedAt == null && tx.status == TxStatus.CONFIRMED && !tx.isHistorical

    private fun isBeforeBookWalletOpening(
        tx: Transaction,
        bookId: String,
        walletsById: Map<String, Wallet>,
    ): Boolean {
        val txDate = toJakartaDate(tx.occurredAtMillis)
        val sourceWallet = walletsById[tx.walletId]
        if (sourceWallet != null && sourceWallet.bookId == bookId && txDate.isBefore(sourceWallet.openingDate)) {
            return true
        }
        val destWallet = tx.toWalletId?.let { walletsById[it] }
        if (destWallet != null && destWallet.bookId == bookId && txDate.isBefore(destWallet.openingDate)) {
            return true
        }
        return false
    }

    private fun buildCategoryBreakdown(
        expenses: List<Transaction>,
        categories: List<Category>,
    ): List<CategoryBreakdown> {
        if (expenses.isEmpty()) return emptyList()
        val categoriesById = categories.filter { it.deletedAt == null }.associateBy { it.id }
        return expenses
            .groupBy { it.categoryId }
            .map { (catId, txs) ->
                val cat = catId?.let { categoriesById[it] }
                CategoryBreakdown(
                    categoryId = catId,
                    categoryName = cat?.name ?: "Tanpa Kategori",
                    colorKey = cat?.colorKey ?: "yellow",
                    total = txs.sumOf { it.amount },
                    transactionCount = txs.size,
                )
            }
            .sortedByDescending { it.total }
    }

    private fun toJakartaDate(millis: Long): LocalDate =
        Instant.ofEpochMilli(millis).atZone(JAKARTA_ZONE).toLocalDate()

    private fun toJakartaYearMonth(millis: Long): YearMonth =
        YearMonth.from(Instant.ofEpochMilli(millis).atZone(JAKARTA_ZONE))

    companion object {
        val JAKARTA_ZONE: ZoneId = ZoneId.of("Asia/Jakarta")
        private const val BPS_DENOMINATOR = 10_000L

        /**
         * Chronologically replays equipment capital pocket events for a business book:
         * - Purchases tagged [FundingPocket.CAPITAL] draw from the pocket first; excess spills into Operating.
         * - Manual [CapitalEffect.CAPITAL_IN] top-ups tagged [FundingPocket.CAPITAL] refill Capital directly
         *   without affecting the Operating working-capital pool.
         * - Paid-order INCOME diverts `refillBps` (default 30%) of the order's HPP/modal portion into Capital
         *   until Capital reaches `target` (100%); profit (`amount - HPP`) is never touched.
         */
        fun computeEquipmentCapitalSummary(
            book: Book,
            wallets: List<Wallet>,
            transactions: List<Transaction>,
            orderHppByOrderId: Map<String, Long>,
        ): EquipmentCapitalSummary {
            val target = book.equipmentCapitalTarget.coerceAtLeast(0L)
            val refillBps = book.capitalRefillBps.coerceIn(0, BPS_DENOMINATOR.toInt())
            val bizWalletIds = wallets
                .filter { it.deletedAt == null && it.bookId == book.id }
                .mapTo(HashSet()) { it.id }

            var balance = target
            var borrowedFromOperating = 0L
            var totalEquipmentSpent = 0L
            var totalRefilledFromSales = 0L
            var totalManualTopUp = 0L

            val orderedTxs = transactions
                .filter { it.deletedAt == null && it.status == TxStatus.CONFIRMED && !it.isHistorical }
                .sortedWith(
                    compareBy<Transaction> { it.occurredAtMillis }
                        .thenBy { it.createdAt }
                        .thenBy { it.id },
                )

            for (tx in orderedTxs) {
                val touchesBiz = tx.bookId == book.id ||
                    tx.walletId in bizWalletIds ||
                    (tx.toWalletId != null && tx.toWalletId in bizWalletIds)
                if (!touchesBiz) continue

                when {
                    tx.type == TxType.EXPENSE && tx.fundingPocket == FundingPocket.CAPITAL && tx.bookId == book.id -> {
                        totalEquipmentSpent += tx.amount
                        if (tx.amount <= balance) {
                            balance -= tx.amount
                        } else {
                            val excess = tx.amount - balance
                            balance = 0L
                            borrowedFromOperating += excess
                        }
                    }

                    tx.fundingPocket == FundingPocket.CAPITAL && tx.capitalEffect == CapitalEffect.CAPITAL_IN -> {
                        totalManualTopUp += tx.amount
                        if (borrowedFromOperating > 0L) {
                            val repaid = minOf(tx.amount, borrowedFromOperating)
                            borrowedFromOperating -= repaid
                        }
                        balance += tx.amount
                    }

                    tx.type == TxType.INCOME && tx.bookId == book.id && tx.orderId != null && target > 0L && balance < target -> {
                        val orderHpp = (orderHppByOrderId[tx.orderId] ?: 0L).coerceAtLeast(0L)
                        val modalPortion = minOf(tx.amount, orderHpp).coerceAtLeast(0L)
                        if (modalPortion > 0L && refillBps > 0) {
                            val refillCandidate = BigInteger.valueOf(modalPortion)
                                .multiply(BigInteger.valueOf(refillBps.toLong()))
                                .divide(BigInteger.valueOf(BPS_DENOMINATOR))
                                .longValueExact()
                            val deficit = (target - balance).coerceAtLeast(0L)
                            val toCapital = minOf(refillCandidate, deficit)
                            balance += toCapital
                            totalRefilledFromSales += toCapital
                            if (borrowedFromOperating > 0L) {
                                borrowedFromOperating = (borrowedFromOperating - toCapital).coerceAtLeast(0L)
                            }
                        }
                    }
                }
            }

            return EquipmentCapitalSummary(
                target = target,
                refillBps = refillBps,
                balance = balance,
                deficit = (target - balance).coerceAtLeast(0L),
                borrowedFromOperating = borrowedFromOperating,
                totalEquipmentSpent = totalEquipmentSpent,
                totalRefilledFromSales = totalRefilledFromSales,
                totalManualTopUp = totalManualTopUp,
            )
        }
    }
}
