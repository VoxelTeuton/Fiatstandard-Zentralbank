package de.teutonstudio.zentralbank.spielui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.beobachtung.*
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.theme.*

internal fun SpielAktion.anleiheZiel(): Map<String, String>? = when (this) {
    is SpielAktion.AnleiheEmittieren -> mapOf("aktion" to "emission")
    is SpielAktion.AnleiheAufstocken -> mapOf("aktion" to "neu:${alteAnleihe.wert}")
    is SpielAktion.AnleiheFreiwilligZurueckkaufen -> mapOf("aktion" to "kauf:${anleihe.wert}")
    is SpielAktion.AnleihenangebotErstellen -> mapOf("aktion" to "verkauf:${anleihe.wert}",
        "partner" to empfaenger?.wert.orEmpty())
    is SpielAktion.AnleihenangebotAnnehmen -> mapOf("aktion" to "angebot:${angebot.wert}")
    else -> null
}

private const val EIGENE = 0
private const val BESITZ = 1
private const val ANGEBOTE = 2
private const val ANDERE = 3

@Composable
internal fun AnleiheZeile(inhalt: @Composable ColumnScope.() -> Unit) {
    Leseblatt(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp), content = inhalt)
    }
}

@Composable
private fun Schuldenstand(sicht: SpielBeobachtung, rahmen: Bankrahmen) {
    val papiere = rahmen.spieler.offeneEigeneAnleihen
    val schuld = remember(papiere) { papiere.fold(Geld.NULL) { summe, a -> summe + a.nennwert } }
    val termin = remember(papiere, sicht.runde, rahmen) {
        (rahmen.zahlungen.values.map { sicht.runde to it.betrag } + papiere.mapNotNull { a ->
            when {
                a.id in rahmen.zahlungen -> null
                sicht.runde >= a.faelligkeitsRunde -> sicht.runde to a.nennwert
                sicht.runde + 1 >= a.faelligkeitsRunde || a.rundenzins.istNull() -> a.faelligkeitsRunde to a.nennwert
                else -> sicht.runde + 1 to a.rundenzins
            }
        }).groupBy { it.first }.minByOrNull { it.key }
    }
    Text("Fremdkapital · ${rahmen.spieler.name}", style = MaterialTheme.typography.headlineSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        @Composable fun Betrag(titel: String, wert: String) {
            Column {
                Text(titel, style = MaterialTheme.typography.labelLarge)
                Text(wert, style = MaterialTheme.typography.titleLarge)
            }
        }
        Betrag("Nennwert gesamt", schuld.zuMarkString())
        Betrag("Frei verfügbar", rahmen.frei.zuMarkString())
        Betrag("Bankgrenze je Anleihe", rahmen.grenze.zuMarkString())
        Betrag("Freie Bankplätze", rahmen.plaetze.toString())
        Betrag("Kreditrahmen frei", (rahmen.grenze * rahmen.plaetze).zuMarkString())
        Betrag("Leitzins", Basispunkte(rahmen.leitzins).zuProzentString())
    }
    if (termin != null) Kennzahl("Nächste Zahlung · Runde ${termin.key}",
        termin.value.fold(Geld.NULL) { summe, p -> summe + p.second }.zuMarkString())
}

@Composable
internal fun AnleihenVerwaltung(
    sicht: SpielBeobachtung, stand: SpielZustand?, aktionen: List<SpielAktion>,
    ziel: Map<String, String>, zielGelesen: () -> Unit, beiBuchung: AnleiheBuchung?, weitere: @Composable () -> Unit,
) = key(sicht.betrachtenderSpieler.wert, sicht.zug?.zugId) {
    val rahmen = remember(SpielUiReferenz(sicht)) { Bankrahmen(sicht) }
    val ich = rahmen.spieler
    val archiv = remember(rahmen) { sicht.archiv() }
    val dokumente = remember(archiv) { archiv.vertraege.groupBy { it.anleihe.id } }
    val alle = remember(rahmen) { sicht.spieler.flatMap { it.offeneEigeneAnleihen }.associateBy { it.id } }
    val angebote = remember(rahmen) {
        sicht.angebote.filterIsInstance<AngebotBeobachtung.AnleihenHandel>().filter {
            it.status == HandelsAngebotStatus.OFFEN.name && it.anleihe in alle &&
                (it.anbieter == ich.id || it.empfaenger == ich.id || it.empfaenger == null)
        }
    }
    val wlan = stand == null
    val planbar = beiBuchung != null && (sicht.finanzierung?.handelMoeglich ?: ich.amZug)
    var gruppe by rememberSaveable { mutableIntStateOf(EIGENE) }
    var offen by rememberSaveable { mutableStateOf("") }
    var person by rememberSaveable { mutableStateOf(sicht.gegner.firstOrNull()?.id?.wert) }
    var vorlage by rememberSaveable { mutableStateOf(hashMapOf<String, String>()) }
    var meldung by rememberSaveable { mutableStateOf("") }
    var wartet by remember { mutableStateOf(false) }
    var gebote by rememberSaveable { mutableStateOf(false) }
    val mitBots = stand != null && stand.mk3 && stand.aktiverSpieler == ich.id &&
        stand.spieler.any { it.id == ich.id && it.steuerung == SpielerSteuerung.MENSCH } &&
        stand.spieler.any { it.steuerung == SpielerSteuerung.BOT && it.id !in stand.ausgeschiedeneSpieler }
    val liste = rememberLazyListState()
    val entwürfe = rememberSaveableStateHolder()
    fun oeffnen(id: String) {
        meldung = ""
        offen = if (offen == id) "" else id
    }
    fun buchen(auftrag: AnleiheAuftrag) {
        if (wartet || beiBuchung == null) return
        wartet = true
        val id = offen
        beiBuchung(auftrag) { ok ->
            wartet = false
            if (ok) {
                if (id.isNotEmpty()) entwürfe.removeState(id)
                offen = ""
                vorlage = hashMapOf()
                meldung = "Vorgang übernommen."
            } else meldung = "Der Vorgang wurde nicht übernommen. Bitte die Angaben prüfen."
        }
    }
    val andere = sicht.gegner.find { it.id.wert == person }
    val papiere = remember(rahmen, gruppe, person) {
        when (gruppe) {
            BESITZ -> ich.anleihenImBesitz.mapNotNull(alle::get)
            ANDERE -> andere?.offeneEigeneAnleihen.orEmpty()
            else -> ich.offeneEigeneAnleihen
        }.sortedBy { it.faelligkeitsRunde }
    }
    LaunchedEffect(ziel) {
        val auftrag = ziel["aktion"] ?: return@LaunchedEffect
        gruppe = when (auftrag.substringBefore(':')) {
            "verkauf" -> BESITZ
            "angebot" -> ANGEBOTE
            else -> EIGENE
        }
        vorlage = HashMap(ziel)
        offen = auftrag
        zielGelesen()
    }
    LaunchedEffect(offen, gruppe) {
        if (offen.isEmpty()) return@LaunchedEffect
        val id = offen.substringAfter(':')
        val index = if (gruppe == ANGEBOTE) angebote.indexOfFirst { it.id.wert.toString() == id }
            else papiere.indexOfFirst { it.id.wert == id }
        if (index >= 0) liste.scrollToItem(index + 1)
        else if (offen == "emission") liste.scrollToItem(0)
    }
    BackHandler(offen.isNotEmpty()) { offen = "" }
    @Composable fun Formular(id: String, inhalt: @Composable () -> Unit) {
        if (offen != id) return
        HorizontalDivider()
        if (wartet) LinearProgressIndicator(Modifier.fillMaxWidth())
        entwürfe.SaveableStateProvider(id) { inhalt() }
        if (meldung.isNotEmpty()) Text(meldung, color = blattFarben.warnung)
        TextButton(onClick = { offen = "" }, enabled = !wartet) { Text("Einklappen") }
    }
    if (gebote && mitBots && planbar && stand != null) {
        AnleihenGebote(stand, ich.id, { gebote = false }) {
            gebote = false
            buchen(it)
        }
    }
    BlattBereich {
        LazyColumn(Modifier.widthIn(max = 1020.dp).fillMaxSize().align(Alignment.TopCenter)
            .imePadding().testTag("anleihen-liste"), state = liste, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item(key = "kopf") {
                AnleiheZeile {
                    Schuldenstand(sicht, rahmen)
                    if (offen.isEmpty() && meldung.isNotEmpty()) Text(meldung)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SpielTaste("Neue Anleihe emittieren", Zeichen.Blatt, Modifier.testTag("emission"),
                            betont = true, aktiv = planbar && !wartet) {
                            gruppe = EIGENE
                            oeffnen("emission")
                        }
                        if (mitBots) SpielTaste("Angebote einholen", Zeichen.Handel,
                            Modifier.testTag("anleihen-anfragen"), aktiv = planbar && !wartet) {
                            offen = ""
                            gebote = true
                        }
                    }
                    if (!planbar) Text("Neue Anleihen können im eigenen Zug ausgegeben werden.")
                    if (planbar) Formular("emission") {
                        AnleiheKonditionen(sicht, stand, rahmen, null, vorlage, ::buchen)
                    }
                    HorizontalDivider()
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val reiter = listOf("Ausgegeben (${ich.offeneEigeneAnleihen.size})",
                            "Erworben (${ich.anleihenImBesitz.size})", "Angebote (${angebote.size})", "Mitspieler")
                        reiter.forEachIndexed { index, titel ->
                            if ((index != ANGEBOTE || wlan) && (index != ANDERE || sicht.gegner.isNotEmpty()))
                                FilterChip(gruppe == index, { gruppe = index; offen = "" },
                                    enabled = !wartet, label = { Text(titel) })
                        }
                    }
                    if (gruppe == ANDERE) KaeuferWahl(sicht.gegner, false, andere?.id) { person = it?.wert }
                    if (gruppe == ANGEBOTE && angebote.isEmpty()) Text("Keine offenen Anleihenangebote.")
                    if (gruppe != ANGEBOTE && papiere.isEmpty()) Text(if (gruppe == BESITZ) "Keine erworbenen Anleihen."
                        else "Keine offenen Anleihen für ${if (gruppe == ANDERE) andere?.name else ich.name}.")
                }
            }
            if (gruppe == ANGEBOTE && beiBuchung != null) items(angebote, key = { a -> "angebot:${a.id.wert}" }) { a ->
                val id = "angebot:${a.id.wert}"
                val papier = alle.getValue(a.anleihe)
                AnleiheZeile {
                    Text("${a.anleihe.wert} · ${archiv.name(a.anbieter)} → ${a.empfaenger?.let(archiv::name) ?: "Offener Markt"}",
                        style = MaterialTheme.typography.titleMedium)
                    Kennzahl("Kaufpreis", a.preis.zuMarkString())
                    val annahme = a.annahmeMoeglich(papier, ich.id, aktionen)
                    val ablehnen = aktionen.firstOrNull {
                        (it is SpielAktion.AnleihenangebotAblehnen && it.angebot == a.id) ||
                            (it is SpielAktion.AnleihenangebotZurueckziehen && it.angebot == a.id)
                    }
                    if (a.anbieter != ich.id) {
                        val kaufkraft = rahmen.verfuegbar(papier)
                        OutlinedButton(onClick = { oeffnen(id) },
                            enabled = annahme && a.preis <= kaufkraft && !wartet) {
                            Text(if (papier.emittent == ich.id) "Zurückkaufen · ${a.preis.zuMarkString()}" else "Angebot prüfen")
                        }
                        if (a.preis > kaufkraft) Text("Für den Kauf fehlen ${(a.preis - kaufkraft).zuMarkString()}.")
                    }
                    if (ablehnen != null) TextButton(onClick = { buchen(AnleiheAuftrag.Aktion(ablehnen)) }, enabled = !wartet) {
                        Text(if (a.anbieter == ich.id) "Angebot zurückziehen" else "Ablehnen")
                    }
                    Formular(id) { AnleiheHandel(sicht, stand, rahmen, papier, aktionen, a, buchen = ::buchen) }
                }
            } else items(papiere, key = { p -> "papier:${p.id.wert}" }) { p ->
                val nummer = p.id.wert
                val bank = p.glaeubiger == KontoId.Bank
                val eigen = gruppe == EIGENE
                val rest = (p.faelligkeitsRunde - sicht.runde).coerceAtLeast(0)
                AnleiheZeile {
                    Kennzahl("$nummer · ${archiv.konto(p.glaeubiger)}", p.nennwert.zuMarkString())
                    if (!eigen) Text("Emittent · ${archiv.name(p.emittent)}")
                    Text("${p.rundenzins.zuMarkString()} Zins je Runde · ${Basispunkte(p.zinsBasispunkte).zuProzentString()}")
                    Text("Tilgung in Runde ${p.faelligkeitsRunde} · " + if (rest == 0) "Jetzt fällig" else "Noch $rest Runden")
                    val sperre = if (eigen && bank) rahmen.sperre(p) else null
                    val rueckkauf = eigen && (bank || !wlan) && rest > 0
                    val kaufSperre = p.rueckkaufSperre(rahmen)
                    val vertraege = dokumente[p.id].orEmpty()
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (eigen && bank) OutlinedButton(onClick = { oeffnen("neu:$nummer") },
                            enabled = sperre == null && planbar && !wartet, modifier = Modifier.testTag("neu:$nummer")) {
                            Text("Neuverschuldung")
                        }
                        if (rueckkauf) OutlinedButton(onClick = { oeffnen("kauf:$nummer") },
                            enabled = planbar && !wartet && kaufSperre == null &&
                                (!wlan || aktionen.any { it is SpielAktion.AnleiheFreiwilligZurueckkaufen && it.anleihe == p.id }),
                            modifier = Modifier.testTag("rueckkauf:$nummer")) {
                            Text(if (bank) "Vorzeitig zurückkaufen · ${p.nennwert.zuMarkString()}" else "Rückkauf verhandeln")
                        }
                        if (gruppe == BESITZ && rest > 0 && beiBuchung != null) OutlinedButton(onClick = { oeffnen("verkauf:$nummer") },
                            enabled = !wartet && if (wlan) aktionen.any {
                                it is SpielAktion.AnleihenangebotErstellen && it.anleihe == p.id } else planbar) {
                            Text(if (wlan) "Zum Verkauf anbieten" else "Verkaufen")
                        }
                        if (vertraege.isNotEmpty()) TextButton(onClick = { oeffnen("papier:$nummer") }) {
                            Text("Dokumente (${vertraege.size})")
                        }
                    }
                    if (sperre != null) Text("Neuverschuldung · $sperre", color = blattFarben.warnung)
                    if (rueckkauf && kaufSperre != null) Text(kaufSperre)
                    if (wlan && eigen && !bank) Text("Zum Rückkauf das unterschriebene Verkaufsangebot unter „Angebote“ öffnen.")
                    if (eigen && bank && sperre == null && planbar) Formular("neu:$nummer") {
                        AnleiheKonditionen(sicht, stand, rahmen, p, emptyMap(), ::buchen)
                    }
                    if (rueckkauf && planbar) Formular("kauf:$nummer") {
                        AnleiheHandel(sicht, stand, rahmen, p, aktionen, buchen = ::buchen)
                    }
                    if (gruppe == BESITZ && beiBuchung != null) Formular("verkauf:$nummer") {
                        AnleiheHandel(sicht, stand, rahmen, p, aktionen, ziel = vorlage["partner"], buchen = ::buchen)
                    }
                    if (vertraege.isNotEmpty()) Formular("papier:$nummer") {
                        var auswahl by rememberSaveable { mutableIntStateOf(vertraege.lastIndex) }
                        if (vertraege.size > 1) FlowRow {
                            vertraege.forEachIndexed { i, v ->
                                FilterChip(auswahl == i, { auswahl = i }, label = { Text("R${v.runde} · ${v.titel()}") })
                            }
                        }
                        archiv.Dokument(vertraege.getOrNull(auswahl) ?: vertraege.last())
                    }
                }
            }
            item(key = "verlauf") { weitere() }
        }
    }
}
