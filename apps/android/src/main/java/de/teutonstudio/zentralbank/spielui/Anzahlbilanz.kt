package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.schnittstelle.ausgabe.rohstoffIconPfad
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.patrykandpatrick.vico.compose.cartesian.*
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer.LineProvider.Companion.series
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import de.teutonstudio.zentralbank.fachlogik.beobachtung.AussenhandelsBilanzBeobachtung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.SpielBeobachtung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.*
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.rohstoffZiele
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Ohne freigegebenen Sitz nur die insgesamt umgesetzten Mengen, jede Lieferung einmal. */
internal fun inlandsMengen(
    belege: List<Handelsbeleg>, sitz: SpielerId?, bisRunde: Int,
): Map<Rohstoff, List<Long>> {
    val runden = belege.groupBy { it.runde }
    val ergebnis = Rohstoff.entries.associateWith { ArrayList<Long>() }
    for (runde in 0..bisRunde) {
        val saldo = LongArray(Rohstoff.entries.size)
        for (beleg in runden[runde].orEmpty()) {
            val a = beleg.leistung
            val faktor = when (sitz) {
                null, a.anbieter -> 1L
                beleg.kaeuferOderPartner -> -1L
                else -> continue
            }
            for ((art, n) in a.angeboteneRohstoffe) saldo[art.ordinal] += n * faktor
            for ((art, n) in a.geforderteRohstoffe) saldo[art.ordinal] += if (sitz == null) n.toLong() else -n * faktor
        }
        for (art in Rohstoff.entries) ergebnis.getValue(art).add(saldo[art.ordinal])
    }
    return ergebnis
}

/** Nur die Differenz zum letzten bekannten Gesamtstand gehört in die jeweilige Runde. */
internal fun auslandsMengen(
    historie: List<AussenhandelsBilanzBeobachtung>, bisRunde: Int,
): Map<Rohstoff, List<Long>> {
    val runden = historie.associateBy { it.runde }
    return Rohstoff.entries.associateWith { ware ->
        var stand = 0L
        (0..bisRunde).map { runde ->
            val vorher = stand
            runden[runde]?.let { bilanz ->
                stand = bilanz.werte.firstOrNull { it.rohstoff == ware }?.menge?.toLong() ?: 0L
            }
            stand - vorher
        }
    }
}

@Composable
internal fun Anzahlbilanz(sicht: SpielBeobachtung, ausland: Boolean, schluss: SpielZustand?) {
    val platz = sicht.betrachtenderSpieler.takeIf { schluss == null }
    val quelle = SpielUiReferenz(sicht)
    var daten by remember(quelle, ausland, platz) { mutableStateOf<Map<Rohstoff, List<Long>>?>(null) }
    LaunchedEffect(quelle, ausland, platz) {
        daten = withContext(Dispatchers.Default) {
            if (ausland) auslandsMengen(sicht.aussenhandelsHistorie, sicht.runde)
            else inlandsMengen(schluss?.handelsbelege ?: sicht.handelsbelege, platz, sicht.runde)
        }
    }
    val werte = daten
    if (werte == null) {
        CircularProgressIndicator()
        return
    }
    val legende = remember(werte) {
        Rohstoff.entries.map { ware ->
            DiagrammLegendenEintrag(ware.name, rohstoffZiele.getValue(ware).eintrag.titel, ware.farbe, ware.rohstoffIconPfad())
        }
    }
    val status = rememberDiagrammLegendenStatus(legende)
    val sichtbar = legende.filter { status.istSichtbar(it.id) }
    val reihen = remember(werte, sichtbar) {
        val x = (0..sicht.runde).toList()
        sichtbar.map { WlanDiagrammReihe(x, werte.getValue(Rohstoff.valueOf(it.id)).map(Long::toDouble)) }
    }
    val modell by rememberWlanDiagrammModell(reihen)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp)
        .testTag(if (ausland) "anzahlbilanz-ausland" else "anzahlbilanz-inland"),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Anzahlbilanz · ${if (ausland) "Ausland" else "Inland"}", style = MaterialTheme.typography.titleLarge)
        Text(when {
            ausland -> "Alle Spieler · Export minus Import in Stück, je Runde"
            platz == null -> "Alle Spieler · Gehandelte Stückzahlen, je Runde"
            else -> "${sicht.eigeneWirtschaft.name} · Verkauf minus Einkauf in Stück, je Runde"
        })
        if (sichtbar.isEmpty()) Text("Wähle mindestens einen Rohstoff aus.")
        else if (modell == null) Text("Diagramm wird vorbereitet …")
        else CartesianChartHost(
            modifier = Modifier.fillMaxWidth().height(260.dp).testTag("anzahlbilanz-diagramm"),
            chart = rememberCartesianChart(
                rememberLineCartesianLayer(lineProvider = series(*rememberLinienMitGepunkteterAktuellerRunde(sichtbar).toTypedArray())),
                endAxis = VerticalAxis.rememberEnd(valueFormatter = stueckAchsenFormatter),
                bottomAxis = rememberVollrundenachse(),
            ),
            model = requireNotNull(modell),
            scrollState = rememberVicoScrollState(),
            zoomState = rememberVicoZoomState(initialZoom = Zoom.Content),
        )
        Wertetabelle("Anzahlbilanz", sicht.runde + 1, sichtbar.map { it.bezeichnung }) { runde, spalte ->
            "${werte.getValue(Rohstoff.valueOf(sichtbar[spalte].id))[runde]} Stück"
        }
        UmschaltbareDiagrammLegende(legende, status)
    }
}
