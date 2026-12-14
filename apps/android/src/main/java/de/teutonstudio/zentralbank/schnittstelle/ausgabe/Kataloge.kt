package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import de.teutonstudio.zentralbank.daten.zuordnung.zuRohstoffe
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff

@Composable
internal fun KatalogSchaltflaeche() {
    var offen by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { offen = true }) { Text("Kataloge") }
    if (offen) KatalogDialog { offen = false }
}

@Composable
internal fun KatalogDialog(rohstoff: Rohstoff? = null, startZiel: KatalogZiel? = null, beiSchliessen: () -> Unit) {
    val zustand = rememberSaveableStateHolder()
    Dialog(
        onDismissRequest = beiSchliessen,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Kataloge", Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = beiSchliessen) { Text("Schließen") }
                }
                zustand.SaveableStateProvider("kataloge") {
                    KatalogInhalt(Modifier.weight(1f), rohstoff, startZiel)
                }
            }
        }
    }
}

@Composable
internal fun KatalogInhalt(modifier: Modifier = Modifier, rohstoff: Rohstoff? = null, startZiel: KatalogZiel? = null) {
    val startId = startZiel?.eintrag?.id
    val startBereich = startZiel?.bereich ?: if (rohstoff == null) KatalogBereich.WIRTSCHAFT else KatalogBereich.ROHSTOFFE
    var bereich by rememberSaveable(rohstoff, startBereich, startId) {
        mutableStateOf(startBereich)
    }
    var auswahl by rememberSaveable(rohstoff, startBereich, startId) {
        mutableStateOf(ArrayList(KatalogBereich.entries.map {
            when {
                it == startBereich && startId != null -> startId
                it == KatalogBereich.ROHSTOFFE && rohstoff != null -> rohstoff.name
                else -> it.eintraege().first().id
            }
        }))
    }
    val zustand = rememberSaveableStateHolder()
    var suche by rememberSaveable { mutableStateOf("") }
    var suchAuswahl by rememberSaveable(suche) { mutableStateOf<String?>(null) }
    val eintraege = remember(bereich, suche) {
        val begriff = suche.trim()
        if (begriff.isEmpty()) bereich.eintraege()
        else bereich.eintraege().filter { it.passtZu(begriff) }.sortedBy {
            when {
                it.titel.equals(begriff, ignoreCase = true) -> 0
                it.titel.contains(begriff, ignoreCase = true) -> 1
                else -> 2
            }
        }
    }
    var verlauf by rememberSaveable(rohstoff, startBereich, startId) { mutableStateOf(arrayListOf<String>()) }

    fun waehlen(ziel: KatalogZiel) {
        auswahl = ArrayList(KatalogBereich.entries.map { option ->
            if (option == ziel.bereich) ziel.eintrag.id
            else auswahl.getOrNull(option.ordinal) ?: option.eintraege().first().id
        })
        if (!ziel.eintrag.passtZu(suche)) suche = ""
        suchAuswahl = ziel.eintrag.id
        bereich = ziel.bereich
    }

    fun zurueck() {
        val zuletzt = verlauf.lastOrNull() ?: return
        verlauf = ArrayList(verlauf.dropLast(1))
        val vorherigerBereich = KatalogBereich.valueOf(zuletzt.substringBefore(':'))
        val vorherigerEintrag = vorherigerBereich.eintraege().firstOrNull { it.id == zuletzt.substringAfter(':') }
        if (vorherigerEintrag != null) waehlen(KatalogZiel(vorherigerBereich, vorherigerEintrag))
    }

    BackHandler(enabled = verlauf.isNotEmpty(), onBack = ::zurueck)

    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            KatalogBereich.entries.forEach { option ->
                val aktiv = option == bereich
                val tabPosition = remember { BringIntoViewRequester() }
                LaunchedEffect(aktiv) { if (aktiv) tabPosition.bringIntoView() }
                val farben = MaterialTheme.colorScheme
                Surface(
                    color = if (aktiv) farben.primaryContainer else Color.Transparent,
                    contentColor = if (aktiv) farben.onPrimaryContainer else farben.onSurface,
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Box(
                        Modifier.selectable(selected = aktiv, role = Role.Tab, onClick = { bereich = option })
                            .bringIntoViewRequester(tabPosition)
                            .heightIn(min = 48.dp).padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(option.titel, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        OutlinedTextField(
            suche, { suche = it }, Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
            label = { Text("Im Regelbuch suchen") }, singleLine = true,
            trailingIcon = if (suche.isEmpty()) null else {
                { TextButton(onClick = { suche = "" }) { Text("Leeren") } }
            },
        )
        HorizontalDivider()
        if (eintraege.isEmpty()) {
            Text("Keine Treffer in ${bereich.titel}. Wechsle den Bereich oder ändere den Suchbegriff.", Modifier.padding(16.dp))
            return@Column
        }
        val auswahlId = if (suche.isBlank()) auswahl.getOrNull(bereich.ordinal) else suchAuswahl
        val gewaehlt = eintraege.firstOrNull { it.id == auswahlId } ?: eintraege.first()
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val kompakt = maxWidth < 560.dp
            val breite = if (kompakt) (maxWidth * 0.30f).coerceIn(80.dp, 136.dp) else 208.dp
            val vorschauHoehe = (maxHeight * 0.54f).coerceIn(156.dp, 300.dp)
            Row(Modifier.fillMaxSize()) {
                zustand.SaveableStateProvider("liste-${bereich.name}") {
                    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
                        val listenStand = rememberLazyListState(eintraege.indexOf(gewaehlt))
                        LaunchedEffect(gewaehlt.id, suche) {
                            if (listenStand.layoutInfo.visibleItemsInfo.none { it.key == gewaehlt.id }) {
                                listenStand.scrollToItem(eintraege.indexOf(gewaehlt))
                            }
                        }
                        LazyColumn(
                            Modifier.width(breite).fillMaxHeight().selectableGroup()
                                .testTag("katalog-liste"),
                            contentPadding = PaddingValues(6.dp),
                            state = listenStand,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            items(eintraege, key = { it.id }) { eintrag ->
                                KatalogListenEintrag(eintrag, eintrag == gewaehlt, kompakt) {
                                    waehlen(KatalogZiel(bereich, eintrag))
                                }
                            }
                        }
                    }
                }
                VerticalDivider()
                Box(Modifier.weight(1f).fillMaxHeight().testTag("katalog-detail")) {
                    zustand.SaveableStateProvider("detail-${bereich.name}-${gewaehlt.id}") {
                        val ziel = remember(bereich, gewaehlt) { KatalogZiel(bereich, gewaehlt) }
                        val graphen = remember(ziel) {
                            if (gewaehlt.modell == null) emptyList() else ziel.graphAbschnitte()
                        }
                        Column(Modifier.fillMaxSize()) {
                            if (verlauf.isNotEmpty()) {
                                TextButton(onClick = ::zurueck, modifier = Modifier.testTag("graph-zurueck")) {
                                    Text("Zurück")
                                }
                            }
                            if (graphen.isEmpty()) {
                                KatalogDetail(
                                    gewaehlt, Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                                )
                            } else {
                                LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("katalog-detail-liste")) {
                                    item(key = "titel") {
                                        Text(
                                            gewaehlt.titel,
                                            Modifier.padding(horizontal = 14.dp, vertical = 8.dp).semantics { heading() },
                                            style = MaterialTheme.typography.titleLarge,
                                        )
                                    }
                                    items(graphen, key = { it.id }) { abschnitt ->
                                        KatalogKnotenGraph(ziel, abschnitt, vorschauHoehe) { knoten ->
                                            verlauf = ArrayList(verlauf + "${bereich.name}:${gewaehlt.id}")
                                            waehlen(knoten)
                                        }
                                    }
                                    item(key = "angaben") { KatalogDetail(gewaehlt, Modifier.fillMaxWidth()) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KatalogListenEintrag(
    eintrag: KatalogEintrag,
    aktiv: Boolean,
    kompakt: Boolean,
    beiKlick: () -> Unit,
) {
    val farben = MaterialTheme.colorScheme
    Surface(
        color = if (aktiv) farben.secondaryContainer else Color.Transparent,
        contentColor = if (aktiv) farben.onSecondaryContainer else farben.onSurface,
        shape = MaterialTheme.shapes.medium,
    ) {
        val zeile = Modifier.fillMaxWidth().selectable(aktiv, role = Role.RadioButton, onClick = beiKlick)
            .testTag("katalog-eintrag-${eintrag.id}").heightIn(min = 56.dp)
            .padding(horizontal = if (kompakt) 4.dp else 8.dp, vertical = 6.dp)
        if (kompakt) {
            Column(zeile, horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
                KatalogSymbol(eintrag, 30.dp)
                Text(eintrag.kurzTitel, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
            }
        } else {
            Row(zeile, horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                KatalogSymbol(eintrag, 38.dp)
                Text(eintrag.kurzTitel, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun KatalogDetail(eintrag: KatalogEintrag, modifier: Modifier) {
    val farben = MaterialTheme.colorScheme
    Column(
        modifier.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (eintrag.modell == null) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(color = farben.secondaryContainer, shape = MaterialTheme.shapes.medium) {
                    Box(Modifier.padding(6.dp)) { KatalogSymbol(eintrag, 48.dp) }
                }
                Text(eintrag.titel, Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall)
            }
        }

        eintrag.szenario?.let { KatalogSzenarioAnsicht(it) }
        Text(eintrag.beschreibung, style = MaterialTheme.typography.bodyMedium)

        eintrag.rohstoffe.filter { it.art != KatalogRohstoffArt.BAU }.takeIf { it.isNotEmpty() }?.let { gruppen ->
            Text(gruppen.joinToString(" · ") { it.titel }, style = MaterialTheme.typography.labelLarge)
        }
        eintrag.rohstoffe.filter { it.art == KatalogRohstoffArt.BAU }.forEach { rohstoffe ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(rohstoffe.titel, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    rohstoffe.mengen.forEach { (rohstoff, menge) ->
                        Surface(color = farben.surfaceContainer, shape = MaterialTheme.shapes.small) {
                            Row(
                                Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Image(rememberSpielIcon(rohstoff.rohstoffIconPfad(), 18.dp), null,
                                    Modifier.size(18.dp))
                                val name = rohstoff.zuRohstoffe().str.replaceFirstChar(Char::uppercase)
                                Text("$menge $name", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }

        eintrag.angaben.forEach { angabe ->
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(angabe.titel, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
                Text(angabe.text, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
internal fun KatalogSymbol(eintrag: KatalogEintrag, groesse: Dp) {
    val symbol = eintrag.symbol
    if (symbol != null) {
        Image(rememberSpielIcon(symbol, groesse), null, Modifier.size(groesse))
    } else {
        val farbe = LocalContentColor.current
        Canvas(Modifier.size(groesse)) {
            zeichneKatalogSymbol(requireNotNull(eintrag.piktogramm), farbe, center, size.minDimension)
        }
    }
}

internal fun DrawScope.zeichneKatalogSymbol(symbol: KatalogPiktogramm, farbe: Color, mitte: Offset, seite: Float) {
    val start = mitte - Offset(seite / 2f, seite / 2f)
    fun punkt(x: Float, y: Float) = start + Offset(seite * x, seite * y)
    fun balken(x: Float, y: Float, breite: Float, hoehe: Float) {
        drawRoundRect(farbe, punkt(x, y), Size(seite * breite, seite * hoehe), CornerRadius(seite * 0.04f))
    }
    fun linie(x1: Float, y1: Float, x2: Float, y2: Float) {
        drawLine(farbe, punkt(x1, y1), punkt(x2, y2), seite * 0.07f, StrokeCap.Round)
    }
    fun flaeche(vararg ecken: Pair<Float, Float>) {
        val pfad = Path().apply {
            val erster = punkt(ecken.first().first, ecken.first().second)
            moveTo(erster.x, erster.y)
            ecken.drop(1).forEach { (x, y) ->
                val ecke = punkt(x, y)
                lineTo(ecke.x, ecke.y)
            }
            close()
        }
        drawPath(pfad, farbe)
    }
    when (symbol) {
        KatalogPiktogramm.BAHNHOF -> {
            flaeche(0.12f to 0.42f, 0.5f to 0.14f, 0.88f to 0.42f)
            balken(0.20f, 0.47f, 0.15f, 0.27f)
            balken(0.425f, 0.47f, 0.15f, 0.27f)
            balken(0.65f, 0.47f, 0.15f, 0.27f)
            balken(0.12f, 0.78f, 0.76f, 0.08f)
        }
        KatalogPiktogramm.FISCH -> {
            drawOval(farbe, punkt(0.26f, 0.30f), Size(0.60f * seite, 0.40f * seite))
            flaeche(0.12f to 0.29f, 0.39f to 0.5f, 0.12f to 0.71f)
        }
        KatalogPiktogramm.BOHRINSEL -> {
            balken(0.13f, 0.55f, 0.74f, 0.13f)
            linie(0.33f, 0.68f, 0.27f, 0.86f)
            linie(0.67f, 0.68f, 0.73f, 0.86f)
            linie(0.36f, 0.55f, 0.53f, 0.14f)
            linie(0.53f, 0.14f, 0.69f, 0.55f)
            linie(0.45f, 0.39f, 0.62f, 0.39f)
        }
        KatalogPiktogramm.PANZER -> {
            balken(0.08f, 0.59f, 0.82f, 0.21f)
            balken(0.28f, 0.34f, 0.43f, 0.20f)
            linie(0.66f, 0.40f, 0.94f, 0.35f)
        }
        KatalogPiktogramm.KRIEGSSCHIFF -> {
            flaeche(0.08f to 0.57f, 0.94f to 0.57f, 0.72f to 0.80f, 0.23f to 0.80f)
            balken(0.31f, 0.40f, 0.35f, 0.12f)
            linie(0.47f, 0.40f, 0.47f, 0.19f)
            linie(0.47f, 0.21f, 0.64f, 0.21f)
        }
        KatalogPiktogramm.BELAGERUNG -> {
            flaeche(0.18f to 0.73f, 0.18f to 0.43f, 0.36f to 0.50f, 0.44f to 0.28f,
                0.60f to 0.43f, 0.78f to 0.33f, 0.83f to 0.73f)
            balken(0.12f, 0.78f, 0.76f, 0.08f)
        }
        KatalogPiktogramm.MARK -> {
            drawRoundRect(farbe, punkt(0.10f, 0.28f), Size(seite * 0.75f, seite * 0.48f),
                CornerRadius(seite * 0.05f), style = Stroke(seite * 0.06f))
            linie(0.23f, 0.16f, 0.93f, 0.16f)
            linie(0.93f, 0.16f, 0.93f, 0.57f)
            drawCircle(farbe, seite * 0.105f, punkt(0.475f, 0.52f))
        }
        KatalogPiktogramm.ANLEIHE -> {
            drawRoundRect(farbe, punkt(0.23f, 0.11f), Size(seite * 0.54f, seite * 0.78f),
                CornerRadius(seite * 0.05f), style = Stroke(seite * 0.06f))
            linie(0.35f, 0.29f, 0.65f, 0.29f)
            linie(0.35f, 0.44f, 0.65f, 0.44f)
            drawCircle(farbe, seite * 0.11f, punkt(0.58f, 0.67f))
        }
        KatalogPiktogramm.TRENNUNG -> {
            linie(0.10f, 0.53f, 0.33f, 0.53f)
            linie(0.67f, 0.53f, 0.90f, 0.53f)
            linie(0.39f, 0.33f, 0.61f, 0.71f)
            linie(0.61f, 0.33f, 0.39f, 0.71f)
        }
    }
}
