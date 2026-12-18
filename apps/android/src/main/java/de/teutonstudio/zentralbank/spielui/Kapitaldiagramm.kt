package de.teutonstudio.zentralbank.spielui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.patrykandpatrick.vico.compose.cartesian.*
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer.LineProvider.Companion.series
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import de.teutonstudio.zentralbank.R
import de.teutonstudio.zentralbank.fachlogik.auswertung.KapitalAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.Kapitalpunkt
import de.teutonstudio.zentralbank.fachlogik.auswertung.Kapitalreihe
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.*
import de.teutonstudio.zentralbank.schnittstelle.theme.Leseblatt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class Kennzahl(val titel: String, val wert: (Kapitalpunkt) -> Geld) {
    MARKTWERT("Marktwert", Kapitalpunkt::marktwert),
    ANLEIHEN("Anleihenwert", Kapitalpunkt::anleihenwert),
    BANK("Geschäftsbank-Anleihen", Kapitalpunkt::geschaeftsbank),
    PRIVAT("Spieler-Anleihen", Kapitalpunkt::mitspieler),
    ZINSEN("Zinsen an die Zentralbank", Kapitalpunkt::bankzinsen),
}

@Composable
internal fun LokaleKapitalansicht(
    seite: EventDatenseite, stand: SpielZustand, runden: List<SpielZustand>,
    bankzinsen: () -> Map<Int, Map<SpielerId, Geld>>, inhalt: @Composable () -> Unit,
) {
    Kapitalansicht(seite, SpielUiReferenz(stand), laden = {
        val zinsen = bankzinsen()
        withContext(Dispatchers.Default) { KapitalAuswertung.verlauf(runden, stand, zinsen) }
    }, inhalt)
}

@Composable
internal fun Kapitalansicht(
    seite: EventDatenseite, quelle: Any, laden: suspend () -> List<Kapitalreihe>,
    inhalt: @Composable () -> Unit,
) {
    val start = when (seite) {
        EventDatenseite.SALDO -> Kennzahl.MARKTWERT
        EventDatenseite.SCHULDEN -> Kennzahl.ANLEIHEN
        EventDatenseite.WAEHRUNGSPOLITIK -> Kennzahl.ZINSEN
        else -> return inhalt()
    }
    var auswahl by rememberSaveable(seite) { mutableStateOf<Kennzahl?>(null) }
    val status = rememberSaveableStateHolder()
    val offen = auswahl
    BackHandler(offen != null) { auswahl = null }
    Column(Modifier.fillMaxSize()) {
        FlowRow(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(offen == null, { auswahl = null }, label = { Text("Übersicht") })
            FilterChip(offen != null, { auswahl = offen ?: start }, label = {
                Text(if (start == Kennzahl.ANLEIHEN) "Anleihen vergleichen" else start.titel)
            })
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            if (offen == null) status.SaveableStateProvider("uebersicht", inhalt)
            else {
                val verlauf by key(quelle) { produceState<List<Kapitalreihe>?>(null) { value = laden() } }
                val daten = verlauf
                when {
                    daten == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                    daten.isEmpty() -> Text("Für diese Partie liegen keine Verlaufsdaten vor.", Modifier.padding(16.dp))
                    else -> BlattBereich {
                        Leseblatt(Modifier.fillMaxWidth()) {
                            Column(Modifier.verticalScroll(rememberScrollState()).padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (start == Kennzahl.ANLEIHEN) {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        for (art in listOf(Kennzahl.ANLEIHEN, Kennzahl.BANK, Kennzahl.PRIVAT)) {
                                            FilterChip(offen == art, { auswahl = art }, label = { Text(art.titel) })
                                        }
                                    }
                                }
                                Kapitaldiagramm(daten, offen)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Kapitaldiagramm(daten: List<Kapitalreihe>, art: Kennzahl) {
    val legende = remember(daten, art) {
        daten.mapIndexed { i, reihe ->
            val aktuell = art.wert(reihe.punkte.last()).zuMarkString()
            DiagrammLegendenEintrag(reihe.id.wert, "${reihe.name} · $aktuell",
                erhalteSpielerFarbe(reihe.farbe?.ordinal ?: i), R.drawable.siedler)
        }
    }
    val status = rememberDiagrammLegendenStatus(legende)
    val sichtbar = legende.filter { status.istSichtbar(it.id) }
    val auswahl = remember(daten, sichtbar) { daten.filter { status.istSichtbar(it.id.wert) } }
    val runden = remember(daten) { daten.first().punkte.map { it.runde } }
    val reihen = remember(auswahl, art) {
        auswahl.map { reihe -> WlanDiagrammReihe(reihe.punkte.map { it.runde },
            reihe.punkte.map { art.wert(it).zuDiagrammMark() }) }
    }
    val modell by rememberWlanDiagrammModell(reihen)
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically) {
        Text("${art.titel} · Runde ${runden.last()}", style = MaterialTheme.typography.titleLarge)
        Wertetabelle(art.titel, runden.size, auswahl.map { it.name },
            zeitpunkt = { "Runde ${runden[it]}" }) { i, spalte ->
            art.wert(auswahl[spalte].punkte[i]).zuMarkString()
        }
    }
    when (art) {
        Kennzahl.ZINSEN -> {
            val gesamt = remember(daten) {
                daten.fold(Geld.NULL) { summe, reihe -> reihe.punkte.fold(summe) { s, punkt -> s + punkt.bankzinsen } }
            }
            val runde = daten.fold(Geld.NULL) { summe, reihe -> summe + reihe.punkte.last().bankzinsen }
            Text("Über Geschäftsbanken gezahlte Zinsen je Runde und Spieler")
            Text("Alle Spieler · Diese Runde ${runde.zuMarkString()} · Insgesamt ${gesamt.zuMarkString()}",
                style = MaterialTheme.typography.titleMedium)
        }
        Kennzahl.MARKTWERT -> Text("Marktwert je Spieler in Mark")
        else -> Text("Ausstehendes Sondervermögen je Emittent in Mark, ohne Zinsen")
    }
    UmschaltbareDiagrammLegende(legende, status)
    when {
        sichtbar.isEmpty() -> Text("Wähle mindestens einen Spieler aus.")
        runden.size == 1 -> Text("Die Verlaufskurven erscheinen ab dem zweiten Rundenstand.")
        modell == null -> LinearProgressIndicator()
        else -> CartesianChartHost(
            modifier = Modifier.fillMaxWidth().height(260.dp).testTag("kapital-${art.name}"),
            chart = rememberCartesianChart(
                rememberLineCartesianLayer(lineProvider = series(*rememberLinienMitGepunkteterAktuellerRunde(sichtbar).toTypedArray())),
                endAxis = VerticalAxis.rememberEnd(valueFormatter = markAchsenFormatter),
                bottomAxis = rememberVollrundenachse(),
            ),
            model = requireNotNull(modell),
            scrollState = rememberVicoScrollState(),
            zoomState = rememberVicoZoomState(initialZoom = Zoom.Content),
        )
    }
}
