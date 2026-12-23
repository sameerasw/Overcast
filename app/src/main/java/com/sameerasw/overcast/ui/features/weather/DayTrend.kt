package com.sameerasw.overcast.ui.features.weather

import android.content.Context
import androidx.compose.animation.core.Transition
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sameerasw.overcast.R
import com.sameerasw.overcast.weather.extra.ExtraRepository
import com.sameerasw.overcast.weather.extra.HistoryDay

internal enum class DayTrend(val key: String, val iconRes: Int, val titleRes: Int) {
    HISTORY("history", R.drawable.rounded_history_24, R.string.history_title),
    OUTLOOK("outlook", R.drawable.rounded_insights_24, R.string.outlook_title),
    ;

    val cardKey = "${key}_card"
    val graphKey = "${key}_graph"
    val legendKey = "${key}_legend"

    fun todayIndex(days: List<HistoryDay>): Int = if (this == HISTORY) days.lastIndex.coerceAtLeast(0) else 0

    suspend fun load(context: Context): List<HistoryDay>? = when (this) {
        HISTORY -> ExtraRepository.recentVsNormal(context)
        OUTLOOK -> ExtraRepository.outlook(context)
    }
}

internal class DayTrendState(val trend: DayTrend) {
    var fullscreen by mutableStateOf(false)
    var data by mutableStateOf<Pair<List<HistoryDay>, Double?>?>(null)
    var transition by mutableStateOf<Transition<Boolean>?>(null)
}
