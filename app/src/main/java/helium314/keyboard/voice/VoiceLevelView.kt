// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.voice

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View

/**
 * A small sound-level meter shown beside the mic key while voice typing listens: bars that move with the voice,
 * newest on the right, so it is plain that the microphone is on and hearing something.
 */
class VoiceLevelView(context: Context, color: Int) : View(context) {
    private val levels = FloatArray(BAR_COUNT)   // 0...1, oldest first
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    private val bar = RectF()

    /** Adds the loudness of the latest piece of audio (its peak, 0...1). */
    fun push(peak: Float) {
        System.arraycopy(levels, 1, levels, 0, levels.size - 1)
        // The square root lifts quiet speech, which would otherwise barely move the bars.
        levels[levels.size - 1] = (kotlin.math.sqrt(peak) * 1.4f).coerceIn(0f, 1f)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val density = resources.displayMetrics.density
        val barWidth = 3f * density
        val gap = 3f * density
        val tallest = height * 0.5f
        val shortest = 3f * density   // a silent bar stays visible, as a dot
        var left = (width - (BAR_COUNT * barWidth + (BAR_COUNT - 1) * gap)) / 2f
        for (level in levels) {
            val barHeight = shortest + (tallest - shortest) * level
            bar.set(left, (height - barHeight) / 2f, left + barWidth, (height + barHeight) / 2f)
            canvas.drawRoundRect(bar, barWidth / 2f, barWidth / 2f, paint)
            left += barWidth + gap
        }
    }

    private companion object {
        const val BAR_COUNT = 5
    }
}
