package id.kasaku.app.domain.ledger

import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.BusinessSummary
import id.kasaku.app.domain.model.CapitalEffect
import id.kasaku.app.domain.model.Category
import id.kasaku.app.domain.model.Material
import id.kasaku.app.domain.model.MonthlySummary
import id.kasaku.app.domain.model.Order
import id.kasaku.app.domain.model.Partner
import id.kasaku.app.domain.model.PurchaseItem
import id.kasaku.app.domain.model.Transaction
import id.kasaku.app.domain.model.TxType
import id.kasaku.app.domain.model.Wallet
import java.time.YearMonth

/**
 * Pure Kotlin domain engine for Kasaku wallet balances, capital rights, profit splits,
 * and monthly personal/business summaries using `Asia/Jakarta` calendar boundaries.
 */
interface LedgerCalculator {

    fun deriveCapitalEffect(
        type: TxType,
        sourceWalletBookKind: BookKind,
        targetBookKind: BookKind,
        destinationWalletBookKind: BookKind? = null,
        requestedTransferEffect: CapitalEffect? = null,
    ): CapitalEffect

    fun walletBalance(
        wallet: Wallet,
        transactions: List<Transaction>,
    ): Long

    fun partnerCapital(
        partner: Partner,
        transactions: List<Transaction>,
        wallets: List<Wallet> = emptyList(),
    ): Long

    fun profitShares(
        surplus: Long,
        partners: List<Partner>,
    ): Map<String, Long>

    fun monthlySummary(
        bookId: String,
        month: YearMonth,
        transactions: List<Transaction>,
        categories: List<Category> = emptyList(),
    ): MonthlySummary

    fun businessSummary(
        bookId: String,
        month: YearMonth,
        wallets: List<Wallet>,
        partners: List<Partner>,
        transactions: List<Transaction>,
        orders: List<Order> = emptyList(),
        categories: List<Category> = emptyList(),
        purchaseItems: List<PurchaseItem> = emptyList(),
        materials: List<Material> = emptyList(),
    ): BusinessSummary
}
