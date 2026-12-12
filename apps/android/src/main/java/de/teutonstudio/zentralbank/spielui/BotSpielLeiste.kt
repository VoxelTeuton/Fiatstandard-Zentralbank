package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.anwendung.BotStatus
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlinx.coroutines.CancellationException

/** Auch während Bot-Zügen erreichbar; jede menschliche Annahme wird separat bestätigt. */
@Composable
fun BotSpielLeiste(stand: SpielZustand, status: BotStatus, beiPause: (Boolean) -> Unit,
    beiAntwort: (Spieler, SpielAktion) -> Unit, modifier: Modifier = Modifier) {
    if (stand.spieler.none { it.steuerung == SpielerSteuerung.BOT }) return
    val quelle = BotAntwortQuelle(stand.spieler, stand.ausgeschiedeneSpieler, stand.handelsAngebote)
    var ergebnis by remember(quelle) { mutableStateOf<Result<List<BotHandelsAntwort>>?>(null) }
    LaunchedEffect(quelle) {
        ergebnis = try { Result.success(botHandelsAntworten(quelle)) }
        catch (abbruch: CancellationException) { throw abbruch }
        catch (fehler: Exception) { Result.failure(fehler) }
    }
    val antworten = ergebnis?.getOrNull().orEmpty()
    val hinweis = when {
        ergebnis == null -> "Handelsangebote werden vorbereitet …"
        ergebnis?.isFailure == true -> "Handelsangebote konnten nicht vorbereitet werden."
        else -> null
    }
    Card(modifier.widthIn(max = 264.dp).heightIn(max = 240.dp).testTag("bot-spielleiste")) {
        Column(Modifier.padding(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(if (status.aktiv) "Bot überlegt …" else "Bot-Mitspieler", Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { beiPause(!status.pausiert) }) {
                    Text(if (status.pausiert) "Fortsetzen" else "Pausieren")
                }
            }
            if (status.meldung.isNotBlank() || antworten.isNotEmpty() || hinweis != null) {
                LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth()
                    .semantics { contentDescription = "Handelsangebote der Bots" }) {
                    if (status.meldung.isNotBlank()) {
                        item(key = "bot-status") { Text(status.meldung, style = MaterialTheme.typography.bodySmall) }
                    }
                    if (hinweis != null) item(key = "bot-antworten-status") { Text(hinweis) }
                    items(antworten, key = { "${it.angebot.id.wert}:${it.mensch.id.wert}" }) { antwort ->
                        BotHandelsAntwortZeile(antwort, beiAntwort)
                    }
                }
            }
        }
    }
}

@Composable
private fun BotHandelsAntwortZeile(antwort: BotHandelsAntwort, beiAntwort: (Spieler, SpielAktion) -> Unit) {
    val (angebot, mensch) = antwort
    fun ware(m: Map<Rohstoff, Int>) = m.entries.joinToString { "${it.value} ${it.key.name.lowercase()}" }
    val gibt = listOf(ware(angebot.angeboteneRohstoffe), angebot.angebotenerGeldbetrag.takeIf { it > Geld.NULL }?.zuMarkString().orEmpty()).filter { it.isNotBlank() }.joinToString(" + ")
    val will = listOf(ware(angebot.geforderteRohstoffe), angebot.geforderterGeldbetrag.takeIf { it > Geld.NULL }?.zuMarkString().orEmpty()).filter { it.isNotBlank() }.joinToString(" + ")
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        Text("An ${mensch.name}: $gibt gegen $will", style = MaterialTheme.typography.bodySmall)
        Row {
            TextButton(onClick = { beiAntwort(mensch, SpielAktion.HandelsangebotAnnehmen(mensch.id, angebot.id)) }) { Text("Annehmen") }
            TextButton(onClick = { beiAntwort(mensch, SpielAktion.HandelsangebotAblehnen(mensch.id, angebot.id)) }) { Text("Ablehnen") }
        }
    }
}
