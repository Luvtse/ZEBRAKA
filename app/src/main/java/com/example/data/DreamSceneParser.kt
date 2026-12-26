package com.example.data

import com.example.model.ChoiceAction
import com.example.model.DreamChoice
import com.example.model.DreamMood
import com.example.model.DreamScene
import org.json.JSONException
import org.json.JSONObject

class InvalidScenePayloadException(message: String, cause: Throwable? = null) :
    Exception(message, cause)

object DreamSceneParser {
    private const val MIN_CHOICES = 2
    private const val MAX_CHOICES = 3

    fun parseAndValidate(rawJson: String): Result<DreamScene> {
        if (rawJson.isBlank()) {
            return Result.failure(InvalidScenePayloadException("Model returned an empty response."))
        }

        return try {
            val json = JSONObject(rawJson)

            val sceneTitle = json.optString("scene_title", "").trim()
            if (sceneTitle.isEmpty()) {
                return Result.failure(InvalidScenePayloadException("Missing or blank scene_title."))
            }

            val sceneDescription = json.optString("scene_description", "").trim()
            if (sceneDescription.isEmpty()) {
                return Result.failure(InvalidScenePayloadException("Missing or blank scene_description."))
            }

            val moodRaw = json.optString("mood", "")
            val mood = DreamMood.fromWireValue(moodRaw)
                ?: return Result.failure(InvalidScenePayloadException("Invalid mood value: '$moodRaw'."))

            val choicesArray = json.optJSONArray("choices")
                ?: return Result.failure(InvalidScenePayloadException("Missing choices array."))

            val choices = mutableListOf<DreamChoice>()
            for (index in 0 until choicesArray.length()) {
                val item = choicesArray.optJSONObject(index)
                    ?: return Result.failure(
                        InvalidScenePayloadException("Choice at index $index is not an object.")
                    )
                val text = item.optString("text", "").trim()
                val actionRaw = item.optString("next_action", "")
                val action = ChoiceAction.fromWireValue(actionRaw)
                    ?: return Result.failure(
                        InvalidScenePayloadException("Invalid next_action at index $index: '$actionRaw'.")
                    )
                if (text.isEmpty()) {
                    return Result.failure(
                        InvalidScenePayloadException("Choice text at index $index is blank.")
                    )
                }
                choices.add(DreamChoice(text = text, nextAction = action))
            }

            if (choices.size < MIN_CHOICES) {
                return Result.failure(
                    InvalidScenePayloadException(
                        "Expected at least $MIN_CHOICES choices, received ${choices.size}."
                    )
                )
            }

            val storyId = json.optString("story_id", "").trim().ifEmpty { null }
            val sceneNumber = if (json.has("scene_number") && !json.isNull("scene_number")) {
                json.optInt("scene_number", -1).takeIf { it > 0 }
            } else {
                null
            }
            val isFinalScene = if (json.has("is_final_scene") && !json.isNull("is_final_scene")) {
                when (val rawFlag = json.opt("is_final_scene")) {
                    is Boolean -> rawFlag
                    else -> null
                }
            } else {
                null
            }

            Result.success(
                DreamScene(
                    sceneTitle = sceneTitle,
                    sceneDescription = sceneDescription,
                    mood = mood,
                    choices = choices.take(MAX_CHOICES),
                    storyId = storyId,
                    sceneNumber = sceneNumber,
                    isFinalScene = isFinalScene,
                )
            )
        } catch (e: JSONException) {
            Result.failure(InvalidScenePayloadException("Malformed JSON scene payload.", e))
        }
    }
}
