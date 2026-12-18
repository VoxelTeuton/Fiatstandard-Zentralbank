package de.teutonstudio.zentralbank.schnittstelle.eingabe

import de.teutonstudio.zentralbank.schnittstelle.anzeigeText
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.teutonstudio.zentralbank.R
import de.teutonstudio.zentralbank.datenbank.Bauteil
import de.teutonstudio.zentralbank.datenbank.Handelslinie
import de.teutonstudio.zentralbank.datenbank.Verwaltungsstandort
import de.teutonstudio.zentralbank.datenbank.Wirtschaftsregionen
import de.teutonstudio.zentralbank.schnittstelle.farbe
import de.teutonstudio.zentralbank.daten.zuordnung.zuBauteilTyp
import de.teutonstudio.zentralbank.fachlogik.modell.istInRundeNullPlatzierbar
import de.teutonstudio.zentralbank.fachlogik.start.SpielVorlagen
import de.teutonstudio.zentralbank.schnittstelle.ModiPad10
import de.teutonstudio.zentralbank.schnittstelle.ModiPad5
import de.teutonstudio.zentralbank.schnittstelle.TextCard
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.zeigeBauteil


@Composable
private fun definiereBauteilMenge(
    bauteil: Bauteil,
    anzahl: Int,
    beiAenderung: (Int) -> Unit,
) {
    Mengenkarte(bauteil.farbe) {
        Mengenregler(
            anzahl = anzahl,
            beiAenderung = beiAenderung,
            weniger = "${bauteil.anzeigeText} verringern",
            mehr = "${bauteil.anzeigeText} erhöhen",
            bereich = bauteil.startMengenbereich,
        ) {
            zeigeBauteil(bauteil, 25.sp, 36.dp, modifier = ModiPad5)
        }
    }
}

internal val Bauteil.startMengenbereich: IntRange
    get() = if (this == Verwaltungsstandort.HAUPTBAHNHOF) 1..1 else 0..Int.MAX_VALUE

internal val startBauteilGruppen = mapOf<String, Iterable<Bauteil>>(
    "Handelslinien" to Handelslinie.entries,
    "Verwaltungsstandorte" to Verwaltungsstandort.entries,
    "Wirtschaftsregionen" to Wirtschaftsregionen.entries,
).mapValues { (_, bauteile) ->
    bauteile.filter { bauteil -> bauteil.zuBauteilTyp().istInRundeNullPlatzierbar }
}
@Composable
internal fun definiereBauteile(
    fürWenn: String,
    inhalt: MutableMap<Bauteil, Int>,
) {
    Column(ModiPad5, horizontalAlignment = Alignment.CenterHorizontally) {
        TextCard(text = "Bauteile $fürWenn", fontSize = 40.sp) {}
        Card(modifier = ModiPad5) {
            LazyColumn(horizontalAlignment = Alignment.Start, modifier = ModiPad10) {
                startBauteilGruppen.forEach { (kategorie, bauteile) ->
                    item(kategorie) {
                        Column {
                            var ausgeklappt by remember { mutableStateOf(true) }
                            Row(ModiPad5.clickable { ausgeklappt = !ausgeklappt }) {
                                Image(painter = painterResource(R.drawable.empty), contentDescription = null)
                                Text(kategorie)
                            }
                            if (ausgeklappt) {
                                if (kategorie == "Wirtschaftsregionen") {
                                    Text("Ohne Vorgabe sind ${SpielVorlagen.FREIE_WIRTSCHAFTSEINHEITEN} Wirtschaftsregionen in Runde 0 frei wählbar.", ModiPad5)
                                }
                                bauteile.forEach { bauteil ->
                                    definiereBauteilMenge(bauteil, inhalt[bauteil] ?: 0) { inhalt[bauteil] = it }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview
@Composable
private fun BauteilPreview() {
    val inhalt = remember {
        mutableStateMapOf<Bauteil, Int>(Handelslinie.LAND to 6, Wirtschaftsregionen.GESCHÄFTSBANK to 1)
    }
    definiereBauteile("für Spieler 1", inhalt)
}
