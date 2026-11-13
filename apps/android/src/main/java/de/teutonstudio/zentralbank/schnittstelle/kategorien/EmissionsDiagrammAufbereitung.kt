package de.teutonstudio.zentralbank.schnittstelle.kategorien

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModel
import com.patrykandpatrick.vico.compose.cartesian.data.ColumnCartesianLayerModel
import com.patrykandpatrick.vico.compose.cartesian.data.LineCartesianLayerModel
import de.teutonstudio.zentralbank.datenbank.Runde
import de.teutonstudio.zentralbank.datenbank.SpielZeitpunkt
import de.teutonstudio.zentralbank.datenbank.Zahlungsmittel
import de.teutonstudio.zentralbank.schnittstelle.seriesMitGepunkteterAktuellerRunde
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Unveränderliche Werte ohne Referenz auf Spieler- oder Handelsregister-Caches. */
internal data class EmissionsAnleihe(val emittiert: Int, val schuldiger: String,
    val nennwert: Zahlungsmittel, val kupon: Zahlungsmittel)
internal data class EmissionsBalken(val x: Double, val zins: Int, val schuldiger: String)
internal data class AufbereitetesEmissionsDiagramm(val balken: List<EmissionsBalken>, val modell: CartesianChartModel, val emittenten: Set<String>)

@Composable
internal fun rememberEmissionsDiagramm(
    anleihen: List<EmissionsAnleihe>, runden: List<Runde>, spieler: List<String>,
    aktuellerZins: Float, letzteRunde: Int, zeitpunkt: SpielZeitpunkt,
): State<AufbereitetesEmissionsDiagramm?> {
    val schluessel = remember(anleihen, runden, spieler, aktuellerZins, letzteRunde, zeitpunkt) { Any() }
    return key(schluessel) {
        produceState<AufbereitetesEmissionsDiagramm?>(null) {
            value = withContext(Dispatchers.Default) {
                emissionsDiagrammAufbereiten(anleihen, runden, spieler, aktuellerZins, letzteRunde, zeitpunkt)
            }
        }
    }
}

private data class SortierbareEmission(val anleihe: EmissionsAnleihe, val spielerIndex: Int, val nennwert: Int)

internal suspend fun emissionsDiagrammAufbereiten(
    anleihen: List<EmissionsAnleihe>, runden: List<Runde>, spieler: List<String>,
    aktuellerZins: Float, letzteRunde: Int, zeitpunkt: SpielZeitpunkt,
): AufbereitetesEmissionsDiagramm {
    val kontext = currentCoroutineContext()
    kontext.ensureActive()
    val positionen = buildMap { spieler.forEachIndexed { index, name -> putIfAbsent(name, index) } }
    val sortiert = anleihen.map { anleihe ->
        kontext.ensureActive()
        SortierbareEmission(anleihe, positionen[anleihe.schuldiger] ?: spieler.size, anleihe.nennwert.toIntOderNull())
    }.sortedWith(compareBy<SortierbareEmission> { it.anleihe.emittiert }.thenBy { it.spielerIndex }.thenBy { it.nennwert })
    val balken = sortiert.mapNotNull { eintrag ->
        kontext.ensureActive()
        if (eintrag.spielerIndex == spieler.size) return@mapNotNull null
        val anleihe = eintrag.anleihe
        EmissionsBalken(zeitpunkt.xNachZug(anleihe.emittiert, eintrag.spielerIndex),
            (anleihe.nennwert.erhalteZinssatz(anleihe.kupon) * 100).toInt(), anleihe.schuldiger)
    }
    val zinsen = LeitzinsVerlauf(runden, aktuellerZins)
    val werte = List(letzteRunde + 1) { runde -> kontext.ensureActive(); zinsen[runde] }
    val linien = LineCartesianLayerModel.build {
        kontext.ensureActive()
        seriesMitGepunkteterAktuellerRunde(x = werte.indices.toList(), y = werte, zeitpunkt = zeitpunkt)
    }
    val modell = if (balken.isEmpty()) CartesianChartModel(linien) else CartesianChartModel(
        ColumnCartesianLayerModel.build {
            balken.forEach { balken ->
                kontext.ensureActive()
                series(x = listOf(balken.x), y = listOf(balken.zins))
            }
        }, linien)
    return AufbereitetesEmissionsDiagramm(balken, modell, balken.map { it.schuldiger }.toSet())
}
