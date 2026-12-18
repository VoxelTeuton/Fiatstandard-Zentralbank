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

@Composable
private fun antwortenFuer(stand: SpielZustand): Result<List<BotHandelsAntwort>>? {
    val quelle = BotAntwortQuelle(stand.spieler, stand.ausgeschiedeneSpieler, stand.handelsAngebote, nurDirekt = stand.mk3)
    var ergebnis by remember(quelle) { mutableStateOf<Result<List<BotHandelsAntwort>>?>(null) }
    LaunchedEffect(quelle) {
        ergebnis = try { Result.success(botHandelsAntworten(quelle)) }
        catch (abbruch: CancellationException) { throw abbruch }
        catch (fehler: Exception) { Result.failure(fehler) }
    }
    return ergebnis
}

private fun BotStatus.hinweis(anzahl: Int): String? = when {
    pausiert && anzahl > 0 -> "Pausiert · $anzahl offen"
    pausiert -> "Pausiert"
    anzahl > 0 && aktiv && handelsblatt == null -> "$anzahl offen"
    anzahl > 0 -> "Wartet auf Antwort · $anzahl"
    aktiv -> "Überlegt …"
    else -> null
}

@Composable
internal fun botHinweis(stand: SpielZustand, status: BotStatus): String? {
    if (stand.spieler.none { it.steuerung == SpielerSteuerung.BOT }) return null
    return status.hinweis(antwortenFuer(stand)?.getOrNull()?.size ?: 0)
}

/** Auch während Bot-Zügen erreichbar. Jede menschliche Annahme wird separat bestätigt. */
@Composable
fun BotSpielLeiste(stand: SpielZustand, status: BotStatus, beiPause: (Boolean) -> Unit,
    beiAntwort: (Spieler, SpielAktion) -> Unit, modifier: Modifier = Modifier,
    beiVertrag: ((HandelsAngebotId) -> Unit)? = null,
    beiZugplan: (() -> Unit)? = null) {
    if (stand.spieler.none { it.steuerung == SpielerSteuerung.BOT }) return
    val ergebnis = antwortenFuer(stand)
    val antworten = ergebnis?.getOrNull().orEmpty()
    val hinweis = when {
        ergebnis == null -> "Handelsangebote werden vorbereitet …"
        ergebnis.isFailure -> "Handelsangebote konnten nicht vorbereitet werden."
        else -> null
    }
    val liste = androidx.compose.foundation.lazy.rememberLazyListState()
    Card(modifier.widthIn(max = 480.dp).heightIn(max = 420.dp).testTag("bot-spielleiste")) {
        Column(Modifier.padding(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(status.hinweis(antworten.size) ?: "Bot-Mitspieler", Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { beiPause(!status.pausiert) }) {
                    Text(if (status.pausiert) "Fortsetzen" else "Pausieren")
                }
            }
            if (beiZugplan != null) {
                OutlinedButton(onClick = beiZugplan) { Text("Zugplan öffnen") }
                Text("Du kannst diesen Zug bearbeiten und beenden. Danach spielen die Bots automatisch weiter.",
                    style = MaterialTheme.typography.bodyMedium)
            }
            if (hinweis != null) {
                Text(hinweis)
            } else if (status.meldung.isNotBlank() || antworten.isNotEmpty()) {
                LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth()
                    .semantics { contentDescription = "Handelsangebote der Bots" }, state = liste) {
                    if (status.meldung.isNotBlank()) {
                        item(key = "bot-status") { Text(status.meldung, style = MaterialTheme.typography.bodySmall) }
                    }
                    items(antworten, key = { "${it.angebot.id.wert}:${it.mensch.id.wert}" }) { antwort ->
                        BotHandelsAntwortZeile(antwort, beiAntwort, beiVertrag.takeIf { stand.mk3 })
                    }
                }
            }
        }
    }
}

@Composable
private fun BotHandelsAntwortZeile(antwort: BotHandelsAntwort, beiAntwort: (Spieler, SpielAktion) -> Unit,
    beiVertrag: ((HandelsAngebotId) -> Unit)?) {
    val (angebot, mensch) = antwort
    fun ware(m: Map<Rohstoff, Int>) = m.entries.joinToString { "${it.value} ${it.key.name.lowercase()}" }
    val gibt = listOf(ware(angebot.angeboteneRohstoffe), angebot.angebotenerGeldbetrag.takeIf { it > Geld.NULL }?.zuMarkString().orEmpty()).filter { it.isNotBlank() }.joinToString(" + ")
    val will = listOf(ware(angebot.geforderteRohstoffe), angebot.geforderterGeldbetrag.takeIf { it > Geld.NULL }?.zuMarkString().orEmpty()).filter { it.isNotBlank() }.joinToString(" + ")
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        Text("${angebot.anbieter.wert} → ${mensch.name} · Angebot ${angebot.id.wert}", style = MaterialTheme.typography.labelLarge)
        Text("An ${mensch.name}: $gibt gegen $will", style = MaterialTheme.typography.bodySmall)
        if (beiVertrag != null) {
            TextButton(onClick = { beiVertrag(angebot.id) }) { Text("Vertrag prüfen") }
        } else Row {
            TextButton(onClick = { beiAntwort(mensch, SpielAktion.HandelsangebotAnnehmen(mensch.id, angebot.id)) }) { Text("Annehmen") }
            TextButton(onClick = { beiAntwort(mensch, SpielAktion.HandelsangebotAblehnen(mensch.id, angebot.id)) }) { Text("Ablehnen") }
        }
    }
}
