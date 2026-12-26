package com.example.domain

import com.example.core.contracts.SupportedLanguage

/**
 * Deterministic Ethiopic script detection separating input language, interface language,
 * and selected story output language (per Zebraka Master Blueprint Section 6).
 */
object LanguageDetector {

    fun containsEthiopic(text: String): Boolean =
        text.any { ch -> isEthiopicChar(ch) }

    fun isEthiopicChar(ch: Char): Boolean = when (ch.code) {
        in 0x1200..0x137F, // Ethiopic
        in 0x1380..0x139F, // Ethiopic Supplement
        in 0x2D80..0x2DDF, // Ethiopic Extended
        in 0xAB00..0xAB2F, // Ethiopic Extended-A
        -> true
        else -> false
    }

    /**
     * Detects whether a dream text is predominantly Amharic (Ethiopic script) or English (Latin).
     * Returns [fallbackLanguage] when no letters are present (e.g., digits/punctuation only).
     */
    fun detectInputLanguage(
        text: String,
        fallbackLanguage: SupportedLanguage = SupportedLanguage.ENGLISH,
    ): SupportedLanguage {
        var ethiopicCount = 0
        var latinCount = 0

        for (ch in text) {
            when {
                isEthiopicChar(ch) -> ethiopicCount++
                ch in 'A'..'Z' || ch in 'a'..'z' -> latinCount++
            }
        }

        return when {
            ethiopicCount == 0 && latinCount == 0 -> fallbackLanguage
            ethiopicCount > 0 && ethiopicCount >= latinCount -> SupportedLanguage.AMHARIC
            ethiopicCount > 0 && latinCount > ethiopicCount -> {
                // Favor Amharic if substantial Ethiopic phrase appears alongside a short Latin term.
                if (ethiopicCount >= 4) SupportedLanguage.AMHARIC else SupportedLanguage.ENGLISH
            }
            else -> SupportedLanguage.ENGLISH
        }
    }

    /**
     * Applies the Blueprint Section 6 language matrix:
     * - Manual output override wins when explicitly selected.
     * - Otherwise output defaults to the detected input language.
     */
    fun resolveStoryLanguages(
        dreamText: String,
        interfaceLanguage: SupportedLanguage,
        outputLanguageOverride: SupportedLanguage?,
    ): Pair<SupportedLanguage, SupportedLanguage> {
        val detected = detectInputLanguage(text = dreamText, fallbackLanguage = interfaceLanguage)
        val output = outputLanguageOverride ?: detected
        return detected to output
    }
}
