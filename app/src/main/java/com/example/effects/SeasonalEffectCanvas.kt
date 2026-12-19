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
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.model.HomeEffectQuality
import com.example.ui.components.GlassAccessibilityPrefs
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt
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
        ContextCompat.registerReceiver(
            context,
            powerReceiver,
            IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && thermalListener != null && powerManager != null) {
                runCatching { powerManager.removeThermalStatusListener(thermalListener) }
            }
            runCatching { context.unregisterReceiver(powerReceiver) }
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

    val blurModifier = if (
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        !reduceTransparency &&
        !isLightMode &&
        palette.supportsFrostedBlur
    ) {
        Modifier.graphicsLayer {
            renderEffect = createFrostedBlurEffect(10f)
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
        if (isDark) 0.50f else 0.58f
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

        // Crisp shared pixel-art unit (~2.4 dp snapped to integer device pixels)
        val px = (2.4.dp.toPx()).roundToInt().coerceAtLeast(2).toFloat()
        val rawIntro = (elapsedSec / INTRO_DURATION_SEC).coerceIn(0f, 1f)
        val inv = 1f - rawIntro
        val intro = 1f - inv * inv * inv
        val animFrame = if (reduceMotion) 0 else ((elapsedSec * 4.5f).toInt() and 1)

        // Layer A: Subtle pixel-dithered edge framing + central readability scrim
        drawPixelDitherBackdropAndScrim(
            w = w,
            h = h,
            px = px,
            rimColor = rimColor,
            scrimColor = scrimColor,
            scrimAlpha = scrimAlpha,
            intro = intro,
            isDark = isDark
        )

        // Layer A2: Theme-specific scenic backgrounds (Christmas starry night sky, Winter frozen sea horizon)
        if (theme.spriteType == SpriteType.SANTA_SLEIGH) {
            drawChristmasNightSkyBackground(w = w, h = h, px = px, intro = intro, animFrame = animFrame, isDark = isDark)
        } else if (theme.spriteType == SpriteType.SKATER_AND_KITE) {
            drawWinterFrozenSeaBackground(w = w, h = h, px = px, intro = intro, elapsedSec = elapsedSec, isDark = isDark)
        }

        // Layer B: Crisp pixel-art corner & border scenes
        drawPixelBorderArt(
            borderStyle = theme.borderStyle,
            w = w,
            h = h,
            px = px,
            intro = intro,
            elapsedSec = elapsedSec,
            animFrame = animFrame,
            isDark = isDark,
            rimColor = rimColor,
            accentColor = accentColor
        )

        // Layer C: Pixel-grid ambient particles (zero heap allocations)
        drawPixelParticles(
            pool = particlePool,
            style = theme.particleStyle,
            w = w,
            h = h,
            px = px,
            intro = intro,
            elapsedSec = elapsedSec,
            isDark = isDark,
            rimColor = rimColor,
            accentColor = accentColor
        )

        // Layer D: Handcrafted pixel-art scenes, centered idols & animated sprites
        if (!isLightQuality && theme.spriteType != SpriteType.NONE) {
            drawPixelThemeSprites(
                spriteType = theme.spriteType,
                w = w,
                h = h,
                px = px,
                intro = intro,
                elapsedSec = elapsedSec,
                animFrame = animFrame,
                reduceMotion = reduceMotion,
                isDark = isDark,
                rimColor = rimColor
            )
        }

        // Layer E: Illuminated pixel-accented rim glow matching 28dp rounded card edge
        val rimPulse = if (reduceMotion) 0.58f else 0.50f + 0.16f * sin(elapsedSec * 1.4f)
        val cornerPx = 28.dp.toPx()
        drawRoundRect(
            color = rimColor.copy(alpha = rimPulse * intro),
            cornerRadius = CornerRadius(cornerPx, cornerPx),
            style = Stroke(width = 1.6.dp.toPx())
        )
    }
}

private fun DrawScope.drawPix(x: Float, y: Float, px: Float, color: Color, wCells: Int = 1, hCells: Int = 1) {
    if (color.alpha <= 0.01f) return
    val sx = floor(x / px) * px
    val sy = floor(y / px) * px
    drawRect(
        color = color,
        topLeft = Offset(sx, sy),
        size = Size(wCells * px + 0.3f, hCells * px + 0.3f)
    )
}

private fun DrawScope.drawPixelLine(
    x0: Float,
    y0: Float,
    x1: Float,
    y1: Float,
    px: Float,
    color: Color,
    stepEvery: Int = 1
) {
    if (color.alpha <= 0.01f) return
    val c0 = (x0 / px).roundToInt()
    val r0 = (y0 / px).roundToInt()
    val c1 = (x1 / px).roundToInt()
    val r1 = (y1 / px).roundToInt()
    var dx = kotlin.math.abs(c1 - c0)
    val sx = if (c0 < c1) 1 else -1
    var dy = -kotlin.math.abs(r1 - r0)
    val sy = if (r0 < r1) 1 else -1
    var err = dx + dy
    var cx = c0
    var cy = r0
    var steps = 0
    val maxSteps = 240
    while (steps < maxSteps) {
        if (steps % stepEvery == 0) {
            drawRect(
                color = color,
                topLeft = Offset(cx * px, cy * px),
                size = Size(px + 0.3f, px + 0.3f)
            )
        }
        if (cx == c1 && cy == r1) break
        val e2 = 2 * err
        if (e2 >= dy) {
            err += dy
            cx += sx
        }
        if (e2 <= dx) {
            err += dx
            cy += sy
        }
        steps++
    }
}

private fun DrawScope.drawPixelDitherBackdropAndScrim(
    w: Float,
    h: Float,
    px: Float,
    rimColor: Color,
    scrimColor: Color,
    scrimAlpha: Float,
    intro: Float,
    isDark: Boolean
) {
    val cols = (w / px).toInt()
    val rows = (h / px).toInt()
    val topCol = rimColor.copy(alpha = (if (isDark) 0.14f else 0.11f) * intro)
    // Stepped 2x2 checkerboard pixel tint band along top 5 rows & bottom 5 rows
    val bandRows = 5
    for (r in 0 until bandRows) {
        val density = if (r < 2) 1 else if (r < 4) 2 else 3
        var c = 0
        while (c <= cols) {
            if ((c + r) % density == 0) {
                drawRect(topCol, Offset(c * px, r * px), Size(px + 0.25f, px + 0.25f))
                val br = rows - r
                if (br >= 0) {
                    drawRect(topCol, Offset(c * px, br * px), Size(px + 0.25f, px + 0.25f))
                }
            }
            c++
        }
    }

    // Center readability scrim keeps Home card title, subtitle, and buttons crisp (>= 4.5:1)
    drawRoundRect(
        brush = Brush.radialGradient(
            colors = listOf(
                scrimColor.copy(alpha = scrimAlpha),
                scrimColor.copy(alpha = scrimAlpha * 0.65f),
                Color.Transparent
            ),
            center = Offset(w * 0.5f, h * 0.50f),
            radius = maxOf(w, h) * 0.62f
        ),
        cornerRadius = CornerRadius(28.dp.toPx(), 28.dp.toPx())
    )
}

private fun DrawScope.drawPixelFrostCorners(
    w: Float,
    h: Float,
    px: Float,
    intro: Float,
    isDark: Boolean
) {
    val cols = (w / px).toInt()
    val rows = (h / px).toInt()
    val white = if (isDark) Color(0xFFE1F5FE) else Color(0xFFFFFFFF)
    val ice = Color(0xFF81D4FA)
    val reach = (min(cols, rows) * 0.28f * intro).roundToInt().coerceAtLeast(1)

    // Stepped pixel checkerboard frost creeping inward from all 4 corners
    for (r in 0..reach) {
        for (c in 0..reach) {
            val dist = c + r
            if (dist > reach) continue
            val isEdge = dist > reach - 3
            val shouldDraw = when {
                dist < reach / 3 -> true
                !isEdge -> (c + r) % 2 == 0
                else -> (c % 2 == 0 && r % 2 == 0)
            }
            if (!shouldDraw) continue
            val col = if ((c + r) % 3 == 0) ice.copy(alpha = (if (isDark) 0.22f else 0.34f) * intro)
            else white.copy(alpha = (if (isDark) 0.26f else 0.50f) * intro)
            drawRect(col, Offset(c * px, r * px), Size(px + 0.25f, px + 0.25f))
            drawRect(col, Offset((cols - c) * px, r * px), Size(px + 0.25f, px + 0.25f))
            drawRect(col, Offset(c * px, (rows - r) * px), Size(px + 0.25f, px + 0.25f))
            drawRect(col, Offset((cols - c) * px, (rows - r) * px), Size(px + 0.25f, px + 0.25f))
        }
    }

    // Crisp pixel icicles hanging from top edge
    val icicleColor = white.copy(alpha = (if (isDark) 0.55f else 0.78f) * intro)
    val icicleShade = ice.copy(alpha = 0.55f * intro)
    val gap = 7
    var c = 6
    while (c < cols - 5) {
        val len = 2 + ((c * 3) % 4)
        for (k in 0 until len) {
            drawRect(if (k == len - 1) icicleShade else icicleColor, Offset(c * px, k * px), Size(px + 0.25f, px + 0.25f))
        }
        c += gap
    }

    // Stepped pixel frost crack branches from corners
    val crackCol = white.copy(alpha = 0.72f * intro)
    val cr = min(w, h) * 0.26f * intro
    drawPixelLine(0f, 0f, cr * 0.9f, cr * 0.7f, px, crackCol)
    drawPixelLine(cr * 0.45f, cr * 0.35f, cr * 0.8f, cr * 0.12f, px, crackCol)
    drawPixelLine(w, 0f, w - cr * 0.9f, cr * 0.7f, px, crackCol)
    drawPixelLine(w - cr * 0.45f, cr * 0.35f, w - cr * 0.8f, cr * 0.14f, px, crackCol)
    drawPixelLine(0f, h, cr * 0.8f, h - cr * 0.6f, px, crackCol)
    drawPixelLine(w, h, w - cr * 0.8f, h - cr * 0.6f, px, crackCol)

    // Thin pixel snowstrip along bottom edge
    var sc = 0
    while (sc <= cols) {
        val mound = if ((sc / 5) % 2 == 0) 2 else 1
        for (k in 0 until mound) {
            drawRect(
                white.copy(alpha = (if (isDark) 0.30f else 0.62f) * intro),
                Offset(sc * px, (rows - k) * px),
                Size(px + 0.25f, px + 0.25f)
            )
        }
        sc++
    }
}

private fun DrawScope.drawPixelBorderArt(
    borderStyle: BorderStyle,
    w: Float,
    h: Float,
    px: Float,
    intro: Float,
    elapsedSec: Float,
    animFrame: Int,
    isDark: Boolean,
    rimColor: Color,
    accentColor: Color
) {
    val cols = (w / px).toInt()
    val rows = (h / px).toInt()

    when (borderStyle) {
        BorderStyle.FROST_CRACKS -> drawPixelFrostCorners(w, h, px, intro, isDark)

        BorderStyle.VINES -> {
            val leaf = if (isDark) Color(0xFF66BB6A) else Color(0xFF388E3C)
            val darkLeaf = if (isDark) Color(0xFF2E7D32) else Color(0xFF1B5E20)
            val reach = min(w, h) * 0.26f * intro
            drawPixelLine(0f, reach * 0.7f, reach * 0.9f, 0f, px, darkLeaf)
            drawPixelLine(0f, reach * 0.62f, reach * 0.78f, 0f, px, leaf)
            drawPixelLine(w, h - reach * 0.7f, w - reach * 0.9f, h, px, darkLeaf)
            drawPixelLine(w, h - reach * 0.62f, w - reach * 0.78f, h, px, leaf)
            PixelArtSprites.blossomPink.draw(this, reach * 0.22f, reach * 0.14f, px, alpha = 0.88f * intro)
            PixelArtSprites.blossomPink.draw(this, w - reach * 0.56f, h - reach * 0.44f, px, alpha = 0.82f * intro)
            PixelArtSprites.blossomPink.draw(this, w - 12 * px, 4 * px, px * 0.8f, alpha = 0.75f * intro)
        }

        BorderStyle.SUN_RAYS -> {
            val sunGold = Color(0xFFFFCA28)
            val sunCore = Color(0xFFFFF59D)
            val cx = w - 6 * px
            val cy = 5 * px
            // Crisp stepped pixel sun disc in top-right corner
            for (r in -5..5) {
                for (c in -5..5) {
                    val d2 = c * c + r * r
                    if (d2 <= 18) {
                        drawPix(cx + c * px, cy + r * px, px, sunCore.copy(alpha = 0.85f * intro))
                    } else if (d2 <= 28) {
                        drawPix(cx + c * px, cy + r * px, px, sunGold.copy(alpha = 0.55f * intro))
                    }
                }
            }
            // Stepped pixel sun rays alternating length
            val rayPhase = (elapsedSec * 0.6f).toInt()
            for (k in 0..4) {
                val angle = 2.05f + k * 0.24f
                val len = ((14 + ((k + rayPhase) % 2) * 5) * px) * intro
                drawPixelLine(
                    cx + cos(angle) * 7 * px,
                    cy + sin(angle) * 7 * px,
                    cx + cos(angle) * len,
                    cy + sin(angle) * len,
                    px,
                    sunGold.copy(alpha = 0.52f * intro),
                    stepEvery = 2
                )
            }
        }

        BorderStyle.RAIN_DROPS -> {
            PixelArtSprites.rainCloud.draw(this, 3 * px, 2 * px, px, alpha = (if (isDark) 0.55f else 0.78f) * intro)
            PixelArtSprites.rainCloud.draw(this, w - 19 * px, 3 * px, px, alpha = (if (isDark) 0.48f else 0.68f) * intro, flipX = true)
            // Pixel puddle shimmer strip along bottom edge
            val waterCol = if (isDark) Color(0xFF4DD0E1) else Color(0xFF0097A7)
            var c = 0
            while (c <= cols) {
                val wave = ((c + (elapsedSec * 4f).toInt()) % 5)
                if (wave < 3) {
                    drawRect(waterCol.copy(alpha = 0.42f * intro), Offset(c * px, (rows - 1) * px), Size(px + 0.25f, px + 0.25f))
                }
                if (wave == 0) {
                    drawRect(Color.White.copy(alpha = 0.48f * intro), Offset(c * px, (rows - 2) * px), Size(px + 0.25f, px + 0.25f))
                }
                c++
            }
        }

        BorderStyle.AUTUMN_LEAVES -> {
            PixelArtSprites.leafOrange.draw(this, 2 * px, 2 * px, px, alpha = 0.85f * intro)
            PixelArtSprites.leafGold.draw(this, 8 * px, 4 * px, px, alpha = 0.78f * intro)
            PixelArtSprites.leafGold.draw(this, w - 9 * px, 2 * px, px, alpha = 0.82f * intro, flipX = true)
            PixelArtSprites.leafOrange.draw(this, w - 15 * px, 5 * px, px, alpha = 0.74f * intro)
            PixelArtSprites.leafOrange.draw(this, 3 * px, h - 8 * px, px, alpha = 0.68f * intro)
            PixelArtSprites.leafGold.draw(this, w - 9 * px, h - 8 * px, px, alpha = 0.72f * intro, flipX = true)
        }

        BorderStyle.TRICOLOR_RIBBON -> {
            val saffron = Color(0xFFFF9933).copy(alpha = 0.90f * intro)
            val white = Color(0xFFFFFFFF).copy(alpha = 0.92f * intro)
            val green = Color(0xFF138808).copy(alpha = 0.90f * intro)
            val navy = Color(0xFF1A237E).copy(alpha = 0.82f * intro)
            val spanCells = (cols * 0.36f * intro).toInt()
            // Top-left & bottom-right crisp stepped tricolor ribbon
            for (c in 3..spanCells) {
                drawRect(saffron, Offset(c * px, 1 * px), Size(px + 0.25f, px + 0.25f))
                if (c <= spanCells - 2) drawRect(white, Offset(c * px, 2 * px), Size(px + 0.25f, px + 0.25f))
                if (c <= spanCells - 4) drawRect(green, Offset(c * px, 3 * px), Size(px + 0.25f, px + 0.25f))

                val bc = cols - c
                drawRect(green, Offset(bc * px, (rows - 1) * px), Size(px + 0.25f, px + 0.25f))
                if (c <= spanCells - 2) drawRect(white, Offset(bc * px, (rows - 2) * px), Size(px + 0.25f, px + 0.25f))
                if (c <= spanCells - 4) drawRect(saffron, Offset(bc * px, (rows - 3) * px), Size(px + 0.25f, px + 0.25f))
            }
            // Tiny pixel Ashoka Chakra ring in upper-right corner
            val wheelX = w - 10 * px
            val wheelY = 9 * px
            for (k in 0 until 8) {
                val a = k * (PI.toFloat() / 4f) + (if (animFrame == 0) 0f else 0.39f)
                drawPix(wheelX + cos(a) * 4 * px, wheelY + sin(a) * 4 * px, px, navy)
            }
            drawPix(wheelX, wheelY, px, navy)
        }

        BorderStyle.KARNATAKA_RIBBON -> {
            val yellow = Color(0xFFFFD600).copy(alpha = 0.92f * intro)
            val red = Color(0xFFD50000).copy(alpha = 0.90f * intro)
            // Pixel pennant bunting along top edge
            val spanCells = (cols * 0.42f * intro).toInt()
            for (c in 3..spanCells) {
                drawRect(yellow, Offset(c * px, 1 * px), Size(px + 0.25f, px + 0.25f))
                drawRect(red, Offset(c * px, 2 * px), Size(px + 0.25f, px + 0.25f))
                val bc = cols - c
                drawRect(yellow, Offset(bc * px, (rows - 2) * px), Size(px + 0.25f, px + 0.25f))
                drawRect(red, Offset(bc * px, (rows - 1) * px), Size(px + 0.25f, px + 0.25f))
            }
            PixelArtSprites.marigoldYellow.draw(this, w - 9 * px, 3 * px, px * 0.85f, alpha = 0.85f * intro)
            PixelArtSprites.marigoldOrange.draw(this, 3 * px, h - 8 * px, px * 0.85f, alpha = 0.85f * intro)
        }

        BorderStyle.CHARKHA_WEAVE -> {
            val gold = Color(0xFFD4AF37).copy(alpha = 0.65f * intro)
            val wheelX = w - 11 * px
            val wheelY = 10 * px
            for (k in 0 until 8) {
                val a = k * (PI.toFloat() / 4f) + elapsedSec * 0.6f
                drawPixelLine(wheelX, wheelY, wheelX + cos(a) * 5 * px, wheelY + sin(a) * 5 * px, px, gold)
            }
            // Khadi dashed weave border along top and bottom
            var c = 6
            while (c < cols - 5) {
                if (c % 2 == 0) {
                    drawRect(gold, Offset(c * px, 2 * px), Size(px + 0.25f, px + 0.25f))
                    drawRect(gold, Offset(c * px, (rows - 2) * px), Size(px + 0.25f, px + 0.25f))
                }
                c++
            }
        }

        BorderStyle.BOOK_GOLD -> {
            PixelArtSprites.openBook.draw(this, 4 * px, 4 * px, px, alpha = 0.90f * intro)
            val starA = if (animFrame == 0) 0.90f else 0.55f
            PixelArtSprites.starGold.draw(this, w - 10 * px, 4 * px, px, alpha = starA * intro)
        }

        BorderStyle.COLOR_SPLASH -> {
            val colors = arrayOf(
                Color(0xFFEC407A),
                Color(0xFFFF9800),
                Color(0xFF26C6DA),
                Color(0xFF8BC34A)
            )
            val cornerOrigins = arrayOf(
                0f to 0f,
                w to 0f,
                0f to h,
                w to h
            )
            val rad = (7 * intro).roundToInt().coerceAtLeast(1)
            cornerOrigins.forEachIndexed { idx, (ox, oy) ->
                val baseCol = colors[idx].copy(alpha = (if (isDark) 0.52f else 0.45f) * intro)
                for (dy in -rad..rad) {
                    for (dx in -rad..rad) {
                        val d = kotlin.math.abs(dx) + kotlin.math.abs(dy)
                        if (d <= rad && (d < rad / 2 || (dx + dy + idx) % 2 == 0)) {
                            drawPix(ox + dx * px, oy + dy * px, px, baseCol)
                        }
                    }
                }
            }
        }

        BorderStyle.MARIGOLD_TORAN -> {
            val green = Color(0xFF2E7D32).copy(alpha = 0.90f * intro)
            val leafLight = Color(0xFF66BB6A).copy(alpha = 0.90f * intro)
            val startC = 5
            val endC = cols - 5
            var idx = 0
            var c = startC
            while (c <= endC) {
                val sag = (sin((c - startC).toFloat() / (endC - startC).coerceAtLeast(1) * PI.toFloat()) * 2.5f).roundToInt()
                val baseR = 1 + sag
                drawRect(Color(0xFF5D4037).copy(alpha = 0.8f * intro), Offset(c * px, baseR * px), Size(px + 0.25f, px + 0.25f))
                if (idx % 6 == 0) {
                    // Crisp pixel mango leaf hanging down
                    drawRect(green, Offset(c * px, (baseR + 1) * px), Size(px + 0.25f, px + 0.25f))
                    drawRect(leafLight, Offset(c * px, (baseR + 2) * px), Size(px + 0.25f, px + 0.25f))
                    drawRect(green, Offset((c - 1) * px, (baseR + 2) * px), Size(px + 0.25f, px + 0.25f))
                    drawRect(green, Offset((c + 1) * px, (baseR + 2) * px), Size(px + 0.25f, px + 0.25f))
                    drawRect(green, Offset(c * px, (baseR + 3) * px), Size(px + 0.25f, px + 0.25f))
                } else if (idx % 6 == 3) {
                    val flower = if ((idx / 6) % 2 == 0) PixelArtSprites.marigoldOrange else PixelArtSprites.marigoldYellow
                    flower.draw(this, (c - 2) * px, baseR * px, px * 0.72f, alpha = 0.92f * intro)
                }
                c++
                idx++
            }
        }

        BorderStyle.CRESCENT_STARS -> {
            PixelArtSprites.crescentMoon.draw(this, w - 15 * px, 4 * px, px, alpha = 0.94f * intro)
            val s1 = if (animFrame == 0) 0.92f else 0.50f
            val s2 = if (animFrame == 1) 0.92f else 0.50f
            PixelArtSprites.starGold.draw(this, w - 22 * px, 8 * px, px * 0.85f, alpha = s1 * intro)
            PixelArtSprites.starGold.draw(this, w - 7 * px, 15 * px, px * 0.75f, alpha = s2 * intro)
        }

        BorderStyle.POOKALAM -> {
            val rings = arrayOf(Color(0xFFFFC107), Color(0xFFFF5722), Color(0xFFE91E63), Color(0xFF4CAF50))
            val corners = arrayOf(0f to h, w to h)
            corners.forEach { (cx, cy) ->
                val maxR = (10 * intro).roundToInt().coerceAtLeast(1)
                for (r in -maxR..0) {
                    for (c in -maxR..maxR) {
                        val d = kotlin.math.sqrt((c * c + r * r).toFloat())
                        if (d <= maxR) {
                            val ringIdx = ((d / maxR) * rings.size).toInt().coerceIn(0, rings.lastIndex)
                            drawPix(cx + c * px, cy + r * px, px, rings[ringIdx].copy(alpha = 0.62f * intro))
                        }
                    }
                }
            }
        }

        BorderStyle.MYSURU_LIGHTS -> {
            val gold = Color(0xFFFFD54F)
            val orange = Color(0xFFFF8F00)
            var c = 5
            var i = 0
            while (c <= cols - 5) {
                val lit = (i + (elapsedSec * 4f).toInt()) % 2 == 0
                val col = if (i % 2 == 0) gold else orange
                drawRect(Color(0xFF5D4037).copy(alpha = 0.65f * intro), Offset(c * px, 1 * px), Size(px + 0.25f, px + 0.25f))
                drawRect(col.copy(alpha = (if (lit) 0.96f else 0.42f) * intro), Offset(c * px, 2 * px), Size(px + 0.25f, px + 0.25f))
                if (lit) {
                    drawRect(Color.White.copy(alpha = 0.72f * intro), Offset(c * px, 2 * px), Size(px * 0.55f, px * 0.55f))
                    drawRect(col.copy(alpha = 0.26f * intro), Offset((c - 1) * px, 2 * px), Size(px + 0.25f, px + 0.25f))
                    drawRect(col.copy(alpha = 0.26f * intro), Offset((c + 1) * px, 2 * px), Size(px + 0.25f, px + 0.25f))
                }
                c += 4
                i++
            }
        }

        BorderStyle.DIYA_ROW -> {
            val spots = arrayOf(w * 0.08f, w * 0.20f, w * 0.72f, w * 0.84f)
            spots.forEachIndexed { idx, sx ->
                val sprite = if ((animFrame + idx) % 2 == 0) PixelArtSprites.diyaFrameA else PixelArtSprites.diyaFrameB
                val dy = h - 10 * px
                // Stepped pixel halo behind flame
                val haloCol = Color(0xFFFFB300).copy(alpha = 0.24f * intro)
                drawPix(sx + 3 * px, dy - 1 * px, px, haloCol, wCells = 5, hCells = 5)
                sprite.draw(this, sx, dy, px, alpha = 0.96f * intro)
            }
        }

        BorderStyle.FAIRY_LIGHTS -> {
            val palette = arrayOf(Color(0xFFEF5350), Color(0xFFFFCA28), Color(0xFF66BB6A), Color(0xFF42A5F5))
            val green = Color(0xFF2E7D32).copy(alpha = 0.78f * intro)
            var c = 4
            var i = 0
            while (c <= cols - 4) {
                val sag = (sin((c - 4).toFloat() / (cols - 8).coerceAtLeast(1) * PI.toFloat()) * 2.2f).roundToInt()
                val r = 1 + sag
                drawRect(green, Offset(c * px, r * px), Size(px + 0.25f, px + 0.25f))
                if (c + 1 <= cols - 4) drawRect(green, Offset((c + 1) * px, r * px), Size(px + 0.25f, px + 0.25f))
                if (i % 2 == 0) {
                    val lit = ((i / 2) + (elapsedSec * 3.5f).toInt()) % 2 == 0
                    val bulb = palette[(i / 2) % palette.size]
                    drawRect(
                        bulb.copy(alpha = (if (lit) 0.98f else 0.40f) * intro),
                        Offset(c * px, (r + 1) * px),
                        Size(px + 0.25f, px + 0.25f)
                    )
                }
                c += 3
                i++
            }
            // Crisp corner snow puffs
            val snow = Color.White.copy(alpha = (if (isDark) 0.40f else 0.65f) * intro)
            for (sc in 0..8) {
                val m = if (sc < 4) 2 else 1
                for (k in 0 until m) {
                    drawRect(snow, Offset(sc * px, (rows - k) * px), Size(px + 0.25f, px + 0.25f))
                    drawRect(snow, Offset((cols - sc) * px, (rows - k) * px), Size(px + 0.25f, px + 0.25f))
                }
            }
        }

        BorderStyle.SPARKLE_GOLD -> {
            val s1 = if (animFrame == 0) 0.95f else 0.55f
            val s2 = if (animFrame == 1) 0.95f else 0.55f
            PixelArtSprites.starGold.draw(this, 5 * px, 5 * px, px, alpha = s1 * intro)
            PixelArtSprites.starGold.draw(this, w - 10 * px, 5 * px, px, alpha = s2 * intro)
            PixelArtSprites.starWhite.draw(this, 7 * px, h - 10 * px, px * 0.85f, alpha = s2 * intro)
            PixelArtSprites.starGold.draw(this, w - 12 * px, h - 10 * px, px * 0.85f, alpha = s1 * intro)
        }

        BorderStyle.KITE_BORDER -> {
            PixelArtSprites.kiteAmber.draw(this, 4 * px, 3 * px, px * 0.9f, alpha = 0.92f * intro)
            PixelArtSprites.kiteRose.draw(this, w - 14 * px, 4 * px, px * 0.9f, alpha = 0.92f * intro)
            // Pixel sugarcane accents in lower corners
            val cane = Color(0xFF8BC34A).copy(alpha = 0.82f * intro)
            val node = Color(0xFF33691E).copy(alpha = 0.85f * intro)
            for (k in 0..7) {
                drawRect(if (k % 3 == 0) node else cane, Offset(4 * px, (rows - k) * px), Size(px + 0.25f, px + 0.25f))
                drawRect(if (k % 3 == 0) node else cane, Offset((cols - 4) * px, (rows - k) * px), Size(px + 0.25f, px + 0.25f))
            }
        }

        BorderStyle.RUDRAKSHA_LOTUS -> {
            PixelArtSprites.blossomPink.draw(this, 4 * px, h - 9 * px, px, alpha = 0.72f * intro, colorOverride = rimColor.copy(alpha = 0.75f))
            PixelArtSprites.starGold.draw(this, w - 10 * px, 4 * px, px, alpha = (if (animFrame == 0) 0.88f else 0.50f) * intro)
        }

        BorderStyle.THREAD_GARLAND -> {
            val thread = Color(0xFFE91E63).copy(alpha = 0.85f * intro)
            val gold = Color(0xFFFFCA28).copy(alpha = 0.90f * intro)
            drawPixelLine(w * 0.68f, 3 * px, w - 2 * px, 10 * px, px, thread)
            drawPixelLine(w * 0.68f, 4 * px, w - 2 * px, 11 * px, px, gold, stepEvery = 2)
            PixelArtSprites.rakhiMedallion.draw(this, w - 14 * px, 4 * px, px, alpha = 0.96f * intro)
        }

        BorderStyle.BIRTHDAY_BUNTING -> {
            val flagColors = arrayOf(
                Color(0xFFEF5350),
                Color(0xFFFFCA28),
                Color(0xFF26C6DA),
                Color(0xFFAB47BC),
                Color(0xFF66BB6A)
            )
            val startC = 4
            val endC = cols - 4
            var idx = 0
            var c = startC
            while (c <= endC - 2) {
                val sag = (sin((c - startC).toFloat() / (endC - startC).coerceAtLeast(1) * PI.toFloat()) * 2.0f).roundToInt()
                val baseR = 1 + sag
                val flagCol = flagColors[idx % flagColors.size].copy(alpha = 0.92f * intro)
                drawRect(Color(0xFFFFFFFF).copy(alpha = 0.72f * intro), Offset(c * px, baseR * px), Size(4 * px, px * 0.65f))
                drawRect(flagCol, Offset(c * px, (baseR + 1) * px), Size(3 * px, px))
                drawRect(flagCol, Offset((c + 1) * px, (baseR + 2) * px), Size(px, px))
                c += 5
                idx++
            }
        }
    }
}

private fun DrawScope.drawPixelParticles(
    pool: ParticlePool,
    style: ParticleStyle,
    w: Float,
    h: Float,
    px: Float,
    intro: Float,
    elapsedSec: Float,
    isDark: Boolean,
    rimColor: Color,
    accentColor: Color
) {
    if (style == ParticleStyle.NONE || pool.activeCount <= 0) return

    for (i in 0 until pool.activeCount) {
        val sx = pool.x[i] * w
        val sy = pool.y[i] * h
        val a = pool.alpha[i] * intro
        val slot = pool.colorSlot[i]

        when (style) {
            ParticleStyle.SNOW -> {
                val col = if (isDark) Color(0xFFE3F5FF) else Color(0xFFFFFFFF)
                if (i % 7 == 0) {
                    PixelArtSprites.snowflake5.draw(this, sx, sy, px * 0.68f, alpha = a)
                } else if (i % 3 == 0) {
                    drawRect(col.copy(alpha = a), Offset(sx, sy), Size(px + 0.2f, px + 0.2f))
                    drawRect(Color(0xFFB3E5FC).copy(alpha = a * 0.8f), Offset(sx + px, sy), Size(px + 0.2f, px + 0.2f))
                } else {
                    drawRect(col.copy(alpha = a), Offset(sx, sy), Size(px + 0.2f, px + 0.2f))
                }
            }

            ParticleStyle.RAIN -> {
                val rainCol = (if (isDark) Color(0xFF90CAF9) else Color(0xFF0288D1)).copy(alpha = a)
                val len = if (i % 2 == 0) 3 else 2
                for (k in 0 until len) {
                    drawRect(rainCol, Offset(sx - k * px * 0.4f, sy + k * px), Size(px * 0.72f, px + 0.2f))
                }
            }

            ParticleStyle.PETALS -> {
                val col = when (slot) {
                    0 -> Color(0xFFF48FB1)
                    1 -> Color(0xFFFFD54F)
                    2 -> Color(0xFFF8BBD0)
                    else -> Color(0xFFFFCCBC)
                }.copy(alpha = a)
                drawRect(col, Offset(sx, sy), Size(px + 0.2f, px + 0.2f))
                if (i % 3 == 0) drawRect(col, Offset(sx + px, sy + px * 0.4f), Size(px * 0.85f, px * 0.85f))
            }

            ParticleStyle.MARIGOLD -> {
                val col = when (slot) {
                    0 -> Color(0xFFFF9800)
                    1 -> Color(0xFFFFC107)
                    2 -> Color(0xFFFF5722)
                    else -> Color(0xFFFFF176)
                }.copy(alpha = a)
                drawRect(col, Offset(sx, sy), Size(px + 0.2f, px + 0.2f))
                if (i % 4 == 0) {
                    val flower = if (slot % 2 == 0) PixelArtSprites.marigoldOrange else PixelArtSprites.marigoldYellow
                    flower.draw(this, sx, sy, px * 0.55f, alpha = a * 0.9f)
                }
            }

            ParticleStyle.LEAVES -> {
                val leaf = if (slot % 2 == 0) PixelArtSprites.leafOrange else PixelArtSprites.leafGold
                leaf.draw(this, sx, sy, px * 0.65f, alpha = a)
            }

            ParticleStyle.LANTERNS -> {
                if (i % 3 == 0) {
                    PixelArtSprites.skyLantern.draw(this, sx, sy, px * 0.70f, alpha = a)
                } else {
                    drawRect(Color(0xFFFFB300).copy(alpha = a * 0.9f), Offset(sx, sy), Size(px + 0.2f, px + 0.2f))
                }
            }

            ParticleStyle.STARS, ParticleStyle.SPARKS -> {
                val twinkle = 0.45f + 0.55f * sin(elapsedSec * 3.4f + pool.phase[i])
                val col = if (slot == 0) Color(0xFFFFE082) else if (slot == 1) rimColor else accentColor
                if (i % 5 == 0) {
                    PixelArtSprites.starGold.draw(this, sx, sy, px * 0.62f, alpha = a * twinkle)
                } else {
                    drawRect(col.copy(alpha = a * twinkle), Offset(sx, sy), Size(px + 0.2f, px + 0.2f))
                }
            }

            ParticleStyle.COLOR_POWDER -> {
                val col = when (slot) {
                    0 -> Color(0xFFEC407A)
                    1 -> Color(0xFFFF9800)
                    2 -> Color(0xFF26C6DA)
                    else -> Color(0xFF9CCC65)
                }.copy(alpha = a)
                drawRect(col, Offset(sx, sy), Size(px * 1.15f, px * 1.15f))
            }

            ParticleStyle.CONFETTI -> {
                val col = when (slot) {
                    0 -> Color(0xFFFF9933)
                    1 -> Color(0xFFFFFFFF)
                    2 -> Color(0xFF138808)
                    else -> Color(0xFF42A5F5)
                }.copy(alpha = a)
                drawRect(col, Offset(sx, sy), Size(px * 1.25f, px * 0.85f))
            }

            ParticleStyle.SUN_SEEDS -> {
                val col = (if (slot % 2 == 0) Color(0xFFFFD54F) else Color(0xFFFFF8E1)).copy(alpha = a)
                drawRect(col, Offset(sx, sy), Size(px + 0.2f, px + 0.2f))
            }

            ParticleStyle.NONE -> Unit
        }
    }
}

private fun DrawScope.drawChristmasNightSkyBackground(
    w: Float,
    h: Float,
    px: Float,
    intro: Float,
    animFrame: Int,
    isDark: Boolean
) {
    val cols = (w / px).toInt()
    val rows = (h / px).toInt()
    // Checkerboard twilight sky wash across upper 38% so Santa & moon pop cleanly in both Light & Dark
    val skyDeep = if (isDark) Color(0xFF0A142E) else Color(0xFF1F3B68)
    val skyMid = if (isDark) Color(0xFF132245) else Color(0xFF395D94)
    val skyRows = (rows * 0.40f).roundToInt().coerceAtLeast(10)
    for (r in 0..skyRows) {
        val ratio = r.toFloat() / skyRows
        val alpha = (if (isDark) 0.62f else 0.30f) * (1f - ratio * 0.85f) * intro
        if (alpha <= 0.02f) continue
        for (c in 0..cols) {
            val dither = ratio < 0.45f || (c + r) % 2 == 0
            if (dither) {
                val col = if (ratio < 0.38f) skyDeep else skyMid
                drawRect(col.copy(alpha = alpha), Offset(c * px, r * px), Size(px + 0.3f, px + 0.3f))
            }
        }
    }

    // Crisp pixel full moon in upper-right sky with subtle stepped halo
    val moonX = w - 21 * px
    val moonY = 5 * px
    drawPix(moonX - 1 * px, moonY - 1 * px, px, Color(0xFFFFF8E1).copy(alpha = (if (isDark) 0.16f else 0.22f) * intro), wCells = 12, hCells = 12)
    PixelArtSprites.fullMoonPixel.draw(this, moonX, moonY, px, alpha = (if (isDark) 0.92f else 0.85f) * intro)

    // Twinkling pixel stars in upper sky band
    val starPositions = arrayOf(
        0.10f to 0.10f, 0.22f to 0.07f, 0.34f to 0.14f, 0.48f to 0.08f,
        0.61f to 0.12f, 0.72f to 0.07f, 0.15f to 0.21f, 0.56f to 0.20f
    )
    starPositions.forEachIndexed { idx, (fx, fy) ->
        val twinkle = if ((idx + animFrame) % 2 == 0) 0.90f else 0.42f
        val starCol = if (idx % 3 == 0) Color(0xFFFFE082) else Color(0xFFFFFFFF)
        drawPix(w * fx, h * fy, px, starCol.copy(alpha = twinkle * intro))
    }

    // Snowy horizon drift + pine silhouettes + cozy cabin with glowing window along bottom
    val snowCol = if (isDark) Color(0xFFDCEEFF) else Color(0xFFFFFFFF)
    val snowShade = Color(0xFF90CAF9)
    for (c in 0..cols) {
        val hill = 2 + (if (((c / 7) % 2 == 0)) 1 else 0)
        for (k in 0 until hill) {
            val col = if (k == hill - 1) snowCol else snowShade
            drawRect(col.copy(alpha = (if (isDark) 0.44f else 0.68f) * intro), Offset(c * px, (rows - k) * px), Size(px + 0.3f, px + 0.3f))
        }
    }
    PixelArtSprites.pineTreeSnowy.draw(this, 3 * px, h - 13 * px, px * 0.95f, alpha = (if (isDark) 0.76f else 0.68f) * intro)
    PixelArtSprites.pineTreeSnowy.draw(this, 12 * px, h - 11 * px, px * 0.8f, alpha = (if (isDark) 0.66f else 0.58f) * intro)
    PixelArtSprites.cozyCabin.draw(this, w - 25 * px, h - 11 * px, px * 0.95f, alpha = (if (isDark) 0.88f else 0.80f) * intro)
    PixelArtSprites.pineTreeSnowy.draw(this, w - 12 * px, h - 13 * px, px * 0.95f, alpha = (if (isDark) 0.78f else 0.70f) * intro)
}

private fun DrawScope.drawWinterFrozenSeaBackground(
    w: Float,
    h: Float,
    px: Float,
    intro: Float,
    elapsedSec: Float,
    isDark: Boolean
) {
    val cols = (w / px).toInt()
    val rows = (h / px).toInt()
    // Frozen sea ice sheet spanning bottom ~11 pixel rows
    val iceRows = 11
    val deepSea = if (isDark) Color(0xFF0A223D) else Color(0xFF0277BD)
    val iceMid = if (isDark) Color(0xFF285C84) else Color(0xFF81D4FA)
    val iceLight = if (isDark) Color(0xFF64B5F6) else Color(0xFFB3E5FC)
    val iceGlint = if (isDark) Color(0xFFE1F5FE) else Color(0xFFFFFFFF)

    for (r in 0..iceRows) {
        val ry = rows - r
        if (ry < 0) continue
        val col = when {
            r <= 1 -> deepSea.copy(alpha = (if (isDark) 0.58f else 0.34f) * intro)
            r == iceRows -> iceGlint.copy(alpha = (if (isDark) 0.54f else 0.76f) * intro)
            r >= iceRows - 3 -> iceLight.copy(alpha = (if (isDark) 0.36f else 0.48f) * intro)
            else -> iceMid.copy(alpha = (if (isDark) 0.34f else 0.40f) * intro)
        }
        for (c in 0..cols) {
            if (r > 1 && r < iceRows - 1 && (c + r) % 7 == 0) {
                drawRect(iceGlint.copy(alpha = 0.25f * intro), Offset(c * px, ry * px), Size(px + 0.3f, px + 0.3f))
            } else {
                drawRect(col, Offset(c * px, ry * px), Size(px + 0.3f, px + 0.3f))
            }
        }
    }

    // Stepped pixel cracks spreading across the frozen sea surface
    val crackCol = iceGlint.copy(alpha = (if (isDark) 0.60f else 0.80f) * intro)
    val iceTopY = h - iceRows * px
    drawPixelLine(w * 0.22f, iceTopY + 2 * px, w * 0.34f, iceTopY + 6 * px, px, crackCol)
    drawPixelLine(w * 0.34f, iceTopY + 6 * px, w * 0.42f, iceTopY + 4 * px, px, crackCol)
    drawPixelLine(w * 0.52f, iceTopY + 3 * px, w * 0.61f, iceTopY + 7 * px, px, crackCol)

    // Cut frozen glass circle (ice-fishing hole) carved in the right frozen sea surface
    val holeCx = w * 0.74f
    val holeCy = h - 5 * px
    val waterDark = if (isDark) Color(0xFF041A2E) else Color(0xFF01579B)
    val waterShimmer = Color(0xFF4FC3F7)
    val rippleShift = (elapsedSec * 2.5f).toInt() % 3
    for (dy in -3..3) {
        for (dx in -6..6) {
            val nd = (dx * dx) / 36f + (dy * dy) / 9f
            if (nd <= 0.76f) {
                val isRipple = (kotlin.math.abs(dx) + rippleShift) % 4 == 0 && dy == 0
                drawPix(
                    holeCx + dx * px,
                    holeCy + dy * px,
                    px,
                    if (isRipple) waterShimmer.copy(alpha = 0.78f * intro) else waterDark.copy(alpha = 0.86f * intro)
                )
            } else if (nd <= 1.15f) {
                // Crisp white/cyan cut-glass ice rim
                drawPix(
                    holeCx + dx * px,
                    holeCy + dy * px,
                    px,
                    (if (dy < 0) iceGlint else iceLight).copy(alpha = 0.92f * intro)
                )
            }
        }
    }
    // Cut circular ice slab resting cleanly beside the fishing hole
    val slabCx = holeCx - 11 * px
    val slabCy = h - 3 * px
    for (dy in -1..1) {
        for (dx in -3..3) {
            val nd = (dx * dx) / 9f + (dy * dy) / 2.2f
            if (nd <= 1f) {
                drawPix(slabCx + dx * px, slabCy + dy * px, px, (if (dy < 0) iceGlint else iceLight).copy(alpha = 0.88f * intro))
            }
        }
    }

    // Small snow-dusted evergreen pine framing far-left bank
    PixelArtSprites.pineTreeSnowy.draw(this, 2 * px, iceTopY - 9 * px, px * 0.85f, alpha = (if (isDark) 0.68f else 0.60f) * intro)
}

private fun DrawScope.drawPixelThemeSprites(
    spriteType: SpriteType,
    w: Float,
    h: Float,
    px: Float,
    intro: Float,
    elapsedSec: Float,
    animFrame: Int,
    reduceMotion: Boolean,
    isDark: Boolean,
    rimColor: Color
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
            val iceTopY = h - 11 * px
            // Animated skater gliding smoothly back & forth on the left/center frozen sea surface
            val skateLoop = if (reduceMotion) 0.25f else (elapsedSec * 0.08f) % 2f
            val goingRight = skateLoop <= 1f
            val progress = if (goingRight) skateLoop else (2f - skateLoop)
            val minX = w * 0.08f
            val maxX = w * 0.50f
            val sx = minX + (maxX - minX) * progress
            val sy = iceTopY - 8 * px
            val trailDir = if (goingRight) -1f else 1f
            val trailCol = Color(0xFFE1F5FE).copy(alpha = 0.78f * intro)
            for (d in 1..8) {
                if (d % 2 == 0) {
                    drawPix(sx + trailDir * d * 2 * px, sy + 11 * px, px, trailCol)
                }
            }
            val skater = if (animFrame == 0) PixelArtSprites.skaterFrameA else PixelArtSprites.skaterFrameB
            skater.draw(this, sx, sy, px, alpha = 0.96f * intro, flipX = !goingRight)

            // Cozy pixel ice fisher seated right beside the cut frozen glass circle with leaping fish animation
            val holeCx = w * 0.74f
            val holeCy = h - 5 * px
            val fisherX = holeCx - 16 * px
            val fisherY = iceTopY - 8 * px
            val fishCycle = if (reduceMotion) 0.15f else (elapsedSec * 0.22f) % 1f
            val fishJumping = fishCycle > 0.72f
            val fisher = if (fishJumping && animFrame == 1) PixelArtSprites.iceFisherFrameB else PixelArtSprites.iceFisherFrameA
            fisher.draw(this, fisherX, fisherY, px, alpha = 0.96f * intro)

            // Crisp fishing line dipping from rod tip down into the cut glass ice hole
            val rodTipX = fisherX + (if (fishJumping && animFrame == 1) 10 else 11) * px
            val rodTipY = fisherY + (if (fishJumping && animFrame == 1) 3 else 7) * px
            drawPixelLine(
                rodTipX,
                rodTipY,
                holeCx,
                holeCy,
                px,
                Color(0xFFFFFFFF).copy(alpha = 0.75f * intro),
                stepEvery = 2
            )

            // Leaping pixel fish & icy splash droplets emerging from the cut frozen glass circle
            if (fishJumping) {
                val jumpP = ((fishCycle - 0.72f) / 0.28f).coerceIn(0f, 1f)
                val arc = sin(jumpP * PI.toFloat())
                val fishX = holeCx - 3 * px
                val fishY = holeCy - (4 + arc * 9) * px
                PixelArtSprites.pixelFish.draw(this, fishX, fishY, px * 0.85f, alpha = 0.98f * intro)
                val dropCol = Color(0xFF81D4FA).copy(alpha = (1f - jumpP) * 0.9f * intro)
                drawPix(holeCx - 4 * px, holeCy - (2 + arc * 5) * px, px, dropCol)
                drawPix(holeCx + 4 * px, holeCy - (3 + arc * 4) * px, px, dropCol)
            }

            // Pixel kite gently bobbing in upper-right sky
            val anchorX = w * 0.82f
            val anchorY = 14 * px
            val kiteX = w * 0.88f + sin(elapsedSec * 2.0f) * 2.5f * px
            val kiteY = 3 * px + cos(elapsedSec * 1.6f) * 1.2f * px
            drawPixelLine(anchorX, anchorY, kiteX + 4 * px, kiteY + 5 * px, px, (if (isDark) Color.White else Color(0xFF37474F)).copy(alpha = 0.40f * intro), stepEvery = 2)
            PixelArtSprites.kiteBlue.draw(this, kiteX, kiteY, px * 0.85f, alpha = 0.90f * intro)
        }

        SpriteType.BUTTERFLY_BIRD -> {
            val bx = w * (0.10f + 0.76f * ((t + 0.18f).coerceIn(0f, 1f)))
            val by = 4 * px + sin(elapsedSec * 3.4f) * 2.5f * px
            val bf = if (animFrame == 0) PixelArtSprites.butterflyPink.first else PixelArtSprites.butterflyPink.second
            bf.draw(this, bx, by, px * 0.9f, alpha = 0.92f * edgeAlpha)
        }

        SpriteType.FAN_KITE, SpriteType.SUGARCANE_KITE -> {
            val kx = w * 0.78f + sin(elapsedSec * 1.4f) * 4 * px
            val ky = 4 * px + cos(elapsedSec * 1.9f) * 1.5f * px
            drawPixelLine(w * 0.70f, 14 * px, kx + 4 * px, ky + 5 * px, px, Color(0xFF455A64).copy(alpha = 0.42f * intro), stepEvery = 2)
            PixelArtSprites.kiteAmber.draw(this, kx, ky, px * 0.95f, alpha = 0.94f * intro)
        }

        SpriteType.UMBRELLA_BOAT -> {
            val boatX = w * t
            val boatY = h - 10 * px + (if (animFrame == 0) 0f else px * 0.6f)
            if (edgeAlpha > 0.02f) {
                for (d in 1..6) {
                    if (d % 2 == 1) {
                        drawPix(boatX - d * 2 * px, boatY + 8 * px, px, Color(0xFFE0F7FA).copy(alpha = 0.65f * edgeAlpha))
                    }
                }
                PixelArtSprites.paperBoat.draw(this, boatX, boatY, px, alpha = 0.95f * edgeAlpha)
            }
        }

        SpriteType.BIRD_FLOCK -> {
            if (edgeAlpha > 0.02f) {
                val leadX = w * t
                val leadY = 5 * px
                val bird = if (animFrame == 0) PixelArtSprites.birdUp else PixelArtSprites.birdDown
                for (b in 0 until 4) {
                    val bx = leadX - b * 9 * px
                    val by = leadY + (if (b % 2 == 0) b * 1.5f else -b * 1.0f) * px
                    bird.draw(this, bx, by, px * 0.85f, alpha = 0.72f * edgeAlpha)
                }
            }
        }

        SpriteType.CHAKRA_GLIDER, SpriteType.KITES_TRICOLOR -> {
            val k1x = w * 0.10f + sin(elapsedSec * 1.2f) * 2 * px
            val k1y = 4 * px + cos(elapsedSec * 1.5f) * px
            val k2x = w * 0.82f + cos(elapsedSec * 1.1f) * 2 * px
            val k2y = 5 * px + sin(elapsedSec * 1.4f) * px
            PixelArtSprites.kiteSaffron.draw(this, k1x, k1y, px * 0.9f, alpha = 0.94f * intro)
            PixelArtSprites.kiteGreen.draw(this, k2x, k2y, px * 0.9f, alpha = 0.94f * intro)
        }

        SpriteType.PAPER_PLANES -> {
            if (edgeAlpha > 0.02f) {
                val ptx = w * t
                val pty = 5 * px + sin(elapsedSec * 2.4f) * 2 * px
                for (d in 1..6) {
                    drawPix(ptx - d * 2.5f * px, pty + 3 * px + (if (d % 2 == 0) px else 0f), px, Color(0xFF90CAF9).copy(alpha = 0.55f * edgeAlpha))
                }
                PixelArtSprites.paperPlane.draw(this, ptx, pty, px, alpha = 0.95f * edgeAlpha)
            }
        }

        SpriteType.DIYA_FIREWORKS -> {
            // Crisp stepped pixel firework bursts blooming in upper corners
            val cycle = (elapsedSec * 0.52f) % 1f
            val stage = (cycle * 5f).toInt().coerceIn(0, 4)
            val burstAlpha = (1f - cycle * 0.82f) * intro
            val cx = if (((elapsedSec * 0.52f).toInt() % 2) == 0) w * 0.16f else w * 0.84f
            val cy = 9 * px
            val gold = Color(0xFFFFD54F).copy(alpha = burstAlpha)
            val rose = Color(0xFFFF8A65).copy(alpha = burstAlpha)
            val r = (stage + 1) * 2
            for (k in 0 until 8) {
                val a = k * (PI.toFloat() / 4f)
                val fx = cx + cos(a) * r * px
                val fy = cy + sin(a) * r * px
                drawPix(fx, fy, px, if (k % 2 == 0) gold else rose)
            }
        }

        SpriteType.ELEPHANT_PARADE -> {
            if (edgeAlpha > 0.02f) {
                val ex = w * t
                val ey = h - 11 * px
                val el = if (animFrame == 0) PixelArtSprites.elephantFrameA else PixelArtSprites.elephantFrameB
                el.draw(this, ex, ey, px, alpha = 0.94f * edgeAlpha)
            }
        }

        SpriteType.BOAT_ROW -> {
            if (edgeAlpha > 0.02f) {
                val bx = w * t
                val by = h - 8 * px + (if (animFrame == 0) 0f else px * 0.5f)
                PixelArtSprites.snakeBoat.draw(this, bx, by, px, alpha = 0.95f * edgeAlpha)
            }
        }

        SpriteType.CRESCENT_LANTERN, SpriteType.LANTERN_GLOW -> {
            val swingX = sin(elapsedSec * 1.9f) * 1.5f * px
            drawPixelLine(w * 0.13f, 0f, w * 0.13f + swingX, 5 * px, px, rimColor.copy(alpha = 0.65f * intro))
            PixelArtSprites.fanousLantern.draw(this, w * 0.13f - 3 * px + swingX, 4 * px, px, alpha = 0.96f * intro)
        }

        SpriteType.GANESH_IDOL -> {
            // Centered sacred pixel-art Lord Ganesha idol with golden prabhavali halo & flanking diyas
            val idolPx = px * 1.45f
            val idolW = PixelArtSprites.ganeshIdol.widthPx * idolPx
            val idolH = PixelArtSprites.ganeshIdol.heightPx * idolPx
            val cx = w * 0.5f
            val cy = h * 0.48f
            val glowPulse = if (reduceMotion) 0.24f else 0.20f + 0.06f * sin(elapsedSec * 2.2f)
            // Stepped golden pixel prabhavali halo ring behind idol
            val haloR = 14
            val haloBase = Color(0xFFFFCA28).copy(alpha = glowPulse * intro)
            for (dy in -haloR..haloR) {
                for (dx in -haloR..haloR) {
                    val d2 = dx * dx + dy * dy
                    if (d2 in 105..196 && (dx + dy) % 2 == 0) {
                        drawPix(cx + dx * px, cy + dy * px, px, haloBase)
                    } else if (d2 < 105 && (dx + dy) % 3 == 0) {
                        drawPix(cx + dx * px, cy + dy * px, px, Color(0xFFFFE082).copy(alpha = glowPulse * 0.45f * intro))
                    }
                }
            }
            val idolAlpha = (if (isDark) 0.54f else 0.44f) * intro
            PixelArtSprites.ganeshIdol.draw(this, cx - idolW * 0.5f, cy - idolH * 0.5f, idolPx, alpha = idolAlpha)

            // Flanking flickering pixel diyas grounding the scene on left & right bottom
            val leftDiya = if (animFrame == 0) PixelArtSprites.diyaFrameA else PixelArtSprites.diyaFrameB
            val rightDiya = if (animFrame == 1) PixelArtSprites.diyaFrameA else PixelArtSprites.diyaFrameB
            leftDiya.draw(this, w * 0.10f, h - 10 * px, px, alpha = 0.94f * intro)
            rightDiya.draw(this, w * 0.80f, h - 10 * px, px, alpha = 0.94f * intro)
        }

        SpriteType.SHIVA_IDOL -> {
            // Centered serene pixel-art Lord Shiva idol with indigo-silver cosmic halo & Trishul
            val idolPx = px * 1.48f
            val idolW = PixelArtSprites.shivaIdol.widthPx * idolPx
            val idolH = PixelArtSprites.shivaIdol.heightPx * idolPx
            val cx = w * 0.5f
            val cy = h * 0.48f
            val glowPulse = if (reduceMotion) 0.24f else 0.20f + 0.07f * sin(elapsedSec * 1.8f)
            val haloR = 14
            val auraCol = Color(0xFF7986CB).copy(alpha = glowPulse * intro)
            val silverCol = Color(0xFFE8EAF6).copy(alpha = glowPulse * 0.65f * intro)
            for (dy in -haloR..haloR) {
                for (dx in -haloR..haloR) {
                    val d2 = dx * dx + dy * dy
                    if (d2 in 120..196 && (dx + dy) % 2 == 0) {
                        drawPix(cx + dx * px, cy + dy * px, px, silverCol)
                    } else if (d2 < 120 && (dx + dy) % 3 == 0) {
                        drawPix(cx + dx * px, cy + dy * px, px, auraCol)
                    }
                }
            }
            val idolAlpha = (if (isDark) 0.56f else 0.46f) * intro
            PixelArtSprites.shivaIdol.draw(this, cx - idolW * 0.5f, cy - idolH * 0.5f, idolPx, alpha = idolAlpha)

            // Flanking golden sacred stars & lotus flowers
            val starA = if (animFrame == 0) 0.90f else 0.50f
            PixelArtSprites.starGold.draw(this, w * 0.14f, h * 0.22f, px * 0.85f, alpha = starA * intro)
            PixelArtSprites.blossomPink.draw(this, w * 0.80f, h - 9 * px, px, alpha = 0.78f * intro, colorOverride = Color(0xFF9FA8DA).copy(alpha = 0.82f * intro))
        }

        SpriteType.SANTA_SLEIGH -> {
            // Flying pixel-art Santa Claus sleigh pulled by 2 animated galloping reindeer (lead Rudolph!)
            val sp = px * 0.95f
            val sleighX = if (reduceMotion) w * 0.18f else (w * t) - 10 * sp
            val bob = if (reduceMotion) 0f else sin(elapsedSec * 2.6f) * 1.4f * px
            val sleighY = 7 * px + bob
            val alpha = if (reduceMotion) 0.96f * intro else edgeAlpha

            if (alpha > 0.02f) {
                // Magic golden & white pixel stardust trail behind Santa's sleigh
                val goldCol = Color(0xFFFFE082).copy(alpha = 0.82f * alpha)
                val whiteCol = Color(0xFFFFFFFF).copy(alpha = 0.72f * alpha)
                for (d in 1..8) {
                    val tx = sleighX - d * 2.4f * sp
                    val ty = sleighY + 7 * sp + (if (d % 2 == 0) -sp else sp)
                    drawPix(tx, ty, px, if (d % 2 == 0) goldCol else whiteCol)
                }

                // Santa in red-and-gold sleigh packed with gifts
                PixelArtSprites.santaSleigh.draw(this, sleighX, sleighY, sp, alpha = alpha)

                // Golden pixel reins connecting sleigh to reindeer team
                val deer1X = sleighX + 18 * sp
                val deer1Y = sleighY + 2 * sp + (if (animFrame == 0) 0f else -0.6f * sp)
                val deer2X = deer1X + 13 * sp
                val deer2Y = sleighY + 1 * sp + (if (animFrame == 1) 0f else -0.6f * sp)
                val reinCol = Color(0xFFFFCA28).copy(alpha = 0.80f * alpha)
                drawPixelLine(sleighX + 15 * sp, sleighY + 6 * sp, deer1X + 7 * sp, deer1Y + 4 * sp, px, reinCol, stepEvery = 2)
                drawPixelLine(deer1X + 9 * sp, deer1Y + 4 * sp, deer2X + 7 * sp, deer2Y + 4 * sp, px, reinCol, stepEvery = 2)

                // Galloping reindeer + lead Rudolph with glowing red nose!
                val deer1 = if (animFrame == 0) PixelArtSprites.reindeerFrameA else PixelArtSprites.reindeerFrameB
                val rudolph = if (animFrame == 1) PixelArtSprites.rudolphFrameA else PixelArtSprites.rudolphFrameB
                deer1.draw(this, deer1X, deer1Y, sp, alpha = alpha)
                rudolph.draw(this, deer2X, deer2Y, sp, alpha = alpha)

                // Subtle red pixel nose glow around Rudolph
                drawPix(deer2X + 11 * sp, deer2Y + 2 * sp, px, Color(0xFFFF5252).copy(alpha = 0.45f * alpha))
            }

            // Bottom snowy yard: 3 adorable pixel members building a pixel snowman (⛄) & playing!
            val groundY = h - 3 * px
            val buildCycle = if (reduceMotion) 0.9f else (elapsedSec * 0.11f) % 1f
            val snowmanSprite = when {
                buildCycle < 0.30f -> PixelArtSprites.snowmanStage1
                buildCycle < 0.62f -> PixelArtSprites.snowmanStage2
                else -> PixelArtSprites.snowmanFull
            }
            val smPx = px * 0.96f
            val smX = w * 0.46f
            val smY = groundY - snowmanSprite.heightPx * smPx
            drawOval(
                color = Color(0xFF0A1E33).copy(alpha = 0.25f * intro),
                topLeft = Offset(smX - 1 * px, groundY - 1 * px),
                size = Size(12 * px, 2.5f * px)
            )
            snowmanSprite.draw(this, smX, smY, smPx, alpha = 0.96f * intro)

            // 3 tiny pixel kids building & playing playfully around the snowman
            val kidPx = px * 0.95f
            val hop0 = if (reduceMotion) 0f else kotlin.math.abs(sin(elapsedSec * 5.2f)) * 2.2f * kidPx
            val hop1 = if (reduceMotion) 0f else kotlin.math.abs(sin(elapsedSec * 5.8f + 1.4f)) * 2.0f * kidPx
            val hop2 = if (reduceMotion) 0f else kotlin.math.abs(sin(elapsedSec * 6.3f + 2.7f)) * 2.4f * kidPx
            val pushSway = if (reduceMotion) 0f else sin(elapsedSec * 2.0f) * 3.5f * px

            val k1x = w * 0.30f + pushSway
            val k2x = w * 0.39f
            val k3x = w * 0.59f
            PixelArtSprites.miniKidCreamRed.draw(this, k1x, groundY - 8 * kidPx - hop0, kidPx, alpha = 0.95f * intro)
            PixelArtSprites.miniKidCreamBlue.draw(this, k2x, groundY - 8 * kidPx - hop1, kidPx, alpha = 0.95f * intro)
            PixelArtSprites.miniKidBrownGreen.draw(this, k3x, groundY - 8 * kidPx - hop2, kidPx, alpha = 0.95f * intro, flipX = true)

            // Playful tossed snowball arc between left & right kids once snowman is built!
            if (buildCycle >= 0.58f && !reduceMotion) {
                val tossP = (elapsedSec * 1.1f) % 1f
                val ballX = k1x + (k3x - k1x) * tossP + 4 * kidPx
                val ballY = groundY - 6 * kidPx - sin(tossP * PI.toFloat()) * 11 * kidPx
                drawCircle(Color.White.copy(alpha = 0.92f * intro), radius = px * 0.95f, center = Offset(ballX, ballY))
            }
        }

        SpriteType.DEVELOPER_BIRTHDAY -> {
            // Festive August 1st Developer Birthday celebration: cake, balloons, laptop badge, fireworks & 3 cheering kids!
            val cakePx = px * 1.18f
            val cake = if (animFrame == 0) PixelArtSprites.birthdayCakeFrameA else PixelArtSprites.birthdayCakeFrameB
            val cakeX = w * 0.5f - (cake.widthPx * cakePx) * 0.5f
            val cakeY = h - 12 * px
            drawCircle(
                color = Color(0xFFFFCA28).copy(alpha = (if (reduceMotion) 0.22f else 0.16f + 0.08f * sin(elapsedSec * 4.5f)) * intro),
                radius = 9 * px,
                center = Offset(w * 0.5f, cakeY + 2 * px)
            )
            cake.draw(this, cakeX, cakeY, cakePx, alpha = 0.96f * intro)

            // 4 floating bobbing colorful pixel party balloons flanking left & right
            val bob1 = if (reduceMotion) 0f else sin(elapsedSec * 2.1f) * 2.2f * px
            val bob2 = if (reduceMotion) 0f else cos(elapsedSec * 1.9f + 1f) * 2.2f * px
            val bob3 = if (reduceMotion) 0f else sin(elapsedSec * 2.3f + 2f) * 2.0f * px
            val bob4 = if (reduceMotion) 0f else cos(elapsedSec * 2.0f + 0.5f) * 2.0f * px
            PixelArtSprites.balloonRed.draw(this, w * 0.06f, h * 0.20f + bob1, px * 0.95f, alpha = 0.92f * intro)
            PixelArtSprites.balloonGold.draw(this, w * 0.14f, h * 0.12f + bob2, px * 0.90f, alpha = 0.90f * intro)
            PixelArtSprites.balloonCyan.draw(this, w * 0.84f, h * 0.14f + bob3, px * 0.92f, alpha = 0.92f * intro)
            PixelArtSprites.balloonPink.draw(this, w * 0.90f, h * 0.28f + bob4, px * 0.88f, alpha = 0.90f * intro)

            // Crisp developer laptop code badge bobbing softly in upper-left near balloons
            val lapBob = if (reduceMotion) 0f else sin(elapsedSec * 2.4f) * 1.3f * px
            PixelArtSprites.codeLaptopBadge.draw(this, w * 0.20f, 6 * px + lapBob, px * 0.92f, alpha = 0.94f * intro)

            // 3 joyful pixel kids hopping playfully around the birthday cake
            val kp = px * 0.98f
            val h0 = if (reduceMotion) 0f else kotlin.math.abs(sin(elapsedSec * 6.0f)) * 2.5f * kp
            val h1 = if (reduceMotion) 0f else kotlin.math.abs(sin(elapsedSec * 6.4f + 1.2f)) * 2.5f * kp
            val h2 = if (reduceMotion) 0f else kotlin.math.abs(sin(elapsedSec * 5.8f + 2.4f)) * 2.5f * kp
            PixelArtSprites.miniKidCreamRed.draw(this, w * 0.28f, h - 10 * kp - h0, kp, alpha = 0.95f * intro)
            PixelArtSprites.miniKidCreamBlue.draw(this, w * 0.65f, h - 10 * kp - h1, kp, alpha = 0.95f * intro, flipX = true)
            PixelArtSprites.miniKidBrownGreen.draw(this, w * 0.74f, h - 9 * kp - h2, kp, alpha = 0.95f * intro, flipX = true)

            // Upper-right golden sparkle firework burst
            val fwCycle = if (reduceMotion) 0.45f else (elapsedSec * 0.58f) % 1f
            val fwAlpha = (1f - fwCycle * 0.8f) * intro
            val fwR = (1.5f + fwCycle * 6.5f) * px
            val fwCx = w * 0.78f
            val fwCy = 9 * px
            for (k in 0 until 8) {
                val a = k * (PI.toFloat() / 4f)
                val fx = fwCx + cos(a) * fwR
                val fy = fwCy + sin(a) * fwR
                val fc = if (k % 2 == 0) Color(0xFFFFCA28) else Color(0xFFF48FB1)
                drawRect(fc.copy(alpha = fwAlpha), Offset(fx, fy), Size(px * 0.95f, px * 0.95f))
            }
        }

        SpriteType.NONE -> Unit
    }
}
