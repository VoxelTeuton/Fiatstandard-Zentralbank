package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.anwendung.BotStatus
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*

/** Auch während Bot-Zügen erreichbar; jede menschliche Annahme wird separat bestätigt. */
@Composable
fun BotSpielLeiste(stand: SpielZustand, status: BotStatus, beiPause: (Boolean) -> Unit,
    beiAntwort: (Spieler, SpielAktion) -> Unit, modifier: Modifier = Modifier) {
    if (stand.spieler.none { it.steuerung == SpielerSteuerung.BOT }) return
    Card(modifier.widthIn(max = 540.dp).heightIn(max = 240.dp)) {
        Column(Modifier.padding(8.dp).verticalScroll(rememberScrollState())) {
            Row {
                Text(if (status.aktiv) "Bot überlegt …" else "Bot-Mitspieler", Modifier.weight(1f))
                TextButton(onClick = { beiPause(!status.pausiert) }) {
                    Text(if (status.pausiert) "Fortsetzen" else "Pausieren")
                }
            }
            if (status.meldung.isNotBlank()) Text(status.meldung, style = MaterialTheme.typography.bodySmall)
            val botIds = stand.spieler.filter { it.steuerung == SpielerSteuerung.BOT }.map { it.id }.toSet()
            val menschen = stand.spieler.filter { it.steuerung == SpielerSteuerung.MENSCH && it.id !in stand.ausgeschiedeneSpieler }
            stand.handelsAngebote.filter { it.status == HandelsAngebotStatus.OFFEN && it.anbieter in botIds }.forEach { angebot ->
                menschen.filter { angebot.empfaenger == null || angebot.empfaenger == it.id }.forEach { mensch ->
                    fun ware(m: Map<Rohstoff, Int>) = m.entries.joinToString { "${it.value} ${it.key.name.lowercase()}" }
                    val gibt = listOf(ware(angebot.angeboteneRohstoffe), angebot.angebotenerGeldbetrag.takeIf { it > Geld.NULL }?.zuMarkString().orEmpty()).filter { it.isNotBlank() }.joinToString(" + ")
                    val will = listOf(ware(angebot.geforderteRohstoffe), angebot.geforderterGeldbetrag.takeIf { it > Geld.NULL }?.zuMarkString().orEmpty()).filter { it.isNotBlank() }.joinToString(" + ")
                    Text("An ${mensch.name}: $gibt gegen $will", style = MaterialTheme.typography.bodySmall)
                    Row {
                        TextButton(onClick = { beiAntwort(mensch, SpielAktion.HandelsangebotAnnehmen(mensch.id, angebot.id)) }) { Text("Annehmen") }
                        TextButton(onClick = { beiAntwort(mensch, SpielAktion.HandelsangebotAblehnen(mensch.id, angebot.id)) }) { Text("Ablehnen") }
                    }
                }
            }
        }
    }
}
