package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp.*
import de.teutonstudio.zentralbank.schnittstelle.theme.blattFarben

/** Die Startausstattung ist bereits im Bestand enthalten, bevor sie auf dem Brett steht. */
internal fun gebauteBauteile(
    bestand: Map<BauteilTyp, Int>,
    nochZuPlatzieren: Map<BauteilTyp, Int>?,
): Map<BauteilTyp, Int> = bestand.mapValues { (typ, menge) ->
    menge - (nochZuPlatzieren?.get(typ) ?: 0)
}.filterValues { it > 0 }

private val saldoZeilen = buildList {
    val bahnhoefe = listOf(HAUPTBAHNHOF, GROSSBAHNHOF, BAHNHOF)
    val haefen = listOf(GROSSHAFEN, HAFEN)
    add(bahnhoefe)
    add(haefen)
    for (typ in BauteilTyp.entries) {
        if (typ !in bahnhoefe && typ !in haefen) add(listOf(typ))
    }
}

@Composable
internal fun SaldoBauwerke(bestand: Map<BauteilTyp, Int>) {
    val zeilen = saldoZeilen.filter { gruppe -> gruppe.any { bestand.getOrDefault(it, 0) > 0 } }
    if (zeilen.isEmpty()) {
        Text("Keine Bauteile", Modifier.padding(5.dp))
        return
    }

    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.small,
        color = blattFarben.papier, contentColor = blattFarben.text) {
        Column(Modifier.padding(horizontal = 8.dp)) {
            zeilen.forEachIndexed { index, gruppe ->
                key(gruppe) {
                    if (index > 0) HorizontalDivider()
                    BauwerkZeile(gruppe, bestand)
                }
            }
        }
    }
}

@Composable
private fun BauwerkZeile(gruppe: List<BauteilTyp>, bestand: Map<BauteilTyp, Int>) {
    val typen = gruppe.filter { bestand.getOrDefault(it, 0) > 0 }
    val anzahl = typen.sumOf { bestand.getValue(it) }
    if (gruppe.singleOrNull() == EISENBAHNLINIE) {
        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).testTag("saldo-bauwerk:EISENBAHNLINIE"),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(rememberSpielIcon(requireNotNull(EISENBAHNLINIE.bauteilIconPfadOderNull()), 44.dp),
                "Schienen", Modifier.size(44.dp).testTag("saldo-symbol:EISENBAHNLINIE"))
            Text("$anzahl km", style = MaterialTheme.typography.titleMedium)
        }
        return
    }
    val beschreibung = typen.joinToString { "${it.katalogTitel}, ${bestand.getValue(it)} Stück" }
    val symbole = typen.associateWith { rememberSpielIcon(requireNotNull(it.bauteilIconPfadOderNull()), 44.dp) }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        // Kurze Reihen passen sich der Karte an. Lange Reihen bleiben einzeln scrollbar.
        val groesse = ((maxWidth + 4.dp) / anzahl - 4.dp).coerceIn(32.dp, 44.dp)
        LazyRow(
            Modifier.fillMaxWidth().testTag("saldo-bauwerk:${gruppe.last().name}")
                .semantics { contentDescription = beschreibung },
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            typen.forEach { typ ->
                items(bestand.getValue(typ)) {
                    Image(symbole.getValue(typ), contentDescription = null,
                        modifier = Modifier.size(groesse).testTag("saldo-symbol:${typ.name}"))
                }
            }
        }
    }
}
