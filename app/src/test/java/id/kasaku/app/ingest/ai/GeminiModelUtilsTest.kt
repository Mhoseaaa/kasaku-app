package id.kasaku.app.ingest.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class GeminiModelUtilsTest {

    @Test
    fun normalizeModelName_stripsModelsPrefixLowercasesAndDefaults() {
        assertEquals("gemini-2.5-flash", GeminiExtractionService.normalizeModelName("models/gemini-2.5-flash"))
        assertEquals("gemini-2.5-flash", GeminiExtractionService.normalizeModelName("Gemini 2.5 Flash"))
        assertEquals("gemini-2.5-flash-lite", GeminiExtractionService.normalizeModelName("  MODELS/Gemini 2.5 Flash Lite  "))
        assertEquals("gemini-2.5-flash", GeminiExtractionService.normalizeModelName("   "))
    }

    @Test
    fun extractApiErrorDetail_parsesGoogleJsonErrorMessage() {
        val body = """{"error":{"code":404,"message":"models/foo is not found for API version v1beta","status":"NOT_FOUND"}}"""
        assertEquals(
            "HTTP 404: models/foo is not found for API version v1beta",
            GeminiExtractionService.extractApiErrorDetail(404, body),
        )
        assertEquals(
            "HTTP 500",
            GeminiExtractionService.extractApiErrorDetail(500, "non-json error"),
        )
    }

    @Test
    fun parseAvailableModelIds_filtersGenerateContentGeminiAndPrefersFlash() {
        val body = """
            {
              "models": [
                {"name": "models/text-embedding-004", "supportedGenerationMethods": ["embedContent"]},
                {"name": "models/gemini-2.5-flash-tts", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/gemini-2.5-flash", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/gemini-3.8-flash", "supportedGenerationMethods": ["generateContent", "countTokens"]},
                {"name": "models/gemini-3.0-pro", "supportedGenerationMethods": ["generateContent"]}
              ]
            }
        """.trimIndent()
        assertEquals(
            listOf("gemini-3.8-flash", "gemini-2.5-flash", "gemini-3.0-pro"),
            GeminiExtractionService.parseAvailableModelIds(body),
        )
    }
}
