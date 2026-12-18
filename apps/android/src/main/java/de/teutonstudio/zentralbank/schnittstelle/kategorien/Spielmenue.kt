package de.teutonstudio.zentralbank.schnittstelle.kategorien

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.*
import de.teutonstudio.zentralbank.schnittstelle.theme.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import de.teutonstudio.zentralbank.spielui.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import de.teutonstudio.zentralbank.R
import de.teutonstudio.zentralbank.daten.zuordnung.zuRohstoffe
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.Spielabschnitt
import de.teutonstudio.zentralbank.fachlogik.modell.ZugPhase
import de.teutonstudio.zentralbank.fachlogik.planung.PhasenRohstoffBestand
import de.teutonstudio.zentralbank.fachlogik.planung.Laufgrenze
import de.teutonstudio.zentralbank.spielbrett.LocalVerarbeitung
import de.teutonstudio.zentralbank.spielbrett.LocalAutomatik
import de.teutonstudio.zentralbank.fachlogik.planung.Bereichsauftrag
import de.teutonstudio.zentralbank.spielbrett.BetrachtungsTransformation
import de.teutonstudio.zentralbank.spielbrett.KartenUnterleiste
import de.teutonstudio.zentralbank.spielbrett.Kartenleiste
import de.teutonstudio.zentralbank.spielbrett.LocalAktionsleistenHoehe
import de.teutonstudio.zentralbank.spielbrett.LocalKartenleiste
import de.teutonstudio.zentralbank.spielbrett.LocalPartieKamera
import de.teutonstudio.zentralbank.spielbrett.rememberBetrachtungsTransformationsStatus

enum class SpielmenueBereich(
    val beschriftung: String,
    val icon: Int,
) {
    SALDO(EventDatenseite.SALDO.titel, R.drawable.saldo),
    SCHULDEN(EventDatenseite.SCHULDEN.titel, R.drawable.debt),
    WAEHRUNGSPOLITIK(EventDatenseite.WAEHRUNGSPOLITIK.titel, R.drawable.katalog_mark),
    MARKTPLATZ(EventDatenseite.MARKTPLATZ.titel, R.drawable.market),
    AUSSENHANDEL(EventDatenseite.AUSSENHANDEL.titel, R.drawable.foreign),
    PREISE(EventDatenseite.PREISE.titel, R.drawable.katalog_mark),
    AKTIONEN("Aktionen", R.drawable.dice),
}

internal val bestandsReihenfolge = run {
    val ende = listOf(Rohstoff.STAMM, Rohstoff.BRETTER, Rohstoff.ROHOEL, Rohstoff.SCHWEROEL, Rohstoff.DIESEL)
    (Rohstoff.entries - ende.toSet()) + ende
}

internal val verarbeiteteRohstoffe = listOf(
    Rohstoff.NAHRUNG,
    Rohstoff.MEHL,
    Rohstoff.ZIEGEL,
    Rohstoff.BRETTER,
    Rohstoff.DIESEL,
    Rohstoff.SCHWEROEL,
    Rohstoff.STAHL,
)

internal val unverarbeiteteRohstoffe = listOf(
    Rohstoff.FLEISCH,
    Rohstoff.FISCH,
    Rohstoff.WOLLE,
    Rohstoff.GETREIDE,
    Rohstoff.LEHM,
    Rohstoff.STAMM,
    Rohstoff.ROHOEL,
    Rohstoff.KOHLE,
    Rohstoff.EISEN,
)

@Composable
fun Spielmenü(
    zustand: SpielZustand,
    zugText: String,
    zugZeitText: String?,
    beiBereich: (SpielmenueBereich) -> Unit,
    beiZugBeenden: () -> Unit,
    beiSpielBeenden: () -> Unit,
    modifier: Modifier = Modifier,
    kopfRechts: (@Composable (schliessen: () -> Unit) -> Unit)? = null,
    aktiverBereich: SpielmenueBereich? = null,
    beiVorraeten: (() -> Unit)? = null,
    phasenAktion: String = "Zug beenden",
    phasenAktionAktiv: Boolean = de.teutonstudio.zentralbank.fachlogik.auswertung.ZugAuswertung.kannZugBeenden(zustand),
    rohstoffPlan: PhasenRohstoffBestand? = null,
    beiBrett: () -> Unit = {},
    botHinweis: String? = null,
    planTaste: (@Composable (Boolean, () -> Unit) -> Unit)? = null,
    seiten: Spielseiten = rememberSpielseiten(zustand.aktiverSpieler),
    beiBauen: (() -> Unit)? = null,
    baut: Boolean = false,
    beiKategorie: ((AktionsBereich) -> Unit)? = null,
    laufgrenzen: List<Laufgrenze>? = null,
    beiAutomatik: ((Bereichsauftrag) -> Unit)? = null,
    kartenInhalt: @Composable BoxScope.(PaddingValues) -> Unit,
) {
    val spielerId = rohstoffPlan?.spieler ?: zustand.aktiverSpieler ?: zustand.ergebnis?.gewinner
    val spieler = zustand.spieler.firstOrNull { it.id == spielerId }
    val phase = when ((rohstoffPlan?.phase ?: zustand.zugStatus?.phase)
        .takeIf { zustand.spielabschnitt != Spielabschnitt.RUNDE_NULL }) {
        ZugPhase.Prozug -> "Prozug"
        ZugPhase.Zug -> "Zug"
        ZugPhase.Epizug -> "Epizug"
        null -> if (zustand.ergebnis != null) "Spiel beendet" else "Startaufbau"
    }
    BrettRahmen(
        spieler?.name, zustand.rundenzähler, if (zustand.alleinspiel && zustand.ergebnis == null) "Nur noch eine Runde" else phase, zustand.leitzins.zuProzentString(),
        spieler?.geldkonto?.zuMarkString(), { spieler?.rohstoffe?.get(it) ?: 0 },
        zugText, zugZeitText,
        beiBereich, beiZugBeenden, beiSpielBeenden, modifier, kopfRechts, aktiverBereich, beiVorraeten,
        phasenAktion, phasenAktionAktiv, rohstoffPlan, beiBrett, planTaste, seiten,
        botHinweis = botHinweis, beiBauen = beiBauen, baut = baut, beiKategorie = beiKategorie,
        laufgrenzen = laufgrenzen, beiAutomatik = beiAutomatik, kartenInhalt = kartenInhalt,
    )
}

/** Der Rahmen kennt nur die sichtbaren Werte des aktuellen Platzes. */
@Composable
internal fun BrettRahmen(
    name: String?,
    runde: Int,
    phase: String,
    leitzins: String,
    geld: String?,
    bestand: (Rohstoff) -> Int,
    zugText: String,
    zugZeitText: String?,
    beiBereich: (SpielmenueBereich) -> Unit,
    beiZugBeenden: () -> Unit,
    beiSpielBeenden: () -> Unit,
    modifier: Modifier,
    kopfRechts: (@Composable (schliessen: () -> Unit) -> Unit)?,
    aktiverBereich: SpielmenueBereich?,
    beiVorraeten: (() -> Unit)?,
    phasenAktion: String,
    phasenAktionAktiv: Boolean,
    rohstoffPlan: PhasenRohstoffBestand?,
    beiBrett: () -> Unit,
    planTaste: (@Composable (Boolean, () -> Unit) -> Unit)?,
    seiten: Spielseiten,
    botHinweis: String? = null,
    wlan: Boolean = false,
    anderePlaetze: List<String> = emptyList(),
    uebergeben: (String) -> Unit = {},
    beiAuswahlAufheben: (() -> Unit)? = null,
    beiBauen: (() -> Unit)? = null,
    baut: Boolean = false,
    beiKategorie: ((AktionsBereich) -> Unit)? = null,
    laufgrenzen: List<Laufgrenze>? = null,
    beiAutomatik: ((Bereichsauftrag) -> Unit)? = null,
    kartenInhalt: @Composable BoxScope.(PaddingValues) -> Unit,
) {
    var aktionen by remember(seiten) { mutableStateOf(false) }
    var verarbeitung by remember(seiten) { mutableStateOf(false) }
    fun leisteSchliessen() {
        aktionen = false
        verarbeitung = false
    }
    androidx.activity.compose.BackHandler(aktionen && seiten.offen == null) { leisteSchliessen() }
    LaunchedEffect(seiten.offen, aktiverBereich, baut, beiKategorie == null) {
        if (seiten.offen != null || aktiverBereich != null || baut || beiKategorie == null) leisteSchliessen()
    }
    var bots by rememberSaveable(name) { mutableStateOf(false) }
    val ebene = remember { Spielebene() }
    var draufsicht by rememberSaveable { mutableStateOf(false) }
    val kartenleiste = remember { Kartenleiste() }
    val brettKamera = rememberBetrachtungsTransformationsStatus()
    val kartenKamera = rememberBetrachtungsTransformationsStatus(
        BetrachtungsTransformation(neigungGrad = BetrachtungsTransformation.DRAUFSICHT_GRAD),
    )
    val aktivMenue = when {
        seiten.offen == Zusatzseite.MEHR -> BrettMenue.MEHR
        seiten.offen != null -> null
        aktiverBereich == SpielmenueBereich.MARKTPLATZ || aktiverBereich == SpielmenueBereich.AUSSENHANDEL ||
            aktiverBereich == SpielmenueBereich.PREISE -> BrettMenue.HANDEL
        aktiverBereich != null && aktiverBereich != SpielmenueBereich.AKTIONEN -> BrettMenue.FINANZEN
        else -> null
    }
    val datenseite = aktivMenue == BrettMenue.HANDEL || aktivMenue == BrettMenue.FINANZEN
    val navigation: @Composable ((() -> Unit)?) -> Unit = { vorWechsel ->
        fun wechseln() {
            vorWechsel?.invoke()
            seiten.offen = null
        }
        BoxWithConstraints(Modifier.fillMaxWidth().testTag("spiel-navigation").background(blattFarben.kopf)) {
            val schrift = LocalDensity.current.fontScale
            val kompakt = maxWidth < 840.dp * schrift
            val siegel = maxWidth >= 760.dp * schrift
            val fest = maxWidth >= 600.dp
            val kompakterBestand = maxWidth < 1500.dp * schrift
            Column(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    // Auf dem Tablet bleiben Spieler und Phase beim Scrollen der Ziele stehen.
                    val spielinfo: @Composable () -> Unit = {
                        if (siegel) MarkSiegel(klein = true)
                        Column(Modifier.widthIn(max = if (kompakt) 166.dp else 295.dp).padding(end = 14.dp)) {
                            Text(if (wlan) "Ansicht: $name" else if (kompakt) name ?: "Spiel" else stringResource(R.string.app_name),
                                color = Elfenbein, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = if (kompakt) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge)
                            val person = if (kompakt || name == null || wlan) "" else "$name · "
                            Text("${person}Runde $runde · $phase", color = Gold,
                                maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (fest) spielinfo()
                    Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (!fest) spielinfo()
                        // Das Aktionsfenster am Rundenanfang liegt am Rand der aktiven Ansicht.
                        val brettSichtbar = !bots && seiten.offen == null && !datenseite && vorWechsel == null
                        AnsichtTaste("Brett", Zeichen.Brett, brettSichtbar && !draufsicht) {
                            wechseln()
                            draufsicht = false
                            beiBrett()
                        }
                        AnsichtTaste("Karte", Zeichen.Karte, brettSichtbar && draufsicht) {
                            wechseln()
                            draufsicht = true
                            beiBrett()
                        }
                        BrettMenue.entries.forEach { ziel ->
                            if (ziel == BrettMenue.BOTS && kopfRechts == null) return@forEach
                            val hinweis = botHinweis.takeIf { ziel == BrettMenue.BOTS }
                            val aktiv = if (ziel == BrettMenue.BOTS) bots else ziel == aktivMenue
                            AnsichtTaste(ziel.titel, ziel.symbol, aktiv, hinweis) {
                                if (aktiv) return@AnsichtTaste
                                if (ziel != BrettMenue.BOTS) wechseln()
                                when (ziel) {
                                    BrettMenue.HANDEL -> beiBereich(SpielmenueBereich.MARKTPLATZ)
                                    BrettMenue.FINANZEN -> beiBereich(SpielmenueBereich.SALDO)
                                    BrettMenue.MEHR -> {
                                        if (datenseite) beiBrett()
                                        seiten.offen = Zusatzseite.MEHR
                                    }
                                    BrettMenue.BOTS -> bots = true
                                }
                            }
                        }
                    }
                    if (planTaste != null) Box(Modifier.widthIn(max = this@BoxWithConstraints.maxWidth * .38f)) {
                        planTaste(seiten.zugplan) {
                            if (!seiten.zugplan) {
                                wechseln()
                                if (datenseite) beiBrett()
                                seiten.offen = Zusatzseite.ZUGPLAN
                            }
                        }
                    }
                }
                HorizontalDivider(color = Gold.copy(alpha = .2f))
                Rohstoffleiste("Bestand", geld, rohstoffPlan, kompakt = kompakterBestand, bestand = bestand)
                HorizontalDivider(color = Gold.copy(alpha = .35f))
            }
        }
    }
    val kopf: @Composable () -> Unit = { navigation(null) }
    val fuss: @Composable (vorWechsel: () -> Unit) -> Unit = { vorWechsel ->
        val steuerung = kartenleiste.steuerung
        Column(Modifier.fillMaxWidth()) {
            if (aktionen && beiKategorie != null) {
                Row(Modifier.fillMaxWidth().background(blattFarben.kopf).testTag("aktionsleiste")
                    .horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SpielTaste("Verarbeitung", Zeichen.Ebenen, Modifier.testTag("verarbeitung"),
                        betont = verarbeitung, aktiv = !laufgrenzen.isNullOrEmpty()) { verarbeitung = !verarbeitung }
                    AktionsBereich.entries.forEach { bereich ->
                        val titel = if (bereich == AktionsBereich.KI) "KI"
                            else bereich.name.lowercase().replaceFirstChar(Char::uppercase)
                        SpielTaste(titel, Zeichen.Weiter, Modifier.testTag("aktion:${bereich.name}")) {
                            leisteSchliessen()
                            beiKategorie(bereich)
                        }
                    }
                }
            }
        KartenUnterleiste(steuerung, Modifier.festeUnterleiste(), beiBedienung = {
            // Eine von unten geöffnete Seite gibt den Blick auf die gewählte Ansicht frei.
            if (seiten.vonUnten) {
                vorWechsel()
                seiten.offen = null
            }
        }) { kartentasten ->
            val rechts = maxWidth * .56f
            Row(Modifier.fillMaxWidth().testTag("spiel-unterleiste").background(blattFarben.kopf).padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                    SpielTaste("Aktionen", Zeichen.Ebenen, Modifier.testTag("spiel-bereich:AKTIONEN"),
                        betont = aktionen || seiten.offen == null && aktiverBereich == SpielmenueBereich.AKTIONEN) {
                        vorWechsel()
                        seiten.offen = null
                        if (beiKategorie == null) beiBereich(SpielmenueBereich.AKTIONEN)
                        else if (aktionen) leisteSchliessen()
                        else {
                            if (baut) beiBauen?.invoke()
                            beiBrett()
                            aktionen = true
                        }
                    }
                    if (beiBauen != null) SpielTaste("Bauen", Zeichen.Bauen,
                        Modifier.testTag("spiel-bauen"), betont = baut && seiten.offen == null) {
                        vorWechsel()
                        seiten.offen = null
                        beiBauen()
                    }
                    if (beiVorraeten != null) AnsichtTaste("Vorräte", Zeichen.Lager,
                        seiten.offen == Zusatzseite.VORRAETE) {
                        if (seiten.offen != Zusatzseite.VORRAETE) {
                            vorWechsel()
                            beiVorraeten()
                        }
                    }
                    beiAuswahlAufheben?.let { aufheben ->
                        SpielTaste("Kartenauswahl aufheben", Zeichen.Schliessen) {
                            vorWechsel()
                            seiten.offen = null
                            aufheben()
                        }
                    }
                    if (steuerung != null) {
                        VerticalDivider(Modifier.padding(horizontal = 12.dp).height(28.dp), color = Gold.copy(alpha = .4f))
                        kartentasten()
                    }
                }
                SpielTaste(phasenAktion, Zeichen.Ende, Modifier.widthIn(max = rechts), betont = phasenAktionAktiv, aktiv = phasenAktionAktiv) {
                    vorWechsel()
                    seiten.offen = null
                    leisteSchliessen()
                    beiZugBeenden()
                }
            }
        }
        }
    }
    val leisten = Spielleisten({ navigation(it) }, fuss, seiten, ebene)
    val bestandszeile: @Composable () -> Unit = {
        Rohstoffleiste("Bestand", geld, rohstoffPlan, kompakt = true, bestand = bestand)
    }
    CompositionLocalProvider(LocalSpielleisten provides leisten, LocalBestandszeile provides bestandszeile) {
        val sichtbar = if (ebene.kinder == 0) modifier else modifier.clearAndSetSemantics { }
        SpielrandLayout(kopf, { Box(Modifier.size(0.dp)) }, sichtbar, unterleiste = { fuss {} }) { freiraum, aktionsHoehe ->
            CompositionLocalProvider(
                LocalPartieKamera provides if (draufsicht) kartenKamera else brettKamera,
                LocalKartenleiste provides kartenleiste,
                LocalAktionsleistenHoehe provides aktionsHoehe,
                LocalAutomatik provides beiAutomatik,
                LocalVerarbeitung provides laufgrenzen?.takeIf { verarbeitung && aktionen && !baut },
            ) {
                kartenInhalt(freiraum)
            }
        }
        if (seiten.offen == Zusatzseite.MEHR) {
            seiten.zustand.SaveableStateProvider(Zusatzseite.MEHR.name) {
                val schliessen = { seiten.schliessen(Zusatzseite.MEHR) }
                MehrDialog(schliessen, { seiten.offen = null }) {
                    PartieUebersicht(name, runde, phase, leitzins, zugText, zugZeitText, wlan,
                        anderePlaetze, { schliessen(); uebergeben(it) }, schliessen, { schliessen(); beiSpielBeenden() })
                }
            }
        }
    }
    if (bots) SpielDialog(onDismissRequest = { bots = false }) {
        Surface(shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.End) {
                kopfRechts?.invoke { bots = false }
                TextButton(onClick = { bots = false }) { Text("Schließen") }
            }
        }
    }
}

@Composable
private fun AnsichtTaste(titel: String, zeichen: Zeichen, ausgewaehlt: Boolean, hinweis: String? = null, beiKlick: () -> Unit) {
    val fokus = remember { BringIntoViewRequester() }
    LaunchedEffect(ausgewaehlt) { if (ausgewaehlt) fokus.bringIntoView() }
    SpielTaste(titel, zeichen, Modifier.bringIntoViewRequester(fokus).semantics {
        role = Role.Tab
        selected = ausgewaehlt
    }, betont = ausgewaehlt, rahmen = if (hinweis != null) Gold else null,
        hinweis = hinweis, beiKlick = beiKlick)
}

@Composable
private fun MehrDialog(schliessen: () -> Unit, minimieren: () -> Unit, partie: @Composable () -> Unit) {
    val entwuerfe = LocalEntwuerfe.current
    val seiten = buildList {
        add(DialogReiter.PARTIE)
        if (entwuerfe != null) add(DialogReiter.ENTWUERFE)
        add(DialogReiter.REGELBUCH)
        add(DialogReiter.PDF)
    }
    var auswahl by rememberSaveable { mutableStateOf(DialogReiter.PARTIE) }
    val aktuell = auswahl.takeIf { it in seiten } ?: DialogReiter.PARTIE
    val inhalte = rememberSaveableStateHolder()
    SpielVollbildDialog(aktuell.titel, schliessen, beiMinimieren = minimieren, hauptseite = true,
        darstellung = if (aktuell == DialogReiter.REGELBUCH) Darstellung.REGELBUCH else Darstellung.TABELLE,
        reiter = { DialogReiterLeiste(seiten, aktuell) { auswahl = it } }) {
        inhalte.SaveableStateProvider(aktuell.name) {
            when (aktuell) {
                DialogReiter.ENTWUERFE -> entwuerfe?.invoke(schliessen)
                DialogReiter.REGELBUCH -> KatalogInhalt()
                DialogReiter.PDF -> BlattBereich {
                    Leseblatt(Modifier.fillMaxSize()) { zeigeHandbuch(Modifier.fillMaxSize()) }
                }
                else -> partie()
            }
        }
    }
}

@Composable
private fun PartieUebersicht(
    name: String?, runde: Int, phase: String, leitzins: String, zugText: String, zugZeitText: String?,
    wlan: Boolean, anderePlaetze: List<String>, uebergeben: (String) -> Unit, weiter: () -> Unit, beenden: () -> Unit,
) {
    BlattBereich { mass ->
        Column(Modifier.align(Alignment.TopCenter).widthIn(max = 680.dp).fillMaxWidth()
            .verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(mass.rand)) {
            Leseblatt(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (wlan) "WLAN-Partie" else "Lokale Partie", style = MaterialTheme.typography.headlineMedium)
                    if (name != null) Kennzahl(if (wlan) "Ansicht" else "Spieler", name)
                    Kennzahl("Runde $runde", phase)
                    if (zugText.isNotBlank()) Kennzahl("Zug", zugText)
                    if (zugZeitText != null) Kennzahl("Spielzeit", "$zugZeitText Uhr")
                    Kennzahl("Leitzins", leitzins)
                }
            }
            if (anderePlaetze.isNotEmpty()) {
                Text("Gerät übergeben", style = MaterialTheme.typography.titleLarge)
                anderePlaetze.forEach { platz ->
                    SpielTaste("An $platz übergeben", Zeichen.Spieler, Modifier.fillMaxWidth(), rahmen = Gold) { uebergeben(platz) }
                }
            }
            SpielTaste("Zurück zum Brett", Zeichen.Karte, Modifier.fillMaxWidth(), betont = true, beiKlick = weiter)
            SpielTaste(if (wlan) "Verbindung verlassen" else "Spielstand beenden", Zeichen.Schliessen,
                Modifier.fillMaxWidth(), beiKlick = beenden)
        }
    }
}

private enum class BrettMenue(val titel: String, val symbol: Zeichen) {
    HANDEL("Handel", Zeichen.Handel),
    FINANZEN("Finanzen", Zeichen.Finanzen),
    MEHR("Mehr", Zeichen.Menue),
    BOTS("Bots", Zeichen.Spieler),
}

@Composable
internal fun Rohstoffleiste(
    titel: String,
    geld: String?,
    rohstoffPlan: PhasenRohstoffBestand? = null,
    kompakt: Boolean = false,
    bestand: (Rohstoff) -> Int,
) {
    Surface(color = blattFarben.kopf, contentColor = Elfenbein) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = if (kompakt) 0.dp else 4.dp)
            .heightIn(min = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(if (kompakt) 5.dp else 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(titel, color = Gold, style = MaterialTheme.typography.bodySmall)
            MarkSymbol()
            Text(geld ?: "–", style = MaterialTheme.typography.bodyMedium)
            RohstoffBestandsGruppen(rohstoffPlan, kompakt, bestand)
        }
    }
}

@Composable
internal fun RohstoffBestandsGruppen(rohstoffPlan: PhasenRohstoffBestand? = null, kompakt: Boolean = false, bestand: (Rohstoff) -> Int) {
    var katalogRohstoff by rememberSaveable { mutableStateOf<Rohstoff?>(null) }
    Row(horizontalArrangement = Arrangement.spacedBy(if (kompakt) 1.dp else 7.dp)) {
        bestandsReihenfolge.forEach { art ->
            RohstoffBestandsKarte(art, bestand(art), rohstoffPlan, kompakt) { katalogRohstoff = art }
        }
    }
    katalogRohstoff?.let { KatalogDialog(it) { katalogRohstoff = null } }
}

@Composable
private fun RohstoffBestandsKarte(rohstoff: Rohstoff, bestand: Int, plan: PhasenRohstoffBestand?, kompakt: Boolean, beiKlick: () -> Unit) {
    val darstellung = rohstoff.zuRohstoffe()
    val name = darstellung.str.replaceFirstChar(Char::uppercase)
    val oben = plan?.phasenstart?.getOrDefault(rohstoff, 0) ?: bestand
    val unten = plan?.mitPlan?.getOrDefault(rohstoff, 0)
    val richtung = unten?.compareTo(requireNotNull(plan).ohnePlan.getOrDefault(rohstoff, 0)) ?: 0
    val vorschaufarbe = when {
        richtung < 0 -> Color(0xFFFFB694)
        richtung > 0 -> Color(0xFF91E5A5)
        else -> LocalContentColor.current
    }
    Surface(
        modifier = Modifier.testTag("rohstoff-bestand:${rohstoff.name}")
            .clickable(role = Role.Button, onClickLabel = "$name im Katalog öffnen", onClick = beiKlick)
            .semantics {
                stateDescription = if (unten == null) "$name, Bestand $oben" else {
                    val aenderung = when {
                        richtung > 0 -> "Zuwachs"
                        richtung < 0 -> "Verbrauch"
                        else -> "keine Planänderung"
                    }
                    "$name, Phasenbeginn $oben, nach Planung $unten, $aenderung"
                }
            },
        shape = MaterialTheme.shapes.medium,
        color = Color.Transparent,
        contentColor = LocalContentColor.current,
    ) {
        Row(
            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).padding(horizontal = if (kompakt) 1.dp else 4.dp),
            horizontalArrangement = Arrangement.spacedBy(if (kompakt) 2.dp else 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(if (kompakt) 30.dp else 44.dp).testTag("rohstoff-symbol:${rohstoff.name}"),
                contentAlignment = Alignment.Center,
            ) {
                zeigeRohstoff(rohstoff = darstellung, iconSize = if (kompakt) 32.dp else 48.dp, text = false)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(oben.toString(), Modifier.testTag("rohstoff-start:${rohstoff.name}"),
                    style = MaterialTheme.typography.titleSmall)
                if (unten != null) {
                    Text(unten.toString(), Modifier.testTag("rohstoff-plan:${rohstoff.name}"),
                        color = vorschaufarbe, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun SpielmenueDialog(
    titel: String,
    beiSchliessen: () -> Unit,
    regelwerkAbschnitt: RegelwerkAbschnitt = LocalRegelwerkAbschnitt.current,
    inhalt: @Composable () -> Unit,
) {
    SpielDialog(
        onDismissRequest = beiSchliessen,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.92f).fillMaxHeight(0.9f),
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 8.dp,
            shadowElevation = 12.dp,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp, top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(titel, modifier = Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                    TextButton(onClick = beiSchliessen) { Text("Schließen") }
                }
                RegelwerkSchaltflaeche(regelwerkAbschnitt, Modifier.padding(horizontal = 10.dp))
                Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(10.dp)) {
                    inhalt()
                }
            }
        }
    }
}
