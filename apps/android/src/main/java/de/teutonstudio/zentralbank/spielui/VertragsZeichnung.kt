package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.datenbank.RohstoffHandel
import de.teutonstudio.zentralbank.datenbank.zuMark
import de.teutonstudio.zentralbank.schnittstelle.eingabe.*
import java.util.Base64
import kotlin.math.roundToInt

// Die bestehende Schnittstelle erlaubt 2048 Zeichen. Je Punkt zwei Bytes, 255 trennt Striche.
private const val PRAEFIX = "stift1:"
internal fun StiftZeichnung.kodieren(): String? {
    if (striche.isEmpty() || striche.size > 80) return null
    if (striche.any { it.punkte.size < 2 }) return null
    // 1530 Bytes ergeben 2040 Base64-Zeichen. Die beiden Endpunkte und die
    // Trennmarke pro Strich bleiben auch bei sehr ungleichen Längen erhalten.
    val innenpunkte = striche.sumOf { it.punkte.size - 2 }
    val platz = (1530 - 5 * striche.size) / 2
    val faktor = minOf(1.0, platz.toDouble() / innenpunkte.coerceAtLeast(1))
    val daten = java.io.ByteArrayOutputStream()
    striche.forEach { strich ->
        val punkte = strich.punkte
        val n = 2 + ((punkte.size - 2) * faktor).toInt()
        repeat(n) { i ->
            val punkt = punkte[(i.toLong() * punkte.lastIndex / (n - 1)).toInt()]
            daten.write((punkt.x.coerceIn(0f, 1f) * 254).roundToInt())
            daten.write((punkt.y.coerceIn(0f, 1f) * 254).roundToInt())
        }
        daten.write(255)
    }
    return PRAEFIX + Base64.getEncoder().encodeToString(daten.toByteArray())
}

internal fun stiftZeichnung(text: String): StiftZeichnung? {
    if (!text.startsWith(PRAEFIX) || text.length > 2048) return null
    val daten = runCatching { Base64.getDecoder().decode(text.removePrefix(PRAEFIX)) }.getOrNull() ?: return null
    val striche = mutableListOf<StiftStrich>()
    var punkte = mutableListOf<StiftPunkt>()
    var i = 0
    while (i < daten.size) {
        val x = daten[i++].toInt() and 255
        if (x == 255) {
            if (punkte.size < 2) return null
            striche += StiftStrich(punkte, 2f)
            punkte = mutableListOf()
        } else {
            if (i == daten.size) return null
            val y = daten[i++].toInt() and 255
            if (y == 255) return null
            punkte += StiftPunkt(x / 254f, y / 254f)
        }
    }
    return StiftZeichnung(striche).takeIf { striche.isNotEmpty() && punkte.isEmpty() }
}

@Composable
internal fun Tintenbild(zeichnung: StiftZeichnung) {
    val farbe = LocalContentColor.current
    Canvas(Modifier.widthIn(max = 240.dp).fillMaxWidth().aspectRatio(3f)
        .semantics { contentDescription = "Handschriftlich bestätigt" }) {
        zeichnung.striche.forEach { drawStiftStrich(it, farbe, size) }
    }
}

@Composable
internal fun VertragsZeichen(name: String, wert: String, setzen: (String) -> Unit) {
    var offen by rememberSaveable { mutableStateOf(false) }
    val bild = remember(wert) { stiftZeichnung(wert) }
    if (bild == null) {
        OutlinedTextField(wert, { setzen(it.take(24)) }, Modifier.fillMaxWidth(),
            label = { Text("Kürzel · $name") }, singleLine = true)
        TextButton(onClick = { offen = true }) { Text("Mit Stift oder Finger zeichnen") }
    } else {
        Text(name, style = MaterialTheme.typography.labelLarge)
        Tintenbild(bild)
        TextButton(onClick = { setzen("") }) { Text("Zeichnung entfernen") }
    }
    if (offen) {
        val entwurf = remember { mutableStateOf(StiftZeichnung()) }
        val text = remember(entwurf.value) { entwurf.value.kodieren() }
        SpielVollbildDialog("Zeichnen · $name", { offen = false }) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                StiftCard(Modifier.widthIn(max = 600.dp).fillMaxWidth().aspectRatio(3f).testTag("vertrag-zeichnung"),
                    zeichnung = entwurf, nurStift = false, stiftFarbe = MaterialTheme.colorScheme.onSurface) {}
                if (entwurf.value.striche.isNotEmpty() && text == null) Text("Zu viele Striche. Bitte kürzer zeichnen.")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { entwurf.value = StiftZeichnung() }) { Text("Neu zeichnen") }
                    Button(enabled = text != null, onClick = { text?.let(setzen); offen = false }) { Text("Übernehmen") }
                }
            }
        }
    }
}

@Composable
internal fun VertragsPruefung(
    handel: RohstoffHandel,
    zurueck: () -> Unit,
    bestaetigen: (Map<String, String>) -> Unit,
) {
    val von = handel.besitzer.name
    val an = handel.erwerber.name
    var verkauf by rememberSaveable { mutableStateOf("") }
    var kauf by rememberSaveable { mutableStateOf("") }
    SpielVollbildDialog("Handelsvertrag prüfen", zurueck) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = 610.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                UrkundenPapier {
                    Text("VERTRAGSENTWURF", style = MaterialTheme.typography.labelLarge)
                    Text("$von gibt ${handel.anzahl} ${handel.rohstoff.str.replaceFirstChar(Char::uppercase)}")
                    Text("$an zahlt ${handel.betrag.zuMark()}")
                    HorizontalDivider()
                    VertragsZeichen(von, verkauf) { verkauf = it }
                    VertragsZeichen(an, kauf) { kauf = it }
                }
                Text("Beide stimmen zu. Die Kürzel oder Zeichnungen werden mit der Urkunde gespeichert. Der Vertrag bleibt fest im Zugplan.")
                Button(onClick = { bestaetigen(mapOf(von to verkauf.trim(), an to kauf.trim())) },
                    enabled = verkauf.isNotBlank() && kauf.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                    Text("Verbindlich vereinbaren")
                }
                TextButton(onClick = zurueck) { Text("Entwurf ändern") }
            }
        }
    }
}
