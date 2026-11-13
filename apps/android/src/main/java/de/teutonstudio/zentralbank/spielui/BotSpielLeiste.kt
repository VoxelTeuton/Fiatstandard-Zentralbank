package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.anwendung.BotStatus
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*

/** Auch während Bot-Zügen erreichbar; jede menschliche Annahme wird separat bestätigt. */
@Composable
fun BotSpielLeiste(stand: SpielZustand, status: BotStatus, beiPause: (Boolean) -> Unit,
    beiAntwort: (Spieler, SpielAktion) -> Unit, modifier: Modifier = Modifier) {
    if (stand.spieler.none { it.steuerung == SpielerSteuerung.BOT }) return
    val antworten = remember(stand.spieler, stand.ausgeschiedeneSpieler, stand.handelsAngebote) {
        val botIds = stand.spieler.filter { it.steuerung == SpielerSteuerung.BOT }.map { it.id }.toSet()
        val menschen = stand.spieler.filter {
            it.steuerung == SpielerSteuerung.MENSCH && it.id !in stand.ausgeschiedeneSpieler
        }
        buildList {
            stand.handelsAngebote.forEach { angebot ->
                if (angebot.status == HandelsAngebotStatus.OFFEN && angebot.anbieter in botIds) {
                    menschen.forEach { mensch ->
                        if (angebot.empfaenger == null || angebot.empfaenger == mensch.id) {
                            add(BotHandelsAntwort(angebot, mensch))
                        }
                    }
                }
            }
        }
    }
    Card(modifier.widthIn(max = 540.dp).heightIn(max = 240.dp)) {
        Column(Modifier.padding(8.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Text(if (status.aktiv) "Bot überlegt …" else "Bot-Mitspieler", Modifier.weight(1f))
                TextButton(onClick = { beiPause(!status.pausiert) }) {
                    Text(if (status.pausiert) "Fortsetzen" else "Pausieren")
                }
            }
            if (status.meldung.isNotBlank() || antworten.isNotEmpty()) {
                LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth()
                    .semantics { contentDescription = "Handelsangebote der Bots" }) {
                    if (status.meldung.isNotBlank()) {
                        item(key = "bot-status") { Text(status.meldung, style = MaterialTheme.typography.bodySmall) }
                    }
                    items(antworten, key = { "${it.angebot.id.wert}:${it.mensch.id.wert}" }) { antwort ->
                        BotHandelsAntwortZeile(antwort, beiAntwort)
                    }
                }
            }
        }
    }
}

private data class BotHandelsAntwort(val angebot: HandelsAngebot, val mensch: Spieler)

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
