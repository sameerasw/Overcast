package com.sameerasw.overcast.weather.wallpaper

import android.graphics.Canvas
import android.graphics.RenderNode
import android.os.Build
import androidx.annotation.RequiresApi

// Keeps a drawing on the GPU and only draws it again when its key changes. Older versions draw it every time.
internal class CachedLayer(name: String) {
    private val node = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Node(name) else null

    fun draw(canvas: Canvas, key: List<Any>, left: Int, top: Int, right: Int, bottom: Int, content: (Canvas) -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && node != null && canvas.isHardwareAccelerated) {
            node.draw(canvas, key, left, top, right, bottom, content)
        } else {
            val layer = canvas.saveLayer(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat(), null)
            content(canvas)
            canvas.restoreToCount(layer)
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private class Node(name: String) {
        private val node = RenderNode(name).apply { setUseCompositingLayer(true, null) }
        private var drawn: List<Any>? = null

        fun draw(canvas: Canvas, key: List<Any>, left: Int, top: Int, right: Int, bottom: Int, content: (Canvas) -> Unit) {
            val moved = node.setPosition(left, top, right, bottom)
            if (moved || key != drawn || !node.hasDisplayList()) {
                val recording = node.beginRecording()
                try {
                    recording.translate(-left.toFloat(), -top.toFloat())
                    content(recording)
                } finally {
                    node.endRecording()
                }
                drawn = key
            }
            canvas.drawRenderNode(node)
        }
    }
}
