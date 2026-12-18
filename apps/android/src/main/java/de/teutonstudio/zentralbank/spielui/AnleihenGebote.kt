package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.anwendung.BotAnleiheGebot
import de.teutonstudio.zentralbank.anwendung.botAnleihenEinholen
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun AnleihenGebote(
    stand: SpielZustand, ich: SpielerId, schliessen: () -> Unit, buchen: (AnleiheAuftrag) -> Unit,
) {
    var wunsch by rememberSaveable { mutableStateOf("") }
    var dauer by rememberSaveable { mutableStateOf("1") }
    val betrag = if (wunsch.isBlank()) null else wunsch.alsMark() ?: Geld.NULL
    val runden = dauer.toIntOrNull() ?: 0
    val quelle = SpielUiReferenz(stand)
    val namen = remember(quelle) { stand.spieler.associate { it.id to it.name } }
    val liste by key(quelle, ich, betrag, runden) {
        produceState<List<BotAnleiheGebot>?>(null) {
            value = withContext(Dispatchers.Default) { stand.botAnleihenEinholen(ich, betrag, runden) }
        }
    }
    var auswahl by remember(quelle, ich) { mutableStateOf<BotAnleiheGebot?>(null) }
    val angebot = auswahl
    fun blatt(a: BotAnleiheGebot): AnleiheBlatt = when (a) {
        is BotAnleiheGebot.Ausgabe -> with(a.entwurf) {
            AnleiheBlatt(namen.getValue(ich), nennwert, requireNotNull(zinsbetrag), laufzeitRunden,
                faellig = stand.rundenzähler + laufzeitRunden + 1, zinssatz = zinsBasispunkte)
        }
        is BotAnleiheGebot.Weiterverkauf -> a.papier.blatt(namen.getValue(a.papier.emittent))
    }
    if (angebot != null) {
        AnleiheUnterzeichnen(blatt(angebot), namen.getValue(ich), namen.getValue(angebot.kaeufer),
            angebot.preis, angebot is BotAnleiheGebot.Ausgabe, { auswahl = null },
            kaeuferZeichen = angebot.zeichen) { e, v, k ->
            buchen(when (angebot) {
                is BotAnleiheGebot.Ausgabe -> AnleiheAuftrag.Aktion(angebot.entwurf.copy(
                    zeichnung = AnleiheZeichnung(e, AnleiheUnterschriften(v, k))))
                is BotAnleiheGebot.Weiterverkauf -> AnleiheAuftrag.Verkauf(angebot.vertrag(ich, v))
            })
        }
        return
    }
    val neu = liste.orEmpty().filterIsInstance<BotAnleiheGebot.Ausgabe>()
    val besitz = liste.orEmpty().filterIsInstance<BotAnleiheGebot.Weiterverkauf>().sortedBy { it.papier.id.wert }
    SpielVollbildDialog("Kaufangebote für Anleihen", schliessen, mitNavigation = false, darstellung = Darstellung.TABELLE) {
        BlattBereich {
            LazyColumn(Modifier.widthIn(max = 1020.dp).fillMaxSize().align(Alignment.TopCenter)
                .imePadding().testTag("anleihen-gebote"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    AnleiheZeile {
                        Text("Neue eigene Anleihe", style = MaterialTheme.typography.titleLarge)
                        Text("Die Bots berücksichtigen Laufzeit, Betrag und deine Bonität. Ohne Wunschbetrag siehst du je Bot das Höchstgebot.")
                        Text("Leitzins · ${Basispunkte(stand.leitzins.wert.coerceAtLeast(0)).zuProzentString()}",
                            style = MaterialTheme.typography.titleMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            AnleiheFeld("Wunschbetrag (ℳ)", wunsch, "gebot-wunsch") { wunsch = it }
                            AnleiheFeld("Laufzeit (Runden)", dauer, "gebot-dauer", ganz = true) { dauer = it }
                        }
                        when {
                            betrag != null && betrag <= Geld.NULL -> Text("Bitte einen positiven Betrag angeben oder das Feld leeren.")
                            runden <= 0 || runden >= Int.MAX_VALUE - stand.rundenzähler -> Text("Bitte eine gültige Laufzeit angeben.")
                            liste == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                            neu.isEmpty() -> Text("Derzeit bietet kein Bot eine Finanzierung an.")
                        }
                    }
                }
                items(neu, key = { "neu:${it.kaeufer.wert}" }) { a ->
                    Gebotszeile(a, namen.getValue(a.kaeufer), blatt(a)) { auswahl = a }
                }
                item {
                    AnleiheZeile {
                        Text("Erworbene Anleihen weiterverkaufen", style = MaterialTheme.typography.titleLarge)
                        if (liste != null && besitz.isEmpty()) Text("Keine Kaufangebote für deine erworbenen Anleihen.")
                    }
                }
                items(besitz) { a ->
                    Gebotszeile(a, namen.getValue(a.kaeufer), blatt(a)) { auswahl = a }
                }
            }
        }
    }
}

@Composable
private fun Gebotszeile(a: BotAnleiheGebot, name: String, blatt: AnleiheBlatt, waehlen: () -> Unit) {
    AnleiheZeile {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(22.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).widthIn(min = 260.dp)) {
                Text("$name · Kaufpreis ${a.preis.zuMarkString()}", style = MaterialTheme.typography.titleLarge)
                blatt.nummer?.let { Text("Nr. $it · Emittent ${blatt.emittent} · Nennwert ${blatt.nennwert.zuMarkString()}") }
                Text("Zins je Runde · ${Basispunkte(requireNotNull(blatt.zinssatz)).zuProzentString()} · ${blatt.zins.zuMarkString()}")
                if (a is BotAnleiheGebot.Ausgabe) {
                    val z = a.zins
                    Text("Aufschläge in Prozentpunkten", style = MaterialTheme.typography.labelMedium)
                    fun plus(wert: Basispunkte) = "+" + wert.zuProzentString().removeSuffix(" %")
                    Text("Laufzeit ${plus(z.laufzeit)} · Betrag ${plus(z.betrag)} · Bonität ${plus(z.bonitaet)}",
                        style = MaterialTheme.typography.bodyMedium)
                }
                Text("Tilgung in Runde ${blatt.faellig}")
            }
            OutlinedButton(onClick = waehlen, modifier = Modifier.testTag("gebot:${a.kaeufer.wert}:${blatt.nummer ?: "neu"}")) {
                Text("Angebot prüfen")
            }
        }
    }
}
