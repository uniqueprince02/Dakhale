package com.example.effects

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.floor

/**
 * Compact, run-length-encoded pixel-art sprite.
 * Compiled once at object initialization so drawing in Canvas.onDraw makes ZERO allocations.
 */
internal class PixelSprite(
    val widthPx: Int,
    val heightPx: Int,
    // Packed runs: [row, startCol, length, colorCharCode] repeated
    private val runs: IntArray,
    private val palette: Map<Char, Color>
) {
    fun draw(
        scope: DrawScope,
        originX: Float,
        originY: Float,
        pixelSize: Float,
        alpha: Float = 1f,
        flipX: Boolean = false,
        colorOverride: Color? = null
    ) {
        if (alpha <= 0.01f || pixelSize <= 0f) return
        val baseX = floor(originX / pixelSize) * pixelSize
        val baseY = floor(originY / pixelSize) * pixelSize
        val drawH = pixelSize + 0.35f // tiny overlap eliminates sub-pixel hairlines between rows
        var i = 0
        val n = runs.size
        while (i < n) {
            val row = runs[i]
            val startCol = runs[i + 1]
            val len = runs[i + 2]
            val ch = runs[i + 3].toChar()
            i += 4
            val baseColor = colorOverride ?: palette[ch] ?: continue
            val col = if (alpha >= 0.99f) baseColor else baseColor.copy(alpha = baseColor.alpha * alpha)
            val drawCol = if (flipX) widthPx - startCol - len else startCol
            scope.drawRect(
                color = col,
                topLeft = Offset(baseX + drawCol * pixelSize, baseY + row * pixelSize),
                size = Size(len * pixelSize + 0.35f, drawH)
            )
        }
    }

    companion object {
        fun compile(rows: List<String>, palette: Map<Char, Color>): PixelSprite {
            val h = rows.size
            val w = rows.maxOfOrNull { it.length } ?: 0
            val packed = ArrayList<Int>(h * 16)
            for (r in 0 until h) {
                val row = rows[r]
                var c = 0
                while (c < row.length) {
                    val ch = row[c]
                    if (ch == '.' || ch == ' ' || !palette.containsKey(ch)) {
                        c++
                        continue
                    }
                    var end = c + 1
                    while (end < row.length && row[end] == ch) end++
                    packed.add(r)
                    packed.add(c)
                    packed.add(end - c)
                    packed.add(ch.code)
                    c = end
                }
            }
            return PixelSprite(w, h, packed.toIntArray(), palette)
        }
    }
}

/**
 * Handcrafted pixel-art sprite library for Dakhale's Home card seasonal & festival themes.
 * All sprites use rich multi-tone shading, crisp outlines, and cozy 10–18 px proportions.
 */
internal object PixelArtSprites {

    // --- WINTER: Cute pixel ice skater (2 animation frames) ---
    private val skaterPalette = mapOf(
        'O' to Color(0xFF1A2B44), // outline / boots / dark pants
        'H' to Color(0xFF3E6BB8), // beanie hat
        'W' to Color(0xFFFFFFFF), // pom-pom / skate blade highlight
        'S' to Color(0xFFFFCBA4), // skin
        'R' to Color(0xFFEF5350), // scarf red
        'D' to Color(0xFFC62828), // scarf shadow
        'C' to Color(0xFF42A5F5), // coat
        'L' to Color(0xFF90CAF9), // coat highlight
        'I' to Color(0xFFB3E5FC)  // ice blade glint
    )

    val skaterFrameA = PixelSprite.compile(
        listOf(
            ".......W....",
            "......HHH...",
            ".....HHHHH..",
            ".....HSSSH..",
            "RRRRR.SSS...",
            ".DRRDRRRO...",
            "....OCLCO...",
            "....OCCCO...",
            "...O.OOO.O..",
            "..O...O...O.",
            ".WI...O..IW.",
            "......I....."
        ),
        skaterPalette
    )

    val skaterFrameB = PixelSprite.compile(
        listOf(
            ".......W....",
            "......HHH...",
            ".....HHHHH..",
            ".....HSSSH..",
            ".RRRR.SSS...",
            "RDRRDRRRO...",
            "....OCLCO...",
            "....OCCCO...",
            "....OOOOO...",
            "...O...O....",
            "..IW...O....",
            ".......IW..."
        ),
        skaterPalette
    )

    // --- KITE: Crisp colorful diamond kite with cross spar (multiple colorways) ---
    fun buildKite(main: Color, shade: Color, accent: Color): PixelSprite = PixelSprite.compile(
        listOf(
            "....K....",
            "...KMK...",
            "..KMLMK..",
            ".KMLLLMK.",
            "KAAKAKAAK",
            ".KMSLSMK.",
            "..KMSMK..",
            "...KMK...",
            "....K....",
            "...A.S...",
            "....A....",
            "...S.A..."
        ),
        mapOf(
            'K' to Color(0xFF263238),
            'M' to main,
            'L' to accent,
            'S' to shade,
            'A' to Color(0xFFFFFFFF)
        )
    )

    val kiteBlue = buildKite(Color(0xFF29B6F6), Color(0xFF0288D1), Color(0xFFB3E5FC))
    val kiteSaffron = buildKite(Color(0xFFFF9933), Color(0xFFE65100), Color(0xFFFFE0B2))
    val kiteGreen = buildKite(Color(0xFF2E7D32), Color(0xFF1B5E20), Color(0xFFA5D6A7))
    val kiteAmber = buildKite(Color(0xFFFFB300), Color(0xFFF57C00), Color(0xFFFFF59D))
    val kiteRose = buildKite(Color(0xFFEC407A), Color(0xFFAD1457), Color(0xFFF8BBD0))

    // --- SPRING / FESTIVAL: 2-frame pixel butterfly ---
    fun buildButterfly(outer: Color, inner: Color): Pair<PixelSprite, PixelSprite> {
        val pal = mapOf(
            'O' to Color(0xFF2B1B2E),
            'A' to outer,
            'B' to inner,
            'Y' to Color(0xFFFFEE58)
        )
        val up = PixelSprite.compile(
            listOf(
                "O..O..O..O",
                "OAAO..OAAO",
                "OABAO.OABAO",
                ".OABOOBAO.",
                "..OOYYOO..",
                "..OABBAO..",
                "...O..O..."
            ),
            pal
        )
        val down = PixelSprite.compile(
            listOf(
                "...O..O...",
                "..OOYYOO..",
                ".OABOOBAO.",
                "OABAO.OABAO",
                ".OAAOOAAO.",
                "..O....O.."
            ),
            pal
        )
        return up to down
    }

    val butterflyPink = buildButterfly(Color(0xFFEC407A), Color(0xFFF8BBD0))
    val butterflyGold = buildButterfly(Color(0xFFFFA000), Color(0xFFFFE082))

    // --- MONSOON: Cute pixel paper boat ---
    val paperBoat = PixelSprite.compile(
        listOf(
            ".......W.......",
            "......WWL......",
            ".....WWLLL.....",
            "....WWLLLLL....",
            "...WWLLLLLLL...",
            ".WWWWWWWWWWWWW.",
            "OWLLLLLLLLLLLWO",
            ".OOWWWWWWWWWOO.",
            "..OOOOOOOOOOO.."
        ),
        mapOf(
            'O' to Color(0xFF37474F),
            'W' to Color(0xFFFFFFFF),
            'L' to Color(0xFFCFD8DC)
        )
    )

    // --- MONSOON: Fluffy pixel rain cloud ---
    val rainCloud = PixelSprite.compile(
        listOf(
            ".....WWWWWW.....",
            "...WWWWWWWWWW...",
            "..WWLLLLLLLLWW..",
            ".WWLLLLLLLLLLWW.",
            "WLLLLLLLLLLLLLLW",
            "LSSSSSSSSSSSSSSL",
            ".SSSSSSSSSSSSSS."
        ),
        mapOf(
            'W' to Color(0xFFFFFFFF),
            'L' to Color(0xFFCFD8DC),
            'S' to Color(0xFF90A4AE)
        )
    )

    // --- AUTUMN / BIRD FLOCK: 2-frame pixel bird ---
    private val birdPal = mapOf('B' to Color(0xFF37474F))
    val birdUp = PixelSprite.compile(
        listOf(
            "B.....B",
            ".B...B.",
            "..BBB.."
        ),
        birdPal
    )
    val birdDown = PixelSprite.compile(
        listOf(
            "..BBB..",
            ".B...B.",
            "B.....B"
        ),
        birdPal
    )

    // --- AUTUMN: Crisp pixel leaf ---
    fun buildPixelLeaf(main: Color, shade: Color): PixelSprite = PixelSprite.compile(
        listOf(
            "..M..",
            ".MLM.",
            "MLMSM",
            ".MSM.",
            "..S..",
            "..T.."
        ),
        mapOf(
            'M' to main,
            'L' to Color(0xFFFFF3E0),
            'S' to shade,
            'T' to Color(0xFF5D4037)
        )
    )

    val leafOrange = buildPixelLeaf(Color(0xFFF57C00), Color(0xFFBF360C))
    val leafGold = buildPixelLeaf(Color(0xFFFFB300), Color(0xFFE65100))

    // --- DIWALI: Detailed pixel clay diya with 2-frame flickering flame ---
    private val diyaPal = mapOf(
        'O' to Color(0xFF3E1C0E),
        'C' to Color(0xFFD84315),
        'B' to Color(0xFFFF7043),
        'G' to Color(0xFFFFB300),
        'Y' to Color(0xFFFFF176),
        'W' to Color(0xFFFFFFFF)
    )

    val diyaFrameA = PixelSprite.compile(
        listOf(
            ".....G.....",
            "....GYG....",
            "....YWG....",
            "....GYG....",
            ".OOOBGGOOO.",
            "OCBBBBBCCCO",
            ".OCCCCCCCO.",
            "..OOOOOOO.."
        ),
        diyaPal
    )

    val diyaFrameB = PixelSprite.compile(
        listOf(
            "......G....",
            ".....GYG...",
            "....GYWG...",
            "....GYG....",
            ".OOOBGGOOO.",
            "OCBBBBBCCCO",
            ".OCCCCCCCO.",
            "..OOOOOOO.."
        ),
        diyaPal
    )

    // --- DIWALI / EID / CHRISTMAS: Pixel sky lantern ---
    val skyLantern = PixelSprite.compile(
        listOf(
            ".OOOOO.",
            "OBBBBB.",
            "OBGYGBO",
            "OBYWYBO",
            "OBGYGBO",
            ".OBBBO.",
            "..O.O.."
        ),
        mapOf(
            'O' to Color(0xFF5D260A),
            'B' to Color(0xFFFF8F00),
            'G' to Color(0xFFFFCA28),
            'Y' to Color(0xFFFFF59D),
            'W' to Color(0xFFFFFFFF)
        )
    )

    // --- EID: Crisp pixel crescent moon ---
    val crescentMoon = PixelSprite.compile(
        listOf(
            "...YYYY...",
            ".YYWWWWY..",
            ".YYW..YY..",
            "YYW.......",
            "YYW.......",
            "YYW.......",
            "YYW.......",
            ".YYW..YY..",
            ".YYWWWWY..",
            "...YYYY..."
        ),
        mapOf(
            'Y' to Color(0xFFFFCA28),
            'W' to Color(0xFFFFF8E1)
        )
    )

    // --- EID / LANTERN: Hanging brass pixel fanous lantern ---
    val fanousLantern = PixelSprite.compile(
        listOf(
            "...G...",
            "...G...",
            "..GGG..",
            ".GYYYG.",
            "GGYWYGG",
            "GGYWYGG",
            ".GYYYG.",
            "..GGG..",
            "...G..."
        ),
        mapOf(
            'G' to Color(0xFFD4AF37),
            'Y' to Color(0xFFFFB300),
            'W' to Color(0xFFFFFDE7)
        )
    )

    // --- DASARA: Iconic Mysuru decorated pixel elephant (2 walking frames) ---
    private val elephantPal = mapOf(
        'O' to Color(0xFF261C19),
        'E' to Color(0xFF757575),
        'L' to Color(0xFF9E9E9E),
        'W' to Color(0xFFFFFDE7), // tusk
        'G' to Color(0xFFFFCA28), // gold howdah/trim
        'R' to Color(0xFFD32F2F)  // royal crimson cloth
    )

    val elephantFrameA = PixelSprite.compile(
        listOf(
            "...OOOOO..........",
            "..ORRRGGO...OOO...",
            ".OGGGGGGGGOOLLLO..",
            ".ORRRGGRRROEEELO..",
            "OEEEEEEEEEEEWEELO.",
            "OEELLEEEELEEEE.LO.",
            "OEEEEEEEEEEEEE.OO.",
            "OEO.OEO..OEO.OEO..",
            "OOO.OOO..OOO.OOO.."
        ),
        elephantPal
    )

    val elephantFrameB = PixelSprite.compile(
        listOf(
            "...OOOOO..........",
            "..ORRRGGO...OOO...",
            ".OGGGGGGGGOOLLLO..",
            ".ORRRGGRRROEEELO..",
            "OEEEEEEEEEEEWEELO.",
            "OEELLEEEELEEEE.LO.",
            "OEEEEEEEEEEEEE.OO.",
            ".OEO.OEO.OEO.OEO..",
            ".OOO.OOO.OOO.OOO.."
        ),
        elephantPal
    )

    // --- ONAM: Kerala snake boat (vallam) with tiny rowers & flag ---
    val snakeBoat = PixelSprite.compile(
        listOf(
            "..R.................",
            "..O...W..W..W..W...O",
            "..O..OOOOOOOOOOOO.OO",
            ".OOOOOOOOOOOOOOOOOO.",
            "OOBBBBBBBBBBBBBBBBO.",
            ".OOOOOOOOOOOOOOOOO.."
        ),
        mapOf(
            'O' to Color(0xFF4E342E),
            'B' to Color(0xFF8D6E63),
            'W' to Color(0xFFFFF8E1),
            'R' to Color(0xFFD32F2F)
        )
    )

    // --- CHILDREN'S DAY: Crisp pixel paper plane ---
    val paperPlane = PixelSprite.compile(
        listOf(
            "..WW.......",
            "..WWWW.....",
            "..WLLWWW...",
            "WWWWWWWWWW.",
            "..WLLLLW...",
            "..WW.......",
            "..W........"
        ),
        mapOf(
            'W' to Color(0xFFFFFFFF),
            'L' to Color(0xFF90CAF9)
        )
    )

    // --- TEACHERS' DAY: Crisp pixel open book ---
    val openBook = PixelSprite.compile(
        listOf(
            "OOOOOO.OOOOOO",
            "OWWWWOOWWWWWO",
            "OWGWWOOOWGWWO",
            "OWWWWOOWWWWWO",
            "OWGGWOOWGGGWO",
            "OWWWWOOWWWWWO",
            "OBBBBGGGBBBBO",
            ".OOOOOOOOOOO."
        ),
        mapOf(
            'O' to Color(0xFF283593),
            'W' to Color(0xFFFFFDE7),
            'G' to Color(0xFFFFCA28),
            'B' to Color(0xFF5C6BC0)
        )
    )

    // --- SNOWFLAKE 5x5 pixel crystal ---
    val snowflake5 = PixelSprite.compile(
        listOf(
            "W.W.W",
            ".WWW.",
            "WWCWW",
            ".WWW.",
            "W.W.W"
        ),
        mapOf(
            'W' to Color(0xFFFFFFFF),
            'C' to Color(0xFFB3E5FC)
        )
    )

    // --- 5x5 pixel flower / blossom ---
    fun buildBlossom(petal: Color, center: Color): PixelSprite = PixelSprite.compile(
        listOf(
            ".P.P.",
            "PPCPP",
            ".PPP.",
            "PPCPP",
            ".P.P."
        ),
        mapOf(
            'P' to petal,
            'C' to center
        )
    )

    val blossomPink = buildBlossom(Color(0xFFF48FB1), Color(0xFFFFEE58))
    val marigoldOrange = buildBlossom(Color(0xFFFF9800), Color(0xFFFFEB3B))
    val marigoldYellow = buildBlossom(Color(0xFFFFC107), Color(0xFFFF5722))

    // --- 5x5 pixel sparkle star ---
    fun buildPixelStar(outer: Color, core: Color): PixelSprite = PixelSprite.compile(
        listOf(
            "..O..",
            "..O..",
            "OOCOO",
            "..O..",
            "..O.."
        ),
        mapOf(
            'O' to outer,
            'C' to core
        )
    )

    val starGold = buildPixelStar(Color(0xFFFFCA28), Color(0xFFFFFFFF))
    val starIce = buildPixelStar(Color(0xFF81D4FA), Color(0xFFFFFFFF))
    val starWhite = buildPixelStar(Color(0xFFFFFFFF), Color(0xFFE3F2FD))

    // --- Pixel Rakhi medallion ---
    val rakhiMedallion = PixelSprite.compile(
        listOf(
            "..GGG..",
            ".GRRRG.",
            "GRGYGRG",
            "GRYWYRG",
            "GRGYGRG",
            ".GRRRG.",
            "..GGG.."
        ),
        mapOf(
            'G' to Color(0xFFFFCA28),
            'R' to Color(0xFFE91E63),
            'Y' to Color(0xFFFFF59D),
            'W' to Color(0xFFFFFFFF)
        )
    )
}
