package com.sameerasw.overcast.weather.widget

import com.sameerasw.overcast.R
import com.sameerasw.overcast.weather.aqi.AqiCategory

internal fun aqiLabelRes(category: AqiCategory): Int = when (category) {
    AqiCategory.GOOD -> R.string.aqi_good
    AqiCategory.MODERATE -> R.string.aqi_category_moderate
    AqiCategory.SENSITIVE -> R.string.aqi_sensitive
    AqiCategory.UNHEALTHY -> R.string.aqi_unhealthy
    AqiCategory.VERY_UNHEALTHY -> R.string.aqi_very_unhealthy
    AqiCategory.HAZARDOUS -> R.string.aqi_hazardous
    AqiCategory.UNKNOWN -> R.string.condition_unknown
}
