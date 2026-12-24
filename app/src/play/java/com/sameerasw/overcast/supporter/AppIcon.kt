package com.sameerasw.overcast.supporter

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.sameerasw.overcast.R

enum class AppIcon(
    private val alias: String,
    @param:StringRes val label: Int,
    @param:DrawableRes val background: Int,
    @param:DrawableRes val foreground: Int,
) {
    DEFAULT("ui.activities.WeatherActivity", R.string.app_icon_default, R.drawable.ic_launcher_background, R.drawable.ic_launcher_foreground),
    CLOUD("icon.Cloud", R.string.app_icon_cloud, R.drawable.ic_launcher_background, R.drawable.ic_launcher_cloud_foreground),
    DUSK("icon.Dusk", R.string.app_icon_dusk, R.drawable.ic_launcher_dusk_background, R.drawable.ic_launcher_dusk_foreground),
    MIDNIGHT("icon.Midnight", R.string.app_icon_midnight, R.drawable.ic_launcher_midnight_background, R.drawable.ic_launcher_midnight_foreground),
    AURORA("icon.Aurora", R.string.app_icon_aurora, R.drawable.ic_launcher_aurora_background, R.drawable.ic_launcher_aurora_foreground),
    MONO("icon.Mono", R.string.app_icon_mono, R.drawable.ic_launcher_mono_background, R.drawable.ic_launcher_mono_foreground),
    ;

    private fun component(context: Context) = ComponentName(context.packageName, "com.sameerasw.overcast.$alias")

    fun apply(context: Context) {
        if (current(context) == this) return
        setEnabled(context, true)
        entries.filter { it != this }.forEach { it.setEnabled(context, false) }
    }

    private fun setEnabled(context: Context, enabled: Boolean) {
        val state = when {
            enabled == (this == DEFAULT) -> PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            enabled -> PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            else -> PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }
        context.packageManager.setComponentEnabledSetting(component(context), state, PackageManager.DONT_KILL_APP)
    }

    companion object {
        fun current(context: Context): AppIcon = entries.firstOrNull {
            context.packageManager.getComponentEnabledSetting(it.component(context)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } ?: DEFAULT
    }
}
