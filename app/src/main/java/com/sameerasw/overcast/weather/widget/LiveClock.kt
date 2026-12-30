@file:Suppress("RestrictedApi", "RestrictedApiAndroidX")

package com.sameerasw.overcast.weather.widget

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.util.Log
import androidx.compose.remote.creation.CreationDisplayInfo
import androidx.compose.remote.creation.Rc
import androidx.compose.remote.creation.RemoteComposeWriterAndroid
import androidx.compose.remote.creation.modifiers.RecordingModifier
import androidx.compose.remote.creation.profile.Profile
import androidx.compose.remote.creation.profile.RcPlatformProfiles
import androidx.compose.remote.creation.profile.RemoteComposeWriterFactory
import androidx.core.graphics.createBitmap
import java.util.Collections
import java.util.WeakHashMap

private const val TAG = "LiveClock"
private const val MINUTES = 60f

internal class ClockSpec(val face: ClockFace, val is24Hour: Boolean, val widthPx: Float)

// Glance has no clock for snap scrolling. A placeholder image stands in for it, and the writer Glance uses
// draws digits there that follow the launcher's own time, so nothing has to wake up each minute.
// The same writer keeps every snapping widget's pictures within the system's limit.
internal object LiveClock {
    private val specs = Collections.synchronizedMap(WeakHashMap<Bitmap, ClockSpec>())

    val isReady: Boolean by lazy { Build.VERSION.SDK_INT >= 37 && install() }

    fun placeholder(spec: ClockSpec): Bitmap = createBitmap(1, 1).also { specs[it] = spec }

    fun spec(image: Any?): ClockSpec? = (image as? Bitmap)?.let { specs[it] }

    private fun install(): Boolean = runCatching {
        val factory = Profile::class.java.declaredFields.first { it.type == RemoteComposeWriterFactory::class.java }
        factory.isAccessible = true
        factory.set(RcPlatformProfiles.WIDGETS_V7, RemoteComposeWriterFactory { info, profile, _ -> WidgetWriter(info, profile) })
    }.onFailure { Log.w(TAG, "No live clock in this version", it) }.isSuccess
}

private class WidgetWriter(info: CreationDisplayInfo, profile: Profile) : RemoteComposeWriterAndroid(info, null, profile) {
    private val clocks = HashMap<Int, ClockSpec>()
    private val pictures = FittedPictures()

    override fun addBitmap(image: Any): Int {
        val spec = LiveClock.spec(image) ?: return super.addBitmap(if (image is Bitmap) pictures.of(image) else image)
        val id = super.addBitmap(image)
        super.addBitmap(pictures.of(spec.face.strip))
        super.addBitmap(pictures.of(spec.face.colon))
        clocks[id] = spec
        return id
    }

    override fun image(modifier: RecordingModifier, imageId: Int, scaleType: Int, alpha: Float) {
        val spec = clocks[imageId]
        if (spec == null) {
            super.image(modifier, imageId, scaleType, alpha)
            return
        }
        startCanvas(modifier)
        drawClock(spec)
        endCanvas()
    }

    private fun drawClock(spec: ClockSpec) {
        val face = spec.face
        val minutes = Rc.Time.TIME_IN_MIN
        val hour = if (spec.is24Hour) {
            floatExpression(minutes, MINUTES, Rc.FloatExpression.DIV, Rc.FloatExpression.FLOOR)
        } else {
            floatExpression(
                minutes, MINUTES, Rc.FloatExpression.DIV, Rc.FloatExpression.FLOOR,
                11f, Rc.FloatExpression.ADD, 12f, Rc.FloatExpression.MOD, 1f, Rc.FloatExpression.ADD,
            )
        }
        val tens = floatExpression(hour, 10f, Rc.FloatExpression.DIV, Rc.FloatExpression.FLOOR)
        val leading = if (spec.is24Hour) 1f else tens
        val start = floatExpression(
            spec.widthPx - face.cell * 3 - face.colonWidth, leading, face.cell, Rc.FloatExpression.MUL,
            Rc.FloatExpression.SUB, 2f, Rc.FloatExpression.DIV,
        )
        val second = floatExpression(start, leading, face.cell, Rc.FloatExpression.MUL, Rc.FloatExpression.ADD)
        rcPaint.setColor(Color.WHITE).setAlpha(1f).commit()
        // A 12 hour clock has no leading zero, so 0 turns into -1, which is off the strip.
        digit(face, start, if (spec.is24Hour) tens else floatExpression(tens, 2f, Rc.FloatExpression.MUL, 1f, Rc.FloatExpression.SUB))
        digit(face, second, floatExpression(hour, 10f, Rc.FloatExpression.MOD))
        save()
        translate(floatExpression(second, face.cell, Rc.FloatExpression.ADD), 0f)
        drawBitmap(pictures.of(face.colon), 0f, 0f, face.colonWidth, face.row, "")
        restore()
        digit(
            face,
            floatExpression(second, face.cell + face.colonWidth, Rc.FloatExpression.ADD),
            floatExpression(minutes, MINUTES, Rc.FloatExpression.MOD, 10f, Rc.FloatExpression.DIV, Rc.FloatExpression.FLOOR),
        )
        digit(
            face,
            floatExpression(second, face.cell * 2 + face.colonWidth, Rc.FloatExpression.ADD),
            floatExpression(minutes, 10f, Rc.FloatExpression.MOD),
        )
    }

    private fun digit(face: ClockFace, x: Float, value: Float) {
        save()
        translate(x, 0f)
        clipRect(0f, 0f, face.cell, face.row)
        translate(0f, floatExpression(value, -face.row, Rc.FloatExpression.MUL))
        drawBitmap(pictures.of(face.strip), 0f, 0f, face.cell, face.row * 10, "")
        restore()
    }
}
