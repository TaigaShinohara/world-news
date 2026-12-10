package com.taigashinohara.worldnews.ui

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import com.taigashinohara.worldnews.data.ThumbnailLoader
import com.taigashinohara.worldnews.data.ThumbnailUrls

/**
 * One article thumbnail (v0.8): a fixed-size slot in the pixel frame
 * (PixelFrame via [Ui.box], same as every other frame in the app) with
 * the feed-published photo center-cropped into it.
 *
 * Until a bitmap arrives — and forever when the feed ships no image
 * (Al Jazeera), the image fails, or the app is offline with nothing
 * cached — the slot quietly shows a pixel-art motif (the satellite)
 * instead. The slot's size never changes, so rows keep a stable height
 * and nothing jumps when a photo lands.
 *
 * The photo is a supplement to the headline, not a replacement: it gets
 * no text of its own, and the source stays with the article's badge
 * right next to it.
 */
class ThumbnailView(
    context: Context,
    placeholderSizeDp: Int = 40,
) : FrameLayout(context) {

    private val image = ImageView(context).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        visibility = View.GONE
    }

    private val placeholder = PixelView(context, PixelArts.SATELLITE)

    /** The URL this slot is currently bound to (stale-callback guard). */
    private var boundUrl: String? = null

    init {
        background = Ui.box(context, Ui.PANEL, Ui.LINE)
        val pad = Ui.dp(context, 2)
        setPadding(pad, pad, pad, pad)
        addView(
            image,
            LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        val size = Ui.dp(context, placeholderSizeDp)
        addView(
            placeholder,
            LayoutParams(size, size * 9 / 16, Gravity.CENTER),
        )
    }

    /**
     * Show [url]'s photo (via [loader]) or keep the placeholder.
     * [largeVariant] asks BBC's ichef CDN for the wider standard size
     * of the same image (used by the full-width sheet slot).
     */
    fun bind(
        articleId: String,
        url: String,
        loader: ThumbnailLoader?,
        allowNetwork: Boolean,
        largeVariant: Boolean = false,
    ) {
        tag = "thumb-$articleId"
        image.tag = "thumb-img-$articleId"
        placeholder.tag = "thumb-ph-$articleId"
        boundUrl = url
        image.setImageBitmap(null)
        image.visibility = View.GONE
        placeholder.visibility = View.VISIBLE
        if (url.isBlank() || loader == null) return
        val effective = if (largeVariant) ThumbnailUrls.larger(url) else url
        loader.load(effective, allowNetwork) { bitmap ->
            // The row may have been rebound while the load was in flight.
            if (boundUrl != url) return@load
            if (bitmap != null) {
                image.setImageBitmap(bitmap)
                image.visibility = View.VISIBLE
                placeholder.visibility = View.GONE
            }
        }
    }

    /** True once a real photo is on screen (tests / diagnostics). */
    val hasPhoto: Boolean get() = image.visibility == View.VISIBLE
}
