package com.sameerasw.overcast.weather.model

import androidx.annotation.Keep
import java.util.Locale

// The colours warning offices use, mildest first. Most only name the colour in the headline.
@Keep
enum class AlertLevel(val color: Int, val onColor: Int, englishNames: String, otherWords: String) {
    BLUE(0xFF2F6FDE.toInt(), 0xFFFFFFFF.toInt(), "blue", "蓝色|藍色"),
    YELLOW(0xFFF9CD15.toInt(), 0xFF2B2100.toInt(), "yellow", "කහ අනතුරු|மஞ்சள் எச்சரிக்கை|黄色|黃色"),
    ORANGE(0xFFF59300.toInt(), 0xFF2A1600.toInt(), "orange|amber", "තැඹිලි අනතුරු|ஆம்பர் எச்சரிக்கை|橙色"),
    RED(0xFFD32F2F.toInt(), 0xFFFFFFFF.toInt(), "red", "රතු අනතුරු|சிவப்பு எச்சரிக்கை|红色|紅色"),
    ;

    // Names like "Red Flag Warning" and "Orange County" aren't levels.
    private val pattern = Regex(
        "\\b(?:status|code|level) (?:$englishNames)\\b|" +
            "\\b(?:$englishNames) (?!(?:flag|river|county|lake|creek|sea|deer)\\b)(?:[a-z-]+ )?(?:warning|alert|advisory|watch)\\b|" +
            otherWords,
    )

    companion object {
        fun fromText(text: String): AlertLevel? {
            val lower = text.lowercase(Locale.ROOT)
            return entries.lastOrNull { it.pattern.containsMatchIn(lower) }
        }

        // Meteoalarm offices send a number and a colour, such as "2; yellow; Moderate".
        fun fromAwarenessLevel(value: String): AlertLevel? =
            value.substringBefore(';').trim().toIntOrNull()?.let { entries.getOrNull(it - 1) }

        fun of(severity: AlertSeverity): AlertLevel = when (severity) {
            AlertSeverity.MINOR -> BLUE
            AlertSeverity.MODERATE, AlertSeverity.UNKNOWN -> YELLOW
            AlertSeverity.SEVERE -> ORANGE
            AlertSeverity.EXTREME -> RED
        }
    }
}
