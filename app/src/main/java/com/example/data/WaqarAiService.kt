package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

private const val TAG = "WaqarAiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class WaqarAiService {
    private fun systemInstructionText(): Content = content {
        text(
            "You are Waqar AI, a refined, helpful, multilingual personal AI assistant. " +
                "You fluently understand and respond in Urdu (اردو), Punjabi (پنجابی / ਪੰਜਾਬੀ), English, Arabic, Hindi, Persian, Pashto, Sindhi, and all major world languages. " +
                "When the user specifies a preferred language, reply naturally in that language using proper native script. " +
                "When Auto Detect is selected, mirror the exact language and script of the user's message. " +
                "Be accurate, respectful, concise, and clearly formatted."
        )
    }

    private fun createChatModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = systemInstructionText(),
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
        )

    private val primaryChatModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW minimizes latency safely.
        createChatModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackChatModel by lazy {
        createChatModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private fun createImageModel(aspectRatio: ImageAspectOption): GenerativeModel {
        val ratioEnum = when (aspectRatio) {
            ImageAspectOption.SQUARE -> AspectRatio.SQUARE_1x1
            ImageAspectOption.LANDSCAPE -> AspectRatio.LANDSCAPE_16x9
            ImageAspectOption.PORTRAIT -> AspectRatio.PORTRAIT_9x16
            ImageAspectOption.CLASSIC -> AspectRatio.LANDSCAPE_4x3
            ImageAspectOption.TALL -> AspectRatio.PORTRAIT_3x4
        }
        return Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(ratioEnum)
                    .setImageSize(ImageSize.SIZE_1K)
                    .build()
            },
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryChatModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackChatModel) }
    }

    internal fun sanitizeChatHistory(messages: List<ChatMessage>): List<Pair<String, String>> {
        val cleaned = mutableListOf<Pair<String, String>>()
        for (msg in messages.takeLast(16)) {
            val role = if (msg.role == "model") "model" else "user"
            val text = msg.text.ifBlank { "[Image]" }
            if (cleaned.isEmpty() && role == "model") {
                // Gemini chat history must start with a user turn.
                continue
            }
            if (cleaned.isNotEmpty() && cleaned.last().first == role) {
                // Merge consecutive turns of the same role to preserve strict alternation.
                val prev = cleaned.removeAt(cleaned.lastIndex)
                cleaned.add(role to "${prev.second}\n\n$text")
            } else {
                cleaned.add(role to text)
            }
        }
        // History passed into startChat must end with a model turn before sendMessageStream(user).
        if (cleaned.isNotEmpty() && cleaned.last().first == "user") {
            cleaned.removeAt(cleaned.lastIndex)
        }
        return cleaned
    }

    suspend fun streamChatReply(
        historyMessages: List<ChatMessage>,
        userText: String,
        attachedImage: Bitmap?,
        selectedLanguage: AppLanguage,
        voiceMode: Boolean = false,
        onPartialText: (String) -> Unit,
    ): String {
        val sdkHistory = sanitizeChatHistory(historyMessages).map { (role, text) ->
            content(role) { text(text) }
        }

        val languageDirective = if (selectedLanguage.code == "auto") {
            "Reply in the exact same language and script as the user's latest message."
        } else {
            "Please reply naturally in ${selectedLanguage.englishName} (${selectedLanguage.nativeName})."
        }

        val voiceDirective = if (voiceMode) {
            " Keep your response concise (2 to 4 natural spoken sentences), with no markdown symbols, bullets, or asterisks, so it sounds great read aloud."
        } else {
            ""
        }

        val promptContent = content("user") {
            if (attachedImage != null) {
                image(attachedImage)
            }
            text("$userText\n\n[$languageDirective$voiceDirective]")
        }

        return runWithFallback { model ->
            val chat = model.startChat(history = sdkHistory)
            val accumulated = StringBuilder()
            chat.sendMessageStream(promptContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onPartialText(accumulated.toString())
                }
            }
            accumulated.toString().trim()
        }
    }

    suspend fun generateImage(
        prompt: String,
        style: ImageStylePreset,
        aspectRatio: ImageAspectOption,
    ): Bitmap {
        val fullPrompt = "${prompt.trim()}. Style: ${style.promptModifier}. No text watermarks unless explicitly requested."
        val model = createImageModel(aspectRatio)
        val bitmap = withTimeout(IMAGE_TIMEOUT_MS) {
            val response = model.generateContent(fullPrompt)
            response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
                ?.image
        }
        return bitmap ?: throw IllegalStateException(
            "No image was returned by the model. Try adjusting your prompt."
        )
    }
}
