package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.fachlogik.modell.AnleiheZeichnung
import de.teutonstudio.zentralbank.fachlogik.modell.AnleiheUnterschriften
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import de.teutonstudio.zentralbank.schnittstelle.theme.SpielHinweis
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import de.teutonstudio.zentralbank.fachlogik.auswertung.AnleihenAuswertung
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
import de.teutonstudio.zentralbank.fachlogik.modell.frei
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun bankangeboteFuerDialog(
    zustand: SpielZustand?,
    name: String?,
): List<AnleihenAuswertung.Bankangebot>? {
    if (zustand == null || !zustand.bankUndOffshoreRegelnAktiv) return null
    val spieler = zustand.spieler.firstOrNull { it.name == name }?.id ?: return null
    return key(SpielUiReferenz(zustand), spieler) {
        produceState<List<AnleihenAuswertung.Bankangebot>?>(null) {
            value = withContext(Dispatchers.Default) { AnleihenAuswertung.bankangebote(zustand, spieler) }
        }.value
    }
}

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
    Neuverschuldung(aktionen, bestaende, zustand.leitzins.wert, beiUebernehmen, Modifier.padding(8.dp),
        freiesGeld = zustand.frei(spieler).geld, bankzustand = zustand)
}

@Composable
internal fun Neuverschuldung(
    aktionen: List<SpielAktion.AnleiheAufstocken>,
    bankanleihen: Map<AnleiheId, Geld>,
    leitzins: Int,
    beiUebernehmen: (SpielAktion.AnleiheAufstocken, (Boolean) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    freiesGeld: Geld,
    laufzeitJeAnleihe: Map<AnleiheId, Int> = emptyMap(),
    bankzustand: SpielZustand? = null,
) {
    val auswahl = aktionen.filter { it.alteAnleihe in bankanleihen }
    var offen by rememberSaveable { mutableStateOf(false) }
    var anleiheId by rememberSaveable { mutableStateOf<String?>(null) }
    if (auswahl.isEmpty()) return
    OutlinedButton(onClick = { offen = true }, modifier = modifier) { Text("Neuverschuldung") }
    val kandidat = auswahl.firstOrNull { it.alteAnleihe.wert == anleiheId } ?: auswahl.singleOrNull()
    if (offen && kandidat == null) {
        SpielHinweis(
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
        val name = bankzustand?.spieler?.find { it.id == kandidat.spieler }?.name
        val angebote = bankangeboteFuerDialog(bankzustand, name)
        NeuverschuldungFormular(kandidat, bankanleihen.getValue(kandidat.alteAnleihe), leitzins, freiesGeld,
            maxLaufzeit = laufzeitJeAnleihe[kandidat.alteAnleihe] ?: angebote?.let {
                AnleihenAuswertung.laufzeitBeiAbloesung(it, bankzustand?.anleiheBankstandorte?.get(kandidat.alteAnleihe))
            },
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
    freiesGeld: Geld,
    maxLaufzeit: Int?,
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
    val differenz = neuerNennwert?.takeIf { it > Geld.NULL }?.minus(alterNennwert)
    val gedeckt = differenz != null && differenz >= -freiesGeld
    val gueltig = gedeckt && neuerNennwert <= kandidat.neuerNennwert &&
        zinswert != null && zinswert >= leitzins && laufzeitwert != null && laufzeitwert > 0 &&
        (maxLaufzeit == null || laufzeitwert <= maxLaufzeit)
    var pruefen by rememberSaveable { mutableStateOf(false) }
    if (pruefen && gueltig) {
        val aktion = kandidat.copy(neuerNennwert = requireNotNull(neuerNennwert),
            zinsBasispunkte = requireNotNull(zinswert), laufzeitRunden = requireNotNull(laufzeitwert))
        val blatt = AnleiheBlatt(aktion.spieler.wert, aktion.neuerNennwert,
            AnleihenAuswertung.zinszahlung(aktion.neuerNennwert, aktion.zinsBasispunkte),
            aktion.laufzeitRunden, abgeloest = aktion.alteAnleihe.wert)
        AnleiheUnterzeichnen(blatt, blatt.emittent, null, blatt.nennwert, true, { pruefen = false }) { e, v, k ->
            pruefen = false
            beiUebernehmen(aktion.copy(zeichnung = AnleiheZeichnung(e, AnleiheUnterschriften(v, k)))) {
                abgelehnt = !it
            }
        }
        return
    }
    SpielHinweis(
        onDismissRequest = beiSchliessen,
        title = { Text("Neuverschuldung") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Restschuld · ${alterNennwert.zuMarkString()}")
                Text("Freies Eigenkapital · ${freiesGeld.zuMarkString()}")
                OutlinedTextField(nennwert, { nennwert = it; abgelehnt = false }, Modifier.fillMaxWidth(),
                    label = { Text("Neuer Nennwert in Mark") }, singleLine = true,
                    supportingText = { Text("Höchstbetrag ${kandidat.neuerNennwert.zuMarkString()}") })
                OutlinedTextField(zins, { zins = it; abgelehnt = false }, Modifier.fillMaxWidth(),
                    label = { Text("Zins in Basispunkten") }, singleLine = true,
                    supportingText = { Text("Mindestens $leitzins") })
                OutlinedTextField(laufzeit, { laufzeit = it; abgelehnt = false }, Modifier.fillMaxWidth(),
                    label = { Text("Laufzeit in Runden") }, singleLine = true,
                    supportingText = { if (maxLaufzeit != null) Text("Höchstens $maxLaufzeit Runden an dieser Bank") })
                if (differenz != null) {
                    Text(when {
                        differenz.istNegativ() -> "Teiltilgung aus Eigenkapital · ${(-differenz).zuMarkString()}"
                        differenz.istNull() -> "Eigenkapital bleibt unverändert"
                        else -> "Überschuss zum Eigenkapital · ${differenz.zuMarkString()}"
                    }, style = MaterialTheme.typography.titleMedium)
                    if (!gedeckt) Text("Für die Teiltilgung fehlen ${(-differenz - freiesGeld).zuMarkString()}.",
                        color = MaterialTheme.colorScheme.error)
                }
                if (abgelehnt) Text("Die Neuverschuldung wurde abgelehnt.", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            Button(enabled = gueltig, onClick = { pruefen = true }) { Text("Ablösen") }
        },
        dismissButton = { TextButton(onClick = beiSchliessen) { Text("Abbrechen") } },
    )
}
