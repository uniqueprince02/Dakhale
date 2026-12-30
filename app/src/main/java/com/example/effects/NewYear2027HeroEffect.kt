package com.example.effects

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal const val NEW_YEAR_TARGET_YEAR = 2027

internal data class NewYearCountdownState(
    val targetYear: Int,
    val isCelebration: Boolean,
    val days: Long,
    val hours: Long,
    val minutes: Long,
    val seconds: Long
)

internal fun computeNewYearCountdown(
    now: ZonedDateTime,
    targetYear: Int = NEW_YEAR_TARGET_YEAR
): NewYearCountdownState {
    val targetStart = LocalDate.of(targetYear, 1, 1).atStartOfDay(now.zone)
    if (!now.isBefore(targetStart)) {
        return NewYearCountdownState(
            targetYear = targetYear,
            isCelebration = true,
            days = 0L,
            hours = 0L,
            minutes = 0L,
            seconds = 0L
        )
    }
    val totalSeconds = Duration.between(now, targetStart).seconds.coerceAtLeast(0L)
    val days = totalSeconds / 86_400L
    val hours = (totalSeconds % 86_400L) / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return NewYearCountdownState(
        targetYear = targetYear,
        isCelebration = false,
        days = days,
        hours = hours,
        minutes = minutes,
        seconds = seconds
    )
}

internal fun shouldActivateNewYear2027Hero(
    activeThemeId: String?,
    isPreview: Boolean,
    dismissedNewYearYear: Int,
    targetYear: Int = NEW_YEAR_TARGET_YEAR
): Boolean {
    if (activeThemeId != "new_year") return false
    if (isPreview) return true
    return dismissedNewYearYear != targetYear
}

internal object NewYear2027Palette {
    val DeepBlack = Color(0xFF05060F)
    val MidnightNavy = Color(0xFF0D132B)
    val DeepPurpleTint = Color(0xFF1A1032)
    val GoldBright = Color(0xFFFFE57F)
    val GoldPrimary = Color(0xFFFFC947)
    val GoldWarm = Color(0xFFF5B942)
    val GoldChampagne = Color(0xFFFFF3C4)
    val GoldDeep = Color(0xFFD9951A)
    val RoyalPurple = Color(0xFF8C52FF)
    val SoftViolet = Color(0xFFB388FF)
    val HeadingIvory = Color(0xFFFFF8E6)
    val SubtitleLavender = Color(0xFFD5D2EA)
    val ButtonInk = Color(0xFF14111E)
}

private const val MAX_NEW_YEAR_PARTICLES = 24
private const val LIGHT_NEW_YEAR_PARTICLES = 12
private const val STATIC_REDUCED_MOTION_SEC = 1.65f

/**
 * Pre-allocated flat arrays for lightweight floating golden particles inside the existing hero card.
 */
internal class NewYear2027ParticleField(capacity: Int = MAX_NEW_YEAR_PARTICLES) {
    val x = FloatArray(capacity)
    val y = FloatArray(capacity)
    val vx = FloatArray(capacity)
    val vy = FloatArray(capacity)
    val radiusDp = FloatArray(capacity)
    val phase = FloatArray(capacity)
    val colorSlot = IntArray(capacity)

    init {
        for (i in 0 until capacity) {
            val h1 = hashUnit(i * 19 + 7, 11)
            val h2 = hashUnit(i * 37 + 13, 23)
            val h3 = hashUnit(i * 53 + 29, 31)
            val h4 = hashUnit(i * 71 + 41, 47)
            x[i] = h1
            y[i] = h2
            vx[i] = (h3 - 0.5f) * 0.010f
            vy[i] = -(0.014f + h4 * 0.020f)
            radiusDp[i] = 1.1f + h3 * 1.9f
            phase[i] = h4 * (2f * PI.toFloat())
            colorSlot[i] = i % 4
        }
    }

    fun step(dtSec: Float, activeCount: Int) {
        val dt = dtSec.coerceIn(0f, 0.06f)
        val count = activeCount.coerceAtMost(x.size)
        for (i in 0 until count) {
            phase[i] = (phase[i] + dt * 1.9f) % (2f * PI.toFloat())
            val sway = sin(phase[i]) * 0.006f
            var nx = x[i] + (vx[i] + sway) * dt
            var ny = y[i] + vy[i] * dt
            if (nx < -0.04f) nx += 1.08f else if (nx > 1.04f) nx -= 1.08f
            if (ny < -0.05f) ny += 1.10f else if (ny > 1.05f) ny -= 1.10f
            x[i] = nx
            y[i] = ny
        }
    }

    private fun hashUnit(seed: Int, salt: Int): Float {
        var v = seed xor (salt * 0x45d9f3b)
        v = ((v ushr 16) xor v) * 0x45d9f3b
        v = ((v ushr 16) xor v) * 0x45d9f3b
        v = (v ushr 16) xor v
        return ((v and 0x7FFFFFFF) % 10000) / 10000f
    }
}

/**
 * Single lightweight frame clock shared across the New Year 2027 hero card layers.
 * Automatically pauses when the card scrolls off-screen or the app is backgrounded,
 * and stays static when Android Reduce Motion is enabled.
 */
@Composable
internal fun rememberNewYear2027ClockState(
    isActive: Boolean,
    reduceMotion: Boolean,
    isLightQuality: Boolean,
    particleField: NewYear2027ParticleField
): State<Float> {
    val elapsedSec = remember { mutableFloatStateOf(if (reduceMotion) STATIC_REDUCED_MOTION_SEC else 0f) }
    val activeCount = if (isLightQuality) LIGHT_NEW_YEAR_PARTICLES else MAX_NEW_YEAR_PARTICLES
    val shouldAnimate = isActive && !reduceMotion

    LaunchedEffect(shouldAnimate, reduceMotion, isLightQuality) {
        if (reduceMotion) {
            elapsedSec.floatValue = STATIC_REDUCED_MOTION_SEC
            return@LaunchedEffect
        }
        if (!shouldAnimate) {
            return@LaunchedEffect
        }
        var lastFrameNs = 0L
        var accumSec = 0f
        val minStepSec = if (isLightQuality) 1f / 24f else 1f / 40f
        while (true) {
            withFrameNanos { frameNs ->
                if (lastFrameNs == 0L) {
                    lastFrameNs = frameNs
                } else {
                    val dt = (frameNs - lastFrameNs) / 1_000_000_000f
                    lastFrameNs = frameNs
                    accumSec += dt
                    if (accumSec >= minStepSec) {
                        val stepDt = accumSec
                        accumSec = 0f
                        elapsedSec.floatValue += stepDt
                        particleField.step(stepDt, activeCount)
                    }
                }
            }
        }
    }
    return elapsedSec
}

/**
 * Draws the dark black/navy glassmorphism surface, soft animated golden/purple aurora light,
 * subtle corner fireworks bursts, floating golden particles, perimeter sparkles,
 * and smooth shimmering gold-purple border directly inside the existing Open any document card.
 */
@Composable
internal fun NewYear2027HeroBackdrop(
    elapsedSecState: State<Float>,
    particleField: NewYear2027ParticleField,
    reduceMotion: Boolean,
    reduceTransparency: Boolean,
    isLightQuality: Boolean,
    cornerRadiusDp: Dp = 28.dp,
    modifier: Modifier = Modifier
) {
    val activeCount = if (isLightQuality) LIGHT_NEW_YEAR_PARTICLES else MAX_NEW_YEAR_PARTICLES
    val sparklePath = remember { Path() }
    val density = LocalDensity.current.density

    Canvas(
        modifier = modifier.clearAndSetSemantics { }
    ) {
        val w = size.width
        val h = size.height
        if (w <= 2f || h <= 2f) return@Canvas

        val t = elapsedSecState.value
        val r = cornerRadiusDp.toPx()
        val cr = CornerRadius(r, r)

        // 1. Dark black / midnight navy glassmorphism background
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = if (reduceTransparency) {
                    listOf(
                        NewYear2027Palette.DeepBlack,
                        NewYear2027Palette.MidnightNavy,
                        NewYear2027Palette.DeepBlack
                    )
                } else {
                    listOf(
                        NewYear2027Palette.DeepBlack,
                        NewYear2027Palette.MidnightNavy.copy(alpha = 0.96f),
                        NewYear2027Palette.DeepPurpleTint.copy(alpha = 0.95f),
                        NewYear2027Palette.DeepBlack
                    )
                }
            ),
            cornerRadius = cr
        )

        // 2. Soft animated golden ambient light & subtle royal purple corner nebulae
        val pulse = if (reduceMotion) 0.90f else 0.78f + 0.22f * sin(t * 1.15f)
        val goldCenterX = w * (0.50f + if (reduceMotion) 0f else 0.08f * sin(t * 0.42f))
        val goldCenterY = h * 0.30f
        val goldRadius = (maxOf(w, h) * 0.62f).coerceAtLeast(1f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    NewYear2027Palette.GoldPrimary.copy(alpha = (0.20f * pulse).coerceIn(0f, 1f)),
                    NewYear2027Palette.GoldDeep.copy(alpha = (0.07f * pulse).coerceIn(0f, 1f)),
                    Color.Transparent
                ),
                center = Offset(goldCenterX, goldCenterY),
                radius = goldRadius
            ),
            radius = goldRadius,
            center = Offset(goldCenterX, goldCenterY)
        )

        val purpleRadius = (minOf(w, h) * 0.78f).coerceAtLeast(1f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    NewYear2027Palette.RoyalPurple.copy(alpha = 0.24f),
                    Color.Transparent
                ),
                center = Offset(w * 0.10f, h * 0.18f),
                radius = purpleRadius
            ),
            radius = purpleRadius,
            center = Offset(w * 0.10f, h * 0.18f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    NewYear2027Palette.SoftViolet.copy(alpha = 0.17f),
                    Color.Transparent
                ),
                center = Offset(w * 0.92f, h * 0.84f),
                radius = (minOf(w, h) * 0.68f).coerceAtLeast(1f)
            ),
            radius = (minOf(w, h) * 0.68f).coerceAtLeast(1f),
            center = Offset(w * 0.92f, h * 0.84f)
        )

        // Subtle diagonal glass reflection sheen
        if (!reduceTransparency) {
            val sheenOffset = if (reduceMotion) 0f else sin(t * 0.55f) * w * 0.08f
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.08f),
                        Color.Transparent,
                        NewYear2027Palette.GoldBright.copy(alpha = 0.05f),
                        Color.Transparent
                    ),
                    start = Offset(sheenOffset, 0f),
                    end = Offset(w * 0.88f + sheenOffset, h)
                ),
                cornerRadius = cr
            )
        }

        // 3. Decorative small fireworks bursts in the card's corners behind the content
        drawCornerFireworkBurst(
            cx = w * 0.11f,
            cy = h * 0.17f,
            progress = if (reduceMotion) 0.52f else (t * 0.30f) % 1f,
            maxRadius = (30f * density).coerceAtLeast(10f),
            densityScale = density,
            primary = NewYear2027Palette.GoldBright,
            secondary = NewYear2027Palette.SoftViolet
        )
        drawCornerFireworkBurst(
            cx = w * 0.89f,
            cy = h * 0.17f,
            progress = if (reduceMotion) 0.36f else (t * 0.28f + 0.44f) % 1f,
            maxRadius = (28f * density).coerceAtLeast(10f),
            densityScale = density,
            primary = NewYear2027Palette.GoldChampagne,
            secondary = NewYear2027Palette.GoldPrimary
        )
        if (!isLightQuality) {
            drawCornerFireworkBurst(
                cx = w * 0.10f,
                cy = h * 0.84f,
                progress = if (reduceMotion) 0.64f else (t * 0.24f + 0.72f) % 1f,
                maxRadius = (22f * density).coerceAtLeast(8f),
                densityScale = density,
                primary = NewYear2027Palette.SoftViolet,
                secondary = NewYear2027Palette.GoldBright
            )
            drawCornerFireworkBurst(
                cx = w * 0.90f,
                cy = h * 0.83f,
                progress = if (reduceMotion) 0.46f else (t * 0.26f + 0.19f) % 1f,
                maxRadius = (24f * density).coerceAtLeast(8f),
                densityScale = density,
                primary = NewYear2027Palette.GoldPrimary,
                secondary = NewYear2027Palette.GoldChampagne
            )
        }

        // 4. Floating golden particles inside the card
        for (i in 0 until activeCount) {
            val px = particleField.x[i] * w
            val py = particleField.y[i] * h
            val twinkle = if (reduceMotion) {
                0.70f
            } else {
                0.38f + 0.62f * sin(t * 2.5f + particleField.phase[i])
            }
            val color = when (particleField.colorSlot[i]) {
                0 -> NewYear2027Palette.GoldBright
                1 -> NewYear2027Palette.GoldPrimary
                2 -> NewYear2027Palette.GoldChampagne
                else -> NewYear2027Palette.SoftViolet
            }
            val rad = particleField.radiusDp[i] * density
            drawCircle(
                color = color.copy(alpha = (0.72f * twinkle).coerceIn(0f, 1f)),
                radius = rad,
                center = Offset(px, py)
            )
            if (i % 5 == 0 && twinkle > 0.72f) {
                drawCircle(
                    color = color.copy(alpha = (0.20f * twinkle).coerceIn(0f, 1f)),
                    radius = rad * 2.3f,
                    center = Offset(px, py)
                )
            }
        }

        // 5. Elegant golden sparkles twinkling around the card perimeter
        drawPerimeterSparkles(
            w = w,
            h = h,
            t = t,
            density = density,
            reduceMotion = reduceMotion,
            isLightQuality = isLightQuality,
            sparklePath = sparklePath
        )

        // 6. Subtle inner glass glow rim + smooth shimmering golden & purple glowing border
        val borderPhase = if (reduceMotion) 0.30f else (t * 0.22f) % 1f
        val borderSweepX = (-0.25f + borderPhase * 1.5f) * w
        drawRoundRect(
            color = NewYear2027Palette.GoldPrimary.copy(alpha = 0.12f),
            cornerRadius = cr,
            style = Stroke(width = 5.dp.toPx())
        )
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    NewYear2027Palette.GoldBright.copy(alpha = 0.90f),
                    NewYear2027Palette.RoyalPurple.copy(alpha = 0.58f),
                    NewYear2027Palette.GoldChampagne.copy(alpha = 0.96f),
                    NewYear2027Palette.SoftViolet.copy(alpha = 0.48f),
                    NewYear2027Palette.GoldPrimary.copy(alpha = 0.85f)
                ),
                start = Offset(borderSweepX - w * 0.45f, 0f),
                end = Offset(borderSweepX + w * 0.65f, h)
            ),
            cornerRadius = cr,
            style = Stroke(width = 1.6.dp.toPx())
        )
    }
}

/**
 * Draws occasional twinkling 4-point golden sparkles around the 58dp document icon
 * without altering the icon's size or layout.
 */
@Composable
internal fun NewYear2027IconSparkles(
    elapsedSecState: State<Float>,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val sparklePath = remember { Path() }
    val density = LocalDensity.current.density

    Canvas(modifier = modifier.clearAndSetSemantics { }) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val t = elapsedSecState.value

        // Four subtle sparkle positions positioned right outside the 58dp icon rounded corners
        val offsets = arrayOf(
            floatArrayOf(-34f, -24f, 0.0f, 5.2f),
            floatArrayOf(35f, -22f, 1.8f, 4.6f),
            floatArrayOf(-36f, 20f, 3.4f, 4.0f),
            floatArrayOf(34f, 22f, 4.9f, 5.0f)
        )
        for (i in offsets.indices) {
            val ox = offsets[i][0] * density
            val oy = offsets[i][1] * density
            val phase = offsets[i][2]
            val maxR = offsets[i][3] * density
            // Occasional twinkle pulse: softly fades in, sparkles, and rests
            val rawWave = if (reduceMotion) 0.72f else sin(t * 2.1f + phase)
            val intensity = if (reduceMotion) {
                0.72f
            } else {
                ((rawWave - 0.15f) / 0.85f).coerceIn(0f, 1f)
            }
            if (intensity > 0.05f) {
                val color = if (i % 2 == 0) NewYear2027Palette.GoldBright else NewYear2027Palette.GoldChampagne
                drawFourPointSparkle(
                    path = sparklePath,
                    cx = cx + ox,
                    cy = cy + oy,
                    radius = maxR * (0.45f + 0.55f * intensity),
                    color = color.copy(alpha = (0.90f * intensity).coerceIn(0f, 1f))
                )
            }
        }
    }
}

private fun DrawScope.drawPerimeterSparkles(
    w: Float,
    h: Float,
    t: Float,
    density: Float,
    reduceMotion: Boolean,
    isLightQuality: Boolean,
    sparklePath: Path
) {
    val specs = if (isLightQuality) {
        arrayOf(
            floatArrayOf(0.24f, 0.06f, 0.4f, 4.4f),
            floatArrayOf(0.76f, 0.07f, 2.2f, 4.2f),
            floatArrayOf(0.05f, 0.52f, 3.8f, 3.8f),
            floatArrayOf(0.95f, 0.48f, 5.1f, 3.8f)
        )
    } else {
        arrayOf(
            floatArrayOf(0.24f, 0.06f, 0.4f, 4.6f),
            floatArrayOf(0.56f, 0.04f, 1.9f, 3.6f),
            floatArrayOf(0.78f, 0.07f, 2.7f, 4.4f),
            floatArrayOf(0.04f, 0.46f, 3.6f, 4.0f),
            floatArrayOf(0.96f, 0.42f, 4.8f, 4.2f),
            floatArrayOf(0.27f, 0.94f, 1.2f, 3.8f),
            floatArrayOf(0.73f, 0.94f, 5.5f, 4.0f)
        )
    }
    for (i in specs.indices) {
        val sx = specs[i][0] * w
        val sy = specs[i][1] * h
        val phase = specs[i][2]
        val maxR = specs[i][3] * density
        val wave = if (reduceMotion) 0.72f else (0.20f + 0.80f * ((sin(t * 2.3f + phase) + 1f) * 0.5f))
        val color = if (i % 3 == 1) NewYear2027Palette.SoftViolet else NewYear2027Palette.GoldBright
        drawFourPointSparkle(
            path = sparklePath,
            cx = sx,
            cy = sy,
            radius = maxR * (0.55f + 0.45f * wave),
            color = color.copy(alpha = (0.88f * wave).coerceIn(0f, 1f))
        )
    }
}

private fun DrawScope.drawCornerFireworkBurst(
    cx: Float,
    cy: Float,
    progress: Float,
    maxRadius: Float,
    densityScale: Float,
    primary: Color,
    secondary: Color
) {
    val p = progress.coerceIn(0f, 1f)
    val eased = 1f - (1f - p) * (1f - p) * (1f - p)
    val fade = if (p < 0.14f) p / 0.14f else ((1f - p) / 0.86f).coerceIn(0f, 1f)
    if (fade <= 0.02f) return

    val rayCount = 10
    val outerR = (maxRadius * eased).coerceAtLeast(1f)
    val innerR = (outerR * 0.40f).coerceAtLeast(0.5f)
    val strokeW = (1.2f * densityScale * (1f - p * 0.40f)).coerceAtLeast(0.8f)

    for (k in 0 until rayCount) {
        val angle = k * (2f * PI.toFloat() / rayCount) + 0.16f
        val dx = cos(angle)
        val dy = sin(angle)
        val col = if (k % 2 == 0) primary else secondary
        drawLine(
            color = col.copy(alpha = (0.52f * fade).coerceIn(0f, 1f)),
            start = Offset(cx + dx * innerR, cy + dy * innerR),
            end = Offset(cx + dx * outerR, cy + dy * outerR),
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )
        drawCircle(
            color = Color.White.copy(alpha = (0.62f * fade).coerceIn(0f, 1f)),
            radius = (1.25f * densityScale * (1f - p * 0.35f)).coerceAtLeast(0.8f),
            center = Offset(cx + dx * outerR, cy + dy * outerR)
        )
    }
}

private fun DrawScope.drawFourPointSparkle(
    path: Path,
    cx: Float,
    cy: Float,
    radius: Float,
    color: Color
) {
    val inner = radius * 0.28f
    path.reset()
    path.moveTo(cx, cy - radius)
    path.quadraticTo(cx + inner * 0.3f, cy - inner * 0.3f, cx + radius, cy)
    path.quadraticTo(cx + inner * 0.3f, cy + inner * 0.3f, cx, cy + radius)
    path.quadraticTo(cx - inner * 0.3f, cy + inner * 0.3f, cx - radius, cy)
    path.quadraticTo(cx - inner * 0.3f, cy - inner * 0.3f, cx, cy - radius)
    path.close()
    drawPath(path = path, color = color)
}

/**
 * Compact dynamic label/countdown placed directly beneath the existing
 * "Open any document" heading without adding a separate card or bloating height.
 * Before Jan 1 it ticks live every second (paused when off-screen/backgrounded);
 * on/after Jan 1 it automatically switches to "Happy New Year 2027!".
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NewYear2027InlineBanner(
    activeDate: LocalDate,
    isVisible: Boolean,
    nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
    modifier: Modifier = Modifier
) {
    val zoneId = remember { ZoneId.systemDefault() }
    var nowEpochMs by remember { mutableLongStateOf(nowEpochMsProvider()) }

    val realToday = remember(nowEpochMs, zoneId) {
        ZonedDateTime.ofInstant(Instant.ofEpochMilli(nowEpochMs), zoneId).toLocalDate()
    }
    val effectiveNow = remember(nowEpochMs, activeDate, realToday, zoneId) {
        val live = ZonedDateTime.ofInstant(Instant.ofEpochMilli(nowEpochMs), zoneId)
        if (activeDate != realToday) {
            // Respect debug date override cleanly for verifying Dec 29–31 vs Jan 1–2
            LocalDateTime.of(activeDate, live.toLocalTime()).atZone(zoneId)
        } else {
            live
        }
    }
    val countdown = remember(effectiveNow) {
        computeNewYearCountdown(effectiveNow, NEW_YEAR_TARGET_YEAR)
    }

    LaunchedEffect(isVisible, countdown.isCelebration, activeDate) {
        nowEpochMs = nowEpochMsProvider()
        while (isVisible && !countdown.isCelebration) {
            delay(1000L)
            nowEpochMs = nowEpochMsProvider()
        }
    }

    if (countdown.isCelebration) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = modifier
                .semantics {
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = "Happy New Year 2027!"
                }
                .testTag("home_new_year_2027_label")
        ) {
            Icon(
                imageVector = Icons.Outlined.AutoAwesome,
                contentDescription = null,
                tint = NewYear2027Palette.GoldBright,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = "Happy New Year 2027!",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.35.sp,
                color = NewYear2027Palette.GoldBright,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    } else {
        val dd = countdown.days.toString().padStart(2, '0')
        val hh = countdown.hours.toString().padStart(2, '0')
        val mm = countdown.minutes.toString().padStart(2, '0')
        val ss = countdown.seconds.toString().padStart(2, '0')
        val summary = "New Year 2027 countdown: ${countdown.days} days, ${countdown.hours} hours, ${countdown.minutes} minutes, ${countdown.seconds} seconds"

        Surface(
            color = Color(0xFF171329).copy(alpha = 0.72f),
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, NewYear2027Palette.GoldPrimary.copy(alpha = 0.38f)),
            modifier = modifier
                .semantics { contentDescription = summary }
                .testTag("home_new_year_2027_countdown")
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = NewYear2027Palette.GoldBright,
                    modifier = Modifier
                        .size(12.dp)
                        .align(Alignment.CenterVertically)
                )
                Text(
                    text = "2027 in",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = NewYear2027Palette.SubtitleLavender,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
                Text(
                    text = "${dd}d ${hh}h ${mm}m ${ss}s",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFeatureSettings = "tnum"
                    ),
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.3.sp,
                    color = NewYear2027Palette.GoldBright,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
            }
        }
    }
}

