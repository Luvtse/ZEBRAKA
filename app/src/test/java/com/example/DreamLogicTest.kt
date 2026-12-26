package com.example

import com.example.data.DreamGenerator
import com.example.data.DreamSceneParser
import com.example.model.ChoiceAction
import com.example.model.DreamChoice
import com.example.model.DreamMood
import com.example.model.DreamScene
import com.example.model.SceneUiState
import com.example.ui.ZebrakaViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class DreamLogicTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun parseAndValidate_validPayload_succeeds() {
        val raw = """
            {
              "scene_title": "Glass Escalator",
              "scene_description": "Neon whales glide above a silent marble atrium.",
              "mood": "calm",
              "choices": [
                {"text": "Climb the whale fin", "next_action": "continue"},
                {"text": "Turn the hall scarlet", "next_action": "rewrite"},
                {"text": "Open the floor drain", "next_action": "explore"}
              ]
            }
        """.trimIndent()

        val result = DreamSceneParser.parseAndValidate(raw)
        assertTrue(result.isSuccess)
        val scene = result.getOrThrow()
        assertEquals("Glass Escalator", scene.sceneTitle)
        assertEquals(DreamMood.CALM, scene.mood)
        assertEquals(3, scene.choices.size)
        assertEquals(ChoiceAction.REWRITE, scene.choices[1].nextAction)
    }

    @Test
    fun parseAndValidate_fewerThanTwoChoices_fails() {
        val raw = """
            {
              "scene_title": "One Door",
              "scene_description": "Only a single hallway exists.",
              "mood": "eerie",
              "choices": [
                {"text": "Step through", "next_action": "continue"}
              ]
            }
        """.trimIndent()

        assertTrue(DreamSceneParser.parseAndValidate(raw).isFailure)
    }

    @Test
    fun parseAndValidate_invalidMoodOrAction_fails() {
        val badMood = """
            {
              "scene_title": "Odd Room",
              "scene_description": "The clock melts upward.",
              "mood": "sleepy",
              "choices": [
                {"text": "Wait here", "next_action": "continue"},
                {"text": "Run out", "next_action": "explore"}
              ]
            }
        """.trimIndent()
        val badAction = """
            {
              "scene_title": "Odd Room",
              "scene_description": "The clock melts upward.",
              "mood": "absurd",
              "choices": [
                {"text": "Wait here", "next_action": "pause"},
                {"text": "Run out", "next_action": "explore"}
              ]
            }
        """.trimIndent()

        assertTrue(DreamSceneParser.parseAndValidate(badMood).isFailure)
        assertTrue(DreamSceneParser.parseAndValidate(badAction).isFailure)
    }

    @Test
    fun parseAndValidate_extendedContractFields_areParsedWhenPresent() {
        val raw = """
            {
              "story_id": "story_abc123",
              "scene_number": 2,
              "scene_title": "Mirror Harbor",
              "scene_description": "Lantern boats drift upside down beneath a cobalt tide.",
              "mood": "calm",
              "choices": [
                {"text": "Board the ferry", "next_action": "continue"},
                {"text": "Dip into the sky", "next_action": "explore"}
              ],
              "is_final_scene": false
            }
        """.trimIndent()

        val result = DreamSceneParser.parseAndValidate(raw)
        assertTrue(result.isSuccess)
        val scene = result.getOrThrow()
        assertEquals("story_abc123", scene.storyId)
        assertEquals(2, scene.sceneNumber)
        assertEquals(false, scene.isFinalScene)
    }

    @Test
    fun contracts_environmentConfigAndApiResponse_behaveAsExpected() {
        val dev = com.example.core.config.EnvironmentConfig.forEnvironment(
            com.example.core.config.AppEnvironment.DEVELOPMENT
        )
        val prod = com.example.core.config.EnvironmentConfig.forEnvironment(
            com.example.core.config.AppEnvironment.PRODUCTION
        )
        assertTrue(dev.usePaymentSandbox)
        assertFalse(prod.usePaymentSandbox)
        assertTrue(dev.enableVerboseLogging)
        assertFalse(prod.enableVerboseLogging)

        val okEnv = com.example.core.contracts.ApiResponse.ok(
            data = "ready",
            timestamp = "2026-12-26T00:00:00Z",
            requestId = "req_1",
        )
        assertTrue(okEnv.success)
        assertEquals("ready", okEnv.data)

        val failEnv = com.example.core.contracts.ApiResponse.fail<String>(
            code = com.example.core.contracts.ZebrakaErrorCode.FREE_LIMIT_REACHED,
            message = "Monthly limit reached",
            timestamp = "2026-12-26T00:00:00Z",
            requestId = "req_2",
        )
        assertFalse(failEnv.success)
        assertEquals(
            com.example.core.contracts.ZebrakaErrorCode.FREE_LIMIT_REACHED,
            failEnv.error?.code,
        )
    }

    @Test
    fun storyUseCases_respectsConfiguredMaxScenes() = runTest {
        val premiumPolicy = com.example.domain.DefaultStoryPolicyProvider(
            activeEntitlement = com.example.core.contracts.EntitlementConfig.DEFAULT_PREMIUM
        )
        val useCases = com.example.domain.StoryUseCases(
            dreamGenerator = stubGenerator(),
            historyStore = null,
            policyProvider = premiumPolicy,
        )
        assertEquals(5, useCases.maxScenes)
        assertTrue(useCases.canAdvanceScene(3))
        assertFalse(useCases.isStoryComplete(3))
        assertFalse(useCases.canAdvanceScene(5))
        assertTrue(useCases.isStoryComplete(5))
    }

    @Test
    fun viewModel_capsStoryAtThreeScenes_andDisablesExtraChoices() = runTest {
        var calls = 0
        val fakeGenerator = object : DreamGenerator {
            override suspend fun generateInitialScene(
                dreamText: String,
                outputLanguage: com.example.core.contracts.SupportedLanguage,
            ): DreamScene {
                calls++
                return sampleScene("Scene 1", DreamMood.EERIE)
            }

            override suspend fun generateNextScene(
                originalDreamText: String,
                previousSceneTitle: String,
                selectedChoice: DreamChoice,
                nextSceneNumber: Int,
                outputLanguage: com.example.core.contracts.SupportedLanguage,
            ): DreamScene {
                calls++
                return sampleScene("Scene $nextSceneNumber", DreamMood.JOYFUL)
            }
        }

        val viewModel = ZebrakaViewModel(fakeGenerator)
        viewModel.onDreamInputChanged("Floating library")
        viewModel.generateDream()
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.sceneCount)
        assertFalse(viewModel.uiState.value.isDreamComplete)

        val firstChoice = (viewModel.uiState.value.sceneState as SceneUiState.Success).scene.choices[0]
        viewModel.selectChoice(firstChoice)
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.sceneCount)
        assertEquals(1, viewModel.uiState.value.pathHistory.size)
        assertFalse(viewModel.uiState.value.isDreamComplete)

        val secondChoice = (viewModel.uiState.value.sceneState as SceneUiState.Success).scene.choices[1]
        viewModel.selectChoice(secondChoice)
        advanceUntilIdle()
        assertEquals(3, viewModel.uiState.value.sceneCount)
        assertEquals(2, viewModel.uiState.value.pathHistory.size)
        assertTrue(viewModel.uiState.value.isDreamComplete)

        // Extra choice tap after scene 3 must be ignored.
        viewModel.selectChoice(firstChoice)
        advanceUntilIdle()
        assertEquals(3, calls)
        assertEquals(3, viewModel.uiState.value.sceneCount)
    }

    @Test
    fun viewModel_voicePartialDoesNotOverwriteExistingText_andFinalAppendsCleanly() {
        val viewModel = ZebrakaViewModel(stubGenerator())
        viewModel.onDreamInputChanged("A glass train")
        viewModel.onListeningChanged(true)
        viewModel.onVoiceRmsChanged(1.4f) // clamped to 1.0f
        assertEquals(1f, viewModel.uiState.value.voiceLevel, 0.001f)

        viewModel.onVoicePartialResult("floating above ocean clouds")
        assertEquals("A glass train", viewModel.uiState.value.dreamInput)
        assertEquals("floating above ocean clouds", viewModel.uiState.value.partialTranscript)

        viewModel.onVoiceFinalResult("floating above ocean clouds")
        assertFalse(viewModel.uiState.value.isListening)
        assertEquals("", viewModel.uiState.value.partialTranscript)
        assertEquals(0f, viewModel.uiState.value.voiceLevel, 0.001f)
        assertEquals("A glass train floating above ocean clouds", viewModel.uiState.value.dreamInput)
        assertTrue(viewModel.uiState.value.hasTranscribedText)
        assertEquals(1, viewModel.uiState.value.focusInputNonce)

        // User edits the transcription before generating.
        viewModel.onDreamInputChanged("A glass train floating above lavender clouds")
        assertEquals("A glass train floating above lavender clouds", viewModel.uiState.value.dreamInput)
    }

    @Test
    fun viewModel_voiceReplaceModeAndStopCommitWorkCorrectly() {
        val viewModel = ZebrakaViewModel(stubGenerator())
        viewModel.onDreamInputChanged("Old dream fragment")
        viewModel.onVoiceInsertModeChanged(com.example.model.VoiceInsertMode.REPLACE)
        viewModel.onListeningChanged(true)
        viewModel.onVoicePartialResult("Walking through a silver orchard")

        viewModel.commitPendingPartialIfNeeded()
        assertFalse(viewModel.uiState.value.isListening)
        assertEquals("Walking through a silver orchard", viewModel.uiState.value.dreamInput)
        assertTrue(viewModel.uiState.value.hasTranscribedText)
    }

    @Test
    fun viewModel_voiceErrorPreservesTypedInput() {
        val viewModel = ZebrakaViewModel(stubGenerator())
        viewModel.onDreamInputChanged("My lighthouse dream")
        viewModel.onListeningChanged(true)
        viewModel.onVoicePartialResult("cut off")

        viewModel.onVoiceError("No speech heard.")
        assertFalse(viewModel.uiState.value.isListening)
        assertEquals("", viewModel.uiState.value.partialTranscript)
        assertEquals("My lighthouse dream", viewModel.uiState.value.dreamInput)
        assertEquals("No speech heard.", viewModel.uiState.value.voiceStatusMessage)
    }

    @Test
    fun viewModel_completingThreeScenes_savesToHistoryAndSupportsFilterAndDelete() = runTest {
        val fakeStore = FakeDreamHistoryStore()
        val fakeGenerator = object : DreamGenerator {
            override suspend fun generateInitialScene(
                dreamText: String,
                outputLanguage: com.example.core.contracts.SupportedLanguage,
            ): DreamScene = sampleScene("Dream Door", DreamMood.EERIE)

            override suspend fun generateNextScene(
                originalDreamText: String,
                previousSceneTitle: String,
                selectedChoice: DreamChoice,
                nextSceneNumber: Int,
                outputLanguage: com.example.core.contracts.SupportedLanguage,
            ): DreamScene = sampleScene("Scene $nextSceneNumber Finale", DreamMood.ABSURD)
        }

        val viewModel = ZebrakaViewModel(fakeGenerator, fakeStore)
        viewModel.onDreamInputChanged("Neon whales over glass roof")
        viewModel.generateDream()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isCurrentDreamSaved)
        assertEquals(0, viewModel.uiState.value.savedDreams.size)

        val c1 = (viewModel.uiState.value.sceneState as SceneUiState.Success).scene.choices[0]
        viewModel.selectChoice(c1)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isCurrentDreamSaved)

        val c2 = (viewModel.uiState.value.sceneState as SceneUiState.Success).scene.choices[1]
        viewModel.selectChoice(c2)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isDreamComplete)
        assertTrue(viewModel.uiState.value.isCurrentDreamSaved)
        assertEquals(1, viewModel.uiState.value.savedDreams.size)
        val saved = viewModel.uiState.value.savedDreams.first()
        assertEquals("Neon whales over glass roof", saved.originalDreamText)
        assertEquals("Scene 3 Finale", saved.sceneTitle)
        assertEquals(DreamMood.ABSURD, saved.mood)
        assertEquals(2, saved.choicesMade.size)

        // Filter mismatch hides item, matching mood shows it.
        viewModel.setHistoryMoodFilter(DreamMood.TENSE)
        assertEquals(0, viewModel.uiState.value.filteredSavedDreams.size)
        viewModel.setHistoryMoodFilter(DreamMood.ABSURD)
        assertEquals(1, viewModel.uiState.value.filteredSavedDreams.size)

        // Delete removes item cleanly.
        viewModel.deleteSavedDream(saved.id)
        advanceUntilIdle()
        assertEquals(0, viewModel.uiState.value.savedDreams.size)
    }

    @Test
    fun roomHistoryRepository_roundTripsDreamAndChoices() = runTest {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val db = androidx.room.Room.inMemoryDatabaseBuilder(
            context,
            com.example.data.local.ZebrakaDatabase::class.java,
        ).allowMainThreadQueries().build()

        try {
            val repo = com.example.data.local.RoomDreamHistoryRepository(db.dreamHistoryDao())
            val steps = listOf(
                com.example.model.DreamPathStep(
                    sceneNumber = 1,
                    sceneTitle = "Silent Atrium",
                    choiceText = "Climb the staircase",
                    action = ChoiceAction.EXPLORE,
                    mood = DreamMood.CALM,
                ),
                com.example.model.DreamPathStep(
                    sceneNumber = 2,
                    sceneTitle = "Starlit Roof",
                    choiceText = "Shift the sky crimson",
                    action = ChoiceAction.REWRITE,
                    mood = DreamMood.TENSE,
                ),
            )
            val id = repo.saveCompletedDream(
                originalDreamText = "A roof floating above indigo clouds",
                finalScene = sampleScene("Crimson Horizon", DreamMood.EERIE),
                choicesMade = steps,
            )

            val loaded = repo.savedDreams.first()
            assertEquals(1, loaded.size)
            val dream = loaded.first()
            assertEquals(id, dream.id)
            assertEquals("Crimson Horizon", dream.sceneTitle)
            assertEquals(DreamMood.EERIE, dream.mood)
            assertEquals(2, dream.choicesMade.size)
            assertEquals(ChoiceAction.EXPLORE, dream.choicesMade[0].action)
            assertEquals(ChoiceAction.REWRITE, dream.choicesMade[1].action)

            repo.deleteDream(id)
            val afterDelete = repo.savedDreams.first()
            assertEquals(0, afterDelete.size)
        } finally {
            db.close()
        }
    }

    private class FakeDreamHistoryStore : com.example.data.local.DreamHistoryStore {
        private val items = kotlinx.coroutines.flow.MutableStateFlow<List<com.example.model.SavedDream>>(emptyList())
        private var nextId = 1L

        override val savedDreams: kotlinx.coroutines.flow.Flow<List<com.example.model.SavedDream>> = items

        override suspend fun saveCompletedDream(
            originalDreamText: String,
            finalScene: DreamScene,
            choicesMade: List<com.example.model.DreamPathStep>,
        ): Long {
            val id = nextId++
            val entry = com.example.model.SavedDream(
                id = id,
                originalDreamText = originalDreamText,
                sceneTitle = finalScene.sceneTitle,
                sceneDescription = finalScene.sceneDescription,
                mood = finalScene.mood,
                choicesMade = choicesMade,
                timestamp = 1_700_000_000_000L + id,
            )
            items.value = listOf(entry) + items.value
            return id
        }

        override suspend fun deleteDream(id: Long) {
            items.value = items.value.filterNot { it.id == id }
        }

        override suspend fun clearAll() {
            items.value = emptyList()
        }
    }

    @Test
    fun languageDetector_detectsEnglishAmharicMixedAndMatrixRules() {
        val en = com.example.core.contracts.SupportedLanguage.ENGLISH
        val am = com.example.core.contracts.SupportedLanguage.AMHARIC

        assertEquals(en, com.example.domain.LanguageDetector.detectInputLanguage("Floating above glass clouds"))
        assertEquals(am, com.example.domain.LanguageDetector.detectInputLanguage("በደመና ላይ እየተንሳፈፍኩ ነበር"))
        assertEquals(am, com.example.domain.LanguageDetector.detectInputLanguage("12345 !!!", fallbackLanguage = am))
        assertEquals(am, com.example.domain.LanguageDetector.detectInputLanguage("በቤተ መጽሐፍት AI dream"))

        // Blueprint Section 6 language matrix
        assertEquals(en to en, com.example.domain.LanguageDetector.resolveStoryLanguages("Glass door", en, null))
        assertEquals(am to am, com.example.domain.LanguageDetector.resolveStoryLanguages("የብርጭቆ በር", am, null))
        assertEquals(am to am, com.example.domain.LanguageDetector.resolveStoryLanguages("የብርጭቆ በር", en, null))
        assertEquals(en to en, com.example.domain.LanguageDetector.resolveStoryLanguages("Glass door", am, null))
        assertEquals(en to am, com.example.domain.LanguageDetector.resolveStoryLanguages("Glass door", en, am))
        assertEquals(am to en, com.example.domain.LanguageDetector.resolveStoryLanguages("የብርጭቆ በር", am, en))
    }

    @Test
    fun parseAndValidate_amharicSceneWithEnglishEnums_succeeds() {
        val raw = """
            {
              "scene_title": "የተደበቀው በር",
              "scene_description": "በጨለማው ኮሪደር ውስጥ የሚያበራ ሰማያዊ በር ድንገት ተከፈተ።",
              "mood": "eerie",
              "choices": [
                {"text": "በሩን ክፈት", "next_action": "continue"},
                {"text": "ዙሪያውን መርምር", "next_action": "explore"}
              ]
            }
        """.trimIndent()

        val result = DreamSceneParser.parseAndValidate(raw)
        assertTrue(result.isSuccess)
        val scene = result.getOrThrow()
        assertEquals("የተደበቀው በር", scene.sceneTitle)
        assertEquals(DreamMood.EERIE, scene.mood)
        assertEquals(ChoiceAction.EXPLORE, scene.choices[1].nextAction)
        assertTrue(com.example.domain.LanguageDetector.containsEthiopic(scene.sceneTitle))
    }

    @Test
    fun viewModel_locksStoryOutputLanguageAcrossThreeScenes() = runTest {
        val capturedLanguages = mutableListOf<com.example.core.contracts.SupportedLanguage>()
        val fakeGenerator = object : DreamGenerator {
            override suspend fun generateInitialScene(
                dreamText: String,
                outputLanguage: com.example.core.contracts.SupportedLanguage,
            ): DreamScene {
                capturedLanguages.add(outputLanguage)
                return sampleScene("የመጀመሪያ ትዕይንት", DreamMood.CALM)
            }

            override suspend fun generateNextScene(
                originalDreamText: String,
                previousSceneTitle: String,
                selectedChoice: DreamChoice,
                nextSceneNumber: Int,
                outputLanguage: com.example.core.contracts.SupportedLanguage,
            ): DreamScene {
                capturedLanguages.add(outputLanguage)
                return sampleScene("ትዕይንት $nextSceneNumber", DreamMood.JOYFUL)
            }
        }

        val viewModel = ZebrakaViewModel(fakeGenerator)
        viewModel.onDreamInputChanged("በብርጭቆ ቤተ መጽሐፍት ላይ")
        viewModel.generateDream()
        advanceUntilIdle()

        // User changes UI & override mid-story — Scenes 2 and 3 must stay locked to Amharic.
        viewModel.setInterfaceLanguage(com.example.core.contracts.SupportedLanguage.ENGLISH)
        viewModel.setOutputLanguageOverride(com.example.core.contracts.SupportedLanguage.ENGLISH)

        val c1 = (viewModel.uiState.value.sceneState as SceneUiState.Success).scene.choices[0]
        viewModel.selectChoice(c1)
        advanceUntilIdle()
        val c2 = (viewModel.uiState.value.sceneState as SceneUiState.Success).scene.choices[1]
        viewModel.selectChoice(c2)
        advanceUntilIdle()

        assertEquals(
            listOf(
                com.example.core.contracts.SupportedLanguage.AMHARIC,
                com.example.core.contracts.SupportedLanguage.AMHARIC,
                com.example.core.contracts.SupportedLanguage.AMHARIC,
            ),
            capturedLanguages,
        )
    }

    @Test
    fun roomHistoryRepository_roundTripsAmharicDreamAndChoices() = runTest {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val db = androidx.room.Room.inMemoryDatabaseBuilder(
            context,
            com.example.data.local.ZebrakaDatabase::class.java,
        ).allowMainThreadQueries().build()

        try {
            val repo = com.example.data.local.RoomDreamHistoryRepository(db.dreamHistoryDao())
            val steps = listOf(
                com.example.model.DreamPathStep(
                    sceneNumber = 1,
                    sceneTitle = "ጸጥ ያለው ግቢ",
                    choiceText = "ወደ ሰማይ ውጣ",
                    action = ChoiceAction.EXPLORE,
                    mood = DreamMood.CALM,
                ),
            )
            repo.saveCompletedDream(
                originalDreamText = "በአዲስ አበባ ሰማይ ላይ እየበረርኩ ነበር",
                finalScene = sampleScene("የብርሃን ከተማ", DreamMood.JOYFUL),
                choicesMade = steps,
            )
            val saved = repo.savedDreams.first().first()
            assertEquals("በአዲስ አበባ ሰማይ ላይ እየበረርኩ ነበር", saved.originalDreamText)
            assertEquals("የብርሃን ከተማ", saved.sceneTitle)
            assertEquals("ወደ ሰማይ ውጣ", saved.choicesMade.first().choiceText)
        } finally {
            db.close()
        }
    }

    @Test
    fun roomHistoryRepository_tracksCloudSyncMetadataAndUpsertsIdempotently() = runTest {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val db = androidx.room.Room.inMemoryDatabaseBuilder(
            context,
            com.example.data.local.ZebrakaDatabase::class.java,
        ).allowMainThreadQueries().build()

        try {
            val repo = com.example.data.local.RoomDreamHistoryRepository(db.dreamHistoryDao())
            val localId = repo.saveCompletedDreamWithMetadata(
                originalDreamText = "Staircase made of cello strings",
                finalScene = sampleScene("Resonant Arch", DreamMood.CALM),
                choicesMade = emptyList(),
                inputLanguage = com.example.core.contracts.SupportedLanguage.ENGLISH,
                outputLanguage = com.example.core.contracts.SupportedLanguage.AMHARIC,
                userId = "uid_test",
                cloudStoryId = null,
                syncStatus = com.example.model.SyncStatus.LOCAL_ONLY,
            )

            val initial = repo.getAllDreamsSnapshot().first()
            assertEquals(localId, initial.id)
            assertEquals(com.example.model.SyncStatus.LOCAL_ONLY, initial.syncStatus)
            assertEquals(com.example.core.contracts.SupportedLanguage.AMHARIC, initial.outputLanguage)

            repo.markDreamSynced(
                id = localId,
                cloudStoryId = "local_$localId",
                userId = "uid_test",
                syncStatus = com.example.model.SyncStatus.SYNCED,
            )
            val synced = repo.getAllDreamsSnapshot().first()
            assertEquals("local_$localId", synced.cloudStoryId)
            assertEquals(com.example.model.SyncStatus.SYNCED, synced.syncStatus)

            // Idempotent upsert for an existing cloudStoryId must not duplicate rows.
            repo.upsertFromCloud("uid_test", synced)
            assertEquals(1, repo.getAllDreamsSnapshot().size)

            // Upserting a brand new cloud dream inserts it for offline access.
            val remoteDream = com.example.model.SavedDream(
                id = -999L,
                originalDreamText = "Cloud-only lantern river",
                sceneTitle = "Lantern Delta",
                sceneDescription = "Paper boats drift through indigo clouds.",
                mood = DreamMood.JOYFUL,
                choicesMade = emptyList(),
                timestamp = 1_750_000_000_000L,
                cloudStoryId = "story_remote_1",
                inputLanguage = com.example.core.contracts.SupportedLanguage.ENGLISH,
                outputLanguage = com.example.core.contracts.SupportedLanguage.ENGLISH,
                syncStatus = com.example.model.SyncStatus.SYNCED,
            )
            repo.upsertFromCloud("uid_test", remoteDream)
            assertEquals(2, repo.getAllDreamsSnapshot().size)
        } finally {
            db.close()
        }
    }

    @Test
    fun firestoreMappers_omitIdAndNulls_andPreserveEthiopic() {
        val userMap = com.example.data.remote.FirestoreMappers.buildUserCreateMap(
            displayName = "Abebe",
            email = "abebe@example.com",
            photoUrl = null,
            preferredLanguage = com.example.core.contracts.SupportedLanguage.AMHARIC,
            countryCode = null,
        )
        assertFalse(userMap.containsKey("id"))
        assertFalse(userMap.containsKey("photoUrl"))
        assertFalse(userMap.containsKey("countryCode"))
        assertFalse(userMap.containsKey("role"))
        assertEquals("am", userMap["preferredLanguage"])
        assertEquals("active", userMap["accountStatus"])

        val storyMap = com.example.data.remote.FirestoreMappers.buildStoryCreateMap(
            userId = "uid_123",
            dreamId = "dream_local_1",
            originalDreamText = "በደመና ላይ",
            finalScene = sampleScene("የብርሃን በር", DreamMood.EERIE),
            choicesMade = emptyList(),
            inputLanguage = com.example.core.contracts.SupportedLanguage.AMHARIC,
            outputLanguage = com.example.core.contracts.SupportedLanguage.AMHARIC,
            maxScenes = 3,
            source = "local_migration",
            localRoomId = 1L,
        )
        assertFalse(storyMap.containsKey("id"))
        assertEquals("uid_123", storyMap["userId"])
        assertEquals("eerie", storyMap["finalMood"])
        assertEquals("local_migration", storyMap["source"])
        assertEquals("የብርሃን በር", storyMap["finalSceneTitle"])
    }

    @Test
    fun freemiumModels_separatePoolsAndHandleMembershipExpiration() {
        val now = 1_800_000_000_000L
        val pastEnd = com.google.firebase.Timestamp(java.util.Date(now - 60_000L))
        val futureEnd = com.google.firebase.Timestamp(java.util.Date(now + 86_400_000L))

        val activePremiumSub = com.example.data.remote.SubscriptionDoc(
            id = "sub_1",
            userId = "uid_1",
            planTier = "premium",
            status = "active",
            periodEndsAt = futureEnd,
        )
        val expiredPremiumSub = activePremiumSub.copy(periodEndsAt = pastEnd)
        val wallet = com.example.data.remote.CreditWalletDoc(
            id = "uid_1",
            userId = "uid_1",
            planTier = "premium",
            availableCredits = 25,
            membershipAllowanceRemaining = 20,
            membershipAllowanceLimit = 30,
            purchasedCreditsAvailable = 5,
            reservedCredits = 1,
            membershipPeriodEndsAt = futureEnd,
        )

        val (activeTier, activeExpired) =
            com.example.data.remote.FreemiumMappers.resolveEffectiveTier(activePremiumSub, wallet, now)
        assertEquals(com.example.core.contracts.PlanTier.PREMIUM, activeTier)
        assertFalse(activeExpired)

        val (expiredTier, isExpired) =
            com.example.data.remote.FreemiumMappers.resolveEffectiveTier(expiredPremiumSub, wallet, now)
        assertEquals(com.example.core.contracts.PlanTier.FREE, expiredTier)
        assertTrue(isExpired)

        // Ensure UI state keeps purchased credits separate and computes total spendable accurately.
        val uiState = com.example.data.remote.FreemiumUiState(
            hasServerWallet = true,
            activePlanTier = expiredTier,
            isMembershipExpired = isExpired,
            membershipAllowanceRemaining = 0,
            membershipAllowanceLimit = 0,
            purchasedCreditsAvailable = 5,
            reservedCredits = 0,
        )
        assertEquals(5, uiState.purchasedCreditsAvailable)
        assertEquals(5, uiState.totalSpendableCredits)
        assertEquals(3, uiState.activeEntitlementConfig.scenesPerStory)

        // Safe fallback on unknown transaction type / pool strings.
        val unknownTx = com.example.data.remote.CreditTransactionDoc(
            transactionType = "FUTURE_TYPE",
            creditPool = "unknown_pool",
        )
        assertEquals(
            com.example.core.contracts.CreditTransactionType.FREE_ALLOCATION,
            unknownTx.resolvedType(),
        )
        assertEquals(
            com.example.data.remote.CreditPool.MEMBERSHIP_ALLOWANCE,
            unknownTx.resolvedPool(),
        )
    }

    @Test
    fun paymentMappers_formatsMoney_gatesUsd_andHandlesUnknownEnums() {
        val etb = com.example.core.contracts.SupportedCurrency.ETB
        val usd = com.example.core.contracts.SupportedCurrency.USD

        assertEquals("50 ETB", com.example.data.remote.PaymentMappers.formatMoneyMinor(5000L, etb))
        assertEquals("50.50 ETB", com.example.data.remote.PaymentMappers.formatMoneyMinor(5050L, etb))
        assertEquals("$0.99", com.example.data.remote.PaymentMappers.formatMoneyMinor(99L, usd))
        assertEquals("$4.99", com.example.data.remote.PaymentMappers.formatMoneyMinor(499L, usd))

        val starter = com.example.data.remote.PaymentMappers.DEFAULT_EXPERIMENT_PACKAGES
            .first { it.packageId == "starter_credits" }
        assertEquals(
            "50 ETB",
            com.example.data.remote.PaymentMappers.formatPackagePriceLabel(starter, usdEnabled = false),
        )
        assertEquals(
            "50 ETB · $0.99",
            com.example.data.remote.PaymentMappers.formatPackagePriceLabel(starter, usdEnabled = true),
        )

        // Default config fails closed to sandbox + ETB local methods only.
        val defaultConfig = com.example.data.remote.PaymentConfigState()
        assertTrue(defaultConfig.sandboxMode)
        assertFalse(defaultConfig.usdEnabled)
        assertFalse(defaultConfig.internationalCardsEnabled)
        assertFalse(defaultConfig.paypalEnabled)
        assertEquals(listOf("telebirr", "cbe_birr"), defaultConfig.enabledMethods)

        // Safe fallback on unknown provider/status/currency strings.
        val unknownOrder = com.example.data.remote.PaymentOrderDoc(
            provider = "future_psp",
            status = "unexpected_state",
            currency = "EUR",
        )
        assertEquals(com.example.core.contracts.PaymentProvider.CHAPA, unknownOrder.resolvedProvider())
        assertEquals(com.example.core.contracts.PaymentOrderStatus.PENDING, unknownOrder.resolvedStatus())
        assertEquals(etb, unknownOrder.resolvedCurrency())
    }

    private fun stubGenerator() = object : DreamGenerator {
        override suspend fun generateInitialScene(
            dreamText: String,
            outputLanguage: com.example.core.contracts.SupportedLanguage,
        ): DreamScene = sampleScene("Stub", DreamMood.CALM)

        override suspend fun generateNextScene(
            originalDreamText: String,
            previousSceneTitle: String,
            selectedChoice: DreamChoice,
            nextSceneNumber: Int,
            outputLanguage: com.example.core.contracts.SupportedLanguage,
        ): DreamScene = sampleScene("Stub $nextSceneNumber", DreamMood.CALM)
    }

    private fun sampleScene(title: String, mood: DreamMood) = DreamScene(
        sceneTitle = title,
        sceneDescription = "A vivid test moment.",
        mood = mood,
        choices = listOf(
            DreamChoice("Go onward", ChoiceAction.CONTINUE),
            DreamChoice("Shift the tone", ChoiceAction.REWRITE),
        ),
    )
}
