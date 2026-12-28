package com.example.notifications

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Locale

@Serializable
private data class LocalizedTextDto(
    val en: String = "",
    val kn: String = "",
    val hi: String = ""
) {
    fun pick(languageCode: String): String = when (languageCode.lowercase(Locale.ROOT)) {
        "kn" -> kn.ifBlank { en }
        "hi" -> hi.ifBlank { en }
        else -> en
    }
}

@Serializable
private data class WhatsNewItemDto(
    val icon: String = "sparkle",
    val text: LocalizedTextDto = LocalizedTextDto(),
    val deepLink: String = ""
)

@Serializable
private data class WhatsNewReleaseDto(
    val versionCode: Int = 0,
    val versionName: String = "",
    val title: LocalizedTextDto = LocalizedTextDto(),
    val items: List<WhatsNewItemDto> = emptyList()
)

@Serializable
private data class WhatsNewAssetDto(
    val releases: List<WhatsNewReleaseDto> = emptyList()
)

@Serializable
private data class FeatureTipDto(
    val id: String = "",
    val text: LocalizedTextDto = LocalizedTextDto(),
    val deepLink: String = "home",
    val featureKey: String = ""
)

@Serializable
private data class FeatureTipsAssetDto(
    val tips: List<FeatureTipDto> = emptyList()
)

data class WhatsNewSheetItem(
    val iconKey: String,
    val text: String,
    val deepLink: NotificationDeepLink?
)

data class WhatsNewSheetContent(
    val versionCode: Int,
    val versionName: String,
    val title: String,
    val items: List<WhatsNewSheetItem>
)

object NotificationContentCatalog {

    private val json = Json { ignoreUnknownKeys = true }

    fun resolveDeviceLanguageCode(context: Context): String {
        val locales = context.resources.configuration.locales
        val primary = if (locales.isEmpty) Locale.getDefault() else locales[0]
        return primary.language.lowercase(Locale.ROOT)
    }

    fun loadWhatsNewForVersion(
        context: Context,
        versionCode: Int,
        versionName: String,
        fallbackReleaseNotes: String = ""
    ): WhatsNewSheetContent {
        val lang = resolveDeviceLanguageCode(context)
        val cleanName = versionName.trim().removePrefix("v").removePrefix("V")
        val asset = runCatching {
            val raw = context.assets.open("whats_new.json").bufferedReader().use { it.readText() }
            json.decodeFromString<WhatsNewAssetDto>(raw)
        }.getOrNull()

        val matched = asset?.releases?.firstOrNull {
            it.versionCode == versionCode && versionCode > 0
        } ?: asset?.releases?.firstOrNull {
            it.versionName.trim().removePrefix("v").removePrefix("V").equals(cleanName, ignoreCase = true)
        }

        if (matched != null && matched.items.isNotEmpty()) {
            return WhatsNewSheetContent(
                versionCode = matched.versionCode.takeIf { it > 0 } ?: versionCode,
                versionName = matched.versionName.ifBlank { cleanName },
                title = matched.title.pick(lang).ifBlank { "What's new in v$cleanName" },
                items = matched.items.take(6).map { dto ->
                    WhatsNewSheetItem(
                        iconKey = dto.icon,
                        text = dto.text.pick(lang),
                        deepLink = NotificationDeepLink.fromSafeId(dto.deepLink)
                    )
                }.filter { it.text.isNotBlank() }
            )
        }

        val fallbackBullets = NotificationPolicy.parseReleaseBullets(fallbackReleaseNotes, maxBullets = 6)
        val items = if (fallbackBullets.isNotEmpty()) {
            fallbackBullets.map { text ->
                WhatsNewSheetItem(iconKeyForHighlight(text), text, null)
            }
        } else {
            val builtIn = com.example.service.ReleaseChangelogCatalog
                .builtInEntries(cleanName)
                .firstOrNull {
                    it.versionName.equals(cleanName, ignoreCase = true)
                }?.highlights.orEmpty()
            if (builtIn.isNotEmpty() && !cleanName.equals("1.18.2", ignoreCase = true)) {
                builtIn.take(6).map { text ->
                    WhatsNewSheetItem(iconKeyForHighlight(text), text, null)
                }
            } else {
                listOf(
                    WhatsNewSheetItem(
                        iconKey = "fix",
                        text = "Bug fixes, stability improvements, and smoother offline document handling.",
                        deepLink = NotificationDeepLink.HOME
                    )
                )
            }
        }
        return WhatsNewSheetContent(
            versionCode = versionCode,
            versionName = cleanName,
            title = "New features, improvements & fixes",
            items = items
        )
    }

    private fun iconKeyForHighlight(text: String): String {
        val lower = text.lowercase(Locale.ROOT)
        return when {
            lower.contains("micro notes") || lower.contains("micronotes") || lower.contains("print") || lower.contains("booklet") || lower.contains("duplex") -> "print"
            lower.contains("coffee") || lower.contains("upi") -> "upi"
            lower.startsWith("fixed:") || lower.contains("bug fix") -> "fix"
            lower.startsWith("removed:") -> "remove"
            lower.startsWith("improved:") -> "improve"
            lower.contains("password") || lower.contains("protect") || lower.contains("unlock") -> "unlock"
            lower.contains("scan") -> "scanner"
            else -> "sparkle"
        }
    }

    fun loadFeatureTips(context: Context): List<FeatureTipRecord> {
        val asset = runCatching {
            val raw = context.assets.open("feature_tips.json").bufferedReader().use { it.readText() }
            json.decodeFromString<FeatureTipsAssetDto>(raw)
        }.getOrNull() ?: return emptyList()

        return asset.tips.mapNotNull { dto ->
            if (dto.id.isBlank() || dto.text.en.isBlank()) return@mapNotNull null
            val link = NotificationDeepLink.fromSafeId(dto.deepLink) ?: NotificationDeepLink.HOME
            FeatureTipRecord(
                id = dto.id,
                textEn = dto.text.en,
                textKn = dto.text.kn,
                textHi = dto.text.hi,
                deepLink = link,
                featureKey = dto.featureKey
            )
        }
    }
}
