package com.taigashinohara.worldnews

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.taigashinohara.worldnews.data.ThumbnailLoader

/**
 * Deterministic thumbnail fake for JVM tests (no network): every URL
 * gets the same two-tone test bitmap, except [failingUrls], which get
 * null (the UI must then keep the pixel placeholder). Callbacks fire
 * synchronously, which the loader contract allows (main thread).
 */
class FakeThumbnailLoader(
    private val failingUrls: Set<String> = emptySet(),
) : ThumbnailLoader {

    /** (url, allowNetwork) pairs, in call order. */
    val requested = mutableListOf<Pair<String, Boolean>>()

    override fun load(url: String, allowNetwork: Boolean, onDone: (Bitmap?) -> Unit) {
        requested += url to allowNetwork
        if (url in failingUrls) {
            onDone(null)
            return
        }
        val bmp = Bitmap.createBitmap(240, 135, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.rgb(53, 214, 245))
        val paint = Paint().apply { color = Color.rgb(255, 46, 158) }
        canvas.drawRect(0f, 0f, 120f, 135f, paint)
        onDone(bmp)
    }
}
