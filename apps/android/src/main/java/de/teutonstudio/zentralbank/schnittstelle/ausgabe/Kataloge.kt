package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyListLayoutInfo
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
import androidx.compose.runtime.State
import androidx.compose.runtime.snapshotFlow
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.daten.zuordnung.zuRohstoffe
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff

@Composable
internal fun KatalogSchaltflaeche() {
    var offen by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { offen = true }) { Text("Kataloge", color = Elfenbein) }
    if (offen) KatalogDialog { offen = false }
}

@Composable
internal fun KatalogDialog(rohstoff: Rohstoff? = null, startZiel: KatalogZiel? = null, beiSchliessen: () -> Unit) {
    SpielVollbildDialog("Regelbuch", beiSchliessen, darstellung = Darstellung.REGELBUCH, kontext = "Interaktiver Katalog",
        zustandsId = "katalog:${rohstoff?.name}:${startZiel?.bereich}:${startZiel?.eintrag?.id}") {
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
            if (it == startBereich && startId != null && startZiel?.eintrag !in banken) startId else it.artikel().first().id
        }))
    }
    val zustand = rememberSaveableStateHolder()
    var suche by rememberSaveable { mutableStateOf("") }
    var artikelOffen by rememberSaveable(startBereich, startId) { mutableStateOf(true) }
    var offen by rememberSaveable(startBereich, startId) { mutableStateOf(arrayListOf(startBereich.name)) }
    var verlauf by rememberSaveable { mutableStateOf(arrayListOf<ArrayList<String>>()) }
    var suchAuswahl by rememberSaveable { mutableStateOf<String?>(null) }
    var verborgen by rememberSaveable(suche) { mutableStateOf(arrayListOf<String>()) }
    val treffer = remember(suche) { katalogTreffer(suche) }
    var bankId by rememberSaveable(startId) { mutableStateOf(startId.takeIf { startZiel?.eintrag in banken }) }
    val bankZiele = remember(treffer) {
        banken.mapNotNull { bank -> treffer.find { it.einstieg.eintrag == bank }?.einstieg }
    }
    val gruppen = remember(treffer) {
        treffer.filterNot { it.einstieg.eintrag in banken }.groupBy { it.seite.bereich }
    }
    val auswahlId = if (suche.isBlank()) bankId ?: auswahl[aktiv.ordinal] else suchAuswahl
    val aktuell = treffer.firstOrNull { trefferSeite ->
        trefferSeite.seite.ziele.any { it.eintrag.id == auswahlId }
    } ?: treffer.firstOrNull()
    val seite = aktuell?.seite
    val ziel = seite?.ziele?.find { it.eintrag.id == auswahlId } ?: aktuell?.einstieg
    val bankOffen = ziel?.eintrag in banken
    // Beim Lesen wechselt nur die Markierung in der Legende. Das Sprungziel bleibt stabil.
    val markierung = rememberSaveable(ziel?.eintrag?.id) { mutableStateOf(ziel?.eintrag?.id) }
    // Ein Sprung ist ein einmaliger Bedienvorgang. Scrollen und Wiederherstellen ändern nur die Markierung.
    var springen by remember { mutableStateOf(false) }
    val fokus = LocalFocusManager.current
    fun suchen(text: String) {
        suche = text
        springen = text.isNotBlank()
        suchAuswahl = null
        verlauf = arrayListOf()
        artikelOffen = false
    }
    fun markieren(neu: KatalogZiel) {
        markierung.value = neu.eintrag.id
        if (suche.isBlank()) {
            bankId = neu.eintrag.id.takeIf { neu.eintrag in banken }
            if (bankId == null) {
                aktiv = neu.bereich
                auswahl = ArrayList(auswahl).apply { set(aktiv.ordinal, neu.eintrag.id) }
            }
        } else {
            suchAuswahl = neu.eintrag.id
        }
    }
    fun waehlen(neu: KatalogZiel, direkt: Boolean = true) {
        fokus.clearFocus()
        markieren(neu)
        if (suche.isBlank() && bankId == null && aktiv.name !in offen) offen = ArrayList(offen + aktiv.name)
        springen = direkt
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
        val eintrag = (vorher.artikel() + banken).first { it.id == stand[1] }
        waehlen(KatalogZiel(vorher, eintrag), direkt = false)
    }
    BlattBereich(modifier.background(blattFarben.kopf)) { mass ->
        val navigation = mass.spalten || !artikelOffen || ziel == null
        val rueckweg = verlauf.isNotEmpty() || (!mass.spalten && artikelOffen)
        BackHandler(rueckweg, onBack = ::zurueck)
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(mass.rand)) {
            if (navigation) KatalogNavigation(mass) { spalten ->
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
                if (suche.isNotBlank() && treffer.isNotEmpty()) {
                    Text("${treffer.size} Treffer",
                        Modifier.padding(bottom = 8.dp), color = Gold, style = MaterialTheme.typography.labelLarge)
                }
                if (bankZiele.isNotEmpty()) KatalogZeile(bankZiele, ziel, spalten) {
                    verlauf = arrayListOf()
                    waehlen(it)
                }
                if (ziel == null) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        Text("Keine Treffer im Regelbuch. Ändere den Suchbegriff.", color = Elfenbein)
                        SpielTaste("Suche löschen", Zeichen.Zurueck) { suchen(""); fokus.clearFocus() }
                    }
                } else {
                    val geoeffnet = gruppen.keys.filter {
                        if (suche.isBlank()) it.name in offen else it.name !in verborgen
                    }
                    KatalogGruppen(gruppen, geoeffnet, ziel.takeUnless { bankOffen }, markierung, suche, spalten,
                        umschalten = { gruppe ->
                            fokus.clearFocus()
                            val zuklappen = gruppe in geoeffnet
                            springen = false
                            if (suche.isBlank()) {
                                offen = ArrayList(if (zuklappen) offen - gruppe.name else offen + gruppe.name)
                                if (!zuklappen) {
                                    bankId = null
                                    aktiv = gruppe
                                }
                            } else {
                                verborgen = ArrayList(if (zuklappen) verborgen + gruppe.name else verborgen - gruppe.name)
                                if (!zuklappen) {
                                    suchAuswahl = gruppen.getValue(gruppe).first().einstieg.eintrag.id
                                    springen = true
                                }
                            }
                            if (!zuklappen) verlauf = arrayListOf()
                        },
                        waehlen = { verlauf = arrayListOf(); waehlen(it) },
                    )
                }
            }
            if (ziel != null && seite != null && (mass.spalten || artikelOffen)) {
                Leseblatt(Modifier.weight(1f).testTag("katalog-detail")) {
                    if (!bankOffen || rueckweg) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).heightIn(min = 40.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (rueckweg) TextButton(onClick = ::zurueck, modifier = Modifier.testTag("graph-zurueck")) {
                            Symbol(Zeichen.Zurueck)
                            Text(if (verlauf.isEmpty()) "Zur Liste" else "Zurück")
                        }
                        if (!bankOffen) {
                            val artikel = gruppen.getValue(ziel.bereich)
                            Text("Kapitel · ${ziel.bereich.titel}", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                            Text("${artikel.indexOf(aktuell) + 1} von ${artikel.size}", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    if (!bankOffen || rueckweg) HorizontalDivider()
                    zustand.SaveableStateProvider("detail-${seite.bereich.name}-${seite.id}") {
                        KatalogArtikel(seite, ziel, springen, { springen = false }, { markierung.value = it.eintrag.id }) { knoten ->
                            val stand = arrayListOf(ziel.bereich.name, markierung.value ?: ziel.eintrag.id, suche).apply { addAll(offen) }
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

private val einzug = 10.dp
private val paarAbstand = 6.dp
private val paarSymbol = 34.dp
private val paarTitel by lazy {
    val paare = katalogTreffer("").filter { it.seite.zweitesZiel != null }
        .map { it.seite.ziele.map(KatalogZiel::eintrag) } + listOf(banken)
    List(2) { spalte -> paare.map { it[spalte].kurzTitel } }
}

private data class KatalogSpalten(val breite: Dp, val links: Dp, val kompakt: Boolean, val stil: TextStyle)

/** Alle Paare teilen sich eine Grenze. Suche und aufgeklappte Kapitel ändern die Maße nicht. */
@Composable
private fun KatalogNavigation(mass: BlattMass, inhalt: @Composable ColumnScope.(KatalogSpalten) -> Unit) {
    val messer = rememberTextMeasurer(cacheSize = 32)
    val dichte = LocalDensity.current
    val schrift = MaterialTheme.typography
    BoxWithConstraints {
        val spalten = remember(mass, maxWidth, messer, dichte, schrift) {
            fun textbreiten(stil: TextStyle) = paarTitel.map { titel ->
                val px = titel.maxOf { messer.measure(it, style = stil, softWrap = false).size.width }
                with(dichte) { px.toDp() } + 2.dp // Rundung der Abstände auf ganze Pixel
            }
            // Der Artikel behält die Mindestbreite aus der Zweispaltenansicht.
            val maximal = if (mass.spalten) maxWidth - mass.rand - 440.dp else maxWidth
            val rand = einzug + paarAbstand // Einzug und Lücke zwischen beiden Feldern
            val nebenBild = paarAbstand * 3 + paarSymbol
            var stil = schrift.titleSmall
            var (links, rechts) = textbreiten(stil)
            val bedarf = rand + nebenBild * 2 + links + rechts
            val breite = if (mass.spalten) maxOf(mass.seite, bedarf).coerceAtMost(maximal) else maximal
            val kompakt = breite < bedarf
            if (kompakt) {
                // In schmalen Fenstern liegen beide Symbole über ihren Namen.
                val platz = breite - rand - paarAbstand * 4
                stil = schrift.labelLarge
                var namen = textbreiten(stil)
                while (namen[0] + namen[1] > platz && stil.fontSize.value > 5f) {
                    stil = stil.copy(fontSize = stil.fontSize * .95f)
                    namen = textbreiten(stil)
                }
                links = namen[0]
                rechts = namen[1]
            }
            val linksMitReserve = (breite - rand + links - rechts) / 2
            KatalogSpalten(breite, linksMitReserve, kompakt, stil)
        }
        Column(Modifier.width(spalten.breite)) { inhalt(spalten) }
    }
}

@Composable
private fun KatalogGruppen(
    gruppen: Map<KatalogBereich, List<KatalogTreffer>>,
    offen: List<KatalogBereich>,
    ziel: KatalogZiel?,
    markierung: State<String?>,
    suche: String,
    spalten: KatalogSpalten,
    umschalten: (KatalogBereich) -> Unit,
    waehlen: (KatalogZiel) -> Unit,
) {
    val listen = rememberSaveableStateHolder()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Platz für alle Überschriften lassen. In kleinen Fenstern scrollt auch die ganze Navigation.
        val platz = (maxHeight - 52.dp * gruppen.size) / offen.size.coerceAtLeast(1)
        // Auch mit der Bankzeile bleiben bei mehreren
        // offenen Gruppen die Überschriften und je eine ganze Zeile erreichbar.
        val listenHoehe = platz.coerceAtLeast(if (offen.size > 1) 72.dp else 144.dp)
            .coerceAtMost(maxHeight.coerceAtLeast(96.dp))
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            KatalogBereich.entries.forEach { gruppe ->
                val eintraege = gruppen[gruppe] ?: return@forEach
                val aufgeklappt = gruppe in offen
                val aktiv = ziel?.bereich == gruppe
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
                        val index = eintraege.indexOfFirst { ziel in it.seite.ziele }
                        val liste = rememberLazyListState(index.coerceAtLeast(0))
                        LaunchedEffect(index, suche) {
                            if (index >= 0) {
                                anker.bringIntoView()
                                if (liste.layoutInfo.visibleItemsInfo.none { it.key == eintraege[index].seite.id }) {
                                    liste.scrollToItem(index)
                                }
                            }
                        }
                        val tag = if (aktiv) "katalog-liste" else "katalog-liste-${gruppe.name}"
                        LazyColumn(Modifier.fillMaxWidth().heightIn(max = listenHoehe)
                            .testTag(tag), state = liste, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            items(eintraege, key = { it.seite.id }) { (seite) ->
                                val auswahl = if (seite.zweitesZiel != null && ziel in seite.ziele) {
                                    seite.ziele.firstOrNull { it.eintrag.id == markierung.value }
                                } else ziel
                                KatalogZeile(seite.ziele, auswahl, spalten, waehlen)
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
private fun KatalogZeile(
    ziele: List<KatalogZiel>,
    auswahl: KatalogZiel?,
    spalten: KatalogSpalten,
    waehlen: (KatalogZiel) -> Unit,
) {
    val zeile = Modifier.fillMaxWidth().padding(start = einzug)
    if (ziele.size == 1) {
        val ziel = ziele.single()
        KatalogFeld(ziel.eintrag, ziel == auswahl, zeile) { waehlen(ziel) }
        return
    }
    Row(zeile.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(paarAbstand)) {
        ziele.forEachIndexed { index, ziel ->
            val feld = if (index == 0) Modifier.width(spalten.links) else Modifier.weight(1f)
            KatalogFeld(ziel.eintrag, ziel == auswahl, feld.fillMaxHeight(), spalten) { waehlen(ziel) }
        }
    }
}

@Composable
private fun KatalogFeld(
    eintrag: KatalogEintrag,
    aktiv: Boolean,
    modifier: Modifier,
    spalten: KatalogSpalten? = null,
    beiKlick: () -> Unit,
) {
    Surface(modifier = modifier, color = if (aktiv) blattFarben.auswahl else Color.Transparent,
        contentColor = if (aktiv) blattFarben.text else Elfenbein, shape = MaterialTheme.shapes.small) {
        val feld = Modifier.fillMaxWidth().selectable(aktiv, role = Role.RadioButton, onClick = beiKlick)
            .testTag("katalog-eintrag-${eintrag.id}").heightIn(min = 60.dp).padding(if (spalten != null) paarAbstand else 8.dp)
        if (spalten?.kompakt == true) {
            Column(feld, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                KatalogSymbol(eintrag, 30.dp)
                Text(eintrag.kurzTitel, Modifier.fillMaxWidth(), style = spalten.stil,
                    textAlign = TextAlign.Center, maxLines = 1, softWrap = false)
            }
        } else {
            Row(feld, horizontalArrangement = Arrangement.spacedBy(if (spalten != null) paarAbstand else 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                KatalogSymbol(eintrag, if (spalten != null) paarSymbol else 42.dp)
                Text(eintrag.kurzTitel, Modifier.weight(1f), style = spalten?.stil ?: MaterialTheme.typography.titleMedium,
                    maxLines = if (spalten != null) 1 else Int.MAX_VALUE, softWrap = spalten == null)
                if (aktiv && spalten == null) Symbol(Zeichen.Ende, 18.dp)
            }
        }
    }
}

@Composable
private fun KatalogArtikel(
    seite: KatalogSeite,
    ziel: KatalogZiel,
    springen: Boolean,
    sprungErledigt: () -> Unit,
    markieren: (KatalogZiel) -> Unit,
    oeffnen: (KatalogZiel) -> Unit,
) {
    val eintrag = ziel.eintrag
    if (eintrag == zentralbank) {
        KatalogZentralbank()
        return
    }
    if (eintrag == wirtschaftsuebersicht) {
        KatalogWirtschaftsuebersicht(oeffnen)
        return
    }
    if (eintrag == instandhaltung) {
        KatalogInstandhaltung(oeffnen)
        return
    }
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
    val grund = katalogBloecke(seite.grund, oeffnen)
    val zweitesZiel = seite.zweitesZiel
    val zweiterAbschnitt = zweitesZiel?.let { katalogBloecke(it, oeffnen) }
    val start = if (ziel == zweitesZiel) grund.size + 1 else 0
    val liste = rememberLazyListState(start)
    if (zweitesZiel != null) {
        val trenner = grund.size
        if (springen) {
            LaunchedEffect(start) {
                liste.scrollToItem(start)
                sprungErledigt()
            }
        } else {
            LaunchedEffect(liste, trenner, markieren) {
                snapshotFlow { liste.layoutInfo.zweiterAbschnittUeberwiegt(trenner) }.collect { sichtbar ->
                    if (sichtbar != null) markieren(if (sichtbar) zweitesZiel else seite.grund)
                }
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val breit = maxWidth >= 600.dp * LocalDensity.current.fontScale
        val hoehe = (maxHeight * .42f).coerceIn(156.dp, 280.dp)
        val rand = if (breit) 28.dp else 12.dp
        val format = KatalogFormat(breit, hoehe)
        @Composable
        fun block(block: KatalogBlock, id: String) {
            if (zweiterAbschnitt == null || LocalInspectionMode.current) block.inhalt(format)
            else {
                val vorschau = remember(liste, id) { KatalogVorschau(liste, id, block.id == "ertragsringe") }
                CompositionLocalProvider(LocalKatalogVorschau provides vorschau) { block.inhalt(format) }
            }
        }
        LazyColumn(Modifier.fillMaxWidth().testTag("katalog-detail-liste"), state = liste,
            contentPadding = PaddingValues(rand), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            items(grund, key = { it.id }) { block(it, it.id) }
            if (zweiterAbschnitt != null) {
                item("trenner") {
                    HorizontalDivider(Modifier.testTag("katalog-trenner"), thickness = 2.dp,
                        color = blattFarben.text.copy(alpha = .35f))
                }
                items(zweiterAbschnitt, key = { "aufwertung-${it.id}" }) { block(it, "aufwertung-${it.id}") }
            }
        }
    }
}

/** Nur sichtbare Pixel zählen. Bei Gleichstand bleibt die letzte Markierung bestehen. */
internal fun LazyListLayoutInfo.zweiterAbschnittUeberwiegt(trenner: Int): Boolean? {
    var differenz = 0
    for (block in visibleItemsInfo) {
        val oben = maxOf(viewportStartOffset, block.offset)
        val unten = minOf(viewportEndOffset, block.offset + block.size)
        differenz += block.index.compareTo(trenner) * (unten - oben).coerceAtLeast(0)
    }
    return if (differenz == 0) null else differenz > 0
}

private class KatalogFormat(val breit: Boolean, val hoehe: Dp)
private class KatalogBlock(val id: String, val inhalt: @Composable KatalogFormat.() -> Unit)

@Composable
private fun katalogBloecke(
    ziel: KatalogZiel,
    oeffnen: (KatalogZiel) -> Unit,
): List<KatalogBlock> {
    val eintrag = ziel.eintrag
    val standort = ziel.standort
    val graphen = remember(ziel) { if (eintrag.modell == null) emptyList() else ziel.graphAbschnitte() }
    val kosten = eintrag.rohstoffe.firstOrNull { it.art == KatalogRohstoffArt.BAU }
    val bank = ziel.istGeschaeftsbank
    val verbindung = eintrag.id == BauteilTyp.EISENBAHNLINIE.name || eintrag.id == BauteilTyp.FRACHTSCHIFF.name
    var alleHinweise by rememberSaveable { mutableStateOf(false) }
    val truppentyp = eintrag.truppentyp
    // Beim Scrollen kann die LazyColumn den Vergleich aus der Komposition entfernen.
    val gruppen = truppentyp?.let { rememberSaveable { mutableStateOf(5 to 3) } }
    var gross by rememberSaveable { mutableStateOf<String?>(null) }
    // Beim Wiederherstellen sichert die LazyColumn nur sichtbare Blöcke.
    // Auch das gerade weggescrollte Gebäude behält Kamera, Ertragsring und Modelldrehungen.
    val standortZustand = if (standort != null) rememberSaveableStateHolder() else null
    val bloecke = buildList<KatalogBlock> {
        fun item(id: String, inhalt: @Composable KatalogFormat.() -> Unit) {
            add(KatalogBlock(id) {
                if (standortZustand == null) inhalt()
                else standortZustand.SaveableStateProvider(id) { inhalt() }
            })
        }
        item("titel") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(eintrag.titel, Modifier.testTag("katalog-titel-${eintrag.id}").semantics { heading() },
                        style = if (breit) MaterialTheme.typography.displaySmall else MaterialTheme.typography.headlineSmall)
                    Text(eintrag.beschreibung)
                    if (standort != null) Text("Maximal ${standort.maximaleSchienenrichtungen} Schienenanschlüsse",
                        style = MaterialTheme.typography.titleSmall)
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
        if (truppentyp != null && gruppen != null) item("truppenvergleich") {
            val (angriff, verteidigung) = gruppen.value
            KatalogTruppenvergleich(truppentyp, breit, angriff, verteidigung) { a, v -> gruppen.value = a to v }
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
        if (!bank) for (abschnitt in graphen) {
            if (kosten != null && abschnitt.id == "BAUKOSTEN") continue
            item(abschnitt.id) {
                KatalogKnotenGraph(ziel, abschnitt, hoehe, vergroessern = { gross = abschnitt.id }, beiKnoten = oeffnen)
            }
        }
        if (standort != null) item("ertragsringe") {
            KatalogErtragsringe(standort, eintrag.titel)
        }
        if (verbindung) {
            item("verbindung") { KatalogVerbindung(eintrag.id == BauteilTyp.FRACHTSCHIFF.name) }
        }
        if (verbindung) item("hinweise") {
            TextButton(onClick = { alleHinweise = !alleHinweise }) {
                Text(if (alleHinweise) "Weniger anzeigen" else "Bau und Betrieb  +")
            }
        }
        if (!verbindung || alleHinweise) item("angaben") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                eintrag.angaben.forEach { angabe ->
                    Text(angabe.titel, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                    Text(angabe.text)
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
    return bloecke
}

@Composable
internal fun KatalogTitelModell(ziel: KatalogZiel, groesse: Dp) {
    if (ziel.eintrag.modell == null || LocalInspectionMode.current) {
        KatalogSymbol(ziel.eintrag, groesse)
        return
    }
    val drehungen = rememberSaveable(saver = KatalogDrehungen.Saver) { KatalogDrehungen() }
    val mitte = remember(ziel, groesse) {
        KatalogKnotenPlatz("mitte", KatalogKnotenGruppe(listOf(ziel)), KatalogKnotenRolle.MITTE,
            groesse / 2, groesse / 2, groesse, groesse)
    }
    Box(Modifier.size(groesse)) {
        KatalogModellVorschau(listOf(mitte), drehungen, groesse, groesse, blattFarben.papier, Modifier.matchParentSize())
        val winkel = drehungen.winkel("mitte")
        Box(Modifier.matchParentSize().testTag("katalog-modell-${ziel.eintrag.id}")
            .semantics { stateDescription = "Drehung ${winkel.value.drehung.toInt()}°" }
            .pointerInput(winkel) {
                detectDragGestures { change, delta ->
                    change.consume()
                    winkel.value = winkel.value.verschoben(delta.x / density, delta.y / density)
                }
            })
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
        KatalogPiktogramm.INSTANDHALTUNG -> {
            // Zahnrad mit Häkchen, auch als kleines einfarbiges Listensymbol erkennbar.
            drawCircle(farbe, seite * .32f, mitte, style = Stroke(seite * .09f))
            repeat(8) { i ->
                val winkel = i * Math.PI / 4
                val radius = Offset(kotlin.math.cos(winkel).toFloat(), kotlin.math.sin(winkel).toFloat()) * seite
                drawLine(farbe, mitte + radius * .345f, mitte + radius * .43f, seite * .115f, StrokeCap.Round)
            }
            linie(.34f, .50f, .46f, .61f)
            linie(.46f, .61f, .66f, .40f)
        }
        KatalogPiktogramm.UEBERSICHT -> {
            linie(.24f, .50f, .76f, .24f)
            linie(.24f, .50f, .76f, .76f)
            for (p in listOf(punkt(.24f, .50f), punkt(.76f, .24f), punkt(.76f, .76f))) {
                drawCircle(farbe, seite * .14f, p)
            }
        }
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
