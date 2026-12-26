package com.sameerasw.overcast.weather

import android.text.TextUtils
import android.view.View
import java.util.Locale

private val SIGNED_NUMBER = Regex("(?<![\\p{Nd}\\p{L}\u2066])[-+]\\p{Nd}+([.\u066B]\\p{Nd}+)?")
private val LATIN_DIGIT_REGIONS = setOf("MA", "DZ", "TN", "EH")

fun isRtlLocale(): Boolean = TextUtils.getLayoutDirectionFromLocale(Locale.getDefault()) == View.LAYOUT_DIRECTION_RTL

val rtlSign: Float get() = if (isRtlLocale()) -1f else 1f

fun nativeZeroDigit(): Char {
    val locale = Locale.getDefault()
    if (locale.getUnicodeLocaleType("nu") == "latn") return '0'
    return when (locale.language) {
        "ar" -> if (locale.country in LATIN_DIGIT_REGIONS) '0' else '\u0660'
        "fa", "ur" -> '\u06F0'
        else -> '0'
    }
}

fun usesNativeDigits(): Boolean = nativeZeroDigit() != '0'

fun String.localized(): String {
    val zero = nativeZeroDigit()
    val shaped = if (zero == '0') {
        this
    } else {
        buildString(length) {
            this@localized.forEachIndexed { index, char ->
                val betweenDigits = this@localized.getOrNull(index - 1)?.isDigit() == true && this@localized.getOrNull(index + 1)?.isDigit() == true
                append(
                    when {
                        char in '0'..'9' -> zero + (char - '0')
                        char == '.' && betweenDigits -> '\u066B'
                        char == '%' -> '\u066A'
                        else -> char
                    },
                )
            }
        }
    }
    return if (isRtlLocale()) SIGNED_NUMBER.replace(shaped) { "\u2066${it.value}\u2069" } else shaped
}
