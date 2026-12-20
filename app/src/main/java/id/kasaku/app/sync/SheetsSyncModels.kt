package id.kasaku.app.sync

import kotlinx.serialization.Serializable

@Serializable
data class SyncTableRow(
    val tableName: String,
    val rowId: String,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val payloadJson: String,
)

@Serializable
data class LegacyMaterialDto(
    val name: String,
    val kind: String = "INGREDIENT",
    val unit: String = "gram",
    val highestUnitPrice: Double = 0.0,
    val stockAdjustment: Double = 0.0,
)

@Serializable
data class LegacyPurchaseDto(
    val materialName: String,
    val kind: String = "INGREDIENT",
    val qty: Double = 1.0,
    val unit: String = "pcs",
    val totalPrice: Long = 0L,
    val dateIso: String = "",
    val note: String = "",
)

@Serializable
data class LegacyOrderDto(
    val buyer: String,
    val variantName: String,
    val qty: Int = 1,
    val unitPrice: Long = 0L,
    val isPaid: Boolean = false,
    val dateIso: String = "",
    val note: String = "",
    val rowKey: String = "",
)

@Serializable
data class LegacyRecipeDto(
    val productName: String,
    val materialName: String,
    val qtyPerBasePortion: Double,
    val unit: String = "gram",
    val variantName: String? = null,
    val kind: String = "INGREDIENT",
    val unitPrice: Double = 0.0,
)

@Serializable
data class FormulaColumnSpec(
    val col: Int,
    val template: String,
)

@Serializable
data class SheetWriteSpec(
    val name: String,
    val headerColor: String,
    val rows: List<List<String>>,
    val currencyCols: List<Int> = emptyList(),
    val currencyFormat: String = "\"Rp \"#,##0",
    val percentCols: List<Int> = emptyList(),
    val statusCols: List<Int> = emptyList(),
    val formulaColumns: List<FormulaColumnSpec> = emptyList(),
)

@Serializable
data class SheetsSyncRequest(
    val protocolVersion: Int = 4,
    val mode: String = "sync",
    val secretToken: String = "",
    val legacySheetUrl: String = "",
    val bookId: String,
    val bookName: String,
    val exportedAtMillis: Long,
    val readTabs: List<String> = emptyList(),
    val sheets: List<SheetWriteSpec> = emptyList(),
    val deleteTabs: List<String> = emptyList(),
    val dashboardRows: List<List<String>> = emptyList(),
    val transactionRows: List<List<String>> = emptyList(),
    val orderRows: List<List<String>> = emptyList(),
    val stockRows: List<List<String>> = emptyList(),
    val hppRows: List<List<String>> = emptyList(),
    val pushedRows: List<SyncTableRow> = emptyList(),
)

@Serializable
data class SheetsSyncResponse(
    val ok: Boolean = false,
    val error: String? = null,
    val serverTimeMillis: Long = 0L,
    val remoteRows: List<SyncTableRow> = emptyList(),
    val rawTabs: Map<String, List<List<String>>> = emptyMap(),
    val legacyMaterials: List<LegacyMaterialDto> = emptyList(),
    val legacyPurchases: List<LegacyPurchaseDto> = emptyList(),
    val legacyOrders: List<LegacyOrderDto> = emptyList(),
    val legacyRecipes: List<LegacyRecipeDto> = emptyList(),
    val sheetManualOrders: List<LegacyOrderDto> = emptyList(),
    val availableTabs: List<String> = emptyList(),
    val diagnosticNote: String = "",
)

data class SyncConflict(
    val tableName: String,
    val rowId: String,
    val winner: String,
)

sealed interface SheetsSyncResult {
    data class Success(
        val pushedCount: Int,
        val pulledCount: Int,
        val conflictCount: Int,
        val syncedAtMillis: Long,
    ) : SheetsSyncResult

    data class Error(
        val message: String,
    ) : SheetsSyncResult
}

sealed interface LegacyImportResult {
    data class Success(
        val materialsImported: Int,
        val ordersImported: Int,
        val purchasesImported: Int = 0,
        val recipesImported: Int = 0,
        val availableTabs: List<String> = emptyList(),
        val diagnosticNote: String = "",
    ) : LegacyImportResult

    data class Error(
        val message: String,
    ) : LegacyImportResult
}
