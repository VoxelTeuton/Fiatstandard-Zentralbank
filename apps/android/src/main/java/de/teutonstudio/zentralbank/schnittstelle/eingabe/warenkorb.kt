package de.teutonstudio.zentralbank.schnittstelle.eingabe

import de.teutonstudio.zentralbank.schnittstelle.ausgabe.RegelwerkDialogTitel
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.RegelwerkAbschnitt
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import de.teutonstudio.zentralbank.schnittstelle.theme.SpielHinweis
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.teutonstudio.zentralbank.R
import de.teutonstudio.zentralbank.datenbank.Rohstoffe
import de.teutonstudio.zentralbank.schnittstelle.ModiPad10
import de.teutonstudio.zentralbank.schnittstelle.ModiPad5
import de.teutonstudio.zentralbank.schnittstelle.TextCard
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.zeigeRohstoff
import de.teutonstudio.zentralbank.schnittstelle.lesbareSchriftfarbe
import de.teutonstudio.zentralbank.schnittstelle.farbe

@Composable
internal fun Mengenkarte(farbe: Color, modifier: Modifier = ModiPad5, inhalt: @Composable () -> Unit) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = farbe, contentColor = farbe.lesbareSchriftfarbe()),
    ) { inhalt() }
}

@Composable
internal fun Mengenregler(
    anzahl: Int,
    beiAenderung: (Int) -> Unit,
    weniger: String,
    mehr: String,
    bereich: IntRange = 0..Int.MAX_VALUE,
    mengenAnzeige: @Composable () -> Unit = { Box(ModiPad10) { Text(anzahl.toString()) } },
    bezeichnung: @Composable () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Mengenknopf(R.drawable.minus, weniger, anzahl > bereich.first) { beiAenderung(anzahl - 1) }
        Mengenknopf(R.drawable.plus, mehr, anzahl < bereich.last) { beiAenderung(anzahl + 1) }
        mengenAnzeige()
        bezeichnung()
    }
}

@Composable
private fun Mengenknopf(symbol: Int, beschreibung: String, aktiv: Boolean, beiKlick: () -> Unit) {
    IconButton(onClick = beiKlick, enabled = aktiv) {
        Image(
            painter = painterResource(symbol),
            contentDescription = beschreibung,
            modifier = Modifier.size(32.dp),
            alpha = if (aktiv) 1f else .38f,
        )
    }
}

@Composable
fun definiereWarenkorb(
    inhalt: MutableMap<Rohstoffe, Int> = remember { mutableStateMapOf<Rohstoffe, Int>() },
    titel: String = "Warenkorb",
) {
    Column(ModiPad5, horizontalAlignment = Alignment.CenterHorizontally) {
        TextCard(text = titel, fontSize = 40.sp) {}
        Card(modifier = ModiPad5) {
            LazyColumn(horizontalAlignment = Alignment.Start, modifier = ModiPad10) {
                items(Rohstoffe.entries, key = { it.name }) { rohstoff ->
                    Mengenkarte(rohstoff.farbe) {
                        Mengenregler(
                            anzahl = inhalt[rohstoff] ?: 0,
                            beiAenderung = { inhalt[rohstoff] = it },
                            weniger = "Aus dem Warenkorb entnehmen",
                            mehr = "Dem Warenkorb hinzufügen",
                        ) { zeigeRohstoff(rohstoff, 25.sp, 36.dp, modifier = ModiPad5) }
                    }
                }
            }
        }
    }
}

@Composable
fun WarenkorbBearbeitenDialog(
    warenkorb: Map<Rohstoffe, Int>,
    beiAbbruch: () -> Unit,
    beiSpeichern: (Map<Rohstoffe, Int>) -> Unit,
    titel: String = "Inflationswarenkorb bearbeiten",
) {
    val inhalt = remember(warenkorb) {
        mutableStateMapOf<Rohstoffe, Int>().apply {
            Rohstoffe.entries.forEach { rohstoff ->
                this[rohstoff] = (warenkorb[rohstoff] ?: 0).coerceAtLeast(0)
            }
        }
    }

    SpielHinweis(
        onDismissRequest = beiAbbruch,
        title = { RegelwerkDialogTitel(titel, RegelwerkAbschnitt.PREISE_UND_LEITZINS) },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 560.dp)) {
                items(
                    items = Rohstoffe.entries,
                    key = { rohstoff -> rohstoff.name },
                ) { rohstoff ->
                    val anzahl = inhalt[rohstoff] ?: 0

                    Card(
                        modifier = ModiPad5,
                        colors = CardDefaults.cardColors(
                            containerColor = rohstoff.farbe,
                            contentColor = rohstoff.farbe.lesbareSchriftfarbe(),
                        ),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = ModiPad5,
                        ) {
                            IconButton(
                                onClick = {
                                    inhalt[rohstoff] = (anzahl - 1).coerceAtLeast(0)
                                },
                                enabled = anzahl > 0,
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.minus),
                                    contentDescription = "${rohstoff.str} aus dem Warenkorb entnehmen",
                                )
                            }

                            Text(
                                text = anzahl.toString(),
                                modifier = Modifier.width(48.dp),
                                textAlign = TextAlign.Center,
                                fontSize = 20.sp,
                            )

                            IconButton(
                                onClick = { inhalt[rohstoff] = anzahl + 1 },
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.plus),
                                    contentDescription = "${rohstoff.str} dem Warenkorb hinzufügen",
                                )
                            }

                            zeigeRohstoff(
                                rohstoff = rohstoff,
                                fontsize = 20.sp,
                                iconSize = 36.dp,
                                modifier = ModiPad5,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    beiSpeichern(inhalt.filterValues { anzahl -> anzahl > 0 })
                }
            ) {
                Text("Speichern")
            }
        },
        dismissButton = {
            TextButton(onClick = beiAbbruch) {
                Text("Abbrechen")
            }
        },
    )
}


@Preview
@Composable
private fun WarenkorbPreview() {
    val inhalt = remember { mutableStateMapOf(Rohstoffe.BRETTER to 5, Rohstoffe.ZIEGEL to 1) }
    definiereWarenkorb(inhalt)
}
