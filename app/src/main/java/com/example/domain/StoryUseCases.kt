package com.example.domain

import com.example.core.contracts.SupportedLanguage
import com.example.data.DreamGenerator
import com.example.data.local.DreamHistoryStore
import com.example.model.DreamChoice
import com.example.model.DreamPathStep
import com.example.model.DreamScene

/**
 * Domain use cases encapsulating Zebraka's interactive story progression rules
 * so presentation ViewModels do not duplicate scene-limit or validation logic.
 */
class StoryUseCases(
    private val dreamGenerator: DreamGenerator,
    private val historyStore: DreamHistoryStore?,
    private val policyProvider: StoryPolicyProvider = DefaultStoryPolicyProvider(),
) {
    val maxScenes: Int
        get() = policyProvider.maxScenesPerStory

    fun canAdvanceScene(currentSceneCount: Int): Boolean =
        currentSceneCount < maxScenes

    fun isStoryComplete(sceneCount: Int): Boolean =
        sceneCount >= maxScenes

    suspend fun startStory(
        dreamText: String,
        outputLanguage: SupportedLanguage = SupportedLanguage.ENGLISH,
    ): DreamScene {
        val sanitized = dreamText.trim()
        require(sanitized.isNotEmpty()) { "Dream text must not be blank." }
        return dreamGenerator.generateInitialScene(
            dreamText = sanitized,
            outputLanguage = outputLanguage,
        )
    }

    suspend fun advanceStory(
        originalDreamText: String,
        previousSceneTitle: String,
        selectedChoice: DreamChoice,
        currentSceneCount: Int,
        outputLanguage: SupportedLanguage = SupportedLanguage.ENGLISH,
    ): DreamScene {
        check(canAdvanceScene(currentSceneCount)) {
            "Cannot advance beyond maxScenes=$maxScenes."
        }
        val nextSceneNumber = currentSceneCount + 1
        return dreamGenerator.generateNextScene(
            originalDreamText = originalDreamText.trim(),
            previousSceneTitle = previousSceneTitle.trim(),
            selectedChoice = selectedChoice,
            nextSceneNumber = nextSceneNumber,
            outputLanguage = outputLanguage,
        )
    }

    suspend fun saveCompletedStory(
        originalDreamText: String,
        finalScene: DreamScene,
        choicesMade: List<DreamPathStep>,
    ): Long? {
        val store = historyStore ?: return null
        return store.saveCompletedDream(
            originalDreamText = originalDreamText.trim(),
            finalScene = finalScene,
            choicesMade = choicesMade,
        )
    }
}
