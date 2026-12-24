package app.prybar

import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

class MainActivity : ComponentActivity() {
    /** Goes up each time the Home Screen button is pressed. */
    private var switchOff by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        if (intent?.action == SWITCH_OFF && savedInstanceState == null) switchOff++
        val phone = AndroidPhone(this, ComponentName(this, SwitchOff::class.java))
        setContent { App(phone, switchOff) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == SWITCH_OFF) switchOff++
    }

    companion object { const val SWITCH_OFF = "app.prybar.SWITCH_OFF" }
}
