package io.github.immidi.typewriterime.ui.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import io.github.immidi.typewriterime.ghost.GhostTyperController
import java.io.File
import java.io.FileOutputStream
import io.github.immidi.typewriterime.audio.KeySoundKind
import io.github.immidi.typewriterime.audio.TypewriterFeedbackManager
import io.github.immidi.typewriterime.clipboard.ClipboardRepository
import io.github.immidi.typewriterime.engine.Candidate
import io.github.immidi.typewriterime.engine.InputController
import io.github.immidi.typewriterime.engine.InputMode
import io.github.immidi.typewriterime.engine.KeyboardPage
import io.github.immidi.typewriterime.engine.LexiconRepository
import io.github.immidi.typewriterime.engine.UserHistoryStore
import io.github.immidi.typewriterime.model.KeyAction
import io.github.immidi.typewriterime.model.KeySpec
import io.github.immidi.typewriterime.prefs.FeedbackProfile
import io.github.immidi.typewriterime.prefs.ImePreferences
import io.github.immidi.typewriterime.prefs.ThemeMode
import io.github.immidi.typewriterime.theme.TypewriterPalette
import io.github.immidi.typewriterime.theme.TypewriterTheme
import io.github.immidi.typewriterime.ui.CandidateStripView
import io.github.immidi.typewriterime.ui.ImeRootContainer
import io.github.immidi.typewriterime.ui.TypewriterKeyboardView

/**
 * Vintage Braun/Olivetti Companion Dashboard & Live Typewriter Playground.
 * Also supports `--es showcase <olivetti_day|chinese_pinyin|leica_night|retro_t9>` intent extras
 * for deterministic full-bleed emulator visual verification & README screenshot capture.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var prefs: ImePreferences
    private lateinit var feedback: TypewriterFeedbackManager
    private lateinit var statusEnableText: TextView
    private lateinit var statusSelectText: TextView
    private lateinit var statusMicText: TextView
    private var playgroundGhost: GhostTyperController? = null

    private val micPermLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (::statusMicText.isInitialized) refreshImeStatus()
    }

    private val density get() = resources.displayMetrics.density
    private fun dp(v: Float): Int = (v * density).toInt()
    private fun dpF(v: Float): Float = v * density

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = ImePreferences(this)
        feedback = TypewriterFeedbackManager(this, prefs)

        val showcase = intent?.getStringExtra("showcase")
        if (showcase == "all") {
            val scenarios = listOf(
                "olivetti_day" to "01_olivetti_day_en.png",
                "remington_ghost" to "02_remington_noir_ghost.png",
                "chinese_pinyin" to "03_chinese_pinyin.png",
                "leica_night" to "04_leica_night.png",
                "retro_t9" to "05_retro_t9.png"
            )
            val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
            fun runNext(idx: Int) {
                if (idx >= scenarios.size) {
                    File(externalCacheDir ?: cacheDir, "ALL_DONE.ok").writeText("ok")
                    return
                }
                val (sc, fname) = scenarios[idx]
                val (v, ime, pin) = buildShowcaseView(sc)
                setContentView(v)
                mainHandler.postDelayed({
                    dumpViewToCachePng(v, ime, pin, fname)
                    runNext(idx + 1)
                }, 420L)
            }
            runNext(0)
            return
        }
        if (!showcase.isNullOrBlank()) {
            renderShowcaseScreen(showcase)
            return
        }

        renderDashboardScreen()
    }

    override fun onResume() {
        super.onResume()
        if (::statusEnableText.isInitialized) {
            refreshImeStatus()
        }
    }

    override fun onDestroy() {
        playgroundGhost?.release()
        feedback.release()
        super.onDestroy()
    }

    private fun renderDashboardScreen() {
        val palette = TypewriterTheme.resolve(this, prefs.themeMode)
        window.statusBarColor = palette.chassisTop

        val scroll = ScrollView(this).apply {
            setBackgroundColor(if (palette.isDark) 0xFF101216.toInt() else 0xFFECEFF3.toInt())
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18f), dp(42f), dp(18f), dp(28f))
        }

        // Brand Header
        val title = TextView(this).apply {
            text = "打字机输入法"
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            setTextColor(palette.candidatePillText)
        }
        val subtitle = TextView(this).apply {
            text = "TypewriterIME · 2.5D 机械连杆美学 × 现代中英输入 · 0 网络权限开源"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(palette.candidateMuted)
            setPadding(0, dp(4f), 0, dp(16f))
        }
        root.addView(title)
        root.addView(subtitle)

        // Card 1: Two-Step Quick Onboarding
        val setupCard = makeCard(palette)
        setupCard.addView(makeCardTitle("快速启用（两步完成）", palette))

        statusEnableText = makeActionRow("① 在系统设置中勾选「打字机输入法」", palette) {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }
        statusSelectText = makeActionRow("② 将当前默认输入法切换为「打字机输入法」", palette) {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showInputMethodPicker()
        }
        statusMicText = makeActionRow("③（可选）授权麦克风开启 👻 幽灵语音代打", palette) {
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
        setupCard.addView(statusEnableText)
        setupCard.addView(statusSelectText)
        setupCard.addView(statusMicText)
        root.addView(setupCard, cardLp())

        // Card 2: Vintage Paper Typing Playground
        val playCard = makeCard(palette)
        playCard.addView(makeCardTitle("复古便签试打区（点此直接弹出键盘测试）", palette))
        val playground = EditText(this).apply {
            hint = "试试输入中文全拼 (nihaoshijie)、英文 (swi)、点右上角 👻 体验幽灵代打…"
            setHintTextColor(palette.candidateMuted)
            setTextColor(palette.stickyNoteText)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
            minLines = 3
            gravity = Gravity.TOP or Gravity.START
            setPadding(dp(14f), dp(12f), dp(14f), dp(12f))
            background = GradientDrawable().apply {
                cornerRadius = dpF(12f)
                setColor(palette.stickyNoteBg)
                setStroke(dp(1f), palette.stickyNoteBorder)
            }
        }
        playCard.addView(playground, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        val ghostDemoBtn = makeActionRow("👻 点击演示：幽灵自动敲字 + 黄铜回车铃声「叮」", palette) {
            playgroundGhost?.release()
            playground.setText("")
            playgroundGhost = GhostTyperController(this, object : GhostTyperController.Callback {
                override fun onGhostStateChanged(active: Boolean, languageLabel: String) {}
                override fun onGhostAmplitude(level: Float) {}
                override fun onGhostTypeChar(ch: Char) {
                    val sound = when (ch) {
                        ' ' -> KeySoundKind.SPACE
                        '\n' -> KeySoundKind.ENTER_BELL
                        else -> KeySoundKind.LETTER
                    }
                    feedback.trigger(sound)
                    playground.append(ch.toString())
                }
            }).also {
                it.startDemoText("I think there is a ghost living inside my keyboard.\n键盘里的机械小幽灵正在替你打字！")
            }
        }
        playCard.addView(ghostDemoBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(10f)
        })
        root.addView(playCard, cardLp())

        // Card 3: Industrial Theme & Scheme Settings
        val prefCard = makeCard(palette)
        prefCard.addView(makeCardTitle("工业机身配色", palette))
        prefCard.addView(
            makeSegmentedRow(
                ThemeMode.entries.map { it.label to (prefs.themeMode == it) },
                palette
            ) { idx ->
                prefs.themeMode = ThemeMode.entries[idx]
                feedback.trigger(KeySoundKind.SHIFT)
                recreate()
            }
        )

        prefCard.addView(makeCardTitle("默认中文输入方案", palette, topPad = 14f))
        val schemes = listOf(
            InputMode.ZH_FULL_PINYIN,
            InputMode.ZH_SHUANGPIN_XIAOHE,
            InputMode.ZH_SHUANGPIN_ZIRANMA,
            InputMode.ZH_T9
        )
        prefCard.addView(
            makeSegmentedRow(
                schemes.map { it.badgeLabel.replace("中文 · ", "") to (prefs.defaultInputMode == it) },
                palette
            ) { idx ->
                prefs.defaultInputMode = schemes[idx]
                feedback.trigger(KeySoundKind.LETTER)
                recreate()
            }
        )

        prefCard.addView(makeCardTitle("声震手感档位", palette, topPad = 14f))
        prefCard.addView(
            makeSegmentedRow(
                FeedbackProfile.entries.map { it.label to (prefs.feedbackProfile == it) },
                palette
            ) { idx ->
                prefs.feedbackProfile = FeedbackProfile.entries[idx]
                feedback.trigger(KeySoundKind.ENTER_BELL)
                recreate()
            }
        )

        prefCard.addView(makeSliderRow("打字机机械音量", (prefs.soundVolume * 100).toInt(), 100, palette) { v ->
            prefs.soundVolume = v / 100f
            feedback.trigger(KeySoundKind.LETTER)
        })
        prefCard.addView(makeSliderRow("线性马达震动强度", (prefs.hapticStrength * 100).toInt(), 100, palette) { v ->
            prefs.hapticStrength = v / 100f
            feedback.trigger(KeySoundKind.LETTER)
        })
        prefCard.addView(makeSliderRow("键盘高度比例 (${(prefs.keyboardHeightScale * 100).toInt()}%)", ((prefs.keyboardHeightScale - 0.85f) / 0.33f * 100).toInt(), 100, palette) { v ->
            prefs.keyboardHeightScale = 0.85f + (v / 100f) * 0.33f
        })
        root.addView(prefCard, cardLp())

        // Card 4: Open-Source & Zero Network Privacy Badge
        val infoCard = makeCard(palette)
        infoCard.addView(makeCardTitle("开源与隐私保障", palette))
        val infoTxt = TextView(this).apply {
            text = "• 协议：MIT Open Source License\n" +
                "• 权限：AndroidManifest 零 INTERNET 网络权限，纯离线运行\n" +
                "• 词库：内置 9,500 单字 + 52,000 词组 + 10,000 英文词（MIT 词源）\n" +
                "• 音效：9 轨物理声学合成 WAV（含回车黄铜归位铃声「叮」）"
            setTextColor(palette.candidateMuted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setLineSpacing(dpF(4f), 1f)
        }
        infoCard.addView(infoTxt)
        root.addView(infoCard, cardLp())

        scroll.addView(root)
        setContentView(scroll)
        refreshImeStatus()
    }

    /**
     * Renders a clean, real-engine full-screen vintage Notes view with our live ImeRootContainer
     * anchored at the bottom (used for interactive showcase & automated Pixel 4 XL screenshots).
     */
    private fun renderShowcaseScreen(scenario: String) {
        val (root, imeContainer, pinnedKey) = buildShowcaseView(scenario)
        setContentView(root)

        val dumpName = intent?.getStringExtra("dump_png")
        if (!dumpName.isNullOrBlank()) {
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                dumpViewToCachePng(root, imeContainer, pinnedKey, dumpName)
            }, 350L)
        }
    }

    private fun buildShowcaseView(scenario: String): Triple<View, ImeRootContainer, String> {
        val lexicon = LexiconRepository.shared()
        lexicon.loadFromAssets(assets)
        val controller = InputController(lexicon, UserHistoryStore())

        val themeMode = when (scenario) {
            "leica_night" -> ThemeMode.LEICA_NIGHT
            "remington_ghost" -> ThemeMode.REMINGTON_NOIR
            else -> ThemeMode.OLIVETTI_DAY
        }
        val palette = TypewriterTheme.resolve(this, themeMode)
        val isDark = palette.isDark
        window.statusBarColor = if (isDark) 0xFF101216.toInt() else Color.WHITE

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(if (isDark) 0xFF101216.toInt() else Color.WHITE)
        }

        // Upper minimalist vintage Notes writing canvas (echoing the clean white paper top in the reference!)
        val paperArea = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24f), dp(54f), dp(24f), dp(14f))
        }

        val noteTitle = TextView(this).apply {
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            setTextColor(if (isDark) 0xFFF2EBDC.toInt() else 0xFF202328.toInt())
            text = when (scenario) {
                "remington_ghost" -> "Haunted Typewriter · 幽灵代打"
                "chinese_pinyin" -> "午后打字机手记"
                "leica_night" -> "Leica Night · 暗夜黑金"
                "retro_t9" -> "复古九宫格 · T9 机械手感"
                else -> "Typewriter Notes"
            }
        }
        val noteBody = TextView(this).apply {
            typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            setLineSpacing(dpF(7f), 1f)
            setPadding(0, dp(12f), 0, dp(12f))
            setTextColor(if (isDark) 0xFFCEC7B8.toInt() else 0xFF343840.toInt())
            text = when (scenario) {
                "remington_ghost" -> "I think there is a ghost living inside my keyboard.\nWhenever I speak, the keys start moving on their own.\n\nI do the talking, and he does the typing.|"
                "chinese_pinyin" -> "把精密机械打字机的金属连杆与清脆回车「叮」声，装进零网络权限的现代开源安卓输入法。\n\n正在输入：ni'hao'shi'jie|"
                "leica_night" -> "深夜写字不刺眼——哑光黑键帽、拉丝香槟金包边与琥珀红退格，静音开启 X 轴线性马达依旧清脆跟手。\n\nThe brass carriage bell rings softly|"
                "retro_t9" -> "单手盲打九宫格自动切换为博朗收银机风圆角宽键帽，支持左侧音节快筛与智能词组联想。\n\n64426 → 你好|"
                else -> "A typewriter in your pocket!\nThe keys swing as you type.\n\nGo for a quick swi|"
            }
        }
        paperArea.addView(noteTitle)
        paperArea.addView(noteBody, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        // Modern floating formatting toolbar pill right above the keyboard (just like the reference Notes toolbar!)
        val toolbarPill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18f), dp(9f), dp(18f), dp(9f))
            background = GradientDrawable().apply {
                cornerRadius = dpF(24f)
                setColor(if (isDark) 0xFF1C2026.toInt() else 0xFFFDFEFE.toInt())
                setStroke(dp(1f), if (isDark) 0xFF2D323B.toInt() else 0xFFE3E7EE.toInt())
            }
        }
        val tools = listOf("Aa", "☑", "▦", "📎", "✒", "⋯")
        for (t in tools) {
            val tv = TextView(this).apply {
                text = t
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                setTextColor(if (isDark) 0xFFD9D3C5.toInt() else 0xFF22252A.toInt())
            }
            toolbarPill.addView(tv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        paperArea.addView(
            toolbarPill,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(4f)
            }
        )
        root.addView(paperArea, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        // Real live ImeRootContainer running actual InputController state!
        val imeContainer = ImeRootContainer(this)
        val inputMode = when (scenario) {
            "chinese_pinyin" -> InputMode.ZH_FULL_PINYIN
            "retro_t9" -> InputMode.ZH_T9
            "leica_night" -> InputMode.EN_QWERTY
            else -> InputMode.EN_QWERTY
        }
        controller.setMode(inputMode)
        val seedKeys = when (scenario) {
            "chinese_pinyin" -> "nihaoshijie"
            "retro_t9" -> "64426"
            "leica_night" -> "swi"
            else -> "swi"
        }
        var lastDecode = controller.currentDecodeResult()
        for (ch in seedKeys) {
            lastDecode = controller.onLetterInput(ch).decodeResult
        }

        prefs.themeMode = themeMode
        prefs.showNumberRow = false
        prefs.showSecondaryHints = false

        imeContainer.updateKeyboardState(
            palette = palette,
            mode = controller.mode,
            page = KeyboardPage.MAIN,
            shift = controller.shiftState,
            prefs = prefs,
            composingDisplay = lastDecode.composingDisplay,
            candidates = lastDecode.candidates,
            t9Syllables = lastDecode.t9SyllableFilters,
            selectedT9Syllable = null,
            nextLetterBoosts = controller.getNextLetterBoosts()
        )

        // Depress a keycap to showcase live mechanical key depression + steel rod snap
        val pinnedKey = when (scenario) {
            "olivetti_day", "leica_night" -> "k_N"
            "remington_ghost" -> "k_G"
            "chinese_pinyin" -> "k_J"
            "retro_t9" -> "t9_6"
            else -> "k_N"
        }
        if (scenario == "remington_ghost") {
            imeContainer.candidateStrip.setGhostMode(active = true, languageLabel = "English", staticShowcase = true)
        }
        imeContainer.keyboardView.post {
            imeContainer.keyboardView.setPinnedPressedKey(pinnedKey)
        }

        // Keep keyboard interactive even in showcase mode
        imeContainer.keyboardView.listener = object : TypewriterKeyboardView.Listener {
            override fun onKeyPressFeedback(spec: KeySpec) {
                feedback.trigger(if (spec.action == KeyAction.ENTER) KeySoundKind.ENTER_BELL else KeySoundKind.LETTER)
            }
            override fun onKeyReleaseFeedback(spec: KeySpec) {
                feedback.trigger(KeySoundKind.KEY_RELEASE)
            }
            override fun onKeyCommit(spec: KeySpec, isSwipeUp: Boolean) {}
            override fun onBackspaceRepeat() {}
            override fun onBackspaceSwipeClear() {}
            override fun onSpaceCursorMove(deltaSteps: Int) {}
            override fun onGlobeTap() {}
            override fun onGlobeLongPress() {}
            override fun onModeBadgeTap() {}
            override fun onMicTap() {}
            override fun onT9SyllableFilterTap(syllable: String) {}
        }

        root.addView(
            imeContainer,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        )
        return Triple(root, imeContainer, pinnedKey)
    }

    private fun dumpViewToCachePng(root: View, imeContainer: ImeRootContainer, pinnedKey: String, filename: String) {
        val dm = resources.displayMetrics
        val targetW = if (root.width > 0) root.width else dm.widthPixels
        val targetH = if (root.height > 0) root.height else dm.heightPixels
        if (root.width != targetW || root.height != targetH) {
            root.measure(
                View.MeasureSpec.makeMeasureSpec(targetW, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(targetH, View.MeasureSpec.EXACTLY)
            )
            root.layout(0, 0, targetW, targetH)
        }
        imeContainer.keyboardView.setPinnedPressedKey(pinnedKey)
        val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        root.draw(canvas)
        val outFile = File(externalCacheDir ?: cacheDir, filename)
        FileOutputStream(outFile).use { fos ->
            bmp.compress(Bitmap.CompressFormat.PNG, 95, fos)
        }
        bmp.recycle()
    }

    private fun refreshImeStatus() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        val isEnabled = imm?.enabledInputMethodList?.any { it.packageName == packageName } == true
        val defaultIme = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD).orEmpty()
        val isSelected = defaultIme.contains(packageName)

        statusEnableText.text = if (isEnabled) "✓ ① 已在系统设置中启用「打字机输入法」" else "① 点击在系统设置中勾选「打字机输入法」"
        statusSelectText.text = if (isSelected) "✓ ② 当前默认输入法已是「打字机输入法」" else "② 点击切换默认输入法为「打字机输入法」"
        val hasMic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        statusMicText.text = if (hasMic) "✓ ③ 已授权麦克风（可随时点击 👻 语音幽灵代打）" else "③（可选）点击授权麦克风开启 👻 幽灵语音代打"
    }

    private fun makeCard(palette: TypewriterPalette): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16f), dp(14f), dp(16f), dp(14f))
            background = GradientDrawable().apply {
                cornerRadius = dpF(16f)
                setColor(if (palette.isDark) 0xFF1B1F26.toInt() else Color.WHITE)
                setStroke(dp(1f), palette.dividerColor)
            }
        }
    }

    private fun cardLp(): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(14f)
        }
    }

    private fun makeCardTitle(title: String, palette: TypewriterPalette, topPad: Float = 0f): TextView {
        return TextView(this).apply {
            text = title
            typeface = Typeface.DEFAULT_BOLD
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(palette.candidatePillText)
            setPadding(0, dp(topPad), 0, dp(10f))
        }
    }

    private fun makeActionRow(label: String, palette: TypewriterPalette, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setTextColor(palette.candidateText)
            setPadding(dp(12f), dp(11f), dp(12f), dp(11f))
            background = GradientDrawable().apply {
                cornerRadius = dpF(10f)
                setColor(palette.drawerCardBg)
            }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8f)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun makeSegmentedRow(
        items: List<Pair<String, Boolean>>,
        palette: TypewriterPalette,
        onSelect: (Int) -> Unit
    ): LinearLayout {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        items.forEachIndexed { idx, (label, active) ->
            val tv = TextView(this).apply {
                text = label
                gravity = Gravity.CENTER
                isSingleLine = true
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (active) palette.drawerChipActiveText else palette.candidateText)
                setPadding(dp(6f), dp(9f), dp(6f), dp(9f))
                background = GradientDrawable().apply {
                    cornerRadius = dpF(10f)
                    setColor(if (active) palette.drawerChipActiveBg else palette.drawerChipBg)
                }
                setOnClickListener { onSelect(idx) }
            }
            row.addView(
                tv,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < items.lastIndex) marginEnd = dp(6f)
                }
            )
        }
        return row
    }

    private fun makeSliderRow(
        label: String,
        progress: Int,
        max: Int,
        palette: TypewriterPalette,
        onStopTracking: (Int) -> Unit
    ): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(10f), 0, 0)
        }
        val tv = TextView(this).apply {
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(palette.candidateMuted)
        }
        val sb = SeekBar(this).apply {
            this.max = max
            this.progress = progress.coerceIn(0, max)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, p: Int, fromUser: Boolean) {}
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {
                    onStopTracking(seekBar?.progress ?: progress)
                }
            })
        }
        box.addView(tv)
        box.addView(sb)
        return box
    }
}
