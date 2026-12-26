package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import com.example.model.DreamMood

// Nocturnal Zebraka Brand Palette (anchored to the logo's deep ink and cyan-teal stripe)
val NightCanvas = Color(0xFF0C141C)
val NightSurface = Color(0xFF131E29)
val NightSurfaceElevated = Color(0xFF1A2836)
val NightOutline = Color(0xFF283A4B)
val NightOutlineSubtle = Color(0xFF1F2F3E)

val ZebrakaCyan = Color(0xFF22C3D6)
val ZebrakaCyanDeep = Color(0xFF0D7A8A)
val ZebrakaCyanContainer = Color(0xFF0E3440)
val ZebrakaOnCyan = Color(0xFF061B21)
val ZebrakaIvory = Color(0xFFF2F3EE)
val ZebrakaTextPrimary = Color(0xFFF3F6F8)
val ZebrakaTextSecondary = Color(0xFFA7B8C5)
val ZebrakaTextMuted = Color(0xFF7B90A1)
val ZebrakaError = Color(0xFFF87171)
val ZebrakaErrorContainer = Color(0xFF3E1418)

data class MoodPalette(
    val accent: Color,
    val onAccent: Color,
    val border: Color,
    val cardTopTint: Color,
    val cardBottomTint: Color,
    val chipBackground: Color,
    val chipText: Color,
    val choiceBackground: Color,
    val choiceBorder: Color,
    val choiceText: Color,
)

// Contrast-verified palettes for every dream mood (WCAG AA+ on dark nocturnal surfaces).
fun DreamMood.toPalette(): MoodPalette = when (this) {
    DreamMood.EERIE -> MoodPalette(
        accent = Color(0xFFA87DFF),
        onAccent = Color(0xFF120726),
        border = Color(0xFF7B4EC2),
        cardTopTint = Color(0xFF281745),
        cardBottomTint = Color(0xFF141628),
        chipBackground = Color(0xFF3B2066),
        chipText = Color(0xFFF2E8FF),
        choiceBackground = Color(0xFF25183D),
        choiceBorder = Color(0xFF7B4EC2),
        choiceText = Color(0xFFF7F2FF),
    )

    DreamMood.JOYFUL -> MoodPalette(
        accent = Color(0xFFF7C948),
        onAccent = Color(0xFF1B1402),
        border = Color(0xFFE0AC24),
        cardTopTint = Color(0xFF352809),
        cardBottomTint = Color(0xFF171B20),
        chipBackground = Color(0xFF4A3708),
        chipText = Color(0xFFFFF5D1),
        choiceBackground = Color(0xFF2D230B),
        choiceBorder = Color(0xFFD9A620),
        choiceText = Color(0xFFFFFAE8),
    )

    DreamMood.ABSURD -> MoodPalette(
        accent = Color(0xFF35EB72),
        onAccent = Color(0xFF04200E),
        border = Color(0xFF22C75A),
        cardTopTint = Color(0xFF0D311D),
        cardBottomTint = Color(0xFF101D1E),
        chipBackground = Color(0xFF114426),
        chipText = Color(0xFFD8FFE4),
        choiceBackground = Color(0xFF0F2E1D),
        choiceBorder = Color(0xFF22C75A),
        choiceText = Color(0xFFECFFF2),
    )

    DreamMood.TENSE -> MoodPalette(
        accent = Color(0xFFFF5C5C),
        onAccent = Color(0xFF210505),
        border = Color(0xFFD93636),
        cardTopTint = Color(0xFF3A1419),
        cardBottomTint = Color(0xFF181620),
        chipBackground = Color(0xFF52181E),
        chipText = Color(0xFFFFE3E3),
        choiceBackground = Color(0xFF311418),
        choiceBorder = Color(0xFFD93636),
        choiceText = Color(0xFFFFF1F1),
    )

    DreamMood.CALM -> MoodPalette(
        accent = Color(0xFF44C3FA),
        onAccent = Color(0xFF041A26),
        border = Color(0xFF14A3E0),
        cardTopTint = Color(0xFF0E2B42),
        cardBottomTint = Color(0xFF111C26),
        chipBackground = Color(0xFF113E5E),
        chipText = Color(0xFFE0F6FF),
        choiceBackground = Color(0xFF0F283B),
        choiceBorder = Color(0xFF14A3E0),
        choiceText = Color(0xFFEDF9FF),
    )
}
