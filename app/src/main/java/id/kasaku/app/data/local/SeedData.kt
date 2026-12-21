package id.kasaku.app.data.local

import id.kasaku.app.domain.ledger.DefaultLedgerCalculator
import id.kasaku.app.domain.model.Book
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.Category
import id.kasaku.app.domain.model.HppPricePolicy
import id.kasaku.app.domain.model.Material
import id.kasaku.app.domain.model.Order
import id.kasaku.app.domain.model.Partner
import id.kasaku.app.domain.model.Product
import id.kasaku.app.domain.model.PurchaseItem
import id.kasaku.app.domain.model.SaleVariant
import id.kasaku.app.domain.model.Transaction
import id.kasaku.app.domain.model.Wallet
import java.time.LocalDate

data class KasakuSeedBundle(
    val books: List<Book>,
    val wallets: List<Wallet>,
    val partners: List<Partner>,
    val categories: List<Category>,
    val transactions: List<Transaction> = emptyList(),
    val purchaseItems: List<PurchaseItem> = emptyList(),
    val materials: List<Material> = emptyList(),
    val products: List<Product> = emptyList(),
    val saleVariants: List<SaleVariant> = emptyList(),
    val orders: List<Order> = emptyList(),
)

object SeedData {

    /**
     * Neutral out-of-the-box local seed: 1 Personal book, 1 Cash wallet, and default personal categories.
     * Contains zero personal names, account numbers, or business-specific items.
     */
    fun buildDefaultLocalSeed(
        nowMillis: Long = System.currentTimeMillis(),
        openingDate: LocalDate = LocalDate.now(DefaultLedgerCalculator.JAKARTA_ZONE),
    ): KasakuSeedBundle {
        val personalBookId = "book-personal-default"
        val personalBook = Book(
            id = personalBookId,
            name = "Pribadi",
            kind = BookKind.PERSONAL,
            createdAt = nowMillis,
            updatedAt = nowMillis,
        )
        val cashWallet = Wallet(
            id = "wallet-cash-default",
            bookId = personalBookId,
            name = "Tunai",
            bankLabel = "Tunai",
            openingBalance = 0L,
            openingDate = openingDate,
            createdAt = nowMillis,
            updatedAt = nowMillis,
        )
        return KasakuSeedBundle(
            books = listOf(personalBook),
            wallets = listOf(cashWallet),
            partners = emptyList(),
            categories = defaultPersonalCategories(nowMillis),
        )
    }

    /**
     * Explicit user-triggered setup preset matching the Dec 18, 2026 reference baseline.
     * Never loaded automatically on first launch; invoked only when explicitly selected in Settings.
     */
    fun buildDemoBusinessPreset(
        nowMillis: Long = System.currentTimeMillis(),
    ): KasakuSeedBundle {
        val dec18 = LocalDate.of(2026, 12, 18)
        val personalBookId = "book-personal"
        val businessBookId = "book-business"

        val books = listOf(
            Book(
                id = personalBookId,
                name = "Pribadi",
                kind = BookKind.PERSONAL,
                createdAt = nowMillis,
                updatedAt = nowMillis,
            ),
            Book(
                id = businessBookId,
                name = "Usaha Demo",
                kind = BookKind.BUSINESS,
                hppPricePolicy = HppPricePolicy.HIGHEST,
                createdAt = nowMillis,
                updatedAt = nowMillis,
            ),
        )

        val wallets = listOf(
            Wallet(
                id = "wallet-xpresi",
                bookId = personalBookId,
                name = "Rekening Pribadi",
                bankLabel = "BCA",
                openingBalance = 0L,
                openingDate = dec18,
                createdAt = nowMillis,
                updatedAt = nowMillis,
            ),
            Wallet(
                id = "wallet-tahapan",
                bookId = businessBookId,
                name = "Rekening Usaha",
                bankLabel = "BCA",
                openingBalance = 0L,
                openingDate = dec18,
                createdAt = nowMillis,
                updatedAt = nowMillis,
            ),
        )

        val partners = listOf(
            Partner(
                id = "partner-hijau",
                bookId = businessBookId,
                name = "Pemilik",
                shareBps = 5_000,
                isSelf = true,
                openingCapital = 0L,
                createdAt = nowMillis,
                updatedAt = nowMillis,
            ),
            Partner(
                id = "partner-other",
                bookId = businessBookId,
                name = "Partner",
                shareBps = 5_000,
                isSelf = false,
                openingCapital = 0L,
                createdAt = nowMillis,
                updatedAt = nowMillis,
            ),
        )

        val products = listOf(
            Product(
                id = "prod-kue-lapis",
                bookId = businessBookId,
                name = "Produk Demo",
                createdAt = nowMillis,
                updatedAt = nowMillis,
            ),
            Product(
                id = "prod-nastar",
                bookId = businessBookId,
                name = "Nastar",
                createdAt = nowMillis,
                updatedAt = nowMillis,
            ),
            Product(
                id = "prod-kastengels",
                bookId = businessBookId,
                name = "Kastengels",
                createdAt = nowMillis,
                updatedAt = nowMillis,
            ),
        )

        val saleVariants = listOf(
            SaleVariant(
                id = "var-lapis-utuh",
                bookId = businessBookId,
                productId = "prod-kue-lapis",
                name = "Full Loyang (20x20x4)",
                price = 300_000L,
                portionFactor = 2.0,
                createdAt = nowMillis,
                updatedAt = nowMillis,
            ),
            SaleVariant(
                id = "var-lapis-mama-setengah",
                bookId = businessBookId,
                productId = "prod-kue-lapis",
                name = "Mama - Setengah Loyang (20x10x4)",
                price = 140_000L,
                portionFactor = 1.0,
                createdAt = nowMillis,
                updatedAt = nowMillis,
            ),
            SaleVariant(
                id = "var-lapis-michael-setengah",
                bookId = businessBookId,
                productId = "prod-kue-lapis",
                name = "Pelanggan Reguler - Setengah Loyang (20x10x4)",
                price = 150_000L,
                portionFactor = 1.0,
                createdAt = nowMillis,
                updatedAt = nowMillis,
            ),
            SaleVariant(
                id = "var-lapis-mama-seperempat",
                bookId = businessBookId,
                productId = "prod-kue-lapis",
                name = "Mama - Seperempat Loyang (10x10x4)",
                price = 75_000L,
                portionFactor = 0.5,
                createdAt = nowMillis,
                updatedAt = nowMillis,
            ),
            SaleVariant(
                id = "var-nastar-500",
                bookId = businessBookId,
                productId = "prod-nastar",
                name = "Nastar - Toples 500gr",
                price = 120_000L,
                portionFactor = 1.0,
                createdAt = nowMillis,
                updatedAt = nowMillis,
            ),
            SaleVariant(
                id = "var-kastengels-500",
                bookId = businessBookId,
                productId = "prod-kastengels",
                name = "Kastengels - Toples 500gr",
                price = 135_000L,
                portionFactor = 1.0,
                createdAt = nowMillis,
                updatedAt = nowMillis,
            ),
        )

        return KasakuSeedBundle(
            books = books,
            wallets = wallets,
            partners = partners,
            categories = defaultPersonalCategories(nowMillis) + defaultBusinessCategories(nowMillis),
            products = products,
            saleVariants = saleVariants,
        )
    }

    fun defaultPersonalCategories(nowMillis: Long): List<Category> = listOf(
        Category(
            id = "cat-pers-makan",
            bookKind = BookKind.PERSONAL,
            name = "Makan & Minum",
            iconKey = "utensils",
            colorKey = "coral",
            sortOrder = 1,
            createdAt = nowMillis,
            updatedAt = nowMillis,
        ),
        Category(
            id = "cat-pers-transport",
            bookKind = BookKind.PERSONAL,
            name = "Transportasi",
            iconKey = "route",
            colorKey = "teal",
            sortOrder = 2,
            createdAt = nowMillis,
            updatedAt = nowMillis,
        ),
        Category(
            id = "cat-pers-belanja",
            bookKind = BookKind.PERSONAL,
            name = "Belanja",
            iconKey = "bag",
            colorKey = "yellow",
            sortOrder = 3,
            createdAt = nowMillis,
            updatedAt = nowMillis,
        ),
        Category(
            id = "cat-pers-tagihan",
            bookKind = BookKind.PERSONAL,
            name = "Tagihan",
            iconKey = "bolt",
            colorKey = "periwinkle",
            sortOrder = 4,
            createdAt = nowMillis,
            updatedAt = nowMillis,
        ),
        Category(
            id = "cat-pers-kesehatan",
            bookKind = BookKind.PERSONAL,
            name = "Kesehatan",
            iconKey = "heart",
            colorKey = "coral",
            sortOrder = 5,
            createdAt = nowMillis,
            updatedAt = nowMillis,
        ),
        Category(
            id = "cat-pers-pemasukan",
            bookKind = BookKind.PERSONAL,
            name = "Pemasukan",
            iconKey = "wallet",
            colorKey = "teal",
            sortOrder = 6,
            createdAt = nowMillis,
            updatedAt = nowMillis,
        ),
        Category(
            id = "cat-pers-lainnya",
            bookKind = BookKind.PERSONAL,
            name = "Lainnya",
            iconKey = "tag",
            colorKey = "yellow",
            sortOrder = 7,
            createdAt = nowMillis,
            updatedAt = nowMillis,
        ),
    )

    fun defaultBusinessCategories(nowMillis: Long): List<Category> = listOf(
        Category(
            id = "cat-biz-bahan",
            bookKind = BookKind.BUSINESS,
            name = "Bahan Baku",
            iconKey = "basket",
            colorKey = "yellow",
            sortOrder = 1,
            createdAt = nowMillis,
            updatedAt = nowMillis,
        ),
        Category(
            id = "cat-biz-kemasan",
            bookKind = BookKind.BUSINESS,
            name = "Kemasan",
            iconKey = "box",
            colorKey = "periwinkle",
            sortOrder = 2,
            createdAt = nowMillis,
            updatedAt = nowMillis,
        ),
        Category(
            id = "cat-biz-operasional",
            bookKind = BookKind.BUSINESS,
            name = "Operasional",
            iconKey = "bolt",
            colorKey = "coral",
            sortOrder = 3,
            createdAt = nowMillis,
            updatedAt = nowMillis,
        ),
        Category(
            id = "cat-biz-peralatan",
            bookKind = BookKind.BUSINESS,
            name = "Peralatan",
            iconKey = "tool",
            colorKey = "teal",
            sortOrder = 4,
            createdAt = nowMillis,
            updatedAt = nowMillis,
        ),
        Category(
            id = "cat-biz-penjualan",
            bookKind = BookKind.BUSINESS,
            name = "Penjualan",
            iconKey = "coin",
            colorKey = "teal",
            sortOrder = 5,
            createdAt = nowMillis,
            updatedAt = nowMillis,
        ),
        Category(
            id = "cat-biz-lainnya",
            bookKind = BookKind.BUSINESS,
            name = "Lainnya",
            iconKey = "tag",
            colorKey = "yellow",
            sortOrder = 6,
            createdAt = nowMillis,
            updatedAt = nowMillis,
        ),
    )
}
