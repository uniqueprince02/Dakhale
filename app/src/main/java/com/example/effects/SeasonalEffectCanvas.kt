package com.example.effects

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader
import android.os.Build
import android.os.PowerManager
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.effects.DetailedWinterVectorArt.drawBorderEdgeCrack
import com.example.effects.DetailedWinterVectorArt.drawCrystalSnowflake
import com.example.effects.DetailedWinterVectorArt.drawDetailedFish
import com.example.effects.DetailedWinterVectorArt.drawDetailedFishingHole
import com.example.effects.DetailedWinterVectorArt.drawDetailedIceFisher
import com.example.effects.DetailedWinterVectorArt.drawDetailedKite
import com.example.effects.DetailedWinterVectorArt.drawDetailedSkater
import com.example.effects.DetailedWinterVectorArt.drawFineFrostWebs
import com.example.effects.DetailedWinterVectorArt.drawFrostedGlassSheen
import com.example.effects.DetailedWinterVectorArt.drawGlowingGlassRim
import com.example.effects.DetailedWinterVectorArt.drawSmoothBalloon
import com.example.effects.DetailedWinterVectorArt.drawSmoothBird
import com.example.effects.DetailedWinterVectorArt.drawSmoothBirthdayCake
import com.example.effects.DetailedWinterVectorArt.drawSmoothBlossom
import com.example.effects.DetailedWinterVectorArt.drawSmoothButterfly
import com.example.effects.DetailedWinterVectorArt.drawSmoothCloud
import com.example.effects.DetailedWinterVectorArt.drawSmoothCodeLaptop
import com.example.effects.DetailedWinterVectorArt.drawSmoothCozyCabin
import com.example.effects.DetailedWinterVectorArt.drawSmoothCrescentMoon
import com.example.effects.DetailedWinterVectorArt.drawSmoothDiya
import com.example.effects.DetailedWinterVectorArt.drawSmoothElephantSilhouette
import com.example.effects.DetailedWinterVectorArt.drawSmoothFanousLantern
import com.example.effects.DetailedWinterVectorArt.drawSmoothGaneshEmblem
import com.example.effects.DetailedWinterVectorArt.drawSmoothLeaf
import com.example.effects.DetailedWinterVectorArt.drawSmoothMarigold
import com.example.effects.DetailedWinterVectorArt.drawSmoothOpenBook
import com.example.effects.DetailedWinterVectorArt.drawSmoothPaperBoat
import com.example.effects.DetailedWinterVectorArt.drawSmoothPaperLantern
import com.example.effects.DetailedWinterVectorArt.drawSmoothPaperPlane
import com.example.effects.DetailedWinterVectorArt.drawSmoothPetal
import com.example.effects.DetailedWinterVectorArt.drawSmoothPineTree
import com.example.effects.DetailedWinterVectorArt.drawSmoothRakhiMedallion
import com.example.effects.DetailedWinterVectorArt.drawSmoothSacredHalo
import com.example.effects.DetailedWinterVectorArt.drawSmoothSantaSleighAndReindeer
import com.example.effects.DetailedWinterVectorArt.drawSmoothShivaEmblem
import com.example.effects.DetailedWinterVectorArt.drawSmoothSnakeBoat
import com.example.effects.DetailedWinterVectorArt.drawSmoothSnowman
import com.example.effects.DetailedWinterVectorArt.drawStarFlare
import com.example.model.HomeEffectQuality
import com.example.ui.components.GlassAccessibilityPrefs
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private const val MAX_PARTICLE_POOL = 60
private const val INTRO_DURATION_SEC = 0.78f

@Stable
internal data class EffectPowerProfile(
    val isThermallyThrottled: Boolean,
    val isPowerSave: Boolean,
    val effectiveLightMode: Boolean
)

@Composable
internal fun rememberEffectPowerProfile(
    quality: HomeEffectQuality,
    a11y: GlassAccessibilityPrefs
): EffectPowerProfile {
    val context = LocalContext.current
    var isThermalThrottled by remember { mutableStateOf(false) }

    DisposableEffect(context) {
        val powerManager = context.getSystemService(PowerManager::class.java)
        fun refreshThermal() {
            isThermalThrottled = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && powerManager != null) {
                runCatching {
                    powerManager.currentThermalStatus >= PowerManager.THERMAL_STATUS_MODERATE
                }.getOrDefault(false)
            } else {
                false
            }
        }
        refreshThermal()
        val thermalListener = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && powerManager != null) {
            PowerManager.OnThermalStatusChangedListener { status ->
                isThermalThrottled = status >= PowerManager.THERMAL_STATUS_MODERATE
            }.also { listener ->
                runCatching { powerManager.addThermalStatusListener(listener) }
            }
        } else {
            null
        }
        val powerReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                refreshThermal()
            }
        }
        val receiverRegistered = runCatching {
            ContextCompat.registerReceiver(
                context,
                powerReceiver,
                IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            true
        }.getOrDefault(false)
        onDispose {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && thermalListener != null && powerManager != null) {
                runCatching { powerManager.removeThermalStatusListener(thermalListener) }
            }
            if (receiverRegistered) {
                runCatching { context.unregisterReceiver(powerReceiver) }
            }
        }
    }

    val effectiveLight = when (quality) {
        HomeEffectQuality.LIGHT -> true
        HomeEffectQuality.FULL -> false
        HomeEffectQuality.AUTO -> a11y.isPowerSaveMode || isThermalThrottled
    }
    return EffectPowerProfile(
        isThermallyThrottled = isThermalThrottled,
        isPowerSave = a11y.isPowerSaveMode,
        effectiveLightMode = effectiveLight
    )
}

/**
 * Pre-allocated flat primitive arrays so particle updates & drawing trigger ZERO heap allocations per frame.
 */
private class ParticlePool(val capacity: Int = MAX_PARTICLE_POOL) {
    val x = FloatArray(capacity)
    val y = FloatArray(capacity)
    val vx = FloatArray(capacity)
    val vy = FloatArray(capacity)
    val size = FloatArray(capacity)
    val phase = FloatArray(capacity)
    val alpha = FloatArray(capacity)
    val colorSlot = IntArray(capacity)
    var activeCount: Int = 0
    var configuredThemeId: String = ""

    fun configureFor(theme: SeasonalTheme, isLightQuality: Boolean) {
        val targetCount = if (isLightQuality) {
            min(theme.maxParticles / 2, 22)
        } else {
            min(theme.maxParticles, capacity)
        }
        activeCount = targetCount.coerceIn(0, capacity)
        configuredThemeId = theme.id

        for (i in 0 until activeCount) {
            val h1 = hashFloat(i * 17 + theme.id.hashCode(), 1)
            val h2 = hashFloat(i * 31 + theme.id.hashCode(), 2)
            val h3 = hashFloat(i * 47 + theme.id.hashCode(), 3)
            val h4 = hashFloat(i * 61 + theme.id.hashCode(), 4)
            x[i] = h1
            y[i] = h2
            phase[i] = h3 * (2f * PI.toFloat())
            colorSlot[i] = i % 4

            when (theme.particleStyle) {
                ParticleStyle.RAIN -> {
                    vx[i] = -0.10f - h3 * 0.06f
                    vy[i] = 0.72f + h4 * 0.42f
                    size[i] = 4f + h3 * 4f
                    alpha[i] = 0.36f + h4 * 0.32f
                }
                ParticleStyle.SNOW -> {
                    vx[i] = (h3 - 0.5f) * 0.03f
                    vy[i] = 0.045f + h4 * 0.052f
                    size[i] = 1f + h3 * 2f
                    alpha[i] = 0.56f + h4 * 0.38f
                }
                ParticleStyle.LANTERNS -> {
                    vx[i] = (h3 - 0.5f) * 0.015f
                    vy[i] = -(0.026f + h4 * 0.030f)
                    size[i] = 1.6f + h3 * 1.4f
                    alpha[i] = 0.65f + h4 * 0.30f
                }
                ParticleStyle.STARS, ParticleStyle.SPARKS -> {
                    vx[i] = (h3 - 0.5f) * 0.010f
                    vy[i] = (h4 - 0.5f) * 0.010f
                    size[i] = 1f + h3 * 1.8f
                    alpha[i] = 0.52f + h4 * 0.42f
                }
                ParticleStyle.PETALS, ParticleStyle.MARIGOLD, ParticleStyle.LEAVES -> {
                    vx[i] = 0.020f + (h3 - 0.3f) * 0.028f
                    vy[i] = 0.044f + h4 * 0.042f
                    size[i] = 1.4f + h3 * 1.6f
                    alpha[i] = 0.64f + h4 * 0.30f
                }
                ParticleStyle.COLOR_POWDER -> {
                    vx[i] = (h3 - 0.5f) * 0.030f
                    vy[i] = (h4 - 0.5f) * 0.026f
                    size[i] = 1.2f + h3 * 2.2f
                    alpha[i] = 0.48f + h4 * 0.36f
                }
                ParticleStyle.CONFETTI -> {
                    vx[i] = (h3 - 0.5f) * 0.03f
                    vy[i] = 0.058f + h4 * 0.052f
                    size[i] = 1.4f + h3 * 1.6f
                    alpha[i] = 0.65f + h4 * 0.30f
                }
                ParticleStyle.SUN_SEEDS -> {
                    vx[i] = 0.014f + (h3 - 0.5f) * 0.018f
                    vy[i] = -(0.012f + h4 * 0.018f)
                    size[i] = 1f + h3 * 1.2f
                    alpha[i] = 0.48f + h4 * 0.34f
                }
                ParticleStyle.NONE -> {
                    vx[i] = 0f
                    vy[i] = 0f
                    size[i] = 0f
                    alpha[i] = 0f
                }
            }
        }
    }

    fun step(dtSec: Float, style: ParticleStyle) {
        if (dtSec <= 0f || style == ParticleStyle.NONE) return
        val dt = dtSec.coerceAtMost(0.06f)
        for (i in 0 until activeCount) {
            phase[i] = (phase[i] + dt * 2.2f) % (2f * PI.toFloat())
            val sway = if (style == ParticleStyle.RAIN || style == ParticleStyle.STARS) 0f else {
                sin(phase[i]) * 0.014f
            }
            var nx = x[i] + (vx[i] + sway) * dt
            var ny = y[i] + vy[i] * dt
            if (nx < -0.05f) nx += 1.10f else if (nx > 1.05f) nx -= 1.10f
            if (ny < -0.06f) ny += 1.12f else if (ny > 1.06f) ny -= 1.12f
            x[i] = nx
            y[i] = ny
        }
    }

    private fun hashFloat(seed: Int, salt: Int): Float {
        var v = seed xor (salt * 0x45d9f3b)
        v = ((v ushr 16) xor v) * 0x45d9f3b
        v = ((v ushr 16) xor v) * 0x45d9f3b
        v = (v ushr 16) xor v
        return ((v and 0x7FFFFFFF) % 10000) / 10000f
    }
}

@Composable
internal fun SeasonalEffectBackdropLayer(
    theme: SeasonalTheme,
    isDark: Boolean,
    reduceTransparency: Boolean,
    isLightMode: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = theme.palette
    val topColor = Color(if (isDark) palette.darkGradTopArgb else palette.lightGradTopArgb)
    val bottomColor = Color(if (isDark) palette.darkGradBottomArgb else palette.lightGradBottomArgb)
    val tintColor = Color(if (isDark) palette.darkTintArgb else palette.lightTintArgb)

    val frostedEffect = remember(reduceTransparency, isLightMode, palette.supportsFrostedBlur) {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !reduceTransparency &&
            !isLightMode &&
            palette.supportsFrostedBlur
        ) {
            runCatching { createFrostedBlurEffect(12f) }.getOrNull()
        } else {
            null
        }
    }
    val blurModifier = if (frostedEffect != null) {
        Modifier.graphicsLayer {
            renderEffect = frostedEffect
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .clearAndSetSemantics { }
            .then(blurModifier)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(topColor, tintColor, bottomColor)
                )
            )
    )
}

@RequiresApi(Build.VERSION_CODES.S)
private fun createFrostedBlurEffect(radiusPx: Float) =
    AndroidRenderEffect.createBlurEffect(
        radiusPx,
        radiusPx,
        Shader.TileMode.CLAMP
    ).asComposeRenderEffect()

@Composable
internal fun SeasonalEffectForegroundCanvas(
    theme: SeasonalTheme,
    isDark: Boolean,
    isVisible: Boolean,
    reduceMotion: Boolean,
    reduceTransparency: Boolean,
    powerProfile: EffectPowerProfile,
    modifier: Modifier = Modifier
) {
    val isLightQuality = powerProfile.effectiveLightMode
    val particlePool = remember { ParticlePool() }
    val scratchPath = remember { Path() }
    val scratchCutPath = remember { Path() }

    if (particlePool.configuredThemeId != theme.id ||
        particlePool.activeCount != (if (isLightQuality) min(theme.maxParticles / 2, 22) else min(theme.maxParticles, MAX_PARTICLE_POOL))
    ) {
        particlePool.configureFor(theme, isLightQuality)
    }

    var elapsedSec by remember(theme.id) { mutableFloatStateOf(if (reduceMotion) 2.5f else 0f) }

    LaunchedEffect(theme.id, isVisible, reduceMotion, isLightQuality) {
        if (reduceMotion) {
            elapsedSec = 2.5f
            return@LaunchedEffect
        }
        if (!isVisible) {
            return@LaunchedEffect
        }
        elapsedSec = 0f
        var lastFrameNs = 0L
        var accumStepSec = 0f
        val minStepSec = if (isLightQuality) 1f / 30f else 0f
        while (true) {
            withFrameNanos { frameNs ->
                if (lastFrameNs == 0L) {
                    lastFrameNs = frameNs
                } else {
                    val dt = (frameNs - lastFrameNs) / 1_000_000_000f
                    lastFrameNs = frameNs
                    accumStepSec += dt
                    if (accumStepSec >= minStepSec) {
                        val stepDt = accumStepSec
                        accumStepSec = 0f
                        elapsedSec += stepDt
                        particlePool.step(stepDt, theme.particleStyle)
                    }
                }
            }
        }
    }

    val palette = theme.palette
    val rimColor = Color(if (isDark) palette.rimDarkArgb else palette.rimLightArgb)
    val accentColor = Color(if (isDark) palette.accentDarkArgb else palette.accentLightArgb)
    val scrimColor = if (isDark) Color(0xFF0C1018) else Color(0xFFFFFFFF)
    val scrimAlpha = if (reduceTransparency) {
        if (isDark) 0.48f else 0.54f
    } else {
        if (isDark) palette.scrimAlphaDark else palette.scrimAlphaLight
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .clearAndSetSemantics { }
    ) {
        val w = size.width
        val h = size.height
        if (w <= 2f || h <= 2f) return@Canvas

        val s = (1.12.dp.toPx()).coerceAtLeast(1.7f)
        val cornerPx = 28.dp.toPx()
        val rawIntro = (elapsedSec / INTRO_DURATION_SEC).coerceIn(0f, 1f)
        val inv = 1f - rawIntro
        val intro = 1f - inv * inv * inv

        // Layer A: Smooth frosted glass edge wash + diagonal specular sheen + center readability scrim
        drawFrostedBackdropAndScrim(
            w = w,
            h = h,
            cornerPx = cornerPx,
            rimColor = rimColor,
            scrimColor = scrimColor,
            scrimAlpha = scrimAlpha,
            intro = intro,
            isDark = isDark,
            elapsedSec = elapsedSec,
            reduceMotion = reduceMotion
        )

        // Layer A2: Theme-specific scenic backgrounds (smooth twilight sky, smooth frozen sea ice)
        if (theme.spriteType == SpriteType.SANTA_SLEIGH) {
            drawChristmasNightSkyBackground(w, h, s, intro, elapsedSec, isDark, scratchPath)
        } else if (theme.spriteType == SpriteType.SKATER_AND_KITE) {
            drawWinterFrozenSeaBackground(w, h, s, intro, elapsedSec, isDark, scratchPath)
        }

        // Layer B: Fine crystalline frost webs & smooth seasonal borders
        drawSmoothBorderArt(
            borderStyle = theme.borderStyle,
            w = w,
            h = h,
            s = s,
            intro = intro,
            elapsedSec = elapsedSec,
            isDark = isDark,
            rimColor = rimColor,
            scratchPath = scratchPath,
            scratchCutPath = scratchCutPath
        )

        // Layer C: Smooth anti-aliased ambient particles (zero heap allocations)
        drawSmoothParticles(
            pool = particlePool,
            style = theme.particleStyle,
            w = w,
            h = h,
            s = s,
            intro = intro,
            elapsedSec = elapsedSec,
            reduceMotion = reduceMotion,
            isDark = isDark,
            rimColor = rimColor,
            accentColor = accentColor,
            scratchPath = scratchPath
        )

        // Layer D: Tiny detailed smooth vector characters, icons & festival scenes
        if (!isLightQuality && theme.spriteType != SpriteType.NONE) {
            drawSmoothThemeSprites(
                spriteType = theme.spriteType,
                w = w,
                h = h,
                s = s,
                intro = intro,
                elapsedSec = elapsedSec,
                reduceMotion = reduceMotion,
                isDark = isDark,
                rimColor = rimColor,
                scratchPath = scratchPath,
                scratchCutPath = scratchCutPath
            )
        }

        // Layer E: Multi-layer luminous glowing glass rim matching 28dp rounded card edge
        val rimPulse = if (reduceMotion) 0.90f else 0.80f + 0.20f * sin(elapsedSec * 1.4f)
        val coreGlow = Color(
            red = (rimColor.red * 0.45f + 0.55f).coerceIn(0f, 1f),
            green = (rimColor.green * 0.45f + 0.55f).coerceIn(0f, 1f),
            blue = (rimColor.blue * 0.45f + 0.55f).coerceIn(0f, 1f),
            alpha = 1f
        )
        drawGlowingGlassRim(
            cornerPx = cornerPx,
            rimColor = rimColor,
            coreColor = coreGlow,
            alpha = intro,
            pulse = rimPulse,
            elapsedSec = elapsedSec,
            enableGlint = !reduceMotion && theme.borderStyle == BorderStyle.FROST_CRACKS
        )
    }
}

private fun DrawScope.drawFrostedBackdropAndScrim(
    w: Float,
    h: Float,
    cornerPx: Float,
    rimColor: Color,
    scrimColor: Color,
    scrimAlpha: Float,
    intro: Float,
    isDark: Boolean,
    elapsedSec: Float,
    reduceMotion: Boolean
) {
    // Soft translucent top & bottom ambient frost glow bands (no checkerboard dither!)
    val safeIntro = intro.coerceIn(0f, 1f)
    val safeScrim = scrimAlpha.coerceIn(0f, 1f)
    val bandAlpha = ((if (isDark) 0.18f else 0.14f) * safeIntro).coerceIn(0f, 1f)
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                rimColor.copy(alpha = bandAlpha),
                Color.Transparent,
                Color.Transparent,
                rimColor.copy(alpha = bandAlpha * 0.85f)
            )
        ),
        cornerRadius = CornerRadius(cornerPx, cornerPx)
    )

    // Subtle diagonal glass specular reflection sheen
    drawFrostedGlassSheen(
        w = w,
        h = h,
        cornerPx = cornerPx,
        alpha = (safeIntro * (if (isDark) 0.72f else 0.62f)).coerceIn(0f, 1f),
        elapsedSec = elapsedSec,
        reduceMotion = reduceMotion
    )

    // Center readability scrim keeps Home card title, subtitle, and buttons crisp
    val scrimRadius = (maxOf(w, h) * 0.62f).coerceAtLeast(1f)
    drawRoundRect(
        brush = Brush.radialGradient(
            colors = listOf(
                scrimColor.copy(alpha = safeScrim),
                scrimColor.copy(alpha = safeScrim * 0.62f),
                Color.Transparent
            ),
            center = Offset(w * 0.5f, h * 0.50f),
            radius = scrimRadius
        ),
        cornerRadius = CornerRadius(cornerPx, cornerPx)
    )
}

private fun DrawScope.drawSmoothBorderArt(
    borderStyle: BorderStyle,
    w: Float,
    h: Float,
    s: Float,
    intro: Float,
    elapsedSec: Float,
    isDark: Boolean,
    rimColor: Color,
    scratchPath: Path,
    scratchCutPath: Path
) {
    when (borderStyle) {
        BorderStyle.FROST_CRACKS -> {
            // Soft corner condensation bloom + tapered translucent icicles (no permanent cracks on every side)
            drawFineFrostWebs(
                w = w,
                h = h,
                alpha = intro * (if (isDark) 0.88f else 0.94f),
                intensity = 0.82f,
                includeIcicles = true,
                includeCracks = false,
                scratchPath = scratchPath
            )
            scratchPath.reset()
            scratchPath.moveTo(0f, h)
            scratchPath.lineTo(0f, h - 4.5f * s)
            scratchPath.cubicTo(w * 0.25f, h - 9.5f * s, w * 0.55f, h - 2.0f * s, w * 0.82f, h - 7.5f * s)
            scratchPath.quadraticTo(w * 0.93f, h - 9.5f * s, w, h - 4.5f * s)
            scratchPath.lineTo(w, h)
            scratchPath.close()
            drawPath(
                scratchPath,
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = (if (isDark) 0.34f else 0.66f) * intro),
                        Color(0xFFB3E5FC).copy(alpha = (if (isDark) 0.18f else 0.42f) * intro)
                    ),
                    startY = h - 10f * s,
                    endY = h
                )
            )
        }

        BorderStyle.VINES -> {
            val stem = (if (isDark) Color(0xFF4CAF50) else Color(0xFF2E7D32)).copy(alpha = 0.78f * intro)
            val reach = min(w, h) * 0.30f * intro
            scratchPath.reset()
            scratchPath.moveTo(0f, reach * 0.8f)
            scratchPath.quadraticTo(reach * 0.35f, reach * 0.28f, reach, 0f)
            drawPath(scratchPath, stem, style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round))
            scratchPath.reset()
            scratchPath.moveTo(w, h - reach * 0.8f)
            scratchPath.quadraticTo(w - reach * 0.35f, h - reach * 0.28f, w - reach, h)
            drawPath(scratchPath, stem, style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round))
            drawSmoothBlossom(reach * 0.32f, reach * 0.28f, 6.2f * s, Color(0xFFF48FB1), Color(0xFFFFD54F), 0.90f * intro)
            drawSmoothBlossom(reach * 0.68f, reach * 0.12f, 4.6f * s, Color(0xFFF8BBD0), Color(0xFFFFCA28), 0.82f * intro)
            drawSmoothBlossom(w - reach * 0.32f, h - reach * 0.28f, 6.0f * s, Color(0xFFF48FB1), Color(0xFFFFD54F), 0.88f * intro)
            drawSmoothBlossom(w - 18f * s, 12f * s, 4.8f * s, Color(0xFFF8BBD0), Color(0xFFFFCA28), 0.80f * intro)
        }

        BorderStyle.SUN_RAYS -> {
            val cx = w - 18f * s
            val cy = 15f * s
            drawCircle(
                Brush.radialGradient(
                    listOf(Color(0xFFFFF59D).copy(alpha = 0.72f * intro), Color(0xFFFFCA28).copy(alpha = 0.26f * intro), Color.Transparent),
                    Offset(cx, cy),
                    42f * s
                ),
                42f * s,
                Offset(cx, cy)
            )
            drawCircle(Color(0xFFFFF59D).copy(alpha = 0.90f * intro), 9.5f * s, Offset(cx, cy))
            for (k in 0..5) {
                val a = 1.85f + k * 0.25f
                val len = (20f + 5f * sin(elapsedSec * 1.8f + k)) * s * intro
                drawLine(
                    Color(0xFFFFCA28).copy(alpha = 0.45f * intro),
                    Offset(cx + cos(a) * 13f * s, cy + sin(a) * 13f * s),
                    Offset(cx + cos(a) * len, cy + sin(a) * len),
                    1.6.dp.toPx(),
                    StrokeCap.Round
                )
            }
        }

        BorderStyle.RAIN_DROPS -> {
            val cloudTint = if (isDark) Color(0xFF90A4AE) else Color(0xFFCFD8DC)
            drawSmoothCloud(26f * s, 12f * s, s * 1.1f, cloudTint, (if (isDark) 0.56f else 0.78f) * intro)
            drawSmoothCloud(w - 28f * s, 14f * s, s * 0.95f, cloudTint, (if (isDark) 0.48f else 0.68f) * intro)
            // Soft bottom water ripple sheen
            drawRoundRect(
                brush = Brush.verticalGradient(
                    listOf(Color.Transparent, (if (isDark) Color(0xFF4DD0E1) else Color(0xFF0097A7)).copy(alpha = 0.26f * intro)),
                    startY = h - 14f * s,
                    endY = h
                ),
                topLeft = Offset(0f, h - 14f * s),
                size = Size(w, 14f * s),
                cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx())
            )
            for (k in 0..2) {
                val rp = (elapsedSec * 0.55f + k * 0.33f) % 1f
                drawOval(
                    Color.White.copy(alpha = (1f - rp) * 0.45f * intro),
                    Offset(w * (0.22f + k * 0.28f) - rp * 18f * s, h - 5.5f * s - rp * 2.5f * s),
                    Size(rp * 36f * s, rp * 5f * s),
                    style = Stroke(width = 0.9.dp.toPx())
                )
            }
        }

        BorderStyle.AUTUMN_LEAVES -> {
            drawSmoothLeaf(16f * s, 14f * s, s * 1.35f, -30f, Color(0xFFEF6C00), Color(0xFF8D4004), 0.88f * intro, scratchPath)
            drawSmoothLeaf(34f * s, 20f * s, s * 1.15f, 22f, Color(0xFFFFB300), Color(0xFFB27500), 0.82f * intro, scratchPath)
            drawSmoothLeaf(w - 18f * s, 14f * s, s * 1.3f, 34f, Color(0xFFFFCA28), Color(0xFFB28900), 0.86f * intro, scratchPath)
            drawSmoothLeaf(w - 36f * s, 22f * s, s * 1.05f, -20f, Color(0xFFE65100), Color(0xFF7A2800), 0.80f * intro, scratchPath)
            drawSmoothLeaf(18f * s, h - 14f * s, s * 1.25f, 18f, Color(0xFFEF6C00), Color(0xFF8D4004), 0.78f * intro, scratchPath)
            drawSmoothLeaf(w - 18f * s, h - 14f * s, s * 1.25f, -24f, Color(0xFFFFB300), Color(0xFFB27500), 0.78f * intro, scratchPath)
        }

        BorderStyle.TRICOLOR_RIBBON -> {
            val saffron = Color(0xFFFF9933).copy(alpha = 0.88f * intro)
            val white = Color.White.copy(alpha = 0.90f * intro)
            val green = Color(0xFF138808).copy(alpha = 0.88f * intro)
            val navy = Color(0xFF1A237E).copy(alpha = 0.82f * intro)
            val span = w * 0.42f * intro
            val rw = 2.4.dp.toPx()
            drawLine(saffron, Offset(18.dp.toPx(), 4.dp.toPx()), Offset(18.dp.toPx() + span, 4.dp.toPx()), rw, StrokeCap.Round)
            drawLine(white, Offset(18.dp.toPx(), 6.8.dp.toPx()), Offset(18.dp.toPx() + span * 0.85f, 6.8.dp.toPx()), rw, StrokeCap.Round)
            drawLine(green, Offset(18.dp.toPx(), 9.6.dp.toPx()), Offset(18.dp.toPx() + span * 0.70f, 9.6.dp.toPx()), rw, StrokeCap.Round)
            drawLine(green, Offset(w - 18.dp.toPx(), h - 4.dp.toPx()), Offset(w - 18.dp.toPx() - span, h - 4.dp.toPx()), rw, StrokeCap.Round)
            drawLine(white, Offset(w - 18.dp.toPx(), h - 6.8.dp.toPx()), Offset(w - 18.dp.toPx() - span * 0.85f, h - 6.8.dp.toPx()), rw, StrokeCap.Round)
            drawLine(saffron, Offset(w - 18.dp.toPx(), h - 9.6.dp.toPx()), Offset(w - 18.dp.toPx() - span * 0.70f, h - 9.6.dp.toPx()), rw, StrokeCap.Round)
            // Crisp Ashoka Chakra wheel
            val wcx = w - 22f * s
            val wcy = 18f * s
            val wr = 8.2f * s
            drawCircle(navy, wr, Offset(wcx, wcy), style = Stroke(width = 1.2.dp.toPx()))
            for (k in 0 until 12) {
                val a = k * (PI.toFloat() / 6f) + elapsedSec * 0.35f
                drawLine(navy, Offset(wcx, wcy), Offset(wcx + cos(a) * wr, wcy + sin(a) * wr), 0.7.dp.toPx())
            }
        }

        BorderStyle.KARNATAKA_RIBBON -> {
            val yellow = Color(0xFFFFD600).copy(alpha = 0.92f * intro)
            val red = Color(0xFFD50000).copy(alpha = 0.90f * intro)
            val span = w * 0.44f * intro
            val rw = 2.6.dp.toPx()
            drawLine(yellow, Offset(18.dp.toPx(), 4.5.dp.toPx()), Offset(18.dp.toPx() + span, 4.5.dp.toPx()), rw, StrokeCap.Round)
            drawLine(red, Offset(18.dp.toPx(), 7.6.dp.toPx()), Offset(18.dp.toPx() + span * 0.88f, 7.6.dp.toPx()), rw, StrokeCap.Round)
            drawLine(yellow, Offset(w - 18.dp.toPx(), h - 7.6.dp.toPx()), Offset(w - 18.dp.toPx() - span * 0.88f, h - 7.6.dp.toPx()), rw, StrokeCap.Round)
            drawLine(red, Offset(w - 18.dp.toPx(), h - 4.5.dp.toPx()), Offset(w - 18.dp.toPx() - span, h - 4.5.dp.toPx()), rw, StrokeCap.Round)
            drawSmoothMarigold(w - 19f * s, 14f * s, 6.2f * s, Color(0xFFFFC107), Color(0xFFFF8F00), 0.90f * intro)
            drawSmoothMarigold(19f * s, h - 14f * s, 6.2f * s, Color(0xFFFF7043), Color(0xFFFFC107), 0.90f * intro)
        }

        BorderStyle.CHARKHA_WEAVE -> {
            val gold = Color(0xFFD4AF37).copy(alpha = 0.72f * intro)
            val wcx = w - 22f * s
            val wcy = 18f * s
            val wr = 9.0f * s
            drawCircle(gold, wr, Offset(wcx, wcy), style = Stroke(width = 1.2.dp.toPx()))
            for (k in 0 until 8) {
                val a = k * (PI.toFloat() / 4f) + elapsedSec * 0.6f
                drawLine(gold, Offset(wcx, wcy), Offset(wcx + cos(a) * wr, wcy + sin(a) * wr), 1.0.dp.toPx(), StrokeCap.Round)
            }
            var x = 22.dp.toPx()
            while (x < w - 22.dp.toPx()) {
                drawLine(gold.copy(alpha = 0.50f * intro), Offset(x, 6.dp.toPx()), Offset(x + 6.dp.toPx(), 6.dp.toPx()), 1.2.dp.toPx(), StrokeCap.Round)
                drawLine(gold.copy(alpha = 0.50f * intro), Offset(x, h - 6.dp.toPx()), Offset(x + 6.dp.toPx(), h - 6.dp.toPx()), 1.2.dp.toPx(), StrokeCap.Round)
                x += 12.dp.toPx()
            }
        }

        BorderStyle.BOOK_GOLD -> {
            drawSmoothOpenBook(20f * s, 16f * s, s * 1.1f, 0.92f * intro)
            val twinkle = 0.60f + 0.40f * sin(elapsedSec * 3.5f)
            drawStarFlare(w - 20f * s, 15f * s, 7.5f * s, Color(0xFFFFD54F), twinkle * intro, scratchPath)
        }

        BorderStyle.COLOR_SPLASH -> {
            val colors = arrayOf(Color(0xFFEC407A), Color(0xFFFF9800), Color(0xFF26C6DA), Color(0xFF8BC34A))
            val origins = arrayOf(Offset(0f, 0f), Offset(w, 0f), Offset(0f, h), Offset(w, h))
            val r = min(w, h) * 0.32f * intro
            origins.forEachIndexed { idx, o ->
                drawCircle(
                    Brush.radialGradient(listOf(colors[idx].copy(alpha = 0.44f * intro), Color.Transparent), o, r),
                    r,
                    o
                )
            }
        }

        BorderStyle.MARIGOLD_TORAN -> {
            val startX = 14.dp.toPx()
            val endX = w - 14.dp.toPx()
            val span = (endX - startX).coerceAtLeast(1f)
            scratchPath.reset()
            scratchPath.moveTo(startX, 5.dp.toPx())
            scratchPath.quadraticTo(w * 0.5f, 16.dp.toPx(), endX, 5.dp.toPx())
            drawPath(scratchPath, Color(0xFF5D4037).copy(alpha = 0.72f * intro), style = Stroke(width = 1.2.dp.toPx()))
            val count = 11
            for (i in 0 until count) {
                val t = i.toFloat() / (count - 1)
                val x = startX + span * t
                val y = 5.dp.toPx() + sin(t * PI.toFloat()) * 6.5.dp.toPx()
                if (i % 2 == 0) {
                    drawSmoothLeaf(x, y + 6.dp.toPx(), s * 0.95f, 0f, Color(0xFF2E7D32), Color(0xFF81C784), 0.90f * intro, scratchPath)
                } else {
                    val outer = if ((i / 2) % 2 == 0) Color(0xFFFF7043) else Color(0xFFFFCA28)
                    val inner = if ((i / 2) % 2 == 0) Color(0xFFFFC107) else Color(0xFFFF8F00)
                    drawSmoothMarigold(x, y + 3.dp.toPx(), 5.4f * s, outer, inner, 0.94f * intro)
                }
            }
        }

        BorderStyle.CRESCENT_STARS -> {
            drawSmoothCrescentMoon(w - 22f * s, 18f * s, 10f * s, 0.94f * intro, scratchPath, scratchCutPath)
            val s1 = 0.55f + 0.45f * sin(elapsedSec * 3.2f)
            val s2 = 0.55f + 0.45f * cos(elapsedSec * 2.8f)
            drawStarFlare(w - 40f * s, 18f * s, 5.2f * s, Color(0xFFFFE082), s1 * intro, scratchPath)
            drawStarFlare(w - 14f * s, 36f * s, 4.4f * s, Color(0xFFFFE082), s2 * intro, scratchPath)
        }

        BorderStyle.POOKALAM -> {
            val rings = arrayOf(Color(0xFF4CAF50), Color(0xFFE91E63), Color(0xFFFF5722), Color(0xFFFFC107))
            val corners = arrayOf(Offset(0f, h), Offset(w, h))
            corners.forEach { c ->
                rings.forEachIndexed { idx, col ->
                    val rr = (28f - idx * 6f) * s * intro
                    drawCircle(col.copy(alpha = 0.58f * intro), rr, c)
                }
            }
        }

        BorderStyle.MYSURU_LIGHTS -> {
            val startX = 16.dp.toPx()
            val endX = w - 16.dp.toPx()
            drawLine(Color(0xFF5D4037).copy(alpha = 0.65f * intro), Offset(startX, 5.dp.toPx()), Offset(endX, 5.dp.toPx()), 1.0.dp.toPx())
            var x = startX
            var i = 0
            while (x <= endX) {
                val pulse = 0.55f + 0.45f * sin(elapsedSec * 5f + i * 0.9f)
                val col = if (i % 2 == 0) Color(0xFFFFD54F) else Color(0xFFFF8F00)
                drawCircle(col.copy(alpha = 0.30f * pulse * intro), 6.dp.toPx(), Offset(x, 7.dp.toPx()))
                drawCircle(col.copy(alpha = (0.55f + 0.45f * pulse) * intro), 2.3.dp.toPx(), Offset(x, 7.dp.toPx()))
                drawCircle(Color.White.copy(alpha = 0.72f * pulse * intro), 1.0.dp.toPx(), Offset(x, 6.6.dp.toPx()))
                x += 14.dp.toPx()
                i++
            }
        }

        BorderStyle.DIYA_ROW -> {
            val xs = floatArrayOf(w * 0.10f, w * 0.22f, w * 0.78f, w * 0.90f)
            xs.forEachIndexed { idx, dx ->
                val flicker = 0.5f + 0.5f * sin(elapsedSec * 9f + idx * 1.7f)
                drawSmoothDiya(dx, h - 10f * s, s * 1.05f, flicker, 0.96f * intro, scratchPath)
            }
        }

        BorderStyle.FAIRY_LIGHTS -> {
            val palette = arrayOf(Color(0xFFEF5350), Color(0xFFFFCA28), Color(0xFF66BB6A), Color(0xFF42A5F5))
            val startX = 14.dp.toPx()
            val endX = w - 14.dp.toPx()
            val span = (endX - startX).coerceAtLeast(1f)
            scratchPath.reset()
            scratchPath.moveTo(startX, 5.dp.toPx())
            scratchPath.quadraticTo(w * 0.5f, 15.dp.toPx(), endX, 5.dp.toPx())
            drawPath(scratchPath, Color(0xFF2E7D32).copy(alpha = 0.78f * intro), style = Stroke(width = 1.4.dp.toPx()))
            val count = 16
            for (i in 0 until count) {
                val t = i.toFloat() / (count - 1)
                val x = startX + span * t
                val y = 5.dp.toPx() + sin(t * PI.toFloat()) * 5.2.dp.toPx()
                val bulb = palette[i % palette.size]
                val lit = 0.52f + 0.48f * sin(elapsedSec * 4.2f + i * 1.1f)
                drawCircle(bulb.copy(alpha = 0.28f * lit * intro), 5.8.dp.toPx(), Offset(x, y + 3.dp.toPx()))
                drawCircle(bulb.copy(alpha = (0.55f + 0.45f * lit) * intro), 2.3.dp.toPx(), Offset(x, y + 3.dp.toPx()))
                drawCircle(Color.White.copy(alpha = 0.72f * lit * intro), 0.9.dp.toPx(), Offset(x, y + 2.4.dp.toPx()))
            }
        }

        BorderStyle.SPARKLE_GOLD -> {
            val s1 = 0.55f + 0.45f * sin(elapsedSec * 3.0f)
            val s2 = 0.55f + 0.45f * cos(elapsedSec * 3.0f)
            drawStarFlare(18f * s, 16f * s, 7.2f * s, Color(0xFFFFD54F), s1 * intro, scratchPath)
            drawStarFlare(w - 18f * s, 16f * s, 7.2f * s, Color(0xFFFFD54F), s2 * intro, scratchPath)
            drawStarFlare(20f * s, h - 16f * s, 6.0f * s, Color.White, s2 * intro, scratchPath)
            drawStarFlare(w - 20f * s, h - 16f * s, 6.0f * s, Color(0xFFFFD54F), s1 * intro, scratchPath)
        }

        BorderStyle.KITE_BORDER -> {
            drawDetailedKite(18f * s, 14f * s, s * 1.0f, Color(0xFFFFA726), Color(0xFFFFEE58), elapsedSec, 1, 0.92f * intro, scratchPath)
            drawDetailedKite(w - 20f * s, 16f * s, s * 1.0f, Color(0xFFEC407A), Color(0xFFFFAB91), elapsedSec, 2, 0.92f * intro, scratchPath)
            // Sleek sugarcane stalks in lower corners
            drawLine(Color(0xFF8BC34A).copy(alpha = 0.85f * intro), Offset(10.dp.toPx(), h - 4.dp.toPx()), Offset(10.dp.toPx(), h - 22.dp.toPx()), 2.8.dp.toPx(), StrokeCap.Round)
            drawLine(Color(0xFF8BC34A).copy(alpha = 0.85f * intro), Offset(w - 10.dp.toPx(), h - 4.dp.toPx()), Offset(w - 10.dp.toPx(), h - 22.dp.toPx()), 2.8.dp.toPx(), StrokeCap.Round)
        }

        BorderStyle.RUDRAKSHA_LOTUS -> {
            drawSmoothBlossom(18f * s, h - 16f * s, 7.5f * s, rimColor, Color(0xFFFFD54F), 0.78f * intro)
            drawStarFlare(w - 20f * s, 16f * s, 6.8f * s, Color(0xFFFFD54F), (0.58f + 0.42f * sin(elapsedSec * 2.5f)) * intro, scratchPath)
        }

        BorderStyle.THREAD_GARLAND -> {
            drawLine(Color(0xFFE91E63).copy(alpha = 0.85f * intro), Offset(w * 0.68f, 6.dp.toPx()), Offset(w - 6.dp.toPx(), 18.dp.toPx()), 1.8.dp.toPx(), StrokeCap.Round)
            drawLine(Color(0xFFFFCA28).copy(alpha = 0.85f * intro), Offset(w * 0.68f, 8.dp.toPx()), Offset(w - 6.dp.toPx(), 20.dp.toPx()), 1.1.dp.toPx(), StrokeCap.Round)
            drawSmoothRakhiMedallion(w - 22f * s, 16f * s, 8.2f * s, 0.96f * intro)
        }

        BorderStyle.BIRTHDAY_BUNTING -> {
            val flagColors = arrayOf(Color(0xFFEF5350), Color(0xFFFFCA28), Color(0xFF26C6DA), Color(0xFFAB47BC), Color(0xFF66BB6A))
            val startX = 14.dp.toPx()
            val endX = w - 14.dp.toPx()
            val span = (endX - startX).coerceAtLeast(1f)
            scratchPath.reset()
            scratchPath.moveTo(startX, 4.dp.toPx())
            scratchPath.quadraticTo(w * 0.5f, 13.dp.toPx(), endX, 4.dp.toPx())
            drawPath(scratchPath, Color.White.copy(alpha = 0.78f * intro), style = Stroke(width = 1.0.dp.toPx()))
            val count = 12
            for (i in 0 until count) {
                val t = i.toFloat() / (count - 1)
                val x = startX + span * t
                val y = 4.dp.toPx() + sin(t * PI.toFloat()) * 4.5.dp.toPx()
                scratchPath.reset()
                scratchPath.moveTo(x - 5.dp.toPx(), y)
                scratchPath.lineTo(x + 5.dp.toPx(), y)
                scratchPath.lineTo(x, y + 10.dp.toPx())
                scratchPath.close()
                drawPath(scratchPath, flagColors[i % flagColors.size].copy(alpha = 0.90f * intro))
            }
        }
    }
}

private fun DrawScope.drawSmoothParticles(
    pool: ParticlePool,
    style: ParticleStyle,
    w: Float,
    h: Float,
    s: Float,
    intro: Float,
    elapsedSec: Float,
    reduceMotion: Boolean,
    isDark: Boolean,
    rimColor: Color,
    accentColor: Color,
    scratchPath: Path
) {
    if (style == ParticleStyle.NONE || pool.activeCount <= 0) return

    for (i in 0 until pool.activeCount) {
        val px = pool.x[i] * w
        val py = pool.y[i] * h
        val a = pool.alpha[i] * intro
        val slot = pool.colorSlot[i]
        val sz = pool.size[i] * s

        when (style) {
            ParticleStyle.SNOW -> {
                val col = if (isDark) Color(0xFFE3F5FF) else Color.White
                when {
                    i % 7 == 0 -> {
                        drawCrystalSnowflake(
                            cx = px,
                            cy = py,
                            radius = sz * 2.25f,
                            alpha = a * 0.90f,
                            rotationDeg = if (reduceMotion) 0f else elapsedSec * 20f + i * 19f,
                            color = col
                        )
                    }
                    i % 11 == 0 -> {
                        val twinkle = if (reduceMotion) 0.65f else (sin(elapsedSec * 3.8f + pool.phase[i]) * 0.5f + 0.5f)
                        drawStarFlare(px, py, sz * 2.0f, col, a * twinkle, scratchPath)
                    }
                    i % 4 == 0 -> {
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(col.copy(alpha = a * 0.78f), Color.Transparent),
                                center = Offset(px, py),
                                radius = sz * 1.45f
                            ),
                            radius = sz * 1.45f,
                            center = Offset(px, py)
                        )
                    }
                    else -> {
                        drawCircle(col.copy(alpha = a * 0.88f), sz * 0.72f, Offset(px, py))
                    }
                }
            }

            ParticleStyle.RAIN -> {
                val rainCol = (if (isDark) Color(0xFF90CAF9) else Color(0xFF0288D1)).copy(alpha = a)
                drawLine(
                    rainCol,
                    Offset(px, py),
                    Offset(px - sz * 0.45f, py + sz * 2.2f),
                    strokeWidth = 1.15.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            ParticleStyle.PETALS -> {
                val col = when (slot) {
                    0 -> Color(0xFFF48FB1)
                    1 -> Color(0xFFFFD54F)
                    2 -> Color(0xFFF8BBD0)
                    else -> Color(0xFFFFCCBC)
                }
                drawSmoothPetal(px, py, s * 0.85f, elapsedSec * 36f + i * 29f, col, a, scratchPath)
            }

            ParticleStyle.MARIGOLD -> {
                if (i % 3 == 0) {
                    val outer = if (slot % 2 == 0) Color(0xFFFF7043) else Color(0xFFFFC107)
                    val inner = if (slot % 2 == 0) Color(0xFFFFC107) else Color(0xFFFF8F00)
                    drawSmoothMarigold(px, py, sz * 1.15f, outer, inner, a * 0.90f)
                } else {
                    drawSmoothPetal(px, py, s * 0.80f, elapsedSec * 30f + i * 37f, if (slot % 2 == 0) Color(0xFFFF9800) else Color(0xFFFFC107), a, scratchPath)
                }
            }

            ParticleStyle.LEAVES -> {
                val col = if (slot % 2 == 0) Color(0xFFEF6C00) else Color(0xFFFFB300)
                drawSmoothLeaf(px, py, s * 0.78f, sin(elapsedSec * 2f + i) * 35f, col, Color(0xFF5D4037), a, scratchPath)
            }

            ParticleStyle.LANTERNS -> {
                if (i % 3 == 0) {
                    drawSmoothPaperLantern(px, py, s * 0.78f, a)
                } else {
                    drawCircle(Color(0xFFFFB300).copy(alpha = a * 0.85f), sz * 0.62f, Offset(px, py))
                }
            }

            ParticleStyle.STARS, ParticleStyle.SPARKS -> {
                val twinkle = 0.45f + 0.55f * sin(elapsedSec * 3.4f + pool.phase[i])
                val col = if (slot == 0) Color(0xFFFFE082) else if (slot == 1) rimColor else accentColor
                if (i % 4 == 0) {
                    drawStarFlare(px, py, sz * 1.9f, col, a * twinkle, scratchPath)
                } else {
                    drawCircle(col.copy(alpha = a * twinkle), sz * 0.60f, Offset(px, py))
                }
            }

            ParticleStyle.COLOR_POWDER -> {
                val col = when (slot) {
                    0 -> Color(0xFFEC407A)
                    1 -> Color(0xFFFF9800)
                    2 -> Color(0xFF26C6DA)
                    else -> Color(0xFF9CCC65)
                }
                drawCircle(col.copy(alpha = a * 0.45f), sz * 1.85f, Offset(px, py))
                drawCircle(col.copy(alpha = a * 0.78f), sz * 0.65f, Offset(px, py))
            }

            ParticleStyle.CONFETTI -> {
                val col = when (slot) {
                    0 -> Color(0xFFFF9933)
                    1 -> Color.White
                    2 -> Color(0xFF138808)
                    else -> Color(0xFF42A5F5)
                }.copy(alpha = a)
                rotate(elapsedSec * 90f + i * 33f, Offset(px, py)) {
                    drawRoundRect(col, Offset(px - sz * 1.1f, py - sz * 0.48f), Size(sz * 2.2f, sz * 0.96f), CornerRadius(sz * 0.35f, sz * 0.35f))
                }
            }

            ParticleStyle.SUN_SEEDS -> {
                val col = (if (slot % 2 == 0) Color(0xFFFFD54F) else Color(0xFFFFF8E1)).copy(alpha = a)
                drawCircle(col, sz * 0.68f, Offset(px, py))
            }

            ParticleStyle.NONE -> Unit
        }
    }
}

private fun DrawScope.drawChristmasNightSkyBackground(
    w: Float,
    h: Float,
    s: Float,
    intro: Float,
    elapsedSec: Float,
    isDark: Boolean,
    scratchPath: Path
) {
    // Smooth twilight sky gradient wash across upper 46%
    val skyDeep = if (isDark) Color(0xFF0A142E) else Color(0xFF1F3B68)
    val skyMid = if (isDark) Color(0xFF14284E) else Color(0xFF3E679E)
    drawRoundRect(
        brush = Brush.verticalGradient(
            listOf(
                skyDeep.copy(alpha = (if (isDark) 0.56f else 0.28f) * intro),
                skyMid.copy(alpha = (if (isDark) 0.30f else 0.14f) * intro),
                Color.Transparent
            ),
            startY = 0f,
            endY = h * 0.52f
        ),
        cornerRadius = CornerRadius(28.dp.toPx(), 28.dp.toPx())
    )

    // Luminous full moon with soft atmospheric halo
    val moonX = w - 26f * s
    val moonY = 20f * s
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFFFFF8E1).copy(alpha = 0.36f * intro), Color.Transparent), Offset(moonX, moonY), 26f * s),
        26f * s,
        Offset(moonX, moonY)
    )
    drawCircle(Color(0xFFFFFDE7).copy(alpha = 0.94f * intro), 9.5f * s, Offset(moonX, moonY))

    // Delicate twinkling sky stars
    val stars = arrayOf(
        0.10f to 0.10f, 0.22f to 0.07f, 0.34f to 0.14f, 0.48f to 0.08f,
        0.61f to 0.12f, 0.72f to 0.07f, 0.15f to 0.21f, 0.56f to 0.20f
    )
    stars.forEachIndexed { idx, (fx, fy) ->
        val twinkle = 0.45f + 0.55f * sin(elapsedSec * 3.0f + idx * 1.4f)
        drawStarFlare(w * fx, h * fy, 3.2f * s, if (idx % 3 == 0) Color(0xFFFFE082) else Color.White, twinkle * intro, scratchPath)
    }

    // Smooth rolling snowy ground drift + pines + cozy cabin
    scratchPath.reset()
    scratchPath.moveTo(0f, h)
    scratchPath.lineTo(0f, h - 8f * s)
    scratchPath.cubicTo(w * 0.28f, h - 14f * s, w * 0.62f, h - 4f * s, w, h - 10f * s)
    scratchPath.lineTo(w, h)
    scratchPath.close()
    drawPath(scratchPath, Color.White.copy(alpha = (if (isDark) 0.42f else 0.72f) * intro))

    drawSmoothPineTree(14f * s, h - 6f * s, s * 1.05f, (if (isDark) 0.80f else 0.72f) * intro, scratchPath)
    drawSmoothPineTree(28f * s, h - 5f * s, s * 0.82f, (if (isDark) 0.70f else 0.62f) * intro, scratchPath)
    drawSmoothCozyCabin(w - 36f * s, h - 5f * s, s * 1.0f, elapsedSec, (if (isDark) 0.90f else 0.82f) * intro, scratchPath)
    drawSmoothPineTree(w - 14f * s, h - 6f * s, s * 0.98f, (if (isDark) 0.80f else 0.72f) * intro, scratchPath)
}

private fun DrawScope.drawWinterFrozenSeaBackground(
    w: Float,
    h: Float,
    s: Float,
    intro: Float,
    elapsedSec: Float,
    isDark: Boolean,
    scratchPath: Path
) {
    val iceHeight = 22f * s
    val iceTopY = h - iceHeight
    // Smooth glassy frozen sea ice band along bottom edge
    drawRoundRect(
        brush = Brush.verticalGradient(
            listOf(
                Color(0xFFE1F5FE).copy(alpha = (if (isDark) 0.48f else 0.72f) * intro),
                (if (isDark) Color(0xFF285C84) else Color(0xFF81D4FA)).copy(alpha = (if (isDark) 0.42f else 0.46f) * intro),
                (if (isDark) Color(0xFF0A223D) else Color(0xFF0277BD)).copy(alpha = (if (isDark) 0.56f else 0.34f) * intro)
            ),
            startY = iceTopY,
            endY = h
        ),
        topLeft = Offset(0f, iceTopY),
        size = Size(w, iceHeight),
        cornerRadius = CornerRadius(26.dp.toPx(), 26.dp.toPx())
    )
    drawLine(Color.White.copy(alpha = 0.70f * intro), Offset(0f, iceTopY), Offset(w, iceTopY), 1.2.dp.toPx())

    // Smooth beveled fishing hole on right side of the frozen sheet
    drawDetailedFishingHole(
        cx = w * 0.74f,
        cy = h - 9f * s,
        rx = 14f * s,
        ry = 5.8f * s,
        slideOffsetX = -26f * s,
        elapsedSec = elapsedSec,
        alpha = intro
    )

    // Snow-dusted pine framing left edge
    drawSmoothPineTree(14f * s, iceTopY + 2f * s, s * 0.90f, (if (isDark) 0.72f else 0.66f) * intro, scratchPath)
}

private fun DrawScope.drawSmoothThemeSprites(
    spriteType: SpriteType,
    w: Float,
    h: Float,
    s: Float,
    intro: Float,
    elapsedSec: Float,
    reduceMotion: Boolean,
    isDark: Boolean,
    rimColor: Color,
    scratchPath: Path,
    scratchCutPath: Path
) {
    // Calm horizontal glide cycle (~14 seconds)
    val t = ((elapsedSec * 0.072f) % 1.22f) - 0.11f
    val edgeAlpha = when {
        t < 0.05f -> ((t + 0.11f) / 0.16f).coerceIn(0f, 1f)
        t > 0.95f -> ((1.11f - t) / 0.16f).coerceIn(0f, 1f)
        else -> 1f
    } * intro

    when (spriteType) {
        SpriteType.SKATER_AND_KITE -> {
            val iceTopY = h - 22f * s
            val skateLoop = if (reduceMotion) 0.25f else (elapsedSec * 0.08f) % 2f
            val goingRight = skateLoop <= 1f
            val progress = if (goingRight) skateLoop else (2f - skateLoop)
            val sx = w * 0.10f + (w * 0.42f) * progress
            val sy = iceTopY + 5f * s

            // Subtle fading glass crack strictly along the outer card border edge (never in center)
            if (!reduceMotion) {
                val crackPeriod = 2.8f
                val cycleIdx = (elapsedSec / crackPeriod).toInt()
                val crackStartSec = cycleIdx * crackPeriod
                val crackAgeFrac = (elapsedSec - crackStartSec) / crackPeriod
                val edge = cycleIdx % 4
                val anchor = 0.16f + ((cycleIdx * 37) % 68) / 100f
                drawBorderEdgeCrack(
                    edge = edge,
                    anchorPos = anchor,
                    w = w,
                    h = h,
                    maxInwardPx = minOf(w * 0.12f, h * 0.14f),
                    seed = cycleIdx * 79 + 13,
                    lifeFrac = crackAgeFrac,
                    alpha = (if (isDark) 0.80f else 0.88f) * intro
                )
            }

            // 2 delicate parallel blade lines behind skater
            val dir = if (goingRight) -1f else 1f
            val trailLen = 28f * s
            drawLine(Color.White.copy(alpha = 0.65f * intro), Offset(sx, sy - 1.0f * s), Offset(sx + dir * trailLen, sy - 1.0f * s), 0.9.dp.toPx(), StrokeCap.Round)
            drawLine(Color(0xFFE1F5FE).copy(alpha = 0.55f * intro), Offset(sx, sy + 1.2f * s), Offset(sx + dir * trailLen * 0.88f, sy + 1.2f * s), 0.8.dp.toPx(), StrokeCap.Round)

            drawDetailedSkater(
                cx = sx,
                cy = sy,
                s = s * 0.95f,
                coatPrimary = Color(0xFF42A5F5),
                coatShade = Color(0xFF1565C0),
                hatColor = Color(0xFFE53935),
                scarfColor = Color(0xFFFFCA28),
                skinColor = Color(0xFFFFDBBE),
                facingLeft = !goingRight,
                stridePhase = elapsedSec * 3.0f,
                alpha = 0.96f * intro
            )

            // Cozy ice fisher & leaping fish beside the right beveled fishing hole
            val holeCx = w * 0.74f
            val holeCy = h - 9f * s
            val fishCycle = if (reduceMotion) 0.15f else (elapsedSec * 0.22f) % 1f
            val fishJumping = fishCycle > 0.72f
            val tip = drawDetailedIceFisher(
                cx = holeCx - 24f * s,
                cy = iceTopY + 6f * s,
                s = s * 0.88f,
                facingLeft = false,
                fishTugging = fishJumping,
                elapsedSec = elapsedSec,
                alpha = 0.96f * intro,
                path = scratchPath
            )
            drawLine(Color.White.copy(alpha = 0.78f * intro), tip, Offset(holeCx, holeCy), 0.8.dp.toPx())
            if (fishJumping) {
                val jumpP = ((fishCycle - 0.72f) / 0.28f).coerceIn(0f, 1f)
                val arc = sin(jumpP * PI.toFloat())
                drawDetailedFish(holeCx, holeCy - (2f + arc * 14f) * s, s * 0.90f, -cos(jumpP * PI.toFloat()) * 40f, 0.98f * intro, scratchPath)
            }

            val kiteX = w * 0.88f + sin(elapsedSec * 2.0f) * 4f * s
            val kiteY = 16f * s + cos(elapsedSec * 1.6f) * 2.2f * s
            drawLine((if (isDark) Color.White else Color(0xFF37474F)).copy(alpha = 0.42f * intro), Offset(w * 0.82f, 36f * s), Offset(kiteX, kiteY + 4f * s), 0.8.dp.toPx())
            drawDetailedKite(kiteX, kiteY, s * 0.95f, Color(0xFF29B6F6), Color(0xFFE1F5FE), elapsedSec, 3, 0.92f * intro, scratchPath)
        }

        SpriteType.BUTTERFLY_BIRD -> {
            val bx = w * (0.10f + 0.76f * ((t + 0.18f).coerceIn(0f, 1f)))
            val by = 16f * s + sin(elapsedSec * 3.4f) * 4.5f * s
            drawSmoothButterfly(bx, by, s * 1.1f, elapsedSec * 9.5f, Color(0xFFEC407A), 0.92f * edgeAlpha)
        }

        SpriteType.FAN_KITE, SpriteType.SUGARCANE_KITE -> {
            val kx = w * 0.78f + sin(elapsedSec * 1.4f) * 6f * s
            val ky = 16f * s + cos(elapsedSec * 1.9f) * 2.8f * s
            drawLine(Color(0xFF455A64).copy(alpha = 0.42f * intro), Offset(w * 0.70f, 38f * s), Offset(kx, ky + 4f * s), 0.8.dp.toPx())
            drawDetailedKite(kx, ky, s * 1.05f, Color(0xFFFFA726), Color(0xFFFFEE58), elapsedSec, 4, 0.94f * intro, scratchPath)
        }

        SpriteType.UMBRELLA_BOAT -> {
            val boatX = w * t
            val boatY = h - 14f * s + sin(elapsedSec * 3.5f) * 1.4f * s
            if (edgeAlpha > 0.02f) {
                drawLine(Color(0xFFE0F7FA).copy(alpha = 0.55f * edgeAlpha), Offset(boatX - 18f * s, boatY + 4f * s), Offset(boatX - 8f * s, boatY + 4f * s), 1.0.dp.toPx(), StrokeCap.Round)
                drawSmoothPaperBoat(boatX, boatY, s * 1.1f, 0.95f * edgeAlpha, scratchPath)
            }
        }

        SpriteType.BIRD_FLOCK -> {
            if (edgeAlpha > 0.02f) {
                val leadX = w * t
                val leadY = 14f * s
                val col = if (isDark) Color(0xFFCFD8DC) else Color(0xFF37474F)
                for (b in 0 until 4) {
                    val wingUp = sin(elapsedSec * 7.5f + b * 1.1f) > 0f
                    drawSmoothBird(leadX - b * 14f * s, leadY + (if (b % 2 == 0) b * 2.5f else -b * 1.6f) * s, s * 0.95f, wingUp, col, 0.76f * edgeAlpha, scratchPath)
                }
            }
        }

        SpriteType.CHAKRA_GLIDER, SpriteType.KITES_TRICOLOR -> {
            val k1x = w * 0.12f + sin(elapsedSec * 1.2f) * 3f * s
            val k1y = 16f * s + cos(elapsedSec * 1.5f) * 2f * s
            val k2x = w * 0.86f + cos(elapsedSec * 1.1f) * 3f * s
            val k2y = 18f * s + sin(elapsedSec * 1.4f) * 2f * s
            drawDetailedKite(k1x, k1y, s * 0.95f, Color(0xFFFF9933), Color(0xFFFFE0B2), elapsedSec, 1, 0.94f * intro, scratchPath)
            drawDetailedKite(k2x, k2y, s * 0.95f, Color(0xFF138808), Color(0xFFC8E6C9), elapsedSec, 2, 0.94f * intro, scratchPath)
        }

        SpriteType.PAPER_PLANES -> {
            if (edgeAlpha > 0.02f) {
                val ptx = w * t
                val pty = 16f * s + sin(elapsedSec * 2.4f) * 3f * s
                drawLine(Color(0xFF90CAF9).copy(alpha = 0.45f * edgeAlpha), Offset(ptx - 24f * s, pty + 1.5f * s), Offset(ptx - 8f * s, pty + 0.5f * s), 1.0.dp.toPx(), StrokeCap.Round)
                drawSmoothPaperPlane(ptx, pty, s * 1.05f, 0.95f * edgeAlpha, scratchPath)
            }
        }

        SpriteType.DIYA_FIREWORKS -> {
            val cycle = (elapsedSec * 0.52f) % 1f
            val burstAlpha = (1f - cycle * 0.85f) * intro
            val cx = if (((elapsedSec * 0.52f).toInt() % 2) == 0) w * 0.16f else w * 0.84f
            val cy = 22f * s
            val r = (4f + cycle * 20f) * s
            for (k in 0 until 8) {
                val a = k * (PI.toFloat() / 4f)
                drawStarFlare(cx + cos(a) * r, cy + sin(a) * r, 3.0f * s, if (k % 2 == 0) Color(0xFFFFD54F) else Color(0xFFFF8A65), burstAlpha, scratchPath)
            }
        }

        SpriteType.ELEPHANT_PARADE -> {
            if (edgeAlpha > 0.02f) {
                drawSmoothElephantSilhouette(w * t, h - 4f * s, s * 1.15f, elapsedSec * 5f, 0.92f * edgeAlpha, scratchPath)
            }
        }

        SpriteType.BOAT_ROW -> {
            if (edgeAlpha > 0.02f) {
                val by = h - 10f * s + sin(elapsedSec * 3.5f) * 1.2f * s
                drawSmoothSnakeBoat(w * t, by, s * 1.25f, 0.94f * edgeAlpha, scratchPath)
            }
        }

        SpriteType.CRESCENT_LANTERN, SpriteType.LANTERN_GLOW -> {
            val swingX = sin(elapsedSec * 1.9f) * 3.0f * s
            drawLine(rimColor.copy(alpha = 0.65f * intro), Offset(w * 0.13f, 0f), Offset(w * 0.13f + swingX, 14f * s), 1.0.dp.toPx())
            drawSmoothFanousLantern(w * 0.13f + swingX, 18f * s, s * 1.25f, 0.96f * intro, scratchPath)
        }

        SpriteType.GANESH_IDOL -> {
            val cx = w * 0.5f
            val cy = h * 0.48f
            val pulse = if (reduceMotion) 1f else 0.92f + 0.10f * sin(elapsedSec * 2.2f)
            drawSmoothSacredHalo(cx, cy, 34f * s * pulse, Color(0xFFFFCA28), Color(0xFFFF8F00), 0.72f * intro)
            drawSmoothGaneshEmblem(cx, cy, s * 2.0f, (if (isDark) 0.56f else 0.46f) * intro, scratchPath)
            val f1 = 0.5f + 0.5f * sin(elapsedSec * 9f)
            val f2 = 0.5f + 0.5f * cos(elapsedSec * 8.5f)
            drawSmoothDiya(w * 0.12f, h - 10f * s, s * 1.05f, f1, 0.94f * intro, scratchPath)
            drawSmoothDiya(w * 0.88f, h - 10f * s, s * 1.05f, f2, 0.94f * intro, scratchPath)
        }

        SpriteType.SHIVA_IDOL -> {
            val cx = w * 0.5f
            val cy = h * 0.48f
            val pulse = if (reduceMotion) 1f else 0.92f + 0.10f * sin(elapsedSec * 1.8f)
            drawSmoothSacredHalo(cx, cy, 34f * s * pulse, Color(0xFF9FA8DA), Color(0xFF5C6BC0), 0.72f * intro)
            drawSmoothShivaEmblem(cx, cy, s * 1.95f, (if (isDark) 0.58f else 0.48f) * intro, scratchPath, scratchCutPath)
            drawStarFlare(w * 0.14f, h * 0.22f, 6.2f * s, Color(0xFFFFD54F), (0.60f + 0.40f * sin(elapsedSec * 3f)) * intro, scratchPath)
            drawSmoothBlossom(w * 0.86f, h - 14f * s, 7.0f * s, Color(0xFF9FA8DA), Color(0xFFE8EAF6), 0.80f * intro)
        }

        SpriteType.SANTA_SLEIGH -> {
            val sleighX = if (reduceMotion) w * 0.18f else (w * t) - 20f * s
            val bob = if (reduceMotion) 0f else sin(elapsedSec * 2.6f) * 2.6f * s
            val sleighY = 18f * s + bob
            val alpha = if (reduceMotion) 0.96f * intro else edgeAlpha
            if (alpha > 0.02f) {
                drawSmoothSantaSleighAndReindeer(sleighX, sleighY, s * 1.0f, elapsedSec, alpha, scratchPath)
            }

            // Bottom snowy yard: 3 detailed kids building a smooth 3-stage snowman & tossing snowballs
            val groundY = h - 4f * s
            val buildCycle = if (reduceMotion) 0.9f else (elapsedSec * 0.11f) % 1f
            val stage = when {
                buildCycle < 0.30f -> 1
                buildCycle < 0.62f -> 2
                else -> 3
            }
            drawSmoothSnowman(w * 0.49f, groundY, s * 0.92f, stage, 0.96f * intro)

            val k1x = w * 0.32f + (if (reduceMotion) 0f else sin(elapsedSec * 2.0f) * 5f * s)
            val k2x = w * 0.40f
            val k3x = w * 0.61f
            val hop0 = if (reduceMotion) 0f else abs(sin(elapsedSec * 5.2f)) * 2.5f * s
            val hop1 = if (reduceMotion) 0f else abs(sin(elapsedSec * 5.8f + 1.4f)) * 2.2f * s
            val hop2 = if (reduceMotion) 0f else abs(sin(elapsedSec * 6.3f + 2.7f)) * 2.6f * s

            drawDetailedSkater(k1x, groundY - hop0, s * 0.80f, Color(0xFFEF5350), Color(0xFFC62828), Color(0xFFD32F2F), Color.White, Color(0xFFFFDBBE), false, elapsedSec * 3f, 0.95f * intro)
            drawDetailedSkater(k2x, groundY - hop1, s * 0.80f, Color(0xFF42A5F5), Color(0xFF1565C0), Color(0xFFFFCA28), Color(0xFFEF5350), Color(0xFFF5C9A5), false, elapsedSec * 3.2f + 1f, 0.95f * intro)
            drawDetailedSkater(k3x, groundY - hop2, s * 0.80f, Color(0xFF66BB6A), Color(0xFF2E7D32), Color(0xFFAB47BC), Color(0xFFFFCA28), Color(0xFFDAAD86), true, elapsedSec * 3.1f + 2f, 0.95f * intro)

            if (buildCycle >= 0.58f && !reduceMotion) {
                val tossP = (elapsedSec * 1.1f) % 1f
                val ballX = k1x + (k3x - k1x) * tossP
                val ballY = groundY - 12f * s - sin(tossP * PI.toFloat()) * 16f * s
                drawCircle(Color.White.copy(alpha = 0.94f * intro), 2.1f * s, Offset(ballX, ballY))
            }
        }

        SpriteType.DEVELOPER_BIRTHDAY -> {
            val cakeY = h - 4f * s
            val flicker = 0.5f + 0.5f * sin(elapsedSec * 10f)
            drawCircle(Color(0xFFFFCA28).copy(alpha = 0.24f * intro), 18f * s, Offset(w * 0.5f, cakeY - 12f * s))
            drawSmoothBirthdayCake(w * 0.5f, cakeY, s * 1.1f, flicker, 0.96f * intro, scratchPath)

            val bob1 = if (reduceMotion) 0f else sin(elapsedSec * 2.1f) * 3.5f * s
            val bob2 = if (reduceMotion) 0f else cos(elapsedSec * 1.9f + 1f) * 3.5f * s
            val bob3 = if (reduceMotion) 0f else sin(elapsedSec * 2.3f + 2f) * 3.2f * s
            val bob4 = if (reduceMotion) 0f else cos(elapsedSec * 2.0f + 0.5f) * 3.2f * s
            drawSmoothBalloon(w * 0.08f, h * 0.28f + bob1, s * 1.0f, Color(0xFFEF5350), 0.92f * intro)
            drawSmoothBalloon(w * 0.16f, h * 0.18f + bob2, s * 0.92f, Color(0xFFFFCA28), 0.90f * intro)
            drawSmoothBalloon(w * 0.84f, h * 0.20f + bob3, s * 0.95f, Color(0xFF26C6DA), 0.92f * intro)
            drawSmoothBalloon(w * 0.91f, h * 0.34f + bob4, s * 0.90f, Color(0xFFF48FB1), 0.90f * intro)

            val lapBob = if (reduceMotion) 0f else sin(elapsedSec * 2.4f) * 2.4f * s
            drawSmoothCodeLaptop(w * 0.24f, 18f * s + lapBob, s * 0.95f, 0.94f * intro)

            val groundY = h - 4f * s
            val h0 = if (reduceMotion) 0f else abs(sin(elapsedSec * 6.0f)) * 3.2f * s
            val h1 = if (reduceMotion) 0f else abs(sin(elapsedSec * 6.4f + 1.2f)) * 3.2f * s
            val h2 = if (reduceMotion) 0f else abs(sin(elapsedSec * 5.8f + 2.4f)) * 3.2f * s
            drawDetailedSkater(w * 0.30f, groundY - h0, s * 0.82f, Color(0xFFEF5350), Color(0xFFC62828), Color(0xFFFFCA28), Color.White, Color(0xFFFFDBBE), false, elapsedSec * 4f, 0.95f * intro)
            drawDetailedSkater(w * 0.67f, groundY - h1, s * 0.82f, Color(0xFF42A5F5), Color(0xFF1565C0), Color(0xFFEC407A), Color(0xFFFFCA28), Color(0xFFF5C9A5), true, elapsedSec * 4.2f + 1f, 0.95f * intro)
            drawDetailedSkater(w * 0.76f, groundY - h2, s * 0.82f, Color(0xFF66BB6A), Color(0xFF2E7D32), Color(0xFFAB47BC), Color(0xFFFF8A65), Color(0xFFDAAD86), true, elapsedSec * 4.1f + 2f, 0.95f * intro)

            val fwCycle = if (reduceMotion) 0.45f else (elapsedSec * 0.58f) % 1f
            val fwAlpha = (1f - fwCycle * 0.82f) * intro
            val fwR = (4f + fwCycle * 16f) * s
            val fwCx = w * 0.76f
            val fwCy = 18f * s
            for (k in 0 until 8) {
                val a = k * (PI.toFloat() / 4f)
                drawStarFlare(fwCx + cos(a) * fwR, fwCy + sin(a) * fwR, 3.0f * s, if (k % 2 == 0) Color(0xFFFFCA28) else Color(0xFFF48FB1), fwAlpha, scratchPath)
            }
        }

        SpriteType.NONE -> Unit
    }
}
