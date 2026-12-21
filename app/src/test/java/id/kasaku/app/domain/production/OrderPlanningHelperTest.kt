package id.kasaku.app.domain.production

import id.kasaku.app.domain.model.Material
import id.kasaku.app.domain.model.MaterialKind
import id.kasaku.app.domain.model.Order
import id.kasaku.app.domain.model.OrderStage
import id.kasaku.app.domain.model.RecipeItem
import id.kasaku.app.domain.model.SaleVariant
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class OrderPlanningHelperTest {

    @Test
    fun `summarizeCustomers groups case-insensitively and sorts by totalSpent`() {
        val orders = listOf(
            Order("1", "b", 1000L, "Mama Ravin", "v1", 2, 125_000L, isPaid = true, stage = OrderStage.PAID),
            Order("2", "b", 2000L, " mama  ravin ", "v1", 1, 125_000L, isPaid = false, stage = OrderStage.ORDERED),
            Order("3", "b", 1500L, "Lisa", "v1", 1, 300_000L, isPaid = true, stage = OrderStage.PAID),
        )
        val result = OrderPlanningHelper.summarizeCustomers(orders)
        assertEquals(2, result.size)
        assertEquals("Mama Ravin".lowercase(), result[0].key)
        assertEquals(375_000L, result[0].totalSpent)
        assertEquals(2, result[0].orderCount)
        assertEquals(1, result[0].unpaidCount)
        assertEquals("lisa", result[1].key)
    }

    @Test
    fun `computePreOrderPlanning detects due soon, overdue, and exact material shortages`() {
        val zone = ZoneId.of("Asia/Jakarta")
        val today = LocalDate.of(2026, 12, 20)
        val yesterday = today.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val in3Days = today.plusDays(3).atStartOfDay(zone).toInstant().toEpochMilli()

        val matTelur = Material("m-telur", "b", "Telur", MaterialKind.INGREDIENT, "gr")
        val matBox = Material("m-box", "b", "Box 20x10", MaterialKind.PACKAGING, "pcs")
        val variant = SaleVariant("v1", "b", "p1", "Half", 125_000L, portionFactor = 1.0)
        val recipes = listOf(
            RecipeItem("r1", "b", "p1", null, "m-telur", 1000.0, "gr"),
            RecipeItem("r2", "b", "p1", "v1", "m-box", 1.0, "pcs"),
        )
        val orders = listOf(
            Order("o1", "b", 100L, "A", "v1", 2, 125_000L, stage = OrderStage.ORDERED, dueAtMillis = yesterday),
            Order("o2", "b", 200L, "B", "v1", 3, 125_000L, stage = OrderStage.ORDERED, dueAtMillis = in3Days),
            Order("o3", "b", 300L, "C", "v1", 5, 125_000L, stage = OrderStage.PROCESSED),
        )
        val stocks = listOf(
            MaterialStockStatus(
                material = matTelur,
                purchasedQty = 4000.0,
                consumedQty = 0.0,
                remainingQty = 4000.0,
                lowStockThreshold = 0.0,
                adjustmentQty = 0.0,
                isLowStock = false,
                priceInfo = null,
            ),
            MaterialStockStatus(
                material = matBox,
                purchasedQty = 10.0,
                consumedQty = 0.0,
                remainingQty = 10.0,
                lowStockThreshold = 0.0,
                adjustmentQty = 0.0,
                isLowStock = false,
                priceInfo = null,
            ),
        )

        val summary = OrderPlanningHelper.computePreOrderPlanning(
            orders = orders,
            variants = listOf(variant),
            recipes = recipes,
            materials = listOf(matTelur, matBox),
            stocks = stocks,
            today = today,
        )

        assertEquals(2, summary.pendingOrderCount)
        assertEquals(1, summary.overdueCount)
        assertEquals(1, summary.dueNext7DaysCount)
        assertEquals(1, summary.shoppingShortages.size)
        assertEquals("Telur", summary.shoppingShortages[0].materialName)
        assertEquals(1000.0, summary.shoppingShortages[0].shortageQty, 0.01)
    }
}
