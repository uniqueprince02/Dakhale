package com.example.effects

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath as canvasClipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Smooth, anti-aliased vector art library for Home card frosted-glass effects.
 * Replaces chunky pixel blocks with:
 * - Multi-layered luminous glass rims and soft frost sheen
 * - Fine branching crystalline frost webs, dendritic ferns, and tapered icicles
 * - Tiny detailed winter & seasonal characters, props, and festival motifs
 *
 * Drawing routines avoid allocating Paint/Brush trees unnecessarily and accept reusable [Path]
 * instances where hot loops need complex geometry.
 */
internal object DetailedWinterVectorArt {

    // ---- Shared Frosted Glass & Glowing Rim ----

    /**
     * Multi-layer glowing rim tracing the 28dp rounded card edge:
     * soft outer glow halo -> bright luminous icy core -> crisp white inner specular lip.
     */
    fun DrawScope.drawGlowingGlassRim(
        cornerPx: Float,
        rimColor: Color,
        coreColor: Color,
        alpha: Float,
        pulse: Float = 1f,
        elapsedSec: Float = 0f,
        enableGlint: Boolean = false
    ) {
        if (alpha <= 0.01f) return
        val a = (alpha * pulse).coerceIn(0f, 1f)
        // Outer diffused neon-frost aura
        drawRoundRect(
            color = rimColor.copy(alpha = a * 0.24f),
            cornerRadius = CornerRadius(cornerPx, cornerPx),
            style = Stroke(width = 6.8.dp.toPx())
        )
        // Secondary crystalline glow
        drawRoundRect(
            color = rimColor.copy(alpha = a * 0.44f),
            cornerRadius = CornerRadius(cornerPx, cornerPx),
            style = Stroke(width = 3.2.dp.toPx())
        )
        // Crisp luminous rim core
        drawRoundRect(
            color = coreColor.copy(alpha = a * 0.84f),
            cornerRadius = CornerRadius(cornerPx, cornerPx),
            style = Stroke(width = 1.45.dp.toPx())
        )
        // Razor-fine specular inner edge highlight
        val inset = 1.1.dp.toPx()
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = a * 0.90f),
                    coreColor.copy(alpha = a * 0.30f),
                    rimColor.copy(alpha = a * 0.22f),
                    Color.White.copy(alpha = a * 0.72f)
                ),
                start = Offset.Zero,
                end = Offset(size.width, size.height)
            ),
            topLeft = Offset(inset, inset),
            size = Size((size.width - inset * 2f).coerceAtLeast(1f), (size.height - inset * 2f).coerceAtLeast(1f)),
            cornerRadius = CornerRadius((cornerPx - inset).coerceAtLeast(1f), (cornerPx - inset).coerceAtLeast(1f)),
            style = Stroke(width = 0.85.dp.toPx())
        )

        // Subtle diamond rim glints shimmering smoothly around the frosted border
        if (enableGlint && size.width > 40f && size.height > 40f) {
            val g1 = ((elapsedSec * 0.14f) % 1f)
            val g2 = ((elapsedSec * 0.11f + 0.52f) % 1f)
            drawRimGlintDot(g1, cornerPx, alpha * (0.45f + 0.55f * abs(sin(elapsedSec * 2.8f))))
            drawRimGlintDot(g2, cornerPx, alpha * (0.38f + 0.52f * abs(cos(elapsedSec * 2.3f))))
        }
    }

    private fun DrawScope.drawRimGlintDot(t: Float, cornerPx: Float, alpha: Float) {
        val w = size.width
        val h = size.height
        val pad = cornerPx * 0.65f
        val pt = when {
            t < 0.30f -> Offset(pad + (w - pad * 2f) * (t / 0.30f), 1.dp.toPx())
            t < 0.50f -> Offset(w - 1.dp.toPx(), pad + (h - pad * 2f) * ((t - 0.30f) / 0.20f))
            t < 0.80f -> Offset(w - pad - (w - pad * 2f) * ((t - 0.50f) / 0.30f), h - 1.dp.toPx())
            else -> Offset(1.dp.toPx(), h - pad - (h - pad * 2f) * ((t - 0.80f) / 0.20f))
        }
        val r = 7.dp.toPx()
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color.White.copy(alpha = 0.85f * alpha), Color(0xFFB3E5FC).copy(alpha = 0.30f * alpha), Color.Transparent),
                center = pt,
                radius = r
            ),
            radius = r,
            center = pt
        )
        drawCircle(Color.White.copy(alpha = 0.95f * alpha), 1.3.dp.toPx(), pt)
    }

    /**
     * Soft diagonal specular glass reflection sheen sweeping across a frosted card surface.
     */
    fun DrawScope.drawFrostedGlassSheen(
        w: Float,
        h: Float,
        cornerPx: Float,
        alpha: Float,
        elapsedSec: Float,
        reduceMotion: Boolean
    ) {
        if (alpha <= 0.01f) return
        val shimmerShift = if (reduceMotion) 0f else sin(elapsedSec * 0.55f) * w * 0.06f
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.16f * alpha),
                    Color.Transparent,
                    Color(0xFFB3E5FC).copy(alpha = 0.09f * alpha),
                    Color.Transparent,
                    Color.White.copy(alpha = 0.10f * alpha)
                ),
                start = Offset(shimmerShift, 0f),
                end = Offset(w * 0.92f + shimmerShift, h)
            ),
            cornerRadius = CornerRadius(cornerPx, cornerPx)
        )
    }

    // ---- Organic Cracked Glass Lines & Tapered Glass Icicles (NO spiderweb effect) ----

    /**
     * Renders sharp, irregular shattered-glass crack fractures originating from corners and edges
     * with subtle dual-edge refraction shadows and tapered tips. Completely replaces the old
     * symmetrical radial spiderweb/fern pattern so the center stays clean and crisp.
     */
    fun DrawScope.drawFineFrostWebs(
        w: Float,
        h: Float,
        alpha: Float,
        intensity: Float = 1f,
        includeIcicles: Boolean = true,
        includeCracks: Boolean = true,
        scratchPath: Path? = null
    ) {
        if (alpha <= 0.01f) return
        val s = min(w, h) * (0.28f + 0.10f * intensity)
        val whiteCrack = Color.White.copy(alpha = (0.86f * alpha).coerceIn(0f, 1f))
        val iceRefract = Color(0xFF81D4FA).copy(alpha = (0.42f * alpha).coerceIn(0f, 1f))
        val deepShadow = Color(0xFF0A243C).copy(alpha = (0.24f * alpha).coerceIn(0f, 1f))
        val mainW = 1.25.dp.toPx()
        val branchW = 0.82.dp.toPx()
        val hairW = 0.50.dp.toPx()

        // Soft restrained edge frost bloom at corners (subtle condensation, no radial lines)
        val bloomR = s * 0.78f
        val corners = arrayOf(Offset(0f, 0f), Offset(w, 0f), Offset(0f, h), Offset(w, h))
        for (c in corners) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFE1F5FE).copy(alpha = 0.14f * alpha),
                        Color.Transparent
                    ),
                    center = c,
                    radius = bloomR
                ),
                radius = bloomR,
                center = c
            )
        }

        if (includeCracks) {
            // Top-left jagged glass crack fractures
        drawGlassCrackChain(
            pts = floatArrayOf(
                0f, h * 0.14f,
                w * 0.045f, h * 0.17f,
                w * 0.072f, h * 0.23f,
                w * 0.125f, h * 0.21f,
                w * 0.165f, h * 0.27f
            ),
            whiteCrack, iceRefract, deepShadow, mainW, hairW
        )
        drawGlassCrackChain(
            pts = floatArrayOf(
                w * 0.072f, h * 0.23f,
                w * 0.095f, h * 0.31f,
                w * 0.068f, h * 0.38f
            ),
            whiteCrack.copy(alpha = whiteCrack.alpha * 0.80f), iceRefract, deepShadow, branchW, hairW
        )
        drawGlassCrackChain(
            pts = floatArrayOf(
                w * 0.045f, h * 0.17f,
                w * 0.092f, h * 0.10f,
                w * 0.140f, h * 0.06f,
                w * 0.195f, 0f
            ),
            whiteCrack.copy(alpha = whiteCrack.alpha * 0.82f), iceRefract, deepShadow, branchW, hairW
        )
        drawGlassCrackChain(
            pts = floatArrayOf(
                w * 0.140f, h * 0.06f,
                w * 0.185f, h * 0.11f,
                w * 0.228f, h * 0.09f
            ),
            whiteCrack.copy(alpha = whiteCrack.alpha * 0.65f), iceRefract, deepShadow, hairW, hairW * 0.8f
        )

        // Top-right jagged glass crack fractures (tucked below/around the X button gracefully)
        drawGlassCrackChain(
            pts = floatArrayOf(
                w * 0.81f, 0f,
                w * 0.845f, h * 0.065f,
                w * 0.815f, h * 0.13f,
                w * 0.875f, h * 0.185f,
                w * 0.845f, h * 0.26f
            ),
            whiteCrack, iceRefract, deepShadow, mainW, hairW
        )
        drawGlassCrackChain(
            pts = floatArrayOf(
                w * 0.875f, h * 0.185f,
                w * 0.945f, h * 0.225f,
                w, h * 0.205f
            ),
            whiteCrack.copy(alpha = whiteCrack.alpha * 0.78f), iceRefract, deepShadow, branchW, hairW
        )
        drawGlassCrackChain(
            pts = floatArrayOf(
                w * 0.815f, h * 0.13f,
                w * 0.755f, h * 0.16f,
                w * 0.720f, h * 0.21f
            ),
            whiteCrack.copy(alpha = whiteCrack.alpha * 0.64f), iceRefract, deepShadow, hairW, hairW * 0.8f
        )

        // Bottom-left dramatic sharp crack lines
        drawGlassCrackChain(
            pts = floatArrayOf(
                0f, h * 0.76f,
                w * 0.055f, h * 0.79f,
                w * 0.092f, h * 0.72f,
                w * 0.145f, h * 0.78f,
                w * 0.205f, h * 0.86f,
                w * 0.185f, h * 0.95f,
                w * 0.225f, h
            ),
            whiteCrack, iceRefract, deepShadow, mainW, hairW
        )
        drawGlassCrackChain(
            pts = floatArrayOf(
                w * 0.092f, h * 0.72f,
                w * 0.115f, h * 0.63f,
                w * 0.160f, h * 0.59f
            ),
            whiteCrack.copy(alpha = whiteCrack.alpha * 0.72f), iceRefract, deepShadow, branchW, hairW
        )
        drawGlassCrackChain(
            pts = floatArrayOf(
                w * 0.145f, h * 0.78f,
                w * 0.088f, h * 0.88f,
                w * 0.042f, h
            ),
            whiteCrack.copy(alpha = whiteCrack.alpha * 0.80f), iceRefract, deepShadow, branchW, hairW
        )

        // Bottom-right jagged glass crack fractures
        drawGlassCrackChain(
            pts = floatArrayOf(
                w, h * 0.74f,
                w * 0.94f, h * 0.78f,
                w * 0.905f, h * 0.855f,
                w * 0.845f, h * 0.825f,
                w * 0.795f, h * 0.905f,
                w * 0.825f, h
            ),
            whiteCrack, iceRefract, deepShadow, mainW, hairW
        )
        drawGlassCrackChain(
            pts = floatArrayOf(
                w * 0.905f, h * 0.855f,
                w * 0.955f, h * 0.93f,
                w * 0.93f, h
            ),
            whiteCrack.copy(alpha = whiteCrack.alpha * 0.76f), iceRefract, deepShadow, branchW, hairW
        )
        drawGlassCrackChain(
            pts = floatArrayOf(
                w * 0.845f, h * 0.825f,
                w * 0.862f, h * 0.74f,
                w * 0.825f, h * 0.68f
            ),
            whiteCrack.copy(alpha = whiteCrack.alpha * 0.62f), iceRefract, deepShadow, hairW, hairW * 0.8f
        )

        // Subtle isolated edge micro-cracks on left, right & top lip
        drawGlassCrackChain(
            pts = floatArrayOf(0f, h * 0.45f, w * 0.038f, h * 0.47f, w * 0.062f, h * 0.52f),
            whiteCrack.copy(alpha = whiteCrack.alpha * 0.66f), iceRefract, deepShadow, branchW * 0.9f, hairW
        )
        drawGlassCrackChain(
            pts = floatArrayOf(w, h * 0.48f, w * 0.962f, h * 0.46f, w * 0.935f, h * 0.51f),
            whiteCrack.copy(alpha = whiteCrack.alpha * 0.66f), iceRefract, deepShadow, branchW * 0.9f, hairW
        )
        drawGlassCrackChain(
            pts = floatArrayOf(w * 0.36f, 0f, w * 0.375f, h * 0.055f, w * 0.352f, h * 0.095f),
            whiteCrack.copy(alpha = whiteCrack.alpha * 0.58f), iceRefract, deepShadow, branchW * 0.85f, hairW
        )
            drawGlassCrackChain(
                pts = floatArrayOf(w * 0.62f, h, w * 0.602f, h * 0.945f, w * 0.628f, h * 0.905f),
                whiteCrack.copy(alpha = whiteCrack.alpha * 0.58f), iceRefract, deepShadow, branchW * 0.85f, hairW
            )
        }

        if (includeIcicles) {
            val p = scratchPath ?: Path()
            drawTaperedIcicles(w = w, alpha = alpha * 0.86f, path = p)
        }
    }

    /**
     * Renders a localized, organic cracked-glass fracture around a character's contact point (cx, cy).
     * The cracks rapidly snap outward at the start of [lifeFrac] (0 -> 0.12), hold crisp, and then
     * smoothly fade away to nothing by [lifeFrac] = 1.
     */
    fun DrawScope.drawLocalizedGlassCrack(
        cx: Float,
        cy: Float,
        baseRadius: Float,
        seed: Int,
        lifeFrac: Float,
        alpha: Float
    ) {
        if (lifeFrac <= 0f || lifeFrac >= 1f || alpha <= 0.01f) return
        // Fast outward propagation when created, then gentle fade-out until completely gone
        val grow = (lifeFrac / 0.14f).coerceIn(0f, 1f)
        val easedGrow = 1f - (1f - grow) * (1f - grow)
        val fade = when {
            lifeFrac < 0.06f -> lifeFrac / 0.06f
            lifeFrac < 0.42f -> 1f
            else -> {
                val t = ((lifeFrac - 0.42f) / 0.58f).coerceIn(0f, 1f)
                (1f - t) * (1f - t)
            }
        }
        val a = (fade * alpha).coerceIn(0f, 1f)
        if (a <= 0.01f) return

        val whiteCrack = Color.White.copy(alpha = 0.90f * a)
        val iceRefract = Color(0xFF81D4FA).copy(alpha = 0.46f * a)
        val deepShadow = Color(0xFF071D31).copy(alpha = 0.28f * a)
        val mainW = 1.15.dp.toPx()
        val branchW = 0.72.dp.toPx()
        val hairW = 0.42.dp.toPx()
        val shadowOff = 0.65.dp.toPx()
        val refractOff = 0.45.dp.toPx()

        // Subtle crushed-ice halo at the exact skate/foot impact point
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.34f * a * (1f - lifeFrac * 0.65f)),
                    Color(0xFFB3E5FC).copy(alpha = 0.16f * a),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = baseRadius * 0.46f * (0.6f + 0.4f * easedGrow)
            ),
            radius = baseRadius * 0.46f * (0.6f + 0.4f * easedGrow),
            center = Offset(cx, cy)
        )

        val rayCount = 4 + (kotlin.math.abs(seed) % 3) // 4 to 6 irregular rays
        val baseAngleOffset = ((seed * 73) % 360) * (PI.toFloat() / 180f)

        for (r in 0 until rayCount) {
            val h1 = (((seed * 31 + r * 97) * 1103515245 + 12345) ushr 16) and 0x7FFF
            val h2 = (((seed * 53 + r * 149) * 1103515245 + 12345) ushr 16) and 0x7FFF
            val h3 = (((seed * 89 + r * 211) * 1103515245 + 12345) ushr 16) and 0x7FFF
            val jitter = ((h1 % 100) / 100f - 0.5f) * 0.52f
            val angle = baseAngleOffset + r * (2f * PI.toFloat() / rayCount) + jitter
            val rayLen = baseRadius * (0.58f + (h2 % 100) / 100f * 0.52f) * easedGrow

            // 3-segment angular fracture line radiating from (cx, cy)
            val segs = 3
            var px = cx
            var py = cy
            var dir = angle
            for (s in 0 until segs) {
                val segFrac = if (s == 0) 0.34f else if (s == 1) 0.36f else 0.30f
                val step = rayLen * segFrac
                // Sharp angular kink like real glass fracture
                val kinkSign = if (((h1 + s * 7 + r) and 1) == 0) 1f else -1f
                if (s > 0) {
                    dir += kinkSign * (0.24f + ((h3 + s * 19) % 100) / 100f * 0.30f)
                }
                val nx = px + cos(dir) * step
                val ny = py + sin(dir) * step
                val t = s.toFloat() / segs
                val segW = mainW + (hairW - mainW) * t
                val segFade = 1f - t * 0.42f

                drawLine(
                    color = deepShadow.copy(alpha = deepShadow.alpha * segFade),
                    start = Offset(px + shadowOff, py + shadowOff),
                    end = Offset(nx + shadowOff, ny + shadowOff),
                    strokeWidth = segW * 1.15f,
                    cap = StrokeCap.Butt
                )
                drawLine(
                    color = iceRefract.copy(alpha = iceRefract.alpha * segFade),
                    start = Offset(px - refractOff, py - refractOff),
                    end = Offset(nx - refractOff, ny - refractOff),
                    strokeWidth = segW * 2.0f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = whiteCrack.copy(alpha = whiteCrack.alpha * segFade),
                    start = Offset(px, py),
                    end = Offset(nx, ny),
                    strokeWidth = segW,
                    cap = StrokeCap.Round
                )

                // Occasional delicate side fork off the middle joint
                if (s == 1 && (h2 % 3 != 0) && easedGrow > 0.35f) {
                    val forkDir = dir - kinkSign * (0.58f + (h1 % 40) / 100f)
                    val forkLen = rayLen * 0.32f
                    val fx = nx + cos(forkDir) * forkLen
                    val fy = ny + sin(forkDir) * forkLen
                    drawLine(
                        color = deepShadow.copy(alpha = deepShadow.alpha * 0.6f),
                        start = Offset(nx + shadowOff, ny + shadowOff),
                        end = Offset(fx + shadowOff, fy + shadowOff),
                        strokeWidth = branchW,
                        cap = StrokeCap.Butt
                    )
                    drawLine(
                        color = iceRefract.copy(alpha = iceRefract.alpha * 0.62f),
                        start = Offset(nx - refractOff, ny - refractOff),
                        end = Offset(fx - refractOff, fy - refractOff),
                        strokeWidth = branchW * 1.8f,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = whiteCrack.copy(alpha = whiteCrack.alpha * 0.78f),
                        start = Offset(nx, ny),
                        end = Offset(fx, fy),
                        strokeWidth = branchW * 0.85f,
                        cap = StrokeCap.Round
                    )
                }

                px = nx
                py = ny
            }
        }
    }

    /**
     * Draws a crisp angular glass crack polyline with subtle dark refraction shadow, cyan halo,
     * and bright white specular bevel line that tapers down cleanly toward the crack tip.
     */
    private fun DrawScope.drawGlassCrackChain(
        pts: FloatArray,
        whiteCrack: Color,
        iceRefract: Color,
        deepShadow: Color,
        startW: Float,
        endW: Float
    ) {
        val segCount = (pts.size / 2) - 1
        if (segCount <= 0) return
        val shadowOff = 0.85.dp.toPx()
        val refractOff = 0.55.dp.toPx()
        for (i in 0 until segCount) {
            val x0 = pts[i * 2]
            val y0 = pts[i * 2 + 1]
            val x1 = pts[(i + 1) * 2]
            val y1 = pts[(i + 1) * 2 + 1]
            val t = i.toFloat() / segCount
            val segW = startW + (endW - startW) * t
            val fade = 1f - t * 0.45f
            val a = Offset(x0, y0)
            val b = Offset(x1, y1)
            // Subtle dark thickness refraction line behind the crack
            drawLine(
                color = deepShadow.copy(alpha = deepShadow.alpha * fade),
                start = Offset(x0 + shadowOff, y0 + shadowOff),
                end = Offset(x1 + shadowOff, y1 + shadowOff),
                strokeWidth = segW * 1.15f,
                cap = StrokeCap.Butt
            )
            // Soft cyan inner glass glow
            drawLine(
                color = iceRefract.copy(alpha = iceRefract.alpha * fade),
                start = Offset(x0 - refractOff, y0 - refractOff),
                end = Offset(x1 - refractOff, y1 - refractOff),
                strokeWidth = segW * 2.1f,
                cap = StrokeCap.Round
            )
            // Razor-sharp bright glass fracture line
            drawLine(
                color = whiteCrack.copy(alpha = whiteCrack.alpha * fade),
                start = a,
                end = b,
                strokeWidth = segW,
                cap = StrokeCap.Round
            )
        }
    }

    private fun DrawScope.drawTaperedIcicles(w: Float, alpha: Float, path: Path) {
        val count = 14
        val startX = w * 0.08f
        val span = w * 0.84f
        for (i in 0 until count) {
            val frac = i.toFloat() / (count - 1)
            val cx = startX + span * frac
            val len = (5.5f + ((i * 7) % 5) * 2.4f + sin(i * 1.9f) * 2.2f).dp.toPx()
            val halfBase = (1.6f + (i % 3) * 0.65f).dp.toPx()
            path.reset()
            path.moveTo(cx - halfBase, 0f)
            path.lineTo(cx + halfBase, 0f)
            path.lineTo(cx, len)
            path.close()
            drawPath(
                path = path,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.72f * alpha),
                        Color(0xFFB3E5FC).copy(alpha = 0.56f * alpha),
                        Color(0xFF4FC3F7).copy(alpha = 0.25f * alpha)
                    ),
                    startY = 0f,
                    endY = len
                )
            )
            // Specular edge glint on left side of icicle
            drawLine(
                color = Color.White.copy(alpha = 0.86f * alpha),
                start = Offset(cx - halfBase * 0.35f, 0f),
                end = Offset(cx, len * 0.9f),
                strokeWidth = 0.55.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }

    /**
     * Delicate 6-branch crystalline snowflake (no pixel rectangles!).
     */
    fun DrawScope.drawCrystalSnowflake(
        cx: Float,
        cy: Float,
        radius: Float,
        alpha: Float,
        rotationDeg: Float = 0f,
        color: Color = Color.White
    ) {
        if (alpha <= 0.01f || radius <= 0.8f) return
        val strokeW = (radius * 0.16f).coerceAtLeast(0.65f)
        val mainCol = color.copy(alpha = alpha.coerceIn(0f, 1f))
        val softCol = Color(0xFFB3E5FC).copy(alpha = (alpha * 0.72f).coerceIn(0f, 1f))
        rotate(degrees = rotationDeg, pivot = Offset(cx, cy)) {
            for (k in 0 until 6) {
                val a = k * (PI.toFloat() / 3f)
                val dx = cos(a)
                val dy = sin(a)
                val ex = cx + dx * radius
                val ey = cy + dy * radius
                drawLine(mainCol, Offset(cx, cy), Offset(ex, ey), strokeW, StrokeCap.Round)
                if (radius >= 3.2f) {
                    val bDist = radius * 0.58f
                    val bLen = radius * 0.36f
                    val bx = cx + dx * bDist
                    val by = cy + dy * bDist
                    drawLine(softCol, Offset(bx, by), Offset(bx + cos(a - 0.95f) * bLen, by + sin(a - 0.95f) * bLen), strokeW * 0.75f, StrokeCap.Round)
                    drawLine(softCol, Offset(bx, by), Offset(bx + cos(a + 0.95f) * bLen, by + sin(a + 0.95f) * bLen), strokeW * 0.75f, StrokeCap.Round)
                }
            }
            drawCircle(mainCol, radius = strokeW * 1.1f, center = Offset(cx, cy))
        }
    }

    // ---- Tiny Detailed Winter Characters ----

    /**
     * Cute tiny detailed ice skater (~20dp at s=1.0) with shaded parka, knit beanie & pom-pom,
     * flowing scarf, rosy cheek, mittened hands, and gleaming curved skate blades.
     */
    fun DrawScope.drawDetailedSkater(
        cx: Float,
        cy: Float,
        s: Float,
        coatPrimary: Color,
        coatShade: Color,
        hatColor: Color,
        scarfColor: Color,
        skinColor: Color,
        facingLeft: Boolean,
        stridePhase: Float,
        alpha: Float
    ) {
        if (alpha <= 0.01f) return
        val outline = Color(0xFF0E2338).copy(alpha = 0.80f * alpha)
        val sSin = sin(stridePhase)
        val sCos = cos(stridePhase)
        val bodyBob = -abs(sSin) * 1.15f * s

        // Wide, unmistakable push-and-glide leg kinematics (back vs front alternating)
        val backReach = -sSin * 4.4f * s
        val frontReach = sSin * 4.4f * s
        val backLift = (if (-sSin > 0f) -sSin * 2.1f else 0f) * s
        val frontLift = (if (sSin > 0f) sSin * 1.4f else 0f) * s

        val hipBack = Offset(-0.9f * s, -6.4f * s + bodyBob)
        val kneeBack = Offset(-1.2f * s + backReach * 0.55f + 0.8f * s, -3.7f * s + bodyBob - backLift * 0.35f)
        val footBack = Offset(-1.4f * s + backReach, -1.6f * s - backLift)

        val hipFront = Offset(0.9f * s, -6.4f * s + bodyBob)
        val kneeFront = Offset(1.3f * s + frontReach * 0.55f + 1.0f * s, -3.7f * s + bodyBob - frontLift * 0.35f)
        val footFront = Offset(1.4f * s + frontReach, -1.4f * s - frontLift)

        // Counter-swinging arms (opposite to legs)
        val armBackX = -sSin * -4.2f * s
        val armBackY = -abs(cos(stridePhase)) * 1.6f * s
        val armFrontX = sSin * -3.6f * s
        val armFrontY = sin(stridePhase) * -1.4f * s

        // Subtle head nod & pom-pom lag bounce
        val headBob = -abs(sin(stridePhase - 0.35f)) * 0.9f * s
        val headTiltDeg = sSin * 7.5f
        val pomLagX = -sCos * 1.1f * s
        val pomLagY = -abs(sCos) * 0.8f * s

        translate(left = cx, top = cy) {
            scale(scaleX = if (facingLeft) -1f else 1f, scaleY = 1f, pivot = Offset.Zero) {
                // Back leg (thigh + calf) & angled lifting skate blade
                drawLine(outline, hipBack, kneeBack, 2.55f * s, StrokeCap.Round)
                drawLine(outline, kneeBack, footBack, 2.45f * s, StrokeCap.Round)
                drawLine(coatShade.copy(alpha = alpha), hipBack, kneeBack, 1.65f * s, StrokeCap.Round)
                drawLine(coatShade.copy(alpha = alpha), kneeBack, footBack, 1.55f * s, StrokeCap.Round)
                val backTilt = if (backLift > 0.2f * s) -18f else 0f
                rotate(degrees = backTilt, pivot = footBack) {
                    drawOval(Color.White.copy(alpha = alpha), Offset(footBack.x - 1.5f * s, footBack.y - 0.8f * s), Size(3.8f * s, 1.9f * s))
                    drawLine(Color(0xFFE1F5FE).copy(alpha = alpha), Offset(footBack.x - 2.3f * s, footBack.y + 1.3f * s), Offset(footBack.x + 2.6f * s, footBack.y + 1.3f * s), 0.8f * s, StrokeCap.Round)
                }

                // Front leg (thigh + calf) & gliding skate blade
                drawLine(outline, hipFront, kneeFront, 2.6f * s, StrokeCap.Round)
                drawLine(outline, kneeFront, footFront, 2.5f * s, StrokeCap.Round)
                drawLine(Color(0xFF23394D).copy(alpha = alpha), hipFront, kneeFront, 1.7f * s, StrokeCap.Round)
                drawLine(Color(0xFF23394D).copy(alpha = alpha), kneeFront, footFront, 1.6f * s, StrokeCap.Round)
                val frontTilt = if (frontLift > 0.2f * s) -12f else 0f
                rotate(degrees = frontTilt, pivot = footFront) {
                    drawOval(Color.White.copy(alpha = alpha), Offset(footFront.x - 1.4f * s, footFront.y - 0.8f * s), Size(3.9f * s, 2.0f * s))
                    drawLine(Color.White.copy(alpha = alpha), Offset(footFront.x - 2.0f * s, footFront.y + 1.3f * s), Offset(footFront.x + 3.0f * s, footFront.y + 1.3f * s), 0.85f * s, StrokeCap.Round)
                }

                // Back swinging arm with mitten
                val shBack = Offset(-1.2f * s, -12.0f * s + bodyBob)
                val handBack = Offset(-3.2f * s + armBackX, -9.2f * s + bodyBob + armBackY)
                drawLine(outline, shBack, handBack, 2.35f * s, StrokeCap.Round)
                drawLine(coatShade.copy(alpha = alpha), shBack, handBack, 1.55f * s, StrokeCap.Round)
                drawCircle(scarfColor.copy(alpha = alpha), radius = 1.3f * s, center = handBack)

                // Flowing scarf tail waving expressively with the stride
                val scarfWave = sin(stridePhase * 1.4f - 0.6f) * 2.2f * s
                val scarfTip = Offset(-7.2f * s, -12.0f * s + bodyBob + scarfWave)
                drawLine(outline, Offset(-0.6f * s, -13.0f * s + bodyBob), scarfTip, 2.35f * s, StrokeCap.Round)
                drawLine(scarfColor.copy(alpha = alpha), Offset(-0.6f * s, -13.0f * s + bodyBob), scarfTip, 1.65f * s, StrokeCap.Round)
                drawLine(Color.White.copy(alpha = 0.58f * alpha), Offset(-5.4f * s, scarfTip.y - 0.1f * s), scarfTip, 0.7f * s, StrokeCap.Round)

                // Shaded winter puffer coat torso
                drawRoundRect(
                    color = outline,
                    topLeft = Offset(-3.8f * s, -13.6f * s + bodyBob),
                    size = Size(7.8f * s, 8.2f * s),
                    cornerRadius = CornerRadius(3.4f * s, 3.4f * s)
                )
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(coatShade.copy(alpha = alpha), coatPrimary.copy(alpha = alpha)),
                        startX = -3.4f * s,
                        endX = 3.6f * s
                    ),
                    topLeft = Offset(-3.3f * s, -13.1f * s + bodyBob),
                    size = Size(6.8f * s, 7.2f * s),
                    cornerRadius = CornerRadius(3.0f * s, 3.0f * s)
                )
                drawLine(Color.White.copy(alpha = 0.74f * alpha), Offset(-2.6f * s, -6.2f * s + bodyBob), Offset(2.8f * s, -6.2f * s + bodyBob), 1.0f * s, StrokeCap.Round)
                drawLine(coatShade.copy(alpha = 0.6f * alpha), Offset(1.2f * s, -12.6f * s + bodyBob), Offset(1.2f * s, -6.7f * s + bodyBob), 0.55f * s)

                // Front swinging arm with mitten
                val shFront = Offset(1.4f * s, -11.8f * s + bodyBob)
                val handFront = Offset(4.0f * s + armFrontX, -9.8f * s + bodyBob + armFrontY)
                drawLine(outline, shFront, handFront, 2.35f * s, StrokeCap.Round)
                drawLine(coatPrimary.copy(alpha = alpha), shFront, handFront, 1.55f * s, StrokeCap.Round)
                drawCircle(scarfColor.copy(alpha = alpha), radius = 1.3f * s, center = handFront)

                // Scarf neck wrap
                drawRoundRect(
                    color = scarfColor.copy(alpha = alpha),
                    topLeft = Offset(-2.8f * s, -14.1f * s + bodyBob),
                    size = Size(5.8f * s, 1.8f * s),
                    cornerRadius = CornerRadius(0.9f * s, 0.9f * s)
                )

                // Animated head nod, tilt & bouncy pom-pom beanie
                val neckPivot = Offset(0.4f * s, -14.2f * s + bodyBob)
                rotate(degrees = headTiltDeg, pivot = neckPivot) {
                    val hy = -16.8f * s + bodyBob + headBob
                    drawCircle(outline, radius = 3.65f * s, center = Offset(0.4f * s, hy))
                    drawCircle(skinColor.copy(alpha = alpha), radius = 3.15f * s, center = Offset(0.4f * s, hy))
                    drawCircle(Color(0xFF1A2530).copy(alpha = alpha), radius = 0.58f * s, center = Offset(2.0f * s, hy - 0.1f * s))
                    drawCircle(Color(0xFFFF8A80).copy(alpha = 0.55f * alpha), radius = 0.85f * s, center = Offset(1.5f * s, hy + 1.2f * s))

                    drawArc(
                        color = hatColor.copy(alpha = alpha),
                        startAngle = 180f,
                        sweepAngle = 180f,
                        useCenter = true,
                        topLeft = Offset(-3.2f * s, hy - 4.0f * s),
                        size = Size(7.2f * s, 6.2f * s)
                    )
                    drawArc(
                        color = outline,
                        startAngle = 180f,
                        sweepAngle = 180f,
                        useCenter = false,
                        topLeft = Offset(-3.2f * s, hy - 4.0f * s),
                        size = Size(7.2f * s, 6.2f * s),
                        style = Stroke(width = 0.65f * s)
                    )
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.92f * alpha),
                        topLeft = Offset(-3.3f * s, hy - 1.7f * s),
                        size = Size(7.4f * s, 1.35f * s),
                        cornerRadius = CornerRadius(0.7f * s, 0.7f * s)
                    )
                    drawCircle(Color.White.copy(alpha = alpha), radius = 1.32f * s, center = Offset(-0.6f * s + pomLagX, hy - 4.4f * s + pomLagY))
                }
            }
        }
    }

    /**
     * Detailed miniature kite with glossy diamond body, spar lines, and bowed flowing tail.
     */
    fun DrawScope.drawDetailedKite(
        cx: Float,
        cy: Float,
        s: Float,
        primary: Color,
        secondary: Color,
        elapsedSec: Float,
        seed: Int,
        alpha: Float,
        path: Path
    ) {
        if (alpha <= 0.01f) return
        val sway = sin(elapsedSec * 4.2f + seed * 1.6f) * 6f
        rotate(degrees = sway, pivot = Offset(cx, cy)) {
            // Flowing bowed tail ribbon
            val wave1 = sin(elapsedSec * 6.5f + seed) * 2.5f * s
            val wave2 = cos(elapsedSec * 5.8f + seed * 1.4f) * 3.0f * s
            path.reset()
            path.moveTo(cx, cy + 5.8f * s)
            path.cubicTo(
                cx - 3.5f * s + wave1, cy + 9.5f * s,
                cx + 4.5f * s + wave2, cy + 12.5f * s,
                cx - 1.5f * s + wave1, cy + 16.5f * s
            )
            drawPath(path, Color.White.copy(alpha = 0.78f * alpha), style = Stroke(width = 0.85f * s, cap = StrokeCap.Round))
            // Little diamond bow ties on the tail
            drawCircle(secondary.copy(alpha = alpha), 0.95f * s, Offset(cx - 0.5f * s + wave1 * 0.5f, cy + 9.6f * s))
            drawCircle(primary.copy(alpha = alpha), 0.85f * s, Offset(cx + 1.0f * s + wave2 * 0.6f, cy + 13.0f * s))

            // Left shaded diamond half
            path.reset()
            path.moveTo(cx, cy - 5.6f * s)
            path.lineTo(cx - 4.8f * s, cy)
            path.lineTo(cx, cy + 5.8f * s)
            path.close()
            drawPath(path, primary.copy(alpha = alpha))

            // Right bright diamond half
            path.reset()
            path.moveTo(cx, cy - 5.6f * s)
            path.lineTo(cx + 4.8f * s, cy)
            path.lineTo(cx, cy + 5.8f * s)
            path.close()
            drawPath(path, secondary.copy(alpha = alpha))

            // Crisp outer border & crossed spar lines
            path.reset()
            path.moveTo(cx, cy - 5.6f * s)
            path.lineTo(cx + 4.8f * s, cy)
            path.lineTo(cx, cy + 5.8f * s)
            path.lineTo(cx - 4.8f * s, cy)
            path.close()
            drawPath(path, Color.White.copy(alpha = 0.85f * alpha), style = Stroke(width = 0.7f * s, join = StrokeJoin.Round))
            drawLine(Color.White.copy(alpha = 0.65f * alpha), Offset(cx, cy - 5.6f * s), Offset(cx, cy + 5.8f * s), 0.55f * s)
            drawLine(Color.White.copy(alpha = 0.65f * alpha), Offset(cx - 4.8f * s, cy), Offset(cx + 4.8f * s, cy), 0.55f * s)
        }
    }

    /**
     * Small beveled translucent ice cube held by igloo builders.
     */
    fun DrawScope.drawDetailedIceBlock(cx: Float, cy: Float, s: Float, alpha: Float) {
        val bw = 6.2f * s
        val bh = 4.0f * s
        drawRoundRect(
            brush = Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.96f * alpha), Color(0xFF81D4FA).copy(alpha = 0.92f * alpha)),
                startY = cy - bh * 0.5f,
                endY = cy + bh * 0.5f
            ),
            topLeft = Offset(cx - bw * 0.5f, cy - bh * 0.5f),
            size = Size(bw, bh),
            cornerRadius = CornerRadius(1.0f * s, 1.0f * s)
        )
        drawRoundRect(
            color = Color(0xFF1F4E75).copy(alpha = 0.55f * alpha),
            topLeft = Offset(cx - bw * 0.5f, cy - bh * 0.5f),
            size = Size(bw, bh),
            cornerRadius = CornerRadius(1.0f * s, 1.0f * s),
            style = Stroke(width = 0.65f * s)
        )
        drawLine(Color.White.copy(alpha = 0.85f * alpha), Offset(cx - bw * 0.34f, cy - bh * 0.25f), Offset(cx + bw * 0.30f, cy - bh * 0.25f), 0.7f * s, StrokeCap.Round)
    }

    /**
     * Smooth 3D-shaded hemispherical igloo dome built layer-by-layer with arched staggered ice
     * blocks, frosty mortar lines, tunnel arch, and warm glowing lantern halo when completed.
     */
    fun DrawScope.drawDetailedIgloo(
        cx: Float,
        baseY: Float,
        radius: Float,
        buildFrac: Float,
        elapsedSec: Float,
        alpha: Float,
        clipPath: Path
    ) {
        if (alpha <= 0.01f || buildFrac <= 0.02f) return
        // Ground contact shadow
        drawOval(
            color = Color(0xFF071A2E).copy(alpha = 0.32f * alpha),
            topLeft = Offset(cx - radius * 1.18f, baseY - radius * 0.14f),
            size = Size(radius * 2.36f, radius * 0.36f)
        )

        val currentTopY = baseY - radius * 0.94f * buildFrac.coerceIn(0.08f, 1f)
        // Clip semicircular dome to current build height so blocks stack smoothly
        clipPath.reset()
        clipPath.addArc(
            oval = Rect(cx - radius, baseY - radius, cx + radius, baseY + radius),
            startAngleDegrees = 180f,
            sweepAngleDegrees = 180f
        )
        clipPath.close()

        val rows = 6
        val visibleRows = (buildFrac * rows).toInt().coerceIn(1, rows)
        val rowH = (radius * 0.96f) / rows

        // Soft 3D snow-dome clipped to hemisphere so curved block edges look crisp
        canvasClipPath(clipPath) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.92f * alpha),
                        Color(0xFFCDE8FB).copy(alpha = 0.90f * alpha),
                        Color(0xFF7CB9E0).copy(alpha = 0.92f * alpha)
                    ),
                    center = Offset(cx - radius * 0.28f, baseY - radius * 0.48f),
                    radius = radius * 1.25f
                ),
                radius = radius,
                center = Offset(cx, baseY)
            )
            for (r in 0 until visibleRows) {
                val ryTop = (baseY - (r + 1) * rowH).coerceAtLeast(currentTopY)
                val normMid = ((r + 0.5f) / rows).coerceIn(0f, 0.98f)
                val halfW = radius * sqrt((1f - normMid * normMid).coerceAtLeast(0f))
                val blockCount = (5 - r / 2).coerceAtLeast(2)
                val partial = if (r == visibleRows - 1 && buildFrac < 1f) {
                    ((buildFrac * rows) - r).coerceIn(0.25f, 1f)
                } else 1f
                val totalSpan = halfW * 2f
                val bw = totalSpan / blockCount
                val stagger = if (r % 2 == 1) bw * 0.35f else 0f
                val drawnBlocks = (blockCount * partial).toInt().coerceAtLeast(1)

                for (b in 0 until drawnBlocks) {
                    val bxLeft = (cx - halfW + b * bw + (if (b == 0) 0f else stagger * 0.15f)).coerceAtLeast(cx - halfW)
                    val bxRight = (bxLeft + bw - 0.6f).coerceAtMost(cx + halfW)
                    val shadeFrac = ((bxLeft + bxRight) * 0.5f - (cx - radius)) / (2f * radius)
                    val col = when {
                        shadeFrac < 0.38f -> Color.White
                        shadeFrac < 0.70f -> Color(0xFFD8F0FF)
                        else -> Color(0xFF9ACFEF)
                    }
                    drawRoundRect(
                        color = col.copy(alpha = 0.92f * alpha),
                        topLeft = Offset(bxLeft, ryTop),
                        size = Size((bxRight - bxLeft).coerceAtLeast(1f), rowH - 0.5f),
                        cornerRadius = CornerRadius(1.8f, 1.8f)
                    )
                    drawRoundRect(
                        color = Color(0xFF3A7096).copy(alpha = 0.42f * alpha),
                        topLeft = Offset(bxLeft, ryTop),
                        size = Size((bxRight - bxLeft).coerceAtLeast(1f), rowH - 0.5f),
                        cornerRadius = CornerRadius(1.8f, 1.8f),
                        style = Stroke(width = 0.75f)
                    )
                }
            }
        }

        // Crisp glowing icy crest highlight on top dome edge
        if (buildFrac >= 0.92f) {
            drawArc(
                color = Color.White.copy(alpha = 0.85f * alpha),
                startAngle = 198f,
                sweepAngle = 110f,
                useCenter = false,
                topLeft = Offset(cx - radius, baseY - radius),
                size = Size(radius * 2f, radius * 2f),
                style = Stroke(width = 1.6f, cap = StrokeCap.Round)
            )
        }

        // Arched entrance tunnel & warm glowing amber interior once built past halfway
        if (buildFrac >= 0.45f) {
            val doorAlpha = ((buildFrac - 0.45f) / 0.28f).coerceIn(0f, 1f) * alpha
            val doorW = radius * 0.52f
            val doorH = radius * 0.52f
            // Frosted arch collar
            drawArc(
                color = Color.White.copy(alpha = 0.95f * doorAlpha),
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = Offset(cx - doorW * 0.62f, baseY - doorH * 1.15f),
                size = Size(doorW * 1.24f, doorH * 2.15f)
            )
            drawArc(
                color = Color(0xFF3A7096).copy(alpha = 0.48f * doorAlpha),
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(cx - doorW * 0.62f, baseY - doorH * 1.15f),
                size = Size(doorW * 1.24f, doorH * 2.15f),
                style = Stroke(width = 0.9f)
            )
            val isLit = buildFrac >= 0.92f
            if (isLit) {
                val flicker = 0.78f + 0.22f * sin(elapsedSec * 6.5f)
                // Warm golden lantern light spill onto the ice
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFFFD54F).copy(alpha = 0.52f * flicker * doorAlpha),
                            Color(0xFFFF9800).copy(alpha = 0.16f * flicker * doorAlpha),
                            Color.Transparent
                        ),
                        center = Offset(cx, baseY - doorH * 0.28f),
                        radius = radius * 0.95f
                    ),
                    radius = radius * 0.95f,
                    center = Offset(cx, baseY - doorH * 0.28f)
                )
            }
            drawArc(
                brush = if (isLit) {
                    Brush.verticalGradient(
                        listOf(Color(0xFFFFE082).copy(alpha = 0.96f * doorAlpha), Color(0xFFE65100).copy(alpha = 0.90f * doorAlpha)),
                        startY = baseY - doorH,
                        endY = baseY
                    )
                } else {
                    Brush.verticalGradient(
                        listOf(Color(0xFF0A1E33).copy(alpha = 0.92f * doorAlpha), Color(0xFF143554).copy(alpha = 0.90f * doorAlpha)),
                        startY = baseY - doorH,
                        endY = baseY
                    )
                },
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = Offset(cx - doorW * 0.44f, baseY - doorH * 0.92f),
                size = Size(doorW * 0.88f, doorH * 1.84f)
            )
        }
    }

    /**
     * Smooth beveled oval cut into the frozen glass sheet, with deep water gradient, concentric
     * animated ripples, and detached sliding ice lid disc.
     */
    fun DrawScope.drawDetailedFishingHole(
        cx: Float,
        cy: Float,
        rx: Float,
        ry: Float,
        slideOffsetX: Float,
        elapsedSec: Float,
        alpha: Float
    ) {
        if (alpha <= 0.01f || rx <= 2f || ry <= 1.5f) return

        // Detached sliding circular ice disc lid
        if (abs(slideOffsetX) > 2f) {
            val lcx = cx + slideOffsetX
            val lcy = cy - ry * 0.22f
            drawOval(
                color = Color(0xFF071A2E).copy(alpha = 0.32f * alpha),
                topLeft = Offset(lcx - rx * 0.92f, lcy - ry * 0.62f + ry * 0.42f),
                size = Size(rx * 1.84f, ry * 1.72f)
            )
            // Side thickness edge of ice disc
            drawOval(
                color = Color(0xFF4FC3F7).copy(alpha = 0.84f * alpha),
                topLeft = Offset(lcx - rx * 0.92f, lcy - ry * 0.72f + ry * 0.24f),
                size = Size(rx * 1.84f, ry * 1.62f)
            )
            // Glossy snowy top surface
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.96f * alpha), Color(0xFFB3E5FC).copy(alpha = 0.88f * alpha)),
                    center = Offset(lcx - rx * 0.25f, lcy - ry * 0.2f),
                    radius = rx * 1.1f
                ),
                topLeft = Offset(lcx - rx * 0.92f, lcy - ry * 0.84f),
                size = Size(rx * 1.84f, ry * 1.56f)
            )
            drawOval(
                color = Color.White.copy(alpha = 0.88f * alpha),
                topLeft = Offset(lcx - rx * 0.92f, lcy - ry * 0.84f),
                size = Size(rx * 1.84f, ry * 1.56f),
                style = Stroke(width = 0.9f)
            )
        }

        // Beveled outer ice rim (cut-glass cross section)
        drawOval(
            brush = Brush.verticalGradient(
                colors = listOf(Color.White.copy(alpha = 0.94f * alpha), Color(0xFF81D4FA).copy(alpha = 0.88f * alpha)),
                startY = cy - ry * 1.16f,
                endY = cy + ry * 1.16f
            ),
            topLeft = Offset(cx - rx * 1.14f, cy - ry * 1.16f),
            size = Size(rx * 2.28f, ry * 2.32f)
        )
        // Deep arctic water inside the hole
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF0277BD).copy(alpha = 0.92f * alpha),
                    Color(0xFF01365A).copy(alpha = 0.96f * alpha),
                    Color(0xFF02192B).copy(alpha = 0.98f * alpha)
                ),
                center = Offset(cx, cy - ry * 0.12f),
                radius = rx * 1.0f
            ),
            topLeft = Offset(cx - rx * 0.94f, cy - ry * 0.92f),
            size = Size(rx * 1.88f, ry * 1.84f)
        )
        // Animated concentric water ripples
        for (k in 0..1) {
            val phase = (elapsedSec * 0.65f + k * 0.5f) % 1f
            val rrx = rx * (0.20f + phase * 0.68f)
            val rry = ry * (0.20f + phase * 0.68f)
            drawOval(
                color = Color(0xFF81D4FA).copy(alpha = (1f - phase) * 0.62f * alpha),
                topLeft = Offset(cx - rrx, cy - rry),
                size = Size(rrx * 2f, rry * 2f),
                style = Stroke(width = 0.9f)
            )
        }
        // Crisp specular lip highlight on back edge
        drawArc(
            color = Color.White.copy(alpha = 0.92f * alpha),
            startAngle = 195f,
            sweepAngle = 150f,
            useCenter = false,
            topLeft = Offset(cx - rx * 1.10f, cy - ry * 1.12f),
            size = Size(rx * 2.20f, ry * 2.24f),
            style = Stroke(width = 1.2f, cap = StrokeCap.Round)
        )
    }

    /**
     * Cozy miniature ice fisher perched on a wooden crate holding a curved fishing rod.
     */
    fun DrawScope.drawDetailedIceFisher(
        cx: Float,
        cy: Float,
        s: Float,
        facingLeft: Boolean,
        fishTugging: Boolean,
        elapsedSec: Float,
        alpha: Float,
        path: Path
    ): Offset {
        val dir = if (facingLeft) -1f else 1f
        val outline = Color(0xFF0E2338).copy(alpha = 0.80f * alpha)
        val coat = Color(0xFFD84315)
        val coatShade = Color(0xFF9C2E0C)
        var tipOffset = Offset(cx + dir * 13f * s, cy - 11f * s)

        translate(left = cx, top = cy) {
            scale(scaleX = dir, scaleY = 1f, pivot = Offset.Zero) {
                // Wooden slatted crate seat
                drawRoundRect(Color(0xFF5D4037).copy(alpha = alpha), Offset(-6.2f * s, -6.2f * s), Size(7.4f * s, 6.2f * s), CornerRadius(0.8f * s, 0.8f * s))
                drawLine(Color(0xFF8D6E63).copy(alpha = alpha), Offset(-5.8f * s, -4.1f * s), Offset(0.8f * s, -4.1f * s), 0.7f * s)
                drawLine(Color(0xFF8D6E63).copy(alpha = alpha), Offset(-5.8f * s, -2.0f * s), Offset(0.8f * s, -2.0f * s), 0.7f * s)

                // Subtle breathing bob, gentle head nod & cozy leg tap
                val breathBob = sin(elapsedSec * 2.6f) * 0.45f * s
                val headNod = sin(elapsedSec * 2.2f) * (if (fishTugging) 9f else 5f)
                val footTap = sin(elapsedSec * 3.1f) * 0.6f * s

                // Boots planted forward with gentle tap
                drawLine(outline, Offset(0.2f * s, -5.0f * s + breathBob * 0.4f), Offset(3.4f * s, -1.2f * s - footTap * 0.4f), 2.5f * s, StrokeCap.Round)
                drawLine(Color(0xFF2B3F52).copy(alpha = alpha), Offset(0.2f * s, -5.0f * s + breathBob * 0.4f), Offset(3.4f * s, -1.2f * s - footTap * 0.4f), 1.6f * s, StrokeCap.Round)
                drawOval(Color(0xFF3E2723).copy(alpha = alpha), Offset(2.0f * s, -2.2f * s - footTap * 0.4f), Size(3.6f * s, 2.0f * s))

                // Parka torso seated slightly hunched
                drawRoundRect(outline, Offset(-5.0f * s, -14.2f * s + breathBob), Size(7.8f * s, 9.2f * s), CornerRadius(3.3f * s, 3.3f * s))
                drawRoundRect(
                    brush = Brush.horizontalGradient(listOf(coatShade.copy(alpha = alpha), coat.copy(alpha = alpha)), startX = -4.5f * s, endX = 2.4f * s),
                    topLeft = Offset(-4.5f * s, -13.7f * s + breathBob),
                    size = Size(6.8f * s, 8.2f * s),
                    cornerRadius = CornerRadius(2.9f * s, 2.9f * s)
                )
                // Scarf & cozy fur trim collar
                drawRoundRect(Color(0xFFFFCA28).copy(alpha = alpha), Offset(-3.8f * s, -14.4f * s + breathBob), Size(6.0f * s, 1.8f * s), CornerRadius(0.9f * s, 0.9f * s))

                // Animated head & fur-trimmed winter beanie watching the hole
                rotate(degrees = headNod, pivot = Offset(-0.6f * s, -14.4f * s + breathBob)) {
                    val hy = -17.2f * s + breathBob
                    drawCircle(outline, 3.6f * s, Offset(-0.6f * s, hy))
                    drawCircle(Color(0xFFFFD6B3).copy(alpha = alpha), 3.1f * s, Offset(-0.6f * s, hy))
                    drawCircle(Color(0xFF1A2530).copy(alpha = alpha), 0.55f * s, Offset(1.1f * s, hy - 0.1f * s))
                    drawArc(Color(0xFF37474F).copy(alpha = alpha), 180f, 180f, true, Offset(-4.1f * s, hy - 3.9f * s), Size(7.0f * s, 6.0f * s))
                    drawRoundRect(Color.White.copy(alpha = 0.92f * alpha), Offset(-4.2f * s, hy - 1.6f * s), Size(7.2f * s, 1.35f * s), CornerRadius(0.6f * s, 0.6f * s))
                    drawCircle(Color.White.copy(alpha = alpha), 1.25f * s, Offset(-1.5f * s, hy - 4.3f * s))
                }

                // Arms gently jigging / tugging fishing rod
                val idleJig = sin(elapsedSec * 2.8f) * 1.1f * s
                val rodRaise = (if (fishTugging) -3.8f * s + sin(elapsedSec * 20f) * 1.0f * s else idleJig)
                drawLine(outline, Offset(0.5f * s, -11.5f * s + breathBob), Offset(4.4f * s, -9.8f * s + breathBob + rodRaise * 0.45f), 2.3f * s, StrokeCap.Round)
                drawLine(coat.copy(alpha = alpha), Offset(0.5f * s, -11.5f * s + breathBob), Offset(4.4f * s, -9.8f * s + breathBob + rodRaise * 0.45f), 1.5f * s, StrokeCap.Round)
                drawCircle(Color(0xFFFFCA28).copy(alpha = alpha), 1.2f * s, Offset(4.7f * s, -9.8f * s + breathBob + rodRaise * 0.45f))

                // Curved flexing fishing rod
                val tipX = 14.2f * s
                val tipY = (if (fishTugging) -14.2f else -10.8f) * s + breathBob + rodRaise * 0.55f
                path.reset()
                path.moveTo(4.2f * s, -9.8f * s + breathBob + rodRaise * 0.45f)
                path.quadraticTo(
                    9.8f * s, (if (fishTugging) -16.8f else -12.6f) * s + breathBob + rodRaise * 0.65f,
                    tipX, tipY
                )
                drawPath(path, Color(0xFF4E342E).copy(alpha = alpha), style = Stroke(width = 1.15f * s, cap = StrokeCap.Round))
                tipOffset = Offset(cx + dir * tipX, cy + tipY)
            }
        }
        return tipOffset
    }

    /**
     * Smooth streamlined leaping fish with coral-silver shimmer, forked tail, and dorsal fin.
     */
    fun DrawScope.drawDetailedFish(
        cx: Float,
        cy: Float,
        s: Float,
        tiltDeg: Float,
        alpha: Float,
        path: Path
    ) {
        if (alpha <= 0.01f) return
        rotate(degrees = tiltDeg, pivot = Offset(cx, cy)) {
            // Forked tail fin
            path.reset()
            path.moveTo(cx - 3.2f * s, cy)
            path.lineTo(cx - 6.6f * s, cy - 2.6f * s)
            path.lineTo(cx - 5.2f * s, cy)
            path.lineTo(cx - 6.6f * s, cy + 2.6f * s)
            path.close()
            drawPath(path, Color(0xFF4DD0E1).copy(alpha = 0.92f * alpha))

            // Dorsal fin
            path.reset()
            path.moveTo(cx - 1.5f * s, cy - 1.8f * s)
            path.quadraticTo(cx + 0.5f * s, cy - 4.0f * s, cx + 2.2f * s, cy - 1.6f * s)
            path.close()
            drawPath(path, Color(0xFFFF8A65).copy(alpha = 0.88f * alpha))

            // Shimmering streamlined body
            drawOval(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF26C6DA).copy(alpha = alpha), Color(0xFFE0F7FA).copy(alpha = alpha), Color(0xFFFFAB91).copy(alpha = alpha)),
                    startY = cy - 2.3f * s,
                    endY = cy + 2.3f * s
                ),
                topLeft = Offset(cx - 4.2f * s, cy - 2.3f * s),
                size = Size(8.8f * s, 4.6f * s)
            )
            // Specular scale sheen & eye
            drawArc(
                color = Color.White.copy(alpha = 0.85f * alpha),
                startAngle = 200f,
                sweepAngle = 110f,
                useCenter = false,
                topLeft = Offset(cx - 2.8f * s, cy - 1.8f * s),
                size = Size(6.0f * s, 3.0f * s),
                style = Stroke(width = 0.7f * s, cap = StrokeCap.Round)
            )
            drawCircle(Color(0xFF0A1E33).copy(alpha = alpha), radius = 0.68f * s, center = Offset(cx + 2.8f * s, cy - 0.5f * s))
            drawCircle(Color.White.copy(alpha = 0.9f * alpha), radius = 0.24f * s, center = Offset(cx + 3.0f * s, cy - 0.7f * s))
        }
    }

    /**
     * Miniature detailed ice hockey player with team jersey, stripes, helmet visor, curved stick,
     * and white-laced skates.
     */
    fun DrawScope.drawDetailedHockeyPlayer(
        cx: Float,
        cy: Float,
        s: Float,
        teamPrimary: Color,
        teamAccent: Color,
        facingLeft: Boolean,
        stridePhase: Float,
        alpha: Float
    ) {
        if (alpha <= 0.01f) return
        val outline = Color(0xFF0B1C2E).copy(alpha = 0.80f * alpha)
        val sSin = sin(stridePhase)
        val sCos = cos(stridePhase)
        val bodyBob = -abs(sSin) * 1.1f * s

        // Wide athletic bent-knee hockey stride
        val backReach = -sSin * 4.2f * s
        val frontReach = sSin * 4.2f * s
        val backLift = (if (-sSin > 0f) -sSin * 2.0f else 0f) * s
        val frontLift = (if (sSin > 0f) sSin * 1.3f else 0f) * s

        val hipBack = Offset(-0.9f * s, -6.0f * s + bodyBob)
        val kneeBack = Offset(-1.2f * s + backReach * 0.55f + 0.9f * s, -3.5f * s + bodyBob - backLift * 0.35f)
        val footBack = Offset(-1.4f * s + backReach, -1.5f * s - backLift)

        val hipFront = Offset(0.9f * s, -6.0f * s + bodyBob)
        val kneeFront = Offset(1.3f * s + frontReach * 0.55f + 1.0f * s, -3.5f * s + bodyBob - frontLift * 0.35f)
        val footFront = Offset(1.4f * s + frontReach, -1.4f * s - frontLift)

        val stickSweep = sSin * 2.0f * s
        val handShiftY = sCos * 0.9f * s
        val headTiltDeg = sCos * 7.0f
        val headBob = -abs(sin(stridePhase - 0.3f)) * 0.75f * s

        translate(left = cx, top = cy) {
            scale(scaleX = if (facingLeft) -1f else 1f, scaleY = 1f, pivot = Offset.Zero) {
                // Back skate leg (thigh + calf) & tilted lifting blade
                drawLine(outline, hipBack, kneeBack, 2.55f * s, StrokeCap.Round)
                drawLine(outline, kneeBack, footBack, 2.45f * s, StrokeCap.Round)
                drawLine(Color(0xFF1F2D3A).copy(alpha = alpha), hipBack, kneeBack, 1.65f * s, StrokeCap.Round)
                drawLine(Color(0xFF1F2D3A).copy(alpha = alpha), kneeBack, footBack, 1.55f * s, StrokeCap.Round)
                val backTilt = if (backLift > 0.2f * s) -18f else 0f
                rotate(degrees = backTilt, pivot = footBack) {
                    drawOval(Color(0xFF263238).copy(alpha = alpha), Offset(footBack.x - 1.5f * s, footBack.y - 0.7f * s), Size(3.6f * s, 1.8f * s))
                    drawLine(Color.White.copy(alpha = alpha), Offset(footBack.x - 2.2f * s, footBack.y + 1.3f * s), Offset(footBack.x + 2.3f * s, footBack.y + 1.3f * s), 0.75f * s, StrokeCap.Round)
                }

                // Front skate leg (thigh + calf) & gliding blade
                drawLine(outline, hipFront, kneeFront, 2.55f * s, StrokeCap.Round)
                drawLine(outline, kneeFront, footFront, 2.45f * s, StrokeCap.Round)
                drawLine(Color(0xFF1F2D3A).copy(alpha = alpha), hipFront, kneeFront, 1.65f * s, StrokeCap.Round)
                drawLine(Color(0xFF1F2D3A).copy(alpha = alpha), kneeFront, footFront, 1.55f * s, StrokeCap.Round)
                val frontTilt = if (frontLift > 0.2f * s) -12f else 0f
                rotate(degrees = frontTilt, pivot = footFront) {
                    drawOval(Color(0xFF263238).copy(alpha = alpha), Offset(footFront.x - 1.4f * s, footFront.y - 0.7f * s), Size(3.6f * s, 1.8f * s))
                    drawLine(Color.White.copy(alpha = alpha), Offset(footFront.x - 2.0f * s, footFront.y + 1.3f * s), Offset(footFront.x + 2.6f * s, footFront.y + 1.3f * s), 0.75f * s, StrokeCap.Round)
                }

                // Back balance arm swinging opposite stride
                val backHand = Offset(-4.0f * s - stickSweep * 0.9f, -9.2f * s + bodyBob - handShiftY)
                drawLine(outline, Offset(-1.2f * s, -11.4f * s + bodyBob), backHand, 2.2f * s, StrokeCap.Round)
                drawLine(teamPrimary.copy(alpha = alpha), Offset(-1.2f * s, -11.4f * s + bodyBob), backHand, 1.4f * s, StrokeCap.Round)
                drawCircle(Color(0xFF263238).copy(alpha = alpha), 1.2f * s, backHand)

                // Team jersey torso with white chest stripe
                drawRoundRect(outline, Offset(-3.7f * s, -13.0f * s + bodyBob), Size(7.6f * s, 7.6f * s), CornerRadius(2.6f * s, 2.6f * s))
                drawRoundRect(teamPrimary.copy(alpha = alpha), Offset(-3.2f * s, -12.5f * s + bodyBob), Size(6.6f * s, 6.6f * s), CornerRadius(2.3f * s, 2.3f * s))
                drawRect(teamAccent.copy(alpha = 0.92f * alpha), Offset(-3.2f * s, -8.8f * s + bodyBob), Size(6.6f * s, 1.4f * s))

                // Hockey stick shaft + curved blade pumping smoothly with stride
                val stickTop = Offset(1.2f * s + stickSweep * 0.35f, -10.8f * s + bodyBob + handShiftY * 0.5f)
                val stickHeel = Offset(8.6f * s + stickSweep, -1.0f * s + abs(stickSweep) * 0.1f)
                val stickToe = Offset(12.2f * s + stickSweep, -0.6f * s)
                drawLine(Color(0xFF3E2723).copy(alpha = alpha), stickTop, stickHeel, 1.05f * s, StrokeCap.Round)
                drawLine(Color(0xFF212121).copy(alpha = alpha), stickHeel, stickToe, 1.4f * s, StrokeCap.Round)

                // Front gloved arm driving the hockey stick
                val frontHand = Offset(4.4f * s + stickSweep * 0.55f, -7.8f * s + bodyBob + handShiftY)
                drawLine(outline, Offset(1.0f * s, -11.6f * s + bodyBob), frontHand, 2.25f * s, StrokeCap.Round)
                drawLine(teamPrimary.copy(alpha = alpha), Offset(1.0f * s, -11.6f * s + bodyBob), frontHand, 1.45f * s, StrokeCap.Round)
                drawCircle(Color(0xFF263238).copy(alpha = alpha), 1.25f * s, frontHand)

                // Animated helmeted head nodding/tracking the play
                rotate(degrees = headTiltDeg, pivot = Offset(0.5f * s, -13.2f * s + bodyBob)) {
                    val hy = -16.0f * s + bodyBob + headBob
                    drawCircle(outline, 3.45f * s, Offset(0.5f * s, hy))
                    drawCircle(Color(0xFFFFD8B8).copy(alpha = alpha), 2.95f * s, Offset(0.5f * s, hy))
                    drawArc(teamPrimary.copy(alpha = alpha), 175f, 190f, true, Offset(-3.0f * s, hy - 3.6f * s), Size(7.0f * s, 5.8f * s))
                    drawArc(Color.White.copy(alpha = 0.72f * alpha), 210f, 70f, false, Offset(-2.6f * s, hy - 3.2f * s), Size(6.2f * s, 5.0f * s), style = Stroke(width = 0.7f * s, cap = StrokeCap.Round))
                    drawRect(Color(0xFF90CAF9).copy(alpha = 0.68f * alpha), Offset(1.0f * s, hy - 0.7f * s), Size(2.4f * s, 1.3f * s))
                }
            }
        }
    }

    /**
     * Detailed miniature hockey net with translucent mesh, red steel posts, and soft crease arc.
     */
    fun DrawScope.drawDetailedHockeyGoal(
        x: Float,
        top: Float,
        depth: Float,
        height: Float,
        isLeft: Boolean,
        alpha: Float
    ) {
        val creaseR = height * 0.52f
        val frontX = if (isLeft) x + depth else x
        drawArc(
            color = Color(0xFF42A5F5).copy(alpha = 0.24f * alpha),
            startAngle = if (isLeft) -90f else 90f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = Offset(frontX - creaseR, top + (height - creaseR * 2f) * 0.5f),
            size = Size(creaseR * 2f, creaseR * 2f)
        )
        drawArc(
            color = Color(0xFFEF5350).copy(alpha = 0.45f * alpha),
            startAngle = if (isLeft) -90f else 90f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(frontX - creaseR, top + (height - creaseR * 2f) * 0.5f),
            size = Size(creaseR * 2f, creaseR * 2f),
            style = Stroke(width = 1.0.dp.toPx())
        )

        // Translucent net mesh
        drawRoundRect(
            color = Color.White.copy(alpha = 0.20f * alpha),
            topLeft = Offset(x, top),
            size = Size(depth, height),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
        )
        val step = (height / 6f).coerceAtLeast(3f)
        var ny = top + step
        while (ny < top + height - 1f) {
            drawLine(Color.White.copy(alpha = 0.42f * alpha), Offset(x, ny), Offset(x + depth, ny), 0.7f)
            ny += step
        }
        val vStep = (depth / 3f).coerceAtLeast(3f)
        var nx = x + vStep
        while (nx < x + depth - 1f) {
            drawLine(Color.White.copy(alpha = 0.34f * alpha), Offset(nx, top), Offset(nx, top + height), 0.7f)
            nx += vStep
        }

        // Red tubular steel posts
        val post = Color(0xFFE53935).copy(alpha = 0.94f * alpha)
        val postW = 2.0.dp.toPx()
        val backX = if (isLeft) x else x + depth
        drawLine(post, Offset(x, top), Offset(x + depth, top), postW, StrokeCap.Round)
        drawLine(post, Offset(x, top + height), Offset(x + depth, top + height), postW, StrokeCap.Round)
        drawLine(post, Offset(backX, top), Offset(backX, top + height), postW, StrokeCap.Round)
        drawLine(Color.White.copy(alpha = 0.55f * alpha), Offset(frontX, top), Offset(frontX, top + height), 1.1.dp.toPx())
    }

    /**
     * Detailed arctic polar bear with shaded rounded fur body, padded paws, rounded ears, black nose,
     * and open roaring jaw + frost breath cloud when roaring.
     */
    fun DrawScope.drawDetailedPolarBear(
        cx: Float,
        cy: Float,
        s: Float,
        facingLeft: Boolean,
        isRoaring: Boolean,
        walkPhase: Float,
        alpha: Float
    ) {
        if (alpha <= 0.01f) return
        val outline = Color(0xFF1A3550).copy(alpha = 0.72f * alpha)
        val furLight = Color(0xFFFFFFFF).copy(alpha = alpha)
        val furMid = Color(0xFFDFEFFB).copy(alpha = alpha)
        val furShade = Color(0xFFB3CFE5).copy(alpha = alpha)
        val swing = if (isRoaring) 0f else sin(walkPhase) * 2.4f * s

        translate(left = cx, top = cy) {
            scale(scaleX = if (facingLeft) -1f else 1f, scaleY = 1f, pivot = Offset.Zero) {
                // Far legs
                drawRoundRect(furShade, Offset(-8.5f * s - swing, 0.5f * s), Size(4.6f * s, 6.2f * s), CornerRadius(2.0f * s, 2.0f * s))
                drawRoundRect(furShade, Offset(4.0f * s + swing, 0.5f * s), Size(4.6f * s, 6.2f * s), CornerRadius(2.0f * s, 2.0f * s))

                // Little rounded tail
                drawCircle(furMid, 2.0f * s, Offset(-12.2f * s, -2.8f * s))

                // Shaded body torso
                drawOval(outline, Offset(-12.8f * s, -7.8f * s), Size(22.6f * s, 12.2f * s))
                drawOval(
                    brush = Brush.verticalGradient(listOf(furLight, furMid, furShade), startY = -7.2f * s, endY = 4.0f * s),
                    topLeft = Offset(-12.2f * s, -7.2f * s),
                    size = Size(21.4f * s, 11.0f * s)
                )

                // Near thick legs with rounded padded paws
                drawRoundRect(outline, Offset(-6.2f * s + swing, 0.2f * s), Size(5.0f * s, 6.8f * s), CornerRadius(2.2f * s, 2.2f * s))
                drawRoundRect(furMid, Offset(-5.7f * s + swing, 0.6f * s), Size(4.0f * s, 6.0f * s), CornerRadius(1.9f * s, 1.9f * s))
                drawRoundRect(outline, Offset(1.8f * s - swing, 0.2f * s), Size(5.2f * s, 6.8f * s), CornerRadius(2.2f * s, 2.2f * s))
                drawRoundRect(furLight, Offset(2.3f * s - swing, 0.6f * s), Size(4.2f * s, 6.0f * s), CornerRadius(1.9f * s, 1.9f * s))

                // Neck hump & shoulder fur
                val headShiftY = if (isRoaring) -2.2f * s else 0f
                val headCx = 9.8f * s
                val headCy = -4.8f * s + headShiftY

                // Ears
                drawCircle(outline, 1.9f * s, Offset(headCx - 2.6f * s, headCy - 3.6f * s))
                drawCircle(furLight, 1.5f * s, Offset(headCx - 2.6f * s, headCy - 3.6f * s))
                drawCircle(Color(0xFFE1B8B8).copy(alpha = 0.6f * alpha), 0.75f * s, Offset(headCx - 2.5f * s, headCy - 3.5f * s))

                // Head dome + tapered snout
                drawOval(outline, Offset(headCx - 4.8f * s, headCy - 4.2f * s), Size(9.4f * s, 7.6f * s))
                drawOval(furLight, Offset(headCx - 4.3f * s, headCy - 3.7f * s), Size(8.4f * s, 6.6f * s))

                if (isRoaring) {
                    // Open roaring muzzle + icy mist puff
                    drawOval(Color(0xFFB71C1C).copy(alpha = 0.90f * alpha), Offset(headCx + 2.4f * s, headCy - 0.8f * s), Size(4.0f * s, 3.2f * s))
                    drawLine(Color.White.copy(alpha = alpha), Offset(headCx + 3.0f * s, headCy - 0.4f * s), Offset(headCx + 3.3f * s, headCy + 0.5f * s), 0.8f * s)
                    drawLine(Color.White.copy(alpha = alpha), Offset(headCx + 3.2f * s, headCy + 2.0f * s), Offset(headCx + 3.5f * s, headCy + 1.2f * s), 0.8f * s)
                    drawCircle(Color(0xFFE1F5FE).copy(alpha = 0.40f * alpha), 2.8f * s, Offset(headCx + 8.6f * s, headCy + 0.5f * s))
                    drawCircle(Color.White.copy(alpha = 0.30f * alpha), 4.0f * s, Offset(headCx + 11.4f * s, headCy - 0.6f * s))
                }
                // Snout + dark nose + alert eye
                drawOval(furMid, Offset(headCx + 2.0f * s, headCy - 2.0f * s), Size(4.6f * s, 2.8f * s))
                drawOval(Color(0xFF1A2530).copy(alpha = alpha), Offset(headCx + 5.2f * s, headCy - 1.9f * s), Size(1.7f * s, 1.3f * s))
                drawCircle(Color(0xFF1A2530).copy(alpha = alpha), 0.72f * s, Offset(headCx + 1.6f * s, headCy - 1.4f * s))
                drawCircle(Color.White.copy(alpha = 0.9f * alpha), 0.24f * s, Offset(headCx + 1.85f * s, headCy - 1.65f * s))
            }
        }
    }

    /**
     * Crisp floating circular speech badge with `!` exclamation mark above scared characters.
     */
    fun DrawScope.drawPanicBadge(cx: Float, topY: Float, s: Float, elapsedSec: Float, idx: Int, alpha: Float) {
        val bounce = abs(sin(elapsedSec * 14f + idx * 1.1f)) * 3.8f * s
        val by = topY - 5.5f * s - bounce
        drawCircle(Color(0xFF0A1E33).copy(alpha = 0.32f * alpha), 4.0f * s, Offset(cx, by + 0.6f * s))
        drawCircle(Color.White.copy(alpha = 0.96f * alpha), 3.9f * s, Offset(cx, by))
        drawCircle(Color(0xFFE53935).copy(alpha = 0.92f * alpha), 3.9f * s, Offset(cx, by), style = Stroke(width = 0.95f * s))
        drawLine(Color(0xFFD32F2F).copy(alpha = alpha), Offset(cx, by - 2.1f * s), Offset(cx, by + 0.4f * s), 1.35f * s, StrokeCap.Round)
        drawCircle(Color(0xFFD32F2F).copy(alpha = alpha), 0.72f * s, Offset(cx, by + 2.0f * s))
    }

    // ---- Smooth Reusable Seasonal & Festival Vector Art ----

    fun DrawScope.drawStarFlare(cx: Float, cy: Float, r: Float, color: Color, alpha: Float, path: Path) {
        if (alpha <= 0.01f || r <= 0.6f) return
        val inner = r * 0.24f
        // Soft radial bloom
        drawCircle(color.copy(alpha = (alpha * 0.28f).coerceIn(0f, 1f)), r * 1.1f, Offset(cx, cy))
        path.reset()
        path.moveTo(cx, cy - r)
        path.quadraticTo(cx + inner * 0.4f, cy - inner * 0.4f, cx + r, cy)
        path.quadraticTo(cx + inner * 0.4f, cy + inner * 0.4f, cx, cy + r)
        path.quadraticTo(cx - inner * 0.4f, cy + inner * 0.4f, cx - r, cy)
        path.quadraticTo(cx - inner * 0.4f, cy - inner * 0.4f, cx, cy - r)
        path.close()
        drawPath(path, color.copy(alpha = alpha.coerceIn(0f, 1f)))
        drawCircle(Color.White.copy(alpha = (alpha * 0.90f).coerceIn(0f, 1f)), r * 0.18f, Offset(cx, cy))
    }

    fun DrawScope.drawSmoothCloud(cx: Float, cy: Float, s: Float, tint: Color, alpha: Float) {
        if (alpha <= 0.01f) return
        val c = tint.copy(alpha = alpha)
        drawCircle(c, 5.2f * s, Offset(cx - 5.2f * s, cy + 0.8f * s))
        drawCircle(c, 7.0f * s, Offset(cx, cy - 1.6f * s))
        drawCircle(c, 5.4f * s, Offset(cx + 5.8f * s, cy + 0.6f * s))
        drawRoundRect(c, Offset(cx - 10.2f * s, cy + 0.2f * s), Size(21.2f * s, 5.8f * s), CornerRadius(3f * s, 3f * s))
        // Subtle specular top rim
        drawArc(Color.White.copy(alpha = 0.42f * alpha), 195f, 145f, false, Offset(cx - 6.8f * s, cy - 8.4f * s), Size(13.6f * s, 13.6f * s), style = Stroke(width = 1.0f * s, cap = StrokeCap.Round))
    }

    fun DrawScope.drawSmoothPetal(cx: Float, cy: Float, s: Float, angleDeg: Float, color: Color, alpha: Float, path: Path) {
        rotate(angleDeg, Offset(cx, cy)) {
            path.reset()
            path.moveTo(cx, cy - 3.6f * s)
            path.cubicTo(cx + 3.0f * s, cy - 1.2f * s, cx + 2.4f * s, cy + 2.8f * s, cx, cy + 3.6f * s)
            path.cubicTo(cx - 2.4f * s, cy + 2.8f * s, cx - 3.0f * s, cy - 1.2f * s, cx, cy - 3.6f * s)
            path.close()
            drawPath(path, color.copy(alpha = alpha))
        }
    }

    fun DrawScope.drawSmoothBlossom(cx: Float, cy: Float, r: Float, petalColor: Color, centerColor: Color, alpha: Float) {
        for (k in 0 until 5) {
            val a = k * (2f * PI.toFloat() / 5f)
            drawCircle(petalColor.copy(alpha = alpha), r * 0.44f, Offset(cx + cos(a) * r * 0.56f, cy + sin(a) * r * 0.56f))
        }
        drawCircle(centerColor.copy(alpha = alpha), r * 0.30f, Offset(cx, cy))
    }

    fun DrawScope.drawSmoothMarigold(cx: Float, cy: Float, r: Float, outer: Color, inner: Color, alpha: Float) {
        for (k in 0 until 8) {
            val a = k * (PI.toFloat() / 4f)
            drawCircle(outer.copy(alpha = alpha), r * 0.42f, Offset(cx + cos(a) * r * 0.52f, cy + sin(a) * r * 0.52f))
        }
        drawCircle(inner.copy(alpha = alpha), r * 0.48f, Offset(cx, cy))
        drawCircle(Color(0xFFFFF59D).copy(alpha = alpha * 0.85f), r * 0.22f, Offset(cx, cy))
    }

    fun DrawScope.drawSmoothLeaf(cx: Float, cy: Float, s: Float, angleDeg: Float, color: Color, veinColor: Color, alpha: Float, path: Path) {
        rotate(angleDeg, Offset(cx, cy)) {
            path.reset()
            path.moveTo(cx, cy - 4.4f * s)
            path.quadraticTo(cx + 3.6f * s, cy - 0.2f * s, cx, cy + 4.4f * s)
            path.quadraticTo(cx - 3.6f * s, cy - 0.2f * s, cx, cy - 4.4f * s)
            path.close()
            drawPath(path, color.copy(alpha = alpha))
            drawLine(veinColor.copy(alpha = alpha * 0.65f), Offset(cx, cy - 3.6f * s), Offset(cx, cy + 4.6f * s), 0.7f * s, StrokeCap.Round)
        }
    }

    fun DrawScope.drawSmoothPaperLantern(cx: Float, cy: Float, s: Float, alpha: Float) {
        // Warm glow aura
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color(0xFFFFCA28).copy(alpha = 0.44f * alpha), Color(0xFFFF8F00).copy(alpha = 0.14f * alpha), Color.Transparent),
                center = Offset(cx, cy),
                radius = 7.8f * s
            ),
            radius = 7.8f * s,
            center = Offset(cx, cy)
        )
        drawRoundRect(
            brush = Brush.verticalGradient(
                listOf(Color(0xFFFFE082).copy(alpha = 0.95f * alpha), Color(0xFFFF7043).copy(alpha = 0.92f * alpha)),
                startY = cy - 4.2f * s,
                endY = cy + 3.6f * s
            ),
            topLeft = Offset(cx - 3.0f * s, cy - 4.2f * s),
            size = Size(6.0f * s, 7.6f * s),
            cornerRadius = CornerRadius(2.4f * s, 2.4f * s)
        )
        drawCircle(Color(0xFFFFF8E1).copy(alpha = 0.85f * alpha), 1.4f * s, Offset(cx, cy + 1.6f * s))
    }

    fun DrawScope.drawSmoothDiya(cx: Float, cy: Float, s: Float, flicker: Float, alpha: Float, path: Path) {
        val haloR = 11f * s * (0.90f + 0.12f * flicker)
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color(0xFFFFCA28).copy(alpha = 0.42f * alpha), Color(0xFFFF6F00).copy(alpha = 0.12f * alpha), Color.Transparent),
                center = Offset(cx, cy - 4.6f * s),
                radius = haloR
            ),
            radius = haloR,
            center = Offset(cx, cy - 4.6f * s)
        )
        // Clay bowl
        path.reset()
        path.moveTo(cx - 5.6f * s, cy - 0.6f * s)
        path.quadraticTo(cx, cy + 4.4f * s, cx + 5.6f * s, cy - 0.6f * s)
        path.close()
        drawPath(path, Brush.verticalGradient(listOf(Color(0xFFD84315).copy(alpha = alpha), Color(0xFF8D6E63).copy(alpha = alpha)), startY = cy - s, endY = cy + 4 * s))
        drawOval(Color(0xFFFFB74D).copy(alpha = alpha), Offset(cx - 5.6f * s, cy - 1.6f * s), Size(11.2f * s, 2.0f * s))
        // Layered teardrop flame
        val sway = (flicker - 0.5f) * 1.1f * s
        path.reset()
        path.moveTo(cx, cy - 1.0f * s)
        path.quadraticTo(cx - 2.2f * s, cy - 4.2f * s, cx + sway, cy - 7.4f * s)
        path.quadraticTo(cx + 2.2f * s, cy - 4.2f * s, cx, cy - 1.0f * s)
        path.close()
        drawPath(path, Color(0xFFFF9800).copy(alpha = alpha))
        path.reset()
        path.moveTo(cx, cy - 1.4f * s)
        path.quadraticTo(cx - 1.1f * s, cy - 3.6f * s, cx + sway * 0.5f, cy - 5.6f * s)
        path.quadraticTo(cx + 1.1f * s, cy - 3.6f * s, cx, cy - 1.4f * s)
        path.close()
        drawPath(path, Color(0xFFFFF59D).copy(alpha = alpha))
    }

    fun DrawScope.drawSmoothPineTree(cx: Float, baseY: Float, s: Float, alpha: Float, path: Path) {
        // Trunk
        drawRect(Color(0xFF4E342E).copy(alpha = alpha), Offset(cx - 1.4f * s, baseY - 3.8f * s), Size(2.8f * s, 3.8f * s))
        val tiers = arrayOf(
            Triple(0f, -18.5f, 5.2f),
            Triple(-5.8f, -12.8f, 7.4f),
            Triple(-11.2f, -7.2f, 9.6f)
        )
        for ((_, topOff, hw) in tiers) {
            val topY = baseY + topOff * s
            val botY = topY + 8.6f * s
            path.reset()
            path.moveTo(cx, topY)
            path.lineTo(cx + hw * s, botY)
            path.lineTo(cx - hw * s, botY)
            path.close()
            drawPath(path, Brush.verticalGradient(listOf(Color(0xFF2E7D32).copy(alpha = alpha), Color(0xFF1B5E20).copy(alpha = alpha)), startY = topY, endY = botY))
            // Soft snow cap on upper edge
            path.reset()
            path.moveTo(cx, topY)
            path.lineTo(cx + hw * 0.52f * s, topY + 3.2f * s)
            path.quadraticTo(cx, topY + 2.0f * s, cx - hw * 0.52f * s, topY + 3.2f * s)
            path.close()
            drawPath(path, Color.White.copy(alpha = 0.88f * alpha))
        }
    }

    fun DrawScope.drawSmoothCozyCabin(cx: Float, baseY: Float, s: Float, elapsedSec: Float, alpha: Float, path: Path) {
        // Chimney + gentle drifting smoke puffs
        drawRect(Color(0xFF5D4037).copy(alpha = alpha), Offset(cx + 5.2f * s, baseY - 19f * s), Size(3.2f * s, 6.8f * s))
        for (k in 0..2) {
            val p = (elapsedSec * 0.45f + k * 0.33f) % 1f
            drawCircle(Color.White.copy(alpha = (1f - p) * 0.42f * alpha), (1.8f + p * 2.4f) * s, Offset(cx + 6.8f * s + sin(elapsedSec * 2f + k) * 2f * s, baseY - (20.5f + p * 9f) * s))
        }
        // Timber body
        drawRoundRect(Color(0xFF6D4C41).copy(alpha = alpha), Offset(cx - 10.5f * s, baseY - 11.5f * s), Size(21f * s, 11.5f * s), CornerRadius(1.2f * s, 1.2f * s))
        // Pitched snow-blanketed roof
        path.reset()
        path.moveTo(cx - 13.0f * s, baseY - 10.8f * s)
        path.lineTo(cx, baseY - 19.6f * s)
        path.lineTo(cx + 13.0f * s, baseY - 10.8f * s)
        path.close()
        drawPath(path, Color(0xFF4E342E).copy(alpha = alpha))
        drawLine(Color.White.copy(alpha = 0.94f * alpha), Offset(cx - 12.8f * s, baseY - 10.9f * s), Offset(cx, baseY - 19.5f * s), 2.5f * s, StrokeCap.Round)
        drawLine(Color.White.copy(alpha = 0.94f * alpha), Offset(cx, baseY - 19.5f * s), Offset(cx + 12.8f * s, baseY - 10.9f * s), 2.5f * s, StrokeCap.Round)
        // Warm glowing amber window
        val winGlow = 0.85f + 0.15f * sin(elapsedSec * 3.5f)
        drawCircle(Color(0xFFFFCA28).copy(alpha = 0.28f * winGlow * alpha), 7.2f * s, Offset(cx - 4.2f * s, baseY - 6.0f * s))
        drawRoundRect(Color(0xFFFFE082).copy(alpha = 0.96f * alpha), Offset(cx - 6.8f * s, baseY - 8.4f * s), Size(5.2f * s, 4.8f * s), CornerRadius(0.6f * s, 0.6f * s))
        drawLine(Color(0xFF5D4037).copy(alpha = 0.85f * alpha), Offset(cx - 4.2f * s, baseY - 8.4f * s), Offset(cx - 4.2f * s, baseY - 3.6f * s), 0.7f * s)
        drawLine(Color(0xFF5D4037).copy(alpha = 0.85f * alpha), Offset(cx - 6.8f * s, baseY - 6.0f * s), Offset(cx - 1.6f * s, baseY - 6.0f * s), 0.7f * s)
        // Door
        drawRoundRect(Color(0xFF3E2723).copy(alpha = alpha), Offset(cx + 2.4f * s, baseY - 7.8f * s), Size(4.6f * s, 7.8f * s), CornerRadius(0.8f * s, 0.8f * s))
    }

    fun DrawScope.drawSmoothSantaSleighAndReindeer(
        sleighX: Float,
        sleighY: Float,
        s: Float,
        elapsedSec: Float,
        alpha: Float,
        path: Path
    ) {
        if (alpha <= 0.01f) return
        // Golden stardust trail behind sleigh
        for (i in 1..10) {
            val tx = sleighX - i * 4.5f * s
            val ty = sleighY + 6.5f * s + sin(elapsedSec * 4f + i * 0.9f) * 2.2f * s
            val ta = (1f - i / 11f) * 0.78f * alpha
            drawCircle((if (i % 2 == 0) Color(0xFFFFE082) else Color.White).copy(alpha = ta), (1.3f - i * 0.07f) * s, Offset(tx, ty))
        }

        // Golden curved runner
        path.reset()
        path.moveTo(sleighX - 4f * s, sleighY + 9.2f * s)
        path.lineTo(sleighX + 18f * s, sleighY + 9.2f * s)
        path.quadraticTo(sleighX + 22f * s, sleighY + 8.6f * s, sleighX + 20.5f * s, sleighY + 5.2f * s)
        drawPath(path, Color(0xFFFFCA28).copy(alpha = alpha), style = Stroke(width = 1.4f * s, cap = StrokeCap.Round))

        // Gift boxes tucked in back
        drawRoundRect(Color(0xFF42A5F5).copy(alpha = alpha), Offset(sleighX - 1.2f * s, sleighY - 0.5f * s), Size(4.6f * s, 4.4f * s), CornerRadius(0.8f * s, 0.8f * s))
        drawLine(Color(0xFFFFCA28).copy(alpha = alpha), Offset(sleighX + 1.1f * s, sleighY - 0.5f * s), Offset(sleighX + 1.1f * s, sleighY + 3.9f * s), 0.7f * s)
        drawRoundRect(Color(0xFF66BB6A).copy(alpha = alpha), Offset(sleighX + 2.8f * s, sleighY + 0.6f * s), Size(4.0f * s, 3.6f * s), CornerRadius(0.8f * s, 0.8f * s))

        // Santa figure
        drawCircle(Color(0xFFD32F2F).copy(alpha = alpha), 3.4f * s, Offset(sleighX + 9.8f * s, sleighY + 1.5f * s))
        drawCircle(Color(0xFFFFD8B8).copy(alpha = alpha), 2.1f * s, Offset(sleighX + 10.6f * s, sleighY - 1.6f * s))
        drawOval(Color.White.copy(alpha = alpha), Offset(sleighX + 9.6f * s, sleighY - 1.0f * s), Size(3.6f * s, 2.8f * s))
        drawArc(Color(0xFFD32F2F).copy(alpha = alpha), 180f, 180f, true, Offset(sleighX + 8.4f * s, sleighY - 4.2f * s), Size(4.4f * s, 3.2f * s))
        drawCircle(Color.White.copy(alpha = alpha), 0.9f * s, Offset(sleighX + 7.8f * s, sleighY - 3.0f * s))

        // Curved red sleigh body
        path.reset()
        path.moveTo(sleighX - 3.6f * s, sleighY + 2.2f * s)
        path.lineTo(sleighX + 15.8f * s, sleighY + 2.2f * s)
        path.quadraticTo(sleighX + 18.2f * s, sleighY + 2.4f * s, sleighX + 17.5f * s, sleighY + 7.4f * s)
        path.lineTo(sleighX - 2.0f * s, sleighY + 7.4f * s)
        path.close()
        drawPath(path, Brush.verticalGradient(listOf(Color(0xFFE53935).copy(alpha = alpha), Color(0xFFB71C1C).copy(alpha = alpha)), startY = sleighY + 2 * s, endY = sleighY + 7.5f * s))
        drawLine(Color(0xFFFFCA28).copy(alpha = alpha), Offset(sleighX - 3.4f * s, sleighY + 2.2f * s), Offset(sleighX + 16.0f * s, sleighY + 2.2f * s), 1.0f * s, StrokeCap.Round)

        // Two galloping reindeer + Rudolph
        val d1x = sleighX + 34f * s
        val d1y = sleighY + 3.2f * s + sin(elapsedSec * 6.5f) * 1.4f * s
        val d2x = sleighX + 51f * s
        val d2y = sleighY + 2.4f * s + cos(elapsedSec * 6.5f) * 1.4f * s
        // Golden reins
        drawLine(Color(0xFFFFCA28).copy(alpha = 0.78f * alpha), Offset(sleighX + 13.0f * s, sleighY + 1.2f * s), Offset(d1x + 3.0f * s, d1y - 1.5f * s), 0.75f * s)
        drawLine(Color(0xFFFFCA28).copy(alpha = 0.78f * alpha), Offset(d1x + 3.0f * s, d1y - 1.5f * s), Offset(d2x + 3.0f * s, d2y - 1.5f * s), 0.75f * s)

        drawGallopingReindeer(d1x, d1y, s, elapsedSec, isRudolph = false, alpha = alpha)
        drawGallopingReindeer(d2x, d2y, s, elapsedSec + 1.4f, isRudolph = true, alpha = alpha)
    }

    private fun DrawScope.drawGallopingReindeer(cx: Float, cy: Float, s: Float, phase: Float, isRudolph: Boolean, alpha: Float) {
        val fur = Color(0xFF795548).copy(alpha = alpha)
        val stride = sin(phase * 7.5f) * 2.2f * s
        // Legs
        drawLine(fur, Offset(cx - 3.6f * s, cy + 1.2f * s), Offset(cx - 6.6f * s - stride, cy + 5.0f * s), 1.3f * s, StrokeCap.Round)
        drawLine(fur, Offset(cx + 3.0f * s, cy + 1.2f * s), Offset(cx + 6.4f * s + stride, cy + 4.4f * s), 1.3f * s, StrokeCap.Round)
        // Body
        drawOval(fur, Offset(cx - 5.2f * s, cy - 2.0f * s), Size(10.0f * s, 4.6f * s))
        // Neck & head
        drawLine(fur, Offset(cx + 3.2f * s, cy - 0.6f * s), Offset(cx + 5.8f * s, cy - 4.0f * s), 2.5f * s, StrokeCap.Round)
        drawOval(fur, Offset(cx + 4.6f * s, cy - 5.8f * s), Size(4.4f * s, 2.8f * s))
        // Antlers
        drawLine(Color(0xFFD7CCC8).copy(alpha = alpha), Offset(cx + 5.2f * s, cy - 5.6f * s), Offset(cx + 3.6f * s, cy - 9.0f * s), 0.75f * s, StrokeCap.Round)
        drawLine(Color(0xFFD7CCC8).copy(alpha = alpha), Offset(cx + 4.4f * s, cy - 7.4f * s), Offset(cx + 5.6f * s, cy - 8.6f * s), 0.6f * s, StrokeCap.Round)
        if (isRudolph) {
            drawCircle(Color(0xFFFF5252).copy(alpha = 0.45f * alpha), 2.8f * s, Offset(cx + 9.0f * s, cy - 4.6f * s))
            drawCircle(Color(0xFFFF1744).copy(alpha = alpha), 1.05f * s, Offset(cx + 9.0f * s, cy - 4.6f * s))
        }
    }

    fun DrawScope.drawSmoothSnowman(cx: Float, baseY: Float, s: Float, stage: Int, alpha: Float) {
        drawOval(Color(0xFF0A1E33).copy(alpha = 0.28f * alpha), Offset(cx - 7.5f * s, baseY - 1.4f * s), Size(15.0f * s, 3.0f * s))
        // Base sphere
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = alpha), Color(0xFFB3E5FC).copy(alpha = alpha)), center = Offset(cx - 1.6f * s, baseY - 6.8f * s), radius = 6.5f * s), 5.8f * s, Offset(cx, baseY - 5.5f * s))
        if (stage >= 2) {
            // Middle sphere + twig arms + coal buttons
            drawLine(Color(0xFF5D4037).copy(alpha = alpha), Offset(cx - 4.0f * s, baseY - 12.2f * s), Offset(cx - 9.0f * s, baseY - 15.2f * s), 1.1f * s, StrokeCap.Round)
            drawLine(Color(0xFF5D4037).copy(alpha = alpha), Offset(cx + 4.0f * s, baseY - 12.2f * s), Offset(cx + 9.0f * s, baseY - 15.2f * s), 1.1f * s, StrokeCap.Round)
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = alpha), Color(0xFFCCE8FA).copy(alpha = alpha)), center = Offset(cx - 1.2f * s, baseY - 14.0f * s), radius = 5.0f * s), 4.4f * s, Offset(cx, baseY - 12.8f * s))
            drawCircle(Color(0xFF263238).copy(alpha = alpha), 0.7f * s, Offset(cx, baseY - 14.2f * s))
            drawCircle(Color(0xFF263238).copy(alpha = alpha), 0.7f * s, Offset(cx, baseY - 11.8f * s))
        }
        if (stage >= 3) {
            // Scarf + head + carrot nose + top hat
            drawRoundRect(Color(0xFFE53935).copy(alpha = alpha), Offset(cx - 3.6f * s, baseY - 17.5f * s), Size(7.2f * s, 1.8f * s), CornerRadius(0.9f * s, 0.9f * s))
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = alpha), Color(0xFFD6EEFC).copy(alpha = alpha)), center = Offset(cx - 1.0f * s, baseY - 20.6f * s), radius = 3.6f * s), 3.2f * s, Offset(cx, baseY - 19.8f * s))
            drawCircle(Color(0xFF263238).copy(alpha = alpha), 0.52f * s, Offset(cx - 1.1f * s, baseY - 20.4f * s))
            drawCircle(Color(0xFF263238).copy(alpha = alpha), 0.52f * s, Offset(cx + 1.1f * s, baseY - 20.4f * s))
            drawLine(Color(0xFFFF7043).copy(alpha = alpha), Offset(cx, baseY - 19.5f * s), Offset(cx + 3.0f * s, baseY - 19.0f * s), 1.15f * s, StrokeCap.Round)
            // Top hat
            drawRoundRect(Color(0xFF263238).copy(alpha = alpha), Offset(cx - 4.0f * s, baseY - 23.2f * s), Size(8.0f * s, 1.2f * s), CornerRadius(0.5f * s, 0.5f * s))
            drawRoundRect(Color(0xFF263238).copy(alpha = alpha), Offset(cx - 2.6f * s, baseY - 26.8f * s), Size(5.2f * s, 4.0f * s), CornerRadius(0.6f * s, 0.6f * s))
            drawRect(Color(0xFFE53935).copy(alpha = alpha), Offset(cx - 2.6f * s, baseY - 24.0f * s), Size(5.2f * s, 1.0f * s))
        }
    }

    fun DrawScope.drawSmoothCrescentMoon(cx: Float, cy: Float, r: Float, alpha: Float, path: Path, cutPath: Path) {
        drawCircle(
            brush = Brush.radialGradient(listOf(Color(0xFFFFF59D).copy(alpha = 0.28f * alpha), Color.Transparent), Offset(cx, cy), r * 2.1f),
            radius = r * 2.1f,
            center = Offset(cx, cy)
        )
        path.reset()
        path.addOval(Rect(cx - r, cy - r, cx + r, cy + r))
        cutPath.reset()
        cutPath.addOval(Rect(cx - r * 0.42f, cy - r * 1.12f, cx + r * 1.32f, cy + r * 0.72f))
        path.op(path, cutPath, androidx.compose.ui.graphics.PathOperation.Difference)
        drawPath(path, Color(0xFFFFE082).copy(alpha = alpha))
    }

    fun DrawScope.drawSmoothBalloon(cx: Float, cy: Float, s: Float, color: Color, alpha: Float) {
        drawLine(Color.White.copy(alpha = 0.55f * alpha), Offset(cx, cy + 5.8f * s), Offset(cx + 0.5f * s, cy + 14f * s), 0.75f * s)
        drawOval(
            brush = Brush.radialGradient(listOf(Color.White.copy(alpha = 0.65f * alpha), color.copy(alpha = alpha)), center = Offset(cx - 1.6f * s, cy - 2.2f * s), radius = 6.2f * s),
            topLeft = Offset(cx - 4.4f * s, cy - 5.4f * s),
            size = Size(8.8f * s, 10.6f * s)
        )
        drawOval(color.copy(alpha = alpha), Offset(cx - 0.9f * s, cy + 5.0f * s), Size(1.8f * s, 1.2f * s))
    }

    fun DrawScope.drawSmoothBirthdayCake(cx: Float, baseY: Float, s: Float, flicker: Float, alpha: Float, path: Path) {
        // Plate
        drawOval(Color.White.copy(alpha = 0.85f * alpha), Offset(cx - 11.5f * s, baseY - 2.0f * s), Size(23.0f * s, 4.0f * s))
        // Bottom tier
        drawRoundRect(Color(0xFFF48FB1).copy(alpha = alpha), Offset(cx - 9.0f * s, baseY - 8.2f * s), Size(18.0f * s, 6.8f * s), CornerRadius(1.6f * s, 1.6f * s))
        // Frosting drip
        drawRoundRect(Color.White.copy(alpha = 0.96f * alpha), Offset(cx - 9.0f * s, baseY - 8.4f * s), Size(18.0f * s, 2.2f * s), CornerRadius(1.1f * s, 1.1f * s))
        // Top tier
        drawRoundRect(Color(0xFFFFD54F).copy(alpha = alpha), Offset(cx - 6.0f * s, baseY - 13.4f * s), Size(12.0f * s, 5.4f * s), CornerRadius(1.4f * s, 1.4f * s))
        drawRoundRect(Color.White.copy(alpha = 0.96f * alpha), Offset(cx - 6.0f * s, baseY - 13.6f * s), Size(12.0f * s, 1.9f * s), CornerRadius(1.0f * s, 1.0f * s))
        // 3 lit candles
        val xs = floatArrayOf(-3.2f, 0f, 3.2f)
        for (ox in xs) {
            drawRect(Color(0xFF42A5F5).copy(alpha = alpha), Offset(cx + (ox - 0.65f) * s, baseY - 17.5f * s), Size(1.3f * s, 4.0f * s))
            val fy = baseY - 19.6f * s - flicker * 0.6f * s
            path.reset()
            path.moveTo(cx + ox * s, baseY - 17.6f * s)
            path.quadraticTo(cx + (ox - 1.2f) * s, fy + 1.0f * s, cx + ox * s, fy)
            path.quadraticTo(cx + (ox + 1.2f) * s, fy + 1.0f * s, cx + ox * s, baseY - 17.6f * s)
            path.close()
            drawPath(path, Color(0xFFFFCA28).copy(alpha = alpha))
        }
    }

    fun DrawScope.drawSmoothPaperBoat(cx: Float, cy: Float, s: Float, alpha: Float, path: Path) {
        // Hull
        path.reset()
        path.moveTo(cx - 9f * s, cy)
        path.lineTo(cx + 9f * s, cy)
        path.lineTo(cx + 6.2f * s, cy + 4.2f * s)
        path.lineTo(cx - 6.2f * s, cy + 4.2f * s)
        path.close()
        drawPath(path, Color(0xFFE0F2F1).copy(alpha = alpha))
        // Sail peak
        path.reset()
        path.moveTo(cx - 5f * s, cy)
        path.lineTo(cx, cy - 6.6f * s)
        path.lineTo(cx + 5f * s, cy)
        path.close()
        drawPath(path, Color.White.copy(alpha = alpha))
        drawLine(Color(0xFF80CBC4).copy(alpha = 0.7f * alpha), Offset(cx, cy - 6.6f * s), Offset(cx, cy + 4.0f * s), 0.75f * s)
    }

    fun DrawScope.drawSmoothPaperPlane(cx: Float, cy: Float, s: Float, alpha: Float, path: Path) {
        path.reset()
        path.moveTo(cx - 7.5f * s, cy - 2.6f * s)
        path.lineTo(cx + 8.5f * s, cy)
        path.lineTo(cx - 4.8f * s, cy + 4.2f * s)
        path.close()
        drawPath(path, Color.White.copy(alpha = 0.94f * alpha))
        path.reset()
        path.moveTo(cx - 7.5f * s, cy - 2.6f * s)
        path.lineTo(cx + 8.5f * s, cy)
        path.lineTo(cx - 2.4f * s, cy + 1.0f * s)
        path.close()
        drawPath(path, Color(0xFFBBDEFB).copy(alpha = 0.90f * alpha))
    }

    fun DrawScope.drawSmoothButterfly(cx: Float, cy: Float, s: Float, wingBeat: Float, color: Color, alpha: Float) {
        val spread = 0.55f + 0.45f * abs(sin(wingBeat))
        drawOval(color.copy(alpha = alpha), Offset(cx - 5.2f * s * spread, cy - 3.6f * s), Size(5.0f * s * spread, 4.2f * s))
        drawOval(color.copy(alpha = alpha), Offset(cx + 0.2f * s, cy - 3.6f * s), Size(5.0f * s * spread, 4.2f * s))
        drawOval(color.copy(alpha = 0.85f * alpha), Offset(cx - 3.8f * s * spread, cy + 0.2f * s), Size(3.6f * s * spread, 3.0f * s))
        drawOval(color.copy(alpha = 0.85f * alpha), Offset(cx + 0.2f * s, cy + 0.2f * s), Size(3.6f * s * spread, 3.0f * s))
        drawLine(Color(0xFF4A148C).copy(alpha = alpha), Offset(cx, cy - 2.4f * s), Offset(cx, cy + 2.8f * s), 0.9f * s, StrokeCap.Round)
    }

    fun DrawScope.drawSmoothBird(cx: Float, cy: Float, s: Float, wingUp: Boolean, color: Color, alpha: Float, path: Path) {
        val wingY = if (wingUp) -3.4f * s else 2.2f * s
        path.reset()
        path.moveTo(cx - 5.2f * s, cy + wingY)
        path.quadraticTo(cx - 1.8f * s, cy - 1.8f * s, cx, cy)
        path.quadraticTo(cx + 1.8f * s, cy - 1.8f * s, cx + 5.2f * s, cy + wingY)
        drawPath(path, color.copy(alpha = alpha), style = Stroke(width = 1.3f * s, cap = StrokeCap.Round))
    }

    fun DrawScope.drawSmoothFanousLantern(cx: Float, cy: Float, s: Float, alpha: Float, path: Path) {
        drawCircle(
            Brush.radialGradient(listOf(Color(0xFFFFD54F).copy(alpha = 0.42f * alpha), Color.Transparent), Offset(cx, cy + 2 * s), 10f * s),
            10f * s,
            Offset(cx, cy + 2 * s)
        )
        path.reset()
        path.moveTo(cx, cy - 5.6f * s)
        path.lineTo(cx + 4.4f * s, cy - 1.2f * s)
        path.lineTo(cx + 3.2f * s, cy + 5.4f * s)
        path.lineTo(cx - 3.2f * s, cy + 5.4f * s)
        path.lineTo(cx - 4.4f * s, cy - 1.2f * s)
        path.close()
        drawPath(path, Color(0xFFFFB300).copy(alpha = 0.88f * alpha))
        drawOval(Color(0xFFFFF59D).copy(alpha = 0.94f * alpha), Offset(cx - 2.0f * s, cy - 1.2f * s), Size(4.0f * s, 5.2f * s))
        drawPath(path, Color(0xFF5D4037).copy(alpha = 0.65f * alpha), style = Stroke(width = 0.85f * s))
    }

    fun DrawScope.drawSmoothElephantSilhouette(cx: Float, baseY: Float, s: Float, stepPhase: Float, alpha: Float, path: Path) {
        val gold = Color(0xFFFFCA28).copy(alpha = alpha)
        val body = Color(0xFF455A64).copy(alpha = alpha)
        val swing = sin(stepPhase) * 1.4f * s
        // Legs
        drawRoundRect(body, Offset(cx - 7.0f * s - swing, baseY - 6.5f * s), Size(2.8f * s, 6.5f * s), CornerRadius(1.0f * s, 1.0f * s))
        drawRoundRect(body, Offset(cx - 2.5f * s + swing, baseY - 6.5f * s), Size(2.8f * s, 6.5f * s), CornerRadius(1.0f * s, 1.0f * s))
        drawRoundRect(body, Offset(cx + 2.4f * s - swing, baseY - 6.5f * s), Size(2.8f * s, 6.5f * s), CornerRadius(1.0f * s, 1.0f * s))
        // Body
        drawOval(body, Offset(cx - 8.8f * s, baseY - 13.5f * s), Size(16.0f * s, 9.0f * s))
        // Ornate caparison cloth
        drawRoundRect(Color(0xFFD50000).copy(alpha = alpha), Offset(cx - 5.2f * s, baseY - 13.4f * s), Size(9.2f * s, 5.8f * s), CornerRadius(1.6f * s, 1.6f * s))
        drawLine(gold, Offset(cx - 5.0f * s, baseY - 7.8f * s), Offset(cx + 3.8f * s, baseY - 7.8f * s), 0.9f * s)
        // Golden Howdah dome
        drawArc(gold, 180f, 180f, true, Offset(cx - 3.6f * s, baseY - 17.6f * s), Size(6.4f * s, 6.4f * s))
        // Head, curved trunk, ear & tusk
        drawCircle(body, 4.0f * s, Offset(cx + 7.4f * s, baseY - 11.4f * s))
        path.reset()
        path.moveTo(cx + 10.6f * s, baseY - 10.6f * s)
        path.quadraticTo(cx + 13.6f * s, baseY - 6.8f * s, cx + 11.2f * s, baseY - 4.0f * s)
        drawPath(path, body, style = Stroke(width = 2.0f * s, cap = StrokeCap.Round))
        drawLine(Color.White.copy(alpha = 0.9f * alpha), Offset(cx + 9.2f * s, baseY - 9.2f * s), Offset(cx + 11.8f * s, baseY - 8.0f * s), 0.8f * s, StrokeCap.Round)
    }

    fun DrawScope.drawSmoothSnakeBoat(cx: Float, cy: Float, s: Float, alpha: Float, path: Path) {
        path.reset()
        path.moveTo(cx - 14f * s, cy)
        path.quadraticTo(cx - 17f * s, cy - 5.2f * s, cx - 12.2f * s, cy - 6.4f * s)
        path.quadraticTo(cx - 10f * s, cy - 1.2f * s, cx - 6f * s, cy)
        path.lineTo(cx + 13f * s, cy)
        path.lineTo(cx + 11f * s, cy + 3.4f * s)
        path.lineTo(cx - 11f * s, cy + 3.4f * s)
        path.close()
        drawPath(path, Color(0xFF5D4037).copy(alpha = alpha))
        drawLine(Color(0xFFFFCA28).copy(alpha = 0.85f * alpha), Offset(cx - 10f * s, cy + 0.8f * s), Offset(cx + 11f * s, cy + 0.8f * s), 0.8f * s)
    }

    fun DrawScope.drawSmoothSacredHalo(cx: Float, cy: Float, r: Float, primary: Color, secondary: Color, alpha: Float) {
        drawCircle(
            Brush.radialGradient(
                listOf(primary.copy(alpha = 0.28f * alpha), secondary.copy(alpha = 0.14f * alpha), Color.Transparent),
                center = Offset(cx, cy),
                radius = r * 1.45f
            ),
            radius = r * 1.45f,
            center = Offset(cx, cy)
        )
        drawCircle(primary.copy(alpha = 0.42f * alpha), r, Offset(cx, cy), style = Stroke(width = 1.4.dp.toPx()))
        drawCircle(secondary.copy(alpha = 0.30f * alpha), r * 0.84f, Offset(cx, cy), style = Stroke(width = 0.9.dp.toPx()))
        for (k in 0 until 16) {
            val a = k * (2f * PI.toFloat() / 16f)
            drawCircle(primary.copy(alpha = 0.56f * alpha), 1.4.dp.toPx(), Offset(cx + cos(a) * r, cy + sin(a) * r))
        }
    }

    fun DrawScope.drawSmoothOpenBook(cx: Float, cy: Float, s: Float, alpha: Float) {
        drawRoundRect(Color(0xFFFFCA28).copy(alpha = alpha), Offset(cx - 7.8f * s, cy - 4.6f * s), Size(15.6f * s, 9.2f * s), CornerRadius(1.2f * s, 1.2f * s))
        drawRoundRect(Color.White.copy(alpha = 0.95f * alpha), Offset(cx - 6.8f * s, cy - 3.8f * s), Size(6.4f * s, 7.6f * s), CornerRadius(0.8f * s, 0.8f * s))
        drawRoundRect(Color.White.copy(alpha = 0.95f * alpha), Offset(cx + 0.4f * s, cy - 3.8f * s), Size(6.4f * s, 7.6f * s), CornerRadius(0.8f * s, 0.8f * s))
        for (k in 0..2) {
            val ly = cy - 1.6f * s + k * 2.0f * s
            drawLine(Color(0xFF90A4AE).copy(alpha = 0.7f * alpha), Offset(cx - 5.6f * s, ly), Offset(cx - 1.6f * s, ly), 0.7f * s)
            drawLine(Color(0xFF90A4AE).copy(alpha = 0.7f * alpha), Offset(cx + 1.6f * s, ly), Offset(cx + 5.6f * s, ly), 0.7f * s)
        }
    }

    fun DrawScope.drawSmoothCodeLaptop(cx: Float, cy: Float, s: Float, alpha: Float) {
        drawRoundRect(Color(0xFF263238).copy(alpha = alpha), Offset(cx - 7.2f * s, cy - 5.2f * s), Size(14.4f * s, 9.0f * s), CornerRadius(1.2f * s, 1.2f * s))
        drawRoundRect(Color(0xFF0D47A1).copy(alpha = alpha), Offset(cx - 6.2f * s, cy - 4.2f * s), Size(12.4f * s, 7.0f * s), CornerRadius(0.8f * s, 0.8f * s))
        // Crisp <> glyphs
        drawLine(Color(0xFF4FC3F7).copy(alpha = alpha), Offset(cx - 2.6f * s, cy - 1.8f * s), Offset(cx - 4.2f * s, cy - 0.6f * s), 0.9f * s, StrokeCap.Round)
        drawLine(Color(0xFF4FC3F7).copy(alpha = alpha), Offset(cx - 4.2f * s, cy - 0.6f * s), Offset(cx - 2.6f * s, cy + 0.6f * s), 0.9f * s, StrokeCap.Round)
        drawLine(Color(0xFFFFD54F).copy(alpha = alpha), Offset(cx + 0.6f * s, cy - 2.2f * s), Offset(cx - 0.6f * s, cy + 1.0f * s), 0.85f * s, StrokeCap.Round)
        drawLine(Color(0xFF4FC3F7).copy(alpha = alpha), Offset(cx + 2.6f * s, cy - 1.8f * s), Offset(cx + 4.2f * s, cy - 0.6f * s), 0.9f * s, StrokeCap.Round)
        drawLine(Color(0xFF4FC3F7).copy(alpha = alpha), Offset(cx + 4.2f * s, cy - 0.6f * s), Offset(cx + 2.6f * s, cy + 0.6f * s), 0.9f * s, StrokeCap.Round)
        drawRoundRect(Color(0xFFCFD8DC).copy(alpha = alpha), Offset(cx - 9.0f * s, cy + 3.8f * s), Size(18.0f * s, 1.8f * s), CornerRadius(0.9f * s, 0.9f * s))
    }

    /**
     * Graceful golden Ganesha silhouette emblem with crown, trunk & halo.
     */
    fun DrawScope.drawSmoothGaneshEmblem(cx: Float, cy: Float, s: Float, alpha: Float, path: Path) {
        val gold = Color(0xFFFFD54F).copy(alpha = alpha)
        val amber = Color(0xFFFF8F00).copy(alpha = alpha * 0.9f)
        // Ears
        drawOval(amber, Offset(cx - 10.2f * s, cy - 5.2f * s), Size(6.4f * s, 8.6f * s))
        drawOval(amber, Offset(cx + 3.8f * s, cy - 5.2f * s), Size(6.4f * s, 8.6f * s))
        // Crown (mukut)
        path.reset()
        path.moveTo(cx - 4.2f * s, cy - 6.0f * s)
        path.lineTo(cx, cy - 12.8f * s)
        path.lineTo(cx + 4.2f * s, cy - 6.0f * s)
        path.close()
        drawPath(path, gold)
        // Head
        drawCircle(gold, 5.2f * s, Offset(cx, cy - 1.6f * s))
        // Tilak mark
        drawLine(Color(0xFFD50000).copy(alpha = alpha), Offset(cx, cy - 5.0f * s), Offset(cx, cy - 2.6f * s), 1.0f * s, StrokeCap.Round)
        // Curved trunk
        path.reset()
        path.moveTo(cx, cy - 0.6f * s)
        path.cubicTo(cx - 0.4f * s, cy + 4.6f * s, cx + 4.8f * s, cy + 6.8f * s, cx + 3.6f * s, cy + 10.2f * s)
        drawPath(path, gold, style = Stroke(width = 2.6f * s, cap = StrokeCap.Round))
        drawCircle(amber, 1.0f * s, Offset(cx + 3.4f * s, cy + 10.4f * s))
    }

    /**
     * Graceful serene Shiva Trishul + crescent moon + cosmic aura emblem.
     */
    fun DrawScope.drawSmoothShivaEmblem(cx: Float, cy: Float, s: Float, alpha: Float, path: Path, cutPath: Path) {
        val silver = Color(0xFFE8EAF6).copy(alpha = alpha)
        val indigo = Color(0xFF9FA8DA).copy(alpha = alpha)
        // Central Trishul shaft
        drawLine(silver, Offset(cx, cy - 12.5f * s), Offset(cx, cy + 11.5f * s), 1.6f * s, StrokeCap.Round)
        // Side curved prongs
        path.reset()
        path.moveTo(cx - 6.2f * s, cy - 8.6f * s)
        path.quadraticTo(cx - 6.4f * s, cy - 2.4f * s, cx, cy - 2.0f * s)
        path.quadraticTo(cx + 6.4f * s, cy - 2.4f * s, cx + 6.2f * s, cy - 8.6f * s)
        drawPath(path, silver, style = Stroke(width = 1.5f * s, cap = StrokeCap.Round))
        // Prong tips
        drawCircle(silver, 1.0f * s, Offset(cx, cy - 12.8f * s))
        // Damaru hourglass accent
        path.reset()
        path.moveTo(cx - 3.6f * s, cy + 2.0f * s)
        path.lineTo(cx + 3.6f * s, cy + 5.6f * s)
        path.lineTo(cx - 3.6f * s, cy + 5.6f * s)
        path.lineTo(cx + 3.6f * s, cy + 2.0f * s)
        path.close()
        drawPath(path, indigo)
        // Delicate crescent moon beside tip
        drawSmoothCrescentMoon(cx + 8.8f * s, cy - 9.0f * s, 3.0f * s, alpha * 0.90f, path, cutPath)
    }

    fun DrawScope.drawSmoothRakhiMedallion(cx: Float, cy: Float, r: Float, alpha: Float) {
        drawCircle(Color(0xFFE91E63).copy(alpha = alpha), r, Offset(cx, cy))
        drawCircle(Color(0xFFFFCA28).copy(alpha = alpha), r * 0.68f, Offset(cx, cy), style = Stroke(width = 1.4.dp.toPx()))
        for (k in 0 until 8) {
            val a = k * (PI.toFloat() / 4f)
            drawCircle(Color.White.copy(alpha = 0.92f * alpha), r * 0.14f, Offset(cx + cos(a) * r * 0.68f, cy + sin(a) * r * 0.68f))
        }
        drawCircle(Color(0xFFFFF59D).copy(alpha = alpha), r * 0.28f, Offset(cx, cy))
    }
}
