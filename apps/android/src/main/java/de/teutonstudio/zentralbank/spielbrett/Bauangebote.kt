package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.rememberSpielIcon
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.rohstoffIconPfad
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class Bauhandel(
    val einholen: (SpielerId, Map<Rohstoff, Int>) -> List<SpielAktion.HandelsangebotErstellen>,
    val anfragen: (SpielAktion.HandelsangebotErstellen, (Boolean) -> Unit) -> Unit,
    val pruefen: (HandelsAngebotId) -> Unit,
)

/** Auch Tauschangebote berücksichtigen. Abgegebenes Baumaterial kann einen neuen Mangel erzeugen. */
internal fun passendeMarktangebote(stand: SpielZustand, kosten: Map<Rohstoff, Int>): List<HandelsAngebot> {
    val ich = stand.aktiverSpieler ?: return emptyList()
    val frei = stand.frei(ich)
    val bestand = stand.spieler.single { it.id == ich }.rohstoffe
    return stand.handelsAngebote.filter { a ->
        a.status == HandelsAngebotStatus.OFFEN && a.anbieter != ich && a.anbieter !in stand.ausgeschiedeneSpieler &&
            (a.empfaenger == null || a.empfaenger == ich) && Unterschrift.gueltig(a.kuerzel) && frei.deckt(a) &&
            kosten.entries.sumOf { (ware, n) ->
                val fehlt = n.toLong() - bestand.getOrDefault(ware, 0)
                val danach = fehlt - a.angeboteneRohstoffe.getOrDefault(ware, 0) + a.geforderteRohstoffe.getOrDefault(ware, 0)
                fehlt.coerceAtLeast(0) - danach.coerceAtLeast(0)
            } > 0
    }
}

@Composable
internal fun Bauangebote(plan: GepruefterBauplan, handel: Bauhandel, modifier: Modifier) = key(plan.quelle) {
    val stand = plan.quelle.zustand
    val ich = requireNotNull(stand.aktiverSpieler)
    val namen = remember { stand.spieler.associate { it.id to it.name } }
    val markt = remember { passendeMarktangebote(stand, plan.kosten) }
    val anfragen by produceState<List<SpielAktion.HandelsangebotErstellen>?>(null) {
        value = withContext(Dispatchers.Default) { handel.einholen(ich, plan.fehlende) }
    }
    var wartet by remember { mutableStateOf(false) }
    LazyColumn(modifier.testTag("bau-angebote"), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("Noch benötigt · ${plan.fehlende.alsKostenText()}", style = MaterialTheme.typography.titleMedium)
            Text("Erst die Gegenzeichnung übernimmt den Handel in den Zugplan.")
        }
        items(markt) { a ->
            HorizontalDivider()
            Text("Angebot von ${namen[a.anbieter]}", style = MaterialTheme.typography.titleMedium)
            fun leistung(waren: Map<Rohstoff, Int>, geld: Geld) = listOfNotNull(
                waren.takeIf { it.isNotEmpty() }?.alsKostenText(), geld.takeUnless { it.istNull() }?.zuMarkString()
            ).joinToString(" + ")
            Text("${leistung(a.angeboteneRohstoffe, a.angebotenerGeldbetrag)} gegen " +
                leistung(a.geforderteRohstoffe, a.geforderterGeldbetrag))
            a.mindestabnahme?.let { Text("Teilmenge ab $it möglich") }
            OutlinedButton(onClick = { handel.pruefen(a.id) }, enabled = !wartet) { Text("Vertrag prüfen") }
        }
        if (anfragen == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        else if (markt.isEmpty() && anfragen.isNullOrEmpty()) item {
            Text("Zurzeit gibt es kein passendes Angebot, auch für Teilmengen.")
        }
        items(anfragen.orEmpty()) { vorschlag ->
            val (ware, maximal) = vorschlag.geforderteRohstoffe.entries.single()
            val preis = vorschlag.angebotenerGeldbetrag.geteiltDurch(maximal)
            var menge by rememberSaveable(vorschlag) { mutableIntStateOf(maximal) }
            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Image(rememberSpielIcon(ware.rohstoffIconPfad(), 36.dp), null, Modifier.size(36.dp))
                Column {
                    Text("${ware.bauName()} · ${namen[vorschlag.empfaenger]}", style = MaterialTheme.typography.titleMedium)
                    Text("$maximal von ${plan.fehlende[ware]} lieferbar · ${preis.zuMarkString()} je Stück")
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                if (maximal > 1) {
                    OutlinedButton(onClick = { menge-- }, enabled = !wartet && menge > 1) { Text("−") }
                    Text(menge.toString())
                    OutlinedButton(onClick = { menge++ }, enabled = !wartet && menge < maximal) { Text("+") }
                }
                Button(enabled = !wartet, onClick = {
                    if (wartet) return@Button
                    wartet = true
                    handel.anfragen(vorschlag.copy(geforderteRohstoffe = mapOf(ware to menge),
                        angebotenerGeldbetrag = preis * menge)) { wartet = false }
                }) { Text("$menge für ${(preis * menge).zuMarkString()} anfragen") }
            }
        }
    }
}
