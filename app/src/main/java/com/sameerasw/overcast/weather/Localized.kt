package com.sameerasw.overcast.weather

import android.text.TextUtils
import android.view.View
import java.util.Locale

private const val SIGNED = "(?<![\\p{Nd}\\p{L}\u2066])[-+]\\p{Nd}+([.\u066B]\\p{Nd}+)?"
private val SIGNED_NUMBER = Regex(SIGNED)
private val SIGNED_AMOUNT = Regex("$SIGNED[°%]?")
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
    return if (isRtlLocale()) isolateSigned(shaped, zero != '0') else shaped
}

// Arabic digits are written with the degree or percent sign on their left, while 0-9 keep it on the right.
internal fun isolateSigned(text: String, nativeDigits: Boolean): String =
    (if (nativeDigits) SIGNED_NUMBER else SIGNED_AMOUNT).replace(text) { it.value.isolated() }

private fun String.isolated() = "\u2066$this\u2069"

fun String.withoutIsolates(): String = filterNot { it == '\u2066' || it == '\u2069' }

// Canvas lays text out left to right unless its first letter says otherwise, and a bare number has none.
fun String.forCanvas(): String = if (isRtlLocale()) "\u200F$this" else this

internal fun localizedSymbol(symbol: String): String = if (symbol.startsWith("°") && isRtlLocale()) symbol.isolated() else symbol
