package com.sameerasw.overcast.weather.island

import android.content.Context
import android.graphics.Bitmap
import androidx.core.graphics.drawable.toBitmap
import com.sameerasw.overcast.weather.icons.WeatherIconArt
import com.sameerasw.overcast.weather.icons.WeatherIconPacks

object WeatherIslandIcons {
    private const val SIZE_PX = 96

    fun bitmap(context: Context, art: WeatherIconArt): Bitmap? =
        WeatherIconPacks.drawable(context, art)?.toBitmap(SIZE_PX, SIZE_PX)
}
