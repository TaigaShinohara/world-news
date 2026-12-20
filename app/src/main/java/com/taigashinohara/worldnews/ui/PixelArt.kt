package com.taigashinohara.worldnews.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.view.View

/**
 * Pixel art by code (design/DESIGN_PIXEL_v1.md): every asset is a grid
 * of characters — one char per pixel — drawn as plain rectangles with
 * no anti-aliasing, so edges stay crisp and colours match the design-F
 * palette exactly. No generated images: they would drift in palette
 * and pixel size, and would bloat the APK.
 *
 * '.' is transparent. 'K' is the caller's ink (single-colour icons
 * whose colour changes with state, e.g. the tab bar). Every other char
 * resolves through the asset's own colour map.
 *
 * v0.10 polish (board v3, direction H — fine and precise): every grid
 * was redrawn at roughly double resolution with 2–3 tone shading.
 * Two shading mechanisms, both documented in DESIGN_PIXEL_v1:
 * - Mid-tones: each neon colour gains a light and a dark variant,
 *   derived by blending the palette colour 45% toward white / toward
 *   BG. They are brightness variants of existing colours, not new hues.
 * - Lowercase letters: the uppercase letter's colour at reduced alpha
 *   (a shade of the same hue). Because the shade follows the resolved
 *   colour, it also follows [PixelView.recolor] and the 'K' ink, so
 *   state-coloured icons (tabs, the star) shade consistently.
 */
class PixelArt(
    val name: String,
    val rows: List<String>,
    val colors: Map<Char, Int>,
) {
    val cols: Int = rows.first().length
    val height: Int = rows.size

    init {
        require(rows.all { it.length == cols }) { "$name: ragged grid" }
    }
}

object PixelArts {
    private val INK = Ui.INK
    private val MUTED = Ui.MUTED
    private val PINK = Ui.PINK
    private val CYAN = Ui.CYAN
    private val PURPLE = Ui.PURPLE

    // Mid-tones (v0.10): palette colours blended 45% toward white
    // (light) or toward BG #0A0A26 (dark). Brightness variants only.
    private val CYAN_LIGHT = Color.rgb(144, 232, 250) // #90E8FA
    private val CYAN_DARK = Color.rgb(34, 122, 152) // #227A98
    private val PINK_LIGHT = Color.rgb(255, 140, 202) // #FF8CCA
    private val PINK_DARK = Color.rgb(145, 30, 104) // #911E68
    private val PURPLE_DARK = Color.rgb(72, 30, 153) // #481E99

    /**
     * World map for the header: cyan continents with a light top rim
     * and a dark bottom edge, Japan in pink. 80x30 (v0.10: redrawn
     * from 40x15 — the archipelago now reads as an arc of its own).
     */
    val WORLD_MAP = PixelArt(
        "world_map",
        listOf(
            "..............*...................*.......................*.....................",
            "...LLLLLL...............*.............................LLLLLL.....LLLLLLLLLLLL...",
            "....DCCCCLLLLLL..LLL...........LLLLL......LLLLLLLLLLLLCCCCCCLLLLLCCCCCCCCCCCCLL.",
            ".....DCCCCCCCCCL..DDLL..........DCCDL....LCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCC.",
            "......DDCCCCCCCCLL..CCLL.........DD....LL.CCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCD.",
            "........DCCCCCCCCCLLCCCCLL.............CC.CCCCCCDDDCCCCCCCCCCCCCCCCCCCCCCCCCDD..",
            ".........DCCCCCCCCCCCCCCCCL..........LLCCLCCCCCD...DDCCCCCCCCCCCCCCCCCCQQDDD....",
            "..........DCCCCCCCCCCCCCCCCL.........DCCCCCDCCD......CCCCCCCCCCCCCCCCCPP........",
            "...........DCCCCCCCCCCCCCCD...........CCCCC.CC.LLLLLLCCCCCCCCCCCCCCCCPP.........",
            "............DCCCCCCCCDDDCD...........LCCCCCLCCLCCC..CCCCDCCCCDCCCCCCP...........",
            ".............DDCCCCCD...D...........LCCCCCCCCCCCCCLLDCCC.CCCD.CCCCCR............",
            "...............DDDDD................DCCCCCCCCCCCCCCC.DCC.CDD.LCCCCCC............",
            "....................LLLLLLLLLL.......CCCCCCCCCCCCCCD..DCLD....CDDDCCL...........",
            ".......................DCCCCCCL......DCCCCCCCCCCCCC....DD.LLLLD...DCCLL.........",
            "........................CCCCCCCL......CCCCCCCCCCCCD........DDD.LLL.DCCD.........",
            "........................DCCCCCCC......DCCCCCCCCCCC............LDDDL.CC.LLL......",
            ".........................CCCCCCD.......CCCCCCCCCCD..................CCLCD.......",
            ".........................CCCCCC........CCCCCCCCCC.................LLDDDD........",
            ".........................DCCCCC........DCCCCCCCCD...............................",
            "..........................CCCCD.........CCCCCCCC................................",
            "..........................CCCC..........CCCCCCCD.................LLLLLLLLL......",
            "..........................CCCD..........DCCCCCC..LL.............LCCCCCCCCCL.....",
            "..........................CCC............CCCCCD..DD.............DCCCCCCCCCD.....",
            "..........................DCC............CCCCD...................DCCCCCCCD......",
            "...........................CC............DDDD.....L...............DCCCCCD.......",
            "...........................CD......................................DDDDC....LLL.",
            "...........................D...........................................DL...CD..",
            "..........*..................................*.............................LD...",
            "......................*.......................................*.................",
            "....~........~........~........~........~........~........~........~........~...",
        ),
        mapOf(
            'C' to CYAN, 'L' to CYAN_LIGHT, 'D' to CYAN_DARK,
            'P' to PINK, 'Q' to PINK_LIGHT, 'R' to PINK_DARK,
            '*' to INK, '~' to MUTED,
        ),
    )

    /** Single-colour globe (tab icon). 24x24, ink = 'K', shade = 'k'. */
    val GLOBE = PixelArt(
        "globe",
        listOf(
            "........KKKKKKKK........",
            "......KKKK.K..KKKK......",
            "....KKK.K..K...k.KKK....",
            "...KKK.K...K....k.KKK...",
            "..KK...K...K....k...KK..",
            "..KK...K...K....k...KK..",
            ".KKKKKKKKKKKKkkkkkkkkKK.",
            ".K....K....K.....k....K.",
            "KK....K....K.....k....KK",
            "KK....K....K.....k....KK",
            "K.....K....K.....k.....K",
            "K.....K....K.....k.....K",
            "K.....K....K.....k.....K",
            "K.....K....K.....k.....K",
            "KK....K....K.....k....KK",
            "KK....K....K.....k....KK",
            ".K....K....K.....k....K.",
            ".KKKKKKKKKKKKkkkkkkkkKK.",
            "..KK...K...K....k...KK..",
            "..KK...K...K....k...KK..",
            "...KKK.K...K....k.KKK...",
            "....KKK.K..K...k.KKK....",
            "......KKKK.K..KKKK......",
            "........KKKKKKKK........",
        ),
        mapOf('K' to INK),
    )

    /** Single-colour bookmark (tab icon). 20x22, ink = 'K', shade = 'k'. */
    val BOOKMARK = PixelArt(
        "bookmark",
        listOf(
            ".KKKKKKKKKKKKKKKKKK.",
            ".K...............kK.",
            ".K...............kK.",
            ".K...............kK.",
            ".K...............kK.",
            ".K...............kK.",
            ".K...............kK.",
            ".K...............kK.",
            ".K...............kK.",
            ".K...............kK.",
            ".K...............kK.",
            ".K...............kK.",
            ".K...............kK.",
            ".K...............kK.",
            ".K...............kK.",
            ".K.......KK......kK.",
            ".K......K..K.....kK.",
            ".K.....K....K....kK.",
            ".K....K......K...kK.",
            ".K...K........K..kK.",
            ".K..K..........K.kK.",
            ".KKK............KKK.",
        ),
        mapOf('K' to INK),
    )

    /** Single-colour circular-arrow refresh. 24x24, ink = 'K', shade = 'k'. */
    val REFRESH = PixelArt(
        "refresh",
        listOf(
            "........................",
            "...........KK.....K.....",
            ".......KKKKKKK....K.....",
            "......KKKKKKK....KK.....",
            ".....KKKK.......KKKK....",
            "....KKK........KKKKK....",
            "...KKK........KKKKKKK...",
            "..KKK..............KKK..",
            "..KKK..............KKK..",
            "..KK................KK..",
            "..KK................KK..",
            ".KKK................KKK.",
            ".KKK................KKK.",
            "..Kk................KK..",
            "..kk................KK..",
            "..kkk..............KKK..",
            "..kkk..............KKK..",
            "...kkk............KKK...",
            "....kkk..........KKK....",
            ".....kkkk......KKKK.....",
            "......kkkkkkkKKKKK......",
            ".......kkkkkkkKKK.......",
            "...........kk...........",
            "........................",
        ),
        mapOf('K' to INK),
    )

    /** Rocket for the end mark. 24x30. */
    val ROCKET = PixelArt(
        "rocket",
        listOf(
            "...........QQ...........",
            "..........QPPQ..........",
            ".........QPPPPQ.........",
            ".........PIIIiP.........",
            ".........IIIIii.........",
            ".........IIIIii.........",
            ".........IIIIii.........",
            ".........IIIIii.........",
            ".........ILLLLi.........",
            ".........ILCCLi.........",
            ".........ILCLLi.........",
            ".........ILLLLi.........",
            ".........IIIIii.........",
            ".........IIIIii.........",
            "........PIIIIiiP........",
            ".......PPIIIIiiPR.......",
            "......PPPIIIIiiPRR......",
            "......PPPIIIIiiPRR......",
            "......PPPIIIIiiPRR......",
            ".......PPIIIIiiPR.......",
            "........RIIIIiiR........",
            "..........VVVV..........",
            "..........VPPV..........",
            "..........PPPP..........",
            "...........PP...........",
            "...........P............",
            "...........V............",
            "..........V..V..........",
            "........V......V........",
            "........................",
        ),
        mapOf(
            'I' to INK, 'P' to PINK, 'Q' to PINK_LIGHT, 'R' to PINK_DARK,
            'C' to CYAN, 'L' to CYAN_LIGHT, 'V' to PURPLE, 'U' to PURPLE_DARK,
        ),
    )

    /** Star. 18x18; 'S' defaults to pink and can be recoloured ('s' follows). */
    val STAR = PixelArt(
        "star",
        listOf(
            "........S.........",
            "........S.........",
            "........S.........",
            ".......SSS........",
            ".......SSS........",
            ".......SSS........",
            ".SSSSSSSSSSSSSSS..",
            "...SSSSSSSSSSS....",
            "....SSSSSSSSS.....",
            "......SSSSs.......",
            ".....SSSSSss......",
            ".....SSSSSss......",
            ".....SS...ss......",
            "....SS.....ss.....",
            "....S.......s.....",
            "..................",
            "..................",
            "..................",
        ),
        mapOf('S' to PINK),
    )

    /** Flag on a pole. 20x24. */
    val FLAG = PixelArt(
        "flag",
        listOf(
            "..I.................",
            "..MQQQQQQQQQQQ......",
            "..MPPPPPPPPPPPPP....",
            "..MPPPPPPPPPPPPPP...",
            "..MPPPPPPPPPPPPPPP..",
            "..MPPPPPPPPPPPPPP...",
            "..MPPPPPPPPPPPPPPP..",
            "..MPPPPPPPPPPPPP....",
            "..MRRRRRRRRRRRRR....",
            "..MRRRRRRRRR........",
            "..Mm................",
            "..Mm................",
            "..Mm................",
            "..Mm................",
            "..Mm................",
            "..Mm................",
            "..Mm................",
            "..Mm................",
            "..Mm................",
            "..Mm................",
            "..Mm................",
            "..Mm................",
            ".MMMMM..............",
            ".MMMMMm.............",
        ),
        mapOf(
            'M' to MUTED, 'P' to PINK, 'Q' to PINK_LIGHT,
            'R' to PINK_DARK, 'I' to INK,
        ),
    )

    /** Telescope for empty states. 28x21. */
    val TELESCOPE = PixelArt(
        "telescope",
        listOf(
            "........................III.",
            ".....................LLIIIII",
            "....................LLLIIIII",
            "...................LLLCIIIII",
            ".................LLLLCCCIII.",
            "................LLLCCCDDD...",
            "..............LLLLCCCDDD....",
            ".............LLLCCCDDDD.....",
            "............LLLCCCDDD.......",
            "..........LLLLCCCDDD........",
            ".........LLLCCCDDDD.........",
            "........LLLCCCDDD...........",
            ".......LLCCCDDDD............",
            "......ILCCCDDD..............",
            "......ICCCDDD...............",
            "......IIDDDD................",
            "........MMMMm...............",
            ".......MMMMMmmm.............",
            "......MMM.MM.mmm............",
            ".....MMM..MM...mmm..........",
            ".....MM....M....mm..........",
        ),
        mapOf(
            'C' to CYAN, 'L' to CYAN_LIGHT, 'D' to CYAN_DARK,
            'M' to MUTED, 'I' to INK,
        ),
    )

    /** Satellite (thumbnail placeholder). 28x16. */
    val SATELLITE = PixelArt(
        "satellite",
        listOf(
            "..............Q.............",
            "..............P.............",
            "..............P.............",
            "..............P.............",
            ".LLLLLLLL...IIIII...LLLLLLLL",
            ".CccDcccC...IIIII...CccDcccC",
            ".CccDcccC...IUVUI...CccDcccC",
            ".DDDDDDDD..IIIIIII..DDDDDDDD",
            ".CccDcccC...IUVUI...CccDcccC",
            ".CccDcccC...IIIII...CccDcccC",
            ".CccDcccC...iiiii...CccDcccC",
            ".DDDDDDDD....RRR....DDDDDDDD",
            "..............P.............",
            ".............P.P............",
            "............................",
            "............................",
        ),
        mapOf(
            'C' to CYAN, 'D' to CYAN_DARK, 'L' to CYAN_LIGHT, 'I' to INK,
            'V' to PURPLE, 'U' to PURPLE_DARK, 'P' to PINK, 'Q' to PINK_LIGHT,
            'R' to PINK_DARK,
        ),
    )

    /** Two speech bubbles = translation. 28x18. */
    val TRANSLATE = PixelArt(
        "translate",
        listOf(
            "............PPPPPPPPPPPPP...",
            "...........P.............P..",
            "...........P..p..p..p....P..",
            "...........P.............P..",
            "...........P.............P..",
            "...........P.............P..",
            "..CCCCCCCCCCCCCCC........P..",
            ".C...............C.......P..",
            ".C.LLLL.LLLL.....C.......P..",
            ".C.LLLLLLLL......C.......P..",
            ".C...............C.PPPPPRR..",
            ".C...............C...P......",
            ".C...............C..P.......",
            ".C...............C..........",
            ".C...............C..........",
            "..DDDDDDDDDDDDDDD...........",
            "....CC......................",
            "...CC.......................",
        ),
        mapOf(
            'C' to CYAN, 'L' to CYAN_LIGHT, 'D' to CYAN_DARK,
            'P' to PINK, 'R' to PINK_DARK,
        ),
    )

    /** Box with a north-east arrow = open the original. 20x20. */
    val OPEN_ARROW = PixelArt(
        "open_arrow",
        listOf(
            "....................",
            "....................",
            "..............PPPPP.",
            "..............PQQQP.",
            "..............PPQQP.",
            ".............PPPQP..",
            "..CCCCCCC...PPPP....",
            "..C........PP.P.....",
            "..C.......PP........",
            "..C......PP.........",
            "..C....PP....C......",
            "..C...PP.....C......",
            "..C..PP......C......",
            "..C..........D......",
            "..C..........D......",
            "..C..........D......",
            "..C..........D......",
            "..CCCCCCCCCCCD......",
            "....................",
            "....................",
        ),
        mapOf(
            'P' to PINK, 'Q' to PINK_LIGHT, 'C' to CYAN, 'D' to CYAN_DARK,
        ),
    )

    /** Floppy disk = save. 24x24. */
    val FLOPPY = PixelArt(
        "floppy",
        listOf(
            "........................",
            "........................",
            "....IIIIIIIIIIIIIIII....",
            "...IiiCCCCCCCCCCCCiiI...",
            "...IiiCCCCDDLLDDCCiiI...",
            "...IiiCCCCDDLLDDCCiiI...",
            "...IiiCCCCDDDDDDCCiiI...",
            "...IiiCCCCCCCCCCCCiiI...",
            "...IiiDDDDDDDDDDDDiiI...",
            "...IiiiiiiiiiiiiiiiiI...",
            "...IiiiiiiiiiiiiiiiiI...",
            "...IiiIIIIIIIIIIIIiiI...",
            "...IiiIPPPPPPPPPPIiiI...",
            "...IiiIPRRRRRRRRPIiiI...",
            "...IiiIIIIIIIIIIIIiiI...",
            "...IiiIUUUUUUIIIIIiiI...",
            "...IiiIIIIIIIIIIIIiiI...",
            "...IiiIUUUUIIIIIIIiiI...",
            "...IiiIIIIIIIIIIIIiiI...",
            "...IiiiiiiiiiiiiiiiiI...",
            "...IiiiiiiiiiiiiiiiiI...",
            "....IIIIIIIIIIIIIIII....",
            "........................",
            "........................",
        ),
        mapOf(
            'I' to INK, 'C' to CYAN, 'D' to CYAN_DARK, 'L' to CYAN_LIGHT,
            'P' to PINK, 'R' to PINK_DARK, 'U' to PURPLE_DARK,
        ),
    )

    /** Check mark. 20x16. */
    val CHECK = PixelArt(
        "check",
        listOf(
            "....................",
            "....................",
            ".................LLL",
            "................LLLL",
            "...............DLLLL",
            "..............DDLLL.",
            ".............DDDLL..",
            ".CCC........DDDDL...",
            ".CCCC.....CCDDDD....",
            ".CCCCC...CCCDD......",
            "..CCCCC.CCCCD.......",
            "...CCCCCCCCC........",
            "....CCCCCCC.........",
            ".....CCCCC..........",
            "......CCC...........",
            "....................",
        ),
        mapOf('C' to CYAN, 'L' to CYAN_LIGHT, 'D' to CYAN_DARK),
    )

    /** X mark = undo / close. 20x20. */
    val CLOSE = PixelArt(
        "close",
        listOf(
            "MMM..............MMM",
            "MMMM............MMMM",
            "MMMMM..........MMMMM",
            ".MMMMM........MMMMM.",
            "..MMMMM......MMMMM..",
            "...MMMMM....MMMMM...",
            "....MMMMM..MMMMM....",
            ".....MMMMMMMMMM.....",
            "......MMMMMMMM......",
            ".......MMMMMM.......",
            ".......MMMMMM.......",
            "......MMMMMMMM......",
            ".....mmmmmmmmmm.....",
            "....mmmmm..mmmmm....",
            "...mmmmm....mmmmm...",
            "..mmmmm......mmmmm..",
            ".mmmmm........mmmmm.",
            "mmmmm..........mmmmm",
            "mmmm............mmmm",
            "mmm..............mmm",
        ),
        mapOf('M' to MUTED),
    )

    val CAT = PixelArt(
        "cat",
        listOf(
            ".......VVV......VVV.",
            ".......VNVVVVVVVVNV.",
            ".......VMMMMMMMMMMV.",
            "......MMNNNNNNNNNNMM",
            "......MNNNNNNNNNNNNM",
            "......MNNNNNNNNNNNNM",
            "......MMNNNNNNNNNNMM",
            "........VPPPPPPPPV..",
            ".VVVV...VNNNNNNNNV..",
            ".VNNV..VNNNNNNNNNNV.",
            ".VNVV..VNNNNNNNNNNV.",
            ".VNV...VNNNNNNNNNNV.",
            ".VNVVVVVNNNNNNNNNNV.",
            ".VVNNNNNNNNNNNNNNNV.",
            "..VVVVVVVVVVVVVVVVV.",
            "....................",
        ),
        mapOf('V' to PURPLE, 'N' to Ui.BG, 'M' to CYAN, 'P' to PINK),
    )

    val ALL: List<PixelArt> = listOf(
        CAT, WORLD_MAP, GLOBE, BOOKMARK, REFRESH, ROCKET, STAR, FLAG,
        TELESCOPE, SATELLITE, TRANSLATE, OPEN_ARROW, FLOPPY, CHECK, CLOSE,
    )
}

/**
 * Draws one [PixelArt]. Pixels are solid squares (no anti-aliasing),
 * scaled to the largest square cell that fits and centred.
 * [inkColor] recolours the 'K' pixels; [recolor] overrides any char.
 * A lowercase char draws its uppercase char's resolved colour at
 * [SHADE_ALPHA] — the v0.10 shade rule (see the file header).
 */
class PixelView(
    context: Context,
    val art: PixelArt,
    inkColor: Int = Ui.INK,
) : View(context) {
    var inkColor: Int = inkColor
        set(value) {
            field = value
            invalidate()
        }

    var recolor: Map<Char, Int> = emptyMap()
        set(value) {
            field = value
            invalidate()
        }

    private val paint = Paint().apply {
        style = Paint.Style.FILL
        isAntiAlias = false
    }

    private fun resolveColor(ch: Char): Int? {
        if (ch == 'K') return inkColor
        if (ch.isLowerCase()) {
            val base = resolveColor(ch.uppercaseChar()) ?: return null
            return Color.argb(
                SHADE_ALPHA, Color.red(base), Color.green(base), Color.blue(base),
            )
        }
        return recolor[ch] ?: art.colors[ch]
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return
        // Float division (v0.10): the fine grids can outnumber the box's
        // pixels (e.g. an 18x18 star in an 11dp box) — integer division
        // would round the cell to 0 and draw nothing at all.
        val cell = minOf(width.toFloat() / art.cols, height.toFloat() / art.height)
        if (cell <= 0f) return
        val ox = (width - cell * art.cols) / 2f
        val oy = (height - cell * art.height) / 2f
        art.rows.forEachIndexed { y, row ->
            row.forEachIndexed { x, ch ->
                if (ch == '.') return@forEachIndexed
                val color = resolveColor(ch) ?: return@forEachIndexed
                paint.color = color
                val left = ox + x * cell
                val top = oy + y * cell
                // +0.5 overlap so adjacent pixels never show hairline gaps.
                canvas.drawRect(left, top, left + cell + 0.5f, top + cell + 0.5f, paint)
            }
        }
    }

    companion object {
        /** Alpha for lowercase shade pixels (55% of the base colour). */
        const val SHADE_ALPHA = 140
    }
}

/**
 * The pixel counterpart of the old rounded box: a filled rect whose
 * corners step in like stairs, with an optional stroke following the
 * same stepped path. Used for badges, chips, buttons, banners and
 * the tab pill so every frame in the app speaks pixel.
 * v0.10: three finer stairs instead of two (the caller passes a
 * smaller step, so the total corner inset is unchanged).
 */
class PixelFrameDrawable(
    private val stepPx: Float,
    fill: Int,
    stroke: Int?,
    private val strokeWidthPx: Float,
) : Drawable() {
    private val fillPaint = Paint().apply {
        style = Paint.Style.FILL
        isAntiAlias = false
        color = fill
    }
    private val strokePaint = stroke?.let { color ->
        Paint().apply {
            style = Paint.Style.STROKE
            isAntiAlias = false
            this.color = color
            strokeWidth = strokeWidthPx
        }
    }

    private fun steppedPath(): Path {
        val b = bounds
        val l = b.left.toFloat()
        val t = b.top.toFloat()
        val r = b.right.toFloat()
        val bo = b.bottom.toFloat()
        val s = minOf(stepPx, (r - l) / 6f, (bo - t) / 6f).coerceAtLeast(0f)
        return Path().apply {
            moveTo(l + 3 * s, t)
            lineTo(r - 3 * s, t)
            lineTo(r - 3 * s, t + s)
            lineTo(r - 2 * s, t + s)
            lineTo(r - 2 * s, t + 2 * s)
            lineTo(r - s, t + 2 * s)
            lineTo(r - s, t + 3 * s)
            lineTo(r, t + 3 * s)
            lineTo(r, bo - 3 * s)
            lineTo(r - s, bo - 3 * s)
            lineTo(r - s, bo - 2 * s)
            lineTo(r - 2 * s, bo - 2 * s)
            lineTo(r - 2 * s, bo - s)
            lineTo(r - 3 * s, bo - s)
            lineTo(r - 3 * s, bo)
            lineTo(l + 3 * s, bo)
            lineTo(l + 3 * s, bo - s)
            lineTo(l + 2 * s, bo - s)
            lineTo(l + 2 * s, bo - 2 * s)
            lineTo(l + s, bo - 2 * s)
            lineTo(l + s, bo - 3 * s)
            lineTo(l, bo - 3 * s)
            lineTo(l, t + 3 * s)
            lineTo(l + s, t + 3 * s)
            lineTo(l + s, t + 2 * s)
            lineTo(l + 2 * s, t + 2 * s)
            lineTo(l + 2 * s, t + s)
            lineTo(l + 3 * s, t + s)
            close()
        }
    }

    override fun draw(canvas: Canvas) {
        val path = steppedPath()
        canvas.drawPath(path, fillPaint)
        strokePaint?.let { canvas.drawPath(path, it) }
    }

    override fun setAlpha(alpha: Int) {
        fillPaint.alpha = alpha
        strokePaint?.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fillPaint.colorFilter = colorFilter
        strokePaint?.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/**
 * A divider made of small square dots instead of a hairline.
 * v0.10: finer dots (2dp, 4dp gap) to match the polished grids.
 */
class PixelDotsView(context: Context, color: Int = Ui.LINE) : View(context) {
    private val paint = Paint().apply {
        style = Paint.Style.FILL
        isAntiAlias = false
        this.color = color
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val density = resources.displayMetrics.density
        val dot = 2f * density
        val gap = 4f * density
        val y = (height - dot) / 2f
        var x = 0f
        while (x + dot <= width) {
            canvas.drawRect(x, y, x + dot, y + dot, paint)
            x += dot + gap
        }
    }
}
