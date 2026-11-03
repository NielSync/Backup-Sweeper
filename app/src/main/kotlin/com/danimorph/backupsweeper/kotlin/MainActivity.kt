package com.danimorph.backupsweeper.kotlin

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import com.danimorph.backupsweeper.kotlin.ui.BackupSweeperApp

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        // Swap the launch splash for the plain window background before the
        // first Compose frame (the mirror of the Flutter app's NormalTheme
        // meta-data switch).
        setTheme(R.style.NormalTheme)
        super.onCreate(savedInstanceState)
        // Fully transparent system bars — the app's own surfaces (page, tab
        // bar, action bars) show through behind them, like the Flutter app's
        // `systemNavigationBarColor: scheme.surface` styling.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        // One UI has been observed reverting this; re-assert it explicitly and
        // draw into the camera-cutout band so the status bar area stays ours.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        // MIUI/HyperOS letterboxes apps behind opaque black system bars even
        // on Android 15, ignoring every standard edge-to-edge API. This flag
        // forces the window surface to cover the bar areas; the bars then
        // show the window background, which BackupSweeperTheme paints with
        // the app's surface color.
        window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
        setContent {
            BackupSweeperApp()
        }
    }
}
