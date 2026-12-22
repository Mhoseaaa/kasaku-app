package id.kasaku.app.sync

import kotlin.math.roundToLong

data class LegacyParsedBundle(
    val materials: List<LegacyMaterialDto>,
    val purchases: List<LegacyPurchaseDto>,
    val orders: List<LegacyOrderDto>,
    val recipes: List<LegacyRecipeDto>,
    val diagnosticNote: String,
)

/**
 * Pure-Kotlin parser for raw Google Sheets tab arrays returned by the permanent thin Apps Script bridge.
 * Keeps all spreadsheet schema logic inside the app so updates ship via normal OTA releases.
 */
object LegacySheetParser {

    private val DECIMAL_COMMA_REGEX = Regex("^-?\\d+,\\d{1,2}$")
    private val ID_THOUSANDS_DOT_REGEX = Regex("^-?[1-9]\\d{0,2}(\\.\\d{3})+$")

    fun parseSheetNumber(raw: String, allowThousandsDot: Boolean = true): Double {
        var s = raw
            .replace(Regex("rp", RegexOption.IGNORE_CASE), "")
            .replace("\u00A0", "")
            .replace(Regex("\\s+"), "")
            .trim()
        if (s.isEmpty()) return 0.0

        val hasComma = s.contains(',')
        val hasDot = s.contains('.')
        s = when {
            hasComma && hasDot -> {
                if (s.lastIndexOf(',') > s.lastIndexOf('.')) {
                    s.replace(".", "").replace(',', '.')
                } else {
                    s.replace(",", "")
                }
            }
            hasComma -> {
                if (DECIMAL_COMMA_REGEX.matches(s)) s.replace(',', '.') else s.replace(",", "")
            }
            hasDot -> {
                if (allowThousandsDot && ID_THOUSANDS_DOT_REGEX.matches(s)) s.replace(".", "") else s
            }
            else -> s
        }
        return s.toDoubleOrNull()?.takeIf { !it.isNaN() && !it.isInfinite() } ?: 0.0
    }

    fun parseAllLegacy(rawTabs: Map<String, List<List<String>>>): LegacyParsedBundle {
        val notes = mutableListOf<String>()

        val purchaseRes = parsePurchasesAndMaterials(rawTabs)
        val adjustments = parseStockAdjustments(rawTabs)
        val adjustedMaterials = purchaseRes.materials.map { mat ->
            val adj = adjustments[mat.name.trim().lowercase()] ?: 0.0
            if (adj != 0.0) mat.copy(stockAdjustment = adj) else mat
        }
        if (purchaseRes.sheetName != null) {
            notes += "Belanja: ${purchaseRes.sheetName} (${purchaseRes.purchases.size} baris, ${adjustedMaterials.size} bahan/kemasan)"
        } else {
            notes += "Tab belanja/pembelian tidak ketemu"
        }

        val orderRes = parseLegacyOrders(rawTabs)
        if (orderRes.sheetName != null) {
            notes += "Penjualan: ${orderRes.sheetName} (${orderRes.orders.size} baris)"
        } else {
            notes += "Tab penjualan tidak ketemu"
        }

        val matUnits = adjustedMaterials.associate { it.name.trim().lowercase() to it.unit.ifBlank { "gr" } }
        val recipeRes = parseLegacyRecipes(rawTabs, matUnits)
        if (recipeRes.sheetNames.isNotEmpty()) {
            notes += "HPP: ${recipeRes.sheetNames.joinToString(", ")} (${recipeRes.recipes.size} item)"
        }

        return LegacyParsedBundle(
            materials = adjustedMaterials,
            purchases = purchaseRes.purchases,
            orders = orderRes.orders,
            recipes = recipeRes.recipes,
            diagnosticNote = notes.joinToString(" | "),
        )
    }

    fun parseManualPenjualanOrders(rawTabs: Map<String, List<List<String>>>): List<LegacyOrderDto> {
        val data = rawTabs["Penjualan"] ?: return emptyList()
        if (data.size < 2) return emptyList()
        val header = data[0]
        val hasIdColumn = header.cellAt(8).contains("id", ignoreCase = true)
        val out = mutableListOf<LegacyOrderDto>()
        for (r in 1 until data.size) {
            val row = data[r]
            // Skip rows already exported by Kasaku (non-blank Order ID column) so edits/deletes never resurrect.
            if (hasIdColumn && row.cellAt(8).isNotBlank()) continue
            val buyer = row.cellAt(1)
            if (buyer.isEmpty()) continue
            val variant = row.cellAt(2).ifEmpty { "Standar" }
            val qtyRaw = parseSheetNumber(row.cellAt(3))
            val qty = if (qtyRaw > 0.0) qtyRaw.roundToLong().toInt().coerceAtLeast(1) else 1
            val unitPrice = parseSheetNumber(row.cellAt(4)).roundToLong()
            if (unitPrice <= 0L) continue
            val paidStr = row.cellAt(6).lowercase()
            val isPaid = paidStr == "true" ||
                paidStr.contains("ya") ||
                paidStr.contains("lunas") ||
                paidStr.contains("sudah")
            out += LegacyOrderDto(
                buyer = buyer,
                variantName = variant,
                qty = qty,
                unitPrice = unitPrice,
                isPaid = isPaid,
                dateIso = row.cellAt(0),
                note = row.cellAt(7),
                rowKey = "sheet-$r",
            )
        }
        return out
    }

    private data class PurchaseParseResult(
        val sheetName: String?,
        val materials: List<LegacyMaterialDto>,
        val purchases: List<LegacyPurchaseDto>,
    )

    private fun parsePurchasesAndMaterials(rawTabs: Map<String, List<List<String>>>): PurchaseParseResult {
        val found = findTabByHint(rawTabs, listOf("Pembelian Awal", "Pembelian", "Belanja"), listOf("kasaku"))
            ?: return PurchaseParseResult(null, emptyList(), emptyList())
        val (sheetName, data) = found
        if (data.size < 2) return PurchaseParseResult(sheetName, emptyList(), emptyList())

        val (hIdx, h) = findBestHeaderRow(
            data,
            listOf("tanggal", "status", "kategori", "nama", "total isi", "satuan", "harga beli", "harga /"),
        )
        val dateCol = findCol(h, listOf("tanggal", "tgl", "date"))
        val groupCol = findCol(h, listOf("status / kategori", "kategori", "kelompok", "jenis", "tipe", "grup"))
        val nameCol = findCol(h, listOf("nama bahan", "nama kemasan", "nama peralatan", "nama barang", "nama", "bahan", "item", "barang"))
        val qtyCol = findCol(h, listOf("total isi", "isi bersih", "isi/kemasan", "isi", "jumlah", "berat", "volume"))
        val unitCol = findCol(h, listOf("satuan", "unit"))
        val priceCol = findCol(h, listOf("harga beli", "harga (rp)", "nominal", "biaya", "jumlah rp"))
        val unitPriceCol = findCol(h, listOf("harga / satuan", "harga/satuan", "harga / pcs", "harga/pcs", "harga / unit", "harga/unit", "harga satuan"))
        val noteCol = findCol(h, listOf("catatan", "note", "ket", "toko", "keterangan"))

        val bestByName = linkedMapOf<String, LegacyMaterialDto>()
        val purchases = mutableListOf<LegacyPurchaseDto>()
        var sectionKind = "INGREDIENT"

        for (r in (hIdx + 1) until data.size) {
            val row = data[r]
            val col0 = row.cellAt(0).lowercase()
            val rowJoined = row.joinToString(" ") { it.trim().lowercase() }

            if (col0.startsWith("d. ringkasan") || rowJoined.contains("ringkasan modal awal")) break
            if (col0.startsWith("b. pembelian kemasan") || col0.startsWith("b. kemasan")) {
                sectionKind = "PACKAGING"
                continue
            }
            if (col0.startsWith("c. pembelian peralatan") || col0.startsWith("c. peralatan")) {
                sectionKind = "UTILITY"
                continue
            }
            if (col0 == "no" || col0.startsWith("subtotal") || col0.startsWith("total ")) continue

            val rawCellName = if (nameCol >= 0) row.cellAt(nameCol) else ""
            if (rawCellName.length < 2) continue
            val rawName = normalizeLegacyMaterialName(rawCellName)
            val low = rawName.lowercase()
            if (low == "nama bahan" || low == "nama kemasan" || low == "nama peralatan" ||
                low == "total" || low.contains("subtotal") || low.contains("grand total")
            ) {
                continue
            }

            val totalRaw = if (priceCol >= 0) parseSheetNumber(row.cellAt(priceCol)) else 0.0
            val qtyRaw = if (qtyCol >= 0) parseSheetNumber(row.cellAt(qtyCol)) else 0.0
            var unitPrice = if (totalRaw > 0.0 && qtyRaw > 0.0) {
                totalRaw / qtyRaw
            } else if (unitPriceCol >= 0) {
                parseSheetNumber(row.cellAt(unitPriceCol), allowThousandsDot = false)
            } else if (totalRaw > 0.0) {
                totalRaw
            } else {
                0.0
            }
            val totalPrice = if (totalRaw > 0.0) {
                totalRaw.roundToLong()
            } else {
                (unitPrice * if (qtyRaw > 0.0) qtyRaw else 1.0).roundToLong()
            }
            if (unitPrice <= 0.0 && totalPrice <= 0L) continue

            val groupRaw = if (groupCol >= 0) row.cellAt(groupCol).lowercase() else ""
            val isExperiment = groupRaw.contains("percobaan") || groupRaw.contains("gagal")
            val kind = when {
                groupRaw.contains("bahan") -> "INGREDIENT"
                groupRaw.contains("kemasan") -> "PACKAGING"
                groupRaw.contains("peralatan") || groupRaw.contains("alat") -> "UTILITY"
                else -> sectionKind
            }

            val unit = if (unitCol >= 0) row.cellAt(unitCol).ifEmpty { "pcs" } else "pcs"
            val qty = if (qtyRaw > 0.0) qtyRaw else 1.0
            val dateIso = if (dateCol >= 0) row.cellAt(dateCol) else ""
            val note = if (noteCol >= 0) row.cellAt(noteCol) else ""

            val isConsumable = !isExperiment &&
                (kind == "INGREDIENT" || kind == "PACKAGING") &&
                !(kind == "INGREDIENT" && isEquipmentName(low)) &&
                !isNonMaterialNoise(low)

            if (isConsumable) {
                val prev = bestByName[low]
                val roundedUnitPrice = (unitPrice * 100.0).roundToLong() / 100.0
                if (prev == null || unitPrice > prev.highestUnitPrice) {
                    bestByName[low] = LegacyMaterialDto(
                        name = rawName,
                        kind = kind,
                        unit = unit,
                        highestUnitPrice = roundedUnitPrice,
                    )
                }
            }

            if (totalPrice > 0L) {
                purchases += LegacyPurchaseDto(
                    materialName = rawName,
                    kind = kind,
                    qty = (qty * 1000.0).roundToLong() / 1000.0,
                    unit = unit,
                    totalPrice = totalPrice,
                    dateIso = dateIso,
                    note = note,
                )
            }
        }

        return PurchaseParseResult(sheetName, bestByName.values.toList(), purchases)
    }

    private data class OrderParseResult(
        val sheetName: String?,
        val orders: List<LegacyOrderDto>,
    )

    private fun parseLegacyOrders(rawTabs: Map<String, List<List<String>>>): OrderParseResult {
        val found = findTabByHint(rawTabs, listOf("Penjualan Produk Demo", "Penjualan", "Order"), listOf("kasaku"))
            ?: return OrderParseResult(null, emptyList())
        val (sheetName, data) = found
        if (data.size < 2) return OrderParseResult(sheetName, emptyList())

        val (hIdx, h) = findBestHeaderRow(
            data,
            listOf("tanggal", "pembeli", "segmen", "varian", "qty", "harga satuan", "total harga", "bayar", "status"),
        )
        val noCol = findCol(h, listOf("no"))
        val dateCol = findCol(h, listOf("tanggal", "tgl", "date"))
        val buyerCol = findCol(h, listOf("pembeli / catatan", "pembeli", "buyer", "customer", "pelanggan"))
        val variantCol = findCol(h, listOf("segmen / ukuran", "segmen", "varian", "ukuran", "produk"))
        val qtyCol = findCol(h, listOf("qty", "jumlah"))
        val priceCol = findCol(h, listOf("harga satuan"))
        val totalCol = findCol(h, listOf("total harga", "total"))
        val paidCol = findCol(h, listOf("bayar?", "bayar", "lunas", "status"))

        val orders = mutableListOf<LegacyOrderDto>()
        for (r in (hIdx + 1) until data.size) {
            val row = data[r]
            val buyer = if (buyerCol >= 0) row.cellAt(buyerCol) else ""
            if (buyer.isEmpty()) continue
            val low = buyer.lowercase()
            if (low == "total" || low.contains("total penjualan") || low.contains("balik modal")) continue

            val variant = if (variantCol >= 0) row.cellAt(variantCol).ifEmpty { "Standar" } else "Standar"
            val normalizedVariant = normalizeLegacyVariantName(variant) ?: continue
            val qtyRaw = if (qtyCol >= 0) parseSheetNumber(row.cellAt(qtyCol)) else 1.0
            val qty = if (qtyRaw > 0.0) qtyRaw.roundToLong().toInt().coerceAtLeast(1) else 1
            var unitPrice = if (priceCol >= 0) parseSheetNumber(row.cellAt(priceCol)).roundToLong() else 0L
            if (unitPrice <= 0L && totalCol >= 0) {
                val tot = parseSheetNumber(row.cellAt(totalCol))
                if (tot > 0.0) unitPrice = (tot / qty).roundToLong()
            }
            if (unitPrice <= 0L) continue

            val paidStr = if (paidCol >= 0) row.cellAt(paidCol).lowercase() else ""
            val isPaid = paidStr == "true" ||
                paidStr.contains("lunas") ||
                paidStr.contains("sudah") ||
                paidStr.contains("ya")

            val rowNo = if (noCol >= 0) row.cellAt(noCol) else ""
            orders += LegacyOrderDto(
                buyer = buyer,
                variantName = normalizedVariant,
                qty = qty,
                unitPrice = unitPrice,
                isPaid = isPaid,
                dateIso = if (dateCol >= 0) row.cellAt(dateCol) else "",
                note = "",
                rowKey = if (rowNo.isNotEmpty()) "no-$rowNo" else "row-$r",
            )
        }
        return OrderParseResult(sheetName, orders)
    }

    private data class RecipeParseResult(
        val sheetNames: List<String>,
        val recipes: List<LegacyRecipeDto>,
    )

    private val KUE_LAPIS_ALL_VARIANTS = listOf(
        "Full Loyang - Mama (20x20x4)",
        "Full Loyang - Pelanggan Reguler (20x20x4)",
        "Mama - Setengah Loyang (20x10x4)",
        "Pelanggan Reguler - Setengah Loyang (20x10x4)",
        "Mama - Seperempat Loyang (10x10x4)",
    )

    private val KUE_LAPIS_FULL_VARIANTS = listOf(
        "Full Loyang - Mama (20x20x4)",
        "Full Loyang - Pelanggan Reguler (20x20x4)",
    )

    private val KUE_LAPIS_HALF_VARIANTS = listOf(
        "Mama - Setengah Loyang (20x10x4)",
        "Pelanggan Reguler - Setengah Loyang (20x10x4)",
    )

    private fun parseStockAdjustments(rawTabs: Map<String, List<List<String>>>): Map<String, Double> {
        val found = findTabByHint(rawTabs, listOf("Stok & Restock", "Stok"), listOf("kasaku"))
            ?: return emptyMap()
        val data = found.second
        if (data.size < 2) return emptyMap()
        val (_, h) = findBestHeaderRow(data, listOf("nama", "total dibeli", "terpakai", "koreksi", "sisa stok"))
        val nameCol = findCol(h, listOf("nama bahan", "nama kemasan", "nama"))
        val adjCol = findCol(h, listOf("koreksi"))
        if (nameCol < 0 || adjCol < 0) return emptyMap()

        val out = mutableMapOf<String, Double>()
        for (row in data) {
            val rawName = row.cellAt(nameCol)
            if (rawName.length < 2) continue
            val normalized = normalizeLegacyMaterialName(rawName)
            val low = normalized.lowercase()
            if (low.startsWith("nama ")) continue
            val adj = parseSheetNumber(row.cellAt(adjCol), allowThousandsDot = false)
            if (adj != 0.0) {
                out[low] = (adj * 1000.0).roundToLong() / 1000.0
            }
        }
        return out
    }

    private fun extractRecipeRowUnitPrice(
        row: List<String>,
        qtyCol: Int,
        priceCol: Int,
        subtotalCol: Int,
    ): Double {
        val qty = parseSheetNumber(row.cellAt(qtyCol), allowThousandsDot = false)
        val subtotal = parseSheetNumber(row.cellAt(subtotalCol), allowThousandsDot = true)
        if (qty > 0.0 && subtotal > 0.0) {
            return (subtotal / qty * 100.0).roundToLong() / 100.0
        }
        val rawPrice = row.cellAt(priceCol)
        if (rawPrice.isEmpty()) return 0.0
        val parsed = parseSheetNumber(rawPrice, allowThousandsDot = true)
        return (parsed * 100.0).roundToLong() / 100.0
    }

    private fun round4(v: Double): Double = (v * 10_000.0).roundToLong() / 10_000.0

    private fun parseLegacyRecipes(
        rawTabs: Map<String, List<List<String>>>,
        materialUnits: Map<String, String> = emptyMap(),
    ): RecipeParseResult {
        val matchedNames = mutableListOf<String>()
        val recipes = mutableListOf<LegacyRecipeDto>()

        for ((name, data) in rawTabs) {
            val lowName = name.lowercase()
            if (!lowName.contains("hpp") || lowName == "hpp varian" || data.size < 2) continue

            if (lowName.contains("lapis") || lowName.contains("produk demo")) {
                matchedNames += name
                var section = 0
                for (row in data) {
                    val col0 = row.cellAt(0).lowercase()
                    val col1 = row.cellAt(1)
                    val lowCol1 = col1.lowercase()
                    if (col0.startsWith("1. komponen bahan")) { section = 1; continue }
                    if (col0.startsWith("2. komponen kemasan")) { section = 2; continue }
                    if (col0.startsWith("3. hasil") || col0.startsWith("4. analisa")) break
                    if (section == 0 || col0 == "no" || col0.startsWith("subtotal") || col1.isEmpty()) continue
                    if (!lowCol1.contains("listrik") && isNonMaterialNoise(lowCol1)) continue

                    if (section == 1) {
                        val qtyHalf = parseSheetNumber(row.cellAt(3))
                        val unitPrice = extractRecipeRowUnitPrice(row, qtyCol = 3, priceCol = 4, subtotalCol = 5)
                        val normalizedName = normalizeLegacyMaterialName(col1)
                        val resolvedUnit = materialUnits[normalizedName.lowercase()].orEmpty().ifBlank { "gr" }
                        if (qtyHalf > 0.0) {
                            recipes += LegacyRecipeDto(
                                productName = "Produk Demo",
                                materialName = normalizedName,
                                qtyPerBasePortion = round4(qtyHalf),
                                unit = resolvedUnit,
                                variantName = null,
                                kind = "INGREDIENT",
                                unitPrice = unitPrice,
                            )
                        }
                    } else if (section == 2) {
                        val qtyUse = parseSheetNumber(row.cellAt(2), allowThousandsDot = false)
                        val unit = row.cellAt(3).ifEmpty { "pcs" }
                        val unitPrice = extractRecipeRowUnitPrice(row, qtyCol = 2, priceCol = 4, subtotalCol = 5)
                        when {
                            lowCol1.contains("box 20x20") -> {
                                if (qtyUse > 0.0 || unitPrice > 0.0) {
                                    for (vName in KUE_LAPIS_FULL_VARIANTS) {
                                        recipes += LegacyRecipeDto(
                                            productName = "Produk Demo",
                                            materialName = "Box 20x20",
                                            qtyPerBasePortion = if (qtyUse > 0.0) round4(qtyUse) else 1.0,
                                            unit = unit,
                                            variantName = vName,
                                            kind = "PACKAGING",
                                            unitPrice = unitPrice,
                                        )
                                    }
                                }
                            }
                            lowCol1.contains("box 20x10") && lowCol1.contains("mika") -> {
                                // Tracked in stock/prices without adding to default 20x10 recipe
                            }
                            lowCol1.contains("box 20x10") && !lowCol1.contains("mika") -> {
                                if (qtyUse > 0.0) {
                                    for (vName in KUE_LAPIS_HALF_VARIANTS) {
                                        recipes += LegacyRecipeDto(
                                            productName = "Produk Demo",
                                            materialName = "Box 20x10",
                                            qtyPerBasePortion = round4(qtyUse),
                                            unit = unit,
                                            variantName = vName,
                                            kind = "PACKAGING",
                                            unitPrice = unitPrice,
                                        )
                                    }
                                }
                            }
                            lowCol1.contains("box 10x10") -> {
                                if (qtyUse > 0.0 || unitPrice > 0.0) {
                                    recipes += LegacyRecipeDto(
                                        productName = "Produk Demo",
                                        materialName = "Box 10x10",
                                        qtyPerBasePortion = if (qtyUse > 0.0) round4(qtyUse) else 1.0,
                                        unit = unit,
                                        variantName = "Mama - Seperempat Loyang (10x10x4)",
                                        kind = "PACKAGING",
                                        unitPrice = unitPrice,
                                    )
                                }
                            }
                            lowCol1.contains("listrik") -> {
                                if (qtyUse > 0.0 && unitPrice > 0.0) {
                                    recipes += LegacyRecipeDto(
                                        productName = "Produk Demo",
                                        materialName = "Listrik & Air",
                                        qtyPerBasePortion = round4(qtyUse),
                                        unit = unit,
                                        variantName = null,
                                        kind = "UTILITY",
                                        unitPrice = unitPrice,
                                    )
                                }
                            }
                            lowCol1.contains("baking paper") -> {
                                if (qtyUse > 0.0) {
                                    recipes += LegacyRecipeDto(
                                        productName = "Produk Demo",
                                        materialName = normalizeLegacyMaterialName(col1),
                                        qtyPerBasePortion = round4(qtyUse),
                                        unit = unit,
                                        variantName = null,
                                        kind = "PACKAGING",
                                        unitPrice = unitPrice,
                                    )
                                }
                            }
                            else -> {
                                if (qtyUse > 0.0) {
                                    if (unitPrice > 0.0) {
                                        for (vName in KUE_LAPIS_ALL_VARIANTS) {
                                            recipes += LegacyRecipeDto(
                                                productName = "Produk Demo",
                                                materialName = normalizeLegacyMaterialName(col1),
                                                qtyPerBasePortion = round4(qtyUse),
                                                unit = unit,
                                                variantName = vName,
                                                kind = "PACKAGING",
                                                unitPrice = unitPrice,
                                            )
                                        }
                                    } else {
                                        recipes += LegacyRecipeDto(
                                            productName = "Produk Demo",
                                            materialName = normalizeLegacyMaterialName(col1),
                                            qtyPerBasePortion = round4(qtyUse),
                                            unit = unit,
                                            variantName = null,
                                            kind = "PACKAGING",
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                continue
            }

            if (lowName.contains("nastar") || lowName.contains("kastengels")) {
                matchedNames += name
                val yieldByProduct = mutableMapOf<String, Double>()
                var scanProd = ""
                for (row in data) {
                    val c0 = row.cellAt(0).lowercase()
                    if (c0.startsWith("1. hpp nastar")) { scanProd = "Nastar"; continue }
                    if (c0.startsWith("2. hpp kastengels")) { scanProd = "Kastengels"; continue }
                    if (c0.startsWith("3. analisa")) break
                    if (scanProd.isNotEmpty() && c0.startsWith("estimasi")) {
                        val y = parseSheetNumber(row.cellAt(2), allowThousandsDot = false)
                        if (y > 0.0) yieldByProduct[scanProd] = y
                    }
                }

                var curProd = ""
                for (row in data) {
                    val col0 = row.cellAt(0).lowercase()
                    val col1 = row.cellAt(1)
                    val lowCol1 = col1.lowercase()
                    if (col0.startsWith("1. hpp nastar")) { curProd = "Nastar"; continue }
                    if (col0.startsWith("2. hpp kastengels")) { curProd = "Kastengels"; continue }
                    if (col0.startsWith("3. analisa")) break
                    if (curProd.isEmpty() || col0 == "no" || col0.startsWith("total") || col0.startsWith("estimasi") || col1.isEmpty()) continue
                    if (!lowCol1.contains("listrik") && isNonMaterialNoise(lowCol1)) continue
                    val qty = parseSheetNumber(row.cellAt(2), allowThousandsDot = false)
                    val unit = row.cellAt(3).ifEmpty { "gr" }
                    if (qty <= 0.0) continue

                    val yieldFactor = yieldByProduct[curProd]?.takeIf { it > 0.0 } ?: 1.0
                    val unitPrice = extractRecipeRowUnitPrice(row, qtyCol = 2, priceCol = 4, subtotalCol = 5)

                    when {
                        lowCol1.contains("listrik") -> {
                            if (unitPrice > 0.0) {
                                recipes += LegacyRecipeDto(
                                    productName = curProd,
                                    materialName = "Listrik & Air",
                                    qtyPerBasePortion = round4(qty / yieldFactor),
                                    unit = unit,
                                    variantName = null,
                                    kind = "UTILITY",
                                    unitPrice = unitPrice,
                                )
                            }
                        }
                        lowCol1.contains("kuning telur") && unit.lowercase().contains("butir") -> {
                            recipes += LegacyRecipeDto(
                                productName = curProd,
                                materialName = "Telur",
                                qtyPerBasePortion = round4((qty * 50.0) / yieldFactor),
                                unit = "gr",
                                variantName = null,
                                kind = "INGREDIENT",
                            )
                        }
                        lowCol1.contains("baking paper") && lowCol1.contains("stiker") -> {
                            val perJar = round4(qty / yieldFactor)
                            recipes += LegacyRecipeDto(
                                productName = curProd,
                                materialName = "Baking Paper",
                                qtyPerBasePortion = perJar,
                                unit = "pcs",
                                variantName = null,
                                kind = "PACKAGING",
                            )
                            recipes += LegacyRecipeDto(
                                productName = curProd,
                                materialName = "Stiker",
                                qtyPerBasePortion = perJar,
                                unit = "pcs",
                                variantName = null,
                                kind = "PACKAGING",
                            )
                        }
                        else -> {
                            val matKind = if (
                                lowCol1.startsWith("toples") ||
                                lowCol1.startsWith("box") ||
                                lowCol1.startsWith("plastik") ||
                                lowCol1.startsWith("stiker")
                            ) {
                                "PACKAGING"
                            } else {
                                "INGREDIENT"
                            }
                            recipes += LegacyRecipeDto(
                                productName = curProd,
                                materialName = normalizeLegacyMaterialName(col1),
                                qtyPerBasePortion = round4(qty / yieldFactor),
                                unit = unit,
                                variantName = null,
                                kind = matKind,
                                unitPrice = unitPrice,
                            )
                        }
                    }
                }
            }
        }
        return RecipeParseResult(matchedNames, recipes)
    }

    internal fun normalizeLegacyMaterialName(raw: String): String {
        val clean = raw.trim()
        val low = clean.lowercase()
        return when {
            low.contains("box 20x20") -> "Box 20x20"
            low.contains("kunci biru") -> "Tepung Kunci Biru"
            low.contains("gula halus") && low.contains("gula pasir") -> "Gula Pasir"
            low.contains("susu full cream") && low.contains("dancow") -> "Dancow"
            low.startsWith("listrik & air") -> "Listrik & Air"
            else -> clean
        }
    }

    internal fun normalizeLegacyVariantName(raw: String): String? {
        val clean = raw.trim()
        val low = clean.lowercase()
        val isFull = low.contains("20x20") || low.contains("full loyang") || low == "loyang utuh"
        val isTemen = low.contains("temen michael") || low.contains("gym") || low.contains("sbm")
        return when {
            low.contains("tester") -> null
            isFull && isTemen ->
                "Full Loyang - Pelanggan Reguler (20x20x4)"
            isFull ->
                "Full Loyang - Mama (20x20x4)"
            low.contains("mama-mama") || (low.contains("mama") && low.contains("20x10")) || low == "setengah loyang" ->
                "Mama - Setengah Loyang (20x10x4)"
            isTemen ->
                "Pelanggan Reguler - Setengah Loyang (20x10x4)"
            low.contains("setengah potong") || low == "1/2" || low.contains("(1/2)") ||
                low.contains("seperempat") || low.contains("1/4") || low.contains("10x10") ->
                "Mama - Seperempat Loyang (10x10x4)"
            else -> clean
        }
    }

    internal fun inferLegacyCategoryKey(kind: String, itemName: String): String {
        val cleanKind = kind.trim().uppercase()
        if (cleanKind == "PACKAGING") return "kemasan"
        if (cleanKind == "UTILITY") return "peralatan"
        if (cleanKind == "INGREDIENT") return "bahan"

        val low = itemName.trim().lowercase()
        if (isEquipmentName(low)) return "peralatan"
        val packagingStart = listOf("box", "dus", "toples", "baking paper", "kertas", "plastik", "pita", "stiker", "paper", "mika", "pisau")
        if (packagingStart.any { low.startsWith(it) }) return "kemasan"
        return "bahan"
    }

    internal fun isEquipmentName(lowName: String): Boolean {
        val tools = listOf(
            "loyang", "spatula", "saringan", "mixer", "oven", "timbangan",
            "kuas", "parutan", "kompor", "gunting", "cetakan",
            "mangkuk", "baskom", "whisk", "solet", "scraper", "tatakan",
        )
        return tools.any { lowName.contains(it) }
    }

    internal fun isNonMaterialNoise(lowName: String): Boolean {
        val packagingStart = listOf("box", "dus", "toples", "baking paper", "kertas", "plastik", "pita", "stiker", "paper", "mika", "pisau")
        if (packagingStart.any { lowName.startsWith(it) }) return false
        val noise = listOf(
            "orang-orang", "mama-mama", "tester", "setengah potong", "seperempat potong",
            "full (", "sbm", "gym", "balik modal", "untung", "margin", "laba", "omzet",
            "harga jual", "modal", "(1 toples)", "listrik & air",
        )
        return noise.any { lowName.contains(it) }
    }

    private fun findTabByHint(
        rawTabs: Map<String, List<List<String>>>,
        hints: List<String>,
        excludeWords: List<String>,
    ): Pair<String, List<List<String>>>? {
        for (hint in hints) {
            rawTabs[hint]?.let { return hint to it }
        }
        for ((name, data) in rawTabs) {
            val low = name.lowercase()
            if (excludeWords.any { low.contains(it) }) continue
            if (hints.any { low.contains(it.lowercase()) }) return name to data
        }
        return null
    }

    private fun findBestHeaderRow(data: List<List<String>>, keywords: List<String>): Pair<Int, List<String>> {
        val limit = minOf(data.size, 30)
        var bestRow = 0
        var bestScore = -1
        var bestHeaders: List<String> = emptyList()
        for (r in 0 until limit) {
            val headers = data[r].map { it.trim().lowercase() }
            val score = keywords.count { kw -> headers.any { it.contains(kw) } }
            if (score > bestScore) {
                bestScore = score
                bestRow = r
                bestHeaders = headers
            }
        }
        return bestRow to bestHeaders
    }

    private fun findCol(headers: List<String>, keywords: List<String>): Int {
        for (kw in keywords) {
            val idx = headers.indexOfFirst { it.contains(kw) }
            if (idx >= 0) return idx
        }
        return -1
    }

    private fun List<String>.cellAt(index: Int): String =
        if (index in indices) this[index].trim() else ""
}
