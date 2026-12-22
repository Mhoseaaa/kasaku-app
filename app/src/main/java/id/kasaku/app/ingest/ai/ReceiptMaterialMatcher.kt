package id.kasaku.app.ingest.ai

import id.kasaku.app.domain.model.Material
import kotlin.math.roundToLong

data class PackSpec(
    val unitWeight: Double = 0.0,
    val unitName: String = "",
    val innerCount: Int = 1,
)

data class MaterialMatchResult(
    val material: Material,
    val score: Double,
    val adjustedQty: Double,
    val adjustedUnit: String,
    val lineQty: Double,
    val innerCount: Int,
    val explanation: String,
)

/**
 * Pure Kotlin fuzzy matcher and pack/sachet multiplier for receipt lines (both Gemini AI
 * and local on-device OCR).
 */
object ReceiptMaterialMatcher {

    private val abbreviations = mapOf(
        "ryl" to "royal",
        "tp" to "tepung",
        "tpg" to "tepung",
        "trg" to "terigu",
        "knc" to "kunci",
        "br" to "biru",
        "gl" to "gula",
        "psr" to "pasir",
        "sch" to "sachet",
        "scht" to "sachet",
        "tlr" to "telur",
        "wjs" to "wijsman",
        "wijs" to "wijsman",
        "bb" to "blueband",
        "dncw" to "dancow",
        "skm" to "susu kental manis",
        "bkp" to "baking paper",
    )

    private val noiseTokens = setOf(
        "mk", "sb", "fs", "cap", "pt", "cv", "tbk", "indomaret", "alfamart", "idm", "alf",
        "pack", "pck", "pcs", "pc", "bks", "bungkus", "btl", "botol", "box", "kotak",
        "sch", "sachet", "gr", "g", "gram", "kg", "ml", "l", "liter", "lt", "s", "x",
        "simas", "ayam", "murni", "asli", "instan", "instant", "new", "promo",
    )

    private val packWeightAndCountRegex = Regex(
        "(\\d+(?:[.,]\\d+)?)\\s*(kg|gr|g|gram|ml|l|lt)\\s*[x×*]\\s*(\\d+)\\s*s?\\b",
        RegexOption.IGNORE_CASE,
    )
    private val packCountAndWeightRegex = Regex(
        "(\\d+)\\s*[x×*]\\s*(\\d+(?:[.,]\\d+)?)\\s*(kg|gr|g|gram|ml|l|lt)\\b",
        RegexOption.IGNORE_CASE,
    )
    private val standaloneWeightRegex = Regex(
        "(\\d+(?:[.,]\\d+)?)\\s*(kg|gr|g|gram|ml|l|lt)\\b",
        RegexOption.IGNORE_CASE,
    )
    private val innerCountRegex = Regex(
        "(?:\\bisi\\s*(\\d+)|[x×*]\\s*(\\d+)\\s*s?\\b)",
        RegexOption.IGNORE_CASE,
    )
    private val leadingWeightLabelRegex = Regex(
        "^\\s*\\d+(?:[.,]\\d+)?\\s*(?:kg|gr|g|gram|ml|l|lt)\\b",
        RegexOption.IGNORE_CASE,
    )
    private val lineQtyLeadingRegex = Regex(
        "^\\s*(\\d+(?:[.,]\\d+)?)(?:\\s*(?:x|×|\\*|pcs|pc|bks|pack|btl|lbr|lembar))?",
        RegexOption.IGNORE_CASE,
    )
    private val sizeStripRegex = Regex("\\b\\d+(?:[.,]\\d+)?\\s*(?:kg|gr|g|gram|ml|l|lt|s|pcs|x)\\b", RegexOption.IGNORE_CASE)

    fun isCountUnit(unit: String): Boolean {
        val low = unit.trim().lowercase()
        return low in setOf("pcs", "pc", "sachet", "sch", "btl", "botol", "bks", "bungkus", "lbr", "lembar", "pack", "porsi", "toples", "box")
    }

    fun isGramUnit(unit: String): Boolean {
        val low = unit.trim().lowercase()
        return low in setOf("gr", "g", "gram")
    }

    fun parsePackSpec(rawText: String): PackSpec {
        packWeightAndCountRegex.find(rawText)?.let { m ->
            val rawWeight = m.groupValues[1].replace(",", ".").toDoubleOrNull() ?: 0.0
            val rawUnit = m.groupValues[2].lowercase()
            val count = m.groupValues[3].toIntOrNull()?.coerceAtLeast(1) ?: 1
            return normalizeWeightSpec(rawWeight, rawUnit, count)
        }
        packCountAndWeightRegex.find(rawText)?.let { m ->
            val count = m.groupValues[1].toIntOrNull()?.coerceAtLeast(1) ?: 1
            val rawWeight = m.groupValues[2].replace(",", ".").toDoubleOrNull() ?: 0.0
            val rawUnit = m.groupValues[3].lowercase()
            return normalizeWeightSpec(rawWeight, rawUnit, count)
        }
        val weightSpec = standaloneWeightRegex.find(rawText)?.let { m ->
            val rawWeight = m.groupValues[1].replace(",", ".").toDoubleOrNull() ?: 0.0
            val rawUnit = m.groupValues[2].lowercase()
            normalizeWeightSpec(rawWeight, rawUnit, 1)
        } ?: PackSpec()

        val inner = innerCountRegex.find(rawText)?.let { m ->
            (m.groupValues[1].ifBlank { m.groupValues[2] }).toIntOrNull()?.coerceIn(1, 100)
        } ?: 1

        return weightSpec.copy(innerCount = maxOf(weightSpec.innerCount, inner))
    }

    private fun normalizeWeightSpec(rawWeight: Double, rawUnit: String, count: Int): PackSpec = when (rawUnit) {
        "kg" -> PackSpec(unitWeight = rawWeight * 1000.0, unitName = "gr", innerCount = count)
        "gr", "g", "gram" -> PackSpec(unitWeight = rawWeight, unitName = "gr", innerCount = count)
        "l", "lt" -> PackSpec(unitWeight = rawWeight * 1000.0, unitName = "ml", innerCount = count)
        "ml" -> PackSpec(unitWeight = rawWeight, unitName = "ml", innerCount = count)
        else -> PackSpec(unitWeight = rawWeight, unitName = rawUnit, innerCount = count)
    }

    fun parseLineQty(qtyLabel: String, fallbackContentQty: Double): Double {
        val clean = qtyLabel.trim()
        // Weight/volume labels like "500 gr" or "1.5 kg" describe pack weight, not pack count.
        if (leadingWeightLabelRegex.containsMatchIn(clean)) {
            return 1.0
        }
        // Handles e.g. "5.00 x Rp7246", "5 x 7.246", "2 pcs", or bare "2".
        lineQtyLeadingRegex.find(clean)?.groupValues?.getOrNull(1)?.replace(",", ".")?.toDoubleOrNull()?.let {
            if (it > 0.0 && it <= 500.0) return it
        }
        return if (fallbackContentQty > 0.0) fallbackContentQty else 1.0
    }

    fun normalizeTokens(raw: String, dropNoise: Boolean = true): List<String> {
        val cleaned = sizeStripRegex.replace(raw.lowercase(), " ")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
        if (cleaned.isEmpty()) return emptyList()
        val out = mutableListOf<String>()
        for (tok in cleaned.split(" ")) {
            if (tok.isBlank()) continue
            val expanded = abbreviations[tok] ?: tok
            for (part in expanded.split(" ")) {
                if (part.isBlank()) continue
                if (dropNoise && part in noiseTokens) continue
                out += part
            }
        }
        return out
    }

    fun matchBest(
        nameRaw: String,
        qtyLabel: String,
        contentQty: Double,
        contentUnit: String,
        materials: List<Material>,
    ): MaterialMatchResult? {
        val activeMats = materials.filter { it.deletedAt == null }
        if (activeMats.isEmpty() || nameRaw.isBlank()) return null

        val rawFull = nameRaw.trim()
        val rawLower = rawFull.lowercase()
        val rawTokens = normalizeTokens(rawFull, dropNoise = false).toSet()
        val rawCoreTokens = normalizeTokens(rawFull, dropNoise = true).toSet()

        var bestMat: Material? = null
        var bestScore = 0.0

        for (mat in activeMats) {
            val candidates = listOf(mat.name) + mat.aliases
            for (cand in candidates) {
                val cClean = cand.trim()
                if (cClean.isEmpty()) continue
                val cLower = cClean.lowercase()
                val score = when {
                    rawLower == cLower -> 1.0
                    rawLower.contains(cLower) && cLower.length >= 4 -> 0.94
                    else -> {
                        val cTokens = normalizeTokens(cClean, dropNoise = false).toSet()
                        val cCore = normalizeTokens(cClean, dropNoise = true).ifEmpty { cTokens }.toSet()
                        if (cCore.isEmpty()) {
                            0.0
                        } else {
                            val matchedCount = cCore.count { ct ->
                                ct in rawTokens || ct in rawCoreTokens ||
                                    rawCoreTokens.any { rt -> rt.length >= 4 && ct.length >= 4 && (rt.startsWith(ct) || ct.startsWith(rt)) }
                            }
                            val recall = matchedCount.toDouble() / cCore.size.toDouble()
                            val precision = if (rawCoreTokens.isEmpty()) 0.0 else matchedCount.toDouble() / rawCoreTokens.size.toDouble()
                            when {
                                recall == 1.0 && cCore.size >= 2 -> 0.92
                                recall == 1.0 && cCore.size == 1 && cCore.first().length >= 5 -> 0.85
                                recall >= 0.75 && matchedCount >= 2 -> 0.78
                                recall >= 0.66 && matchedCount >= 2 && precision >= 0.6 -> 0.80
                                recall == 1.0 && precision >= 0.5 && cCore.first().length >= 4 -> 0.76
                                else -> 0.0
                            }
                        }
                    }
                }
                if (score > bestScore) {
                    bestScore = score
                    bestMat = mat
                }
            }
        }

        val mat = bestMat ?: return null
        if (bestScore < 0.75) return null

        val spec = parsePackSpec("$nameRaw $qtyLabel")
        val lineQty = parseLineQty(qtyLabel, contentQty)
        val innerCount = spec.innerCount.coerceAtLeast(1)

        val (adjQty, adjUnit) = when {
            isCountUnit(mat.baseUnit) -> {
                val computed = round3(lineQty * innerCount)
                computed to mat.baseUnit.ifBlank { "pcs" }
            }
            isGramUnit(mat.baseUnit) -> {
                val computed = if (spec.unitWeight > 0.0 && spec.unitName == "gr") {
                    round3(lineQty * innerCount * spec.unitWeight)
                } else if (isGramUnit(contentUnit) && contentQty > 0.0) {
                    round3(contentQty)
                } else if (contentUnit.equals("kg", ignoreCase = true) && contentQty > 0.0) {
                    round3(contentQty * 1000.0)
                } else {
                    round3(lineQty)
                }
                computed to mat.baseUnit.ifBlank { "gr" }
            }
            else -> {
                val qty = if (contentQty > 0.0) round3(contentQty) else round3(lineQty * innerCount)
                qty to mat.baseUnit.ifBlank { contentUnit }
            }
        }

        val explanation = if (isCountUnit(adjUnit) && innerCount > 1) {
            "${mat.name}: ${fmt(lineQty)} x $innerCount = ${fmt(adjQty)} $adjUnit"
        } else {
            "${mat.name}: ${fmt(adjQty)} $adjUnit"
        }

        return MaterialMatchResult(
            material = mat,
            score = bestScore,
            adjustedQty = adjQty,
            adjustedUnit = adjUnit,
            lineQty = lineQty,
            innerCount = innerCount,
            explanation = explanation,
        )
    }

    fun enrichCandidate(candidate: CandidateTx, businessMaterials: List<Material>): CandidateTx {
        if (candidate.items.isEmpty() || businessMaterials.isEmpty()) return candidate
        val enrichedItems = candidate.items.map { item ->
            // Already enriched in an earlier stage; avoid double-multiplying pack counts.
            if (item.matchedMaterialId != null) return@map item
            val match = matchBest(
                nameRaw = item.nameRaw,
                qtyLabel = item.qtyLabel,
                contentQty = item.contentQty,
                contentUnit = item.contentUnit,
                materials = businessMaterials,
            )
            if (match != null) {
                item.copy(
                    contentQty = match.adjustedQty,
                    contentUnit = match.adjustedUnit,
                    matchedMaterialId = match.material.id,
                    matchedMaterialName = match.material.name,
                    matchedNote = match.explanation,
                )
            } else {
                item
            }
        }
        return candidate.copy(items = enrichedItems)
    }

    fun appendAliasIfNew(material: Material, rawName: String, nowMillis: Long): Material? {
        val clean = rawName.trim()
        if (clean.length < 3 || clean.equals(material.name.trim(), ignoreCase = true)) return null
        if (material.aliases.any { it.trim().equals(clean, ignoreCase = true) }) return null
        val updated = (material.aliases + clean).distinctBy { it.lowercase() }.takeLast(20)
        return material.copy(aliases = updated, updatedAt = nowMillis)
    }

    private fun round3(v: Double): Double = (v * 1000.0).roundToLong() / 1000.0

    private fun fmt(v: Double): String = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()
}
