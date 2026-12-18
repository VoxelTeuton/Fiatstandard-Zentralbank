package de.teutonstudio.zentralbank.spielui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.daten.zuordnung.zuRohstoffe
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.AussenhandelsAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.SpielBeobachtung
import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.*
import de.teutonstudio.zentralbank.schnittstelle.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class Bilanzseite { ANZAHL, PREIS, VERLAUF }

private typealias HandelswahlMk2 = (Rohstoff, Int, Boolean, String, String) -> Unit

internal typealias BotAnfrage = (SpielerId, Rohstoff, Int, Boolean) -> List<SpielAktion.HandelsangebotErstellen>
internal typealias MarktAbschluss = (SpielAktion.HandelsangebotErstellen, String?, (Boolean) -> Unit) -> Unit

@Composable
internal fun LokaleWirtschaftsSeite(
    seite: EventDatenseite, stand: SpielZustand, platz: SpielerId?,
    beiHandelMk2: HandelswahlMk2, beiVertrag: MarktAbschluss,
    beiAusland: (SpielAktion.MitAuslandHandeln) -> Unit,
    beiMarktangebot: ((HandelsAngebotId) -> Unit)? = null,
    anfragen: BotAnfrage? = null,
    beiAnleihe: AnleiheBuchung? = null,
    anleiheZiel: Map<String, String> = emptyMap(), zielGelesen: () -> Unit = {},
    details: @Composable () -> Unit,
) {
    // Die Währungspolitik ist öffentlich und braucht keine spielerspezifische Projektion.
    if (seite == EventDatenseite.WAEHRUNGSPOLITIK) return details()
    if (seite == EventDatenseite.PREISE) {
        val id = platz ?: stand.ergebnis?.gewinner
        val quelle = SpielUiReferenz(stand)
        var punkte by remember(quelle, id) { mutableStateOf<Int?>(null) }
        LaunchedEffect(quelle, id) {
            punkte = withContext(Dispatchers.Default) { id?.let { AussenhandelsAuswertung.hafenpunkte(stand, it) } ?: 0 }
        }
        punkte?.let { Preise(stand.marktpreise, it, stand.zugHandel[id] ?: Handelsmengen(),
            stand.spieler.find { person -> person.id == id }?.name) }
        return
    }
    val ansicht = platz ?: stand.ergebnis?.gewinner ?: stand.spieler.firstOrNull()?.id
    if (ansicht == null || platz == null && !seite.handel) {
        BlattBereich { Leseblatt { details() } }
        return
    }
    // Eine alte Vorschau darf während einer Neuberechnung nicht bedienbar bleiben.
    val quelle = SpielUiReferenz(stand)
    var sicht by remember(quelle, platz, seite) { mutableStateOf<SpielBeobachtung?>(null) }
    LaunchedEffect(quelle, platz, seite) {
        sicht = withContext(Dispatchers.Default) { BeobachtungsAuswertung.fuerSpieler(stand, ansicht,
            mitBankdetails = seite == EventDatenseite.SCHULDEN, mitGeldfluessen = seite == EventDatenseite.AUSSENHANDEL) }
    }
    val auswahl = rememberSaveableStateHolder()
    val aktuell = sicht
    if (aktuell == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = Gold)
    } else auswahl.SaveableStateProvider("${ansicht.wert}:${stand.zugStatus?.zugId}:$seite") {
        WirtschaftsSeite(seite, aktuell, stand, beiHandelMk2 = beiHandelMk2, anfragen = anfragen,
            beiAnleihe = beiAnleihe, anleiheZiel = anleiheZiel, zielGelesen = zielGelesen,
            beiVertrag = beiVertrag, beiAusland = beiAusland, beiMarktangebot = beiMarktangebot, details = details)
    }
}

/** Kurze Tabellen enden nach dem letzten Eintrag. Nur die Liste wächst bis zum Fensterrand. */
@Composable
internal fun EntscheidungsBereich(
    liste: @Composable () -> Unit,
    detail: @Composable ColumnScope.() -> Unit,
    aktionen: @Composable ColumnScope.() -> Unit,
) {
    BlattBereich { mass ->
        val info: @Composable (Modifier) -> Unit = { platz ->
            Column(platz.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp), content = detail)
        }
        if (mass.spalten) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(mass.rand)) {
            Box(Modifier.weight(1f)) { liste() }
            Column(Modifier.width(mass.seite).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                info(Modifier.weight(1f).fillMaxWidth())
                aktionen()
            }
        } else BoxWithConstraints(Modifier.fillMaxSize()) {
            var voll by rememberSaveable { mutableStateOf(false) }
            val kurz = maxHeight < 520.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale
            BackHandler(voll) { voll = false }
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!voll) Box(Modifier.weight(1f)) { liste() }
                if (!kurz || voll) info(if (voll) Modifier.weight(1f).fillMaxWidth() else Modifier.fillMaxWidth().heightIn(max = this@BoxWithConstraints.maxHeight * .38f))
                if (kurz || voll) SpielTaste(if (voll) "Zur Liste" else "Auswahl prüfen", Zeichen.Blatt,
                    Modifier.fillMaxWidth()) { voll = !voll }
                if (!kurz || voll) aktionen()
            }
        }
    }
}

@Composable
internal fun WirtschaftsSeite(
    seite: EventDatenseite, sicht: SpielBeobachtung, stand: SpielZustand? = null,
    aktionen: List<SpielAktion> = emptyList(),
    beiHandelMk2: HandelswahlMk2? = null,
    beiVertrag: MarktAbschluss,
    beiAusland: (SpielAktion.MitAuslandHandeln) -> Unit,
    beiMarktangebot: ((HandelsAngebotId) -> Unit)? = null,
    anfragen: BotAnfrage? = null,
    beiAnleihe: AnleiheBuchung? = null,
    anleiheZiel: Map<String, String> = emptyMap(), zielGelesen: () -> Unit = {},
    details: @Composable () -> Unit,
) {
    val ich = sicht.eigeneWirtschaft
    val frei = sicht.freiVerfuegbar ?: FreierBestand(ich.geld, ich.rohstoffe.associate { it.rohstoff to it.menge })
    val beendet = sicht.ergebnis != null
    if (beendet && !seite.handel && seite != EventDatenseite.WAEHRUNGSPOLITIK) {
        BlattBereich { Leseblatt { details() } }
        return
    }
    val label = when (seite) {
        EventDatenseite.PREISE -> return Preise(sicht.markt.preise.associate { it.rohstoff to it.preis },
            sicht.hafenpunkte, sicht.zugHandel, ich.name)
        EventDatenseite.WAEHRUNGSPOLITIK -> return details()
        EventDatenseite.SALDO -> "Konten und Buchungen"
        EventDatenseite.SCHULDEN -> "Anleihenregister und Verlauf"
        EventDatenseite.MARKTPLATZ -> "Angebote und Preisverlauf"
        EventDatenseite.AUSSENHANDEL -> "Außenhandelsbilanz"
    }
    var bilanz by rememberSaveable(ich.id.wert, seite, beendet) {
        mutableStateOf(Bilanzseite.ANZAHL.takeIf { beendet && seite.handel })
    }
    var mehr by rememberSaveable(ich.id.wert, seite) { mutableStateOf(false) }
    val holder = rememberSaveableStateHolder()
    if (bilanz != null) {
        val ausland = seite == EventDatenseite.AUSSENHANDEL
        if (!beendet) BackHandler { bilanz = null }
        BlattBereich { mass ->
            Column(verticalArrangement = Arrangement.spacedBy(mass.rand)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    if (!beendet) SpielTaste("Zur Übersicht", Zeichen.Zurueck) { bilanz = null }
                    FilterChip(bilanz == Bilanzseite.ANZAHL, { bilanz = Bilanzseite.ANZAHL }, label = { Text("Anzahlbilanz") })
                    FilterChip(bilanz == Bilanzseite.PREIS, { bilanz = Bilanzseite.PREIS }, label = { Text("Preisbilanz") })
                    if (beendet && !ausland) FilterChip(bilanz == Bilanzseite.VERLAUF,
                        { bilanz = Bilanzseite.VERLAUF }, label = { Text("Preisverlauf") })
                }
                Leseblatt(Modifier.fillMaxWidth().weight(1f, fill = false)) {
                    when (bilanz) {
                        Bilanzseite.ANZAHL -> Anzahlbilanz(sicht, ausland, stand?.takeIf { beendet })
                        Bilanzseite.PREIS -> Preisbilanz(sicht, ausland, stand?.takeIf { beendet })
                        Bilanzseite.VERLAUF -> Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
                            rememberWlanPreisDiagramm(sicht)()
                        }
                        null -> Unit
                    }
                }
            }
        }
        return
    }
    LaunchedEffect(anleiheZiel) { if (anleiheZiel.isNotEmpty()) mehr = false }
    if (mehr) {
        BackHandler { mehr = false }
        BlattBereich { mass ->
            Column(verticalArrangement = Arrangement.spacedBy(mass.rand)) {
                SpielTaste("Zur Übersicht", Zeichen.Zurueck) { mehr = false }
                Leseblatt(Modifier.fillMaxWidth().weight(1f, fill = false)) {
                    Box(Modifier.padding(10.dp)) { holder.SaveableStateProvider("details") { details() } }
                }
            }
        }
        return
    }
    val weitere: @Composable () -> Unit = {
        SpielTaste(label, Zeichen.Ebenen, Modifier.fillMaxWidth(), rahmen = Gold, grund = blattFarben.kopf) { mehr = true }
    }
    holder.SaveableStateProvider("auswahl") {
        if (seite == EventDatenseite.SCHULDEN) {
            AnleihenVerwaltung(sicht, stand, aktionen, anleiheZiel, zielGelesen, beiAnleihe, weitere)
        } else if (seite == EventDatenseite.MARKTPLATZ || seite == EventDatenseite.AUSSENHANDEL) {
            key(ich.id.wert, sicht.zug?.zugId, sicht.zug?.phase) {
                HandelsAuswahl(seite == EventDatenseite.AUSSENHANDEL, sicht, frei, stand, aktionen,
                    beiHandelMk2, beiVertrag, beiMarktangebot, anfragen, beiAusland, { bilanz = it }, weitere)
            }
        } else {
            var auswahl by rememberSaveable { mutableStateOf(ich.id.wert) }
            val person = sicht.spieler.firstOrNull { it.id.wert == auswahl } ?: ich
            EntscheidungsBereich(liste = {
                Leseblatt(Modifier.fillMaxWidth()) {
                    TabellenTitel("Spielerkonten", "Runde ${sicht.runde}")
                    LazyColumn(Modifier.weight(1f, fill = false).testTag("konten-liste")) {
                        items(sicht.spieler, key = { it.id.wert }) { s ->
                            AuswahlZeile(s.name, "Marktwert · ${s.marktwert.zuMarkString()}",
                                s.geld.zuMarkString(), s.id == person.id) { auswahl = s.id.wert }
                        }
                    }
                }
            }, detail = {
                Text(person.name, style = MaterialTheme.typography.headlineMedium)
                Kennzahl("Kontostand", person.geld.zuMarkString())
                if (person.id == ich.id) {
                    Kennzahl("Reserviert", (ich.geld - frei.geld).zuMarkString())
                    Kennzahl("Frei verfügbar", frei.geld.zuMarkString())
                }
                Kennzahl("Leitzins", Basispunkte(sicht.markt.leitzinsBasispunkte).zuProzentString())
                Text("Bauwerke", style = MaterialTheme.typography.titleLarge)
                Leseblatt(Modifier.fillMaxWidth()) {
                    Box(Modifier.padding(10.dp)) {
                        SaldoBauwerke(gebauteBauteile(person.bauteile.associate { it.bauteil to it.menge },
                            sicht.startaufstellung?.restbestand?.get(person.id)))
                    }
                }
                person.rohstoffe.filter { it.menge > 0 }.forEach { Kennzahl(it.rohstoff.titel(), it.menge.toString(), it.rohstoff) }
            }, aktionen = { weitere() })
        }
    }
}

internal fun Rohstoff.titel() = zuRohstoffe().str.replaceFirstChar(Char::uppercase)

@Composable
private fun TabellenTitel(titel: String, zusatz: String) {
    Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(titel, Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
        Text(zusatz, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun AuswahlZeile(
    titel: String, hinweis: String, wert: String, aktiv: Boolean, ware: Rohstoff? = null, waehlen: () -> Unit,
) {
    HorizontalDivider()
    Surface(color = if (aktiv) blattFarben.auswahl else blattFarben.papier, contentColor = blattFarben.text) {
        Row(Modifier.fillMaxWidth().selectable(aktiv, onClick = waehlen).heightIn(min = 60.dp)
            .padding(horizontal = 16.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (ware != null) Image(rememberSpielIcon(ware.rohstoffIconPfad(), 40.dp), null, Modifier.size(40.dp))
            Column(Modifier.weight(1.45f)) {
                Text(titel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(hinweis, style = MaterialTheme.typography.bodyMedium)
            }
            Text(wert, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                textAlign = TextAlign.End)
            Box(Modifier.width(22.dp)) { if (aktiv) Symbol(Zeichen.Ende) }
        }
    }
}

@Composable
private fun HandelsAuswahl(
    ausland: Boolean, sicht: SpielBeobachtung, frei: FreierBestand, stand: SpielZustand?,
    aktionen: List<SpielAktion>, beiHandelMk2: HandelswahlMk2?,
    beiVertrag: MarktAbschluss,
    beiMarktangebot: ((HandelsAngebotId) -> Unit)?, anfragen: BotAnfrage?,
    beiAusland: (SpielAktion.MitAuslandHandeln) -> Unit, beiBilanz: (Bilanzseite) -> Unit,
    weitere: @Composable () -> Unit,
) {
    val ich = sicht.betrachtenderSpieler
    val markt = remember(stand?.let(::SpielUiReferenz), ausland, ich, frei) {
        if (ausland || stand == null || !stand.mk3 || ich != stand.aktiverSpieler ||
            stand.spieler.none { it.id == ich && it.steuerung == SpielerSteuerung.MENSCH }) emptyList()
        else stand.handelsAngebote.filter { a ->
            a.empfaenger == null && frei.deckt(a) && a.status == HandelsAngebotStatus.OFFEN && a.anbieter !in stand.ausgeschiedeneSpieler &&
                stand.spieler.any { it.id == a.anbieter && it.steuerung == SpielerSteuerung.BOT }
        }
    }
    val partner = sicht.gegner.filterNot { it.ausgeschieden }
    val preise = sicht.markt.preise.associate { it.rohstoff to it.preis }
    var ware by rememberSaveable { mutableStateOf(preise.entries.firstOrNull { it.value > Geld.NULL }?.key ?: Rohstoff.STAHL) }
    var kauf by rememberSaveable { mutableStateOf(true) }
    var name by rememberSaveable { mutableStateOf<String?>(null) }
    val gegen = partner.find { it.id.wert == name } ?: partner.firstOrNull()
    val art = if (kauf) AussenhandelsArt.IMPORT else AussenhandelsArt.EXPORT
    val erlaubt = remember(SpielUiReferenz(aktionen), ware, art, ich) {
        aktionen.filterIsInstance<SpielAktion.MitAuslandHandeln>().filter { it.spieler == ich && it.art == art && it.rohstoff == ware }
            .sortedBy { it.menge }
    }
    var anzahl by rememberSaveable(ware, kauf) { mutableIntStateOf(erlaubt.firstOrNull()?.menge ?: 1) }
    val menge = if (ausland && stand == null && erlaubt.isNotEmpty() && erlaubt.none { it.menge == anzahl })
        erlaubt.first().menge else anzahl
    val index = erlaubt.indexOfFirst { it.menge == menge }
    val gebunden = ausland && stand == null
    val vorrat = frei.rohstoffe.getOrDefault(ware, 0)
    val basis = preise[ware]?.takeIf { it > Geld.NULL }?.times(menge)
    val mitVertrag = !ausland && sicht.freiVerfuegbar != null
    val fokus = LocalFocusManager.current
    var eingabe by rememberSaveable(ware, kauf) { mutableStateOf<String?>(null) }
    var bezugsmenge by rememberSaveable(ware, kauf) { mutableIntStateOf(1) }
    val preis = when (val text = eingabe) {
        null -> basis
        else -> vereinbarterPreis(text, bezugsmenge, menge)
    }
    val quelle = stand?.let(::SpielUiReferenz)
    var berechnet by remember(quelle, ware, menge, art) { mutableStateOf<Result<Geld>?>(null) }
    LaunchedEffect(quelle, ware, menge, art) {
        if (ausland && stand != null) berechnet = withContext(Dispatchers.Default) {
            runCatching { AussenhandelsAuswertung.gesamtpreis(stand, ich, ware, menge, art) }
        }
    }
    val kosten = if (!ausland) preis else if (gebunden) erlaubt.getOrNull(index)?.preis else berechnet?.getOrNull()
    val rest = kosten?.let { if (kauf) frei.geld - it else frei.geld + it }
    val danach = vorrat.toLong() + if (kauf) menge else -menge
    val fehler = when {
        gebunden && sicht.hafenpunkte == 0 -> "Für den Außenhandel braucht dieser Bereich einen freien, versorgten Seehafen."
        gebunden && erlaubt.isEmpty() -> "Der Host bietet für diese Ware keinen ${if (kauf) "Import" else "Export"} an."
        ausland && kosten == null -> berechnet?.exceptionOrNull()?.message ?: "Hafenpreis wird geprüft …"
        !ausland && gegen == null -> "Keine Gegenpartei verfügbar."
        !ausland && !mitVertrag && beiHandelMk2 == null -> "Keine Verträge für diesen Spielstand verfügbar."
        mitVertrag && kosten == null -> "Preis mit höchstens zwei Nachkommastellen eingeben."
        mitVertrag && kosten != null && kosten <= Geld.NULL -> "Der Gesamtpreis muss größer als null sein."
        mitVertrag && kauf && rest != null && rest < Geld.NULL -> "Für den Kauf fehlt frei verfügbares Guthaben."
        danach !in 0..Int.MAX_VALUE.toLong() -> "Prüfe die verfügbare Menge."
        ausland && kauf && rest != null && rest < Geld.NULL -> "Für den Import fehlt Guthaben."
        else -> null
    }
    var angebot by angebotsEntwurf(sicht.betrachtenderSpieler, sicht.zug?.zugId)
    val entwurf = if (mitVertrag && gegen != null && kosten != null && fehler == null)
        marktangebot(ich, gegen.id, ware, menge, kauf, kosten) else null
    // Ein veränderter Spielstand darf keine alte Freigabe übernehmen.
    LaunchedEffect(entwurf) { if (angebot != entwurf) angebot = null }
    val offen = remember(quelle, ware, kauf, ich, beiMarktangebot != null) {
        if (ausland || beiMarktangebot == null || stand == null || ich != stand.aktiverSpieler) emptyList()
        else stand.handelsAngebote.filter { a ->
            a.status == HandelsAngebotStatus.OFFEN && a.anbieter != ich && partner.any { it.id == a.anbieter } &&
                (a.empfaenger == null || a.empfaenger == ich) && Unterschrift.gueltig(a.kuerzel) &&
                ware in (if (kauf) a.angeboteneRohstoffe else a.geforderteRohstoffe)
        }
    }
    val mitBots = anfragen != null && stand?.spieler?.any {
        it.steuerung == SpielerSteuerung.BOT && it.id !in stand.ausgeschiedeneSpieler
    } == true
    var suche by remember(quelle, ware, menge, kauf) { mutableStateOf(false) }
    if (suche) {
        val treffer by produceState<List<SpielAktion.HandelsangebotErstellen>?>(null, quelle, ware, menge, kauf) {
            value = if (mitBots && anfragen != null) withContext(Dispatchers.Default) {
                anfragen(ich, ware, menge, kauf)
            } else emptyList()
        }
        SpielHinweis(onDismissRequest = { suche = false },
            title = { Text("${ware.titel()} ${if (kauf) "kaufen" else "verkaufen"}") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("Wunschmenge · $menge ${ware.titel()}")
                    if (treffer == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                    else if (treffer.isNullOrEmpty() && offen.isEmpty())
                        Text("Zurzeit gibt es kein passendes Angebot für diesen Rohstoff.")
                    treffer.orEmpty().forEach { a ->
                        val stueck = (if (kauf) a.geforderteRohstoffe else a.angeboteneRohstoffe)[ware]
                            ?.takeIf { it > 0 } ?: return@forEach
                        val betrag = if (kauf) a.angebotenerGeldbetrag else a.geforderterGeldbetrag
                        val bot = partner.find { it.id == a.empfaenger } ?: return@forEach
                        val vergleich = preise[ware]?.takeIf { it > Geld.NULL }?.times(stueck)
                        OutlinedButton(onClick = {
                            name = bot.id.wert
                            anzahl = stueck
                            eingabe = betrag.alsEingabe()
                            bezugsmenge = stueck
                            suche = false
                        }, modifier = Modifier.fillMaxWidth().testTag("inlandsangebot:${bot.id.wert}:$stueck")) {
                            Column {
                                Text("${bot.name} · $stueck ${ware.titel()} · ${betrag.zuMarkString()}")
                                Text("${betrag.geteiltDurch(stueck).zuMarkString()} je Stück" +
                                    (vergleich?.let { " · ${preisabweichung(betrag, it)}" } ?: ""),
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    if (beiMarktangebot != null && offen.isNotEmpty()) {
                        Text("Offene Angebote", style = MaterialTheme.typography.titleMedium)
                        offen.forEach { a ->
                            val von = partner.first { it.id == a.anbieter }.name
                            val gibt = VertragsLeistung(von, ich.wert, a.angebotenerGeldbetrag, a.angeboteneRohstoffe)
                            val nimmt = VertragsLeistung(ich.wert, von, a.geforderterGeldbetrag, a.geforderteRohstoffe)
                            OutlinedButton(onClick = {
                                suche = false
                                beiMarktangebot(a.id)
                            }, enabled = frei.deckt(a), modifier = Modifier.fillMaxWidth()
                                .testTag("offenes-angebot:${a.id.wert}")) {
                                Text("$von · ${gibt.text} gegen ${nimmt.text}" +
                                    (a.mindestabnahme?.let { " · ab $it Stück" } ?: "") +
                                    (if (frei.deckt(a)) "" else " · Bestand oder Guthaben reicht nicht"))
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { suche = false }) { Text("Schließen") } })
    }
    var bestaetigen by remember(quelle, ware, menge, kauf) { mutableStateOf(false) }
    EntscheidungsBereich(liste = {
        Leseblatt(Modifier.fillMaxWidth()) {
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                itemVerticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f).widthIn(min = 132.dp)) {
                    Text(if (ausland) "Hafenhandel" else "Handelsgüter", style = MaterialTheme.typography.titleLarge)
                    Text("Runde ${sicht.runde}", style = MaterialTheme.typography.labelLarge)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { beiBilanz(Bilanzseite.ANZAHL) },
                        contentPadding = PaddingValues(horizontal = 10.dp)) { Text("Anzahlbilanz") }
                    OutlinedButton(onClick = { beiBilanz(Bilanzseite.PREIS) },
                        contentPadding = PaddingValues(horizontal = 10.dp)) { Text("Preisbilanz") }
                }
            }
            LazyColumn(Modifier.weight(1f, fill = false).testTag("waren-liste")) {
                if (beiMarktangebot != null) items(markt, key = { "markt:${it.id.wert}" }) { a ->
                    val nameBot = partner.firstOrNull { it.id == a.anbieter }?.name ?: a.anbieter.wert
                    val gibt = VertragsLeistung(nameBot, ich.wert, a.angebotenerGeldbetrag, a.angeboteneRohstoffe)
                    val nimmt = VertragsLeistung(ich.wert, nameBot, a.geforderterGeldbetrag, a.geforderteRohstoffe)
                    AuswahlZeile("Marktplatz · $nameBot", "${gibt.text} gegen ${nimmt.text}", "Prüfen", false) {
                        beiMarktangebot(a.id)
                    }
                }
                items(Rohstoff.entries, key = { it.name }) { rohstoff ->
                    AuswahlZeile(rohstoff.titel(), "Frei · ${frei.rohstoffe.getOrDefault(rohstoff, 0)}",
                        preise[rohstoff]?.takeIf { it > Geld.NULL }?.zuMarkString() ?: "Kein Marktpreis", ware == rohstoff, rohstoff) {
                        ware = rohstoff
                    }
                }
            }
        }
    }, detail = {
        Text(ware.titel(), style = MaterialTheme.typography.headlineMedium)
        Leseblatt(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(kauf, { kauf = true }, label = { Text(if (ausland) "Import" else "Kaufen") })
                    FilterChip(!kauf, { kauf = false }, label = { Text(if (ausland) "Export" else "Verkaufen") })
                }
                if (!ausland) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    partner.forEach { p -> FilterChip(p == gegen, { name = p.id.wert }, label = { Text(p.name) }) }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(enabled = if (gebunden) index > 0 else menge > 1, onClick = {
                        anzahl = if (gebunden) erlaubt[index - 1].menge else menge - 1
                    }) { Text("−") }
                    Text("$menge", Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
                    OutlinedButton(enabled = if (gebunden) index >= 0 && index < erlaubt.lastIndex else menge < Int.MAX_VALUE,
                        onClick = { anzahl = if (gebunden) erlaubt[index + 1].menge else menge + 1 }) { Text("+") }
                }
                if (mitVertrag) {
                    val text = eingabe?.takeIf { bezugsmenge == menge || preis == null }
                        ?: preis?.eingabe()?.replace('.', ',').orEmpty()
                    OutlinedTextField(text, {
                        eingabe = it
                        bezugsmenge = menge
                    }, Modifier.fillMaxWidth().padding(top = 6.dp).testTag("markt:gesamtpreis"),
                        label = { Text("Gesamtpreis (ℳ)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        isError = preis == null || preis <= Geld.NULL)
                }
            }
        }
        if (ausland && kosten != null && basis != null)
            Kennzahl(if (kauf) "Hafenaufschlag" else "Hafenabschlag", (if (kauf) kosten - basis else basis - kosten).zuMarkString())
        if (ausland) Kennzahl("Endpreis", kosten?.zuMarkString() ?: "–")
        else Kennzahl("Zum Marktpreis", basis?.zuMarkString() ?: "–")
        if (mitVertrag && preis != null && basis != null)
            Kennzahl("Abweichung", preisabweichung(preis, basis))
        if (mitVertrag) sicht.konditionen().Hafenvergleich(ware, menge)
        Kennzahl("Mark danach", rest?.zuMarkString() ?: "–")
        Kennzahl(ware.titel(), "$vorrat → $danach", ware)
        if (!mitVertrag) {
            if (fehler != null) Text(fehler, color = Gold)
            else if (!ausland) Text("Unverbindliche Vorschau. Den Preis vereinbart ihr im Entwurf.")
        }
    }, aktionen = {
        if (mitVertrag && fehler != null) Text(fehler, color = Gold, style = MaterialTheme.typography.bodyMedium)
        if (mitVertrag && (mitBots || offen.isNotEmpty())) {
            SpielTaste("Angebote einholen", Zeichen.Handel, Modifier.fillMaxWidth()) {
                fokus.clearFocus()
                suche = true
            }
        }
        SpielTaste(if (ausland) "Handel prüfen" else "Angebot vorbereiten", Zeichen.Handel,
            Modifier.fillMaxWidth(), betont = true, aktiv = fehler == null) {
            if (ausland) {
                if (gebunden) beiAusland(erlaubt[index]) else bestaetigen = true
            } else if (mitVertrag) {
                fokus.clearFocus()
                angebot = entwurf
            } else if (gegen != null && beiHandelMk2 != null) {
                val mark = kosten?.centWert?.divideAndRemainder(Geld.CENT_PRO_MARK.toBigInteger())
                val ganz = mark?.takeIf { it[1].signum() == 0 && it[0].bitLength() < 32 }?.get(0)?.toString().orEmpty()
                beiHandelMk2(ware, menge, kauf, gegen.name, ganz)
            }
        }
        weitere()
    })
    if (entwurf != null && angebot == entwurf && gegen != null) {
        val gemeinsam = stand?.spieler?.any { it.id == gegen.id && it.steuerung == SpielerSteuerung.MENSCH } == true
        VertragsPruefung(entwurf, sicht.eigeneWirtschaft.name, gegen.name, gemeinsam,
            botAnfrage = stand?.spieler?.any { it.id == gegen.id && it.steuerung == SpielerSteuerung.BOT } == true,
            zurueck = { angebot = null }, konditionen = { zweite ->
                if (zweite && stand != null) stand.konditionen(gegen.id) else sicht.konditionen()
            }) { neu, gegenzeichnung, fertig ->
            beiVertrag(neu, gegenzeichnung) { ok ->
                if (ok) angebot = null
                fertig(ok)
            }
        }
    }
    if (bestaetigen && kosten != null && fehler == null) SpielHinweis(
        onDismissRequest = { bestaetigen = false }, title = { Text(if (kauf) "Import prüfen" else "Export prüfen") },
        text = { Text("$menge ${ware.titel()} für ${kosten.zuMarkString()} · Danach ${rest?.zuMarkString()}") },
        confirmButton = { Button(onClick = {
            if (bestaetigen) {
                bestaetigen = false
                beiAusland(SpielAktion.MitAuslandHandeln(ich, ware, menge, kosten, art))
            }
        }) { Text("In den Zugplan") } },
        dismissButton = { TextButton(onClick = { bestaetigen = false }) { Text("Abbrechen") } })
}
