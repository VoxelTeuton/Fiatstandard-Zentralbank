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

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import de.teutonstudio.zentralbank.R

internal enum class Geldfluss { SALDO, AUSGABEN, EINNAHMEN }

internal fun auslandsGeld(
    historie: List<AussenhandelsBilanzBeobachtung>, bisRunde: Int, fluss: Geldfluss,
): Map<Rohstoff?, List<Geld>> {
    val runden = historie.associateBy { it.runde }
    return Rohstoff.entries.associateWith { ware ->
        var betrag = Geld.NULL
        (0..bisRunde).map { runde ->
            runden[runde]?.let { bilanz ->
                val saldo = bilanz.werte.firstOrNull { it.rohstoff == ware }?.geld ?: Geld.NULL
                val ausgaben = bilanz.importausgaben.orEmpty().getOrDefault(ware, Geld.NULL)
                betrag = when (fluss) {
                    Geldfluss.SALDO -> saldo
                    Geldfluss.AUSGABEN -> ausgaben
                    Geldfluss.EINNAHMEN -> saldo + ausgaben
                }
            }
            betrag
        }
    }
}

/** Ein Vertrag über mehrere verschiedene Waren hat nur einen Paketpreis. Er
 * erscheint einmal in der Sammelreihe, ohne erfundene Einzelpreise. */
internal fun inlandsGeld(
    belege: List<Handelsbeleg>, sitz: SpielerId?, bisRunde: Int,
): Map<Rohstoff?, List<Geld>> {
    val runden = belege.groupBy { it.runde }
    val saldo = mutableMapOf<Rohstoff?, Geld>()
    val reihen = (Rohstoff.entries + null).associateWith { ArrayList<Geld>() }
    for (runde in 0..bisRunde) {
        for (beleg in runden[runde].orEmpty()) {
            val a = beleg.leistung
            val differenz = a.geforderterGeldbetrag - a.angebotenerGeldbetrag
            val betrag = when (sitz) {
                null -> a.geforderterGeldbetrag + a.angebotenerGeldbetrag
                a.anbieter -> differenz
                beleg.kaeuferOderPartner -> -differenz
                else -> continue
            }
            if (betrag.istNull()) continue
            val ware = (a.angeboteneRohstoffe.keys + a.geforderteRohstoffe.keys).singleOrNull()
            saldo[ware] = (saldo[ware] ?: Geld.NULL) + betrag
        }
        for ((ware, reihe) in reihen) reihe.add(saldo[ware] ?: Geld.NULL)
    }
    return if (null in saldo) reihen else reihen.filterKeys { it != null }
}

@Composable
internal fun Preisbilanz(sicht: SpielBeobachtung, ausland: Boolean, schluss: SpielZustand?) {
    val sitz = sicht.betrachtenderSpieler.takeIf { schluss == null }
    val quelle = SpielUiReferenz(sicht)
    val getrennt = ausland && remember(quelle) {
        sicht.aussenhandelsHistorie.none { b ->
            b.importausgaben == null && b.werte.any { !it.geld.istNull() }
        }
    }
    var richtung by rememberSaveable(ausland, getrennt) { mutableStateOf(Geldfluss.SALDO) }
    val fluss = if (getrennt) richtung else Geldfluss.SALDO
    val ergebnis by key(quelle, fluss, sitz) {
        produceState<Map<Rohstoff?, List<Geld>>?>(null) {
            value = withContext(Dispatchers.Default) {
                if (ausland) auslandsGeld(sicht.aussenhandelsHistorie, sicht.runde, fluss)
                else inlandsGeld(schluss?.handelsbelege ?: sicht.handelsbelege, sitz, sicht.runde)
            }
        }
    }
    val werte = ergebnis
    if (werte == null) {
        CircularProgressIndicator()
        return
    }
    val legende = remember(werte.keys.toList()) {
        werte.keys.map { ware ->
            if (ware == null) DiagrammLegendenEintrag("pakete", "Mischgeschäfte", Color(0xFF685A91), R.drawable.handel)
            else DiagrammLegendenEintrag(ware.name, rohstoffZiele.getValue(ware).eintrag.titel, ware.farbe, ware.rohstoffIconPfad())
        }
    }
    val status = rememberDiagrammLegendenStatus(legende)
    val sichtbar = legende.filter { status.istSichtbar(it.id) }
    fun betraege(eintrag: DiagrammLegendenEintrag) =
        werte.getValue(if (eintrag.id == "pakete") null else Rohstoff.valueOf(eintrag.id))
    val reihen = remember(werte, sichtbar) {
        val x = (0..sicht.runde).toList()
        sichtbar.map { WlanDiagrammReihe(x, betraege(it).map { betrag -> betrag.zuDiagrammMark() }) }
    }
    val modell by rememberWlanDiagrammModell(reihen)
    val titel = when (fluss) {
        Geldfluss.AUSGABEN -> "Importausgaben"
        Geldfluss.EINNAHMEN -> "Exporterlöse"
        Geldfluss.SALDO -> if (ausland) "Export minus Import" else if (sitz == null) "Umsatz" else "Verkauf minus Einkauf"
    }
    val gesamt = werte.values.fold(Geld.NULL) { summe, reihe -> summe + reihe.last() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp)
        .testTag(if (ausland) "preisbilanz-ausland" else "preisbilanz-inland"),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Preisbilanz · ${if (ausland) "Ausland" else "Inland"}", style = MaterialTheme.typography.titleLarge)
        if (getrennt) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(fluss == Geldfluss.SALDO, { richtung = Geldfluss.SALDO }, label = { Text("Saldo") })
            FilterChip(fluss == Geldfluss.AUSGABEN, { richtung = Geldfluss.AUSGABEN }, label = { Text("Importausgaben") })
            FilterChip(fluss == Geldfluss.EINNAHMEN, { richtung = Geldfluss.EINNAHMEN }, label = { Text("Exporterlöse") })
        } else if (ausland) Text("Für diesen Spielstand ist nur der Saldo verfügbar.")
        val wer = if (ausland || sitz == null) "Alle Spieler" else sicht.eigeneWirtschaft.name
        Text("$wer · $titel bis Runde ${sicht.runde} · ${gesamt.zuMarkString()} gesamt")
        if (sichtbar.isEmpty()) Text("Wähle mindestens einen Rohstoff aus.")
        else if (modell == null) Text("Diagramm wird vorbereitet …")
        else CartesianChartHost(
            modifier = Modifier.fillMaxWidth().height(260.dp).testTag("preisbilanz-diagramm"),
            chart = rememberCartesianChart(
                rememberLineCartesianLayer(lineProvider = series(*rememberLinienMitGepunkteterAktuellerRunde(sichtbar).toTypedArray())),
                endAxis = VerticalAxis.rememberEnd(valueFormatter = markAchsenFormatter),
                bottomAxis = rememberVollrundenachse(),
            ),
            model = requireNotNull(modell),
            scrollState = rememberVicoScrollState(),
            zoomState = rememberVicoZoomState(initialZoom = Zoom.Content),
        )
        Wertetabelle("Preisbilanz · $titel", sicht.runde + 1, sichtbar.map { it.bezeichnung }) { runde, spalte ->
            betraege(sichtbar[spalte])[runde].zuMarkString()
        }
        UmschaltbareDiagrammLegende(legende, status)
    }
}
