package de.teutonstudio.zentralbank.spielui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.remember
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Die Gleichheitsprüfung beim Abholen großer StateFlow-Snapshots läuft im
 * Hintergrund. Compose übernimmt Referenzen ohne erneuten Inhaltsvergleich.
 * Der Collector endet mit der Composition; eine neue Quelle startet mit ihrem Wert. */
@Composable
internal fun <T> StateFlow<T>.collectAsReferenzState(): State<T> {
    val quelle = SpielUiReferenz(this)
    val ergebnis = remember(quelle) { mutableStateOf(value, referentialEqualityPolicy()) }
    LaunchedEffect(quelle) {
        withContext(Dispatchers.Default) { collect { ergebnis.value = it } }
    }
    return ergebnis
}
