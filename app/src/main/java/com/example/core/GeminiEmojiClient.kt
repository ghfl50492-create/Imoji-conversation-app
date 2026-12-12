package com.example.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

sealed interface EmojiTranslationResult {
    data class Success(val options: List<String>) : EmojiTranslationResult
    data object MissingApiKey : EmojiTranslationResult
    data object Offline : EmojiTranslationResult
    data class Error(val reason: String) : EmojiTranslationResult
}

sealed interface KeyValidationResult {
    data object Valid : KeyValidationResult
    data class Invalid(val message: String) : KeyValidationResult
}

class GeminiEmojiClient(
    private val context: Context,
    private val keyStorage: ApiKeyStorage,
) {
    private val httpClient: OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .build()

    suspend fun translateToEmoji(sentence: String): EmojiTranslationResult =
        withContext(Dispatchers.IO) {
            val trimmed = sentence.trim()
            if (trimmed.isEmpty()) {
                return@withContext EmojiTranslationResult.Error("Type a sentence first")
            }

            val apiKey = keyStorage.getApiKey()?.trim().orEmpty()
            if (apiKey.isEmpty()) {
                return@withContext EmojiTranslationResult.MissingApiKey
            }

            if (!isNetworkAvailable()) {
                return@withContext EmojiTranslationResult.Offline
            }

            val prompt =
                "Translate this sentence (may be Hindi, Hinglish, or English) into 3 different emoji-only options: \"$trimmed\""

            val primaryResult = executeGeminiRequest(apiKey, PRIMARY_MODEL, prompt)
            if (primaryResult is GeminiHttpOutcome.ModelNotFound) {
                val fallbackResult = executeGeminiRequest(apiKey, FALLBACK_MODEL, prompt)
                return@withContext mapOutcomeToTranslation(fallbackResult)
            }
            return@withContext mapOutcomeToTranslation(primaryResult)
        }

    suspend fun testApiKey(candidateKey: String): KeyValidationResult =
        withContext(Dispatchers.IO) {
            val trimmed = candidateKey.trim()
            if (trimmed.isEmpty()) {
                return@withContext KeyValidationResult.Invalid("Paste a Gemini API key first.")
            }
            if (!isNetworkAvailable()) {
                return@withContext KeyValidationResult.Invalid("No internet connection.")
            }

            val prompt = "Translate \"good morning\" into 3 different emoji-only options."
            val outcome = executeGeminiRequest(trimmed, PRIMARY_MODEL, prompt)
            val finalOutcome =
                if (outcome is GeminiHttpOutcome.ModelNotFound) {
                    executeGeminiRequest(trimmed, FALLBACK_MODEL, prompt)
                } else {
                    outcome
                }

            when (finalOutcome) {
                is GeminiHttpOutcome.Success -> KeyValidationResult.Valid
                is GeminiHttpOutcome.InvalidKey ->
                    KeyValidationResult.Invalid("Invalid API key. Make sure it is a Gemini API key from Google AI Studio (usually starts with AIza).")
                is GeminiHttpOutcome.RateLimited ->
                    KeyValidationResult.Invalid("Rate limit reached. Try again in a moment.")
                is GeminiHttpOutcome.Offline ->
                    KeyValidationResult.Invalid("No internet connection.")
                is GeminiHttpOutcome.ModelNotFound ->
                    KeyValidationResult.Invalid("Gemini Flash model temporarily unavailable.")
                is GeminiHttpOutcome.Failure ->
                    KeyValidationResult.Invalid(finalOutcome.message)
            }
        }

    private fun mapOutcomeToTranslation(outcome: GeminiHttpOutcome): EmojiTranslationResult {
        return when (outcome) {
            is GeminiHttpOutcome.Success -> {
                val parsed = parseEmojiOptions(outcome.rawText)
                if (parsed.isNotEmpty()) {
                    EmojiTranslationResult.Success(parsed)
                } else {
                    EmojiTranslationResult.Error("No emoji ideas returned")
                }
            }
            is GeminiHttpOutcome.InvalidKey ->
                EmojiTranslationResult.Error("Invalid API key — update in EmojiBoard")
            is GeminiHttpOutcome.RateLimited ->
                EmojiTranslationResult.Error("Too many requests — wait a few seconds")
            is GeminiHttpOutcome.Offline ->
                EmojiTranslationResult.Offline
            is GeminiHttpOutcome.ModelNotFound,
            is GeminiHttpOutcome.Failure ->
                EmojiTranslationResult.Error("Could not reach Gemini — keep typing")
        }
    }

    private sealed interface GeminiHttpOutcome {
        data class Success(val rawText: String) : GeminiHttpOutcome
        data object InvalidKey : GeminiHttpOutcome
        data object RateLimited : GeminiHttpOutcome
        data object Offline : GeminiHttpOutcome
        data object ModelNotFound : GeminiHttpOutcome
        data class Failure(val message: String) : GeminiHttpOutcome
    }

    private fun executeGeminiRequest(
        apiKey: String,
        modelId: String,
        userPrompt: String,
    ): GeminiHttpOutcome {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent"

        val bodyJson =
            JSONObject().apply {
                put(
                    "systemInstruction",
                    JSONObject().apply {
                        put(
                            "parts",
                            JSONArray().put(JSONObject().put("text", SYSTEM_INSTRUCTION)),
                        )
                    },
                )
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().apply {
                            put("role", "user")
                            put("parts", JSONArray().put(JSONObject().put("text", userPrompt)))
                        },
                    ),
                )
                put(
                    "generationConfig",
                    JSONObject().apply {
                        put("temperature", 0.7)
                        put("maxOutputTokens", 180)
                        put("responseMimeType", "application/json")
                    },
                )
            }

        val request =
            Request.Builder()
                .url(url)
                .header("Content-Type", "application/json")
                .header("x-goog-api-key", apiKey)
                .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()

        return try {
            httpClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                when {
                    response.isSuccessful -> {
                        val text = extractCandidateText(rawBody)
                        if (text.isNullOrBlank()) {
                            GeminiHttpOutcome.Failure("Empty response from Gemini")
                        } else {
                            GeminiHttpOutcome.Success(text)
                        }
                    }
                    response.code == 400 || response.code == 401 || response.code == 403 -> {
                        if (rawBody.contains("API_KEY_INVALID", ignoreCase = true) ||
                            rawBody.contains("API key", ignoreCase = true) ||
                            response.code == 401 ||
                            response.code == 403
                        ) {
                            GeminiHttpOutcome.InvalidKey
                        } else {
                            GeminiHttpOutcome.Failure("API error (${response.code})")
                        }
                    }
                    response.code == 404 -> GeminiHttpOutcome.ModelNotFound
                    response.code == 429 -> GeminiHttpOutcome.RateLimited
                    else -> GeminiHttpOutcome.Failure("Gemini error (${response.code})")
                }
            }
        } catch (_: IOException) {
            GeminiHttpOutcome.Offline
        } catch (e: Exception) {
            GeminiHttpOutcome.Failure(e.message ?: "Unexpected error")
        }
    }

    private fun extractCandidateText(rawBody: String): String? {
        return try {
            val root = JSONObject(rawBody)
            val candidates = root.optJSONArray("candidates") ?: return null
            if (candidates.length() == 0) return null
            val parts = candidates.getJSONObject(0).optJSONObject("content")?.optJSONArray("parts")
                ?: return null
            if (parts.length() == 0) return null
            parts.getJSONObject(0).optString("text")
        } catch (_: Exception) {
            null
        }
    }

    internal fun parseEmojiOptions(rawText: String): List<String> {
        val cleaned =
            rawText
                .trim()
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()

        val jsonStart = cleaned.indexOf('[')
        val jsonEnd = cleaned.lastIndexOf(']')
        val arrayText =
            if (jsonStart != -1 && jsonEnd > jsonStart) {
                cleaned.substring(jsonStart, jsonEnd + 1)
            } else {
                cleaned
            }

        return try {
            val jsonArray = JSONArray(arrayText)
            val result = ArrayList<String>(3)
            for (i in 0 until jsonArray.length()) {
                val item = sanitizeEmojiOnly(jsonArray.optString(i))
                if (item.isNotEmpty() && item !in result) {
                    result.add(item)
                }
                if (result.size == 3) break
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun sanitizeEmojiOnly(candidate: String): String {
        // Remove accidental ASCII letters/punctuation explanations while keeping emoji & ZWJ/VS16
        return candidate
            .trim()
            .replace(Regex("[A-Za-z0-9\"'`.,:;!?()\\[\\]{}]"), "")
            .replace(Regex("\\s+"), "")
            .trim()
    }

    private fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    companion object {
        private const val PRIMARY_MODEL = "gemini-flash-latest"
        private const val FALLBACK_MODEL = "gemini-2.5-flash"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        private const val SYSTEM_INSTRUCTION =
            "You are EmojiBoard, an emoji translator for Hindi, Hinglish, and English messages. " +
                "Return ONLY a JSON array of 3 distinct emoji-only strings, with zero words or explanation. " +
                "Each string should clearly convey the full sentence meaning as a sequence of emojis (can be 3 to 10 emojis long). " +
                "Keep translations consistent using this Hindi-friendly vocabulary: " +
                "subah/morning=☀️, raat/night=🌙, shaam/evening=🌆, dopahar/afternoon=🌞, " +
                "kal/tomorrow=📅🌅, aaj/today=📆, ghar/home=🏠, aana/aa jana/come=🚶👣, jana/go=🚶➡️, " +
                "khana/food=🍛, chai/tea=☕, paani/water=💧, kaam/work=💼, phone/call=📞, " +
                "pyar/love=❤️, khush/happy=😊, udaas/sad=😔, gussa/angry=😠, " +
                "bhai/brother=👦, behen/sister=👧, maa/mummy=👩, papa/dad=👨, " +
                "jaldi/fast=⏰🏃, theek/ok=👍, shukriya/thanks=🙏, paisa/money=💰, baarish/rain=🌧️."
    }
}
