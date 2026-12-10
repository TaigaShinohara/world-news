package com.taigashinohara.worldnews

import com.taigashinohara.worldnews.ui.PixelArts
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Grid hygiene for the code-drawn pixel assets (DESIGN_PIXEL_v1):
 * a ragged row or an unmapped char would silently drop pixels, so the
 * catalogue is pinned here instead of only in the goldens.
 * Robolectric runner because the palette lives in android.graphics.Color
 * (not mocked in plain unit tests).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PixelArtTest {

    @Test
    fun allGridsAreRectangular() {
        PixelArts.ALL.forEach { art ->
            val width = art.rows.first().length
            assertTrue("${art.name} has rows", art.rows.isNotEmpty())
            assertTrue(
                "${art.name} rows all $width wide",
                art.rows.all { it.length == width },
            )
        }
    }

    @Test
    fun allCharsHaveColors() {
        PixelArts.ALL.forEach { art ->
            val used = art.rows.joinToString("").toSet() - '.'
            // v0.10 shade rule: a lowercase char is covered when its
            // uppercase base is mapped (PixelView draws it at reduced
            // alpha); 'k' is covered by the 'K' ink entry.
            val uncovered = used.filter { ch ->
                if (ch.isLowerCase()) {
                    ch.uppercaseChar() !in art.colors.keys
                } else {
                    ch !in art.colors.keys
                }
            }
            assertTrue("${art.name} chars $uncovered all mapped", uncovered.isEmpty())
        }
    }

    @Test
    fun worldMapMarksJapanInPink() {
        val used = PixelArts.WORLD_MAP.rows.joinToString("").toSet()
        assertTrue("map has pink (Japan)", 'P' in used)
        assertTrue("map has cyan continents", 'C' in used)
        // v0.10 (H polish): the map was redrawn at 80x30 (was 40x15).
        assertTrue("map is 80 wide", PixelArts.WORLD_MAP.cols == 80)
        assertTrue("map is 30 high", PixelArts.WORLD_MAP.height == 30)
    }

    @Test
    fun fineGridsAndShadingAreInPlace() {
        // v0.10: every asset was redrawn on a finer grid than the
        // v0.7 originals (which topped out at 16 cols / 17 rows).
        PixelArts.ALL.forEach { art ->
            assertTrue("${art.name} cols >= 18", art.cols >= 18)
            assertTrue("${art.name} rows >= 16", art.height >= 16)
        }
        // The map carries the explicit mid-tones (light rim + dark edge
        // for both the cyan continents and pink Japan).
        val mapChars = PixelArts.WORLD_MAP.rows.joinToString("").toSet()
        assertTrue("map shades present", mapChars.containsAll(setOf('L', 'D', 'Q', 'R')))
        // At least half the catalogue uses the lowercase alpha shade.
        val shaded = PixelArts.ALL.count { art ->
            art.rows.joinToString("").any { it.isLowerCase() }
        }
        assertTrue("lowercase shading used widely ($shaded)", shaded >= 7)
    }

    @Test
    fun catalogueCoversThePromisedAssets() {
        val names = PixelArts.ALL.map { it.name }.toSet()
        assertTrue(
            names.containsAll(
                setOf(
                    "world_map", "globe", "bookmark", "refresh", "rocket",
                    "star", "flag", "telescope", "satellite", "translate",
                    "open_arrow", "floppy", "check", "close",
                ),
            ),
        )
    }
}
