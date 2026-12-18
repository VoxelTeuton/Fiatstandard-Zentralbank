package de.teutonstudio.zentralbank.spielui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.teutonstudio.zentralbank.R
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.rememberSpielIcon
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.rohstoffIconPfad
import de.teutonstudio.zentralbank.schnittstelle.theme.*

internal data class VertragsLeistung(
    val von: String, val an: String, val geld: Geld, val waren: Map<Rohstoff, Int>,
) {
    val text get() = leistung(geld, waren)
    val symbol get() = waren.keys.firstOrNull()?.rohstoffIconPfad() ?: R.drawable.katalog_mark

    // Ein Stückpreis ist nur bei einem einzelnen Gut und centgenauer Teilung eindeutig.
    fun stueckpreis(zahlung: VertragsLeistung): Geld? {
        val menge = waren.values.singleOrNull()?.takeIf { it > 0 } ?: return null
        if (!geld.istNull() || zahlung.waren.isNotEmpty() || zahlung.geld <= Geld.NULL) return null
        return zahlung.geld.geteiltDurch(menge).takeIf { it * menge == zahlung.geld }
    }
}

internal fun Handelsbeleg.leistungen(): List<VertragsLeistung> {
    val a = leistung.anbieter.wert
    val b = kaeuferOderPartner.wert
    return listOf(
        VertragsLeistung(a, b, leistung.angebotenerGeldbetrag, leistung.angeboteneRohstoffe),
        VertragsLeistung(b, a, leistung.geforderterGeldbetrag, leistung.geforderteRohstoffe),
    ).sortedBy { it.waren.isEmpty() }
}

@Composable
internal fun UrkundenPapier(inhalt: @Composable ColumnScope.() -> Unit) {
    val farben = blattFarben
    Surface(color = farben.urkunde, contentColor = farben.text, shadowElevation = 6.dp) {
        Column(Modifier.fillMaxWidth().padding(7.dp).border(1.dp, farben.messing).padding(3.dp)
            .border(.75.dp, farben.messing).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
            content = inhalt)
    }
}

@Composable
internal fun VertragsBlatt(
    titel: String,
    kontext: String,
    leistungen: List<VertragsLeistung>,
    freigaben: @Composable ColumnScope.() -> Unit = {},
) {
    val ware = leistungen.first()
    val zahlung = leistungen.last()
    val kauf = ware.waren.isNotEmpty() && ware.geld.istNull() && zahlung.waren.isEmpty()
    val preis = ware.stueckpreis(zahlung)
    UrkundenPapier {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val breit = maxWidth >= 500.dp * LocalDensity.current.fontScale
            Column(Modifier.padding(horizontal = if (breit) 16.dp else 0.dp),
                verticalArrangement = Arrangement.spacedBy(if (breit) 14.dp else 10.dp)) {
                FlowRow(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(titel, style = MaterialTheme.typography.labelLarge)
                    Text(kontext, style = MaterialTheme.typography.bodyMedium)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    HorizontalDivider(Modifier.weight(1f), color = blattFarben.messing)
                    Text(if (kauf) "KAUFVERTRAG" else "HANDELSVERTRAG", letterSpacing = 2.sp,
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.tertiary)
                    HorizontalDivider(Modifier.weight(1f), color = blattFarben.messing)
                }
                Text(if (kauf) "${ware.text} für ${ware.an}" else "${ware.von} und ${ware.an}",
                    Modifier.fillMaxWidth().semantics { heading() }, textAlign = TextAlign.Center,
                    style = if (breit) MaterialTheme.typography.displaySmall else MaterialTheme.typography.headlineSmall)
                leistungen.forEachIndexed { index, teil ->
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth().heightIn(min = if (breit) 68.dp else 52.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        val groesse = if (breit) 60.dp else 42.dp
                        Image(rememberSpielIcon(teil.symbol, groesse), null, Modifier.size(groesse))
                        val hinweis = if (index == 0) preis?.let { "${it.zuMarkString()} je Einheit" }
                            else if (kauf) "Gesamtpreis" else null
                        Column(Modifier.weight(1f)) {
                            Text(teil.text, style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = if (breit) 22.sp else 18.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"))
                            Text("${teil.von} → ${teil.an}")
                            if (!breit && hinweis != null) Text(hinweis, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (breit && hinweis != null) Text(hinweis, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                HorizontalDivider()
                freigaben()
            }
        }
    }
}

/** Im Entwurf und im Archiv steht der Anbieter zuerst, auch beim Kauf. */
@Composable
internal fun Unterschriftszeilen(
    anbieter: String,
    partner: String?,
    nebenName: @Composable (Int) -> Unit,
    feld: @Composable (Int, String) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val spalten = maxWidth >= 470.dp * LocalDensity.current.fontScale
        FlowRow(horizontalArrangement = Arrangement.spacedBy(28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            listOfNotNull(anbieter, partner).forEachIndexed { index, name ->
                Column((if (spalten) Modifier.weight(1f) else Modifier.fillMaxWidth())
                    .testTag("vertrag:unterschrift:$index")) {
                    // Die normierten Stiftkoordinaten brauchen in beiden Ansichten dasselbe Seitenverhältnis.
                    Box(Modifier.fillMaxWidth().aspectRatio(3f), contentAlignment = Alignment.CenterStart) {
                        feld(index, name)
                    }
                    HorizontalDivider(color = blattFarben.messing)
                    FlowRow(Modifier.fillMaxWidth().heightIn(min = 48.dp), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.Center, itemVerticalAlignment = Alignment.CenterVertically) {
                        Text(name, fontWeight = FontWeight.Bold)
                        nebenName(index)
                    }
                }
            }
        }
    }
}

@Composable
internal fun Urkunde(beleg: Handelsbeleg) {
    val a = beleg.leistung
    val status = when (a.status) {
        HandelsAngebotStatus.ANGENOMMEN -> "Bestätigt"
        HandelsAngebotStatus.ABGELEHNT -> "Abgelehnt"
        HandelsAngebotStatus.ABGELAUFEN -> "Abgelaufen"
        HandelsAngebotStatus.OFFEN -> "Offen"
        HandelsAngebotStatus.ZURUECKGEZOGEN -> "Zurückgezogen"
    }
    VertragsBlatt("Urkunde ${beleg.nummer}", "Runde ${beleg.runde} · ${beleg.phase}", beleg.leistungen()) {
        Unterschriftszeilen(a.anbieter.wert, beleg.kaeuferOderPartner.wert, nebenName = {
            Text(status, color = MaterialTheme.colorScheme.primary)
        }) { index, _ ->
            val wert = if (index == 0) a.kuerzel else beleg.gegenzeichnung
            SignaturBild(wert)
        }
        if (a.status == HandelsAngebotStatus.ANGENOMMEN) {
            Row(Modifier.align(Alignment.CenterHorizontally)
                .border(1.dp, blattFarben.messing).padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Symbol(Zeichen.Ende)
                Text("Beide haben zugestimmt", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

data class AnleihenArchiv(
    val vertraege: List<AnleiheVertrag> = emptyList(),
    val namen: Map<SpielerId, String> = emptyMap(),
    val aussenhandel: List<Aussenhandelsbeleg> = emptyList(),
    val frieden: List<Kriegsurkunde> = emptyList(),
    val fremde: FremdeVertraege = FremdeVertraege(),
) {
    fun name(id: SpielerId) = namen[id] ?: id.wert
    fun konto(id: KontoId) = if (id is KontoId.Spieler) name(id.id) else AnleiheUnterschriften.BANK

    @Composable
    fun Dokument(vertrag: AnleiheVertrag) {
        var papier by rememberSaveable(vertrag) { mutableStateOf(false) }
        Surface(color = blattFarben.papier, shape = MaterialTheme.shapes.small) {
            FlowRow(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(!papier, { papier = false }, label = { Text("Handelsvertrag") })
                FilterChip(papier, { papier = true }, label = { Text("Anleihe") })
            }
        }
        val a = vertrag.anleihe
        a.blatt(name(a.emittent)).copy(abgeloest = vertrag.abgeloest?.wert)
            .Papier(if (papier) null else vertrag.preis) {
                if (papier) {
                    Unterschriftszeilen("Emittent · ${name(a.emittent)}", null, {}) { _, _ ->
                        if (a.emittentenZeichen.isBlank()) Text("Altbestand ohne Zeichnung")
                        else SignaturBild(a.emittentenZeichen)
                    }
                } else {
                    Text("Runde ${vertrag.runde}")
                    Unterschriftszeilen("Verkäufer · ${konto(vertrag.verkaeufer)}", "Käufer · ${konto(vertrag.kaeufer)}", {}) { i, _ ->
                        SignaturBild(if (i == 0) vertrag.unterschriften.verkaeufer else vertrag.unterschriften.kaeufer)
                    }
                }
            }
    }
}

internal fun SpielZustand.archiv(spieler: SpielerId?) = AnleihenArchiv(
    spieler?.let { anleiheVertraegeFuer(it) }.orEmpty(), this.spieler.associate { it.id to it.name },
    spieler?.let { aussenhandelsbelegeFuer(it) }.orEmpty(),
    kriegsurkunden.filter { spieler in it.vertrag.beteiligteSpieler },
    spieler?.let { fremdeVertraegeFuer(it) } ?: FremdeVertraege())

internal fun de.teutonstudio.zentralbank.fachlogik.beobachtung.SpielBeobachtung.archiv() =
    AnleihenArchiv(anleiheVertraege, spieler.associate { it.id to it.name }, aussenhandelsbelege, kriegsurkunden, fremdeVertraege)

internal fun AnleiheVertrag.titel() = when {
    abgeloest != null -> "Neuverschuldung"
    kaeufer == KontoId.Spieler(anleihe.emittent) -> "Rückkauf"
    verkaeufer == KontoId.Spieler(anleihe.emittent) -> "Emission"
    else -> "Verkauf"
}

internal fun Aussenhandelsbeleg.titel() =
    (if (art == AussenhandelsArt.IMPORT) "Import" else "Export") + " · $menge ${rohstoff.titel()}"

@Composable
private fun Aussenhandelsurkunde(beleg: Aussenhandelsbeleg, name: String) {
    val import = beleg.art == AussenhandelsArt.IMPORT
    val von = if (import) "Ausland" else name
    val an = if (import) name else "Ausland"
    val kontext = "Runde ${beleg.runde}" + (beleg.zug?.let { " · Zug $it" } ?: "")
    VertragsBlatt(if (import) "Import" else "Export", kontext, listOf(
        VertragsLeistung(von, an, Geld.NULL, mapOf(beleg.rohstoff to beleg.menge)),
        VertragsLeistung(an, von, beleg.preis, emptyMap())
    )) {
        Text(if (beleg.geplant) "Im Zugplan · noch änderbar" else "Außenhandel gebucht",
            style = MaterialTheme.typography.titleMedium)
    }
}

private data class Eintrag(
    val key: String, val runde: Int, val titel: String, val parteien: String,
    val beleg: Handelsbeleg? = null, val vertrag: AnleiheVertrag? = null, val ausland: Aussenhandelsbeleg? = null,
    val frieden: Kriegsurkunde? = null,
) {
    val waren = when {
        beleg != null -> beleg.leistung.angeboteneRohstoffe.keys + beleg.leistung.geforderteRohstoffe.keys
        ausland != null -> setOf(ausland.rohstoff)
        else -> emptySet()
    }
}

private enum class Urkundenart(val titel: String) {
    ALLE("Alle"), WAREN("Rohstoffe"), ANLEIHEN("Anleihen"), IMPORT("Import"), EXPORT("Export"), FRIEDEN("Frieden");

    fun passt(e: Eintrag) = when (this) {
        ALLE -> true
        WAREN -> e.vertrag == null && e.frieden == null
        FRIEDEN -> e.frieden != null
        ANLEIHEN -> e.vertrag != null
        IMPORT -> e.ausland?.art == AussenhandelsArt.IMPORT
        EXPORT -> e.ausland?.art == AussenhandelsArt.EXPORT
    }
}

@Composable
private fun <T : Any> ArchivFilter(
    titel: String, alle: String, werte: List<T>, wert: T?, text: (T) -> String, waehlen: (T?) -> Unit,
) {
    var offen by remember { mutableStateOf(false) }
    FilterChip(wert != null, { offen = true }, enabled = werte.isNotEmpty(),
        modifier = Modifier.testTag("archiv:$titel"), label = { Text((wert?.let(text) ?: alle) + " ▾") })
    if (offen) SpielHinweis(onDismissRequest = { offen = false }, title = { Text(titel) }, text = {
        LazyColumn {
            item { TextButton(onClick = { waehlen(null); offen = false }) { Text(alle) } }
            items(werte) { eintrag ->
                TextButton(onClick = { waehlen(eintrag); offen = false }, modifier = Modifier.fillMaxWidth()) {
                    Text(text(eintrag))
                }
            }
        }
    }, confirmButton = { TextButton(onClick = { offen = false }) { Text("Schließen") } })
}

@Composable
internal fun UrkundenArchiv(belege: List<Handelsbeleg>, archiv: AnleihenArchiv = AnleihenArchiv(), schliessen: () -> Unit) {
    SpielVollbildDialog("Urkunden", schliessen, darstellung = Darstellung.DOKUMENT, kontext = "Archiv") {
        UrkundenInhalt(belege, archiv)
    }
}

@Composable
internal fun UrkundenInhalt(belege: List<Handelsbeleg>, archiv: AnleihenArchiv = AnleihenArchiv()) {
    var nummer by rememberSaveable { mutableStateOf<String?>(null) }
    var offen by rememberSaveable { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf(Urkundenart.ALLE) }
    var rohstoff by rememberSaveable { mutableStateOf<Rohstoff?>(null) }
    var runde by rememberSaveable { mutableStateOf<Int?>(null) }
    val liste = rememberLazyListState()
    val alle = remember(belege, archiv) {
        buildList {
            (belege + archiv.fremde.handel).forEach {
                add(Eintrag("ware:${it.nummer}", it.runde, it.nummer,
                    "${archiv.name(it.leistung.anbieter)} · ${archiv.name(it.kaeuferOderPartner)}", beleg = it))
            }
            archiv.aussenhandel.forEachIndexed { index, a ->
                add(Eintrag("ausland:$index:${a.zug}", a.runde, a.titel(),
                    "${archiv.name(a.spieler)} · ${a.preis.zuMarkString()}" +
                        (if (a.geplant) " · Im Zugplan" else ""), ausland = a))
            }
            (archiv.frieden + archiv.fremde.frieden).forEach { u ->
                add(Eintrag("frieden:" + u.vertrag.id.wert, u.runde, u.titel(),
                    u.vertrag.beteiligteSpieler.joinToString(" · ", transform = archiv::name), frieden = u))
            }
            (archiv.vertraege + archiv.fremde.anleihen).forEachIndexed { index, v ->
                add(Eintrag("anleihe:$index:${v.anleihe.id.wert}", v.runde, "${v.titel()} · ${v.anleihe.id.wert}",
                    "${archiv.konto(v.verkaeufer)} → ${archiv.konto(v.kaeufer)} · ${v.preis.zuMarkString()}", vertrag = v))
            }
        }.asReversed().sortedByDescending { it.runde }
    }
    val waren = remember(alle) { alle.flatMap { it.waren }.distinct().sortedBy { it.titel() } }
    val runden = remember(alle) { alle.map { it.runde }.distinct() }
    val eintraege = remember(alle, filter, rohstoff, runde) {
        alle.filter { e -> filter.passt(e) && (runde == null || e.runde == runde) &&
            (rohstoff == null || rohstoff in e.waren) }
    }
    fun zurListe() {
        nummer = null
        offen = false
    }
    val beleg = eintraege.find { it.key == nummer } ?: eintraege.firstOrNull()
    BlattBereich { mass ->
        BackHandler(!mass.spalten && offen) { offen = false }
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(mass.rand)) {
            if (mass.spalten || !offen || beleg == null) Column(if (mass.spalten) Modifier.width(mass.seite) else Modifier.fillMaxWidth()) {
                Leseblatt(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    FlowRow(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Urkundenart.entries.forEach { art ->
                            FilterChip(filter == art, {
                                filter = art
                                if (art == Urkundenart.ANLEIHEN || art == Urkundenart.FRIEDEN) rohstoff = null
                                zurListe()
                            }, label = { Text(art.titel) })
                        }
                        ArchivFilter("Rohstoff", "Alle Rohstoffe", waren, rohstoff, { it.titel() }) {
                            rohstoff = it
                            if (it != null && filter in listOf(Urkundenart.ANLEIHEN, Urkundenart.FRIEDEN)) filter = Urkundenart.WAREN
                            zurListe()
                        }
                        ArchivFilter("Runde", "Alle Runden", runden, runde, { "Runde $it" }) {
                            runde = it
                            zurListe()
                        }
                    }
                }
                LaunchedEffect(filter, rohstoff, runde) { if (nummer == null) liste.scrollToItem(0) }
                if (beleg == null) Text(if (alle.isEmpty()) "Für dich liegen noch keine Urkunden vor."
                    else "Keine Verträge in dieser Auswahl.", Modifier.padding(16.dp))
                LazyColumn(state = liste, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(eintraege, key = { it.key }) { eintrag ->
                        val aktiv = eintrag == beleg
                        Surface(color = if (aktiv) blattFarben.auswahl else blattFarben.kopf,
                            contentColor = if (aktiv) blattFarben.text else Elfenbein, shape = MaterialTheme.shapes.small) {
                            Row(Modifier.fillMaxWidth().selectable(aktiv) { nummer = eintrag.key; offen = true }.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Symbol(if (aktiv) Zeichen.Ende else Zeichen.Blatt)
                                Column {
                                    Text("${eintrag.titel} · Runde ${eintrag.runde}", style = MaterialTheme.typography.titleMedium)
                                    Text(eintrag.parteien)
                                }
                            }
                        }
                    }
                }
            }
            if (beleg != null && (mass.spalten || offen)) key(beleg.key) {
                Column(Modifier.weight(1f)) {
                    if (!mass.spalten) SpielTaste("Zum Archiv", Zeichen.Zurueck) { offen = false }
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        beleg.beleg?.let { Urkunde(it) }
                        beleg.frieden?.let { u ->
                            LocalFriedensurkunde.current?.takeIf { u in archiv.frieden }?.let { oeffnen ->
                                Button(onClick = { oeffnen(u.vertrag.id.wert) }) { Text("Urkunde öffnen") }
                            }
                            Friedenspapier(u, archiv)
                        }
                        beleg.vertrag?.let { archiv.Dokument(it) }
                        beleg.ausland?.let { Aussenhandelsurkunde(it, archiv.name(it.spieler)) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ArchivTaste(belege: List<Handelsbeleg>, archiv: AnleihenArchiv = AnleihenArchiv()) {
    var offen by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { offen = true }) { Text("Urkunden (${belege.size + archiv.vertraege.size + archiv.aussenhandel.size + archiv.frieden.size + archiv.fremde.anzahl})") }
    if (offen) UrkundenArchiv(belege, archiv) { offen = false }
}
