package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal enum class KatalogKnotenRolle { MITTE, VERBRAUCH, ERTRAG, PRODUZENT, NUTZER, UEBERSICHT }

internal data class KatalogKnotenPlatz(
    val schluessel: String,
    val gruppe: KatalogKnotenGruppe,
    val rolle: KatalogKnotenRolle,
    val x: Dp,
    val y: Dp,
    val breite: Dp,
    val hoehe: Dp,
) {
    val modellHoehe: Dp get() = when {
        rolle == KatalogKnotenRolle.MITTE -> hoehe
        gruppe.ziele.first().eintrag.id == "ANLEIHE_ERLOSCHEN" -> hoehe * 0.54f
        else -> hoehe * 0.63f
    }

    fun modellZellen(): List<KatalogModellZelle> {
        val spalten = minOf(3, gruppe.ziele.size)
        val zeilen = (gruppe.ziele.size + spalten - 1) / spalten
        val zellbreite = breite / spalten
        val zellhoehe = modellHoehe / zeilen
        return gruppe.ziele.mapIndexed { index, ziel ->
            val zeile = index / spalten
            val zeilenLaenge = minOf(spalten, gruppe.ziele.size - zeile * spalten)
            KatalogModellZelle(
                ziel,
                x + zellbreite * (index % spalten + 0.5f - zeilenLaenge / 2f),
                y - hoehe / 2 + zellhoehe * (zeile + 0.5f),
                zellbreite, zellhoehe,
            )
        }
    }
}

internal data class KatalogModellZelle(val ziel: KatalogZiel, val x: Dp, val y: Dp, val breite: Dp, val hoehe: Dp)

@Composable
internal fun KatalogModellErsatz(zelle: KatalogModellZelle) {
    Box(
        Modifier.absoluteOffset(zelle.x - zelle.breite / 2, zelle.y - zelle.hoehe / 2)
            .size(zelle.breite, zelle.hoehe),
        contentAlignment = Alignment.Center,
    ) {
        KatalogSymbol(zelle.ziel.eintrag, minOf(zelle.breite, zelle.hoehe) * 0.74f)
    }
}

internal data class KatalogBlickwinkel(val neigung: Float = 32f, val drehung: Float = 328f) {
    fun verschoben(horizontal: Float, vertikal: Float) = KatalogBlickwinkel(
        neigung = (neigung - vertikal * 0.6f).coerceIn(15f, 65f),
        drehung = (drehung + horizontal * 2f).mod(360f),
    )
}

internal class KatalogDrehungen {
    private val knoten = mutableMapOf<String, MutableState<KatalogBlickwinkel>>()

    fun winkel(schluessel: String): MutableState<KatalogBlickwinkel> =
        knoten.getOrPut(schluessel) { mutableStateOf(KatalogBlickwinkel()) }

    companion object {
        val Saver = listSaver<KatalogDrehungen, Any>(
            save = { drehungen ->
                drehungen.knoten.flatMap { (schluessel, zustand) ->
                    val winkel = zustand.value
                    if (winkel == KatalogBlickwinkel()) emptyList() else listOf(schluessel, winkel.neigung, winkel.drehung)
                }
            },
            restore = { werte ->
                KatalogDrehungen().apply {
                    for ((schluessel, neigung, drehung) in werte.chunked(3)) {
                        winkel(schluessel as String).value = KatalogBlickwinkel(neigung as Float, drehung as Float)
                    }
                }
            },
        )
    }
}

@Composable
internal fun KatalogKnotenGraph(
    mitte: KatalogZiel,
    abschnitt: KatalogGraphAbschnitt,
    vorschauHoehe: Dp,
    vergroessern: (() -> Unit)? = null,
    gross: Boolean = false,
    beiKnoten: (KatalogZiel) -> Unit,
) {
    val graph = abschnitt.graph
    val drehungen = rememberSaveable(saver = KatalogDrehungen.Saver) { KatalogDrehungen() }
    val rohstoffSeite = mitte.bereich == KatalogBereich.ROHSTOFFE
    val linksGruppen = (if (rohstoffSeite) graph.produzenten else graph.verbrauch).alsKnotengruppen(mitte)
    val rechtsGruppen = (if (rohstoffSeite) graph.nutzer else graph.ertrag).alsKnotengruppen(mitte)
    val anzahlSeitenKnoten = maxOf(linksGruppen.size, rechtsGruppen.size)
    val graphHoehe = if (gross) maxOf(vorschauHoehe, 124.dp * anzahlSeitenKnoten) else maxOf(
        66.dp * anzahlSeitenKnoten,
        minOf(vorschauHoehe, 96.dp + 46.dp * anzahlSeitenKnoten).coerceAtLeast(136.dp),
    )
    val hintergrund = MaterialTheme.colorScheme.surfaceContainerLow
    val kontur = MaterialTheme.colorScheme.outline

    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)
            .testTag("katalog-graph-${abschnitt.id}"),
        shape = MaterialTheme.shapes.large,
        color = hintergrund,
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(abschnitt.titel, Modifier.weight(1f).padding(12.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium)
                if (vergroessern != null) androidx.compose.material3.TextButton(onClick = vergroessern) {
                    Text("Vergrößern")
                }
            }
            HorizontalDivider()
            BoxWithConstraints(
                Modifier.fillMaxWidth().height(graphHoehe)
                    .testTag("katalog-graph"),
            ) {
                val breite = maxWidth
                val hoehe = maxHeight
                val hatSeiten = anzahlSeitenKnoten > 0
                val mittlereGroesse = if (hatSeiten) {
                    minOf(breite * 0.29f, hoehe * 0.69f)
                } else {
                    minOf(breite * 0.66f, hoehe * 0.84f)
                }
                val zentral = KatalogKnotenPlatz(
                    "mitte", KatalogKnotenGruppe(listOf(mitte)), KatalogKnotenRolle.MITTE, breite / 2, hoehe / 2, mittlereGroesse, mittlereGroesse,
                )
                fun seitenKnoten(gruppen: List<KatalogKnotenGruppe>, rolle: KatalogKnotenRolle, x: Dp): List<KatalogKnotenPlatz> {
                    if (gruppen.isEmpty()) return emptyList()
                    val abstand = minOf(if (gross) 150.dp else 84.dp, hoehe / gruppen.size)
                    val oberkante = (hoehe - abstand * gruppen.size) / 2
                    return gruppen.mapIndexed { index, gruppe ->
                        val ids = gruppe.gemeinsam.joinToString("-") { it.eintrag.id }
                        val schluessel = "graph-${rolle.name.lowercase()}-$ids"
                        KatalogKnotenPlatz(schluessel, gruppe, rolle, x, oberkante + abstand * (index + 0.5f),
                            minOf(breite * 0.29f, 130.dp), abstand - 4.dp)
                    }
                }
                val links = seitenKnoten(
                    linksGruppen, if (rohstoffSeite) KatalogKnotenRolle.PRODUZENT else KatalogKnotenRolle.VERBRAUCH,
                    breite * 0.16f,
                )
                val rechts = seitenKnoten(
                    rechtsGruppen, if (rohstoffSeite) KatalogKnotenRolle.NUTZER else KatalogKnotenRolle.ERTRAG,
                    breite * 0.84f,
                )
                val knoten = links + zentral + rechts
                val inspektion = LocalInspectionMode.current
                if (inspektion) {
                    for (platz in knoten) for (zelle in platz.modellZellen()) KatalogModellErsatz(zelle)
                } else if (hoehe > 0.dp && breite > 0.dp) {
                    KatalogModellVorschau(knoten, drehungen, breite, hoehe, hintergrund, Modifier.matchParentSize())
                }

                Canvas(Modifier.matchParentSize()) {
                    val strich = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
                    fun mitte(platz: KatalogKnotenPlatz) = Offset(platz.x.toPx(), platz.y.toPx())
                    fun pfeil(von: Offset, nach: Offset) {
                        val vektor = nach - von
                        val laenge = vektor.getDistance()
                        if (vektor.x <= 0f || laenge < 1f) return
                        val richtung = vektor / laenge
                        val seite = Offset(-richtung.y, richtung.x)
                        val spitze = minOf(6.dp.toPx(), laenge * 0.25f)
                        drawLine(kontur, von, nach, strich.width, strich.cap)
                        val schaft = nach - richtung * spitze
                        drawPath(Path().apply {
                            moveTo(schaft.x + seite.x * spitze * 0.55f, schaft.y + seite.y * spitze * 0.55f)
                            lineTo(nach.x, nach.y)
                            lineTo(schaft.x - seite.x * spitze * 0.55f, schaft.y - seite.y * spitze * 0.55f)
                        }, kontur, style = strich)
                    }
                    val centrum = mitte(zentral)
                    val radius = zentral.breite.toPx() / 2
                    val puffer = 3.dp.toPx()
                    for (platz in links) {
                        val start = mitte(platz) + Offset(platz.breite.toPx() / 2 + puffer, 0f)
                        pfeil(start, Offset(centrum.x - radius - puffer, centrum.y + (start.y - centrum.y) * 0.18f))
                    }
                    for (platz in rechts) {
                        val ende = mitte(platz) - Offset(platz.breite.toPx() / 2 + puffer, 0f)
                        pfeil(Offset(centrum.x + radius + puffer, centrum.y + (ende.y - centrum.y) * 0.18f), ende)
                    }
                    for (platz in knoten) {
                        val groesse = Size(platz.breite.toPx(), platz.hoehe.toPx())
                        drawRoundRect(kontur, mitte(platz) - Offset(groesse.width / 2, groesse.height / 2),
                            groesse, CornerRadius(8.dp.toPx()), style = strich)
                    }
                }

                for (platz in knoten) {
                    val gruppe = platz.gruppe
                    val istMitte = platz.rolle == KatalogKnotenRolle.MITTE
                    val winkel = drehungen.winkel(platz.schluessel)
                    val einzigesZiel = gruppe.gemeinsam.singleOrNull()
                    fun Modifier.oeffnet(ziel: KatalogZiel) =
                        clickable(role = Role.Button, onClickLabel = "${ziel.eintrag.titel} im Katalog öffnen") {
                            beiKnoten(ziel)
                        }

                    val zielModifier = Modifier.testTag(platz.schluessel).pointerInput(winkel) {
                        detectDragGestures { change, delta ->
                            change.consume()
                            winkel.value = winkel.value.verschoben(delta.x / density, delta.y / density)
                        }
                    }
                    val navigation = if (!istMitte && einzigesZiel?.eintrag?.verlinkbar == true) {
                        Modifier.oeffnet(einzigesZiel)
                    } else Modifier
                    Box(
                        Modifier.absoluteOffset(platz.x - platz.breite / 2, platz.y - platz.hoehe / 2)
                            .size(platz.breite, platz.hoehe)
                            .then(zielModifier).then(navigation),
                    ) {
                        if (!istMitte) {
                            if (einzigesZiel == null) {
                                Row(Modifier.fillMaxSize()) {
                                    for (ziel in gruppe.gemeinsam) {
                                        Box(
                                            Modifier.weight(1f).fillMaxHeight()
                                                .testTag("${platz.schluessel}-${ziel.eintrag.id}")
                                                .semantics { contentDescription = ziel.eintrag.titel }
                                                .oeffnet(ziel),
                                        )
                                    }
                                }
                            }
                            Text(
                                gruppe.titel,
                                Modifier.align(Alignment.BottomCenter).padding(horizontal = 2.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                textAlign = TextAlign.Center,
                                maxLines = if (einzigesZiel?.eintrag?.verlinkbar == false) 2 else 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        } else if (inspektion) {
                            Box(Modifier.fillMaxSize().semantics { contentDescription = "3D-Modell von ${gruppe.titel}" })
                        }
                    }
                }
            }
            abschnitt.hinweis?.let { hinweis ->
                Text(
                    hinweis, Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
