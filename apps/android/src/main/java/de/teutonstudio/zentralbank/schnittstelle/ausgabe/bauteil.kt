package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import de.teutonstudio.zentralbank.schnittstelle.anzeigeText
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.teutonstudio.zentralbank.datenbank.Bauteil
import de.teutonstudio.zentralbank.datenbank.Handelslinie
import de.teutonstudio.zentralbank.datenbank.Rohstoffe
import de.teutonstudio.zentralbank.datenbank.Zahlungsmittel
import de.teutonstudio.zentralbank.datenbank.associateWith
import de.teutonstudio.zentralbank.schnittstelle.farbe
import de.teutonstudio.zentralbank.datenbank.zuMark
import de.teutonstudio.zentralbank.datenbank.zuPreis
import de.teutonstudio.zentralbank.schnittstelle.ModiPad5
import de.teutonstudio.zentralbank.schnittstelle.lesbareSchriftfarbe
import java.util.EnumMap

private val marktpreisRohstoffIconGroesse = 36.dp
private val marktpreisRohstoffZeilenhoehe =
    marktpreisRohstoffIconGroesse * ROHSTOFF_ICON_SKALIERUNG + 6.dp
private val marktpreisTitelZeilenhoehe = 48.dp

@Composable
fun zeigeBauteil(
    bauteil: Bauteil,
    fontsize: TextUnit = 10.sp,
    iconSize: Dp = 24.dp,
    text: Boolean = true,
    icon_rechts: Boolean = false,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val index = if (icon_rechts) listOf(0, 1) else listOf(1, 0)

        index.forEach {
            if (it == 0 && text) {
                Text(
                    modifier = ModiPad5,
                    text = bauteil.anzeigeText.uppercase(),
                    fontSize = fontsize
                )
            }

            if (it == 1) {
                Box(
                    modifier = Modifier.size(iconSize),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        modifier = Modifier.fillMaxSize(),
                        painter = rememberSpielIcon(bauteil.zuPfad(), iconSize),
                        contentDescription = bauteil.anzeigeText.uppercase(),
                        contentScale = ContentScale.Fit
                    )
                }
            }
        }
    }
}

@Composable
fun zeigeBauteilPreis(
    bauteil: Bauteil, hAnzahl: Int,
    modifier: Modifier = ModiPad5,
    marktpreise: EnumMap<Rohstoffe, Zahlungsmittel>,
    nicht_null_preise: Boolean = false,
    nicht_null_zeilen: Boolean = false,
    beiKlick: (Bauteil) -> Unit
) {
    require(hAnzahl >= 6) { "Eine Marktpreiszeile benötigt mindestens sechs Rasterspalten." }
    Card(
        modifier = modifier,
        onClick = { beiKlick(bauteil) },
        colors = CardDefaults.cardColors(
            containerColor = bauteil.farbe,
            contentColor = bauteil.farbe.lesbareSchriftfarbe(),
        ),
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            RohstoffKostenGrafik(bauteil.kosten.alsDomainRohstoffKosten())
            bauteil.kosten.forEach { (rohstoff, anzahl) ->
                if (nicht_null_zeilen || anzahl != 0) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = marktpreisRohstoffZeilenhoehe),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(anzahl.toString(), Modifier.width(44.dp), fontSize = 20.sp, textAlign = TextAlign.End)
                        Box(Modifier.width(88.dp), contentAlignment = Alignment.Center) {
                            zeigeRohstoff(rohstoff, iconSize = marktpreisRohstoffIconGroesse, fontsize = 25.sp, text = false)
                        }
                        if (!nicht_null_preise || anzahl != 0) {
                            Text("zu je", Modifier.width(72.dp), fontSize = 20.sp, textAlign = TextAlign.Center)
                            Text(
                                marktpreise.getValue(rohstoff).zuMark(),
                                Modifier.weight(1f), fontSize = 20.sp, textAlign = TextAlign.End,
                            )
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().heightIn(min = marktpreisTitelZeilenhoehe),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                bauteil.bauteilIconPfadOderNull()?.let { iconPfad ->
                    Image(rememberSpielIcon(iconPfad, 44.dp), contentDescription = null,
                        modifier = Modifier.size(44.dp), contentScale = ContentScale.Fit)
                }
                Text(
                    "${bauteil.anzeigeText.replaceFirstChar { it.uppercase() }}: " + bauteil.kosten.zuPreis(marktpreise).zuMark(),
                    Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 25.sp,
                )
            }
        }
    }
}


@Preview
@Composable
fun BauwerkPreview() {
    Column() {
        zeigeBauteilPreis(Handelslinie.LAND,7,Modifier,marktpreisListe) { }
    }
}


private val marktpreisListe = Rohstoffe.associateWith { Zahlungsmittel() }
