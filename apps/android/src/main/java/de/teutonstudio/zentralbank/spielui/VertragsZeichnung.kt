package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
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
import de.teutonstudio.zentralbank.daten.zuordnung.zuGeld
import de.teutonstudio.zentralbank.daten.zuordnung.zuRohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.schnittstelle.theme.*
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
    var offen by rememberSaveable(name) { mutableStateOf(false) }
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
        SpielVollbildDialog("Zeichnen · $name", { offen = false }, darstellung = Darstellung.DOKUMENT) {
            Column(Modifier.fillMaxSize().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
                BoxWithConstraints(Modifier.weight(1f, fill = false)) {
                    // Eigene Zeichenfläche ohne scrollenden Vorfahren. Das Speicherformat hat das Verhältnis 3:1.
                    StiftCard(Modifier.widthIn(max = minOf(720.dp, maxHeight * 3)).fillMaxWidth()
                        .aspectRatio(3f).testTag("vertrag-zeichnung"),
                        colors = CardDefaults.cardColors(containerColor = blattFarben.urkunde),
                        zeichnung = entwurf, nurStift = false, stiftFarbe = blattFarben.text) {}
                }
                if (entwurf.value.striche.isNotEmpty() && text == null) Text("Zu viele Striche. Bitte kürzer zeichnen.")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SpielTaste("Neu zeichnen", Zeichen.Zurueck) { entwurf.value = StiftZeichnung() }
                    SpielTaste("Übernehmen", Zeichen.Ende, betont = true, aktiv = text != null) {
                        text?.let(setzen)
                        offen = false
                    }
                }
            }
        }
    }
}

@Composable
internal fun VertragsPruefung(
    handel: RohstoffHandel,
    zurueck: () -> Unit,
    handelnder: String? = null,
    bestaetigen: (Map<String, String>) -> Unit,
) {
    val von = handel.besitzer.name
    val an = handel.erwerber.name
    val leistungen = listOf(
        VertragsLeistung(von, an, Geld.NULL, mapOf(handel.rohstoff.zuRohstoff() to handel.anzahl)),
        VertragsLeistung(an, von, handel.betrag.zuGeld(), emptyMap()),
    )
    val erste = if (handelnder == an) 1 else 0
    var freigabe by rememberSaveable(handel) { mutableStateOf("") }
    var gegenzeichnung by rememberSaveable(handel) { mutableStateOf("") }
    var uebergabe by rememberSaveable(handel) { mutableStateOf(false) }
    var zweite by rememberSaveable(handel) { mutableStateOf(false) }
    val aktuell = if (zweite) 1 - erste else erste
    val name = leistungen[aktuell].von
    val zeichen = if (zweite) gegenzeichnung else freigabe
    SpielVollbildDialog(if (uebergabe) "Gerät übergeben" else "Handelsvertrag prüfen", zurueck,
        darstellung = Darstellung.DOKUMENT, rueckweg = "Entwurf ändern") {
        if (uebergabe) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                SpielTaste("Weiter als $name", Zeichen.Spieler, betont = true) { uebergabe = false }
            }
        } else DokumentBereich({ VertragsBlatt("Vertragsentwurf", "Handel", leistungen) }) {
            Text("Freigabe · $name", style = MaterialTheme.typography.headlineSmall)
            Kennzahl("Du gibst", leistungen[aktuell].text)
            Kennzahl("Du erhältst", leistungen[1 - aktuell].text)
            Leseblatt(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    key(name) {
                        VertragsZeichen(name, zeichen) { if (zweite) gegenzeichnung = it else freigabe = it }
                    }
                }
            }
            Text("Beide Freigaben werden mit der Urkunde gespeichert. Der vereinbarte Handel bleibt fest im Zugplan.")
            SpielTaste(if (zweite) "Verbindlich vereinbaren" else "Zur Gegenzeichnung", Zeichen.Ende,
                Modifier.fillMaxWidth(), betont = true, aktiv = zeichen.isNotBlank()) {
                if (zweite) bestaetigen(mapOf(leistungen[erste].von to freigabe.trim(), name to gegenzeichnung.trim()))
                else {
                    zweite = true
                    uebergabe = true
                }
            }
        }
    }
}
