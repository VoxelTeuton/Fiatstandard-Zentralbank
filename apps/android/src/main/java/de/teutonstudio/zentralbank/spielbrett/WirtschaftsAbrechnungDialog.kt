package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.foundation.Image
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.beobachtung.WirtschaftsBuchung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.WirtschaftsStand
import de.teutonstudio.zentralbank.fachlogik.beobachtung.ZonenBeobachtung
import de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.rememberSpielIcon
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.rohstoffIconPfad
import de.teutonstudio.zentralbank.spielui.SpielVollbildDialog
import de.teutonstudio.zentralbank.spielui.Darstellung
import de.teutonstudio.zentralbank.spielui.BlattBereich
import de.teutonstudio.zentralbank.schnittstelle.theme.Leseblatt
import androidx.compose.foundation.layout.widthIn

@Composable
internal fun StandortAbrechnungDialog(
    titel: String,
    zone: ZonenBeobachtung?,
    vorschau: Boolean,
    stand: WirtschaftsStand?,
    aktionen: List<SpielAktion>,
    beiAktion: (SpielAktion) -> Unit,
    beiSchliessen: () -> Unit,
    beiGebaeude: ((KartenOrt) -> Unit)? = null,
) {
    SpielVollbildDialog("$titel · Abrechnung", beiSchliessen, Modifier.testTag("standort-abrechnung"),
        darstellung = Darstellung.TABELLE) {
        if (zone == null) {
            Text("Für diesen Standort liegen keine Wirtschaftsdaten vor.", Modifier.padding(16.dp))
            return@SpielVollbildDialog
        }
        val weitereBuchungen = remember(zone) { zone.weitereBuchungen() }
        val standortAktionen = remember(zone, aktionen, vorschau) {
            if (vorschau) emptyList() else aktionen.filter { aktion ->
                when (aktion) {
                    is SpielAktion.VerwaltungsstandortVersorgen -> aktion.ecke == zone.standort
                    is SpielAktion.VerarbeitungAusfuehren -> zone.gebaeude.any { it.ort == KartenOrt.Feld(aktion.feld) }
                    else -> false
                }
            }
        }
        BlattBereich {
            Leseblatt(Modifier.widthIn(max = 960.dp).fillMaxWidth()) {
                LazyColumn(
                    Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(12.dp),
                ) {
                    item {
                        Column(Modifier.padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (vorschau) Text("Vorschau nächster Zug", style = MaterialTheme.typography.labelLarge)
                            Text(zone.grund ?: zone.versorgung.titel())
                            Text(zone.wennEigenversorgung(), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    item {
                        HorizontalDivider()
                        AbrechnungsZeile(hervorgehoben = true,
                            bezeichnung = { Text("Gebäude", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall) },
                            verbrauch = { Text("Verbrauch", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall) },
                            ertrag = { Text("Ertrag", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall) },
                        )
                    }
                    if (zone.gebaeude.isEmpty()) item {
                        AbrechnungsZeile(
                            bezeichnung = { Text("Keine Gebäude erfasst.") }, verbrauch = { Text("—") }, ertrag = { Text("—") },
                        )
                    }
                    items(zone.gebaeude, key = { it.ort.toString() }) { gebaeude ->
                        val karte = gebaeude.alsKarte(zone)
                        AbrechnungsZeile(
                            bezeichnung = {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(karte.titel, style = MaterialTheme.typography.titleSmall)
                                    val status = when (gebaeude.buchung) {
                                        WirtschaftsBuchung.MOEGLICH -> if (karte.bezugszeit == "je Lauf") "Möglich · je Lauf" else "Möglich"
                                        else -> karte.status
                                    }
                                    status?.let { Text(it, style = MaterialTheme.typography.labelSmall) }
                                    if (gebaeude.ort is KartenOrt.Feld && beiGebaeude != null) {
                                        TextButton(onClick = { beiGebaeude(gebaeude.ort) }, contentPadding = PaddingValues(0.dp)) {
                                            Text("Auf dem Brett")
                                        }
                                    }
                                }
                            },
                            verbrauch = {
                                if (gebaeude.name == BauteilTyp.METZGER.name && gebaeude.buchung == WirtschaftsBuchung.MOEGLICH) {
                                    Text("1 Fleisch oder 1 Fisch", style = MaterialTheme.typography.bodySmall)
                                } else AbrechnungsSymbole("Verbrauch", gebaeude.minus)
                            },
                            ertrag = { AbrechnungsSymbole("Ertrag", gebaeude.plus) },
                        )
                    }
                    if (weitereBuchungen.isNotEmpty()) item {
                        AbrechnungsSaldoZeile("Weitere Buchungen und Abgrenzungen", weitereBuchungen)
                    }
                    item {
                        AbrechnungsSaldoZeile("Zonensaldo", zone.saldo, hervorgehoben = true)
                    }
                    item {
                        Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            AbrechnungsBestand("Laufender Fehlbedarf", zone.laufenderFehlbedarf)
                            AbrechnungsBestand("Zonenlager", zone.lager)
                            AbrechnungsBestand("Fehlende Rohstoffe", zone.fehlend)
                            zone.belagerer?.let {
                                Text("Führender Belagerer · ${it.wert}")
                                AbrechnungsBestand("Gesammelter Ertrag", zone.gespeicherterErtrag)
                            }
                        }
                    }
                    if (stand != null) items(standortAktionen, key = { it.toString() }) { aktion ->
                        TextButton(onClick = {
                            beiSchliessen()
                            beiAktion(aktion)
                        }) { Text(wirtschaftsAktionText(aktion, stand)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun AbrechnungsZeile(
    hervorgehoben: Boolean = false,
    bezeichnung: @Composable () -> Unit,
    verbrauch: @Composable () -> Unit,
    ertrag: @Composable () -> Unit,
) {
    val farben = MaterialTheme.colorScheme
    val grund = if (hervorgehoben) farben.surfaceContainerHigh else farben.surfaceContainerLow
    val farbanteil = if (hervorgehoben) 0.23f else 0.10f
    val verbrauchsFarbe = lerp(grund, farben.error, farbanteil)
    val ertragsFarbe = lerp(grund, Color(0xFF278C49), farbanteil)
    val fuellung = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).background(grund)) {
        VerticalDivider(Modifier.fillMaxHeight())
        Box(Modifier.weight(0.28f).fillMaxHeight().padding(fuellung), contentAlignment = Alignment.CenterStart) { bezeichnung() }
        VerticalDivider(Modifier.fillMaxHeight())
        Box(Modifier.weight(0.36f).fillMaxHeight().background(verbrauchsFarbe).padding(fuellung),
            contentAlignment = Alignment.CenterStart) { verbrauch() }
        VerticalDivider(Modifier.fillMaxHeight())
        Box(Modifier.weight(0.36f).fillMaxHeight().background(ertragsFarbe).padding(fuellung),
            contentAlignment = Alignment.CenterStart) { ertrag() }
        VerticalDivider(Modifier.fillMaxHeight())
    }
    HorizontalDivider()
}

@Composable
private fun AbrechnungsSaldoZeile(titel: String, saldo: Map<Rohstoff, Int>, hervorgehoben: Boolean = false) {
    if (hervorgehoben) HorizontalDivider(thickness = 2.dp, color = MaterialTheme.colorScheme.outline)
    val defizit = remember(saldo) { saldo.filterValues { it < 0 }.mapValues { -it.value } }
    val ueberschuss = remember(saldo) { saldo.filterValues { it > 0 } }
    AbrechnungsZeile(hervorgehoben,
        bezeichnung = { Text(titel, style = MaterialTheme.typography.titleSmall) },
        verbrauch = { AbrechnungsSymbole("$titel · Verbrauch", defizit) },
        ertrag = { AbrechnungsSymbole("$titel · Ertrag", ueberschuss) },
    )
}

@Composable
private fun AbrechnungsBestand(titel: String, mengen: Map<Rohstoff, Int>) {
    if (mengen.values.none { it > 0 }) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(titel, style = MaterialTheme.typography.titleSmall)
        AbrechnungsSymbole(titel, mengen)
    }
}

@Composable
internal fun AbrechnungsSymbole(titel: String, mengen: Map<Rohstoff, Int>) {
    val rohstoffe = remember(mengen) { Rohstoff.entries.filter { mengen.getOrDefault(it, 0) > 0 } }
    val beschreibung = remember(titel, mengen) {
        "$titel · " + if (rohstoffe.isEmpty()) "keine Rohstoffe"
        else rohstoffe.joinToString { "${mengen.getValue(it)} ${it.kartenName()}" }
    }
    FlowRow(
        Modifier.semantics { contentDescription = beschreibung },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (rohstoffe.isEmpty()) Text("—")
        rohstoffe.forEach { rohstoff ->
            val icon = rememberSpielIcon(rohstoff.rohstoffIconPfad(), 24.dp)
            val anzahl = mengen.getValue(rohstoff)
            if (anzahl > 6) Text("$anzahl ×")
            repeat(if (anzahl > 6) 1 else anzahl) {
                Image(icon, null, Modifier.size(24.dp).testTag("abrechnung-rohstoff"))
            }
        }
    }
}

private fun ZonenBeobachtung.weitereBuchungen(): Map<Rohstoff, Int> {
    val beruecksichtigt = gebaeude.filter { it.buchung != WirtschaftsBuchung.MOEGLICH && it.buchung != WirtschaftsBuchung.RUHT }
    return Rohstoff.entries.associateWith { rohstoff ->
        saldo.getOrDefault(rohstoff, 0) - beruecksichtigt.sumOf {
            it.plus.getOrDefault(rohstoff, 0) - it.minus.getOrDefault(rohstoff, 0)
        }
    }.filterValues { it != 0 }
}

@Composable
internal fun AbrechnungsMengen(
    titel: String,
    mengen: Map<Rohstoff, Int>,
    modifier: Modifier = Modifier,
    vorzeichen: Boolean = false,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(titel, style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (mengen.values.none { it != 0 }) Text("—")
            Rohstoff.entries.forEach { rohstoff ->
                val menge = mengen.getOrDefault(rohstoff, 0)
                if (menge != 0) Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(rememberSpielIcon(rohstoff.rohstoffIconPfad(), 22.dp), null, Modifier.size(22.dp))
                    val zahl = if (vorzeichen && menge > 0) "+$menge" else menge.toString()
                    Text("$zahl ${rohstoff.kartenName()}")
                }
            }
        }
    }
}
