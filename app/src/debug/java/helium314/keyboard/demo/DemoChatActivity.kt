// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.demo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * A made-up chat, in the style of a current Android messaging app, for screenshots of the keyboard (the website,
 * the store listing). Debug builds only. Start it with:
 * adb shell am start -n org.tinykey.keyboard.debug/helium314.keyboard.demo.DemoChatActivity
 * and add `-e chat hindi` for the Hindi conversation.
 */
class DemoChatActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val isHindi = intent.getStringExtra("chat") == "hindi"
        setContent { MaterialTheme(colorScheme = Colors) { Chat(isHindi) } }
    }
}

private val Colors = lightColorScheme(
    primary = Color(0xFF0B57D0),
    onPrimary = Color.White,
    surface = Color(0xFFF8FAFD),
    onSurface = Color(0xFF1F1F1F),
    onSurfaceVariant = Color(0xFF444746),
    surfaceContainerHigh = Color(0xFFE9EEF6),
)

private class Message(val text: String, val isMine: Boolean)

@Composable
private fun Chat(isHindi: Boolean) {
    val name = if (isHindi) "Priya" else "Maya"
    val messages = if (isHindi) listOf(
        Message("Kal milte hain?", false),
        Message("हाँ, पक्का", true),
        Message("Kitne baje?", false),
    ) else listOf(
        Message("Are we still on for dinner tonight?", false),
        Message("Yes! I booked a table for eight", true),
        Message("Perfect. Can you send me the address?", false),
    )
    var draft by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(40.dp).background(Color(0xFFD3E3FD), CircleShape), contentAlignment = Alignment.Center) {
                Text(name.take(1), color = Color(0xFF041E49), fontSize = 18.sp, fontWeight = FontWeight.Medium)
            }
            Text(name, fontSize = 22.sp, color = MaterialTheme.colorScheme.onSurface)
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom),
        ) {
            messages.forEach { message ->
                Box(Modifier.fillMaxWidth(), contentAlignment = if (message.isMine) Alignment.CenterEnd else Alignment.CenterStart) {
                    Text(
                        message.text,
                        Modifier
                            .widthIn(max = 280.dp)
                            .background(
                                if (message.isMine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                RoundedCornerShape(22.dp),
                            )
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        color = if (message.isMine) Color.White else MaterialTheme.colorScheme.onSurface,
                        fontSize = 16.sp,
                    )
                }
            }
            Spacer(Modifier.size(4.dp))
        }
        Box(
            Modifier
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(28.dp))
                .padding(horizontal = 20.dp, vertical = 14.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (draft.isEmpty()) Text("Message", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 16.sp)
            BasicTextField(
                value = draft, onValueChange = { draft = it },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                textStyle = TextStyle(fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            )
        }
    }
}
