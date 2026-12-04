package io.github.immidi.typewriterime.prefs

import android.content.Context
import android.content.SharedPreferences
import io.github.immidi.typewriterime.engine.InputMode

enum class ThemeMode(val label: String) {
    OLIVETTI_DAY("奥利维蒂白"),
    REMINGTON_NOIR("雷明顿黑键"),
    LEICA_NIGHT("徕卡暗夜金"),
    AUTO_SYSTEM("跟随系统")
}

enum class FeedbackProfile(val label: String) {
    IMMERSIVE("沉浸打字机"),
    OFFICE_HAPTIC("办公室纯震"),
    SILENT_NIGHT("深夜静谧")
}

enum class OneHandedMode(val label: String) {
    FULL("全宽"),
    LEFT("左手"),
    RIGHT("右手")
}

class ImePreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var themeMode: ThemeMode
        get() = runCatching { ThemeMode.valueOf(prefs.getString(KEY_THEME, ThemeMode.OLIVETTI_DAY.name)!!) }
            .getOrDefault(ThemeMode.OLIVETTI_DAY)
        set(value) = prefs.edit().putString(KEY_THEME, value.name).apply()

    var feedbackProfile: FeedbackProfile
        get() = runCatching { FeedbackProfile.valueOf(prefs.getString(KEY_FEEDBACK, FeedbackProfile.IMMERSIVE.name)!!) }
            .getOrDefault(FeedbackProfile.IMMERSIVE)
        set(value) = prefs.edit().putString(KEY_FEEDBACK, value.name).apply()

    var soundVolume: Float
        get() = prefs.getFloat(KEY_SOUND_VOL, 0.85f).coerceIn(0f, 1f)
        set(value) = prefs.edit().putFloat(KEY_SOUND_VOL, value.coerceIn(0f, 1f)).apply()

    var hapticStrength: Float
        get() = prefs.getFloat(KEY_HAPTIC_STRENGTH, 0.8f).coerceIn(0f, 1f)
        set(value) = prefs.edit().putFloat(KEY_HAPTIC_STRENGTH, value.coerceIn(0f, 1f)).apply()

    var defaultInputMode: InputMode
        get() = runCatching { InputMode.valueOf(prefs.getString(KEY_INPUT_MODE, InputMode.ZH_FULL_PINYIN.name)!!) }
            .getOrDefault(InputMode.ZH_FULL_PINYIN)
        set(value) = prefs.edit().putString(KEY_INPUT_MODE, value.name).apply()

    var keyboardHeightScale: Float
        get() = prefs.getFloat(KEY_HEIGHT_SCALE, 1.0f).coerceIn(0.85f, 1.18f)
        set(value) = prefs.edit().putFloat(KEY_HEIGHT_SCALE, value.coerceIn(0.85f, 1.18f)).apply()

    var showNumberRow: Boolean
        get() = prefs.getBoolean(KEY_NUMBER_ROW, false)
        set(value) = prefs.edit().putBoolean(KEY_NUMBER_ROW, value).apply()

    var showSecondaryHints: Boolean
        get() = prefs.getBoolean(KEY_SECONDARY_HINTS, false)
        set(value) = prefs.edit().putBoolean(KEY_SECONDARY_HINTS, value).apply()

    var oneHandedMode: OneHandedMode
        get() = runCatching { OneHandedMode.valueOf(prefs.getString(KEY_ONE_HANDED, OneHandedMode.FULL.name)!!) }
            .getOrDefault(OneHandedMode.FULL)
        set(value) = prefs.edit().putString(KEY_ONE_HANDED, value.name).apply()

    fun registerListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    companion object {
        private const val PREFS_NAME = "typewriter_ime_prefs"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_FEEDBACK = "feedback_profile"
        private const val KEY_SOUND_VOL = "sound_volume"
        private const val KEY_HAPTIC_STRENGTH = "haptic_strength"
        private const val KEY_INPUT_MODE = "default_input_mode"
        private const val KEY_HEIGHT_SCALE = "keyboard_height_scale"
        private const val KEY_NUMBER_ROW = "show_number_row"
        private const val KEY_SECONDARY_HINTS = "show_secondary_hints"
        private const val KEY_ONE_HANDED = "one_handed_mode"
    }
}
