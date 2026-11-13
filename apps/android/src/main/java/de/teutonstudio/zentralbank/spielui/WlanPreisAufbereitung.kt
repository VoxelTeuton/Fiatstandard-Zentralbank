package de.teutonstudio.zentralbank.spielui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModel
import com.patrykandpatrick.vico.compose.cartesian.data.LineCartesianLayerModel
import de.teutonstudio.zentralbank.fachlogik.beobachtung.PreisSnapshotBeobachtung
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.schnittstelle.seriesMitGepunkteterAktuellerRunde
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Ein neuer Schlüssel beginnt mit leerem Ergebnis und beendet den bisherigen Producer. */
@Composable
internal fun rememberWlanPreisReihen(historie: List<PreisSnapshotBeobachtung>): State<Map<Rohstoff, WlanDiagrammReihe>?> {
    val schluessel = remember(historie) { Any() }
    return key(schluessel) {
        produceState<Map<Rohstoff, WlanDiagrammReihe>?>(null) {
            value = withContext(Dispatchers.Default) { wlanPreisReihen(historie) }
        }
    }
}

@Composable
internal fun rememberWlanDiagrammModell(reihen: List<WlanDiagrammReihe>): State<CartesianChartModel?> {
    val schluessel = remember(reihen) { Any() }
    return key(schluessel) {
        produceState<CartesianChartModel?>(null) {
            value = withContext(Dispatchers.Default) { wlanDiagrammModell(reihen) }
        }
    }
}

internal fun wlanDiagrammModell(reihen: List<WlanDiagrammReihe>): CartesianChartModel? {
    if (reihen.isEmpty()) return null
    return CartesianChartModel(LineCartesianLayerModel.build {
        reihen.forEach { werte ->
            seriesMitGepunkteterAktuellerRunde(x = werte.x, y = werte.y, aktuelleRundeX = werte.x.last())
        }
    })
}
