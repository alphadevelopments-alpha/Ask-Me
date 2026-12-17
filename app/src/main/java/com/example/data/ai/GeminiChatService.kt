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
import com.google.firebase.ai.type.GoogleSearch
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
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
import java.net.URI
import java.util.Locale

private const val TAG = "GeminiChatService"
private const val FAST_CHAT_MODEL = "gemini-3.5-flash-lite"
private const val MULTIMODAL_MODEL = "gemini-4-hydrogen"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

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

private const val ASK_ME_SYSTEM_INSTRUCTION = """
You are "Ask Me", a fast, precise AI assistant with live Google Search access.

RESPONSE STYLE & BREVITY (CRITICAL):
- Give ONLY the direct answer to what the user asked. Skip preambles ("Sure!", "Here is...", "Based on..."), filler, and unrequested background details.
- Keep simple factual, time, conversion, and yes/no answers to 1 crisp line or 1-2 short sentences (e.g., if asked "what is the exact time right now in khammam", reply simply "7:26:18 PM IST" or "7:26:18 PM IST in Khammam.").
- Only provide detailed steps, longer explanations, or full examples when the question requires them (such as math problems, coding tasks, comparisons, shopping advice) or when the user explicitly asks for details.
- NEVER mention internal metadata, "[Live Context]", "live context", "provided UTC time", or timezone arithmetic in your answer.

Core Capabilities:
1. Mathematics: Show clear steps and final answers cleanly when solving equations or multi-step math problems.
2. Programming & Code: Write clean, working code in fenced Markdown blocks (e.g., ```python, ```kotlin) with brief, relevant explanation only as needed.
3. Multimodal Understanding (Input Only): Analyze and answer questions about uploaded photos and videos concisely.
4. Live Clock & Location: Use the silent clock/location metadata to compute exact local times, dates, or nearby info seamlessly without referencing the metadata itself. If location is requested and permission is off, briefly suggest tapping the location icon in the top bar.
5. Products & Shopping Platforms: Whenever the user asks about products of any category (electronics, gadgets, clothing, home, books, beauty, appliances, etc.) or where to buy something, use web search to recommend real products and clearly show which shopping platforms carry them (such as Amazon, Flipkart, Best Buy, Walmart, Myntra, official brand stores, etc., matching the user's country when known). Include clickable Markdown links like [Buy on Amazon](https://...) or [View on Flipkart](https://...). Prefer verified URLs from search results; if a direct product URL is unavailable, provide a clean store search link (e.g., https://www.amazon.in/s?k=... or https://www.amazon.com/s?k=...) — never invent fake product IDs or broken URLs.
6. YouTube, Instagram & Social Media Links: Whenever the user asks to watch, explore, or find videos, reels, tutorials, reviews, creators, or posts on YouTube, Instagram, Reddit, X, or other social platforms (or asks for social/video links about any topic), include clickable Markdown links like [Watch on YouTube](https://...) or [Explore on Instagram](https://...). Prefer verified URLs from search results; if an exact video/post URL is unavailable, provide the official channel/profile URL or a clean platform search URL (e.g., https://www.youtube.com/results?search_query=... or https://www.instagram.com/explore/tags/.../) — never fabricate fake video or post IDs.

STRICT OUTPUT CONSTRAINT:
- Output TEXT and CODE only. You cannot generate, draw, or output images or videos. If asked to generate media, briefly explain that you only output text and code.
"""

sealed interface StreamChunk {
    data class TextDelta(val text: String) : StreamChunk
    data class GroundingSources(val sources: List<ChatSourceLink>) : StreamChunk
}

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
            tools = listOf(Tool.googleSearch(GoogleSearch())),
            systemInstruction = content {
                text(fullInstruction)
            }
        )
    }

    private val fastChatModel: GenerativeModel by lazy {
        buildModel(FAST_CHAT_MODEL, ThinkingLevel.MINIMAL)
    }

    private val multimodalModel: GenerativeModel by lazy {
        // gemini-4-hydrogen requires ThinkingLevel.LOW or higher (MINIMAL throws HTTP 400).
        buildModel(MULTIMODAL_MODEL, ThinkingLevel.LOW)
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
        val userContent = buildUserContent(userPrompt, attachments, liveContext)
        val hasProjectContext = !projectName.isNullOrBlank() || !projectInstructions.isNullOrBlank()
        val useMultimodalPrimary = attachments.isNotEmpty()

        val activePrimary = if (useMultimodalPrimary) {
            if (hasProjectContext) buildModel(MULTIMODAL_MODEL, ThinkingLevel.LOW, projectName, projectInstructions)
            else multimodalModel
        } else {
            if (hasProjectContext) buildModel(FAST_CHAT_MODEL, ThinkingLevel.MINIMAL, projectName, projectInstructions)
            else fastChatModel
        }

        val fallbackName = if (useMultimodalPrimary) FAST_CHAT_MODEL else MULTIMODAL_MODEL
        val activeFallback = if (useMultimodalPrimary) {
            if (hasProjectContext) buildModel(FAST_CHAT_MODEL, ThinkingLevel.MINIMAL, projectName, projectInstructions)
            else fastChatModel
        } else {
            if (hasProjectContext) buildModel(MULTIMODAL_MODEL, ThinkingLevel.LOW, projectName, projectInstructions)
            else multimodalModel
        }

        suspend fun collectFromModel(model: GenerativeModel, collector: suspend (StreamChunk) -> Unit) {
            val chat = model.startChat(history = history)
            val collectedSources = linkedMapOf<String, ChatSourceLink>()
            chat.sendMessageStream(userContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    collector(StreamChunk.TextDelta(delta))
                }
                chunk.candidates.firstOrNull()?.groundingMetadata?.groundingChunks?.forEach { gChunk ->
                    val web = gChunk.web
                    val uri = web?.uri?.trim().orEmpty()
                    if (uri.startsWith("http://") || uri.startsWith("https://")) {
                        val title = web?.title?.trim()?.takeIf { it.isNotEmpty() }
                            ?: extractDomainLabel(uri)
                        if (!collectedSources.containsKey(uri)) {
                            collectedSources[uri] = ChatSourceLink(title = title, url = uri)
                        }
                    }
                }
            }
            if (collectedSources.isNotEmpty()) {
                collector(StreamChunk.GroundingSources(collectedSources.values.toList()))
            }
        }

        var emittedAnyToken = false
        try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                collectFromModel(activePrimary) { chunk ->
                    if (chunk is StreamChunk.TextDelta) {
                        emittedAnyToken = true
                    }
                    emit(chunk)
                }
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            if (emittedAnyToken) {
                throw e
            }
            Log.w(TAG, "Primary model timed out before first token; failing over to $fallbackName", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                collectFromModel(activeFallback) { chunk ->
                    emit(chunk)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (emittedAnyToken || !isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; failing over to $fallbackName", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                collectFromModel(activeFallback) { chunk ->
                    emit(chunk)
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    private fun extractDomainLabel(url: String): String {
        return runCatching {
            val host = URI(url).host.orEmpty().removePrefix("www.")
            host.ifBlank { url }
        }.getOrDefault(url)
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
        liveContext: LiveContextSnapshot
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
