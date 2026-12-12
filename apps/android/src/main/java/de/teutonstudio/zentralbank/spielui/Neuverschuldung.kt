package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.AnleiheId
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun LokaleNeuverschuldung(
    zustand: SpielZustand,
    beiUebernehmen: (SpielAktion.AnleiheAufstocken, (Boolean) -> Unit) -> Unit,
) {
    val spieler = zustand.aktiverSpieler ?: return
    val bestaende = remember(zustand.anleihen, zustand.bankAnleihen, spieler) {
        zustand.bankAnleihen.mapNotNull(zustand.anleihen::get)
            .filter { it.emittent == spieler }.associate { it.id to it.nennwert }
    }
    if (bestaende.isEmpty()) return
    val aktionen by produceState(emptyList<SpielAktion.AnleiheAufstocken>(), SpielUiReferenz(zustand)) {
        value = withContext(Dispatchers.Default) {
            AktionsAuswertung.erlaubteAktionenVomTyp(zustand, spieler, SpielAktion.AnleiheAufstocken::class)
                .aktionen.filterIsInstance<SpielAktion.AnleiheAufstocken>()
        }
    }
    Neuverschuldung(aktionen, bestaende, zustand.leitzins.wert, beiUebernehmen, Modifier.padding(8.dp))
}

@Composable
internal fun Neuverschuldung(
    aktionen: List<SpielAktion.AnleiheAufstocken>,
    bankanleihen: Map<AnleiheId, Geld>,
    leitzins: Int,
    beiUebernehmen: (SpielAktion.AnleiheAufstocken, (Boolean) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val auswahl = aktionen.filter { it.alteAnleihe in bankanleihen }
    var offen by rememberSaveable { mutableStateOf(false) }
    var anleiheId by rememberSaveable { mutableStateOf<String?>(null) }
    if (auswahl.isEmpty()) return
    OutlinedButton(onClick = { offen = true }, modifier = modifier) { Text("Neuverschuldung") }
    val kandidat = auswahl.firstOrNull { it.alteAnleihe.wert == anleiheId } ?: auswahl.singleOrNull()
    if (offen && kandidat == null) {
        AlertDialog(
            onDismissRequest = { offen = false },
            title = { Text("Anleihe für Neuverschuldung wählen") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    auswahl.forEach { aktion ->
                        val alt = bankanleihen.getValue(aktion.alteAnleihe)
                        TextButton(onClick = { anleiheId = aktion.alteAnleihe.wert }) {
                            Text("${alt.zuMarkString()} · ${aktion.alteAnleihe.wert}")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { offen = false }) { Text("Schließen") } },
        )
    } else if (offen && kandidat != null) {
        NeuverschuldungFormular(kandidat, bankanleihen.getValue(kandidat.alteAnleihe), leitzins,
            beiSchliessen = { offen = false; anleiheId = null },
            beiUebernehmen = { aktion, antwort ->
                beiUebernehmen(aktion) { erfolgreich ->
                    antwort(erfolgreich)
                    if (erfolgreich) {
                        offen = false
                        anleiheId = null
                    }
                }
            })
    }
}

@Composable
private fun NeuverschuldungFormular(
    kandidat: SpielAktion.AnleiheAufstocken,
    alterNennwert: Geld,
    leitzins: Int,
    beiSchliessen: () -> Unit,
    beiUebernehmen: (SpielAktion.AnleiheAufstocken, (Boolean) -> Unit) -> Unit,
) {
    var nennwert by rememberSaveable(kandidat.alteAnleihe.wert) { mutableStateOf(kandidat.neuerNennwert.eingabe()) }
    var zins by rememberSaveable(kandidat.alteAnleihe.wert) { mutableStateOf(kandidat.zinsBasispunkte.toString()) }
    var laufzeit by rememberSaveable(kandidat.alteAnleihe.wert) { mutableStateOf(kandidat.laufzeitRunden.toString()) }
    var abgelehnt by remember { mutableStateOf(false) }
    val neuerNennwert = runCatching { geldEingabe(nennwert) }.getOrNull()
    val zinswert = zins.toIntOrNull()
    val laufzeitwert = laufzeit.toIntOrNull()
    val gueltig = neuerNennwert != null && neuerNennwert > alterNennwert && neuerNennwert <= kandidat.neuerNennwert &&
        zinswert != null && zinswert >= leitzins && laufzeitwert != null && laufzeitwert > 0
    val ueberschuss = neuerNennwert?.takeIf { it > alterNennwert }?.let { it - alterNennwert }
    AlertDialog(
        onDismissRequest = beiSchliessen,
        title = { Text("Neuverschuldung") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Alter Nennwert · ${alterNennwert.zuMarkString()}")
                OutlinedTextField(nennwert, { nennwert = it; abgelehnt = false }, Modifier.fillMaxWidth(),
                    label = { Text("Neuer Nennwert in Mark") }, singleLine = true,
                    supportingText = { Text("Höchstbetrag ${kandidat.neuerNennwert.zuMarkString()}") })
                OutlinedTextField(zins, { zins = it; abgelehnt = false }, Modifier.fillMaxWidth(),
                    label = { Text("Zins in Basispunkten") }, singleLine = true,
                    supportingText = { Text("Mindestens $leitzins") })
                OutlinedTextField(laufzeit, { laufzeit = it; abgelehnt = false }, Modifier.fillMaxWidth(),
                    label = { Text("Laufzeit in Runden") }, singleLine = true)
                Text("Überschuss · ${ueberschuss?.zuMarkString() ?: "–"}", style = MaterialTheme.typography.titleMedium)
                if (abgelehnt) Text("Die Neuverschuldung wurde abgelehnt.", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            Button(enabled = gueltig, onClick = {
                beiUebernehmen(kandidat.copy(neuerNennwert = requireNotNull(neuerNennwert),
                    zinsBasispunkte = requireNotNull(zinswert), laufzeitRunden = requireNotNull(laufzeitwert))) { erfolgreich ->
                    abgelehnt = !erfolgreich
                }
            }) { Text("Ablösen") }
        },
        dismissButton = { TextButton(onClick = beiSchliessen) { Text("Abbrechen") } },
    )
}
