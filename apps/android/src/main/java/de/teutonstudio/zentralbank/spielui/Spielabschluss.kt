package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.beobachtung.SpielBeobachtung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.theme.*
import de.teutonstudio.zentralbank.spielbrett.Spielbrett3D
import de.teutonstudio.zentralbank.spielbrett.Spielbrett3DModell
import de.teutonstudio.zentralbank.spielbrett.zu3DModell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun LokalerSpielabschluss(
    stand: SpielZustand,
    historie: List<SpielZustand>,
    laedt: Boolean = false,
    weiterspielen: (() -> Unit)? = null,
    freigabe: (Collection<String>, () -> Unit) -> Unit,
) {
    val ergebnis = stand.ergebnis ?: return
    val staende = remember(SpielUiReferenz(historie), SpielUiReferenz(stand)) {
        historie.associateBy { it.rundenzähler } + (stand.rundenzähler to stand)
    }
    val namen = stand.spieler.associate { it.id to it.name }
    // Beim Schließen und bei der Wiederherstellung muss die Person erneut freigeben.
    var sitz by remember(SpielUiReferenz(stand)) { mutableStateOf<SpielerId?>(null) }
    val archiv = remember(sitz, SpielUiReferenz(stand)) { stand.archiv(sitz) }
    val belege = remember(sitz, SpielUiReferenz(stand)) { sitz?.let { stand.belegeFuer(it) }.orEmpty() }
    val runden = remember(SpielUiReferenz(stand), SpielUiReferenz(historie), sitz) {
        staende.keys + stand.rundenwerte.map { it.runde } +
            stand.zentralbankGeldschoepfungen.map { it.runde } + belege.map { it.runde } + archiv.vertraege.map { it.runde } +
            archiv.frieden.map { it.runde } + archiv.aussenhandel.map { it.runde }
    }
    Spielabschluss(ergebnis, namen, runden, stand.zentralbankGeldschoepfungen,
        beiSchliessen = { sitz = null },
        fortsetzung = if (weiterspielen == null) null else stand.spieler.singleOrNull { it.id == ergebnis.gewinner }?.let { sieger ->
            {
                SpielTaste(if (laedt) "Fortsetzung wird geladen …" else "Nur noch eine Runde", Zeichen.Weiter,
                    Modifier.fillMaxWidth(), betont = true, aktiv = !laedt) {
                    freigabe(listOf(sieger.name), weiterspielen)
                }
                Text("Als ${sieger.name} alleine weiterspielen. Die Fortsetzung erhält einen eigenen Spielstand.",
                    style = MaterialTheme.typography.bodyMedium)
            }
        },
        karte = { runde ->
            staende[runde]?.karte?.let { karte ->
                RueckblickKarte(SpielUiReferenz(karte)) {
                    karte.zu3DModell(spielerReihenfolge = namen.keys.toList())
                }
            } ?: FehlendeKarte()
        },
        buchungen = { runde ->
            stand.rundenwerte.lastOrNull { it.runde == runde }?.let {
                Text("Leitzins · ${it.leitzins.zuProzentString()}")
            }
            val id = sitz
            if (id == null) {
                UrkundenFreigabe(stand, freigabe) { sitz = it }
            } else {
                TextButton(onClick = { sitz = null }) { Text("Freigabe für ${namen[id]} schließen") }
                Rundenbelege(belege, archiv, runde)
            }
        },
    )
}

@Composable
private fun UrkundenFreigabe(
    stand: SpielZustand,
    freigabe: (Collection<String>, () -> Unit) -> Unit,
    beiAuswahl: (SpielerId) -> Unit,
) {
    val personen = stand.spieler.filter { it.steuerung == SpielerSteuerung.MENSCH }
    if (personen.isEmpty()) return Text("Keine persönlichen Urkunden verfügbar.")
    Text("Eigene Urkunden öffnen", style = MaterialTheme.typography.titleMedium)
    FlowRow {
        personen.forEach { person ->
            TextButton(onClick = { freigabe(listOf(person.name)) { beiAuswahl(person.id) } }) { Text(person.name) }
        }
    }
}

@Composable
internal fun AbschlussArchiv(stand: SpielZustand, freigabe: (Collection<String>, () -> Unit) -> Unit) {
    // Freigabe endet beim Verlassen des Reiters und wird nicht im Spielstand gespeichert.
    var sitz by remember(SpielUiReferenz(stand)) { mutableStateOf<SpielerId?>(null) }
    val id = sitz
    if (id == null) BlattBereich {
        Leseblatt(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState())) {
                UrkundenFreigabe(stand, freigabe) { sitz = it }
            }
        }
    } else Column {
        TextButton(onClick = { sitz = null }) {
            Text("Freigabe für ${stand.spieler.single { it.id == id }.name} schließen")
        }
        key(id) { UrkundenInhalt(stand.belegeFuer(id), stand.archiv(id)) }
    }
}

@Composable
internal fun WlanSpielabschluss(sicht: SpielBeobachtung) {
    val ergebnis = sicht.ergebnis ?: return
    val namen = sicht.spieler.associate { it.id to it.name }
    val runden = remember(SpielUiReferenz(sicht)) {
        setOf(sicht.runde) + sicht.handelsbelege.map { it.runde } + sicht.anleiheVertraege.map { it.runde } +
            sicht.kriegsurkunden.map { it.runde } + sicht.aussenhandelsbelege.map { it.runde } +
            sicht.zentralbankGeldschoepfungen.map { it.runde } + sicht.inflationsHistorie.map { it.runde }
    }
    key(sicht.betrachtenderSpieler) {
        Spielabschluss(ergebnis, namen, runden, sicht.zentralbankGeldschoepfungen,
            karte = { runde ->
                val karte = sicht.karte
                if (runde == sicht.runde && karte != null) {
                    RueckblickKarte(SpielUiReferenz(karte)) { karte.zu3DModell(spielerReihenfolge = namen.keys.toList()) }
                } else FehlendeKarte()
            },
            buchungen = { runde ->
                sicht.inflationsHistorie.lastOrNull { it.runde == runde }?.let {
                    Text("Preisinflation · ${it.wert.zuProzentString()}")
                }
                Rundenbelege(sicht.handelsbelege, sicht.archiv(), runde)
            },
        )
    }
}

@Composable
private fun Spielabschluss(
    ergebnis: SpielErgebnis,
    namen: Map<SpielerId, String>,
    runden: Set<Int>,
    geldschoepfungen: List<ZentralbankGeldschoepfung>,
    karte: @Composable (Int) -> Unit,
    buchungen: @Composable (Int) -> Unit,
    beiSchliessen: () -> Unit = {},
    fortsetzung: (@Composable () -> Unit)? = null,
) {
    var offen by rememberSaveable(ergebnis) { mutableStateOf(true) }
    var runde by rememberSaveable(ergebnis) { mutableIntStateOf(ergebnis.endRunde) }
    if (!offen) {
        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(bottom = 84.dp), contentAlignment = Alignment.BottomCenter) {
            SpielTaste("Spielergebnis", Zeichen.Pruefen, grund = blattFarben.kopf) { offen = true }
        }
        return
    }
    val auswahl = remember(ergebnis, runden) { (runden + ergebnis.endRunde).sortedDescending() }
    LaunchedEffect(auswahl) { if (runde !in auswahl) runde = ergebnis.endRunde }
    val grund = when (ergebnis.grund) {
        SpielEndeGrund.REGULAERER_SIEG -> "Regulärer Sieg"
        SpielEndeGrund.LETZTER_SPIELFAEHIGER_SPIELER -> "Letzter spielfähiger Spieler"
        SpielEndeGrund.ALLE_AUSGESCHIEDEN -> "Alle ausgeschieden"
        SpielEndeGrund.UNENTSCHIEDEN -> "Unentschieden"
    }
    SpielVollbildDialog("Spielergebnis", { beiSchliessen(); offen = false }, darstellung = Darstellung.ARTIKEL,
        kontext = "Ende in Runde ${ergebnis.endRunde}", rueckweg = "Zum Brett") {
        BlattBereich { mass ->
            val platzierung: @Composable () -> Unit = {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val sieger = ergebnis.gewinner
                    Text(if (sieger == null) grund else "Gewonnen · ${namen[sieger] ?: sieger.wert}",
                        style = MaterialTheme.typography.headlineSmall, color = Gold)
                    if (sieger != null) Text(grund)
                    fortsetzung?.invoke()
                    ergebnis.platzierungen.forEachIndexed { index, id ->
                        val status = if (id in ergebnis.ausgeschiedeneSpieler) " · ausgeschieden" else ""
                        Text("${index + 1}. ${namen[id] ?: id.wert}$status")
                    }
                }
            }
            val rueckblick: @Composable (Modifier) -> Unit = { modifier ->
                Leseblatt(modifier) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Rückblick · Runde $runde", style = MaterialTheme.typography.titleLarge)
                        val liste = rememberLazyListState(auswahl.indexOf(runde).coerceAtLeast(0))
                        LazyRow(state = liste, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(auswahl, key = { it }) { nr ->
                                FilterChip(nr == runde, { runde = nr }, label = { Text("Runde $nr") },
                                    leadingIcon = if (nr == runde) ({ Symbol(Zeichen.Ende, 18.dp) }) else null)
                            }
                        }
                        if (auswahl.size == 1) Text("Für frühere Runden liegt hier kein Verlauf vor.")
                        Text("Zentralbankbuchungen", style = MaterialTheme.typography.titleMedium)
                        val posten = geldschoepfungen.filter { it.runde == runde }
                        if (posten.isEmpty()) Text("Keine Zentralbankbuchungen für diese Runde verfügbar.")
                        posten.forEach { Text("${namen[it.spieler] ?: it.spieler.wert} · ${it.grund} · ${it.betrag.zuMarkString()}") }
                        buchungen(runde)
                        HorizontalDivider()
                        Text("Karte · Runde $runde", style = MaterialTheme.typography.titleMedium)
                        key(runde) { karte(runde) }
                    }
                }
            }
            if (mass.spalten) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(mass.rand)) {
                Column(Modifier.width(mass.seite).verticalScroll(rememberScrollState())) { platzierung() }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { rueckblick(Modifier.fillMaxWidth()) }
            } else Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                platzierung()
                rueckblick(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun Rundenbelege(belege: List<Handelsbeleg>, archiv: AnleihenArchiv, runde: Int) {
    val auswahl = archiv.copy(fremde = FremdeVertraege(), vertraege = archiv.vertraege.filter { it.runde == runde },
        aussenhandel = archiv.aussenhandel.filter { it.runde == runde },
        frieden = archiv.frieden.filter { it.runde == runde })
    val treffer = remember(SpielUiReferenz(belege), runde) { belege.filter { it.runde == runde } }
    Text("Eigene Urkunden", style = MaterialTheme.typography.titleMedium)
    val leer = treffer.isEmpty() && auswahl.vertraege.isEmpty() && auswahl.aussenhandel.isEmpty() && auswahl.frieden.isEmpty()
    if (leer) Text("Keine freigegebenen Urkunden in dieser Runde.")
    treffer.forEach { beleg ->
        Text("${beleg.nummer} · " + beleg.leistungen().joinToString(" / ") { "${it.von} gibt ${it.text}" })
    }
    auswahl.vertraege.forEach { Text("${it.titel()} · ${it.anleihe.id.wert} · ${it.preis.zuMarkString()}") }
    auswahl.frieden.forEach { Text("${it.titel()} · ${it.vertrag.krieg.wert}") }
    auswahl.aussenhandel.forEach { Text("${it.titel()} · ${it.preis.zuMarkString()}") }
    if (!leer) key(runde) { ArchivTaste(treffer, auswahl) }
}

@Composable
private fun FehlendeKarte() = Text("Für diese Runde ist keine Karte verfügbar.")

@Composable
private fun RueckblickKarte(quelle: SpielUiReferenz, erstellen: () -> Spielbrett3DModell) {
    val modell by produceState<Spielbrett3DModell?>(null, quelle) {
        value = withContext(Dispatchers.Default) { erstellen() }
    }
    modell?.let { Spielbrett3D(it, Modifier.fillMaxWidth().height(300.dp), statischeVorschau = true, eingabeAktiv = false) }
        ?: Text("Karte wird vorbereitet …")
}
