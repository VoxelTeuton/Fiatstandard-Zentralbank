package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import de.teutonstudio.zentralbank.schnittstelle.theme.*
import de.teutonstudio.zentralbank.spielui.Darstellung
import de.teutonstudio.zentralbank.spielui.SpielVollbildDialog

private val ausschnittSaver = listSaver<WirtschaftsAusschnitt, Float>(
    save = { listOf(it.zoom, it.mitte.x, it.mitte.y) },
    restore = { WirtschaftsAusschnitt(it[0], Offset(it[1], it[2])) },
)

@Composable
internal fun KatalogWirtschaftsuebersicht(oeffnen: (KatalogZiel) -> Unit) {
    var gross by rememberSaveable { mutableStateOf(false) }
    val ausschnitt = rememberSaveable(stateSaver = ausschnittSaver) { mutableStateOf(WirtschaftsAusschnitt()) }
    val drehungen = rememberSaveable(saver = KatalogDrehungen.Saver) { KatalogDrehungen() }
    // Nur eine Szene aktiv halten. Beim Artikelwechsel bleibt auch die Vollbildwahl im Verlauf.
    if (gross) {
        SpielVollbildDialog(wirtschaftsuebersicht.titel, { gross = false },
            darstellung = Darstellung.REGELBUCH, rueckweg = "Verkleinern") {
            Leseblatt(Modifier.fillMaxSize()) {
                WirtschaftsPlan(ausschnitt, drehungen, null, oeffnen)
            }
        }
    } else {
        WirtschaftsPlan(ausschnitt, drehungen, { gross = true }, oeffnen)
    }
}

@Composable
private fun WirtschaftsPlan(
    ausschnitt: MutableState<WirtschaftsAusschnitt>,
    drehungen: KatalogDrehungen,
    vergroessern: (() -> Unit)?,
    oeffnen: (KatalogZiel) -> Unit,
) {
    val blatt = blattFarben
    val farben = remember(blatt) { WirtschaftsFarben(blatt) }
    Column(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val eng = maxWidth < 590.dp
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (vergroessern != null) {
                    Text(wirtschaftsuebersicht.titel, Modifier.weight(1f).semantics { heading() },
                        style = if (eng) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall)
                }
                if (!eng) {
                    Text("Modell drehen · Fläche verschieben · Mit zwei Fingern zoomen",
                        Modifier.weight(1.3f).padding(horizontal = 8.dp),
                        style = MaterialTheme.typography.bodySmall, color = blatt.text.copy(alpha = .8f))
                }
                IconButton(onClick = { ausschnitt.value = WirtschaftsAusschnitt() },
                    modifier = Modifier.testTag("wirtschaft-einpassen")
                        .semantics { contentDescription = "Ansicht zurücksetzen" }) {
                    Symbol(Zeichen.Karte)
                }
                if (vergroessern != null) {
                    TextButton(onClick = vergroessern) { Text("Vergrößern") }
                }
            }
        }
        HorizontalDivider()
        WirtschaftsFlaeche(ausschnitt, drehungen, farben, Modifier.weight(1f), oeffnen)
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically) {
            LegendenPfeil("Grundertrag, Ertrag je Lauf oder Auszahlung", farben.ertrag)
            LegendenPfeil("Einsatz je Lauf, Treibstoff je Kante oder Anleihe", farben.einsatz)
            LegendenPfeil("Warenkörbe je Zug", farben.versorgung, gestrichelt = true)
        }
    }
}

@Composable
private fun LegendenPfeil(text: String, farbe: Color, gestrichelt: Boolean = false) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(28.dp, 12.dp)) {
            val kopf = WirtschaftsPfeilkopf(Offset(size.width, center.y), skala = .75f * density)
            val strich = 2.dp.toPx()
            val muster = if (gestrichelt) PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 2.dp.toPx())) else null
            drawLine(farbe, kopf.schaftende, Offset(0f, center.y), strich, pathEffect = muster)
            drawPath(kopf.dreieck, farbe)
        }
        Text(text, style = MaterialTheme.typography.labelMedium, color = farbe)
    }
}

@Composable
private fun WirtschaftsFlaeche(
    ausschnitt: MutableState<WirtschaftsAusschnitt>,
    drehungen: KatalogDrehungen,
    farben: WirtschaftsFarben,
    modifier: Modifier,
    oeffnen: (KatalogZiel) -> Unit,
) {
    val messer = rememberTextMeasurer(cacheSize = 48)
    BoxWithConstraints(modifier.fillMaxWidth().clipToBounds().testTag("wirtschaft-graph")
        .wirtschaftsGesten(ausschnitt, drehungen)) {
        if (maxWidth <= 0.dp || maxHeight <= 0.dp) return@BoxWithConstraints
        val fenster = Size(maxWidth.value, maxHeight.value)
        val blick = ausschnitt.value
        val skala = blick.massstab(fenster)
        val ursprung = Offset(fenster.width / 2, fenster.height / 2) - blick.mitte * skala
        val plaetze = remember(ursprung, skala) {
            WirtschaftsGraph.alleKnoten.values.map { knoten ->
                val punkt = ursprung + knoten.mitte * skala
                KatalogKnotenPlatz(knoten.id, knoten.gruppe, KatalogKnotenRolle.UEBERSICHT,
                    punkt.x.dp, punkt.y.dp, knoten.rahmen.width.dp * skala, knoten.rahmen.height.dp * skala)
            }
        }

        Canvas(Modifier.matchParentSize()) {
            val px = density
            withTransform({
                translate(ursprung.x * px, ursprung.y * px)
                scale(skala * px, skala * px, Offset.Zero)
            }) { zeichneWirtschaftsPlan(farben, messer) }
        }
        if (LocalInspectionMode.current) {
            for (platz in plaetze) for (zelle in platz.modellZellen()) KatalogModellErsatz(zelle)
        } else key(maxWidth, maxHeight) {
            // Der Vollbildwechsel ändert die Texturoberfläche, Pan und Zoom nur die Modellplätze.
            KatalogModellVorschau(plaetze, drehungen, maxWidth, maxHeight, farben.blatt.papier, Modifier.matchParentSize())
        }
        for (platz in plaetze) {
            val knoten = WirtschaftsGraph.alleKnoten.getValue(platz.schluessel)
            val breite = platz.breite / knoten.modelle.size
            for ((index, modell) in knoten.modelle.withIndex()) {
                val tag = if (knoten.warenkorb) "${knoten.id}-${modell.id}" else modell.id
                Box(Modifier.absoluteOffset(platz.x - platz.breite / 2 + breite * index, platz.y - platz.hoehe / 2)
                    .size(breite, platz.hoehe)
                    .testTag("wirtschaft-knoten-$tag")
                    .semantics { contentDescription = if (knoten.warenkorb) "Warenkorb · ${modell.titel}" else modell.titel }
                    .clickable(role = Role.Button, onClickLabel = "${modell.ziel.eintrag.titel} im Katalog öffnen") {
                        oeffnen(modell.ziel)
                    })
            }
        }
    }
}

/** Ein zweiter Finger übernimmt die Geste auch dann, wenn der erste auf einem Modell liegt. */
private fun Modifier.wirtschaftsGesten(
    ausschnitt: MutableState<WirtschaftsAusschnitt>,
    drehungen: KatalogDrehungen,
) = pointerInput(ausschnitt, drehungen) {
    awaitEachGesture {
        val erster = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val fenster = size.toSize()
        val punkt = ausschnitt.value.planpunkt(fenster, erster.position)
        val knoten = WirtschaftsGraph.alleKnoten.values.firstOrNull { punkt in it.rahmen }
        var mehrere = false
        var ziehen = false
        do {
            val ereignis = awaitPointerEvent(PointerEventPass.Initial)
            val finger = ereignis.changes.first()
            if (ereignis.changes.size > 1) mehrere = true
            if ((finger.position - erster.position).getDistance() > viewConfiguration.touchSlop) ziehen = true
            if (mehrere || ziehen) {
                val delta = ereignis.calculatePan()
                if (mehrere || knoten == null) {
                    val anker = ereignis.calculateCentroid(useCurrent = false)
                    if (anker != Offset.Unspecified) {
                        ausschnitt.value = ausschnitt.value.bewegen(fenster, anker, delta, ereignis.calculateZoom())
                    }
                } else {
                    val winkel = drehungen.winkel(knoten.id)
                    winkel.value = winkel.value.verschoben(delta.x / density, delta.y / density)
                }
                ereignis.changes.forEach { it.consume() }
            }
        } while (ereignis.changes.any { it.pressed })
    }
}
