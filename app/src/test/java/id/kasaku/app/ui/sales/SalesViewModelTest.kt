package id.kasaku.app.ui.sales

import id.kasaku.app.data.local.SeedData
import id.kasaku.app.domain.ledger.DefaultLedgerCalculator
import id.kasaku.app.domain.model.Order
import id.kasaku.app.domain.model.OrderStage
import id.kasaku.app.domain.model.TxStatus
import id.kasaku.app.domain.model.TxType
import id.kasaku.app.testing.FakeKasakuRepository
import id.kasaku.app.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class SalesViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val jakartaZone = DefaultLedgerCalculator.JAKARTA_ZONE
    private val fixedInstant: Instant = LocalDateTime.of(2026, 12, 18, 14, 0)
        .atZone(jakartaZone)
        .toInstant()
    private val fixedClock: Clock = Clock.fixed(fixedInstant, jakartaZone)

    private fun jakartaMillis(year: Int, month: Int, day: Int, hour: Int = 10): Long =
        LocalDateTime.of(year, month, day, hour, 0)
            .atZone(jakartaZone)
            .toInstant()
            .toEpochMilli()

    @Test
    fun filterTabs_filterOrdersAccurately() = runTest {
        val repo = FakeKasakuRepository()
        val preset = SeedData.buildDemoBusinessPreset(nowMillis = fixedInstant.toEpochMilli())
        val orders = listOf(
            Order(
                id = "ord-1",
                bookId = "book-business",
                occurredAtMillis = jakartaMillis(2026, 12, 18, 9),
                buyer = "Ibu Sari",
                variantId = "var-lapis-utuh",
                qty = 1,
                unitPrice = 250_000L,
                isPaid = false,
            ),
            Order(
                id = "ord-2",
                bookId = "book-business",
                occurredAtMillis = jakartaMillis(2026, 12, 18, 11),
                buyer = "Pak Budi",
                variantId = "var-nastar-500",
                qty = 2,
                unitPrice = 120_000L,
                isPaid = true,
                paidTransactionId = "tx-paid-2",
            ),
            Order(
                id = "ord-3",
                bookId = "book-business",
                occurredAtMillis = jakartaMillis(2026, 12, 17, 15),
                buyer = "Mbak Dina",
                variantId = "var-lapis-mama-setengah",
                qty = 1,
                unitPrice = 130_000L,
                isPaid = false,
            ),
        )
        repo.setSeed(preset.copy(orders = orders))

        var seq = 0
        val viewModel = SalesViewModel(
            repository = repo,
            clock = fixedClock,
            idGenerator = { "gen-${++seq}" },
        )

        val initial = viewModel.uiState.value
        assertEquals(SalesFilter.SEMUA, initial.selectedFilter)
        assertEquals(3, initial.allCount)
        assertEquals(2, initial.unpaidCount)
        assertEquals(1, initial.paidCount)
        assertEquals(3, initial.orders.size)
        assertEquals(240_000L, initial.paidTotal)
        assertEquals(380_000L, initial.unpaidTotal)

        viewModel.selectFilter(SalesFilter.BELUM_BAYAR)
        val unpaidState = viewModel.uiState.value
        assertEquals(SalesFilter.BELUM_BAYAR, unpaidState.selectedFilter)
        assertEquals(listOf("ord-1", "ord-3"), unpaidState.orders.map { it.id })

        viewModel.selectFilter(SalesFilter.LUNAS)
        val paidState = viewModel.uiState.value
        assertEquals(SalesFilter.LUNAS, paidState.selectedFilter)
        assertEquals(listOf("ord-2"), paidState.orders.map { it.id })

        viewModel.selectFilter(SalesFilter.SEMUA)
        assertEquals(3, viewModel.uiState.value.orders.size)
    }

    @Test
    fun markOrderPaid_createsLinkedIncomeTxAndUpdatesTotals() = runTest {
        val repo = FakeKasakuRepository()
        val preset = SeedData.buildDemoBusinessPreset(nowMillis = fixedInstant.toEpochMilli())
        val unpaidOrder = Order(
            id = "ord-unpaid",
            bookId = "book-business",
            occurredAtMillis = jakartaMillis(2026, 12, 18, 9),
            buyer = "Ibu Rina",
            variantId = "var-lapis-utuh",
            qty = 2,
            unitPrice = 250_000L,
            isPaid = false,
        )
        repo.setSeed(preset.copy(orders = listOf(unpaidOrder)))

        val viewModel = SalesViewModel(
            repository = repo,
            clock = fixedClock,
            idGenerator = { "gen-1" },
        )

        assertEquals(0L, viewModel.uiState.value.paidTotal)
        assertEquals(500_000L, viewModel.uiState.value.unpaidTotal)

        viewModel.markOrderPaid("ord-unpaid")

        val updatedState = viewModel.uiState.value
        assertEquals(500_000L, updatedState.paidTotal)
        assertEquals(0L, updatedState.unpaidTotal)
        assertEquals(1, updatedState.paidCount)
        assertEquals(0, updatedState.unpaidCount)

        val updatedOrder = repo.getOrderById("ord-unpaid")
        assertNotNull(updatedOrder)
        assertTrue(updatedOrder!!.isPaid)
        assertNotNull(updatedOrder.paidTransactionId)

        val txs = repo.observeTransactions().first()
        val linkedTx = txs.firstOrNull { it.id == updatedOrder.paidTransactionId }
        assertNotNull(linkedTx)
        assertEquals(TxType.INCOME, linkedTx!!.type)
        assertEquals(TxStatus.CONFIRMED, linkedTx.status)
        assertEquals(500_000L, linkedTx.amount)
        assertEquals("ord-unpaid", linkedTx.orderId)
        assertEquals("wallet-tahapan", linkedTx.walletId)
        assertEquals("book-business", linkedTx.bookId)
        assertEquals("Ibu Rina", linkedTx.merchant)
    }

    @Test
    fun saveOrderAndDeleteOrder_updateTotalsAndSoftDelete() = runTest {
        val repo = FakeKasakuRepository()
        val preset = SeedData.buildDemoBusinessPreset(nowMillis = fixedInstant.toEpochMilli())
        repo.setSeed(preset)

        var seq = 0
        val viewModel = SalesViewModel(
            repository = repo,
            clock = fixedClock,
            idGenerator = { "ord-gen-${++seq}" },
        )

        // Add unpaid order
        viewModel.saveOrder(
            buyer = "Tante Ani",
            variantId = "var-kastengels-500",
            qty = 2,
            unitPrice = 135_000L,
            isPaid = false,
            note = "Ambil sore",
        )

        assertEquals(1, viewModel.uiState.value.allCount)
        assertEquals(270_000L, viewModel.uiState.value.unpaidTotal)
        assertEquals(0L, viewModel.uiState.value.paidTotal)

        // Add paid order
        viewModel.saveOrder(
            buyer = "Om Jaya",
            variantId = "var-lapis-utuh",
            qty = 1,
            unitPrice = 250_000L,
            isPaid = true,
        )

        assertEquals(2, viewModel.uiState.value.allCount)
        assertEquals(270_000L, viewModel.uiState.value.unpaidTotal)
        assertEquals(250_000L, viewModel.uiState.value.paidTotal)

        val paidTxs = repo.observeTransactions().first().filter { it.type == TxType.INCOME }
        assertEquals(1, paidTxs.size)
        assertEquals(250_000L, paidTxs.first().amount)

        // Delete unpaid order -> soft-deletes and updates unpaidTotal
        viewModel.deleteOrder("ord-gen-1")
        assertEquals(1, viewModel.uiState.value.allCount)
        assertEquals(0L, viewModel.uiState.value.unpaidTotal)
        assertEquals(250_000L, viewModel.uiState.value.paidTotal)
        assertEquals(null, repo.getOrderById("ord-gen-1"))
    }

    @Test
    fun supportsSearchByNameDateRangeAndSortToggle() = runTest {
        val repo = FakeKasakuRepository()
        val preset = SeedData.buildDemoBusinessPreset(nowMillis = fixedInstant.toEpochMilli())
        repo.setSeed(preset)

        val day10 = java.time.LocalDate.of(2026, 12, 10)
            .atStartOfDay(DefaultLedgerCalculator.JAKARTA_ZONE).toInstant().toEpochMilli()
        val day15 = java.time.LocalDate.of(2026, 12, 15)
            .atStartOfDay(DefaultLedgerCalculator.JAKARTA_ZONE).toInstant().toEpochMilli()
        val day19 = java.time.LocalDate.of(2026, 12, 19)
            .atStartOfDay(DefaultLedgerCalculator.JAKARTA_ZONE).toInstant().toEpochMilli()

        val viewModel = SalesViewModel(
            repository = repo,
            clock = Clock.fixed(fixedInstant, DefaultLedgerCalculator.JAKARTA_ZONE),
            idGenerator = { java.util.UUID.randomUUID().toString() },
        )

        viewModel.saveOrder(buyer = "Bu Sari", variantId = "var-lapis-utuh", qty = 1, unitPrice = 150_000L, isPaid = false, occurredAtMillis = day10)
        viewModel.saveOrder(buyer = "Pak Budi", variantId = "var-lapis-utuh", qty = 1, unitPrice = 150_000L, isPaid = false, occurredAtMillis = day15)
        viewModel.saveOrder(buyer = "Bu Ani", variantId = "var-lapis-utuh", qty = 1, unitPrice = 150_000L, isPaid = false, occurredAtMillis = day19)

        // Default: newest first
        assertEquals(listOf("Bu Ani", "Pak Budi", "Bu Sari"), viewModel.uiState.value.orders.map { it.buyer })

        // Toggle sort -> oldest first
        viewModel.toggleSortOrder()
        assertEquals(listOf("Bu Sari", "Pak Budi", "Bu Ani"), viewModel.uiState.value.orders.map { it.buyer })

        // Search by buyer name
        viewModel.setSearchQuery("sari")
        assertEquals(listOf("Bu Sari"), viewModel.uiState.value.orders.map { it.buyer })

        // Reset search, filter by date range
        viewModel.setSearchQuery("")
        viewModel.setDateRange(java.time.LocalDate.of(2026, 12, 12), java.time.LocalDate.of(2026, 12, 18))
        assertEquals(listOf("Pak Budi"), viewModel.uiState.value.orders.map { it.buyer })
    }

    @Test
    fun orderLifecycle_orderedThenProcessedThenPaid() = runTest {
        val repo = FakeKasakuRepository()
        val preset = SeedData.buildDemoBusinessPreset(nowMillis = fixedInstant.toEpochMilli())
        repo.setSeed(preset)

        var seq = 0
        val viewModel = SalesViewModel(
            repository = repo,
            clock = fixedClock,
            idGenerator = { "ord-stage-${++seq}" },
        )

        viewModel.saveOrder(
            buyer = "Bu Tini",
            variantId = "var-lapis-utuh",
            qty = 2,
            unitPrice = 100_000L,
            isPaid = false,
        )

        val created = repo.getOrderById("ord-stage-1")
        assertNotNull(created)
        assertEquals(OrderStage.ORDERED, created!!.stage)
        assertFalse(created.isPaid)
        assertTrue(repo.observeTransactions().first().none { it.orderId == "ord-stage-1" })

        viewModel.markOrderProcessed("ord-stage-1")
        val processed = repo.getOrderById("ord-stage-1")
        assertNotNull(processed)
        assertEquals(OrderStage.PROCESSED, processed!!.stage)
        assertFalse(processed.isPaid)
        assertTrue(repo.observeTransactions().first().none { it.orderId == "ord-stage-1" })
        assertEquals(1, viewModel.uiState.value.unpaidCount)
        assertEquals(0, viewModel.uiState.value.paidCount)

        viewModel.markOrderPaid("ord-stage-1")
        val paid = repo.getOrderById("ord-stage-1")
        assertNotNull(paid)
        assertEquals(OrderStage.PAID, paid!!.stage)
        assertTrue(paid.isPaid)
        assertNotNull(paid.paidTransactionId)
        assertEquals(1, repo.observeTransactions().first().count { it.orderId == "ord-stage-1" })
        assertEquals(0, viewModel.uiState.value.unpaidCount)
        assertEquals(1, viewModel.uiState.value.paidCount)
    }

    @Test
    fun independentDeliveryAndPayment_upfrontAndCodFlows() = runTest {
        val repo = FakeKasakuRepository()
        val preset = SeedData.buildDemoBusinessPreset(nowMillis = fixedInstant.toEpochMilli())
        repo.setSeed(preset)

        var seq = 0
        val viewModel = SalesViewModel(
            repository = repo,
            clock = fixedClock,
            idGenerator = { "ord-flow-${++seq}" },
        )

        // 1) Upfront payment before baking: stays ORDERED (stock not yet consumed), isPaid=true, isDelivered=false, !isCompleted
        viewModel.saveOrder(
            buyer = "Bu Maya",
            variantId = "var-lapis-utuh",
            qty = 1,
            unitPrice = 250_000L,
            isPaid = false,
        )
        viewModel.markOrderPaid("ord-flow-1")
        val upfrontPaid = viewModel.uiState.value.orders.first { it.id == "ord-flow-1" }
        assertTrue(upfrontPaid.isPaid)
        assertEquals(OrderStage.ORDERED, upfrontPaid.stage)
        assertFalse(upfrontPaid.isDelivered)
        assertFalse(upfrontPaid.isCompleted)

        // Advance production -> transitions stage out of ORDERED (stock consumed), still not delivered
        viewModel.markOrderProcessed("ord-flow-1")
        val upfrontProcessed = viewModel.uiState.value.orders.first { it.id == "ord-flow-1" }
        assertTrue(upfrontProcessed.isPaid)
        assertEquals(OrderStage.PAID, upfrontProcessed.stage)
        assertFalse(upfrontProcessed.isDelivered)
        assertFalse(upfrontProcessed.isCompleted)

        // Deliver -> now completed (moves to Completed Archive)
        viewModel.markOrderDelivered("ord-flow-1")
        val upfrontDelivered = viewModel.uiState.value.orders.first { it.id == "ord-flow-1" }
        assertTrue(upfrontDelivered.isPaid)
        assertTrue(upfrontDelivered.isDelivered)
        assertTrue(upfrontDelivered.isCompleted)

        // 2) COD flow: ORDERED -> PROCESSED -> DELIVERED (still unpaid, !isCompleted) -> PAID (isCompleted)
        viewModel.saveOrder(
            buyer = "Pak Andi",
            variantId = "var-lapis-utuh",
            qty = 1,
            unitPrice = 250_000L,
            isPaid = false,
        )
        viewModel.markOrderProcessed("ord-flow-2")
        viewModel.markOrderDelivered("ord-flow-2")
        val codDelivered = viewModel.uiState.value.orders.first { it.id == "ord-flow-2" }
        assertFalse(codDelivered.isPaid)
        assertTrue(codDelivered.isDelivered)
        assertFalse(codDelivered.isCompleted)

        viewModel.markOrderPaid("ord-flow-2")
        val codPaid = viewModel.uiState.value.orders.first { it.id == "ord-flow-2" }
        assertTrue(codPaid.isPaid)
        assertTrue(codPaid.isDelivered)
        assertTrue(codPaid.isCompleted)
    }

    @Test
    fun editOrder_doesNotJumpAboveNewerOrderInNewestSort() = runTest {
        val repo = FakeKasakuRepository()
        val preset = SeedData.buildDemoBusinessPreset(nowMillis = fixedInstant.toEpochMilli())
        repo.setSeed(preset)

        var now = jakartaMillis(2026, 12, 18, 10)
        val mutableClock = object : Clock() {
            override fun getZone() = jakartaZone
            override fun withZone(zone: java.time.ZoneId?) = this
            override fun instant(): Instant = Instant.ofEpochMilli(now)
        }
        var seq = 0
        val viewModel = SalesViewModel(
            repository = repo,
            clock = mutableClock,
            idGenerator = { "ord-sort-${++seq}" },
        )

        val day15 = jakartaMillis(2026, 12, 15, 10)
        val day18 = jakartaMillis(2026, 12, 18, 10)
        viewModel.saveOrder(buyer = "Lama", variantId = "var-lapis-utuh", qty = 1, unitPrice = 100_000L, isPaid = false, occurredAtMillis = day15)
        now += 60_000L
        viewModel.saveOrder(buyer = "Baru", variantId = "var-lapis-utuh", qty = 1, unitPrice = 100_000L, isPaid = false, occurredAtMillis = day18)
        assertEquals(listOf("Baru", "Lama"), viewModel.uiState.value.orders.map { it.buyer })

        // Edit older order later -> must remain below "Baru"
        now += 600_000L
        viewModel.saveOrder(
            editingOrderId = "ord-sort-1",
            buyer = "Lama (Edited)",
            variantId = "var-lapis-utuh",
            qty = 2,
            unitPrice = 100_000L,
            isPaid = false,
            occurredAtMillis = day15,
        )
        assertEquals(listOf("Baru", "Lama (Edited)"), viewModel.uiState.value.orders.map { it.buyer })
    }

    @Test
    fun bulkActions_advanceMarkPaidAndDeleteSelectedOrders() = runTest {
        val repo = FakeKasakuRepository()
        val preset = SeedData.buildDemoBusinessPreset(nowMillis = fixedInstant.toEpochMilli())
        repo.setSeed(preset)

        var seq = 0
        val viewModel = SalesViewModel(
            repository = repo,
            clock = fixedClock,
            idGenerator = { "ord-bulk-${++seq}" },
        )

        viewModel.saveOrder(buyer = "A", variantId = "var-lapis-utuh", qty = 1, unitPrice = 100_000L, isPaid = false)
        viewModel.saveOrder(buyer = "B", variantId = "var-lapis-utuh", qty = 1, unitPrice = 150_000L, isPaid = false)
        viewModel.markOrderProcessed("ord-bulk-2")

        // Bulk advance: A (ORDERED -> PROCESSED), B (PROCESSED -> DELIVERED)
        viewModel.bulkAdvanceDeliveryStage(setOf("ord-bulk-1", "ord-bulk-2"))
        assertEquals(OrderStage.PROCESSED, repo.getOrderById("ord-bulk-1")?.stage)
        assertFalse(repo.getOrderById("ord-bulk-1")!!.isDelivered)
        assertTrue(repo.getOrderById("ord-bulk-2")!!.isDelivered)

        // Bulk mark paid -> both paid + 2 linked income transactions
        viewModel.bulkMarkPaid(setOf("ord-bulk-1", "ord-bulk-2"))
        assertEquals(2, viewModel.uiState.value.paidCount)
        assertEquals(250_000L, viewModel.uiState.value.paidTotal)

        // Bulk delete -> both soft-deleted along with linked income txs
        viewModel.bulkDeleteOrders(setOf("ord-bulk-1", "ord-bulk-2"))
        assertEquals(0, viewModel.uiState.value.allCount)
        assertTrue(repo.observeTransactions().first().none { it.orderId == "ord-bulk-1" || it.orderId == "ord-bulk-2" })
    }
}
