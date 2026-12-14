package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import de.teutonstudio.zentralbank.schnittstelle.theme.SpielDialog
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import kotlinx.coroutines.CancellationException

/** Auswahlmetadaten und konkrete Ziele stammen ausschließlich vom Host. */
@Composable
internal fun WlanTruppenAuswahl(
    stapel: List<TruppenStapelAuswahl>,
    revision: Long,
    beiZiele: suspend (Set<String>, Long) -> List<SpielAktion>,
    beiAuswahl: (SpielInteraktion) -> Unit,
    beiSchliessen: () -> Unit,
    vorauswahl: Set<String>? = null,
) {
    val anfangsGruppe = remember(stapel, vorauswahl) {
        vorauswahl?.takeIf { it.isNotEmpty() }?.let { auswahl ->
            stapel.firstOrNull { eintrag -> val enthalten = eintrag.einheitenIds.toHashSet(); auswahl.all { it in enthalten } }
        }
    }
    var gruppe by remember(stapel, vorauswahl) { mutableStateOf(anfangsGruppe) }
    var ids by remember(stapel, vorauswahl) { mutableStateOf(if (anfangsGruppe != null) vorauswahl.orEmpty() else emptySet()) }
    var versuch by remember(stapel, revision, ids) { mutableIntStateOf(0) }
    var ergebnis by remember(stapel, revision, ids) { mutableStateOf<Result<List<SpielAktion>>?>(null) }
    var bestaetigung by remember(stapel, revision, ids) { mutableStateOf<SpielAktion?>(null) }
    val zieleAnfordern by rememberUpdatedState(beiZiele)
    LaunchedEffect(stapel, revision, ids, versuch) {
        if (versuch > 0) {
            ergebnis = null
            ergebnis = try { Result.success(zieleAnfordern(ids, revision)) }
            catch (abbruch: CancellationException) { throw abbruch }
            catch (fehler: Exception) { Result.failure(fehler) }
        }
    }
    SpielDialog(onDismissRequest = beiSchliessen, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Truppen bewegen", style = MaterialTheme.typography.titleLarge)
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val aktuell = gruppe
                    if (aktuell == null) {
                        if (stapel.isEmpty()) item { Text("Keine eigenen Truppen zur Auswahl.") }
                        items(stapel, key = { it.einheitenIds.first() }) { eintrag ->
                            OutlinedButton(onClick = { gruppe = eintrag; ids = eintrag.einheitenIds.toSet() }, modifier = Modifier.fillMaxWidth()) {
                                Column { Text(eintrag.titel); eintrag.position?.let { Text("Standort: ${truppenKantenText(it)}") } }
                            }
                        }
                    } else {
                        item(key = "auswahl") {
                            Text(aktuell.titel)
                            aktuell.position?.let { Text("Standort: ${truppenKantenText(it)}") }
                            Text("${ids.size} von ${aktuell.einheitenIds.size} Einheiten ausgewählt")
                            OutlinedButton(onClick = { gruppe = null; ids = emptySet() }) { Text("Andere Truppen auswählen") }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { ids = aktuell.einheitenIds.toSet() }) { Text("Alle") }
                                OutlinedButton(onClick = { ids = emptySet() }) { Text("Keine") }
                            }
                            Button(onClick = { versuch++ }, enabled = ids.isNotEmpty() && !(versuch > 0 && ergebnis == null)) { Text("Ziele prüfen") }
                            if (versuch > 0 && ergebnis == null) Text("Host prüft Bewegungsziele …")
                            ergebnis?.exceptionOrNull()?.let { Text(it.message ?: "Bewegungsziele konnten nicht geladen werden.", color = MaterialTheme.colorScheme.error) }
                            if (ergebnis?.getOrNull()?.isEmpty() == true) Text("Keine legale Bewegung für diese Auswahl.")
                        }
                        items(ergebnis?.getOrNull().orEmpty()) { aktion ->
                            Button(onClick = { bestaetigung = aktion }, modifier = Modifier.fillMaxWidth()) { Text(bewegungsZielText(aktion)) }
                        }
                        items(aktuell.einheitenIds, key = { "einheit:$it" }) { id ->
                            Row(Modifier.fillMaxWidth().toggleable(value = id in ids, role = Role.Checkbox,
                                onValueChange = { gewaehlt -> ids = if (gewaehlt) ids + id else ids - id })) {
                                Checkbox(checked = id in ids, onCheckedChange = null)
                                Text(id, Modifier.padding(vertical = 12.dp))
                            }
                        }
                    }
                }
                OutlinedButton(onClick = beiSchliessen, modifier = Modifier.fillMaxWidth()) { Text("Schließen") }
            }
        }
    }
    bestaetigung?.let { aktion ->
        AlertDialog(onDismissRequest = { bestaetigung = null }, title = { Text("Bewegung übernehmen?") },
            text = { Text("${ids.size} Einheit(en): ${bewegungsZielText(aktion)}") },
            confirmButton = { Button(onClick = { bestaetigung = null; beiAuswahl(SpielInteraktionsKatalog.zuordnen(aktion)) }) { Text("Übernehmen") } },
            dismissButton = { TextButton(onClick = { bestaetigung = null }) { Text("Abbrechen") } })
    }
}

internal fun bewegungsZielText(aktion: SpielAktion): String = when (aktion) {
    is SpielAktion.KriegsEinheitBewegen -> "Nach ${truppenKantenText(aktion.naechsteKante)} bewegen"
    is SpielAktion.KriegsEinheitenBewegen -> "Nach ${truppenKantenText(aktion.naechsteKante)} bewegen"
    else -> error("Keine Truppenbewegung.")
}

private fun truppenKantenText(kante: de.teutonstudio.zentralbank.fachlogik.modell.KartenKante): String =
    "${kante.anfang.x}/${kante.anfang.y} – ${kante.ende.x}/${kante.ende.y}"
