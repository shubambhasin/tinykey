// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.voice

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.view.View

/**
 * A sound-level meter shown while voice typing listens: bars that move with the voice, newest on the right, so it is
 * plain that the microphone is on and hearing something. Small beside the mic key, large in the listening panel.
 */
class VoiceLevelView(
    context: Context,
    private val color: Int,
    barCount: Int = 5,
    private val barWidthDp: Float = 3f,
    private val gapDp: Float = 3f,
    /** How much of the view's height the loudest bar takes. */
    private val fill: Float = 0.5f,
    /** When set, the bars run from [color] on the left to this color on the right. */
    private val endColor: Int? = null,
    /** Older bars (to the left) are drawn fainter, so the meter reads as sound passing by. */
    private val fadesOlder: Boolean = false,
) : View(context) {
    private val levels = FloatArray(barCount)   // 0...1, oldest first: where each bar is heading
    private val shown = FloatArray(barCount)    // where each bar is drawn now, easing towards its level
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = this@VoiceLevelView.color }
    private val bar = RectF()

    /** Adds the loudness of the latest piece of audio (its peak, 0...1). */
    fun push(peak: Float) {
        System.arraycopy(levels, 1, levels, 0, levels.size - 1)
        System.arraycopy(shown, 1, shown, 0, shown.size - 1)
        // The square root lifts quiet speech, which would otherwise barely move the bars.
        levels[levels.size - 1] = (kotlin.math.sqrt(peak) * 1.4f).coerceIn(0f, 1f)
        shown[shown.size - 1] = 0f   // the new bar grows from a dot
        invalidate()
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        paint.shader = endColor?.let { LinearGradient(0f, 0f, width.toFloat(), 0f, color, it, Shader.TileMode.CLAMP) }
    }

    override fun onDraw(canvas: Canvas) {
        val density = resources.displayMetrics.density
        val barWidth = barWidthDp * density
        val gap = gapDp * density
        val tallest = height * fill
        val shortest = barWidth   // a silent bar stays visible, as a dot
        var left = (width - (levels.size * barWidth + (levels.size - 1) * gap)) / 2f
        var isMoving = false
        for (i in levels.indices) {
            val distance = levels[i] - shown[i]
            if (kotlin.math.abs(distance) > 0.01f) {
                shown[i] += distance * EASING
                isMoving = true
            } else {
                shown[i] = levels[i]
            }
            val barHeight = shortest + (tallest - shortest) * shown[i]
            paint.alpha = if (fadesOlder) (255 * (0.25f + 0.75f * i / (levels.size - 1).coerceAtLeast(1))).toInt() else 255
            bar.set(left, (height - barHeight) / 2f, left + barWidth, (height + barHeight) / 2f)
            canvas.drawRoundRect(bar, barWidth / 2f, barWidth / 2f, paint)
            left += barWidth + gap
        }
        if (isMoving) postInvalidateOnAnimation()
    }

    private companion object {
        const val EASING = 0.35f   // the share of the remaining distance a bar covers each frame
    }
}
