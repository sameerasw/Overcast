package com.sameerasw.overcast.utils

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.net.toUri
import com.sameerasw.overcast.BuildConfig

object InlineInstall {
    private const val PLAY_PACKAGE = "com.android.vending"

    fun launch(context: Context, packageName: String): Boolean {
        if (!BuildConfig.PLAY_BUILD || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        val uri = Uri.Builder()
            .scheme("https")
            .authority("play.google.com")
            .path("/d")
            .appendQueryParameter("id", packageName)
            .appendQueryParameter("referrer", "utm_source=${context.packageName}")
            .build()
        val intent = Intent(Intent.ACTION_VIEW, uri)
            .setPackage(PLAY_PACKAGE)
            .putExtra("overlay", true)
            .putExtra("callerId", context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    fun openOrInstall(context: Context, packageName: String, fallbackUrl: String, onPlay: Boolean) {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
        if (launchIntent != null) {
            context.startActivity(launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        if (onPlay && launch(context, packageName)) return
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, fallbackUrl.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
        }
    }
}
