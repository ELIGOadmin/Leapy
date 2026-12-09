package no.leapy.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import no.leapy.app.CarViewModel
import no.leapy.app.UiState

/**
 * How fresh the car's data is: a green dot and "Live" when the car reported within the last two
 * minutes, the age when it is older, and "Bilen sover" with a tap-to-wake when it is old.
 * There is no big pull-to-refresh wheel: this line alone shows that the app is fetching.
 */
@Composable
fun FreshnessLine(state: UiState, onWake: () -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(15_000); now = System.currentTimeMillis() } }

    val carTime = state.status?.collectedAtMillis
    val at = carTime ?: state.lastFetchMillis ?: return
    val age = (now - at).coerceAtLeast(0)
    val stale = carTime != null && age > CarViewModel.STALE_MS

    val (dot, text) = when {
        state.waking -> null to "Henter fersk status fra bilen…"
        age < 2 * 60_000 -> C.Accent to "Live · ${hhmm(at)}"
        !stale -> C.Accent.copy(alpha = 0.5f) to "Oppdatert ${ago(at)}"
        else -> C.Warn to "Bilen sover · data fra ${ago(at)} · trykk for å vekke"
    }
    Row(
        Modifier.padding(top = 4.dp).then(if (stale && !state.waking) Modifier.clickable(onClick = onWake) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The only sign that the app is working: a small spinner in place of the dot.
        if (dot == null || state.refreshing) {
            CircularProgressIndicator(Modifier.size(9.dp), color = C.Sub, strokeWidth = 1.5.dp)
        } else {
            Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
        }
        Spacer(Modifier.width(6.dp))
        Text(text, fontSize = 12.sp, color = if (stale && !state.waking) C.Warn else C.Faint)
    }
}

private val hhmmFormat = java.text.SimpleDateFormat("HH:mm", java.util.Locale("nb", "NO"))

/** Clock time of the last update, e.g. 11:42. */
private fun hhmm(millis: Long): String = synchronized(hhmmFormat) { hhmmFormat.format(java.util.Date(millis)) }
