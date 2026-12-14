package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.contentDescription
import de.teutonstudio.zentralbank.schnittstelle.theme.*
import de.teutonstudio.zentralbank.spielui.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.daten.zuordnung.zuRohstoffe
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff

@Composable
internal fun KatalogSchaltflaeche() {
    var offen by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { offen = true }) { Text("Kataloge", color = Elfenbein) }
    if (offen) KatalogDialog { offen = false }
}

@Composable
internal fun KatalogDialog(rohstoff: Rohstoff? = null, startZiel: KatalogZiel? = null, beiSchliessen: () -> Unit) {
    SpielVollbildDialog("Regelbuch", beiSchliessen, darstellung = Darstellung.REGELBUCH, kontext = "Interaktiver Katalog") {
        KatalogInhalt(Modifier.fillMaxSize(), rohstoff, startZiel)
    }
}

@Composable
internal fun KatalogInhalt(modifier: Modifier = Modifier, rohstoff: Rohstoff? = null, startZiel: KatalogZiel? = null) {
    val startId = startZiel?.eintrag?.id ?: rohstoff?.name
    val startBereich = startZiel?.bereich ?: if (rohstoff == null) KatalogBereich.WIRTSCHAFT else KatalogBereich.ROHSTOFFE
    var aktiv by rememberSaveable(startBereich, startId) { mutableStateOf(startBereich) }
    var auswahl by rememberSaveable(startBereich, startId) {
        mutableStateOf(ArrayList(KatalogBereich.entries.map {
            if (it == startBereich && startId != null) startId else it.eintraege().first().id
        }))
    }
    val zustand = rememberSaveableStateHolder()
    var suche by rememberSaveable { mutableStateOf("") }
    var artikelOffen by rememberSaveable { mutableStateOf(startId != null) }
    var offen by rememberSaveable(startBereich, startId) { mutableStateOf(arrayListOf(startBereich.name)) }
    var verlauf by rememberSaveable { mutableStateOf(arrayListOf<ArrayList<String>>()) }
    var suchAuswahl by rememberSaveable { mutableStateOf<String?>(null) }
    var verborgen by rememberSaveable(suche) { mutableStateOf(arrayListOf<String>()) }
    val treffer = remember(suche) { katalogTreffer(suche) }
    val gruppen = remember(treffer) { treffer.groupBy({ it.bereich }, { it.eintrag }) }
    val ziel = if (suche.isBlank()) {
        treffer.first { it.bereich == aktiv && it.eintrag.id == auswahl[aktiv.ordinal] }
    } else treffer.find { it.eintrag.id == suchAuswahl } ?: treffer.firstOrNull()
    val fokus = LocalFocusManager.current
    fun suchen(text: String) {
        suche = text
        suchAuswahl = null
        verlauf = arrayListOf()
        artikelOffen = false
    }
    fun waehlen(neu: KatalogZiel) {
        fokus.clearFocus()
        if (suche.isBlank()) {
            aktiv = neu.bereich
            auswahl = ArrayList(auswahl).apply { set(aktiv.ordinal, neu.eintrag.id) }
            if (aktiv.name !in offen) offen = ArrayList(offen + aktiv.name)
        } else {
            suchAuswahl = neu.eintrag.id
        }
        artikelOffen = true
    }
    fun zurueck() {
        if (verlauf.isEmpty()) {
            artikelOffen = false
            return
        }
        val stand = verlauf.last()
        verlauf = ArrayList(verlauf.dropLast(1))
        val vorher = KatalogBereich.valueOf(stand[0])
        suche = stand[2]
        offen = ArrayList(stand.drop(3))
        waehlen(KatalogZiel(vorher, vorher.eintraege().first { it.id == stand[1] }))
    }
    BlattBereich(modifier.background(blattFarben.kopf)) { mass ->
        val navigation = mass.spalten || !artikelOffen || ziel == null
        val rueckweg = verlauf.isNotEmpty() || (!mass.spalten && artikelOffen)
        BackHandler(rueckweg, onBack = ::zurueck)
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(mass.rand)) {
            if (navigation) Column(if (mass.spalten) Modifier.width(mass.seite) else Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    suche, ::suchen,
                    Modifier.fillMaxWidth().padding(vertical = 8.dp), singleLine = true,
                    label = { Text("Im Regelbuch suchen") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Elfenbein, unfocusedTextColor = Elfenbein,
                        focusedLabelColor = Gold, unfocusedLabelColor = Elfenbein,
                        focusedBorderColor = Gold, unfocusedBorderColor = Elfenbein.copy(alpha = .7f),
                        cursorColor = Gold,
                    ),
                    trailingIcon = if (suche.isEmpty()) null else {
                        { IconButton(onClick = { suchen(""); fokus.clearFocus() },
                            modifier = Modifier.semantics { contentDescription = "Suche löschen" }) {
                            CompositionLocalProvider(LocalContentColor provides Elfenbein) { Symbol(Zeichen.Schliessen) }
                        } }
                    },
                )
                if (ziel == null) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        Text("Keine Treffer im Regelbuch. Ändere den Suchbegriff.", color = Elfenbein)
                        SpielTaste("Suche löschen", Zeichen.Zurueck) { suchen(""); fokus.clearFocus() }
                    }
                } else {
                    val geoeffnet = gruppen.keys.filter {
                        if (suche.isBlank()) it.name in offen else it.name !in verborgen
                    }
                    KatalogGruppen(gruppen, geoeffnet, ziel, suche,
                        umschalten = { gruppe ->
                            fokus.clearFocus()
                            val zuklappen = gruppe in geoeffnet
                            if (suche.isBlank()) {
                                offen = ArrayList(if (zuklappen) offen - gruppe.name else offen + gruppe.name)
                                if (!zuklappen) aktiv = gruppe
                            } else {
                                verborgen = ArrayList(if (zuklappen) verborgen + gruppe.name else verborgen - gruppe.name)
                                if (!zuklappen) suchAuswahl = gruppen.getValue(gruppe).first().id
                            }
                            if (!zuklappen) verlauf = arrayListOf()
                        },
                        waehlen = { verlauf = arrayListOf(); waehlen(it) },
                    )
                }
            }
            if (ziel != null && (mass.spalten || artikelOffen)) {
                Leseblatt(Modifier.weight(1f).testTag("katalog-detail")) {
                    if (rueckweg) TextButton(onClick = ::zurueck, modifier = Modifier.testTag("graph-zurueck")) {
                        Symbol(Zeichen.Zurueck)
                        Text(if (verlauf.isEmpty()) "Zur Liste" else "Zurück")
                    }
                    zustand.SaveableStateProvider("detail-${ziel.bereich.name}-${ziel.eintrag.id}") {
                        KatalogArtikel(ziel) { knoten ->
                            val stand = arrayListOf(ziel.bereich.name, ziel.eintrag.id, suche).apply { addAll(offen) }
                            verlauf = ArrayList(verlauf).apply { add(stand) }
                            suche = ""
                            waehlen(knoten)
                        }
                    }
                }
            }
        }
    }
}

private fun katalogTreffer(suche: String): List<KatalogZiel> {
    val begriff = suche.trim()
    val alle = KatalogBereich.entries.flatMap { gruppe ->
        gruppe.eintraege().filter { it.passtZu(begriff) }.map { KatalogZiel(gruppe, it) }
    }
    if (begriff.isEmpty()) return alle
    return alle.sortedBy {
        when {
            it.eintrag.titel.equals(begriff, ignoreCase = true) -> 0
            it.eintrag.titel.contains(begriff, ignoreCase = true) -> 1
            else -> 2
        }
    }
}

@Composable
private fun KatalogGruppen(
    gruppen: Map<KatalogBereich, List<KatalogEintrag>>,
    offen: List<KatalogBereich>,
    ziel: KatalogZiel,
    suche: String,
    umschalten: (KatalogBereich) -> Unit,
    waehlen: (KatalogZiel) -> Unit,
) {
    val listen = rememberSaveableStateHolder()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Platz für alle Überschriften lassen. In kleinen Fenstern scrollt auch die ganze Navigation.
        val platz = (maxHeight - 52.dp * gruppen.size) / offen.size.coerceAtLeast(1)
        val listenHoehe = platz.coerceAtLeast(144.dp).coerceAtMost(maxHeight.coerceAtLeast(96.dp))
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            KatalogBereich.entries.forEach { gruppe ->
                val eintraege = gruppen[gruppe] ?: return@forEach
                val aufgeklappt = gruppe in offen
                val aktiv = ziel.bereich == gruppe
                val anker = remember(gruppe) { BringIntoViewRequester() }
                Column(Modifier.fillMaxWidth().bringIntoViewRequester(anker)) {
                    Surface(color = if (aufgeklappt) blattFarben.grund else Color.Transparent,
                        contentColor = if (aktiv) Gold else Elfenbein, shape = MaterialTheme.shapes.small) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .testTag("katalog-gruppe-${gruppe.name}")
                            .semantics {
                                heading()
                                selected = aktiv
                                stateDescription = if (aufgeklappt) "Aufgeklappt" else "Zugeklappt"
                            }
                            .clickable(role = Role.Button, onClickLabel = if (aufgeklappt) "Zuklappen" else "Aufklappen") {
                                umschalten(gruppe)
                            }.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.rotate(if (aufgeklappt) 90f else 0f)) { Symbol(Zeichen.Weiter, 18.dp) }
                            Text(gruppe.titel, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            Text(eintraege.size.toString(), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    if (aufgeklappt) listen.SaveableStateProvider(gruppe.name) {
                        val index = eintraege.indexOf(ziel.eintrag)
                        val liste = rememberLazyListState(index.coerceAtLeast(0))
                        LaunchedEffect(index, suche) {
                            if (index >= 0) {
                                anker.bringIntoView()
                                if (liste.layoutInfo.visibleItemsInfo.none { it.key == ziel.eintrag.id }) {
                                    liste.scrollToItem(index)
                                }
                            }
                        }
                        val tag = if (aktiv) "katalog-liste" else "katalog-liste-${gruppe.name}"
                        LazyColumn(Modifier.fillMaxWidth().heightIn(max = listenHoehe).padding(start = 10.dp)
                            .testTag(tag), state = liste, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            items(eintraege, key = { it.id }) { eintrag ->
                                KatalogListenEintrag(eintrag, aktiv && eintrag.id == ziel.eintrag.id) {
                                    waehlen(KatalogZiel(gruppe, eintrag))
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun KatalogListenEintrag(eintrag: KatalogEintrag, aktiv: Boolean, beiKlick: () -> Unit) {
    Surface(color = if (aktiv) blattFarben.auswahl else Color.Transparent,
        contentColor = if (aktiv) blattFarben.text else Elfenbein, shape = MaterialTheme.shapes.small) {
        Row(Modifier.fillMaxWidth().selectable(aktiv, role = Role.RadioButton, onClick = beiKlick)
            .testTag("katalog-eintrag-${eintrag.id}").heightIn(min = 60.dp).padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            KatalogSymbol(eintrag, 42.dp)
            Text(eintrag.kurzTitel, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            if (aktiv) Symbol(Zeichen.Ende, 18.dp)
        }
    }
}

@Composable
private fun KatalogArtikel(ziel: KatalogZiel, oeffnen: (KatalogZiel) -> Unit) {
    val eintrag = ziel.eintrag
    if (eintrag.szenario != null) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(eintrag.titel, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            KatalogSzenarioAnsicht(eintrag.szenario)
            Text(eintrag.beschreibung)
            eintrag.angaben.forEach { Text(it.titel, style = MaterialTheme.typography.titleMedium); Text(it.text) }
        }
        return
    }
    val graphen = remember(ziel) { if (eintrag.modell == null) emptyList() else ziel.graphAbschnitte() }
    val kosten = eintrag.rohstoffe.firstOrNull { it.art == KatalogRohstoffArt.BAU }
    val bank = ziel.istGeschaeftsbank
    var gross by rememberSaveable { mutableStateOf<String?>(null) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val breit = maxWidth >= 600.dp * LocalDensity.current.fontScale
        val hoehe = (maxHeight * .42f).coerceIn(156.dp, 280.dp)
        val rand = if (breit) 28.dp else 12.dp
        LazyColumn(Modifier.fillMaxWidth().testTag("katalog-detail-liste"), contentPadding = PaddingValues(rand),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item("titel") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(eintrag.titel, Modifier.semantics { heading() },
                            style = if (breit) MaterialTheme.typography.displaySmall else MaterialTheme.typography.headlineSmall)
                        Text(eintrag.beschreibung)
                    }
                    KatalogTitelModell(ziel, if (breit) 148.dp else 84.dp)
                }
            }
            if (kosten != null) item("BAUKOSTEN") {
                HorizontalDivider()
                FlowRow(Modifier.fillMaxWidth().testTag("katalog-graph-BAUKOSTEN"),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    Text(kosten.titel, style = MaterialTheme.typography.titleMedium)
                    kosten.mengen.forEach { (art, menge) ->
                        TextButton(onClick = { oeffnen(rohstoffZiele.getValue(art)) },
                            modifier = Modifier.testTag("graph-verbrauch-${art.name}").heightIn(min = 52.dp)) {
                            Image(rememberSpielIcon(art.rohstoffIconPfad(), 34.dp), null, Modifier.size(34.dp))
                            Text("$menge ${art.zuRohstoffe().str.replaceFirstChar(Char::uppercase)}", Modifier.padding(start = 8.dp),
                                style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
                HorizontalDivider()
            }
            if (bank) item("bank") {
                Text("Wie funktioniert eine Anleihe?", style = MaterialTheme.typography.titleLarge)
                FlowRow(Modifier.fillMaxWidth().padding(top = 12.dp), maxItemsInEachRow = if (breit) 2 else 1,
                    horizontalArrangement = Arrangement.spacedBy(28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    KatalogBankPhase.entries.forEach { phase ->
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            val graph = graphen.first { it.id == phase.name }.graph
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                KatalogSymbol(graph.verbrauch.first().eintrag, 34.dp)
                                Symbol(Zeichen.Pfeil)
                                KatalogSymbol(graph.ertrag.first().eintrag, 34.dp)
                                Text(phase.titel, style = MaterialTheme.typography.titleMedium)
                            }
                            Text(phase.hinweis)
                        }
                    }
                }
            }
            if (!bank) items(graphen.filterNot { kosten != null && it.id == "BAUKOSTEN" }, key = { it.id }) { abschnitt ->
                KatalogKnotenGraph(ziel, abschnitt, hoehe, vergroessern = { gross = abschnitt.id }, beiKnoten = oeffnen)
            }
            item("angaben") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    eintrag.angaben.forEach { angabe ->
                        Text(angabe.titel, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                        Text(angabe.text)
                    }
                }
            }
        }
    }
    graphen.find { it.id == gross }?.let { abschnitt ->
        SpielVollbildDialog(eintrag.titel, { gross = null }, darstellung = Darstellung.REGELBUCH, rueckweg = "Zum Artikel") {
            BlattBereich {
                Leseblatt(Modifier.fillMaxWidth()) {
                    Column(Modifier.verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState()).width(1200.dp)) {
                        KatalogKnotenGraph(ziel, abschnitt, 600.dp, gross = true) { gross = null; oeffnen(it) }
                    }
                }
            }
        }
    }
}

@Composable
private fun KatalogTitelModell(ziel: KatalogZiel, groesse: Dp) {
    if (ziel.eintrag.modell == null || LocalInspectionMode.current) {
        KatalogSymbol(ziel.eintrag, groesse)
        return
    }
    val drehungen = rememberSaveable(saver = KatalogDrehungen.Saver) { KatalogDrehungen() }
    val mitte = remember(ziel, groesse) {
        KatalogKnotenPlatz("mitte", KatalogKnotenGruppe(listOf(ziel)), KatalogKnotenRolle.MITTE,
            groesse / 2, groesse / 2, groesse, groesse)
    }
    KatalogModellVorschau(listOf(mitte), drehungen, groesse, groesse, blattFarben.papier,
        Modifier.size(groesse).pointerInput(drehungen) {
            val winkel = drehungen.winkel("mitte")
            detectDragGestures { change, delta ->
                change.consume()
                winkel.value = winkel.value.verschoben(delta.x / density, delta.y / density)
            }
        })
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
