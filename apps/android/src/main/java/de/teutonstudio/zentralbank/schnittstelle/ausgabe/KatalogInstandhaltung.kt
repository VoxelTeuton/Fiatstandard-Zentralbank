package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.theme.*

internal class BahnhofBeispiel(val geplant: Boolean, vorOrt: Boolean) {
    val bedarf = BauteilTyp.BAHNHOF.verbrauch
    val eigenversorgung = if (vorOrt && geplant) BauteilTyp.KOHLEMINE.ertrag else emptyMap()
    val lagerbedarf = if (geplant) bedarf.mapValues { (ware, n) -> n - eigenversorgung.getOrDefault(ware, 0) }
        .filterValues { it > 0 } else emptyMap()
    val staemme = if (geplant) BauteilTyp.FOERSTER.ertrag.getValue(Rohstoff.STAMM) * 2 else 0
    val bretter = staemme * BauteilTyp.SCHREINER.ertrag.getValue(Rohstoff.BRETTER)
}

@Composable
internal fun KatalogInstandhaltung(oeffnen: (KatalogZiel) -> Unit) {
    var geplant by rememberSaveable { mutableStateOf(true) }
    var mine by rememberSaveable { mutableStateOf(false) }
    var details by rememberSaveable { mutableStateOf(false) }
    val beispiel = BahnhofBeispiel(geplant, mine)
    val blatt = blattFarben
    val farben = WirtschaftsFarben(blatt)
    LazyColumn(Modifier.fillMaxSize().testTag("katalog-detail-liste"), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { KatalogKopf(instandhaltung) }
        item {
            Text("Beispiel  ·  Zugplan → Fixkosten", style = MaterialTheme.typography.titleMedium)
            Surface(Modifier.fillMaxWidth().padding(top = 8.dp), color = blatt.urkunde,
                contentColor = blatt.text, shape = RoundedCornerShape(12.dp)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth().testTag("instand-plan").toggleable(geplant, role = Role.Checkbox,
                        onValueChange = { geplant = it }), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Checkbox(checked = geplant, onCheckedChange = null)
                        Text("Bahnhof", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        Text(if (geplant) "Geplant" else "Ausgesetzt", style = MaterialTheme.typography.labelLarge,
                            color = if (geplant) farben.ertrag else blatt.warnung)
                    }
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Bedarf je Zug", Modifier.weight(1f))
                        beispiel.bedarf.forEach { (art, n) -> KatalogMenge(art, n) }
                    }
                    Row(Modifier.fillMaxWidth().testTag("instand-mine").toggleable(mine, enabled = geplant,
                        role = Role.Switch, onValueChange = { mine = it }), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GebaeudeBild(BauteilTyp.KOHLEMINE, 36)
                        Text("Kohlemine vor Ort", Modifier.weight(1f))
                        Switch(mine, onCheckedChange = null, enabled = geplant)
                    }
                    if (beispiel.eigenversorgung.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Eigenversorgung", Modifier.weight(1f), color = farben.ertrag)
                            beispiel.eigenversorgung.forEach { (art, n) -> KatalogMenge(art, n) }
                        }
                    }
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Aus Lager", style = MaterialTheme.typography.labelLarge)
                            if (geplant) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                beispiel.lagerbedarf.forEach { (art, n) -> KatalogMenge(art, n, 28.dp) }
                            } else Text("0", style = MaterialTheme.typography.titleLarge)
                        }
                        Symbol(Zeichen.Pfeil)
                        Box(Modifier.padding(horizontal = 8.dp).alpha(if (geplant) 1f else .35f)) {
                            GebaeudeBild(BauteilTyp.BAHNHOF, 58)
                        }
                        Symbol(Zeichen.Pfeil)
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Ertrag", style = MaterialTheme.typography.labelLarge)
                            KatalogMenge(Rohstoff.STAMM, beispiel.staemme)
                        }
                    }
                    Surface(color = if (geplant) blatt.auswahl else blatt.papier,
                        contentColor = blatt.text, shape = RoundedCornerShape(8.dp)) {
                        FlowRow(Modifier.fillMaxWidth().padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                            itemVerticalAlignment = Alignment.CenterVertically) {
                            GebaeudeBild(BauteilTyp.SCHREINER, 36)
                            Text(if (geplant) "Schreiner · optional" else "Schreiner pausiert")
                            if (geplant) {
                                KatalogMenge(Rohstoff.STAMM, beispiel.staemme, 26.dp)
                                Symbol(Zeichen.Pfeil)
                                KatalogMenge(Rohstoff.BRETTER, beispiel.bretter, 26.dp)
                            }
                        }
                    }
                    if (!geplant) Text("Unter „Ungeplant“ wieder anhaken. Abgewählte Läufe bleiben aus.",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item("standorte") {
            Text("Versorgung je Zug", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            for (standort in KatalogBereich.INFRASTRUKTUR.eintraege()) {
                val typ = EckGebaeudeTyp.entries.firstOrNull { it.name == standort.id } ?: continue
                Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).testTag("instand-${typ.name}")
                    .clickable(onClickLabel = "Ertragsringe öffnen") { oeffnen(KatalogZiel(KatalogBereich.INFRASTRUKTUR, standort)) },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    KatalogSymbol(standort, 38.dp)
                    Text(standort.titel, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    BauteilTyp.valueOf(typ.name).verbrauch.forEach { (art, n) -> KatalogMenge(art, n, 28.dp) }
                    Symbol(Zeichen.Pfeil)
                }
                HorizontalDivider()
            }
        }
        item("aussenhandel") {
            Text("Außenhandel", style = MaterialTheme.typography.titleLarge)
            Text("Setzt du die Versorgung eines Hafens aus, entfallen seine Hafenpunkte. " +
                "Je mehr Punkte im Bereich bleiben, desto kleiner sind der Aufschlag beim Import und der Abschlag beim Export. " +
                "Ohne freien, versorgten Seehafen sind beide gesperrt.")
        }
        item("belagerung") { Versorgungswege(oeffnen) }
        item {
            HorizontalDivider()
            TextButton(onClick = { details = !details }) {
                Text(if (details) "Weniger anzeigen" else "Zugplan und Verträge  +")
            }
            if (details) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Alles · Geplant · Ungeplant", style = MaterialTheme.typography.titleMedium)
                Text("Gruppieren  →  Zone, Aktivität oder Rohstoff. Die Zugfolge bleibt gleich.")
                Text("Verbindung aus  →  getrennte Abrechnung. Zahlungen bleiben fällig.")
                Text("Rückabwicklungsvertrag", style = MaterialTheme.typography.titleMedium)
                Text("Vertragszeile  →  unterschreiben  →  Gegenzeichnung vor Ort oder per WLAN.")
                Text("Bots und Bank zeichnen automatisch gegen. Gebuchte Geschäfte bleiben bestehen.")
            }
        }
    }
}

@Composable
private fun GebaeudeBild(typ: BauteilTyp, seite: Int) {
    val bild = requireNotNull(typ.bauteilIconPfadOderNull())
    Image(rememberSpielIcon(bild, seite.dp), typ.katalogTitel, Modifier.size(seite.dp))
}

@Composable
private fun Versorgungswege(oeffnen: (KatalogZiel) -> Unit) {
    var belagert by rememberSaveable { mutableStateOf(true) }
    val schritte = remember { KatalogSzenario.BELAGERUNG.schritte() }
    val index = if (belagert) schritte.indexOfFirst { it.volleRunden == 1 } else 0
    Text("Zufahrten zum Bahnhof", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FilterChip(!belagert, { belagert = false }, label = { Text("Eine frei") })
        FilterChip(belagert, { belagert = true }, label = { Text("Beide blockiert") })
    }
    Box(Modifier.widthIn(max = 600.dp).fillMaxWidth()) {
        KatalogSzenarioBrett(KatalogSzenario.BELAGERUNG, KatalogTrennungsbeispiel.SCHIENENBLOCKADE, schritte[index], index)
    }
    FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically) {
        KatalogMenge(Rohstoff.KOHLE, 1)
        Symbol(Zeichen.Pfeil)
        Text(if (belagert) "Belagerungsbestand je voller Runde" else "Eigenversorgung")
    }
    TextButton(onClick = {
        val artikel = KatalogBereich.MILITAER.eintraege().single { it.szenario == KatalogSzenario.BELAGERUNG }
        oeffnen(KatalogZiel(KatalogBereich.MILITAER, artikel))
    }) { Text("Belagerung Schritt für Schritt →") }
}
