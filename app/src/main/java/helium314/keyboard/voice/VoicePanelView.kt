// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.voice

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import helium314.keyboard.latin.R

/**
 * What covers the keys while voice typing listens: the language, a large sound-level meter and a stop button.
 * Keys are of no use while dictating, and a panel leaves no doubt that the microphone is on.
 */
class VoicePanelView(
    context: Context,
    backgroundColor: Int,
    textColor: Int,
    onStop: () -> Unit,
) : LinearLayout(context) {
    private val title = TextView(context)
    private val hint = TextView(context)
    private val liveDot = View(context)
    private val meter = VoiceLevelView(
        context, LISTENING_COLOR, barCount = 33, barWidthDp = 5f, gapDp = 5f, fill = 0.95f,
        endColor = LISTENING_COLOR_END, fadesOlder = true,
    )
    private val stop = StopButton(context)
    private var blink: ObjectAnimator? = null

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        setBackgroundColor(backgroundColor)
        isClickable = true   // touches must not reach the keys underneath

        // "Listening · English" on a pill, with a dot that blinks while the microphone is on.
        liveDot.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(LISTENING_COLOR) }
        title.setTextColor(textColor)
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        title.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        val status = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply { setColor(withAlpha(textColor, 0.08f)); cornerRadius = dp(18).toFloat() }
            setPadding(dp(14), dp(8), dp(16), dp(8))
            addView(liveDot, LayoutParams(dp(8), dp(8)).apply { marginEnd = dp(9) })
            addView(title, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        }
        addView(status, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))

        addView(meter, LayoutParams(LayoutParams.MATCH_PARENT, dp(64)).apply { topMargin = dp(6) })

        stop.contentDescription = context.getString(R.string.voice_panel_stop)
        stop.setOnClickListener { onStop() }
        addView(stop, LayoutParams(dp(92), dp(92)))

        hint.apply {
            setTextColor(textColor)
            alpha = 0.6f
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            gravity = Gravity.CENTER
        }
        addView(hint, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            marginStart = dp(24)
            marginEnd = dp(24)
        })
    }

    fun setLanguage(language: VoiceLanguage) {
        title.text = context.getString(R.string.voice_panel_listening, language.displayName)
        // Commands are only suggested where there are some: they are said in the language being dictated.
        val commands = VoiceCommand.examplesFor(language.code)
        hint.text = if (commands == null) context.getString(R.string.voice_panel_hint)
            else context.getString(R.string.voice_panel_hint_commands, commands.first, commands.second)
    }

    fun setLevel(peak: Float) {
        meter.push(peak)
        stop.setLevel(peak)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        blink = ObjectAnimator.ofFloat(liveDot, View.ALPHA, 1f, 0.25f).apply {
            duration = 700
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            start()
        }
    }

    override fun onDetachedFromWindow() {
        blink?.cancel()
        blink = null
        super.onDetachedFromWindow()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    /** The round stop button, with a soft ring around it that swells with the voice. */
    private class StopButton(context: Context) : View(context) {
        private val disc = Paint(Paint.ANTI_ALIAS_FLAG)
        private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(LISTENING_COLOR, 0.16f) }
        private val square = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
        private val squareBounds = RectF()
        private var level = 0f   // 0...1, where the ring is heading
        private var shown = 0f   // where it is drawn now

        fun setLevel(peak: Float) {
            level = (kotlin.math.sqrt(peak) * 1.4f).coerceIn(0f, 1f)
            invalidate()
        }

        override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
            disc.shader = LinearGradient(0f, 0f, width.toFloat(), height.toFloat(), LISTENING_COLOR, LISTENING_COLOR_END, Shader.TileMode.CLAMP)
        }

        override fun onDraw(canvas: Canvas) {
            val centerX = width / 2f
            val centerY = height / 2f
            val discRadius = minOf(width, height) * DISC_SHARE / 2f
            val distance = level - shown
            if (kotlin.math.abs(distance) > 0.01f) {
                shown += distance * 0.3f
                postInvalidateOnAnimation()
            } else {
                shown = level
            }
            // The ring never quite goes: it says "tap here" even in silence.
            val ringRadius = discRadius + (minOf(width, height) / 2f - discRadius) * (0.3f + 0.7f * shown)
            canvas.drawCircle(centerX, centerY, ringRadius, ring)
            canvas.drawCircle(centerX, centerY, discRadius, disc)
            val half = discRadius * 0.32f
            squareBounds.set(centerX - half, centerY - half, centerX + half, centerY + half)
            canvas.drawRoundRect(squareBounds, half * 0.35f, half * 0.35f, square)
        }

        private companion object {
            const val DISC_SHARE = 0.66f   // the disc's diameter as a share of the view; the rest is for the ring
        }
    }

    companion object {
        // TinyKey's blue, running into violet: the same colors as the setup screen and the settings.
        const val LISTENING_COLOR = 0xFF3F7BFF.toInt()
        const val LISTENING_COLOR_END = 0xFF8B5CF6.toInt()

        private fun withAlpha(color: Int, alpha: Float): Int =
            (color and 0x00FFFFFF) or ((255 * alpha).toInt() shl 24)
    }
}
