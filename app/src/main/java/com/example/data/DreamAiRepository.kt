package com.example.data

import android.util.Log
import com.example.core.contracts.SupportedLanguage
import com.example.model.ChoiceAction
import com.example.model.DreamChoice
import com.example.model.DreamScene
import com.example.model.MAX_DREAM_SCENES
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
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

interface DreamGenerator {
    suspend fun generateInitialScene(
        dreamText: String,
        outputLanguage: SupportedLanguage = SupportedLanguage.ENGLISH,
    ): DreamScene

    suspend fun generateNextScene(
        originalDreamText: String,
        previousSceneTitle: String,
        selectedChoice: DreamChoice,
        nextSceneNumber: Int,
        outputLanguage: SupportedLanguage = SupportedLanguage.ENGLISH,
    ): DreamScene
}

class DreamAiRepository : DreamGenerator {

    private companion object {
        const val TAG = "DreamAiRepository"
        const val MAIN_MODEL_ID = "gemini-4-hydrogen"
        const val BACKUP_MODEL_ID = "gemini-3.5-flash-lite"
        const val MAIN_LIMIT_MS = 25_000L
        const val BACKUP_LIMIT_MS = 35_000L
        const val OUTPUT_TOKEN_CAP = 4096

        val RETRYABLE_CODES = Regex("\\b(?:429|503|504)\\b")
        val HARD_FAIL_CODES = Regex("\\b(?:400|401|403)\\b")
        val RETRYABLE_TERMS = listOf(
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
    }

    private val directorGuide = content {
        text(
            "You craft brief interactive dream scenes for the Zebraka app. " +
                "Each scene should feel sensory, dreamlike, and concise: " +
                "a 2-to-6 word scene_title, a 2-to-4 sentence scene_description (under 65 words), " +
                "one mood (eerie, joyful, absurd, tense, or calm), and 2 or 3 clickable choices " +
                "(each 3 to 8 words with next_action continue, rewrite, or explore). " +
                "Write all user-facing values (scene_title, scene_description, choices[].text) strictly in the requested output language. " +
                "When the output language is Amharic, write natural Ge'ez script (አማርኛ), never Latin transliteration. " +
                "Always keep JSON keys and enum values (mood, next_action) strictly in English. " +
                "Output raw JSON only conforming strictly to the schema."
        )
    }

    private val optionSchema = Schema.obj(
        properties = mapOf(
            "text" to Schema.string(description = "Action label for the choice"),
            "next_action" to Schema.enumeration(
                values = listOf("continue", "rewrite", "explore"),
                description = "Story branch style triggered by this choice",
            ),
        )
    )

    private val sceneSchema = Schema.obj(
        properties = mapOf(
            "scene_title" to Schema.string(description = "Short title of the dream scene"),
            "scene_description" to Schema.string(description = "Concise vivid narrative for this scene"),
            "mood" to Schema.enumeration(
                values = listOf("eerie", "joyful", "absurd", "tense", "calm"),
                description = "Emotional tone of the scene",
            ),
            "choices" to Schema.array(
                items = optionSchema,
                description = "Two or three interactive branches",
            ),
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = sceneSchema
        maxOutputTokens = OUTPUT_TOKEN_CAP
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun makeModel(modelId: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelId,
            generationConfig = buildConfig(level),
            systemInstruction = directorGuide,
        )

    private val primaryClient by lazy {
        makeModel(modelId = MAIN_MODEL_ID, level = ThinkingLevel.LOW)
    }

    private val secondaryClient by lazy {
        makeModel(modelId = BACKUP_MODEL_ID, level = ThinkingLevel.MINIMAL)
    }

    private fun languageDirective(outputLanguage: SupportedLanguage): String =
        when (outputLanguage) {
            SupportedLanguage.ENGLISH ->
                "Output language: English. Write scene_title, scene_description, and every choice text in English only."
            SupportedLanguage.AMHARIC ->
                "Output language: Amharic (አማርኛ). Write scene_title, scene_description, and every choice text in natural Amharic using Ethiopic (Ge'ez) script only. Do not transliterate into Latin letters. Keep JSON keys, mood, and next_action strictly in English."
        }

    override suspend fun generateInitialScene(
        dreamText: String,
        outputLanguage: SupportedLanguage,
    ): DreamScene {
        val requestPrompt = buildString {
            appendLine(languageDirective(outputLanguage))
            appendLine("Write Scene 1 of $MAX_DREAM_SCENES inspired by this user dream:")
            appendLine(dreamText.trim())
            appendLine("Include 2 or 3 distinct choices mixing continue, rewrite, and explore.")
        }
        return requestValidatedScene(requestPrompt, outputLanguage)
    }

    override suspend fun generateNextScene(
        originalDreamText: String,
        previousSceneTitle: String,
        selectedChoice: DreamChoice,
        nextSceneNumber: Int,
        outputLanguage: SupportedLanguage,
    ): DreamScene {
        val branchNote = when (selectedChoice.nextAction) {
            ChoiceAction.CONTINUE -> "Move the dream forward into the next vivid moment."
            ChoiceAction.REWRITE -> "Reimagine the moment with a sharply altered tone and fresh imagery."
            ChoiceAction.EXPLORE -> "Branch sideways to investigate an odd or intriguing detail."
        }
        val endingNote = if (nextSceneNumber >= MAX_DREAM_SCENES) {
            "Scene $nextSceneNumber of $MAX_DREAM_SCENES is the finale: land on a striking closing image suitable for sharing. Still return 2-3 echo choices in JSON."
        } else {
            "This is Scene $nextSceneNumber of $MAX_DREAM_SCENES. Escalate curiosity toward the final scene."
        }

        val requestPrompt = buildString {
            appendLine(languageDirective(outputLanguage))
            appendLine("Original dream: ${originalDreamText.trim()}")
            appendLine("Previous scene title: ${previousSceneTitle.trim()}")
            appendLine("Chosen option: ${selectedChoice.text.trim()}")
            appendLine("Action type: ${selectedChoice.nextAction.wireValue}")
            appendLine("Instruction: $branchNote")
            appendLine("Pacing: $endingNote")
        }
        return requestValidatedScene(requestPrompt, outputLanguage)
    }

    private suspend fun requestValidatedScene(
        prompt: String,
        outputLanguage: SupportedLanguage,
    ): DreamScene {
        val firstResponse = collectJsonStream(prompt)
        val firstParsed = DreamSceneParser.parseAndValidate(firstResponse)
        if (firstParsed.isSuccess) {
            return firstParsed.getOrThrow()
        }

        val cause = firstParsed.exceptionOrNull()
        Log.w(TAG, "Initial scene JSON invalid; running single silent retry.", cause)

        val correctivePrompt = buildString {
            appendLine(prompt)
            appendLine()
            appendLine(languageDirective(outputLanguage))
            appendLine("Previous attempt was rejected: ${cause?.message ?: "invalid format"}.")
            appendLine("Return strictly valid JSON with non-empty scene_title, scene_description, valid English mood enum, and 2-3 valid choice entries.")
        }
        val secondResponse = collectJsonStream(correctivePrompt)
        return DreamSceneParser.parseAndValidate(secondResponse).getOrThrow()
    }

    private suspend fun collectJsonStream(prompt: String): String =
        executeWithBackup { client ->
            val output = StringBuilder()
            client.generateContentStream(prompt).collect { chunk ->
                val textPart = chunk.text
                if (!textPart.isNullOrEmpty()) {
                    output.append(textPart)
                }
            }
            output.toString()
        }

    private fun shouldSwitchToBackup(error: Exception): Boolean {
        if (error is RequestTimeoutException || error is QuotaExceededException) {
            return true
        }
        if (error is ServerException) {
            val detail = error.message.orEmpty().lowercase()
            if ("app check" in detail || HARD_FAIL_CODES.containsMatchIn(detail)) {
                return false
            }
            return RETRYABLE_CODES.containsMatchIn(detail) ||
                RETRYABLE_TERMS.any { term -> term in detail }
        }
        return false
    }

    private suspend fun <T> executeWithBackup(
        operation: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(MAIN_LIMIT_MS) { operation(primaryClient) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Main model exceeded ${MAIN_LIMIT_MS}ms; switching to $BACKUP_MODEL_ID", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!shouldSwitchToBackup(e)) {
                throw e
            }
            Log.w(TAG, "Main model returned transient error; switching to $BACKUP_MODEL_ID", e)
        }
        return withTimeout(BACKUP_LIMIT_MS) { operation(secondaryClient) }
    }
}
