package de.teutonstudio.zentralbank.schnittstelle.kategorien

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import de.teutonstudio.zentralbank.schnittstelle.theme.SpielHinweis
import androidx.compose.material3.Button
import androidx.compose.foundation.background
import androidx.compose.material3.Surface
import androidx.compose.material3.HorizontalDivider
import de.teutonstudio.zentralbank.schnittstelle.theme.blattFarben
import de.teutonstudio.zentralbank.schnittstelle.theme.Leseblatt
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import de.teutonstudio.zentralbank.anwendung.SpielstandUebersicht
import de.teutonstudio.zentralbank.netzwerk.WlanMehrspielerActivity
import de.teutonstudio.zentralbank.schnittstelle.eingabe.Titel

@Composable
fun SpielLaden(
    beiAbbruch: () -> Unit,
    beiLaden: (Long, () -> Unit) -> Unit,
    nachLaden: () -> Unit,
    spielstaende: List<SpielstandUebersicht>,
    beiVerwalten: (() -> Unit)? = null,
    laedt: Boolean = false,
    beiNeustart: ((Long) -> Unit)? = null,
) {
    val context = LocalContext.current
    var auswahl by rememberSaveable { mutableStateOf<Long?>(null) }
    val spielstand = spielstaende.firstOrNull { it.id == auswahl }
    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Spielstände", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            if (beiVerwalten != null) TextButton(onClick = beiVerwalten, enabled = !laedt) { Text("Verwalten") }
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            SpielstandListe(spielstaende, spielstand, { auswahl = it.id }, beiNeustart, laedt)
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = beiAbbruch, enabled = !laedt) { Text("Zurück") }
            if (spielstand != null && spielstand.id >= 0 && spielstand.istLadbar) {
                TextButton(enabled = !laedt, onClick = {
                    context.startActivity(Intent(context, WlanMehrspielerActivity::class.java)
                        .putExtra(WlanMehrspielerActivity.SPIELSTAND, spielstand.id))
                }) { Text("Im WLAN fortsetzen") }
            }
            Button(enabled = !laedt && spielstand?.istLadbar == true, onClick = {
                spielstand?.let { beiLaden(it.id, nachLaden) }
            }) { Text(if (laedt) "Lädt …" else "Weiter") }
        }
    }
}

@Composable
fun SpielstaendeVerwalten(
    beiAbbruch: () -> Unit,
    beiLoeschen: (Long) -> Unit,
    spielstaende: List<SpielstandUebersicht>,
    beiNeustart: ((Long) -> Unit)? = null,
    laedt: Boolean = false,
) {
    var spielstand by remember { mutableStateOf<SpielstandUebersicht?>(null) }
    var zuLoeschenderSpielstand by remember { mutableStateOf<SpielstandUebersicht?>(null) }
    Titel(
        beiLöschen = {
            if (!laedt) zuLoeschenderSpielstand = spielstand?.takeIf { auswahl -> auswahl.id >= 0 }
        },
        beiZurück = beiAbbruch,
        anleitung = remember { mutableStateOf(false) },
    ) {
        SpielstandListe(
            spielstaende = spielstaende,
            auswahl = spielstand,
            beiAuswahl = { spielstand = it },
            beiNeustart = beiNeustart,
            laedt = laedt,
        )
    }

    zuLoeschenderSpielstand?.let { auswahl ->
        SpielHinweis(
            onDismissRequest = { zuLoeschenderSpielstand = null },
            title = { Text("Spielstand löschen?") },
            text = { Text("Spielstand ${auswahl.id} wird dauerhaft gelöscht.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        beiLoeschen(auswahl.id)
                        spielstand = null
                        zuLoeschenderSpielstand = null
                    },
                ) {
                    Text("Löschen")
                }
            },
            dismissButton = {
                TextButton(onClick = { zuLoeschenderSpielstand = null }) {
                    Text("Abbrechen")
                }
            },
        )
    }
}

@Composable
private fun SpielstandListe(
    spielstaende: List<SpielstandUebersicht>,
    auswahl: SpielstandUebersicht?,
    beiAuswahl: (SpielstandUebersicht) -> Unit,
    beiNeustart: ((Long) -> Unit)?,
    laedt: Boolean,
) {
    Box(Modifier.fillMaxSize().background(blattFarben.grund).padding(12.dp), contentAlignment = Alignment.TopCenter) {
        Leseblatt(Modifier.widthIn(max = 880.dp).fillMaxWidth()) {
            if (spielstaende.isEmpty()) Text("Noch keine Spielstände vorhanden.", Modifier.padding(18.dp))
            LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) {
                items(spielstaende, key = { it.id }, contentType = { "spielstand" }) { daten ->
                    val aktiv = auswahl == daten
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !laedt,
                        onClick = { beiAuswahl(daten) },
                        color = if (aktiv) blattFarben.auswahl else blattFarben.papier,
                        contentColor = blattFarben.text,
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            if (aktiv) Text("✓ Ausgewählt", style = MaterialTheme.typography.labelMedium)
                            Text(
                                text = if (daten.id == -1L) "Testspiel" else "Spielnummer: ${daten.id}",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            if (daten.alleinspiel) Text("Nur noch eine Runde", style = MaterialTheme.typography.labelLarge)
                            Text("Runde ${daten.runde}  ·  ${daten.spielerNamen.joinToString()}")
                            daten.ladeFehler?.let { fehler ->
                                Text(
                                    text = "Nicht ladbar: $fehler",
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                    HorizontalDivider()
                }
            }
            if (beiNeustart != null && auswahl != null && auswahl.id >= 0 && auswahl.hatRundeNull) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Ab Runde 0 mit denselben Startbedingungen. Spielstand ${auswahl.id} bleibt erhalten.",
                        Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = { beiNeustart(auswahl.id) }, enabled = !laedt) { Text("Neu starten") }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun LoadGamePreview() {
    Column {
        SpielLaden({}, { _, _ -> }, {}, emptyList())
    }
}
