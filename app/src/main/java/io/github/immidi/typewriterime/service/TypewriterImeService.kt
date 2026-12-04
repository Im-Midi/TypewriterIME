package io.github.immidi.typewriterime.service

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.Configuration
import android.inputmethodservice.InputMethodService
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import io.github.immidi.typewriterime.R
import io.github.immidi.typewriterime.audio.KeySoundKind
import io.github.immidi.typewriterime.audio.TypewriterFeedbackManager
import io.github.immidi.typewriterime.clipboard.ClipboardRepository
import io.github.immidi.typewriterime.engine.Candidate
import io.github.immidi.typewriterime.engine.InputActionResult
import io.github.immidi.typewriterime.engine.InputController
import io.github.immidi.typewriterime.engine.InputMode
import io.github.immidi.typewriterime.engine.KeyboardPage
import io.github.immidi.typewriterime.engine.LexiconRepository
import io.github.immidi.typewriterime.engine.UserHistoryStore
import io.github.immidi.typewriterime.ghost.GhostTyperController
import io.github.immidi.typewriterime.model.KeyAction
import io.github.immidi.typewriterime.model.KeySpec
import io.github.immidi.typewriterime.prefs.FeedbackProfile
import io.github.immidi.typewriterime.prefs.ImePreferences
import io.github.immidi.typewriterime.prefs.OneHandedMode
import io.github.immidi.typewriterime.prefs.ThemeMode
import io.github.immidi.typewriterime.theme.TypewriterTheme
import io.github.immidi.typewriterime.ui.CandidateStripView
import io.github.immidi.typewriterime.ui.EfficiencyDrawerView
import io.github.immidi.typewriterime.ui.ImeRootContainer
import io.github.immidi.typewriterime.ui.OverlayPanelMode
import io.github.immidi.typewriterime.ui.TypewriterKeyboardView
import io.github.immidi.typewriterime.ui.settings.MainActivity
import java.util.concurrent.Executors

/**
 * Production Android InputMethodService powering TypewriterIME.
 * 100% offline: loads bundled MIT lexicons asynchronously and never touches the network.
 */
class TypewriterImeService : InputMethodService() {

    private lateinit var prefs: ImePreferences
    private lateinit var feedback: TypewriterFeedbackManager
    private lateinit var clipboardRepo: ClipboardRepository
    private lateinit var controller: InputController
    private lateinit var ghostTyper: GhostTyperController

    private var rootContainer: ImeRootContainer? = null
    private var selectedT9Syllable: String? = null
    private var currentCandidates: List<Candidate> = emptyList()
    private var currentComposingDisplay: String = ""
    private var currentT9Filters: List<String> = emptyList()
    private val bgExecutor = Executors.newSingleThreadExecutor()

    private var systemClipboard: ClipboardManager? = null
    private val clipboardListener = ClipboardManager.OnPrimaryClipChangedListener {
        val clip = systemClipboard?.primaryClip
        val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
        if (!text.isNullOrBlank()) {
            clipboardRepo.pushClip(text)
            if (rootContainer?.currentOverlayMode() == OverlayPanelMode.CLIPBOARD) {
                refreshOverlay()
            }
        }
    }

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        syncUi()
    }

    override fun onCreate() {
        super.onCreate()
        prefs = ImePreferences(this)
        feedback = TypewriterFeedbackManager(this, prefs)
        clipboardRepo = ClipboardRepository(this)
        val userHistory = UserHistoryStore(getSharedPreferences("typewriter_user_history", MODE_PRIVATE))
        val lexicon = LexiconRepository.shared()
        controller = InputController(lexicon, userHistory)
        controller.setMode(prefs.defaultInputMode)

        bgExecutor.execute {
            lexicon.loadFromAssets(assets)
            rootContainer?.post { syncUi() }
        }

        prefs.registerListener(prefListener)
        systemClipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        runCatching { systemClipboard?.addPrimaryClipChangedListener(clipboardListener) }

        ghostTyper = GhostTyperController(this, object : GhostTyperController.Callback {
            override fun onGhostStateChanged(active: Boolean, languageLabel: String) {
                rootContainer?.candidateStrip?.setGhostMode(active, languageLabel)
            }

            override fun onGhostAmplitude(level: Float) {
                rootContainer?.candidateStrip?.setGhostAmplitude(level)
            }

            override fun onGhostTypeChar(ch: Char) {
                rootContainer?.keyboardView?.pulseGhostKey(ch)
                val sound = when (ch) {
                    ' ' -> KeySoundKind.SPACE
                    '\n', '\r' -> KeySoundKind.ENTER_BELL
                    '\b' -> KeySoundKind.BACKSPACE
                    else -> KeySoundKind.LETTER
                }
                feedback.trigger(sound)
                val ic = currentInputConnection ?: return
                if (ch == '\b') {
                    ic.deleteSurroundingText(1, 0)
                } else {
                    ic.commitText(ch.toString(), 1)
                }
            }
        })
    }

    override fun onCreateInputView(): View {
        val container = ImeRootContainer(this)
        rootContainer = container

        container.keyboardView.listener = object : TypewriterKeyboardView.Listener {
            override fun onKeyPressFeedback(spec: KeySpec) {
                if (ghostTyper.isActive) ghostTyper.stop()
                val kind = when (spec.action) {
                    KeyAction.SPACE -> KeySoundKind.SPACE
                    KeyAction.BACKSPACE -> KeySoundKind.BACKSPACE
                    KeyAction.SHIFT -> KeySoundKind.SHIFT
                    KeyAction.ENTER -> KeySoundKind.ENTER_BELL
                    else -> KeySoundKind.LETTER
                }
                feedback.trigger(kind)
            }

            override fun onKeyReleaseFeedback(spec: KeySpec) {
                if (spec.action == KeyAction.CHAR || spec.action == KeyAction.T9_DIGIT || spec.action == KeyAction.SPACE) {
                    feedback.trigger(KeySoundKind.KEY_RELEASE)
                }
            }

            override fun onKeyCommit(spec: KeySpec, isSwipeUp: Boolean) {
                if (isSwipeUp && spec.swipeUpText.isNotEmpty()) {
                    applyActionResult(controller.onDirectTextInput(spec.swipeUpText))
                    return
                }
                when (spec.action) {
                    KeyAction.CHAR, KeyAction.T9_DIGIT -> {
                        applyActionResult(controller.onLetterInput(spec.charValue))
                    }
                    KeyAction.DIRECT_TEXT -> {
                        val txt = if (spec.charValue != '\u0000') spec.charValue.toString() else spec.label
                        applyActionResult(controller.onDirectTextInput(txt))
                    }
                    KeyAction.SHIFT -> {
                        controller.onShiftTap()
                        syncUi()
                    }
                    KeyAction.BACKSPACE -> {
                        applyActionResult(controller.onBackspace())
                    }
                    KeyAction.CLEAR_ALL -> {
                        selectedT9Syllable = null
                        applyActionResult(controller.onClearComposingOrDeleteWord())
                    }
                    KeyAction.T9_APOSTROPHE -> {
                        applyActionResult(controller.onLetterInput('\''))
                    }
                    KeyAction.SPACE -> {
                        applyActionResult(controller.onSpacePressed())
                    }
                    KeyAction.ENTER -> {
                        applyActionResult(controller.onEnterPressed())
                    }
                    KeyAction.MODE_SYMBOLS -> {
                        controller.setPage(KeyboardPage.SYMBOLS_PRIMARY)
                        syncUi()
                    }
                    KeyAction.MODE_SYMBOLS_MORE -> {
                        controller.setPage(KeyboardPage.SYMBOLS_SECONDARY)
                        syncUi()
                    }
                    KeyAction.MODE_MAIN -> {
                        controller.setPage(KeyboardPage.MAIN)
                        syncUi()
                    }
                    KeyAction.EMOJI_PANEL -> {
                        toggleOverlay(OverlayPanelMode.EMOJI)
                    }
                }
            }

            override fun onBackspaceRepeat() {
                feedback.trigger(KeySoundKind.BACKSPACE)
                applyActionResult(controller.onBackspace())
            }

            override fun onBackspaceSwipeClear() {
                feedback.trigger(KeySoundKind.BACKSPACE)
                selectedT9Syllable = null
                applyActionResult(controller.onClearComposingOrDeleteWord())
            }

            override fun onSpaceCursorMove(deltaSteps: Int) {
                val ic = currentInputConnection ?: return
                feedback.trigger(KeySoundKind.CURSOR_TICK)
                val keyCode = if (deltaSteps > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
                val count = kotlin.math.abs(deltaSteps).coerceAtMost(8)
                repeat(count) {
                    ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
                    ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
                }
            }

            override fun onGlobeTap() {
                feedback.trigger(KeySoundKind.SHIFT)
                selectedT9Syllable = null
                applyActionResult(controller.toggleChineseEnglish())
            }

            override fun onGlobeLongPress() {
                feedback.trigger(KeySoundKind.SHIFT)
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.showInputMethodPicker()
            }

            override fun onModeBadgeTap() {
                feedback.trigger(KeySoundKind.SHIFT)
                selectedT9Syllable = null
                applyActionResult(controller.cycleChineseScheme())
                prefs.defaultInputMode = controller.mode
            }

            override fun onMicTap() {
                feedback.trigger(KeySoundKind.SHIFT)
                triggerVoiceInputOrSwitch()
            }

            override fun onT9SyllableFilterTap(syllable: String) {
                feedback.trigger(KeySoundKind.LETTER)
                if (syllable in listOf("，", "。", "？", "！")) {
                    applyActionResult(controller.onDirectTextInput(syllable))
                    return
                }
                selectedT9Syllable = if (selectedT9Syllable == syllable) null else syllable
                applyActionResult(controller.onT9SyllableFilterSelected(syllable))
            }
        }

        container.candidateStrip.listener = object : CandidateStripView.Listener {
            override fun onMenuToggleTap() {
                feedback.trigger(KeySoundKind.SHIFT)
                toggleOverlay(OverlayPanelMode.TOOLS_DRAWER)
            }

            override fun onCandidateTap(candidate: Candidate) {
                feedback.trigger(KeySoundKind.LETTER)
                selectedT9Syllable = null
                applyActionResult(controller.onCandidateSelected(candidate))
            }

            override fun onExpandCandidatesToggle() {
                feedback.trigger(KeySoundKind.SHIFT)
                toggleOverlay(OverlayPanelMode.EXPANDED_CANDIDATES)
            }

            override fun onQuickClipboardTap() {
                feedback.trigger(KeySoundKind.SHIFT)
                toggleOverlay(OverlayPanelMode.CLIPBOARD)
            }

            override fun onQuickThemeTap() {
                feedback.trigger(KeySoundKind.SHIFT)
                val order = listOf(ThemeMode.OLIVETTI_DAY, ThemeMode.REMINGTON_NOIR, ThemeMode.LEICA_NIGHT)
                val idx = order.indexOf(prefs.themeMode)
                prefs.themeMode = order[(idx + 1) % order.size]
                syncUi()
            }

            override fun onGhostToggleTap() {
                feedback.trigger(KeySoundKind.SHIFT)
                val latestClip = clipboardRepo.getAll().firstOrNull { !it.pinned }?.text
                ghostTyper.toggle(controller.mode.isChinese, latestClip)
            }
        }

        container.drawerView.listener = object : EfficiencyDrawerView.Listener {
            override fun onCloseOverlay() {
                setOverlay(OverlayPanelMode.NONE)
            }

            override fun onSelectInputMode(mode: InputMode) {
                feedback.trigger(KeySoundKind.SHIFT)
                selectedT9Syllable = null
                prefs.defaultInputMode = mode
                applyActionResult(controller.setMode(mode))
                setOverlay(OverlayPanelMode.NONE)
            }

            override fun onSelectThemeMode(theme: ThemeMode) {
                feedback.trigger(KeySoundKind.SHIFT)
                prefs.themeMode = theme
                syncUi()
                refreshOverlay()
            }

            override fun onSelectFeedbackProfile(profile: FeedbackProfile) {
                prefs.feedbackProfile = profile
                feedback.trigger(KeySoundKind.LETTER)
                refreshOverlay()
            }

            override fun onToggleNumberRow() {
                feedback.trigger(KeySoundKind.SHIFT)
                prefs.showNumberRow = !prefs.showNumberRow
                syncUi()
                refreshOverlay()
            }

            override fun onToggleSecondaryHints() {
                feedback.trigger(KeySoundKind.SHIFT)
                prefs.showSecondaryHints = !prefs.showSecondaryHints
                syncUi()
                refreshOverlay()
            }

            override fun onSelectOneHanded(mode: OneHandedMode) {
                feedback.trigger(KeySoundKind.SHIFT)
                prefs.oneHandedMode = mode
                syncUi()
                refreshOverlay()
            }

            override fun onOpenAppSettings() {
                val intent = Intent(this@TypewriterImeService, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(intent)
                setOverlay(OverlayPanelMode.NONE)
            }

            override fun onClipPaste(text: String) {
                feedback.trigger(KeySoundKind.LETTER)
                currentInputConnection?.commitText(text, 1)
                setOverlay(OverlayPanelMode.NONE)
            }

            override fun onClipTogglePin(id: Long) {
                clipboardRepo.togglePin(id)
                refreshOverlay()
            }

            override fun onClipDelete(id: Long) {
                clipboardRepo.delete(id)
                refreshOverlay()
            }

            override fun onEmojiSelected(emoji: String) {
                feedback.trigger(KeySoundKind.LETTER)
                currentInputConnection?.commitText(emoji, 1)
            }

            override fun onExpandedCandidateSelected(candidate: Candidate) {
                feedback.trigger(KeySoundKind.LETTER)
                selectedT9Syllable = null
                applyActionResult(controller.onCandidateSelected(candidate))
                setOverlay(OverlayPanelMode.NONE)
            }

            override fun onSwitchOverlay(mode: OverlayPanelMode) {
                feedback.trigger(KeySoundKind.SHIFT)
                setOverlay(mode)
            }
        }

        syncUi()
        return container
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        controller.resetComposing()
        selectedT9Syllable = null
        currentCandidates = emptyList()
        currentComposingDisplay = ""
        currentT9Filters = emptyList()
        setOverlay(OverlayPanelMode.NONE)
        syncUi()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        ghostTyper.stop()
        controller.resetComposing()
        currentCandidates = emptyList()
        currentComposingDisplay = ""
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        syncUi()
    }

    override fun onDestroy() {
        ghostTyper.release()
        prefs.unregisterListener(prefListener)
        runCatching { systemClipboard?.removePrimaryClipChangedListener(clipboardListener) }
        feedback.release()
        bgExecutor.shutdownNow()
        super.onDestroy()
    }

    private fun applyActionResult(res: InputActionResult) {
        val ic = currentInputConnection
        if (ic != null) {
            if (res.commitText != null) {
                ic.commitText(res.commitText, 1)
            }
            if (res.deleteBeforeCursor > 0) {
                ic.deleteSurroundingText(res.deleteBeforeCursor, 0)
            }
            if (res.composingText.isNotEmpty()) {
                ic.setComposingText(res.composingText, 1)
            } else if (res.commitText == null && res.deleteBeforeCursor == 0) {
                ic.finishComposingText()
            }
            if (res.sendEnterKey) {
                val action = currentInputEditorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_NONE
                val isMultiLine = (currentInputEditorInfo?.inputType?.and(android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE) ?: 0) != 0
                if (!isMultiLine && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
                    ic.performEditorAction(action)
                } else {
                    ic.commitText("\n", 1)
                }
            }
        }

        currentComposingDisplay = res.decodeResult.composingDisplay
        currentCandidates = res.decodeResult.candidates
        currentT9Filters = res.decodeResult.t9SyllableFilters
        if (rootContainer?.currentOverlayMode() == OverlayPanelMode.EXPANDED_CANDIDATES && currentCandidates.isEmpty()) {
            setOverlay(OverlayPanelMode.NONE)
        }
        syncUi()
    }

    private fun toggleOverlay(mode: OverlayPanelMode) {
        val cur = rootContainer?.currentOverlayMode() ?: OverlayPanelMode.NONE
        setOverlay(if (cur == mode) OverlayPanelMode.NONE else mode)
    }

    private fun setOverlay(mode: OverlayPanelMode) {
        val palette = TypewriterTheme.resolve(this, prefs.themeMode)
        rootContainer?.setOverlayMode(
            mode = mode,
            prefs = prefs,
            inputMode = controller.mode,
            clips = clipboardRepo.getAll(),
            candidates = currentCandidates
        )
        syncUi()
    }

    private fun refreshOverlay() {
        val mode = rootContainer?.currentOverlayMode() ?: OverlayPanelMode.NONE
        if (mode != OverlayPanelMode.NONE) {
            setOverlay(mode)
        }
    }

    private fun syncUi() {
        val palette = TypewriterTheme.resolve(this, prefs.themeMode)
        rootContainer?.updateKeyboardState(
            palette = palette,
            mode = controller.mode,
            page = controller.page,
            shift = controller.shiftState,
            prefs = prefs,
            composingDisplay = currentComposingDisplay,
            candidates = currentCandidates,
            t9Syllables = currentT9Filters,
            selectedT9Syllable = selectedT9Syllable,
            nextLetterBoosts = controller.getNextLetterBoosts()
        )
    }

    private fun triggerVoiceInputOrSwitch() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        if (imm != null) {
            // Try switching to an installed voice IME subtype first
            val voiceIme = imm.enabledInputMethodList.firstOrNull { imi ->
                (0 until imi.subtypeCount).any { imi.getSubtypeAt(it).mode == "voice" }
            }
            if (voiceIme != null) {
                val token = window?.window?.attributes?.token
                if (token != null) {
                    runCatching {
                        @Suppress("DEPRECATION")
                        imm.setInputMethod(token, voiceIme.id)
                        return
                    }
                }
            }
        }
        Toast.makeText(this, getString(R.string.voice_unavailable), Toast.LENGTH_SHORT).show()
    }
}
