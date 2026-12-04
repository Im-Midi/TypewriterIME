package io.github.immidi.typewriterime.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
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

/**
 * Modern minimalist rounded top candidate bar matching the reference design:
 * - Left 4-rounded-squares menu icon (⊞) + crisp vertical divider
 * - Hero 3-Slot mode for English / short predictive sets: `"swi"` | [ swim ] | `swing`
 * - Scrollable Chinese phrase bar + subtle composing Pinyin header + expandable grid trigger (⌄)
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
    }

    var listener: Listener? = null

    private var palette: TypewriterPalette = TypewriterTheme.OlivettiDay
    private var candidates: List<Candidate> = emptyList()
    private var composingDisplay: String = ""
    private var isChineseMode: Boolean = true
    private var isExpanded: Boolean = false

    private val density = resources.displayMetrics.density
    private fun dp(v: Float): Int = (v * density).toInt()
    private fun dpF(v: Float): Float = v * density

    private val menuButton: FourSquaresIconView
    private val dividerView: View
    private val heroRow: LinearLayout
    private val scrollView: HorizontalScrollView
    private val scrollRow: LinearLayout
    private val composingBadge: TextView
    private val expandButton: TextView

    init {
        orientation = VERTICAL
        setPadding(0, dp(4f), 0, dp(2f))

        // Optional slim composing Pinyin display line (hidden in English hero mode or when empty)
        composingBadge = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(dp(56f), 0, dp(14f), dp(1f))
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
        mainStrip.addView(menuButton, LayoutParams(dp(42f), dp(42f)))

        dividerView = View(context)
        mainStrip.addView(
            dividerView,
            LayoutParams(dp(1f), dp(22f)).apply {
                marginStart = dp(2f)
                marginEnd = dp(6f)
            }
        )

        // Mode A: Reference 3-Slot Hero Bar ("swi" | [ swim ] | swing)
        heroRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        mainStrip.addView(heroRow, LayoutParams(0, dp(42f), 1f))

        // Mode B: Smooth Horizontal Scrollable Bar for multi-candidate Chinese typing
        scrollRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        scrollView = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = OVER_SCROLL_NEVER
            visibility = GONE
            addView(scrollRow, LayoutParams(LayoutParams.WRAP_CONTENT, dp(42f)))
        }
        mainStrip.addView(scrollView, LayoutParams(0, dp(42f), 1f))

        expandButton = TextView(context).apply {
            text = "⌄"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            visibility = GONE
            setOnClickListener { listener?.onExpandCandidatesToggle() }
        }
        mainStrip.addView(expandButton, LayoutParams(dp(34f), dp(40f)))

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
        updateCandidates(composingDisplay, candidates, isChineseMode, isExpanded)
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

        if (candidates.isEmpty()) {
            composingBadge.visibility = GONE
            expandButton.visibility = GONE
            scrollView.visibility = GONE
            heroRow.visibility = VISIBLE
            renderIdleStrip()
            return
        }

        // English hero layout: exact 3-slot reference design ("swi" | [ swim ] | swing)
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
        // Subtle minimalist quick shortcuts that keep the calm modern aesthetic of the reference image
        val items = listOf(
            "便签剪贴板" to { listener?.onQuickClipboardTap() },
            "打字机" to { listener?.onMenuToggleTap() },
            (if (palette.isDark) "黑金夜色" else "银白工业") to { listener?.onQuickThemeTap() }
        )
        items.forEachIndexed { idx, (label, action) ->
            val tv = TextView(context).apply {
                text = label
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                setTextColor(if (idx == 1) palette.candidateText else palette.candidateMuted)
                typeface = if (idx == 1) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                if (idx == 1) {
                    background = createPillBg(palette.candidatePillBg)
                }
                setPadding(dp(12f), dp(6f), dp(12f), dp(6f))
                setOnClickListener { action() }
            }
            heroRow.addView(
                tv,
                LayoutParams(0, dp(34f), 1f).apply {
                    marginStart = dp(4f)
                    marginEnd = dp(4f)
                }
            )
        }
    }

    private fun renderHeroThreeSlot(cands: List<Candidate>) {
        heroRow.removeAllViews()
        // Order: Left = raw ("swi"), Center = primary highlighted pill (swim), Right = second (swing)
        val slot0 = cands.getOrNull(0)
        val slot1 = cands.getOrNull(1)
        val slot2 = cands.getOrNull(2)
        val slots = listOf(slot0, slot1, slot2)

        slots.forEachIndexed { idx, cand ->
            val tv = TextView(context).apply {
                text = cand?.displayLabel ?: ""
                gravity = Gravity.CENTER
                isSingleLine = true
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
                if (idx == 1 && cand != null) {
                    setTextColor(palette.candidatePillText)
                    typeface = Typeface.DEFAULT_BOLD
                    background = createPillBg(palette.candidatePillBg)
                } else {
                    setTextColor(palette.candidateText)
                    typeface = Typeface.DEFAULT
                    background = null
                }
                setPadding(dp(8f), dp(5f), dp(8f), dp(5f))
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
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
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

    private fun createPillBg(color: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpF(11f)
            setColor(color)
        }
    }

    /**
     * Custom crisp vector 4-rounded-squares icon matching the top-left button in the reference photo.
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
            val box = 6.2f * d
            val gap = 2.6f * d
            val r = 1.6f * d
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
}
