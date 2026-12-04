package io.github.immidi.typewriterime.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.widget.FrameLayout
import android.widget.LinearLayout
import io.github.immidi.typewriterime.clipboard.ClipItem
import io.github.immidi.typewriterime.engine.Candidate
import io.github.immidi.typewriterime.engine.InputMode
import io.github.immidi.typewriterime.engine.KeyboardPage
import io.github.immidi.typewriterime.engine.ShiftState
import io.github.immidi.typewriterime.prefs.ImePreferences
import io.github.immidi.typewriterime.theme.TypewriterPalette
import io.github.immidi.typewriterime.theme.TypewriterTheme

/**
 * Top-level rounded chassis card containing:
 * - Rounded 26dp top corners + subtle 1dp top metallic highlight rim
 * - CandidateStripView (top modern minimalist bar)
 * - TypewriterKeyboardView (2.5D mechanical typewriter surface)
 * - EfficiencyDrawerView (collapsible overlay for settings, sticky-note clipboard, emoji, expanded candidates)
 */
class ImeRootContainer @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    val candidateStrip: CandidateStripView
    val keyboardView: TypewriterKeyboardView
    val drawerView: EfficiencyDrawerView
    private val bodyFrame: FrameLayout

    private var palette: TypewriterPalette = TypewriterTheme.OlivettiDay
    private var overlayMode: OverlayPanelMode = OverlayPanelMode.NONE

    private val density = resources.displayMetrics.density
    private fun dpF(v: Float): Float = v * density

    private val clipPath = Path()
    private val topRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dpF(1.2f)
    }
    private val cornerRadius = dpF(26f)
    private val radii = floatArrayOf(
        cornerRadius, cornerRadius,
        cornerRadius, cornerRadius,
        0f, 0f,
        0f, 0f
    )
    private val boundsRect = RectF()

    init {
        orientation = VERTICAL
        setWillNotDraw(false)

        candidateStrip = CandidateStripView(context)
        addView(candidateStrip, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        bodyFrame = FrameLayout(context)
        keyboardView = TypewriterKeyboardView(context)
        drawerView = EfficiencyDrawerView(context).apply {
            visibility = GONE
        }

        bodyFrame.addView(
            keyboardView,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT)
        )
        bodyFrame.addView(
            drawerView,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )
        addView(bodyFrame, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        applyPalette(palette)
    }

    fun applyPalette(newPalette: TypewriterPalette) {
        palette = newPalette
        setBackgroundColor(palette.chassisTop)
        candidateStrip.applyTheme(palette)
        topRimPaint.color = palette.chassisTopHighlight
        invalidate()
    }

    fun setOverlayMode(
        mode: OverlayPanelMode,
        prefs: ImePreferences,
        inputMode: InputMode,
        clips: List<ClipItem>,
        candidates: List<Candidate>
    ) {
        overlayMode = mode
        if (mode == OverlayPanelMode.NONE) {
            drawerView.visibility = GONE
            keyboardView.visibility = VISIBLE
        } else {
            drawerView.visibility = VISIBLE
            drawerView.render(mode, palette, prefs, inputMode, clips, candidates)
        }
    }

    fun currentOverlayMode(): OverlayPanelMode = overlayMode

    fun updateKeyboardState(
        palette: TypewriterPalette,
        mode: InputMode,
        page: KeyboardPage,
        shift: ShiftState,
        prefs: ImePreferences,
        composingDisplay: String,
        candidates: List<Candidate>,
        t9Syllables: List<String>,
        selectedT9Syllable: String?,
        nextLetterBoosts: Map<Char, Float>
    ) {
        applyPalette(palette)
        candidateStrip.updateCandidates(
            composingText = composingDisplay,
            newCandidates = candidates,
            chineseMode = mode.isChinese,
            expanded = overlayMode == OverlayPanelMode.EXPANDED_CANDIDATES
        )
        keyboardView.applyConfig(
            palette = palette,
            mode = mode,
            page = page,
            shift = shift,
            showNumberRow = prefs.showNumberRow,
            showSecondaryHints = prefs.showSecondaryHints,
            heightScale = prefs.keyboardHeightScale,
            oneHandedMode = prefs.oneHandedMode
        )
        keyboardView.setNextLetterBoosts(nextLetterBoosts)
        keyboardView.setT9SyllableFilters(t9Syllables, selectedT9Syllable)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        boundsRect.set(0f, 0f, w.toFloat(), h.toFloat())
        clipPath.reset()
        clipPath.addRoundRect(boundsRect, radii, Path.Direction.CW)
    }

    override fun draw(canvas: Canvas) {
        val save = canvas.save()
        canvas.clipPath(clipPath)
        super.draw(canvas)
        // Subtle machined top-edge highlight rim
        canvas.drawPath(clipPath, topRimPaint)
        canvas.restoreToCount(save)
    }
}
