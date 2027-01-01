// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.voice

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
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
    private val meter = VoiceLevelView(context, LISTENING_COLOR, barCount = 29, barWidthDp = 4f, gapDp = 4f, fill = 0.9f)

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        setBackgroundColor(backgroundColor)
        isClickable = true   // touches must not reach the keys underneath

        title.setTextColor(textColor)
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        title.gravity = Gravity.CENTER
        addView(title, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        addView(meter, LayoutParams(LayoutParams.MATCH_PARENT, dp(72)).apply { topMargin = dp(8) })

        val stopIcon = View(context).apply {
            background = GradientDrawable().apply { setColor(0xFFFFFFFF.toInt()); cornerRadius = dp(5).toFloat() }
        }
        val stop = FrameLayout(context).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(LISTENING_COLOR) }
            contentDescription = context.getString(R.string.voice_panel_stop)
            addView(stopIcon, FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER))
            setOnClickListener { onStop() }
        }
        addView(stop, LayoutParams(dp(64), dp(64)).apply { topMargin = dp(8) })

        hint.apply {
            setTextColor(textColor)
            alpha = 0.6f
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            gravity = Gravity.CENTER
        }
        addView(hint, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(12)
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

    fun setLevel(peak: Float) = meter.push(peak)

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val LISTENING_COLOR = 0xFFE23A3D.toInt()
    }
}
