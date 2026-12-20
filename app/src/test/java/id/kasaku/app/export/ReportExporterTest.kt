package id.kasaku.app.export

import id.kasaku.app.domain.model.Category
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.Transaction
import id.kasaku.app.domain.model.TxType
import id.kasaku.app.domain.model.Wallet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class ReportExporterTest {

    @Test
    fun `csvCell neutralizes formula injection and escapes quotes`() {
        assertEquals("\"'=SUM(A1)\"", ReportExporter.csvCell("=SUM(A1)"))
        assertEquals("\"'+123\"", ReportExporter.csvCell("+123"))
        assertEquals("\"Toko \"\"A\"\"\"", ReportExporter.csvCell("Toko \"A\""))
    }

    @Test
    fun `buildMonthlyCsv includes only target month confirmed transactions`() {
        val zone = ZoneId.of("Asia/Jakarta")
        val dec = LocalDate.of(2026, 12, 10).atStartOfDay(zone).toInstant().toEpochMilli()
        val nov = LocalDate.of(2026, 11, 10).atStartOfDay(zone).toInstant().toEpochMilli()
        val txs = listOf(
            Transaction("t1", TxType.INCOME, walletId = "w1", bookId = "b1", amount = 500_000L, occurredAtMillis = dec, merchant = "Lisa"),
            Transaction("t2", TxType.EXPENSE, walletId = "w1", bookId = "b1", amount = 200_000L, occurredAtMillis = dec, categoryId = "c1", note = "Telur"),
            Transaction("t3", TxType.EXPENSE, walletId = "w1", bookId = "b1", amount = 99_000L, occurredAtMillis = nov, categoryId = "c1", note = "Old"),
        )
        val csv = ReportExporter.buildMonthlyCsv(
            month = YearMonth.of(2026, 12),
            bookName = "Usaha",
            transactions = txs,
            orders = emptyList(),
            categories = listOf(Category("c1", BookKind.BUSINESS, "Bahan")),
            wallets = listOf(Wallet("w1", "b1", "BCA", openingDate = LocalDate.of(2026, 12, 1))),
        )
        assertTrue(csv.contains("Total Income,500000"))
        assertTrue(csv.contains("Total Expense,200000"))
        assertTrue(csv.contains("Net Cashflow,300000"))
        assertTrue(!csv.contains("\"Old\""))
    }
}
