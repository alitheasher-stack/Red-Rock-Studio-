package com.example

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

private const val TAG = "AiViewModel"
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

data class BookContext(
    val title: String = "",
    val author: String = "",
    val subtitle: String = "",
    val pageCount: String = "",
    val trimSize: String = "",
    val activeTab: String = "publishing"
) {
    val hasBookInfo: Boolean
        get() = title.isNotBlank() || author.isNotBlank() || subtitle.isNotBlank()

    fun toPromptContext(): String {
        val parts = buildList {
            if (title.isNotBlank()) add("Title: ${title.trim()}")
            if (author.isNotBlank()) add("Author: ${author.trim()}")
            if (subtitle.isNotBlank()) add("Subtitle: ${subtitle.trim()}")
            if (pageCount.isNotBlank()) add("Pages: ${pageCount.trim()}")
            if (trimSize.isNotBlank()) add("Trim Size: ${trimSize.trim()}")
            if (activeTab.isNotBlank()) add("Current Studio Tab: $activeTab")
        }
        return if (parts.isEmpty()) {
            "No book details have been entered in the studio yet."
        } else {
            parts.joinToString("\n")
        }
    }
}

sealed interface AiUiState {
    data object Idle : AiUiState
    data object Loading : AiUiState
    data class Streaming(val text: String) : AiUiState
    data class Success(val text: String) : AiUiState
    data class Error(val message: String) : AiUiState
}

enum class AiQuickAction(
    val id: String,
    val label: String,
    val promptTemplate: (BookContext) -> String
) {
    BACK_BLURB(
        id = "blurb",
        label = "Back-Cover Blurb",
        promptTemplate = { ctx ->
            "Write a compelling, Amazon-ready back-cover blurb (150-200 words) for this book. " +
                "Include a punchy opening hook, clear stakes, and a strong closing line. Do not use placeholders.\n\n${ctx.toPromptContext()}"
        }
    ),
    APLUS_COPY(
        id = "aplus",
        label = "Amazon A+ Copy",
        promptTemplate = { ctx ->
            "Draft high-converting Amazon KDP A+ Content copy for 5 modules (Hero Banner headline & subhead, " +
                "Story Hook module, 3 Key Highlights, Reader Appeal callout, and 1 concise SEO alt-text per module under 100 characters).\n\n${ctx.toPromptContext()}"
        }
    ),
    HOOK_IDEAS(
        id = "hooks",
        label = "Subtitles & Hooks",
        promptTemplate = { ctx ->
            "Suggest 5 sharp subtitle/tagline ideas and 3 short spine-safe marketing hooks tailored to sell this book " +
                "on Amazon and bookstores.\n\n${ctx.toPromptContext()}"
        }
    ),
    COVER_CRITIQUE(
        id = "cover",
        label = "Cover & Palette Tips",
        promptTemplate = { ctx ->
            "Give practical art-direction tips for the front cover, spine, and back cover layout: typography pairing, " +
                "color contrast palette (with hex codes), focal hierarchy, and print-readiness checks for KDP/IngramSpark/Lulu.\n\n${ctx.toPromptContext()}"
        }
    ),
    PREFLIGHT_CHECK(
        id = "preflight",
        label = "Launch Checklist",
        promptTemplate = { ctx ->
            "Create a concise print & KDP launch checklist tailored to these book specs, covering bleed/spine tips, " +
                "paper choice advice, Amazon categories/keywords ideas, and A+ Content best practices.\n\n${ctx.toPromptContext()}"
        }
    )
}

class AiViewModel : ViewModel() {
    private val publishingSystemInstruction = content {
        text(
            "You are the Red Rock Studio AI Publishing Assistant, an expert book cover designer, " +
                "Amazon KDP A+ Content strategist, and print production advisor. Give clear, concise, " +
                "actionable, ready-to-use copy and print-production advice tailored to the user's book details."
        )
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = publishingSystemInstruction
        )

    private val primaryModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW minimizes latency safely.
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private val _uiState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val uiState: StateFlow<AiUiState> = _uiState.asStateFlow()

    private val _bookContext = MutableStateFlow(BookContext())
    val bookContext: StateFlow<BookContext> = _bookContext.asStateFlow()

    private var activeJob: Job? = null

    fun updateBookContext(context: BookContext) {
        _bookContext.value = context
    }

    fun runQuickAction(action: AiQuickAction) {
        val prompt = action.promptTemplate(_bookContext.value)
        generateStream(prompt)
    }

    fun askCustomPrompt(userPrompt: String) {
        val trimmed = userPrompt.trim()
        if (trimmed.isEmpty()) {
            _uiState.value = AiUiState.Error("Enter a question or prompt first.")
            return
        }
        val ctx = _bookContext.value
        val fullPrompt = if (ctx.hasBookInfo) {
            "Book context:\n${ctx.toPromptContext()}\n\nRequest:\n$trimmed"
        } else {
            trimmed
        }
        generateStream(fullPrompt)
    }

    fun clearResponse() {
        activeJob?.cancel()
        activeJob = null
        _uiState.value = AiUiState.Idle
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
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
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
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    private fun generateStream(prompt: String) {
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            try {
                val fullText = runWithFallback { model ->
                    _uiState.value = AiUiState.Loading
                    val accumulatedText = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            accumulatedText.append(delta)
                            _uiState.value = AiUiState.Streaming(accumulatedText.toString())
                        }
                    }
                    accumulatedText.toString()
                }
                if (fullText.isNotBlank()) {
                    _uiState.value = AiUiState.Success(fullText)
                } else {
                    _uiState.value = AiUiState.Error("Gemini returned an empty response. Please try again.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI generation timed out", e)
                _uiState.value = AiUiState.Error("Request timed out. Please check your connection and try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI generation failed", e)
                _uiState.value = AiUiState.Error(
                    e.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: "Gemini request failed. Please try again."
                )
            }
        }
    }
}
