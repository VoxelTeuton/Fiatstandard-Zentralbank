package de.teutonstudio.zentralbank.schnittstelle.domain

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Nur unveränderliche Fachhistorien; der veränderliche Legacy-Spielzustand bleibt beim Aufrufer. */
@Composable
internal fun rememberFachFinanzverlauf(
    historie: List<SpielZustand>,
    berechnen: suspend (List<SpielZustand>) -> List<SpielerFinanzstand> = ::fachFinanzverlaufBerechnen,
): State<List<SpielerFinanzstand>?> {
    val berechnung = rememberUpdatedState(berechnen)
    // Keine vollständige Historie als Compose-Gruppenschlüssel hashen.
    val schluessel = remember(historie) { Any() }
    return key(schluessel) {
        produceState<List<SpielerFinanzstand>?>(null) {
            value = withContext(Dispatchers.Default) { berechnung.value(historie) }
        }
    }
}

internal suspend fun fachFinanzverlaufBerechnen(historie: List<SpielZustand>): List<SpielerFinanzstand> =
    historie.map { zustand ->
        currentCoroutineContext().ensureActive()
        listOf(zustand).zuSpielerFinanzverlauf().single()
    }
