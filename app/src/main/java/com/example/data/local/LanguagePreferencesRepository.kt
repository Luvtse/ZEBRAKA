package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.contracts.SupportedLanguage
import com.example.domain.LanguagePreferenceBoundary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private val Context.zebrakaPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "zebraka_preferences"
)

/**
 * Persists interface language and optional story output language override independently
 * using Jetpack DataStore Preferences.
 */
class LanguagePreferencesRepository(
    context: Context,
) : LanguagePreferenceBoundary {

    private val dataStore = context.applicationContext.zebrakaPrefsDataStore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _interfaceLanguage = MutableStateFlow(SupportedLanguage.ENGLISH)
    override val interfaceLanguage: StateFlow<SupportedLanguage> = _interfaceLanguage.asStateFlow()

    private val _outputLanguageOverride = MutableStateFlow<SupportedLanguage?>(null)
    override val outputLanguageOverride: StateFlow<SupportedLanguage?> =
        _outputLanguageOverride.asStateFlow()

    init {
        scope.launch {
            dataStore.data
                .map { prefs ->
                    val uiLang = prefs[KEY_INTERFACE_LANGUAGE]
                        ?.let { SupportedLanguage.fromWireValue(it) }
                        ?: SupportedLanguage.ENGLISH
                    val outputOverride = prefs[KEY_OUTPUT_LANGUAGE_OVERRIDE]
                        ?.takeIf { it != VALUE_AUTO }
                        ?.let { SupportedLanguage.fromWireValue(it) }
                    uiLang to outputOverride
                }
                .collect { (uiLang, outputOverride) ->
                    _interfaceLanguage.value = uiLang
                    _outputLanguageOverride.value = outputOverride
                }
        }
    }

    override suspend fun setInterfaceLanguage(language: SupportedLanguage) {
        _interfaceLanguage.value = language
        dataStore.edit { prefs ->
            prefs[KEY_INTERFACE_LANGUAGE] = language.wireValue
        }
    }

    override suspend fun setOutputLanguageOverride(language: SupportedLanguage?) {
        _outputLanguageOverride.value = language
        dataStore.edit { prefs ->
            prefs[KEY_OUTPUT_LANGUAGE_OVERRIDE] = language?.wireValue ?: VALUE_AUTO
        }
    }

    private companion object {
        val KEY_INTERFACE_LANGUAGE = stringPreferencesKey("interface_language")
        val KEY_OUTPUT_LANGUAGE_OVERRIDE = stringPreferencesKey("output_language_override")
        const val VALUE_AUTO = "auto"
    }
}
