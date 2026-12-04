package io.github.immidi.typewriterime.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import io.github.immidi.typewriterime.engine.InputMode
import io.github.immidi.typewriterime.engine.KeyboardPage
import io.github.immidi.typewriterime.engine.ShiftState
import io.github.immidi.typewriterime.model.KeyAction
import io.github.immidi.typewriterime.model.KeyShape
import io.github.immidi.typewriterime.model.KeySpec
import io.github.immidi.typewriterime.model.KeyboardLayouts
import io.github.immidi.typewriterime.model.LaidOutKey
import io.github.immidi.typewriterime.prefs.OneHandedMode
import io.github.immidi.typewriterime.theme.TypewriterPalette
import io.github.immidi.typewriterime.theme.TypewriterTheme
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Hardware-accelerated 2.5D mechanical typewriter keyboard surface.
 *
 * Craft highlights:
 * - 17 upper machined typebar comb slots + brushed cylindrical steel rods + outer flank stems
 * - Per-rod damped spring linkage animation when linked keys are depressed
 * - Porcelain-and-chrome circular keycaps + signature Braun/Olivetti crimson backspace pill
 * - Exact depressed-key depth shading (like the 'N' key in the design spec) with zero tacky popups
 * - Under-spacebar stamped-steel carriage brackets that glide physically during cursor trackpad drag
 * - Invisible contiguous rectangular hitboxes + dynamic bigram next-letter hitbox compensation
 * - Bottom minimal utility bar with crisp wireframe Globe (🌐) and Microphone (🎤) vectors
 */
class TypewriterKeyboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    interface Listener {
        fun onKeyPressFeedback(spec: KeySpec)
        fun onKeyReleaseFeedback(spec: KeySpec)
        fun onKeyCommit(spec: KeySpec, isSwipeUp: Boolean)
        fun onBackspaceRepeat()
        fun onBackspaceSwipeClear()
        fun onSpaceCursorMove(deltaSteps: Int)
        fun onGlobeTap()
        fun onGlobeLongPress()
        fun onModeBadgeTap()
        fun onMicTap()
        fun onT9SyllableFilterTap(syllable: String)
    }

    var listener: Listener? = null

    private var palette: TypewriterPalette = TypewriterTheme.OlivettiDay
    private var inputMode: InputMode = InputMode.ZH_FULL_PINYIN
    private var keyboardPage: KeyboardPage = KeyboardPage.MAIN
    private var shiftState: ShiftState = ShiftState.OFF
    private var showNumberRow: Boolean = false
    private var showSecondaryHints: Boolean = false
    private var heightScale: Float = 1.0f
    private var oneHandedMode: OneHandedMode = OneHandedMode.FULL
    private var nextLetterBoosts: Map<Char, Float> = emptyMap()
    private var t9Syllables: List<String> = emptyList()
    private var selectedT9Syllable: String? = null
    private var pinnedPressedKeyId: String? = null

    private val density = resources.displayMetrics.density
    private fun dp(v: Float): Float = v * density
    private val pbr: PbrAssetPack by lazy { PbrAssetPack.get(context) }
    private val spritePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    // Geometry state
    private val laidOutKeys = ArrayList<LaidOutKey>()
    private val t9FilterRects = ArrayList<Pair<String, RectF>>()
    private val globeRect = RectF()
    private val modeBadgeRect = RectF()
    private val micRect = RectF()
    private var spacebarVisualRect = RectF()

    // Mechanical bay geometry: exact 19 vertical shafts (outer 0.5, 1.0 + 15 inner comb slots 1.5..8.5 + outer 9.0, 9.5)
    private val shaftCount = 19
    private val rodX = FloatArray(shaftCount)
    private val rodOffsets = FloatArray(shaftCount)      // positive = DOWNWARD draw-link pull (matches 60fps Video 2!)
    private val rodTargets = FloatArray(shaftCount)
    private val rodGlint = FloatArray(shaftCount)
    private var slotBayTop = 0f
    private var slotBayBottom = 0f
    private var keyboardContentLeft = 0f
    private var keyboardContentRight = 0f
    private var keysBottomY = 0f
    private var row1CenterY = 0f
    private var row2CenterY = 0f
    private var row3CenterY = 0f
    private var row4CenterY = 0f

    // Spacebar cursor trackpad horizontal slide + downward press compression
    private var carriageSlidePx = 0f
    private var carriageSlideTargetPx = 0f
    private var carriageCompressPx = 0f

    // Multi-touch pointer tracking
    private data class PointerState(
        val key: LaidOutKey,
        val downX: Float,
        val downY: Float,
        var lastX: Float,
        var isSpaceTrackpad: Boolean = false,
        var spaceAccumPx: Float = 0f,
        var didRepeatBackspace: Boolean = false,
        var didSwipeAction: Boolean = false
    )
    private val activePointers = HashMap<Int, PointerState>()
    private var activeUtilityDown: String? = null
    private val handler = Handler(Looper.getMainLooper())
    private var backspaceRepeatRunnable: Runnable? = null
    private var globeLongPressRunnable: Runnable? = null
    private var globeLongPressFired = false

    // Reusable paints
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val legendPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
    }
    private val subLegendPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    }
    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    }
    private val reusableRect = RectF()
    private val reusablePath = Path()

    private var animationRunning = false
    private val animFrameRunnable = object : Runnable {
        override fun run() {
            var needsMore = false
            // Animate key underdamped spring press, pendulum lateral swing ("the keys swing as you type"), & page wave
            for (k in laidOutKeys) {
                if (k.waveDelayFrames > 0) {
                    k.waveDelayFrames--
                    if (k.waveDelayFrames == 0) {
                        k.pressVelocity = 0.24f
                        k.swingAmp = 0.65f
                        k.swingPhase = 0f
                    }
                    needsMore = true
                }
                if (k.ghostHoldFrames > 0) {
                    k.ghostHoldFrames--
                    needsMore = true
                }
                val isDown = activePointers.values.any { it.key.spec.id == k.spec.id } ||
                    (pinnedPressedKeyId != null && pinnedPressedKeyId == k.spec.id) ||
                    k.ghostHoldFrames > 0
                val targetPress = if (isDown) 1f else 0f

                // 2nd-order underdamped mechanical spring: crisp bottom-out + lively upward overshoot bounce on release!
                val stiffness = if (targetPress > k.pressProgress) 0.54f else 0.31f
                val damping = if (targetPress > k.pressProgress) 0.62f else 0.68f
                val accel = (targetPress - k.pressProgress) * stiffness
                k.pressVelocity = (k.pressVelocity + accel) * damping
                k.pressProgress = (k.pressProgress + k.pressVelocity).coerceIn(-0.14f, 1.08f)
                if (abs(targetPress - k.pressProgress) > 0.006f || abs(k.pressVelocity) > 0.006f) {
                    needsMore = true
                } else {
                    k.pressProgress = targetPress
                    k.pressVelocity = 0f
                }

                // Lateral mechanical lever pendulum swing
                if (k.swingAmp > 0.015f) {
                    k.swingPhase += 0.64f
                    k.swingAmp *= 0.84f
                    needsMore = true
                } else {
                    k.swingAmp = 0f
                }

                if (abs(k.swipeLiftProgress) > 0.01f) {
                    k.swipeLiftProgress *= 0.72f
                    needsMore = true
                } else {
                    k.swipeLiftProgress = 0f
                }
            }

            // Track Spacebar downward compression on the under-spacebar stamped spring clamps!
            val spaceKey = laidOutKeys.firstOrNull { it.spec.action == KeyAction.SPACE }
            val targetCompress = (spaceKey?.pressProgress ?: 0f).coerceIn(-0.12f, 1.0f) * dp(3.8f)
            if (abs(targetCompress - carriageCompressPx) > 0.05f) {
                carriageCompressPx += (targetCompress - carriageCompressPx) * 0.55f
                needsMore = true
            } else {
                carriageCompressPx = targetCompress
            }

            // Release ghost-triggered steel shafts smoothly when no active hold remains
            var anyGhostHeld = false
            for (k in laidOutKeys) {
                if (k.ghostHoldFrames > 0) {
                    anyGhostHeld = true
                    break
                }
            }
            if (!anyGhostHeld && activePointers.isEmpty() && pinnedPressedKeyId == null) {
                for (i in 0 until shaftCount) rodTargets[i] = 0f
            }

            // Animate 19 steel draw-link shafts (positive Y = downward pull exposing top dark slot cavity!)
            for (i in 0 until shaftCount) {
                val rd = rodTargets[i] - rodOffsets[i]
                if (abs(rd) > 0.08f) {
                    rodOffsets[i] += rd * (if (rodTargets[i] > rodOffsets[i]) 0.60f else 0.30f)
                    needsMore = true
                } else {
                    rodOffsets[i] = rodTargets[i]
                }
                if (rodGlint[i] > 0.01f) {
                    rodGlint[i] *= 0.80f
                    needsMore = true
                } else {
                    rodGlint[i] = 0f
                }
            }

            // Animate spacebar mechanical carriage bracket glide
            val cd = carriageSlideTargetPx - carriageSlidePx
            if (abs(cd) > 0.1f) {
                carriageSlidePx += cd * 0.38f
                needsMore = true
            } else {
                carriageSlidePx = carriageSlideTargetPx
            }

            invalidate()
            if (needsMore) {
                postOnAnimation(this)
            } else {
                animationRunning = false
            }
        }
    }

    private fun kickAnimation() {
        if (!animationRunning) {
            animationRunning = true
            postOnAnimation(animFrameRunnable)
        }
    }

    fun applyConfig(
        palette: TypewriterPalette,
        mode: InputMode,
        page: KeyboardPage,
        shift: ShiftState,
        showNumberRow: Boolean,
        showSecondaryHints: Boolean,
        heightScale: Float,
        oneHandedMode: OneHandedMode
    ) {
        val pageOrModeChanged = this.inputMode != mode || this.keyboardPage != page
        val layoutChanged = pageOrModeChanged ||
            this.showNumberRow != showNumberRow ||
            this.heightScale != heightScale ||
            this.oneHandedMode != oneHandedMode
        this.palette = palette
        this.inputMode = mode
        this.keyboardPage = page
        this.shiftState = shift
        this.showNumberRow = showNumberRow
        this.showSecondaryHints = showSecondaryHints
        this.heightScale = heightScale
        this.oneHandedMode = oneHandedMode
        if (layoutChanged) {
            requestLayout()
            if (width > 0 && height > 0) {
                computeLayout(width, height)
                if (pageOrModeChanged) triggerPageWave()
            }
        }
        invalidate()
    }

    /**
     * Staggered column-by-column mechanical basket-shift wave on 123/ABC/mode switches (Video 1 00:07 & 00:16).
     */
    fun triggerPageWave() {
        val w = width.toFloat().coerceAtLeast(1f)
        for (k in laidOutKeys) {
            val colNorm = (k.visualRect.centerX() / w).coerceIn(0f, 1f)
            k.waveDelayFrames = (colNorm * 7f).toInt() + 1
            k.swingDir = if (colNorm < 0.5f) -1f else 1f
        }
        kickAnimation()
    }

    /**
     * Autonomously strikes a physical keycap + snaps its steel rod for Haunted Ghost Typewriter mode (Video 2).
     */
    fun pulseGhostKey(char: Char) {
        val targetId = when (char) {
            ' ' -> "k_space"
            '\n', '\r' -> "k_enter"
            '\b' -> "k_backspace"
            else -> {
                val upper = char.uppercaseChar()
                if (upper in 'A'..'Z') "k_$upper" else null
            }
        }
        val key = if (targetId != null) {
            laidOutKeys.firstOrNull { it.spec.id == targetId || (targetId == "k_space" && it.spec.action == KeyAction.SPACE) || (targetId == "k_enter" && it.spec.action == KeyAction.ENTER) }
        } else {
            // For CJK/punctuation characters in Ghost Mode, pick a deterministic mechanical letter keycap so keys visibly dance!
            val letters = laidOutKeys.filter { it.spec.action == KeyAction.CHAR || it.spec.action == KeyAction.T9_DIGIT }
            if (letters.isNotEmpty()) letters[abs(char.code) % letters.size] else null
        } ?: return

        key.ghostHoldFrames = 5
        key.pressVelocity = 0.45f
        key.swingAmp = 0.85f
        key.swingPhase = 0f
        key.swingDir = if (key.visualRect.centerX() < width * 0.5f) -1f else 1f
        for (r in key.linkedRods) {
            if (r in 0 until shaftCount) {
                rodTargets[r] = dp(5.2f)  // Downward draw-link pull!
                rodGlint[r] = 0.85f
            }
        }
        kickAnimation()
    }

    fun setNextLetterBoosts(boosts: Map<Char, Float>) {
        this.nextLetterBoosts = boosts
    }

    fun setT9SyllableFilters(syllables: List<String>, selected: String?) {
        this.t9Syllables = syllables
        this.selectedT9Syllable = selected
        if (width > 0 && height > 0 && inputMode.isT9) {
            computeT9FilterRects()
        }
        invalidate()
    }

    /**
     * Deterministically depresses a keycap + pulls its linked steel draw-link downward (for live demo & screenshots).
     */
    fun setPinnedPressedKey(keyId: String?) {
        pinnedPressedKeyId = keyId
        for (i in 0 until shaftCount) {
            rodTargets[i] = 0f
            rodOffsets[i] = 0f
            rodGlint[i] = 0f
        }
        for (k in laidOutKeys) {
            if (keyId != null && k.spec.id == keyId) {
                k.pressProgress = 1f
                for (r in k.linkedRods) {
                    if (r in 0 until shaftCount) {
                        rodTargets[r] = dp(5.2f)
                        rodOffsets[r] = dp(5.2f)
                        rodGlint[r] = 0.7f
                    }
                }
            } else {
                k.pressProgress = 0f
            }
        }
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val extraNumberRow = if (showNumberRow && keyboardPage == KeyboardPage.MAIN && !inputMode.isT9) dp(46f) else 0f
        // Proportions tuned to match the reference mechanical typewriter gracefully on modern phones
        val baseHeight = dp(312f) * heightScale + extraNumberRow
        val h = resolveSize(baseHeight.toInt(), heightMeasureSpec)
        setMeasuredDimension(w, h)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        computeLayout(w, h)
    }

    private fun computeLayout(w: Int, h: Int) {
        laidOutKeys.clear()
        if (w <= 0 || h <= 0) return

        val outerPad = dp(6f)
        val effectiveWidth = when (oneHandedMode) {
            OneHandedMode.FULL -> w - outerPad * 2f
            OneHandedMode.LEFT, OneHandedMode.RIGHT -> (w - outerPad * 2f) * 0.84f
        }
        keyboardContentLeft = when (oneHandedMode) {
            OneHandedMode.FULL, OneHandedMode.LEFT -> outerPad
            OneHandedMode.RIGHT -> w - outerPad - effectiveWidth
        }
        keyboardContentRight = keyboardContentLeft + effectiveWidth

        // Top mechanical comb-slot bay (15 inner comb slots at 1.5..8.5*colStep + 4 outer flank shafts at 0.5, 1.0, 9.0, 9.5!)
        slotBayTop = dp(8f)
        slotBayBottom = slotBayTop + dp(28f)

        // Reserve bottom space for under-spacebar carriage brackets (~24dp) + Globe/Mic utility bar (~48dp)
        val bottomUtilityHeight = dp(48f)
        val underSpaceBay = dp(24f)
        val keyAreaTop = slotBayBottom + dp(4f)
        val keyAreaBottom = h - bottomUtilityHeight - underSpaceBay
        keysBottomY = keyAreaBottom

        val rows = KeyboardLayouts.rowsFor(inputMode, keyboardPage, showNumberRow)
        val rowCount = rows.size
        val rowHeight = (keyAreaBottom - keyAreaTop) / rowCount

        // In Retro 9-Key T9 mode, reserve left column (~17% width) for Pinyin syllable filter chips
        val t9FilterWidth = if (inputMode.isT9 && keyboardPage == KeyboardPage.MAIN) effectiveWidth * 0.17f else 0f
        val rowAreaLeft = keyboardContentLeft + t9FilterWidth
        val rowAreaWidth = effectiveWidth - t9FilterWidth
        val colStep = rowAreaWidth / 10f

        // Exact 19 vertical mechanical shafts aligned 1:1 with the sacred 10-column grid (0.5, 1.0, 1.5, ..., 9.5)
        for (i in 0 until shaftCount) {
            rodX[i] = rowAreaLeft + (0.5f + i * 0.5f) * colStep
        }

        // Sacred Uniform Diameter D for ALL circular keys AND uniform height H = D for ALL stadium pills!
        val uniformD = min(colStep * 0.892f, rowHeight * 0.885f)
        val halfD = uniformD * 0.5f
        val gap = (colStep - uniformD).coerceAtLeast(dp(3.0f))
        val leftEdgeL0 = rowAreaLeft + 0.5f * colStep - halfD
        val rightEdgeR0 = rowAreaLeft + 9.5f * colStep + halfD

        // Track row center Ys for machined clevis collar placement
        row1CenterY = keyAreaTop + 0.5f * rowHeight
        row2CenterY = keyAreaTop + min(1.5f, rowCount - 0.5f) * rowHeight
        row3CenterY = keyAreaTop + min(2.5f, rowCount - 0.5f) * rowHeight
        row4CenterY = keyAreaTop + (rowCount - 0.5f) * rowHeight

        val isStandardGrid = !inputMode.isT9 || keyboardPage != KeyboardPage.MAIN

        for (rIdx in rows.indices) {
            val row = rows[rIdx]
            val rowTop = keyAreaTop + rIdx * rowHeight
            val rowBottom = rowTop + rowHeight
            val cy = (rowTop + rowBottom) * 0.5f

            if (isStandardGrid && row.size == 10 && row.all { it.shape == KeyShape.CIRCLE }) {
                // 10-key circular row (Number Row, Q..P, Symbols R1/R2)
                for (cIdx in row.indices) {
                    val spec = row[cIdx]
                    val cx = rowAreaLeft + (cIdx + 0.5f) * colStep
                    val vis = RectF(cx - halfD, cy - halfD, cx + halfD, cy + halfD)
                    val hit = RectF(rowAreaLeft + cIdx * colStep, rowTop, rowAreaLeft + (cIdx + 1) * colStep, rowBottom)
                    laidOutKeys.add(LaidOutKey(spec, rIdx, vis, hit, findLinkedRods(cx)))
                }
            } else if (isStandardGrid && row.size == 9 && row.all { it.shape == KeyShape.CIRCLE }) {
                // 9-key staggered circular row (A..L): centers at 1.0, 2.0, ..., 9.0 * colStep
                for (cIdx in row.indices) {
                    val spec = row[cIdx]
                    val cx = rowAreaLeft + (cIdx + 1.0f) * colStep
                    val vis = RectF(cx - halfD, cy - halfD, cx + halfD, cy + halfD)
                    val hitLeft = if (cIdx == 0) rowAreaLeft else rowAreaLeft + (cIdx + 0.5f) * colStep
                    val hitRight = if (cIdx == row.lastIndex) rowAreaLeft + rowAreaWidth else rowAreaLeft + (cIdx + 1.5f) * colStep
                    laidOutKeys.add(LaidOutKey(spec, rIdx, vis, RectF(hitLeft, rowTop, hitRight, rowBottom), findLinkedRods(cx)))
                }
            } else if (isStandardGrid && row.size == 9 && row.first().shape == KeyShape.STADIUM_PILL && row.last().shape == KeyShape.STADIUM_PILL) {
                // Row 3 (⇧ / #+=, 7 circular keys Z..M aligned directly under S..K at 2.0..8.0, ⌫ Red Delete!)
                val zLeft = rowAreaLeft + 2.0f * colStep - halfD
                val mRight = rowAreaLeft + 8.0f * colStep + halfD
                // Left Modifier Pill (⇧ or #+=): aligns flush with Q.left, exact same height D!
                val leftSpec = row[0]
                val leftPillVis = RectF(leftEdgeL0, cy - halfD, zLeft - gap, cy + halfD)
                val leftPillHit = RectF(rowAreaLeft, rowTop, rowAreaLeft + 1.5f * colStep, rowBottom)
                laidOutKeys.add(LaidOutKey(leftSpec, rIdx, leftPillVis, leftPillHit, intArrayOf(0, 1)))

                // 7 Middle Circles (Z..M): IDENTICAL diameter D, 100% vertically aligned under S..K!
                for (mIdx in 0 until 7) {
                    val spec = row[mIdx + 1]
                    val cx = rowAreaLeft + (mIdx + 2.0f) * colStep
                    val vis = RectF(cx - halfD, cy - halfD, cx + halfD, cy + halfD)
                    val hit = RectF(rowAreaLeft + (mIdx + 1.5f) * colStep, rowTop, rowAreaLeft + (mIdx + 2.5f) * colStep, rowBottom)
                    laidOutKeys.add(LaidOutKey(spec, rIdx, vis, hit, findLinkedRods(cx)))
                }

                // Right Red Delete Pill (⌫): exact mirror of ⇧, flush with P.right, exact same height D!
                val rightSpec = row[8]
                val rightPillVis = RectF(mRight + gap, cy - halfD, rightEdgeR0, cy + halfD)
                val rightPillHit = RectF(rowAreaLeft + 8.5f * colStep, rowTop, rowAreaLeft + rowAreaWidth, rowBottom)
                laidOutKeys.add(LaidOutKey(rightSpec, rIdx, rightPillVis, rightPillHit, intArrayOf(17, 18)))
            } else if (isStandardGrid && row.size == 4 && row[2].action == KeyAction.SPACE) {
                // Row 4 (123, 😊 aligned under S & Z, Spacebar from X.left to 6.72, Return flush with P.right — ALL height D!)
                val zLeft = rowAreaLeft + 2.0f * colStep - halfD
                val emojiCx = rowAreaLeft + 2.0f * colStep
                val spaceLeft = rowAreaLeft + 3.0f * colStep - halfD
                val spaceRight = rowAreaLeft + 6.74f * colStep
                val enterLeft = spaceRight + gap

                // 123 / ABC pill: exact same [L0 .. zLeft - gap] & height D as Shift directly above!
                laidOutKeys.add(
                    LaidOutKey(
                        row[0], rIdx,
                        RectF(leftEdgeL0, cy - halfD, zLeft - gap, cy + halfD),
                        RectF(rowAreaLeft, rowTop, rowAreaLeft + 1.5f * colStep, rowBottom),
                        intArrayOf(0, 1)
                    )
                )
                // 😊 circular key: exact diameter D, aligned 100% vertically beneath S and Z!
                laidOutKeys.add(
                    LaidOutKey(
                        row[1], rIdx,
                        RectF(emojiCx - halfD, cy - halfD, emojiCx + halfD, cy + halfD),
                        RectF(rowAreaLeft + 1.5f * colStep, rowTop, rowAreaLeft + 2.5f * colStep, rowBottom),
                        findLinkedRods(emojiCx)
                    )
                )
                // Spacebar: exact height D, spans cleanly from X.left to 6.74*colStep!
                val spVis = RectF(spaceLeft, cy - halfD, spaceRight, cy + halfD)
                spacebarVisualRect = RectF(spVis)
                laidOutKeys.add(
                    LaidOutKey(
                        row[2], rIdx,
                        spVis,
                        RectF(rowAreaLeft + 2.5f * colStep, rowTop, spaceRight + gap * 0.5f, rowBottom),
                        intArrayOf(5, 7, 11, 13)
                    )
                )
                // Return key (⏎): exact height D, flush right with ⌫ and P!
                laidOutKeys.add(
                    LaidOutKey(
                        row[3], rIdx,
                        RectF(enterLeft, cy - halfD, rightEdgeR0, cy + halfD),
                        RectF(spaceRight + gap * 0.5f, rowTop, rowAreaLeft + rowAreaWidth, rowBottom),
                        intArrayOf(15, 17, 18)
                    )
                )
            } else {
                // Retro 9-Key T9 Cash-Register Layout
                val totalWeight = row.sumOf { it.weight.toDouble() }.toFloat()
                var cursorX = rowAreaLeft
                val vGap = max(dp(3.5f), (rowHeight - uniformD) * 0.5f)
                for (cIdx in row.indices) {
                    val spec = row[cIdx]
                    val cellW = rowAreaWidth * (spec.weight / totalWeight)
                    val cx = cursorX + cellW * 0.5f
                    val hit = RectF(cursorX, rowTop, cursorX + cellW, rowBottom)

                    val vis = when (spec.shape) {
                        KeyShape.CIRCLE -> {
                            val d = min(cellW - dp(3.5f), uniformD)
                            val rad = d * 0.5f
                            RectF(cx - rad, cy - rad, cx + rad, cy + rad)
                        }
                        KeyShape.STADIUM_PILL -> {
                            val hPad = dp(3.2f)
                            val pillH = min(rowHeight - vGap * 1.2f, uniformD)
                            RectF(cursorX + hPad, cy - pillH * 0.5f, cursorX + cellW - hPad, cy + pillH * 0.5f)
                        }
                        KeyShape.ROUNDED_SQUARE -> {
                            val hPad = dp(4.0f)
                            val vPad = dp(3.8f)
                            RectF(cursorX + hPad, rowTop + vPad, cursorX + cellW - hPad, rowBottom - vPad)
                        }
                    }

                    if (spec.action == KeyAction.SPACE) {
                        spacebarVisualRect = RectF(vis)
                    }
                    laidOutKeys.add(LaidOutKey(spec, rIdx, vis, hit, findLinkedRods(cx)))
                    cursorX += cellW
                }
            }
        }

        if (inputMode.isT9 && keyboardPage == KeyboardPage.MAIN) {
            computeT9FilterRects()
        } else {
            t9FilterRects.clear()
        }

        // Bottom Utility Bar (Globe left, Mode badge center, Mic right)
        val utilTop = h - bottomUtilityHeight
        val utilCy = utilTop + bottomUtilityHeight * 0.48f
        val iconTouchR = dp(24f)
        globeRect.set(
            keyboardContentLeft + dp(18f) - iconTouchR,
            utilCy - iconTouchR,
            keyboardContentLeft + dp(18f) + iconTouchR,
            utilCy + iconTouchR
        )
        micRect.set(
            keyboardContentRight - dp(18f) - iconTouchR,
            utilCy - iconTouchR,
            keyboardContentRight - dp(18f) + iconTouchR,
            utilCy + iconTouchR
        )
        modeBadgeRect.set(
            (keyboardContentLeft + keyboardContentRight) * 0.5f - dp(68f),
            utilCy - dp(16f),
            (keyboardContentLeft + keyboardContentRight) * 0.5f + dp(68f),
            utilCy + dp(16f)
        )

        // Re-apply pinned pressed key state if active
        if (pinnedPressedKeyId != null) {
            setPinnedPressedKey(pinnedPressedKeyId)
        }
    }

    private fun computeT9FilterRects() {
        t9FilterRects.clear()
        val effectiveWidth = keyboardContentRight - keyboardContentLeft
        val colRight = keyboardContentLeft + effectiveWidth * 0.162f
        val colLeft = keyboardContentLeft + dp(3f)
        val top = slotBayBottom + dp(6f)
        val bottom = keysBottomY - dp(6f)
        val chips = t9Syllables.ifEmpty { listOf("，", "。", "？", "！") }.take(5)
        val chipH = (bottom - top) / chips.size.coerceAtLeast(1)
        chips.forEachIndexed { idx, syl ->
            t9FilterRects.add(
                syl to RectF(colLeft, top + idx * chipH + dp(2f), colRight, top + (idx + 1) * chipH - dp(2f))
            )
        }
    }

    private fun findLinkedRods(cx: Float): IntArray {
        var bestIdx = 0
        var bestDist = Float.MAX_VALUE
        for (i in 0 until shaftCount) {
            val d = abs(rodX[i] - cx)
            if (d < bestDist) {
                bestDist = d
                bestIdx = i
            }
        }
        return intArrayOf(bestIdx)
    }

    // ==================== RENDERING ====================

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val sprites = pbr.spritesFor(palette)

        // 1. Real bead-blasted anodized aluminum micro-grain chassis + subtle studio top-left softbox gradient
        fillPaint.alpha = 255
        fillPaint.shader = sprites.chassisGrainShader
        canvas.drawRect(0f, 0f, w, h, fillPaint)
        fillPaint.shader = LinearGradient(
            0f, 0f, w * 0.35f, h,
            intArrayOf(
                if (palette.isDark) 0x26FFFFFF else 0x33FFFFFF,
                0x00000000,
                if (palette.isDark) 0x45000000 else 0x18151B26
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, fillPaint)
        fillPaint.shader = null

        // 2. Real Nano Banana CNC-milled comb slots + brushed stainless-steel typebar rods
        drawMechanicalTypebarsAndSlots(canvas, sprites)

        // 3. Real stamped stainless-steel spring U-bracket carriage clamps beneath Spacebar (slides with cursor!)
        drawUnderSpacebarCarriage(canvas, sprites)

        // 4. T9 Left Syllable Filter Column (when in Retro 9-Key mode)
        if (inputMode.isT9 && keyboardPage == KeyboardPage.MAIN) {
            drawT9SyllableColumn(canvas)
        }

        // 5. Photorealistic PBR Acrylic & Rolled-Chrome Keycaps (resting first, depressed cleanly on top)
        for (k in laidOutKeys) {
            if (k.pressProgress <= 0.05f) drawKeycap(canvas, k, sprites)
        }
        for (k in laidOutKeys) {
            if (k.pressProgress > 0.05f) drawKeycap(canvas, k, sprites)
        }

        // 6. Bottom Minimalist Utility Bar (Globe 🌐, Subtle Mode Pill, Mic 🎤)
        drawBottomUtilityBar(canvas)
    }

    private fun drawMechanicalTypebarsAndSlots(canvas: Canvas, sprites: PbrAssetPack.ThemeSprites) {
        val slotW = dp(7.4f)
        val slotH = dp(21.5f)
        val rodW = dp(4.1f)
        val rodBottomY = keysBottomY - dp(3f)

        // 19 Exact Vertical Shafts aligned 1:1 behind every key column!
        // Indices 2..16 (15 shafts: 1.5..8.5 * colStep) emerge from the 15 CNC comb slots at the top.
        // Indices 0, 1 (Q, A / Shift / 123) and 17, 18 (L, P / Delete / Enter) are flank guide shafts with clevis lugs.
        val isT9 = inputMode.isT9 && keyboardPage == KeyboardPage.MAIN
        for (i in 0 until shaftCount) {
            if (isT9 && i < 2) continue
            val rx = rodX[i]
            val pullDown = rodOffsets[i] // positive Y = downward draw-link pull!
            val isInnerCombSlot = i in 2..16

            if (isInnerCombSlot) {
                val sLeft = rx - slotW * 0.5f
                val sTop = slotBayTop - dp(1.5f)
                val sRight = rx + slotW * 0.5f
                val sBottom = sTop + slotH

                // Real Nano Banana CNC-chamfered dark vertical slot sprite
                reusableRect.set(sLeft, sTop, sRight, sBottom)
                spritePaint.alpha = 255
                canvas.drawBitmap(sprites.slotUnit, null, reusableRect, spritePaint)

                // Draw-link steel rod slides DOWNWARD inside the dark comb slot when its key is pressed (Video 2 60fps!)
                val rodStartY = (sTop + dp(4.2f) + pullDown).coerceIn(sTop + dp(2.0f), sBottom - dp(4.0f))
                drawSteelRod(canvas, sprites, rx, rodStartY, rodBottomY, rodW)

                // Subtle specular micro-glint on the curved hook head inside the slot
                if (rodGlint[i] > 0.05f) {
                    fillPaint.shader = null
                    fillPaint.color = adjustAlpha(palette.slotGlintColor, (rodGlint[i] * 145).toInt())
                    canvas.drawCircle(rx, rodStartY + dp(1.5f), dp(1.8f), fillPaint)
                }

                // Miniature machined clevis collars & coiled return spring rings visible between rows (matches Video 2!)
                if (i % 2 == 1) {
                    drawClevisCollar(canvas, rx, (row2CenterY + row3CenterY) * 0.5f + pullDown * 0.65f, rodW * 1.45f)
                }
                if (i == 5 || i == 11) {
                    drawMicroCoilSpring(canvas, rx, (row3CenterY + row4CenterY) * 0.5f + pullDown * 0.5f, rodW * 1.35f)
                }
            } else {
                // Outer flank linkage shafts (Q/A/Shift/123 on left, L/P/Delete/Enter on right)
                val topY = (if (i == 0 || i == 18) row1CenterY else row2CenterY - dp(6f)) + pullDown * 0.7f
                drawSteelRod(canvas, sprites, rx, topY, rodBottomY - dp(4f), rodW * 0.92f)
                drawClevisCollar(canvas, rx, row2CenterY + pullDown * 0.65f, rodW * 1.55f)
            }
        }
    }

    private fun drawClevisCollar(canvas: Canvas, cx: Float, cy: Float, w: Float) {
        val h = dp(4.2f)
        fillPaint.shader = null
        fillPaint.color = adjustAlpha(palette.rodShadowEdge, 195)
        reusableRect.set(cx - w * 0.5f, cy - h * 0.5f, cx + w * 0.5f, cy + h * 0.5f)
        canvas.drawRoundRect(reusableRect, dp(1.4f), dp(1.4f), fillPaint)
        fillPaint.color = adjustAlpha(palette.rodHighlight, 165)
        canvas.drawRect(cx - w * 0.35f, cy - dp(0.7f), cx + w * 0.35f, cy + dp(0.7f), fillPaint)
    }

    private fun drawMicroCoilSpring(canvas: Canvas, cx: Float, cy: Float, w: Float) {
        strokePaint.color = if (palette.isDark) 0xFFB89E68.toInt() else 0xFF5A606A.toInt()
        strokePaint.strokeWidth = dp(1.05f)
        val half = w * 0.55f
        for (k in -2..2) {
            val y = cy + k * dp(2.1f)
            canvas.drawLine(cx - half, y - dp(0.6f), cx + half, y + dp(0.6f), strokePaint)
        }
    }

    private fun drawSteelRod(
        canvas: Canvas,
        sprites: PbrAssetPack.ThemeSprites,
        centerX: Float,
        topY: Float,
        bottomY: Float,
        width: Float
    ) {
        if (bottomY <= topY) return
        val half = width * 0.5f

        // Soft diffused directional cast drop-shadow onto the bead-blasted aluminum chassis
        fillPaint.shader = null
        fillPaint.color = adjustAlpha(palette.rodCastShadow, if (palette.isDark) 135 else 66)
        reusableRect.set(centerX - half + dp(2.2f), topY + dp(2.6f), centerX + half + dp(3.0f), bottomY + dp(3.0f))
        canvas.drawRoundRect(reusableRect, half, half, fillPaint)

        // Real Nano Banana cylindrical brushed stainless-steel (or champagne-brass) wire rod sprite
        reusableRect.set(centerX - half, topY, centerX + half, bottomY)
        spritePaint.alpha = 255
        canvas.drawBitmap(sprites.rod, null, reusableRect, spritePaint)
    }

    private fun drawUnderSpacebarCarriage(canvas: Canvas, sprites: PbrAssetPack.ThemeSprites) {
        if (spacebarVisualRect.isEmpty) return
        // Compresses downward when Spacebar is pressed + glides horizontally during cursor drag!
        val baseY = spacebarVisualRect.bottom - dp(8.5f) + carriageCompressPx
        val spW = spacebarVisualRect.width()
        val spLeft = spacebarVisualRect.left + carriageSlidePx

        // Two real Nano Banana stamped stainless-steel U-bracket spring clamps (with contoured softbox shadows baked in!)
        val clampW = (spW * 0.36f).coerceIn(dp(52f), dp(74f))
        val clampH = clampW * (sprites.carriageClamp.height.toFloat() / sprites.carriageClamp.width.toFloat())
        val leftCx = spLeft + spW * 0.22f
        val rightCx = spLeft + spW * 0.78f

        for (cx in floatArrayOf(leftCx, rightCx)) {
            reusableRect.set(cx - clampW * 0.5f, baseY, cx + clampW * 0.5f, baseY + clampH)
            spritePaint.alpha = 255
            canvas.drawBitmap(sprites.carriageClamp, null, reusableRect, spritePaint)
        }
    }

    private fun drawKeycap(canvas: Canvas, key: LaidOutKey, sprites: PbrAssetPack.ThemeSprites) {
        val p = key.pressProgress.coerceIn(0f, 1f)
        val lift = key.swipeLiftProgress
        val spec = key.spec

        // Physical key travel: +5.0dp drop, authentic 0.935x perspective depth shrinkage (Video 2 60fps!),
        // + upward overshoot micro-pop on release + subtle lateral pendulum swing!
        val rawP = key.pressProgress
        val dropY = rawP * dp(5.0f) - lift * dp(3.0f)
        val swingDx = kotlin.math.sin(key.swingPhase.toDouble()).toFloat() * key.swingAmp * dp(1.45f) * key.swingDir
        val scale = (1f - rawP * 0.065f).coerceIn(0.925f, 1.015f)

        val cx = key.visualRect.centerX() + swingDx
        val cy = key.visualRect.centerY() + dropY
        val halfW = key.visualRect.width() * 0.5f * scale
        val halfH = key.visualRect.height() * 0.5f * scale
        val rect = RectF(cx - halfW, cy - halfH, cx + halfW, cy + halfH)

        // Render photorealistic Nano Banana PBR keycap + pre-baked multi-radius Gaussian softbox shadow
        when (spec.shape) {
            KeyShape.CIRCLE -> {
                pbr.drawCircleKey(canvas, rect, sprites, spec.isAccentRed, p, palette.isDark)
            }
            KeyShape.STADIUM_PILL -> {
                pbr.drawPillKey(canvas, rect, sprites, spec.isAccentRed, p, palette.isDark)
            }
            KeyShape.ROUNDED_SQUARE -> {
                pbr.drawRoundedSquareKey(canvas, rect, sprites, p, palette.isDark)
            }
        }

        // Inner acrylic dish bounds for pad-printed typography / crisp vector legends
        val bezelInset = dp(3.8f) * scale
        val innerRect = RectF(
            rect.left + bezelInset,
            rect.top + bezelInset,
            rect.right - bezelInset,
            rect.bottom - bezelInset
        )
        drawKeyLegendOrIcon(canvas, spec, innerRect, p)
    }

    private fun drawKeyLegendOrIcon(canvas: Canvas, spec: KeySpec, r: RectF, pressProgress: Float) {
        val cx = r.centerX()
        val cy = r.centerY()
        val iconColor = if (spec.isAccentRed) palette.accentIcon
        else lerpColor(palette.keyLegend, palette.keyLegendPressed, pressProgress)

        when (spec.action) {
            KeyAction.SHIFT -> {
                drawShiftArrowIcon(canvas, cx, cy, r.height() * 0.31f, iconColor)
                // Tiny glowing mechanical LED indicator when Shift/Caps is active
                if (shiftState != ShiftState.OFF) {
                    fillPaint.color = palette.capsLedActive
                    val ledR = if (shiftState == ShiftState.LOCKED) dp(2.7f) else dp(2.0f)
                    canvas.drawCircle(r.right - dp(7f), r.top + dp(6.5f), ledR, fillPaint)
                }
            }
            KeyAction.BACKSPACE -> {
                // Compact, well-balanced Braun delete tag icon with generous red acrylic breathing room (Video 2!)
                drawBackspaceVectorIcon(canvas, cx, cy, r.height() * 0.28f, iconColor)
            }
            KeyAction.EMOJI_PANEL -> {
                drawSmileyVectorIcon(canvas, cx, cy, r.height() * 0.32f, iconColor)
            }
            KeyAction.ENTER -> {
                drawReturnVectorIcon(canvas, cx, cy, r.height() * 0.31f, iconColor)
            }
            KeyAction.SPACE -> {
                // Keep ultra-clean unmarked porcelain spacebar matching the reference image!
            }
            KeyAction.T9_DIGIT -> {
                // Cash-register T9 key: crisp digit top + serif ABC letters center
                subLegendPaint.color = palette.keyHintText
                subLegendPaint.textSize = dp(9.5f)
                canvas.drawText(spec.subLabel, cx, r.top + dp(12f), subLegendPaint)

                legendPaint.color = iconColor
                legendPaint.textSize = dp(15.5f)
                val fm = legendPaint.fontMetrics
                canvas.drawText(spec.label, cx, cy + dp(4f) - (fm.ascent + fm.descent) * 0.5f, legendPaint)
            }
            else -> {
                val text = when {
                    spec.action == KeyAction.CHAR && !inputMode.isChinese && shiftState == ShiftState.OFF -> {
                        // Classic typewriter keycaps always print uppercase serif legends like the reference image!
                        spec.label.uppercase()
                    }
                    else -> spec.label
                }
                legendPaint.color = iconColor
                legendPaint.textSize = when {
                    text.length >= 3 -> dp(14.5f)
                    text.length == 2 -> dp(15.5f)
                    else -> (r.height() * 0.54f).coerceIn(dp(15f), dp(22f))
                }
                // Subtle acrylic pad-printed micro-bevel under legend for tactile realism
                val fm = legendPaint.fontMetrics
                val baseline = cy - (fm.ascent + fm.descent) * 0.5f
                val isLightCap = !palette.isDark && palette !== TypewriterTheme.RemingtonNoir && !spec.isAccentRed
                legendPaint.color = if (isLightCap) 0x88FFFFFF.toInt() else 0x66000000
                canvas.drawText(text, cx, baseline + dp(0.75f), legendPaint)

                legendPaint.color = iconColor
                canvas.drawText(text, cx, baseline, legendPaint)

                // Optional subtle top-right secondary swipe-up hint
                if (showSecondaryHints && spec.subLabel.isNotEmpty() && spec.shape == KeyShape.CIRCLE) {
                    subLegendPaint.color = palette.keyHintText
                    subLegendPaint.textSize = dp(8.2f)
                    canvas.drawText(spec.subLabel, cx + r.width() * 0.25f, r.top + dp(8.5f), subLegendPaint)
                }
            }
        }
    }

    private fun drawShiftArrowIcon(canvas: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
        reusablePath.reset()
        reusablePath.moveTo(cx, cy - s)
        reusablePath.lineTo(cx + s * 0.92f, cy + s * 0.02f)
        reusablePath.lineTo(cx + s * 0.42f, cy + s * 0.02f)
        reusablePath.lineTo(cx + s * 0.42f, cy + s * 0.88f)
        reusablePath.lineTo(cx - s * 0.42f, cy + s * 0.88f)
        reusablePath.lineTo(cx - s * 0.42f, cy + s * 0.02f)
        reusablePath.lineTo(cx - s * 0.92f, cy + s * 0.02f)
        reusablePath.close()

        if (shiftState == ShiftState.LOCKED) {
            fillPaint.color = color
            canvas.drawPath(reusablePath, fillPaint)
        } else {
            strokePaint.color = color
            strokePaint.strokeWidth = dp(1.75f)
            strokePaint.strokeJoin = Paint.Join.ROUND
            strokePaint.strokeCap = Paint.Cap.ROUND
            canvas.drawPath(reusablePath, strokePaint)
        }
    }

    private fun drawBackspaceVectorIcon(canvas: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
        val w = s * 1.38f
        val h = s * 0.90f
        reusablePath.reset()
        reusablePath.moveTo(cx - w, cy)
        reusablePath.lineTo(cx - w * 0.36f, cy - h)
        reusablePath.lineTo(cx + w * 0.88f, cy - h)
        reusablePath.lineTo(cx + w * 0.88f, cy + h)
        reusablePath.lineTo(cx - w * 0.36f, cy + h)
        reusablePath.close()

        strokePaint.color = color
        strokePaint.strokeWidth = dp(1.60f)
        strokePaint.strokeJoin = Paint.Join.ROUND
        strokePaint.strokeCap = Paint.Cap.ROUND
        canvas.drawPath(reusablePath, strokePaint)

        // Compact crisp '×' inside tag
        val xc = cx + w * 0.24f
        val xr = s * 0.32f
        canvas.drawLine(xc - xr, cy - xr, xc + xr, cy + xr, strokePaint)
        canvas.drawLine(xc + xr, cy - xr, xc - xr, cy + xr, strokePaint)
    }

    private fun drawSmileyVectorIcon(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        strokePaint.color = color
        strokePaint.strokeWidth = dp(1.55f)
        strokePaint.strokeCap = Paint.Cap.ROUND
        canvas.drawCircle(cx, cy, r, strokePaint)

        fillPaint.color = color
        canvas.drawCircle(cx - r * 0.34f, cy - r * 0.16f, r * 0.12f, fillPaint)
        canvas.drawCircle(cx + r * 0.34f, cy - r * 0.16f, r * 0.12f, fillPaint)

        reusableRect.set(cx - r * 0.48f, cy - r * 0.32f, cx + r * 0.48f, cy + r * 0.52f)
        canvas.drawArc(reusableRect, 20f, 140f, false, strokePaint)
    }

    private fun drawReturnVectorIcon(canvas: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
        strokePaint.color = color
        strokePaint.strokeWidth = dp(1.85f)
        strokePaint.strokeJoin = Paint.Join.ROUND
        strokePaint.strokeCap = Paint.Cap.ROUND

        reusablePath.reset()
        reusablePath.moveTo(cx + s * 0.55f, cy - s * 0.68f)
        reusablePath.lineTo(cx + s * 1.15f, cy - s * 0.68f)
        reusablePath.lineTo(cx + s * 1.15f, cy + s * 0.35f)
        reusablePath.lineTo(cx - s * 1.05f, cy + s * 0.35f)
        canvas.drawPath(reusablePath, strokePaint)

        // Left arrowhead
        reusablePath.reset()
        reusablePath.moveTo(cx - s * 0.55f, cy - s * 0.15f)
        reusablePath.lineTo(cx - s * 1.12f, cy + s * 0.35f)
        reusablePath.lineTo(cx - s * 0.55f, cy + s * 0.85f)
        canvas.drawPath(reusablePath, strokePaint)
    }

    private fun drawT9SyllableColumn(canvas: Canvas) {
        for ((syl, rect) in t9FilterRects) {
            val active = syl == selectedT9Syllable
            fillPaint.color = if (active) palette.drawerChipActiveBg else palette.drawerChipBg
            canvas.drawRoundRect(rect, dp(9f), dp(9f), fillPaint)

            badgePaint.color = if (active) palette.drawerChipActiveText else palette.candidateText
            badgePaint.textSize = dp(13f)
            val fm = badgePaint.fontMetrics
            canvas.drawText(syl, rect.centerX(), rect.centerY() - (fm.ascent + fm.descent) * 0.5f, badgePaint)
        }
    }

    private fun drawBottomUtilityBar(canvas: Canvas) {
        // Left: Crisp Wireframe Globe Icon 🌐 (exact visual match to reference bottom-left)
        drawWireframeGlobe(canvas, globeRect.centerX(), globeRect.centerY(), dp(12.5f), palette.iconStroke)

        // Center: Subtle industrial mode pill (tap cycles 全拼/双拼/九宫格/EN)
        val badgeText = inputMode.badgeLabel
        badgePaint.color = palette.candidateMuted
        badgePaint.textSize = dp(11.5f)
        val fm = badgePaint.fontMetrics
        canvas.drawText(badgeText, modeBadgeRect.centerX(), modeBadgeRect.centerY() - (fm.ascent + fm.descent) * 0.5f, badgePaint)

        // Right: Crisp Wireframe Microphone Icon 🎤 (exact visual match to reference bottom-right)
        drawWireframeMic(canvas, micRect.centerX(), micRect.centerY(), dp(12.5f), palette.iconStroke)
    }

    private fun drawWireframeGlobe(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        strokePaint.color = color
        strokePaint.strokeWidth = dp(1.5f)
        strokePaint.strokeCap = Paint.Cap.ROUND
        canvas.drawCircle(cx, cy, r, strokePaint)
        // Central vertical meridian & elliptical meridians
        canvas.drawLine(cx, cy - r, cx, cy + r, strokePaint)
        reusableRect.set(cx - r * 0.52f, cy - r, cx + r * 0.52f, cy + r)
        canvas.drawOval(reusableRect, strokePaint)
        // Equator + latitude arcs
        canvas.drawLine(cx - r, cy, cx + r, cy, strokePaint)
        canvas.drawLine(cx - r * 0.85f, cy - r * 0.48f, cx + r * 0.85f, cy - r * 0.48f, strokePaint)
        canvas.drawLine(cx - r * 0.85f, cy + r * 0.48f, cx + r * 0.85f, cy + r * 0.48f, strokePaint)
    }

    private fun drawWireframeMic(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        strokePaint.color = color
        strokePaint.strokeWidth = dp(1.6f)
        strokePaint.strokeCap = Paint.Cap.ROUND
        // Mic capsule
        val capW = r * 0.42f
        val capH = r * 0.68f
        reusableRect.set(cx - capW, cy - capH - dp(1.5f), cx + capW, cy + capH * 0.45f)
        canvas.drawRoundRect(reusableRect, capW, capW, strokePaint)
        // Outer U-cradle arc
        reusableRect.set(cx - r * 0.68f, cy - r * 0.25f, cx + r * 0.68f, cy + r * 0.68f)
        canvas.drawArc(reusableRect, 0f, 180f, false, strokePaint)
        // Stand stem & base
        canvas.drawLine(cx, cy + r * 0.68f, cx, cy + r * 1.02f, strokePaint)
        canvas.drawLine(cx - r * 0.42f, cy + r * 1.02f, cx + r * 0.42f, cy + r * 1.02f, strokePaint)
    }

    // ==================== TOUCH & GESTURES ====================

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val actionMasked = event.actionMasked
        val idx = event.actionIndex
        val pointerId = event.getPointerId(idx)
        val x = event.getX(idx)
        val y = event.getY(idx)

        when (actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                // Check T9 syllable filters first
                if (inputMode.isT9 && keyboardPage == KeyboardPage.MAIN) {
                    for ((syl, rect) in t9FilterRects) {
                        if (rect.contains(x, y)) {
                            listener?.onT9SyllableFilterTap(syl)
                            return true
                        }
                    }
                }
                // Check bottom utility bar
                if (globeRect.contains(x, y)) {
                    activeUtilityDown = "globe"
                    globeLongPressFired = false
                    val r = Runnable {
                        globeLongPressFired = true
                        listener?.onGlobeLongPress()
                    }
                    globeLongPressRunnable = r
                    handler.postDelayed(r, 480L)
                    return true
                }
                if (modeBadgeRect.contains(x, y)) {
                    activeUtilityDown = "mode"
                    return true
                }
                if (micRect.contains(x, y)) {
                    activeUtilityDown = "mic"
                    return true
                }

                // Visual Circle, Invisible Rectangular + Dynamic Boost Hitbox lookup!
                val hitKey = findBestHitKey(x, y) ?: return true
                pinnedPressedKeyId = null
                val state = PointerState(hitKey, x, y, x)
                activePointers[pointerId] = state

                // Trigger DOWNWARD draw-link shaft pull + subtle lever swing + immediate sound/haptics!
                hitKey.swingAmp = 0.85f
                hitKey.swingPhase = 0f
                hitKey.swingDir = if (x >= hitKey.visualRect.centerX()) 1f else -1f
                for (r in hitKey.linkedRods) {
                    if (r in 0 until shaftCount) {
                        rodTargets[r] = dp(5.2f)
                        rodGlint[r] = 0.85f
                    }
                }
                listener?.onKeyPressFeedback(hitKey.spec)
                kickAnimation()

                if (hitKey.spec.action == KeyAction.BACKSPACE) {
                    startBackspaceRepeat(pointerId)
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                for (p in 0 until event.pointerCount) {
                    val pid = event.getPointerId(p)
                    val st = activePointers[pid] ?: continue
                    val px = event.getX(p)
                    val py = event.getY(p)
                    val dx = px - st.downX
                    val dy = py - st.downY

                    // Spacebar horizontal cursor trackpad with sliding mechanical carriage brackets!
                    if (st.key.spec.action == KeyAction.SPACE) {
                        if (!st.isSpaceTrackpad && abs(dx) > dp(14f)) {
                            st.isSpaceTrackpad = true
                        }
                        if (st.isSpaceTrackpad) {
                            val stepDx = px - st.lastX
                            st.spaceAccumPx += stepDx
                            carriageSlideTargetPx = (dx * 0.22f).coerceIn(-dp(22f), dp(22f))
                            val stepThreshold = dp(13f)
                            val steps = (st.spaceAccumPx / stepThreshold).toInt()
                            if (steps != 0) {
                                st.spaceAccumPx -= steps * stepThreshold
                                listener?.onSpaceCursorMove(steps)
                            }
                            kickAnimation()
                        }
                        st.lastX = px
                    } else if (st.key.spec.action == KeyAction.BACKSPACE && !st.didSwipeAction && dx < -dp(38f)) {
                        st.didSwipeAction = true
                        cancelBackspaceRepeat()
                        listener?.onBackspaceSwipeClear()
                    } else if (st.key.spec.swipeUpText.isNotEmpty() && !st.didSwipeAction && dy < -dp(26f)) {
                        st.didSwipeAction = true
                        st.key.swipeLiftProgress = 1f
                        listener?.onKeyCommit(st.key.spec, isSwipeUp = true)
                        kickAnimation()
                    }
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> {
                if (activeUtilityDown != null && actionMasked != MotionEvent.ACTION_CANCEL) {
                    val u = activeUtilityDown
                    activeUtilityDown = null
                    globeLongPressRunnable?.let { handler.removeCallbacks(it) }
                    when (u) {
                        "globe" -> if (!globeLongPressFired) listener?.onGlobeTap()
                        "mode" -> listener?.onModeBadgeTap()
                        "mic" -> listener?.onMicTap()
                    }
                    return true
                }

                val st = activePointers.remove(pointerId) ?: return true
                if (st.key.spec.action == KeyAction.BACKSPACE) {
                    cancelBackspaceRepeat()
                }
                if (st.key.spec.action == KeyAction.SPACE) {
                    carriageSlideTargetPx = 0f
                }

                // Give keycap a crisp upward spring release impulse for tactile rebound pop!
                st.key.pressVelocity = -0.26f
                // Release linked steel shafts if no other active pointer holds them
                recomputeRodTargets()
                kickAnimation()

                if (actionMasked != MotionEvent.ACTION_CANCEL && !st.isSpaceTrackpad && !st.didSwipeAction && !st.didRepeatBackspace) {
                    listener?.onKeyReleaseFeedback(st.key.spec)
                    listener?.onKeyCommit(st.key.spec, isSwipeUp = false)
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    /**
     * "Visual Circle, Invisible Rectangular Hitbox" + Dynamic Next-Letter Hitbox Compensation.
     */
    private fun findBestHitKey(x: Float, y: Float): LaidOutKey? {
        // 1. Direct rectangular containment check with neighbor boost tie-breaking near borders
        var direct: LaidOutKey? = null
        for (k in laidOutKeys) {
            if (k.hitRect.contains(x, y)) {
                direct = k
                break
            }
        }
        if (direct != null && direct.spec.action == KeyAction.CHAR && nextLetterBoosts.isNotEmpty()) {
            val sameRow = laidOutKeys.filter { it.rowIndex == direct.rowIndex && it.spec.action == KeyAction.CHAR }
            var best = direct
            var bestScore = weightedDistance(x, y, direct)
            for (cand in sameRow) {
                if (cand === direct) continue
                val d = weightedDistance(x, y, cand)
                if (d < bestScore) {
                    bestScore = d
                    best = cand
                }
            }
            return best
        }
        if (direct != null) return direct

        // 2. Fallback to closest key center within generous margin so edge taps never miss
        var nearest: LaidOutKey? = null
        var minDist = dp(44f)
        for (k in laidOutKeys) {
            val d = hypot(x - k.visualRect.centerX(), y - k.visualRect.centerY())
            if (d < minDist) {
                minDist = d
                nearest = k
            }
        }
        return nearest
    }

    private fun weightedDistance(x: Float, y: Float, key: LaidOutKey): Float {
        val raw = hypot(x - key.visualRect.centerX(), (y - key.visualRect.centerY()) * 1.15f)
        val boost = nextLetterBoosts[key.spec.charValue.lowercaseChar()] ?: 0f
        // Up to 16% invisible hitbox expansion for high-probability next letters
        return raw * (1f - boost * 0.16f)
    }

    private fun startBackspaceRepeat(pointerId: Int) {
        cancelBackspaceRepeat()
        val r = object : Runnable {
            override fun run() {
                val st = activePointers[pointerId] ?: return
                if (st.didSwipeAction) return
                st.didRepeatBackspace = true
                listener?.onBackspaceRepeat()
                handler.postDelayed(this, 68L)
            }
        }
        backspaceRepeatRunnable = r
        handler.postDelayed(r, 360L)
    }

    private fun cancelBackspaceRepeat() {
        backspaceRepeatRunnable?.let { handler.removeCallbacks(it) }
        backspaceRepeatRunnable = null
    }

    private fun recomputeRodTargets() {
        for (i in 0 until shaftCount) rodTargets[i] = 0f
        for (st in activePointers.values) {
            for (r in st.key.linkedRods) {
                if (r in 0 until shaftCount) rodTargets[r] = dp(5.2f)
            }
        }
    }

    private fun adjustAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun lerpColor(c1: Int, c2: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        val a = (Color.alpha(c1) + (Color.alpha(c2) - Color.alpha(c1)) * f).toInt()
        val r = (Color.red(c1) + (Color.red(c2) - Color.red(c1)) * f).toInt()
        val g = (Color.green(c1) + (Color.green(c2) - Color.green(c1)) * f).toInt()
        val b = (Color.blue(c1) + (Color.blue(c2) - Color.blue(c1)) * f).toInt()
        return Color.argb(a, r, g, b)
    }
}
