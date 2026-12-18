package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.planung.Laufgrenze
import de.teutonstudio.zentralbank.fachlogik.planung.Bereichsauftrag
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.rememberSpielIcon
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.rohstoffIconPfad
import de.teutonstudio.zentralbank.schnittstelle.theme.*
import kotlin.math.roundToInt
import de.teutonstudio.zentralbank.spielui.planName
import androidx.compose.ui.graphics.Color

internal val LocalAutomatik = compositionLocalOf<((Bereichsauftrag) -> Unit)?> { null }
internal val LocalVerarbeitung = compositionLocalOf<List<Laufgrenze>?> { null }

internal data class GebaeudeAnker(val mitte: Offset, val radius: Float)

internal fun Laufgrenze.rest() = (maximum - benutzt).coerceAtLeast(0)

/** Ein Rezept entspricht genau einer Schaltfläche, auch bei mehreren Zutaten. */
@Composable
private fun LaufAnzeige(grenze: Laufgrenze, aktionen: List<SpielAktion.VerarbeitungAusfuehren>,
    ausfuehren: (SpielAktion) -> Unit) {
    val rest = grenze.rest()
    val umstellen = LocalAutomatik.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        val einzelnesRezept = grenze.typ.rezepte.singleOrNull()
        val lauf = aktionen.firstOrNull { einzelnesRezept != null && it.zutat == einzelnesRezept.zutat && it.laeufe == 1 }
        // Bei genau einem Rezept ist auch die Restzahl ein eindeutiges Klickziel.
        val zahl = if (lauf == null || rest == 0) Modifier else Modifier.clickable { ausfuehren(lauf) }
        Box(zahl.fillMaxHeight().weight(1f).alpha(if (rest == 0) .6f else 1f), contentAlignment = Alignment.Center) {
            Text("${rest}×", style = MaterialTheme.typography.titleMedium, color = Gold, maxLines = 1)
        }
        for (rezept in grenze.typ.rezepte) {
            val aktion = aktionen.firstOrNull { it.zutat == rezept.zutat && it.laeufe == 1 }
            val aktiv = rest > 0 && aktion != null
            val verbrauch = rezept.verbrauch.entries.joinToString(" und ") { "${it.value} ${it.key.kartenName()}" }
            Row(Modifier.height(48.dp).widthIn(min = 48.dp)
                .testTag("rezept:${grenze.feld}:${rezept.zutat ?: grenze.typ}")
                .semantics { contentDescription = "$verbrauch verarbeiten, $rest Läufe übrig" }
                .clickable(enabled = aktiv) { aktion?.let(ausfuehren) }
                .background(Elfenbein.copy(alpha = if (aktiv) .13f else .04f)),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                rezept.verbrauch.entries.forEachIndexed { index, (ware, n) ->
                    if (index != 0) Text("+")
                    if (n > 1) Text("$n", style = MaterialTheme.typography.labelSmall)
                    Image(rememberSpielIcon(ware.rohstoffIconPfad(), 32.dp), null, Modifier.size(32.dp))
                }
            }
            if (grenze.typ.rezepte.size > 1 && rezept != grenze.typ.rezepte.last()) {
                VerticalDivider(Modifier.height(34.dp), color = Gold)
            }
        }
        if (umstellen != null) {
            Box(Modifier.size(50.dp).testTag("automatik:${grenze.feld}")
                .semantics { contentDescription = "Automatisch verarbeiten" }
                .toggleable(grenze.automatik, role = Role.Switch) { aktiv ->
                    val art = if (aktiv) Bereichsauftrag.Art.AUTOMATIK_AN else Bereichsauftrag.Art.AUTOMATIK_AUS
                    umstellen(Bereichsauftrag(art, betrieb = AutomatikBetrieb(grenze.feld, grenze.typ)))
                }.background(if (grenze.automatik) Gold else Tannengruen),
                contentAlignment = Alignment.Center) {
                Text("Auto", color = if (grenze.automatik) Tannengruen else Elfenbein,
                    style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
        }
    }
}

/** Erst oberhalb, dann seitlich versetzt platzieren. Die Linie hält die Zuordnung beim Zoomen sichtbar. */
internal fun anzeigeRechteck(anker: GebaeudeAnker, raum: Rect, groesse: Size, abstand: Float,
    belegt: List<Rect>): Rect {
    val breite = groesse.width
    val hoehe = groesse.height
    val oben = anker.mitte.y - anker.radius - hoehe - abstand
    val unten = anker.mitte.y + anker.radius + abstand
    fun rect(x: Float, y: Float) = Rect(Offset(
        (x - breite / 2).coerceIn(raum.left, maxOf(raum.left, raum.right - breite)),
        y.coerceIn(raum.top, maxOf(raum.top, raum.bottom - hoehe))), groesse)
    val x = anker.mitte.x
    val y = if (oben >= raum.top) oben else unten
    val kandidaten = listOf(rect(x, y), rect(x, if (y == oben) unten else oben),
        rect(x - breite - abstand, y), rect(x + breite + abstand, y),
        rect(x, y - hoehe - abstand), rect(x, unten + hoehe + abstand))
    fun frei(r: Rect) = !r.contains(anker.mitte) && belegt.none { it.overlaps(r) }
    kandidaten.firstOrNull(::frei)?.let { return it }
    // Bei dicht bebauten Orten außerhalb der bevorzugten Plätze weitersuchen.
    val schrittX = breite + abstand
    val schrittY = hoehe + abstand
    val spalten = (raum.width / schrittX).toInt() + 1
    val zeilen = (raum.height / schrittY).toInt() + 1
    for (ring in 1..maxOf(spalten, zeilen)) {
        for (dy in -minOf(ring, zeilen)..minOf(ring, zeilen)) {
            for (dx in -minOf(ring, spalten)..minOf(ring, spalten)) {
                if (maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)) != ring) continue
                val r = rect(x + dx * schrittX, y + dy * schrittY)
                if (frei(r)) return r
            }
        }
    }
    return kandidaten.first()
}

@Composable
internal fun GebaeudeAnzeigen(
    anker: State<Map<KartenOrt, GebaeudeAnker>>, freiraum: PaddingValues,
    grenzen: Map<KartenOrt, Laufgrenze>, karten: Map<KartenOrt, Weltkarte>,
    namen: Map<KartenOrt.Ecke, Pair<String, Color>>,
    aktionen: List<SpielAktion>, ausfuehren: (SpielAktion) -> Unit,
    beiKarte: (KartenOrt) -> Boolean, katalog: (de.teutonstudio.zentralbank.schnittstelle.ausgabe.KatalogZiel) -> Unit,
    modifier: Modifier,
) {
    val arten = remember(grenzen) { grenzen.values.map { it.typ }.distinct().sortedBy { it.planName() } }
    val verborgen = remember { mutableStateListOf<BauteilTyp>() }
    var offen by remember { mutableStateOf(false) }
    val laeufe = remember(aktionen) { aktionen.filterIsInstance<SpielAktion.VerarbeitungAusfuehren>().groupBy { it.feld } }
    var details by remember { mutableStateOf<KartenOrt?>(null) }
    val dichte = LocalDensity.current
    BoxWithConstraints(modifier) {
        val raum = with(dichte) { Rect(4.dp.toPx(), freiraum.calculateTopPadding().toPx() + 4.dp.toPx(),
            constraints.maxWidth - 4.dp.toPx(), constraints.maxHeight - freiraum.calculateBottomPadding().toPx() - 4.dp.toPx()) }
        val belegt = mutableListOf<Rect>()
        val linien = mutableListOf<Pair<Offset, Offset>>()
        Canvas(Modifier.matchParentSize()) {
            for ((von, nach) in linien) {
                drawLine(Tannengruen, von, nach, 3.dp.toPx())
                drawLine(Gold, von, nach, 1.dp.toPx())
            }
        }
        for ((ort, beschriftung) in namen) {
            val punkt = anker.value[ort] ?: continue
            if (!raum.contains(punkt.mitte)) continue
            val (name, farbe) = beschriftung
            val r = with(dichte) { anzeigeRechteck(punkt, raum, Size(144.dp.toPx(), 28.dp.toPx()), 4.dp.toPx(), belegt) }
            belegt += r
            val pos = IntOffset(r.left.roundToInt(), r.top.roundToInt())
            Box(Modifier.offset { pos }.width(144.dp), contentAlignment = Alignment.Center) {
                Row(Modifier.background(Tannengruen, RoundedCornerShape(8.dp))
                    .border(1.dp, farbe, RoundedCornerShape(8.dp)).padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).background(farbe, RoundedCornerShape(3.dp)))
                    Text(name, Modifier.padding(start = 5.dp), color = Elfenbein, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        if (arten.isNotEmpty()) {
            Box(Modifier.align(Alignment.CenterEnd).padding(end = 8.dp).zIndex(1f)) {
                FilledTonalButton(onClick = { offen = true }) { Text("Anzeigen · ${arten.count { it !in verborgen }}/${arten.size}") }
                DropdownMenu(expanded = offen, onDismissRequest = { offen = false }) {
                    for (art in arten) DropdownMenuItem(text = { Text(art.planName()) },
                        leadingIcon = { Checkbox(art !in verborgen, onCheckedChange = null) },
                        onClick = { if (!verborgen.remove(art)) verborgen.add(art) })
                }
            }
        }
        for ((ort, punkt) in anker.value) {
            if (!raum.contains(punkt.mitte)) continue
            val grenze = grenzen[ort]
            if (grenze != null && grenze.typ in verborgen) continue
            val karte = karten[ort]?.inhalt
            if (grenze == null && karte == null) continue
            val breite = if (grenze == null) 118.dp else
                (if (grenze.typ.rezepte.size > 1) 146.dp else if (grenze.typ.verbrauch.size > 1) 124.dp else 94.dp) +
                    (if (LocalAutomatik.current == null) 0.dp else 50.dp)
            val hoehe = if (grenze == null) 38.dp else 50.dp
            val r = with(dichte) { anzeigeRechteck(punkt, raum, Size(breite.toPx(), hoehe.toPx()), 6.dp.toPx(), belegt) }
            belegt += r
            linien += punkt.mitte to r.center
            key(ort) {
                Surface(Modifier.offset { IntOffset(r.left.roundToInt(), r.top.roundToInt()) }.size(breite, hoehe),
                    shape = RoundedCornerShape(10.dp), color = Tannengruen, contentColor = Elfenbein,
                    border = BorderStroke(1.dp, Gold), shadowElevation = 3.dp) {
                    if (grenze != null) {
                        LaufAnzeige(grenze, laeufe[grenze.feld].orEmpty(), ausfuehren)
                    } else if (karte != null) {
                        Column(Modifier.fillMaxSize().testTag("karteninfo:$ort")
                            .clickable { if (!beiKarte(ort)) details = ort }.padding(horizontal = 5.dp),
                            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(karte.titel, style = MaterialTheme.typography.labelMedium, maxLines = 1,
                                overflow = TextOverflow.Ellipsis)
                            if (karte.status.isNotBlank()) Text(karte.status, color = Gold,
                                style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
    details?.let { ort ->
        val inhalt = karten[ort]?.inhalt ?: return@let
        val context = LocalContext.current
        val bild = remember(inhalt, context) { inhalt.zeichneWeltkarte(context, inhalt.texturHoehe).asImageBitmap() }
        SpielHinweis(onDismissRequest = { details = null }, text = {
            Image(bild, inhalt.titel, Modifier.fillMaxWidth().aspectRatio(bild.width.toFloat() / bild.height))
        }, confirmButton = { TextButton(onClick = { details = null }) { Text("Schließen") } },
            dismissButton = { inhalt.katalog?.let { ziel ->
                TextButton(onClick = { details = null; katalog(ziel) }) { Text("Katalog") }
            } })
    }
}
