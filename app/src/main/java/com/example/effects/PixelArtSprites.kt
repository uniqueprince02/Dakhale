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
        colorOverride: Color? = null,
        snapToGrid: Boolean = false
    ) {
        if (alpha <= 0.01f || pixelSize <= 0f) return
        val baseX = if (snapToGrid) floor(originX / pixelSize) * pixelSize else originX
        val baseY = if (snapToGrid) floor(originY / pixelSize) * pixelSize else originY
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

    // --- WINTER: Cozy pixel ice fisher on wooden crate (2 frames: calm & tug!) ---
    private val fisherPal = mapOf(
        'O' to Color(0xFF17263B), // dark outline / boots / pants
        'H' to Color(0xFFD32F2F), // warm knit hat
        'W' to Color(0xFFFFFFFF), // hat pom-pom / fur trim
        'S' to Color(0xFFFFCBA4), // face
        'P' to Color(0xFF1E88E5), // winter parka
        'L' to Color(0xFF90CAF9), // parka highlight
        'B' to Color(0xFF795548), // wooden crate / rod handle
        'C' to Color(0xFF4E342E)  // crate shadow
    )

    val iceFisherFrameA = PixelSprite.compile(
        listOf(
            "...W.......",
            "..HHH......",
            ".HHHHH.....",
            ".WSSSW.....",
            ".OOPLPO....",
            ".OPPPPOB...",
            "..OPO..BB..",
            ".BBBOO..BB.",
            ".BCCBO...B.",
            ".BBBB.OO...",
            "..OO..OO..."
        ),
        fisherPal
    )

    val iceFisherFrameB = PixelSprite.compile(
        listOf(
            "...W.......",
            "..HHH......",
            ".HHHHH.....",
            ".WSSSW...B.",
            ".OOPLPO.BB.",
            ".OPPPPOBB..",
            "..OPO.BB...",
            ".BBBOO.....",
            ".BCCBO.....",
            ".BBBB.OO...",
            "..OO..OO..."
        ),
        fisherPal
    )

    // --- WINTER: Cute leaping pixel fish ---
    val pixelFish = PixelSprite.compile(
        listOf(
            "..BBB..",
            "B.BLLWB",
            "BBLLWWB",
            "B.BLLBB",
            "..BBB.."
        ),
        mapOf(
            'B' to Color(0xFF0288D1),
            'L' to Color(0xFF81D4FA),
            'W' to Color(0xFFFFFFFF)
        )
    )

    // --- WINTER / CHRISTMAS: Snow-capped pixel evergreen pine tree ---
    val pineTreeSnowy = PixelSprite.compile(
        listOf(
            "....W....",
            "...WWW...",
            "...GGG...",
            "..WGGGW..",
            "..DGGGD..",
            ".WGGGGGW.",
            ".DGGDGGD.",
            "WGGGGGGGW",
            "DDDDDDDDD",
            "...TTT...",
            "...TTT..."
        ),
        mapOf(
            'W' to Color(0xFFE3F2FD),
            'G' to Color(0xFF2E7D32),
            'D' to Color(0xFF1B5E20),
            'T' to Color(0xFF5D4037)
        )
    )

    // --- CHRISTMAS: Tiny cozy snowy cottage with glowing window ---
    val cozyCabin = PixelSprite.compile(
        listOf(
            "......S..",
            "....WWWW.",
            "..WWWWWWW",
            ".WWWRRRWW",
            "WRRRRRRRW",
            ".BBBBBBB.",
            ".BYYBBDB.",
            ".BYYBBDB.",
            ".BBBBBBB."
        ),
        mapOf(
            'W' to Color(0xFFFFFFFF),
            'R' to Color(0xFFB71C1C),
            'B' to Color(0xFF6D4C41),
            'D' to Color(0xFF4E342E),
            'Y' to Color(0xFFFFE082),
            'S' to Color(0xFFCFD8DC)
        )
    )

    // --- CHRISTMAS: Crisp pixel full moon ---
    val fullMoonPixel = PixelSprite.compile(
        listOf(
            "...WWWW...",
            ".WWWWWWWW.",
            ".WWCWWCWW.",
            "WWWWWWWWWW",
            "WWWWCWWWWW",
            "WWWWWWWWWW",
            "WWCWWWWCWW",
            ".WWWWWWWW.",
            ".WWWWWWWW.",
            "...WWWW..."
        ),
        mapOf(
            'W' to Color(0xFFFFFDE7),
            'C' to Color(0xFFE6DCA8)
        )
    )

    // --- CHRISTMAS: Handcrafted pixel Santa Claus in red & gold sleigh with gifts ---
    val santaSleigh = PixelSprite.compile(
        listOf(
            ".......WWW......",
            "......RRRRW.....",
            "..BB..RWWWR.....",
            ".BGG..SSSSW.....",
            ".BGGB.WWWWW.....",
            ".RRRRRROOORRR...",
            "ORRRRRRRRRRRGR..",
            "ORRRGGRRRRRRGRR.",
            ".OGGGGGGGGGGGR..",
            "..G..G....G..G..",
            ".GGGGGGGGGGGGGG."
        ),
        mapOf(
            'O' to Color(0xFF4A0E0E), // deep outline
            'R' to Color(0xFFD32F2F), // Santa suit & sleigh body
            'G' to Color(0xFFFFCA28), // gold runners & trim
            'W' to Color(0xFFFFFFFF), // white beard & hat trim
            'S' to Color(0xFFFFCBA4), // Santa face
            'B' to Color(0xFF2E7D32)  // green gift box in sack
        )
    )

    // --- CHRISTMAS: 2-frame galloping pixel reindeer (lead Rudolph uses 'N' = glowing red nose) ---
    private val reindeerPal = mapOf(
        'A' to Color(0xFFD7CCC8), // antlers
        'B' to Color(0xFF8D6E63), // coat
        'D' to Color(0xFF5D4037), // shaded legs/belly
        'R' to Color(0xFFD32F2F), // festive collar
        'E' to Color(0xFF212121), // eye
        'N' to Color(0xFF3E2723)  // normal dark nose
    )
    private val rudolphPal = reindeerPal + ('N' to Color(0xFFFF1744))

    private val reindeerRowsA = listOf(
        ".......A.A..",
        "........A...",
        "........BBN.",
        "B..BBBBBBBE.",
        ".BBBBBBBRBB.",
        "..BBDDDBBB..",
        ".DD.....DD..",
        "D.........D."
    )
    private val reindeerRowsB = listOf(
        ".......A.A..",
        "........A...",
        "........BBN.",
        "B..BBBBBBBE.",
        ".BBBBBBBRBB.",
        "..BBDDDBBB..",
        "..D.D..D.D..",
        "...D....D..."
    )

    val reindeerFrameA = PixelSprite.compile(reindeerRowsA, reindeerPal)
    val reindeerFrameB = PixelSprite.compile(reindeerRowsB, reindeerPal)
    val rudolphFrameA = PixelSprite.compile(reindeerRowsA, rudolphPal)
    val rudolphFrameB = PixelSprite.compile(reindeerRowsB, rudolphPal)

    // --- GANESH CHATURTHI: Respectful pixel-art Lord Ganesha idol seated on lotus pedestal ---
    private val ganeshPal = mapOf(
        'O' to Color(0xFF4A1A08), // warm deep outline
        'G' to Color(0xFFFFCA28), // golden crown & ornaments
        'Y' to Color(0xFFFFF59D), // bright gold highlight
        'R' to Color(0xFFD84315), // vermilion tilak / jewel / dhoti
        'C' to Color(0xFFE91E63), // lotus crimson-pink
        'S' to Color(0xFFFFB74D), // sacred warm saffron skin
        'L' to Color(0xFFFFE0B2), // soft highlight skin
        'W' to Color(0xFFFFFFFF), // tusk & modak white
        'M' to Color(0xFFFF8F00)  // marigold / orange drape
    )

    val ganeshIdol = PixelSprite.compile(
        listOf(
            "........GGYGG........",
            ".......GRGGGRG.......",
            ".......GGGGGGG.......",
            "......OYYYYYYYO......",
            ".....OOSSSRSSSOO.....",
            "...OOMOSLLLLLSOMOO...",
            "..OSSSSSOWWWOSISSSO..".replace('I', 'S'),
            "..OSSSSOSSSSSOSSSSO..",
            "...OOOSSSLSLSSSOOO...",
            ".....OO.OSLS.OO......",
            "....O...OWSO....O....",
            "...OG..OSSSL..GGGO...",
            "..OGG.OSSSSS..GWWG...",
            "..O..OGGGGGGGO.OO....",
            "...OOMSSSSSSSMOO.....",
            "...OMSSLLSSLLSMO.....",
            "...OMSSLLLLSSSMO.....",
            "...ORRRGGGGGGRRO.....",
            "..ORRRMMRRRRMMRRRO...",
            ".OCCCCGGGGGGGGCCCCO..",
            "OCCCCOYYYYYYYYOCCCCO.",
            ".OOOOOOOOOOOOOOOOOO.."
        ),
        ganeshPal
    )

    // --- MAHA SHIVARATRI: Respectful pixel-art Lord Shiva meditative idol with Trishul & crescent ---
    private val shivaPal = mapOf(
        'O' to Color(0xFF121833), // cosmic midnight outline
        'H' to Color(0xFF283593), // dark indigo matted locks (jata)
        'B' to Color(0xFF5C6BC0), // sacred blue-indigo form
        'L' to Color(0xFF9FA8DA), // serene light indigo highlight
        'W' to Color(0xFFFFFFFF), // crescent moon & tripundra vibhuti
        'G' to Color(0xFFFFCA28), // golden trishul & ornaments
        'Y' to Color(0xFFFFF59D), // trishul glint
        'R' to Color(0xFF8D6E63), // rudraksha mala
        'T' to Color(0xFFFF8A65), // damaru / tiger drape accent
        'C' to Color(0xFF7986CB)  // lotus base
    )

    val shivaIdol = PixelSprite.compile(
        listOf(
            ".G.Y.G...............",
            ".G.G.G...OOO.........",
            "..GGG...OHWWO........",
            "...G...OHHWWHO.......",
            "...G...OHHHHHHO......",
            "..TGT...OBWWBO.......",
            "...G...OBBLLBBO......",
            "...G...OBBWWBBO......",
            "...G....OBBBBO.......",
            "...G....OGRRGO.......",
            "...G...OBBBLBBO......",
            "...G..OBBLLLLBBO.....",
            "...G..OBBLLLLBBO.....",
            "...G..OBBLRRLBBO.....",
            "...G..OTTTTTTTTO.....",
            "...G.OBBTTTTTTBBO....",
            "...G.OOBBBBBBBOO.....",
            "..OCCCCGGGGGGGGCCCCO.",
            ".OCCCCOLLLLLLLLOCCCO.",
            "..OOOOOOOOOOOOOOOOO.."
        ),
        shivaPal
    )

    // --- FULL-CARD FROZEN GLASS WINTER: Tiny 3/4-view video-style sprites ---
    fun buildMiniKid(hat: Color, coat: Color, trim: Color): PixelSprite = PixelSprite.compile(
        listOf(
            "..HHHH..",
            ".HHTTHH.",
            "..SSSS..",
            ".OCCCCO.",
            ".OCLLCO.",
            ".OCCCCO.",
            "..O..O..",
            ".OO..OO."
        ),
        mapOf(
            'O' to Color(0xFF1A2536),
            'H' to hat,
            'T' to trim,
            'S' to Color(0xFFFFD1B3),
            'C' to coat,
            'L' to Color(0xFFFFFFFF)
        )
    )

    val miniKidCreamRed = buildMiniKid(Color(0xFFF5E6C8), Color(0xFFE65100), Color(0xFFFFFFFF))
    val miniKidCreamBlue = buildMiniKid(Color(0xFFD7CCC8), Color(0xFF1E88E5), Color(0xFFFFE0B2))
    val miniKidBrownGreen = buildMiniKid(Color(0xFF6D4C41), Color(0xFF2E7D32), Color(0xFFFFF8E1))

    fun buildMiniSkaterPair(hat: Color, coat: Color, scarf: Color): Pair<PixelSprite, PixelSprite> {
        val pal = mapOf(
            'O' to Color(0xFF162133),
            'H' to hat,
            'W' to Color(0xFFFFFFFF),
            'I' to Color(0xFF90CAF9),
            'S' to Color(0xFFFFD1B3),
            'C' to coat,
            'R' to scarf
        )
        // Frame A: graceful forward-leaning glide with back leg extended in push-off arc + gleaming skate blades
        val fA = PixelSprite.compile(
            listOf(
                ".....HHW..",
                "....HHHH..",
                "....SSSH..",
                "RRRRCCCCO.",
                ".R.OCCCC..",
                "..OO..O...",
                ".O...O....",
                "WWW.IWWW.."
            ),
            pal
        )
        // Frame B: low crouched speed-glide pose with tucked knees, flowing scarf & dual parallel blades
        val fB = PixelSprite.compile(
            listOf(
                "..........",
                ".....HHW..",
                "....HHHH..",
                ".RR.SSSH..",
                "R.RRCCCCO.",
                "...OCCC...",
                "..OO..OO..",
                ".IWWW.IWW."
            ),
            pal
        )
        return fA to fB
    }

    val miniSkaterCream = buildMiniSkaterPair(Color(0xFFEFEBE9), Color(0xFF8D6E63), Color(0xFFEF5350))
    val miniSkaterBlue = buildMiniSkaterPair(Color(0xFFBBDEFB), Color(0xFF3949AB), Color(0xFFFFCA28))
    val miniSkaterBrown = buildMiniSkaterPair(Color(0xFF6D4C41), Color(0xFF37474F), Color(0xFF4DD0E1))

    fun buildMiniKite(main: Color, light: Color): PixelSprite = PixelSprite.compile(
        listOf(
            "...K...",
            "..KMK..",
            ".KMLMK.",
            "KMLLLMK",
            ".KMSMK.",
            "..KMK..",
            "...K...",
            "..L.M..",
            "...L..."
        ),
        mapOf(
            'K' to Color(0xFF263238),
            'M' to main,
            'L' to light,
            'S' to Color(0xFFFFFFFF)
        )
    )

    val miniKiteRed = buildMiniKite(Color(0xFFE53935), Color(0xFFFFCDD2))
    val miniKiteAmber = buildMiniKite(Color(0xFFFF8F00), Color(0xFFFFECB3))
    val miniKiteTeal = buildMiniKite(Color(0xFF00ACC1), Color(0xFFB2EBF2))

    // --- WINTER IGLOO: Translucent pixel ice block carried by builders ---
    val iceBlockCarry = PixelSprite.compile(
        listOf(
            "WWWWWW",
            "WLLLLW",
            "WBBBLW",
            "BBBBBB"
        ),
        mapOf(
            'W' to Color(0xFFFFFFFF),
            'L' to Color(0xFFB3E5FC),
            'B' to Color(0xFF4FC3F7)
        )
    )

    // --- CHRISTMAS: 3-stage pixel snowman (⛄) built & played around by 3 kids ---
    private val snowmanPal = mapOf(
        'O' to Color(0xFF263238), // top hat / coal eyes / buttons
        'R' to Color(0xFFD32F2F), // red scarf & hat band
        'W' to Color(0xFFFFFFFF), // snow white
        'L' to Color(0xFFE1F5FE), // cool snow shadow
        'C' to Color(0xFFFF8F00), // carrot nose
        'B' to Color(0xFF6D4C41)  // stick arms
    )

    val snowmanStage1 = PixelSprite.compile(
        listOf(
            "..........",
            "..........",
            "..........",
            "..........",
            "..........",
            "..........",
            "...WWWW...",
            "..WWLWWW..",
            "..WLLWWW..",
            "...WWWW..."
        ),
        snowmanPal
    )

    val snowmanStage2 = PixelSprite.compile(
        listOf(
            "..........",
            "..........",
            "..........",
            "...WWWW...",
            "..WWOWWW..",
            "..WLLWWW..",
            "..WWOWWW..",
            ".BWWWWWWB.",
            "..WLLWWW..",
            "...WWWW..."
        ),
        snowmanPal
    )

    val snowmanFull = PixelSprite.compile(
        listOf(
            "...OOOO...",
            "...ORRO...",
            "..OOOOOO..",
            "...WWWW...",
            "..WOWOWW..",
            "..WWCCWW..",
            "..RRRRRR..",
            ".BWOWWWB..",
            "..WLLOWW..",
            "..WLLWWW..",
            "...WWWW..."
        ),
        snowmanPal
    )

    // --- DEVELOPER BIRTHDAY (Aug 1): Pixel cake with 2-frame flickering candles ---
    private val cakePal = mapOf(
        'O' to Color(0xFF3E1F47),
        'F' to Color(0xFFFFCA28), // flame outer
        'Y' to Color(0xFFFFF59D), // flame core
        'C' to Color(0xFF42A5F5), // candle blue
        'P' to Color(0xFFF48FB1), // pink candle
        'W' to Color(0xFFFFFFFF), // frosting white
        'K' to Color(0xFFFFD180), // sponge cake
        'B' to Color(0xFF8D6E63), // chocolate layer
        'R' to Color(0xFFE91E63)  // berry frosting trim
    )

    val birthdayCakeFrameA = PixelSprite.compile(
        listOf(
            "...F...Y...F...",
            "...Y...F...Y...",
            "...C...P...C...",
            "..WWWWWWWWWWW..",
            ".WWRWWRWWRWWRW.",
            ".OKKKKKKKKKKKO.",
            ".OBBBBBBBBBBBO.",
            ".OYYYYYYYYYYYO.",
            ".OKKKKKKKKKKKO.",
            "OOOOOOOOOOOOOOO"
        ),
        cakePal
    )

    val birthdayCakeFrameB = PixelSprite.compile(
        listOf(
            "....F..Y..F....",
            "...Y...F...Y...",
            "...C...P...C...",
            "..WWWWWWWWWWW..",
            ".WWRWWRWWRWWRW.",
            ".OKKKKKKKKKKKO.",
            ".OBBBBBBBBBBBO.",
            ".OYYYYYYYYYYYO.",
            ".OKKKKKKKKKKKO.",
            "OOOOOOOOOOOOOOO"
        ),
        cakePal
    )

    // --- DEVELOPER BIRTHDAY: Floating pixel party balloons ---
    fun buildBalloon(main: Color, shine: Color): PixelSprite = PixelSprite.compile(
        listOf(
            "..MMM..",
            ".MSMMM.",
            "MSMMMMM",
            "MMMMMMM",
            ".MMMMM.",
            "..MMM..",
            "...M...",
            "...T...",
            "...T..."
        ),
        mapOf(
            'M' to main,
            'S' to shine,
            'T' to Color(0xFFFFFFFF)
        )
    )

    val balloonRed = buildBalloon(Color(0xFFEF5350), Color(0xFFFFCDD2))
    val balloonGold = buildBalloon(Color(0xFFFFCA28), Color(0xFFFFF9C4))
    val balloonCyan = buildBalloon(Color(0xFF26C6DA), Color(0xFFE0F7FA))
    val balloonPink = buildBalloon(Color(0xFFEC407A), Color(0xFFF8BBD0))

    // --- DEVELOPER BIRTHDAY: Crisp pixel developer laptop badge ---
    val codeLaptopBadge = PixelSprite.compile(
        listOf(
            ".OOOOOOOOOOO.",
            "OBBBBBBBBBBBO",
            "OBBGGBBGGGBBO",
            "OBGGBBBBGGBBO",
            "OBBGGBBGGGBBO",
            "OBBBBBBBBBBBO",
            "OOOOOOOOOOOOO",
            "OLLLLLLLLLLLO",
            ".OOOOOOOOOOO."
        ),
        mapOf(
            'O' to Color(0xFF1E293B),
            'B' to Color(0xFF0F172A),
            'G' to Color(0xFF4ADE80),
            'L' to Color(0xFF94A3B8)
        )
    )

    // --- WINTER ICE HOCKEY: 2-team miniature pixel players (2 skating frames each, holding stick) ---
    private fun buildHockeyPlayerPair(
        jersey: Color,
        jerseyLight: Color,
        helmet: Color,
        trim: Color
    ): Pair<PixelSprite, PixelSprite> {
        val pal = mapOf(
            'O' to Color(0xFF142030), // dark outline / gloves / pants
            'H' to helmet,
            'W' to Color(0xFFFFFFFF), // jersey stripe / skate blade highlight
            'S' to Color(0xFFFFD1B3), // face
            'J' to jersey,
            'L' to jerseyLight,
            'T' to trim,
            'K' to Color(0xFF8D6E63)  // wooden hockey stick
        )
        val fA = PixelSprite.compile(
            listOf(
                "...HHH.....",
                "..HHWWH....",
                "...SSSH....",
                ".OJLJJOK...",
                ".OJJJTTK...",
                "..OOWO..K..",
                ".O...O..KK.",
                "WWW.WWW...."
            ),
            pal
        )
        val fB = PixelSprite.compile(
            listOf(
                "...........",
                "...HHH.....",
                "..HHWWH....",
                "..OSSSH....",
                ".OJLJJOK...",
                "..OJJJTKK..",
                "..O..OO.KK.",
                ".WWW.WWW..."
            ),
            pal
        )
        return fA to fB
    }

    val hockeyRed = buildHockeyPlayerPair(
        jersey = Color(0xFFE53935),
        jerseyLight = Color(0xFFFF8A80),
        helmet = Color(0xFFB71C1C),
        trim = Color(0xFFFFCA28)
    )
    val hockeyBlue = buildHockeyPlayerPair(
        jersey = Color(0xFF1E88E5),
        jerseyLight = Color(0xFF90CAF9),
        helmet = Color(0xFF0D47A1),
        trim = Color(0xFFFFFFFF)
    )

    // --- WINTER: Imposing yet cute pixel Polar Bear (2 walking frames + roaring scare frame) ---
    private val polarBearPal = mapOf(
        'O' to Color(0xFF15293E), // crisp icy navy outline
        'W' to Color(0xFFFFFFFF), // snow-white fur
        'L' to Color(0xFFD6EAF8), // soft cool ice shading
        'B' to Color(0xFFA9CCE3), // belly/leg shadow
        'N' to Color(0xFF111C28), // nose & eye
        'R' to Color(0xFFE53935), // roaring open mouth
        'P' to Color(0xFFFFCDD2)  // tongue highlight
    )

    val polarBearWalkA = PixelSprite.compile(
        listOf(
            ".............OO.OO..",
            "....OOOOOO..OWOWWWO.",
            "..OOWWWWWWOOWWWWWWO.",
            ".OWWWWWWWWWWWWWWWNO.",
            "OWWWWWWWWWLLWWWWWNN.",
            "OWWWLWWWWLLLLWWWWW..",
            "OOWBLLWWLLLLLWWBBWO.",
            ".OWB.OWWLLLBOWB..WO.",
            ".OWB..OOWWW.OWB..WO.",
            ".OOO...OOO..OOO..OO."
        ),
        polarBearPal
    )

    val polarBearWalkB = PixelSprite.compile(
        listOf(
            ".............OO.OO..",
            "....OOOOOO..OWOWWWO.",
            "..OOWWWWWWOOWWWWWWO.",
            ".OWWWWWWWWWWWWWWWNO.",
            "OWWWWWWWWWLLWWWWWNN.",
            "OWWWLWWWWLLLLWWWWW..",
            "OOWBLLWWLLLLLWWBBWO.",
            "..OWB.OWWLLLBOWB.WO.",
            "..OWB.OOWWW..OWB.WO.",
            "..OOO..OOO...OOO.OO."
        ),
        polarBearPal
    )

    val polarBearRoar = PixelSprite.compile(
        listOf(
            ".............OO.OO..",
            "....OOOOOO..OWOWWWO.",
            "..OOWWWWWWOOWWWWWWO.",
            ".OWWWWWWWWWWWWWWWNO.",
            "OWWWWWWWWWLLWWWWNN..",
            "OWWWLWWWWLLLLWWRRR..",
            "OOWBLLWWLLLLLWWPPR..",
            ".OWB.OWWLLLBOWW..WO.",
            ".OWB..OOWWW.OWB..WO.",
            ".OOO...OOO..OOO..OO."
        ),
        polarBearPal
    )

    // --- WINTER: Tiny pixel panic exclamation sign ('!') shown over scared running members ---
    val panicExclamation = PixelSprite.compile(
        listOf(
            "OOO",
            "OYO",
            "OYO",
            "OYO",
            "ORO",
            "OOO"
        ),
        mapOf(
            'O' to Color(0xFF1A1026),
            'Y' to Color(0xFFFFEA00),
            'R' to Color(0xFFFF1744)
        )
    )
}


