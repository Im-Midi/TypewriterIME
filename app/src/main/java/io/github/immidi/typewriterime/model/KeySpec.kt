package io.github.immidi.typewriterime.model

import android.graphics.RectF

enum class KeyShape {
    CIRCLE,         // Classic circular porcelain + silver bezel keycap (Q..P, A..L, Z..M, 😊)
    STADIUM_PILL,   // Rounded stadium pill (⇧, ⌫, 123, Spacebar, ⏎)
    ROUNDED_SQUARE  // Vintage Braun cash-register rounded-square wide keycap (Retro 9-Key T9)
}

enum class KeyAction {
    CHAR,
    T9_DIGIT,
    SHIFT,
    BACKSPACE,
    SPACE,
    ENTER,
    MODE_SYMBOLS,
    MODE_SYMBOLS_MORE,
    MODE_MAIN,
    EMOJI_PANEL,
    DIRECT_TEXT,
    CLEAR_ALL,
    T9_APOSTROPHE
}

data class KeySpec(
    val id: String,
    val label: String,
    val subLabel: String = "",
    val swipeUpText: String = "",
    val action: KeyAction = KeyAction.CHAR,
    val charValue: Char = '\u0000',
    val shape: KeyShape = KeyShape.CIRCLE,
    val weight: Float = 1.0f,
    val isAccentRed: Boolean = false,
    val rodColumnHint: Float = -1f // normalized 0..1 position to link vertical steel typebars
)

/**
 * Runtime laid-out key combining exact visual bounds (circular/pill) and contiguous rectangular touch hitbox.
 */
data class LaidOutKey(
    val spec: KeySpec,
    val rowIndex: Int,
    val visualRect: RectF,
    val hitRect: RectF,
    val linkedRods: IntArray,
    var pressProgress: Float = 0f,     // 0f = resting, 1f = fully depressed (like 'N' key in reference)
    var swipeLiftProgress: Float = 0f  // subtle upward tilt on swipe-up secondary input
)
