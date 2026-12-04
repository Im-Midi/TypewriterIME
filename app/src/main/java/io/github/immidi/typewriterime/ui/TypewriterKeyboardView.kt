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

    // Geometry state
    private val laidOutKeys = ArrayList<LaidOutKey>()
    private val t9FilterRects = ArrayList<Pair<String, RectF>>()
    private val globeRect = RectF()
    private val modeBadgeRect = RectF()
    private val micRect = RectF()
    private var spacebarVisualRect = RectF()

    // Mechanical bay geometry
    private val rodCount = 17
    private val rodX = FloatArray(rodCount)
    private val rodOffsets = FloatArray(rodCount)      // current vertical snap offset (negative = upward into slot)
    private val rodTargets = FloatArray(rodCount)
    private val rodGlint = FloatArray(rodCount)        // brief metallic impact glint in upper slot
    private var slotBayTop = 0f
    private var slotBayBottom = 0f
    private var keyboardContentLeft = 0f
    private var keyboardContentRight = 0f
    private var keysBottomY = 0f

    // Spacebar cursor trackpad mechanical carriage slide
    private var carriageSlidePx = 0f
    private var carriageSlideTargetPx = 0f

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

                // 2nd-order underdamped mechanical spring for authentic typewriter lever bounce
                val stiffness = if (targetPress > k.pressProgress) 0.44f else 0.28f
                val damping = 0.64f
                val accel = (targetPress - k.pressProgress) * stiffness
                k.pressVelocity = (k.pressVelocity + accel) * damping
                k.pressProgress = (k.pressProgress + k.pressVelocity).coerceIn(-0.14f, 1.12f)
                if (abs(targetPress - k.pressProgress) > 0.008f || abs(k.pressVelocity) > 0.008f) {
                    needsMore = true
                } else {
                    k.pressProgress = targetPress
                    k.pressVelocity = 0f
                }

                // Lateral mechanical lever pendulum swing
                if (k.swingAmp > 0.015f) {
                    k.swingPhase += 0.62f
                    k.swingAmp *= 0.85f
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

            // Release ghost-triggered steel rods smoothly when no active hold remains
            var anyGhostHeld = false
            for (k in laidOutKeys) {
                if (k.ghostHoldFrames > 0) {
                    anyGhostHeld = true
                    break
                }
            }
            if (!anyGhostHeld && activePointers.isEmpty() && pinnedPressedKeyId == null) {
                for (i in 0 until rodCount) rodTargets[i] = 0f
            }

            // Animate 17 steel typebar rods + slot impact glints
            for (i in 0 until rodCount) {
                val rd = rodTargets[i] - rodOffsets[i]
                if (abs(rd) > 0.08f) {
                    rodOffsets[i] += rd * (if (rodTargets[i] < rodOffsets[i]) 0.58f else 0.28f)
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
        key.pressVelocity = 0.42f
        key.swingAmp = 1.0f
        key.swingPhase = 0f
        key.swingDir = if (key.visualRect.centerX() < width * 0.5f) -1f else 1f
        for (r in key.linkedRods) {
            if (r in 0 until rodCount) {
                rodTargets[r] = -dp(5.4f)
                rodGlint[r] = 1.0f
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
     * Deterministically depresses a keycap + snaps its linked steel typebars (used for live demo & screenshots).
     */
    fun setPinnedPressedKey(keyId: String?) {
        pinnedPressedKeyId = keyId
        for (i in 0 until rodCount) {
            rodTargets[i] = 0f
            rodOffsets[i] = 0f
            rodGlint[i] = 0f
        }
        for (k in laidOutKeys) {
            if (keyId != null && k.spec.id == keyId) {
                k.pressProgress = 1f
                for (r in k.linkedRods) {
                    if (r in 0 until rodCount) {
                        rodTargets[r] = -dp(5.2f)
                        rodOffsets[r] = -dp(5.2f)
                        rodGlint[r] = 0.85f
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

        // Top mechanical comb-slot bay (matches the 17 dark vertical slots above Q..P!)
        slotBayTop = dp(8f)
        slotBayBottom = slotBayTop + dp(28f)

        val rodSpanLeft = keyboardContentLeft + effectiveWidth * 0.165f
        val rodSpanRight = keyboardContentLeft + effectiveWidth * 0.835f
        val rodStep = (rodSpanRight - rodSpanLeft) / (rodCount - 1)
        for (i in 0 until rodCount) {
            rodX[i] = rodSpanLeft + i * rodStep
        }

        // Reserve bottom space for under-spacebar carriage brackets (~22dp) + Globe/Mic utility bar (~48dp)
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

        val baseCircleDiameter = min(effectiveWidth / 10.28f, rowHeight * 0.90f)
        val vGap = max(dp(3.5f), (rowHeight - baseCircleDiameter) * 0.5f)

        for (rIdx in rows.indices) {
            val row = rows[rIdx]
            val rowTop = keyAreaTop + rIdx * rowHeight
            val rowBottom = rowTop + rowHeight
            val cy = (rowTop + rowBottom) * 0.5f

            val isQwertyRow2 = !inputMode.isT9 && keyboardPage == KeyboardPage.MAIN &&
                row.size == 9 && row.first().id == "k_A"

            if (isQwertyRow2) {
                // Row 2 (A..L): 9 centered circular keys staggered by half a column step
                val colStep = rowAreaWidth / 10f
                val startX = rowAreaLeft + colStep * 0.5f
                for (cIdx in row.indices) {
                    val spec = row[cIdx]
                    val cx = startX + (cIdx + 0.5f) * colStep
                    val rad = baseCircleDiameter * 0.485f
                    val vis = RectF(cx - rad, cy - rad, cx + rad, cy + rad)
                    val hitLeft = if (cIdx == 0) rowAreaLeft else startX + cIdx * colStep
                    val hitRight = if (cIdx == row.lastIndex) rowAreaLeft + rowAreaWidth else startX + (cIdx + 1) * colStep
                    val hit = RectF(hitLeft, rowTop, hitRight, rowBottom)
                    laidOutKeys.add(LaidOutKey(spec, rIdx, vis, hit, findLinkedRods(cx)))
                }
            } else {
                val totalWeight = row.sumOf { it.weight.toDouble() }.toFloat()
                var cursorX = rowAreaLeft
                for (cIdx in row.indices) {
                    val spec = row[cIdx]
                    val cellW = rowAreaWidth * (spec.weight / totalWeight)
                    val cx = cursorX + cellW * 0.5f
                    val hit = RectF(cursorX, rowTop, cursorX + cellW, rowBottom)

                    val vis = when (spec.shape) {
                        KeyShape.CIRCLE -> {
                            val d = min(cellW - dp(3.5f), baseCircleDiameter)
                            val rad = d * 0.485f
                            RectF(cx - rad, cy - rad, cx + rad, cy + rad)
                        }
                        KeyShape.STADIUM_PILL -> {
                            val hPad = dp(3.2f)
                            val pillH = min(rowHeight - vGap * 1.4f, baseCircleDiameter * 0.94f)
                            RectF(cursorX + hPad, cy - pillH * 0.5f, cursorX + cellW - hPad, cy + pillH * 0.5f)
                        }
                        KeyShape.ROUNDED_SQUARE -> {
                            val hPad = dp(4.2f)
                            val vPad = dp(4.0f)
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
        for (i in 0 until rodCount) {
            val d = abs(rodX[i] - cx)
            if (d < bestDist) {
                bestDist = d
                bestIdx = i
            }
        }
        return if (bestIdx + 1 < rodCount && abs(rodX[bestIdx + 1] - cx) < dp(12f)) {
            intArrayOf(bestIdx, bestIdx + 1)
        } else {
            intArrayOf(bestIdx)
        }
    }

    // ==================== RENDERING ====================

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        // 1. Matte industrial chassis background
        fillPaint.alpha = 255
        fillPaint.shader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(palette.chassisTop, palette.chassisMid, palette.chassisBottom),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, fillPaint)
        fillPaint.shader = null

        // 2. Mechanical Typebar Bay (17 top dark comb slots + vertical cylindrical brushed-steel rods + flank stems)
        drawMechanicalTypebarsAndSlots(canvas)

        // 3. Under-Spacebar Stamped-Steel Carriage Bail & 4-Prong Brackets (slides when cursor moves!)
        drawUnderSpacebarCarriage(canvas)

        // 4. T9 Left Syllable Filter Column (when in Retro 9-Key mode)
        if (inputMode.isT9 && keyboardPage == KeyboardPage.MAIN) {
            drawT9SyllableColumn(canvas)
        }

        // 5. 2.5D Porcelain & Chrome Keycaps (draw resting keys first, then pressed keys cleanly on top)
        for (k in laidOutKeys) {
            if (k.pressProgress <= 0.05f) drawKeycap(canvas, k)
        }
        for (k in laidOutKeys) {
            if (k.pressProgress > 0.05f) drawKeycap(canvas, k)
        }

        // 6. Bottom Minimalist Utility Bar (Globe 🌐, Subtle Mode Pill, Mic 🎤)
        drawBottomUtilityBar(canvas)
    }

    private fun drawMechanicalTypebarsAndSlots(canvas: Canvas) {
        val slotW = dp(5.2f)
        val slotH = dp(18f)
        val rodW = dp(3.6f)
        val rodBottomY = keysBottomY - dp(4f)

        // Outer flank linkage stems behind Q->A->Shift->123 and P->L->Backspace->Enter
        val flankXs = if (inputMode.isT9 && keyboardPage == KeyboardPage.MAIN) {
            floatArrayOf(
                keyboardContentLeft + (keyboardContentRight - keyboardContentLeft) * 0.875f,
                keyboardContentLeft + (keyboardContentRight - keyboardContentLeft) * 0.932f
            )
        } else {
            floatArrayOf(
                keyboardContentLeft + (keyboardContentRight - keyboardContentLeft) * 0.068f,
                keyboardContentLeft + (keyboardContentRight - keyboardContentLeft) * 0.125f,
                keyboardContentLeft + (keyboardContentRight - keyboardContentLeft) * 0.875f,
                keyboardContentLeft + (keyboardContentRight - keyboardContentLeft) * 0.932f
            )
        }
        val flankTopY = slotBayBottom + dp(18f)
        for (fx in flankXs) {
            drawSteelRod(canvas, fx, flankTopY, rodBottomY - dp(8f), rodW * 0.92f)
        }

        // Individual vertical key stems tucked neatly behind each keycap connecting down into the chassis
        for (k in laidOutKeys) {
            if (k.spec.action == KeyAction.SPACE || k.spec.action == KeyAction.ENTER) continue
            val cx = k.visualRect.centerX()
            val stemTop = max(slotBayBottom + dp(2f), k.visualRect.centerY() - dp(10f))
            val stemBottom = min(rodBottomY, k.visualRect.bottom + dp(6f))
            drawSteelRod(canvas, cx, stemTop, stemBottom, rodW * 0.72f)
        }

        // 17 Upper Machined Comb Slots + Full-Length Brushed Steel Typebar Rods
        for (i in 0 until rodCount) {
            val rx = rodX[i]
            val offset = rodOffsets[i]
            val sLeft = rx - slotW * 0.5f
            val sTop = slotBayTop
            val sRight = rx + slotW * 0.5f
            val sBottom = slotBayTop + slotH

            // Soft recessed outer metallic bevel rim around slot
            reusableRect.set(sLeft - dp(0.9f), sTop - dp(0.9f), sRight + dp(0.9f), sBottom + dp(1.2f))
            fillPaint.color = palette.slotOuterBevel
            canvas.drawRoundRect(reusableRect, slotW * 0.6f, slotW * 0.6f, fillPaint)

            // Deep dark machined recess cavity
            reusableRect.set(sLeft, sTop, sRight, sBottom)
            fillPaint.alpha = 255
            fillPaint.shader = LinearGradient(
                sLeft, sTop, sLeft, sBottom,
                palette.slotCavityTop, palette.slotCavityBottom, Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(reusableRect, slotW * 0.5f, slotW * 0.5f, fillPaint)
            fillPaint.shader = null

            // Subtle metallic hammer glint inside the slot when linked key strikes
            if (rodGlint[i] > 0.05f) {
                fillPaint.color = adjustAlpha(palette.slotGlintColor, (rodGlint[i] * 170).toInt())
                canvas.drawCircle(rx, sTop + dp(4.5f), dp(2.2f), fillPaint)
            }

            // Cylindrical steel typebar emerging out of the dark slot and extending behind the key matrix
            val rodStartY = (sTop + dp(5.5f) + offset).coerceAtLeast(sTop + dp(1.8f))
            drawSteelRod(canvas, rx, rodStartY, rodBottomY, rodW)

            // Bright arched specular head cap where the curved typebar enters the slot
            fillPaint.color = palette.rodHighlight
            canvas.drawCircle(rx, rodStartY + dp(1.0f), rodW * 0.42f, fillPaint)
        }
    }

    private fun drawSteelRod(canvas: Canvas, centerX: Float, topY: Float, bottomY: Float, width: Float) {
        if (bottomY <= topY) return
        val half = width * 0.5f

        // Directional cast drop-shadow onto the matte chassis
        fillPaint.shader = null
        fillPaint.color = palette.rodCastShadow
        reusableRect.set(centerX - half + dp(1.9f), topY + dp(2.2f), centerX + half + dp(2.4f), bottomY + dp(2.5f))
        canvas.drawRoundRect(reusableRect, half, half, fillPaint)

        // 3D cylindrical brushed-steel metallic shading
        reusableRect.set(centerX - half, topY, centerX + half, bottomY)
        fillPaint.alpha = 255
        fillPaint.shader = LinearGradient(
            centerX - half, 0f, centerX + half, 0f,
            intArrayOf(palette.rodDarkEdge, palette.rodHighlight, palette.rodMidSteel, palette.rodShadowEdge),
            floatArrayOf(0f, 0.34f, 0.68f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(reusableRect, half, half, fillPaint)
        fillPaint.shader = null
    }

    private fun drawUnderSpacebarCarriage(canvas: Canvas) {
        if (spacebarVisualRect.isEmpty) return
        val baseY = spacebarVisualRect.bottom - dp(3f)
        val spW = spacebarVisualRect.width()
        val spLeft = spacebarVisualRect.left + carriageSlidePx

        // Two stamped-steel mechanical U-bracket clamps + 4 downward lever prongs (exact reference anatomy!)
        val leftClusterX = spLeft + spW * 0.14f
        val rightClusterX = spLeft + spW * 0.78f
        val prongPositions = floatArrayOf(
            spLeft + spW * 0.09f,
            spLeft + spW * 0.34f,
            spLeft + spW * 0.74f,
            spLeft + spW * 0.90f
        )

        // Draw the 4 downward-protruding cylindrical steel prongs
        for (px in prongPositions) {
            drawSteelRod(canvas, px, baseY, baseY + dp(19.5f), dp(3.6f))
        }

        // Draw left & right stamped-steel mechanical bracket clamps with slotted spring grooves
        drawCarriageClampHousing(canvas, leftClusterX, baseY + dp(1.5f), dp(28f), dp(11.5f))
        drawCarriageClampHousing(canvas, rightClusterX, baseY + dp(1.5f), dp(24f), dp(11.5f))
    }

    private fun drawCarriageClampHousing(canvas: Canvas, cx: Float, topY: Float, w: Float, h: Float) {
        val left = cx - w * 0.5f
        val right = cx + w * 0.5f
        val bottom = topY + h

        // Cast shadow
        fillPaint.shader = null
        fillPaint.color = palette.rodCastShadow
        reusableRect.set(left + dp(1.8f), topY + dp(2.5f), right + dp(2.2f), bottom + dp(3.0f))
        canvas.drawRoundRect(reusableRect, dp(2.5f), dp(2.5f), fillPaint)

        // Metallic stamped housing
        reusableRect.set(left, topY, right, bottom)
        fillPaint.alpha = 255
        fillPaint.shader = LinearGradient(
            left, topY, right, bottom,
            intArrayOf(palette.bezelDark, palette.bezelLight, palette.bezelMid, palette.bezelDark),
            floatArrayOf(0f, 0.32f, 0.65f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(reusableRect, dp(2.5f), dp(2.5f), fillPaint)
        fillPaint.shader = null

        // Tiny recessed spring coils / slotted grooves inside the clamp
        strokePaint.color = palette.rodShadowEdge
        strokePaint.strokeWidth = dp(1.1f)
        for (i in 1..3) {
            val gx = left + w * (i / 4f)
            canvas.drawLine(gx, topY + dp(2.2f), gx, bottom - dp(2.2f), strokePaint)
        }
    }

    private fun drawKeycap(canvas: Canvas, key: LaidOutKey) {
        val p = key.pressProgress.coerceIn(0f, 1f)
        val lift = key.swipeLiftProgress
        val spec = key.spec

        // Physical key travel: +4.8dp drop, slight scale-in, and subtle lateral pendulum swing ("the keys swing as you type")
        val rawP = key.pressProgress
        val dropY = rawP * dp(4.8f) - lift * dp(3.0f)
        val swingDx = kotlin.math.sin(key.swingPhase.toDouble()).toFloat() * key.swingAmp * dp(1.85f) * key.swingDir
        val scale = 1f - p * 0.048f

        val cx = key.visualRect.centerX() + swingDx
        val cy = key.visualRect.centerY() + dropY
        val halfW = key.visualRect.width() * 0.5f * scale
        val halfH = key.visualRect.height() * 0.5f * scale
        val rect = RectF(cx - halfW, cy - halfH, cx + halfW, cy + halfH)

        val cornerRadius = when (spec.shape) {
            KeyShape.CIRCLE -> min(halfW, halfH)
            KeyShape.STADIUM_PILL -> halfH
            KeyShape.ROUNDED_SQUARE -> dp(13f)
        }

        // 1. Multi-layer soft 3D drop shadow (broad & airy when resting, tight & dark when pressed!)
        val shDx = dp(1.5f * (1f - p * 0.6f))
        val shDy = dp(5.0f * (1f - p * 0.72f) + 1.1f)
        val shadowBaseColor = if (p > 0.5f) palette.keyPressedShadow else palette.keyDropShadow
        // Soft outer penumbra
        shadowPaint.color = adjustAlpha(shadowBaseColor, (Color.alpha(shadowBaseColor) * 0.42f).toInt())
        reusableRect.set(
            rect.left + shDx - dp(2.0f * (1f - p * 0.5f)),
            rect.top + shDy - dp(0.6f),
            rect.right + shDx + dp(2.0f * (1f - p * 0.5f)),
            rect.bottom + shDy + dp(2.4f * (1f - p * 0.5f))
        )
        canvas.drawRoundRect(reusableRect, cornerRadius + dp(1f), cornerRadius + dp(1f), shadowPaint)
        // Core umbra shadow
        shadowPaint.color = shadowBaseColor
        reusableRect.set(rect.left + shDx * 0.6f, rect.top + shDy * 0.72f, rect.right + shDx * 0.6f, rect.bottom + shDy * 0.85f)
        canvas.drawRoundRect(reusableRect, cornerRadius, cornerRadius, shadowPaint)

        // 2. Outer Brushed Chrome / Brass Metallic Bezel Ring
        fillPaint.alpha = 255
        val bezelTopColor = lerpColor(palette.bezelLight, palette.bezelMid, p * 0.55f)
        val bezelBotColor = lerpColor(palette.bezelDark, palette.rodShadowEdge, p * 0.4f)
        fillPaint.shader = LinearGradient(
            rect.left, rect.top, rect.right, rect.bottom,
            intArrayOf(bezelTopColor, palette.bezelMid, bezelBotColor, palette.bezelLight),
            floatArrayOf(0f, 0.38f, 0.78f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, fillPaint)
        fillPaint.shader = null

        // Razor-sharp outer metallic hairline
        strokePaint.color = palette.bezelOuterHairline
        strokePaint.strokeWidth = dp(0.85f)
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, strokePaint)

        // 3. Inner Concave Porcelain Keycap Face (or Signature Braun/Olivetti Red for Backspace!)
        val bezelThickness = dp(3.1f) * scale
        val innerRect = RectF(
            rect.left + bezelThickness,
            rect.top + bezelThickness,
            rect.right - bezelThickness,
            rect.bottom - bezelThickness
        )
        val innerRadius = (cornerRadius - bezelThickness).coerceAtLeast(dp(4f))

        // Subtle dark inner metal rim channel separating chrome bezel from porcelain cap
        strokePaint.color = palette.bezelInnerLip
        strokePaint.strokeWidth = dp(1.05f)
        canvas.drawRoundRect(innerRect, innerRadius, innerRadius, strokePaint)

        fillPaint.alpha = 255
        if (spec.isAccentRed) {
            val topC = lerpColor(palette.accentFaceTop, palette.accentFacePressed, p)
            val botC = lerpColor(palette.accentFaceBottom, palette.accentFacePressed, p)
            fillPaint.shader = LinearGradient(
                innerRect.left, innerRect.top, innerRect.left, innerRect.bottom,
                topC, botC, Shader.TileMode.CLAMP
            )
        } else {
            val tl = lerpColor(palette.keyFaceTopLeft, palette.keyFacePressedTop, p)
            val mid = lerpColor(palette.keyFaceCenter, palette.keyFacePressedCenter, p)
            val br = lerpColor(palette.keyFaceBottomRight, palette.keyFacePressedCenter, p)
            val gradR = max(innerRect.width(), innerRect.height()) * 0.82f
            fillPaint.shader = RadialGradient(
                innerRect.centerX() + innerRect.width() * 0.14f,
                innerRect.centerY() + innerRect.height() * 0.18f,
                gradR.coerceAtLeast(1f),
                intArrayOf(br, mid, tl),
                floatArrayOf(0f, 0.58f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(innerRect, innerRadius, innerRadius, fillPaint)
        fillPaint.shader = null

        // 4. Crisp Legend / Vector Symbol
        drawKeyLegendOrIcon(canvas, spec, innerRect, p)
    }

    private fun drawKeyLegendOrIcon(canvas: Canvas, spec: KeySpec, r: RectF, pressProgress: Float) {
        val cx = r.centerX()
        val cy = r.centerY()
        val iconColor = if (spec.isAccentRed) palette.accentIcon
        else lerpColor(palette.keyLegend, palette.keyLegendPressed, pressProgress)

        when (spec.action) {
            KeyAction.SHIFT -> {
                drawShiftArrowIcon(canvas, cx, cy, r.height() * 0.36f, iconColor)
                // Tiny glowing mechanical LED indicator when Shift/Caps is active
                if (shiftState != ShiftState.OFF) {
                    fillPaint.color = palette.capsLedActive
                    val ledR = if (shiftState == ShiftState.LOCKED) dp(2.7f) else dp(2.0f)
                    canvas.drawCircle(r.right - dp(7f), r.top + dp(6.5f), ledR, fillPaint)
                }
            }
            KeyAction.BACKSPACE -> {
                drawBackspaceVectorIcon(canvas, cx, cy, r.height() * 0.36f, iconColor)
            }
            KeyAction.EMOJI_PANEL -> {
                drawSmileyVectorIcon(canvas, cx, cy, r.height() * 0.34f, iconColor)
            }
            KeyAction.ENTER -> {
                drawReturnVectorIcon(canvas, cx, cy, r.height() * 0.36f, iconColor)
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
                val fm = legendPaint.fontMetrics
                val baseline = cy - (fm.ascent + fm.descent) * 0.5f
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
        val w = s * 1.35f
        val h = s * 0.88f
        reusablePath.reset()
        reusablePath.moveTo(cx - w, cy)
        reusablePath.lineTo(cx - w * 0.38f, cy - h)
        reusablePath.lineTo(cx + w * 0.92f, cy - h)
        reusablePath.lineTo(cx + w * 0.92f, cy + h)
        reusablePath.lineTo(cx - w * 0.38f, cy + h)
        reusablePath.close()

        strokePaint.color = color
        strokePaint.strokeWidth = dp(1.75f)
        strokePaint.strokeJoin = Paint.Join.ROUND
        strokePaint.strokeCap = Paint.Cap.ROUND
        canvas.drawPath(reusablePath, strokePaint)

        // Inner '×' cross
        val xc = cx + w * 0.25f
        val xr = s * 0.34f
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

                // Trigger physical rod upward snap + slot hammer glint + lever swing + immediate sound/haptics!
                hitKey.swingAmp = 0.95f
                hitKey.swingPhase = 0f
                hitKey.swingDir = if (x >= hitKey.visualRect.centerX()) 1f else -1f
                for (r in hitKey.linkedRods) {
                    if (r in 0 until rodCount) {
                        rodTargets[r] = -dp(5.2f)
                        rodGlint[r] = 1.0f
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

                // Release linked steel rods if no other active pointer holds them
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
        for (i in 0 until rodCount) rodTargets[i] = 0f
        for (st in activePointers.values) {
            for (r in st.key.linkedRods) {
                if (r in 0 until rodCount) rodTargets[r] = -dp(5.2f)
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
