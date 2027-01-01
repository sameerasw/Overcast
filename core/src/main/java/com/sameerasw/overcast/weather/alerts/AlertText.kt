package com.sameerasw.overcast.weather.alerts

import androidx.annotation.StringRes
import com.sameerasw.overcast.R
import com.sameerasw.overcast.weather.model.AlertSeverity

object AlertText {
    @StringRes
    fun severity(severity: AlertSeverity): Int? = when (severity) {
        AlertSeverity.MINOR -> R.string.alert_severity_minor
        AlertSeverity.MODERATE -> R.string.aqi_moderate
        AlertSeverity.SEVERE -> R.string.alert_severity_severe
        AlertSeverity.EXTREME -> R.string.uv_level_extreme
        AlertSeverity.UNKNOWN -> null
    }
}
