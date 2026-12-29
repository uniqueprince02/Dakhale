package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Celebration
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AppSettings
import com.example.model.HomeEffectMode
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

const val NEW_YEAR_TARGET_YEAR = 2027
private const val NEW_YEAR_PARTICLE_COUNT = 34
private const val NEW_YEAR_PARTICLE_COUNT_LIGHT = 18

private val ObsidianBase = Color(0xFF07060D)
private val ObsidianPurple = Color(0xFF160E27)
private val ObsidianMid = Color(0xFF0D0A16)
private val GoldBright = Color(0xFFFFE57F)
private val GoldPrimary = Color(0xFFFFC947)
private val GoldDeep = Color(0xFFD9951A)
private val GoldChampagne = Color(0xFFFFF3C4)
private val RoyalPurpleGlow = Color(0xFF8C52FF)
private val SoftViolet = Color(0xFFB388FF)
private val WarmCream = Color(0xFFF9F4E8)
private val MutedLavender = Color(0xFFCFC6E8)

data class NewYearCountdownState(
    val targetYear: Int,
    val isCelebration: Boolean,
    val days: Long,
    val hours: Long,
    val minutes: Long,
    val seconds: Long
)

fun computeNewYearCountdown(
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

fun shouldShowNewYear2027Card(
    activeDate: LocalDate,
    settings: AppSettings,
    previewThemeId: String?,
    targetYear: Int = NEW_YEAR_TARGET_YEAR
): Boolean {
    if (previewThemeId == "new_year") {
        return true
    }
    if (settings.homeEffectMode == HomeEffectMode.OFF) {
        return false
    }
    if (settings.dismissedNewYearYear == targetYear) {
        return false
    }
    if (settings.homeEffectMode == HomeEffectMode.PINNED && settings.homePinnedThemeId == "new_year") {
        return true
    }
    if (!settings.homeEffectFestivalsEnabled) {
        return false
    }
    val windowStart = LocalDate.of(targetYear - 1, 12, 29)
    val windowEnd = LocalDate.of(targetYear, 1, 2)
    return !activeDate.isBefore(windowStart) && !activeDate.isAfter(windowEnd)
}

/**
 * Pre-allocated flat arrays for zero-allocation particle & confetti animation.
 */
private class NewYearParticleField(capacity: Int = NEW_YEAR_PARTICLE_COUNT) {
    val x = FloatArray(capacity)
    val y = FloatArray(capacity)
    val vx = FloatArray(capacity)
    val vy = FloatArray(capacity)
    val size = FloatArray(capacity)
    val phase = FloatArray(capacity)
    val isConfetti = BooleanArray(capacity)
    val colorSlot = IntArray(capacity)

    init {
        for (i in 0 until capacity) {
            val h1 = hashUnit(i * 19 + 7, 11)
            val h2 = hashUnit(i * 37 + 13, 23)
            val h3 = hashUnit(i * 53 + 29, 31)
            val h4 = hashUnit(i * 71 + 41, 47)
            x[i] = h1
            y[i] = h2
            phase[i] = h3 * (2f * PI.toFloat())
            isConfetti[i] = i % 3 == 0
            colorSlot[i] = i % 4
            if (isConfetti[i]) {
                vx[i] = (h3 - 0.5f) * 0.025f
                vy[i] = 0.055f + h4 * 0.048f
                size[i] = 2.6f + h3 * 2.4f
            } else {
                vx[i] = (h3 - 0.5f) * 0.012f
                vy[i] = -(0.014f + h4 * 0.022f)
                size[i] = 1.4f + h3 * 2.1f
            }
        }
    }

    fun step(dtSec: Float, activeCount: Int) {
        val dt = dtSec.coerceIn(0f, 0.06f)
        val count = activeCount.coerceAtMost(x.size)
        for (i in 0 until count) {
            phase[i] = (phase[i] + dt * 2.1f) % (2f * PI.toFloat())
            val sway = sin(phase[i]) * if (isConfetti[i]) 0.020f else 0.008f
            var nx = x[i] + (vx[i] + sway) * dt
            var ny = y[i] + vy[i] * dt
            if (nx < -0.04f) nx += 1.08f else if (nx > 1.04f) nx -= 1.08f
            if (ny < -0.06f) ny += 1.12f else if (ny > 1.06f) ny -= 1.12f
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewYear2027Card(
    activeDate: LocalDate,
    isDark: Boolean,
    isVisible: Boolean,
    isLifecycleResumed: Boolean,
    reduceMotion: Boolean,
    reduceTransparency: Boolean,
    isLightQuality: Boolean,
    previewSecondsRemaining: Int = 0,
    onCancelPreview: () -> Unit = {},
    onDismiss: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(26.dp)
    val particleField = remember { NewYearParticleField() }
    val activeParticleCount = if (isLightQuality) NEW_YEAR_PARTICLE_COUNT_LIGHT else NEW_YEAR_PARTICLE_COUNT
    val animateFx = isVisible && isLifecycleResumed && !reduceMotion

    // Entrance fade-in and subtle scale
    val entranceAlpha = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val entranceScale = remember { Animatable(if (reduceMotion) 1f else 0.94f) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            entranceAlpha.snapTo(1f)
            entranceScale.snapTo(1f)
        } else {
            entranceAlpha.animateTo(1f, tween(durationMillis = 520, easing = FastOutSlowInEasing))
        }
    }
    LaunchedEffect(reduceMotion) {
        if (!reduceMotion) {
            entranceScale.animateTo(1f, tween(durationMillis = 580, easing = FastOutSlowInEasing))
        }
    }

    // Single lightweight animation ticker for border glow, shimmer, fireworks, and particles
    var elapsedSec by remember { mutableFloatStateOf(if (reduceMotion) 1.4f else 0f) }
    LaunchedEffect(animateFx, isLightQuality) {
        if (!animateFx) {
            if (reduceMotion) elapsedSec = 1.4f
            return@LaunchedEffect
        }
        var lastFrameNs = 0L
        var accumSec = 0f
        val minStepSec = if (isLightQuality) 1f / 24f else 1f / 45f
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
                        elapsedSec += stepDt
                        particleField.step(stepDt, activeParticleCount)
                    }
                }
            }
        }
    }

    // Live countdown ticker (1 Hz, pauses when backgrounded or off-screen)
    var nowEpochMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(isVisible, isLifecycleResumed, activeDate) {
        nowEpochMs = System.currentTimeMillis()
        while (isVisible && isLifecycleResumed) {
            delay(1000L)
            nowEpochMs = System.currentTimeMillis()
        }
    }

    val zoneId = remember { ZoneId.systemDefault() }
    val realToday = remember(nowEpochMs, zoneId) {
        ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(nowEpochMs), zoneId).toLocalDate()
    }
    val effectiveNow = remember(nowEpochMs, activeDate, realToday, zoneId) {
        val live = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(nowEpochMs), zoneId)
        if (activeDate != realToday) {
            // Honor debug date override cleanly for testing Dec 29–31 vs Jan 1–2
            LocalDateTime.of(activeDate, live.toLocalTime()).atZone(zoneId)
        } else {
            live
        }
    }
    val countdown = remember(effectiveNow) {
        computeNewYearCountdown(effectiveNow, NEW_YEAR_TARGET_YEAR)
    }

    val density = LocalDensity.current.density
    val borderPhase = if (reduceMotion) 0.25f else (elapsedSec * 0.22f) % 1f
    val borderBrush = Brush.linearGradient(
        colors = listOf(
            GoldBright.copy(alpha = 0.88f),
            RoyalPurpleGlow.copy(alpha = 0.56f),
            GoldPrimary.copy(alpha = 0.92f),
            SoftViolet.copy(alpha = 0.45f),
            GoldChampagne.copy(alpha = 0.82f)
        ),
        start = Offset(x = (-60f + 280f * borderPhase) * density, y = 0f),
        end = Offset(x = (160f + 280f * borderPhase) * density, y = 220f * density)
    )

    val shimmerShift = if (reduceMotion) 0.42f else ((elapsedSec * 0.36f) % 1.4f) - 0.2f
    val yearShimmerBrush = Brush.linearGradient(
        colors = listOf(
            GoldDeep,
            GoldPrimary,
            Color.White,
            GoldBright,
            GoldDeep
        ),
        start = Offset(x = (shimmerShift * 210f - 55f) * density, y = 0f),
        end = Offset(x = (shimmerShift * 210f + 85f) * density, y = 60f * density)
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = entranceAlpha.value
                scaleX = entranceScale.value
                scaleY = entranceScale.value
            }
            .shadow(
                elevation = if (isDark) 14.dp else 10.dp,
                shape = cardShape,
                ambientColor = RoyalPurpleGlow.copy(alpha = 0.45f),
                spotColor = GoldPrimary.copy(alpha = if (isDark) 0.32f else 0.22f)
            )
            .clip(cardShape)
            .background(
                brush = Brush.verticalGradient(
                    colors = if (reduceTransparency) {
                        listOf(ObsidianBase, ObsidianMid, ObsidianBase)
                    } else {
                        listOf(ObsidianBase, ObsidianPurple.copy(alpha = 0.94f), ObsidianBase)
                    }
                )
            )
            .border(width = 1.6.dp, brush = borderBrush, shape = cardShape)
            .testTag("new_year_2027_card")
    ) {
        // Animated ambient light, fireworks bursts, golden particles, and subtle falling confetti
        Canvas(
            modifier = Modifier
                .matchParentSize()
                .clearAndSetSemantics { }
        ) {
            val w = size.width
            val h = size.height
            if (w <= 2f || h <= 2f) return@Canvas

            val pulse = if (reduceMotion) 0.9f else 0.80f + 0.20f * sin(elapsedSec * 1.4f)

            // Subtle background aurora light orbs (gold + royal purple)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        GoldPrimary.copy(alpha = 0.22f * pulse),
                        GoldDeep.copy(alpha = 0.08f * pulse),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.5f, h * 0.42f),
                    radius = (maxOf(w, h) * 0.56f).coerceAtLeast(1f)
                ),
                radius = (maxOf(w, h) * 0.56f).coerceAtLeast(1f),
                center = Offset(w * 0.5f, h * 0.42f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        RoyalPurpleGlow.copy(alpha = 0.24f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.14f, h * 0.18f),
                    radius = (minOf(w, h) * 0.65f).coerceAtLeast(1f)
                ),
                radius = (minOf(w, h) * 0.65f).coerceAtLeast(1f),
                center = Offset(w * 0.14f, h * 0.18f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        SoftViolet.copy(alpha = 0.16f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.88f, h * 0.82f),
                    radius = (minOf(w, h) * 0.60f).coerceAtLeast(1f)
                ),
                radius = (minOf(w, h) * 0.60f).coerceAtLeast(1f),
                center = Offset(w * 0.88f, h * 0.82f)
            )

            // Diagonal frosted glass sheen
            val sheenShift = if (reduceMotion) 0f else sin(elapsedSec * 0.6f) * w * 0.08f
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.09f),
                        Color.Transparent,
                        GoldBright.copy(alpha = 0.05f),
                        Color.Transparent
                    ),
                    start = Offset(sheenShift, 0f),
                    end = Offset(w * 0.9f + sheenShift, h)
                ),
                cornerRadius = CornerRadius(26.dp.toPx(), 26.dp.toPx())
            )

            // Small staggered fireworks bursts behind card content
            val s = 1.dp.toPx().coerceAtLeast(1f)
            drawFireworkBurst(
                cx = w * 0.18f,
                cy = h * 0.24f,
                progress = if (reduceMotion) 0.55f else (elapsedSec * 0.34f) % 1f,
                maxRadius = (36f * s).coerceAtLeast(8f),
                densityScale = s,
                primary = GoldBright,
                secondary = SoftViolet
            )
            drawFireworkBurst(
                cx = w * 0.82f,
                cy = h * 0.22f,
                progress = if (reduceMotion) 0.38f else (elapsedSec * 0.31f + 0.42f) % 1f,
                maxRadius = (32f * s).coerceAtLeast(8f),
                densityScale = s,
                primary = GoldChampagne,
                secondary = GoldPrimary
            )
            if (!isLightQuality) {
                drawFireworkBurst(
                    cx = w * 0.80f,
                    cy = h * 0.78f,
                    progress = if (reduceMotion) 0.68f else (elapsedSec * 0.27f + 0.72f) % 1f,
                    maxRadius = (26f * s).coerceAtLeast(8f),
                    densityScale = s,
                    primary = SoftViolet,
                    secondary = GoldBright
                )
            }

            // Floating golden particles + subtle falling confetti
            for (i in 0 until activeParticleCount) {
                val px = particleField.x[i] * w
                val py = particleField.y[i] * h
                val twinkle = if (reduceMotion) 0.72f else (0.45f + 0.55f * sin(elapsedSec * 2.8f + particleField.phase[i]))
                val color = when (particleField.colorSlot[i]) {
                    0 -> GoldBright
                    1 -> GoldPrimary
                    2 -> GoldChampagne
                    else -> SoftViolet
                }
                val sz = particleField.size[i] * s
                if (particleField.isConfetti[i]) {
                    rotate(
                        degrees = if (reduceMotion) i * 27f else elapsedSec * 72f + i * 31f,
                        pivot = Offset(px, py)
                    ) {
                        drawRoundRect(
                            color = color.copy(alpha = (0.58f * twinkle).coerceIn(0f, 1f)),
                            topLeft = Offset(px - sz * 1.1f, py - sz * 0.42f),
                            size = Size(sz * 2.2f, sz * 0.84f),
                            cornerRadius = CornerRadius(sz * 0.3f, sz * 0.3f)
                        )
                    }
                } else {
                    drawCircle(
                        color = color.copy(alpha = (0.70f * twinkle).coerceIn(0f, 1f)),
                        radius = sz * 0.62f,
                        center = Offset(px, py)
                    )
                }
            }
        }

        // Foreground glass card content
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isCompact = maxWidth < 320.dp
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isCompact) 16.dp else 22.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top bar: Celebration status pill + 48dp dismiss button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        color = Color(0xFF1A142B).copy(alpha = 0.78f),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.46f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (countdown.isCelebration) {
                                    Icons.Outlined.Celebration
                                } else {
                                    Icons.Outlined.AutoAwesome
                                },
                                contentDescription = null,
                                tint = GoldBright,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (countdown.isCelebration) {
                                    "NEW YEAR 2027"
                                } else {
                                    "COUNTDOWN TO 2027"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                                color = GoldBright,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(
                        onClick = { onDismiss(NEW_YEAR_TARGET_YEAR) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("new_year_2027_dismiss_button")
                            .semantics { contentDescription = "Dismiss New Year 2027 celebration card" }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.10f))
                                .border(1.dp, GoldPrimary.copy(alpha = 0.30f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = null,
                                tint = WarmCream.copy(alpha = 0.88f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                if (previewSecondsRemaining > 0) {
                    Spacer(Modifier.height(4.dp))
                    Surface(
                        color = Color.Black.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, GoldBright.copy(alpha = 0.50f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onCancelPreview)
                            .testTag("home_theme_preview_badge")
                    ) {
                        Text(
                            text = "Preview ends in ${previewSecondsRemaining}s · Tap to close",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = GoldChampagne,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }

                Spacer(Modifier.height(2.dp))

                // Large glowing golden 2027 numeral with soft halo
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "2027",
                        style = TextStyle(
                            fontSize = if (isCompact) 48.sp else 58.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 4.sp,
                            color = GoldPrimary.copy(alpha = 0.24f)
                        ),
                        modifier = Modifier
                            .graphicsLayer {
                                val glowScale = if (reduceMotion) 1.03f else 1.02f + 0.025f * sin(elapsedSec * 1.8f)
                                scaleX = glowScale
                                scaleY = glowScale
                            }
                            .clearAndSetSemantics { }
                    )
                    Text(
                        text = "2027",
                        style = TextStyle(
                            fontSize = if (isCompact) 48.sp else 58.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 4.sp,
                            brush = yearShimmerBrush
                        ),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("new_year_2027_year_text")
                    )
                }

                Spacer(Modifier.height(4.dp))

                Text(
                    text = "Welcome to a New Beginning!",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = WarmCream,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("new_year_2027_heading")
                )

                Spacer(Modifier.height(4.dp))

                Text(
                    text = "Make every moment and document count.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedLavender,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("new_year_2027_subtitle")
                )

                Spacer(Modifier.height(14.dp))

                // Dynamic footer: live countdown before Jan 1, or Happy New Year 2027! on/after Jan 1
                if (countdown.isCelebration) {
                    Surface(
                        color = GoldPrimary.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, GoldBright.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .semantics { liveRegion = LiveRegionMode.Polite }
                            .testTag("new_year_2027_celebration_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Celebration,
                                contentDescription = null,
                                tint = GoldBright,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Happy New Year 2027!",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = GoldBright,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("new_year_2027_countdown_row")
                    ) {
                        CountdownUnitPill(value = countdown.days, label = "Days")
                        CountdownUnitPill(value = countdown.hours, label = "Hours")
                        CountdownUnitPill(value = countdown.minutes, label = "Mins")
                        CountdownUnitPill(value = countdown.seconds, label = "Secs")
                    }
                }
            }
        }
    }
}

@Composable
private fun CountdownUnitPill(
    value: Long,
    label: String
) {
    val formatted = value.toString().padStart(2, '0')
    Surface(
        color = Color(0xFF191428).copy(alpha = 0.80f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.36f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = formatted,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFeatureSettings = "tnum"
                ),
                fontWeight = FontWeight.Bold,
                color = GoldBright,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MutedLavender,
                maxLines = 1
            )
        }
    }
}

private fun DrawScope.drawFireworkBurst(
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
    val fade = when {
        p < 0.14f -> p / 0.14f
        else -> ((1f - p) / 0.86f).coerceIn(0f, 1f)
    }
    if (fade <= 0.02f) return

    val rayCount = 10
    val outerR = (maxRadius * eased).coerceAtLeast(1f)
    val innerR = (outerR * 0.42f).coerceAtLeast(0.5f)
    val strokeW = (1.35f * densityScale * (1f - p * 0.45f)).coerceAtLeast(0.9f)

    for (k in 0 until rayCount) {
        val angle = k * (2f * PI.toFloat() / rayCount) + 0.18f
        val dx = cos(angle)
        val dy = sin(angle)
        val col = if (k % 2 == 0) primary else secondary
        drawLine(
            color = col.copy(alpha = (0.58f * fade).coerceIn(0f, 1f)),
            start = Offset(cx + dx * innerR, cy + dy * innerR),
            end = Offset(cx + dx * outerR, cy + dy * outerR),
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )
        drawCircle(
            color = Color.White.copy(alpha = (0.68f * fade).coerceIn(0f, 1f)),
            radius = (1.45f * densityScale * (1f - p * 0.35f)).coerceAtLeast(0.9f),
            center = Offset(cx + dx * outerR, cy + dy * outerR)
        )
    }
}
