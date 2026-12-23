package id.kasaku.app.ingest.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import id.kasaku.app.data.preferences.AppPreferenceStore
import id.kasaku.app.data.repository.KasakuRepository
import id.kasaku.app.ingest.ocr.MlKitTextRecognizer
import id.kasaku.app.ingest.ocr.OnDeviceOcrParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GeminiExtractionService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val keyStore: GeminiKeyStore,
    private val preferenceStore: AppPreferenceStore,
    private val repository: KasakuRepository,
) : ExtractionService {

    private val ocrRecognizer = MlKitTextRecognizer()
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun extract(input: ExtractionInput): ExtractionResult {
        val apiKey = keyStore.getApiKey()
        val model = normalizeModelName(preferenceStore.geminiModel.first())
        val categories = repository.observeCategories().first()
        val categoryNames = categories.map { it.name }.toSet() + "Lainnya"
        val materials = repository.observeMaterials().first().filter { it.deletedAt == null }
        val materialNames = materials.map { mat ->
            val aliasPart = if (mat.aliases.isNotEmpty()) ", alias: ${mat.aliases.take(4).joinToString("/")}" else ""
            "${mat.name} (${mat.baseUnit}$aliasPart)"
        }
        val existingTxs = repository.observeTransactions().first()
        val wallets = repository.observeWallets().first()

        var fallbackReason: ExtractionError? = null
        var fallbackDetail: String? = null

        if (!apiKey.isNullOrBlank()) {
            when (input) {
                is ExtractionInput.Image -> {
                    val jpegBytes = withContext(Dispatchers.IO) { readScaledJpeg(input.uri) }
                    if (jpegBytes == null) {
                        return ExtractionResult.Failure(
                            code = ExtractionError.UNREADABLE,
                            message = "Gagal membaca file gambar.",
                        )
                    }
                    val aiAttempt = callGeminiWithFallback(apiKey, model, jpegBytes, null, input.hint, categoryNames, materialNames)
                    when (aiAttempt) {
                        is GeminiCallResult.Ok -> {
                            val batch = ExtractionValidator.parseAndValidate(
                                rawJson = aiAttempt.text,
                                validCategoryNames = categoryNames,
                                fallbackCategory = "Lainnya",
                            )
                            if (batch.candidates.isNotEmpty()) {
                                val enriched = batch.candidates.map { ReceiptMaterialMatcher.enrichCandidate(it, materials) }
                                val marked = ExtractionValidator.markPossibleDuplicates(
                                    candidates = enriched,
                                    existingTxs = existingTxs,
                                    wallets = wallets,
                                )
                                val rawSnippet = if (marked.all { it.items.isEmpty() }) aiAttempt.text.take(400) else null
                                return ExtractionResult.Success(
                                    candidates = marked,
                                    provider = ExtractionProvider.GEMINI_AI,
                                    rawAiSnippet = rawSnippet,
                                    rejectedCount = batch.rejectedCount,
                                )
                            }
                            fallbackReason = ExtractionError.INVALID_OUTPUT
                            fallbackDetail = "Gemini output rejected (rejected=${batch.rejectedCount}): ${aiAttempt.text.take(180)}"
                            android.util.Log.w("KasakuGemini", fallbackDetail)
                        }
                        is GeminiCallResult.Err -> {
                            fallbackReason = aiAttempt.error
                            fallbackDetail = aiAttempt.detail
                            android.util.Log.w("KasakuGemini", "Image extraction failed (${aiAttempt.error}): ${aiAttempt.detail}")
                        }
                    }
                }
                is ExtractionInput.Text -> {
                    val aiAttempt = callGeminiWithFallback(apiKey, model, null, input.text, ImageHint.UNKNOWN, categoryNames, materialNames)
                    when (aiAttempt) {
                        is GeminiCallResult.Ok -> {
                            val batch = ExtractionValidator.parseAndValidate(
                                rawJson = aiAttempt.text,
                                validCategoryNames = categoryNames,
                                fallbackCategory = "Lainnya",
                            )
                            if (batch.candidates.isNotEmpty()) {
                                val enriched = batch.candidates.map { ReceiptMaterialMatcher.enrichCandidate(it, materials) }
                                val marked = ExtractionValidator.markPossibleDuplicates(
                                    candidates = enriched,
                                    existingTxs = existingTxs,
                                    wallets = wallets,
                                )
                                val rawSnippet = if (marked.all { it.items.isEmpty() }) aiAttempt.text.take(400) else null
                                return ExtractionResult.Success(
                                    candidates = marked,
                                    provider = ExtractionProvider.GEMINI_AI,
                                    rawAiSnippet = rawSnippet,
                                    rejectedCount = batch.rejectedCount,
                                )
                            }
                            fallbackReason = ExtractionError.INVALID_OUTPUT
                            fallbackDetail = "Gemini output rejected (rejected=${batch.rejectedCount}): ${aiAttempt.text.take(180)}"
                            android.util.Log.w("KasakuGemini", fallbackDetail)
                        }
                        is GeminiCallResult.Err -> {
                            fallbackReason = aiAttempt.error
                            fallbackDetail = aiAttempt.detail
                            android.util.Log.w("KasakuGemini", "Text extraction failed (${aiAttempt.error}): ${aiAttempt.detail}")
                        }
                    }
                }
            }
        } else {
            fallbackReason = ExtractionError.NO_KEY
            fallbackDetail = "Gemini API key belum tersimpan (atau gagal dekripsi Keystore)."
            android.util.Log.w("KasakuGemini", fallbackDetail)
        }

        // On-device OCR / parser fallback
        val ocrText = when (input) {
            is ExtractionInput.Image -> withContext(Dispatchers.IO) {
                ocrRecognizer.recognizeUri(context, input.uri)
            }
            is ExtractionInput.Text -> input.text
        }

        if (ocrText.isNullOrBlank()) {
            return ExtractionResult.Failure(
                code = fallbackReason ?: ExtractionError.UNREADABLE,
                message = "Tidak ada teks transaksi yang terbaca.",
            )
        }

        val hint = if (input is ExtractionInput.Image) input.hint else ImageHint.UNKNOWN
        val ocrCandidates = OnDeviceOcrParser.parse(ocrText, hint, Instant.now())
            .map { ReceiptMaterialMatcher.enrichCandidate(it, materials) }
        if (ocrCandidates.isEmpty()) {
            return ExtractionResult.Failure(
                code = fallbackReason ?: ExtractionError.UNREADABLE,
                message = "Nominal transaksi tidak ditemukan dari teks gambar.",
            )
        }

        val marked = ExtractionValidator.markPossibleDuplicates(
            candidates = ocrCandidates,
            existingTxs = existingTxs,
            wallets = wallets,
        )
        return ExtractionResult.Success(
            candidates = marked,
            provider = ExtractionProvider.ON_DEVICE_OCR,
            fallbackError = fallbackReason,
            fallbackDetail = fallbackDetail,
        )
    }

    override suspend fun testConnection(apiKey: String, model: String): GeminiConnectionTestResult {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return GeminiConnectionTestResult.Failure(ExtractionError.NO_KEY, "API key kosong")
        }
        val cleanModel = normalizeModelName(model)
        val payload = buildJsonObject {
            put(
                "contents",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put(
                                "parts",
                                buildJsonArray {
                                    add(buildJsonObject { put("text", "Reply with OK") })
                                },
                            )
                        },
                    )
                },
            )
        }.toString()

        return when (val res = executeGeminiRequest(cleanKey, cleanModel, payload)) {
            is GeminiCallResult.Ok -> GeminiConnectionTestResult.Success(cleanModel)
            is GeminiCallResult.Err -> {
                var detail = res.detail
                if (detail.startsWith("HTTP 404")) {
                    val active = listAvailableModels(cleanKey).getOrNull().orEmpty().take(5)
                    if (active.isNotEmpty()) {
                        detail = "$detail\nModel aktif: ${active.joinToString(", ")}"
                    }
                }
                GeminiConnectionTestResult.Failure(res.error, detail)
            }
        }
    }

    override suspend fun listAvailableModels(apiKey: String): Result<List<String>> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("API key kosong"))
        }
        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models?pageSize=100")
            .header("x-goog-api-key", cleanKey)
            .get()
            .build()
        try {
            okHttpClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IOException(extractApiErrorDetail(response.code, rawBody)))
                }
                Result.success(parseAvailableModelIds(rawBody))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private sealed interface GeminiCallResult {
        data class Ok(val text: String) : GeminiCallResult
        data class Err(val error: ExtractionError, val detail: String) : GeminiCallResult
    }

    private suspend fun callGeminiWithFallback(
        apiKey: String,
        model: String,
        jpegBytes: ByteArray?,
        textInput: String?,
        hint: ImageHint,
        categoryNames: Set<String>,
        materialNames: List<String>,
    ): GeminiCallResult {
        val first = callGemini(apiKey, model, jpegBytes, textInput, hint, categoryNames, materialNames)
        if (first is GeminiCallResult.Err) {
            val shouldFallback = first.detail.startsWith("HTTP 404") ||
                first.detail.startsWith("HTTP 503") ||
                first.detail.contains("timeout", ignoreCase = true)
            if (shouldFallback) {
                val fallbacks = listOf("gemini-flash-lite-latest", "gemini-flash-latest", "gemini-2.5-flash")
                    .filter { !it.equals(model, ignoreCase = true) }
                for (fb in fallbacks) {
                    val retry = callGemini(apiKey, fb, jpegBytes, textInput, hint, categoryNames, materialNames)
                    if (retry is GeminiCallResult.Ok) return retry
                }
            }
        }
        return first
    }

    private suspend fun callGemini(
        apiKey: String,
        model: String,
        jpegBytes: ByteArray?,
        textInput: String?,
        hint: ImageHint,
        categoryNames: Set<String>,
        materialNames: List<String>,
    ): GeminiCallResult {
        val prompt = buildPrompt(hint, categoryNames, materialNames, textInput)
        val parts = buildJsonArray {
            add(buildJsonObject { put("text", prompt) })
            if (jpegBytes != null) {
                add(
                    buildJsonObject {
                        put(
                            "inline_data",
                            buildJsonObject {
                                put("mime_type", "image/jpeg")
                                put("data", Base64.encodeToString(jpegBytes, Base64.NO_WRAP))
                            },
                        )
                    },
                )
            }
        }
        val bodyJson = buildJsonObject {
            put(
                "contents",
                buildJsonArray {
                    add(buildJsonObject { put("parts", parts) })
                },
            )
            put(
                "generationConfig",
                buildJsonObject {
                    put("responseMimeType", "application/json")
                    put("temperature", 0.1)
                },
            )
        }.toString()

        return executeGeminiRequest(apiKey, model, bodyJson)
    }

    private suspend fun executeGeminiRequest(
        apiKey: String,
        model: String,
        bodyJson: String,
    ): GeminiCallResult = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
            .header("x-goog-api-key", apiKey)
            .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        try {
            okHttpClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val errCode = when (response.code) {
                        401, 403 -> ExtractionError.NO_KEY
                        429 -> ExtractionError.QUOTA
                        else -> ExtractionError.NETWORK
                    }
                    return@withContext GeminiCallResult.Err(errCode, extractApiErrorDetail(response.code, rawBody))
                }
                val text = extractTextFromResponse(rawBody)
                    ?: return@withContext GeminiCallResult.Err(ExtractionError.INVALID_OUTPUT, "Empty response")
                GeminiCallResult.Ok(text)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            GeminiCallResult.Err(ExtractionError.NETWORK, e.message ?: "Network error")
        }
    }

    private fun extractTextFromResponse(rawBody: String): String? {
        val root = runCatching { json.parseToJsonElement(rawBody).jsonObject }.getOrNull() ?: return null
        val candidates = root["candidates"] as? JsonArray ?: return null
        val first = candidates.firstOrNull()?.jsonObject ?: return null
        val content = first["content"]?.jsonObject ?: return null
        val parts = content["parts"]?.jsonArray ?: return null
        return parts.mapNotNull { (it.jsonObject["text"] as? JsonPrimitive)?.content }.joinToString("\n").takeIf { it.isNotBlank() }
    }

    private fun buildPrompt(
        hint: ImageHint,
        categories: Set<String>,
        materials: List<String>,
        extraText: String?,
    ): String {
        val cats = categories.joinToString(", ")
        val mats = if (materials.isEmpty()) "(none)" else materials.joinToString(", ")
        return buildString {
            appendLine("Extract Indonesian financial transactions from this ${hint.name.lowercase()} (receipt, Indomaret/Alfamart, baking store/TBK, QRIS, or bank mutation) into JSON.")
            appendLine("Return ONLY a valid JSON array of objects with schema:")
            appendLine("""[{"type":"EXPENSE|INCOME|TRANSFER","amount":125000,"date":"YYYY-MM-DD","merchant":"name","category":"one of [$cats]","walletHint":"4 digits or bank name or null","confidence":0.9,"items":[{"name":"item","qtyLabel":"1 kg","contentQty":1000.0,"contentUnit":"gr","price":125000}]}]""")
            appendLine("Rules:")
            appendLine("- amount MUST be a positive whole rupiah integer (no decimals, no dots/commas). Indonesian format '85.000' or '85.000,00' => 85000.")
            appendLine("- For receipts: use the FINAL GRAND TOTAL / TOTAL BAYAR / TOTAL BELANJA. IGNORE TUNAI/CASH tendered, KEMBALI/CHANGE, phone numbers, NPWP, ref/invoice numbers.")
            appendLine("- Extract the clean store/merchant name from the top header (exclude street addresses, phone numbers, cashier names).")
            appendLine("- Bank mutation DB/Keluar/QRIS/Pembayaran => EXPENSE. CR/Masuk/Terima/Transfer Masuk => INCOME.")
            appendLine("- Prefer matching category from [$cats], fallback Lainnya.")
            appendLine("- IMPORTANT: ALWAYS extract EVERY individual purchased item/ingredient line visible on the receipt into items[] (with name, qtyLabel like '5,00 X Rp.7.246' or '2 pcs', contentQty as number, contentUnit like 'gram'/'ml'/'pcs', and line total price as integer). NEVER return an empty items[] array when product lines are visible on the receipt.")
            appendLine("- CRITICAL: Keep the EXACT printed receipt text in name (do NOT shorten or strip pack descriptors like '26GX2S', '200G', '1KG', 'ISI 2'). Existing Business materials for context are [$mats] — the app will match and multiply sachets/packs automatically from your raw name and qtyLabel. For example, keep name='DANCOW SB SCH 26GX2S INSTANT' and qtyLabel='5,00 X Rp.7.246' (do NOT rewrite name to just 'Dancow').")
            if (!extraText.isNullOrBlank()) {
                appendLine("Text:\n$extraText")
            }
        }
    }

    private fun readScaledJpeg(uri: Uri): ByteArray? {
        return runCatching {
            val orientation = runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL,
                    )
                } ?: ExifInterface.ORIENTATION_NORMAL
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

            var sample = 1
            val maxRaw = maxOf(bounds.outWidth, bounds.outHeight)
            while (maxRaw / sample > MAX_IMAGE_DIM * 2) {
                sample *= 2
            }

            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return@runCatching null

            val rotationDegrees = when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
            val upright = if (rotationDegrees != 0f) {
                val matrix = Matrix().apply { postRotate(rotationDegrees) }
                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                    .also { if (it !== decoded) decoded.recycle() }
            } else {
                decoded
            }

            val maxSide = maxOf(upright.width, upright.height)
            val scaled = if (maxSide > MAX_IMAGE_DIM) {
                val ratio = MAX_IMAGE_DIM.toFloat() / maxSide.toFloat()
                Bitmap.createScaledBitmap(
                    upright,
                    (upright.width * ratio).toInt().coerceAtLeast(1),
                    (upright.height * ratio).toInt().coerceAtLeast(1),
                    true,
                ).also { if (it !== upright) upright.recycle() }
            } else {
                upright
            }

            ByteArrayOutputStream().use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                scaled.recycle()
                out.toByteArray()
            }
        }.getOrNull()
    }

    companion object {
        const val DEFAULT_MODEL = "gemini-2.5-flash"
        val PRESET_MODELS: List<String> = listOf(
            "gemini-2.5-flash",
            "gemini-2.5-flash-lite",
            "gemini-flash-latest",
        )
        private const val MAX_IMAGE_DIM = 2048
        private const val JPEG_QUALITY = 90
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val errorJson = Json { ignoreUnknownKeys = true }

        internal fun normalizeModelName(raw: String): String {
            var cleaned = raw.trim()
            if (cleaned.startsWith("models/", ignoreCase = true)) {
                cleaned = cleaned.substring(7)
            }
            cleaned = cleaned.lowercase().replace(Regex("\\s+"), "-")
            return cleaned.ifBlank { DEFAULT_MODEL }
        }

        internal fun extractApiErrorDetail(code: Int, rawBody: String): String {
            val apiMsg = runCatching {
                val root = errorJson.parseToJsonElement(rawBody).jsonObject
                val errObj = root["error"]?.jsonObject
                (errObj?.get("message") as? JsonPrimitive)?.content?.trim()
            }.getOrNull()
            return if (!apiMsg.isNullOrBlank()) {
                "HTTP $code: $apiMsg"
            } else {
                "HTTP $code"
            }
        }

        internal fun parseAvailableModelIds(rawBody: String): List<String> {
            val root = runCatching { errorJson.parseToJsonElement(rawBody).jsonObject }.getOrNull()
                ?: return emptyList()
            val models = root["models"] as? JsonArray ?: return emptyList()
            val excludedTokens = listOf("embedding", "aqa", "tts", "imagen", "veo", "robotics", "audio")
            val found = mutableListOf<String>()
            for (el in models) {
                val obj = el as? JsonObject ?: continue
                val rawName = (obj["name"] as? JsonPrimitive)?.content.orEmpty()
                val methods = (obj["supportedGenerationMethods"] as? JsonArray)
                    ?.mapNotNull { (it as? JsonPrimitive)?.content }
                    .orEmpty()
                if ("generateContent" !in methods) continue
                val id = normalizeModelName(rawName)
                if (!id.startsWith("gemini-")) continue
                if (excludedTokens.any { id.contains(it) }) continue
                found += id
            }
            return found.distinct().sortedWith(
                compareByDescending<String> { it.contains("flash") }
                    .thenByDescending { it },
            )
        }
    }
}
