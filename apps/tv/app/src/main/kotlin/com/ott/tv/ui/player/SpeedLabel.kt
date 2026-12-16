package com.ott.tv.ui.player

import java.math.BigDecimal

/** Matches the web player's own rate set (`PlayerControls.tsx`), so speed selection behaves
 *  the same on both platforms. */
internal val PLAYBACK_SPEEDS = listOf(
    "1x" to 1f,
    "1.25x" to 1.25f,
    "1.5x" to 1.5f,
    "1.75x" to 1.75f,
    "2x" to 2f,
)

/**
 * The text the speed button shows: the menu's own label for a listed speed, otherwise the number
 * with trailing zeros dropped. Goes through BigDecimal rather than String.format so a
 * comma-decimal locale can never turn 1.25 into "1,25x".
 */
internal fun speedLabel(speed: Float): String =
    PLAYBACK_SPEEDS.firstOrNull { it.second == speed }?.first
        ?: (BigDecimal(speed.toString()).stripTrailingZeros().toPlainString() + "x")
