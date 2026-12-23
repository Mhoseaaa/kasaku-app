package id.kasaku.app.ingest.ai

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class PendingImportPayload(
    val candidates: List<CandidateTx>,
    val provider: ExtractionProvider,
    val fallbackError: ExtractionError? = null,
    val fallbackDetail: String? = null,
    val rejectedCount: Int = 0,
    val defaultHint: ImageHint = ImageHint.UNKNOWN,
)

@Singleton
class PendingImportHolder @Inject constructor() {
    private val _payload = MutableStateFlow<PendingImportPayload?>(null)
    val payload: StateFlow<PendingImportPayload?> = _payload.asStateFlow()

    fun set(payload: PendingImportPayload) {
        _payload.value = payload
    }

    fun clear() {
        _payload.value = null
    }
}
