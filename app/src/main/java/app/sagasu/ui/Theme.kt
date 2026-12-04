package app.sagasu.ui

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.intl.LocaleList

/** Dark over the wallpaper; uses the wallpaper's colors on Android 12+. */
@Composable
fun SagasuTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val colors = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        dynamicDarkColorScheme(context)
    } else {
        darkColorScheme()
    }
    MaterialTheme(colorScheme = colors, content = content)
}

/** Darkens the wallpaper behind the app list so names stay readable. */
val Scrim = Color.Black.copy(alpha = 0.62f)

/**
 * Asks the keyboard for a Latin layout in the search fields, since search is typed in romaji.
 * Only a hint: the user can still switch to a kana keyboard.
 */
val LatinKeyboard = LocaleList(Locale("en"))
