package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.schnittstelle.theme.SpielHinweis
import de.teutonstudio.zentralbank.R
import de.teutonstudio.zentralbank.fachlogik.modell.KartenKante
import de.teutonstudio.zentralbank.fachlogik.auswertung.BewegungsKosten
import de.teutonstudio.zentralbank.schnittstelle.kategorien.WarenkorbStatus
import de.teutonstudio.zentralbank.schnittstelle.eingabe.WarenkorbBearbeitenDialog
import de.teutonstudio.zentralbank.daten.zuordnung.zuRohstoff
import de.teutonstudio.zentralbank.daten.zuordnung.zuRohstoffe
import de.teutonstudio.zentralbank.fachlogik.modell.Basispunkte
import de.teutonstudio.zentralbank.fachlogik.engine.AKTUELLE_REGEL_VERSION

import de.teutonstudio.zentralbank.schnittstelle.ausgabe.RegelwerkAbschnitt
import de.teutonstudio.zentralbank.protokoll.ArbeitsbereichAntwortDto

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.Zoom
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer.LineProvider.Companion.series
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoScrollState
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoZoomState
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.planung.baukosten
import de.teutonstudio.zentralbank.fachlogik.beobachtung.SpielBeobachtung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.SpielerBeobachtung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.AussenhandelsBilanzBeobachtung
import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp
import de.teutonstudio.zentralbank.fachlogik.modell.EckGebaeudeTyp
import de.teutonstudio.zentralbank.fachlogik.modell.FeldAnlage
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.KartenEcke
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.ZugPhase
import de.teutonstudio.zentralbank.schnittstelle.DiagrammLegendenEintrag
import de.teutonstudio.zentralbank.schnittstelle.UmschaltbareDiagrammLegende
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.SaldoBauwerke
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.gebauteBauteile
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.bauteilIconPfadOderNull
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.rohstoffIconPfad
import de.teutonstudio.zentralbank.schnittstelle.kategorien.RohstoffBestandsGruppen
import de.teutonstudio.zentralbank.schnittstelle.theme.Elfenbein
import de.teutonstudio.zentralbank.schnittstelle.theme.SpielTaste
import de.teutonstudio.zentralbank.schnittstelle.theme.Zeichen
import de.teutonstudio.zentralbank.schnittstelle.theme.blattFarben
import de.teutonstudio.zentralbank.spielbrett.KartenSpielBildschirm
import de.teutonstudio.zentralbank.spielbrett.alsStartbauAktion
import de.teutonstudio.zentralbank.schnittstelle.kategorien.BrettRahmen
import de.teutonstudio.zentralbank.schnittstelle.kategorien.AktionsBereich
import de.teutonstudio.zentralbank.spielbrett.spielzugZeitfenster
import de.teutonstudio.zentralbank.schnittstelle.kategorien.SpielmenueBereich
import de.teutonstudio.zentralbank.schnittstelle.farbe
import de.teutonstudio.zentralbank.schnittstelle.lesbareSchriftfarbe
import de.teutonstudio.zentralbank.schnittstelle.markAchsenFormatter
import de.teutonstudio.zentralbank.schnittstelle.rememberDiagrammLegendenStatus
import de.teutonstudio.zentralbank.schnittstelle.rememberLinienMitGepunkteterAktuellerRunde
import de.teutonstudio.zentralbank.schnittstelle.rememberVollrundenachse
import de.teutonstudio.zentralbank.schnittstelle.stueckAchsenFormatter

internal val WlanPreisReihen = SemanticsPropertyKey<List<String>>("WlanPreisReihen")
internal val WlanPreisZoom = SemanticsPropertyKey<Float>("WlanPreisZoom")
internal val WlanPreisScroll = SemanticsPropertyKey<Float>("WlanPreisScroll")
internal val WlanBilanzReihenSichtbar = SemanticsPropertyKey<List<String>>("WlanBilanzReihenSichtbar")
internal val WlanBilanzPunkte = SemanticsPropertyKey<List<Int>>("WlanBilanzPunkte")
internal val WlanBilanzZoom = SemanticsPropertyKey<Float>("WlanBilanzZoom")
internal val WlanBilanzScroll = SemanticsPropertyKey<Float>("WlanBilanzScroll")

/**
 * Vollständige Mehrspieler-HUD. Sie verwendet nur die vom Host gelieferte
 * Beobachtung und konkrete erlaubte Aktionen; der Client leitet keine Aktion
 * aus einer Kartenposition oder einem Preis selbst ab.
 */
@Composable
fun WlanPartieHud(
    ui: SpielUiZustand,
    beiAktion: (SpielInteraktion) -> Unit,
    beiVerlassen: () -> Unit,
    modifier: Modifier = Modifier,
    geraeteSpieler: List<String> = emptyList(),
    betrachteterSpieler: String? = null,
    beiSpielerwechsel: (String) -> Unit = {},
    arbeitsbereichAntwort: ArbeitsbereichAntwortDto? = null,
    beiArbeitsbereichAenderung: (SpielEventArbeitsbereich) -> Unit = {},
    beiEntwurfAusfuehren: ((SpielInteraktion, (Boolean) -> Unit) -> Unit)? = null,
    planAntwort: de.teutonstudio.zentralbank.protokoll.SpielBeobachtungAntwortDto? = null,
    beiBereichsauftrag: (de.teutonstudio.zentralbank.fachlogik.planung.Bereichsauftrag) -> Unit = {},
    beiPlanAendern: (String?, SpielAktion?) -> Unit = { _, _ -> },
    beiLegacyPreisAendern: (String, Geld) -> Unit = { _, _ -> },
    beiPlanAlternativen: (String, (List<SpielAktion>) -> Unit) -> Unit = { _, ergebnis -> ergebnis(emptyList()) },
    beiLagerbericht: suspend (SpielAktion.LagerAktion.Verlagern, Long) ->
        de.teutonstudio.zentralbank.fachlogik.auswertung.LagerVerlagerungsbericht = { _, _ ->
            error("Keine Verbindung zur Lagerprüfung.")
        },
    beiBewegungskosten: suspend (Set<String>, Long, KartenKante) -> BewegungsKosten? = { _, _, _ -> null },
    beiBewegungsZiele: suspend (Set<String>, Long) -> List<SpielAktion> = { _, _ -> error("Keine Verbindung zur Bewegungsprüfung.") },
) {
    val beobachtung = ui.beobachtung ?: run {
        SpielUiBildschirm(ui, beiAktion, modifier)
        return
    }
    var gezeigteRunde by remember(betrachteterSpieler) { mutableStateOf(beobachtung.runde) }
    val nacht = de.teutonstudio.zentralbank.spielbrett.rememberNachtFortschritt(
        beobachtung.runde.takeIf { gezeigteRunde > 0 && it == gezeigteRunde + 1 },
    ) { gezeigteRunde = beobachtung.runde }
    LaunchedEffect(beobachtung.runde) {
        if (nacht == null) gezeigteRunde = beobachtung.runde
    }
    var uebergabe by androidx.compose.runtime.saveable.rememberSaveable(betrachteterSpieler) {
        mutableStateOf<String?>(null)
    }
    val ziel = uebergabe
    if (ziel != null && ziel in geraeteSpieler && ziel != betrachteterSpieler) {
        Surface(modifier.fillMaxSize(), color = blattFarben.grund) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally) {
                de.teutonstudio.zentralbank.schnittstelle.theme.MarkSiegel()
                Text("Gerät an $ziel übergeben", color = Elfenbein)
                Button(onClick = { beiSpielerwechsel(ziel) }) { Text("Weiter als $ziel") }
                TextButton(onClick = { uebergabe = null }) {
                    Text("Zurück zu $betrachteterSpieler", color = Elfenbein)
                }
            }
        }
        return
    }
    var arbeitsbereich by remember(beobachtung.betrachtenderSpieler, beobachtung.ergebnis) {
        mutableStateOf(SpielEventArbeitsbereich())
    }
    var arbeitsbereichFehler by remember(beobachtung.betrachtenderSpieler) { mutableStateOf<String?>(null) }
    var truppenAuswahlOffen by remember(beobachtung.betrachtenderSpieler) { mutableStateOf(false) }
    val hatTruppenAuswahl = ui.bewegungsStapel?.isNotEmpty() == true
    val aktionsIndex = remember(ui.erlaubteAktionen, hatTruppenAuswahl) { WlanAktionsIndex(ui.erlaubteAktionen, hatTruppenAuswahl) }
    LaunchedEffect(
        arbeitsbereichAntwort?.revision,
        beobachtung.betrachtenderSpieler,
        planAntwort?.plan?.zugId ?: beobachtung.zug?.zugId,
        planAntwort?.plan?.phase ?: beobachtung.zug?.phase,
    ) {
        if (beobachtung.ergebnis != null) return@LaunchedEffect
        val geladen = arbeitsbereichAntwort
            ?.takeIf { it.spieler == beobachtung.betrachtenderSpieler.wert }
            ?.let { antwort ->
                arbeitsbereichFehler = null
                SpielEventArbeitsbereichCodec.dekodieren(antwort.eventSchemaVersion, antwort.inhalt)
                    .onFailure { arbeitsbereichFehler = "Der Arbeitsbereich konnte nicht wiederhergestellt werden." }
                    .getOrDefault(SpielEventArbeitsbereich())
            } ?: arbeitsbereich
        val abgeglichen = SpielEventReducer.phaseAbgleichen(
            geladen,
            planAntwort?.plan?.zugId ?: beobachtung.zug?.zugId?.takeIf { beobachtung.runde > 0 },
            planAntwort?.plan?.phase?.toString() ?: beobachtung.zug?.phase?.toString()?.takeIf { beobachtung.runde > 0 },
        )
        val validiert = aktionsIndex.validieren(abgeglichen, ui.revision)
        arbeitsbereich = validiert
        if (validiert != geladen) beiArbeitsbereichAenderung(validiert)
    }
    // Neue erlaubte Aktionen können sich auch ohne Zug-/Phasenwechsel ergeben.
    // Dabei nur den aktuellen lokalen Arbeitsbereich prüfen, nicht den alten Hoststand neu laden.
    LaunchedEffect(ui.revision, aktionsIndex) {
        if (beobachtung.ergebnis != null) return@LaunchedEffect
        val validiert = aktionsIndex.validieren(arbeitsbereich, ui.revision)
        if (validiert != arbeitsbereich) {
            arbeitsbereich = validiert
            beiArbeitsbereichAenderung(validiert)
        }
    }
    fun speichern(neu: SpielEventArbeitsbereich) {
        if (beobachtung.ergebnis != null) {
            arbeitsbereich = neu.nurDatenseiten()
        } else {
            arbeitsbereich = neu
            beiArbeitsbereichAenderung(neu)
        }
    }
    fun kartenEntwurfOeffnen(schluessel: String) {
        speichern(
            SpielEventReducer.entwurfOeffnen(
                arbeitsbereich,
                SpielEventInhalt.Kartenentwurf(
                    werkzeug = schluessel,
                    ortsauswahlAktiv = true,
                ),
                basisRevision = arbeitsbereichAntwort?.revision,
            ),
        )
    }
    fun aktionsEntwurfOeffnen(interaktion: SpielInteraktion) {
        interaktion.aktion.anleiheZiel()?.let {
            speichern(SpielEventReducer.anleiheOeffnen(arbeitsbereich, it))
            return
        }
        speichern(
            SpielEventReducer.entwurfOeffnen(
                arbeitsbereich,
                SpielEventInhalt.Aktionsentwurf(
                    aktionsart = interaktion.beschriftung,
                    felder = mapOf("aktion" to interaktion.aktion.toString()),
                ),
                basisRevision = ui.revision,
            ),
        )
    }
    val aktivesEvent = arbeitsbereich.events.firstOrNull { it.id == arbeitsbereich.aktivesEventId }
    val kartenAuswahl = (aktivesEvent?.inhalt as? SpielEventInhalt.Kartenentwurf)?.werkzeug
    val gespeicherteTruppen = remember(aktivesEvent?.inhalt) {
        (aktivesEvent?.inhalt as? SpielEventInhalt.Kartenentwurf)?.takeIf { it.werkzeug == "krieg:Einheit bewegen" }
            ?.ausgewaehlteTruppen?.takeIf { it.isNotEmpty() }?.toSet()
    }
    LaunchedEffect(kartenAuswahl, hatTruppenAuswahl) {
        if (kartenAuswahl == "krieg:Einheit bewegen" && hatTruppenAuswahl) truppenAuswahlOffen = true
    }
    if (truppenAuswahlOffen && ui.bewegungsStapel != null) {
        fun schliessen() {
            truppenAuswahlOffen = false
            if (kartenAuswahl == "krieg:Einheit bewegen") speichern(SpielEventReducer.minimieren(arbeitsbereich))
        }
        WlanTruppenAuswahl(ui.bewegungsStapel, ui.revision, beiBewegungsZiele, beiKosten = beiBewegungskosten,
            beiAuswahl = { interaktion ->
                val entwurf = aktivesEvent?.inhalt as? SpielEventInhalt.Kartenentwurf
                truppenAuswahlOffen = false
                if (entwurf?.werkzeug == "krieg:Einheit bewegen") {
                    val ids = when (val aktion = interaktion.aktion) {
                        is SpielAktion.KriegsEinheitBewegen -> listOf(aktion.id)
                        is SpielAktion.KriegsEinheitenBewegen -> aktion.ids
                        else -> emptyList()
                    }
                    val angepasst = SpielEventReducer.aktualisieren(arbeitsbereich, aktivesEvent.copy(
                        inhalt = entwurf.copy(ausgewaehlteTruppen = ids), basisRevision = ui.revision, veraendert = true))
                    speichern(SpielEventReducer.minimieren(angepasst))
                }
                beiAktion(interaktion)
            }, beiSchliessen = ::schliessen, vorauswahl = gespeicherteTruppen)
    }
    val offeneWaffenstillstandsangebote = de.teutonstudio.zentralbank.fachlogik.auswertung.WaffenstillstandsAuswertung
        .offeneAngebote(beobachtung)
    val angebote: @Composable (Modifier) -> Unit = { platz ->
        WaffenstillstandsAnzeige(
            offene = offeneWaffenstillstandsangebote,
            namen = beobachtung.spieler.associate { it.id to it.name },
            darfHandeln = { id, aktion -> id == beobachtung.betrachtenderSpieler &&
                aktion in ui.erlaubteAktionen },
            beiEntscheidung = { _, aktion -> beiAktion(SpielInteraktionsKatalog.zuordnen(aktion)) },
            modifier = platz,
        )
    }
    val eigeneWirtschaft = beobachtung.eigeneWirtschaft
    val seiten = rememberSpielseiten(beobachtung.betrachtenderSpieler, beobachtung.zug?.zugId, beobachtung.zug?.phase)
    var pflichtFokus by remember(beobachtung.betrachtenderSpieler) { mutableStateOf<Pair<Int, KartenEcke>?>(null) }
    val lager = beobachtung.lager
    val eigenerPlan = planAntwort?.plan?.takeIf { it.spieler == beobachtung.betrachtenderSpieler }
    val anfragen = planAntwort?.gegenzeichnungen.orEmpty().filter { it.gegenpartei == beobachtung.betrachtenderSpieler }
    var gegenzeichnen by remember(anfragen) { mutableStateOf(anfragen.isNotEmpty()) }
    if (gegenzeichnen) anfragen.firstOrNull()?.let { vertrag ->
        RueckabwicklungsDialog(vertrag, beiBereichsauftrag) { gegenzeichnen = false }
    }
    val phasenwechselGeplant = eigenerPlan != null &&
        (beobachtung.zug?.zugId != eigenerPlan.zugId || beobachtung.zug?.phase != eigenerPlan.phase)
    val istAmZug = eigenerPlan != null || beobachtung.zug?.aktiverSpieler == beobachtung.betrachtenderSpieler
    val startbauzustand = remember(beobachtung.karte?.let(::SpielUiReferenz), beobachtung.startaufstellung, beobachtung.betrachtenderSpieler) {
        beobachtung.alsStartbauzustand()
    }
    var startaufstellungWirdBestaetigt by remember(beobachtung.betrachtenderSpieler) { mutableStateOf(false) }
    val auswahlAktiv = remember(aktionsIndex, kartenAuswahl) {
        kartenAuswahl?.let { schluessel ->
            aktionsIndex.enthaeltKartenWerkzeug(schluessel)
        } ?: true
    }
    LaunchedEffect(auswahlAktiv) {
        if (!auswahlAktiv && aktivesEvent?.inhalt is SpielEventInhalt.Kartenentwurf) {
            speichern(SpielEventReducer.schliessen(arbeitsbereich, aktivesEvent.id))
        }
    }
    val interaktionSichtbar: (SpielInteraktion) -> Boolean = remember(kartenAuswahl) {
        { interaktion -> kartenAuswahl == null || interaktion.aktion.kartenAuswahlSchluessel() == kartenAuswahl }
    }

    SpielEventHost(
        arbeitsbereich = arbeitsbereich,
        belege = beobachtung.handelsbelege, anleihenArchiv = beobachtung.archiv(),
        belagerungsinfos = belagerungsinfos(beobachtung.belagerungen, beobachtung.runde) { ort ->
            beobachtung.karte?.eckBauwerke?.firstOrNull { it.position == ort }?.typ
        },
        beitrittshinweise = beitrittshinweise(beobachtung.kriege, beobachtung.betrachtenderSpieler, beobachtung.runde),
        zeichner = beobachtung.betrachtenderSpieler.takeIf {
            beobachtung.ergebnis == null && nacht == null && !phasenwechselGeplant
        },
        beiUrkunde = { beiAktion(SpielInteraktionsKatalog.zuordnen(it)) },
        beiAenderung = ::speichern,
        modifier = modifier.fillMaxSize(),
        spielbrett = { fenster ->
            val phase = eigenerPlan?.phase ?: beobachtung.zug?.phase
            val abschliessen = when {
                phasenwechselGeplant && eigenerPlan?.phase == ZugPhase.Prozug -> SpielAktion.ProzugAbschliessen(eigenerPlan.zugId)
                phasenwechselGeplant -> SpielAktion.ZugBeenden
                phase == ZugPhase.Prozug -> ui.erlaubteAktionen.filterIsInstance<SpielAktion.ProzugAbschliessen>().firstOrNull()
                else -> ui.erlaubteAktionen.firstOrNull { it == SpielAktion.ZugBeenden }
            }
            val pflicht = istAmZug && beobachtung.startaufstellung == null && phase == ZugPhase.Prozug && abschliessen == null
            var pruefen by remember(eigenerPlan) { mutableStateOf(false) }
            val aktiv = (aktivesEvent?.inhalt as? SpielEventInhalt.Datenseite)?.seite
            val nameAktiv = beobachtung.spieler.find { it.id == beobachtung.zug?.aktiverSpieler }?.name
            val mengen = planAntwort?.rohstoffPlan?.takeIf { it.spieler == eigeneWirtschaft.id }
            fun phaseOeffnen(umschalten: Boolean) {
                arbeitsbereich.events.firstOrNull { it.istPhase }?.let {
                    speichern(if (umschalten) SpielEventReducer.umschalten(arbeitsbereich, it.id)
                        else arbeitsbereich.copy(aktivesEventId = it.id))
                }
            }
            BrettRahmen(
                name = eigeneWirtschaft.name, runde = beobachtung.runde,
                phase = if (beobachtung.ergebnis != null) "Spiel beendet" else (mengen?.phase ?: phase)?.anzeigename() ?: "Startaufbau",
                leitzins = Basispunkte(beobachtung.markt.leitzinsBasispunkte).zuProzentString(),
                geld = eigeneWirtschaft.geld.zuMarkString(),
                bestand = { art -> eigeneWirtschaft.rohstoffe.firstOrNull { it.rohstoff == art }?.menge ?: 0 },
                zugText = "Aktiv · ${nameAktiv ?: "–"}", zugZeitText = nacht?.let {
                    de.teutonstudio.zentralbank.spielbrett.HimmelsDarstellung.fuerNachtFortschritt(it.value).uhrzeitText
                } ?: beobachtung.zug?.let { zug ->
                    spielzugZeitfenster(beobachtung.spieler.indexOfFirst { it.id == zug.aktiverSpieler }.coerceAtLeast(0),
                        beobachtung.spieler.size.coerceAtLeast(1)).text
                },
                beiAutomatik = beiBereichsauftrag,
                laufgrenzen = planAntwort?.takeIf { it.revision == ui.revision }
                    ?.planVerlauf?.bereiche?.flatMap { it.laufgrenzen },
                beiKategorie = if (eigenerPlan?.phase != ZugPhase.Zug || phasenwechselGeplant) null else { bereich ->
                    speichern(when (bereich) {
                        AktionsBereich.HANDEL -> SpielEventReducer.datenseiteOeffnen(arbeitsbereich, EventDatenseite.MARKTPLATZ)
                        AktionsBereich.ANLEIHEN -> SpielEventReducer.datenseiteOeffnen(arbeitsbereich, EventDatenseite.SCHULDEN)
                        else -> SpielEventReducer.kategorieOeffnen(arbeitsbereich, bereich.name)
                    })
                },
                beiBereich = { bereich ->
                    if (bereich == SpielmenueBereich.AKTIONEN) phaseOeffnen(true)
                    else speichern(SpielEventReducer.dialogOeffnen(arbeitsbereich, EventDatenseite.valueOf(bereich.name)))
                },
                beiZugBeenden = {
                    if (pflicht) {
                        val ort = ui.erlaubteAktionen.filterIsInstance<SpielAktion.VerwaltungsstandortVersorgen>().firstOrNull()
                        if (ort != null) pflichtFokus = ((pflichtFokus?.first ?: 0) + 1) to ort.ecke
                        if (ort == null && ui.erlaubteAktionen.none { it is SpielAktion.VerbindlichkeitBegleichen } &&
                            beobachtung.lager?.ueberschuesse?.isNotEmpty() == true) seiten.offen = Zusatzseite.VORRAETE
                        else phaseOeffnen(false)
                    } else if (eigenerPlan?.eintraege?.isNotEmpty() == true) {
                        seiten.offen = Zusatzseite.ZUGPLAN_VON_UNTEN
                        pruefen = true
                    }
                    else abschliessen?.let { beiAktion(SpielInteraktionsKatalog.zuordnen(it)) }
                },
                beiSpielBeenden = beiVerlassen, modifier = Modifier.fillMaxSize(), kopfRechts = null,
                aktiverBereich = aktiv?.let { SpielmenueBereich.valueOf(it.name) }
                    ?: SpielmenueBereich.AKTIONEN.takeIf { aktivesEvent?.istPhase == true },
                beiVorraeten = if (beobachtung.lager != null) ({ seiten.offen = Zusatzseite.VORRAETE }) else null,
                phasenAktion = when {
                    pflicht -> "Pflichten ansehen"
                    !istAmZug -> "Am Zug · ${nameAktiv ?: "–"}"
                    phase == ZugPhase.Prozug -> "Prozug abschließen"
                    else -> "Zug beenden"
                },
                phasenAktionAktiv = pflicht || abschliessen != null, rohstoffPlan = mengen,
                beiBrett = { speichern(SpielEventReducer.minimieren(arbeitsbereich)) },
                wlan = true,
                anderePlaetze = geraeteSpieler.filterNot { it == betrachteterSpieler },
                uebergeben = { uebergabe = it },
                beiAuswahlAufheben = if (kartenAuswahl == null) null else ({
                    aktivesEvent?.let { speichern(SpielEventReducer.schliessen(arbeitsbereich, it.id)) }
                }),
                seiten = seiten,
                planTaste = if (anfragen.isNotEmpty()) ({ _, _ ->
                    Button(onClick = { gegenzeichnen = true }) { Text("Rückabwicklung (${anfragen.size})") }
                }) else if (eigenerPlan == null) null else ({ aktiv, oeffnen ->
                    ZugplanTaste(eigenerPlan, planAntwort.planKonflikte, aktiv, oeffnen)
                }),
            ) { freiraum ->
                if (startbauzustand != null) {
                    KartenSpielBildschirm(
                        zustand = startbauzustand,
                        beiEreignis = {},
                        beiRueckgaengig = {},
                        beiWiederholen = {},
                        kompakteZentrale = true,
                        spielrandFreiraum = freiraum,
                        startaufstellungAktiv = !startaufstellungWirdBestaetigt,
                        startaufstellungFehler = ui.meldung,
                        beiBauplanAusLager = { ereignisse ->
                            val aktion = SpielAktion.StartaufstellungBestaetigen(
                                beobachtung.betrachtenderSpieler, ereignisse.flatten().map { it.alsStartbauAktion() },
                            )
                            val interaktion = SpielInteraktionsKatalog.zuordnen(aktion)
                            if (beiEntwurfAusfuehren != null) {
                                startaufstellungWirdBestaetigt = true
                                beiEntwurfAusfuehren(interaktion) { startaufstellungWirdBestaetigt = false }
                            } else {
                                beiAktion(interaktion)
                            }
                            false
                        },
                    )
                } else SpielUiBildschirm(
                    ui = ui,
                    beiAktion = beiAktion,
                    modifier = Modifier.fillMaxSize(),
                    interaktionSichtbar = interaktionSichtbar,
                    globaleAktionenSichtbar = false,
                    pflichtFokus = pflichtFokus,
                    nachtFortschritt = nacht,
                    beiAnleihenregisterOeffnen = if (kartenAuswahl == null) {
                        { speichern(SpielEventReducer.datenseiteOeffnen(arbeitsbereich, EventDatenseite.SCHULDEN)) }
                    } else null,
                    wirtschaftsFreiraum = PaddingValues(
                        start = freiraum.calculateStartPadding(LocalLayoutDirection.current),
                        top = freiraum.calculateTopPadding(),
                        bottom = freiraum.calculateBottomPadding() + 16.dp,
                    ),
                )
                angebote(Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp))
                fenster(freiraum)
                seiten.Zusatzinhalt(
                    lager = if (lager == null) null else ({ schliessen ->
                        LagerDialog(lager, beobachtung.betrachtenderSpieler, beobachtung.zug?.phase.takeIf { istAmZug },
                            eigeneWirtschaft.geld, ui.revision,
                            marktpreise = beobachtung.markt.preise.associate { it.rohstoff to it.preis },
                            beiBericht = { beiLagerbericht(it, ui.revision) },
                            beiAktion = { beiAktion(SpielInteraktionsKatalog.zuordnen(it)); true },
                            beiSchliessen = schliessen,
                        )
                    }),
                    plan = if (eigenerPlan == null) null else ({ weiterplanen ->
                        PhasenPlanUebersicht(
                            eigenerPlan, planAntwort.planKonflikte,
                            beiBereichsauftrag = beiBereichsauftrag,
                            beiAendern = { id, ersatz -> beiPlanAendern(id, ersatz) },
                            beiZuruecksetzen = { beiPlanAendern(null, null) },
                            beiAbschluss = { abschliessen?.let { beiAktion(SpielInteraktionsKatalog.zuordnen(it)) } },
                            beiAlternativen = beiPlanAlternativen, beiLegacyPreisAendern = beiLegacyPreisAendern,
                            runde = beobachtung.runde, verlauf = planAntwort.planVerlauf,
                            belege = beobachtung.handelsbelege, angebote = { angebote(Modifier) },
                            vomBrettPruefen = pruefen, wlan = true, anfrageVerbraucht = { pruefen = false },
                            abschlussSperre = when {
                                phase in listOf(ZugPhase.Zug, ZugPhase.Epizug) && offeneWaffenstillstandsangebote.isNotEmpty() ->
                                    "Offene Waffenstillstandsangebote müssen zuerst erledigt werden."
                                pflicht -> "Öffne am Brett „Pflichten ansehen“, um die ausstehenden Aufgaben zu erledigen."
                                abschliessen == null -> "Der Host hat den Abschluss noch nicht freigegeben."
                                else -> null
                            },
                            beiWeiterplanen = weiterplanen,
                        )
                    }),
                )
            }
        },
    ) { event, aktualisieren ->
        when (val inhalt = event.inhalt) {
            is SpielEventInhalt.Phase -> Column {
                if (beobachtung.lager != null) TextButton(onClick = { seiten.offen = Zusatzseite.VORRAETE }) { Text("Vorräte und Überschuss") }
                planAntwort?.einigungen.orEmpty().forEach { einigung ->
                    Text(planAktionsText(einigung.aktion) + ": " + when (einigung.status) {
                        de.teutonstudio.zentralbank.fachlogik.planung.EinigungsStatus.AUSSTEHEND -> "wartet auf Zugabschluss"
                        de.teutonstudio.zentralbank.fachlogik.planung.EinigungsStatus.AUFGEHOBEN -> "aufgehoben"
                        de.teutonstudio.zentralbank.fachlogik.planung.EinigungsStatus.AUSGEFUEHRT -> "ausgeführt"
                    })
                }
                val bereich = inhalt.ausgewaehlterBereich
                WlanAktionen(
                    aktionen = ui.erlaubteAktionen.filter { bereich == null || it.wlanBereich().name == bereich },
                    istAmZug = istAmZug,
                    beiAktion = ::aktionsEntwurfOeffnen,
                    beiKartenAuswahl = ::kartenEntwurfOeffnen,
                    beiTruppenAuswahl = if (hatTruppenAuswahl && (bereich == null || bereich == AktionsBereich.TRUPPEN.name))
                        ({ truppenAuswahlOffen = true }) else null,
                )
            }
            is SpielEventInhalt.Datenseite -> {
                val antwort = planAntwort?.takeIf { it.revision == ui.revision && it.spieler == beobachtung.betrachtenderSpieler.wert }
                Kapitalansicht(inhalt.seite, antwort?.revision ?: -1L, { antwort?.kapitalverlauf.orEmpty() }) {
                    WirtschaftsSeite(
                        inhalt.seite, beobachtung, aktionen = ui.erlaubteAktionen,
                        anleiheZiel = inhalt.filter,
                        zielGelesen = { aktualisieren(event.copy(inhalt = inhalt.copy(filter = emptyMap()))) },
                        beiAnleihe = { auftrag, fertig ->
                            val interaktion = SpielInteraktionsKatalog.zuordnen((auftrag as AnleiheAuftrag.Aktion).wert)
                            if (beiEntwurfAusfuehren != null) beiEntwurfAusfuehren(interaktion, fertig)
                            else {
                                beiAktion(interaktion)
                                fertig(true)
                            }
                        },
                        beiVertrag = { angebot, _, fertig ->
                            val interaktion = SpielInteraktionsKatalog.zuordnen(angebot)
                            if (beiEntwurfAusfuehren != null) beiEntwurfAusfuehren(interaktion, fertig)
                            else {
                                beiAktion(interaktion)
                                fertig(true)
                            }
                        },
                        beiAusland = { aktionsEntwurfOeffnen(SpielInteraktionsKatalog.zuordnen(it)) },
                    ) {
                        when (inhalt.seite) {
                            EventDatenseite.PREISE -> Unit
                            EventDatenseite.SALDO -> WlanSaldo(beobachtung)
                            EventDatenseite.SCHULDEN -> WlanSchulden(beobachtung, emptyList(), ::aktionsEntwurfOeffnen)
                            EventDatenseite.WAEHRUNGSPOLITIK -> Waehrungspolitik(
                                beobachtung.runde, Basispunkte(beobachtung.markt.leitzinsBasispunkte),
                                beobachtung.markt.preisinflation, beobachtung.markt.inflationsWarenkorb,
                                planAntwort?.takeIf { it.revision == ui.revision && it.spieler == beobachtung.betrachtenderSpieler.wert }?.rundenwerte,
                                beobachtung.inflationsHistorie, zugpreise = beobachtung.preisHistorie,
                                gleitendeInflation = beobachtung.regelVersion == AKTUELLE_REGEL_VERSION,
                                inflationsRunden = beobachtung.markt.inflationsRunden,
                            )
                            EventDatenseite.MARKTPLATZ -> WlanMarktplatz(
                                beobachtung = beobachtung,
                                aktionen = ui.erlaubteAktionen,
                                beiAktion = ::aktionsEntwurfOeffnen,
                                beiKartenAuswahl = ::kartenEntwurfOeffnen,
                                beiVertrag = beiAktion,
                                beiVergleichskorbAendern = { korb ->
                                    beiAktion(SpielInteraktionsKatalog.zuordnen(SpielAktion.WarenkorbAendern(korb)))
                                },
                            )
                            EventDatenseite.AUSSENHANDEL -> WlanAussenhandel(
                                beobachtung = beobachtung,
                                aktionen = ui.erlaubteAktionen,
                                beiAktion = ::aktionsEntwurfOeffnen,
                            )
                        }
                    }
                }
            }
            is SpielEventInhalt.Aktionsentwurf -> {
                val aktion = aktionsIndex.aktion(inhalt.felder["aktion"])?.takeUnless {
                    it == SpielAktion.ZugBeenden || it is SpielAktion.ProzugAbschliessen
                }
                fun senden(a: SpielAktion) {
                    val interaktion = SpielInteraktionsKatalog.zuordnen(a)
                    val ausfuehren = beiEntwurfAusfuehren
                    if (ausfuehren == null) beiAktion(interaktion)
                    else ausfuehren(interaktion) { erfolgreich ->
                        if (erfolgreich) speichern(SpielEventReducer.schliessen(arbeitsbereich, event.id))
                        else speichern(SpielEventReducer.aktualisieren(arbeitsbereich,
                            event.copy(ungueltig = true, meldung = "Die Aktion wurde vom Host abgelehnt.")))
                    }
                }
                val ziel = aktion?.anleiheZiel()
                if (ziel != null) {
                    LaunchedEffect(event.id) {
                        speichern(SpielEventReducer.anleiheOeffnen(
                            SpielEventReducer.schliessen(arbeitsbereich, event.id), ziel))
                    }
                } else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(inhalt.aktionsart, style = MaterialTheme.typography.titleMedium)
                    Text(if (aktion == null) "Diese Aktion ist im aktuellen Spielstand nicht mehr erlaubt." else "Aktion zur Planung hinzufügen.")
                    Button(enabled = aktion != null, onClick = { aktion?.let(::senden) }) { Text("Übernehmen") }
                }
            }
            is SpielEventInhalt.Kartenentwurf -> Text("${inhalt.werkzeug.anzeigename()} auf dem Spielbrett auswählen.")
            is SpielEventInhalt.Handelsentwurf -> Text("Handelsentwurf")
            is SpielEventInhalt.Anleiheentwurf -> Text("Anleiheentwurf")
        }
    }

    arbeitsbereichFehler?.let {
        SpielHinweis(
            onDismissRequest = {},
            title = { Text("Arbeitsbereich beschädigt") },
            text = { Text(it) },
            confirmButton = {
                Button(onClick = {
                    arbeitsbereichFehler = null
                    speichern(SpielEventArbeitsbereich())
                }) { Text("Diesen Arbeitsbereich zurücksetzen") }
            },
        )
    }
}

@Composable
private fun WlanSaldo(beobachtung: SpielBeobachtung) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Regeln ${beobachtung.regelVersion}", style = MaterialTheme.typography.labelLarge)
        beobachtung.freiVerfuegbar?.let { bestand ->
            Text("Frei ${bestand.geld.zuMarkString()} · Reserviert ${(beobachtung.eigeneWirtschaft.geld - bestand.geld).zuMarkString()}")
            Text("Freie Frachter · " + beobachtung.freieFrachter.joinToString { it.id }.ifBlank { "keine" })
        }
        ArchivTaste(beobachtung.handelsbelege, beobachtung.archiv())
        beobachtung.spieler.forEach { spieler ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(spieler.name, style = MaterialTheme.typography.titleMedium)
                    Text("Geld: ${spieler.geld.zuMarkString()} · Marktwert: ${spieler.marktwert.zuMarkString()}")
                    Text("Rohstoffe: ${spieler.rohstoffe.filter { it.menge > 0 }.joinToString { "${it.rohstoff.anzeigename()} ${it.menge}" }.ifBlank { "keine" }}")
                    SaldoBauwerke(gebauteBauteile(
                        spieler.bauteile.associate { it.bauteil to it.menge },
                        beobachtung.startaufstellung?.restbestand?.get(spieler.id),
                    ))
                }
            }
        }
    }
}

@Composable
internal fun WlanSchulden(
    beobachtung: SpielBeobachtung,
    aktionen: List<SpielAktion>,
    beiAktion: (SpielInteraktion) -> Unit,
    beiNeuverschuldung: (SpielAktion.AnleiheAufstocken, (Boolean) -> Unit) -> Unit = { aktion, fertig ->
        beiAktion(SpielInteraktionsKatalog.zuordnen(aktion))
        fertig(true)
    },
) {
    val anleihen = remember(beobachtung.spieler) {
        beobachtung.spieler.flatMap { it.offeneEigeneAnleihen }
    }
    val bankanleihen = anleihen.filter { it.glaeubiger == de.teutonstudio.zentralbank.fachlogik.modell.KontoId.Bank }
        .associate { it.id to it.nennwert }
    val laufzeiten = remember(beobachtung.bankangebote, anleihen, beobachtung.betrachtenderSpieler) {
        val angebote = beobachtung.bankangebote?.filter { it.spieler == beobachtung.betrachtenderSpieler }
        if (angebote == null) emptyMap() else anleihen.filter { it.id in bankanleihen }.associate {
            it.id to de.teutonstudio.zentralbank.fachlogik.auswertung.AnleihenAuswertung
                .laufzeitBeiAbloesung(angebote, it.bankstandort)
        }
    }
    val finanzierungen = remember(aktionen, bankanleihen) {
        aktionen.filter { it is SpielAktion.AnleiheFreiwilligZurueckkaufen || it is SpielAktion.AnleiheEmittieren ||
            it is SpielAktion.AnleihenangebotErstellen || it is SpielAktion.AnleihenangebotAnnehmen ||
            it is SpielAktion.AnleihenangebotAblehnen || it is SpielAktion.AnleihenangebotZurueckziehen ||
            (it is SpielAktion.AnleiheAufstocken && it.alteAnleihe !in bankanleihen) }
    }
    LazyColumn(
        Modifier.fillMaxSize().semantics { contentDescription = "WLAN-Anleihen und Finanzierung" },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "anleihenregister") {
            Column {
                Text("Anleihenregister", style = MaterialTheme.typography.titleMedium)
                Neuverschuldung(
                    aktionen.filterIsInstance<SpielAktion.AnleiheAufstocken>(), bankanleihen,
                    beobachtung.markt.leitzinsBasispunkte, beiNeuverschuldung,
                    freiesGeld = beobachtung.freiVerfuegbar?.geld ?: beobachtung.eigeneWirtschaft.geld,
                    laufzeitJeAnleihe = laufzeiten,
                )
            }
        }
        items(beobachtung.zahlungskalender, key = { "kalender:${it.anleihe.id.wert}" }) { reihe ->
            val papier = reihe.anleihe
            val empfaenger = (reihe.empfaenger as? de.teutonstudio.zentralbank.fachlogik.modell.KontoId.Spieler)?.id?.wert ?: "Bank"
            val zins = de.teutonstudio.zentralbank.fachlogik.auswertung.AnleihenAuswertung.zinszahlung(papier)
            val von = papier.emissionsRunde + papier.geleisteteZinszahlungen + 1
            Column {
                Text("${papier.id.wert} · ${papier.emittent.wert} → $empfaenger · offen ${reihe.offen.zuMarkString()}")
                Text("Ausstehende Zinsen · ${(reihe.offen - papier.nennwert).zuMarkString()}")
                if (von < papier.faelligkeitsRunde) Text("Runde $von bis ${papier.faelligkeitsRunde - 1} · je ${zins.zuMarkString()} Zins")
                Text("Runde ${papier.faelligkeitsRunde} · ${papier.nennwert.zuMarkString()} Tilgung")
            }
        }
        items(anleihen, key = { "anleihe:${it.id.wert}" }, contentType = { "anleihe" }) { anleihe ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text("${anleihe.emittent.wert}: ${anleihe.nennwert.zuMarkString()}")
                    Text("Zins ${anleihe.zinsBasispunkte / 100.0}% · fällig in Runde ${anleihe.faelligkeitsRunde}")
                }
            }
        }
        if (anleihen.isEmpty()) item(key = "keine-anleihen") { Text("Keine offenen Anleihen.") }
        items(finanzierungen.size, key = { "finanzierung:$it" }, contentType = { "finanzierung" }) { index ->
            val interaktion = SpielInteraktionsKatalog.zuordnen(finanzierungen[index])
            OutlinedButton(onClick = { beiAktion(interaktion) }, modifier = Modifier.fillMaxWidth().testTag("wlan-finanzierung:$index")) {
                Text(interaktion.beschriftung)
            }
        }
    }
}

@Composable
internal fun WlanMarktplatz(
    beobachtung: SpielBeobachtung,
    aktionen: List<SpielAktion>,
    beiAktion: (SpielInteraktion) -> Unit,
    beiKartenAuswahl: (String) -> Unit,
    beiVergleichskorbAendern: ((Map<Rohstoff, Int>) -> Unit)? = null,
    beiVertrag: (SpielInteraktion) -> Unit = beiAktion,
) {
    val bauKarten = remember(aktionen) {
        buildMap {
            aktionen.forEach { aktion ->
                aktion.kartenAuswahlSchluessel()?.takeIf { it.startsWith("bau:") }?.let { putIfAbsent(it, aktion) }
            }
        }.entries.toList()
    }
    val handel = remember(aktionen, beobachtung.freiVerfuegbar) {
        if (beobachtung.freiVerfuegbar == null) aktionen.filterIsInstance<SpielAktion.HandelsangebotErstellen>() else emptyList()
    }
    val preisDiagramm = rememberWlanPreisDiagramm(beobachtung)
    var vergleichsDialogOffen by remember { mutableStateOf(false) }
    val markt = beobachtung.markt
    val darfKorbBearbeiten = beiVergleichskorbAendern != null &&
        beobachtung.zug?.aktiverSpieler == beobachtung.betrachtenderSpieler && beobachtung.ergebnis == null
    LazyColumn(Modifier.fillMaxSize().semantics { contentDescription = "WLAN-Marktplatz" },
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item(key = "geldpolitik") {
            WarenkorbStatus(markt.inflationsWarenkorb, markt.vergleichsWarenkorb,
                Basispunkte(markt.leitzinsBasispunkte), markt.preisinflation)
            if (darfKorbBearbeiten) OutlinedButton(onClick = { vergleichsDialogOffen = true }) {
                Text("Vergleichskorb bearbeiten")
            }
        }
        if (beobachtung.freiVerfuegbar != null) {
            item(key = "vertraege") { Vertragstisch(beobachtung, aktionen, beiVertrag) }
        }
        item(key = "preise-titel") { Text("Rohstoffpreise", style = MaterialTheme.typography.titleMedium) }
        item(key = "preisdiagramm") { preisDiagramm() }
        items(beobachtung.markt.preise, key = { "preis:${it.rohstoff.name}" }, contentType = { "preis" }) { preis ->
            val farbe = preis.rohstoff.farbe
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = farbe,
                    contentColor = farbe.lesbareSchriftfarbe(),
                ),
            ) {
                Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(preis.rohstoff.rohstoffIconPfad()),
                            contentDescription = preis.rohstoff.anzeigename(),
                            modifier = Modifier.height(32.dp),
                            contentScale = ContentScale.Fit,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(preis.rohstoff.anzeigename())
                    }
                    Text(if (preis.preis.istNull()) "Unbekannt" else preis.preis.zuMarkString(), fontWeight = FontWeight.Bold)
                }
            }
        }
        item(key = "bau-titel") { Text("Gebäude wählen", style = MaterialTheme.typography.titleMedium) }
        if (bauKarten.isEmpty()) item(key = "bau-hinweis") { Text("Bauen ist nur im eigenen Zug verfügbar.") }
        items(bauKarten, key = { it.key }, contentType = { "bau" }) { (schluessel, aktion) ->
            WlanBauKarte(
                schluessel = schluessel,
                aktion = aktion,
                beiKlick = { beiKartenAuswahl(schluessel) },
            )
        }
        if (handel.isNotEmpty()) item(key = "handel-titel") { Text("Handelsangebote", style = MaterialTheme.typography.titleMedium) }
        items(handel.size, key = { "handel:$it" }, contentType = { "handel" }) { index ->
            val interaktion = SpielInteraktionsKatalog.zuordnen(handel[index])
            OutlinedButton(onClick = { beiAktion(interaktion) },
                modifier = Modifier.fillMaxWidth().testTag("wlan-handel:$index")) { Text(interaktion.beschriftung) }
        }
    }
    if (vergleichsDialogOffen && darfKorbBearbeiten) {
        WarenkorbBearbeitenDialog(
            warenkorb = markt.vergleichsWarenkorb.mapKeys { it.key.zuRohstoffe() },
            titel = "Vergleichskorb bearbeiten",
            beiAbbruch = { vergleichsDialogOffen = false },
            beiSpeichern = { korb ->
                beiVergleichskorbAendern?.invoke(korb.mapKeys { it.key.zuRohstoff() })
                vergleichsDialogOffen = false
            },
        )
    }
}

@Composable
internal fun rememberWlanPreisDiagramm(beobachtung: SpielBeobachtung): @Composable () -> Unit {
    val historie = beobachtung.preisHistorie
    if (historie.isEmpty()) {
        return { Text("Noch keine Preisentwicklung vorhanden.") }
    }
    val legende = remember(historie) {
        Rohstoff.entries.map { rohstoff ->
            DiagrammLegendenEintrag(
                id = "wlan-preis:${rohstoff.name}",
                symbol = rohstoff.rohstoffIconPfad(),
                bezeichnung = rohstoff.anzeigename(),
                farbe = rohstoff.farbe,
            )
        }
    }
    val legendenStatus = rememberDiagrammLegendenStatus(legende)
    val sichtbare = legende.filter { legendenStatus.istSichtbar(it.id) }
    val vorbereiteteReihen by rememberWlanPreisReihen(historie)
    val reihen = remember(vorbereiteteReihen, sichtbare) {
        sichtbare.mapNotNull { eintrag ->
            val rohstoff = Rohstoff.valueOf(eintrag.id.substringAfter(':'))
            vorbereiteteReihen?.get(rohstoff)?.takeIf { it.x.isNotEmpty() }
        }
    }
    val modell = rememberWlanDiagrammModell(reihen).value
    val wirdGeladen = vorbereiteteReihen == null || (reihen.isNotEmpty() && modell == null)
    val scroll = rememberVicoScrollState()
    val zoom = rememberVicoZoomState(initialZoom = Zoom.Content)
    return { Card(Modifier.fillMaxWidth().testTag("wlan-preisdiagramm").semantics {
        this[WlanPreisReihen] = sichtbare.map { it.id }
        this[WlanPreisZoom] = zoom.value
        this[WlanPreisScroll] = scroll.value
    }) {
        Column(Modifier.padding(8.dp)) {
            Text("Preishistorie", style = MaterialTheme.typography.titleMedium)
            if (wirdGeladen) {
                Text("Preisentwicklung wird geladen …")
            } else if (modell == null) {
                Text("Für die gewählten Rohstoffe liegen noch keine Preiswerte vor.")
            } else {
                CartesianChartHost(
                    modifier = Modifier.fillMaxWidth().height(280.dp).testTag("wlan-preisplot"),
                    chart = rememberCartesianChart(
                        rememberLineCartesianLayer(
                            lineProvider = series(*rememberLinienMitGepunkteterAktuellerRunde(sichtbare).toTypedArray()),
                        ),
                        endAxis = VerticalAxis.rememberEnd(valueFormatter = markAchsenFormatter),
                        bottomAxis = rememberVollrundenachse(),
                    ),
                    model = modell,
                    scrollState = scroll,
                    zoomState = zoom,
                )
            }
            Wertetabelle("Preisverlauf", historie.size, sichtbare.map { it.bezeichnung }, zeitpunkt = { index ->
                val zeit = historie[index].zeitpunkt
                "Runde ${zeit.runde} · Sitz ${zeit.spielerSitz + 1}"
            }) { index, spalte ->
                val art = Rohstoff.valueOf(sichtbare[spalte].id.substringAfter(':'))
                historie[index].preise.firstOrNull { it.rohstoff == art }?.preis?.takeUnless { it.istNull() }?.zuMarkString()
            }
            UmschaltbareDiagrammLegende(legende, legendenStatus)
        }
    } }
}

@Composable
private fun WlanBauKarte(
    schluessel: String,
    aktion: SpielAktion,
    beiKlick: () -> Unit,
) {
    val bauteil = aktion.zuBauteilTypOderNull()
    val icon = when (aktion) {
        is SpielAktion.Offshore.BohrinselBauen -> R.drawable.wirtschaftseinheit_bohrinsel
        is SpielAktion.Offshore.OelauftragSetzen, is SpielAktion.SeewegEinrichten -> R.drawable.handelslinie_frachtschiff
        else -> bauteil?.bauteilIconPfadOderNull()
    }
    val farbe = bauteil?.farbe ?: MaterialTheme.colorScheme.secondaryContainer
    Card(
        modifier = Modifier.fillMaxWidth(),
        onClick = beiKlick,
        colors = CardDefaults.cardColors(
            containerColor = farbe,
            contentColor = farbe.lesbareSchriftfarbe(),
        ),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            icon?.let { pfad ->
                Image(
                    painter = painterResource(pfad),
                    contentDescription = schluessel.anzeigename(),
                    modifier = Modifier.height(46.dp),
                    contentScale = ContentScale.Fit,
                )
                Spacer(Modifier.width(12.dp))
            }
            Column {
                Text(schluessel.anzeigename(), style = MaterialTheme.typography.titleMedium)
                val kosten = aktion.baukosten()
                if (kosten.isNotEmpty()) Text(kosten.warenText())
                if (aktion is SpielAktion.EckGebaeudeBauen && aktion.typ == EckGebaeudeTyp.HAFEN) {
                    Text(if (aktion.seeanschluss == null) "Hafen mit Gleisanschluss"
                        else "Freie Küstenecke wählen. Der Frachter verbindet beide Häfen.")
                }
                when (aktion) {
                    is SpielAktion.Offshore.BohrinselBauen -> Text("Wähle ein freies Wasserölvorkommen.")
                    is SpielAktion.Offshore.OelauftragSetzen -> Text("Wähle eine eigene Bohrinsel und dann den Zielhafen.")
                    is SpielAktion.SeewegEinrichten -> Text("Wähle einen eigenen Hafen und dann die Verbindung.")
                    else -> Unit
                }
            }
        }
    }
}

@Composable
private fun WlanAussenhandel(
    beobachtung: SpielBeobachtung,
    aktionen: List<SpielAktion>,
    beiAktion: (SpielInteraktion) -> Unit,
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Außenhandel", style = MaterialTheme.typography.titleMedium)
        Text("Handel ist auch außerhalb des eigenen Zuges möglich.")
        WlanAussenhandelsBilanz(beobachtung.aussenhandelsHistorie)
        Rohstoff.entries.forEach { rohstoff ->
            val preis = beobachtung.markt.preise.firstOrNull { it.rohstoff == rohstoff }?.preis
            val rohstoffAktionen = aktionen.filterIsInstance<SpielAktion.MitAuslandHandeln>().filter { it.rohstoff == rohstoff }
            val farbe = rohstoff.farbe
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = farbe,
                    contentColor = farbe.lesbareSchriftfarbe(),
                ),
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(rohstoff.rohstoffIconPfad()),
                            contentDescription = rohstoff.anzeigename(),
                            modifier = Modifier.height(36.dp),
                            contentScale = ContentScale.Fit,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(rohstoff.anzeigename(), style = MaterialTheme.typography.titleMedium)
                    }
                    Text("Marktpreis: ${preis?.zuMarkString() ?: "–"}")
                    if (rohstoffAktionen.isEmpty()) Text("Kein Handel für diesen Rohstoff freigegeben.")
                    rohstoffAktionen.forEach { aktion ->
                        val einkauf = aktion.art == AussenhandelsArt.IMPORT
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("${aktion.menge} Stück · ${if (einkauf) "Kosten" else "Erlös"} ${aktion.preis.zuMarkString()}",
                                Modifier.weight(1f))
                            Button(onClick = { beiAktion(SpielInteraktionsKatalog.zuordnen(aktion)) }) {
                                Text(if (einkauf) "Import" else "Export")
                            }
                        }
                    }
                }
            }
        }
    }
}

private enum class WlanBilanzEinheit(val titel: String) { MARK("Preis"), STUECK("Stk") }

@Composable
internal fun WlanAussenhandelsBilanz(historie: List<AussenhandelsBilanzBeobachtung>) {
    if (historie.isEmpty()) {
        Text("Noch kein Außenhandel verbucht.")
        return
    }
    var einheit by remember { mutableStateOf(WlanBilanzEinheit.MARK) }
    val legende = remember(historie) {
        Rohstoff.entries.map { rohstoff ->
            DiagrammLegendenEintrag(
                id = "wlan-aussen:${rohstoff.name}",
                symbol = rohstoff.rohstoffIconPfad(),
                bezeichnung = rohstoff.anzeigename(),
                farbe = rohstoff.farbe,
            )
        }
    }
    val status = rememberDiagrammLegendenStatus(legende)
    val sichtbare = legende.filter { status.istSichtbar(it.id) }
    val vorbereitet by rememberWlanBilanzReihen(historie)
    val reihen = remember(vorbereitet, sichtbare, einheit) {
        sichtbare.mapNotNull { eintrag ->
            val rohstoff = Rohstoff.valueOf(eintrag.id.substringAfter(':'))
            when (einheit) {
                WlanBilanzEinheit.MARK -> vorbereitet?.geld?.get(rohstoff)
                WlanBilanzEinheit.STUECK -> vorbereitet?.mengen?.get(rohstoff)
            }
        }
    }
    val modell = rememberWlanDiagrammModell(reihen).value
    val scroll = rememberVicoScrollState()
    val zoom = rememberVicoZoomState(initialZoom = Zoom.Content)
    Card(Modifier.fillMaxWidth().testTag("wlan-bilanzdiagramm").semantics {
        this[WlanBilanzReihenSichtbar] = sichtbare.map { it.id }
        this[WlanBilanzPunkte] = reihen.map { it.x.size }
        this[WlanBilanzZoom] = zoom.value
        this[WlanBilanzScroll] = scroll.value
    }) {
        Column(Modifier.padding(8.dp)) {
            Text(if (einheit == WlanBilanzEinheit.MARK) "Außenhandelsbilanz (kumuliert)"
                else "Außenmengenbilanz je Runde", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WlanBilanzEinheit.entries.forEach { auswahl ->
                    FilterChip(
                        selected = einheit == auswahl,
                        onClick = { einheit = auswahl },
                        label = { Text(auswahl.titel) },
                    )
                }
            }
            if (vorbereitet == null || (reihen.isNotEmpty() && modell == null)) {
                Text("Außenhandelsbilanz wird geladen …")
            } else if (modell == null) {
                Text("Keine Rohstoffreihen ausgewählt.")
            } else CartesianChartHost(
                modifier = Modifier.fillMaxWidth().height(280.dp).testTag("wlan-bilanzplot"),
                chart = rememberCartesianChart(
                    rememberLineCartesianLayer(
                        lineProvider = series(*rememberLinienMitGepunkteterAktuellerRunde(sichtbare).toTypedArray()),
                    ),
                    endAxis = VerticalAxis.rememberEnd(
                        valueFormatter = if (einheit == WlanBilanzEinheit.MARK) {
                            markAchsenFormatter
                        } else {
                            stueckAchsenFormatter
                        },
                    ),
                    bottomAxis = rememberVollrundenachse(),
                ),
                model = modell,
                scrollState = scroll,
                zoomState = zoom,
            )
            Wertetabelle("Außenhandelsbilanz", historie.size, sichtbare.map { it.bezeichnung },
                zeitpunkt = { "Runde ${historie[it].runde}" }) { index, spalte ->
                val art = Rohstoff.valueOf(sichtbare[spalte].id.substringAfter(':'))
                if (einheit == WlanBilanzEinheit.MARK)
                    historie[index].werte.firstOrNull { it.rohstoff == art }?.geld?.zuMarkString()
                else vorbereitet?.mengen?.get(art)?.y?.get(index)?.let { "${it.toLong()} Stück" }
            }
            UmschaltbareDiagrammLegende(legende, status)
        }
    }
}

private fun SpielAktion.wlanBereich() = when (this) {
    is SpielAktion.KriegErklaeren, is SpielAktion.KriegKapitulieren -> AktionsBereich.KONFLIKT
    is SpielAktion.KriegsAllianzBeitreten, is SpielAktion.WaffenstillstandAnbieten,
    is SpielAktion.WaffenstillstandAnnehmen, is SpielAktion.WaffenstillstandAblehnen,
    is SpielAktion.WaffenstillstandZurueckziehen, is SpielAktion.FriedensvertragVorschlagen,
    is SpielAktion.KriegsurkundeBeantworten,
    is SpielAktion.FriedensvertragAnnehmen, is SpielAktion.UnabhaengigenFriedenSchliessen,
    is SpielAktion.RessourcenUebertragen -> AktionsBereich.DIPLOMATIE
    is SpielAktion.KriegsEinheitBauen, is SpielAktion.KriegsEinheitEinsetzen,
    is SpielAktion.KriegsEinheitBewegen, is SpielAktion.KriegsEinheitenBewegen -> AktionsBereich.TRUPPEN
    is SpielAktion.SpielerStilSetzen -> AktionsBereich.KI
    else -> AktionsBereich.ZUG
}

@Composable
private fun WlanAktionen(
    aktionen: List<SpielAktion>,
    istAmZug: Boolean,
    beiAktion: (SpielInteraktion) -> Unit,
    beiKartenAuswahl: (String) -> Unit,
    beiTruppenAuswahl: (() -> Unit)? = null,
) {
    val kriegsKarten = remember(aktionen) {
        aktionen.mapNotNull { it.kartenAuswahlSchluessel() }.filter { it.startsWith("krieg:") }.distinct()
    }
    val direkte = remember(aktionen) {
        aktionen.filter {
            (it is SpielAktion.Offshore || it.kartenAuswahlSchluessel() == null) &&
                it != SpielAktion.ZugBeenden && it !is SpielAktion.ProzugAbschliessen &&
                it !is SpielAktion.HandelsangebotErstellen && it !is SpielAktion.HandelsangebotAnnehmen
        }
    }
    LazyColumn(
        Modifier.fillMaxWidth().semantics { contentDescription = "WLAN-Aktionen" },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "allgemein-titel") { Text("Allgemeine Aktionen", style = MaterialTheme.typography.titleMedium) }
        items(direkte.size, key = { "direkt:$it" }, contentType = { "aktion" }) { index ->
            val aktion = direkte[index]
            val interaktion = SpielInteraktionsKatalog.zuordnen(aktion)
            val detail = when (val bezug = interaktion.bezug) {
                is SpielInteraktionsBezug.Spieler -> bezug.spieler.wert
                is SpielInteraktionsBezug.Angebot -> "Angebot ${bezug.id}"
                else -> when (aktion) {
                    is SpielAktion.MitAuslandHandeln -> {
                        val art = if (aktion.art == AussenhandelsArt.IMPORT) "Import" else "Export"
                        "$art · ${aktion.menge} ${aktion.rohstoff.anzeigename()} · ${aktion.preis.zuMarkString()}"
                    }
                    is SpielAktion.SeewegEntfernen -> aktion.id
                    is SpielAktion.Offshore -> aktion.feld.planOrt()
                    else -> null
                }
            }
            val titel = listOfNotNull(interaktion.beschriftung, detail).joinToString(" · ")
            Surface(onClick = { beiAktion(interaktion.copy(beschriftung = titel)) },
                color = blattFarben.auswahl, contentColor = blattFarben.text, shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth().testTag("wlan-direkt:$index")) {
                Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(interaktion.beschriftung, style = MaterialTheme.typography.titleSmall)
                        if (detail != null) Text(detail, style = MaterialTheme.typography.bodyMedium)
                    }
                    de.teutonstudio.zentralbank.schnittstelle.theme.Symbol(Zeichen.Weiter)
                }
            }
        }
        if (direkte.isEmpty()) item(key = "keine-direkten") {
            Text("Keine weiteren Aktionen. Handel und Finanzen erreichst du oben am Brett.")
        }
        if (kriegsKarten.isNotEmpty() || beiTruppenAuswahl != null) item(key = "krieg-titel") {
            Text("Kriegshandlungen", style = MaterialTheme.typography.titleMedium)
        }
        if (beiTruppenAuswahl != null) item(key = "truppenauswahl") {
            Button(onClick = beiTruppenAuswahl, modifier = Modifier.fillMaxWidth()) { Text("Truppen bewegen") }
        }
        if (!istAmZug) item(key = "krieg-hinweis") { Text("Kriegshandlungen sind nur im eigenen Zug möglich.") }
        items(kriegsKarten, key = { "karte:$it" }, contentType = { "karte" }) { schluessel ->
            Button(onClick = { beiKartenAuswahl(schluessel) }, modifier = Modifier.fillMaxWidth()) {
                Text(schluessel.anzeigename())
            }
        }
    }
}

internal fun SpielAktion.kartenAuswahlSchluessel(): String? = when (this) {
    is SpielAktion.HauptbahnhofPlatzieren -> "bau:Hauptbahnhof"
    is SpielAktion.EckGebaeudeBauen -> if (seeanschluss != null) "bau:Hafen über See" else "bau:${typ.anzeigename()}"
    is SpielAktion.EckGebaeudeAufwerten -> "bau:${zu.anzeigename()} aufwerten"
    is SpielAktion.SchieneBauen -> "bau:Eisenbahnlinie"
    is SpielAktion.AnlageErrichten -> "bau:${anlage.anzeigename()}"
    is SpielAktion.BelegungAbreissen -> "bau:Belegung entfernen"
    is SpielAktion.FrachtschiffBauen -> "bau:Frachtschiff"
    is SpielAktion.SeewegEinrichten -> "bau:Seeweg einrichten"
    is SpielAktion.Offshore.BohrinselBauen -> "bau:Bohrinsel"
    is SpielAktion.Offshore.OelauftragSetzen -> "bau:Ölauftrag einrichten"
    is SpielAktion.VerwaltungsruineReparieren -> "bau:Verwaltungsruine reparieren"
    is SpielAktion.VerwaltungsruineAbreissen -> "bau:Verwaltungsruine abreißen"
    is SpielAktion.KriegsEinheitBauen -> "krieg:${typ.name.lowercase().anzeigename()} bauen"
    is SpielAktion.KriegsEinheitEinsetzen -> "krieg:Einheit einsetzen"
    is SpielAktion.KriegsEinheitBewegen,
    is SpielAktion.KriegsEinheitenBewegen -> "krieg:Einheit bewegen"
    else -> null
}

internal fun SpielAktion.zuBauteilTypOderNull(): BauteilTyp? = when (this) {
    is SpielAktion.HauptbahnhofPlatzieren -> BauteilTyp.HAUPTBAHNHOF
    is SpielAktion.EckGebaeudeBauen -> typ.zuBauteilTyp()
    is SpielAktion.EckGebaeudeAufwerten -> zu.zuBauteilTyp()
    is SpielAktion.FrachtschiffBauen -> BauteilTyp.FRACHTSCHIFF
    is SpielAktion.SchieneBauen -> BauteilTyp.EISENBAHNLINIE
    is SpielAktion.Offshore.BohrinselBauen -> BauteilTyp.BOHRTURM
    is SpielAktion.AnlageErrichten -> when (val feldAnlage = anlage) {
        is FeldAnlage.Wirtschaftsregion -> feldAnlage.bauteil
        FeldAnlage.Geschaeftsbank -> BauteilTyp.GESCHAEFTSBANK
        is FeldAnlage.Abbaueinheit -> null
    }
    else -> null
}

private fun EckGebaeudeTyp.zuBauteilTyp(): BauteilTyp = when (this) {
    EckGebaeudeTyp.HAUPTBAHNHOF -> BauteilTyp.HAUPTBAHNHOF
    EckGebaeudeTyp.BAHNHOF -> BauteilTyp.BAHNHOF
    EckGebaeudeTyp.GROSSBAHNHOF -> BauteilTyp.GROSSBAHNHOF
    EckGebaeudeTyp.HAFEN -> BauteilTyp.HAFEN
    EckGebaeudeTyp.GROSSHAFEN -> BauteilTyp.GROSSHAFEN
}

private fun String.anzeigename(): String = substringAfter(':').replace('_', ' ')
    .replaceFirstChar { it.uppercase() }

private fun Rohstoff.anzeigename(): String = titel()
private fun BauteilTyp.anzeigename(): String = planName()
private fun EckGebaeudeTyp.anzeigename(): String = name.lowercase().anzeigename()
private fun FeldAnlage.anzeigename(): String = when (this) {
    is FeldAnlage.Wirtschaftsregion -> bauteil.anzeigename()
    is FeldAnlage.Abbaueinheit -> rohstoff.anzeigename()
    FeldAnlage.Geschaeftsbank -> "Geschäftsbank"
}
private fun ZugPhase.anzeigename(): String = when (this) {
    ZugPhase.Prozug -> "Prozug"
    ZugPhase.Zug -> "Zug"
        ZugPhase.Epizug -> "Epizug"
}
