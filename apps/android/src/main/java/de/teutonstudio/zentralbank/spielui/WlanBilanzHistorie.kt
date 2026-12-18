package de.teutonstudio.zentralbank.spielui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import de.teutonstudio.zentralbank.fachlogik.beobachtung.AussenhandelsBilanzBeobachtung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.RohstoffBilanzBeobachtung
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class WlanBilanzReihen(
    val geld: Map<Rohstoff, WlanDiagrammReihe>,
    val mengen: Map<Rohstoff, WlanDiagrammReihe>,
)

internal fun wlanBilanzReihen(historie: List<AussenhandelsBilanzBeobachtung>): WlanBilanzReihen {
    val x = historie.map { it.runde }
    val geld = Array(Rohstoff.entries.size) { ArrayList<Double>(historie.size) }
    val mengen = Array(Rohstoff.entries.size) { ArrayList<Double>(historie.size) }
    val ersteWerte = arrayOfNulls<RohstoffBilanzBeobachtung>(Rohstoff.entries.size)
    val vorher = LongArray(Rohstoff.entries.size)
    historie.forEach { bilanz ->
        ersteWerte.fill(null)
        bilanz.werte.forEach { wert ->
            if (ersteWerte[wert.rohstoff.ordinal] == null) ersteWerte[wert.rohstoff.ordinal] = wert
        }
        Rohstoff.entries.forEach { rohstoff ->
            val wert = ersteWerte[rohstoff.ordinal]
            geld[rohstoff.ordinal].add(wert?.geld?.zuDiagrammMark() ?: 0.0)
            val stand = wert?.menge?.toLong() ?: 0L
            mengen[rohstoff.ordinal].add((stand - vorher[rohstoff.ordinal]).toDouble())
            vorher[rohstoff.ordinal] = stand
        }
    }
    return WlanBilanzReihen(
        Rohstoff.entries.associateWith { WlanDiagrammReihe(x, geld[it.ordinal]) },
        Rohstoff.entries.associateWith { WlanDiagrammReihe(x, mengen[it.ordinal]) },
    )
}

@Composable
internal fun rememberWlanBilanzReihen(historie: List<AussenhandelsBilanzBeobachtung>): State<WlanBilanzReihen?> {
    val schluessel = remember(historie) { Any() }
    return key(schluessel) {
        produceState<WlanBilanzReihen?>(null) {
            value = withContext(Dispatchers.Default) { wlanBilanzReihen(historie) }
        }
    }
}
