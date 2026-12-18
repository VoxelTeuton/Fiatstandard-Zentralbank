package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.datenbank.RohstoffHandel
import de.teutonstudio.zentralbank.daten.zuordnung.zuGeld
import de.teutonstudio.zentralbank.daten.zuordnung.zuRohstoff
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.schnittstelle.theme.*
import de.teutonstudio.zentralbank.schnittstelle.eingabe.*
import java.util.Base64
import de.teutonstudio.zentralbank.anwendung.Vertragszeichen
import de.teutonstudio.zentralbank.fachlogik.modell.Unterschrift.PRAEFIX
import kotlin.math.roundToInt

private const val MAX_STRICHE = 80

// Die bestehende Schnittstelle erlaubt 2048 Zeichen. Je Punkt zwei Bytes, 255 trennt Striche.
internal fun StiftZeichnung.kodieren(): String? {
    if (striche.isEmpty() || striche.size > MAX_STRICHE) return null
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

internal fun stiftZeichnung(text: String): StiftZeichnung? =
    Vertragszeichen.striche(text)?.let { striche ->
        StiftZeichnung(striche.map { strich ->
            StiftStrich(strich.map { (x, y) -> StiftPunkt(x / 254f, y / 254f) }, 2f)
        })
    }

@Composable
internal fun Tintenbild(zeichnung: StiftZeichnung) {
    val farbe = LocalContentColor.current
    Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Handschriftlich bestätigt" }) {
        zeichnung.striche.forEach { drawStiftStrich(it, farbe, size) }
    }
}

@Composable
internal fun VertragsUnterschriften(
    anbieter: String,
    partner: String?,
    aktuell: Int,
    wert: String,
    aktiv: Boolean = true,
    erstesZeichen: String = "",
    zweitesZeichen: String = "",
    setzen: (String) -> Unit,
) {
    val bild = remember(wert) { stiftZeichnung(wert) }
    val voll = bild?.striche?.size == MAX_STRICHE
    var tastatur by rememberSaveable(anbieter, partner, aktuell) { mutableStateOf(wert.isNotEmpty() && bild == null) }
    Unterschriftszeilen(anbieter, partner, nebenName = { index ->
        if (index == aktuell) {
            TextButton(enabled = aktiv, onClick = {
                tastatur = bild == null && !tastatur
                setzen("")
            }) {
                Text(when {
                    tastatur -> "Mit Stift zeichnen"
                    bild != null -> "Zeichnung entfernen"
                    else -> "Kürzel eingeben"
                })
            }
        } else {
            val fertig = index < aktuell || index == 1 && zweitesZeichen.isNotBlank()
            Text(if (fertig) "Unterzeichnet" else "Ausstehend", color = MaterialTheme.colorScheme.primary)
        }
    }) { index, name ->
        val vorhanden = if (index == 0) erstesZeichen else zweitesZeichen
        if (index != aktuell && vorhanden.isNotBlank()) {
            SignaturBild(vorhanden)
        } else if (index == aktuell) {
            when {
                tastatur -> OutlinedTextField(wert, { setzen(it.take(24)) }, Modifier.fillMaxWidth(),
                    label = { Text("Kürzel · $name") }, singleLine = true, enabled = aktiv)
                bild != null && (!aktiv || voll) -> Tintenbild(bild)
                else -> {
                    val zeichnung = bild ?: StiftZeichnung()
                    StiftCard(Modifier.fillMaxSize().testTag("vertrag-zeichnung")
                        .semantics { contentDescription = "Unterschrift · $name" },
                        shape = RectangleShape,
                        colors = CardDefaults.cardColors(containerColor = blattFarben.auswahl, contentColor = blattFarben.text),
                        zeichnung = zeichnung, nurStift = false, stiftFarbe = blattFarben.text, stiftDicke = 2.dp,
                        beiStrich = { strich ->
                            val neu = StiftZeichnung(zeichnung.striche + strich)
                            neu.kodieren()?.let(setzen)
                        }) {
                        Text("Hier unterschreiben", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
    if (voll) Text("Die Unterschrift hat die Höchstzahl von $MAX_STRICHE Strichen erreicht.", color = blattFarben.warnung)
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
    val reihenfolge = if (handelnder == an) leistungen.reversed() else leistungen
    VertragsFreigabe(reihenfolge, true, null, zurueck) { erstes, zweites, fertig ->
        bestaetigen(mapOf(reihenfolge.first().von to erstes, reihenfolge.last().von to requireNotNull(zweites)))
        fertig(true)
    }
}

@Composable
internal fun VertragsPruefung(
    angebot: SpielAktion.HandelsangebotErstellen,
    von: String,
    an: String,
    gemeinsam: Boolean,
    zurueck: () -> Unit,
    konditionen: (Boolean) -> Handelskonditionen? = { null },
    botAnfrage: Boolean = false,
    beiVertrag: MarktAbschluss,
) {
    val leistungen = listOf(
        VertragsLeistung(von, an, angebot.angebotenerGeldbetrag, angebot.angeboteneRohstoffe),
        VertragsLeistung(an, von, angebot.geforderterGeldbetrag, angebot.geforderteRohstoffe),
    )
    VertragsFreigabe(leistungen, gemeinsam, angebot.mindestabnahme, zurueck, konditionen, botAnfrage) { erstes, zweites, fertig ->
        beiVertrag(angebot.copy(kuerzel = erstes), zweites) { erfolgreich ->
            fertig(erfolgreich)
            if (erfolgreich) zurueck()
        }
    }
}

@Composable
private fun VertragsFreigabe(
    leistungen: List<VertragsLeistung>,
    gemeinsam: Boolean,
    minimum: Int?,
    zurueck: () -> Unit,
    konditionen: (Boolean) -> Handelskonditionen? = { null },
    botAnfrage: Boolean = false,
    bestaetigen: (String, String?, (Boolean) -> Unit) -> Unit,
) {
    // Die erste Leistung gehört immer der anbietenden Person, auch beim Kauf.
    var freigabe by rememberSaveable(leistungen, minimum) { mutableStateOf("") }
    var gegenzeichnung by rememberSaveable(leistungen, minimum) { mutableStateOf("") }
    var uebergabe by rememberSaveable(leistungen, minimum) { mutableStateOf(false) }
    var zweite by rememberSaveable(leistungen, minimum) { mutableStateOf(false) }
    var wartet by remember { mutableStateOf(false) }
    var fehlgeschlagen by remember { mutableStateOf(false) }
    val aktuell = if (zweite) 1 else 0
    val name = leistungen[aktuell].von
    val zeichen = if (zweite) gegenzeichnung else freigabe
    val aktion = when {
        botAnfrage -> "Bot anfragen"
        !gemeinsam -> "Zeichnen und anbieten"
        zweite -> "Verbindlich vereinbaren"
        else -> "Zur Gegenzeichnung"
    }
    SpielVollbildDialog(if (uebergabe) "Gerät übergeben" else "Handelsvertrag prüfen",
        { if (!wartet) zurueck() }, mitNavigation = false, darstellung = Darstellung.DOKUMENT, rueckweg = "Entwurf ändern") {
        if (uebergabe) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                SpielTaste("Weiter als $name", Zeichen.Spieler, betont = true) { uebergabe = false }
            }
        } else DokumentBereich({
            val kontext = if (gemeinsam) "Handel" else "Angebot an ${leistungen.first().an}"
            VertragsBlatt("Vertragsentwurf", kontext, leistungen.sortedBy { it.waren.isEmpty() }) {
                if (!botAnfrage) VertragsUnterschriften(leistungen.first().von, leistungen.last().von, aktuell, zeichen, aktiv = !wartet) {
                    if (zweite) gegenzeichnung = it else freigabe = it
                }
            }
        }) {
            if (botAnfrage) Text("Du unterschreibst erst, wenn ${leistungen.first().an} ein Angebot unterzeichnet hat.")
            else Text("Freigabe · $name", style = MaterialTheme.typography.headlineSmall)
            Kennzahl(if (gemeinsam || botAnfrage) "Du gibst" else "Du reservierst", leistungen[aktuell].text)
            Kennzahl("Du erhältst", leistungen[1 - aktuell].text)
            konditionen(zweite)?.Vergleich(leistungen[aktuell], leistungen[1 - aktuell])
            minimum?.let { Kennzahl("Mindestabnahme", "$it Stück") }
            if (gemeinsam) Text("Beide Freigaben werden mit der Urkunde gespeichert. Der vereinbarte Handel bleibt fest im Zugplan.")
            if (fehlgeschlagen) Text("Der Abschluss wurde nicht bestätigt. Bitte prüfe das Angebot.", color = Gold)
            SpielTaste(aktion, Zeichen.Ende, Modifier.fillMaxWidth(),
                betont = true, aktiv = !wartet && (botAnfrage || Vertragszeichen.gueltig(zeichen))) {
                if (wartet) return@SpielTaste
                if (gemeinsam && !zweite) {
                    zweite = true
                    uebergabe = true
                } else {
                    wartet = true
                    fehlgeschlagen = false
                    bestaetigen(freigabe.trim(), gegenzeichnung.trim().takeIf { gemeinsam }) { erfolgreich ->
                        // Bei Erfolg wird das Dokument geschlossen. Bis dahin keinen zweiten Auftrag zulassen.
                        if (!erfolgreich) {
                            fehlgeschlagen = true
                            wartet = false
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SignaturBild(wert: String) {
    val bild = remember(wert) { stiftZeichnung(wert) }
    if (bild != null) Tintenbild(bild)
    else Text(if (wert.isBlank()) "Ohne Kürzel" else "Kürzel · $wert", style = MaterialTheme.typography.titleLarge)
}
