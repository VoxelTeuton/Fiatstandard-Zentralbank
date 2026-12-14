package de.teutonstudio.zentralbank.schnittstelle.eingabe

import de.teutonstudio.zentralbank.schnittstelle.anzeigeText
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.teutonstudio.zentralbank.datenbank.Rohstoffe
import de.teutonstudio.zentralbank.fachlogik.modell.BotProfil
import de.teutonstudio.zentralbank.schnittstelle.TextCard
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.zeigeBauteil
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.zeigeRohstoff
import de.teutonstudio.zentralbank.schnittstelle.farbe
import de.teutonstudio.zentralbank.schnittstelle.kategorien.SPIELERANZAHL
import de.teutonstudio.zentralbank.schnittstelle.kategorien.SpielanlageEntwurf

private val namenBreite = 136.dp
private val botBreite = 50.dp
private val guthabenBreite = 104.dp
private val profilBreite = 168.dp
private val rohstoffBreite = 84.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SpielerEinrichtung(entwurf: SpielanlageEntwurf) {
    val tabellenScroll = rememberScrollState()
    LazyColumn(Modifier.fillMaxSize().testTag("spielereinrichtung")) {
        item("einstellungen") {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Text("Spieleranzahl", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SPIELERANZAHL.forEach { anzahl ->
                        FilterChip(
                            selected = entwurf.spieleranzahl == anzahl,
                            onClick = { entwurf.spieleranzahl = anzahl },
                            label = { Text(anzahl.toString()) },
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Nur Bots (Zuschauen)")
                    Switch(
                        checked = entwurf.nurBots,
                        onCheckedChange = entwurf::nurBotsSetzen,
                        modifier = Modifier.testTag("nur_bots").semantics {
                            contentDescription = "Nur Bots (Zuschauen)"
                        },
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !entwurf.gleicheRohstoffe,
                        onClick = { entwurf.gleicheRohstoffe = false },
                        label = { Text("Separate Rohstoffe") },
                    )
                    FilterChip(
                        selected = entwurf.gleicheRohstoffe,
                        onClick = { entwurf.gleicheRohstoffe = true },
                        label = { Text("Gleiche Rohstoffe") },
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !entwurf.gleicheBauteile,
                        onClick = { entwurf.gleicheBauteile = false },
                        label = { Text("Gebäude je Spieler") },
                    )
                    FilterChip(
                        selected = entwurf.gleicheBauteile,
                        onClick = { entwurf.gleicheBauteile = true },
                        label = { Text("Gleiche Standardgebäude") },
                    )
                }
                if (!entwurf.spielernamenGueltig) {
                    Text(
                        "Spielernamen müssen eindeutig sein. Geschäftsbank und Ausland sind reserviert.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        stickyHeader("spielerkopf") {
            Tabellenzeile(
                scroll = tabellenScroll,
                kopf = true,
                name = { Tabellenkopf("Spieler", Modifier.width(namenBreite)) },
                bot = { Tabellenkopf("Bot", Modifier.width(botBreite)) },
            ) {
                Tabellenkopf("Startguthaben", Modifier.width(guthabenBreite))
                Tabellenkopf("Bot-Profil", Modifier.width(profilBreite))
                if (!entwurf.gleicheRohstoffe) {
                    Rohstoffe.entries.forEach { rohstoff ->
                        Mengenkarte(rohstoff.farbe, Modifier.width(rohstoffBreite).padding(horizontal = 4.dp)) {
                            Box(Modifier.fillMaxWidth().heightIn(min = 36.dp), contentAlignment = Alignment.Center) {
                                zeigeRohstoff(rohstoff, text = false)
                            }
                        }
                    }
                }
            }
        }

        itemsIndexed(entwurf.aktivePlaetze, key = { index, _ -> index }) { index, platz ->
            val sitzplatz = "Spielerplatz ${index + 1}"
            Tabellenzeile(
                scroll = tabellenScroll,
                name = {
                    Tabellenfeld(
                        wert = platz.name,
                        beiEingabe = { platz.name = it },
                        beschreibung = "$sitzplatz Name",
                        modifier = Modifier.width(namenBreite).testTag("spieler_name_$index"),
                    )
                },
                bot = {
                    Box(Modifier.width(botBreite), contentAlignment = Alignment.Center) {
                        Checkbox(
                            checked = platz.botProfil != null,
                            onCheckedChange = { platz.botProfil = if (it) BotProfil.VORSICHTIG else null },
                            modifier = Modifier.testTag("spieler_bot_$index").semantics { contentDescription = "$sitzplatz Bot" },
                        )
                    }
                },
            ) {
                Tabellenfeld(
                    wert = platz.startguthaben,
                    beiEingabe = { if (it.isEmpty() || it.toIntOrNull() != null) platz.startguthaben = it },
                    beschreibung = "$sitzplatz Startguthaben",
                    modifier = Modifier.width(guthabenBreite).testTag("spieler_guthaben_$index"),
                    tastatur = KeyboardType.Number,
                )
                Box(Modifier.width(profilBreite), contentAlignment = Alignment.Center) {
                    platz.botProfil?.let { profil ->
                        TextButton(onClick = {
                            val profile = BotProfil.entries
                            platz.botProfil = profile[(profil.ordinal + 1) % profile.size]
                        }) {
                            Text(profil.bezeichnung(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (!entwurf.gleicheRohstoffe) {
                    Rohstoffe.entries.forEach { rohstoff ->
                        Mengenkarte(rohstoff.farbe, Modifier.width(rohstoffBreite).padding(horizontal = 4.dp)) {
                            Mengenfeld(
                                wert = platz.rohstoffe.getValue(rohstoff),
                                beiEingabe = { platz.rohstoffe[rohstoff] = it },
                                beschreibung = "$sitzplatz ${rohstoff.str}",
                                modifier = Modifier.fillMaxWidth().testTag("spieler_rohstoff_${index}_${rohstoff.name}"),
                            )
                        }
                    }
                }
            }
        }

        if (entwurf.gleicheRohstoffe) {
            stickyHeader("rohstoffkopf") { Ausstattungskopf("Startrohstoffe für alle") }
            itemsIndexed(Rohstoffe.entries, key = { _, rohstoff -> rohstoff.name }) { _, rohstoff ->
                Ausstattungszeile(
                    wert = entwurf.gemeinsameRohstoffe.getValue(rohstoff),
                    beiEingabe = { entwurf.gemeinsameRohstoffe[rohstoff] = it },
                    beschreibung = "${rohstoff.str.replaceFirstChar(Char::uppercase)} für alle Spieler",
                    tag = "gemeinsamer_rohstoff_${rohstoff.name}",
                    farbe = rohstoff.farbe,
                ) {
                    zeigeRohstoff(rohstoff, fontsize = 19.sp, iconSize = 36.dp)
                }
            }
        }

        if (entwurf.gleicheBauteile) {
            stickyHeader("gebaeudekopf") { Ausstattungskopf("Standardgebäude für alle") }
            startBauteilGruppen.values.flatten().forEachIndexed { index, bauteil ->
                item("startbauteil_$index") {
                    Ausstattungszeile(
                        wert = (entwurf.gemeinsameBauteile[bauteil] ?: 0).toString(),
                        beiEingabe = { entwurf.gemeinsameBauteile[bauteil] = it.toIntOrNull() ?: 0 },
                        beschreibung = "${bauteil.anzeigeText.replaceFirstChar(Char::uppercase)} für alle Spieler",
                        tag = "gemeinsames_bauteil_${bauteil.str}",
                        farbe = bauteil.farbe,
                        bereich = bauteil.startMengenbereich,
                    ) {
                        zeigeBauteil(bauteil, fontsize = 19.sp, iconSize = 36.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun Tabellenzeile(
    scroll: ScrollState,
    kopf: Boolean = false,
    name: @Composable () -> Unit,
    bot: @Composable () -> Unit,
    werte: @Composable RowScope.() -> Unit,
) {
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            name()
            bot()
            VerticalDivider(Modifier.height(if (kopf) 40.dp else 64.dp))
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(scroll),
                verticalAlignment = Alignment.CenterVertically,
                content = werte,
            )
        }
        HorizontalDivider()
    }
}

@Composable
private fun Tabellenkopf(text: String, modifier: Modifier) {
    Box(modifier.heightIn(min = 40.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

@Composable
private fun Ausstattungskopf(titel: String) {
    Box(
        modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
            .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 4.dp),
    ) {
        TextCard(titel, fontSize = 22.sp, darfKlick = false) {}
    }
}

@Composable
private fun Ausstattungszeile(
    wert: String,
    beiEingabe: (String) -> Unit,
    beschreibung: String,
    tag: String,
    farbe: Color,
    bereich: IntRange = 0..Int.MAX_VALUE,
    bezeichnung: @Composable () -> Unit,
) {
    Mengenkarte(
        farbe = farbe,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp).widthIn(max = 480.dp).fillMaxWidth(),
    ) {
        val mengenModifier = Modifier.width(68.dp)
        Mengenregler(
            anzahl = wert.toIntOrNull() ?: 0,
            beiAenderung = { beiEingabe(it.toString()) },
            weniger = "$beschreibung verringern",
            mehr = "$beschreibung erhöhen",
            bereich = bereich,
            mengenAnzeige = {
                if (bereich.first == bereich.last) {
                    Box(mengenModifier.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                        Text(wert, Modifier.testTag(tag).semantics { contentDescription = beschreibung })
                    }
                } else {
                    Mengenfeld(wert, beiEingabe, beschreibung, mengenModifier.testTag(tag))
                }
            },
            bezeichnung = bezeichnung,
        )
    }
}

@Composable
private fun Mengenfeld(wert: String, beiEingabe: (String) -> Unit, beschreibung: String, modifier: Modifier) {
    val schriftfarbe = LocalContentColor.current
    BasicTextField(
        value = wert,
        onValueChange = { eingabe ->
            if (eingabe.isEmpty() || eingabe.all { it in '0'..'9' } && eingabe.toIntOrNull() != null) {
                beiEingabe(eingabe)
            }
        },
        modifier = modifier.semantics { contentDescription = beschreibung },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = schriftfarbe, textAlign = TextAlign.Center),
        cursorBrush = SolidColor(schriftfarbe),
        decorationBox = { eingabe ->
            Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
                eingabe()
                HorizontalDivider(
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp).width(28.dp),
                    color = schriftfarbe.copy(alpha = .55f),
                )
            }
        },
    )
}

@Composable
private fun Tabellenfeld(
    wert: String,
    beiEingabe: (String) -> Unit,
    beschreibung: String,
    modifier: Modifier,
    tastatur: KeyboardType = KeyboardType.Text,
) {
    OutlinedTextField(
        value = wert,
        onValueChange = beiEingabe,
        modifier = modifier.padding(3.dp).semantics { contentDescription = beschreibung },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = tastatur),
        textStyle = MaterialTheme.typography.bodyMedium,
    )
}

private fun BotProfil.bezeichnung() = when (this) {
    BotProfil.VORSICHTIG -> "Vorsichtig"
    BotProfil.WIRTSCHAFTSORIENTIERT -> "Wirtschaftsorientiert"
    BotProfil.AGGRESSIV -> "Aggressiv"
}
