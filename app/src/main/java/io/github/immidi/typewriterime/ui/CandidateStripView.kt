package io.github.immidi.typewriterime.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import io.github.immidi.typewriterime.engine.Candidate
import io.github.immidi.typewriterime.theme.TypewriterPalette
import io.github.immidi.typewriterime.theme.TypewriterTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Modern minimalist rounded top candidate bar matching the reference design & videos:
 * - Left 4-rounded-squares menu icon (⊞) + vertical divider
 * - Hero 3-Slot mode with crisp hairline dividers: `"swi"  |  [ swim ]  |  swing`
 * - Scrollable Chinese phrase bar + subtle composing Pinyin header + expand chevron (⌄)
 * - Right-side Haunted Ghost Typewriter button (👻) that transforms the bar into an animated
 *   hand-drawn cursive ink-loop waveform (`CurlyScribbleWaveformView`, Video 2 00:04-00:35!)
 */
class CandidateStripView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    interface Listener {
        fun onMenuToggleTap()
        fun onCandidateTap(candidate: Candidate)
        fun onExpandCandidatesToggle()
        fun onQuickClipboardTap()
        fun onQuickThemeTap()
        fun onGhostToggleTap()
    }

    var listener: Listener? = null

    private var palette: TypewriterPalette = TypewriterTheme.OlivettiDay
    private var candidates: List<Candidate> = emptyList()
    private var composingDisplay: String = ""
    private var isChineseMode: Boolean = true
    private var isExpanded: Boolean = false
    private var isGhostActive: Boolean = false
    private var ghostLangLabel: String = "English"

    private val density = resources.displayMetrics.density
    private fun dp(v: Float): Int = (v * density).toInt()
    private fun dpF(v: Float): Float = v * density

    private val menuButton: FourSquaresIconView
    private val dividerView: View
    private val heroRow: LinearLayout
    private val scrollView: HorizontalScrollView
    private val scrollRow: LinearLayout
    private val ghostRow: LinearLayout
    private val ghostLangChip: TextView
    private val ghostScribbleView: CurlyScribbleWaveformView
    private val composingBadge: TextView
    private val expandButton: TextView
    private val ghostButton: GhostIconButtonView

    init {
        orientation = VERTICAL
        setPadding(0, dp(4f), 0, dp(2f))

        composingBadge = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(dp(54f), 0, dp(14f), dp(1f))
            visibility = GONE
            isSingleLine = true
        }
        addView(composingBadge, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        val mainStrip = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(46f)
            setPadding(dp(6f), dp(2f), dp(8f), dp(2f))
        }

        menuButton = FourSquaresIconView(context).apply {
            setOnClickListener { listener?.onMenuToggleTap() }
        }
        mainStrip.addView(menuButton, LayoutParams(dp(40f), dp(40f)))

        dividerView = View(context)
        mainStrip.addView(
            dividerView,
            LayoutParams(dp(1f), dp(20f)).apply {
                marginStart = dp(2f)
                marginEnd = dp(4f)
            }
        )

        // Mode A: Reference 3-Slot Hero Bar with subtle vertical hairline dividers
        heroRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        mainStrip.addView(heroRow, LayoutParams(0, dp(40f), 1f))

        // Mode B: Horizontal Scrollable Chinese Bar
        scrollRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        scrollView = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = OVER_SCROLL_NEVER
            visibility = GONE
            addView(scrollRow, LayoutParams(LayoutParams.WRAP_CONTENT, dp(40f)))
        }
        mainStrip.addView(scrollView, LayoutParams(0, dp(40f), 1f))

        // Mode C: Haunted Ghost Typewriter Bar (Language Chip + Animated Cursive Ink-Loop Scribble!)
        ghostRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = GONE
        }
        ghostLangChip = TextView(context).apply {
            text = "English ⌄"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(dp(8f), dp(4f), dp(8f), dp(4f))
            isSingleLine = true
        }
        ghostScribbleView = CurlyScribbleWaveformView(context)
        ghostRow.addView(ghostLangChip, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        ghostRow.addView(
            ghostScribbleView,
            LayoutParams(0, dp(36f), 1f).apply {
                marginStart = dp(4f)
                marginEnd = dp(6f)
            }
        )
        mainStrip.addView(ghostRow, LayoutParams(0, dp(40f), 1f))

        expandButton = TextView(context).apply {
            text = "⌄"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            visibility = GONE
            setOnClickListener { listener?.onExpandCandidatesToggle() }
        }
        mainStrip.addView(expandButton, LayoutParams(dp(28f), dp(36f)))

        // Right-side signature Ghost Mode button (👻 from Video 2!)
        ghostButton = GhostIconButtonView(context).apply {
            setOnClickListener { listener?.onGhostToggleTap() }
        }
        mainStrip.addView(
            ghostButton,
            LayoutParams(dp(34f), dp(32f)).apply {
                marginStart = dp(4f)
            }
        )

        addView(mainStrip, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        applyTheme(palette)
        renderIdleStrip()
    }

    fun applyTheme(newPalette: TypewriterPalette) {
        palette = newPalette
        menuButton.setIconColor(palette.candidateMuted)
        dividerView.setBackgroundColor(palette.dividerColor)
        composingBadge.setTextColor(palette.candidateMuted)
        expandButton.setTextColor(palette.candidateMuted)
        ghostLangChip.setTextColor(palette.candidateText)
        ghostScribbleView.setInkColor(palette.candidatePillText)
        ghostButton.applyTheme(palette, isGhostActive)
        updateCandidates(composingDisplay, candidates, isChineseMode, isExpanded)
    }

    fun setGhostMode(active: Boolean, languageLabel: String, staticShowcase: Boolean = false) {
        isGhostActive = active
        if (languageLabel.isNotEmpty()) ghostLangLabel = languageLabel
        ghostLangChip.text = "$ghostLangLabel ⌄"
        ghostButton.applyTheme(palette, active)
        ghostScribbleView.setRunning(active, staticShowcase)
        if (active) {
            composingBadge.visibility = GONE
            heroRow.visibility = GONE
            scrollView.visibility = GONE
            expandButton.visibility = GONE
            ghostRow.visibility = VISIBLE
        } else {
            ghostRow.visibility = GONE
            updateCandidates(composingDisplay, candidates, isChineseMode, isExpanded)
        }
    }

    fun setGhostAmplitude(level: Float) {
        ghostScribbleView.setAmplitude(level)
    }

    fun updateCandidates(
        composingText: String,
        newCandidates: List<Candidate>,
        chineseMode: Boolean,
        expanded: Boolean = false
    ) {
        composingDisplay = composingText
        candidates = newCandidates
        isChineseMode = chineseMode
        isExpanded = expanded

        if (isGhostActive) return

        ghostRow.visibility = GONE
        if (candidates.isEmpty()) {
            composingBadge.visibility = GONE
            expandButton.visibility = GONE
            scrollView.visibility = GONE
            heroRow.visibility = VISIBLE
            renderIdleStrip()
            return
        }

        val useHeroThreeSlot = !chineseMode || (candidates.size <= 3 && composingText.length <= 4)
        if (useHeroThreeSlot) {
            composingBadge.visibility = GONE
            expandButton.visibility = GONE
            scrollView.visibility = GONE
            heroRow.visibility = VISIBLE
            renderHeroThreeSlot(candidates)
        } else {
            composingBadge.visibility = if (composingText.isNotEmpty()) VISIBLE else GONE
            composingBadge.text = composingText
            heroRow.visibility = GONE
            scrollView.visibility = VISIBLE
            expandButton.visibility = if (candidates.size > 5) VISIBLE else GONE
            expandButton.text = if (expanded) "⌃" else "⌄"
            renderScrollableChineseStrip(candidates)
        }
    }

    private fun renderIdleStrip() {
        heroRow.removeAllViews()
        val themeLabel = when {
            palette === TypewriterTheme.RemingtonNoir -> "熊猫黑键"
            palette.isDark -> "黑金夜色"
            else -> "银白工业"
        }
        val items = listOf(
            "便签剪贴板" to { listener?.onQuickClipboardTap() },
            "打字机" to { listener?.onMenuToggleTap() },
            themeLabel to { listener?.onQuickThemeTap() }
        )
        items.forEachIndexed { idx, (label, action) ->
            if (idx > 0) heroRow.addView(makeHairlineDivider())
            val tv = TextView(context).apply {
                text = label
                gravity = Gravity.CENTER
                isSingleLine = true
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(if (idx == 1) palette.candidateText else palette.candidateMuted)
                typeface = if (idx == 1) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setPadding(dp(6f), dp(5f), dp(6f), dp(5f))
                setOnClickListener { action() }
            }
            heroRow.addView(tv, LayoutParams(0, dp(34f), 1f))
        }
    }

    private fun renderHeroThreeSlot(cands: List<Candidate>) {
        heroRow.removeAllViews()
        val slots = listOf(cands.getOrNull(0), cands.getOrNull(1), cands.getOrNull(2))
        slots.forEachIndexed { idx, cand ->
            if (idx > 0) heroRow.addView(makeHairlineDivider())
            val tv = TextView(context).apply {
                text = cand?.displayLabel ?: ""
                gravity = Gravity.CENTER
                isSingleLine = true
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                if (idx == 1 && cand != null) {
                    setTextColor(palette.candidatePillText)
                    typeface = Typeface.DEFAULT_BOLD
                    background = createPillBg(palette.candidatePillBg)
                } else {
                    setTextColor(palette.candidateText)
                    typeface = Typeface.DEFAULT
                    background = null
                }
                setPadding(dp(6f), dp(5f), dp(6f), dp(5f))
                if (cand != null) {
                    setOnClickListener { listener?.onCandidateTap(cand) }
                }
            }
            heroRow.addView(
                tv,
                LayoutParams(0, dp(34f), 1f).apply {
                    marginStart = dp(3f)
                    marginEnd = dp(3f)
                }
            )
        }
    }

    private fun renderScrollableChineseStrip(cands: List<Candidate>) {
        scrollRow.removeAllViews()
        cands.take(28).forEachIndexed { idx, cand ->
            val tv = TextView(context).apply {
                text = cand.displayLabel
                gravity = Gravity.CENTER
                isSingleLine = true
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
                if (idx == 0) {
                    setTextColor(palette.candidatePillText)
                    typeface = Typeface.DEFAULT_BOLD
                    background = createPillBg(palette.candidatePillBg)
                    setPadding(dp(14f), dp(5f), dp(14f), dp(5f))
                } else {
                    setTextColor(palette.candidateText)
                    typeface = Typeface.DEFAULT
                    setPadding(dp(11f), dp(5f), dp(11f), dp(5f))
                }
                setOnClickListener { listener?.onCandidateTap(cand) }
            }
            scrollRow.addView(
                tv,
                LayoutParams(LayoutParams.WRAP_CONTENT, dp(34f)).apply {
                    marginEnd = dp(4f)
                }
            )
        }
        scrollView.scrollTo(0, 0)
    }

    private fun makeHairlineDivider(): View {
        return View(context).apply {
            setBackgroundColor(palette.dividerColor)
            alpha = 0.65f
            layoutParams = LayoutParams(dp(1f), dp(16f))
        }
    }

    private fun createPillBg(color: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(11f)
            setColor(color)
        }
    }

    /**
     * Crisp 4-rounded-squares wireframe menu icon (top-left).
     */
    private class FourSquaresIconView(context: Context) : View(context) {
        private val d = resources.displayMetrics.density
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.45f * d
            color = 0xFF6B717C.toInt()
        }
        private val rect = RectF()

        fun setIconColor(c: Int) {
            paint.color = c
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width * 0.5f
            val cy = height * 0.5f
            val box = 6.0f * d
            val gap = 2.5f * d
            val r = 1.5f * d
            val startX = cx - box - gap * 0.5f
            val startY = cy - box - gap * 0.5f
            for (row in 0..1) {
                for (col in 0..1) {
                    val l = startX + col * (box + gap)
                    val t = startY + row * (box + gap)
                    rect.set(l, t, l + box, t + box)
                    canvas.drawRoundRect(rect, r, r, paint)
                }
            }
        }
    }

    /**
     * Cute minimalist Haunted Ghost button matching Video 2 (`00:00-00:43`):
     * - Idle: subtle rounded square pill with soft ghost silhouette
     * - Active: luminous white/ivory pill with dark ghost & bright eyes!
     */
    private class GhostIconButtonView(context: Context) : View(context) {
        private val d = resources.displayMetrics.density
        private var active = false
        private var palette = TypewriterTheme.OlivettiDay
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val ghostPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.1f * d
        }
        private val rect = RectF()
        private val path = Path()

        fun applyTheme(p: TypewriterPalette, isActive: Boolean) {
            palette = p
            active = isActive
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            val pad = 1.5f * d
            rect.set(pad, pad, w - pad, h - pad)
            val r = 9f * d

            if (active) {
                // Luminous active pill matching Video 2 00:02-00:35
                bgPaint.color = if (palette.isDark) 0xFFF5EFE3.toInt() else 0xFFFFFFFF.toInt()
                canvas.drawRoundRect(rect, r, r, bgPaint)
                strokePaint.color = if (palette.isDark) 0xFFC9A96E.toInt() else 0xFFD5DAE3.toInt()
                canvas.drawRoundRect(rect, r, r, strokePaint)
                ghostPaint.color = 0xFF14171D.toInt()
                eyePaint.color = 0xFFFFFFFF.toInt()
            } else {
                bgPaint.color = palette.candidatePillBg
                canvas.drawRoundRect(rect, r, r, bgPaint)
                ghostPaint.color = palette.candidateMuted
                eyePaint.color = palette.candidatePillBg
            }

            // Cute rounded ghost dome + 3 wavy feet
            val cx = w * 0.5f
            val cy = h * 0.5f
            val gw = 6.2f * d
            val gh = 7.4f * d
            val top = cy - gh
            val bot = cy + gh * 0.92f
            path.reset()
            path.moveTo(cx - gw, cy + gh * 0.1f)
            path.arcTo(RectF(cx - gw, top, cx + gw, top + gw * 2f), 180f, 180f, false)
            path.lineTo(cx + gw, bot)
            // Scalloped bottom wave
            path.quadTo(cx + gw * 0.65f, bot - 2.6f * d, cx + gw * 0.32f, bot)
            path.quadTo(cx, bot - 2.6f * d, cx - gw * 0.32f, bot)
            path.quadTo(cx - gw * 0.65f, bot - 2.6f * d, cx - gw, bot)
            path.close()
            canvas.drawPath(path, ghostPaint)

            // Expressive little eyes
            canvas.drawCircle(cx - gw * 0.34f, cy - 1.2f * d, 1.15f * d, eyePaint)
            canvas.drawCircle(cx + gw * 0.34f, cy - 1.2f * d, 1.15f * d, eyePaint)
        }
    }

    /**
     * Animated hand-drawn cursive ink-loop scribble waveform (`e-l-e-l-e-l`, Video 2 00:04-00:35).
     */
    private class CurlyScribbleWaveformView(context: Context) : View(context) {
        private val d = resources.displayMetrics.density
        private val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.65f * d
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = 0xFF1E2229.toInt()
        }
        private val path = Path()
        private var phase = 0f
        private var targetAmp = 0.55f
        private var currentAmp = 0.55f
        private var running = false
        private var staticMode = false

        private val ticker = object : Runnable {
            override fun run() {
                if (!running || staticMode) return
                phase += 0.16f
                currentAmp += (targetAmp - currentAmp) * 0.22f
                invalidate()
                postOnAnimation(this)
            }
        }

        fun setInkColor(color: Int) {
            inkPaint.color = color
            invalidate()
        }

        fun setAmplitude(level: Float) {
            targetAmp = level.coerceIn(0.15f, 1.0f)
        }

        fun setRunning(isRunning: Boolean, staticShowcase: Boolean) {
            running = isRunning
            staticMode = staticShowcase
            if (staticShowcase) {
                currentAmp = 0.78f
                phase = 1.4f
                invalidate()
            } else if (isRunning) {
                postOnAnimation(ticker)
            }
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            val padX = 6f * d
            val usableW = (w - padX * 2f).coerceAtLeast(1f)
            val baseY = h * 0.74f
            val loops = 11
            val steps = 220

            path.reset()
            for (i in 0..steps) {
                val u = i.toFloat() / steps
                val theta = u * loops * (2.0 * PI) + phase * 0.65
                // Envelope tapers gracefully at left & right edges, and varies per cursive loop like handwriting!
                val edgeEnv = sin(u * PI).toFloat().coerceIn(0f, 1f)
                val wordMod = 0.48f + 0.52f * sin(u * 13.5 + phase * 1.1).toFloat().let { it * it }
                val loopH = h * (0.14f + 0.44f * currentAmp * wordMod) * (0.35f + 0.65f * edgeEnv)
                val loopBack = (usableW / loops) * 0.34f * (0.4f + 0.6f * wordMod)

                // Parametric cursive 'l'/'e' trochoid loop
                val x = padX + u * usableW - sin(theta).toFloat() * loopBack
                val y = baseY - (1f - cos(theta).toFloat()) * 0.5f * loopH
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            canvas.drawPath(path, inkPaint)
        }
    }
}
