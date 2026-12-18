package pt.ipt.tpsi.quizarena.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Indigo = Color(0xFF4338CA)
val IndigoDark = Color(0xFF1E1B4B)
val Energy = Color(0xFFFACC15)
val Success = Color(0xFF16A34A)
val Danger = Color(0xFFDC2626)

private val Light = lightColorScheme(
    primary = Indigo,
    onPrimary = Color.White,
    secondary = Color(0xFFCA8A04),
    tertiary = Success,
    error = Danger,
)

private val Dark = darkColorScheme(
    primary = Color(0xFFA5B4FC),
    onPrimary = IndigoDark,
    secondary = Energy,
    tertiary = Color(0xFF4ADE80),
    error = Color(0xFFF87171),
)

@Composable
fun QuizArenaTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
