package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

class DreamVoiceRecognizer(
    private val context: Context,
    private val onPartialResult: (String) -> Unit,
    private val onFinalResult: (String) -> Unit,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onRmsLevelChanged: (Float) -> Unit,
    private val onEngineModeChanged: (Boolean) -> Unit,
    private val onError: (String) -> Unit,
) {
    private var recognizer: SpeechRecognizer? = null
    private var usingOnDevice: Boolean = false
    private var lastPartialText: String = ""
    private var deliveredFinalResult: Boolean = false

    fun isAvailable(): Boolean {
        val onDeviceReady = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        return onDeviceReady || SpeechRecognizer.isRecognitionAvailable(context)
    }

    fun isOnDeviceAvailable(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

    fun startListening() {
        if (!isAvailable()) {
            onError("Voice recognition isn't available on this device.")
            return
        }

        stopAndRelease()
        lastPartialText = ""
        deliveredFinalResult = false

        val createdPair = createBestRecognizer()
        val speechRecognizer = createdPair.first
        usingOnDevice = createdPair.second
        recognizer = speechRecognizer
        onEngineModeChanged(usingOnDevice)

        speechRecognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                onListeningChanged(true)
            }

            override fun onBeginningOfSpeech() = Unit

            override fun onRmsChanged(rmsdB: Float) {
                // Typical SpeechRecognizer RMS ranges roughly from -2 dB (quiet) to 10 dB (loud).
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                onRmsLevelChanged(normalized)
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                onRmsLevelChanged(0f)
                onListeningChanged(false)
            }

            override fun onError(error: Int) {
                onRmsLevelChanged(0f)
                onListeningChanged(false)

                // If user stopped speaking after live partial text arrived, keep it rather than losing their dream.
                if (
                    !deliveredFinalResult &&
                    lastPartialText.isNotBlank() &&
                    (error == SpeechRecognizer.ERROR_NO_MATCH ||
                        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                        error == SpeechRecognizer.ERROR_CLIENT)
                ) {
                    deliveredFinalResult = true
                    onFinalResult(lastPartialText)
                    return
                }

                val message = when (error) {
                    SpeechRecognizer.ERROR_AUDIO -> "Audio recording issue. Please try again."
                    SpeechRecognizer.ERROR_CLIENT -> null
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                        "Microphone permission is required."
                    SpeechRecognizer.ERROR_NETWORK,
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                        "Network issue during voice input. You can type your dream instead."
                    SpeechRecognizer.ERROR_NO_MATCH ->
                        "Didn't catch that. Tap the mic to try again or type below."
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                        "No speech heard. Tap the mic to try again."
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                        "Voice recognizer is busy. Try again in a moment."
                    SpeechRecognizer.ERROR_SERVER ->
                        "Voice service is unavailable right now."
                    else -> "Voice input stopped unexpectedly."
                }
                if (message != null) {
                    onError(message)
                }
            }

            override fun onResults(results: Bundle?) {
                onRmsLevelChanged(0f)
                onListeningChanged(false)
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val best = matches?.firstOrNull()?.trim().orEmpty()
                val resolved = best.ifEmpty { lastPartialText }
                if (resolved.isNotEmpty() && !deliveredFinalResult) {
                    deliveredFinalResult = true
                    onFinalResult(resolved)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val matches =
                    partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val partial = matches?.firstOrNull()?.trim()
                if (!partial.isNullOrEmpty()) {
                    lastPartialText = partial
                    onPartialResult(partial)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            // Allow gentle pauses while recalling fragmented dream details.
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2200L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
        }

        try {
            speechRecognizer.startListening(intent)
            onListeningChanged(true)
        } catch (e: Exception) {
            onRmsLevelChanged(0f)
            onListeningChanged(false)
            onError("Could not start voice input. Please type your dream below.")
        }
    }

    fun stopListening() {
        try {
            recognizer?.stopListening()
        } catch (_: Exception) {
            // Safe ignore if recognizer already stopped.
        }
        onRmsLevelChanged(0f)
        onListeningChanged(false)
    }

    fun stopAndRelease() {
        try {
            recognizer?.cancel()
            recognizer?.destroy()
        } catch (_: Exception) {
            // Safe cleanup.
        }
        recognizer = null
        usingOnDevice = false
        onRmsLevelChanged(0f)
        onListeningChanged(false)
    }

    private fun createBestRecognizer(): Pair<SpeechRecognizer, Boolean> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        ) {
            return try {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context) to true
            } catch (_: Exception) {
                SpeechRecognizer.createSpeechRecognizer(context) to false
            }
        }
        return SpeechRecognizer.createSpeechRecognizer(context) to false
    }
}
