package id.kasaku.app.domain.production

import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.HppPricePolicy
import id.kasaku.app.domain.model.Material
import id.kasaku.app.domain.model.MaterialKind
import id.kasaku.app.domain.model.Order
import id.kasaku.app.domain.model.OrderStage
import id.kasaku.app.domain.model.PurchaseItem
import id.kasaku.app.domain.model.RecipeItem
import id.kasaku.app.domain.model.SaleVariant
import id.kasaku.app.domain.model.Transaction
import id.kasaku.app.domain.model.TxStatus
import id.kasaku.app.domain.model.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HppAndStockCalculatorTest {

    private val butter = Material(
        id = "m-butter",
        bookId = "b-biz",
        name = "Butter",
        kind = MaterialKind.INGREDIENT,
        baseUnit = "gram",
        aliases = listOf("mentega", "wisman"),
        lowStockThreshold = 300.0,
    )

    private val box10 = Material(
        id = "m-box10",
        bookId = "b-biz",
        name = "Box 10x10",
        kind = MaterialKind.PACKAGING,
        baseUnit = "pcs",
        lowStockThreshold = 5.0,
    )

    private val tx1 = Transaction(
        id = "tx-1",
        type = TxType.EXPENSE,
        status = TxStatus.CONFIRMED,
        walletId = "w-biz",
        bookId = "b-biz",
        amount = 100_000L,
        occurredAtMillis = 1_000L,
    )

    private val tx2 = Transaction(
        id = "tx-2",
        type = TxType.EXPENSE,
        status = TxStatus.CONFIRMED,
        walletId = "w-biz",
        bookId = "b-biz",
        amount = 120_000L,
        occurredAtMillis = 2_000L,
    )

    private val txDraft = Transaction(
        id = "tx-draft",
        type = TxType.EXPENSE,
        status = TxStatus.DRAFT,
        walletId = "w-biz",
        bookId = "b-biz",
        amount = 999_000L,
        occurredAtMillis = 3_000L,
    )

    @Test
    fun unitPricePolicies_computeHighestLatestAverageAndDetectHike() {
        val items = listOf(
            PurchaseItem(
                id = "pi-1",
                transactionId = "tx-1",
                materialId = "m-butter",
                nameRaw = "Butter",
                contentQty = 1000.0,
                contentUnit = "gram",
                price = 100_000L, // 100/g
            ),
            PurchaseItem(
                id = "pi-2",
                transactionId = "tx-2",
                materialId = null,
                nameRaw = "Mentega", // matches alias
                contentQty = 1000.0,
                contentUnit = "gram",
                price = 120_000L, // 120/g (+20%)
            ),
            PurchaseItem(
                id = "pi-draft",
                transactionId = "tx-draft",
                materialId = "m-butter",
                nameRaw = "Butter",
                contentQty = 100.0,
                contentUnit = "gram",
                price = 999_000L, // must be ignored (DRAFT)
            ),
        )

        val highest = HppAndStockCalculator.computeMaterialUnitPrices(
            materials = listOf(butter),
            purchaseItems = items,
            transactions = listOf(tx1, tx2, txDraft),
            policy = HppPricePolicy.HIGHEST,
        )["m-butter"]!!
        assertEquals(120.0, highest.effectiveUnitPrice, 0.001)
        assertEquals(120.0, highest.latestUnitPrice, 0.001)
        assertEquals(100.0, highest.previousUnitPrice!!, 0.001)
        assertEquals(110.0, highest.averageUnitPrice, 0.001)
        assertTrue(highest.isPriceHike)
        assertEquals(20.0, highest.changePercent!!, 0.01)

        val average = HppAndStockCalculator.computeMaterialUnitPrices(
            materials = listOf(butter),
            purchaseItems = items,
            transactions = listOf(tx1, tx2, txDraft),
            policy = HppPricePolicy.AVERAGE,
        )["m-butter"]!!
        assertEquals(110.0, average.effectiveUnitPrice, 0.001)

        val hikes = HppAndStockCalculator.computePriceHikes(
            materials = listOf(butter),
            priceByMaterial = mapOf("m-butter" to highest),
        )
        assertEquals(1, hikes.size)
        assertEquals("Butter", hikes.first().material.name)
    }

    @Test
    fun variantHpp_scalesBaseRecipeByPortionFactorAndIncludesVariantPackaging() {
        val halfPan = SaleVariant(
            id = "v-half",
            bookId = "b-biz",
            productId = "p-lapis",
            name = "20x10x8 cm",
            price = 175_000L,
            portionFactor = 0.5,
        )
        val quarterPan = SaleVariant(
            id = "v-quarter",
            bookId = "b-biz",
            productId = "p-lapis",
            name = "10x10x8 cm",
            price = 90_000L,
            portionFactor = 0.25,
        )
        val tester = SaleVariant(
            id = "v-tester",
            bookId = "b-biz",
            productId = "p-lapis",
            name = "Tester",
            price = 0L,
            portionFactor = 0.0,
        )

        val recipes = listOf(
            RecipeItem(
                id = "r-butter",
                bookId = "b-biz",
                productId = "p-lapis",
                variantId = null, // shared base recipe
                materialId = "m-butter",
                qtyPerBasePortion = 400.0, // 400g full pan -> 200g half, 100g quarter
                unit = "gram",
            ),
            RecipeItem(
                id = "r-box10",
                bookId = "b-biz",
                productId = "p-lapis",
                variantId = "v-quarter", // only for 10x10x8
                materialId = "m-box10",
                qtyPerBasePortion = 1.0,
                unit = "pcs",
            ),
        )

        val prices = mapOf(
            "m-butter" to MaterialPriceInfo("m-butter", 100.0, 100.0, null, 100.0, 100.0, 1, 1000L, null, false),
            "m-box10" to MaterialPriceInfo("m-box10", 3_500.0, 3_500.0, null, 3_500.0, 3_500.0, 1, 1000L, null, false),
        )
        val materialsById = listOf(butter, box10).associateBy { it.id }

        val halfResult = HppAndStockCalculator.computeVariantHpp(halfPan, recipes, materialsById, prices)
        assertEquals(20_000L, halfResult.totalHpp)
        assertEquals(155_000L, halfResult.grossMargin)
        assertEquals(1, halfResult.lines.size)

        val quarterResult = HppAndStockCalculator.computeVariantHpp(quarterPan, recipes, materialsById, prices)
        assertEquals(13_500L, quarterResult.totalHpp) // 10_000 butter + 3_500 box
        assertEquals(76_500L, quarterResult.grossMargin)
        assertEquals(2, quarterResult.lines.size)

        val testerResult = HppAndStockCalculator.computeVariantHpp(tester, recipes, materialsById, prices)
        assertEquals(0L, testerResult.totalHpp)
        assertTrue(testerResult.lines.isEmpty())
    }

    @Test
    fun materialStocks_computesPurchasedMinusOrderConsumptionAndFlagsLowStock() {
        val quarterPan = SaleVariant(
            id = "v-quarter",
            bookId = "b-biz",
            productId = "p-lapis",
            name = "10x10x8 cm",
            price = 90_000L,
            portionFactor = 0.25,
        )
        val items = listOf(
            PurchaseItem(
                id = "pi-b",
                transactionId = "tx-1",
                materialId = "m-butter",
                nameRaw = "Butter",
                contentQty = 500.0,
                contentUnit = "gram",
                price = 50_000L,
            ),
            PurchaseItem(
                id = "pi-box",
                transactionId = "tx-1",
                materialId = "m-box10",
                nameRaw = "Box 10x10",
                contentQty = 10.0,
                contentUnit = "pcs",
                price = 35_000L,
            ),
        )
        val recipes = listOf(
            RecipeItem(
                id = "r-butter",
                bookId = "b-biz",
                productId = "p-lapis",
                variantId = null,
                materialId = "m-butter",
                qtyPerBasePortion = 400.0, // 100g per quarter pan
                unit = "gram",
            ),
            RecipeItem(
                id = "r-box10",
                bookId = "b-biz",
                productId = "p-lapis",
                variantId = "v-quarter",
                materialId = "m-box10",
                qtyPerBasePortion = 1.0,
                unit = "pcs",
            ),
        )
        val orders = listOf(
            Order(
                id = "ord-1",
                bookId = "b-biz",
                occurredAtMillis = 1_500L,
                buyer = "A",
                variantId = "v-quarter",
                qty = 3, // uses 300g butter, 3 boxes
                unitPrice = 90_000L,
                stage = OrderStage.PROCESSED,
            ),
        )

        val stocks = HppAndStockCalculator.computeMaterialStocks(
            materials = listOf(butter, box10),
            purchaseItems = items,
            transactions = listOf(tx1),
            orders = orders,
            variants = listOf(quarterPan),
            recipeItems = recipes,
            priceByMaterial = emptyMap(),
        ).associateBy { it.material.id }

        val butterStock = stocks["m-butter"]
        assertNotNull(butterStock)
        assertEquals(500.0, butterStock!!.purchasedQty, 0.001)
        assertEquals(300.0, butterStock.consumedQty, 0.001)
        assertEquals(200.0, butterStock.remainingQty, 0.001)
        assertTrue(butterStock.isLowStock) // 200 <= 300 threshold

        val boxStock = stocks["m-box10"]!!
        assertEquals(7.0, boxStock.remainingQty, 0.001)
        assertFalse(boxStock.isLowStock) // 7 > 5 threshold
    }

    @Test
    fun orderedOrders_doNotConsumeMaterialsUntilProcessed() {
        val items = listOf(
            PurchaseItem(
                id = "pi-butter",
                transactionId = "tx-1",
                materialId = "m-butter",
                nameRaw = "Butter",
                contentQty = 1000.0,
                contentUnit = "gram",
                price = 100_000L,
            ),
        )
        val quarterPan = SaleVariant(
            id = "v-quarter",
            bookId = "b-biz",
            productId = "p-lapis",
            name = "Quarter",
            price = 90_000L,
            portionFactor = 0.25,
        )
        val recipes = listOf(
            RecipeItem(
                id = "r-butter",
                bookId = "b-biz",
                productId = "p-lapis",
                variantId = null,
                materialId = "m-butter",
                qtyPerBasePortion = 400.0,
                unit = "gram",
            ),
        )
        fun butterRemaining(stage: OrderStage): Double {
            val order = Order(
                id = "ord-stage",
                bookId = "b-biz",
                occurredAtMillis = 1_500L,
                buyer = "A",
                variantId = "v-quarter",
                qty = 3,
                unitPrice = 90_000L,
                stage = stage,
            )
            return HppAndStockCalculator.computeMaterialStocks(
                materials = listOf(butter),
                purchaseItems = items,
                transactions = listOf(tx1),
                orders = listOf(order),
                variants = listOf(quarterPan),
                recipeItems = recipes,
                priceByMaterial = emptyMap(),
            ).first { it.material.id == "m-butter" }.remainingQty
        }

        assertEquals(1000.0, butterRemaining(OrderStage.ORDERED), 0.001)
        assertEquals(700.0, butterRemaining(OrderStage.PROCESSED), 0.001)
        assertEquals(700.0, butterRemaining(OrderStage.PAID), 0.001)
    }

    @Test
    fun manualHighestUnitPrice_worksWithoutPurchasesAndActsAsMaxFloor() {
        val flour = Material(
            id = "m-flour",
            bookId = "b-biz",
            name = "Tepung",
            kind = MaterialKind.INGREDIENT,
            baseUnit = "gram",
            manualHighestUnitPrice = 20.0,
        )
        // Zero purchases -> uses manual highest price directly
        val noPurchase = HppAndStockCalculator.computeMaterialUnitPrices(
            materials = listOf(flour),
            purchaseItems = emptyList(),
            transactions = emptyList(),
            policy = HppPricePolicy.HIGHEST,
        )["m-flour"]!!
        assertEquals(20.0, noPurchase.effectiveUnitPrice, 0.001)
        assertEquals(20.0, noPurchase.highestUnitPrice, 0.001)
        assertEquals(0, noPurchase.sampleCount)

        // Cheaper purchase (15/g) -> manual floor (20/g) wins for HIGHEST
        val cheaper = HppAndStockCalculator.computeMaterialUnitPrices(
            materials = listOf(flour),
            purchaseItems = listOf(
                PurchaseItem("pi-c", "tx-1", "m-flour", "Tepung", contentQty = 1000.0, contentUnit = "gram", price = 15_000L),
            ),
            transactions = listOf(tx1),
            policy = HppPricePolicy.HIGHEST,
        )["m-flour"]!!
        assertEquals(20.0, cheaper.effectiveUnitPrice, 0.001)

        // Pricier purchase (25/g) -> purchase (25/g) beats manual floor (20/g)
        val pricier = HppAndStockCalculator.computeMaterialUnitPrices(
            materials = listOf(flour),
            purchaseItems = listOf(
                PurchaseItem("pi-p", "tx-2", "m-flour", "Tepung", contentQty = 1000.0, contentUnit = "gram", price = 25_000L),
            ),
            transactions = listOf(tx2),
            policy = HppPricePolicy.HIGHEST,
        )["m-flour"]!!
        assertEquals(25.0, pricier.effectiveUnitPrice, 0.001)
    }

    @Test
    fun corrupted1000xManualHighestUnitPrice_isIgnoredWhenRealPurchaseExists() {
        val blueband = Material(
            id = "m-blueband",
            bookId = "b-biz",
            name = "Blueband",
            kind = MaterialKind.INGREDIENT,
            baseUnit = "gr",
            manualHighestUnitPrice = 44_525.0, // stale 1000x corrupted price
        )
        val purchase = PurchaseItem(
            id = "pi-bb",
            transactionId = "tx-1",
            materialId = "m-blueband",
            nameRaw = "Blueband",
            contentQty = 200.0,
            contentUnit = "gr",
            price = 8_905L, // 44.525 / gr
        )
        val prices = HppAndStockCalculator.computeMaterialUnitPrices(
            materials = listOf(blueband),
            purchaseItems = listOf(purchase),
            transactions = listOf(tx1),
            policy = HppPricePolicy.HIGHEST,
        )
        assertEquals(44.525, prices.getValue("m-blueband").effectiveUnitPrice, 0.001)

        val variant = SaleVariant(
            id = "v-bb",
            bookId = "b-biz",
            productId = "p-lapis",
            name = "Full Loyang",
            price = 300_000L,
            portionFactor = 1.0,
        )
        val recipe = RecipeItem(
            id = "r-bb",
            bookId = "b-biz",
            productId = "p-lapis",
            variantId = null,
            materialId = "m-blueband",
            qtyPerBasePortion = 200.0,
            unit = "gr",
        )
        val hpp = HppAndStockCalculator.computeVariantHpp(
            variant = variant,
            recipeItems = listOf(recipe),
            materialsById = mapOf("m-blueband" to blueband),
            priceByMaterial = prices,
        )
        assertEquals(8_905L, hpp.totalHpp)
        assertEquals(8_905L, hpp.lines.single().lineCost)
    }

    @Test
    fun utilityOverhead_addsToHppByPortionAndDoesNotZeroOutBuildableUnits() {
        val electricity = Material(
            id = "m-listrik",
            bookId = "b-biz",
            name = "Listrik & Air",
            kind = MaterialKind.UTILITY,
            baseUnit = "porsi",
            manualHighestUnitPrice = 5_000.0,
        )
        val chicken = Material(
            id = "m-ayam",
            bookId = "b-biz",
            name = "Ayam",
            kind = MaterialKind.INGREDIENT,
            baseUnit = "gr",
            manualHighestUnitPrice = 40.0,
        )
        val recipes = listOf(
            RecipeItem("r-ayam", "b-biz", "p-ayam", null, "m-ayam", 250.0, "gr"),
            RecipeItem("r-listrik", "b-biz", "p-ayam", null, "m-listrik", 1.0, "porsi"),
        )
        val prices = HppAndStockCalculator.computeMaterialUnitPrices(
            materials = listOf(chicken, electricity),
            purchaseItems = emptyList(),
            transactions = emptyList(),
            policy = HppPricePolicy.HIGHEST,
        )
        val singleVariant = SaleVariant("v-1", "b-biz", "p-ayam", "1 Porsi", 35_000L, 1.0)
        val doubleVariant = SaleVariant("v-2", "b-biz", "p-ayam", "2 Porsi", 65_000L, 2.0)
        val materialsById = listOf(chicken, electricity).associateBy { it.id }

        val hpp1 = HppAndStockCalculator.computeVariantHpp(singleVariant, recipes, materialsById, prices)
        assertEquals(15_000L, hpp1.totalHpp) // 10_000 ayam + 5_000 listrik
        val utilityLine1 = hpp1.lines.first { it.materialId == "m-listrik" }
        assertEquals(MaterialKind.UTILITY, utilityLine1.materialKind)
        assertEquals(5_000L, utilityLine1.lineCost)

        val hpp2 = HppAndStockCalculator.computeVariantHpp(doubleVariant, recipes, materialsById, prices)
        assertEquals(30_000L, hpp2.totalHpp) // 20_000 ayam + 10_000 listrik

        val stocksById = mapOf(
            "m-ayam" to MaterialStockStatus(chicken, 1000.0, 0.0, 1000.0, 0.0, false, prices["m-ayam"]),
            "m-listrik" to MaterialStockStatus(electricity, 0.0, 0.0, 0.0, 0.0, false, prices["m-listrik"]),
        )
        // Utility with 0 physical stock must NOT block buildable units -> 1000 / 250 = 4
        val buildable = HppAndStockCalculator.computeBuildableUnits(recipes, stocksById, "p-ayam", 1.0)
        assertEquals(4, buildable)

        // When Telur is 0 and Listrik is 0, limiting materials only lists physical shortage (Ayam)
        val emptyStocks = mapOf(
            "m-ayam" to MaterialStockStatus(chicken, 100.0, 100.0, 0.0, 0.0, false, prices["m-ayam"]),
            "m-listrik" to MaterialStockStatus(electricity, 0.0, 0.0, 0.0, 0.0, false, prices["m-listrik"]),
        )
        assertEquals(0, HppAndStockCalculator.computeBuildableUnits(recipes, emptyStocks, "p-ayam", 1.0))
        assertEquals(listOf("Ayam"), HppAndStockCalculator.computeLimitingMaterials(recipes, emptyStocks, "p-ayam", 1.0))
    }

    @Test
    fun stockAdjustmentAndBakingPaperSplits_computeExactRemainingAndVariantCapacity() {
        val wijsman = Material(
            id = "m-wijsman",
            bookId = "b-biz",
            name = "Wijsman",
            kind = MaterialKind.INGREDIENT,
            baseUnit = "gr",
            stockAdjustment = -350.0,
        )
        val bakingPaper = Material(
            id = "m-bp",
            bookId = "b-biz",
            name = "Baking Paper",
            kind = MaterialKind.PACKAGING,
            baseUnit = "pcs",
        )
        val box20x20 = Material(
            id = "m-box20",
            bookId = "b-biz",
            name = "Box 20x20",
            kind = MaterialKind.PACKAGING,
            baseUnit = "pcs",
        )

        val vFull = SaleVariant("v-full", "b-biz", "p-lapis", "Full Loyang (20x20x4)", 250_000L, 2.0)
        val vHalf = SaleVariant("v-half", "b-biz", "p-lapis", "Mama - Setengah Loyang (20x10x4)", 125_000L, 1.0)
        val vQuarter = SaleVariant("v-quarter", "b-biz", "p-lapis", "Mama - Seperempat Loyang (10x10x4)", 75_000L, 0.5)

        val recipes = listOf(
            RecipeItem("r-w", "b-biz", "p-lapis", null, "m-wijsman", 75.0, "gr"),
            RecipeItem("r-bp", "b-biz", "p-lapis", null, "m-bp", 0.25, "pcs"),
            RecipeItem("r-b20", "b-biz", "p-lapis", "v-full", "m-box20", 1.0, "pcs"),
        )
        val purchases = listOf(
            PurchaseItem("pi-w", "tx-1", "m-wijsman", "Wijsman", contentQty = 4_200.0, contentUnit = "gr", price = 1_451_200L),
            PurchaseItem("pi-bp", "tx-1", "m-bp", "Baking Paper", contentQty = 10.0, contentUnit = "pcs", price = 19_000L),
            PurchaseItem("pi-b20", "tx-1", "m-box20", "Box 20x20", contentQty = 1.0, contentUnit = "pcs", price = 9_000L),
        )
        // 38 half-loyangs + 8 quarter-loyangs = 42 half-loyang equivalents (3,150 gr Wijsman, 10.5 pcs Baking Paper)
        val orders = listOf(
            Order("o-1", "b-biz", 1000L, "Half buyers", "v-half", 38, 125_000L, isPaid = true, stage = OrderStage.PAID),
            Order("o-2", "b-biz", 1000L, "Quarter buyers", "v-quarter", 8, 65_000L, isPaid = true, stage = OrderStage.PAID),
        )

        val stocks = HppAndStockCalculator.computeMaterialStocks(
            materials = listOf(wijsman, bakingPaper, box20x20),
            purchaseItems = purchases,
            transactions = listOf(tx1),
            orders = orders,
            variants = listOf(vFull, vHalf, vQuarter),
            recipeItems = recipes,
            priceByMaterial = emptyMap(),
        ).associateBy { it.material.id }

        // 4,200 - 3,150 - 350 = 700 gr exact!
        assertEquals(700.0, stocks.getValue("m-wijsman").remainingQty, 0.001)
        assertEquals(-0.5, stocks.getValue("m-bp").remainingQty, 0.001)

        // Fresh 10 pcs Baking Paper alone -> 20 Full (0.5/ea), 40 Setengah (0.25/ea), 80 Seperempat (0.125/ea),
        // while Full Loyang with variantId="v-full" is capped at 1 by Box 20x20 (1 pcs)
        val freshStocks = mapOf(
            "m-wijsman" to MaterialStockStatus(wijsman, 10_000.0, 0.0, 10_000.0, 0.0, false, null),
            "m-bp" to MaterialStockStatus(bakingPaper, 10.0, 0.0, 10.0, 0.0, false, null),
            "m-box20" to MaterialStockStatus(box20x20, 1.0, 0.0, 1.0, 0.0, false, null),
        )
        assertEquals(40, HppAndStockCalculator.computeBuildableUnits(recipes, freshStocks, "p-lapis", 1.0, "v-half"))
        assertEquals(80, HppAndStockCalculator.computeBuildableUnits(recipes, freshStocks, "p-lapis", 0.5, "v-quarter"))
        assertEquals(1, HppAndStockCalculator.computeBuildableUnits(recipes, freshStocks, "p-lapis", 2.0, "v-full"))
    }
}
