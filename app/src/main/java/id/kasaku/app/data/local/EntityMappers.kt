package id.kasaku.app.data.local

import id.kasaku.app.domain.model.Book
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.Budget
import id.kasaku.app.domain.model.CapitalEffect
import id.kasaku.app.domain.model.Category
import id.kasaku.app.domain.model.FundingPocket
import id.kasaku.app.domain.model.HppPricePolicy
import id.kasaku.app.domain.model.Material
import id.kasaku.app.domain.model.MaterialKind
import id.kasaku.app.domain.model.Order
import id.kasaku.app.domain.model.OrderStage
import id.kasaku.app.domain.model.Partner
import id.kasaku.app.domain.model.Product
import id.kasaku.app.domain.model.PurchaseItem
import id.kasaku.app.domain.model.RecipeItem
import id.kasaku.app.domain.model.RecurringTransaction
import id.kasaku.app.domain.model.SaleVariant
import id.kasaku.app.domain.model.Transaction
import id.kasaku.app.domain.model.TxSource
import id.kasaku.app.domain.model.TxStatus
import id.kasaku.app.domain.model.TxType
import id.kasaku.app.domain.model.Wallet
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate

private val mapperJson = Json {
    ignoreUnknownKeys = true
}

fun Book.toEntity(): BookEntity = BookEntity(
    id = id,
    name = name,
    kind = kind.name,
    syncSheetId = syncSheetId,
    hppPricePolicy = hppPricePolicy.name,
    equipmentCapitalTarget = equipmentCapitalTarget,
    capitalRefillBps = capitalRefillBps,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

fun BookEntity.toDomain(): Book = Book(
    id = id,
    name = name,
    kind = BookKind.valueOf(kind),
    syncSheetId = syncSheetId,
    hppPricePolicy = HppPricePolicy.valueOf(hppPricePolicy),
    equipmentCapitalTarget = equipmentCapitalTarget,
    capitalRefillBps = capitalRefillBps,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

fun Wallet.toEntity(): WalletEntity = WalletEntity(
    id = id,
    bookId = bookId,
    name = name,
    bankLabel = bankLabel,
    accountMask = accountMask,
    openingBalance = openingBalance,
    openingDateEpochDay = openingDate.toEpochDay(),
    isArchived = isArchived,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

fun WalletEntity.toDomain(): Wallet = Wallet(
    id = id,
    bookId = bookId,
    name = name,
    bankLabel = bankLabel,
    accountMask = accountMask,
    openingBalance = openingBalance,
    openingDate = LocalDate.ofEpochDay(openingDateEpochDay),
    isArchived = isArchived,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

fun Partner.toEntity(): PartnerEntity = PartnerEntity(
    id = id,
    bookId = bookId,
    name = name,
    shareBps = shareBps,
    isSelf = isSelf,
    openingCapital = openingCapital,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

fun PartnerEntity.toDomain(): Partner = Partner(
    id = id,
    bookId = bookId,
    name = name,
    shareBps = shareBps,
    isSelf = isSelf,
    openingCapital = openingCapital,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

fun Category.toEntity(): CategoryEntity = CategoryEntity(
    id = id,
    bookKind = bookKind.name,
    name = name,
    iconKey = iconKey,
    colorKey = colorKey,
    sortOrder = sortOrder,
    isArchived = isArchived,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

fun CategoryEntity.toDomain(): Category = Category(
    id = id,
    bookKind = BookKind.valueOf(bookKind),
    name = name,
    iconKey = iconKey,
    colorKey = colorKey,
    sortOrder = sortOrder,
    isArchived = isArchived,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

fun Transaction.toEntity(): TransactionEntity = TransactionEntity(
    id = id,
    type = type.name,
    status = status.name,
    source = source.name,
    sourceRef = sourceRef,
    walletId = walletId,
    toWalletId = toWalletId,
    bookId = bookId,
    amount = amount,
    occurredAtMillis = occurredAtMillis,
    merchant = merchant,
    note = note,
    categoryId = categoryId,
    capitalEffect = capitalEffect.name,
    fundingPocket = fundingPocket.name,
    partnerId = partnerId,
    orderId = orderId,
    isHistorical = isHistorical,
    aiConfidence = aiConfidence,
    rawText = rawText,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

fun TransactionEntity.toDomain(): Transaction = Transaction(
    id = id,
    type = TxType.valueOf(type),
    status = TxStatus.valueOf(status),
    source = TxSource.valueOf(source),
    sourceRef = sourceRef,
    walletId = walletId,
    toWalletId = toWalletId,
    bookId = bookId,
    amount = amount,
    occurredAtMillis = occurredAtMillis,
    merchant = merchant,
    note = note,
    categoryId = categoryId,
    capitalEffect = CapitalEffect.valueOf(capitalEffect),
    fundingPocket = runCatching { FundingPocket.valueOf(fundingPocket) }.getOrDefault(FundingPocket.OPERATING),
    partnerId = partnerId,
    orderId = orderId,
    isHistorical = isHistorical,
    aiConfidence = aiConfidence,
    rawText = rawText,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

fun PurchaseItem.toEntity(): PurchaseItemEntity = PurchaseItemEntity(
    id = id,
    transactionId = transactionId,
    materialId = materialId,
    nameRaw = nameRaw,
    qtyLabel = qtyLabel,
    contentQty = contentQty,
    contentUnit = contentUnit,
    price = price,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

fun PurchaseItemEntity.toDomain(): PurchaseItem = PurchaseItem(
    id = id,
    transactionId = transactionId,
    materialId = materialId,
    nameRaw = nameRaw,
    qtyLabel = qtyLabel,
    contentQty = contentQty,
    contentUnit = contentUnit,
    price = price,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

fun Material.toEntity(): MaterialEntity = MaterialEntity(
    id = id,
    bookId = bookId,
    name = name,
    kind = kind.name,
    baseUnit = baseUnit,
    aliasesJson = mapperJson.encodeToString(aliases),
    lowStockThreshold = lowStockThreshold,
    manualHighestUnitPrice = manualHighestUnitPrice,
    stockAdjustment = stockAdjustment,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

fun MaterialEntity.toDomain(): Material = Material(
    id = id,
    bookId = bookId,
    name = name,
    kind = MaterialKind.valueOf(kind),
    baseUnit = baseUnit,
    aliases = if (aliasesJson.isBlank()) {
        emptyList()
    } else {
        mapperJson.decodeFromString<List<String>>(aliasesJson)
    },
    lowStockThreshold = lowStockThreshold,
    manualHighestUnitPrice = manualHighestUnitPrice,
    stockAdjustment = stockAdjustment,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

fun Product.toEntity(): ProductEntity = ProductEntity(
    id = id,
    bookId = bookId,
    name = name,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

fun ProductEntity.toDomain(): Product = Product(
    id = id,
    bookId = bookId,
    name = name,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

fun SaleVariant.toEntity(): SaleVariantEntity = SaleVariantEntity(
    id = id,
    bookId = bookId,
    productId = productId,
    name = name,
    price = price,
    portionFactor = portionFactor,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

fun SaleVariantEntity.toDomain(): SaleVariant = SaleVariant(
    id = id,
    bookId = bookId,
    productId = productId,
    name = name,
    price = price,
    portionFactor = portionFactor,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

private fun resolveOrderStage(stage: String, isPaid: Boolean): OrderStage = when (stage) {
    OrderStage.ORDERED.name -> OrderStage.ORDERED
    OrderStage.PROCESSED.name -> OrderStage.PROCESSED
    OrderStage.PAID.name -> OrderStage.PAID
    else -> if (isPaid) OrderStage.PAID else OrderStage.ORDERED
}

fun Order.toEntity(): OrderEntity {
    val resolvedStage = resolveOrderStage(stage.name, isPaid)
    val resolvedPaid = isPaid || resolvedStage == OrderStage.PAID
    return OrderEntity(
        id = id,
        bookId = bookId,
        occurredAtMillis = occurredAtMillis,
        buyer = buyer,
        variantId = variantId,
        qty = qty,
        unitPrice = unitPrice,
        isPaid = resolvedPaid,
        paidTransactionId = paidTransactionId,
        note = note,
        createdAt = createdAt,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
        stage = resolvedStage.name,
        dueAtMillis = dueAtMillis,
        deliveredAtMillis = deliveredAtMillis,
    )
}

fun OrderEntity.toDomain(): Order {
    val resolvedStage = resolveOrderStage(stage, isPaid)
    val resolvedPaid = isPaid || resolvedStage == OrderStage.PAID
    return Order(
        id = id,
        bookId = bookId,
        occurredAtMillis = occurredAtMillis,
        buyer = buyer,
        variantId = variantId,
        qty = qty,
        unitPrice = unitPrice,
        isPaid = resolvedPaid,
        paidTransactionId = paidTransactionId,
        note = note,
        createdAt = createdAt,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
        stage = resolvedStage,
        dueAtMillis = dueAtMillis,
        deliveredAtMillis = deliveredAtMillis,
    )
}

fun RecipeItem.toEntity(): RecipeItemEntity = RecipeItemEntity(
    id = id,
    bookId = bookId,
    productId = productId,
    variantId = variantId,
    materialId = materialId,
    qtyPerBasePortion = qtyPerBasePortion,
    unit = unit,
    note = note,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

fun RecipeItemEntity.toDomain(): RecipeItem = RecipeItem(
    id = id,
    bookId = bookId,
    productId = productId,
    variantId = variantId,
    materialId = materialId,
    qtyPerBasePortion = qtyPerBasePortion,
    unit = unit,
    note = note,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

fun Budget.toEntity(): BudgetEntity = BudgetEntity(
    id = id,
    bookId = bookId,
    categoryId = categoryId,
    monthlyLimit = monthlyLimit,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

fun BudgetEntity.toDomain(): Budget = Budget(
    id = id,
    bookId = bookId,
    categoryId = categoryId,
    monthlyLimit = monthlyLimit,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

fun RecurringTransaction.toEntity(): RecurringTransactionEntity = RecurringTransactionEntity(
    id = id,
    bookId = bookId,
    walletId = walletId,
    categoryId = categoryId,
    type = type.name,
    amount = amount,
    merchant = merchant,
    note = note,
    dayOfMonth = dayOfMonth,
    lastPostedYearMonth = lastPostedYearMonth,
    isActive = isActive,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)

fun RecurringTransactionEntity.toDomain(): RecurringTransaction = RecurringTransaction(
    id = id,
    bookId = bookId,
    walletId = walletId,
    categoryId = categoryId,
    type = runCatching { TxType.valueOf(type) }.getOrDefault(TxType.EXPENSE),
    amount = amount,
    merchant = merchant,
    note = note,
    dayOfMonth = dayOfMonth,
    lastPostedYearMonth = lastPostedYearMonth,
    isActive = isActive,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
)
