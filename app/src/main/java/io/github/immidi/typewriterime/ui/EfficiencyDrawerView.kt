package io.github.immidi.typewriterime.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import io.github.immidi.typewriterime.clipboard.ClipItem
import io.github.immidi.typewriterime.engine.Candidate
import io.github.immidi.typewriterime.engine.InputMode
import io.github.immidi.typewriterime.model.KeyboardLayouts
import io.github.immidi.typewriterime.prefs.FeedbackProfile
import io.github.immidi.typewriterime.prefs.ImePreferences
import io.github.immidi.typewriterime.prefs.OneHandedMode
import io.github.immidi.typewriterime.prefs.ThemeMode
import io.github.immidi.typewriterime.theme.TypewriterPalette
import io.github.immidi.typewriterime.theme.TypewriterTheme

enum class OverlayPanelMode {
    NONE,
    TOOLS_DRAWER,
    CLIPBOARD,
    EMOJI,
    EXPANDED_CANDIDATES
}

/**
 * Modern Efficiency Overlay Drawer:
 * - Quick Toggles (Sound/Haptic Profile, Input Scheme, Day/Night Theme, Number Row, One-Handed)
 * - Perforated Sticky-Note Clipboard (tear-off vintage paper cards with pin & 1-tap paste)
 * - Categorized Emoji & Kaomoji Picker
 * - Expandable Multi-Column Chinese Candidate Grid
 */
class EfficiencyDrawerView(context: Context) : LinearLayout(context) {

    interface Listener {
        fun onCloseOverlay()
        fun onSelectInputMode(mode: InputMode)
        fun onSelectThemeMode(theme: ThemeMode)
        fun onSelectFeedbackProfile(profile: FeedbackProfile)
        fun onToggleNumberRow()
        fun onToggleSecondaryHints()
        fun onSelectOneHanded(mode: OneHandedMode)
        fun onOpenAppSettings()
        fun onClipPaste(text: String)
        fun onClipTogglePin(id: Long)
        fun onClipDelete(id: Long)
        fun onEmojiSelected(emoji: String)
        fun onExpandedCandidateSelected(candidate: Candidate)
        fun onSwitchOverlay(mode: OverlayPanelMode)
    }

    var listener: Listener? = null

    private var palette: TypewriterPalette = TypewriterTheme.OlivettiDay
    private var emojiCategoryIndex = 0

    private val density = resources.displayMetrics.density
    private fun dp(v: Float): Int = (v * density).toInt()
    private fun dpF(v: Float): Float = v * density

    private val headerRow: LinearLayout
    private val contentScroll: ScrollView
    private val contentContainer: LinearLayout

    init {
        orientation = VERTICAL
        setPadding(dp(12f), dp(6f), dp(12f), dp(10f))

        headerRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(8f))
        }
        addView(headerRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        contentContainer = LinearLayout(context).apply {
            orientation = VERTICAL
        }
        contentScroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            addView(contentContainer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
        addView(contentScroll, LayoutParams(LayoutParams.MATCH_PARENT, dp(256f)))
    }

    fun render(
        panelMode: OverlayPanelMode,
        palette: TypewriterPalette,
        prefs: ImePreferences,
        currentMode: InputMode,
        clips: List<ClipItem>,
        candidates: List<Candidate>
    ) {
        this.palette = palette
        setBackgroundColor(palette.chassisMid)
        headerRow.removeAllViews()
        contentContainer.removeAllViews()

        when (panelMode) {
            OverlayPanelMode.NONE -> return
            OverlayPanelMode.TOOLS_DRAWER -> renderToolsDrawer(prefs, currentMode)
            OverlayPanelMode.CLIPBOARD -> renderClipboard(clips)
            OverlayPanelMode.EMOJI -> renderEmojiPicker()
            OverlayPanelMode.EXPANDED_CANDIDATES -> renderExpandedCandidates(candidates)
        }
    }

    private fun buildHeader(title: String, showTabs: Boolean) {
        val tabs = if (showTabs) {
            listOf(
                "控制台" to OverlayPanelMode.TOOLS_DRAWER,
                "便签剪贴板" to OverlayPanelMode.CLIPBOARD,
                "表情颜文字" to OverlayPanelMode.EMOJI
            )
        } else {
            emptyList()
        }

        if (tabs.isNotEmpty()) {
            for ((lbl, target) in tabs) {
                val active = (lbl == title)
                val btn = makeChip(lbl, active) { listener?.onSwitchOverlay(target) }
                headerRow.addView(btn, LayoutParams(LayoutParams.WRAP_CONTENT, dp(30f)).apply { marginEnd = dp(6f) })
            }
            headerRow.addView(View(context), LayoutParams(0, 1, 1f))
        } else {
            val tv = TextView(context).apply {
                text = title
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(palette.candidateText)
            }
            headerRow.addView(tv, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        }

        val closeBtn = makeChip("返回键盘 ✕", false) { listener?.onCloseOverlay() }
        headerRow.addView(closeBtn, LayoutParams(LayoutParams.WRAP_CONTENT, dp(30f)))
    }

    private fun renderToolsDrawer(prefs: ImePreferences, currentMode: InputMode) {
        buildHeader("控制台", showTabs = true)

        addSectionTitle("声震手感档位")
        addChipRow(
            FeedbackProfile.entries.map { p ->
                Triple(p.label, prefs.feedbackProfile == p) { listener?.onSelectFeedbackProfile(p) }
            }
        )

        addSectionTitle("输入方案")
        addChipRow(
            listOf(
                InputMode.ZH_FULL_PINYIN,
                InputMode.ZH_SHUANGPIN_XIAOHE,
                InputMode.ZH_SHUANGPIN_ZIRANMA,
                InputMode.ZH_T9,
                InputMode.EN_QWERTY
            ).map { m ->
                Triple(m.badgeLabel.replace("中文 · ", ""), currentMode == m) { listener?.onSelectInputMode(m) }
            }
        )

        addSectionTitle("工业机身配色")
        addChipRow(
            ThemeMode.entries.map { t ->
                Triple(t.label, prefs.themeMode == t) { listener?.onSelectThemeMode(t) }
            }
        )

        addSectionTitle("效率与布局")
        addChipRow(
            listOf(
                Triple(if (prefs.showNumberRow) "独立数字行：开" else "独立数字行：关", prefs.showNumberRow) {
                    listener?.onToggleNumberRow()
                },
                Triple(if (prefs.showSecondaryHints) "上滑标点提示：开" else "上滑标点提示：关", prefs.showSecondaryHints) {
                    listener?.onToggleSecondaryHints()
                },
                Triple("高级设置 ⚙", false) { listener?.onOpenAppSettings() }
            )
        )

        addChipRow(
            OneHandedMode.entries.map { m ->
                Triple("单手：${m.label}", prefs.oneHandedMode == m) { listener?.onSelectOneHanded(m) }
            }
        )
    }

    private fun renderClipboard(clips: List<ClipItem>) {
        buildHeader("便签剪贴板", showTabs = true)

        if (clips.isEmpty()) {
            val empty = TextView(context).apply {
                text = "暂无剪贴板便签，复制文字后将离线暂存于此"
                setTextColor(palette.candidateMuted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPadding(dp(8f), dp(24f), dp(8f), dp(24f))
                gravity = Gravity.CENTER
            }
            contentContainer.addView(empty)
            return
        }

        for (item in clips) {
            val card = PerforatedStickyCard(context, palette).apply {
                setOnClickListener { listener?.onClipPaste(item.text) }
            }
            val row = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12f), dp(12f), dp(8f), dp(10f))
            }
            val txt = TextView(context).apply {
                text = (if (item.pinned) "📌 " else "") + item.text
                setTextColor(palette.stickyNoteText)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                maxLines = 2
            }
            row.addView(txt, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))

            val pinBtn = TextView(context).apply {
                text = if (item.pinned) "取消置顶" else "置顶"
                setTextColor(palette.candidateMuted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setPadding(dp(8f), dp(4f), dp(8f), dp(4f))
                setOnClickListener { listener?.onClipTogglePin(item.id) }
            }
            val delBtn = TextView(context).apply {
                text = "删"
                setTextColor(palette.accentFaceTop)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setPadding(dp(6f), dp(4f), dp(6f), dp(4f))
                setOnClickListener { listener?.onClipDelete(item.id) }
            }
            row.addView(pinBtn)
            row.addView(delBtn)
            card.addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

            contentContainer.addView(
                card,
                LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(8f)
                }
            )
        }
    }

    private fun renderEmojiPicker() {
        buildHeader("表情颜文字", showTabs = true)

        val cats = KeyboardLayouts.EMOJI_CATEGORIES
        val catRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            setPadding(0, 0, 0, dp(8f))
        }
        cats.forEachIndexed { idx, (name, _) ->
            val chip = makeChip(name, idx == emojiCategoryIndex) {
                emojiCategoryIndex = idx
                listener?.onSwitchOverlay(OverlayPanelMode.EMOJI)
            }
            catRow.addView(chip, LayoutParams(LayoutParams.WRAP_CONTENT, dp(28f)).apply { marginEnd = dp(6f) })
        }
        contentContainer.addView(catRow)

        val items = cats[emojiCategoryIndex.coerceIn(0, cats.lastIndex)].second
        val cols = if (emojiCategoryIndex == 1) 3 else 7
        val grid = GridLayout(context).apply {
            columnCount = cols
        }
        for (em in items) {
            val tv = TextView(context).apply {
                text = em
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, if (cols == 3) 13f else 21f)
                setTextColor(palette.candidateText)
                setPadding(dp(4f), dp(8f), dp(4f), dp(8f))
                background = GradientDrawable().apply {
                    cornerRadius = dpF(8f)
                    setColor(palette.drawerCardBg)
                }
                setOnClickListener { listener?.onEmojiSelected(em) }
            }
            val lp = GridLayout.LayoutParams().apply {
                width = 0
                height = LayoutParams.WRAP_CONTENT
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                setMargins(dp(3f), dp(3f), dp(3f), dp(3f))
            }
            grid.addView(tv, lp)
        }
        contentContainer.addView(grid, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    private fun renderExpandedCandidates(candidates: List<Candidate>) {
        buildHeader("全部候选词", showTabs = false)

        val grid = GridLayout(context).apply {
            columnCount = 4
        }
        for (cand in candidates) {
            val tv = TextView(context).apply {
                text = cand.displayLabel
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                setTextColor(palette.candidateText)
                setPadding(dp(6f), dp(10f), dp(6f), dp(10f))
                background = GradientDrawable().apply {
                    cornerRadius = dpF(9f)
                    setColor(palette.drawerCardBg)
                }
                setOnClickListener { listener?.onExpandedCandidateSelected(cand) }
            }
            val lp = GridLayout.LayoutParams().apply {
                width = 0
                height = LayoutParams.WRAP_CONTENT
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                setMargins(dp(3f), dp(3f), dp(3f), dp(3f))
            }
            grid.addView(tv, lp)
        }
        contentContainer.addView(grid, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    private fun addSectionTitle(text: String) {
        val tv = TextView(context).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTextColor(palette.candidateMuted)
            setPadding(dp(2f), dp(6f), 0, dp(4f))
        }
        contentContainer.addView(tv)
    }

    private fun addChipRow(items: List<Triple<String, Boolean, () -> Unit>>) {
        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        for ((lbl, active, action) in items) {
            val chip = makeChip(lbl, active, action)
            row.addView(
                chip,
                LayoutParams(0, dp(34f), 1f).apply {
                    marginEnd = dp(5f)
                }
            )
        }
        contentContainer.addView(
            row,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(4f)
            }
        )
    }

    private fun makeChip(label: String, active: Boolean, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            isSingleLine = true
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            setTextColor(if (active) palette.drawerChipActiveText else palette.candidateText)
            setPadding(dp(8f), dp(4f), dp(8f), dp(4f))
            background = GradientDrawable().apply {
                cornerRadius = dpF(9f)
                setColor(if (active) palette.drawerChipActiveBg else palette.drawerChipBg)
            }
            setOnClickListener { onClick() }
        }
    }

    /**
     * Vintage perforated tear-off sticky note card for offline clipboard items.
     */
    private class PerforatedStickyCard(
        context: Context,
        private val palette: TypewriterPalette
    ) : LinearLayout(context) {
        private val d = resources.displayMetrics.density
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.stickyNoteBg }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f * d
            color = palette.stickyNoteBorder
        }
        private val holePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.chassisMid }
        private val path = Path()

        init {
            setWillNotDraw(false)
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            val r = 6f * d
            canvas.drawRoundRect(0f, 0f, w, h, r, r, fillPaint)
            canvas.drawRoundRect(0.5f * d, 0.5f * d, w - 0.5f * d, h - 0.5f * d, r, r, borderPaint)

            // Tiny vintage tractor-feed perforations along top edge
            val step = 12f * d
            var x = 10f * d
            while (x < w - 10f * d) {
                canvas.drawCircle(x, 4.5f * d, 1.5f * d, holePaint)
                x += step
            }
            super.onDraw(canvas)
        }
    }
}
