package com.example.data.remote

import androidx.annotation.Keep
import com.example.core.contracts.AccountStatus
import com.example.core.contracts.StoryStatus
import com.example.core.contracts.SupportedLanguage
import com.example.data.local.RoomDreamHistoryRepository
import com.example.model.ChoiceAction
import com.example.model.DreamMood
import com.example.model.DreamPathStep
import com.example.model.DreamScene
import com.example.model.SavedDream
import com.example.model.SyncStatus
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName

@Keep
@IgnoreExtraProperties
data class UserProfileDoc(
    @DocumentId val id: String = "",
    val displayName: String? = null,
    val email: String? = null,
    val photoUrl: String? = null,
    val preferredLanguage: String = SupportedLanguage.ENGLISH.wireValue,
    val countryCode: String? = null,
    val accountStatus: String = AccountStatus.ACTIVE.wireValue,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null,
) {
    fun resolvedLanguage(): SupportedLanguage =
        SupportedLanguage.fromWireValue(preferredLanguage) ?: SupportedLanguage.ENGLISH

    fun resolvedStatus(): AccountStatus =
        AccountStatus.entries.firstOrNull { it.wireValue.equals(accountStatus, ignoreCase = true) }
            ?: AccountStatus.ACTIVE
}

@Keep
@IgnoreExtraProperties
data class UserSettingsDoc(
    @DocumentId val id: String = "",
    val interfaceLanguage: String = SupportedLanguage.ENGLISH.wireValue,
    val outputLanguageOverride: String? = null,
    val autoSyncEnabled: Boolean = true,
    val localHistoryMigratedAt: Timestamp? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null,
) {
    fun resolvedInterfaceLanguage(): SupportedLanguage =
        SupportedLanguage.fromWireValue(interfaceLanguage) ?: SupportedLanguage.ENGLISH

    fun resolvedOutputOverride(): SupportedLanguage? =
        outputLanguageOverride?.let { SupportedLanguage.fromWireValue(it) }
}

@Keep
@IgnoreExtraProperties
data class CloudStoryDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dreamId: String? = null,
    val originalDreamText: String = "",
    val finalSceneTitle: String = "",
    val finalSceneDescription: String = "",
    val finalMood: String = DreamMood.CALM.wireValue,
    val choicesMadeJson: String = "[]",
    val inputLanguage: String = SupportedLanguage.ENGLISH.wireValue,
    val outputLanguage: String = SupportedLanguage.ENGLISH.wireValue,
    val status: String = StoryStatus.COMPLETED.wireValue,
    val sceneCount: Int = 3,
    val maxScenes: Int = 3,
    val source: String = "cloud",
    val localRoomId: Long? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null,
) {
    fun toSavedDream(): SavedDream {
        val stableLocalId = localRoomId ?: -(id.hashCode().toLong().let { if (it == 0L) 1L else kotlin.math.abs(it) })
        val resolvedTimestamp = (updatedAt ?: createdAt)?.toDate()?.time ?: System.currentTimeMillis()
        return SavedDream(
            id = stableLocalId,
            originalDreamText = originalDreamText,
            sceneTitle = finalSceneTitle,
            sceneDescription = finalSceneDescription,
            mood = DreamMood.fromWireValue(finalMood) ?: DreamMood.CALM,
            choicesMade = RoomDreamHistoryRepository.decodeChoices(choicesMadeJson),
            timestamp = resolvedTimestamp,
            cloudStoryId = id.ifBlank { null },
            inputLanguage = SupportedLanguage.fromWireValue(inputLanguage) ?: SupportedLanguage.ENGLISH,
            outputLanguage = SupportedLanguage.fromWireValue(outputLanguage) ?: SupportedLanguage.ENGLISH,
            syncStatus = SyncStatus.SYNCED,
        )
    }
}

@Keep
@IgnoreExtraProperties
data class CloudSceneDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val storyId: String = "",
    val sceneNumber: Int = 1,
    val sceneTitle: String = "",
    val sceneDescription: String = "",
    val mood: String = DreamMood.CALM.wireValue,
    val selectedChoiceText: String? = null,
    val selectedAction: String? = null,
    @get:PropertyName("isFinalScene")
    @PropertyName("isFinalScene")
    val isFinalScene: Boolean = false,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null,
)

internal object FirestoreMappers {
    private val ESTIMATED = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE

    fun userProfileFromSnapshot(doc: DocumentSnapshot): UserProfileDoc? {
        val data = doc.getData(ESTIMATED) ?: return null
        return UserProfileDoc(
            id = doc.id,
            displayName = (data["displayName"] as? String)?.takeIf { it.isNotBlank() },
            email = (data["email"] as? String)?.takeIf { it.isNotBlank() },
            photoUrl = (data["photoUrl"] as? String)?.takeIf { it.isNotBlank() },
            preferredLanguage = (data["preferredLanguage"] as? String)
                ?: SupportedLanguage.ENGLISH.wireValue,
            countryCode = (data["countryCode"] as? String)?.takeIf { it.isNotBlank() },
            accountStatus = (data["accountStatus"] as? String) ?: AccountStatus.ACTIVE.wireValue,
            createdAt = data["createdAt"] as? Timestamp,
            updatedAt = data["updatedAt"] as? Timestamp,
        )
    }

    fun userSettingsFromSnapshot(doc: DocumentSnapshot): UserSettingsDoc? {
        val data = doc.getData(ESTIMATED) ?: return null
        return UserSettingsDoc(
            id = doc.id,
            interfaceLanguage = (data["interfaceLanguage"] as? String)
                ?: SupportedLanguage.ENGLISH.wireValue,
            outputLanguageOverride = (data["outputLanguageOverride"] as? String)
                ?.takeIf { it.isNotBlank() },
            autoSyncEnabled = (data["autoSyncEnabled"] as? Boolean) ?: true,
            localHistoryMigratedAt = data["localHistoryMigratedAt"] as? Timestamp,
            createdAt = data["createdAt"] as? Timestamp,
            updatedAt = data["updatedAt"] as? Timestamp,
        )
    }

    fun storyFromSnapshot(doc: DocumentSnapshot): CloudStoryDoc? {
        val data = doc.getData(ESTIMATED) ?: return null
        val originalText = (data["originalDreamText"] as? String).orEmpty()
        val title = (data["finalSceneTitle"] as? String).orEmpty()
        if (originalText.isBlank() || title.isBlank()) return null

        return CloudStoryDoc(
            id = doc.id,
            userId = (data["userId"] as? String).orEmpty(),
            dreamId = (data["dreamId"] as? String)?.takeIf { it.isNotBlank() },
            originalDreamText = originalText,
            finalSceneTitle = title,
            finalSceneDescription = (data["finalSceneDescription"] as? String).orEmpty(),
            finalMood = (data["finalMood"] as? String) ?: DreamMood.CALM.wireValue,
            choicesMadeJson = (data["choicesMadeJson"] as? String) ?: "[]",
            inputLanguage = (data["inputLanguage"] as? String)
                ?: SupportedLanguage.ENGLISH.wireValue,
            outputLanguage = (data["outputLanguage"] as? String)
                ?: SupportedLanguage.ENGLISH.wireValue,
            status = (data["status"] as? String) ?: StoryStatus.COMPLETED.wireValue,
            sceneCount = (data["sceneCount"] as? Number)?.toInt() ?: 3,
            maxScenes = (data["maxScenes"] as? Number)?.toInt() ?: 3,
            source = (data["source"] as? String) ?: "cloud",
            localRoomId = (data["localRoomId"] as? Number)?.toLong(),
            createdAt = data["createdAt"] as? Timestamp,
            updatedAt = data["updatedAt"] as? Timestamp,
        )
    }

    fun buildUserCreateMap(
        displayName: String?,
        email: String?,
        photoUrl: String?,
        preferredLanguage: SupportedLanguage,
        countryCode: String? = null,
    ): Map<String, Any> = buildMap<String, Any?> {
        put("displayName", displayName?.trim()?.take(120)?.takeIf { it.isNotEmpty() })
        put("email", email?.trim()?.take(254)?.takeIf { it.isNotEmpty() })
        put("photoUrl", photoUrl?.trim()?.take(1000)?.takeIf { it.isNotEmpty() })
        put("preferredLanguage", preferredLanguage.wireValue)
        put("countryCode", countryCode?.trim()?.uppercase()?.take(2)?.takeIf { it.length == 2 })
        put("accountStatus", AccountStatus.ACTIVE.wireValue)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }.filterValues { it != null }.mapValues { it.value!! }

    fun buildUserSettingsCreateMap(
        interfaceLanguage: SupportedLanguage,
        outputLanguageOverride: SupportedLanguage?,
        autoSyncEnabled: Boolean = true,
    ): Map<String, Any> = buildMap<String, Any?> {
        put("interfaceLanguage", interfaceLanguage.wireValue)
        put("outputLanguageOverride", outputLanguageOverride?.wireValue)
        put("autoSyncEnabled", autoSyncEnabled)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }.filterValues { it != null }.mapValues { it.value!! }

    fun buildDreamCreateMap(
        userId: String,
        dreamText: String,
        inputLanguage: SupportedLanguage,
    ): Map<String, Any> = mapOf(
        "userId" to userId,
        "dreamText" to dreamText.trim().take(4000),
        "inputLanguage" to inputLanguage.wireValue,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )

    fun buildStoryCreateMap(
        userId: String,
        dreamId: String?,
        originalDreamText: String,
        finalScene: DreamScene,
        choicesMade: List<DreamPathStep>,
        inputLanguage: SupportedLanguage,
        outputLanguage: SupportedLanguage,
        maxScenes: Int,
        source: String,
        localRoomId: Long?,
    ): Map<String, Any> = buildMap<String, Any?> {
        put("userId", userId)
        put("dreamId", dreamId?.take(128))
        put("originalDreamText", originalDreamText.trim().take(4000).ifEmpty { "Dream" })
        put("finalSceneTitle", finalScene.sceneTitle.trim().take(200).ifEmpty { "Untitled Scene" })
        put("finalSceneDescription", finalScene.sceneDescription.trim().take(2000).ifEmpty { "..." })
        put("finalMood", finalScene.mood.wireValue)
        put("choicesMadeJson", RoomDreamHistoryRepository.encodeChoices(choicesMade).take(8000))
        put("inputLanguage", inputLanguage.wireValue)
        put("outputLanguage", outputLanguage.wireValue)
        put("status", StoryStatus.COMPLETED.wireValue)
        put("sceneCount", (choicesMade.size + 1).coerceIn(1, 10))
        put("maxScenes", maxScenes.coerceIn(1, 10))
        put("source", source)
        put("localRoomId", localRoomId?.takeIf { it >= 0L })
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }.filterValues { it != null }.mapValues { it.value!! }

    fun buildSceneCreateMap(
        userId: String,
        storyId: String,
        sceneNumber: Int,
        sceneTitle: String,
        sceneDescription: String,
        mood: DreamMood,
        selectedChoiceText: String?,
        selectedAction: ChoiceAction?,
        isFinalScene: Boolean,
    ): Map<String, Any> = buildMap<String, Any?> {
        put("userId", userId)
        put("storyId", storyId.take(128))
        put("sceneNumber", sceneNumber.coerceIn(1, 10))
        put("sceneTitle", sceneTitle.trim().take(200).ifEmpty { "Untitled Scene" })
        put("sceneDescription", sceneDescription.trim().take(2000).ifEmpty { "..." })
        put("mood", mood.wireValue)
        put("selectedChoiceText", selectedChoiceText?.trim()?.take(400)?.takeIf { it.isNotEmpty() })
        put("selectedAction", selectedAction?.wireValue)
        put("isFinalScene", isFinalScene)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }.filterValues { it != null }.mapValues { it.value!! }
}
