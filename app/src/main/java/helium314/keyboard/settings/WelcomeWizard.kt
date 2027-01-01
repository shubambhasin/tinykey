// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import helium314.keyboard.latin.R
import helium314.keyboard.latin.utils.Theme
import helium314.keyboard.latin.utils.UncachedInputMethodManagerUtils
import helium314.keyboard.latin.utils.getActivity
import helium314.keyboard.latin.utils.previewDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.sin

// The setup screen keeps one look in light and dark mode: it is the app's first impression, in its own colours.
private val Ink = Color(0xFF070B18)
private val DeepBlue = Color(0xFF0F1F4D)
private val Blue = Color(0xFF3F7BFF)
private val Paper = Color.White
private val PaperSoft = Color.White.copy(alpha = 0.68f)
private val PaperFaint = Color.White.copy(alpha = 0.38f)

private const val STEP_ENABLE = 1
private const val STEP_SWITCH = 2
private const val STEP_DONE = 3

/**
 * First-launch setup: what the keyboard is, then the two system steps every keyboard needs (enable it, switch to
 * it), then a field to try voice typing in.
 */
@Composable
fun WelcomeWizard(
    close: () -> Unit,
    finish: () -> Unit
) {
    val ctx = LocalContext.current
    val imm = ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
    fun determineStep(): Int = when {
        !UncachedInputMethodManagerUtils.isThisImeEnabled(ctx, imm) -> STEP_ENABLE
        !UncachedInputMethodManagerUtils.isThisImeCurrent(ctx, imm) -> STEP_SWITCH
        else -> STEP_DONE
    }
    var step by rememberSaveable { mutableIntStateOf(determineStep()) }
    // The system's keyboard list and keyboard picker report nothing back, so progress is noticed by watching.
    LaunchedEffect(Unit) {
        while (true) {
            delay(250)
            val now = withContext(Dispatchers.IO) { determineStep() }
            if (now != step) step = now
        }
    }
    // The system's navigation bar takes the screen's colour while this screen is up.
    DisposableEffect(Unit) {
        val window = ctx.getActivity()?.window
        val before = window?.navigationBarColor
        window?.navigationBarColor = Ink.toArgb()
        onDispose { if (window != null && before != null) window.navigationBarColor = before }
    }
    val settingsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        step = determineStep()
    }
    val appName = stringResource(ctx.applicationInfo.labelRes)

    @Composable fun steps(modifier: Modifier = Modifier) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            StepCard(
                number = STEP_ENABLE, current = step,
                title = stringResource(R.string.setup_step1_title, appName),
                instruction = stringResource(R.string.welcome_enable_instruction, appName),
            ) {
                PrimaryButton(stringResource(R.string.setup_step1_action)) {
                    val intent = Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).addCategory(Intent.CATEGORY_DEFAULT)
                    settingsLauncher.launch(intent)
                }
            }
            StepCard(
                number = STEP_SWITCH, current = step,
                title = stringResource(R.string.setup_step2_title, appName),
                instruction = stringResource(R.string.welcome_switch_instruction, appName),
            ) {
                PrimaryButton(stringResource(R.string.setup_step2_action), imm::showInputMethodPicker)
            }
            StepCard(
                number = STEP_DONE, current = step,
                title = stringResource(R.string.welcome_try_title),
                instruction = stringResource(R.string.welcome_try_instruction),
            ) {
                TryItField()
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    PrimaryButton(stringResource(R.string.setup_finish_action), finish)
                    TextButton(onClick = close) {
                        Text(stringResource(R.string.setup_step3_action), color = PaperSoft)
                    }
                }
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(DeepBlue, Ink)))
            .drawBehind {
                // a soft blue glow behind the mark, so the top of the screen is not a flat colour
                drawCircle(
                    Brush.radialGradient(
                        listOf(Blue.copy(alpha = 0.45f), Color.Transparent),
                        center = Offset(size.width * 0.2f, size.height * 0.08f),
                        radius = size.width * 0.9f,
                    ),
                    radius = size.width * 0.9f,
                    center = Offset(size.width * 0.2f, size.height * 0.08f),
                )
            }
            .safeDrawingPadding()
    ) {
        if (isWideScreen())
            Row(
                Modifier.fillMaxSize().padding(32.dp),
                horizontalArrangement = Arrangement.spacedBy(40.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Hero(Modifier.weight(0.45f))
                steps(Modifier.weight(0.55f).verticalScroll(rememberScrollState()))
            }
        else
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 36.dp),
                verticalArrangement = Arrangement.spacedBy(32.dp),
            ) {
                Hero()
                steps()
            }
    }
}

@Composable
private fun Hero(modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        VoiceMark()
        Text(
            stringResource(R.string.welcome_headline),
            color = Paper, fontSize = 44.sp, lineHeight = 46.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp,
        )
        Text(stringResource(R.string.welcome_subtitle), color = PaperSoft, fontSize = 16.sp, lineHeight = 23.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tag(stringResource(R.string.welcome_tag_offline))
            Tag(stringResource(R.string.welcome_tag_private))
            Tag(stringResource(R.string.welcome_tag_languages))
        }
    }
}

/** The app's mark, a keycap with sound bars, with the bars moving as if it were listening. */
@Composable
private fun VoiceMark() {
    val transition = rememberInfiniteTransition(label = "voice")
    val phase by transition.animateFloat(
        initialValue = 0f, targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(durationMillis = 1800, easing = LinearEasing)),
        label = "phase",
    )
    val restingHeights = listOf(0.24f, 0.52f, 0.36f, 0.64f, 0.24f)   // as in the launcher icon
    Canvas(Modifier.size(72.dp).clip(RoundedCornerShape(20.dp)).background(Paper)) {
        val barWidth = size.width * 0.09f
        val gap = size.width * 0.07f
        var left = (size.width - (restingHeights.size * barWidth + (restingHeights.size - 1) * gap)) / 2f
        restingHeights.forEachIndexed { index, resting ->
            val barHeight = size.height * resting * (0.78f + 0.22f * sin(phase + index * 1.3f))
            drawRoundRect(
                Blue,
                topLeft = Offset(left, (size.height - barHeight) / 2f),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f),
            )
            left += barWidth + gap
        }
    }
}

@Composable
private fun Tag(text: String) {
    Text(
        text, color = Paper, fontSize = 13.sp, fontWeight = FontWeight.Medium,
        modifier = Modifier
            .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

/** One setup step. Only the current step shows its instruction and [action]; finished steps show a tick. */
@Composable
private fun StepCard(number: Int, current: Int, title: String, instruction: String, action: @Composable () -> Unit) {
    val isCurrent = number == current
    val isDone = number < current
    val shape = RoundedCornerShape(22.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White.copy(alpha = if (isCurrent) 0.10f else 0.04f))
            .border(1.dp, if (isCurrent) Blue.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.08f), shape)
            .padding(18.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(if (isDone) Blue else if (isCurrent) Paper else Color.Transparent)
                .border(1.dp, if (isDone || isCurrent) Color.Transparent else PaperFaint, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (isDone) Icon(painterResource(R.drawable.ic_setup_check), null, Modifier.size(18.dp), tint = Paper)
            else Text(number.toString(), color = if (isCurrent) Ink else PaperFaint, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                title, fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold,
                color = if (isCurrent) Paper else if (isDone) PaperSoft else PaperFaint,
            )
            AnimatedVisibility(isCurrent) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(instruction, color = PaperSoft, fontSize = 14.5.sp, lineHeight = 21.sp)
                    action()
                }
            }
        }
    }
}

@Composable
private fun PrimaryButton(text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(containerColor = Paper, contentColor = Ink),
    ) {
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** A field to try the keyboard in straight away, since voice typing is the point of the app. */
@Composable
private fun TryItField() {
    var text by rememberSaveable { mutableStateOf("") }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text(stringResource(R.string.welcome_try_placeholder), color = PaperFaint) },
        minLines = 2,
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Paper, unfocusedTextColor = Paper, cursorColor = Blue,
            focusedBorderColor = Blue, unfocusedBorderColor = Color.White.copy(alpha = 0.22f),
        ),
    )
}

@Preview
@Composable
private fun Preview() {
    Theme(previewDark) {
        WelcomeWizard({}) {  }
    }
}

@Preview(device = "spec:orientation=landscape,width=400dp,height=780dp")
@Composable
private fun WidePreview() {
    Theme(previewDark) {
        WelcomeWizard({}) {  }
    }
}
