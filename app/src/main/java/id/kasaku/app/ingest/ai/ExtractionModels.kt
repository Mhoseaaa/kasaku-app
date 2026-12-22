package id.kasaku.app.ingest.ai

import android.net.Uri
import id.kasaku.app.domain.model.TxType
import java.time.Instant

enum class ImageHint {
    RECEIPT,
    BANK_MUTATION,
    EWALLET_HISTORY,
    UNKNOWN,
}

sealed interface ExtractionInput {
    data class Image(
        val uri: Uri,
        val hint: ImageHint = ImageHint.UNKNOWN,
    ) : ExtractionInput

    data class Text(
        val text: String,
        val sourcePackage: String? = null,
    ) : ExtractionInput
}

enum class ExtractionError {
    NO_KEY,
    NETWORK,
    QUOTA,
    UNREADABLE,
    INVALID_OUTPUT,
}

enum class ExtractionProvider {
    GEMINI_AI,
    ON_DEVICE_OCR,
}

data class CandidateItem(
    val nameRaw: String,
    val qtyLabel: String,
    val contentQty: Double,
    val contentUnit: String,
    val price: Long,
    val matchedMaterialId: String? = null,
    val matchedMaterialName: String? = null,
    val matchedNote: String? = null,
)

data class CandidateTx(
    val type: TxType,
    val amount: Long,
    val occurredAt: Instant? = null,
    val merchant: String? = null,
    val suggestedCategory: String? = null,
    val walletHint: String? = null,
    val items: List<CandidateItem> = emptyList(),
    val confidence: Float = 0.7f,
    val isPossibleDuplicate: Boolean = false,
    val rawText: String? = null,
)

sealed interface ExtractionResult {
    data class Success(
        val candidates: List<CandidateTx>,
        val provider: ExtractionProvider,
        val fallbackError: ExtractionError? = null,
        val fallbackDetail: String? = null,
        val rawAiSnippet: String? = null,
        val rejectedCount: Int = 0,
    ) : ExtractionResult

    data class Failure(
        val code: ExtractionError,
        val message: String,
    ) : ExtractionResult
}

sealed interface GeminiConnectionTestResult {
    data class Success(val model: String) : GeminiConnectionTestResult
    data class Failure(val code: ExtractionError, val detail: String) : GeminiConnectionTestResult
}

interface ExtractionService {
    suspend fun extract(input: ExtractionInput): ExtractionResult
    suspend fun testConnection(apiKey: String, model: String): GeminiConnectionTestResult
    suspend fun listAvailableModels(apiKey: String): Result<List<String>> = Result.success(emptyList())
}
