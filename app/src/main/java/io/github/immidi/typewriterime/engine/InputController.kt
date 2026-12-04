package io.github.immidi.typewriterime.engine

enum class InputMode(val badgeLabel: String, val isChinese: Boolean, val isT9: Boolean = false) {
    ZH_FULL_PINYIN("中文 · 全拼", isChinese = true),
    ZH_SHUANGPIN_XIAOHE("小鹤双拼", isChinese = true),
    ZH_SHUANGPIN_ZIRANMA("自然码", isChinese = true),
    ZH_SHUANGPIN_MS("微软双拼", isChinese = true),
    ZH_T9("中文 · 九宫格", isChinese = true, isT9 = true),
    EN_QWERTY("ENGLISH", isChinese = false)
}

enum class ShiftState { OFF, ONCE, LOCKED }

enum class KeyboardPage { MAIN, SYMBOLS_PRIMARY, SYMBOLS_SECONDARY }

data class InputActionResult(
    val commitText: String? = null,
    val deleteBeforeCursor: Int = 0,
    val composingText: String = "",
    val decodeResult: DecodeResult = DecodeResult("", emptyList()),
    val sendEnterKey: Boolean = false
)

/**
 * Pure Kotlin IME state machine handling composing buffers, Chinese/English/T9/Shuangpin decoding,
 * partial phrase selection, Shift/Caps Lock, and punctuation normalization.
 */
class InputController(
    private val lexicon: LexiconRepository,
    private val userHistory: UserHistoryStore = UserHistoryStore()
) {
    private val zhDecoder = ChineseDecoder(lexicon, userHistory)
    private val t9Decoder = T9Decoder(lexicon, userHistory)
    private val enPredictor = EnglishPredictor(lexicon, userHistory)

    var mode: InputMode = InputMode.ZH_FULL_PINYIN
        private set
    var lastChineseMode: InputMode = InputMode.ZH_FULL_PINYIN
        private set
    var shiftState: ShiftState = ShiftState.OFF
        private set
    var page: KeyboardPage = KeyboardPage.MAIN
        private set

    private val rawBuffer = StringBuilder()
    private var lockedT9Syllable: String? = null
    private var lastShiftTapTimeMs: Long = 0L

    val rawComposing: String get() = rawBuffer.toString()

    fun setMode(newMode: InputMode): InputActionResult {
        val flushed = commitRawBufferIfAny()
        mode = newMode
        if (newMode.isChinese) lastChineseMode = newMode
        page = KeyboardPage.MAIN
        lockedT9Syllable = null
        return flushed
    }

    fun toggleChineseEnglish(): InputActionResult {
        return if (mode.isChinese) {
            setMode(InputMode.EN_QWERTY)
        } else {
            setMode(lastChineseMode)
        }
    }

    fun cycleChineseScheme(): InputActionResult {
        val order = listOf(
            InputMode.ZH_FULL_PINYIN,
            InputMode.ZH_SHUANGPIN_XIAOHE,
            InputMode.ZH_SHUANGPIN_ZIRANMA,
            InputMode.ZH_T9,
            InputMode.EN_QWERTY
        )
        val next = order[(order.indexOf(mode) + 1) % order.size]
        return setMode(next)
    }

    fun setPage(newPage: KeyboardPage) {
        page = newPage
    }

    fun onShiftTap(nowMs: Long = System.currentTimeMillis()) {
        shiftState = when (shiftState) {
            ShiftState.OFF -> ShiftState.ONCE
            ShiftState.ONCE -> {
                if (nowMs - lastShiftTapTimeMs <= 420L) ShiftState.LOCKED else ShiftState.OFF
            }
            ShiftState.LOCKED -> ShiftState.OFF
        }
        lastShiftTapTimeMs = nowMs
    }

    fun onLetterInput(char: Char): InputActionResult {
        if (page != KeyboardPage.MAIN) {
            val outChar = if (shiftState != ShiftState.OFF) char.uppercaseChar() else char
            if (shiftState == ShiftState.ONCE) shiftState = ShiftState.OFF
            return InputActionResult(commitText = outChar.toString())
        }

        if (mode == InputMode.ZH_T9 && char in '2'..'9') {
            rawBuffer.append(char)
            return buildStateResult()
        }

        if (mode.isChinese) {
            val lower = char.lowercaseChar()
            if (lower in 'a'..'z' || (lower == '\'' && rawBuffer.isNotEmpty())) {
                if (shiftState != ShiftState.OFF && rawBuffer.isEmpty()) {
                    // Uppercase single English letter while in Chinese mode
                    val c = char.uppercaseChar().toString()
                    if (shiftState == ShiftState.ONCE) shiftState = ShiftState.OFF
                    return InputActionResult(commitText = c)
                }
                rawBuffer.append(lower)
                return buildStateResult()
            }
            return InputActionResult(commitText = char.toString())
        } else {
            // English mode
            val c = if (shiftState != ShiftState.OFF) char.uppercaseChar() else char.lowercaseChar()
            if (shiftState == ShiftState.ONCE) shiftState = ShiftState.OFF
            if (c.isLetter() || (c == '\'' && rawBuffer.isNotEmpty())) {
                rawBuffer.append(c)
                return buildStateResult()
            }
            val flushed = commitRawBufferIfAny()
            return flushed.copy(commitText = (flushed.commitText ?: "") + c)
        }
    }

    fun onDirectTextInput(text: String): InputActionResult {
        val mapped = if (mode.isChinese) mapChinesePunctuation(text) else text
        val flushed = commitPrimaryIfComposing()
        return InputActionResult(
            commitText = (flushed.commitText ?: "") + mapped,
            composingText = "",
            decodeResult = DecodeResult("", emptyList())
        )
    }

    fun onT9SyllableFilterSelected(syllable: String): InputActionResult {
        lockedT9Syllable = if (lockedT9Syllable == syllable) null else syllable
        return buildStateResult()
    }

    fun onCandidateSelected(candidate: Candidate): InputActionResult {
        userHistory.recordSelection(candidate.text)
        val consume = candidate.consumedChars.coerceIn(0, rawBuffer.length)
        if (consume >= rawBuffer.length || consume == 0) {
            rawBuffer.clear()
            lockedT9Syllable = null
        } else {
            rawBuffer.delete(0, consume)
            lockedT9Syllable = null
        }

        // Smart trailing space in English mode after tapping a predictive word
        val commit = if (!mode.isChinese && !candidate.isRaw) {
            candidate.text + " "
        } else {
            candidate.text
        }
        val next = buildStateResult()
        return next.copy(commitText = commit)
    }

    fun onSpacePressed(): InputActionResult {
        if (rawBuffer.isNotEmpty()) {
            val decode = decodeCurrent()
            val primary = if (mode.isChinese) {
                decode.candidates.firstOrNull()
            } else {
                // In English mode, space commits raw word + space (or primary exact)
                Candidate(rawBuffer.toString(), rawBuffer.toString(), rawBuffer.length, isRaw = true, isEnglish = true)
            }
            if (primary != null) {
                val res = onCandidateSelected(primary)
                val finalCommit = if (!mode.isChinese && res.commitText?.endsWith(" ") != true) {
                    (res.commitText ?: "") + " "
                } else {
                    res.commitText
                }
                return res.copy(commitText = finalCommit)
            }
        }
        return InputActionResult(commitText = " ")
    }

    fun onBackspace(): InputActionResult {
        if (rawBuffer.isNotEmpty()) {
            rawBuffer.deleteCharAt(rawBuffer.length - 1)
            lockedT9Syllable = null
            return buildStateResult()
        }
        return InputActionResult(deleteBeforeCursor = 1)
    }

    fun onClearComposingOrDeleteWord(): InputActionResult {
        if (rawBuffer.isNotEmpty()) {
            rawBuffer.clear()
            lockedT9Syllable = null
            return buildStateResult()
        }
        return InputActionResult(deleteBeforeCursor = 4)
    }

    fun onEnterPressed(): InputActionResult {
        if (rawBuffer.isNotEmpty()) {
            val raw = rawBuffer.toString()
            rawBuffer.clear()
            lockedT9Syllable = null
            return InputActionResult(
                commitText = raw,
                composingText = "",
                decodeResult = DecodeResult("", emptyList()),
                sendEnterKey = false
            )
        }
        return InputActionResult(sendEnterKey = true)
    }

    fun resetComposing() {
        rawBuffer.clear()
        lockedT9Syllable = null
        if (shiftState == ShiftState.ONCE) shiftState = ShiftState.OFF
    }

    fun getNextLetterBoosts(): Map<Char, Float> {
        if (rawBuffer.isEmpty()) return emptyMap()
        return if (mode.isChinese && !mode.isT9) {
            zhDecoder.nextLetterBoosts(rawBuffer.toString())
        } else if (!mode.isChinese) {
            enPredictor.nextLetterBoosts(rawBuffer.toString())
        } else {
            emptyMap()
        }
    }

    fun currentDecodeResult(): DecodeResult = decodeCurrent()

    private fun decodeCurrent(): DecodeResult {
        val raw = rawBuffer.toString()
        if (raw.isEmpty()) return DecodeResult("", emptyList())
        return when (mode) {
            InputMode.ZH_FULL_PINYIN -> zhDecoder.decode(raw, null)
            InputMode.ZH_SHUANGPIN_XIAOHE -> zhDecoder.decode(raw, ShuangpinScheme.XIAOHE)
            InputMode.ZH_SHUANGPIN_ZIRANMA -> zhDecoder.decode(raw, ShuangpinScheme.ZIRANMA)
            InputMode.ZH_SHUANGPIN_MS -> zhDecoder.decode(raw, ShuangpinScheme.MICROSOFT)
            InputMode.ZH_T9 -> t9Decoder.decode(raw, lockedT9Syllable)
            InputMode.EN_QWERTY -> enPredictor.predict(raw)
        }
    }

    private fun buildStateResult(): InputActionResult {
        val res = decodeCurrent()
        return InputActionResult(
            composingText = res.composingDisplay,
            decodeResult = res
        )
    }

    private fun commitRawBufferIfAny(): InputActionResult {
        if (rawBuffer.isEmpty()) return InputActionResult()
        val raw = rawBuffer.toString()
        rawBuffer.clear()
        lockedT9Syllable = null
        return InputActionResult(commitText = raw)
    }

    private fun commitPrimaryIfComposing(): InputActionResult {
        if (rawBuffer.isEmpty()) return InputActionResult()
        val top = decodeCurrent().candidates.firstOrNull()
        rawBuffer.clear()
        lockedT9Syllable = null
        return InputActionResult(commitText = top?.text ?: "")
    }

    private fun mapChinesePunctuation(sym: String): String = when (sym) {
        "," -> "，"
        "." -> "。"
        "?" -> "？"
        "!" -> "！"
        ":" -> "："
        ";" -> "；"
        "(" -> "（"
        ")" -> "）"
        else -> sym
    }
}
