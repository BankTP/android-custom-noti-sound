package th.`in`.banktp.ohnoti

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import th.`in`.banktp.ohnoti.pro.Pro
import th.`in`.banktp.ohnoti.ui.OhNotiApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Light status-bar icons over the pink header.
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        setContent { OhNotiApp() }
    }

    override fun onResume() {
        super.onResume()
        // Load the Pro price and re-check purchases (catches refunds and purchases made elsewhere).
        Pro.get(this).refresh()
    }
}
