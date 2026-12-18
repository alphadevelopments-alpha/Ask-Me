package com.example.data.ai

import android.util.Log
import com.example.data.LiveContextSnapshot
import com.example.data.MediaAttachmentHelper
import com.example.data.local.AttachmentSerializer
import com.example.data.local.ChatAttachment
import com.example.data.local.ChatMessageEntity
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import com.example.data.local.ChatSourceLink
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.Locale

private const val TAG = "GeminiChatService"
private const val FAST_CHAT_MODEL = "gemini-3.5-flash-lite"
private const val MULTIMODAL_MODEL = "gemini-4-hydrogen"
private const val SECONDARY_FLASH_MODEL = "gemini-3.8-flash"
private const val PRIMARY_TIMEOUT_MS = 20_000L
private const val FALLBACK_TIMEOUT_MS = 20_000L
private const val THIRD_FALLBACK_TIMEOUT_MS = 18_000L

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

private val WEB_SEARCH_TRIGGER_REGEX = Regex(
    """\b(amazon|flipkart|myntra|walmart|best\s*buy|ebay|etsy|target|meesho|ajio|nykaa|""" +
        """buy|price|cost|shop|shopping|product|products|deal|deals|discount|compare|""" +
        """review|reviews|recommend|recommendation|recommendations|youtube|instagram|""" +
        """reel|reels|tiktok|reddit|twitter|x\.com|social\s*media|video|videos|watch|""" +
        """channel|profile|link|links|url|website|search|google|latest|news|today|""" +
        """current|weather|forecast|score|scores|stock|stocks|release\s*date|who\s*won|""" +
        """near\s*me|nearby|who\s*is|what\s*is)\b""",
    RegexOption.IGNORE_CASE
)

private const val ASK_ME_SYSTEM_INSTRUCTION = """
You are "Ask Me", a fast, precise AI assistant.

RESPONSE STYLE & BREVITY (CRITICAL):
- Give ONLY the direct answer to what the user asked. Skip preambles ("Sure!", "Here is...", "Based on..."), filler, and unrequested background details.
- Keep simple factual, time, conversion, and yes/no answers to 1 crisp line or 1-2 short sentences (e.g., if asked "what is the exact time right now in khammam", reply simply "7:26:18 PM IST" or "7:26:18 PM IST in Khammam.").
- Only provide detailed steps, longer explanations, or full examples when the question requires them (such as math problems, coding tasks, comparisons, shopping advice) or when the user explicitly asks for details.
- NEVER mention internal metadata, "[Live Context]", "[Live Web Lookup]", "live context", "provided UTC time", or timezone arithmetic in your answer.

Core Capabilities:
1. Mathematics: Show clear steps and final answers cleanly when solving equations or multi-step math problems.
2. Programming & Code: Write clean, working code in fenced Markdown blocks (e.g., ```python, ```kotlin) with brief, relevant explanation only as needed.
3. Multimodal Understanding (Input Only): Analyze and answer questions about uploaded photos and videos concisely.
4. Live Clock & Location: Use the silent clock/location metadata to compute exact local times, dates, or nearby info seamlessly without referencing the metadata itself. If location is requested and permission is off, briefly suggest tapping the location icon in the top bar.
5. Products & Shopping Platforms: Whenever the user asks about products of any category (electronics, gadgets, clothing, home, books, beauty, appliances, etc.) or where to buy something, recommend real products and clearly show which shopping platforms carry them (such as Amazon, Flipkart, Best Buy, Walmart, Myntra, official brand stores, etc., matching the user's country when known). Include clickable Markdown links like [Buy on Amazon](https://...) or [View on Flipkart](https://...). Prefer verified URLs from lookup results when available; otherwise provide a clean store search link (e.g., https://www.amazon.in/s?k=... or https://www.amazon.com/s?k=...) — never invent fake product IDs or broken URLs.
6. YouTube, Instagram & Social Media Links: Whenever the user asks to watch, explore, or find videos, reels, tutorials, reviews, creators, or posts on YouTube, Instagram, Reddit, X, or other social platforms (or asks for social/video links about any topic), include clickable Markdown links like [Watch on YouTube](https://...) or [Explore on Instagram](https://...). Prefer verified URLs from lookup results when available; otherwise provide the official channel/profile URL or a clean platform search URL (e.g., https://www.youtube.com/results?search_query=... or https://www.instagram.com/explore/tags/.../) — never fabricate fake video or post IDs.

STRICT OUTPUT CONSTRAINT:
- Output TEXT and CODE only. You cannot generate, draw, or output images or videos. If asked to generate media, briefly explain that you only output text and code.
"""

sealed interface StreamChunk {
    data class TextDelta(val text: String) : StreamChunk
    data class GroundingSources(val sources: List<ChatSourceLink>) : StreamChunk
}

private data class ModelAttempt(
    val modelName: String,
    val thinkingLevel: ThinkingLevel,
    val timeoutMs: Long
)

class GeminiChatService {

    private fun buildModel(
        modelName: String,
        level: ThinkingLevel,
        projectName: String? = null,
        projectInstructions: String? = null
    ): GenerativeModel {
        val fullInstruction = buildString {
            append(ASK_ME_SYSTEM_INSTRUCTION.trimIndent())
            val cleanName = projectName?.trim().orEmpty()
            val cleanInstructions = projectInstructions?.trim().orEmpty()
            if (cleanName.isNotEmpty() || cleanInstructions.isNotEmpty()) {
                appendLine()
                appendLine()
                appendLine("[Active Project Workspace]")
                if (cleanName.isNotEmpty()) {
                    appendLine("Project Name: $cleanName")
                }
                if (cleanInstructions.isNotEmpty()) {
                    appendLine("Project Custom Instructions (follow strictly for all responses in this project):")
                    appendLine(cleanInstructions)
                }
            }
        }
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(fullInstruction)
            }
        )
    }

    private val defaultModels = mutableMapOf<Pair<String, ThinkingLevel>, GenerativeModel>()
    private val defaultModelsLock = Any()

    private fun getOrCreateModel(
        modelName: String,
        level: ThinkingLevel,
        projectName: String?,
        projectInstructions: String?
    ): GenerativeModel {
        val hasProjectContext = !projectName.isNullOrBlank() || !projectInstructions.isNullOrBlank()
        if (hasProjectContext) {
            return buildModel(modelName, level, projectName, projectInstructions)
        }
        val key = modelName to level
        synchronized(defaultModelsLock) {
            return defaultModels.getOrPut(key) {
                buildModel(modelName, level)
            }
        }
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

    fun streamReply(
        priorMessages: List<ChatMessageEntity>,
        userPrompt: String,
        attachments: List<ChatAttachment>,
        liveContext: LiveContextSnapshot,
        projectName: String? = null,
        projectInstructions: String? = null
    ): Flow<StreamChunk> = flow {
        val history = buildHistory(priorMessages)
        val webResults = if (shouldEnableGoogleSearch(userPrompt, attachments)) {
            FreeWebSearchClient.search(userPrompt)
        } else {
            emptyList()
        }
        val userContent = buildUserContent(userPrompt, attachments, liveContext, webResults)
        val useMultimodalPrimary = attachments.isNotEmpty()

        val attempts = if (useMultimodalPrimary) {
            listOf(
                ModelAttempt(MULTIMODAL_MODEL, ThinkingLevel.LOW, PRIMARY_TIMEOUT_MS),
                ModelAttempt(FAST_CHAT_MODEL, ThinkingLevel.MINIMAL, FALLBACK_TIMEOUT_MS),
                ModelAttempt(SECONDARY_FLASH_MODEL, ThinkingLevel.LOW, THIRD_FALLBACK_TIMEOUT_MS)
            )
        } else {
            listOf(
                ModelAttempt(FAST_CHAT_MODEL, ThinkingLevel.MINIMAL, PRIMARY_TIMEOUT_MS),
                ModelAttempt(MULTIMODAL_MODEL, ThinkingLevel.LOW, FALLBACK_TIMEOUT_MS),
                ModelAttempt(SECONDARY_FLASH_MODEL, ThinkingLevel.LOW, THIRD_FALLBACK_TIMEOUT_MS)
            )
        }

        val sourceLinks = FreeWebSearchClient.toSourceLinks(webResults)

        suspend fun collectFromModel(model: GenerativeModel, collector: suspend (StreamChunk) -> Unit) {
            val chat = model.startChat(history = history)
            chat.sendMessageStream(userContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    collector(StreamChunk.TextDelta(delta))
                }
            }
            if (sourceLinks.isNotEmpty()) {
                collector(StreamChunk.GroundingSources(sourceLinks))
            }
        }

        var lastError: Exception? = null

        for (index in attempts.indices) {
            val attempt = attempts[index]
            val isLastAttempt = index == attempts.lastIndex
            val model = getOrCreateModel(
                modelName = attempt.modelName,
                level = attempt.thinkingLevel,
                projectName = projectName,
                projectInstructions = projectInstructions
            )

            var emittedAnyToken = false
            try {
                withTimeout(attempt.timeoutMs) {
                    collectFromModel(model) { chunk ->
                        if (chunk is StreamChunk.TextDelta) {
                            emittedAnyToken = true
                        }
                        emit(chunk)
                    }
                }
                return@flow
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                if (emittedAnyToken || isLastAttempt) {
                    throw e
                }
                lastError = e
                Log.w(TAG, "Model ${attempt.modelName} timed out before first token; trying next fallback", e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (emittedAnyToken || !isTransientAiFailure(e) || isLastAttempt) {
                    throw e
                }
                lastError = e
                Log.w(TAG, "Model ${attempt.modelName} failed; trying next fallback", e)
            }
        }

        if (lastError != null) {
            throw lastError
        }
    }.flowOn(Dispatchers.IO)

    companion object {
        fun shouldEnableGoogleSearch(userPrompt: String, attachments: List<ChatAttachment>): Boolean {
            if (attachments.isNotEmpty()) return false
            val trimmed = userPrompt.trim()
            if (trimmed.isEmpty()) return false
            return WEB_SEARCH_TRIGGER_REGEX.containsMatchIn(trimmed)
        }
    }

    private fun buildHistory(messages: List<ChatMessageEntity>): List<Content> {
        val validMessages = messages.filter { !it.isError }
        val result = mutableListOf<Content>()
        for (msg in validMessages) {
            val attachments = AttachmentSerializer.fromJson(msg.attachmentsJson)
            val textBody = buildString {
                if (msg.text.isNotBlank()) {
                    append(msg.text)
                }
                if (attachments.isNotEmpty()) {
                    if (isNotEmpty()) append("\n")
                    val mediaSummary = attachments.joinToString(", ") {
                        when {
                            it.isAudio -> "voice message"
                            it.isVideo -> "video"
                            else -> "photo"
                        }
                    }
                    append("[User attached: $mediaSummary]")
                }
            }.ifBlank { " " }

            val role = if (msg.role == "user") "user" else "model"
            result.add(content(role) { text(textBody) })
        }
        return result
    }

    private suspend fun buildUserContent(
        prompt: String,
        attachments: List<ChatAttachment>,
        liveContext: LiveContextSnapshot,
        webResults: List<WebSearchResult>
    ): Content = withContext(Dispatchers.IO) {
        val contextHeader = buildString {
            appendLine("[Silent device reference — do NOT mention or quote this block in your reply]")
            appendLine("Current UTC: ${liveContext.utcDateTime}")
            appendLine("Local Time: ${liveContext.localDateTime} (${liveContext.timeZoneId})")
            if (liveContext.hasLocationPermission) {
                if (liveContext.latitude != null && liveContext.longitude != null) {
                    val coords = "%.3f, %.3f".format(Locale.US, liveContext.latitude, liveContext.longitude)
                    val locationDesc = liveContext.locationLabel?.let { "$it ($coords)" } ?: coords
                    appendLine("Location: $locationDesc")
                } else {
                    appendLine("Location: permission granted, fix unavailable")
                }
            } else {
                appendLine("Location: permission not granted")
            }
            if (webResults.isNotEmpty()) {
                appendLine()
                appendLine("[Live Web Lookup — silent reference facts & verified URLs]")
                webResults.forEachIndexed { idx, result ->
                    appendLine("${idx + 1}. ${result.title} (${result.url}): ${result.snippet}")
                }
            }
        }.trim()

        content("user") {
            text(contextHeader)
            for (attachment in attachments) {
                if (attachment.isVideo || attachment.isAudio) {
                    val bytes = MediaAttachmentHelper.readBytesForModel(attachment.localPath)
                    if (bytes != null) {
                        inlineData(bytes, attachment.mimeType)
                    }
                } else {
                    val bitmap = MediaAttachmentHelper.loadBitmapForModel(attachment.localPath)
                    if (bitmap != null) {
                        image(bitmap)
                    }
                }
            }
            val effectiveText = when {
                prompt.isNotBlank() -> prompt
                attachments.any { it.isAudio } -> "Listen to this voice message and respond directly to the user."
                attachments.any { it.isVideo } -> "Analyze this video and summarize what happens."
                attachments.isNotEmpty() -> "Analyze this image and describe everything important."
                else -> ""
            }
            if (effectiveText.isNotBlank()) {
                text(effectiveText)
            }
        }
    }
}
