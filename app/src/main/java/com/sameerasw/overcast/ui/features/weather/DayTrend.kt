package com.sameerasw.overcast.ui.features.weather

import android.content.Context
import androidx.compose.animation.core.Transition
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sameerasw.overcast.R
import com.sameerasw.overcast.weather.extra.ExtraRepository
import com.sameerasw.overcast.weather.extra.HistoryDay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

internal enum class DayTrendView(val iconRes: Int, val labelRes: Int) {
    HISTORY(R.drawable.rounded_history_24, R.string.day_trend_history),
    UPCOMING(R.drawable.rounded_insights_24, R.string.day_trend_upcoming),
}

internal class DayTrendData(val days: List<HistoryDay>, val todayIndex: Int) {
    val views: List<DayTrendView> = buildList {
        if (todayIndex > 0) add(DayTrendView.HISTORY)
        if (todayIndex < days.lastIndex) add(DayTrendView.UPCOMING)
    }
    val totalCount: Int get() = views.sumOf(::count)

    // Today counts as upcoming, though both views draw it.
    fun count(view: DayTrendView): Int = if (view == DayTrendView.UPCOMING) days.size - todayIndex else todayIndex

    fun shown(view: DayTrendView?): List<HistoryDay> = when (view) {
        DayTrendView.UPCOMING -> days.drop(todayIndex)
        DayTrendView.HISTORY -> days.take(todayIndex + 1)
        null -> days
    }

    fun averageAnomalyC(view: DayTrendView? = null): Double? {
        return shown(view).mapNotNull { day -> day.normalHighC?.let { day.highC - it } }.takeIf { it.isNotEmpty() }?.average()
    }

    companion object {
        fun merge(history: List<HistoryDay>?, outlook: List<HistoryDay>?): DayTrendData? {
            val upcoming = outlook.orEmpty()
            val today = upcoming.firstOrNull()?.dayMillis
            val past = history.orEmpty().filter { today == null || it.dayMillis < today }
            val days = past + upcoming
            if (days.size < 2) return null
            return DayTrendData(days, if (upcoming.isEmpty()) past.lastIndex else past.size)
        }
    }
}

internal class DayTrendState {
    var fullscreen by mutableStateOf(false)
    var view by mutableStateOf(DayTrendView.UPCOMING)
    var transition by mutableStateOf<Transition<Boolean>?>(null)
    var place: String? = null
        private set
    private var history by mutableStateOf<List<HistoryDay>?>(null)
    private var outlook by mutableStateOf<List<HistoryDay>?>(null)
    val data by derivedStateOf { DayTrendData.merge(history, outlook) }

    // Returns true once both halves are in. They are swapped together so the graph never mixes two places.
    suspend fun load(context: Context, place: String?): Boolean {
        val (past, ahead) = coroutineScope {
            val past = async { attempt { ExtraRepository.recentVsNormal(context) } }
            val ahead = async { attempt { ExtraRepository.outlook(context) } }
            past.await() to ahead.await()
        }
        if (past == null && ahead == null) return false
        val moved = place != this.place
        if (past != null || moved) history = past
        if (ahead != null || moved) outlook = ahead
        this.place = place
        return past != null && ahead != null
    }

    private suspend fun attempt(load: suspend () -> List<HistoryDay>?): List<HistoryDay>? = try {
        load()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}
