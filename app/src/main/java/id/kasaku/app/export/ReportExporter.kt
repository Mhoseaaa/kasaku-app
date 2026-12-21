package id.kasaku.app.export

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import id.kasaku.app.core.money.Rupiah
import id.kasaku.app.domain.ledger.DefaultLedgerCalculator
import id.kasaku.app.domain.model.Category
import id.kasaku.app.domain.model.Order
import id.kasaku.app.domain.model.Transaction
import id.kasaku.app.domain.model.TxStatus
import id.kasaku.app.domain.model.TxType
import id.kasaku.app.domain.model.Wallet
import java.io.File
import java.time.Instant
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

object ReportExporter {

    private val dateFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)

    /** Neutralizes spreadsheet formula injection for exported CSV text cells. */
    fun csvCell(raw: String): String {
        val safe = if (raw.isNotEmpty() && raw[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) {
            "'$raw"
        } else {
            raw
        }
        val escaped = safe.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    fun buildMonthlyCsv(
        month: YearMonth,
        bookName: String,
        transactions: List<Transaction>,
        orders: List<Order>,
        categories: List<Category>,
        wallets: List<Wallet>,
    ): String {
        val zone = DefaultLedgerCalculator.JAKARTA_ZONE
        val cats = categories.associateBy { it.id }
        val wals = wallets.associateBy { it.id }
        val monthTxs = transactions
            .filter {
                it.deletedAt == null && it.status == TxStatus.CONFIRMED &&
                    YearMonth.from(Instant.ofEpochMilli(it.occurredAtMillis).atZone(zone)) == month
            }
            .sortedBy { it.occurredAtMillis }

        val incomeTotal = monthTxs.filter { it.type == TxType.INCOME }.sumOf { it.amount }
        val expenseTotal = monthTxs.filter { it.type == TxType.EXPENSE }.sumOf { it.amount }
        val monthOrders = orders.filter {
            it.deletedAt == null &&
                YearMonth.from(Instant.ofEpochMilli(it.occurredAtMillis).atZone(zone)) == month
        }

        val sb = StringBuilder()
        sb.appendLine("Kasaku Monthly Report,${csvCell(bookName)},$month")
        sb.appendLine("Total Income,$incomeTotal")
        sb.appendLine("Total Expense,$expenseTotal")
        sb.appendLine("Net Cashflow,${incomeTotal - expenseTotal}")
        sb.appendLine("Orders Count,${monthOrders.size}")
        sb.appendLine("Orders Paid Total,${monthOrders.filter { it.isPaid }.sumOf { it.totalAmount }}")
        sb.appendLine("Orders Unpaid Total,${monthOrders.filter { !it.isPaid }.sumOf { it.totalAmount }}")
        sb.appendLine()
        sb.appendLine("Date,Type,Category,Wallet,Merchant,Note,Amount")
        for (tx in monthTxs) {
            val d = Instant.ofEpochMilli(tx.occurredAtMillis).atZone(zone).toLocalDate().format(dateFmt)
            val cat = cats[tx.categoryId]?.name.orEmpty()
            val wal = wals[tx.walletId]?.name.orEmpty()
            sb.appendLine(
                listOf(
                    csvCell(d),
                    csvCell(tx.type.name),
                    csvCell(cat),
                    csvCell(wal),
                    csvCell(tx.merchant),
                    csvCell(tx.note),
                    tx.amount.toString(),
                ).joinToString(","),
            )
        }
        return sb.toString()
    }

    fun exportAndShareCsv(
        context: Context,
        month: YearMonth,
        bookName: String,
        transactions: List<Transaction>,
        orders: List<Order>,
        categories: List<Category>,
        wallets: List<Wallet>,
    ): File {
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val safeBook = bookName.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "kasaku" }
        val file = File(dir, "kasaku_${safeBook}_$month.csv")
        file.writeText(
            buildMonthlyCsv(month, bookName, transactions, orders, categories, wallets),
            Charsets.UTF_8,
        )
        shareFile(context, file, "text/csv", "Laporan CSV $bookName ($month)")
        return file
    }

    fun exportAndSharePdf(
        context: Context,
        month: YearMonth,
        bookName: String,
        transactions: List<Transaction>,
        orders: List<Order>,
        categories: List<Category>,
        wallets: List<Wallet>,
    ): File {
        val zone = DefaultLedgerCalculator.JAKARTA_ZONE
        val cats = categories.associateBy { it.id }
        val wals = wallets.associateBy { it.id }
        val monthTxs = transactions
            .filter {
                it.deletedAt == null && it.status == TxStatus.CONFIRMED &&
                    YearMonth.from(Instant.ofEpochMilli(it.occurredAtMillis).atZone(zone)) == month
            }
            .sortedBy { it.occurredAtMillis }
        val incomeTotal = monthTxs.filter { it.type == TxType.INCOME }.sumOf { it.amount }
        val expenseTotal = monthTxs.filter { it.type == TxType.EXPENSE }.sumOf { it.amount }

        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 36f
        val titlePaint = Paint().apply { color = Color.BLACK; textSize = 18f; isFakeBoldText = true }
        val headingPaint = Paint().apply { color = Color.BLACK; textSize = 12f; isFakeBoldText = true }
        val bodyPaint = Paint().apply { color = Color.DKGRAY; textSize = 10f }

        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas: Canvas = page.canvas
        var y = 48f

        fun newPage() {
            doc.finishPage(page)
            pageNum += 1
            page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            canvas = page.canvas
            y = 48f
        }

        canvas.drawText("Kasaku - Laporan Bulanan ($month)", margin, y, titlePaint)
        y += 22f
        canvas.drawText("Buku: $bookName", margin, y, headingPaint)
        y += 20f
        canvas.drawText("Pemasukan : ${Rupiah.format(incomeTotal)}", margin, y, bodyPaint); y += 14f
        canvas.drawText("Pengeluaran : ${Rupiah.format(expenseTotal)}", margin, y, bodyPaint); y += 14f
        canvas.drawText("Arus Kas Bersih : ${Rupiah.format(incomeTotal - expenseTotal)}", margin, y, headingPaint); y += 22f

        val catTotals = monthTxs
            .filter { it.type == TxType.EXPENSE }
            .groupBy { cats[it.categoryId]?.name ?: "Lainnya" }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
            .entries.sortedByDescending { it.value }
        if (catTotals.isNotEmpty()) {
            canvas.drawText("Pengeluaran per Kategori", margin, y, headingPaint); y += 16f
            for ((catName, total) in catTotals) {
                if (y > pageHeight - 48f) newPage()
                canvas.drawText("- $catName: ${Rupiah.format(total)}", margin + 8f, y, bodyPaint)
                y += 14f
            }
            y += 10f
        }

        canvas.drawText("Rincian Transaksi (${monthTxs.size})", margin, y, headingPaint); y += 16f
        for (tx in monthTxs) {
            if (y > pageHeight - 48f) newPage()
            val d = Instant.ofEpochMilli(tx.occurredAtMillis).atZone(zone).toLocalDate().format(dateFmt)
            val wal = wals[tx.walletId]?.name.orEmpty()
            val desc = tx.note.ifBlank { tx.merchant }.ifBlank { cats[tx.categoryId]?.name ?: tx.type.name }
            val line = "$d | ${tx.type.name.take(3)} | ${desc.take(32)} | $wal"
            canvas.drawText(line, margin, y, bodyPaint)
            val amtText = Rupiah.format(tx.amount)
            val amtWidth = bodyPaint.measureText(amtText)
            canvas.drawText(amtText, pageWidth - margin - amtWidth, y, bodyPaint)
            y += 13f
        }
        doc.finishPage(page)

        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val safeBook = bookName.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "kasaku" }
        val file = File(dir, "kasaku_${safeBook}_$month.pdf")
        file.outputStream().use { doc.writeTo(it) }
        doc.close()

        shareFile(context, file, "application/pdf", "Laporan PDF $bookName ($month)")
        return file
    }

    private fun shareFile(context: Context, file: File, mimeType: String, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
