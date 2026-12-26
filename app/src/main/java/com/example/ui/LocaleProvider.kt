package com.example.ui

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.example.core.contracts.SupportedLanguage
import java.util.Locale

/**
 * Provides a live-localized Context and Configuration for the selected in-app language
 * so stringResource() and context.getString() switch instantly between English and Amharic.
 */
@Composable
fun ProvideAppLocale(
    language: SupportedLanguage,
    content: @Composable () -> Unit,
) {
    val baseContext = LocalContext.current
    val baseConfig = LocalConfiguration.current

    val (localizedContext, localizedConfig) = remember(baseContext, baseConfig, language) {
        val locale = Locale.forLanguageTag(language.wireValue)
        val config = Configuration(baseConfig).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
        val wrappedContext = baseContext.createConfigurationContext(config)
        wrappedContext to config
    }

    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalConfiguration provides localizedConfig,
        content = content,
    )
}
