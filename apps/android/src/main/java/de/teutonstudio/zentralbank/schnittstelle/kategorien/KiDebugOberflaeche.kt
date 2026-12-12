package de.teutonstudio.zentralbank.schnittstelle.kategorien

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsMenueEintrag
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerStil
import kotlinx.coroutines.CancellationException

/** Legale Aktionen und gezielte Truppenbewegungen; Berechnungen laufen außerhalb der Komposition. */
@Composable
fun KiDebugOberflaeche(
    zustand: SpielZustand,
    beiAktion: (SpielAktion) -> Unit,
    modifier: Modifier = Modifier,
) {
    var ergebnis by remember(zustand) { mutableStateOf<Result<KiDebugDaten>?>(null) }
    LaunchedEffect(zustand) {
        ergebnis = try { Result.success(kiDebugDaten(zustand)) }
        catch (abbruch: CancellationException) { throw abbruch }
        catch (fehler: Exception) { Result.failure(fehler) }
    }
    val daten = ergebnis?.getOrNull()
    val beobachtung = daten?.beobachtung
    var stil by remember(zustand.aktiverSpieler, zustand.ergebnis) {
        mutableStateOf(zustand.spieler.firstOrNull { it.id == zustand.aktiverSpieler }?.spielstil ?: SpielerStil.VORSICHTIG)
    }
    val agenten = listOf("SICHERHEIT", "ZUFALL", "WIRTSCHAFT", "AGGRESSIV", "DEFENSIV", "ONNX")
    var agentIndex by remember { mutableIntStateOf(0) }
    var stapel by remember(zustand) { mutableStateOf<AktionsMenueEintrag?>(null) }
    var ids by remember(zustand) { mutableStateOf<Set<String>>(emptySet()) }
    var versuch by remember(zustand, ids) { mutableIntStateOf(0) }
    var bewegungen by remember(zustand, ids) { mutableStateOf<Result<List<KiDebugAktion>>?>(null) }
    LaunchedEffect(zustand, ids, versuch) {
        if (versuch > 0) {
            bewegungen = null
            bewegungen = try { Result.success(kiDebugBewegungen(zustand, ids)) }
            catch (abbruch: CancellationException) { throw abbruch }
            catch (fehler: Exception) { Result.failure(fehler) }
        }
    }

    LazyColumn(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item(key = "kopf") {
            Text("SpielerKIModel v1", style = MaterialTheme.typography.titleLarge)
            Text("Beobachtung v${beobachtung?.beobachtungsVersion ?: 2} · Aktionsschema v3")
            OutlinedButton(onClick = { stil = SpielerStil.entries[(stil.ordinal + 1) % SpielerStil.entries.size] },
                modifier = Modifier.fillMaxWidth()) { Text("Modellstil: ${stil.name}") }
            OutlinedButton(onClick = { agentIndex = (agentIndex + 1) % agenten.size },
                modifier = Modifier.fillMaxWidth()) { Text("Agent: ${agenten[agentIndex]}") }
            if (agenten[agentIndex] == "ONNX") Text(
                "Fallback: regelkonformer Sicherheitsagent bei fehlendem Modell, inkompatiblem Manifest oder ungültiger Inferenz.",
                style = MaterialTheme.typography.bodySmall)
            if (ergebnis == null) Text("KI-Daten werden geladen …")
            ergebnis?.exceptionOrNull()?.let { Text(it.message ?: "KI-Daten konnten nicht geladen werden.", color = MaterialTheme.colorScheme.error) }
        }
        item(key = "beobachtung") {
            HorizontalDivider()
            Text("Öffentlich: ${beobachtung?.spieler?.size ?: 0} Spieler, ${beobachtung?.kriege?.size ?: 0} Kriege, " +
                "${beobachtung?.belagerungen?.size ?: 0} Belagerungen, ${beobachtung?.friedensvertraege?.size ?: 0} Friedensverträge",
                modifier = Modifier.padding(vertical = 8.dp))
            beobachtung?.spieler?.forEach { spieler -> Text(
                "${spieler.name}: ${spieler.geld.zuMarkString()}, Marktwert ${spieler.marktwert.zuMarkString()}, Stil ${spieler.spielstil}",
                style = MaterialTheme.typography.bodySmall) }
        }
        val auswahl = stapel
        if (auswahl == null) {
            item(key = "truppen-titel") { Text("Truppenbewegung: Stapel auswählen", style = MaterialTheme.typography.titleMedium) }
            items(daten?.stapel.orEmpty(), key = { "truppe:${it.id}" }) { eintrag ->
                OutlinedButton(onClick = { stapel = eintrag; ids = eintrag.einheitenIds.toSet() }, modifier = Modifier.fillMaxWidth()) {
                    Text(eintrag.titel)
                }
            }
            item(key = "aktionen-titel") {
                HorizontalDivider()
                Text("Legale Aktionen ohne Truppenbewegung (${daten?.aktionen?.size ?: 0})", style = MaterialTheme.typography.titleMedium)
            }
            items(daten?.aktionen.orEmpty(), key = { "aktion:${it.schluessel}" }) { eintrag ->
                KiDebugAktionsKnopf(eintrag, beiAktion)
            }
        } else {
            item(key = "truppen-auswahl") {
                Text(auswahl.titel, style = MaterialTheme.typography.titleMedium)
                Text("${ids.size} von ${auswahl.einheitenIds.size} Einheiten ausgewählt")
                OutlinedButton(onClick = { stapel = null; ids = emptySet() }) { Text("Zur Aktionsliste") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { ids = auswahl.einheitenIds.toSet() }) { Text("Alle") }
                    OutlinedButton(onClick = { ids = emptySet() }) { Text("Keine") }
                }
                Button(onClick = { versuch++ }, enabled = ids.isNotEmpty() && !(versuch > 0 && bewegungen == null)) {
                    Text("Bewegungsziele prüfen")
                }
                if (versuch > 0 && bewegungen == null) Text("Bewegungsziele werden geprüft …")
                bewegungen?.exceptionOrNull()?.let { Text(it.message ?: "Bewegungsprüfung fehlgeschlagen.", color = MaterialTheme.colorScheme.error) }
                if (bewegungen?.getOrNull()?.isEmpty() == true) Text("Keine legale Bewegung für diese Auswahl.")
            }
            items(bewegungen?.getOrNull().orEmpty(), key = { "bewegung:${it.schluessel}" }) { eintrag ->
                KiDebugAktionsKnopf(eintrag, beiAktion)
            }
            items(auswahl.einheitenIds, key = { "einheit:$it" }) { id ->
                Row(Modifier.fillMaxWidth().toggleable(value = id in ids, role = Role.Checkbox,
                    onValueChange = { ausgewaehlt -> ids = if (ausgewaehlt) ids + id else ids - id })) {
                    Checkbox(checked = id in ids, onCheckedChange = null)
                    Text(id, modifier = Modifier.padding(vertical = 12.dp))
                }
            }
        }
    }
}

@Composable
private fun KiDebugAktionsKnopf(eintrag: KiDebugAktion, beiAktion: (SpielAktion) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Button(onClick = { beiAktion(eintrag.aktion) }, modifier = Modifier.fillMaxWidth()) {
            Text(eintrag.aktion::class.simpleName ?: "Aktion")
        }
        val details = when (val aktion = eintrag.aktion) {
            is SpielAktion.KriegsEinheitenBewegen -> "Einheiten: ${aktion.ids.size} · Ziel: ${aktion.naechsteKante}"
            is SpielAktion.KriegsEinheitBewegen -> "Einheit: ${aktion.id} · Ziel: ${aktion.naechsteKante}"
            else -> eintrag.schluessel
        }
        Text(details, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
    }
}
