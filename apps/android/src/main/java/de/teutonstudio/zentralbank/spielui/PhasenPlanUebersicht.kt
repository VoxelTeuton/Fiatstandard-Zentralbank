package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.ZugPhase
import de.teutonstudio.zentralbank.fachlogik.planung.*

/** Gemeinsame Übersicht für lokale Partie und WLAN; Schließen verändert keinen Entwurf. */
@Composable
fun PhasenPlanUebersicht(
    plan: PhasenPlan,
    konflikte: List<PlanKonflikt>,
    beiAendern: (String, SpielAktion?) -> Unit,
    beiZuruecksetzen: () -> Unit,
    beiAbschluss: () -> Unit,
    beiAlternativen: (String, (List<SpielAktion>) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    beiLegacyPreisAendern: (String, de.teutonstudio.zentralbank.fachlogik.modell.Geld) -> Unit = { _, _ -> },
) {
    var offen by remember(plan.spieler, plan.zugId, plan.phase) { mutableStateOf(false) }
    var bearbeiten by remember(plan.spieler, plan.zugId, plan.phase) { mutableStateOf<String?>(null) }
    var alternativen by remember { mutableStateOf<List<SpielAktion>>(emptyList()) }
    var geladen by remember { mutableStateOf(false) }
    val phase = if (plan.phase == ZugPhase.Prozug) "Prozug" else "Epizug"
    Column(modifier = modifier.padding(8.dp)) {
        Text("$phase · Planungsvorschau", style = MaterialTheme.typography.labelLarge)
        TextButton(onClick = { offen = true }) {
            Text("Planung ansehen (${plan.eintraege.size})" + if (konflikte.isEmpty()) "" else " · Konflikte")
        }
    }
    if (offen) {
        val konflikteJeEintrag = remember(konflikte) { konflikte.groupBy { it.eintragId } }
        AlertDialog(
            onDismissRequest = { offen = false },
            title = { Text("$phase planen") },
            text = {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item(key = "hinweis") {
                        Text("Die Vorschau wird erst beim Beenden verbindlich. Einzelne Ideen kannst du jederzeit ändern oder verwerfen.")
                        if (plan.phase == ZugPhase.Prozug) Text("Automatischer Abbau und Pflichtberechnungen sind Teil der Vorschau.")
                        if (plan.eintraege.isEmpty()) Text("Noch keine Aktionen geplant.")
                        konflikteJeEintrag[""].orEmpty().forEach { Text(it.meldung, color = MaterialTheme.colorScheme.error) }
                    }
                    itemsIndexed(plan.eintraege, key = { _, eintrag -> eintrag.id }) { index, eintrag ->
                        Column {
                            HorizontalDivider()
                            Text("${index + 1}. ${eintrag.aktion?.let(::planAktionsText) ?: "Anleihe handeln"}")
                            if (eintrag.einigungId != null) Text("Einigung · Ausführung beim Phasenabschluss")
                            konflikteJeEintrag[eintrag.id].orEmpty().forEach {
                                Text(it.meldung, color = MaterialTheme.colorScheme.error)
                            }
                            Row {
                                if (eintrag.einigungId == null) TextButton(onClick = {
                                    bearbeiten = eintrag.id
                                    geladen = false
                                    alternativen = emptyList()
                                    beiAlternativen(eintrag.id) { alternativen = it; geladen = true }
                                }) { Text("Bearbeiten") }
                                TextButton(onClick = { beiAendern(eintrag.id, null) }) {
                                    Text(if (eintrag.einigungId == null) "Verwerfen" else "Einigung aufheben")
                                }
                            }
                        }
                    }
                    item(key = "zuruecksetzen") {
                        TextButton(onClick = beiZuruecksetzen, enabled = plan.eintraege.isNotEmpty()) { Text("Gesamte Planung verwerfen") }
                    }
                }
            },
            confirmButton = {
                Button(enabled = konflikte.isEmpty(), onClick = beiAbschluss) { Text("$phase beenden") }
            },
            dismissButton = { TextButton(onClick = { offen = false }) { Text("Weiterplanen") } },
        )
    }
    bearbeiten?.let { id ->
        AlertDialog(
            onDismissRequest = { bearbeiten = null },
            title = { Text("Geplante Aktion ändern") },
            text = {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
                    item(key = "bearbeitung") {
                        val eintrag = plan.eintraege.firstOrNull { it.id == id }
                        val preis = when (val ereignis = eintrag?.legacyEreignis) {
                            is de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis.AnleiheGekauft -> ereignis.preis
                            is de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis.AnleiheVerkauft -> ereignis.preis
                            else -> null
                        }
                        if (preis != null) {
                            var eingabe by rememberSaveable(id) { mutableStateOf(preis.eingabe()) }
                            val wert = runCatching { geldEingabe(eingabe) }.getOrNull()
                            OutlinedTextField(value = eingabe, onValueChange = { eingabe = it }, label = { Text("Preis in Mark") }, singleLine = true)
                            Button(enabled = wert != null, onClick = { wert?.let { beiLegacyPreisAendern(id, it); bearbeiten = null } }) {
                                Text("Änderung übernehmen")
                            }
                        }
                        plan.eintraege.firstOrNull { it.id == id }?.aktion?.let { aktion ->
                            PlanAktionsBearbeitung(aktion) { ersatz -> beiAendern(id, ersatz); bearbeiten = null }
                        }
                        if (!geladen) Text("Möglichkeiten werden geprüft …")
                        else if (alternativen.isEmpty()) Text("Keine Alternative verfügbar. Du kannst die Aktion verwerfen und eine neue Idee planen.")
                    }
                    items(alternativen) { aktion ->
                        TextButton(onClick = { beiAendern(id, aktion); bearbeiten = null }) { Text(planAktionsText(aktion)) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { bearbeiten = null }) { Text("Zurück") } },
        )
    }
}

internal fun planAktionsText(aktion: SpielAktion): String {
    val interaktion = SpielInteraktionsKatalog.zuordnen(aktion)
    val ort = when (val bezug = interaktion.bezug) {
        is SpielInteraktionsBezug.KartenOrt -> " · " + when (val ort = bezug.ort) {
            is de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt.Ecke -> "Standort (${ort.position.x}, ${ort.position.y})"
            is de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt.Kante -> "Linie (${ort.position.anfang.x}, ${ort.position.anfang.y}) – (${ort.position.ende.x}, ${ort.position.ende.y})"
            is de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt.Feld -> "Feld ${ort.position.zeile}/${ort.position.spalte} ${ort.position.haelfte.name.lowercase()}"
        }
        is SpielInteraktionsBezug.Spieler -> " · ${bezug.spieler.wert}"
        is SpielInteraktionsBezug.Angebot -> " · Angebot ${bezug.id}"
        else -> ""
    }
    val details = when (aktion) {
        is SpielAktion.MitAuslandHandeln -> " · ${aktion.menge} ${aktion.rohstoff.name.lowercase()} · ${aktion.preis}"
        is SpielAktion.VerarbeitungAusfuehren -> " · ${aktion.laeufe} Durchläufe"
        is SpielAktion.AnleiheEmittieren -> " · ${aktion.nennwert}"
        else -> ""
    }
    return interaktion.beschriftung + ort + details
}
