package com.taigashinohara.worldnews.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.view.View
import androidx.core.content.res.ResourcesCompat
import com.taigashinohara.worldnews.R
import java.time.LocalDate

/** Row-major order of the four panels in the approved artwork. */
internal enum class Rooftop(val city: String) {
    TOKYO("東京"), HONG_KONG("香港"), PARIS("パリ"), NEW_YORK("ニューヨーク");

    companion object {
        fun on(date: LocalDate): Rooftop =
            entries[Math.floorMod(date.toEpochDay(), entries.size.toLong()).toInt()]
    }
}

/** Draw one panel at its original aspect ratio, excluding the seam and outer border. */
internal class RooftopView(context: Context) : View(context) {
    private val atlas = (ResourcesCompat.getDrawable(resources, R.drawable.rooftops, context.theme) as BitmapDrawable).bitmap
    private val source = Rect()
    private val target = Rect()

    init {
        tag = "rooftop"
        show(Rooftop.on(LocalDate.now()))
    }

    fun show(scene: Rooftop) {
        val w = atlas.width / 2
        val h = atlas.height / 2
        val x = scene.ordinal % 2 * w
        val y = scene.ordinal / 2 * h
        source.set(x + 2, y + 2, x + w - 2, y + h - 2)
        contentDescription = "ヘッドホンをつけた猫が屋上から眺める${scene.city}の夜景"
        invalidate()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE) show(Rooftop.on(LocalDate.now()))
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val maxHeight = Ui.dp(context, minOf(300, resources.configuration.screenHeightDp / 3))
        val height = minOf(width * source.height() / source.width(), maxHeight)
        setMeasuredDimension(width, resolveSize(height, heightMeasureSpec))
        val artWidth = measuredHeight * source.width() / source.height()
        val left = (width - artWidth) / 2
        target.set(left, 0, left + artWidth, measuredHeight)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawBitmap(atlas, source, target, null)
    }
}
