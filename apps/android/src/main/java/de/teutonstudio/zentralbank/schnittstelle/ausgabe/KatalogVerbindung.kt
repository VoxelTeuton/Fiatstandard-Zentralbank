package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.spielbrett.*

/** Erst eine horizontale Geste übernimmt die Kamera. Vertikal scrollt weiterhin der Artikel. */
internal fun Modifier.drehbareKatalogSzene(kamera: BetrachtungsTransformationsStatus, beschreibung: String) =
    pointerInput(kamera) {
        detectHorizontalDragGestures { aenderung, dx ->
            aenderung.consume()
            kamera.dreheUmFokus(-360f * dx / size.width.coerceAtLeast(1), 0f)
        }
    }.clearAndSetSemantics {
        contentDescription = beschreibung
        stateDescription = "Drehung ${kamera.azimutGrad.toInt()}°"
        customActions = listOf(
            CustomAccessibilityAction("Nach links drehen") { kamera.dreheUmFokus(30f, 0f); true },
            CustomAccessibilityAction("Nach rechts drehen") { kamera.dreheUmFokus(-30f, 0f); true },
        )
    }

@Composable
internal fun KatalogBrettKopf(titel: String, kamera: BetrachtungsTransformationsStatus, schraeg: BetrachtungsTransformation) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically) {
        Text(titel, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        TextButton(onClick = {
            val blick = if (kamera.istDraufsicht) schraeg
                else BetrachtungsTransformation(neigungGrad = BetrachtungsTransformation.DRAUFSICHT_GRAD)
            kamera.setze(blick.copy(azimutGrad = kamera.azimutGrad))
        }, modifier = Modifier.testTag("katalog-brett-kamera")) {
            Text(if (kamera.istDraufsicht) "Schrägansicht" else "Draufsicht")
        }
    }
}

@Composable
internal fun KatalogVerbindung(seeweg: Boolean) {
    val modell = remember(seeweg) { if (seeweg) katalogHandelsschiffe() else katalogSchienen() }
    val schraeg = if (seeweg) BetrachtungsTransformation(zoom = 1.24f, neigungGrad = 44f)
        else BetrachtungsTransformation(zoom = 1.28f, neigungGrad = 53f)
    val kamera = rememberBetrachtungsTransformationsStatus(schraeg)
    val titel = if (seeweg) "Zwei Routen ab Großhafen" else "Schienenverlauf"
    val beschreibung = if (seeweg) "Vom Großhafen fährt ein Frachter zum Hafen und einer zur Bohrinsel."
        else "Vom Bahnhof über Land und eine Brücke, dann zwei Küstenkanten. Die dritte und das offene Wasser sind rot gesperrt."
    val legende = if (seeweg) listOf(hafenRoute to "Großhafen ↔ Hafen", inselRoute to "Großhafen ↔ Bohrinsel")
        else listOf(landGleis to "Land & Brücke", kuestenGleis to "1. und 2. Küstenkante",
            unzulaessig to "Gesperrt · 3. Küstenkante und offenes Wasser")
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        KatalogBrettKopf(titel, kamera, schraeg)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val hoehe = (maxWidth / 1.6f).coerceIn(220.dp, 430.dp)
            Spielbrett3D(modell, modifier = Modifier.fillMaxWidth().height(hoehe).clip(RoundedCornerShape(10.dp))
                .testTag("katalog-verbindung").drehbareKatalogSzene(kamera, beschreibung),
                betrachtungsStatus = kamera, eingabeAktiv = false, eingebetteteVorschau = true)
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((farbe, text) in legende) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Box(Modifier.size(24.dp, 8.dp).background(farbe, RoundedCornerShape(4.dp)))
                    Text(text, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
