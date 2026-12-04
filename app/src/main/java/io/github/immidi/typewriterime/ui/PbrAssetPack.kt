package io.github.immidi.typewriterime.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LightingColorFilter
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import io.github.immidi.typewriterime.R
import io.github.immidi.typewriterime.theme.TypewriterPalette
import io.github.immidi.typewriterime.theme.TypewriterTheme
import kotlin.math.min

/**
 * Loads, caches, and composites Nano Banana photorealistic PBR studio macro sprites
 * (rolled stainless-steel bezels, milky-white cast acrylic, CNC comb slots, brushed rods,
 * stamped sheet-metal spring clamps, and pre-baked multi-radius Gaussian softbox shadows).
 */
class PbrAssetPack private constructor(context: Context) {

    data class ThemeSprites(
        val circleKey: Bitmap,
        val pillKey: Bitmap,
        val squareKey: Bitmap,
        val accentCircleKey: Bitmap,
        val accentPillKey: Bitmap,
        val slotUnit: Bitmap,
        val rod: Bitmap,
        val carriageClamp: Bitmap,
        val chassisGrainShader: BitmapShader,
        val pressedTintMul: Int
    )

    private val res = context.applicationContext.resources
    private val decodeOpts = BitmapFactory.Options().apply {
        inScaled = false
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }

    private fun loadBmp(resId: Int): Bitmap = BitmapFactory.decodeResource(res, resId, decodeOpts)

    private val circleOlivetti = loadBmp(R.drawable.pbr_key_circle_olivetti)
    private val circleCrimson = loadBmp(R.drawable.pbr_key_circle_crimson)
    private val circleNoir = loadBmp(R.drawable.pbr_key_circle_noir)
    private val circleWine = loadBmp(R.drawable.pbr_key_circle_wine)
    private val circleLeica = loadBmp(R.drawable.pbr_key_circle_leica)
    private val circleAmber = loadBmp(R.drawable.pbr_key_circle_amber)

    private val pillOlivetti = loadBmp(R.drawable.pbr_key_pill_olivetti)
    private val pillCrimson = loadBmp(R.drawable.pbr_key_pill_crimson)
    private val pillNoir = loadBmp(R.drawable.pbr_key_pill_noir)
    private val pillWine = loadBmp(R.drawable.pbr_key_pill_wine)
    private val pillLeica = loadBmp(R.drawable.pbr_key_pill_leica)
    private val pillAmber = loadBmp(R.drawable.pbr_key_pill_amber)

    private val sqOlivetti = loadBmp(R.drawable.pbr_key_sq_olivetti)
    private val sqNoir = loadBmp(R.drawable.pbr_key_sq_noir)
    private val sqLeica = loadBmp(R.drawable.pbr_key_sq_leica)

    private val slotDay = loadBmp(R.drawable.pbr_slot_unit)
    private val slotNight = loadBmp(R.drawable.pbr_slot_unit_night)
    private val steelRod = loadBmp(R.drawable.pbr_steel_rod)
    private val brassRod = loadBmp(R.drawable.pbr_brass_rod)
    private val clampDay = loadBmp(R.drawable.pbr_carriage_clamp)
    private val clampNight = loadBmp(R.drawable.pbr_carriage_clamp_night)

    private val grainDay = loadBmp(R.drawable.pbr_chassis_grain_day)
    private val grainNight = loadBmp(R.drawable.pbr_chassis_grain_night)
    private val grainDayShader = BitmapShader(grainDay, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    private val grainNightShader = BitmapShader(grainNight, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)

    val shadowCircleRest = loadBmp(R.drawable.pbr_shadow_circle_rest)
    val shadowCirclePressed = loadBmp(R.drawable.pbr_shadow_circle_pressed)
    val shadowPillRest = loadBmp(R.drawable.pbr_shadow_pill_rest)
    val shadowPillPressed = loadBmp(R.drawable.pbr_shadow_pill_pressed)
    val shadowSqRest = loadBmp(R.drawable.pbr_shadow_sq_rest)
    val shadowSqPressed = loadBmp(R.drawable.pbr_shadow_sq_pressed)

    private val olivettiSet = ThemeSprites(
        circleKey = circleOlivetti,
        pillKey = pillOlivetti,
        squareKey = sqOlivetti,
        accentCircleKey = circleCrimson,
        accentPillKey = pillCrimson,
        slotUnit = slotDay,
        rod = steelRod,
        carriageClamp = clampDay,
        chassisGrainShader = grainDayShader,
        pressedTintMul = 0xFFD4DAE4.toInt()
    )

    private val noirSet = ThemeSprites(
        circleKey = circleNoir,
        pillKey = pillNoir,
        squareKey = sqNoir,
        accentCircleKey = circleWine,
        accentPillKey = pillWine,
        slotUnit = slotDay,
        rod = steelRod,
        carriageClamp = clampDay,
        chassisGrainShader = grainDayShader,
        pressedTintMul = 0xFFC5CBD4.toInt()
    )

    private val leicaSet = ThemeSprites(
        circleKey = circleLeica,
        pillKey = pillLeica,
        squareKey = sqLeica,
        accentCircleKey = circleAmber,
        accentPillKey = pillAmber,
        slotUnit = slotNight,
        rod = brassRod,
        carriageClamp = clampNight,
        chassisGrainShader = grainNightShader,
        pressedTintMul = 0xFFC2C0BA.toInt()
    )

    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val srcRect = Rect()
    private val dstRect = RectF()

    fun spritesFor(palette: TypewriterPalette): ThemeSprites = when {
        palette === TypewriterTheme.RemingtonNoir -> noirSet
        palette.isDark -> leicaSet
        else -> olivettiSet
    }

    fun drawCircleKey(
        canvas: Canvas,
        rect: RectF,
        sprites: ThemeSprites,
        isAccent: Boolean,
        pressProgress: Float,
        isDarkTheme: Boolean
    ) {
        val p = pressProgress.coerceIn(0f, 1f)
        val pad = rect.width() * (48f / 256f)
        dstRect.set(rect.left - pad, rect.top - pad, rect.right + pad, rect.bottom + pad)
        val shadowBoost = if (isDarkTheme) 1.25f else 1.0f

        if (p < 0.98f) {
            shadowPaint.alpha = ((1f - p) * 235f * shadowBoost).toInt().coerceIn(0, 255)
            canvas.drawBitmap(shadowCircleRest, null, dstRect, shadowPaint)
        }
        if (p > 0.02f) {
            shadowPaint.alpha = (p * 240f * shadowBoost).toInt().coerceIn(0, 255)
            canvas.drawBitmap(shadowCirclePressed, null, dstRect, shadowPaint)
        }

        val bmp = if (isAccent) sprites.accentCircleKey else sprites.circleKey
        applyPressedAmbientOcclusion(bmpPaint, p, sprites.pressedTintMul)
        canvas.drawBitmap(bmp, null, rect, bmpPaint)
        bmpPaint.colorFilter = null
    }

    /**
     * Zero-distortion 3-slice stadium pill compositor:
     * Preserves exact 1:1 semicircular rolled-chrome endcaps at ANY pill width (Shift, 123, Backspace, Spacebar, Enter)!
     */
    fun drawPillKey(
        canvas: Canvas,
        rect: RectF,
        sprites: ThemeSprites,
        isAccent: Boolean,
        pressProgress: Float,
        isDarkTheme: Boolean
    ) {
        val p = pressProgress.coerceIn(0f, 1f)
        val pad = rect.height() * (48f / 256f)
        val shRect = RectF(rect.left - pad, rect.top - pad, rect.right + pad, rect.bottom + pad)
        val shadowBoost = if (isDarkTheme) 1.25f else 1.0f

        if (p < 0.98f) {
            shadowPaint.alpha = ((1f - p) * 235f * shadowBoost).toInt().coerceIn(0, 255)
            drawThreeSlice(canvas, shadowPillRest, 176, 432, shRect, shadowPaint)
        }
        if (p > 0.02f) {
            shadowPaint.alpha = (p * 240f * shadowBoost).toInt().coerceIn(0, 255)
            drawThreeSlice(canvas, shadowPillPressed, 176, 432, shRect, shadowPaint)
        }

        val bmp = if (isAccent) sprites.accentPillKey else sprites.pillKey
        applyPressedAmbientOcclusion(bmpPaint, p, sprites.pressedTintMul)
        drawThreeSlice(canvas, bmp, 128, 384, rect, bmpPaint)
        bmpPaint.colorFilter = null
    }

    fun drawRoundedSquareKey(
        canvas: Canvas,
        rect: RectF,
        sprites: ThemeSprites,
        pressProgress: Float,
        isDarkTheme: Boolean
    ) {
        val p = pressProgress.coerceIn(0f, 1f)
        val padX = rect.width() * (44f / 300f)
        val padY = rect.height() * (44f / 240f)
        dstRect.set(rect.left - padX, rect.top - padY, rect.right + padX, rect.bottom + padY)
        val shadowBoost = if (isDarkTheme) 1.25f else 1.0f

        if (p < 0.98f) {
            shadowPaint.alpha = ((1f - p) * 235f * shadowBoost).toInt().coerceIn(0, 255)
            canvas.drawBitmap(shadowSqRest, null, dstRect, shadowPaint)
        }
        if (p > 0.02f) {
            shadowPaint.alpha = (p * 240f * shadowBoost).toInt().coerceIn(0, 255)
            canvas.drawBitmap(shadowSqPressed, null, dstRect, shadowPaint)
        }

        applyPressedAmbientOcclusion(bmpPaint, p, sprites.pressedTintMul)
        canvas.drawBitmap(sprites.squareKey, null, rect, bmpPaint)
        bmpPaint.colorFilter = null
    }

    private fun drawThreeSlice(
        canvas: Canvas,
        bmp: Bitmap,
        srcLeftEnd: Int,
        srcRightStart: Int,
        target: RectF,
        paint: Paint
    ) {
        val bw = bmp.width
        val bh = bmp.height
        val dstCapW = min(target.height() * (srcLeftEnd.toFloat() / bh.toFloat()), target.width() * 0.5f)
        val midLeft = target.left + dstCapW
        val midRight = target.right - dstCapW

        // Left semicircular chrome endcap
        srcRect.set(0, 0, srcLeftEnd, bh)
        dstRect.set(target.left, target.top, midLeft + 0.5f, target.bottom)
        canvas.drawBitmap(bmp, srcRect, dstRect, paint)

        // Seamless straight acrylic & rolled-chrome center span
        if (midRight > midLeft) {
            srcRect.set(srcLeftEnd, 0, srcRightStart, bh)
            dstRect.set(midLeft, target.top, midRight, target.bottom)
            canvas.drawBitmap(bmp, srcRect, dstRect, paint)
        }

        // Right semicircular chrome endcap
        srcRect.set(srcRightStart, 0, bw, bh)
        dstRect.set(midRight - 0.5f, target.top, target.right, target.bottom)
        canvas.drawBitmap(bmp, srcRect, dstRect, paint)
    }

    private fun applyPressedAmbientOcclusion(paint: Paint, press: Float, mulTarget: Int) {
        if (press <= 0.02f) {
            paint.colorFilter = null
            return
        }
        val r = (255 + (Color.red(mulTarget) - 255) * press).toInt().coerceIn(0, 255)
        val g = (255 + (Color.green(mulTarget) - 255) * press).toInt().coerceIn(0, 255)
        val b = (255 + (Color.blue(mulTarget) - 255) * press).toInt().coerceIn(0, 255)
        paint.colorFilter = LightingColorFilter(Color.rgb(r, g, b), 0)
    }

    companion object {
        @Volatile
        private var instance: PbrAssetPack? = null

        fun get(context: Context): PbrAssetPack {
            return instance ?: synchronized(this) {
                instance ?: PbrAssetPack(context).also { instance = it }
            }
        }
    }
}
