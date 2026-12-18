package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.R
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.theme.*
import de.teutonstudio.zentralbank.spielui.SpielUiReferenz
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun SeefahrtDialog(
    stand: SpielZustand, von: KartenOrt.Ecke?, schliessen: () -> Unit, waehlen: (KartenOrt) -> Unit,
) = key(SpielUiReferenz(stand)) {
    val daten by produceState<Seeauswahl?>(null) {
        value = withContext(Dispatchers.Default) { seeauswahl(stand) }
    }
    var bohrinseln by remember { mutableStateOf(false) }
    SpielHinweis(
        onDismissRequest = schliessen,
        title = {
            if (stand.zonenwirtschaftAktiv) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(!bohrinseln, { bohrinseln = false }, label = { Text("Häfen") })
                    FilterChip(bohrinseln, { bohrinseln = true }, label = { Text("Bohrinseln") })
                }
            } else Text(if (von == null) "Eigene Häfen" else "Frachter einsetzen")
        },
        confirmButton = { TextButton(onClick = schliessen) { Text("Zur Karte") } },
        text = {
            val auswahl = daten
            if (auswahl == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else key(bohrinseln) {
                LazyColumn(Modifier.fillMaxWidth().testTag("seeauswahl"),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (bohrinseln) bohrinselListe(auswahl, von, waehlen)
                    else hafenListe(stand, auswahl, von, waehlen)
                }
            }
        },
    )
}

private fun LazyListScope.hafenListe(
    stand: SpielZustand, auswahl: Seeauswahl, von: KartenOrt.Ecke?, waehlen: (KartenOrt) -> Unit,
) {
    val haefen = auswahl.haefen.filterNot { it.position == von?.position }
    item {
        Text(if (von == null) "Frachter bauen oder einsetzen" else "Seeweg einrichten",
            style = MaterialTheme.typography.titleMedium)
        Text(when {
            von != null -> "Wähle einen Gegenhafen oder tippe auf der Karte eine freie Küstenecke für einen neuen Hafen an."
            haefen.isEmpty() -> "Baue zuerst einen Hafen an der Küste."
            else -> "Wähle den Heimathafen des Frachters."
        })
    }
    items(haefen) { hafen ->
        val ort = KartenOrt.Ecke(hafen.position)
        Seeziel(R.drawable.handelslinie_frachtschiff,
            "${hafen.typ.anzeigeName()} (${hafen.position.x}, ${hafen.position.y})",
            stand.hafenInfo(hafen, auswahl.frei)) { waehlen(ort) }
    }
}

private fun LazyListScope.bohrinselListe(
    auswahl: Seeauswahl, von: KartenOrt.Ecke?, waehlen: (KartenOrt) -> Unit,
) {
    if (auswahl.inseln.isNotEmpty()) {
        item {
            Text("Ölaufträge", style = MaterialTheme.typography.titleMedium)
            Text(if (von == null) "Wähle eine eigene Bohrinsel, um die Abholung zu verwalten."
                else "Wähle eine eigene Bohrinsel für die Abholung.")
        }
        items(auswahl.inseln) { insel ->
            val ort = KartenOrt.Feld(insel.feld)
            val hafen = auswahl.auftragJeFeld[insel.feld]?.hafen
            val status = if (hafen == null) "Ohne Ölauftrag" else "Ölauftrag zum Hafen (${hafen.x}, ${hafen.y})"
            Seeziel(R.drawable.wirtschaftseinheit_bohrinsel, "Bohrinsel · ${insel.rohoel} Rohöl",
                "${ort.anzeigeText()} · $status") { waehlen(ort) }
        }
    }
    item {
        if (auswahl.inseln.isNotEmpty()) HorizontalDivider()
        Text("Bohrinsel bauen", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
        Text(when {
            !auswahl.hatWasseroel -> "Diese Karte hat keine Wasserölvorkommen. Für Bohrinseln brauchst du eine neue Partie mit Wasseröl."
            auswahl.bauplaetze.isEmpty() -> "Alle Wasserölvorkommen sind bereits bebaut."
            von != null -> "Beende die Zielwahl, um auf einem freien Wasserölvorkommen zu bauen."
            else -> "Wähle ein freies Wasserölvorkommen. Kosten · ${BauteilTyp.BOHRTURM.kosten.alsKostenText()}"
        })
    }
    if (von == null) items(auswahl.bauplaetze) { feld ->
        val ort = KartenOrt.Feld(feld)
        Seeziel(R.drawable.wirtschaftseinheit_bohrinsel, "Wasseröl", ort.anzeigeText()) { waehlen(ort) }
    }
}

@Composable
private fun Seeziel(icon: Int, titel: String, zusatz: String, waehlen: () -> Unit) {
    Surface(onClick = waehlen, shape = MaterialTheme.shapes.small,
        color = blattFarben.auswahl, contentColor = blattFarben.text) {
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Image(painterResource(icon), null, Modifier.size(32.dp))
            Column(Modifier.weight(1f)) {
                Text(titel, style = MaterialTheme.typography.titleSmall)
                Text(zusatz, style = MaterialTheme.typography.bodySmall)
            }
            Symbol(Zeichen.Weiter)
        }
    }
}
