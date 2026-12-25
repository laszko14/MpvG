package app.marlboroadvance.mpvex.ui.player.controls

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.marlboroadvance.mpvex.ui.player.PlayerUpdates
import kotlinx.coroutines.delay

private const val BRIEF_MS = 1000L

/**
 * Prędkość pokazywana przy przytrzymaniu filmu; zmiana wartości pokazuje dymek na nowo.
 * null = inny komunikat albo prędkość zablokowana (ten dymek zostaje, bo jego dotknięcie przywraca 1x).
 */
internal fun holdSpeedKey(update: PlayerUpdates): Any? = when (update) {
    is PlayerUpdates.MultipleSpeed -> update
    is PlayerUpdates.DynamicSpeedControl -> update.speed
    is PlayerUpdates.SpeedLockHint -> update.speed.takeUnless { update.isLocked }
    else -> null
}

/** true przez sekundę od każdej zmiany [key] na inną wartość niż null. */
@Composable
internal fun isShownBriefly(key: Any?): Boolean {
    var expired by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key) {
        if (key != null) {
            delay(BRIEF_MS)
            expired = true
        }
    }
    return key != null && !expired
}
