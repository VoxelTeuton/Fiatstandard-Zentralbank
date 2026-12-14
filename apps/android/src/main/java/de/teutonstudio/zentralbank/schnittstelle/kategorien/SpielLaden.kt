package de.teutonstudio.zentralbank.schnittstelle.kategorien

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
            SpielstandListe(spielstaende, spielstand) { if (!laedt) auswahl = it.id }
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = beiAbbruch, enabled = !laedt) { Text("Zurück") }
            if (spielstand != null && spielstand.id >= 0 && spielstand.istLadbar) {
                TextButton(enabled = !laedt, onClick = {
                    context.startActivity(Intent(context, WlanMehrspielerActivity::class.java))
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
) {
    var spielstand by remember { mutableStateOf<SpielstandUebersicht?>(null) }
    var zuLoeschenderSpielstand by remember { mutableStateOf<SpielstandUebersicht?>(null) }
    Titel(
        beiLöschen = {
            zuLoeschenderSpielstand = spielstand?.takeIf { auswahl -> auswahl.id >= 0 }
        },
        beiZurück = beiAbbruch,
        anleitung = remember { mutableStateOf(false) },
    ) {
        SpielstandListe(
            spielstaende = spielstaende,
            auswahl = spielstand,
            beiAuswahl = { spielstand = it },
        )
    }

    zuLoeschenderSpielstand?.let { auswahl ->
        AlertDialog(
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
) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        items(spielstaende, key = { it.id }, contentType = { "spielstand" }) { daten ->
            Card(
                modifier = Modifier.widthIn(max = 780.dp).fillMaxWidth().padding(4.dp),
                onClick = { beiAuswahl(daten) },
                colors = if (auswahl == daten) {
                    CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                } else {
                    CardDefaults.cardColors()
                },
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = if (daten.id == -1L) "Testspiel" else "Spielnummer: ${daten.id}",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text("Runde ${daten.runde}  ·  ${daten.spielerNamen.joinToString()}")
                    daten.ladeFehler?.let { fehler ->
                        Text(
                            text = "Nicht ladbar: $fehler",
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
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
