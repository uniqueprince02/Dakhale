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
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.model.HomeEffectQuality
import com.example.ui.components.GlassAccessibilityPrefs
import kotlin.math.PI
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
                    size[i] = 7f + h3 * 9f
                    alpha[i] = 0.30f + h4 * 0.25f
                }
                ParticleStyle.SNOW -> {
                    vx[i] = (h3 - 0.5f) * 0.03f
                    vy[i] = 0.045f + h4 * 0.055f
                    size[i] = 1.6f + h3 * 2.6f
                    alpha[i] = 0.42f + h4 * 0.42f
                }
                ParticleStyle.LANTERNS -> {
                    vx[i] = (h3 - 0.5f) * 0.015f
                    vy[i] = -(0.028f + h4 * 0.034f) // rising gently
                    size[i] = 4.2f + h3 * 3.8f
                    alpha[i] = 0.48f + h4 * 0.35f
                }
                ParticleStyle.STARS, ParticleStyle.SPARKS -> {
                    vx[i] = (h3 - 0.5f) * 0.012f
                    vy[i] = (h4 - 0.5f) * 0.014f
                    size[i] = 2.0f + h3 * 2.8f
                    alpha[i] = 0.38f + h4 * 0.50f
                }
                ParticleStyle.PETALS, ParticleStyle.MARIGOLD, ParticleStyle.LEAVES -> {
                    vx[i] = 0.018f + (h3 - 0.3f) * 0.03f
                    vy[i] = 0.042f + h4 * 0.046f
                    size[i] = 3.2f + h3 * 3.4f
                    alpha[i] = 0.46f + h4 * 0.34f
                }
                ParticleStyle.COLOR_POWDER -> {
                    vx[i] = (h3 - 0.5f) * 0.032f
                    vy[i] = (h4 - 0.5f) * 0.028f
                    size[i] = 2.4f + h3 * 4.5f
                    alpha[i] = 0.30f + h4 * 0.38f
                }
                ParticleStyle.CONFETTI -> {
                    vx[i] = (h3 - 0.5f) * 0.03f
                    vy[i] = 0.06f + h4 * 0.055f
                    size[i] = 3.0f + h3 * 3.0f
                    alpha[i] = 0.50f + h4 * 0.36f
                }
                ParticleStyle.SUN_SEEDS -> {
                    vx[i] = 0.012f + (h3 - 0.5f) * 0.018f
                    vy[i] = -(0.012f + h4 * 0.018f)
                    size[i] = 1.8f + h3 * 2.2f
                    alpha[i] = 0.34f + h4 * 0.34f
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

/**
 * Reusable geometry cache to prevent Path allocations inside Canvas.onDraw.
 */
private class SeasonalCanvasCache {
    var cachedWidth: Float = -1f
    var cachedHeight: Float = -1f
    var cachedThemeId: String = ""
    val scratchPath: Path = Path()
    val frostBranches: ArrayList<Path> = ArrayList(24)

    fun ensureFor(width: Float, height: Float, theme: SeasonalTheme) {
        if (width <= 0f || height <= 0f) return
        if (cachedWidth == width && cachedHeight == height && cachedThemeId == theme.id) return
        cachedWidth = width
        cachedHeight = height
        cachedThemeId = theme.id
        frostBranches.clear()
        if (theme.borderStyle == BorderStyle.FROST_CRACKS) {
            buildFrostCracks(width, height)
        }
    }

    private fun buildFrostCracks(w: Float, h: Float) {
        val m = min(w, h)
        // Generate crisp inward-growing crystalline crack branches from all 4 corners + top/bottom edge shards
        val anchors = arrayOf(
            floatArrayOf(0f, 0f, 0.55f),
            floatArrayOf(w, 0f, 2.58f),
            floatArrayOf(0f, h, -0.52f),
            floatArrayOf(w, h, -2.62f),
            floatArrayOf(w * 0.28f, 0f, 1.35f),
            floatArrayOf(w * 0.72f, 0f, 1.75f),
            floatArrayOf(w * 0.34f, h, -1.35f),
            floatArrayOf(w * 0.68f, h, -1.78f)
        )
        anchors.forEachIndexed { idx, a ->
            val p = Path()
            val startX = a[0]
            val startY = a[1]
            val baseAngle = a[2]
            val trunkLen = m * (0.18f + (idx % 3) * 0.055f)
            val midX = startX + cos(baseAngle) * trunkLen * 0.55f
            val midY = startY + sin(baseAngle) * trunkLen * 0.55f
            val endX = midX + cos(baseAngle + if (idx % 2 == 0) 0.28f else -0.26f) * trunkLen * 0.48f
            val endY = midY + sin(baseAngle + if (idx % 2 == 0) 0.28f else -0.26f) * trunkLen * 0.48f
            p.moveTo(startX, startY)
            p.lineTo(midX, midY)
            p.lineTo(endX, endY)
            // Side crystalline offshoots (cobweb ice lattice)
            val branch1Angle = baseAngle + 0.62f
            val branch2Angle = baseAngle - 0.58f
            p.moveTo(midX, midY)
            p.lineTo(
                midX + cos(branch1Angle) * trunkLen * 0.38f,
                midY + sin(branch1Angle) * trunkLen * 0.38f
            )
            p.moveTo(midX, midY)
            p.lineTo(
                midX + cos(branch2Angle) * trunkLen * 0.34f,
                midY + sin(branch2Angle) * trunkLen * 0.34f
            )
            frostBranches.add(p)
        }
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
    val sceneCache = remember { SeasonalCanvasCache() }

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
    val iconGlowColor = Color(palette.iconGlowArgb)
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

        sceneCache.ensureFor(w, h, theme)
        val rawIntro = (elapsedSec / INTRO_DURATION_SEC).coerceIn(0f, 1f)
        // Ease-out cubic for 600–900ms entry
        val inv = 1f - rawIntro
        val intro = 1f - inv * inv * inv

        // Layer A: Subtle edge gradient halo + contrasting readability scrim behind text & buttons
        drawAmbientGlowAndScrim(
            w = w,
            h = h,
            rimColor = rimColor,
            iconGlowColor = iconGlowColor,
            scrimColor = scrimColor,
            scrimAlpha = scrimAlpha,
            intro = intro,
            isDark = isDark
        )

        // Layer B: Border & corner seasonal ornaments growing cleanly inward
        drawBorderThemeArt(
            theme = theme,
            w = w,
            h = h,
            intro = intro,
            elapsedSec = elapsedSec,
            isDark = isDark,
            rimColor = rimColor,
            accentColor = accentColor,
            cache = sceneCache
        )

        // Layer C: Gentle ambient particle system (capped <= 60, zero allocations)
        drawParticles(
            pool = particlePool,
            style = theme.particleStyle,
            w = w,
            h = h,
            intro = intro,
            elapsedSec = elapsedSec,
            isDark = isDark,
            rimColor = rimColor,
            accentColor = accentColor,
            scratchPath = sceneCache.scratchPath
        )

        // Layer D: Occasional 24-40dp ambient vector character / silhouette sprite (Full / Auto quality only)
        if (!isLightQuality && theme.spriteType != SpriteType.NONE) {
            drawThemeSprite(
                spriteType = theme.spriteType,
                w = w,
                h = h,
                intro = intro,
                elapsedSec = elapsedSec,
                isDark = isDark,
                rimColor = rimColor,
                accentColor = accentColor,
                scratchPath = sceneCache.scratchPath
            )
        }

        // Layer E: Illuminated rim light border pulse
        val rimPulse = if (reduceMotion) 0.55f else 0.48f + 0.18f * sin(elapsedSec * 1.4f)
        val cornerPx = 28.dp.toPx()
        drawRoundRect(
            color = rimColor.copy(alpha = rimPulse * intro),
            cornerRadius = CornerRadius(cornerPx, cornerPx),
            style = Stroke(width = 1.6.dp.toPx())
        )
    }
}

private fun DrawScope.drawAmbientGlowAndScrim(
    w: Float,
    h: Float,
    rimColor: Color,
    iconGlowColor: Color,
    scrimColor: Color,
    scrimAlpha: Float,
    intro: Float,
    isDark: Boolean
) {
    // Soft radial backlight behind top document icon
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                iconGlowColor.copy(alpha = (if (isDark) 0.24f else 0.16f) * intro),
                Color.Transparent
            ),
            center = Offset(w * 0.5f, h * 0.16f),
            radius = min(w, h) * 0.45f
        ),
        center = Offset(w * 0.5f, h * 0.16f),
        radius = min(w, h) * 0.45f
    )

    // Subtle central readability scrim ensuring >= 4.5:1 contrast for text and action buttons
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

    // Subtle top/bottom rim tint wash
    drawRect(
        brush = Brush.verticalGradient(
            0f to rimColor.copy(alpha = (if (isDark) 0.14f else 0.10f) * intro),
            0.22f to Color.Transparent,
            0.80f to Color.Transparent,
            1f to rimColor.copy(alpha = (if (isDark) 0.16f else 0.10f) * intro)
        )
    )
}

private fun DrawScope.drawBorderThemeArt(
    theme: SeasonalTheme,
    w: Float,
    h: Float,
    intro: Float,
    elapsedSec: Float,
    isDark: Boolean,
    rimColor: Color,
    accentColor: Color,
    cache: SeasonalCanvasCache
) {
    val dp1 = 1.dp.toPx()
    when (theme.borderStyle) {
        BorderStyle.FROST_CRACKS -> {
            val frostWhite = if (isDark) Color(0xFFDFF4FF) else Color(0xFFFFFFFF)
            val iceBlue = Color(0xFF7FD4FF)
            // Edge frost haze growing from corners during intro
            val cornerRadius = min(w, h) * 0.34f * intro
            val corners = arrayOf(Offset(0f, 0f), Offset(w, 0f), Offset(0f, h), Offset(w, h))
            for (c in corners) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            frostWhite.copy(alpha = if (isDark) 0.22f else 0.42f),
                            iceBlue.copy(alpha = if (isDark) 0.10f else 0.16f),
                            Color.Transparent
                        ),
                        center = c,
                        radius = cornerRadius.coerceAtLeast(1f)
                    ),
                    center = c,
                    radius = cornerRadius.coerceAtLeast(1f)
                )
            }
            // Crystalline ice crack lines
            for (i in 0 until cache.frostBranches.size) {
                val p = cache.frostBranches[i]
                drawPath(
                    path = p,
                    color = frostWhite.copy(alpha = (0.48f + 0.14f * sin(elapsedSec * 1.1f + i)) * intro),
                    style = Stroke(width = 1.2f * dp1, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }

        BorderStyle.VINES -> {
            val leafGreen = if (isDark) Color(0xFF66BB6A) else Color(0xFF388E3C)
            val blossom = Color(0xFFF48FB1)
            val gold = Color(0xFFFFD54F)
            val reach = min(w, h) * 0.22f * intro
            // Top-left & bottom-right vine tendrils
            val p = cache.scratchPath
            p.reset()
            p.moveTo(0f, reach * 0.65f)
            p.quadraticTo(reach * 0.42f, reach * 0.35f, reach * 0.85f, 0f)
            p.moveTo(w, h - reach * 0.65f)
            p.quadraticTo(w - reach * 0.42f, h - reach * 0.35f, w - reach * 0.85f, h)
            drawPath(
                path = p,
                color = leafGreen.copy(alpha = 0.55f * intro),
                style = Stroke(width = 2.2f * dp1, cap = StrokeCap.Round)
            )
            // Corner blossoms
            drawCircle(blossom.copy(alpha = 0.62f * intro), radius = 5.5f * dp1, center = Offset(reach * 0.32f, reach * 0.32f))
            drawCircle(gold.copy(alpha = 0.72f * intro), radius = 2.2f * dp1, center = Offset(reach * 0.32f, reach * 0.32f))
            drawCircle(blossom.copy(alpha = 0.58f * intro), radius = 4.5f * dp1, center = Offset(w - reach * 0.28f, h - reach * 0.28f))
        }

        BorderStyle.SUN_RAYS -> {
            val sunGold = Color(0xFFFFCA28)
            val rayOrigin = Offset(w * 0.92f, h * 0.06f)
            for (r in 0..4) {
                val angle = (2.15f + r * 0.22f)
                val len = min(w, h) * (0.48f + (r % 2) * 0.14f) * intro
                drawLine(
                    brush = Brush.linearGradient(
                        colors = listOf(sunGold.copy(alpha = 0.22f * intro), Color.Transparent),
                        start = rayOrigin,
                        end = Offset(rayOrigin.x + cos(angle) * len, rayOrigin.y + sin(angle) * len)
                    ),
                    start = rayOrigin,
                    end = Offset(rayOrigin.x + cos(angle) * len, rayOrigin.y + sin(angle) * len),
                    strokeWidth = 10f * dp1,
                    cap = StrokeCap.Round
                )
            }
        }

        BorderStyle.RAIN_DROPS -> {
            val rippleColor = if (isDark) Color(0xFF80DEEA) else Color(0xFF26A69A)
            val phase = (elapsedSec * 0.48f) % 1f
            val r1 = (10f + 26f * phase) * dp1 * intro
            val r2 = (8f + 22f * ((phase + 0.5f) % 1f)) * dp1 * intro
            drawCircle(
                color = rippleColor.copy(alpha = (1f - phase) * 0.42f * intro),
                radius = r1,
                center = Offset(w * 0.22f, h * 0.90f),
                style = Stroke(width = 1.3f * dp1)
            )
            drawCircle(
                color = rippleColor.copy(alpha = (1f - ((phase + 0.5f) % 1f)) * 0.38f * intro),
                radius = r2,
                center = Offset(w * 0.78f, h * 0.88f),
                style = Stroke(width = 1.2f * dp1)
            )
        }

        BorderStyle.AUTUMN_LEAVES -> {
            val orange = Color(0xFFE65100)
            val amber = Color(0xFFFFB300)
            val s = 14f * dp1 * intro
            val corners = arrayOf(Offset(s * 1.1f, s * 0.9f), Offset(w - s * 1.1f, s * 0.9f))
            corners.forEachIndexed { i, center ->
                drawCircle(
                    color = (if (i == 0) orange else amber).copy(alpha = 0.28f * intro),
                    radius = s * 1.4f,
                    center = center
                )
            }
        }

        BorderStyle.TRICOLOR_RIBBON -> {
            val saffron = Color(0xFFFF9933)
            val white = Color(0xFFFFFFFF)
            val green = Color(0xFF138808)
            val stripeH = 3.2f * dp1
            val span = w * 0.34f * intro
            // Subtle top-left & bottom-right tricolor silk bands
            drawLine(saffron.copy(alpha = 0.78f), Offset(18f * dp1, stripeH * 1.5f), Offset(18f * dp1 + span, stripeH * 1.5f), strokeWidth = stripeH, cap = StrokeCap.Round)
            drawLine(white.copy(alpha = 0.82f), Offset(18f * dp1, stripeH * 2.6f), Offset(18f * dp1 + span * 0.88f, stripeH * 2.6f), strokeWidth = stripeH, cap = StrokeCap.Round)
            drawLine(green.copy(alpha = 0.78f), Offset(18f * dp1, stripeH * 3.7f), Offset(18f * dp1 + span * 0.76f, stripeH * 3.7f), strokeWidth = stripeH, cap = StrokeCap.Round)

            drawLine(saffron.copy(alpha = 0.78f), Offset(w - 18f * dp1 - span * 0.76f, h - stripeH * 3.7f), Offset(w - 18f * dp1, h - stripeH * 3.7f), strokeWidth = stripeH, cap = StrokeCap.Round)
            drawLine(white.copy(alpha = 0.82f), Offset(w - 18f * dp1 - span * 0.88f, h - stripeH * 2.6f), Offset(w - 18f * dp1, h - stripeH * 2.6f), strokeWidth = stripeH, cap = StrokeCap.Round)
            drawLine(green.copy(alpha = 0.78f), Offset(w - 18f * dp1 - span, h - stripeH * 1.5f), Offset(w - 18f * dp1, h - stripeH * 1.5f), strokeWidth = stripeH, cap = StrokeCap.Round)
        }

        BorderStyle.KARNATAKA_RIBBON -> {
            val yellow = Color(0xFFFFD600)
            val red = Color(0xFFD50000)
            val stripeH = 3.6f * dp1
            val span = w * 0.36f * intro
            drawLine(yellow.copy(alpha = 0.85f), Offset(18f * dp1, stripeH * 1.8f), Offset(18f * dp1 + span, stripeH * 1.8f), strokeWidth = stripeH, cap = StrokeCap.Round)
            drawLine(red.copy(alpha = 0.82f), Offset(18f * dp1, stripeH * 3.0f), Offset(18f * dp1 + span * 0.86f, stripeH * 3.0f), strokeWidth = stripeH, cap = StrokeCap.Round)

            drawLine(yellow.copy(alpha = 0.85f), Offset(w - 18f * dp1 - span * 0.86f, h - stripeH * 3.0f), Offset(w - 18f * dp1, h - stripeH * 3.0f), strokeWidth = stripeH, cap = StrokeCap.Round)
            drawLine(red.copy(alpha = 0.82f), Offset(w - 18f * dp1 - span, h - stripeH * 1.8f), Offset(w - 18f * dp1, h - stripeH * 1.8f), strokeWidth = stripeH, cap = StrokeCap.Round)
        }

        BorderStyle.CHARKHA_WEAVE -> {
            val gold = Color(0xFFD4AF37)
            val wheelCenter = Offset(w * 0.86f, h * 0.22f)
            val r = 20f * dp1 * intro
            drawCircle(gold.copy(alpha = 0.26f * intro), radius = r, center = wheelCenter, style = Stroke(width = 1.3f * dp1))
            for (k in 0 until 8) {
                val a = k * (PI.toFloat() / 4f) + elapsedSec * 0.25f
                drawLine(
                    color = gold.copy(alpha = 0.24f * intro),
                    start = wheelCenter,
                    end = Offset(wheelCenter.x + cos(a) * r, wheelCenter.y + sin(a) * r),
                    strokeWidth = 1f * dp1
                )
            }
        }

        BorderStyle.BOOK_GOLD -> {
            val gold = Color(0xFFFFCA28)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(gold.copy(alpha = 0.26f * intro), Color.Transparent),
                    center = Offset(w * 0.14f, h * 0.14f),
                    radius = 60f * dp1
                ),
                center = Offset(w * 0.14f, h * 0.14f),
                radius = 60f * dp1
            )
        }

        BorderStyle.COLOR_SPLASH -> {
            val splashColors = arrayOf(
                Color(0xFFE91E63), Color(0xFFFF9800), Color(0xFF00BCD4), Color(0xFF8BC34A)
            )
            val spots = arrayOf(
                Offset(w * 0.08f, h * 0.12f),
                Offset(w * 0.92f, h * 0.14f),
                Offset(w * 0.10f, h * 0.88f),
                Offset(w * 0.90f, h * 0.86f)
            )
            val rad = min(w, h) * 0.22f * intro
            spots.forEachIndexed { idx, c ->
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(splashColors[idx].copy(alpha = if (isDark) 0.28f else 0.22f), Color.Transparent),
                        center = c,
                        radius = rad.coerceAtLeast(1f)
                    ),
                    center = c,
                    radius = rad.coerceAtLeast(1f)
                )
            }
        }

        BorderStyle.MARIGOLD_TORAN -> {
            val green = Color(0xFF43A047)
            val marigold = Color(0xFFFF9800)
            val count = 12
            val startX = 28f * dp1
            val endX = w - 28f * dp1
            val step = (endX - startX) / (count - 1).coerceAtLeast(1)
            for (i in 0 until count) {
                val x = startX + i * step
                val sag = sin(i * PI.toFloat() / (count - 1)) * 7f * dp1
                val y = (9f * dp1 + sag) * intro
                if (i % 2 == 0) {
                    // Mango leaf
                    val p = cache.scratchPath
                    p.reset()
                    p.moveTo(x, y - 3f * dp1)
                    p.lineTo(x - 4.5f * dp1, y + 7f * dp1)
                    p.lineTo(x + 4.5f * dp1, y + 7f * dp1)
                    p.close()
                    drawPath(p, green.copy(alpha = 0.68f * intro))
                } else {
                    drawCircle(marigold.copy(alpha = 0.78f * intro), radius = 4.2f * dp1, center = Offset(x, y + 3f * dp1))
                }
            }
        }

        BorderStyle.CRESCENT_STARS -> {
            val moonGold = Color(0xFFFFE082)
            val cx = w * 0.86f
            val cy = h * 0.16f
            val r = 13f * dp1 * intro
            drawCircle(moonGold.copy(alpha = 0.78f * intro), radius = r, center = Offset(cx, cy))
            // Offset cutout circle matching backdrop tone for clean crescent silhouette
            val cutout = Color(if (isDark) theme.palette.darkGradTopArgb else theme.palette.lightGradTopArgb)
            drawCircle(cutout, radius = r * 0.84f, center = Offset(cx + r * 0.36f, cy - r * 0.18f))
            // 8-point star beside crescent
            drawStar4(Offset(cx - r * 1.45f, cy + r * 0.25f), 4.5f * dp1 * intro, moonGold.copy(alpha = 0.82f * intro), cache.scratchPath)
        }

        BorderStyle.POOKALAM -> {
            val rings = arrayOf(Color(0xFFFFC107), Color(0xFFFF5722), Color(0xFFE91E63), Color(0xFF4CAF50))
            val corners = arrayOf(Offset(0f, h), Offset(w, h))
            corners.forEach { corner ->
                rings.forEachIndexed { idx, col ->
                    val r = (42f - idx * 9f) * dp1 * intro
                    drawCircle(col.copy(alpha = 0.34f), radius = r.coerceAtLeast(1f), center = corner)
                }
            }
        }

        BorderStyle.MYSURU_LIGHTS -> {
            val bulbGold = Color(0xFFFFD54F)
            val bulbOrange = Color(0xFFFF8F00)
            val count = 16
            val step = (w - 40f * dp1) / (count - 1)
            for (i in 0 until count) {
                val x = 20f * dp1 + i * step
                val twinkle = 0.45f + 0.50f * sin(elapsedSec * 3.0f + i * 0.7f)
                val col = if (i % 2 == 0) bulbGold else bulbOrange
                drawCircle(col.copy(alpha = twinkle * intro), radius = 2.6f * dp1, center = Offset(x, 8f * dp1))
                drawCircle(col.copy(alpha = twinkle * 0.26f * intro), radius = 7f * dp1, center = Offset(x, 8f * dp1))
            }
        }

        BorderStyle.DIYA_ROW -> {
            val clay = Color(0xFFD84315)
            val flameOuter = Color(0xFFFF9800)
            val flameCore = Color(0xFFFFF59D)
            val positions = arrayOf(w * 0.12f, w * 0.24f, w * 0.76f, w * 0.88f)
            positions.forEachIndexed { idx, dx ->
                val dy = h - 10f * dp1
                val flicker = sin(elapsedSec * 5.2f + idx * 1.4f) * 1.2f * dp1
                // Warm radial diya halo
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(flameOuter.copy(alpha = 0.32f * intro), Color.Transparent),
                        center = Offset(dx, dy - 7f * dp1),
                        radius = 22f * dp1
                    ),
                    center = Offset(dx, dy - 7f * dp1),
                    radius = 22f * dp1
                )
                // Clay diya saucer
                val p = cache.scratchPath
                p.reset()
                p.moveTo(dx - 8f * dp1, dy - 2f * dp1)
                p.lineTo(dx + 8f * dp1, dy - 2f * dp1)
                p.quadraticTo(dx, dy + 5f * dp1, dx - 8f * dp1, dy - 2f * dp1)
                p.close()
                drawPath(p, clay.copy(alpha = 0.88f * intro))
                // Teardrop flame
                p.reset()
                p.moveTo(dx, dy - 11f * dp1 + flicker * 0.3f)
                p.quadraticTo(dx + 4.2f * dp1, dy - 5f * dp1, dx, dy - 2.5f * dp1)
                p.quadraticTo(dx - 4.2f * dp1, dy - 5f * dp1, dx, dy - 11f * dp1 + flicker * 0.3f)
                p.close()
                drawPath(p, flameOuter.copy(alpha = 0.90f * intro))
                drawCircle(flameCore.copy(alpha = 0.92f * intro), radius = 1.6f * dp1, center = Offset(dx, dy - 5.2f * dp1))
            }
        }

        BorderStyle.FAIRY_LIGHTS -> {
            val colors = arrayOf(Color(0xFFEF5350), Color(0xFFFFCA28), Color(0xFF66BB6A), Color(0xFF42A5F5))
            val count = 14
            val step = (w - 44f * dp1) / (count - 1)
            for (i in 0 until count) {
                val x = 22f * dp1 + i * step
                val sag = sin(i * PI.toFloat() / (count - 1)) * 6f * dp1
                val y = 9f * dp1 + sag
                val twinkle = 0.45f + 0.50f * sin(elapsedSec * 2.8f + i * 0.9f)
                val col = colors[i % colors.size]
                drawCircle(col.copy(alpha = twinkle * intro), radius = 2.6f * dp1, center = Offset(x, y))
                drawCircle(col.copy(alpha = twinkle * 0.25f * intro), radius = 7f * dp1, center = Offset(x, y))
            }
        }

        BorderStyle.SPARKLE_GOLD -> {
            val gold = Color(0xFFFFE082)
            val spots = arrayOf(Offset(w * 0.12f, h * 0.16f), Offset(w * 0.88f, h * 0.18f), Offset(w * 0.15f, h * 0.84f), Offset(w * 0.85f, h * 0.82f))
            spots.forEachIndexed { idx, pos ->
                val pulse = (0.5f + 0.5f * sin(elapsedSec * 2.6f + idx * 1.3f)) * intro
                drawStar4(pos, (4.5f + idx % 2 * 2f) * dp1 * pulse, gold.copy(alpha = 0.78f * pulse), cache.scratchPath)
            }
        }

        BorderStyle.KITE_BORDER -> {
            val colors = arrayOf(Color(0xFFFF7043), Color(0xFF26C6DA), Color(0xFFFFCA28))
            drawTinyKite(Offset(w * 0.14f, h * 0.18f), 8f * dp1 * intro, colors[0], -0.25f, cache.scratchPath)
            drawTinyKite(Offset(w * 0.86f, h * 0.20f), 9f * dp1 * intro, colors[1], 0.25f, cache.scratchPath)
        }

        BorderStyle.RUDRAKSHA_LOTUS -> {
            val accent = rimColor
            val c1 = Offset(w * 0.14f, h * 0.84f)
            val c2 = Offset(w * 0.86f, h * 0.18f)
            for (k in 0 until 5) {
                val angle = -60f + k * 30f
                rotate(degrees = angle, pivot = c1) {
                    drawOval(
                        color = accent.copy(alpha = 0.28f * intro),
                        topLeft = Offset(c1.x - 4f * dp1, c1.y - 16f * dp1),
                        size = Size(8f * dp1, 16f * dp1)
                    )
                }
            }
            drawStar4(c2, 6f * dp1 * intro, accent.copy(alpha = 0.55f * intro), cache.scratchPath)
        }

        BorderStyle.THREAD_GARLAND -> {
            val magenta = Color(0xFFE91E63)
            val gold = Color(0xFFFFCA28)
            val center = Offset(w * 0.86f, h * 0.16f)
            drawLine(
                color = magenta.copy(alpha = 0.60f * intro),
                start = Offset(w * 0.65f, 8f * dp1),
                end = Offset(w * 0.96f, 24f * dp1),
                strokeWidth = 2.2f * dp1,
                cap = StrokeCap.Round
            )
            drawCircle(gold.copy(alpha = 0.72f * intro), radius = 6.5f * dp1 * intro, center = center)
            drawCircle(magenta.copy(alpha = 0.78f * intro), radius = 3.2f * dp1 * intro, center = center)
        }
    }
}

private fun DrawScope.drawParticles(
    pool: ParticlePool,
    style: ParticleStyle,
    w: Float,
    h: Float,
    intro: Float,
    elapsedSec: Float,
    isDark: Boolean,
    rimColor: Color,
    accentColor: Color,
    scratchPath: Path
) {
    if (style == ParticleStyle.NONE || pool.activeCount <= 0) return
    val dp1 = 1.dp.toPx()

    for (i in 0 until pool.activeCount) {
        val px = pool.x[i] * w
        val py = pool.y[i] * h
        val sz = pool.size[i] * dp1
        val a = pool.alpha[i] * intro
        val slot = pool.colorSlot[i]

        when (style) {
            ParticleStyle.SNOW -> {
                val col = if (isDark) Color(0xFFE3F5FF) else Color(0xFFFFFFFF)
                drawCircle(col.copy(alpha = a), radius = sz, center = Offset(px, py))
                if (i % 5 == 0) {
                    drawStar4(Offset(px, py), sz * 1.4f, Color(0xFFB3E5FC).copy(alpha = a * 0.85f), scratchPath)
                }
            }

            ParticleStyle.RAIN -> {
                val rainCol = if (isDark) Color(0xFF90CAF9) else Color(0xFF0288D1)
                drawLine(
                    color = rainCol.copy(alpha = a),
                    start = Offset(px, py),
                    end = Offset(px - sz * 0.24f, py + sz),
                    strokeWidth = 1.2f * dp1,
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
                val angleDeg = (pool.phase[i] * 57.29f)
                rotate(degrees = angleDeg, pivot = Offset(px, py)) {
                    drawOval(
                        color = col.copy(alpha = a),
                        topLeft = Offset(px - sz, py - sz * 0.55f),
                        size = Size(sz * 2f, sz * 1.1f)
                    )
                }
            }

            ParticleStyle.MARIGOLD -> {
                val col = when (slot) {
                    0 -> Color(0xFFFF9800)
                    1 -> Color(0xFFFFC107)
                    2 -> Color(0xFFFF5722)
                    else -> Color(0xFFFFF176)
                }
                drawCircle(col.copy(alpha = a), radius = sz * 0.72f, center = Offset(px, py))
            }

            ParticleStyle.LEAVES -> {
                val col = when (slot) {
                    0 -> Color(0xFFE65100)
                    1 -> Color(0xFFFF8F00)
                    2 -> Color(0xFFD84315)
                    else -> Color(0xFFFFB300)
                }
                val angleDeg = (pool.phase[i] * 57.29f)
                rotate(degrees = angleDeg, pivot = Offset(px, py)) {
                    drawOval(
                        color = col.copy(alpha = a),
                        topLeft = Offset(px - sz * 1.1f, py - sz * 0.5f),
                        size = Size(sz * 2.2f, sz)
                    )
                }
            }

            ParticleStyle.LANTERNS -> {
                val glow = if (slot % 2 == 0) Color(0xFFFFB300) else Color(0xFFFF8A65)
                drawCircle(glow.copy(alpha = a * 0.25f), radius = sz * 1.9f, center = Offset(px, py))
                drawRoundRect(
                    color = glow.copy(alpha = a),
                    topLeft = Offset(px - sz * 0.45f, py - sz * 0.65f),
                    size = Size(sz * 0.9f, sz * 1.3f),
                    cornerRadius = CornerRadius(sz * 0.25f, sz * 0.25f)
                )
            }

            ParticleStyle.STARS, ParticleStyle.SPARKS -> {
                val twinkle = 0.5f + 0.5f * sin(elapsedSec * 3.2f + pool.phase[i])
                val col = if (slot == 0) Color(0xFFFFE082) else if (slot == 1) rimColor else accentColor
                drawStar4(Offset(px, py), sz * (0.7f + 0.45f * twinkle), col.copy(alpha = a * twinkle), scratchPath)
            }

            ParticleStyle.COLOR_POWDER -> {
                val col = when (slot) {
                    0 -> Color(0xFFEC407A)
                    1 -> Color(0xFFFF9800)
                    2 -> Color(0xFF26C6DA)
                    else -> Color(0xFF9CCC65)
                }
                drawCircle(col.copy(alpha = a), radius = sz, center = Offset(px, py))
            }

            ParticleStyle.CONFETTI -> {
                val col = when (slot) {
                    0 -> Color(0xFFFF9933)
                    1 -> Color(0xFFFFFFFF)
                    2 -> Color(0xFF138808)
                    else -> Color(0xFF42A5F5)
                }
                val angleDeg = (pool.phase[i] * 57.29f)
                rotate(degrees = angleDeg, pivot = Offset(px, py)) {
                    drawRect(
                        color = col.copy(alpha = a),
                        topLeft = Offset(px - sz * 0.6f, py - sz * 0.35f),
                        size = Size(sz * 1.2f, sz * 0.7f)
                    )
                }
            }

            ParticleStyle.SUN_SEEDS -> {
                val col = if (slot % 2 == 0) Color(0xFFFFD54F) else Color(0xFFFFF8E1)
                drawCircle(col.copy(alpha = a), radius = sz, center = Offset(px, py))
            }

            ParticleStyle.NONE -> Unit
        }
    }
}

private fun DrawScope.drawThemeSprite(
    spriteType: SpriteType,
    w: Float,
    h: Float,
    intro: Float,
    elapsedSec: Float,
    isDark: Boolean,
    rimColor: Color,
    accentColor: Color,
    scratchPath: Path
) {
    val dp1 = 1.dp.toPx()
    // Calm horizontal cycle period (14 seconds), fades softly near left & right card margins
    val t = ((elapsedSec * 0.072f) % 1.2f) - 0.1f // -0.1 .. 1.1
    val edgeAlpha = when {
        t < 0.06f -> ((t + 0.1f) / 0.16f).coerceIn(0f, 1f)
        t > 0.94f -> ((1.1f - t) / 0.16f).coerceIn(0f, 1f)
        else -> 1f
    } * intro

    val figureColor = if (isDark) Color(0xFFE3F2FD) else Color(0xFF283548)

    when (spriteType) {
        SpriteType.SKATER_AND_KITE -> {
            // Skater gliding along lower strip with fading ice blade trail
            val sx = w * t
            val sy = h * 0.92f + sin(t * 9f) * 3f * dp1
            if (edgeAlpha > 0.02f) {
                // Curved ice skate trail behind skater
                drawLine(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, Color(0xFFB3E5FC).copy(alpha = 0.65f * edgeAlpha)),
                        startX = (sx - 46f * dp1).coerceAtLeast(0f),
                        endX = sx
                    ),
                    start = Offset((sx - 46f * dp1).coerceAtLeast(0f), sy + 2f * dp1),
                    end = Offset(sx - 2f * dp1, sy + 2f * dp1),
                    strokeWidth = 1.5f * dp1,
                    cap = StrokeCap.Round
                )
                // Tiny crisp pixel/vector skater silhouette (head, torso, scarf, gliding legs)
                val skateCol = if (isDark) Color(0xFFE1F5FE) else Color(0xFF1A365D)
                val scarfCol = Color(0xFFEF5350)
                drawCircle(skateCol.copy(alpha = 0.85f * edgeAlpha), radius = 2.6f * dp1, center = Offset(sx, sy - 11f * dp1))
                drawLine(skateCol.copy(alpha = 0.85f * edgeAlpha), Offset(sx, sy - 8.5f * dp1), Offset(sx - 1.5f * dp1, sy - 3f * dp1), strokeWidth = 2.6f * dp1, cap = StrokeCap.Round)
                // Scarf streaming back
                drawLine(scarfCol.copy(alpha = 0.90f * edgeAlpha), Offset(sx - 1f * dp1, sy - 8f * dp1), Offset(sx - 7f * dp1, sy - 7f * dp1 + sin(elapsedSec * 7f) * 1.2f * dp1), strokeWidth = 1.8f * dp1, cap = StrokeCap.Round)
                // Extended skate legs
                drawLine(skateCol.copy(alpha = 0.85f * edgeAlpha), Offset(sx - 1.5f * dp1, sy - 3f * dp1), Offset(sx + 3.5f * dp1, sy + 1.5f * dp1), strokeWidth = 1.8f * dp1, cap = StrokeCap.Round)
                drawLine(skateCol.copy(alpha = 0.85f * edgeAlpha), Offset(sx - 1.5f * dp1, sy - 3f * dp1), Offset(sx - 5.5f * dp1, sy + 0.5f * dp1), strokeWidth = 1.8f * dp1, cap = StrokeCap.Round)
            }

            // Tiny character holding kite on string near top-right corner
            val anchor = Offset(w * 0.82f, h * 0.25f)
            val kiteCenter = Offset(w * 0.90f + sin(elapsedSec * 2.1f) * 4f * dp1, h * 0.11f + cos(elapsedSec * 1.7f) * 3f * dp1)
            drawLine(
                color = figureColor.copy(alpha = 0.40f * intro),
                start = anchor,
                end = kiteCenter,
                strokeWidth = 1.0f * dp1
            )
            drawTinyKite(kiteCenter, 6.5f * dp1 * intro, Color(0xFF4FC3F7), 0.22f, scratchPath)
        }

        SpriteType.BUTTERFLY_BIRD -> {
            val bx = w * (0.12f + 0.76f * ((t + 0.2f).coerceIn(0f, 1f)))
            val by = h * 0.17f + sin(elapsedSec * 3.5f) * 6f * dp1
            val wingSpread = (3.5f + 2.5f * sin(elapsedSec * 11f)) * dp1
            val col = rimColor.copy(alpha = 0.75f * edgeAlpha)
            drawOval(col, topLeft = Offset(bx - wingSpread, by - 3f * dp1), size = Size(wingSpread, 6f * dp1))
            drawOval(col, topLeft = Offset(bx, by - 3f * dp1), size = Size(wingSpread, 6f * dp1))
        }

        SpriteType.FAN_KITE, SpriteType.SUGARCANE_KITE -> {
            val kx = w * (0.85f - 0.15f * sin(elapsedSec * 0.45f))
            val ky = h * (0.16f + 0.04f * cos(elapsedSec * 1.8f))
            drawLine(figureColor.copy(alpha = 0.35f * intro), Offset(w * 0.76f, h * 0.32f), Offset(kx, ky), strokeWidth = 1f * dp1)
            drawTinyKite(Offset(kx, ky), 8f * dp1 * intro, rimColor, -0.22f, scratchPath)
        }

        SpriteType.UMBRELLA_BOAT -> {
            // White folded paper boat floating on calm bottom ripple
            val boatX = w * t
            val boatY = h * 0.90f + sin(elapsedSec * 3.2f) * 1.8f * dp1
            if (edgeAlpha > 0.02f) {
                val boatColor = Color(0xFFFFFFFF).copy(alpha = 0.88f * edgeAlpha)
                val p = scratchPath
                p.reset()
                p.moveTo(boatX - 10f * dp1, boatY)
                p.lineTo(boatX + 10f * dp1, boatY)
                p.lineTo(boatX + 6f * dp1, boatY + 4.5f * dp1)
                p.lineTo(boatX - 6f * dp1, boatY + 4.5f * dp1)
                p.close()
                drawPath(p, boatColor)
                // Sail triangle
                p.reset()
                p.moveTo(boatX - 4f * dp1, boatY)
                p.lineTo(boatX, boatY - 6f * dp1)
                p.lineTo(boatX + 4f * dp1, boatY)
                p.close()
                drawPath(p, Color(0xFFE0F7FA).copy(alpha = 0.92f * edgeAlpha))
            }
        }

        SpriteType.BIRD_FLOCK -> {
            val flockAlpha = 0.52f * edgeAlpha
            val leadX = w * t
            val leadY = h * 0.14f + sin(elapsedSec * 1.4f) * 4f * dp1
            if (edgeAlpha > 0.02f) {
                for (b in 0 until 4) {
                    val bx = leadX - b * 11f * dp1
                    val by = leadY + (if (b % 2 == 0) b * 3f else -b * 2.5f) * dp1
                    val flap = sin(elapsedSec * 7f + b) * 2.2f * dp1
                    val p = scratchPath
                    p.reset()
                    p.moveTo(bx - 4f * dp1, by + flap)
                    p.quadraticTo(bx - 2f * dp1, by - 2f * dp1, bx, by)
                    p.quadraticTo(bx + 2f * dp1, by - 2f * dp1, bx + 4f * dp1, by + flap)
                    drawPath(p, figureColor.copy(alpha = flockAlpha), style = Stroke(width = 1.4f * dp1, cap = StrokeCap.Round))
                }
            }
        }

        SpriteType.CHAKRA_GLIDER, SpriteType.KITES_TRICOLOR -> {
            val k1 = Offset(w * 0.16f + sin(elapsedSec * 1.2f) * 5f * dp1, h * 0.15f + cos(elapsedSec * 1.5f) * 3f * dp1)
            val k2 = Offset(w * 0.84f + cos(elapsedSec * 1.1f) * 5f * dp1, h * 0.16f + sin(elapsedSec * 1.4f) * 3f * dp1)
            drawTinyKite(k1, 7.5f * dp1 * intro, Color(0xFFFF9933), -0.18f, scratchPath)
            drawTinyKite(k2, 7.5f * dp1 * intro, Color(0xFF138808), 0.18f, scratchPath)
        }

        SpriteType.PAPER_PLANES -> {
            val px = w * t
            val py = h * 0.16f - t * 8f * dp1 + sin(elapsedSec * 2.6f) * 3f * dp1
            if (edgeAlpha > 0.02f) {
                val p = scratchPath
                p.reset()
                p.moveTo(px + 9f * dp1, py)
                p.lineTo(px - 7f * dp1, py - 4.5f * dp1)
                p.lineTo(px - 4f * dp1, py)
                p.lineTo(px - 7f * dp1, py + 4.5f * dp1)
                p.close()
                drawPath(p, (if (isDark) Color(0xFFE3F2FD) else Color(0xFF1976D2)).copy(alpha = 0.72f * edgeAlpha))
            }
        }

        SpriteType.DIYA_FIREWORKS -> {
            // Two soft slow-bursting celebration sparkles in upper corners
            val cycle = (elapsedSec * 0.45f) % 1f
            val r = (4f + 18f * cycle) * dp1 * intro
            val burstAlpha = (1f - cycle) * 0.65f * intro
            val gold = Color(0xFFFFD54F)
            val c = if (((elapsedSec * 0.45f).toInt() % 2) == 0) Offset(w * 0.18f, h * 0.16f) else Offset(w * 0.82f, h * 0.16f)
            for (s in 0 until 8) {
                val a = s * (PI.toFloat() / 4f)
                drawLine(
                    color = gold.copy(alpha = burstAlpha),
                    start = Offset(c.x + cos(a) * r * 0.35f, c.y + sin(a) * r * 0.35f),
                    end = Offset(c.x + cos(a) * r, c.y + sin(a) * r),
                    strokeWidth = 1.6f * dp1,
                    cap = StrokeCap.Round
                )
            }
        }

        SpriteType.ELEPHANT_PARADE -> {
            val ex = w * t
            val ey = h * 0.90f
            if (edgeAlpha > 0.02f) {
                val body = if (isDark) Color(0xFFFFCC80) else Color(0xFF6D4C41)
                val gold = Color(0xFFFFB300)
                // Simple majestic elephant silhouette facing right + gold decorative caparison
                drawRoundRect(
                    color = body.copy(alpha = 0.78f * edgeAlpha),
                    topLeft = Offset(ex - 9f * dp1, ey - 10f * dp1),
                    size = Size(16f * dp1, 10f * dp1),
                    cornerRadius = CornerRadius(4f * dp1, 4f * dp1)
                )
                drawCircle(body.copy(alpha = 0.78f * edgeAlpha), radius = 4.5f * dp1, center = Offset(ex + 7f * dp1, ey - 7.5f * dp1))
                // Trunk curved forward
                val p = scratchPath
                p.reset()
                p.moveTo(ex + 10.5f * dp1, ey - 7f * dp1)
                p.quadraticTo(ex + 14.5f * dp1, ey - 3f * dp1, ex + 12f * dp1, ey - 1f * dp1)
                drawPath(p, body.copy(alpha = 0.78f * edgeAlpha), style = Stroke(width = 2.2f * dp1, cap = StrokeCap.Round))
                // Gold saddle cloth
                drawRoundRect(
                    color = gold.copy(alpha = 0.85f * edgeAlpha),
                    topLeft = Offset(ex - 5f * dp1, ey - 10.5f * dp1),
                    size = Size(9f * dp1, 5.5f * dp1),
                    cornerRadius = CornerRadius(2f * dp1, 2f * dp1)
                )
            }
        }

        SpriteType.BOAT_ROW -> {
            // Kerala snake boat gliding smoothly across bottom
            val bx = w * t
            val by = h * 0.91f + sin(elapsedSec * 2.5f) * 1.4f * dp1
            if (edgeAlpha > 0.02f) {
                val wood = if (isDark) Color(0xFFFFD54F) else Color(0xFF6D4C41)
                val p = scratchPath
                p.reset()
                p.moveTo(bx - 16f * dp1, by - 2f * dp1)
                p.quadraticTo(bx, by + 5f * dp1, bx + 18f * dp1, by - 4f * dp1)
                p.lineTo(bx + 15f * dp1, by)
                p.quadraticTo(bx, by + 3f * dp1, bx - 14f * dp1, by)
                p.close()
                drawPath(p, wood.copy(alpha = 0.80f * edgeAlpha))
            }
        }

        SpriteType.CRESCENT_LANTERN, SpriteType.LANTERN_GLOW -> {
            val swing = sin(elapsedSec * 1.8f) * 4f
            val anchor = Offset(w * 0.14f, 0f)
            withTransform({ rotate(degrees = swing, pivot = anchor) }) {
                drawLine(rimColor.copy(alpha = 0.50f * intro), anchor, Offset(anchor.x, 12f * dp1), strokeWidth = 1.2f * dp1)
                drawCircle(Color(0xFFFFCA28).copy(alpha = 0.25f * intro), radius = 13f * dp1, center = Offset(anchor.x, 17f * dp1))
                drawRoundRect(
                    color = accentColor.copy(alpha = 0.72f * intro),
                    topLeft = Offset(anchor.x - 4.5f * dp1, 12f * dp1),
                    size = Size(9f * dp1, 11f * dp1),
                    cornerRadius = CornerRadius(3f * dp1, 3f * dp1)
                )
            }
        }

        SpriteType.NONE -> Unit
    }
}

private fun DrawScope.drawTinyKite(
    center: Offset,
    radius: Float,
    color: Color,
    tiltRad: Float,
    scratchPath: Path
) {
    rotate(degrees = tiltRad * 57.295f, pivot = center) {
        scratchPath.reset()
        scratchPath.moveTo(center.x, center.y - radius)
        scratchPath.lineTo(center.x + radius * 0.78f, center.y)
        scratchPath.lineTo(center.x, center.y + radius * 1.15f)
        scratchPath.lineTo(center.x - radius * 0.78f, center.y)
        scratchPath.close()
        drawPath(scratchPath, color.copy(alpha = 0.84f))
        // Cross spar & tail
        drawLine(Color.White.copy(alpha = 0.6f), Offset(center.x - radius * 0.7f, center.y), Offset(center.x + radius * 0.7f, center.y), strokeWidth = 0.9f)
        drawLine(color.copy(alpha = 0.75f), Offset(center.x, center.y + radius * 1.15f), Offset(center.x - radius * 0.35f, center.y + radius * 1.85f), strokeWidth = 1.1f, cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawStar4(
    center: Offset,
    r: Float,
    color: Color,
    scratchPath: Path
) {
    if (r <= 0.5f) return
    val inner = r * 0.28f
    scratchPath.reset()
    scratchPath.moveTo(center.x, center.y - r)
    scratchPath.lineTo(center.x + inner, center.y - inner)
    scratchPath.lineTo(center.x + r, center.y)
    scratchPath.lineTo(center.x + inner, center.y + inner)
    scratchPath.lineTo(center.x, center.y + r)
    scratchPath.lineTo(center.x - inner, center.y + inner)
    scratchPath.lineTo(center.x - r, center.y)
    scratchPath.lineTo(center.x - inner, center.y - inner)
    scratchPath.close()
    drawPath(scratchPath, color)
}
