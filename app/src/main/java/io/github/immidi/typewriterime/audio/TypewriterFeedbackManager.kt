package io.github.immidi.typewriterime.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import io.github.immidi.typewriterime.R
import io.github.immidi.typewriterime.prefs.FeedbackProfile
import io.github.immidi.typewriterime.prefs.ImePreferences
import kotlin.random.Random

enum class KeySoundKind {
    LETTER, SPACE, BACKSPACE, SHIFT, ENTER_BELL, CURSOR_TICK, KEY_RELEASE
}

/**
 * Low-latency mechanical SoundPool + X-axis Linear Motor Haptics engine.
 * Rotates 5 randomized key-strike samples with subtle pitch jitter to avoid robotic repetition,
 * and plays the signature Olivetti brass carriage-return bell ("Ding!") on Enter.
 */
class TypewriterFeedbackManager(
    context: Context,
    private val prefs: ImePreferences
) {
    private val appContext = context.applicationContext
    private val soundPool: SoundPool
    private val strikeIds = IntArray(5)
    private var spaceId = 0
    private var backspaceId = 0
    private var shiftId = 0
    private var releaseId = 0
    private var bellId = 0
    private var lastStrikeIdx = -1
    private var released = false

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        vm?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    init {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        soundPool = SoundPool.Builder()
            .setMaxStreams(8)
            .setAudioAttributes(attrs)
            .build()

        strikeIds[0] = soundPool.load(appContext, R.raw.key_strike_1, 1)
        strikeIds[1] = soundPool.load(appContext, R.raw.key_strike_2, 1)
        strikeIds[2] = soundPool.load(appContext, R.raw.key_strike_3, 1)
        strikeIds[3] = soundPool.load(appContext, R.raw.key_strike_4, 1)
        strikeIds[4] = soundPool.load(appContext, R.raw.key_strike_5, 1)
        spaceId = soundPool.load(appContext, R.raw.key_space, 1)
        backspaceId = soundPool.load(appContext, R.raw.key_backspace, 1)
        shiftId = soundPool.load(appContext, R.raw.key_shift, 1)
        releaseId = soundPool.load(appContext, R.raw.key_release, 1)
        bellId = soundPool.load(appContext, R.raw.carriage_bell_return, 1)
    }

    fun trigger(kind: KeySoundKind) {
        if (released) return
        val profile = prefs.feedbackProfile
        if (profile == FeedbackProfile.SILENT_NIGHT) return

        if (profile == FeedbackProfile.IMMERSIVE) {
            playSound(kind)
        }
        if (kind != KeySoundKind.KEY_RELEASE) {
            playHaptic(kind)
        }
    }

    private fun playSound(kind: KeySoundKind) {
        val vol = prefs.soundVolume
        if (vol <= 0.01f) return
        when (kind) {
            KeySoundKind.LETTER -> {
                var idx = Random.nextInt(strikeIds.size)
                if (idx == lastStrikeIdx) idx = (idx + 1) % strikeIds.size
                lastStrikeIdx = idx
                val rate = 0.97f + Random.nextFloat() * 0.06f
                soundPool.play(strikeIds[idx], vol, vol, 1, 0, rate)
            }
            KeySoundKind.SPACE -> {
                soundPool.play(spaceId, vol, vol, 1, 0, 1.0f)
            }
            KeySoundKind.BACKSPACE -> {
                soundPool.play(backspaceId, vol * 0.95f, vol * 0.95f, 1, 0, 1.0f)
            }
            KeySoundKind.SHIFT -> {
                soundPool.play(shiftId, vol * 0.85f, vol * 0.85f, 1, 0, 1.0f)
            }
            KeySoundKind.ENTER_BELL -> {
                soundPool.play(bellId, vol, vol, 2, 0, 1.0f)
            }
            KeySoundKind.CURSOR_TICK -> {
                soundPool.play(backspaceId, vol * 0.32f, vol * 0.32f, 0, 0, 1.38f)
            }
            KeySoundKind.KEY_RELEASE -> {
                val rate = 0.96f + Random.nextFloat() * 0.08f
                soundPool.play(releaseId, vol * 0.34f, vol * 0.34f, 0, 0, rate)
            }
        }
    }

    private fun playHaptic(kind: KeySoundKind) {
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        val strength = prefs.hapticStrength
        if (strength <= 0.02f) return

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val primitive = when (kind) {
                    KeySoundKind.LETTER -> VibrationEffect.Composition.PRIMITIVE_CLICK
                    KeySoundKind.SPACE -> VibrationEffect.Composition.PRIMITIVE_LOW_TICK
                    KeySoundKind.BACKSPACE -> VibrationEffect.Composition.PRIMITIVE_CLICK
                    KeySoundKind.SHIFT -> VibrationEffect.Composition.PRIMITIVE_CLICK
                    KeySoundKind.ENTER_BELL -> VibrationEffect.Composition.PRIMITIVE_THUD
                    KeySoundKind.CURSOR_TICK, KeySoundKind.KEY_RELEASE -> VibrationEffect.Composition.PRIMITIVE_TICK
                }
                val scale = when (kind) {
                    KeySoundKind.CURSOR_TICK -> (strength * 0.45f).coerceIn(0.15f, 0.6f)
                    KeySoundKind.ENTER_BELL -> (strength * 1.0f).coerceIn(0.3f, 1.0f)
                    else -> (strength * 0.8f).coerceIn(0.2f, 1.0f)
                }
                val supported = vib.arePrimitivesSupported(primitive).firstOrNull() == true
                if (supported) {
                    val comp = VibrationEffect.startComposition().addPrimitive(primitive, scale).compose()
                    vib.vibrate(comp)
                    return
                }
            }
            val ms = when (kind) {
                KeySoundKind.CURSOR_TICK, KeySoundKind.KEY_RELEASE -> 4L
                KeySoundKind.LETTER -> 7L
                KeySoundKind.BACKSPACE -> 8L
                KeySoundKind.SPACE -> 10L
                KeySoundKind.SHIFT -> 9L
                KeySoundKind.ENTER_BELL -> 15L
            }
            val amp = (strength * 210).toInt().coerceIn(30, 255)
            vib.vibrate(VibrationEffect.createOneShot(ms, amp))
        } catch (_: Throwable) {
            // Safely ignore on emulators or restricted OEM haptic HALs
        }
    }

    fun release() {
        released = true
        soundPool.release()
    }
}
