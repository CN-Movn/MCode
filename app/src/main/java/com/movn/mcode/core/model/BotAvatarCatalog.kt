package com.movn.mcode.core.model

import kotlin.math.pow
import kotlin.random.Random

/** Mascot artwork shipped with MCode (adapted from Orca's bot mascots). */
val BotMascotIds: List<String> =
    listOf(
        "A1",
        "B1",
        "D1",
        "E1",
        "F1",
        "G1",
        "H1",
        "H2",
        "I1",
        "J1",
        "K2",
        "L2",
        "M1",
        "N1",
        "O1",
        "P3",
        "Q1",
        "R3",
        "S2",
        "T1",
    )

/** Mascots a new picture may be picked from; S2 is retired from the picker but still renders. */
val PickableBotMascotIds: List<String> = BotMascotIds.filterNot { it == "S2" }

const val DEFAULT_BOT_MASCOT_ID: String = "A1"
const val DEFAULT_BOT_AVATAR_COLOR: String = "#b3dbf4"

data class BotAvatarColorOption(
    val hex: String,
    val label: String,
)

/** Tile colors, in Orca's picker order with the mascots' own sky blue first. */
val BotAvatarColorOptions: List<BotAvatarColorOption> =
    listOf(
        BotAvatarColorOption("#b3dbf4", "天空蓝"),
        BotAvatarColorOption("#ffffff", "白色"),
        BotAvatarColorOption("#c9b8e8", "薰衣草"),
        BotAvatarColorOption("#f4c4cf", "粉色"),
        BotAvatarColorOption("#f8cfa8", "蜜桃"),
        BotAvatarColorOption("#f6e3a1", "奶油黄"),
        BotAvatarColorOption("#c5dfb5", "鼠尾草绿"),
        BotAvatarColorOption("#b5e3d8", "薄荷"),
        BotAvatarColorOption("#8fa3b8", "石板灰"),
        BotAvatarColorOption("#3a3f4b", "石墨"),
        BotAvatarColorOption("#1f2126", "墨黑"),
    )

val BotAvatarColors: List<String> = BotAvatarColorOptions.map { it.hex }

data class BotAvatarOutfitOption(
    val id: String,
    val label: String,
)

/** Outfits drawn over a mascot, in Orca's picker order. */
val BotAvatarOutfits: List<BotAvatarOutfitOption> =
    listOf(
        BotAvatarOutfitOption("tie", "领带"),
        BotAvatarOutfitOption("detective", "侦探"),
        BotAvatarOutfitOption("hard-hat", "安全帽"),
        BotAvatarOutfitOption("reviewer", "审稿"),
        BotAvatarOutfitOption("night-shift", "夜班"),
        BotAvatarOutfitOption("artist", "画家"),
        BotAvatarOutfitOption("scientist", "科学家"),
        BotAvatarOutfitOption("party", "派对"),
        BotAvatarOutfitOption("security", "保安"),
    )

private val LegacyMascotIds: Map<String, String> =
    mapOf(
        "code" to "A1",
        "shield" to "R3",
        "review" to "R3",
        "book" to "E1",
        "research" to "E1",
        "layers" to "M1",
        "ops" to "M1",
        "terminal" to "P3",
        "search" to "Q1",
        "edit" to "J1",
    )

private val LegacyAvatarColors: Map<String, String> =
    mapOf(
        "blue" to "#b3dbf4",
        "green" to "#c5dfb5",
        "amber" to "#f6e3a1",
        "purple" to "#c9b8e8",
        "teal" to "#b5e3d8",
        "orange" to "#f8cfa8",
    )

private val BotAvatarHexColorRegex = Regex("^#[0-9a-fA-F]{6}$")
private val BotOutfitIdRegex = Regex("^[a-z0-9-]{1,40}$")

/** Maps stored/legacy avatar icon ids onto shipped mascot ids. */
fun canonicalBotMascotId(key: String): String {
    val trimmed = key.trim()
    BotMascotIds.firstOrNull { it.equals(trimmed, ignoreCase = true) }?.let { return it }
    return LegacyMascotIds[trimmed.lowercase()] ?: DEFAULT_BOT_MASCOT_ID
}

/** Maps stored/legacy avatar color ids or hex colors onto a lowercase `#rrggbb` value. */
fun canonicalBotAvatarColor(key: String): String {
    val trimmed = key.trim()
    if (BotAvatarHexColorRegex.matches(trimmed)) return trimmed.lowercase()
    return LegacyAvatarColors[trimmed.lowercase()] ?: DEFAULT_BOT_AVATAR_COLOR
}

/** Keeps a stored outfit id in the wire format (so a newer version's outfit survives a save). */
fun normalizeBotOutfitId(id: String?): String? =
    id?.trim()?.takeIf { it.isNotEmpty() && BotOutfitIdRegex.matches(it) }

/** Returns the outfit artwork this version can draw, or null for none/unknown outfits. */
fun wornBotOutfitId(id: String?): String? =
    BotAvatarOutfits.firstOrNull { outfit -> outfit.id == id }?.id

/** Dark enough that a dark mascot sinks into it, so the mascot is drawn with a light rim. */
fun isDarkBotAvatarColor(color: String): Boolean {
    val normalized = canonicalBotAvatarColor(color)
    fun channel(hex: String): Double {
        val c = hex.toInt(16) / 255.0
        return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }
    val r = channel(normalized.substring(1, 3))
    val g = channel(normalized.substring(3, 5))
    val b = channel(normalized.substring(5, 7))
    return 0.2126 * r + 0.7152 * g + 0.0722 * b < 0.18
}

/** Picks a valid mascot/color pair, skipping the current pair when possible so random always changes. */
fun randomBotAvatar(
    currentMascotId: String,
    currentColorId: String,
    random: Random = Random.Default,
): Pair<String, String> {
    val currentMascot = canonicalBotMascotId(currentMascotId)
    val currentColor = canonicalBotAvatarColor(currentColorId)
    val all =
        PickableBotMascotIds.flatMap { mascot ->
            BotAvatarColors.map { color -> mascot to color }
        }
    val alternatives = all.filterNot { (mascot, color) -> mascot == currentMascot && color == currentColor }
    return alternatives.ifEmpty { all }.random(random)
}

fun BotAvatar.normalized(): BotAvatar =
    BotAvatar(
        iconId = canonicalBotMascotId(iconId),
        colorId = canonicalBotAvatarColor(colorId),
        customImageRelativePath = customImageRelativePath,
        outfitId = normalizeBotOutfitId(outfitId),
    )

fun BotAvatar.resolvedMascotId(): String = canonicalBotMascotId(iconId)

fun BotAvatar.resolvedColorHex(): String = canonicalBotAvatarColor(colorId)

fun BotAvatar.resolvedOutfitId(): String? = wornBotOutfitId(outfitId)
