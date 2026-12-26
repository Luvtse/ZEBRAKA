package com.example.data.remote

import com.example.core.contracts.AccountStatus
import com.example.core.contracts.SupportedLanguage
import com.example.model.DreamPathStep
import com.example.model.DreamScene
import com.example.model.SavedDream
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * Manages authenticated user profile & synced preferences under /users/{uid} and /userSettings/{uid}.
 */
class CloudIdentityRepository(
    private val db: FirebaseFirestore,
) {
    fun observeUserProfile(uid: String): Flow<UserProfileDoc?> =
        db.collection(USERS_COLLECTION)
            .document(uid)
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) null else FirestoreMappers.userProfileFromSnapshot(snapshot)
            }

    fun observeUserSettings(uid: String): Flow<UserSettingsDoc?> =
        db.collection(USER_SETTINGS_COLLECTION)
            .document(uid)
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) null else FirestoreMappers.userSettingsFromSnapshot(snapshot)
            }

    suspend fun bootstrapProfileAndSettings(
        user: FirebaseUser,
        defaultLanguage: SupportedLanguage,
        defaultOutputOverride: SupportedLanguage?,
    ): Result<Unit> {
        val uid = user.uid
        val userPath = "$USERS_COLLECTION/$uid"
        val settingsPath = "$USER_SETTINGS_COLLECTION/$uid"
        return try {
            val userRef = db.collection(USERS_COLLECTION).document(uid)
            val userSnap = userRef.get().await()
            if (!userSnap.exists()) {
                val createMap = FirestoreMappers.buildUserCreateMap(
                    displayName = user.displayName,
                    email = user.email,
                    photoUrl = user.photoUrl?.toString(),
                    preferredLanguage = defaultLanguage,
                )
                userRef.set(createMap).await()
            } else {
                val patch = buildMap<String, Any?> {
                    put("displayName", user.displayName?.trim()?.take(120)?.takeIf { it.isNotEmpty() })
                    put("email", user.email?.trim()?.take(254)?.takeIf { it.isNotEmpty() })
                    put("photoUrl", user.photoUrl?.toString()?.trim()?.take(1000)?.takeIf { it.isNotEmpty() })
                    put("updatedAt", FieldValue.serverTimestamp())
                }.filterValues { it != null }.mapValues { it.value!! }
                if (patch.size > 1) {
                    userRef.update(patch).await()
                }
            }

            val settingsRef = db.collection(USER_SETTINGS_COLLECTION).document(uid)
            val settingsSnap = settingsRef.get().await()
            if (!settingsSnap.exists()) {
                val createSettings = FirestoreMappers.buildUserSettingsCreateMap(
                    interfaceLanguage = defaultLanguage,
                    outputLanguageOverride = defaultOutputOverride,
                    autoSyncEnabled = true,
                )
                settingsRef.set(createSettings).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "$userPath | $settingsPath")
            Result.failure(e)
        }
    }

    suspend fun syncLanguagePreferences(
        uid: String,
        interfaceLanguage: SupportedLanguage,
        outputLanguageOverride: SupportedLanguage?,
    ): Result<Unit> {
        val userPath = "$USERS_COLLECTION/$uid"
        val settingsPath = "$USER_SETTINGS_COLLECTION/$uid"
        return try {
            val userRef = db.collection(USERS_COLLECTION).document(uid)
            val userUpdate = mapOf(
                "preferredLanguage" to interfaceLanguage.wireValue,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            userRef.update(userUpdate).await()

            val settingsRef = db.collection(USER_SETTINGS_COLLECTION).document(uid)
            val settingsSnap = settingsRef.get().await()
            if (!settingsSnap.exists()) {
                settingsRef.set(
                    FirestoreMappers.buildUserSettingsCreateMap(
                        interfaceLanguage = interfaceLanguage,
                        outputLanguageOverride = outputLanguageOverride,
                        autoSyncEnabled = true,
                    )
                ).await()
            } else {
                val updateMap = mutableMapOf<String, Any>(
                    "interfaceLanguage" to interfaceLanguage.wireValue,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (outputLanguageOverride != null) {
                    updateMap["outputLanguageOverride"] = outputLanguageOverride.wireValue
                } else {
                    updateMap["outputLanguageOverride"] = FieldValue.delete()
                }
                settingsRef.update(updateMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "$userPath | $settingsPath")
            Result.failure(e)
        }
    }

    suspend fun markLocalHistoryMigrated(uid: String): Result<Unit> {
        val path = "$USER_SETTINGS_COLLECTION/$uid"
        return try {
            val ref = db.collection(USER_SETTINGS_COLLECTION).document(uid)
            val snap = ref.get().await()
            if (snap.exists()) {
                ref.update(
                    mapOf(
                        "localHistoryMigratedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "interfaceLanguage" to SupportedLanguage.ENGLISH.wireValue,
                        "autoSyncEnabled" to true,
                        "localHistoryMigratedAt" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                    SetOptions.merge(),
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Marks profile pending deletion and removes all owned cloud documents (scenes, stories,
     * dreams, userSettings, users profile). Must be called while the user is still authenticated.
     */
    suspend fun deleteAllUserData(
        uid: String,
        storyRepo: CloudDreamHistoryRepository,
    ): Result<Unit> {
        val path = "$USERS_COLLECTION/$uid"
        return try {
            // Flag pending_deletion first for retention/audit clarity if profile exists.
            val userRef = db.collection(USERS_COLLECTION).document(uid)
            if (userRef.get().await().exists()) {
                userRef.update(
                    mapOf(
                        "accountStatus" to AccountStatus.PENDING_DELETION.wireValue,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }

            // Delete all owned dreams, stories, and scenes.
            storyRepo.deleteAllUserStoriesAndDreams(uid).getOrThrow()

            // Delete settings & profile docs.
            db.collection(USER_SETTINGS_COLLECTION).document(uid).delete().await()
            userRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    companion object {
        const val USERS_COLLECTION = "users"
        const val USER_SETTINGS_COLLECTION = "userSettings"
    }
}

/**
 * Cloud-backed dream history repository enforcing strict user-scoped queries
 * (`whereEqualTo("userId", uid)`) matching firestore.rules.
 */
class CloudDreamHistoryRepository(
    private val db: FirebaseFirestore,
) {
    fun observeUserStories(uid: String): Flow<List<CloudStoryDoc>> =
        db.collection(STORIES_COLLECTION)
            .whereEqualTo("userId", uid)
            .snapshots()
            .map { querySnapshot ->
                querySnapshot.documents
                    .mapNotNull { doc -> FirestoreMappers.storyFromSnapshot(doc) }
                    .sortedByDescending { doc ->
                        (doc.updatedAt ?: doc.createdAt)?.toDate()?.time ?: 0L
                    }
            }

    suspend fun saveCompletedStory(
        uid: String,
        originalDreamText: String,
        finalScene: DreamScene,
        choicesMade: List<DreamPathStep>,
        inputLanguage: SupportedLanguage,
        outputLanguage: SupportedLanguage,
        maxScenes: Int,
        localRoomId: Long? = null,
        source: String = "cloud",
        deterministicStoryId: String? = null,
    ): Result<String> {
        val storyId = deterministicStoryId
            ?: localRoomId?.let { "local_$it" }
            ?: "story_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val dreamId = "dream_${storyId}"
        val storyPath = "$STORIES_COLLECTION/$storyId"
        return try {
            val storyRef = db.collection(STORIES_COLLECTION).document(storyId)
            val existingStory = storyRef.get().await()
            if (existingStory.exists()) {
                return Result.success(storyId)
            }

            val dreamRef = db.collection(DREAMS_COLLECTION).document(dreamId)
            val dreamMap = FirestoreMappers.buildDreamCreateMap(
                userId = uid,
                dreamText = originalDreamText,
                inputLanguage = inputLanguage,
            )
            dreamRef.set(dreamMap).await()

            val storyMap = FirestoreMappers.buildStoryCreateMap(
                userId = uid,
                dreamId = dreamId,
                originalDreamText = originalDreamText,
                finalScene = finalScene,
                choicesMade = choicesMade,
                inputLanguage = inputLanguage,
                outputLanguage = outputLanguage,
                maxScenes = maxScenes,
                source = source,
                localRoomId = localRoomId,
            )
            storyRef.set(storyMap).await()

            val finalSceneNumber = (choicesMade.size + 1).coerceIn(1, 10)
            val lastStep = choicesMade.lastOrNull()
            val sceneRef = storyRef.collection(SCENES_SUBCOLLECTION).document("scene_$finalSceneNumber")
            val sceneMap = FirestoreMappers.buildSceneCreateMap(
                userId = uid,
                storyId = storyId,
                sceneNumber = finalSceneNumber,
                sceneTitle = finalScene.sceneTitle,
                sceneDescription = finalScene.sceneDescription,
                mood = finalScene.mood,
                selectedChoiceText = lastStep?.choiceText,
                selectedAction = lastStep?.action,
                isFinalScene = true,
            )
            sceneRef.set(sceneMap).await()

            Result.success(storyId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, storyPath)
            Result.failure(e)
        }
    }

    suspend fun deleteStory(
        uid: String,
        storyId: String,
    ): Result<Unit> {
        val storyPath = "$STORIES_COLLECTION/$storyId"
        return try {
            val storyRef = db.collection(STORIES_COLLECTION).document(storyId)
            val scenesSnap = storyRef.collection(SCENES_SUBCOLLECTION)
                .whereEqualTo("userId", uid)
                .get()
                .await()
            for (sceneDoc in scenesSnap.documents) {
                sceneDoc.reference.delete().await()
            }

            val storySnap = storyRef.get().await()
            val dreamId = storySnap.getString("dreamId")
            storyRef.delete().await()
            if (!dreamId.isNullOrBlank()) {
                val dreamRef = db.collection(DREAMS_COLLECTION).document(dreamId)
                val dreamSnap = dreamRef.get().await()
                if (dreamSnap.exists() && dreamSnap.getString("userId") == uid) {
                    dreamRef.delete().await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, storyPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAllUserStoriesAndDreams(uid: String): Result<Unit> {
        return try {
            val storiesSnap = db.collection(STORIES_COLLECTION)
                .whereEqualTo("userId", uid)
                .get()
                .await()
            for (storyDoc in storiesSnap.documents) {
                val scenesSnap = storyDoc.reference.collection(SCENES_SUBCOLLECTION)
                    .whereEqualTo("userId", uid)
                    .get()
                    .await()
                for (sceneDoc in scenesSnap.documents) {
                    sceneDoc.reference.delete().await()
                }
                storyDoc.reference.delete().await()
            }

            val dreamsSnap = db.collection(DREAMS_COLLECTION)
                .whereEqualTo("userId", uid)
                .get()
                .await()
            for (dreamDoc in dreamsSnap.documents) {
                dreamDoc.reference.delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "$STORIES_COLLECTION | $DREAMS_COLLECTION")
            Result.failure(e)
        }
    }

    /**
     * Safely migrates local Room dreams to Firestore using deterministic document IDs
     * (`local_<roomId>`) so retries or repeated sign-ins never create duplicates.
     */
    suspend fun migrateLocalDreams(
        uid: String,
        localDreams: List<SavedDream>,
        maxScenes: Int,
        onDreamMigrated: suspend (localId: Long, cloudStoryId: String) -> Unit,
    ): Result<Int> {
        if (localDreams.isEmpty()) return Result.success(0)
        return try {
            var migratedCount = 0
            for (dream in localDreams) {
                if (!dream.cloudStoryId.isNullOrBlank()) continue
                val deterministicId = "local_${dream.id}"
                val result = saveCompletedStory(
                    uid = uid,
                    originalDreamText = dream.originalDreamText,
                    finalScene = dream.toFinalScene(),
                    choicesMade = dream.choicesMade,
                    inputLanguage = dream.inputLanguage,
                    outputLanguage = dream.outputLanguage,
                    maxScenes = maxScenes,
                    localRoomId = dream.id,
                    source = "local_migration",
                    deterministicStoryId = deterministicId,
                )
                if (result.isSuccess) {
                    onDreamMigrated(dream.id, result.getOrThrow())
                    migratedCount++
                }
            }
            Result.success(migratedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, STORIES_COLLECTION)
            Result.failure(e)
        }
    }

    companion object {
        const val DREAMS_COLLECTION = "dreams"
        const val STORIES_COLLECTION = "stories"
        const val SCENES_SUBCOLLECTION = "scenes"
    }
}
