package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.auswertung.MilitaerAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.Truppenbilanz
import de.teutonstudio.zentralbank.fachlogik.modell.KriegsEinheitTyp
import de.teutonstudio.zentralbank.schnittstelle.theme.blattFarben
import kotlin.math.roundToInt

// Bereich der Beispiele im Regelbuch, unabhängig von der Stapelgröße in der Partie.
private const val MAX_BEISPIELGROESSE = 20

@Composable
internal fun KatalogTruppenvergleich(
    typ: KriegsEinheitTyp,
    breit: Boolean,
    angriff: Int,
    verteidigung: Int,
    waehlen: (Int, Int) -> Unit,
) {
    val (angreifer, verteidiger) = MilitaerAuswertung.kampfvorschau(angriff, verteidigung)
    val ergebnis = when {
        angreifer.uebrig > 0 -> "Sieg für den Angreifer"
        verteidiger.uebrig > 0 -> "Sieg für den Verteidiger"
        else -> "Gleichstand – beide Gruppen gehen verloren"
    }
    Column(Modifier.fillMaxWidth().testTag("truppenvergleich"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically) {
            Text("Sieg und Verluste", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = { waehlen(verteidigung, angriff) }, enabled = angriff != verteidigung) {
                Text("Seiten tauschen")
            }
        }
        FlowRow(Modifier.fillMaxWidth(), maxItemsInEachRow = if (breit) 2 else 1,
            horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Truppengruppe("Angreifer", typ, angreifer, Modifier.weight(1f)) { waehlen(it, verteidigung) }
            Truppengruppe("Verteidiger", typ, verteidiger, Modifier.weight(1f), spiegeln = true) { waehlen(angriff, it) }
        }
        Surface(color = blattFarben.auswahl, contentColor = blattFarben.text, shape = MaterialTheme.shapes.small) {
            FlowRow(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
                .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                itemVerticalAlignment = Alignment.CenterVertically) {
                Text("$angriff gegen $verteidigung", style = MaterialTheme.typography.titleMedium)
                Text(ergebnis, fontWeight = FontWeight.Bold)
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            Text("Beispiele", style = MaterialTheme.typography.labelLarge)
            for (anzahl in 3..6) {
                FilterChip(selected = angriff == anzahl && verteidigung == 3,
                    onClick = { waehlen(anzahl, 3) },
                    label = { Text("$anzahl gegen 3") })
            }
        }
        HorizontalDivider()
    }
}

@Composable
private fun Truppengruppe(
    rolle: String,
    typ: KriegsEinheitTyp,
    bilanz: Truppenbilanz,
    modifier: Modifier,
    spiegeln: Boolean = false,
    aendern: (Int) -> Unit,
) {
    val anzahl = bilanz.vorher
    val einheit = when (typ) {
        KriegsEinheitTyp.PANZER -> "Panzer"
        KriegsEinheitTyp.KRIEGSSCHIFF -> if (anzahl == 1) "Kriegsschiff" else "Kriegsschiffe"
    }
    Surface(modifier, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(12.dp)) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically) {
                Text(rolle, style = MaterialTheme.typography.titleMedium)
                Text("$anzahl $einheit", fontWeight = FontWeight.Bold)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { aendern(anzahl - 1) }, enabled = anzahl > 1,
                    modifier = Modifier.semantics { contentDescription = "$rolle verkleinern" }) {
                    Text("−", style = MaterialTheme.typography.headlineSmall)
                }
                Slider(value = anzahl.toFloat(), onValueChange = { aendern(it.roundToInt()) },
                    valueRange = 1f..MAX_BEISPIELGROESSE.toFloat(), steps = MAX_BEISPIELGROESSE - 2,
                    modifier = Modifier.weight(1f).semantics {
                        contentDescription = "Gruppengröße $rolle"
                        stateDescription = "$anzahl $einheit"
                    })
                IconButton(onClick = { aendern(anzahl + 1) }, enabled = anzahl < MAX_BEISPIELGROESSE,
                    modifier = Modifier.semantics { contentDescription = "$rolle vergrößern" }) {
                    Text("+", style = MaterialTheme.typography.headlineSmall)
                }
            }
            Gruppenbild(typ, bilanz, spiegeln)
            FlowRow(Modifier.fillMaxWidth().testTag("bilanz-$rolle").semantics(mergeDescendants = true) {
                contentDescription = "$rolle, ${bilanz.uebrig} übrig, ${bilanz.verluste} verloren"
            }, horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally)) {
                Text("${bilanz.uebrig} übrig", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                Text("${bilanz.verluste} verloren", color = blattFarben.warnung, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun Gruppenbild(typ: KriegsEinheitTyp, bilanz: Truppenbilanz, spiegeln: Boolean) {
    val symbol = when (typ) {
        KriegsEinheitTyp.PANZER -> KatalogPiktogramm.PANZER
        KriegsEinheitTyp.KRIEGSSCHIFF -> KatalogPiktogramm.KRIEGSSCHIFF
    }
    val intakt = MaterialTheme.colorScheme.primary
    val verloren = blattFarben.warnung
    Canvas(Modifier.fillMaxWidth().height(68.dp)) {
        val spalten = minOf(bilanz.vorher, 10)
        val zeilen = if (bilanz.vorher > spalten) 2 else 1
        val abstand = minOf(size.width / spalten, size.height / zeilen, 46.dp.toPx())
        repeat(bilanz.vorher) { i ->
            val zeile = i / spalten
            val breite = minOf(spalten, bilanz.vorher - zeile * spalten)
            val mitte = center + Offset((i % spalten - (breite - 1) / 2f) * abstand, (zeile - (zeilen - 1) / 2f) * abstand)
            val ausfall = i >= bilanz.uebrig
            scale(if (spiegeln) -1f else 1f, 1f, pivot = mitte) {
                zeichneKatalogSymbol(symbol, if (ausfall) verloren.copy(alpha = .45f) else intakt, mitte, abstand * .9f)
            }
            if (ausfall) {
                val delta = Offset(abstand * .33f, -abstand * .33f)
                drawLine(verloren, mitte - delta, mitte + delta, abstand * .065f, StrokeCap.Round)
            }
        }
    }
}
