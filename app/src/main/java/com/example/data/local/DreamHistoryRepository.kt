package com.example.data.local

import com.example.core.contracts.SupportedLanguage
import com.example.model.ChoiceAction
import com.example.model.DreamMood
import com.example.model.DreamPathStep
import com.example.model.DreamScene
import com.example.model.SavedDream
import com.example.model.SyncStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

interface DreamHistoryStore {
    val savedDreams: Flow<List<SavedDream>>
    suspend fun saveCompletedDream(
        originalDreamText: String,
        finalScene: DreamScene,
        choicesMade: List<DreamPathStep>,
    ): Long

    suspend fun saveCompletedDreamWithMetadata(
        originalDreamText: String,
        finalScene: DreamScene,
        choicesMade: List<DreamPathStep>,
        inputLanguage: SupportedLanguage = SupportedLanguage.ENGLISH,
        outputLanguage: SupportedLanguage = SupportedLanguage.ENGLISH,
        userId: String? = null,
        cloudStoryId: String? = null,
        syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY,
    ): Long = saveCompletedDream(originalDreamText, finalScene, choicesMade)

    suspend fun getAllDreamsSnapshot(): List<SavedDream> = emptyList()

    suspend fun markDreamSynced(
        id: Long,
        cloudStoryId: String,
        userId: String,
        syncStatus: SyncStatus = SyncStatus.SYNCED,
    ) {}

    suspend fun upsertFromCloud(userId: String, cloudDream: SavedDream) {}

    suspend fun deleteDream(id: Long)
    suspend fun clearAll()
}

class RoomDreamHistoryRepository(
    private val dao: DreamHistoryDao,
) : DreamHistoryStore {

    override val savedDreams: Flow<List<SavedDream>> =
        dao.getAllDreams().map { entities ->
            entities.map { entity -> entity.toDomain() }
        }

    override suspend fun saveCompletedDream(
        originalDreamText: String,
        finalScene: DreamScene,
        choicesMade: List<DreamPathStep>,
    ): Long = saveCompletedDreamWithMetadata(
        originalDreamText = originalDreamText,
        finalScene = finalScene,
        choicesMade = choicesMade,
    )

    override suspend fun saveCompletedDreamWithMetadata(
        originalDreamText: String,
        finalScene: DreamScene,
        choicesMade: List<DreamPathStep>,
        inputLanguage: SupportedLanguage,
        outputLanguage: SupportedLanguage,
        userId: String?,
        cloudStoryId: String?,
        syncStatus: SyncStatus,
    ): Long {
        val entity = DreamHistoryEntity(
            originalDreamText = originalDreamText.trim(),
            sceneTitle = finalScene.sceneTitle.trim(),
            sceneDescription = finalScene.sceneDescription.trim(),
            mood = finalScene.mood.wireValue,
            choicesMadeJson = encodeChoices(choicesMade),
            timestamp = System.currentTimeMillis(),
            cloudStoryId = cloudStoryId,
            userId = userId,
            inputLanguage = inputLanguage.wireValue,
            outputLanguage = outputLanguage.wireValue,
            syncStatus = syncStatus.wireValue,
        )
        return dao.insertDream(entity)
    }

    override suspend fun getAllDreamsSnapshot(): List<SavedDream> =
        dao.getAllDreamsOnce().map { it.toDomain() }

    override suspend fun markDreamSynced(
        id: Long,
        cloudStoryId: String,
        userId: String,
        syncStatus: SyncStatus,
    ) {
        dao.markDreamSynced(
            id = id,
            cloudStoryId = cloudStoryId,
            userId = userId,
            syncStatus = syncStatus.wireValue,
        )
    }

    override suspend fun upsertFromCloud(userId: String, cloudDream: SavedDream) {
        val cloudId = cloudDream.cloudStoryId ?: return
        val existing = dao.findByCloudStoryId(cloudId)
        if (existing == null) {
            dao.insertDream(
                DreamHistoryEntity(
                    originalDreamText = cloudDream.originalDreamText,
                    sceneTitle = cloudDream.sceneTitle,
                    sceneDescription = cloudDream.sceneDescription,
                    mood = cloudDream.mood.wireValue,
                    choicesMadeJson = encodeChoices(cloudDream.choicesMade),
                    timestamp = cloudDream.timestamp,
                    cloudStoryId = cloudId,
                    userId = userId,
                    inputLanguage = cloudDream.inputLanguage.wireValue,
                    outputLanguage = cloudDream.outputLanguage.wireValue,
                    syncStatus = SyncStatus.SYNCED.wireValue,
                )
            )
        } else if (existing.syncStatus != SyncStatus.SYNCED.wireValue || existing.userId != userId) {
            dao.markDreamSynced(
                id = existing.id,
                cloudStoryId = cloudId,
                userId = userId,
                syncStatus = SyncStatus.SYNCED.wireValue,
            )
        }
    }

    override suspend fun deleteDream(id: Long) {
        dao.deleteDreamById(id)
    }

    override suspend fun clearAll() {
        dao.deleteAllDreams()
    }

    companion object {
        fun encodeChoices(choices: List<DreamPathStep>): String {
            val array = JSONArray()
            choices.forEach { step ->
                val obj = JSONObject()
                    .put("sceneNumber", step.sceneNumber)
                    .put("sceneTitle", step.sceneTitle)
                    .put("choiceText", step.choiceText)
                    .put("action", step.action.wireValue)
                    .put("mood", step.mood.wireValue)
                array.put(obj)
            }
            return array.toString()
        }

        fun decodeChoices(json: String): List<DreamPathStep> {
            if (json.isBlank()) return emptyList()
            return try {
                val array = JSONArray(json)
                buildList {
                    for (i in 0 until array.length()) {
                        val obj = array.optJSONObject(i) ?: continue
                        val choiceText = obj.optString("choiceText", "").trim()
                        if (choiceText.isEmpty()) continue
                        val action = ChoiceAction.fromWireValue(obj.optString("action", ""))
                            ?: ChoiceAction.CONTINUE
                        val mood = DreamMood.fromWireValue(obj.optString("mood", ""))
                            ?: DreamMood.CALM
                        add(
                            DreamPathStep(
                                sceneNumber = obj.optInt("sceneNumber", i + 1),
                                sceneTitle = obj.optString("sceneTitle", ""),
                                choiceText = choiceText,
                                action = action,
                                mood = mood,
                            )
                        )
                    }
                }
            } catch (_: JSONException) {
                emptyList()
            }
        }
    }
}

private fun DreamHistoryEntity.toDomain(): SavedDream = SavedDream(
    id = id,
    originalDreamText = originalDreamText,
    sceneTitle = sceneTitle,
    sceneDescription = sceneDescription,
    mood = DreamMood.fromWireValue(mood) ?: DreamMood.CALM,
    choicesMade = RoomDreamHistoryRepository.decodeChoices(choicesMadeJson),
    timestamp = timestamp,
    cloudStoryId = cloudStoryId,
    inputLanguage = SupportedLanguage.fromWireValue(inputLanguage) ?: SupportedLanguage.ENGLISH,
    outputLanguage = SupportedLanguage.fromWireValue(outputLanguage) ?: SupportedLanguage.ENGLISH,
    syncStatus = SyncStatus.fromWireValue(syncStatus),
)
