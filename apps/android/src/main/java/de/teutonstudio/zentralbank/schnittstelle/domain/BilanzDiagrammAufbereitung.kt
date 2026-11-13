package de.teutonstudio.zentralbank.schnittstelle.domain

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModel
import com.patrykandpatrick.vico.compose.cartesian.data.LineCartesianLayerModel
import de.teutonstudio.zentralbank.datenbank.SpielZeitpunkt
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.schnittstelle.leeresLinienDiagrammModell
import de.teutonstudio.zentralbank.schnittstelle.rundenDiagrammMaxX
import de.teutonstudio.zentralbank.schnittstelle.seriesMitGepunkteterAktuellerRunde
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sign

internal data class AufbereitetesBilanzDiagramm(val modell: CartesianChartModel, val maximalbetrag: Double)

@Composable
internal fun rememberBilanzDiagramm(
    verlauf: List<SpielerFinanzstand>,
    spielerName: String?,
    sichtbareReihen: List<Int>,
    zeitpunkt: SpielZeitpunkt,
    exponent: Float,
): State<AufbereitetesBilanzDiagramm?> {
    val schluessel = remember(verlauf, spielerName, sichtbareReihen, zeitpunkt, exponent) { Any() }
    return key(schluessel) {
        produceState<AufbereitetesBilanzDiagramm?>(null) {
            value = withContext(Dispatchers.Default) {
                bilanzDiagrammAufbereiten(verlauf, spielerName, sichtbareReihen, zeitpunkt, exponent)
            }
        }
    }
}

/** Reihenfolge entspricht den vier Legenden der individuellen bzw. globalen Bilanz. */
internal suspend fun bilanzDiagrammAufbereiten(
    verlauf: List<SpielerFinanzstand>,
    spielerName: String?,
    sichtbareReihen: List<Int>,
    zeitpunkt: SpielZeitpunkt,
    exponent: Float,
): AufbereitetesBilanzDiagramm {
    val kontext = currentCoroutineContext()
    kontext.ensureActive()
    if (sichtbareReihen.isEmpty() || verlauf.isEmpty()) {
        return AufbereitetesBilanzDiagramm(leeresLinienDiagrammModell(rundenDiagrammMaxX(zeitpunkt, verlauf.size)), 0.0)
    }
    val spieler = spielerName?.let(::SpielerId)
    val x = ArrayList<Int>(verlauf.size)
    val reihen = sichtbareReihen.map { ArrayList<Double>(verlauf.size) }
    var maximum = 0.0
    for (stand in verlauf) {
        kontext.ensureActive()
        x += stand.runde
        sichtbareReihen.forEachIndexed { index, art ->
            val wert = if (spieler == null) when (art) {
                0 -> stand.geld.values.sumOf { it.zuDiagrammMark() }
                1 -> stand.geld.values.sumOf { it.zuDiagrammMark() } + stand.auslandskonto.zuDiagrammMark()
                2 -> stand.schulden.values.sumOf { it.zuDiagrammMark() }
                3 -> stand.bankkonto.zuDiagrammMark()
                else -> error("Unbekannte Bilanzreihe: $art")
            } else when (art) {
                0 -> stand.geld[spieler]?.zuDiagrammMark() ?: 0.0
                1 -> stand.marktwert[spieler]?.zuDiagrammMark() ?: 0.0
                2 -> stand.schulden[spieler]?.zuDiagrammMark() ?: 0.0
                3 -> stand.bankschulden[spieler]?.zuDiagrammMark() ?: 0.0
                else -> error("Unbekannte Bilanzreihe: $art")
            }
            reihen[index] += wert
            maximum = maxOf(maximum, abs(wert))
        }
    }
    val modell = CartesianChartModel(LineCartesianLayerModel.build {
        reihen.forEach { werte ->
            kontext.ensureActive()
            seriesMitGepunkteterAktuellerRunde(x = x,
                y = werte.map { wert -> wert.aufBilanzAchse(exponent, maximum) }, zeitpunkt = zeitpunkt)
        }
    })
    return AufbereitetesBilanzDiagramm(modell, maximum)
}

internal fun Double.aufBilanzAchse(exponent: Float, maximalbetrag: Double): Double =
    if (exponent <= 1f || maximalbetrag <= 0.0 || this == 0.0) this
    else sign * maximalbetrag * (abs(this) / maximalbetrag).pow(1.0 / exponent.toDouble())
