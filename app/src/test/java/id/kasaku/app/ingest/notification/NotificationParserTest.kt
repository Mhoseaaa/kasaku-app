package id.kasaku.app.ingest.notification

import id.kasaku.app.domain.model.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class NotificationParserTest {

    private val now = Instant.parse("2026-12-18T11:30:00Z")

    @Test
    fun parseMyBcaExpenseAndIncome_extractsAmountTypeMerchantAndMask() {
        val expense = NotificationParserRegistry.parse(
            packageName = "com.bca.mybca.omni.android",
            title = "Transaksi QRIS Berhasil",
            text = "Pembayaran QRIS Rp 61.000 di BAKSO KOTA dari Rek **5661 berhasil.",
            postedAt = now,
        )
        assertNotNull(expense)
        assertEquals(TxType.EXPENSE, expense!!.type)
        assertEquals(61_000L, expense.amount)
        assertEquals("5661", expense.accountMask)
        assertEquals("BAKSO KOTA", expense.merchant)

        val income = NotificationParserRegistry.parse(
            packageName = "com.bca.mybca.omni.android",
            title = "Dana Masuk",
            text = "Transfer masuk Rp 250.000 dari IBU GURU ke Rek **5661.",
            postedAt = now,
        )
        assertNotNull(income)
        assertEquals(TxType.INCOME, income!!.type)
        assertEquals(250_000L, income.amount)
        assertEquals("5661", income.accountMask)
        assertEquals("IBU GURU", income.merchant)
    }

    @Test
    fun parseEwalletsExpenseAndIncome_gopayDanaOvoShopeePay() {
        val gopayOut = NotificationParserRegistry.parse(
            packageName = "com.gojek.app",
            title = "GoPay",
            text = "Kamu bayar Rp 38.000 ke Sancha pakai GoPay.",
            postedAt = now,
        )
        assertEquals(TxType.EXPENSE, gopayOut?.type)
        assertEquals(38_000L, gopayOut?.amount)

        val danaIn = NotificationParserRegistry.parse(
            packageName = "id.dana",
            title = "Saldo DANA Bertambah",
            text = "Kamu menerima Rp 150.000 dari Koh Daniel.",
            postedAt = now,
        )
        assertEquals(TxType.INCOME, danaIn?.type)
        assertEquals(150_000L, danaIn?.amount)

        val ovoOut = NotificationParserRegistry.parse(
            packageName = "ovo.id",
            title = "Pembayaran OVO",
            text = "Pembayaran sebesar Rp 89.000 di Nyonya Pang berhasil.",
            postedAt = now,
        )
        assertEquals(TxType.EXPENSE, ovoOut?.type)
        assertEquals(89_000L, ovoOut?.amount)

        val shopeeIn = NotificationParserRegistry.parse(
            packageName = "com.shopeepay.id",
            title = "Uang Masuk ShopeePay",
            text = "Terima transfer Rp 125.000 dari Mama Lisa.",
            postedAt = now,
        )
        assertEquals(TxType.INCOME, shopeeIn?.type)
        assertEquals(125_000L, shopeeIn?.amount)
    }

    @Test
    fun parsePromoOrOtpNotification_returnsNull() {
        val promo = NotificationParserRegistry.parse(
            packageName = "com.gojek.app",
            title = "Diskon 50% hari ini!",
            text = "Voucher makan spesial buat kamu, klaim sekarang.",
            postedAt = now,
        )
        assertNull(promo)

        val otp = NotificationParserRegistry.parse(
            packageName = "com.bca.mybca.omni.android",
            title = "Kode OTP",
            text = "Jangan bagikan kode OTP 881234 kepada siapapun.",
            postedAt = now,
        )
        assertNull(otp)
    }

    @Test
    fun computeSourceRef_bucketsWithin60SecondsToDeduplicateRedelivery() {
        val ref1 = NotificationParserRegistry.computeSourceRef(
            packageName = "com.bca.mybca.omni.android",
            postedAtMillis = 1_797_600_001_000L,
            title = "QRIS",
            text = "Rp 61.000 Bakso Kota",
        )
        val ref2 = NotificationParserRegistry.computeSourceRef(
            packageName = "com.bca.mybca.omni.android",
            postedAtMillis = 1_797_600_020_000L,
            title = "QRIS",
            text = "Rp 61.000 Bakso Kota",
        )
        val refDifferent = NotificationParserRegistry.computeSourceRef(
            packageName = "com.bca.mybca.omni.android",
            postedAtMillis = 1_797_600_001_000L,
            title = "QRIS",
            text = "Rp 89.000 Nyonya Pang",
        )
        assertEquals(ref1, ref2)
        assertNotEquals(ref1, refDifferent)
    }
}
