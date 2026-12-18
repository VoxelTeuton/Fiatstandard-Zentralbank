package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.auswertung.LagerOrtBestand
import de.teutonstudio.zentralbank.fachlogik.auswertung.MarktAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.*
import de.teutonstudio.zentralbank.schnittstelle.theme.*
import de.teutonstudio.zentralbank.spielbrett.SpielbrettModellAsset
import de.teutonstudio.zentralbank.spielbrett.SpielbrettModellNode
import io.github.sceneview.math.Position
import io.github.sceneview.math.Rotation
import io.github.sceneview.math.Scale
import io.github.sceneview.math.Size
import kotlin.math.hypot

@Composable
internal fun LagerMarktwert(lager: LagerOrtBestand, marktpreise: Map<Rohstoff, Geld>) {
    val wert = remember(lager.bestand, marktpreise) {
        MarktAuswertung.lagerBewertung(lager.bestand, marktpreise)
    }
    val text = when {
        wert.vollstaendig -> "Marktwert · ${wert.bekannterWert.zuMarkString()}"
        wert.bekannterWert.istNull() -> "Marktwert unbekannt"
        else -> "Marktwert · ${wert.bekannterWert.zuMarkString()} (Teilwert)"
    }
    Text(text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
}

@Composable
internal fun LagerBestand(bestand: Map<Rohstoff, Int>) {
    if (bestand.values.none { it > 0 }) {
        Text("Lager leer")
        return
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (art in Rohstoff.entries) {
            val n = bestand[art] ?: continue
            if (n <= 0) continue
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Image(rememberSpielIcon(art.rohstoffIconPfad(), 36.dp), null,
                    Modifier.size(36.dp).testTag("lager-icon:${art.name}"))
                Text("$n ${art.lagerName()}", style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

/** Auch bei noch nicht aufgelöstem Überschuss nur so viele Modelle wie Stellplätze anlegen. */
internal fun LagerOrtBestand.stellplaetze(): List<Rohstoff> = buildList {
    for (art in Rohstoff.entries) {
        val n = bestand[art] ?: continue
        repeat(n.coerceIn(0, kapazitaet - size)) { add(art) }
    }
}

@Composable
internal fun LagerAnsicht(
    lager: List<LagerOrtBestand>, auswahl: KartenOrt?, marktpreise: Map<Rohstoff, Geld>,
    nachPlan: Boolean, ueberhang: Long,
    wechseln: (KartenOrt) -> Unit,
) {
    val index = lager.indexOfFirst { it.ort == auswahl }.coerceAtLeast(0)
    val depot = lager.getOrNull(index) ?: return
    val belegt = depot.bestand.values.sumOf { it.toLong() }
    BlattBereich { mass ->
        Leseblatt(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { wechseln(lager[(index - 1).mod(lager.size)].ort) }, enabled = lager.size > 1,
                    modifier = Modifier.semantics { contentDescription = "Vorheriges Lager" }) {
                    Symbol(Zeichen.Zurueck)
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${index + 1} / ${lager.size} · ${depot.ort.lagerTitel()}",
                        textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
                    Text("$belegt / ${depot.kapazitaet} Einheiten · " +
                        if (depot.angeschlossen) "Angeschlossen" else "Abgetrennt",
                        style = MaterialTheme.typography.bodyMedium)
                    LagerMarktwert(depot, marktpreise)
                }
                IconButton(onClick = { wechseln(lager[(index + 1) % lager.size].ort) }, enabled = lager.size > 1,
                    modifier = Modifier.semantics { contentDescription = "Nächstes Lager" }) {
                    Symbol(Zeichen.Pfeil)
                }
            }
            LinearProgressIndicator(progress = { (belegt.toFloat() / depot.kapazitaet.coerceAtLeast(1)).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(), color = blattFarben.messing, trackColor = blattFarben.auswahl)
            val bestand: @Composable (Modifier) -> Unit = { platz ->
                Column(platz.verticalScroll(rememberScrollState()).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val titel = if (nachPlan) "Nach Zugplan" else "Bestand"
                    Text("$titel · ${depot.frei} frei", style = MaterialTheme.typography.titleLarge)
                    if (nachPlan && ueberhang > 0) Text("Insgesamt ohne Lagerplatz im Zugplan: $ueberhang")
                    LagerBestand(depot.bestand)
                    if (belegt > depot.kapazitaet) Text("${belegt - depot.kapazitaet} Einheiten über der Kapazität")
                    Text("Ein Modell je belegtem Platz. Zum Drehen ziehen, mit zwei Fingern zoomen.",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
            // Filament darf beim Ortswechsel keine Instanzen der vorherigen Stellplätze übernehmen.
            val szene: @Composable (Modifier) -> Unit = { platz ->
                key(depot.ort) { LagerSzene(depot, platz) }
            }
            if (mass.spalten) Row(Modifier.fillMaxSize()) {
                szene(Modifier.weight(1f).fillMaxHeight())
                VerticalDivider()
                bestand(Modifier.width(mass.seite))
            } else {
                szene(Modifier.weight(1.6f).fillMaxWidth())
                HorizontalDivider()
                bestand(Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
}

@Composable
private fun LagerSzene(depot: LagerOrtBestand, modifier: Modifier) {
    val haupt = depot.ort is KartenOrt.Ecke
    val haus = if (haupt) SpielbrettModellAsset.HAUPTBAHNHOF else SpielbrettModellAsset.LAGER
    val waren = remember(depot) { depot.stellplaetze().map { SpielbrettModellAsset.fuerRohstoff(it) } }
    val assets = remember(haus, waren) { waren.toSet() + haus }
    var winkel by rememberSaveable { mutableFloatStateOf(-18f) }
    var neigung by rememberSaveable { mutableFloatStateOf(49f) }
    var zoom by rememberSaveable { mutableFloatStateOf(1f) }
    BoxWithConstraints(modifier.clipToBounds().testTag("lager-szene").pointerInput(Unit) {
        detectTransformGestures { _, versatz, faktor, drehung ->
            winkel = (winkel + versatz.x / density * .5f + drehung).mod(360f)
            neigung = (neigung - versatz.y / density * .3f).coerceIn(18f, 80f)
            zoom = (zoom * faktor).coerceIn(.75f, 2.6f)
        }
    }) {
        if (maxWidth <= 0.dp || maxHeight <= 0.dp || LocalInspectionMode.current) return@BoxWithConstraints
        val spalten = if (haupt) 10 else 8
        val zeilen = (depot.kapazitaet + spalten - 1) / spalten
        val breite = spalten + .5f
        val tiefe = zeilen + 3f
        val skala = 1.94f * minOf(1f, maxWidth / maxHeight) / hypot(breite, tiefe)
        ModellSzene(assets, maxWidth, maxHeight, Modifier.matchParentSize(), darstellung = { modelle ->
            val boden = remember(materialLoader) { materialLoader.createColorInstance(Color(0xFF526366)) }
            val frei = remember(materialLoader) { materialLoader.createColorInstance(Color(0xFF879697)) }
            val palette = remember(materialLoader) { materialLoader.createColorInstance(Color(0xFFCA9C62)) }
            Node(rotation = Rotation(x = neigung), scale = Scale(skala * zoom)) {
                Node(rotation = Rotation(y = winkel)) {
                    CubeNode(size = Size(breite, .26f, tiefe), position = Position(y = -.18f), materialInstance = boden)
                    key(haus) {
                        SpielbrettModellNode(modelle, haus, Position(0f, -.05f, 1.25f - tiefe / 2),
                            scale = Scale(1.8f), farbe = Color(0xFF34655C))
                    }
                    repeat(depot.kapazitaet) { i ->
                        val x = i % spalten - (spalten - 1) / 2f
                        val z = i / spalten - (zeilen - 1) / 2f + 1.2f
                        val ware = waren.getOrNull(i)
                        CubeNode(size = Size(.92f, .1f, .92f), position = Position(x, 0f, z),
                            materialInstance = if (ware == null) frei else palette)
                        if (ware != null) key(i, ware) {
                            val faktor = .83f / maxOf(ware.breite, ware.tiefe, ware.hoehe)
                            SpielbrettModellNode(modelle, ware, Position(x, .05f, z), scale = Scale(faktor))
                        }
                    }
                }
            }
        }, vordergrund = { modelle, bereit ->
            when {
                !bereit -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                assets.any { !modelle.verfuegbar(it) } -> Text("Einzelne 3D-Modelle fehlen.", Modifier.align(Alignment.TopCenter))
                else -> Box(Modifier.matchParentSize().semantics { contentDescription = "3D-Ansicht ${depot.ort.lagerTitel()}" })
            }
        })
        IconButton(onClick = { neigung = 49f; winkel = -18f; zoom = 1f },
            modifier = Modifier.align(Alignment.TopEnd).semantics { contentDescription = "Lageransicht zurücksetzen" }) {
            Symbol(Zeichen.LinksDrehen)
        }
    }
}
