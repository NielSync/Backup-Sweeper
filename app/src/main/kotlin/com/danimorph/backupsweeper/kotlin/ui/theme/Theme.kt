package com.danimorph.backupsweeper.kotlin.ui.theme

import android.app.Activity
import android.graphics.drawable.ColorDrawable
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/** Fallback seed used when the Android 12+ dynamic color palette is not
 * available (or on older devices). */
val kSeedColor = Color(0xFF006A60)

/**
 * Material 3 theme. On Android 12+ the dynamic (Monet) palette keeps the whole
 * app in sync with the user's wallpaper — the same system theming the
 * monochrome launcher icon participates in.
 */
@Composable
fun BackupSweeperTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val dynamicScheme: ColorScheme? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else {
            null
        }
    // Compose has no ColorScheme.fromSeed equivalent, so the pre-Android-12
    // fallback uses a hand-tuned scheme in the same teal family as the seed
    // (approximating the tonal palettes a seed derivation would produce).
    val scheme = dynamicScheme
        ?: if (darkTheme) {
            darkColorScheme(
                primary = Color(0xFF80D5CB),
                onPrimary = Color(0xFF003733),
                primaryContainer = Color(0xFF004F49),
                onPrimaryContainer = Color(0xFF9CF2E8),
                secondary = Color(0xFFB0CCC6),
                onSecondary = Color(0xFF1B3531),
                secondaryContainer = Color(0xFF324B47),
                onSecondaryContainer = Color(0xFFCCE8E2),
            )
        } else {
            lightColorScheme(
                primary = kSeedColor,
                onPrimary = Color(0xFFFFFFFF),
                primaryContainer = Color(0xFF9CF2E8),
                onPrimaryContainer = Color(0xFF00201C),
                secondary = Color(0xFF4A635F),
                onSecondary = Color(0xFFFFFFFF),
                secondaryContainer = Color(0xFFCCE8E2),
                onSecondaryContainer = Color(0xFF05201C),
            )
        }

    // Paint the window background with the app's surface color. Combined
    // with FLAG_LAYOUT_NO_LIMITS (MainActivity), the system-bar strips show
    // this color on every vendor shell — including MIUI, which letterboxes
    // apps behind opaque black bars no matter what the edge-to-edge APIs say.
    // Decor-fitting is re-asserted here too, because vendor shells have been
    // observed reverting it after launch.
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.setBackgroundDrawable(ColorDrawable(scheme.surface.toArgb()))
        @Suppress("DEPRECATION")
        window.statusBarColor = scheme.surface.toArgb()
        @Suppress("DEPRECATION")
        window.navigationBarColor = scheme.surface.toArgb()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = !darkTheme
        controller.isAppearanceLightNavigationBars = !darkTheme
    }

    MaterialTheme(colorScheme = scheme, content = content)
}
