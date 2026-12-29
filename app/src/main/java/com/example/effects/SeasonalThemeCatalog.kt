package com.example.effects

import androidx.compose.runtime.Immutable

enum class ThemeCategory {
    SEASON,
    NATIONAL,
    FESTIVAL
}

enum class BorderStyle {
    FROST_CRACKS,
    VINES,
    SUN_RAYS,
    RAIN_DROPS,
    AUTUMN_LEAVES,
    TRICOLOR_RIBBON,
    CHARKHA_WEAVE,
    BOOK_GOLD,
    KARNATAKA_RIBBON,
    COLOR_SPLASH,
    MARIGOLD_TORAN,
    CRESCENT_STARS,
    POOKALAM,
    MYSURU_LIGHTS,
    DIYA_ROW,
    FAIRY_LIGHTS,
    SPARKLE_GOLD,
    KITE_BORDER,
    RUDRAKSHA_LOTUS,
    THREAD_GARLAND,
    BIRTHDAY_BUNTING
}

enum class ParticleStyle {
    SNOW,
    PETALS,
    SUN_SEEDS,
    RAIN,
    LEAVES,
    CONFETTI,
    SPARKS,
    COLOR_POWDER,
    LANTERNS,
    STARS,
    MARIGOLD,
    NONE
}

enum class SpriteType {
    SKATER_AND_KITE,
    BUTTERFLY_BIRD,
    FAN_KITE,
    UMBRELLA_BOAT,
    BIRD_FLOCK,
    CHAKRA_GLIDER,
    KITES_TRICOLOR,
    PAPER_PLANES,
    DIYA_FIREWORKS,
    SUGARCANE_KITE,
    LANTERN_GLOW,
    ELEPHANT_PARADE,
    CRESCENT_LANTERN,
    BOAT_ROW,
    GANESH_IDOL,
    SHIVA_IDOL,
    SANTA_SLEIGH,
    DEVELOPER_BIRTHDAY,
    NONE
}

@Immutable
data class SeasonalPalette(
    val lightTintArgb: Long,
    val darkTintArgb: Long,
    val lightGradTopArgb: Long,
    val lightGradBottomArgb: Long,
    val darkGradTopArgb: Long,
    val darkGradBottomArgb: Long,
    val rimLightArgb: Long,
    val rimDarkArgb: Long,
    val accentLightArgb: Long,
    val accentDarkArgb: Long,
    val iconGlowArgb: Long,
    val supportsFrostedBlur: Boolean = false,
    val scrimAlphaLight: Float = 0.24f,
    val scrimAlphaDark: Float = 0.30f
)

@Immutable
data class SeasonalTheme(
    val id: String,
    val displayName: String,
    val category: ThemeCategory,
    val palette: SeasonalPalette,
    val borderStyle: BorderStyle,
    val particleStyle: ParticleStyle,
    val maxParticles: Int,
    val spriteType: SpriteType,
    val greetingEn: String = "",
    val greetingKn: String = "",
    val greetingHi: String = "",
    val moreFestivalsOnly: Boolean = false
) {
    fun greetingForLanguage(languageCode: String): String {
        val normalized = languageCode.lowercase().substringBefore('-').substringBefore('_')
        return when (normalized) {
            "kn" -> greetingKn.ifBlank { greetingEn }
            "hi" -> greetingHi.ifBlank { greetingEn }
            else -> greetingEn
        }
    }
}

object SeasonalThemeCatalog {

    val allThemes: List<SeasonalTheme> = listOf(
        // --- SEASONS (Northern Hemisphere India) ---
        SeasonalTheme(
            id = "season_spring",
            displayName = "Spring · Vasant",
            category = ThemeCategory.SEASON,
            palette = SeasonalPalette(
                lightTintArgb = 0x33FCE4EC,
                darkTintArgb = 0x442E1B26,
                lightGradTopArgb = 0xEAFDF4F7,
                lightGradBottomArgb = 0xEAF2FAF1,
                darkGradTopArgb = 0xEB221922,
                darkGradBottomArgb = 0xEB18221D,
                rimLightArgb = 0xFFF48FB1,
                rimDarkArgb = 0xFFCE93D8,
                accentLightArgb = 0xFFC2185B,
                accentDarkArgb = 0xFFF48FB1,
                iconGlowArgb = 0xFFF06292
            ),
            borderStyle = BorderStyle.VINES,
            particleStyle = ParticleStyle.PETALS,
            maxParticles = 34,
            spriteType = SpriteType.BUTTERFLY_BIRD
        ),
        SeasonalTheme(
            id = "season_summer",
            displayName = "Summer · Grishma",
            category = ThemeCategory.SEASON,
            palette = SeasonalPalette(
                lightTintArgb = 0x33FFF3E0,
                darkTintArgb = 0x44332412,
                lightGradTopArgb = 0xEAFFFDF6,
                lightGradBottomArgb = 0xEAFFF3E0,
                darkGradTopArgb = 0xEB251E15,
                darkGradBottomArgb = 0xEB1B1814,
                rimLightArgb = 0xFFFFB74D,
                rimDarkArgb = 0xFFFFCA28,
                accentLightArgb = 0xFFE65100,
                accentDarkArgb = 0xFFFFCC80,
                iconGlowArgb = 0xFFFFA726
            ),
            borderStyle = BorderStyle.SUN_RAYS,
            particleStyle = ParticleStyle.SUN_SEEDS,
            maxParticles = 28,
            spriteType = SpriteType.FAN_KITE
        ),
        SeasonalTheme(
            id = "season_monsoon",
            displayName = "Monsoon · Varsha",
            category = ThemeCategory.SEASON,
            palette = SeasonalPalette(
                lightTintArgb = 0x38E0F2F1,
                darkTintArgb = 0x4810232C,
                lightGradTopArgb = 0xEAF1F8FB,
                lightGradBottomArgb = 0xEAE0F2F1,
                darkGradTopArgb = 0xEB122029,
                darkGradBottomArgb = 0xEB0E1A22,
                rimLightArgb = 0xFF4DD0E1,
                rimDarkArgb = 0xFF80DEEA,
                accentLightArgb = 0xFF00695C,
                accentDarkArgb = 0xFF80CBC4,
                iconGlowArgb = 0xFF26A69A,
                supportsFrostedBlur = true
            ),
            borderStyle = BorderStyle.RAIN_DROPS,
            particleStyle = ParticleStyle.RAIN,
            maxParticles = 52,
            spriteType = SpriteType.UMBRELLA_BOAT
        ),
        SeasonalTheme(
            id = "season_autumn",
            displayName = "Autumn · Sharad",
            category = ThemeCategory.SEASON,
            palette = SeasonalPalette(
                lightTintArgb = 0x33FFF0E0,
                darkTintArgb = 0x442C1C14,
                lightGradTopArgb = 0xEAFFF9F2,
                lightGradBottomArgb = 0xEAFDEBD8,
                darkGradTopArgb = 0xEB231A15,
                darkGradBottomArgb = 0xEB1A1412,
                rimLightArgb = 0xFFFF8A65,
                rimDarkArgb = 0xFFFFAB91,
                accentLightArgb = 0xFFBF360C,
                accentDarkArgb = 0xFFFFAB91,
                iconGlowArgb = 0xFFFF7043
            ),
            borderStyle = BorderStyle.AUTUMN_LEAVES,
            particleStyle = ParticleStyle.LEAVES,
            maxParticles = 32,
            spriteType = SpriteType.BIRD_FLOCK
        ),
        SeasonalTheme(
            id = "season_winter",
            displayName = "Winter · Hemant",
            category = ThemeCategory.SEASON,
            palette = SeasonalPalette(
                lightTintArgb = 0x40E3F2FD,
                darkTintArgb = 0x4D112238,
                lightGradTopArgb = 0xEAF3F9FF,
                lightGradBottomArgb = 0xEAE3F2FD,
                darkGradTopArgb = 0xEB122236,
                darkGradBottomArgb = 0xEB0E1A2A,
                rimLightArgb = 0xFF81D4FA,
                rimDarkArgb = 0xFFB3E5FC,
                accentLightArgb = 0xFF0277BD,
                accentDarkArgb = 0xFF90CAF9,
                iconGlowArgb = 0xFF4FC3F7,
                supportsFrostedBlur = true
            ),
            borderStyle = BorderStyle.FROST_CRACKS,
            particleStyle = ParticleStyle.SNOW,
            maxParticles = 54,
            spriteType = SpriteType.SKATER_AND_KITE
        ),

        // --- NATIONAL DAYS ---
        SeasonalTheme(
            id = "republic_day",
            displayName = "Republic Day",
            category = ThemeCategory.NATIONAL,
            palette = SeasonalPalette(
                lightTintArgb = 0x33FFF8F0,
                darkTintArgb = 0x441B2332,
                lightGradTopArgb = 0xEAFFF8F1,
                lightGradBottomArgb = 0xEAF1FBF3,
                darkGradTopArgb = 0xEB1E1D1B,
                darkGradBottomArgb = 0xEB14201B,
                rimLightArgb = 0xFFFF9933,
                rimDarkArgb = 0xFFFFB74D,
                accentLightArgb = 0xFF0D47A1,
                accentDarkArgb = 0xFF90CAF9,
                iconGlowArgb = 0xFFFF9933
            ),
            borderStyle = BorderStyle.TRICOLOR_RIBBON,
            particleStyle = ParticleStyle.CONFETTI,
            maxParticles = 38,
            spriteType = SpriteType.CHAKRA_GLIDER,
            greetingEn = "Happy Republic Day",
            greetingKn = "ಗಣರಾಜ್ಯೋತ್ಸವದ ಶುಭಾಶಯಗಳು",
            greetingHi = "गणतंत्र दिवस की शुभकामनाएँ"
        ),
        SeasonalTheme(
            id = "independence_day",
            displayName = "Independence Day",
            category = ThemeCategory.NATIONAL,
            palette = SeasonalPalette(
                lightTintArgb = 0x33FFF5E8,
                darkTintArgb = 0x4416222B,
                lightGradTopArgb = 0xEAFFF8F0,
                lightGradBottomArgb = 0xEAEFF9F1,
                darkGradTopArgb = 0xEB1C1C1B,
                darkGradBottomArgb = 0xEB132119,
                rimLightArgb = 0xFF138808,
                rimDarkArgb = 0xFF81C784,
                accentLightArgb = 0xFF1B5E20,
                accentDarkArgb = 0xFFA5D6A7,
                iconGlowArgb = 0xFFFF9933
            ),
            borderStyle = BorderStyle.TRICOLOR_RIBBON,
            particleStyle = ParticleStyle.CONFETTI,
            maxParticles = 38,
            spriteType = SpriteType.KITES_TRICOLOR,
            greetingEn = "Happy Independence Day",
            greetingKn = "ಸ್ವಾತಂತ್ರ್ಯ ದಿನಾಚರಣೆಯ ಶುಭಾಶಯಗಳು",
            greetingHi = "स्वतंत्रता दिवस की शुभकामनाएँ"
        ),
        SeasonalTheme(
            id = "gandhi_jayanti",
            displayName = "Gandhi Jayanti",
            category = ThemeCategory.NATIONAL,
            palette = SeasonalPalette(
                lightTintArgb = 0x33FAF6EE,
                darkTintArgb = 0x4424221D,
                lightGradTopArgb = 0xEAFCF9F2,
                lightGradBottomArgb = 0xEAF3EFE4,
                darkGradTopArgb = 0xEB22201C,
                darkGradBottomArgb = 0xEB181714,
                rimLightArgb = 0xFFD4AF37,
                rimDarkArgb = 0xFFE6C86E,
                accentLightArgb = 0xFF5D4037,
                accentDarkArgb = 0xFFD7CCC8,
                iconGlowArgb = 0xFFD4AF37
            ),
            borderStyle = BorderStyle.CHARKHA_WEAVE,
            particleStyle = ParticleStyle.PETALS,
            maxParticles = 24,
            spriteType = SpriteType.BIRD_FLOCK,
            greetingEn = "Gandhi Jayanti",
            greetingKn = "ಗಾಂಧಿ ಜಯಂತಿಯ ಶುಭಾಶಯಗಳು",
            greetingHi = "गांधी जयंती की शुभकामनाएँ"
        ),
        SeasonalTheme(
            id = "teachers_day",
            displayName = "Teachers' Day",
            category = ThemeCategory.NATIONAL,
            palette = SeasonalPalette(
                lightTintArgb = 0x33EDE7F6,
                darkTintArgb = 0x441B2336,
                lightGradTopArgb = 0xEAF5F3FD,
                lightGradBottomArgb = 0xEAFFF8E7,
                darkGradTopArgb = 0xEB1A2130,
                darkGradBottomArgb = 0xEB151A25,
                rimLightArgb = 0xFFFFCA28,
                rimDarkArgb = 0xFFFFD54F,
                accentLightArgb = 0xFF3949AB,
                accentDarkArgb = 0xFF9FA8DA,
                iconGlowArgb = 0xFFFFC107
            ),
            borderStyle = BorderStyle.BOOK_GOLD,
            particleStyle = ParticleStyle.STARS,
            maxParticles = 28,
            spriteType = SpriteType.LANTERN_GLOW,
            greetingEn = "Happy Teachers' Day",
            greetingKn = "ಶಿಕ್ಷಕರ ದಿನಾಚರಣೆಯ ಶುಭಾಶಯಗಳು",
            greetingHi = "शिक्षक दिवस की शुभकामनाएँ"
        ),
        SeasonalTheme(
            id = "childrens_day",
            displayName = "Children's Day",
            category = ThemeCategory.NATIONAL,
            palette = SeasonalPalette(
                lightTintArgb = 0x33E1F5FE,
                darkTintArgb = 0x441A2438,
                lightGradTopArgb = 0xEAF2FAFF,
                lightGradBottomArgb = 0xEAFFF5F8,
                darkGradTopArgb = 0xEB1B2234,
                darkGradBottomArgb = 0xEB221B2D,
                rimLightArgb = 0xFF4FC3F7,
                rimDarkArgb = 0xFF81D4FA,
                accentLightArgb = 0xFF0277BD,
                accentDarkArgb = 0xFF81D4FA,
                iconGlowArgb = 0xFF29B6F6
            ),
            borderStyle = BorderStyle.FAIRY_LIGHTS,
            particleStyle = ParticleStyle.CONFETTI,
            maxParticles = 38,
            spriteType = SpriteType.PAPER_PLANES,
            greetingEn = "Happy Children's Day",
            greetingKn = "ಮಕ್ಕಳ ದಿನಾಚರಣೆಯ ಶುಭಾಶಯಗಳು",
            greetingHi = "बाल दिवस की शुभकामनाएँ"
        ),
        SeasonalTheme(
            id = "kannada_rajyotsava",
            displayName = "Kannada Rajyotsava",
            category = ThemeCategory.NATIONAL,
            palette = SeasonalPalette(
                lightTintArgb = 0x33FFF8E1,
                darkTintArgb = 0x442E1B16,
                lightGradTopArgb = 0xEAFFFBEB,
                lightGradBottomArgb = 0xEAFFECE8,
                darkGradTopArgb = 0xEB2A2112,
                darkGradBottomArgb = 0xEB2B1414,
                rimLightArgb = 0xFFE53935,
                rimDarkArgb = 0xFFFFD54F,
                accentLightArgb = 0xFFB71C1C,
                accentDarkArgb = 0xFFFFD54F,
                iconGlowArgb = 0xFFFBC02D
            ),
            borderStyle = BorderStyle.KARNATAKA_RIBBON,
            particleStyle = ParticleStyle.MARIGOLD,
            maxParticles = 36,
            spriteType = SpriteType.BUTTERFLY_BIRD,
            greetingEn = "Kannada Rajyotsava",
            greetingKn = "ಕನ್ನಡ ರಾಜ್ಯೋತ್ಸವದ ಶುಭಾಶಯಗಳು",
            greetingHi = "कर्नाटक राज्योत्सव की शुभकामनाएँ"
        ),

        // --- DEFAULT FESTIVALS ---
        SeasonalTheme(
            id = "sankranti",
            displayName = "Makar Sankranti / Pongal",
            category = ThemeCategory.FESTIVAL,
            palette = SeasonalPalette(
                lightTintArgb = 0x33E0F7FA,
                darkTintArgb = 0x44162930,
                lightGradTopArgb = 0xEAF3FCFF,
                lightGradBottomArgb = 0xEAFFF8E1,
                darkGradTopArgb = 0xEB13252C,
                darkGradBottomArgb = 0xEB231D12,
                rimLightArgb = 0xFFFFB300,
                rimDarkArgb = 0xFFFFCA28,
                accentLightArgb = 0xFF00695C,
                accentDarkArgb = 0xFFFFD54F,
                iconGlowArgb = 0xFFFFB300
            ),
            borderStyle = BorderStyle.KITE_BORDER,
            particleStyle = ParticleStyle.SPARKS,
            maxParticles = 36,
            spriteType = SpriteType.SUGARCANE_KITE,
            greetingEn = "Happy Makar Sankranti",
            greetingKn = "ಮಕರ ಸಂಕ್ರಾಂತಿ ಹಬ್ಬದ ಶುಭಾಶಯಗಳು",
            greetingHi = "मकर संक्रांति की शुभकामनाएँ"
        ),
        SeasonalTheme(
            id = "holi",
            displayName = "Holi",
            category = ThemeCategory.FESTIVAL,
            palette = SeasonalPalette(
                lightTintArgb = 0x33FCE4EC,
                darkTintArgb = 0x442A182D,
                lightGradTopArgb = 0xEAFFF3F8,
                lightGradBottomArgb = 0xEAF1FAFF,
                darkGradTopArgb = 0xEB27162A,
                darkGradBottomArgb = 0xEB13242E,
                rimLightArgb = 0xFFEC407A,
                rimDarkArgb = 0xFFF48FB1,
                accentLightArgb = 0xFFAD1457,
                accentDarkArgb = 0xFFF48FB1,
                iconGlowArgb = 0xFFEC407A
            ),
            borderStyle = BorderStyle.COLOR_SPLASH,
            particleStyle = ParticleStyle.COLOR_POWDER,
            maxParticles = 50,
            spriteType = SpriteType.BUTTERFLY_BIRD,
            greetingEn = "Happy Holi",
            greetingKn = "ಹೋಳಿ ಹಬ್ಬದ ಶುಭಾಶಯಗಳು",
            greetingHi = "होली की शुभकामनाएँ"
        ),
        SeasonalTheme(
            id = "ugadi",
            displayName = "Ugadi / Gudi Padwa",
            category = ThemeCategory.FESTIVAL,
            palette = SeasonalPalette(
                lightTintArgb = 0x33F1F8E9,
                darkTintArgb = 0x441B2917,
                lightGradTopArgb = 0xEAF6FBEF,
                lightGradBottomArgb = 0xEAFFF8E1,
                darkGradTopArgb = 0xEB192516,
                darkGradBottomArgb = 0xEB241D12,
                rimLightArgb = 0xFF66BB6A,
                rimDarkArgb = 0xFFFFCA28,
                accentLightArgb = 0xFF2E7D32,
                accentDarkArgb = 0xFFFFD54F,
                iconGlowArgb = 0xFFFFB300
            ),
            borderStyle = BorderStyle.MARIGOLD_TORAN,
            particleStyle = ParticleStyle.MARIGOLD,
            maxParticles = 34,
            spriteType = SpriteType.BUTTERFLY_BIRD,
            greetingEn = "Happy Ugadi",
            greetingKn = "ಯುಗಾದಿ ಹಬ್ಬದ ಶುಭಾಶಯಗಳು",
            greetingHi = "उगादी / गुड़ी पड़वा की शुभकामनाएँ"
        ),
        SeasonalTheme(
            id = "eid",
            displayName = "Eid al-Fitr",
            category = ThemeCategory.FESTIVAL,
            palette = SeasonalPalette(
                lightTintArgb = 0x33E0F2F1,
                darkTintArgb = 0x480E2522,
                lightGradTopArgb = 0xEAF1FAF7,
                lightGradBottomArgb = 0xEAE8EAF6,
                darkGradTopArgb = 0xEB0E221F,
                darkGradBottomArgb = 0xEB141A2E,
                rimLightArgb = 0xFF26A69A,
                rimDarkArgb = 0xFFFFD54F,
                accentLightArgb = 0xFF00695C,
                accentDarkArgb = 0xFFFFD54F,
                iconGlowArgb = 0xFFFFCA28
            ),
            borderStyle = BorderStyle.CRESCENT_STARS,
            particleStyle = ParticleStyle.STARS,
            maxParticles = 38,
            spriteType = SpriteType.CRESCENT_LANTERN,
            greetingEn = "Eid Mubarak",
            greetingKn = "ಈದ್ ಮುಬಾರಕ್",
            greetingHi = "ईद मुबारक"
        ),
        SeasonalTheme(
            id = "eid_adha",
            displayName = "Eid al-Adha",
            category = ThemeCategory.FESTIVAL,
            palette = SeasonalPalette(
                lightTintArgb = 0x33E8F5E9,
                darkTintArgb = 0x4810212E,
                lightGradTopArgb = 0xEAF2F7FC,
                lightGradBottomArgb = 0xEAFFF8E7,
                darkGradTopArgb = 0xEB12202C,
                darkGradBottomArgb = 0xEB1D1A12,
                rimLightArgb = 0xFFD4AF37,
                rimDarkArgb = 0xFFFFD54F,
                accentLightArgb = 0xFF1565C0,
                accentDarkArgb = 0xFFFFD54F,
                iconGlowArgb = 0xFFFFCA28
            ),
            borderStyle = BorderStyle.CRESCENT_STARS,
            particleStyle = ParticleStyle.LANTERNS,
            maxParticles = 32,
            spriteType = SpriteType.CRESCENT_LANTERN,
            greetingEn = "Eid Mubarak",
            greetingKn = "ಈದ್ ಮುಬಾರಕ್",
            greetingHi = "ईद मुबारक"
        ),
        SeasonalTheme(
            id = "onam",
            displayName = "Onam",
            category = ThemeCategory.FESTIVAL,
            palette = SeasonalPalette(
                lightTintArgb = 0x33FFFDE7,
                darkTintArgb = 0x442A2312,
                lightGradTopArgb = 0xEAFFFDF2,
                lightGradBottomArgb = 0xEAFFF4D8,
                darkGradTopArgb = 0xEB262013,
                darkGradBottomArgb = 0xEB1B1811,
                rimLightArgb = 0xFFFFB300,
                rimDarkArgb = 0xFFFFD54F,
                accentLightArgb = 0xFF8D6E63,
                accentDarkArgb = 0xFFFFE082,
                iconGlowArgb = 0xFFFFB300
            ),
            borderStyle = BorderStyle.POOKALAM,
            particleStyle = ParticleStyle.MARIGOLD,
            maxParticles = 36,
            spriteType = SpriteType.BOAT_ROW,
            greetingEn = "Happy Onam",
            greetingKn = "ಓಣಂ ಹಬ್ಬದ ಶುಭಾಶಯಗಳು",
            greetingHi = "ओणम की शुभकामनाएँ"
        ),
        SeasonalTheme(
            id = "dasara",
            displayName = "Navaratri / Dasara",
            category = ThemeCategory.FESTIVAL,
            palette = SeasonalPalette(
                lightTintArgb = 0x33FFF3E0,
                darkTintArgb = 0x482C1B10,
                lightGradTopArgb = 0xEAFFF8EB,
                lightGradBottomArgb = 0xEAFFEAE2,
                darkGradTopArgb = 0xEB2B1C12,
                darkGradBottomArgb = 0xEB1F1215,
                rimLightArgb = 0xFFFF8F00,
                rimDarkArgb = 0xFFFFCA28,
                accentLightArgb = 0xFFBF360C,
                accentDarkArgb = 0xFFFFCC80,
                iconGlowArgb = 0xFFFFA000
            ),
            borderStyle = BorderStyle.MYSURU_LIGHTS,
            particleStyle = ParticleStyle.MARIGOLD,
            maxParticles = 40,
            spriteType = SpriteType.ELEPHANT_PARADE,
            greetingEn = "Happy Dasara",
            greetingKn = "ದಸರಾ ಹಬ್ಬದ ಶುಭಾಶಯಗಳು",
            greetingHi = "दशहरा की शुभकामनाएँ"
        ),
        SeasonalTheme(
            id = "diwali",
            displayName = "Diwali · Deepavali",
            category = ThemeCategory.FESTIVAL,
            palette = SeasonalPalette(
                lightTintArgb = 0x33FFF8E1,
                darkTintArgb = 0x4D2A1A0E,
                lightGradTopArgb = 0xEAFFFBF0,
                lightGradBottomArgb = 0xEAFFEDD6,
                darkGradTopArgb = 0xEB281910,
                darkGradBottomArgb = 0xEB18111E,
                rimLightArgb = 0xFFFFA000,
                rimDarkArgb = 0xFFFFD54F,
                accentLightArgb = 0xFFB85400,
                accentDarkArgb = 0xFFFFD54F,
                iconGlowArgb = 0xFFFFB300
            ),
            borderStyle = BorderStyle.DIYA_ROW,
            particleStyle = ParticleStyle.LANTERNS,
            maxParticles = 48,
            spriteType = SpriteType.DIYA_FIREWORKS,
            greetingEn = "Happy Diwali",
            greetingKn = "ದೀಪಾವಳಿ ಹಬ್ಬದ ಶುಭಾಶಯಗಳು",
            greetingHi = "दीपावली की शुभकामनाएँ"
        ),
        SeasonalTheme(
            id = "christmas",
            displayName = "Christmas",
            category = ThemeCategory.FESTIVAL,
            palette = SeasonalPalette(
                lightTintArgb = 0x33E8F5E9,
                darkTintArgb = 0x4814261E,
                lightGradTopArgb = 0xEAF3FBF6,
                lightGradBottomArgb = 0xEAFFF2F2,
                darkGradTopArgb = 0xEB13241C,
                darkGradBottomArgb = 0xEB251418,
                rimLightArgb = 0xFFD32F2F,
                rimDarkArgb = 0xFFEF9A9A,
                accentLightArgb = 0xFF1B5E20,
                accentDarkArgb = 0xFFA5D6A7,
                iconGlowArgb = 0xFF43A047,
                supportsFrostedBlur = true
            ),
            borderStyle = BorderStyle.FAIRY_LIGHTS,
            particleStyle = ParticleStyle.SNOW,
            maxParticles = 48,
            spriteType = SpriteType.SANTA_SLEIGH,
            greetingEn = "Merry Christmas",
            greetingKn = "ಕ್ರಿಸ್ಮಸ್ ಹಬ್ಬದ ಶುಭಾಶಯಗಳು",
            greetingHi = "मैरी क्रिसमस"
        ),
        SeasonalTheme(
            id = "new_year",
            displayName = "New Year 2027",
            category = ThemeCategory.FESTIVAL,
            palette = SeasonalPalette(
                lightTintArgb = 0x55120B21,
                darkTintArgb = 0x660B0914,
                lightGradTopArgb = 0xF20D0A16,
                lightGradBottomArgb = 0xF2170F2B,
                darkGradTopArgb = 0xF507060D,
                darkGradBottomArgb = 0xF5130B22,
                rimLightArgb = 0xFFFFC947,
                rimDarkArgb = 0xFFFFE57F,
                accentLightArgb = 0xFFFFD54F,
                accentDarkArgb = 0xFFFFE57F,
                iconGlowArgb = 0xFF9C6BFF
            ),
            borderStyle = BorderStyle.SPARKLE_GOLD,
            particleStyle = ParticleStyle.SPARKS,
            maxParticles = 42,
            spriteType = SpriteType.DIYA_FIREWORKS,
            greetingEn = "Happy New Year 2027!",
            greetingKn = "ಹೊಸ ವರ್ಷದ ಶುಭಾಶಯಗಳು",
            greetingHi = "नव वर्ष की शुभकामनाएँ"
        ),
        SeasonalTheme(
            id = "developer_birthday",
            displayName = "Developer's Birthday",
            category = ThemeCategory.FESTIVAL,
            palette = SeasonalPalette(
                lightTintArgb = 0x33EDE7F6,
                darkTintArgb = 0x4D1E173B,
                lightGradTopArgb = 0xEAF8F4FF,
                lightGradBottomArgb = 0xEAFFF5F8,
                darkGradTopArgb = 0xEB1B1533,
                darkGradBottomArgb = 0xEB261428,
                rimLightArgb = 0xFF7C4DFF,
                rimDarkArgb = 0xFFFFD54F,
                accentLightArgb = 0xFF512DA8,
                accentDarkArgb = 0xFFFFE082,
                iconGlowArgb = 0xFFFFCA28
            ),
            borderStyle = BorderStyle.BIRTHDAY_BUNTING,
            particleStyle = ParticleStyle.CONFETTI,
            maxParticles = 48,
            spriteType = SpriteType.DEVELOPER_BIRTHDAY,
            greetingEn = "Happy Birthday, Developer!",
            greetingKn = "ಡೆವಲಪರ್ ಹುಟ್ಟುಹಬ್ಬದ ಶುಭಾಶಯಗಳು",
            greetingHi = "डेवलपर जन्मदिन की शुभकामनाएँ"
        ),

        // --- MORE FESTIVALS (Optional, default OFF; symbols only) ---
        SeasonalTheme(
            id = "shivaratri",
            displayName = "Maha Shivaratri",
            category = ThemeCategory.FESTIVAL,
            palette = SeasonalPalette(
                lightTintArgb = 0x33E8EAF6,
                darkTintArgb = 0x4D13182E,
                lightGradTopArgb = 0xEAF2F4FD,
                lightGradBottomArgb = 0xEAE3F2FD,
                darkGradTopArgb = 0xEB121629,
                darkGradBottomArgb = 0xEB0E1220,
                rimLightArgb = 0xFF5C6BC0,
                rimDarkArgb = 0xFF9FA8DA,
                accentLightArgb = 0xFF283593,
                accentDarkArgb = 0xFFC5CAE9,
                iconGlowArgb = 0xFF7986CB
            ),
            borderStyle = BorderStyle.RUDRAKSHA_LOTUS,
            particleStyle = ParticleStyle.STARS,
            maxParticles = 32,
            spriteType = SpriteType.SHIVA_IDOL,
            greetingEn = "Maha Shivaratri",
            greetingKn = "ಮಹಾ ಶಿವರಾತ್ರಿ ಹಬ್ಬದ ಶುಭಾಶಯಗಳು",
            greetingHi = "महा शिवरात्रि की शुभकामनाएँ",
            moreFestivalsOnly = true
        ),
        SeasonalTheme(
            id = "ram_navami",
            displayName = "Ram Navami",
            category = ThemeCategory.FESTIVAL,
            palette = SeasonalPalette(
                lightTintArgb = 0x33FFF8E1,
                darkTintArgb = 0x442A1E11,
                lightGradTopArgb = 0xEAFFFAF0,
                lightGradBottomArgb = 0xEAFFF0D8,
                darkGradTopArgb = 0xEB281D11,
                darkGradBottomArgb = 0xEB1E1510,
                rimLightArgb = 0xFFFF8F00,
                rimDarkArgb = 0xFFFFCC80,
                accentLightArgb = 0xFFE65100,
                accentDarkArgb = 0xFFFFCC80,
                iconGlowArgb = 0xFFFFA726
            ),
            borderStyle = BorderStyle.MARIGOLD_TORAN,
            particleStyle = ParticleStyle.MARIGOLD,
            maxParticles = 32,
            spriteType = SpriteType.BUTTERFLY_BIRD,
            greetingEn = "Happy Ram Navami",
            greetingKn = "ರಾಮ ನವಮಿಯ ಶುಭಾಶಯಗಳು",
            greetingHi = "राम नवमी की शुभकामनाएँ",
            moreFestivalsOnly = true
        ),
        SeasonalTheme(
            id = "raksha_bandhan",
            displayName = "Raksha Bandhan",
            category = ThemeCategory.FESTIVAL,
            palette = SeasonalPalette(
                lightTintArgb = 0x33FCE4EC,
                darkTintArgb = 0x442A1723,
                lightGradTopArgb = 0xEAFFF4F7,
                lightGradBottomArgb = 0xEAFFF9E6,
                darkGradTopArgb = 0xEB271722,
                darkGradBottomArgb = 0xEB221C13,
                rimLightArgb = 0xFFE91E63,
                rimDarkArgb = 0xFFF48FB1,
                accentLightArgb = 0xFFC2185B,
                accentDarkArgb = 0xFFF8BBD0,
                iconGlowArgb = 0xFFF06292
            ),
            borderStyle = BorderStyle.THREAD_GARLAND,
            particleStyle = ParticleStyle.SPARKS,
            maxParticles = 34,
            spriteType = SpriteType.LANTERN_GLOW,
            greetingEn = "Happy Raksha Bandhan",
            greetingKn = "ರಕ್ಷಾ ಬಂಧನದ ಶುಭಾಶಯಗಳು",
            greetingHi = "रक्षा बंधन की शुभकामनाएँ",
            moreFestivalsOnly = true
        ),
        SeasonalTheme(
            id = "janmashtami",
            displayName = "Janmashtami",
            category = ThemeCategory.FESTIVAL,
            palette = SeasonalPalette(
                lightTintArgb = 0x33E0F7FA,
                darkTintArgb = 0x48102230,
                lightGradTopArgb = 0xEAF1FBFE,
                lightGradBottomArgb = 0xEAE8F5E9,
                darkGradTopArgb = 0xEB102230,
                darkGradBottomArgb = 0xEB122620,
                rimLightArgb = 0xFF00ACC1,
                rimDarkArgb = 0xFF4DD0E1,
                accentLightArgb = 0xFF006064,
                accentDarkArgb = 0xFF80DEEA,
                iconGlowArgb = 0xFF26C6DA
            ),
            borderStyle = BorderStyle.RUDRAKSHA_LOTUS,
            particleStyle = ParticleStyle.STARS,
            maxParticles = 34,
            spriteType = SpriteType.BUTTERFLY_BIRD,
            greetingEn = "Happy Janmashtami",
            greetingKn = "ಕೃಷ್ಣ ಜನ್ಮಾಷ್ಟಮಿಯ ಶುಭಾಶಯಗಳು",
            greetingHi = "कृष्ण जन्माष्टमी की शुभकामनाएँ",
            moreFestivalsOnly = true
        ),
        SeasonalTheme(
            id = "ganesh_chaturthi",
            displayName = "Ganesh Chaturthi",
            category = ThemeCategory.FESTIVAL,
            palette = SeasonalPalette(
                lightTintArgb = 0x33FFF3E0,
                darkTintArgb = 0x482B1911,
                lightGradTopArgb = 0xEAFFF7EC,
                lightGradBottomArgb = 0xEAFFECE6,
                darkGradTopArgb = 0xEB2A1911,
                darkGradBottomArgb = 0xEB211312,
                rimLightArgb = 0xFFEF6C00,
                rimDarkArgb = 0xFFFFB74D,
                accentLightArgb = 0xFFBF360C,
                accentDarkArgb = 0xFFFFCC80,
                iconGlowArgb = 0xFFFF9800
            ),
            borderStyle = BorderStyle.MARIGOLD_TORAN,
            particleStyle = ParticleStyle.MARIGOLD,
            maxParticles = 36,
            spriteType = SpriteType.GANESH_IDOL,
            greetingEn = "Happy Ganesh Chaturthi",
            greetingKn = "ಗಣೇಶ ಚತುರ್ಥಿಯ ಶುಭಾಶಯಗಳು",
            greetingHi = "गणेश चतुर्थी की शुभकामनाएँ",
            moreFestivalsOnly = true
        )
    )

    private val byId: Map<String, SeasonalTheme> = allThemes.associateBy { it.id }

    fun findById(themeId: String?): SeasonalTheme? =
        if (themeId.isNullOrBlank()) null else byId[themeId]
}
