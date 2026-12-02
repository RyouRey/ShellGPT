package com.suirei.shellgpt
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import com.suirei.shellgpt.ui.ShellGptScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(13, 17, 23)
        window.navigationBarColor = android.graphics.Color.rgb(13, 17, 23)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Color(0xFF50D890), secondary = Color(0xFF7CC8FF),
                background = Color(0xFF0D1117), surface = Color(0xFF17212B)
            )) { ShellGptScreen() }
        }
    }
}
