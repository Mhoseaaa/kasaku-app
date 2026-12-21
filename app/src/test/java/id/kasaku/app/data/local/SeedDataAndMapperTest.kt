package id.kasaku.app.data.local

import id.kasaku.app.domain.ledger.DefaultLedgerCalculator
import id.kasaku.app.domain.model.Book
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.CapitalEffect
import id.kasaku.app.domain.model.Category
import id.kasaku.app.domain.model.HppPricePolicy
import id.kasaku.app.domain.model.Material
import id.kasaku.app.domain.model.MaterialKind
import id.kasaku.app.domain.model.Order
import id.kasaku.app.domain.model.Partner
import id.kasaku.app.domain.model.Product
import id.kasaku.app.domain.model.PurchaseItem
import id.kasaku.app.domain.model.SaleVariant
import id.kasaku.app.domain.model.Transaction
import id.kasaku.app.domain.model.TxSource
import id.kasaku.app.domain.model.TxStatus
import id.kasaku.app.domain.model.TxType
import id.kasaku.app.domain.model.Wallet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class SeedDataAndMapperTest {

    @Test
    fun entityDomainRoundTrip_preservesAllFieldsLosslessly() {
        val book = Book(
            id = "book-1",
            name = "Usaha Utama",
            kind = BookKind.BUSINESS,
            syncSheetId = "sheet-abc-123",
            hppPricePolicy = HppPricePolicy.AVERAGE,
            createdAt = 1_700_000_000_000L,
            updatedAt = 1_700_000_100_000L,
            deletedAt = 1_700_000_200_000L,
        )
        assertEquals(book, book.toEntity().toDomain())

        val wallet = Wallet(
            id = "wallet-1",
            bookId = "book-1",
            name = "Tabungan Utama",
            bankLabel = "Bank Lokal",
            accountMask = "1234",
            openingBalance = 1_250_500L,
            openingDate = LocalDate.of(2026, 12, 18),
            isArchived = true,
            createdAt = 100L,
            updatedAt = 200L,
            deletedAt = 300L,
        )
        assertEquals(wallet, wallet.toEntity().toDomain())

        val partner = Partner(
            id = "partner-1",
            bookId = "book-1",
            name = "Rekan Satu",
            shareBps = 6_250,
            isSelf = true,
            openingCapital = 750_000L,
            createdAt = 101L,
            updatedAt = 201L,
            deletedAt = 301L,
        )
        assertEquals(partner, partner.toEntity().toDomain())

        val category = Category(
            id = "cat-1",
            bookKind = BookKind.PERSONAL,
            name = "Makan & Minum",
            iconKey = "utensils",
            colorKey = "coral",
            sortOrder = 3,
            isArchived = true,
            createdAt = 102L,
            updatedAt = 202L,
            deletedAt = 302L,
        )
        assertEquals(category, category.toEntity().toDomain())

        val tx = Transaction(
            id = "tx-1",
            type = TxType.TRANSFER,
            status = TxStatus.DRAFT,
            source = TxSource.NOTIFICATION,
            sourceRef = "notif:pkg:999",
            walletId = "wallet-1",
            toWalletId = "wallet-2",
            bookId = "book-1",
            amount = 877_000L,
            occurredAtMillis = 1_797_570_000_000L,
            merchant = "Toko Bahan",
            note = "Setoran balik modal",
            categoryId = "cat-1",
            capitalEffect = CapitalEffect.PROFIT_SHARE,
            partnerId = "partner-1",
            orderId = "order-1",
            isHistorical = true,
            aiConfidence = 0.92f,
            rawText = "Transfer Rp877.000 berhasil",
            createdAt = 103L,
            updatedAt = 203L,
            deletedAt = 303L,
        )
        assertEquals(tx, tx.toEntity().toDomain())

        val item = PurchaseItem(
            id = "item-1",
            transactionId = "tx-1",
            materialId = "mat-1",
            nameRaw = "Mentega Asin 250g",
            qtyLabel = "2 pcs",
            contentQty = 500.0,
            contentUnit = "gram",
            price = 84_000L,
            createdAt = 104L,
            updatedAt = 204L,
            deletedAt = 304L,
        )
        assertEquals(item, item.toEntity().toDomain())

        val material = Material(
            id = "mat-1",
            bookId = "book-1",
            name = "Mentega",
            kind = MaterialKind.INGREDIENT,
            baseUnit = "gram",
            aliases = listOf("butter", "mentega \"asin\", premium"),
            lowStockThreshold = 250.5,
            createdAt = 105L,
            updatedAt = 205L,
            deletedAt = 305L,
        )
        assertEquals(material, material.toEntity().toDomain())

        val emptyAliasMaterial = material.copy(id = "mat-2", aliases = emptyList(), deletedAt = null)
        assertEquals(emptyAliasMaterial, emptyAliasMaterial.toEntity().toDomain())

        val product = Product(
            id = "prod-1",
            bookId = "book-1",
            name = "Produk Contoh",
            createdAt = 106L,
            updatedAt = 206L,
            deletedAt = 306L,
        )
        assertEquals(product, product.toEntity().toDomain())

        val variant = SaleVariant(
            id = "var-1",
            bookId = "book-1",
            productId = "prod-1",
            name = "Kemasan Kecil",
            price = 95_000L,
            portionFactor = 0.5,
            createdAt = 107L,
            updatedAt = 207L,
            deletedAt = 307L,
        )
        assertEquals(variant, variant.toEntity().toDomain())

        val order = Order(
            id = "order-1",
            bookId = "book-1",
            occurredAtMillis = 1_797_580_000_000L,
            buyer = "Pelanggan A",
            variantId = "var-1",
            qty = 3,
            unitPrice = 95_000L,
            isPaid = true,
            paidTransactionId = "tx-1",
            note = "Kirim sore",
            createdAt = 108L,
            updatedAt = 208L,
            deletedAt = 308L,
        )
        assertEquals(order, order.toEntity().toDomain())
    }

    @Test
    fun buildDefaultLocalSeed_isNeutralPersonalBookWithOneCashWalletAndPersonalCategories() {
        val seed = SeedData.buildDefaultLocalSeed(
            nowMillis = 1_797_552_000_000L,
            openingDate = LocalDate.of(2026, 12, 18),
        )

        assertEquals(1, seed.books.size)
        val personalBook = seed.books.single()
        assertEquals(BookKind.PERSONAL, personalBook.kind)

        assertEquals(1, seed.wallets.size)
        val cashWallet = seed.wallets.single()
        assertEquals(personalBook.id, cashWallet.bookId)
        assertEquals(0L, cashWallet.openingBalance)
        assertEquals(LocalDate.of(2026, 12, 18), cashWallet.openingDate)
        assertFalse(cashWallet.isArchived)

        assertTrue(seed.partners.isEmpty())
        assertTrue(seed.transactions.isEmpty())
        assertTrue(seed.purchaseItems.isEmpty())
        assertTrue(seed.materials.isEmpty())
        assertTrue(seed.products.isEmpty())
        assertTrue(seed.saleVariants.isEmpty())
        assertTrue(seed.orders.isEmpty())

        assertTrue(seed.categories.isNotEmpty())
        assertTrue(seed.categories.all { it.bookKind == BookKind.PERSONAL })

        val serializedText = buildString {
            seed.books.forEach { append(it.name).append(' ') }
            seed.wallets.forEach { append(it.name).append(' ').append(it.bankLabel).append(' ') }
            seed.categories.forEach { append(it.name).append(' ') }
        }.lowercase()

        val forbiddenTerms = listOf("user", "kue lapis", "nastar", "kastengels", "hijau", "bca", "tahapan", "xpresi")
        for (term in forbiddenTerms) {
            assertFalse("Default seed must not contain '$term'", serializedText.contains(term))
        }
    }

    @Test
    fun buildDemoBusinessPreset_matchesPartnerBpsAndReferenceBusinessSummary() {
        val preset = SeedData.buildDemoBusinessPreset(nowMillis = 1_797_552_000_000L)

        val businessBook = preset.books.single { it.kind == BookKind.BUSINESS }
        val businessPartners = preset.partners.filter { it.bookId == businessBook.id && it.deletedAt == null }
        assertEquals(2, businessPartners.size)
        assertEquals(10_000, businessPartners.sumOf { it.shareBps })

        val selfPartner = businessPartners.single { it.isSelf }
        val otherPartner = businessPartners.single { !it.isSelf }

        val calculator = DefaultLedgerCalculator()
        val summary = calculator.businessSummary(
            bookId = businessBook.id,
            month = YearMonth.of(2026, 12),
            wallets = preset.wallets,
            partners = preset.partners,
            transactions = preset.transactions,
            orders = preset.orders,
            categories = preset.categories,
            purchaseItems = preset.purchaseItems,
            materials = preset.materials,
        )

        assertEquals(0L, summary.cashTotal)
        assertEquals(0L, summary.totalCapitalRight)
        assertEquals(0L, summary.surplus)
        assertEquals(0L, summary.profitShares[selfPartner.id])
        assertEquals(0L, summary.profitShares[otherPartner.id])
    }
}
